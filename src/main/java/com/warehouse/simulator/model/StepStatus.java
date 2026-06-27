package com.warehouse.simulator.model;

/**
 * 步骤执行状态
 */
public enum StepStatus {
    PENDING("待执行"),
    EXECUTING("执行中"),
    DONE("已完成"),
    FAILED("执行失败"),
    CANCELLED("已取消");

    private final String desc;

    StepStatus(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}
