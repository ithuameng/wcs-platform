package com.warehouse.wcs.service.position;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.LocationEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.event.ZoneTypeConfigReloadedEvent;
import com.warehouse.wcs.kernel.port.UnownedLockPort;
import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.model.ZoneTypeConfig;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.spi.PositionRollback;
import com.warehouse.wcs.spi.RackModeProvider;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 库位服务（MySQL + 内存混合模式）
 *
 * - 启动时从 t_location 表加载所有库位到 ConcurrentHashMap
 * - CAS 锁操作在内存 Position 对象上完成（高性能并发）
 * - 状态变更同步写回 MySQL
 */
@Service
public class PositionService implements PositionRollback, UnownedLockPort {

    private static final Logger log = LoggerFactory.getLogger(PositionService.class);

    /** 批量删除时单次 DELETE ... IN 的编码数量上限，避免 SQL 过长 */
    private static final int DELETE_BATCH_SIZE = 500;

    private final Map<String, Position> positionMap = new ConcurrentHashMap<>();

    private final LocationMapper locationMapper;
    private final TaskStepMapper taskStepMapper;

    /** 空架模式提供者（可选，无空架场景下由 SceneRouter 注入）
     * 使用 @Lazy 打破循环依赖：positionService → sceneRouter → sceneConfigService → orderPoolService → positionService */
    @Autowired(required = false)
    @Lazy
    private RackModeProvider rackModeProvider;

    /**
     * 无主锁「业务阻塞」登记表（可选）。
     * 仅用于在预锁失败时登记「该无主锁确实挡住了任务编排」，
     * 供 UnownedLockChecker 判定是否需要立即自愈。不参与任何业务逻辑，未装配时静默降级。
     */
    @Autowired(required = false)
    private UnownedLockRegistry unownedLockRegistry;

    /**
     * 区域类型配置（可选注入）。用于给每个 Position 注入区域配置快照，
     * 使 t_zone_type 的 allowedStates 改动即时生效（配置优先、枚举兜底）。
     * 未装配（如单测直接 new）时静默降级为纯枚举口径。
     */
    @Autowired(required = false)
    private ZoneTypeConfigService zoneTypeConfigService;

    public PositionService(LocationMapper locationMapper, TaskStepMapper taskStepMapper) {
        this.locationMapper = locationMapper;
        this.taskStepMapper = taskStepMapper;
    }

    /** 判断当前是否处于无空架模式 */
    private boolean isNoRackMode() {
        return rackModeProvider != null && rackModeProvider.isNoRackMode();
    }

    /** Spring 容器启动时从数据库加载所有库位 */
    @PostConstruct
    public void initPositions() {
        loadFromDatabase();
    }

    /** 重置所有库位：清空内存并重新从数据库加载 */
    public void reset() {
        positionMap.clear();
        loadFromDatabase();
        log.info("库位已从数据库重新加载");
    }

    private void loadFromDatabase() {
        List<LocationEntity> entities = locationMapper.selectList(null);
        if (entities.isEmpty()) {
            log.warn("数据库 t_location 表为空，无库位加载！请先执行 src/main/resources/sql/t_location.sql");
            return;
        }
        for (LocationEntity e : entities) {
            try {
                String zoneCode = e.getZoneType();
                PositionState state = PositionState.valueOf(e.getState());

                // 应用重启后，清除已失效的残留锁。
                // 保留以下情况的锁：
                //   - 步骤 EXECUTING：AGV 仍在执行中
                //   - 步骤 FAILED  ：RCS 下发失败，锁保留等待人工重试
                if (state == PositionState.LOCKED) {
                    String lockedByTask = e.getLockedByTask();
                    boolean isLiveLock = lockedByTask != null && isAgvStillExecuting(lockedByTask, e.getLocationCode());

                    if (isLiveLock) {
                        log.info("保留活锁: {} LOCKED (关联步骤未完成, taskNo={})", e.getLocationCode(), lockedByTask);
                    } else {
                        // 任务已完成或不存在，清除残留锁
                        String preState = e.getPreLockState();
                        state = (preState != null) ? PositionState.valueOf(preState) : PositionState.FREE;
                        log.info("清除残留锁: {} LOCKED → {} (关联步骤已结束)", e.getLocationCode(), state);
                        // 同步清除数据库中的锁信息
                        LocationEntity update = new LocationEntity();
                        update.setState(state.name());
                        update.setLockedByTask(null);
                        update.setLockedAt(0L);
                        update.setPreLockState(null);
                        locationMapper.update(update,
                                new LambdaQueryWrapper<LocationEntity>()
                                        .eq(LocationEntity::getLocationCode, e.getLocationCode()));
                    }
                }

                Position pos = new Position(e.getLocationCode(), zoneCode, state, e.getAisleCode(), e.getRowNo(), e.getColumnNo(), e.getLayerNo(),
                        e.getLaneCode(), e.getStackCode(), e.getDepthIndex());
                // 注入区域配置快照（配置优先于 ZoneType 枚举）
                pos.applyZoneConfig(lookupZoneConfig(zoneCode));

                // 加载托盘编码
                if (e.getPalletCode() != null) {
                    pos.setPalletCode(e.getPalletCode());
                }

                // 保留活锁时，恢复锁状态到 Position 对象
                if (state == PositionState.LOCKED) {
                    String preStateStr = e.getPreLockState();
                    PositionState preLockState = preStateStr != null ? PositionState.valueOf(preStateStr) : null;
                    Long lockedAt = e.getLockedAt();
                    pos.restoreLock(e.getLockedByTask(), preLockState, lockedAt != null ? lockedAt : 0L);
                }

                positionMap.put(e.getLocationCode(), pos);
            } catch (Exception ex) {
                log.error("加载库位失败: {} — {}", e.getLocationCode(), ex.getMessage());
            }
        }
        log.info("库位加载完成，共 {} 个库位", positionMap.size());
    }

    // ==================== 查询方法 ====================

    public Position getPosition(String code) {
        if (code == null) return null;
        return positionMap.get(code);
    }

    public Map<String, Position> getAllPositions() {
        return Collections.unmodifiableMap(positionMap);
    }

    /**
     * 查询区域配置快照；未注入配置服务或编码为空时返回 null（判定回退枚举口径）。
     */
    private ZoneTypeConfig lookupZoneConfig(String zoneCode) {
        return zoneTypeConfigService != null && zoneCode != null
                ? zoneTypeConfigService.getByCode(zoneCode)
                : null;
    }

    /**
     * 刷新所有库位的区域配置快照。
     *
     * <p>使区域管理页对 allowedStates 的改动即时生效（配置优先于 {@link ZoneType} 枚举），
     * 无需重启服务。</p>
     */
    public void refreshZoneConfigs() {
        if (zoneTypeConfigService == null) {
            return;
        }
        int count = 0;
        for (Position pos : positionMap.values()) {
            pos.applyZoneConfig(zoneTypeConfigService.getByCode(pos.getZoneCode()));
            count++;
        }
        log.info("库位区域配置快照已刷新: {} 个库位", count);
    }

