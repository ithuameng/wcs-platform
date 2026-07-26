package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.orchestration.StrategyChainFactory.StrategyCapability;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略链工厂测试：聚焦「策略链降级」这条核心业务线。
 *
 * 覆盖两大降级机制：
 *   1. buildChain —— 策略名列表里含未注册策略时安全跳过，只保留有效策略
 *      （避免因配置了一个不存在/已删除的策略名导致整条链失效）
 *   2. validateChainCompatibility —— 策略链与场景 AGV 能力的兼容性校验
 *      （未注册策略 → error；需要潜伏/搬运 AGV 但场景未启用 → warning）
 *
 * 说明：用轻量 fake 策略（自声明 getCapability）构造工厂，
 * 不依赖 Spring，完全可控，专注验证降级逻辑本身。
 */
class StrategyChainFactoryTest {

    /**
     * 轻量 fake 策略：类名即注册名（getSimpleName），可自声明能力。
     * 用匿名/具名子类模拟不同"策略类名"。
     */
    static class FakeStrategy implements OrchestrationStrategy {
        private final StrategyCapability capability;

        FakeStrategy(StrategyCapability capability) {
            this.capability = capability;
        }

        @Override
        public TaskPlan build(OrchestrationContext ctx) {
            return null; // 本测试不关心 build 结果，只关心链的组装与校验
        }

        @Override
        public StrategyCapability getCapability() {
            return capability;
        }
    }

    // 具名子类，使 getClass().getSimpleName() 得到稳定、可预期的注册名
    static class StratA extends FakeStrategy {
        StratA() { super(new StrategyCapability("StratA", false, false, false, 1, "INBOUND")); }
    }

    /** 需要潜伏 AGV 的策略 */
    static class NeedsLatentStrat extends FakeStrategy {
        NeedsLatentStrat() { super(new StrategyCapability("NeedsLatentStrat", true, false, false, 2, "INBOUND")); }
    }

    /** 需要搬运 AGV 的策略 */
    static class NeedsCarryStrat extends FakeStrategy {
        NeedsCarryStrat() { super(new StrategyCapability("NeedsCarryStrat", false, true, false, 1, "OUTBOUND")); }
    }

    private StrategyChainFactory newFactory() {
        List<OrchestrationStrategy> strategies = Arrays.asList(
                new StratA(), new NeedsLatentStrat(), new NeedsCarryStrat());
        return new StrategyChainFactory(strategies);
    }

    private SceneConfig sceneWithInboundChain(List<String> chain, boolean latent, boolean carry) {
        return SceneConfig.builder()
                .sceneCode("S1")
                .latentEnabled(latent)
                .carryEnabled(carry)
                .inboundStrategyChain(chain)
                .build();
    }

    // ==================== buildChain：安全降级（跳过未注册策略） ====================

    @Test
    @DisplayName("构造时按类名注册所有内置策略")
    void constructor_registersAllStrategies() {
        StrategyChainFactory factory = newFactory();
        assertThat(factory.getRegisteredStrategyNames())
                .contains("StratA", "NeedsLatentStrat", "NeedsCarryStrat");
    }

    @Test
    @DisplayName("降级核心：策略链含未注册策略名时跳过，只保留已注册的有效策略")
    void buildChain_skipsUnregistered_keepsValid() {
        StrategyChainFactory factory = newFactory();

        List<OrchestrationStrategy> chain = factory.buildChain(
                Arrays.asList("StratA", "GhostStrategyNotExist", "NeedsCarryStrat"));

        // "GhostStrategyNotExist" 未注册被跳过，其余两个保留且顺序不变
        assertThat(chain).hasSize(2);
        assertThat(chain.get(0)).isInstanceOf(StratA.class);
        assertThat(chain.get(1)).isInstanceOf(NeedsCarryStrat.class);
    }

    @Test
    @DisplayName("全部未注册时返回空链，而不是抛异常")
    void buildChain_allUnregistered_returnsEmpty() {
        StrategyChainFactory factory = newFactory();
        List<OrchestrationStrategy> chain = factory.buildChain(
                Arrays.asList("Ghost1", "Ghost2"));
        assertThat(chain).isEmpty();
    }

    @Test
    @DisplayName("策略名列表为 null 或空时返回空链")
    void buildChain_nullOrEmpty_returnsEmpty() {
        StrategyChainFactory factory = newFactory();
        assertThat(factory.buildChain(null)).isEmpty();
        assertThat(factory.buildChain(Collections.emptyList())).isEmpty();
    }

    @Test
    @DisplayName("链保持配置的优先级顺序（从高到低）")
    void buildChain_preservesOrder() {
        StrategyChainFactory factory = newFactory();
        List<OrchestrationStrategy> chain = factory.buildChain(
                Arrays.asList("NeedsCarryStrat", "StratA"));
        assertThat(chain.get(0)).isInstanceOf(NeedsCarryStrat.class);
        assertThat(chain.get(1)).isInstanceOf(StratA.class);
    }

