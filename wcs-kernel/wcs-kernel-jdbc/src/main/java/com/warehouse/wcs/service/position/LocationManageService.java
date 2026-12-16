package com.warehouse.wcs.service.position;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.entity.LocationEntity;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 库位管理：批量生成 + 单条 增 / 删 / 改。
 *
 * 设计要点：
 *  - 所有写操作都经由 PositionService，保证「内存镜像 (positionMap)」与
 *    MySQL (t_location) 双向一致，前端 locations.html 自动同步。
 *  - LOCKED（被任务锁定的库位）禁止删除、禁止改区域类型、禁止改状态（规则 #3）。
 *  - 批量生成仅产出 STORAGE 区域（用户后续可手动改类型）。
 *  - 编码规则完全用户自定义（前缀 / 分隔符 / 巷道前缀 / 各维度补零宽度）。
 */
@Service
public class LocationManageService {

    private static final Logger LOG = LoggerFactory.getLogger(LocationManageService.class);

    private static final int MAX_IMPORT_ERRORS = 50; // 导入时最多返回的错误行数

    private static final int MAX_GENERATE = 200_000; // 安全阀，防止误填超大范围

    /** 中文区域名称 → 区域编码 */
    private volatile Map<String, String> zoneTextToCode;

    private final PositionService positionService;
    private final LocationMapper locationMapper;
    private final ZoneTypeConfigService zoneTypeConfigService;
    private final LocationLockService locationLockService;

    public LocationManageService(PositionService positionService,
                                 LocationMapper locationMapper,
                                 ZoneTypeConfigService zoneTypeConfigService,
                                 LocationLockService locationLockService) {
        this.positionService = positionService;
        this.locationMapper = locationMapper;
        this.zoneTypeConfigService = zoneTypeConfigService;
        this.locationLockService = locationLockService;
        this.zoneTextToCode = buildZoneTextToCode();
    }

    /** 构建中文区域名称 → 区域编码映射（含系统枚举 + 数据库自定义区域） */
    private Map<String, String> buildZoneTextToCode() {
        Map<String, String> map = new HashMap<>();
        // 系统枚举
        for (ZoneType zt : ZoneType.values()) {
            map.put(zt.getDesc(), zt.getCode());
        }
        // 数据库动态注册的区域
        if (zoneTypeConfigService != null) {
            zoneTypeConfigService.getAll().forEach(cfg ->
                    map.put(cfg.getZoneName(), cfg.getZoneCode()));
        }
        return map;
    }

    // ============ 批量生成（新版：分段模板 + 可省略任意维度） ============

    public Map<String, Object> batchGenerate(Map<String, Object> body) {
        GenParams gp = parseGenParams(body);
        if (!gp.valid) return gp.error;

        // disabled 的维度只取最小值遍历一次，避免编码重复
        int aStart = gp.aisleMin, aEnd = gp.aisleSeg.enabled ? gp.aisleMax : gp.aisleMin;
        int rStart = gp.rowMin, rEnd = gp.rowSeg.enabled ? gp.rowMax : gp.rowMin;
        int cStart = gp.colMin, cEnd = gp.colSeg.enabled ? gp.colMax : gp.colMin;
        int lStart = gp.layerMin, lEnd = gp.layerSeg.enabled ? gp.layerMax : gp.layerMin;

        int generated = 0, skipped = 0;
        for (int a = aStart; a <= aEnd; a++) {
            // 启用巷道分段：按序号生成；未启用：用固定巷道编码（可为 null = 无巷道）
            String aisleCode = gp.aisleSeg.enabled
                    ? gp.aisleSeg.prefix + pad(a, gp.aisleSeg.pad)
                    : gp.aisleCode;
            for (int r = rStart; r <= rEnd; r++) {
                for (int c = cStart; c <= cEnd; c++) {
                    for (int l = lStart; l <= lEnd; l++) {
                        String code = buildCode(gp, a, r, c, l);
                        if (positionService.getPosition(code) != null) {
                            skipped++;
                            continue;
                        }
                        Position p = new Position(code, ZoneType.STORAGE, PositionState.FREE,
                                aisleCode, r, c, l);
                        positionService.addPosition(p);
                        generated++;
                    }
                }
            }
        }

        Map<String, Object> res = ok();
        res.put("generated", generated);
        res.put("skipped", skipped);
        res.put("total", generated + skipped);
        res.put("message", "成功生成 " + generated + " 条，跳过已存在 " + skipped + " 条");
        return res;
    }

