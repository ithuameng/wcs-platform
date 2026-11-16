package com.warehouse.wcs.model;

/**
 * 步骤执行状态
 *
 * <p>判断状态时请使用枚举上的判定方法（{@link #isExecuting()} 等），不要写
 * {@code status == StepStatus.XXX} 裸比较。这样后续扩展中间态（挂起/阻塞/已补偿）时，
 * 只需修改判定方法内部，所有调用点自动跟随。</p>
 */
public enum StepStatus {
    PENDING("待执行"),
    EXECUTING("执行中"),
    DONE("已完成"),
    FAILED("执行失败"),
    /** 已补偿：失败后货物已通过反向搬运营救到落点（原货位/异常区），事务已闭环 */
    COMPENSATED("已补偿"),
    CANCELLED("已取消");

    private final String desc;

    StepStatus(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /** 待执行（尚未下发 AGV） */
    public boolean isPending() {
        return this == PENDING;
    }

    /** 执行中（已下发 AGV 或已进入执行流程） */
    public boolean isExecuting() {
        return this == EXECUTING;
    }

    /** 成功完成 */
    public boolean isDone() {
        return this == DONE;
    }

    /** 执行失败 */
    public boolean isFailed() {
        return this == FAILED;
    }

    /** 已取消 */
    public boolean isCancelled() {
        return this == CANCELLED;
    }

    /** 已补偿（货物已反向搬运至落点，物理状态已复原或已隔离） */
    public boolean isCompensated() {
        return this == COMPENSATED;
    }

    /**
     * 终态（不再自行流转）。
     *
     * <p>COMPENSATED 是终态：补偿只做一次，失败即降级为人工，绝不自动重试。
     * 因此它不会自行流转回 PENDING/EXECUTING。</p>
     */
    public boolean isTerminal() {
        return this == DONE || this == FAILED || this == COMPENSATED || this == CANCELLED;
    }

    /**
     * 是否允许人工重试。
     *
     * <p>COMPENSATED 不允许重试：货物已被挪走（退回原位或送异常区），
     * 原步骤的 from 位状态已不再成立，重试只会造成状态错乱，
     * 必须由人工新建任务处理。</p>
     */
    public boolean canRetry() {
        return this == FAILED;
    }
}
