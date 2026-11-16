package com.warehouse.wcs.model;

/**
 * 步骤失败补偿模式（场景级配置）
 *
 * <p>WCS 搬运是不可逆物理动作，不存在真正的回滚，只能执行反向搬运。
 * 本配置决定"步骤失败且货物仍在车上时，由谁来决定去向"。</p>
 *
 * <ul>
 *   <li>{@link #NONE} — 不补偿：维持原有行为，失败即回传 WMS，货物留在车上等人工处理</li>
 *   <li>{@link #AUTO} — 自动补偿：失败后立即下发反向搬运，补偿结果决定回传时机</li>
 *   <li>{@link #MANUAL} — 人工补偿：失败后挂起，由人工在面板选择去向后再下发</li>
 * </ul>
 */
public enum CompensationMode {

    /** 不补偿（默认，保持历史行为完全不变） */
    NONE("不补偿"),

    /** 自动补偿：失败即自动下发反向搬运 */
    AUTO("自动补偿"),

    /** 人工补偿：失败后等待人工决策 */
    MANUAL("人工补偿");

    private final String desc;

    CompensationMode(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /** 是否启用补偿流程（自动或人工） */
    public boolean isEnabled() {
        return this != NONE;
    }

    /** 是否自动发起补偿 */
    public boolean isAuto() {
        return this == AUTO;
    }

    /** 是否等待人工决策 */
    public boolean isManual() {
        return this == MANUAL;
    }

    /** 安全解析，空值/非法值兜底到 NONE（保证历史配置零影响） */
    public static CompensationMode fromOrDefault(String value) {
        if (value != null) {
            for (CompensationMode m : values()) {
                if (m.name().equalsIgnoreCase(value.trim())) {
                    return m;
                }
            }
        }
        return NONE;
    }
}
