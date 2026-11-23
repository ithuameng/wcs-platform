package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.mapper.TaskExceptionMapper;
import com.warehouse.wcs.model.ExceptionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 批量关闭单测：逐单独立处理，跳过不回滚。
 */
@SuppressWarnings("unchecked")
class ExceptionServiceBatchCloseTest {

    private TaskExceptionMapper mapper;
    private ExceptionService service;

    @BeforeEach
    void setUp() {
        mapper = mock(TaskExceptionMapper.class);
        ObjectProvider<ExceptionStepKindResolver> resolver = mock(ObjectProvider.class);
        when(resolver.getIfAvailable()).thenReturn(null);
        service = new ExceptionService(mapper, Collections.emptyList(), resolver,
                mock(ApplicationEventPublisher.class));
    }

    private TaskExceptionEntity entity(String no, ExceptionStatus status) {
        TaskExceptionEntity e = new TaskExceptionEntity();
        e.setExceptionNo(no);
        e.setStatus(status.name());
        return e;
    }

    @Test
    @DisplayName("批量关闭 OPEN 单：全部落 CLOSED，留痕 batch_close")
    void closesOpenExceptions() {
        when(mapper.selectOne(any())).thenReturn(entity("EXC-1", ExceptionStatus.OPEN),
                entity("EXC-2", ExceptionStatus.OPEN));

        Map<String, Object> result = service.closeBatch(Arrays.asList("EXC-1", "EXC-2"), "admin");

        assertThat(result.get("closedCount")).isEqualTo(2);
        assertThat((List<?>) result.get("skipped")).isEmpty();
        verify(mapper, times(2)).updateById(any(TaskExceptionEntity.class));
        verify(mapper, times(2)).selectOne(any());
    }

    @Test
    @DisplayName("已处置单跳过不回滚：其余单正常关闭")
    void skipsNonOpenExceptions() {
        when(mapper.selectOne(any())).thenReturn(entity("EXC-1", ExceptionStatus.OPEN),
                entity("EXC-2", ExceptionStatus.RESOLVED));

        Map<String, Object> result = service.closeBatch(Arrays.asList("EXC-1", "EXC-2"), "admin");

        assertThat(result.get("closedCount")).isEqualTo(1);
        List<Map<String, Object>> skipped = (List<Map<String, Object>>) result.get("skipped");
        assertThat(skipped).hasSize(1);
        assertThat(skipped.get(0)).containsEntry("exceptionNo", "EXC-2")
                .containsEntry("reason", "已处置或已关闭");
    }

    @Test
    @DisplayName("不存在的单跳过并说明原因")
    void skipsMissingExceptions() {
        when(mapper.selectOne(any())).thenReturn(null);

        Map<String, Object> result = service.closeBatch(Collections.singletonList("EXC-404"), "admin");

        assertThat(result.get("closedCount")).isEqualTo(0);
        List<Map<String, Object>> skipped = (List<Map<String, Object>>) result.get("skipped");
        assertThat(skipped).hasSize(1);
        assertThat(skipped.get(0)).containsEntry("reason", "异常单不存在");
        verify(mapper, times(0)).updateById(any(TaskExceptionEntity.class));
    }

    @Test
    @DisplayName("空列表直接拒绝")
    void rejectsEmptyList() {
        assertThatThrownBy(() -> service.closeBatch(Collections.emptyList(), "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("未选择");
        assertThatThrownBy(() -> service.closeBatch(null, "admin"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
