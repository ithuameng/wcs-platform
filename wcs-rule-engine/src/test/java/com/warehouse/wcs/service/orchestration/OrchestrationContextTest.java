package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OrchestrationContext} 方向判断与失败原因收集单测。
 */
class OrchestrationContextTest {

    @Test
    void directionChecks_fromTaskDirection() {
        PositionService ps = Mockito.mock(PositionService.class);
        OrchestrationContext inbound = new OrchestrationContext(ps, "T1",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, ZoneType.INBOUND_BUFFER.getCode(),
                "INBOUND", "入库", "A", 1);
        assertThat(inbound.isInboundDirection()).isTrue();
        assertThat(inbound.isOutboundDirection()).isFalse();

        OrchestrationContext outbound = new OrchestrationContext(ps, "T2",
                "ST1", PositionState.HAS_RACK_GOODS, "OB1", PositionState.FREE,
                ZoneType.STORAGE, ZoneType.STORAGE.getCode(),
                "OUTBOUND", "出库", "A", 1);
        assertThat(outbound.isInboundDirection()).isFalse();
        assertThat(outbound.isOutboundDirection()).isTrue();
    }

    @Test
    void noDirectionWhenTaskDirectionNull() {
        PositionService ps = Mockito.mock(PositionService.class);
        OrchestrationContext ctx = new OrchestrationContext(ps, "T1",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, "A", 1);
        assertThat(ctx.isInboundDirection()).isFalse();
        assertThat(ctx.isOutboundDirection()).isFalse();
        assertThat(ctx.hasFailureReasons()).isFalse();
    }

    @Test
    void addFailureReason_recordsStrategyAndMessage() {
        PositionService ps = Mockito.mock(PositionService.class);
        OrchestrationContext ctx = new OrchestrationContext(ps, "T1",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, "A", 1);

        ctx.addFailureReason("DirectCarry", "来源为空");
        ctx.addFailureReason("OutboundWithReplenish", "无空闲出库口");

        assertThat(ctx.hasFailureReasons()).isTrue();
        assertThat(ctx.getFailureReasons()).hasSize(2);
        assertThat(ctx.getFailureReasons().get(0)).isEqualTo("[DirectCarry] 来源为空");
        assertThat(ctx.getFailureReasons().get(1)).isEqualTo("[OutboundWithReplenish] 无空闲出库口");
    }

    @Test
    void getterDelegates() {
        PositionService ps = Mockito.mock(PositionService.class);
        OrchestrationContext ctx = new OrchestrationContext(ps, "T1",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, "A", 1);

        assertThat(ctx.getTaskNo()).isEqualTo("T1");
        assertThat(ctx.getSourceCode()).isEqualTo("B1");
        assertThat(ctx.getTargetCode()).isEqualTo("ST1");
        assertThat(ctx.getStorageRowNo()).isEqualTo(1);
        assertThat(ctx.getPositionService()).isSameAs(ps);
    }
}
