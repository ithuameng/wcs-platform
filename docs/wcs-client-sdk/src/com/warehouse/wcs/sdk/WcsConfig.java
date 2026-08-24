package com.warehouse.wcs.sdk;

/**
 * WCS 客户端配置
 *
 * <p>包含 WCS 服务地址、超时时间等连接参数。</p>
 */
public class WcsConfig {

    /** WCS 服务主机地址 */
    private String host = "127.0.0.1";

    /** WCS 服务端口 */
    private int port = 12000;

    /** 连接超时（毫秒） */
    private int connectTimeout = 5000;

    /** 读取超时（毫秒） */
    private int readTimeout = 10000;

    public WcsConfig() {}

    public WcsConfig(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public WcsConfig(String host, int port, int connectTimeout, int readTimeout) {
        this.host = host;
        this.port = port;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    // ==================== Getter / Setter ====================

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public int getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(int connectTimeout) { this.connectTimeout = connectTimeout; }

    public int getReadTimeout() { return readTimeout; }
    public void setReadTimeout(int readTimeout) { this.readTimeout = readTimeout; }

    /** 获取基础 URL */
    public String getBaseUrl() {
        return "http://" + host + ":" + port;
    }
}