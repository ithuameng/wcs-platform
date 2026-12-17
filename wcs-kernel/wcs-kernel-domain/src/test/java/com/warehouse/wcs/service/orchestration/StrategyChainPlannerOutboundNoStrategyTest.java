package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.spi.PositionPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 回归：出库策略链为空时，不能提前自动分配并锁定出库缓存位。
 */
@ExtendWith(MockitoExtension.class)
class StrategyChainPlannerOutboundNoStrategyTest {

    @Mock
    private PositionPort positionService;
    @Mock
    private SceneRouter sceneRouter;
    @Mock
    private StrategyChainFactory strategyChainFactory;
    @Mock
    private FlowRuleSupport flowRuleSupport;
    @Mock
    private OutboundTargetAllocator targetAllocator;

    private OrchestrationFailureContext failureContext;
    private StrategyChainPlanner planner;

    @BeforeEach
    void setUp() {
        failureContext = new OrchestrationFailureContext();
        planner = new StrategyChainPlanner(positionService, sceneRouter, strategyChainFactory,
                flowRuleSupport, failureContext, targetAllocator);
        ReflectionTestUtils.setField(planner, "directionRegistry", new DirectionRegistry());
    }

    @Test
    @DisplayName("出库策略链为空时不应预分配或锁定出库缓存位")
    void shouldNotAllocateTargetWhenOutboundStrategyChainEmpty() {
        Position storage = new Position("B02-01-22-01", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS,
                "02", 1, 22, 1);
        when(positionService.getPosition("B02-01-22-01")).thenReturn(storage);
        when(positionService.getAisleCode("B02-01-22-01")).thenReturn("02");
        when(strategyChainFactory.buildChain(isNull(), eq(DirectionRegistry.OUTBOUND)))
                .thenReturn(Collections.emptyList());
        // 若实现顺序错误，会走到自动分配并锁定缓存位；这里让该调用可返回，再由 verify(never) 拦截
        lenient().when(targetAllocator.autoAllocateOutboundBuffer(
                        anyString(), anyString(), anyString(), any(), anyBoolean(), any(), any()))
                .thenReturn(new OutboundTargetAllocator.AllocatedTarget("B04-02-19-01", ZoneType.OUTBOUND_BUFFER));

        TaskPlan plan = planner.buildPlanByDirection(
                DirectionRegistry.OUTBOUND, "SYS-262F677E", "B02-01-22-01", null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary())
                .isEqualTo("方向 OUTBOUND 的策略链为空，无可用策略");
        verify(targetAllocator, never()).autoAllocateOutboundBuffer(
                anyString(), anyString(), anyString(), any(), anyBoolean(), any(), any());
        verify(positionService, never()).lockPosition(anyString(), any(), anyString());
        verify(positionService, never()).unlockPosition(anyString(), any(), anyString());
    }
}
