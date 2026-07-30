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
 * 之前 {@link OrderPoolOrchestratorTest} 把 TaskOrchestrator 整个 mock 掉了，
 * 因此 buildInboundPlan 里最核心的编排降级分支从未被真正执行。
 *
 * 本测试用【真实 StrategyChainFactory + 真实 TaskOrchestrator】，
 * 仅 mock 最外围的 PositionService / SceneRouter，
 * 用可编程的假策略实例（ProgrammableStrategy）按目标注册名塞进工厂，
 * 验证以下降级行为确实生效：
 *   1. SKIP 接驳位策略   → 自动把 DirectCarryStrategy 注入链首
 *   2. NO_DOCK 无接驳位   → 自动把 DirectCarryNoRackStrategy 注入链首
 *   3. 直运巷道           → 自动使用直运策略
 *   4. buildWithStrategies 策略链：首策略失败(null)自动降级到下一策略；全部失败返回 null 并给出原因
 *   5. 空策略链且非直运   → 直接判失败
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

    private ProgrammableStrategy normalInbound;
    private ProgrammableStrategy directCarry;
    private ProgrammableStrategy directCarryNoRack;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        positionService = mock(PositionService.class);
        sceneRouter = mock(SceneRouter.class);
        traceStore = mock(OrchestrationTraceStore.class);

        // 工厂本体（构造时不注入任何真实策略，随后用反射塞入可编程假策略）
        factory = new StrategyChainFactory(Collections.emptyList());

        normalInbound = new ProgrammableStrategy();
        directCarry = new ProgrammableStrategy();
        directCarryNoRack = new ProgrammableStrategy();

        Field regField = StrategyChainFactory.class.getDeclaredField("strategyRegistry");
        regField.setAccessible(true);
        Map<String, OrchestrationStrategy> registry =
                (Map<String, OrchestrationStrategy>) regField.get(factory);
        // 以生产代码期望的精确注册名写入
        registry.put("NormalInboundStrategy", normalInbound);
        registry.put("DirectCarryStrategy", directCarry);
        registry.put("DirectCarryNoRackStrategy", directCarryNoRack);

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

    // ==================== SKIP：注入 DirectCarryStrategy ====================

    @Test
    @DisplayName("SKIP 接驳位：场景策略链无直运策略时，自动把 DirectCarryStrategy 注入链首并使用")
    void inbound_skipDock_injectsDirectCarry() {
        SceneConfig scene = inboundScene(Collections.singletonList("NormalInboundStrategy"));
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(true);   // 触发 SKIP 注入
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");

        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);
        directCarry.returns(okPlan("T1"));

        TaskPlan plan = orchestrator.buildInboundPlan("T1", "BUF", "STG");

        assertThat(plan).isNotNull();
        // 关键：SKIP 场景确实使用了注入的直运策略，而非原链里的 NormalInbound
        assertThat(directCarry.callCount()).isEqualTo(1);
        assertThat(normalInbound.callCount()).isEqualTo(0);
    }

    // ==================== NO_DOCK：注入 DirectCarryNoRackStrategy ====================

    @Test
    @DisplayName("NO_DOCK 无接驳位：自动注入 DirectCarryNoRackStrategy 并使用")
    void inbound_noDock_injectsNoRackStrategy() {
        SceneConfig scene = inboundScene(Collections.singletonList("NormalInboundStrategy"));
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(true);     // 触发 NO_DOCK 注入
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");

        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);
        directCarryNoRack.returns(okPlan("T2"));

        TaskPlan plan = orchestrator.buildInboundPlan("T2", "BUF", "STG");

        assertThat(plan).isNotNull();
        assertThat(directCarryNoRack.callCount()).isEqualTo(1);
        assertThat(normalInbound.callCount()).isEqualTo(0);
    }

    // ==================== 直运巷道：注入 DirectCarryStrategy ====================

    @Test
    @DisplayName("直运巷道：目标巷道为直运时自动使用直运策略")
    void inbound_directAisle_usesDirectCarry() {
        SceneConfig scene = inboundScene(Collections.singletonList("NormalInboundStrategy"));
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(eq("A04"), any())).thenReturn(true); // 直运巷道
        when(positionService.getAisleCode("STG")).thenReturn("A04");

        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);
        directCarry.returns(okPlan("T3"));

        TaskPlan plan = orchestrator.buildInboundPlan("T3", "BUF", "STG");

        assertThat(plan).isNotNull();
        assertThat(directCarry.callCount()).isEqualTo(1);
    }

    // ==================== buildWithStrategies：策略链逐个降级 ====================

    @Test
    @DisplayName("策略链降级：首策略返回 null 时自动尝试下一策略，任一成功即返回")
    void chain_firstNullFallsBackToNext() {
        // 普通场景，链 = [NormalInbound, DirectCarry]
        SceneConfig scene = inboundScene(Arrays.asList("NormalInboundStrategy", "DirectCarryStrategy"));
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");

        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);

        // 首策略资源不足返回 null，降级到第二个策略成功
        normalInbound.returns(null);
        directCarry.returns(okPlan("T4"));

        TaskPlan plan = orchestrator.buildInboundPlan("T4", "BUF", "STG");

        assertThat(plan).isNotNull();
        assertThat(normalInbound.callCount()).isEqualTo(1); // 首策略被尝试过
        assertThat(directCarry.callCount()).isEqualTo(1);   // 降级到第二策略并成功
    }

    @Test
    @DisplayName("策略链全部失败：所有策略返回 null → 编排失败返回 null，并记录失败原因、回滚预锁")
    void chain_allFail_returnsNullWithReason() {
        SceneConfig scene = inboundScene(Arrays.asList("NormalInboundStrategy", "DirectCarryStrategy"));
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");

        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);
        normalInbound.returns(null);
        directCarry.returns(null);

        TaskPlan plan = orchestrator.buildInboundPlan("T5", "BUF", "STG");

        assertThat(plan).isNull();
        assertThat(orchestrator.getLastFailureReasons()).isNotEmpty();
        // 两个策略都被尝试过
        assertThat(normalInbound.callCount()).isEqualTo(1);
        assertThat(directCarry.callCount()).isEqualTo(1);
        // 失败后源/目标预锁应被回滚
        verify(positionService, atLeastOnce()).unlockPosition(eq("BUF"), any(), eq("T5"));
    }

    @Test
    @DisplayName("空策略链：场景未配置任何入库策略且非直运 → 直接判失败返回 null，不触发任何策略")
    void emptyChain_rejected() {
        SceneConfig scene = inboundScene(Collections.emptyList());
        when(sceneRouter.getActiveScene()).thenReturn(scene);
        when(sceneRouter.isSkipDock()).thenReturn(false);
        when(sceneRouter.isNoDock()).thenReturn(false);
        when(sceneRouter.isDirectAisle(any(), any())).thenReturn(false);
        when(positionService.getAisleCode("STG")).thenReturn("A01");
        allowZoneAndLock("BUF", ZoneType.INBOUND_BUFFER, "STG", ZoneType.STORAGE);

        TaskPlan plan = orchestrator.buildInboundPlan("T6", "BUF", "STG");

        assertThat(plan).isNull();
        assertThat(orchestrator.getLastFailureReasons()).isNotEmpty();
        assertThat(normalInbound.callCount()).isEqualTo(0);
        assertThat(directCarry.callCount()).isEqualTo(0);
    }
}
