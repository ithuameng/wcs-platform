package com.warehouse.simulator.model;

/**
 * AGV步骤类型
 * LATENT  - 潜伏AGV（缓存区 ↔ 接驳位）
 * CARRY    - 搬运AGV（接驳位 ↔ 存储区）
 */
public enum StepType {
    LATENT("潜伏AGV"),
    CARRY("搬运AGV");

    private final String desc;

    StepType(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}
