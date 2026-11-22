package com.warehouse.wcs.sse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * SSE 服务端枢纽 —— 统一管理客户端连接、心跳保活、快照补发与广播发布。
 *
 * <p>核心模型：
 * <ul>
 *   <li><b>Topic 订阅</b>：客户端连接时声明感兴趣的 topic 集合，服务端
 *       {@link #publish} 时仅推送给订阅了该 topic 的连接；</li>
 *   <li><b>连接快照</b>：业务方通过 {@link #registerSnapshotProvider} 注册
 *       topic 对应的快照提供者，新连接建立时立即补发当前现状（事件名 {@code SNAPSHOT}）；</li>
 *   <li><b>心跳保活</b>：按配置间隔向所有连接发送 SSE 注释（{@code :ping}），
 *       保持代理与浏览器连接不被回收；</li>
 *   <li><b>自动清理</b>：连接完成/超时/异常时自动移除，无需业务方干预。</li>
 * </ul>
 *
 * <p>本类由 {@link SseAutoConfiguration} 以 {@code @Bean} 方式注册，业务方请注入
 * {@link SsePushService}（发布门面），不要直接依赖本类。
 */
public class SseHub {

    private static final Logger log = LoggerFactory.getLogger(SseHub.class);

    /** 连接建立时补发快照统一使用的事件名 */
    public static final String SNAPSHOT_EVENT = "SNAPSHOT";

    private final ObjectMapper objectMapper;
    private final SseProperties properties;
    private final AtomicLong idSeq = new AtomicLong();

    /** clientId → 订阅（含 SseEmitter 与 topic 集合） */
    private final ConcurrentHashMap<String, SseSubscription> clients = new ConcurrentHashMap<>();

    /** topic → 连接快照提供者 */
    private final ConcurrentHashMap<String, SseSnapshotProvider> snapshotProviders = new ConcurrentHashMap<>();

    private ScheduledExecutorService heartbeatScheduler;

    public SseHub(ObjectMapper objectMapper, SseProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @PostConstruct
    void startHeartbeat() {
        if (properties.getHeartbeatMs() <= 0) {
            return;
        }
        heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeatScheduler.scheduleAtFixedRate(this::heartbeat,
                properties.getHeartbeatMs(), properties.getHeartbeatMs(), TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void shutdown() {
        if (heartbeatScheduler != null) {
            heartbeatScheduler.shutdownNow();
        }
        clients.values().forEach(sub -> sub.emitter.complete());
        clients.clear();
    }

    /**
     * 建立一条 SSE 连接。
     *
     * @param clientId 客户端标识（可选；建议使用浏览器会话唯一 ID，便于断线重连后复用）
     * @param topics   订阅的 topic 集合
     * @return 待 Controller 返回的 SseEmitter
     */
    public SseEmitter connect(String clientId, Set<String> topics) {
        if (clients.size() >= properties.getMaxClients()) {
            throw new IllegalStateException("SSE 连接数已达上限: " + properties.getMaxClients());
        }
        String cid = (clientId == null || clientId.isBlank())
                ? "sse-" + idSeq.incrementAndGet()
                : clientId.trim();
        SseEmitter emitter = new SseEmitter(properties.getTimeoutMs());
        SseSubscription sub = new SseSubscription(cid, emitter, topics);
        clients.put(cid, sub);

        // 回调按"订阅实例"条件移除：客户端复用 clientId 重连时，connect 覆盖旧订阅，
        // 旧连接的迟到回调不能误删新连接（见 remove）
        emitter.onCompletion(() -> remove(sub));
        emitter.onTimeout(() -> remove(sub));
        emitter.onError(err -> remove(sub));

        // 连接建立：立即补发各订阅 topic 的当前快照（解决"仅变化时推送"导致新连接拿不到现状）
        for (String topic : topics) {
            SseSnapshotProvider provider = snapshotProviders.get(topic);
            if (provider != null) {
                Object snapshot = provider.snapshotFor(topic);
                if (snapshot != null) {
                    String snapshotJson = toJson(snapshot);
                    if (snapshotJson != null) {
                        send(sub, SNAPSHOT_EVENT, snapshotJson);
                    }
                }
            }
        }
        log.info("SSE 客户端已连接 id={} topics={} 当前连接数={}", cid, topics, clients.size());
        return emitter;
    }

    /**
     * 向订阅了指定 topic 的所有客户端广播一条事件。
     *
     * @param topic     订阅主题
     * @param eventName SSE 事件名（前端 {@code event.type}）
     * @param data      业务数据（序列化为 JSON，作为 {@code event.data}）
     */
    public void publish(String topic, String eventName, Object data) {
        if (data == null) {
            return;
        }
        String json = toJson(data);
        if (json == null) {
            return;
        }
        for (SseSubscription sub : clients.values()) {
            if (sub.topics.contains(topic)) {
                send(sub, eventName, json);
            }
        }
    }

    /** 注册指定 topic 的连接快照提供者（重复注册覆盖） */
    public void registerSnapshotProvider(String topic, SseSnapshotProvider provider) {
        snapshotProviders.put(topic, provider);
    }

    /** 当前在线客户端数 */
    public int activeClients() {
        return clients.size();
    }

    // ==================== 内部实现 ====================

    private void heartbeat() {
        for (SseSubscription sub : clients.values()) {
            synchronized (sub) {
                try {
                    sub.emitter.send(SseEmitter.event().comment("ping"));
                } catch (IOException e) {
                    remove(sub);
                }
            }
        }
    }

    /** 发送事件；失败（连接已断开）则清理该连接。json 已由调用方序列化 */
    private void send(SseSubscription sub, String eventName, String json) {
        synchronized (sub) {
            try {
                sub.emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(json, MediaType.APPLICATION_JSON));
            } catch (IOException e) {
                remove(sub);
            }
        }
    }

    /**
     * 移除一条连接（幂等）。
     *
     * <p>注意：这里<b>不</b>再调用 {@code emitter.complete()}。本方法仅在连接已结束/已断开的
     * 回调路径（onCompletion/onTimeout/onError、心跳或 send 失败）被调用，此时 response 已不可用，
     * 主动 complete 会在 Tomcat 异步线程触发 {@code AsyncRequestNotUsableException} 刷屏；
     * Spring 异步机制会自行完成请求收尾与资源释放。
     *
     * <p>按<b>订阅实例</b>条件移除：客户端复用 clientId 重连时，{@link #connect} 会用新订阅覆盖
     * map 中的旧订阅；旧连接稍后触发的回调若按 id 无条件删，会把新连接误删（表现为复用 id 的
     * 客户端收不到推送）。故用 {@code remove(key, value)}，仅当 map 中仍是该实例时才删除。
     */
    private void remove(SseSubscription sub) {
        if (clients.remove(sub.clientId, sub)) {
            log.debug("SSE 客户端断开 id={} 当前连接数={}", sub.clientId, clients.size());
        }
    }

    private String toJson(Object data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            log.error("SSE 推送数据序列化失败: {}", data, e);
            return null;
        }
    }

    /** 单条客户端订阅 */
    private static final class SseSubscription {
        final String clientId;
        final SseEmitter emitter;
        final Set<String> topics;

        SseSubscription(String clientId, SseEmitter emitter, Set<String> topics) {
            this.clientId = clientId;
            this.emitter = emitter;
            this.topics = topics;
        }
    }
}