    @Test
    @DisplayName("按场景配置构建入库链，等价于 buildChain(scene.inboundChain)")
    void buildInboundChain_fromScene() {
        StrategyChainFactory factory = newFactory();
        SceneConfig scene = sceneWithInboundChain(
                Arrays.asList("StratA", "NeedsCarryStrat"), true, true);

        List<OrchestrationStrategy> chain = factory.buildInboundChain(scene);
        assertThat(chain).hasSize(2);
    }

    // ==================== validateChainCompatibility：AGV 能力兼容性校验 ====================

    @Test
    @DisplayName("全部兼容：场景启用潜伏+搬运，无兼容性问题")
    void validate_allCompatible_noIssues() {
        StrategyChainFactory factory = newFactory();
        List<Map<String, String>> issues = factory.validateChainCompatibility(
                Arrays.asList("StratA", "NeedsLatentStrat", "NeedsCarryStrat"),
                true, true);
        assertThat(issues).isEmpty();
    }

    @Test
    @DisplayName("警告：策略需要潜伏AGV但场景未启用 → warning")
    void validate_needsLatentButDisabled_warning() {
        StrategyChainFactory factory = newFactory();
        List<Map<String, String>> issues = factory.validateChainCompatibility(
                Collections.singletonList("NeedsLatentStrat"),
                false, true); // 潜伏未启用

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).get("strategy")).isEqualTo("NeedsLatentStrat");
        assertThat(issues.get(0).get("severity")).isEqualTo("warning");
        assertThat(issues.get(0).get("reason")).contains("潜伏");
    }

    @Test
    @DisplayName("警告：策略需要搬运AGV但场景未启用 → warning")
    void validate_needsCarryButDisabled_warning() {
        StrategyChainFactory factory = newFactory();
        List<Map<String, String>> issues = factory.validateChainCompatibility(
                Collections.singletonList("NeedsCarryStrat"),
                true, false); // 搬运未启用

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).get("severity")).isEqualTo("warning");
        assertThat(issues.get(0).get("reason")).contains("搬运");
    }

    @Test
    @DisplayName("错误：策略链含未注册策略 → error（严重级别高于 warning）")
    void validate_unregisteredStrategy_error() {
        StrategyChainFactory factory = newFactory();
        List<Map<String, String>> issues = factory.validateChainCompatibility(
                Collections.singletonList("GhostStrategy"),
                true, true);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).get("strategy")).isEqualTo("GhostStrategy");
        assertThat(issues.get(0).get("severity")).isEqualTo("error");
    }

    @Test
    @DisplayName("混合：一个未注册(error) + 一个能力不满足(warning) 同时上报")
    void validate_mixedIssues_bothReported() {
        StrategyChainFactory factory = newFactory();
        List<Map<String, String>> issues = factory.validateChainCompatibility(
                Arrays.asList("GhostStrategy", "NeedsLatentStrat"),
                false, true); // 潜伏未启用

        assertThat(issues).hasSize(2);
        assertThat(issues).extracting(m -> m.get("severity"))
                .containsExactlyInAnyOrder("error", "warning");
    }

    @Test
    @DisplayName("空策略链校验返回空问题列表")
    void validate_emptyChain_noIssues() {
        StrategyChainFactory factory = newFactory();
        assertThat(factory.validateChainCompatibility(Collections.emptyList(), true, true)).isEmpty();
        assertThat(factory.validateChainCompatibility(null, true, true)).isEmpty();
    }

    // ==================== StrategyCapability 兼容性判定单元 ====================

    @Test
    @DisplayName("能力判定：不需要任何特殊AGV的策略在任何场景都兼容")
    void capability_noRequirement_alwaysCompatible() {
        StrategyCapability cap = new StrategyCapability("X", false, false, false, 1, "MOVE");
        assertThat(cap.isCompatible(false, false)).isTrue();
        assertThat(cap.getIncompatibilityReason(false, false)).isNull();
    }

    @Test
    @DisplayName("能力判定：需要潜伏+搬运，场景缺一即不兼容并给出原因")
    void capability_needsBoth_incompatibleWhenMissing() {
        StrategyCapability cap = new StrategyCapability("X", true, true, false, 2, "INBOUND");
        assertThat(cap.isCompatible(true, false)).isFalse();
        assertThat(cap.getIncompatibilityReason(true, false)).contains("搬运");
        assertThat(cap.isCompatible(false, true)).isFalse();
        assertThat(cap.getIncompatibilityReason(false, true)).contains("潜伏");
        assertThat(cap.isCompatible(true, true)).isTrue();
    }
}
