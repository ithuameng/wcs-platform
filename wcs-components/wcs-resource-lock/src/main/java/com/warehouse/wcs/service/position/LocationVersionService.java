package com.warehouse.wcs.service.position;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.LocationEntity;
import com.warehouse.wcs.entity.LocationVersionEntity;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.mapper.LocationLockMapper;
import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.LocationVersionMapper;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import com.warehouse.wcs.spi.PoolStateProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;

/**
 * 库位版本管控：仓库布局快照的上传 / 列表 / 切换 / 回退 / 删除。
 *
 * <p>设计要点（与产品决策一致）：
 * <ul>
 *   <li>仓库名即版本身份；同名重复上传覆盖快照。上传只入库、永不自动生效。</li>
 *   <li>快照 JSON 只含布局字段（编码/区域/巷道/排/列/层/通道/栈/深度/状态），
 *       不含锁、托盘码等运行时数据。</li>
 *   <li>切换前无条件把当前现场存到内部快照 {@code __PRE_SWITCH__}，可一键反复回退。</li>
 *   <li>切换有硬守卫：未完成任务 / 蓄单池非空 / 活锁 → 拒绝。</li>
 *   <li>只清 t_location + t_location_lock，其余配置表一律不动。</li>
 *   <li>DB 事务提交后才刷新内存（PositionService.reset + LocationLockService.rebindAll），
 *       避免事务回滚后内存与库不一致。</li>
 * </ul>
 */
@Service
public class LocationVersionService {

    private static final Logger LOG = LoggerFactory.getLogger(LocationVersionService.class);

    /** 内部「切换前现场」快照的仓库编码，不出现在版本列表 */
    public static final String PRE_SWITCH_CODE = "__PRE_SWITCH__";

    /** CSV 表头（前向兼容：后 3 列可省略） */
    private static final String[] CSV_HEADER = {
            "库位编码", "区域", "巷道", "排", "列", "层", "通道", "栈", "深度", "状态"
    };

    private static final int MAX_ERRORS = 50;
    private static final int MAX_LOCATIONS = 100_000;

    private static final Map<String, PositionState> STATE_TEXT = new HashMap<>();
    static {
        STATE_TEXT.put("空闲", PositionState.FREE);
        STATE_TEXT.put("FREE", PositionState.FREE);
        STATE_TEXT.put("有空架无货", PositionState.HAS_RACK);
        STATE_TEXT.put("HAS_RACK", PositionState.HAS_RACK);
        STATE_TEXT.put("有货", PositionState.HAS_RACK_GOODS);
        STATE_TEXT.put("空架有货", PositionState.HAS_RACK_GOODS);
        STATE_TEXT.put("HAS_RACK_GOODS", PositionState.HAS_RACK_GOODS);
    }

    private final LocationVersionMapper versionMapper;
    private final LocationMapper locationMapper;
    private final LocationLockMapper lockMapper;
    private final TaskPlanMapper taskPlanMapper;
    private final TaskStepMapper taskStepMapper;
    private final PositionService positionService;
    private final LocationLockService locationLockService;
    private final ZoneTypeConfigService zoneTypeConfigService;
    private final ObjectProvider<PoolStateProvider> poolStateProvider;

    public LocationVersionService(LocationVersionMapper versionMapper,
                                  LocationMapper locationMapper,
                                  LocationLockMapper lockMapper,
                                  TaskPlanMapper taskPlanMapper,
                                  TaskStepMapper taskStepMapper,
                                  PositionService positionService,
                                  LocationLockService locationLockService,
                                  ZoneTypeConfigService zoneTypeConfigService,
                                  ObjectProvider<PoolStateProvider> poolStateProvider) {
        this.versionMapper = versionMapper;
        this.locationMapper = locationMapper;
        this.lockMapper = lockMapper;
        this.taskPlanMapper = taskPlanMapper;
        this.taskStepMapper = taskStepMapper;
        this.positionService = positionService;
        this.locationLockService = locationLockService;
        this.zoneTypeConfigService = zoneTypeConfigService;
        this.poolStateProvider = poolStateProvider;
    }

