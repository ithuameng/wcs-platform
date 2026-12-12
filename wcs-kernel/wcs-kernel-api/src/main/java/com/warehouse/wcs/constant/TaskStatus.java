package com.warehouse.wcs.constant;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 任务状态枚举 — 替代散落在各处的 "CREATED"/"EXECUTING"/"DONE"/"FAILED"/"CANCELLED" 硬编码字符串。
 */
public enum TaskStatus {
    CREATED,
    EXECUTING,
    DONE,
    FAILED,
    CANCELLED;

    /** 终态名称列表（供 SQL in / notIn 条件使用，避免重复书写状态字符串） */
    private static final List<String> TERMINAL_NAMES = Collections.unmodifiableList(
            Arrays.stream(values())
                    .filter(TaskStatus::isTerminal)
                    .map(Enum::name)
                    .collect(Collectors.toList()));

    /** 是否为终态（不再变化） */
    public boolean isTerminal() {
        return this == DONE || this == FAILED || this == CANCELLED;
    }

    /** 终态名称列表（供 SQL in / notIn 条件使用） */
    public static List<String> terminalNames() {
        return TERMINAL_NAMES;
    }
}
