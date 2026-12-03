package com.warehouse.wcs.service.orchestration.graph;

import java.util.Collections;
import java.util.Map;

/**
 * 守卫表达式变量空间（SpEL 求值根对象）。
 *
 * <p>字段名与前端 {@code nodeCatalog.conditionFields} 白名单严格一致，
 * 使守卫条件可直接以属性路径书写，例如：</p>
 *
 * <pre>
 *   direction == 'INBOUND' and target.isStorage
 *   source.state == 'HAS_RACK_GOODS' or hasTargetCode
 *   signals['gate.ng'] == '1'
 * </pre>
 *
 * <p>本类只承载数据，不依赖 {@code OrchestrationContext}；
 * 由 {@code GraphBasedStrategy} 在编排期装配（{@code signals} 为空），
 * 由 {@code RuntimeGuardRuntime} 在运行期装配（含 PLC 信号快照）。</p>
 */
public class GuardVars {

    /** 任务方向：INBOUND / OUTBOUND / REPLENISH / MOVE / 自定义方向码 */
    private final String direction;
    /** 仓储位巷道编码 */
    private final String storageAisleCode;
    /** 任务类型标签（如 "入库" / "余料回库"） */
    private final String taskType;
    /** 任务是否已指定目标位编码 */
    private final boolean hasTargetCode;
    /** 起点位置视图 */
    private final PosRef source;
    /** 目标位置视图 */
    private final PosRef target;
    /** 运行期 PLC 信号值快照：key = {@code "设备码.tag"}；编排期为空映射 */
    private final Map<String, String> signals;

    public GuardVars(String direction, String storageAisleCode, String taskType,
                     boolean hasTargetCode, PosRef source, PosRef target) {
        this(direction, storageAisleCode, taskType, hasTargetCode, source, target, Collections.emptyMap());
    }

    public GuardVars(String direction, String storageAisleCode, String taskType,
                     boolean hasTargetCode, PosRef source, PosRef target,
                     Map<String, String> signals) {
        this.direction = direction;
        this.storageAisleCode = storageAisleCode;
        this.taskType = taskType;
        this.hasTargetCode = hasTargetCode;
        this.source = source;
        this.target = target;
        this.signals = signals == null ? Collections.emptyMap() : signals;
    }

    public String getDirection() { return direction; }
    public String getStorageAisleCode() { return storageAisleCode; }
    public String getTaskType() { return taskType; }
    public boolean isHasTargetCode() { return hasTargetCode; }
    public PosRef getSource() { return source; }
    public PosRef getTarget() { return target; }

    /**
     * 运行期信号值（对应 {@code signals['设备码.tag']} 属性路径）。
     *
     * <p>仅 {@code RUNTIME_GUARD} 在运行期装配（执行到该步时按条件引用的点位快照读取）；
     * 编排期守卫为空映射，键不存在时 SpEL 取值为 null，由 onEvalError 兜底。</p>
     */
    public Map<String, String> getSignals() { return signals; }

    /**
     * 起点/目标位置视图（对应 {@code source.*} / {@code target.*} 属性路径）。
     */
    public static class PosRef {

        /** 库区类型编码：INBOUND_BUFFER / STORAGE / DOCK 等 */
        private final String zoneType;
        /** 库位状态：FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED */
        private final String state;
        /** 是否为空架载货态（state == HAS_RACK_GOODS） */
        private final boolean hasRackGoods;
        /** 是否位于存储区（zoneType == STORAGE） */
        private final boolean storage;

        public PosRef(String zoneType, String state, boolean hasRackGoods, boolean storage) {
            this.zoneType = zoneType;
            this.state = state;
            this.hasRackGoods = hasRackGoods;
            this.storage = storage;
        }

        public String getZoneType() { return zoneType; }
        public String getState() { return state; }
        public boolean isHasRackGoods() { return hasRackGoods; }
        public boolean isStorage() { return storage; }
    }
}
