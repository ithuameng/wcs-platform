package com.warehouse.wcs.sse;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * SSE 连接端点。
 *
 * <p>浏览器 / HTTP 客户端访问：
 * <pre>
 *   GET {context-path}/sse/stream?topics=rfid,alarm&amp;clientId=xxx
 *   Accept: text/event-stream
 * </pre>
 * 不传 {@code topics} 表示不订阅任何 topic（收不到广播），仅保持连接。
 *
 * <p>前端建议使用原生 {@code EventSource}（自带断线自动重连）。
 */
@RestController
public class SseController {

    private final SseHub hub;

    public SseController(SseHub hub) {
        this.hub = hub;
    }

    @GetMapping(value = "${wcs.sse.path:/sse/stream}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestParam(name = "topics", required = false) String topics,
            @RequestParam(name = "clientId", required = false) String clientId) {
        Set<String> topicSet = (topics == null || topics.isBlank())
                ? Collections.emptySet()
                : Arrays.stream(topics.split(","))
                        .map(String::trim)
                        .filter(t -> !t.isEmpty())
                        .collect(Collectors.toSet());
        return hub.connect(clientId, topicSet);
    }
}