    // ==================== 查询 ====================

    /** 版本列表 + 当前现场概况（不返回内部快照内容） */
    public Map<String, Object> list() {
        List<LocationVersionEntity> all = versionMapper.selectList(null);
        List<Map<String, Object>> versions = new ArrayList<>();
        LocationVersionEntity active = null;
        boolean hasPreSwitch = false;
        for (LocationVersionEntity e : all) {
            if (PRE_SWITCH_CODE.equals(e.getWarehouseCode())) {
                hasPreSwitch = e.getSnapshotJson() != null && !e.getSnapshotJson().isEmpty();
                continue;
            }
            if (Boolean.TRUE.equals(e.getActive())) active = e;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("warehouseCode", e.getWarehouseCode());
            m.put("warehouseName", e.getWarehouseName());
            m.put("description", nvl(e.getDescription(), ""));
            m.put("locationCount", e.getLocationCount() == null ? 0 : e.getLocationCount());
            m.put("active", Boolean.TRUE.equals(e.getActive()));
            m.put("pending", Boolean.TRUE.equals(e.getPending()));
            m.put("updateTime", e.getUpdateTime() == null ? null : e.getUpdateTime().toString());
            versions.add(m);
        }
        versions.sort((a, b) -> {
            boolean aa = (Boolean) a.get("active"), bb = (Boolean) b.get("active");
            if (aa != bb) return aa ? -1 : 1;
            return String.valueOf(a.get("warehouseName")).compareTo(String.valueOf(b.get("warehouseName")));
        });

        Map<String, Object> res = ok();
        res.put("versions", versions);
        res.put("activeWarehouseCode", active == null ? null : active.getWarehouseCode());
        res.put("activeWarehouseName", active == null ? null : active.getWarehouseName());
        res.put("hasPreSwitch", hasPreSwitch);
        res.put("currentLocationCount", locationMapper.selectCount(null));
        return res;
    }

    // ==================== 上传 ====================

    /**
     * 上传 / 覆盖仓库版本（只入库不生效）。
     *
     * @param warehouseCode 仓库编码（版本身份）
     * @param warehouseName 仓库名称
     * @param csv CSV 内容（UTF-8，BOM 自动剥离）
     */
    @Transactional
    public Map<String, Object> importCsv(String warehouseCode, String warehouseName, String csv) {
        warehouseCode = nvl(warehouseCode, "").trim();
        warehouseName = nvl(warehouseName, "").trim();
        if (warehouseCode.isEmpty() || PRE_SWITCH_CODE.equals(warehouseCode)) {
            return fail("仓库编码不能为空，且不能是内部保留编码");
        }
        if (warehouseName.isEmpty()) warehouseName = warehouseCode;
        if (csv == null || csv.trim().isEmpty()) return fail("CSV 内容为空");

        ParseResult parsed = parseCsv(csv);
        if (!parsed.fatal.isEmpty()) {
            Map<String, Object> res = fail("CSV 校验失败（整批未入库）");
            res.put("errors", parsed.fatal);
            res.put("successCount", 0);
            res.put("skippedCount", 0);
            return res;
        }
        if (parsed.items.isEmpty()) return fail("CSV 中没有可导入的库位行");

        String json = JSONUtil.toJsonStr(parsed.items);
        LocationVersionEntity existing = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>().eq(LocationVersionEntity::getWarehouseCode, warehouseCode));
        boolean isActive = existing != null && Boolean.TRUE.equals(existing.getActive());
        if (existing == null) {
            existing = new LocationVersionEntity();
            existing.setWarehouseCode(warehouseCode);
            existing.setActive(false);
        }
        existing.setWarehouseName(warehouseName);
        existing.setSnapshotJson(json);
        existing.setLocationCount(parsed.items.size());
        // 覆盖当前生效仓库 → 标记「有新上传待生效」；非生效仓库清标记
        existing.setPending(isActive);
        if (existing.getId() == null) versionMapper.insert(existing);
        else versionMapper.updateById(existing);

