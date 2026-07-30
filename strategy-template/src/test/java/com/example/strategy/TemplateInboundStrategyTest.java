package com.example.strategy;

import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略单元测试脚手架。
 *
 * <p>测试策略的目标：
 * <ol>
 *   <li>{@code @StrategyMetadata} 注解是否正确标注</li>
 *   <li>{@code getCapability()} 是否返回合理的 AGV 需求</li>
 *   <li>{@code build(OrchestrationContext)} 的边界情况（需 mock PositionService）</li>
 * </ol>
 */
class TemplateInboundStrategyTest {

    private final TemplateInboundStrategy strategy = new TemplateInboundStrategy();

    @Test
    @DisplayName("注解标注检查")
    void shouldHaveStrategyMetadata() {
        StrategyMetadata meta = TemplateInboundStrategy.class.getAnnotation(StrategyMetadata.class);
        assertThat(meta).isNotNull();
        assertThat(meta.name()).isEqualTo("TemplateInboundStrategy");
        assertThat(meta.group()).isEqualTo("customer");
        assertThat(meta.priority()).isEqualTo(100);
    }

    @Test
    @DisplayName("能力声明：需要潜伏+搬运+接驳位")
    void capability_declaresNeeds() {
        StrategyCapability cap = strategy.getCapability();
        assertThat(cap).isNotNull();
        assertThat(cap.name).isEqualTo("TemplateInboundStrategy");
        assertThat(cap.needsLatent).isTrue();
        assertThat(cap.needsCarry).isTrue();
        assertThat(cap.needsDock).isTrue();
        assertThat(cap.stepCount).isEqualTo(3);
        assertThat(cap.taskType).isEqualTo("INBOUND");
    }

    @Test
    @DisplayName("兼容性校验：需要潜伏+搬运，缺一不可")
    void capability_compatibility() {
        StrategyCapability cap = strategy.getCapability();

        assertThat(cap.isCompatible(true, true)).isTrue();
        assertThat(cap.isCompatible(false, true)).isFalse();  // 缺潜伏
        assertThat(cap.isCompatible(true, false)).isFalse();  // 缺搬运
        assertThat(cap.isCompatible(false, false)).isFalse(); // 缺二者
    }

    @Test
    @DisplayName("兼容性不满足时可获得原因描述")
    void capability_incompatibilityReason() {
        StrategyCapability cap = strategy.getCapability();

        assertThat(cap.getIncompatibilityReason(false, true)).contains("潜伏");
        assertThat(cap.getIncompatibilityReason(true, false)).contains("搬运");
        assertThat(cap.getIncompatibilityReason(true, true)).isNull();
    }
}
