package com.warehouse.wcs.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 库位模型（内存主副本 + 数据库持久化）
 *
 * 核心：CAS 原子锁，保障并发安全（语义等价 UPDATE ... WHERE ...）
 *
 * 状态体系（PositionState）：
 *   FREE (0)          - 空闲无空架
 *   HAS_RACK (1)      - 有空架无货（潜伏AGV可操作）
 *   HAS_RACK_GOODS (2)- 空架有货（搬运AGV可操作）
 *   LOCKED (3)        - 任务锁定中
 *
 * 区域类型（ZoneType）：
 *   INBOUND_BUFFER   - 入库缓存区（入库货物来源/空架落点/腾位目标）
 *   OUTBOUND_BUFFER  - 出库缓存区（出库货物落点/空架来源）
 *   DOCK             - 接驳位（潜伏AGV ↔ 接驳位 ↔ 搬运AGV）
 *   STORAGE          - 存储区（搬运AGV ↔ 存储区），HAS_RACK 默认禁止
 *
 * preLockState 记录锁前状态，供人工强制完成/取消任务时回滚到原始状态。
 */
public class Position {

    private final String positionCode;   // 位置编码，如 "BUFFER_01", "DOCK_01"
    private ZoneType zoneType;            // 所属区域枚举（自定义库区时为 null，请用 zoneCode 判断）
    private String zoneCode;              // 库区原始编码（标准枚举码或自定义码如 "test2"，始终非空）
    /**
     * 所属区域的动态配置快照（t_zone_type），可为空。
     * <p>非空时「区域-状态合法性」以该配置为准（数据库配置优先），为空时回退 {@link ZoneType} 枚举。</p>
     * <p>由 PositionService 在加载库位、增删库位、区域配置变更后整体替换，读侧无需加锁。</p>
     */
    private volatile ZoneTypeConfig zoneConfig;
    private final String aisleCode;       // 巷道编号，如 "A"~"P"
    private final Integer rowNo;          // 排号（沿巷道纵深序号，1-based；缓存区等无排概念的为 null）
    private final Integer columnNo;       // 列号（1=左侧, 2=右侧；缓存区等为 null）
    private final Integer layerNo;        // 层号（1=底层, 2=高层；缓存区等为 null）
    // state / lockedByTask 声明为 volatile：巡检线程会并发读取这两个字段，
    // 普通字段不保证跨线程可见，可能导致巡检读到过期的状态快照。
    private volatile PositionState state; // 当前状态
    private volatile String lockedByTask; // 被哪个 taskNo 锁定（null 表示未锁定）
    private volatile long lockedAt;       // 锁定时间戳（毫秒），调试/监控用

    /** 记录锁前状态，供人工强制完成/取消时回滚到原始状态。 */
    private PositionState preLockState;

    /** 托盘编码（HAS_RACK_GOODS 时记录当前承载的托盘条码，其余状态为 null） */
    private volatile String palletCode;

    /**
     * 业务锁列表（P4-3）：质检扣留 / 人工挂起 / 隔离等长期占有。
     *
     * <p>与 {@link #state} = LOCKED 完全独立：LOCKED 表示"有任务正在用"，
     * 业务锁表示"业务上不允许动"。二者可并存 —— 在途任务照常跑完，
     * 但 {@link #casLock} 会拒绝任何新的任务锁，从而让「库位无业务锁」这条门禁证真正成立。</p>
     *
     * <p>不可变列表：变更时整体替换引用，读侧无需加锁。</p>
     */
    private volatile List<LocationLock> businessLocks = Collections.emptyList();

    /**
     * 重启恢复：直接设置锁信息（不走 CAS），仅在启动时 PositionService 恢复活锁时调用。
     * 用于 AGV 仍在执行中时保留锁状态，防止被其他任务抢占。
     */
    public synchronized void restoreLock(String taskId, PositionState preLockState, long lockedAt) {
        this.state = PositionState.LOCKED;
        this.lockedByTask = taskId;
        this.lockedAt = lockedAt;
        this.preLockState = preLockState;
        logDebug("重启恢复锁: {} → LOCKED, token={}, preLockState={}",
                this.positionCode, taskId, preLockState != null ? preLockState.getDesc() : "null");
    }

    /**
     * 创建库位（旧构造器：ZoneType 枚举版本，保持向后兼容）。
     * zoneCode 自动从枚举提取。
     */
    public Position(String positionCode, ZoneType zoneType, PositionState state,
                    String aisleCode, Integer rowNo, Integer columnNo, Integer layerNo) {
        this.positionCode = positionCode;
        this.zoneType = zoneType;
        this.zoneCode = zoneType != null ? zoneType.getCode() : null;
        this.state = state;
        this.aisleCode = aisleCode;
        this.rowNo = rowNo;
        this.columnNo = columnNo;
        this.layerNo = layerNo;
        this.lockedByTask = null;
        this.preLockState = null;
    }

