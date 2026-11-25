package com.warehouse.wcs.constant;

/**
 * 任务方向描述符 — 方向泛化的最小元数据单元。
 *
 * <p>方向元数据由 t_direction 表维护；本对象是注册表里的不可变快照。
 * P2P / MULTI_POINT 为指定车直连模式（不走策略链与流向规则），不纳入方向注册表。</p>
 */
public final class TaskDirection {

    private final String code;
    private final String displayName;
    private final boolean userCreatable;
    private final boolean apiCreatable;
    private final boolean autoResolvable;
    private final boolean requiresTargetCode;
    private final boolean supportsAutoTarget;
    private final DirectionAisleSource aisleSource;
    private final boolean supportsDirectAisle;
    private final int resolveOrder;
    private final boolean enabled;
    private final String description;

    /** 兼容旧代码的构造器：默认允许 API 建单、不参与蓄单池巷道编排 */
    public TaskDirection(String code, String displayName,
                         boolean userCreatable, boolean wmsResolvable,
                         boolean requiresTargetCode, boolean supportsAutoTarget,
                         int resolveOrder) {
        this(code, displayName, userCreatable, true, wmsResolvable, requiresTargetCode,
                supportsAutoTarget, DirectionAisleSource.NONE, false, resolveOrder, true, "");
    }

    public TaskDirection(String code, String displayName,
                         boolean userCreatable, boolean apiCreatable, boolean autoResolvable,
                         boolean requiresTargetCode, boolean supportsAutoTarget,
                         DirectionAisleSource aisleSource, boolean supportsDirectAisle,
                         int resolveOrder, boolean enabled, String description) {
        if (code == null || code.trim().isEmpty()) {
            throw new IllegalArgumentException("TaskDirection code 不能为空");
        }
        this.code = code.trim().toUpperCase(java.util.Locale.ROOT);
        this.displayName = displayName != null && !displayName.trim().isEmpty() ? displayName : this.code;
        this.userCreatable = userCreatable;
        this.apiCreatable = apiCreatable;
        this.autoResolvable = autoResolvable;
        this.requiresTargetCode = requiresTargetCode;
        this.supportsAutoTarget = supportsAutoTarget;
        this.aisleSource = aisleSource == null ? DirectionAisleSource.NONE : aisleSource;
        this.supportsDirectAisle = supportsDirectAisle;
        this.resolveOrder = resolveOrder;
        this.enabled = enabled;
        this.description = description != null ? description : "";
    }

    public String getCode() { return code; }
    public String getDisplayName() { return displayName; }
    public boolean isUserCreatable() { return userCreatable; }
    public boolean isApiCreatable() { return apiCreatable; }
    public boolean isAutoResolvable() { return autoResolvable; }
    /** 兼容旧调用方：旧 wmsResolvable 现语义为 auto_resolvable */
    public boolean isWmsResolvable() { return autoResolvable; }
    public boolean isRequiresTargetCode() { return requiresTargetCode; }
    public boolean isSupportsAutoTarget() { return supportsAutoTarget; }
    public DirectionAisleSource getAisleSource() { return aisleSource; }
    public boolean isSupportsDirectAisle() { return supportsDirectAisle; }
    public int getResolveOrder() { return resolveOrder; }
    public boolean isEnabled() { return enabled; }
    public String getDescription() { return description; }

    @Override
    public String toString() {
        return code + "(" + displayName + ")";
    }
}
