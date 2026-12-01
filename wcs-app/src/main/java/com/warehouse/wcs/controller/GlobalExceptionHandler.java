package com.warehouse.wcs.controller;

import com.warehouse.wcs.exception.ServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * 全局异常处理
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<Map<String, Object>> handleServiceException(ServiceException e) {
        log.warn("业务异常: code={}, message={}", e.getCode(), e.getMessage());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("code", e.getCode() != null ? e.getCode() : 500);
        body.put("message", e.getMessage());
        if (e.getDetailMessage() != null) {
            body.put("detail", e.getDetailMessage());
        }
        return ResponseEntity.status(HttpStatus.OK).body(body);
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(NoSuchElementException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(IllegalArgumentException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException e) {
        log.error("运行时异常", e);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    @ExceptionHandler({AsyncRequestNotUsableException.class, HttpMessageNotWritableException.class})
    public void handleAsyncResponseUnusable(Exception e) {
        // SSE 等异步长连接客户端断开是常态：response 已不可用/已 committed，
        // 此时既无法写 {success:false} 也无必要，静默记录即可，避免二次异常刷屏。
        log.debug("异步响应不可用（常见于 SSE 客户端断开），忽略: {}", e.getMessage());
    }

    @ExceptionHandler(IOException.class)
    public void handleIoException(IOException e, HttpServletResponse response) {
        // 流式响应（SSE）建立后客户端断开时，Tomcat 会发起 async error dispatch，
        // 直接带出 SseEmitter.send 写入时抛出的 IOException（业务层 catch 拦不住这一步）。
        // 此时响应头已提交（text/event-stream），无法也不应再写 {success:false}，静默记录即可。
        if (response.isCommitted()) {
            log.debug("流式响应已提交后连接中断（SSE 客户端断开等），忽略: {}", e.getMessage());
            return;
        }
        log.error("未知异常", e);
    }

    /**
     * 未匹配到任何 Controller 的路径。
     *
     * <p>Spring Boot 3.2+ 起，未匹配路径会交给静态资源 handler 并抛
     * {@link NoResourceFoundException}；若被 {@link #handleGeneric} 兜底，一个「接口不存在」
     * 会伪装成 500，误导排查方向。这里还原为 404。</p>
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResource(NoResourceFoundException e,
                                                               HttpServletRequest request) {
        log.warn("接口不存在: {} {}", request.getMethod(), request.getRequestURI());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", "接口不存在: " + request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception e) {
        log.error("未知异常", e);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", "服务器内部错误");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