        Map<String, Object> res = ok();
        res.put("message", "已保存版本「" + warehouseName + "」：" + parsed.items.size() + " 条库位"
                + (isActive ? "（当前仓库有新上传待生效，请显式切换）" : ""));
        res.put("warehouseCode", warehouseCode);
        res.put("warehouseName", warehouseName);
        res.put("successCount", parsed.items.size());
        res.put("skippedCount", parsed.skippedErrors.size());
        res.put("errors", parsed.skippedErrors);
        res.put("pending", isActive);
        return res;
    }

    // ==================== 切换 / 回退 ====================

    /** 切换到指定仓库版本（显式操作，上传不会触发） */
    @Transactional
    public Map<String, Object> switchTo(String warehouseCode) {
        LocationVersionEntity target = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getWarehouseCode, nvl(warehouseCode, "").trim()));
        if (target == null) return fail("仓库版本不存在: " + warehouseCode);
        if (PRE_SWITCH_CODE.equals(target.getWarehouseCode())) return fail("内部快照不能作为切换目标，请使用回退");
        return doSwitch(target);
    }

    /** 回退到切换前现场（等同普通切换，可反复来回） */
    @Transactional
    public Map<String, Object> rollback() {
        LocationVersionEntity pre = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getWarehouseCode, PRE_SWITCH_CODE));
        if (pre == null || StrUtil.isBlank(pre.getSnapshotJson())) {
            return fail("没有可回退的切换前现场（首次切换后才会生成）");
        }
        String originCode = nvl(pre.getDescription(), "");
        Map<String, Object> res = doSwitchFromJson("切换前现场", pre.getSnapshotJson(), originCode);
        if ((Boolean) res.get("success")) res.put("message", "已回退到切换前现场，并保存当前现场供再次回退");
        return res;
    }

    /**
     * 新建空仓库并立即切换过去。
     *
     * <p>用于"先建仓库、再在表格里逐个新增库位"的工作流：
     * 创建一个 0 库位的版本快照，切换后 t_location 被清空，用户可直接在表格管理页新增库位。
     * 之后切换离开时，当前现场会自动回写到该仓库快照，不会丢失手工新增的库位。</p>
     */
    @Transactional
    public Map<String, Object> createEmptyAndSwitch(String warehouseCode, String warehouseName) {
        warehouseCode = nvl(warehouseCode, "").trim();
        warehouseName = nvl(warehouseName, "").trim();
        if (warehouseCode.isEmpty() || PRE_SWITCH_CODE.equals(warehouseCode)) {
            return fail("仓库编码不能为空，且不能是内部保留编码");
        }
        if (warehouseName.isEmpty()) warehouseName = warehouseCode;
        LocationVersionEntity exists = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getWarehouseCode, warehouseCode));
        if (exists != null) return fail("仓库编码已存在，请换一个编码（同名仓库请用上传 CSV 覆盖快照）");

        LocationVersionEntity created = new LocationVersionEntity();
        created.setWarehouseCode(warehouseCode);
        created.setWarehouseName(warehouseName);
        created.setDescription("新建空仓库");
        created.setSnapshotJson("[]");
        created.setLocationCount(0);
        created.setActive(false);
        created.setPending(false);
        versionMapper.insert(created);

        Map<String, Object> res = doSwitchFromJson(warehouseName, "[]", warehouseCode);
        if (!(Boolean) res.get("success")) {
            // 切换失败（守卫拦截）时回滚刚创建的空仓库，避免出现无法切换的空版本
            versionMapper.deleteById(created.getId());
            return res;
        }
        res.put("message", "已新建空仓库「" + warehouseName + "」并切换过去，可在表格中新增库位");
        return res;
    }

    /** 删除版本（禁止删除当前激活版本） */
    @Transactional
    public Map<String, Object> delete(String warehouseCode) {
        LocationVersionEntity e = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getWarehouseCode, nvl(warehouseCode, "").trim()));
        if (e == null) return fail("仓库版本不存在");
        if (Boolean.TRUE.equals(e.getActive())) return fail("当前生效的仓库不能删除，请先切换到其他仓库");
        versionMapper.deleteById(e.getId());
        return ok("已删除版本「" + e.getWarehouseName() + "」");
    }

    // ==================== 内部：切换事务 ====================

    private Map<String, Object> doSwitch(LocationVersionEntity target) {
        return doSwitchFromJson(target.getWarehouseName(), target.getSnapshotJson(), target.getWarehouseCode());
    }

    /**
     * 切换核心。守卫通过后：保存当前现场 → 清库位/业务锁 → 灌入目标快照 → 切 active 标记。
     * 内存刷新注册在事务提交后执行。
     */
    protected Map<String, Object> doSwitchFromJson(String targetName, String snapshotJson, String activeCode) {
        Map<String, Object> guard = guard();
        if (guard != null) return guard;

        JSONArray rows;
        try {
            rows = JSONUtil.parseArray(snapshotJson);
        } catch (Exception ex) {
            return fail("版本快照 JSON 损坏，无法切换: " + ex.getMessage());
        }
        // 空快照合法：新建空仓库后切换过去就是 0 库位现场
        if (rows == null) rows = new JSONArray();
        if (rows.size() > MAX_LOCATIONS) return fail("版本库位数量超过安全上限 " + MAX_LOCATIONS);

        // 1) 保存当前现场为「切换前快照」（每次切换/回退覆盖，保证可反复来回）
        List<Map<String, Object>> current = captureCurrent();
        String leavingCode = activeCodeOfCurrent();

        // 1b) 把当前现场回写到正在离开的仓库版本快照：
        //     这样用户在表格里手工增删改的库位，切走再切回来不会丢。
        //     若该版本有「待生效」的新上传快照（用户刚上传未切换），则保留上传内容不覆盖。
        if (!StrUtil.isBlank(leavingCode) && !PRE_SWITCH_CODE.equals(leavingCode)) {
            LocationVersionEntity leaving = versionMapper.selectOne(
                    new LambdaQueryWrapper<LocationVersionEntity>()
                            .eq(LocationVersionEntity::getWarehouseCode, leavingCode));
            if (leaving != null && !Boolean.TRUE.equals(leaving.getPending())) {
                leaving.setSnapshotJson(JSONUtil.toJsonStr(current));
                leaving.setLocationCount(current.size());
                versionMapper.updateById(leaving);
            }
        }
        LocationVersionEntity pre = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getWarehouseCode, PRE_SWITCH_CODE));
        if (pre == null) {
            pre = new LocationVersionEntity();
            pre.setWarehouseCode(PRE_SWITCH_CODE);
            pre.setWarehouseName("切换前现场");
            pre.setActive(false);
        }
        pre.setDescription(nvl(leavingCode, ""));
        pre.setSnapshotJson(JSONUtil.toJsonStr(current));
        pre.setLocationCount(current.size());
        pre.setPending(false);
        if (pre.getId() == null) versionMapper.insert(pre);
        else versionMapper.updateById(pre);

        // 2) 只清库位 + 业务锁，其余配置表一律不动
        lockMapper.delete(null);
        locationMapper.delete(null);

        // 3) 从快照重建 t_location
        Set<String> codes = new HashSet<>();
        int inserted = 0;
        for (int i = 0; i < rows.size(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String code = row.getStr("code");
            if (StrUtil.isBlank(code) || !codes.add(code)) continue;
            LocationEntity e = new LocationEntity();
            e.setLocationCode(code);
            e.setZoneType(nvl(row.getStr("zone"), "STORAGE"));
            e.setAisleCode(emptyToNull(row.getStr("aisle")));
            e.setRowNo(row.getInt("row"));
            e.setColumnNo(row.getInt("col"));
            e.setLayerNo(row.getInt("layer"));
            e.setLaneCode(emptyToNull(row.getStr("lane")));
            e.setStackCode(emptyToNull(row.getStr("stack")));
            e.setDepthIndex(row.getInt("depth"));
            String state = nvl(row.getStr("state"), "FREE");
            e.setState(PositionState.FREE.name().equals(state) ? state : normalizeState(state));
            e.setLockedByTask(null);
            e.setLockedAt(0L);
            e.setPreLockState(null);
            e.setPalletCode(null);
            locationMapper.insert(e);
            inserted++;
        }

        // 4) active 标记原子切换（含「待生效」清除）
        versionMapper.update(null, new LambdaUpdateWrapper<LocationVersionEntity>()
                .set(LocationVersionEntity::getActive, false)
                .set(LocationVersionEntity::getPending, false));
        if (!StrUtil.isBlank(activeCode)) {
            versionMapper.update(null, new LambdaUpdateWrapper<LocationVersionEntity>()
                    .eq(LocationVersionEntity::getWarehouseCode, activeCode)
                    .set(LocationVersionEntity::getActive, true));
        }

        // 5) 事务提交后刷新内存镜像
        registerAfterCommitRefresh();

        Map<String, Object> res = ok();
        res.put("message", "已切换到「" + nvl(targetName, activeCode) + "」：" + inserted + " 条库位");
        res.put("warehouseCode", activeCode);
        res.put("locationCount", inserted);
        return res;
    }

    private void registerAfterCommitRefresh() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            refreshRuntime();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    refreshRuntime();
                } catch (Exception ex) {
                    LOG.error("库位切换后刷新内存失败", ex);
                }
            }
        });
    }

    /** 切换后重建内存镜像：库位 + 业务锁 */
    public void refreshRuntime() {
        positionService.reset();
        locationLockService.rebindAll();
        LOG.info("库位版本切换：内存镜像已刷新");
    }

    // ==================== 守卫 ====================

    /** @return 非 null = 守卫拦截，直接返回给前端 */
    private Map<String, Object> guard() {
        Long unfinished = taskPlanMapper.selectCount(new LambdaQueryWrapper<TaskPlanEntity>()
                .in(TaskPlanEntity::getStatus, "CREATED", "EXECUTING", "FAILED"));
        if (unfinished != null && unfinished > 0) {
            return fail("存在 " + unfinished + " 个未完成/失败任务，请先完成或清空任务后再切换库位");
        }
        PoolStateProvider pool = poolStateProvider.getIfAvailable();
        if (pool != null && pool.hasOrders()) {
            return fail("蓄单池还有订单，请先清空蓄单池后再切换库位");
        }
        // 活锁：LOCKED 库位关联的 task 仍有 EXECUTING / FAILED 步骤
        List<LocationEntity> locked = locationMapper.selectList(new LambdaQueryWrapper<LocationEntity>()
                .eq(LocationEntity::getState, PositionState.LOCKED.name())
                .isNotNull(LocationEntity::getLockedByTask));
        int live = 0;
        if (locked != null) {
            for (LocationEntity e : locked) {
                Long n = taskStepMapper.selectCount(new LambdaQueryWrapper<TaskStepEntity>()
                        .eq(TaskStepEntity::getTaskNo, e.getLockedByTask())
                        .in(TaskStepEntity::getStatus, "EXECUTING", "FAILED"));
                if (n != null && n > 0) live++;
            }
        }
        if (live > 0) return fail("存在 " + live + " 个在途/失败任务持有的库位活锁，请先处理后再切换");
        return null;
    }

    // ==================== 快照采集 / CSV 解析 ====================

    private List<Map<String, Object>> captureCurrent() {
        List<LocationEntity> entities = locationMapper.selectList(null);
        List<Map<String, Object>> out = new ArrayList<>();
        if (entities == null) return out;
        Map<String, String> zoneCodeToName = new HashMap<>();
        for (ZoneType z : ZoneType.values()) zoneCodeToName.put(z.getCode(), z.getDesc());
        for (LocationEntity e : entities) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", e.getLocationCode());
            m.put("zone", nvl(e.getZoneType(), "STORAGE"));
            m.put("aisle", nvl(e.getAisleCode(), ""));
            m.put("row", e.getRowNo());
            m.put("col", e.getColumnNo());
            m.put("layer", e.getLayerNo());
            m.put("lane", nvl(e.getLaneCode(), ""));
            m.put("stack", nvl(e.getStackCode(), ""));
            m.put("depth", e.getDepthIndex());
            String state = nvl(e.getState(), "FREE");
            if (PositionState.LOCKED.name().equals(state)) {
                state = nvl(e.getPreLockState(), PositionState.FREE.name());
            }
            m.put("state", state);
            out.add(m);
        }
        return out;
    }

    private String activeCodeOfCurrent() {
        LocationVersionEntity active = versionMapper.selectOne(
                new LambdaQueryWrapper<LocationVersionEntity>()
                        .eq(LocationVersionEntity::getActive, true)
                        .ne(LocationVersionEntity::getWarehouseCode, PRE_SWITCH_CODE));
        return active == null ? "" : active.getWarehouseCode();
    }

    private static class ParseResult {
        final List<Map<String, Object>> items = new ArrayList<>();
        final List<String> fatal = new ArrayList<>();
        List<String> skippedErrors = new ArrayList<>();
    }

    private ParseResult parseCsv(String csv) {
        ParseResult res = new ParseResult();
        String text = csv;
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        String[] lines = text.split("\\r?\\n");
        if (lines.length < 2) {
            res.fatal.add("CSV 至少需要表头 + 1 行数据");
            return res;
        }

        String[] header = parseCsvLine(lines[0]);
        if (header.length < 7) {
            res.fatal.add("表头列数不足（至少需要 7 列）");
            return res;
        }
        // 专用干净格式：编码,区域,巷道,排,列,层,通道,栈,深度,状态（后 3 列可省略）
        // 注意与旧 /ops/locations/import 不同：通道/栈/深度在前，状态固定为最后一列。
        if (!containsAny(header[0], "编码", "code", "Code")
                || !containsAny(header[1], "区域", "zone", "Zone")
                || !containsAny(header[5], "层", "layer", "Layer")
                || (header.length >= 10 && !containsAny(header[9], "状态", "state", "State"))) {
            res.fatal.add("表头列序不符，应为：库位编码,区域,巷道,排,列,层,通道,栈,深度,状态");
            return res;
        }
        // 状态列：有第 10 列时用第 10 列（新格式）；只有 7 列时兼容用第 7 列（历史 7 列格式）
        int stateIdx = header.length >= 10 ? 9 : 6;
        int laneIdx = header.length >= 10 ? 6 : -1;
        int stackIdx = header.length >= 10 ? 7 : -1;
        int depthIdx = header.length >= 10 ? 8 : -1;

        Map<String, String> zoneTextToCode = buildZoneTextToCode();
        Set<String> seen = new HashSet<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] cols = parseCsvLine(line);
            int lineNo = i + 1;
            String code = cols.length > 0 ? cols[0].trim() : "";
            if (code.isEmpty()) {
                res.fatal.add("第 " + lineNo + " 行库位编码为空");
                continue;
            }
            if (!seen.add(code)) {
                res.fatal.add("第 " + lineNo + " 行库位编码重复: " + code);
                continue;
            }
            if (res.items.size() >= MAX_LOCATIONS) {
                res.fatal.add("库位数量超过安全上限 " + MAX_LOCATIONS);
                break;
            }
            String zoneText = cols.length > 1 ? cols[1].trim() : "STORAGE";
            String zone = zoneTextToCode.get(zoneText);
            if (zone == null && isValidZoneCode(zoneText)) zone = zoneText;
            if (zone == null) {
                res.skippedErrors.add("第 " + lineNo + " 行区域无法识别，已跳过: " + zoneText);
                continue;
            }
            String stateText = cols.length > stateIdx ? cols[stateIdx].trim() : "FREE";
            PositionState state = STATE_TEXT.get(stateText);
            if (state == null) {
                try { state = PositionState.valueOf(stateText.toUpperCase()); } catch (Exception ignored) { }
            }
            if (state == null || state == PositionState.LOCKED) {
                res.skippedErrors.add("第 " + lineNo + " 行状态无法识别或为锁定态，已按空闲处理: " + stateText);
                state = PositionState.FREE;
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", code);
            m.put("zone", zone);
            m.put("aisle", emptyToNull(cols.length > 2 ? cols[2].trim() : null));
            m.put("row", toInt(cols.length > 3 ? cols[3] : null));
            m.put("col", toInt(cols.length > 4 ? cols[4] : null));
            m.put("layer", toInt(cols.length > 5 ? cols[5] : null));
            m.put("lane", laneIdx >= 0 && cols.length > laneIdx ? emptyToNull(cols[laneIdx].trim()) : null);
            m.put("stack", stackIdx >= 0 && cols.length > stackIdx ? emptyToNull(cols[stackIdx].trim()) : null);
            m.put("depth", depthIdx >= 0 && cols.length > depthIdx ? toInt(cols[depthIdx]) : null);
            m.put("state", state.name());
            res.items.add(m);
        }
        if (res.skippedErrors.size() > MAX_ERRORS) {
            res.skippedErrors = new ArrayList<>(res.skippedErrors.subList(0, MAX_ERRORS));
            res.skippedErrors.add("……其余错误行省略（最多显示 " + MAX_ERRORS + " 条）");
        }
        return res;
    }

    private Map<String, String> buildZoneTextToCode() {
        Map<String, String> map = new HashMap<>();
        for (ZoneType z : ZoneType.values()) map.put(z.getDesc(), z.getCode());
        if (zoneTypeConfigService != null) {
            zoneTypeConfigService.getAll().forEach(c -> map.put(c.getZoneName(), c.getZoneCode()));
        }
        return map;
    }

    private boolean isValidZoneCode(String code) {
        return ZoneType.tryFromCode(code) != null
                || (zoneTypeConfigService != null && zoneTypeConfigService.isValidZone(code));
    }

    /** CSV 行解析（支持双引号包裹与转义） */
    private static String[] parseCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out.toArray(new String[0]);
    }

    private static boolean containsAny(String s, String... parts) {
        String lower = s.toLowerCase();
        for (String p : parts) if (lower.contains(p.toLowerCase())) return true;
        return false;
    }

    private static String normalizeState(String raw) {
        PositionState s = STATE_TEXT.get(raw);
        if (s != null) return s.name();
        try { return PositionState.valueOf(raw.toUpperCase()).name(); } catch (Exception e) { return "FREE"; }
    }

    private static Integer toInt(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return null; }
    }

    private static String nvl(String s, String def) { return s == null ? def : s; }
    private static String emptyToNull(String s) { return s == null || s.trim().isEmpty() ? null : s; }

    private static Map<String, Object> ok() {
        return ok(null);
    }

    private static Map<String, Object> ok(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", true);
        if (message != null) m.put("message", message);
        return m;
    }

    private static Map<String, Object> fail(String msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", false);
        m.put("message", msg);
        return m;
    }
}
