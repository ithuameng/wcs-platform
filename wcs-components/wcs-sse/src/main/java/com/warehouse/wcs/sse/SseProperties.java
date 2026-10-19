package com.warehouse.wcs.sse;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SSE 框架配置（前缀 {@code wcs.sse}）。
 *
 * <pre>
 * wcs.sse.path         连接端点路径（默认 /sse/stream）
 * wcs.sse.heartbeat-ms 心跳间隔 ms（默认 20000，0 关闭）
 * wcs.sse.timeout-ms   单连接最长保持 ms（默认 30 分钟，需大于心跳间隔）
 * wcs.sse.max-clients  最大并发连接数（默认 512）
 * </pre>
 */
@ConfigurationProperties(prefix = "wcs.sse")
public class SseProperties {

    /** 连接端点路径 */
    private String path = "/sse/stream";

    /** 心跳间隔(ms)，0 表示关闭心跳 */
    private long heartbeatMs = 20_000L;

    /** 连接最长保持时间(ms) */
    private long timeoutMs = 1_800_000L;

    /** 最大同时连接数（超出后新连接直接拒绝） */
    private int maxClients = 512;

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public long getHeartbeatMs() {
        return heartbeatMs;
    }

    public void setHeartbeatMs(long heartbeatMs) {
        this.heartbeatMs = heartbeatMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public int getMaxClients() {
        return maxClients;
    }

    public void setMaxClients(int maxClients) {
        this.maxClients = maxClients;
    }
}
