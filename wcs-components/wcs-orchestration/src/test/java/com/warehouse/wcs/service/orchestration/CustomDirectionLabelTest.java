package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 自定义方向（如 RETURN）应沿用场景配置的任务标签，而不是按内置方向硬编码。
 */
class CustomDirectionLabelTest {

    @Test
    @DisplayName("缓存区→存储区即使方向码不是 INBOUND 也按入库流向处理")
    void inboundFlowByZones() {
        OrchestrationContext ctx = new OrchestrationContext(
                null, "T-RETURN-1", "B01", PositionState.HAS_RACK_GOODS,
                "S01", PositionState.FREE,
                ZoneType.OUTBOUND_BUFFER, ZoneType.STORAGE,
                "RETURN", "退货回库", null, null);

        assertThat(ctx.isInboundFlow()).isTrue();
        assertThat(ctx.isOutboundFlow()).isFalse();
    }

    @Test
    @DisplayName("任务标签只追加一次策略后缀")
    void appendsStrategySuffixOnce() {
        assertThat(StrategyTaskTypeLabel.of("退货回库", "(直接搬运)", "入库"))
                .isEqualTo("退货回库(直接搬运)");
        assertThat(StrategyTaskTypeLabel.of("退货回库(直接搬运)", "(直接搬运)", "入库"))
                .isEqualTo("退货回库(直接搬运)");
        assertThat(StrategyTaskTypeLabel.of(null, "(直接搬运)", "入库"))
                .isEqualTo("入库(直接搬运)");
    }
}