    /** 预览：只返回第一个生成的编码，不写入数据库 */
    public Map<String, Object> previewGenerate(Map<String, Object> body) {
        GenParams gp = parseGenParams(body);
        if (!gp.valid) return gp.error;
        String preview = buildCode(gp, gp.aisleMin, gp.rowMin, gp.colMin, gp.layerMin);
        Map<String, Object> res = ok();
        res.put("preview", preview);
        res.put("count", gp.count);
        // aisleEnabled=false 时前端据此提示"无巷道"；aisle 为 null 表示无巷道
        res.put("aisleEnabled", gp.aisleSeg.enabled);
        res.put("aisle", gp.aisleSeg.enabled
                ? gp.aisleSeg.prefix + pad(gp.aisleMin, gp.aisleSeg.pad)
                : gp.aisleCode);
        res.put("message", "预计生成 " + gp.count + " 条");
        return res;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object obj) {
        if (obj instanceof Map) return (Map<String, Object>) obj;
        return Collections.emptyMap();
    }

    private static int clampPad(int pad) {
        return Math.max(0, Math.min(6, pad));
    }

    // ============ 生成参数解析与辅助 ============

    private static class GenSegment {
        boolean enabled = true;
        String prefix = "";
        int pad = 2;
    }

    private static class GenParams {
        boolean valid = true;
        Map<String, Object> error;
        String globalPrefix = "";
        String separator = "";
        String globalSuffix = "";
        GenSegment aisleSeg = new GenSegment();
        /** 巷道分段未启用时的固定巷道编码；null = 无巷道 */
        String aisleCode = null;
        GenSegment rowSeg = new GenSegment();
        GenSegment colSeg = new GenSegment();
        GenSegment layerSeg = new GenSegment();
        int aisleMin = 1, aisleMax = 1;
        int rowMin = 1, rowMax = 1;
        int colMin = 1, colMax = 1;
        int layerMin = 1, layerMax = 1;
        long count = 0;
    }

    @SuppressWarnings("unchecked")
    private GenParams parseGenParams(Map<String, Object> body) {
        GenParams gp = new GenParams();
        gp.globalPrefix = str(body.get("globalPrefix"), "");
        gp.separator = str(body.get("separator"), "");
        gp.globalSuffix = str(body.get("globalSuffix"), "");
        // 巷道分段未启用时的固定巷道编码：显式空串/null 归一为 null（无巷道），绝不编造假巷道
        if (body.containsKey("aisleCode")) {
            Object ac = body.get("aisleCode");
            String s = ac == null ? "" : ac.toString().trim();
            gp.aisleCode = s.isEmpty() ? null : s;
        }

        Map<String, Object> segments = (Map<String, Object>) body.get("segments");
        if (segments != null) {
            parseSegment(segments.get("aisle"), gp.aisleSeg, true, "", 2);
            parseSegment(segments.get("row"), gp.rowSeg, true, "", 2);
            parseSegment(segments.get("col"), gp.colSeg, true, "", 2);
            parseSegment(segments.get("layer"), gp.layerSeg, true, "", 1);
        }

        Map<String, Object> range = (Map<String, Object>) body.get("range");
        if (range != null) {
            gp.aisleMin = intOf(range.get("aisleMin"), 1);
            gp.aisleMax = intOf(range.get("aisleMax"), 1);
            gp.rowMin = intOf(range.get("rowMin"), 1);
            gp.rowMax = intOf(range.get("rowMax"), 1);
            gp.colMin = intOf(range.get("colMin"), 1);
            gp.colMax = intOf(range.get("colMax"), 1);
            gp.layerMin = intOf(range.get("layerMin"), 1);
            gp.layerMax = intOf(range.get("layerMax"), 1);
        }

        if (gp.aisleMin > gp.aisleMax || gp.rowMin > gp.rowMax
                || gp.colMin > gp.colMax || gp.layerMin > gp.layerMax) {
            gp.valid = false;
            gp.error = fail("范围不合法：起始值必须 ≤ 结束值");
            return gp;
        }
        long aisleCnt = gp.aisleSeg.enabled ? (gp.aisleMax - gp.aisleMin + 1L) : 1L;
        long rowCnt   = gp.rowSeg.enabled   ? (gp.rowMax - gp.rowMin + 1L)     : 1L;
        long colCnt   = gp.colSeg.enabled   ? (gp.colMax - gp.colMin + 1L)     : 1L;
        long layerCnt = gp.layerSeg.enabled ? (gp.layerMax - gp.layerMin + 1L) : 1L;
        gp.count = aisleCnt * rowCnt * colCnt * layerCnt;
        if (gp.count > MAX_GENERATE) {
            gp.valid = false;
            gp.error = fail("生成数量过大（" + gp.count + "），已超过上限 " + MAX_GENERATE + "，请缩小范围");
            return gp;
        }
        return gp;
    }

