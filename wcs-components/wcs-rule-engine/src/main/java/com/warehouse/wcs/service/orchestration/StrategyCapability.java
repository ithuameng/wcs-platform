package com.warehouse.wcs.service.orchestration;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 策略 AGV 需求描述（用于兼容性校验和前端展示）。
 *
 * <p>从 {@code OrchestrationStrategy#getCapability()} 返回，
 * 由 {@link OrchestrationStrategy} 接口的 default 方法提供。</p>
 *
 * <p>S1 品类配置化：需求从 needsLatent/needsCarry 双布尔升级为
 * {@link #requiredClasses} 集合（任意品类）；旧布尔构造器保留兼容，
 * 内部换算为 LATENT/CARRY 集合，存量调用方零改动。</p>
 *
 * <p>使用示例（在策略实现类中）：
 * <pre>{@code
 *  // 新写法：声明所需品类
 *  public StrategyCapability getCapability() {
 *      return new StrategyCapability("MyInboundStrategy", Set.of("LATENT", "CTU"), false, 2, "INBOUND");
 *  }
 *  // 旧写法（等价于 Set.of("LATENT","CARRY")）
 *  public StrategyCapability getCapability() {
 *      return new StrategyCapability("MyInboundStrategy", true, true, true, 2, "INBOUND");
 *  }
 * }</pre>
 */
public class StrategyCapability {

    /** 策略名称 */
    public final String name;

    /** 策略所需的车辆品类集合（大写，如 LATENT/CARRY/CTU） */
    public final Set<String> requiredClasses;

    /** @deprecated 派生兼容视图：是否需要潜伏AGV（= requiredClasses 含 LATENT） */
    @Deprecated
    public final boolean needsLatent;

    /** @deprecated 派生兼容视图：是否需要搬运AGV（= requiredClasses 含 CARRY） */
    @Deprecated
    public final boolean needsCarry;

    /** 是否需要接驳位 */
    public final boolean needsDock;

    /** 步骤数 */
    public final int stepCount;

    /** 任务方向：INBOUND / OUTBOUND / REPLENISH / MOVE / UNIVERSAL */
    public final String taskType;

    /**
     * 新构造器：按车辆品类集合声明需求（S1 品类配置化入口）。
     *
     * @param name            策略名称
     * @param requiredClasses 所需品类集合（LATENT/CARRY/CTU/...，空集合表示不需要车辆）
     * @param needsDock       是否需要接驳位
     * @param stepCount       步骤数
     * @param taskType        任务方向：INBOUND/OUTBOUND/REPLENISH/MOVE/UNIVERSAL
     */
    public StrategyCapability(String name, Set<String> requiredClasses,
                              boolean needsDock, int stepCount, String taskType) {
        this.name = name;
        Set<String> normalized = new LinkedHashSet<>();
        if (requiredClasses != null) {
            for (String c : requiredClasses) {
                if (c != null && !c.trim().isEmpty()) {
                    normalized.add(c.trim().toUpperCase());
                }
            }
        }
        this.requiredClasses = Collections.unmodifiableSet(normalized);
        this.needsLatent = this.requiredClasses.contains("LATENT");
        this.needsCarry = this.requiredClasses.contains("CARRY");
        this.needsDock = needsDock;
        this.stepCount = stepCount;
        this.taskType = taskType;
    }

    /**
     * @param name        策略名称
     * @param needsLatent 是否需要潜伏AGV
     * @param needsCarry  是否需要搬运AGV
     * @param needsDock   是否需要接驳位
     * @param stepCount   步骤数
     * @param taskType    任务方向：INBOUND/OUTBOUND/REPLENISH/MOVE/UNIVERSAL
     * @deprecated 双布尔签名随品类扩展会膨胀，新代码用 {@link #StrategyCapability(String, Set, boolean, int, String)}
     */
    @Deprecated
    public StrategyCapability(String name, boolean needsLatent, boolean needsCarry,
                              boolean needsDock, int stepCount, String taskType) {
        this(name, requiredClassesOf(needsLatent, needsCarry), needsDock, stepCount, taskType);
    }

    private static Set<String> requiredClassesOf(boolean needsLatent, boolean needsCarry) {
        if (needsLatent && needsCarry) return new LinkedHashSet<>(Arrays.asList("LATENT", "CARRY"));
        if (needsLatent) return Collections.singleton("LATENT");
        if (needsCarry) return Collections.singleton("CARRY");
        return Collections.emptySet();
    }

    /** 判断该策略在当前场景配置下是否兼容（存量双布尔场景开关） */
    public boolean isCompatible(boolean sceneHasLatent, boolean sceneHasCarry) {
        if (needsLatent && !sceneHasLatent) return false;
        if (needsCarry && !sceneHasCarry) return false;
        return true;
    }

    /** 判断该策略在场景品类能力下是否兼容（S1 品类配置化入口） */
    public boolean isCompatible(Set<String> sceneEnabledClasses) {
        if (sceneEnabledClasses == null) return requiredClasses.isEmpty();
        return sceneEnabledClasses.containsAll(requiredClasses);
    }

    /** 获取不兼容原因描述（存量双布尔场景开关） */
    public String getIncompatibilityReason(boolean sceneHasLatent, boolean sceneHasCarry) {
        if (needsLatent && !sceneHasLatent) return "需要潜伏AGV，但场景未启用";
        if (needsCarry && !sceneHasCarry) return "需要搬运AGV，但场景未启用";
        return null;
    }

    /** 获取不兼容原因描述（S1 品类配置化入口） */
    public String getIncompatibilityReason(Set<String> sceneEnabledClasses) {
        if (sceneEnabledClasses == null) {
            return requiredClasses.isEmpty() ? null : "场景未启用任何车辆品类";
        }
        for (String c : requiredClasses) {
            if (!sceneEnabledClasses.contains(c)) {
                return "需要品类 " + c + "，但场景未启用";
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return "StrategyCapability{name='" + name + "', requiredClasses=" + requiredClasses
                + ", dock=" + needsDock
                + ", steps=" + stepCount + ", type=" + taskType + "}";
    }
}
