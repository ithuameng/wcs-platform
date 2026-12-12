package com.warehouse.wcs.model;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import java.time.LocalDateTime;

/**
 * 蓄单池中的订单
 *
 * WMS 下发的原始订单，尚未编排为 TaskPlan，暂存在蓄单池中等待倒计时结束后编排。
 */
public class PooledOrder {

    private final String taskNo;
    private final String taskType;          // INBOUND / OUTBOUND
    private final TaskSource source;        // 任务来源：WMS（WMS下发）/ SYSTEM（系统内部）
    private final String fromCode;
    private final String toCode;            // 出库预分配目标位（已返回 WMS，出池编排必须死守）
    private final String storageAisleCode;  // 所属通道（巷道），入库=目标存储位巷道，出库=源存储位巷道
    private final int priority;             // 优先级，数值越小越优先（默认 99）
    private final Integer maxHeight;        // 入库最大堆高（仅入库单有值，单位按 WMS 约定）
    private final LocalDateTime createTime; // 入池时间
    private volatile OrderStatus status;    // POOLING / ORCHESTRATING / ORCHESTRATED / FAILED / CANCELLED
    private volatile String failReason;     // 编排失败原因（仅在 status == FAILED 时有值）

    public enum OrderStatus {
        POOLING("蓄单中"),
        ORCHESTRATING("编排中"),
        ORCHESTRATED("已编排"),
        FAILED("编排失败"),
        CANCELLED("已取消");

        private final String desc;
        OrderStatus(String desc) { this.desc = desc; }
        public String getDesc() { return desc; }
    }

    public PooledOrder(String taskNo, String taskType, String fromCode, String toCode,
                       String storageAisleCode, int priority, TaskSource source) {
        this(taskNo, taskType, fromCode, toCode, storageAisleCode, priority,
                LocalDateTime.now(), OrderStatus.POOLING, source, null);
    }

    /** 带最大堆高的构造（入库单在蓄单池路径下保存 maxHeight） */
    public PooledOrder(String taskNo, String taskType, String fromCode, String toCode,
                       String storageAisleCode, int priority, TaskSource source, Integer maxHeight) {
        this(taskNo, taskType, fromCode, toCode, storageAisleCode, priority,
                LocalDateTime.now(), OrderStatus.POOLING, source, maxHeight);
    }

    /**
     * 全参构造（用于从数据库恢复）
     */
    public PooledOrder(String taskNo, String taskType, String fromCode, String toCode,
                       String storageAisleCode, int priority,
                       LocalDateTime createTime, OrderStatus status, TaskSource source, Integer maxHeight) {
        this.taskNo = taskNo;
        this.taskType = taskType;
        this.fromCode = fromCode;
        this.toCode = toCode;
        this.storageAisleCode = storageAisleCode;
        this.priority = priority;
        this.maxHeight = maxHeight;
        this.createTime = createTime;
        this.status = status;
        this.source = source;
    }

    // ---------- Getters ----------

    public String getTaskNo() { return taskNo; }
    public String getTaskType() { return taskType; }
    public TaskSource getSource() { return source; }
    public String getFromCode() { return fromCode; }
    public String getToCode() { return toCode; }
    public String getStorageAisleCode() { return storageAisleCode; }
    public int getPriority() { return priority; }
    public Integer getMaxHeight() { return maxHeight; }
    public LocalDateTime getCreateTime() { return createTime; }
    public OrderStatus getStatus() { return status; }

    public void setStatus(OrderStatus status) { this.status = status; }

    public String getFailReason() { return failReason; }

    public void setFailReason(String failReason) { this.failReason = failReason; }

    /** 方向判断按稳定编码匹配；模型层不依赖运行期注册表状态。 */
    public boolean isInbound() {
        return matchesDirection(DirectionRegistry.INBOUND, "入库");
    }

    public boolean isOutbound() {
        return matchesDirection(DirectionRegistry.OUTBOUND, "出库");
    }

    public boolean isMove() {
        return matchesDirection(DirectionRegistry.MOVE, "移库");
    }

    private boolean matchesDirection(String code, String displayName) {
        if (taskType == null) {
            return false;
        }
        String value = taskType.trim();
        return code.equalsIgnoreCase(value) || displayName.equals(value);
    }

    @Override
    public String toString() {
        return String.format("PooledOrder{task=%s, type=%s, aisle=%s, priority=%d, status=%s}",
                taskNo, taskType, storageAisleCode, priority, status.getDesc());
    }
}