    /**
     * 创建库位（新构造器：String zoneCode 版本，支持自定义库区如 "test2"）。
     * 内部尝试匹配标准枚举，匹配不到时 zoneType 置为 null，zoneCode 保留原始值。
     */
    public Position(String positionCode, String zoneCode, PositionState state,
                    String aisleCode, Integer rowNo, Integer columnNo, Integer layerNo) {
        this.positionCode = positionCode;
        this.zoneType = ZoneType.tryFromCode(zoneCode);
        this.zoneCode = zoneCode;
        this.state = state;
        this.aisleCode = aisleCode;
        this.rowNo = rowNo;
        this.columnNo = columnNo;
        this.layerNo = layerNo;
        this.lockedByTask = null;
        this.preLockState = null;
    }

    // ==================== 区域-状态合法性判定 ====================

    /**
     * 注入/刷新区域配置快照（由 PositionService 调用）。
     * <p>传入 null 表示无配置，判定回退到 {@link ZoneType} 枚举。</p>
     */
    public void applyZoneConfig(ZoneTypeConfig config) {
        this.zoneConfig = config;
    }

    /** 当前区域配置快照（可能为 null，表示按枚举口径判定） */
    public ZoneTypeConfig getZoneConfig() {
        return zoneConfig;
    }

    /**
     * 是否可对「区域-状态合法性」做出判定：有配置或有枚举。
     * <p>用于区分「明确不允许」与「无法判定（自定义库区）」的调用点，
     * 例如锁状态恢复、强制解锁兜底。</p>
     */
    public boolean isZoneCheckable() {
        return zoneConfig != null || zoneType != null;
    }

    /**
     * 区域-状态合法性判定（统一入口：配置优先、枚举兜底）。
     *
     * <p>供编排期 / 执行期校验使用；无法判定（既无配置又无枚举的自定义库区）时返回
     * {@code false}，采取保守拒绝口径。写入闸门请走 {@link #updateState} 等，
     * 其无法判定时放行以保持既有自定义库区行为。</p>
     *
     * @param state 待判定状态
     */
    public boolean isStateAllowed(PositionState state) {
        if (state == null) return false;
        ZoneTypeConfig cfg = this.zoneConfig;
        if (cfg != null) {
            return cfg.isValidState(state);
        }
        return PositionState.isValidForZone(state, zoneType);
    }

    /**
     * 状态写入闸门：配置优先、枚举兜底，二者皆无（自定义库区）时放行。
     * <p>与 {@link #isStateAllowed} 的差别仅在「无法判定」分支：这里放行，
     * 保持既有写入行为不变，避免自定义库区库位变成"只读"。</p>
     */
    private boolean stateGate(PositionState state) {
        if (state == null) return false;
        ZoneTypeConfig cfg = this.zoneConfig;
        if (cfg != null) {
            return cfg.isValidState(state);
        }
        if (zoneType != null) {
            return PositionState.isValidForZone(state, zoneType);
        }
        return true;
    }

    // ==================== CAS 原子操作 ====================

    /**
     * CAS 原子锁定（可重入）
     * 等效: UPDATE t_position SET state=3, locked_by_task=?
     *       WHERE position_code=? AND state=? AND locked_by_task IS NULL
     *
     * 可重入设计：若已由同一 taskId 锁定（编排阶段预锁），直接返回 true，
     * 避免编排和执行阶段的 token 不一致导致锁定失败。
     *
     * @param expectedState 期望的当前状态
     * @param taskId        锁定者标识（通常为 taskNo）
     * @return true=锁定成功或已被本任务锁定, false=状态已变或被其他任务占用
     */
    public synchronized boolean casLock(PositionState expectedState, String taskId) {
        // 可重入：已被同一任务预锁定（编排阶段锁的）
        // 业务锁判断必须放在可重入之后：库位被任务占用的过程中可能被补打 QC 锁，
        // 此时在途任务继续走完是正确语义，不能因为新增业务锁而让已经在跑的步骤卡死
        if (this.lockedByTask != null && this.lockedByTask.equals(taskId)) {
            logDebug("CAS可重入: 本任务已预锁, token={}", taskId);
            return true;
        }
        List<LocationLock> locks = this.businessLocks;
        if (!locks.isEmpty()) {
            logDebug("CAS锁定失败: 存在业务锁 {}", locks.get(0).brief());
            return false;
        }
        if (this.state == expectedState && this.lockedByTask == null) {
            // 记录锁前状态，供人工强制完成/取消时回滚使用
            this.preLockState = this.state;
            this.state = PositionState.LOCKED;
            this.lockedByTask = taskId;
            this.lockedAt = System.currentTimeMillis();
            logDebug("CAS锁定成功: {} → LOCKED, token={}", preLockState.getDesc(), taskId);
            return true;
        }
        logDebug("CAS锁定失败: 期望={} 实际={} lockedBy={}", expectedState.getDesc(), state.getDesc(), lockedByTask);
        return false;
    }

