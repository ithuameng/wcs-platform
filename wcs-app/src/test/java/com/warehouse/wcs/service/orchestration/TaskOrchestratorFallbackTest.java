package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 任务编排器「降级/兜底」测试。
 *
 * <p>产品框架化后无内置策略，场景策略链完全由用户上传的插件 jar 提供。
 * 本测试用【真实 StrategyChainFactory + 真实 TaskOrchestrator】，
 * 仅 mock 最外围的 PositionService / SceneRouter，
 * 用可编程的假策略实例（ProgrammableStrategy）按自定义注册名塞进工厂，
 * 验证以下行为确实生效：
 *   1. buildWithStrategies 策略链：首策略失败(null)自动降级到下一策略；全部失败返回 null 并给出原因
 *   2. 空策略链 → 直接判失败并返回原因
 *
 * 说明：由于生产代码按 strategy.getClass().getSimpleName() 注册策略，
 * 而 Mockito mock 的 simpleName 会带 $MockitoMock$ 后缀导致注册名不匹配，
 * 这里改用反射把可编程假策略以精确注册名写入工厂的 strategyRegistry。
 */
class TaskOrchestratorFallbackTest {

    /** 可编程假策略：可设置 build 返回值并记录调用次数 */
    static class ProgrammableStrategy implements OrchestrationStrategy {
        private final AtomicInteger calls = new AtomicInteger(0);
        private TaskPlan result;

        ProgrammableStrategy returns(TaskPlan plan) { this.result = plan; return this; }
        int callCount() { return calls.get(); }

        @Override
        public TaskPlan build(OrchestrationContext ctx) {
            calls.incrementAndGet();
            return result;
        }
    }

    private PositionService positionService;
    private SceneRouter sceneRouter;
    private StrategyChainFactory factory;
    private OrchestrationTraceStore traceStore;
    private TaskOrchestrator orchestrator;

    private ProgrammableStrategy firstStrategy;
    private ProgrammableStrategy secondStrategy;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        positionService = mock(PositionService.class);
        sceneRouter = mock(SceneRouter.class);
        traceStore = mock(OrchestrationTraceStore.class);

        // 工厂本体（构造时不注入任何真实策略，随后用反射塞入可编程假策略）
        factory = new StrategyChainFactory(Collections.emptyList());

        firstStrategy = new ProgrammableStrategy();
        secondStrategy = new ProgrammableStrategy();

        Field regField = StrategyChainFactory.class.getDeclaredField("strategyRegistry");
        regField.setAccessible(true);
        Map<String, OrchestrationStrategy> registry =
                (Map<String, OrchestrationStrategy>) regField.get(factory);
        // 以生产代码期望的精确注册名写入
        registry.put("FirstInboundStrategy", firstStrategy);
        registry.put("SecondInboundStrategy", secondStrategy);

        orchestrator = new TaskOrchestrator(positionService, sceneRouter, factory, traceStore);
    }

    /** 让区域校验 + 预锁全部通过的通用桩 */
    private void allowZoneAndLock(String source, ZoneType sourceZone,
                                  String target, ZoneType targetZone) {
        Position sp = mock(Position.class);
        when(sp.getZoneType()).thenReturn(sourceZone);
        Position tp = mock(Position.class);
        when(tp.getZoneType()).thenReturn(targetZone);
        when(positionService.getPosition(source)).thenReturn(sp);
        when(positionService.getPosition(target)).thenReturn(tp);
        when(positionService.lockPosition(anyString(), any(), anyString())).thenReturn(true);
    }

    private TaskPlan okPlan(String taskNo) {
        TaskPlan p = new TaskPlan(taskNo);
        p.setTaskType("入库");
        return p;
    }

    /** 明确的入库流向规则：INBOUND_BUFFER → STORAGE，避免依赖 seed 默认配置 */
    private static final String INBOUND_RULES_JSON =
            "{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\"],\"targetZone\":\"STORAGE\","
                    + "\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\"}}";

    private SceneConfig inboundScene(List<String> chain) {
        return SceneConfig.builder()
                .sceneCode("S")
                .inboundStrategyChain(chain)
                .taskFlowRules(INBOUND_RULES_JSON)
                .build();
    }

    private void defaultSceneRouter(SceneConfig scene) {
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");
    }

    // ==================== buildWithStrategies：策略链逐个降级 ====================

    @Test
    @DisplayName("策略链降级：首策略返回 null 时自动尝试下一策略，任一成功即返回")
    void chain_firstNullFallsBackToNext() {
        SceneConfig scene = inboundScene(Arrays.asList("FirstInboundStrategy", "SecondInboundStrategy"));
        defaultSceneRouter(scene);
        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);

        // 首策略资源不足返回 null，降级到第二个策略成功
        firstStrategy.returns(null);
        secondStrategy.returns(okPlan("T4"));

        TaskPlan plan = orchestrator.buildInboundPlan("T4", "BUF", "STG");

        assertThat(plan).isNotNull();
        assertThat(firstStrategy.callCount()).isEqualTo(1); // 首策略被尝试过
        assertThat(secondStrategy.callCount()).isEqualTo(1); // 降级到第二策略并成功
    }

    @Test
    @DisplayName("策略链全部失败：所有策略返回 null → 编排失败返回 null，并记录失败原因、回滚预锁")
    void chain_allFail_returnsNullWithReason() {
        SceneConfig scene = inboundScene(Arrays.asList("FirstInboundStrategy", "SecondInboundStrategy"));
        defaultSceneRouter(scene);
        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);

        firstStrategy.returns(null);
        secondStrategy.returns(null);

        TaskPlan plan = orchestrator.buildInboundPlan("T5", "BUF", "STG");

        assertThat(plan).isNull();
        assertThat(orchestrator.getLastFailureReasons()).isNotEmpty();
        // 两个策略都被尝试过
        assertThat(firstStrategy.callCount()).isEqualTo(1);
        assertThat(secondStrategy.callCount()).isEqualTo(1);
        // 失败后源/目标预锁应被回滚
        verify(positionService, atLeastOnce()).unlockPosition(eq("BUF"), any(), eq("T5"));
    }

    @Test
    @DisplayName("空策略链：场景未配置任何入库策略 → 直接判失败返回 null，不触发任何策略")
    void emptyChain_rejected() {
        SceneConfig scene = inboundScene(Collections.emptyList());
        defaultSceneRouter(scene);
        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);

        TaskPlan plan = orchestrator.buildInboundPlan("T6", "BUF", "STG");

        assertThat(plan).isNull();
        assertThat(orchestrator.getLastFailureReasons()).isNotEmpty();
        assertThat(firstStrategy.callCount()).isEqualTo(0);
        assertThat(secondStrategy.callCount()).isEqualTo(0);
    }
}