    private void parseSegment(Object segObj, GenSegment seg, boolean defEnabled, String defPrefix, int defPad) {
        if (segObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) segObj;
            seg.enabled = bool(m.get("enabled"), defEnabled);
            seg.prefix = str(m.get("prefix"), defPrefix);
            seg.pad = intOf(m.get("pad"), defPad);
        }
    }

    private String buildCode(GenParams gp, int a, int r, int c, int l) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (gp.aisleSeg.enabled) parts.add(gp.aisleSeg.prefix + pad(a, gp.aisleSeg.pad));
        if (gp.rowSeg.enabled) parts.add(gp.rowSeg.prefix + pad(r, gp.rowSeg.pad));
        if (gp.colSeg.enabled) parts.add(gp.colSeg.prefix + pad(c, gp.colSeg.pad));
        if (gp.layerSeg.enabled) parts.add(gp.layerSeg.prefix + pad(l, gp.layerSeg.pad));
        String joined = String.join(gp.separator, parts);
        return gp.globalPrefix + joined + gp.globalSuffix;
    }

    private static boolean bool(Object v, boolean def) {
        if (v == null) return def;
        if (v instanceof Boolean) return (Boolean) v;
        return Boolean.parseBoolean(String.valueOf(v));
    }

    // ============ 新增单条 ============

    /** 校验库区编码合法（数据库动态注册 OR 标准枚举均可） */
    private boolean isValidZoneCode(String zoneCode) {
        return zoneTypeConfigService.isValidZone(zoneCode) || ZoneType.tryFromCode(zoneCode) != null;
    }

    public Map<String, Object> createLocation(Map<String, Object> body) {
        String code = str(body.get("locationCode"), "").trim();
        if (code.isEmpty()) return fail("库位编码不能为空");
        String zoneCode = str(body.get("zoneType"), "STORAGE");
        if (!isValidZoneCode(zoneCode)) {
            return fail("未知区域编码: " + zoneCode);
        }
        PositionState state = parseState(str(body.get("state"), "FREE"));
        // LOCKED 只能由任务 casLock 产生：人工造出来的 LOCKED 没有持锁任务，
        // 任务解锁拿不到它、回滚也清不掉它，冷冻库位请改用业务锁
        if (state == PositionState.LOCKED) {
            return fail("禁止新增锁定状态的库位，请以正常状态创建，再用业务锁冻结");
        }
        String aisleCode = str(body.get("aisleCode"), "").trim();
        int row = intOf(body.get("rowNo"), 1);
        int col = intOf(body.get("columnNo"), 1);
        int layer = intOf(body.get("layerNo"), 1);
        // 未填巷道即为无巷道，不再按排号编造 "A01" 之类的假巷道
        if (aisleCode.isEmpty()) aisleCode = null;

        if (positionService.getPosition(code) != null) {
            return fail("库位编码已存在: " + code);
        }
        positionService.addPosition(new Position(code, zoneCode, state, aisleCode, row, col, layer));

        if (body.containsKey("palletCode")) {
            String pallet = str(body.get("palletCode"), "").trim();
            if (!pallet.isEmpty()) {
                positionService.setPalletCode(code, pallet);
            }
        }
        return ok("已新增库位 " + code);
    }

    // ============ 修改单条 ============

    public Map<String, Object> updateLocation(String code, Map<String, Object> body) {
        Position existing = positionService.getPosition(code);
        if (existing == null) return fail("库位不存在: " + code);
        if (existing.getState() == PositionState.LOCKED) {
            return fail("库位处于锁定状态，禁止修改: " + code);
        }

        String zoneCode = body.containsKey("zoneType")
                ? str(body.get("zoneType"), existing.getZoneCode())
                : existing.getZoneCode();
        // 校验库区编码（支持数据库动态注册的自定义库区 + 标准枚举兜底）
        if (!isValidZoneCode(zoneCode)) {
            return fail("未知区域编码: " + zoneCode);
        }
        PositionState state = body.containsKey("state")
                ? parseState(str(body.get("state"), existing.getState().name()))
                : existing.getState();
        // P4-3：禁止人工把库位改成 LOCKED。
        // 旧实现允许这么干，但它造出的是「无主锁」——没有持锁任务，解锁逻辑全走不到，
        // 只能靠强制解锁兜底，而且没有任何释放条件。冻库位是业务诉求，交给业务锁表达。
        if (state == PositionState.LOCKED) {
            return fail("禁止人工把库位改为锁定状态，请使用业务锁（质检扣留 / 人工挂起 / 隔离）");
        }
        // 显式传了 aisleCode 才更新：空串统一归一为 null（清空巷道 = 无巷道）。
        // 注意不能用 str() 的默认值回退——它对空串会返回 existing，导致"清空巷道"落不了地
        String aisleCode = existing.getAisleCode();
        if (body.containsKey("aisleCode")) {
            Object ac = body.get("aisleCode");
            String s = ac == null ? "" : ac.toString().trim();
            aisleCode = s.isEmpty() ? null : s;
        }
        int row = body.containsKey("rowNo") ? intOf(body.get("rowNo"), existing.getRowNo()) : existing.getRowNo();
        int col = body.containsKey("columnNo") ? intOf(body.get("columnNo"), existing.getColumnNo()) : existing.getColumnNo();
        int layer = body.containsKey("layerNo") ? intOf(body.get("layerNo"), existing.getLayerNo()) : existing.getLayerNo();

        Position newPos = new Position(code, zoneCode, state, aisleCode, row, col, layer);
        positionService.replacePosition(code, newPos);
        // 新 Position 实例不带业务锁，必须从服务重新挂回去，否则一个被质检扣留的库位
        // 只要有人编辑过一次就会"解锁"（数据库里锁还在，内存判定失效）
        locationLockService.rebindLocation(code);

        // 托盘码：明确传了 palletCode 字段才更新（允许清空）
        if (body.containsKey("palletCode")) {
            String pallet = str(body.get("palletCode"), "").trim();
            positionService.setPalletCode(code, pallet.isEmpty() ? null : pallet);
        }

        return ok("已更新库位 " + code);
    }

    // ============ 批量删除 ============

    /**
     * 批量删除库位：锁定（LOCKED）或存在业务锁的库位跳过并返回，
     * 避免在途任务丢库位、以及删掉后留下解不掉的孤儿锁。
     */
    public Map<String, Object> batchDeleteLocations(Map<String, Object> body) {
        Set<String> codes = new LinkedHashSet<>();
        Object raw = body == null ? null : body.get("codes");
        if (raw instanceof List) {
            for (Object o : (List<?>) raw) {
                if (o == null) continue;
                String code = String.valueOf(o).trim();
                if (!code.isEmpty()) codes.add(code);
            }
        }
        if (codes.isEmpty()) return fail("请先选择要删除的库位");

        List<String> deletable = new ArrayList<>();
        List<String> locked = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String code : codes) {
            Position p = positionService.getPosition(code);
            if (p == null) {
                missing.add(code);
            } else if (p.getState() == PositionState.LOCKED || locationLockService.hasLock(code)) {
                locked.add(code);
            } else {
                deletable.add(code);
            }
        }
        int deleted = positionService.removePositions(deletable);

        StringBuilder msg = new StringBuilder("已删除 " + deleted + " 个库位");
        if (!locked.isEmpty()) {
            String sample = locked.stream().limit(5).collect(Collectors.joining(", "));
            msg.append("；跳过锁定/业务锁 ").append(locked.size()).append(" 个（")
                    .append(sample).append(locked.size() > 5 ? " 等）" : "）");
        }
        if (!missing.isEmpty()) {
            msg.append("；库位不存在 ").append(missing.size()).append(" 个");
        }

        Map<String, Object> res = ok();
        res.put("deleted", deleted);
        res.put("skippedLocked", locked.size());
        res.put("skippedMissing", missing.size());
        res.put("message", msg.toString());
        if (deleted == 0) {
            res.put("success", false);
        }
        return res;
    }

    // ============ 删除单条 ============

    public Map<String, Object> deleteLocation(String code) {
        Position existing = positionService.getPosition(code);
        if (existing == null) return fail("库位不存在: " + code);
        if (existing.getState() == PositionState.LOCKED) {
            return fail("库位处于锁定状态，禁止删除: " + code);
        }
        // 有业务锁的库位删掉后锁会变成"孤儿锁"（库位不存在，锁还在表里），
        // 现场看不到也解不掉，必须先释放锁再删
        if (locationLockService.hasLock(code)) {
            return fail("库位存在业务锁（" + locationLockService.summary(code) + "），请先解除后再删除: " + code);
        }
        positionService.removePosition(code);
        return ok("已删除库位 " + code);
    }

    // ============ 工具方法 ============

    private static String pad(int n, int width) {
        if (width <= 0) return String.valueOf(n);
        String s = String.valueOf(n);
        while (s.length() < width) s = "0" + s;
        return s;
    }

    private static int intOf(Object v, int def) {
        if (v == null) return def;
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static String str(Object v, String def) {
        if (v == null) return def;
        String s = v.toString().trim();
        return s.isEmpty() ? def : s;
    }

    private static PositionState parseState(String s) {
        try {
            return PositionState.valueOf(s);
        } catch (Exception e) {
            return PositionState.FREE;
        }
    }

    private static Map<String, Object> ok() {
        Map<String, Object> m = new HashMap<>();
        m.put("success", true);
        return m;
    }

    private static Map<String, Object> ok(String msg) {
        Map<String, Object> m = ok();
        m.put("message", msg);
        return m;
    }

    private static Map<String, Object> fail(String msg) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", false);
        m.put("message", msg);
        return m;
    }

    // ============ CSV 批量导入 ============

    /** 中文状态名称 → PositionState */
    private static final Map<String, PositionState> STATE_TEXT_MAP = new HashMap<>();

    static {
        STATE_TEXT_MAP.put("空闲", PositionState.FREE);
        STATE_TEXT_MAP.put("空闲无空架", PositionState.FREE);
        STATE_TEXT_MAP.put("有空架无货", PositionState.HAS_RACK);
        STATE_TEXT_MAP.put("空架有货", PositionState.HAS_RACK_GOODS);
        STATE_TEXT_MAP.put("有货", PositionState.HAS_RACK_GOODS);
        STATE_TEXT_MAP.put("任务锁定中", PositionState.LOCKED);
        STATE_TEXT_MAP.put("锁定", PositionState.LOCKED);
    }

    /**
     * 批量导入 CSV 库位数据（新建或更新）。
     * <p>
     * CSV 列顺序（与前端导出一致）：
     * 库位编码, 区域, 巷道, 排, 列, 层, 状态, 锁定任务, 锁前状态, 托盘码
     */
    public Map<String, Object> importLocations(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return fail("CSV 内容为空");
        }

        // 剥离 UTF-8 BOM
        String text = csv;
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }

        String[] lines = text.split("\n");
        if (lines.length < 2) {
            return fail("CSV 至少需要 2 行（表头 + 数据）");
        }

        // 刷新区域名称映射（数据库区域可能在运行时变更 —— 正常不应，但防御性重刷无害）
        this.zoneTextToCode = buildZoneTextToCode();

        int success = 0, skipLocked = 0, error = 0;
        List<String> errors = new ArrayList<>();

        // 从第 1 行（索引 1）开始，跳过表头
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;

            String[] cols = parseCsvLine(line);
            if (cols.length < 7) {
                error++;
                collectError(errors, "第 " + (i + 1) + " 行列数不足（需 ≥7 列）");
                continue;
            }

            String code = cols[0].trim();
            String zoneText = cols[1].trim();
            String aisle = cols[2].trim();
            // 巷道列留空 = 无巷道
            if (aisle.isEmpty()) aisle = null;
            int row = parseInt(cols[3], 0);
            int col = parseInt(cols[4], 0);
            int layer = parseInt(cols[5], 0);
            String stateText = cols[6].trim();
            // cols[7] 锁定任务、cols[8] 锁前状态 — 导入时不处理（只读属性）
            String trayCode = cols.length > 9 ? cols[9].trim() : "";

            if (code.isEmpty()) {
                error++;
                collectError(errors, "第 " + (i + 1) + " 行库位编码为空");
                continue;
            }

            // 解析区域编码
            String zoneCode = zoneTextToCode.get(zoneText);
            if (zoneCode == null) {
                // 直接传入编码本身试试（用户可能直接导入了编码而非中文）
                if (isValidZoneCode(zoneText)) {
                    zoneCode = zoneText;
                } else {
                    error++;
                    collectError(errors, "第 " + (i + 1) + " 行无法识别区域: " + zoneText);
                    continue;
                }
            }

            // 解析状态
            PositionState state = STATE_TEXT_MAP.get(stateText);
            if (state == null) {
                // 可能是枚举值本身
                try {
                    state = PositionState.valueOf(stateText.toUpperCase());
                } catch (Exception e) {
                    error++;
                    collectError(errors, "第 " + (i + 1) + " 行无法识别状态: " + stateText);
                    continue;
                }
            }

            // P4-3：CSV 里的「锁定」状态一律跳过 —— 与手工新增/修改保持一致，
            // 不允许通过批量导入绕过限制造出无主锁
            if (state == PositionState.LOCKED) {
                skipLocked++;
                continue;
            }

            Position existing = positionService.getPosition(code);
            if (existing != null) {
                if (existing.getState() == PositionState.LOCKED) {
                    skipLocked++;
                    continue; // LOCKED 跳过保护
                }
                // 更新
                positionService.replacePosition(code,
                        new Position(code, zoneCode, state, aisle, row, col, layer));
                if (!trayCode.isEmpty()) {
                    positionService.setPalletCode(code, trayCode);
                }
            } else {
                // 新建
                positionService.addPosition(
                        new Position(code, zoneCode, state, aisle, row, col, layer));
                if (!trayCode.isEmpty()) {
                    positionService.setPalletCode(code, trayCode);
                }
            }
            success++;
        }

        // 批量导入会替换/新建 Position 实例，业务锁需要全量重新挂载
        locationLockService.rebindAll();

        Map<String, Object> result = ok();
        result.put("successCount", success);
        result.put("skipLockedCount", skipLocked);
        result.put("errorCount", error);
        result.put("errors", errors);
        String msg = "导入完成：" + success + " 条成功";
        if (skipLocked > 0) msg += "，" + skipLocked + " 条跳过（锁定）";
        if (error > 0) msg += "，" + error + " 条失败";
        result.put("message", msg);
        return result;
    }

    /** 收集错误详情，最多 MAX_IMPORT_ERRORS 条 */
    private static void collectError(List<String> errors, String msg) {
        if (errors.size() < MAX_IMPORT_ERRORS) {
            errors.add(msg);
        } else if (errors.size() == MAX_IMPORT_ERRORS) {
            errors.add("…… 超出显示上限（" + MAX_IMPORT_ERRORS + " 条），其余已忽略");
        }
    }

    /** 解析 CSV 单行，支持双引号转义 */
    private static String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuote) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuote = false;
                    }
                } else {
                    cur.append(c);
                }
            } else {
                if (c == '"') {
                    inQuote = true;
                } else if (c == ',') {
                    fields.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
        }
        fields.add(cur.toString());
        return fields.toArray(new String[0]);
    }

    private static int parseInt(String s, int def) {
        if (s == null || s.isEmpty()) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
