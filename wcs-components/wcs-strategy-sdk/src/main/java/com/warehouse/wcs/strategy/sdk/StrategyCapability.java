package com.warehouse.wcs.strategy.sdk;

/**
 * 策略 AGV 需求描述（用于兼容性校验和前端展示）。
 *
 * <p>从 {@code OrchestrationStrategy#getCapability()} 返回，
 * 由 {@link com.warehouse.wcs.service.orchestration.OrchestrationStrategy} 接口的 default 方法提供。
 *
 * <p>使用示例（在策略实现类中）：
 * <pre>{@code
 *  @Override
 *  public StrategyCapability getCapability() {
 *      return new StrategyCapability("NormalInboundStrategy", true, true, true, 2, "INBOUND");
 *  }
 * }</pre>
 */
public class StrategyCapability {

    /** 策略名称 */
    public final String name;

    /** 是否需要潜伏AGV */
    public final boolean needsLatent;

    /** 是否需要搬运AGV */
    public final boolean needsCarry;

    /** 是否需要接驳位 */
    public final boolean needsDock;

    /** 步骤数 */
    public final int stepCount;

    /** 任务方向：INBOUND / OUTBOUND / REPLENISH / MOVE / UNIVERSAL */
    public final String taskType;

    /**
     * @param name        策略名称
     * @param needsLatent 是否需要潜伏AGV
     * @param needsCarry  是否需要搬运AGV
     * @param needsDock   是否需要接驳位
     * @param stepCount   步骤数
     * @param taskType    任务方向：INBOUND/OUTBOUND/REPLENISH/MOVE/UNIVERSAL
     */
    public StrategyCapability(String name, boolean needsLatent, boolean needsCarry,
                              boolean needsDock, int stepCount, String taskType) {
        this.name = name;
        this.needsLatent = needsLatent;
        this.needsCarry = needsCarry;
        this.needsDock = needsDock;
        this.stepCount = stepCount;
        this.taskType = taskType;
    }

    /** 判断该策略在当前场景配置下是否兼容 */
    public boolean isCompatible(boolean sceneHasLatent, boolean sceneHasCarry) {
        if (needsLatent && !sceneHasLatent) return false;
        if (needsCarry && !sceneHasCarry) return false;
        return true;
    }

    /** 获取不兼容原因描述 */
    public String getIncompatibilityReason(boolean sceneHasLatent, boolean sceneHasCarry) {
        if (needsLatent && !sceneHasLatent) return "需要潜伏AGV，但场景未启用";
        if (needsCarry && !sceneHasCarry) return "需要搬运AGV，但场景未启用";
        return null;
    }

    @Override
    public String toString() {
        return "StrategyCapability{name='" + name + "', latent=" + needsLatent
                + ", carry=" + needsCarry + ", dock=" + needsDock
                + ", steps=" + stepCount + ", type=" + taskType + "}";
    }
}
