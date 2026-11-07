package com.warehouse.wcs.constant;

/**
 * 任务方向描述符 — 方向泛化注册表的最小元数据单元。
 *
 * <p>方向不再依赖 {@link TaskType} 枚举硬编码：新增方向 = 注册一个 TaskDirection
 * （{@link DirectionRegistry#register}）+ 提供对应的编排实现，其余分发点
 * （流向规则查表、WMS 流向判定、手工建单入口、蓄单池编排）全部由注册表驱动。</p>
 *
 * <p>内置四个方向（入库/出库/补空架/移库）见 {@link DirectionRegistry}；
 * P2P / MULTI_POINT 为指定车直连模式（不走策略链与流向规则），不纳入方向注册表。</p>
 */
public final class TaskDirection {

    /** 方向编码（全大写，作为 taskFlowRules 顶级键与 TaskPlan.taskType 的规范值） */
    private final String code;
    /** 展示名（如"入库"），兼容历史数据中存储中文名的场景 */
    private final String displayName;
    /** 是否允许运营端手工建单（OpsTaskController /api/ops/task/create） */
    private final boolean userCreatable;
    /** 是否参与 WMS 流向自动判定（WmsTaskTypeResolver） */
    private final boolean wmsResolvable;
    /** 手工建单时是否必须提供 toCode（入库/移库必填，出库可自动分配） */
    private final boolean requiresTargetCode;
    /** toCode 为空时是否支持自动分配目标位（WMS 出库语义） */
    private final boolean supportsAutoTarget;
    /** WMS 流向判定优先级，数值小者先匹配 */
    private final int resolveOrder;

    public TaskDirection(String code, String displayName,
                         boolean userCreatable, boolean wmsResolvable,
                         boolean requiresTargetCode, boolean supportsAutoTarget,
                         int resolveOrder) {
        if (code == null || code.trim().isEmpty()) {
            throw new IllegalArgumentException("TaskDirection code 不能为空");
        }
        this.code = code.trim().toUpperCase(java.util.Locale.ROOT);
        this.displayName = displayName != null ? displayName : this.code;
        this.userCreatable = userCreatable;
        this.wmsResolvable = wmsResolvable;
        this.requiresTargetCode = requiresTargetCode;
        this.supportsAutoTarget = supportsAutoTarget;
        this.resolveOrder = resolveOrder;
    }

    public String getCode() { return code; }

    public String getDisplayName() { return displayName; }

    public boolean isUserCreatable() { return userCreatable; }

    public boolean isWmsResolvable() { return wmsResolvable; }

    public boolean isRequiresTargetCode() { return requiresTargetCode; }

    public boolean isSupportsAutoTarget() { return supportsAutoTarget; }

    public int getResolveOrder() { return resolveOrder; }

    @Override
    public String toString() {
        return code + "(" + displayName + ")";
    }
}
