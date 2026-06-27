package com.warehouse.simulator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 助手配置（v3.4）
 * <p>
 * 读取 application.yml 中 agv.ai.* 配置项，
 * 支持 OpenAI / Azure / Ollama 等兼容 API。
 */
@Component
@ConfigurationProperties(prefix = "agv.ai")
public class AiConfig {

    /** 是否启用 AI 助手面板 */
    private boolean enabled = true;

    /** OpenAI 兼容 API 的 base URL */
    private String baseUrl = "https://api.openai.com/v1";

    /** API Key（必填） */
    private String apiKey = "";

    /** 模型名称，如 gpt-3.5-turbo / gpt-4 / qwen-turbo */
    private String model = "gpt-3.5-turbo";

    /** 系统角色提示词 */
    private String systemPrompt = "你是 AGV 仓储调度系统 WCS 的 AI 运维助手。";

    /** 请求超时秒数 */
    private int timeout = 30;

    /** 对话历史最大保留轮数 */
    private int maxHistoryRounds = 10;

    /** 是否启用 streaming 流式输出 */
    private boolean streaming = true;

    // ── getters / setters ──

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }

    public int getTimeout() { return timeout; }
    public void setTimeout(int timeout) { this.timeout = timeout; }

    public int getMaxHistoryRounds() { return maxHistoryRounds; }
    public void setMaxHistoryRounds(int maxHistoryRounds) { this.maxHistoryRounds = maxHistoryRounds; }

    public boolean isStreaming() { return streaming; }
    public void setStreaming(boolean streaming) { this.streaming = streaming; }

    /** 是否已正确配置 API Key（不是占位符） */
    public boolean isReady() {
        return enabled
                && apiKey != null
                && !apiKey.trim().isEmpty()
                && !apiKey.contains("your-key");
    }

    /**
     * 获取脱敏后的 API Key（日志/UI 显示用）
     * 规则：保留前6后4字符，中间用 *** 替代
     * 例：sk-ws-H.RPPPRRH.4sV5... → sk-ws-***...sV5
     */
    public String getMaskedApiKey() {
        if (apiKey == null || apiKey.isEmpty()) return "<未配置>";
        if (apiKey.length() <= 10) return apiKey.charAt(0) + "***" + apiKey.charAt(apiKey.length() - 1);
        return apiKey.substring(0, 6) + "****" + apiKey.substring(apiKey.length() - 4);
    }

    /** 获取完整的 chat completions 端点 */
    public String getChatEndpoint() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/chat/completions";
    }

    /** 获取 embeddings 端点（用于 RAG 语义搜索） */
    public String getEmbeddingsEndpoint() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/embeddings";
    }
}
