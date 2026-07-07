package com.warehouse.simulator.constant;

/**
 * 任务状态枚举 — 替代散落在各处的 "CREATED"/"EXECUTING"/"DONE"/"FAILED"/"CANCELLED" 硬编码字符串。
 */
public enum TaskStatus {
    CREATED,
    EXECUTING,
    DONE,
    FAILED,
    CANCELLED;

    /** 是否为终态（不再变化） */
    public boolean isTerminal() {
        return this == DONE || this == FAILED || this == CANCELLED;
    }
}