    /** 区域类型配置重新加载完成后，联动刷新库位配置快照 */
    @EventListener
    public void onZoneTypeConfigReloaded(ZoneTypeConfigReloadedEvent event) {
        log.info("检测到区域类型配置变更（共 {} 个区域），刷新库位配置快照", event.getZoneCount());
        refreshZoneConfigs();
    }

    /** 添加新库位（内存 + 数据库） */
    public void addPosition(Position pos) {
        if (pos == null) return;
        pos.applyZoneConfig(lookupZoneConfig(pos.getZoneCode()));
        positionMap.put(pos.getPositionCode(), pos);

        LocationEntity entity = new LocationEntity();
        entity.setLocationCode(pos.getPositionCode());
        entity.setZoneType(pos.getZoneCode());
        entity.setAisleCode(pos.getAisleCode());
        entity.setRowNo(pos.getRowNo());
        entity.setColumnNo(pos.getColumnNo());
        entity.setLayerNo(pos.getLayerNo());
        entity.setLaneCode(pos.getLaneCode());
        entity.setStackCode(pos.getStackCode());
        entity.setDepthIndex(pos.getDepthIndex());
        entity.setState(pos.getState().name());
        locationMapper.insert(entity);
    }

    /** 删除库位（内存 + 数据库） */
    public boolean removePosition(String code) {
        Position removed = positionMap.remove(code);
        if (removed != null) {
            locationMapper.delete(
                    new LambdaQueryWrapper<LocationEntity>()
                            .eq(LocationEntity::getLocationCode, code));
            return true;
        }
        return false;
    }

