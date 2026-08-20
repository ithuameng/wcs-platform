package com.warehouse.wcs.controller;

import com.warehouse.wcs.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 全局异常处理器单元测试
 */
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    // ==================== ServiceException ====================

    @Test
    void handleServiceException_withCode_returnsOkWithErrorBody() {
        ServiceException ex = new ServiceException("库存不足", 1001);

        ResponseEntity<Map<String, Object>> resp = handler.handleServiceException(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body).containsEntry("success", false);
        assertThat(body).containsEntry("code", 1001);
        assertThat(body).containsEntry("message", "库存不足");
        assertThat(body).doesNotContainKey("detail");
    }

    @Test
    void handleServiceException_withoutCode_defaultsTo500() {
        ServiceException ex = new ServiceException("无错误码");

        ResponseEntity<Map<String, Object>> resp = handler.handleServiceException(ex);

        assertThat(resp.getBody()).containsEntry("code", 500);
    }

    @Test
    void handleServiceException_withDetailMessage_includesDetail() {
        ServiceException ex = new ServiceException("编排失败");
        ex.setDetailMessage("NullPointer at line 42");

        ResponseEntity<Map<String, Object>> resp = handler.handleServiceException(ex);

        assertThat(resp.getBody()).containsEntry("detail", "NullPointer at line 42");
    }

    @Test
    void handleServiceException_nullCode_returns500() {
        ServiceException ex = new ServiceException();
        ex.setMessage("空构造");

        ResponseEntity<Map<String, Object>> resp = handler.handleServiceException(ex);

        assertThat(resp.getBody()).containsEntry("code", 500);
    }

    // ==================== NoSuchElementException ====================

    @Test
    void handleNotFound_returns404WithStandardBody() {
        NoSuchElementException ex = new NoSuchElementException("场景不存在");

        ResponseEntity<Map<String, Object>> resp = handler.handleNotFound(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body).containsEntry("success", false);
        assertThat(body).containsEntry("message", "场景不存在");
    }

    // ==================== IllegalArgumentException ====================

    @Test
    void handleBadRequest_returns400WithStandardBody() {
        IllegalArgumentException ex = new IllegalArgumentException("参数不合法: aisleCode 为空");

        ResponseEntity<Map<String, Object>> resp = handler.handleBadRequest(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body).containsEntry("success", false);
        assertThat(body).containsEntry("message", "参数不合法: aisleCode 为空");
    }

    // ==================== RuntimeException ====================

    @Test
    void handleRuntime_returns500WithMessage() {
        RuntimeException ex = new RuntimeException("数据库连接超时");

        ResponseEntity<Map<String, Object>> resp = handler.handleRuntime(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(resp.getBody()).containsEntry("success", false);
        assertThat(resp.getBody()).containsEntry("message", "数据库连接超时");
    }

    // ==================== Generic Exception ====================

    @Test
    void handleGeneric_returns500WithInternalError() {
        Exception ex = new Exception("未知错误");

        ResponseEntity<Map<String, Object>> resp = handler.handleGeneric(ex);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(resp.getBody()).containsEntry("success", false);
        assertThat(resp.getBody()).containsEntry("message", "服务器内部错误");
    }
}
