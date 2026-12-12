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
    /**
     * 已阻塞：下发前门禁不通过（设备离线/库位被他人占用/存在未关闭异常单）。
     * 属于"暂时不能发"而非失败，不消耗重试次数、不落异常单，条件恢复后自动放行。
     */
    BLOCKED("已阻塞"),
    /** 已挂起：超时或人工暂停，等介入，不自动流转 */
    SUSPENDED("已挂起"),
    EXECUTING("执行中"),
    DONE("已完成"),
    FAILED("执行失败"),
    /** 已补偿：失败后货物已通过反向搬运营救到落点（原货位/异常区），事务已闭环 */
    COMPENSATED("已补偿"),
    CANCELLED("已取消"),
    /** 已跳过：运行期分支未选中该步骤，未产生任何物理动作，不参与推进等待（S5） */
    SKIPPED("已跳过");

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

    /** 已被门禁阻塞（等待条件恢复） */
    public boolean isBlocked() {
        return this == BLOCKED;
    }

    /** 已挂起（等人工/外部事件） */
    public boolean isSuspended() {
        return this == SUSPENDED;
    }

    /**
     * 是否可下发 AGV。
     *
     * <p>只有 PENDING 可发；BLOCKED/SUSPENDED 必须先被显式放行回 PENDING，
     * 避免"门禁刚拒绝、重扫线程又立刻下发"的竞争。</p>
     */
    public boolean isDispatchable() {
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
        return this == DONE || this == FAILED || this == COMPENSATED || this == CANCELLED || this == SKIPPED;
    }

    /**
     * 是否允许人工重试。
     *
     * <p>SUSPENDED 也允许：超时挂起后车可能真的没动（重发是唯一出路），
     * 也可能只是回调迟到（此时回调仍会把它推到 DONE）。重试会用新 stepId 重投，
     * 旧 batchNumber 的回调自然找不到目标而被丢弃，不会双重完成。</p>
     *
     * <p>COMPENSATED 不允许重试：货物已被挪走（退回原位或送异常区），
     * 原步骤的 from 位状态已不再成立，重试只会造成状态错乱，
     * 必须由人工新建任务处理。</p>
     */
    public boolean canRetry() {
        return this == FAILED || this == SUSPENDED;
    }
}