    /**
     * 批量删除库位（内存 + 数据库），返回实际删除数量。
     * <p>调用方需先完成锁定/业务锁校验：这里不做任何拦截。</p>
     */
    public int removePositions(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) return 0;
        List<String> removedCodes = new ArrayList<>();
        for (String code : codes) {
            if (code != null && positionMap.remove(code) != null) {
                removedCodes.add(code);
            }
        }
        // 一次 DELETE ... IN 提交，避免逐条往返；分批防止 SQL 过长
        for (int i = 0; i < removedCodes.size(); i += DELETE_BATCH_SIZE) {
            List<String> batch = removedCodes.subList(i, Math.min(i + DELETE_BATCH_SIZE, removedCodes.size()));
            locationMapper.delete(new LambdaQueryWrapper<LocationEntity>()
                    .in(LocationEntity::getLocationCode, batch));
        }
        return removedCodes.size();
    }

    /**
     * 替换库位（结构性字段在 Position 中为 final，无法原地修改，故删除旧对象、写入新对象）。
     * 同时写回数据库对应记录（按 location_code 匹配）。
     */
    public void replacePosition(String code, Position newPos) {
        if (newPos == null) return;
        newPos.applyZoneConfig(lookupZoneConfig(newPos.getZoneCode()));
        positionMap.put(code, newPos);

        LocationEntity entity = new LocationEntity();
        entity.setZoneType(newPos.getZoneCode());
        entity.setAisleCode(newPos.getAisleCode());
        entity.setRowNo(newPos.getRowNo());
        entity.setColumnNo(newPos.getColumnNo());
        entity.setLayerNo(newPos.getLayerNo());
        entity.setLaneCode(newPos.getLaneCode());
        entity.setStackCode(newPos.getStackCode());
        entity.setDepthIndex(newPos.getDepthIndex());
        entity.setState(newPos.getState().name());
        // 同步锁前状态与锁定时间戳，保证内存对象与数据库一致，
        // 否则重启后 preLockState 丢失，强制解锁会降级为 FREE 而丢货。
        // preLockState 字段为 FieldStrategy.ALWAYS，写 null 同样生效（用于清除旧值）。
        entity.setPreLockState(newPos.getPreLockState() != null ? newPos.getPreLockState().name() : null);
        entity.setLockedAt(newPos.getLockedAt());
        // aisleCode 为 FieldStrategy.NOT_NULL：实体置 null 时 MyBatis-Plus 会跳过该列，
        // 导致「清空巷道（改回无巷道/地堆区）」写不进去、库里残留旧巷道。
        // 故当新值无巷道时，用 wrapper.set 显式写 NULL。
        LambdaUpdateWrapper<LocationEntity> uw = new LambdaUpdateWrapper<LocationEntity>()
                .eq(LocationEntity::getLocationCode, code);
        if (newPos.getAisleCode() == null) {
            uw.set(LocationEntity::getAisleCode, null);
        }
        if (newPos.getLaneCode() == null) {
            uw.set(LocationEntity::getLaneCode, null);
        }
        if (newPos.getStackCode() == null) {
            uw.set(LocationEntity::getStackCode, null);
        }
        if (newPos.getDepthIndex() == null) {
            uw.set(LocationEntity::getDepthIndex, null);
        }
        locationMapper.update(entity, uw);
    }

    public Position findFirstByZoneAndState(ZoneType zone, PositionState state) {
        if (zone == null || state == null) return null;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() == zone
                    && pos.getState() == state
                    && pos.getLockedByTask() == null) {
                return pos;
            }
        }
        return null;
    }

    public Position findAndLock(ZoneType zone, PositionState state, String taskId) {
        return findAndLockExcluding(zone, state, taskId, null);
    }

    public Position findAndLockExcluding(ZoneType zone, PositionState state, String taskId, Set<String> excludes) {
        if (zone == null || state == null) return null;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() != zone) continue;
            if (excludes != null && excludes.contains(pos.getPositionCode())) {
                continue;
            }
            if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                    && pos.getState() == PositionState.LOCKED) {
                continue;
            }
            if (pos.casLock(state, taskId)) {
                // 同步数据库：锁定时写入 locked_by_task / locked_at / state
                syncStateToDb(pos);
                return pos;
            }
        }
        return null;
    }

    public List<Position> findAllByZoneAndState(ZoneType zone, PositionState state) {
        List<Position> result = new ArrayList<>();
        if (zone == null || state == null) return result;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() == zone
                    && pos.getState() == state
                    && pos.getLockedByTask() == null) {
                result.add(pos);
            }
        }
        return result;
    }

    public boolean hasByZoneAndState(ZoneType zone, PositionState state) {
        return findFirstByZoneAndState(zone, state) != null;
    }

    // ==================== 巷道感知查找 ====================

    /** 获取指定库位的巷道编号 */
    public String getAisleCode(String positionCode) {
        if (positionCode == null) return null;
        Position pos = positionMap.get(positionCode);
        return pos != null ? pos.getAisleCode() : null;
    }

    /** 获取所有巷道编号（已排序，去重） */
    public List<String> getAllAisleCodes() {
        return positionMap.values().stream()
                .map(Position::getAisleCode)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    /**
     * 按区域+状态+巷道原子查找并锁定，若 aisleCode 为 null 则不按巷道过滤。
     */
    public Position findAndLock(ZoneType zone, PositionState state, String taskId, String aisleCode) {
        return findAndLockExcluding(zone, state, taskId, null, aisleCode);
    }

    /**
     * 按区域+状态+巷道+排除列表原子查找并锁定。
     */
    public Position findAndLockExcluding(ZoneType zone, PositionState state, String taskId,
                                         Set<String> excludes, String aisleCode) {
        if (zone == null || state == null) return null;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() != zone) continue;
            if (aisleCode != null && !aisleCode.equals(pos.getAisleCode())) continue;
            if (excludes != null && excludes.contains(pos.getPositionCode())) continue;
            if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                    && pos.getState() == PositionState.LOCKED) {
                continue;
            }
            if (pos.casLock(state, taskId)) {
                syncStateToDb(pos);
                return pos;
            }
        }
        return null;
    }

    /**
     * 同巷道按排优先级查找并锁定：优先匹配同排，找不到再找其他排。
     * 适用于接驳位查找场景——优先使用与存储位同一排的接驳位，减少搬运AGV横向移动距离。
     *
     * @param zone      目标区域
     * @param state     期望状态
     * @param taskId    锁定者 token
     * @param aisleCode 必须匹配的巷道（null 则不限制巷道）
     * @param rowNo     优先匹配的排号（null 则不按排过滤，等价于 findAndLock(aisleCode)）
     * @param excludes  排除的库位编码（可为 null）
     * @return 找到并锁定的库位，或 null
     */
    public Position findAndLockByAisleAndRow(ZoneType zone, PositionState state,
                                             String taskId, String aisleCode,
                                             Integer rowNo, Set<String> excludes) {
        if (zone == null || state == null) return null;

        // 第一轮：找同巷道 + 同排
        if (rowNo != null) {
            for (Position pos : positionMap.values()) {
                if (pos.getZoneType() != zone) continue;
                if (aisleCode != null && !aisleCode.equals(pos.getAisleCode())) continue;
                if (!rowNo.equals(pos.getRowNo())) continue;
                if (excludes != null && excludes.contains(pos.getPositionCode())) continue;
                if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                        && pos.getState() == PositionState.LOCKED) continue;
                if (pos.casLock(state, taskId)) {
                    syncStateToDb(pos);
                    return pos;
                }
            }
        }

        // 第二轮：找同巷道 + 其他排（跳过第一轮已尝试的同排）
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() != zone) continue;
            if (aisleCode != null && !aisleCode.equals(pos.getAisleCode())) continue;
            if (rowNo != null && rowNo.equals(pos.getRowNo())) continue;
            if (excludes != null && excludes.contains(pos.getPositionCode())) continue;
            if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                    && pos.getState() == PositionState.LOCKED) continue;
            if (pos.casLock(state, taskId)) {
                syncStateToDb(pos);
                return pos;
            }
        }

        return null;
    }

    /**
     * 同巷道按排优先级查找并锁定（无排除列表的便捷重载）。
     */
    public Position findAndLockByAisleAndRow(ZoneType zone, PositionState state,
                                             String taskId, String aisleCode, Integer rowNo) {
        return findAndLockByAisleAndRow(zone, state, taskId, aisleCode, rowNo, null);
    }

    /**
     * 在指定巷道、指定排中查找并锁定（仅限该排，不做跨排降级）。
     *
     * 与 {@link #findAndLockByAisleAndRow} 不同，此方法仅验证同排行这一轮，
     * 找不到直接返回 null，不尝试搜索同巷道的其他排。
     * 适用于排级接驳位配置模式下，找不到同排接驳位则直接降级策略的场景。
     *
     * @param zone      目标区域
     * @param state     期望状态
     * @param taskId    锁定者 token
     * @param aisleCode 必须匹配的巷道（null 则不限制巷道）
     * @param rowNo     必须匹配的排号（null 则不按排过滤）
     * @param excludes  排除的库位编码（可为 null）
     * @return 找到并锁定的库位，或 null
     */
    public Position findAndLockExactRow(ZoneType zone, PositionState state,
                                        String taskId, String aisleCode,
                                        Integer rowNo, Set<String> excludes) {
        if (zone == null || state == null) return null;

        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() != zone) continue;
            if (aisleCode != null && !aisleCode.equals(pos.getAisleCode())) continue;
            if (rowNo != null && !rowNo.equals(pos.getRowNo())) continue;
            if (excludes != null && excludes.contains(pos.getPositionCode())) continue;
            if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                    && pos.getState() == PositionState.LOCKED) continue;
            if (pos.casLock(state, taskId)) {
                syncStateToDb(pos);
                return pos;
            }
        }
        return null;
    }

    /**
     * 在指定巷道、指定排中查找并锁定（无排除列表的便捷重载）。
     */
    public Position findAndLockExactRow(ZoneType zone, PositionState state,
                                        String taskId, String aisleCode, Integer rowNo) {
        return findAndLockExactRow(zone, state, taskId, aisleCode, rowNo, null);
    }

    /**
     * 在指定的接驳位编码列表中查找满足条件的库位并锁定。
     *
     * 与 {@link #findAndLockByAisleAndRow} 不同，此方法不做巷道/排的扩散搜索，
     * 只在给定的编码列表中按顺序查找第一个满足条件的库位。
     *
     * @param zone            目标区域
     * @param state           期望状态
     * @param taskId          锁定者 token
     * @param designatedCodes 指定接驳位编码集合（不可为空）
     * @return 找到并锁定的库位，或 null
     */
    public Position findAndLockInDesignatedCodes(ZoneType zone, PositionState state,
                                                 String taskId, Set<String> designatedCodes) {
        if (zone == null || state == null || designatedCodes == null || designatedCodes.isEmpty()) {
            return null;
        }

        for (String code : designatedCodes) {
            Position pos = positionMap.get(code);
            if (pos == null) {
                log.warn("指定接驳位编码 {} 在库位表中不存在，跳过", code);
                continue;
            }
            if (pos.getZoneType() != zone) {
                log.warn("指定接驳位 {} 的区域类型为 {}，期望 {}，跳过", code, pos.getZoneType(), zone);
                continue;
            }
            if (pos.getState() != state) {
                // 不是期望状态，检查是否已被自己锁定（重入保护）
                if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                        && pos.getState() == PositionState.LOCKED) {
                    continue;
                }
                continue;
            }
            if (pos.getLockedByTask() != null && pos.getLockedByTask().equals(taskId)
                    && pos.getState() == PositionState.LOCKED) {
                continue;
            }
            if (pos.casLock(state, taskId)) {
                syncStateToDb(pos);
                log.info("指定接驳位命中: {} (区域={}, 状态={})", code, zone.getDesc(), state.name());
                return pos;
            }
        }

        return null;
    }

    /**
     * 在最近巷道中查找满足条件的库位并锁定（双向扩散搜索）。
     *
     * 从 targetAisle 向外双向搜索：先左后右交替，距离相同优先左侧。
     * 示例：targetAisle=C → 搜索顺序: B, D, A, E, ...
     *
     * @param zone        目标区域
     * @param state       期望状态
     * @param targetAisle 目标巷道（该巷道本身不搜索，从邻居开始）
     * @param taskId      锁定者 token
     * @param excludes    排除的库位编码（可为 null）
     * @return 找到并锁定的库位，或 null 如果没有
     */
    public Position findAndLockInNearestAisle(ZoneType zone, PositionState state,
                                              String targetAisle, String taskId,
                                              Set<String> excludes) {
        List<String> aisles = getAllAisleCodes();
        int targetIdx = aisles.indexOf(targetAisle);
        if (targetIdx < 0) return null;

        int maxOffset = Math.max(targetIdx, aisles.size() - 1 - targetIdx);
        for (int offset = 1; offset <= maxOffset; offset++) {
            // 左侧（编号更小的巷道）
            int leftIdx = targetIdx - offset;
            if (leftIdx >= 0) {
                Position found = findAndLockExcluding(zone, state, taskId, excludes, aisles.get(leftIdx));
                if (found != null) {
                    log.info("最近巷道搜索命中: 巷道{} {}={} (目标巷道={}, 偏移=-{})",
                            aisles.get(leftIdx), zone.getDesc(), state.name(), targetAisle, offset);
                    return found;
                }
            }
            // 右侧（编号更大的巷道）
            int rightIdx = targetIdx + offset;
            if (rightIdx < aisles.size()) {
                Position found = findAndLockExcluding(zone, state, taskId, excludes, aisles.get(rightIdx));
                if (found != null) {
                    log.info("最近巷道搜索命中: 巷道{} {}={} (目标巷道={}, 偏移=+{})",
                            aisles.get(rightIdx), zone.getDesc(), state.name(), targetAisle, offset);
                    return found;
                }
            }
        }
        log.info("最近巷道搜索未命中: 所有巷道均无 {}={}", zone.getDesc(), state.name());
        return null;
    }

    /**
     * 在最近巷道中查找满足条件的库位并锁定（无排除列表的便捷重载）。
     */
    public Position findAndLockInNearestAisle(ZoneType zone, PositionState state,
                                              String targetAisle, String taskId) {
        return findAndLockInNearestAisle(zone, state, targetAisle, taskId, null);
    }

    /**
     * 判断指定巷道是否有满足条件的库位（不锁定，只判断存在性）。
     */
    public boolean hasByZoneAndStateAndAisle(ZoneType zone, PositionState state, String aisleCode) {
        if (zone == null || state == null || aisleCode == null) return false;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() == zone
                    && pos.getState() == state
                    && aisleCode.equals(pos.getAisleCode())
                    && pos.getLockedByTask() == null) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按区域+状态查找并锁定，按编码从小到大排序（适用于缓存区等不需要巷道约束的场景）。
     * 编码排序确保每次总是从最小的空闲位开始使用。
     */
    public Position findAndLockByCodeAscending(ZoneType zone, PositionState state,
                                               String taskId, Set<String> excludes) {
        if (zone == null || state == null) return null;
        return positionMap.values().stream()
                .filter(pos -> pos.getZoneType() == zone)
                .filter(pos -> excludes == null || !excludes.contains(pos.getPositionCode()))
                .filter(pos -> !(pos.getLockedByTask() != null
                        && pos.getLockedByTask().equals(taskId)
                        && pos.getState() == PositionState.LOCKED))
                .sorted(Comparator.comparing(Position::getPositionCode))
                .filter(pos -> pos.casLock(state, taskId))
                .findFirst()
                .map(pos -> { syncStateToDb(pos); return pos; })
                .orElse(null);
    }

    /**
     * 按区域+状态查找并锁定，按巷道降序、编码降序排序。
     * 适用于补空架场景：优先从最远巷道取空架，保留近处给正常出库用。
     *
     * 排序规则：先按 aisleCode 降序（Z→A），同巷道内按 positionCode 降序。
     */
    public Position findAndLockByCodeDescending(ZoneType zone, PositionState state,
                                                String taskId, Set<String> excludes) {
        if (zone == null || state == null) return null;
        return positionMap.values().stream()
                .filter(pos -> pos.getZoneType() == zone)
                .filter(pos -> pos.getState() == state)
                .filter(pos -> pos.getLockedByTask() == null)
                .filter(pos -> excludes == null || !excludes.contains(pos.getPositionCode()))
                .sorted(Comparator.comparing(Position::getAisleCode,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Comparator.comparing(Position::getPositionCode).reversed()))
                .filter(pos -> pos.casLock(state, taskId))
                .findFirst()
                .map(pos -> { syncStateToDb(pos); return pos; })
                .orElse(null);
    }

    /**
     * 按区域+状态统计未锁定库位数量（用于自动补空架阈值判断）。
     */
    public int countByZoneAndState(ZoneType zone, PositionState state) {
        if (zone == null || state == null) return 0;
        int count = 0;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() == zone
                    && pos.getState() == state
                    && pos.getLockedByTask() == null) {
                count++;
            }
        }
        return count;
    }

    /**
     * 按区域+状态统计已被任务锁定的库位数量（便于排查"有架但不可用"的场景）。
     */
    public int countLockedByZoneAndState(ZoneType zone, PositionState state) {
        if (zone == null || state == null) return 0;
        int count = 0;
        for (Position pos : positionMap.values()) {
            if (pos.getZoneType() == zone
                    && pos.getState() == state
                    && pos.getLockedByTask() != null) {
                count++;
            }
        }
        return count;
    }

    // ==================== 锁操作（CAS 语义，同步写 DB） ====================

    public boolean lockPosition(String code, PositionState expectedState, String taskId) {
        if (code == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) {
            log.error("库位不存在: {}", code);
            return false;
        }
        boolean ok = pos.casLock(expectedState, taskId);
        if (ok) {
            syncStateToDb(pos);
        } else if (unownedLockRegistry != null && pos.isUnownedLock()) {
            // 预锁失败，且该库位是「LOCKED 但没有持有任务」的无主锁 → 登记为已阻塞业务。
            // 无主锁不可能被任何任务的 casLock 拿到（状态不是期望值、token 也不匹配），
            // 任务回滚同样清不掉它（回滚要求 taskNo.equals(lockedByTask)），
            // 因此登记后交由 UnownedLockChecker 判定是否立即自愈。
            unownedLockRegistry.record(code);
        }
        return ok;
    }

    public boolean unlockPosition(String code, PositionState newState, String taskId) {
        return unlockPosition(code, newState, taskId, false);
    }

    /** 解锁并设置状态；LIFO 链可显式允许 STORAGE 区的 HAS_RACK。 */
    public boolean unlockPosition(String code, PositionState newState, String taskId,
                                  boolean allowLifoStorageRack) {
        if (code == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) return false;
        boolean ok = pos.unlockAndSetState(newState, taskId, allowLifoStorageRack);
        if (ok) {
            syncStateToDb(pos);
        }
        return ok;
    }

    /**
     * 保留锁的同时更新 preLockState（不解锁，不改变 state）。
     * 用于多步任务跨步骤锁保留场景——前一步完成后，TO 位仍被后续步骤需要时调用。
     */
    public boolean updatePreLockState(String code, PositionState newPreLockState, String taskId) {
        return updatePreLockState(code, newPreLockState, taskId, false);
    }

    /** 更新锁前状态；LIFO 链可显式允许 STORAGE 区的 HAS_RACK。 */
    public boolean updatePreLockState(String code, PositionState newPreLockState, String taskId,
                                      boolean allowLifoStorageRack) {
        if (code == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) return false;
        boolean ok = pos.updatePreLockState(newPreLockState, taskId, allowLifoStorageRack);
        if (ok) {
            syncStateToDb(pos);
        }
        return ok;
    }

    public boolean updateState(String code, PositionState newState) {
        return updateState(code, newState, false);
    }

    /**
     * 直接更新状态；LIFO 链可显式允许 STORAGE 区的 HAS_RACK。
     *
     * @return true=状态已更新并落库；false=库位不存在、状态为空或被区域闸门拒绝
     */
    public boolean updateState(String code, PositionState newState, boolean allowLifoStorageRack) {
        if (code == null || newState == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) return false;
        boolean updated = pos.updateState(newState, allowLifoStorageRack);
        if (updated) {
            syncStateToDb(pos);
        }
        return updated;
    }

    /** 更新库位区域类型（String 版本，支持自定义库区如 test2） */
    public boolean updateZoneType(String code, String newZoneCode) {
        if (code == null || newZoneCode == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) return false;
        if (pos.getState() == PositionState.LOCKED) return false;
        // 新区域能否承载当前状态：数据库配置优先，配置缺失时回退枚举
        ZoneTypeConfig newConfig = lookupZoneConfig(newZoneCode);
        if (newConfig != null) {
            if (!newConfig.isValidState(pos.getState())) {
                log.warn("更新区域失败: {} 新区域 {} 不允许当前状态 {}",
                        code, newZoneCode, pos.getState().getDesc());
                return false;
            }
        } else {
            ZoneType newZone = ZoneType.tryFromCode(newZoneCode);
            if (newZone != null && !newZone.isValidState(pos.getState())) {
                log.warn("更新区域失败: {} 新区域 {} 不允许当前状态 {}",
                        code, newZoneCode, pos.getState().getDesc());
                return false;
            }
        }
        pos.setZoneType(newZoneCode);
        pos.applyZoneConfig(newConfig);
        syncStateToDb(pos);
        log.info("库位区域已更新: {} → {}", code, newZoneCode);
        return true;
    }

    /** 更新库位区域类型（人工编辑用，LOCKED 状态下禁止） */
    public boolean updateZoneType(String code, ZoneType newZone) {
        if (code == null || newZone == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null) return false;
        if (pos.getState() == PositionState.LOCKED) return false;
        // 新区域能否承载当前状态：数据库配置优先，配置缺失时回退枚举
        ZoneTypeConfig newConfig = lookupZoneConfig(newZone.getCode());
        boolean allowed = newConfig != null
                ? newConfig.isValidState(pos.getState())
                : newZone.isValidState(pos.getState());
        if (!allowed) {
            log.warn("更新区域失败: {} 新区域 {} 不允许当前状态 {}",
                    code, newZone.getCode(), pos.getState().getDesc());
            return false;
        }
        pos.setZoneType(newZone);
        pos.applyZoneConfig(newConfig);
        syncStateToDb(pos);
        log.info("库位区域已更新: {} → {}", code, newZone.getCode());
        return true;
    }

    /**
     * 回滚指定任务锁定的所有仓位：将 LOCKED 状态恢复到 preLockState。
     * 适用于任务取消时批量释放资源。
     *
     * @param taskNo 任务单号
     * @return 回滚的仓位数量
     */
    public int rollbackPositionsByTaskNo(String taskNo) {
        return rollbackPositionsByTaskNo(taskNo, false);
    }

    /** 回滚任务锁定位；LIFO 链可显式允许 STORAGE 区恢复到 HAS_RACK。 */
    public int rollbackPositionsByTaskNo(String taskNo, boolean allowLifoStorageRack) {
        if (taskNo == null) return 0;
        int count = 0;
        for (Position pos : positionMap.values()) {
            if (pos.getState() == PositionState.LOCKED && taskNo.equals(pos.getLockedByTask())) {
                PositionState preState = pos.getPreLockState();
                if (preState == null) {
                    // 没有 preLockState 记录时降级为 FREE
                    preState = PositionState.FREE;
                    log.warn("回滚仓位 {} 无 preLockState，降级为 FREE", pos.getPositionCode());
                }
                boolean ok = pos.unlockAndSetState(preState, taskNo, allowLifoStorageRack);
                if (ok) {
                    syncStateToDb(pos);
                    count++;
                    log.info("回滚仓位: {} LOCKED → {} (taskNo={})", pos.getPositionCode(), preState.getDesc(), taskNo);
                } else {
                    log.error("回滚仓位失败: {} token 不匹配或状态非法 (期望 taskNo={}, 实际 lockedBy={})",
                            pos.getPositionCode(), taskNo, pos.getLockedByTask());
                }
            }
        }
        log.info("任务 {} 回滚完成: 共回滚 {} 个仓位", taskNo, count);
        return count;
    }

    /**
     * 回滚该任务锁定的所有仓位，但保留指定目标位（蓄单池预分配目标位）的锁。
     * <p>
     * 用于预热跳过等场景：订单回池后仍需保留蓄单池预分配的目标缓存位，
     * 若此处误释放，目标位会被其他任务抢占，导致该订单回池重试时永久编排失败。
     * <p>
     * 仅当 {@code keepCode} 恰好被该任务锁定（LOCKED 且 lockedBy==taskNo）时才保留，
     * 否则不影响其余仓位回滚，与 {@link #rollbackPositionsByTaskNo(String)} 行为一致。
     *
     * @param taskNo   任务号
     * @param keepCode 需保留锁的仓位编码（通常为预分配目标位）；为 null 时等价于全量回滚
     * @return 实际回滚的仓位数量
     */
    public int rollbackPositionsByTaskNoKeep(String taskNo, String keepCode) {
        if (taskNo == null) return 0;
        int count = 0;
        for (Position pos : positionMap.values()) {
            if (pos.getState() == PositionState.LOCKED && taskNo.equals(pos.getLockedByTask())) {
                // 预分配目标位：保留锁，留给订单回池后的后续重试
                if (keepCode != null && keepCode.equals(pos.getPositionCode())) {
                    log.info("保留预分配目标位锁: {} (taskNo={})", pos.getPositionCode(), taskNo);
                    continue;
                }
                PositionState preState = pos.getPreLockState();
                if (preState == null) {
                    preState = PositionState.FREE;
                    log.warn("回滚仓位 {} 无 preLockState，降级为 FREE", pos.getPositionCode());
                }
                boolean ok = pos.unlockAndSetState(preState, taskNo);
                if (ok) {
                    syncStateToDb(pos);
                    count++;
                    log.info("回滚仓位: {} LOCKED → {} (taskNo={})", pos.getPositionCode(), preState.getDesc(), taskNo);
                } else {
                    log.error("回滚仓位失败: {} token 不匹配或状态非法 (期望 taskNo={}, 实际 lockedBy={})",
                            pos.getPositionCode(), taskNo, pos.getLockedByTask());
                }
            }
        }
        log.info("任务 {} 回滚完成(保留目标位 {}): 共回滚 {} 个仓位", taskNo, keepCode, count);
        return count;
    }

    /**
     * 强制解锁：将 LOCKED 库位恢复到锁前状态并清除锁信息。
     * 适用于人工干预场景，绕过 CAS token 校验直接复位。
     *
     * <p>恢复目标优先取 {@code preLockState}（锁前状态）：
     * <ul>
     *   <li>正常任务锁：由 casLock 写入，最准确</li>
     *   <li>人工设为 LOCKED：由 LocationManageService 写入（见 updateLocation）</li>
     * </ul>
     * 若为 null，或在当前库区不合法（例如同时改过库区，而 OUTBOUND_RACK_BUFFER 不允许 FREE），
     * 则按库区默认状态兜底，避免写入非法状态。
     *
     * @param code 库位编码
     * @return true=解锁成功, false=库位不存在或未锁定
     */
    public boolean forceUnlock(String code) {
        if (code == null) return false;
        Position pos = positionMap.get(code);
        if (pos == null || pos.getState() != PositionState.LOCKED) return false;

        // 先取锁信息用于日志：下面 updateState 会清空 lockedByTask / lockedAt
        String lockedBy = pos.getLockedByTask();
        long lockedMs = pos.getLockedAt() > 0 ? System.currentTimeMillis() - pos.getLockedAt() : 0;

        // 用 preLockState 恢复锁前状态；preLockState 为 null 或在当前库区非法时按库区兜底。
        // 人工把库位设为 LOCKED 时会记录 preLockState，但若同时改了库区，
        // 锁前状态可能在新库区不被允许（如 OUTBOUND_RACK_BUFFER 不允许 FREE），
        // 直接恢复会写入非法状态，故此处做合法性校验。
        PositionState restoreState = pos.getPreLockState();
        ZoneType zone = pos.getZoneType();
        // 可判定（有配置或有枚举）时才按区域闸门拒绝，保留既有"自定义库区跳过校验"的行为
        if (restoreState != null && pos.isZoneCheckable() && !pos.isStateAllowed(restoreState)) {
            log.warn("强制解锁 {} 的锁前状态 {} 在当前库区 {} 不合法，按库区默认状态兜底",
                    code, restoreState.getDesc(), pos.getZoneCode());
            restoreState = null;
        }
        if (restoreState == null) {
            // 出库空架缓存区固定空架，不允许 FREE
            restoreState = (zone == ZoneType.OUTBOUND_RACK_BUFFER)
                    ? PositionState.HAS_RACK : PositionState.FREE;
        }

        // 释放锁并恢复到锁前状态（updateState 内部会清空 lockedByTask/lockedAt/preLockState）
        pos.updateState(restoreState);
        syncStateToDb(pos);
        log.info("强制解锁: {} LOCKED → {} (原锁定者={}, 锁定时长={}ms)",
                code, restoreState.getDesc(), lockedBy, lockedMs);
        return true;
    }

    /**
     * 批量强制解锁：将所有 LOCKED 库位恢复到 FREE 状态。
     * 适用于人工批量清理残留锁。
     *
     * @return 解锁成功的库位数量
     */
    public int forceUnlockAll() {
        int count = 0;
        for (Position pos : positionMap.values()) {
            if (pos.getState() == PositionState.LOCKED) {
                pos.updateState(PositionState.FREE);
                syncStateToDb(pos);
                count++;
            }
        }
        log.info("批量强制解锁完成: 共解锁 {} 个库位", count);
        return count;
    }

    // ==================== 无主锁巡检支持 ====================

    /**
     * 扫描所有「无主锁」：state = LOCKED，但没有任何任务持有它（lockedByTask = null）。
     *
     * <p>正常业务路径下 LOCKED 必然伴随 lockedByTask（casLock / restoreLock 都会写 token），
     * 因此 LOCKED + lockedByTask=null 属于数据不自洽的异常态。典型成因是库位管理
     * 把状态直接改成了 LOCKED —— replacePosition 只写 state，不会写 locked_by_task。
     *
     * <p>无主锁的危害：任何任务的 casLock 都拿不到它，任务回滚也清不掉它
     * （回滚要求 taskNo.equals(lockedByTask)），会静默卡死编排直到人工干预。
     *
     * @return 无主锁库位列表（没有时返回空列表）
     */
    public List<Position> findUnownedLocks() {
        List<Position> result = new ArrayList<>();
        for (Position pos : positionMap.values()) {
            // 先用 volatile 读做无锁快速过滤：绝大多数库位不是 LOCKED，
            // 只有命中的才进入 synchronized 的 isUnownedLock()，
            // 避免高频调用（控制面板轮询）时对每个库位都争抢一次对象锁。
            if (pos.getState() != PositionState.LOCKED) {
                continue;
            }
            if (pos.isUnownedLock()) {
                result.add(pos);
            }
        }
        return result;
    }

    /**
     * 将单个无主锁恢复到合理状态（供 UnownedLockChecker 巡检自愈调用）。
     *
     * <p>目标状态推断优先级，每一步都需通过区域合法性校验：
     * <ol>
     *   <li>preLockState —— 最准确，但无主锁场景下通常为 null</li>
     *   <li>有托盘码 → HAS_RACK_GOODS（有托盘即代表有货）</li>
     *   <li>按区域默认：OUTBOUND_RACK_BUFFER → HAS_RACK（该区不允许 FREE），其余 → FREE</li>
     * </ol>
     * 自定义库区（zoneType = null）无法校验目标状态合法性，一律拒绝自动恢复，交人工处理，
     * 避免把「有货」的库位错误降级成 FREE 而丢失货物信息。
     *
     * @param code 库位编码
     * @return 恢复结果（不会为 null）
     */
    public UnownedLockRecoverResult recoverUnownedLock(String code) {
        if (code == null) {
            return UnownedLockRecoverResult.skip(code, "库位编码为空");
        }
        Position pos = positionMap.get(code);
        if (pos == null) {
            return UnownedLockRecoverResult.skip(code, "库位不存在");
        }
        // isUnownedLock() 内部 synchronized，与 casLock 互斥，
        // 保证不会误恢复一个「正在被正常锁定」的库位
        if (!pos.isUnownedLock()) {
            return UnownedLockRecoverResult.skip(code, "当前不是无主锁（已被任务持有或已解锁）");
        }

        ZoneType zone = pos.getZoneType();
        if (zone == null) {
            return UnownedLockRecoverResult.skip(code,
                    "自定义库区(" + pos.getZoneCode() + ")无法校验目标状态合法性，需人工处理");
        }

        PositionState target = resolveUnownedRecoverState(pos, zone);
        if (target == null || !pos.isStateAllowed(target)) {
            return UnownedLockRecoverResult.skip(code, "无法确定合法的恢复状态");
        }

        // updateState 为 synchronized，内部会清空 lockedByTask / lockedAt / preLockState 并打日志
        pos.updateState(target);
        syncStateToDb(pos);
        if (unownedLockRegistry != null) {
            unownedLockRegistry.clear(code);
        }

        log.warn("无主锁已恢复: {} LOCKED → {} (区域={}, 托盘={})",
                code, target.getDesc(), zone.getCode(), pos.getPalletCode());
        return UnownedLockRecoverResult.recovered(code, target);
    }

    /** 推断无主锁应恢复到的目标状态（调用方仍需做区域合法性校验） */
    private PositionState resolveUnownedRecoverState(Position pos, ZoneType zone) {
        PositionState pre = pos.getPreLockState();
        if (pre != null && pos.isStateAllowed(pre)) {
            return pre;
        }
        if (pos.getPalletCode() != null && pos.isStateAllowed(PositionState.HAS_RACK_GOODS)) {
            return PositionState.HAS_RACK_GOODS;
        }
        // 出库空架缓存区固定空架，不允许 FREE
        if (zone == ZoneType.OUTBOUND_RACK_BUFFER) {
            return PositionState.HAS_RACK;
        }
        return PositionState.FREE;
    }

    /**
     * 初始化所有库位：清除锁信息和托盘码，根据区域类型设置初始状态。
     * <ul>
     *   <li>OUTBOUND_RACK_BUFFER → HAS_RACK（出库空架缓存区固定为空架）</li>
     *   <li>其余区域 → FREE</li>
     * </ul>
     * 适用于 GUI 手动重置场景，会同步写回数据库。
     *
     * @return 重置的库位数量
     */
    public int initializeAllPositions() {
        int count = 0;
        int rackBufferCount = 0;
        for (Position pos : positionMap.values()) {
            pos.setPalletCode(null);
            if (pos.getZoneType() == ZoneType.OUTBOUND_RACK_BUFFER) {
                pos.updateState(PositionState.HAS_RACK);
                rackBufferCount++;
            } else {
                pos.updateState(PositionState.FREE);
            }
            syncStateToDb(pos);
            count++;
        }
        log.info("库位初始化完成: 共 {} 个库位已重置，其中出库空架缓存区 {} 个重置为 HAS_RACK，其余重置为 FREE",
                count, rackBufferCount);
        return count;
    }

    // ==================== WMS 绑定/解绑 ====================

    /**
     * 空架绑定仓位：FREE → HAS_RACK
     * <p>无空架模式下此方法不可用，应使用 bindPallet 直接绑定托盘。
     * @return 绑定后的 Position，或 null（仓位不存在/状态不是 FREE/无空架模式）
     */
    public Position bindRack(String positionCode) {
        if (isNoRackMode()) {
            log.warn("绑定空架失败: 当前仓库处于无空架模式，请使用 bindPallet 直接绑定托盘: {}", positionCode);
            return null;
        }
        Position pos = getPosition(positionCode);
        if (pos == null) {
            log.warn("绑定空架失败: 仓位 {} 不存在", positionCode);
            return null;
        }
        if (pos.getState() != PositionState.FREE) {
            log.warn("绑定空架失败: 仓位 {} 当前状态={}, 期望=FREE", positionCode, pos.getState().getDesc());
            return null;
        }
        if (!pos.updateState(PositionState.HAS_RACK)) {
            log.warn("绑定空架失败: 仓位 {} 所属区域 {} 不允许状态 HAS_RACK",
                    positionCode, pos.getZoneCode());
            return null;
        }
        syncStateToDb(pos);
        log.info("空架绑定成功: {} FREE → HAS_RACK", positionCode);
        return pos;
    }

    /**
     * 托盘绑定（支持无空架模式）
     * <p>无空架模式（NO_DOCK/SKIP）：FREE → HAS_RACK_GOODS
     * <p>标准模式：HAS_RACK → HAS_RACK_GOODS
     * @param palletCode 托盘条码（不可为空）
     * @return 绑定后的 Position，或 null
     */
    public Position bindPallet(String positionCode, String palletCode) {
        Position pos = getPosition(positionCode);
        if (pos == null) {
            log.warn("绑定托盘失败: 仓位 {} 不存在", positionCode);
            return null;
        }
        if (palletCode == null || palletCode.isEmpty()) {
            log.warn("绑定托盘失败: palletCode 不能为空");
            return null;
        }

        if (isNoRackMode()) {
            // 无空架模式：FREE → HAS_RACK_GOODS
            if (pos.getState() != PositionState.FREE) {
                log.warn("绑定托盘失败(无空架模式): 仓位 {} 当前状态={}, 期望=FREE",
                        positionCode, pos.getState().getDesc());
                return null;
            }
        } else {
            // 标准模式：HAS_RACK → HAS_RACK_GOODS
            if (pos.getState() != PositionState.HAS_RACK) {
                log.warn("绑定托盘失败: 仓位 {} 当前状态={}, 期望=HAS_RACK",
                        positionCode, pos.getState().getDesc());
                return null;
            }
        }

        if (!pos.updateState(PositionState.HAS_RACK_GOODS)) {
            log.warn("绑定托盘失败: 仓位 {} 所属区域 {} 不允许状态 HAS_RACK_GOODS",
                    positionCode, pos.getZoneCode());
            return null;
        }
        pos.setPalletCode(palletCode);
        syncStateToDb(pos);
        log.info("托盘绑定成功: {} {} → HAS_RACK_GOODS, pallet={}",
                positionCode, isNoRackMode() ? "FREE" : "HAS_RACK", palletCode);
        return pos;
    }

    /**
     * 托盘解绑（支持无空架模式）
     * <p>无空架模式（NO_DOCK/SKIP）：HAS_RACK_GOODS → FREE
     * <p>标准模式：HAS_RACK_GOODS → HAS_RACK
     * @param palletCode 托盘条码（校验是否匹配，不匹配则拒绝）
     * @return 解绑后的 Position，或 null
     */
    public Position unbindPallet(String positionCode, String palletCode) {
        Position pos = getPosition(positionCode);
        if (pos == null) {
            log.warn("解绑托盘失败: 仓位 {} 不存在", positionCode);
            return null;
        }
        if (pos.getState() != PositionState.HAS_RACK_GOODS) {
            log.warn("解绑托盘失败: 仓位 {} 当前状态={}, 期望=HAS_RACK_GOODS", positionCode, pos.getState().getDesc());
            return null;
        }
        if (palletCode != null && !palletCode.isEmpty() && !palletCode.equals(pos.getPalletCode())) {
            log.warn("解绑托盘失败: 仓位 {} 托盘不匹配 期望={} 实际={}", positionCode, palletCode, pos.getPalletCode());
            return null;
        }

        PositionState targetState = isNoRackMode() ? PositionState.FREE : PositionState.HAS_RACK;
        if (!pos.updateState(targetState)) {
            log.warn("解绑托盘失败: 仓位 {} 所属区域 {} 不允许状态 {}",
                    positionCode, pos.getZoneCode(), targetState.getDesc());
            return null;
        }
        pos.setPalletCode(null);
        syncStateToDb(pos);
        log.info("托盘解绑成功: {} HAS_RACK_GOODS → {}, pallet={}",
                positionCode, targetState.name(), palletCode);
        return pos;
    }

    /**
     * 空架解绑仓位：HAS_RACK → FREE（仅当上面没有托盘时允许）
     * <p>无空架模式下此方法不可用。
     * @return 解绑后的 Position，或 null
     */
    public Position unbindRack(String positionCode) {
        if (isNoRackMode()) {
            log.warn("解绑空架失败: 当前仓库处于无空架模式，请使用 unbindPallet 直接解绑托盘: {}", positionCode);
            return null;
        }
        Position pos = getPosition(positionCode);
        if (pos == null) {
            log.warn("解绑空架失败: 仓位 {} 不存在", positionCode);
            return null;
        }
        if (pos.getState() != PositionState.HAS_RACK) {
            log.warn("解绑空架失败: 仓位 {} 当前状态={}, 期望=HAS_RACK", positionCode, pos.getState().getDesc());
            return null;
        }
        if (!pos.updateState(PositionState.FREE)) {
            log.warn("解绑空架失败: 仓位 {} 所属区域 {} 不允许状态 FREE",
                    positionCode, pos.getZoneCode());
            return null;
        }
        syncStateToDb(pos);
        log.info("空架解绑成功: {} HAS_RACK → FREE", positionCode);
        return pos;
    }

    /**
     * 更新仓位的托盘编码并同步到 DB（用于步骤完成时托盘码转移）
     *
     * <p>这是"库位↔载具"绑定的唯一写入口。</p>
     */
    public void setPalletCode(String positionCode, String palletCode) {
        Position pos = getPosition(positionCode);
        if (pos != null) {
            pos.setPalletCode(palletCode);
            syncStateToDb(pos);
        }
    }

    // ==================== 调试输出 ====================

    public void printAllPositions() {
        StringBuilder sb = new StringBuilder("\n========== 当前库位状态 ==========\n");
        for (ZoneType zone : ZoneType.values()) {
            sb.append("--- ").append(zone.getDesc()).append("(").append(zone.getCode()).append(") ---\n");
            for (Position pos : positionMap.values()) {
                if (pos.getZoneType() == zone) {
                    sb.append("  ").append(pos).append("\n");
                }
            }
        }
        sb.append("===================================\n");
        log.info(sb.toString());
    }

    public void printStats() {
        StringBuilder sb = new StringBuilder("\n========== 区域状态统计 ==========\n");
        for (ZoneType zone : ZoneType.values()) {
            Map<PositionState, Integer> counts = new LinkedHashMap<>();
            for (PositionState s : PositionState.values()) counts.put(s, 0);
            for (Position pos : positionMap.values()) {
                if (pos.getZoneType() == zone) {
                    counts.merge(pos.getState(), 1, Integer::sum);
                }
            }
            sb.append("  ").append(zone.getDesc()).append(": ");
            counts.forEach((s, c) -> {
                if (c > 0) sb.append(s.name()).append("=").append(c).append(" ");
            });
            sb.append("\n");
        }
        sb.append("===================================\n");
        log.info(sb.toString());
    }

    // ==================== 启动恢复辅助 ====================

    /**
     * 判断锁是否为"活锁"——关联步骤尚未完成，锁应保留。
     *
     * 查询 t_task_step 表，满足以下任一条件即保留锁：
     *   - status = 'EXECUTING'（AGV 仍在执行中）
     *   - status = 'PENDING'  （CAS 已锁定但 AGV 指令未下发/等待重试）
     *   - status = 'FAILED'   （RCS 下发失败，锁保留等待人工重试）
     *   - 且 taskNo / positionCode 匹配
     *
     * 只有步骤状态为 DONE 时，对应的锁才允许清除。
     */
    private boolean isAgvStillExecuting(String taskNo, String positionCode) {
        try {
            long count = taskStepMapper.selectCount(
                    new LambdaQueryWrapper<TaskStepEntity>()
                            .eq(TaskStepEntity::getTaskNo, taskNo)
                            .in(TaskStepEntity::getStatus, "EXECUTING", "PENDING", "FAILED")
                            .and(wrapper -> wrapper
                                    .eq(TaskStepEntity::getFromPosition, positionCode)
                                    .or()
                                    .eq(TaskStepEntity::getToPosition, positionCode))
            );
            return count > 0;
        } catch (Exception e) {
            log.error("查询活锁状态失败 taskNo={} positionCode={}: {}", taskNo, positionCode, e.getMessage());
            return false; // 出错时保守处理，清除锁
        }
    }

    // ==================== 数据库同步 ====================

    /**
     * 将内存 Position 的锁状态同步到数据库（含重试机制）
     * <p>
     * 重试策略：最多 3 次，间隔 100ms / 300ms / 500ms。
     * 全部失败后内存与 DB 出现不一致，记录 ERROR 并递增失败计数器，
     * 供外部监控（如 Prometheus / 日志告警）发现后触发人工核查或重启恢复。
     */
    private static final int DB_SYNC_MAX_RETRIES = 3;
    private static final long[] DB_SYNC_BACKOFF_MS = {100, 300, 500};

    private void syncStateToDb(Position pos) {
        Exception lastEx = null;
        for (int attempt = 1; attempt <= DB_SYNC_MAX_RETRIES; attempt++) {
            try {
                LocationEntity entity = new LocationEntity();
                entity.setState(pos.getState().name());
                entity.setZoneType(pos.getZoneCode());
                entity.setLockedByTask(pos.getLockedByTask());
                entity.setLockedAt(pos.getLockedAt());
                entity.setPreLockState(pos.getPreLockState() != null ? pos.getPreLockState().name() : null);
                entity.setPalletCode(pos.getPalletCode());

                locationMapper.update(entity,
                        new LambdaQueryWrapper<LocationEntity>()
                                .eq(LocationEntity::getLocationCode, pos.getPositionCode()));
                return; // 成功，直接返回
            } catch (Exception e) {
                lastEx = e;
                if (attempt < DB_SYNC_MAX_RETRIES) {
                    try {
                        Thread.sleep(DB_SYNC_BACKOFF_MS[attempt - 1]);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break; // 线程被中断，不再重试
                    }
                }
            }
        }
        // 所有重试均失败 → 告警升级（error 日志）
        log.error("[DB双写不一致] 仓位 {} 同步失败（已重试{}次）: state={}, lockedBy={}, lockedAt={}, pallet={}, preLockState={} — {}",
                pos.getPositionCode(), DB_SYNC_MAX_RETRIES,
                pos.getState(), pos.getLockedByTask(), pos.getLockedAt(),
                pos.getPalletCode(), pos.getPreLockState(),
                lastEx != null ? lastEx.getMessage() : "unknown");
    }
}