    /**
     * 释放锁并设置新状态（步骤完成后调用）
     * 等效: UPDATE t_position SET state=?, locked_by_task=NULL
     *       WHERE position_code=? AND locked_by_task=?
     *
     * 增加 zone-state 合法性校验：防止 STORAGE 区被错误置为 HAS_RACK。
     *
     * @param newState       步骤完成后的新状态
     * @param expectedTaskId 必须匹配 lockedByTask 才释放（防止误释放）
     * @return true=释放成功, false=token 不匹配或状态非法
     */
    public synchronized boolean unlockAndSetState(PositionState newState, String expectedTaskId) {
        if (newState == null) {
            logWarn("解锁失败: newState 不能为 null");
            return false;
        }
        if (!stateGate(newState)) {
            logWarn("解锁失败: {} 区域不允许状态 {}", zoneCode, newState.getDesc());
            return false;
        }
        if (this.lockedByTask != null && this.lockedByTask.equals(expectedTaskId)) {
            logDebug("解锁并设置状态: {} → {} (token={})", state.getDesc(), newState.getDesc(), lockedByTask);
            this.lockedByTask = null;
            this.lockedAt = 0;
            this.preLockState = null;
            this.state = newState;
            return true;
        }
        logWarn("解锁失败: lockedBy={} expected={}", lockedByTask, expectedTaskId);
        return false;
    }

    /**
     * 保留锁的同时更新 preLockState（不解锁，不改变 state）。
     * 用于多步任务跨步骤锁保留场景：前一步完成后，TO 位仍需被后续步骤使用，
     * 此时不解锁，而是更新 preLockState 为当前步骤的 afterToState，
     * 保证后续任务取消/回滚时能恢复到正确的状态。
     *
     * @param newPreLockState 新的锁前状态（必须非 null 且对当前区域合法）
     * @param expectedTaskId  必须匹配 lockedByTask 才允许更新
     * @return true=更新成功, false=状态非法或 token 不匹配
     */
    public synchronized boolean updatePreLockState(PositionState newPreLockState, String expectedTaskId) {
        if (this.state != PositionState.LOCKED) {
            logWarn("updatePreLockState失败: 当前状态不是LOCKED (state={})", state.getDesc());
            return false;
        }
        if (this.lockedByTask == null || !this.lockedByTask.equals(expectedTaskId)) {
            logWarn("updatePreLockState失败: token不匹配 lockedBy={} expected={}", lockedByTask, expectedTaskId);
            return false;
        }
        if (newPreLockState == null) {
            logWarn("updatePreLockState失败: newPreLockState 不能为 null");
            return false;
        }
        if (!stateGate(newPreLockState)) {
            logWarn("updatePreLockState失败: {} 区域不允许状态 {}",
                    zoneCode, newPreLockState.getDesc());
            return false;
        }
        logDebug("更新preLockState: {} → {} (token={})",
                preLockState != null ? preLockState.getDesc() : "null",
                newPreLockState.getDesc(), lockedByTask);
        this.preLockState = newPreLockState;
        return true;
    }

    /**
     * 直接更新状态（AGV回调完成时使用，不需要校验lockedBy）
     *
     * 增加 zone-state 合法性校验。
     */
    public synchronized boolean updateState(PositionState newState) {
        if (newState == null) {
            logWarn("更新状态失败: newState 不能为 null，保持原状态 {}", state.getDesc());
            return false;
        }
        if (!stateGate(newState)) {
            logWarn("更新状态失败: {} 区域不允许状态 {}，保持原状态 {}",
                    zoneCode, newState.getDesc(), state.getDesc());
            return false;
        }
        logDebug("直接更新状态: {} → {}", state.getDesc(), newState.getDesc());
        this.lockedByTask = null;
        this.lockedAt = 0;
        this.preLockState = null;
        this.state = newState;
        return true;
    }

    // ---------- 业务锁（P4-3） ----------

