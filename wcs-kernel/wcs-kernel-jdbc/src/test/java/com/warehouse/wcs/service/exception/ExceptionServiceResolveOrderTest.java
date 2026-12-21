package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.mapper.TaskExceptionMapper;
import com.warehouse.wcs.model.ExceptionStatus;
import com.warehouse.wcs.model.ExceptionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 回归：断点续做会立刻重投步骤，异常单必须先落 RESOLVED，否则派单门禁仍按 OPEN 把步骤打成 BLOCKED。
 */
@SuppressWarnings("unchecked")
class ExceptionServiceResolveOrderTest {

    private TaskExceptionMapper mapper;
    private ExceptionResolveSpi handler;
    private ApplicationEventPublisher publisher;
    private ExceptionService service;
    private TaskExceptionEntity entity;

    @BeforeEach
    void setUp() {
        mapper = mock(TaskExceptionMapper.class);
        handler = mock(ExceptionResolveSpi.class);
        publisher = mock(ApplicationEventPublisher.class);
        ObjectProvider<ExceptionStepKindResolver> resolver = mock(ObjectProvider.class);
        when(resolver.getIfAvailable()).thenReturn(null);
        service = new ExceptionService(mapper, Collections.singletonList(handler), resolver, publisher);

        entity = new TaskExceptionEntity();
        entity.setExceptionNo("EXC20261221151220909002");
        entity.setTaskNo("SYS-2DF8753E");
        entity.setStepNo(2);
        entity.setStepId("STEP-1");
        entity.setType(ExceptionType.STEP_FAIL.name());
        entity.setStatus(ExceptionStatus.OPEN.name());

        when(mapper.selectOne(any())).thenReturn(entity);
        when(handler.action()).thenReturn("resume");
        when(handler.actionDesc()).thenReturn("断点续做");
        when(handler.support(any(ExceptionType.class), nullable(String.class))).thenReturn(true);
    }

    @Test
    @DisplayName("断点续做执行前异常单已落 RESOLVED，重投步骤不会被门禁判为 OPEN 阻塞")
    void marksResolvedBeforeHandlerDispatchesStep() {
        AtomicReference<String> statusInHandler = new AtomicReference<>();
        AtomicReference<String> actionInHandler = new AtomicReference<>();
        doAnswer(invocation -> {
            statusInHandler.set(entity.getStatus());
            actionInHandler.set(entity.getResolveAction());
            return null;
        }).when(handler).resolve(any(), isNull());

        TaskExceptionEntity result = service.resolve(entity.getExceptionNo(), "resume", null, "admin");

        assertThat(statusInHandler.get()).isEqualTo(ExceptionStatus.RESOLVED.name());
        assertThat(actionInHandler.get()).isEqualTo("resume");
        assertThat(result.getStatus()).isEqualTo(ExceptionStatus.RESOLVED.name());

        InOrder order = inOrder(mapper, handler);
        order.verify(mapper).updateById(entity);
        order.verify(handler).resolve(entity, null);
        verify(publisher, times(1)).publishEvent(any(ExceptionResolvedEvent.class));
    }

    @Test
    @DisplayName("处置动作失败时异常单回退 OPEN，且不发布处置完成事件")
    void revertsToOpenWhenHandlerFails() {
        doThrow(new IllegalStateException("boom")).when(handler).resolve(any(), isNull());

        assertThatThrownBy(() -> service.resolve(entity.getExceptionNo(), "resume", null, "admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("boom");

        assertThat(entity.getStatus()).isEqualTo(ExceptionStatus.OPEN.name());
        assertThat(entity.getResolveAction()).isNull();
        verify(mapper, times(2)).updateById(entity);
        verify(publisher, never()).publishEvent(any(ExceptionResolvedEvent.class));
    }
}
