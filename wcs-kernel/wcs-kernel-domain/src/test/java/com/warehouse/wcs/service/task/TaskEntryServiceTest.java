package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 任务统一入口：方向判定与拒绝策略的行为不变量。 */
class TaskEntryServiceTest {

    private TaskCommandService commands;
    private TaskCreateService creator;
    private TaskDirectionResolver resolver;
    private TaskEntryService entry;

    @BeforeEach
    void setUp() {
        commands = mock(TaskCommandService.class);
        creator = mock(TaskCreateService.class);
        resolver = mock(TaskDirectionResolver.class);
        entry = new TaskEntryService(commands, creator, resolver, new DirectionRegistry());
    }

    @Test
    @DisplayName("方向建单走通用建单门面，原样透传优先级与开放接口校验")
    void normalDirectionDelegatesToCreator() {
        Map<String, Object> expected = new LinkedHashMap<>();
        when(creator.create("INBOUND", "T1", "A", "B", 3000, 5, TaskSource.SYSTEM, true))
                .thenReturn(expected);

        assertThat(entry.createByDirection("INBOUND", "T1", "A", "B",
                3000, 5, TaskSource.SYSTEM, true)).isSameAs(expected);
        verify(creator).create("INBOUND", "T1", "A", "B", 3000, 5, TaskSource.SYSTEM, true);
        verifyNoInteractions(commands);
    }

    @Test
    @DisplayName("统一入口流向被拒时抛 IllegalArgumentException，不触发建单")
    void rejectedResolutionDoesNotCreate() {
        when(resolver.resolve("A", "B"))
                .thenReturn(TaskDirectionResolver.Resolution.rejected("源位置不存在: A"));

        assertThatThrownBy(() -> entry.resolveAndCreate("T1", "A", "B", null, 99, TaskSource.WMS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("流向校验失败: 源位置不存在: A");
        verifyNoInteractions(commands, creator);
    }

    @Test
    @DisplayName("统一入口判定成功后按方向码分发，WMS 入口不校验 apiCreatable")
    void allowedResolutionRoutesByDirection() {
        when(resolver.resolve("A", "B"))
                .thenReturn(TaskDirectionResolver.Resolution.allowed("OUTBOUND", "STORAGE", "DOCK"));
        Map<String, Object> expected = new LinkedHashMap<>();
        when(creator.create("OUTBOUND", "T1", "A", "B", null, 7, TaskSource.WMS, false))
                .thenReturn(expected);

        assertThat(entry.resolveAndCreate("T1", "A", "B", null, 7, TaskSource.WMS)).isSameAs(expected);
        verify(creator).create("OUTBOUND", "T1", "A", "B", null, 7, TaskSource.WMS, false);
        verifyNoInteractions(commands);
    }
}
