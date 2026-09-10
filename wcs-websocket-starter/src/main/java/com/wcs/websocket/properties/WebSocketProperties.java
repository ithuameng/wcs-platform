package com.wcs.websocket.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * WebSocket 服务配置属性
 */
@ConfigurationProperties(prefix = "wcs.websocket")
public class WebSocketProperties {

    /** 监听端口 */
    private int port = 9090;

    /** WebSocket 路径 */
    private String path = "/ws";

    /** 读空闲超时（秒），超过此时间未收到客户端消息则断开 */
    private int readerIdleTime = 60;

    /** 写空闲超时（秒），超过此时间未发送消息则发送心跳 */
    private int writerIdleTime = 0;

    /** 读写全部空闲超时（秒） */
    private int allIdleTime = 0;

    /** Boss 线程数 */
    private int bossThreads = 1;

    /** Worker 线程数，默认 CPU 核心数 × 2 */
    private int workerThreads = 0;

    /** 最大帧大小（字节） */
    private int maxFrameSize = 65536;

    /** 是否启用 WebSocket 压缩 */
    private boolean compressionEnabled = true;

    /** 连接 backlog */
    private int backlog = 128;

    /** 是否开启 TCP keepalive */
    private boolean tcpKeepalive = true;

    // === Getters & Setters ===

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public int getReaderIdleTime() { return readerIdleTime; }
    public void setReaderIdleTime(int readerIdleTime) { this.readerIdleTime = readerIdleTime; }

    public int getWriterIdleTime() { return writerIdleTime; }
    public void setWriterIdleTime(int writerIdleTime) { this.writerIdleTime = writerIdleTime; }

    public int getAllIdleTime() { return allIdleTime; }
    public void setAllIdleTime(int allIdleTime) { this.allIdleTime = allIdleTime; }

    public int getBossThreads() { return bossThreads; }
    public void setBossThreads(int bossThreads) { this.bossThreads = bossThreads; }

    public int getWorkerThreads() {
        return workerThreads > 0 ? workerThreads : Runtime.getRuntime().availableProcessors() * 2;
    }
    public void setWorkerThreads(int workerThreads) { this.workerThreads = workerThreads; }

    public int getMaxFrameSize() { return maxFrameSize; }
    public void setMaxFrameSize(int maxFrameSize) { this.maxFrameSize = maxFrameSize; }

    public boolean isCompressionEnabled() { return compressionEnabled; }
    public void setCompressionEnabled(boolean compressionEnabled) { this.compressionEnabled = compressionEnabled; }

    public int getBacklog() { return backlog; }
    public void setBacklog(int backlog) { this.backlog = backlog; }

    public boolean isTcpKeepalive() { return tcpKeepalive; }
    public void setTcpKeepalive(boolean tcpKeepalive) { this.tcpKeepalive = tcpKeepalive; }
}