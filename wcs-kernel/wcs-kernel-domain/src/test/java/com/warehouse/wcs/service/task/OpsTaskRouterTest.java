package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 运营建单路由：方向元数据校验、LIFO 入口、原语/直连分支与入参规则。 */
class OpsTaskRouterTest {

    private TaskEntryService entry;
    private TaskCommandService commands;
    private OpsTaskRouter router;

    @BeforeEach
    void setUp() {
        entry = mock(TaskEntryService.class);
        commands = mock(TaskCommandService.class);
        router = new OpsTaskRouter(entry, commands, new DirectionRegistry());
    }

    private OpsTaskRouter.Command.CommandBuilder base(String taskType) {
        return OpsTaskRouter.Command.builder()
                .taskType(taskType).taskNo("SYS-1").fromCode("A").toCode("B");
    }

    @Test
    @DisplayName("方向任务经统一入口分发，SYSTEM 来源且补回 taskNo")
    void directionTaskUsesEntryService() {
        when(entry.createByDirection("LIFO_OUTBOUND", "SYS-1", "A", "B",
                null, 99, TaskSource.SYSTEM, false)).thenReturn(new LinkedHashMap<>());

        Map<String, Object> result = router.route(base("LIFO_OUTBOUND").build());

        verify(entry).createByDirection("LIFO_OUTBOUND", "SYS-1", "A", "B",
                null, 99, TaskSource.SYSTEM, false);
        assertThat(result).containsEntry("taskNo", "SYS-1");
        verifyNoInteractions(commands);
    }

    @Test
    @DisplayName("系统内部方向不允许手工创建")
    void internalDirectionRejected() {
        Map<String, Object> result = router.route(base("REPLENISH").build());

        assertThat(result).containsEntry("success", false)
                .containsEntry("message",
                        "任务方向 REPLENISH（补空架）为系统内部任务，不支持手工创建");
        verifyNoInteractions(entry, commands);
    }

    @Test
    @DisplayName("要求目标位的方向缺少 toCode 时拒绝")
    void missingTargetCodeRejected() {
        Map<String, Object> result = router.route(
                OpsTaskRouter.Command.builder().taskType("INBOUND").taskNo("SYS-1").fromCode("A").build());

        assertThat(result).containsEntry("success", false)
                .containsEntry("message", "入库任务缺少 toCode（目标库位）");
        verifyNoInteractions(entry, commands);
    }

    @Test
    @DisplayName("priority 越界与格式错误按既有文案拒绝")
    void priorityRules() {
        assertThat(router.route(base("INBOUND").priorityRaw("1000").build()))
                .containsEntry("message", "priority 必须为 0~999 的整数: 1000");
        assertThat(router.route(base("INBOUND").priorityRaw("abc").build()))
                .containsEntry("message", "priority 格式不正确（需要整数）: abc");
        assertThat(router.route(base("INBOUND").maxHeightRaw("abc").build()))
                .containsEntry("message", "maxHeight 格式不正确（需要整数）: abc");
        verifyNoInteractions(entry, commands);
    }

    @Test
    @DisplayName("原语任务映射为 RCS 类型并固定 SYSTEM 来源")
    void primitiveTaskMapsRcsType() {
        when(commands.processPrimitive("SYS-1", "UNLOAD", "B", "80001",
                "HAS_RACK_GOODS", "P1", TaskSource.SYSTEM)).thenReturn(new LinkedHashMap<>());

        Map<String, Object> result = router.route(base("AGV_UNLOAD")
                .robotId("80001").unloadState("HAS_RACK_GOODS").palletCode("P1").build());

        verify(commands).processPrimitive("SYS-1", "UNLOAD", "B", "80001",
                "HAS_RACK_GOODS", "P1", TaskSource.SYSTEM);
        assertThat(result).containsEntry("taskNo", "SYS-1");
        verifyNoInteractions(entry);
    }

    @Test
    @DisplayName("P2P 缺少目标位或车辆时拒绝，成功时以 fromCode 为起点")
    void p2pRules() {
        assertThat(router.route(base("P2P").toCode(null).build()))
                .containsEntry("message", "点对点任务缺少 toCode（目标库位）");
        assertThat(router.route(base("P2P").build()))
                .containsEntry("message", "点对点任务缺少 robotId（指定车辆）");

        when(commands.processP2P("SYS-1", "A", "B", "80001", TaskSource.SYSTEM))
                .thenReturn(new LinkedHashMap<>());
        assertThat(router.route(base("P2P").robotId("80001").build()))
                .containsEntry("taskNo", "SYS-1");
        verify(commands).processP2P("SYS-1", "A", "B", "80001", TaskSource.SYSTEM);
        verifyNoInteractions(entry);
    }

    @Test
    @DisplayName("多点任务以 fromCode 为首点拼接 waypoints")
    void multiPointWaypoints() {
        when(commands.processMultiPoint(eq("SYS-1"), anyList(), anyString(), nullable(String.class), eq(TaskSource.SYSTEM)))
                .thenReturn(new LinkedHashMap<>());

        router.route(base("MULTI_POINT").waypointsRaw("C,D").vehicleClass("CARRY").build());

        verify(commands).processMultiPoint("SYS-1", List.of("A", "C", "D"),
                "CARRY", null, TaskSource.SYSTEM);
    }

    @Test
    @DisplayName("未知任务类型返回支持方向清单")
    void unknownTypeRejected() {
        Map<String, Object> result = router.route(base("UNKNOWN").build());

        assertThat(result).containsEntry("success", false);
        assertThat(result.get("message").toString())
                .contains("不支持的任务类型: UNKNOWN").contains("LIFO_OUTBOUND")
                .contains("MULTI_SEGMENT");
    }
}
