package com.warehouse.wcs.model;

import lombok.Builder;
import lombok.Value;

import java.util.List;

/**
 * 自定义策略模型 — 运行时不可变快照
 */
@Value
@Builder(toBuilder = true)
public class CustomStrategy {

    String strategyName;
    String displayName;
    String description;
    String taskType;
    boolean enabled;

    /** 步骤定义列表 */
    List<StepDef> steps;

    /**
     * 单个 Step 定义
     */
    @Value
    @Builder(toBuilder = true)
    public static class StepDef {
        /** 步骤序号，从 1 开始 */
        int stepNo;

        /** AGV类型：LATENT / CARRY */
        String stepType;

        // ---- 源位 ----
        /** 源位区域类型：INBOUND_BUFFER / OUTBOUND_BUFFER / OUTBOUND_RACK_BUFFER / DOCK / STORAGE */
        String fromZone;

        /** 源位期望状态 */
        String fromExpect;

        /** 完成后源位状态 */
        String fromAfter;

        // ---- 目标位 ----
        /** 目标位区域类型：INBOUND_BUFFER / OUTBOUND_BUFFER / OUTBOUND_RACK_BUFFER / DOCK / STORAGE */
        String toZone;

        /** 目标位期望状态 */
        String toExpect;

        /** 完成后目标位状态 */
        String toAfter;

        // ---- 其他 ----
        /** 步骤描述 */
        String label;

        /**
         * 是否使用上一步的目标位作为本步骤的源位。
         * 设为 true 时，fromZone/fromExpect 将被忽略，from 自动取上一步的 to。
         * 仅对第2步及之后有效，第1步忽略。
         */
        boolean usePrevToAsFrom;

        /**
         * 引用前面第 N 步的 to 位作为本步骤的 from 位（1-based，如 1 表示 Step1 的 to）。
         * 优先级高于 usePrevToAsFrom，设为 0 表示不启用。
         * 仅对第2步及之后有效，且引用的步骤必须存在且已完成。
         */
        int useStepToAsFrom;

        /**
         * 源位完成后状态是否根据运行时区域动态决定。
         * 设为 true 时，忽略 fromAfter 静态值：
         *   - 入库场景(源位=INBOUND_BUFFER/OUTBOUND_BUFFER)：HAS_RACK（留空架）
         *   - 出库场景(源位=STORAGE)：FREE（不留空架）
         * 用于复现 DirectCarryStrategy 的动态后状态逻辑。
         */
        boolean dynamicSourceAfter;

        /**
         * 需要排除的位置编码（逗号分隔）。
         * 在按编码升序查找缓存区位置时，排除这些编码避免选到冲突位置。
         * 用于复现 InboundWithClearStrategy 的排除 bufferCode 逻辑。
         */
        String excludeCodes;

        /**
         * 指定编码列表（逗号分隔）。
         * 当 primaryScope 或任一降级源 scope=DESIGNATED 时，仅在这些编码中查找。
         * 用于复现内置策略的排级/巷道级指定接驳位逻辑（getInboundDockCodesForRow 等）。
         */
        String designatedCodes;

        /**
         * 主查找策略范围，覆盖 resolvePrimary 的默认查找逻辑。
         * 支持的值同 FallbackSource.scope：
         *   SAME_AISLE          — 同巷道（DOCK默认，接驳位必须在同一巷道）
         *   SAME_ROW            — 同巷道+同排精确，不可跨排（复现排级接驳位配置模式）
         *   SAME_ROW_PREFERRED  — 同巷道+同排优先，同排不足时向同巷道其他排降级
         *   NEAREST_AISLE       — 从源巷道向两侧扩散（补空架出库Step1主查找用）
         *   CODE_ASC            — 编码升序（缓存区默认）
         *   CODE_DESC           — 编码降序
         *   DESIGNATED          — 仅在 designatedCodes 指定编码中查找
         *   ANY                 — 任意位置
         * 为 null 或空时使用区域默认策略。
         * 用于复现 OutboundWithReplenishStrategy Step1 的 DOCK 主查找=NEAREST_AISLE。
         */
        String primaryScope;

        /**
         * 降级查找链：当主查找（fromZone/fromExpect）找不到可用位时，
         * 按顺序尝试 fallbackSources 中定义的降级源。
         * 每个降级源可独立指定区域、期望状态和查找范围。
         * 例如：补空架出库 → 先查附近巷道DOCK → 再查出库缓存区
         */
        List<FallbackSource> fallbackSources;
    }

    /**
     * 降级查找源定义。
     * 当步骤主源位（fromZone/fromExpect）查找失败时，按顺序尝试。
     */
    @Value
    @Builder(toBuilder = true)
    public static class FallbackSource {
        /** 查找区域：INBOUND_BUFFER / OUTBOUND_BUFFER / OUTBOUND_RACK_BUFFER / DOCK / STORAGE */
        String zone;

        /** 期望状态：FREE / HAS_RACK / HAS_RACK_GOODS */
        String expectState;

        /**
         * 查找范围：
         *   SAME_AISLE          — 同巷道（仅 DOCK 区域有效）
         *   SAME_ROW            — 同巷道+同排精确，不可跨排
         *   SAME_ROW_PREFERRED  — 同巷道+同排优先，跨排降级
         *   NEAREST_AISLE       — 从源巷道向两侧扩散查找最近巷道（DOCK/缓存区）
         *   CODE_ASC            — 按编码升序查找（缓存区）
         *   CODE_DESC           — 按编码降序查找（缓存区，优先远巷道）
         *   DESIGNATED          — 仅在 designatedCodes 指定编码中查找
         *   ANY                 — 任意位置
         */
        String scope;

        /** 需要排除的位置编码（逗号分隔），可选 */
        String excludeCodes;

        /** 指定编码列表（逗号分隔），scope=DESIGNATED 时使用，可选 */
        String designatedCodes;
    }
}