    /**
     * 是否存在业务锁（质检扣留 / 人工挂起 / 隔离）。
     *
     * <p>门禁与派单可用性判定都以此为准，不要用 {@code state == LOCKED} 代替：
     * 业务锁的库位状态可能仍是 FREE / HAS_RACK，状态位看不出任何异常。</p>
     */
    public boolean hasBusinessLock() {
        return !businessLocks.isEmpty();
    }

    /** 业务锁列表（不可变，可能为空列表） */
    public List<LocationLock> getBusinessLocks() {
        return businessLocks;
    }

    /**
     * 整体替换业务锁列表（由 LocationLockService 在加锁/解锁后调用）。
     *
     * <p>整体替换而非增删，避免读侧看到中间态；传 null 或空集合即视为"无业务锁"。</p>
     */
    public void setBusinessLocks(List<LocationLock> locks) {
        this.businessLocks = (locks == null || locks.isEmpty())
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(locks));
    }

    /** 业务锁摘要，如 "质检扣留(QC)"；无锁返回 null */
    public String businessLockSummary() {
        List<LocationLock> locks = this.businessLocks;
        if (locks.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (LocationLock lock : locks) {
            if (sb.length() > 0) {
                sb.append('+');
            }
            sb.append(lock.getLockType() != null ? lock.getLockType().getDesc() : "未知锁");
        }
        return sb.toString();
    }

    // ---------- Getter ----------

    public String getPositionCode() { return positionCode; }
    /** @return 标准枚举库区（自定义库区时可能为 null） */
    public ZoneType getZoneType() { return zoneType; }
    /** @deprecated 推荐使用 {@link #setZoneType(String)} 以支持自定义库区 */
    public void setZoneType(ZoneType zoneType) {
        this.zoneType = zoneType;
        if (zoneType != null) this.zoneCode = zoneType.getCode();
    }
    /** 设置库区（支持自定义编码），内部会尝试匹配枚举 */
    public void setZoneType(String zoneCode) {
        this.zoneCode = zoneCode;
        this.zoneType = ZoneType.tryFromCode(zoneCode);
    }
    /** 获取库区原始编码（始终非空，自定义库区如 "test2" 也能直接取到） */
    public String getZoneCode() { return zoneCode; }
    public PositionState getState() { return state; }
    public String getAisleCode() { return aisleCode; }
    public Integer getRowNo() { return rowNo; }
    public Integer getColumnNo() { return columnNo; }
    public Integer getLayerNo() { return layerNo; }
    public String getLockedByTask() { return lockedByTask; }
    public long getLockedAt() { return lockedAt; }
    /** 获取锁前状态（供人工强制完成/取消时回滚使用） */
    public PositionState getPreLockState() { return preLockState; }

    /**
     * 设置锁前状态。
     *
     * <p><b>仅用于「新构造的 Position 放入 positionMap 之前」这一场景</b>：此时对象尚未
     * 对其他线程可见，不存在与 {@link #casLock} / {@link #updateState} 的竞争，因此安全。
     *
     * <p>典型用途：人工通过库位管理把状态直接设为 LOCKED 时，记下锁前状态，
     * 使后续「强制解锁」能恢复到原状态，而不是因 preLockState 为 null 被兜底成 FREE
     * 而丢失货物信息（有货状态 + 托盘码）。
     *
     * <p>运行中的库位请勿调用：正常锁定应由 {@link #casLock} 自动记录，
     * 解锁应由 {@link #updateState} 自动清空。
     */
    public synchronized void setPreLockState(PositionState preLockState) {
        this.preLockState = preLockState;
    }

    /** 设置锁定时间戳（人工锁定场景，使强制解锁日志能显示真实锁定时长） */
    public void setLockedAt(long lockedAt) {
        this.lockedAt = lockedAt;
    }

    /** 获取托盘编码（仅 HAS_RACK_GOODS 时有值） */
    public String getPalletCode() { return palletCode; }
    /** 设置托盘编码 */
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }

    // ==================== SLF4J 日志 ====================

    private static final Logger LOG = LoggerFactory.getLogger(Position.class);

    private void logDebug(String format, Object... args) {
        if (LOG.isDebugEnabled()) {
            LOG.debug("[{}] " + format.replace("{}", "{}"), prependCode(args));
        }
    }

    private void logWarn(String format, Object... args) {
        LOG.warn("[{}] " + format.replace("{}", "{}"), prependCode(args));
    }

    private Object[] prependCode(Object... args) {
        Object[] result = new Object[args.length + 1];
        result[0] = positionCode;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }

    @Override
    public String toString() {
        return String.format("Position{code=%s, area=%s, aisle=%s, row=%s, state=%s, lockedBy=%s, lockedAt=%d}",
                positionCode, zoneCode, aisleCode, rowNo, state.getDesc(), lockedByTask, lockedAt);
    }
}
