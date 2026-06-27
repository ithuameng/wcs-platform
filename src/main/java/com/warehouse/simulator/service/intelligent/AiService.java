package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.simulator.config.AiConfig;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/**
 * AI 助手核心服务（v3.10）
 * <p>
 * 负责与 LLM（OpenAI 兼容 API）的交互，
 * 包括 Function Calling 的递归调用调度。
 * <p>
 * 工具定义和执行已迁移到：
 * <ul>
 *   <li>{@link ToolRegistry} — 工具注册与调度中心</li>
 *   <li>{@code tools/} 目录下的独立 {@code @Component} 类 — 具体工具实现</li>
 * </ul>
 * 本类只保留核心 LLM 交互逻辑。
 *
 * @see ToolRegistry
 * @see AiTool
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    /** Function Calling 最大递归深度，防止死循环 */
    private static final int MAX_CALL_DEPTH = 10;

    private final AiConfig aiConfig;
    private final ToolRegistry toolRegistry;
    private final TokenTracker tokenTracker;

    public AiService(AiConfig aiConfig, ToolRegistry toolRegistry, TokenTracker tokenTracker) {
        this.aiConfig = aiConfig;
        this.toolRegistry = toolRegistry;
        this.tokenTracker = tokenTracker;
    }

    // ════════════════════════════════════════════════════════════
    // 公开接口
    // ════════════════════════════════════════════════════════════

    /**
     * 用户对话入口
     *
     * @param userMessage 用户输入
     * @param history     对话历史（每条 Map 含 "role" 和 "content" 键）
     * @return AI 回复文本
     */
    public String chat(String userMessage, List<Map<String, Object>> history) {
        if (!aiConfig.isReady()) {
            return "[!] AI 服务未配置或 API Key 无效，请检查 application.yml 中 agv.ai.* 配置。";
        }

        // 构建消息列表：系统提示 → 历史 → 当前用户消息
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(buildSystemMessage());
        if (history != null && !history.isEmpty()) {
            // 控制历史轮数
            int maxMessages = aiConfig.getMaxHistoryRounds() * 2;
            int start = Math.max(0, history.size() - maxMessages);
            messages.addAll(history.subList(start, history.size()));
        }
        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);
        messages.add(userMsg);

        try {
            return callLlm(messages, 0);
        } catch (Exception e) {
            log.error("[AiService] 对话失败", e);
            return "[!] AI 调用失败: " + e.getMessage();
        }
    }

    /**
     * 流式对话入口（v4.3 新增）
     * <p>
     * 每次收到 LLM 流式输出 chunk 时调用 onChunk 回调，
     * 流结束后调用 onComplete 回调返回完整文本。
     *
     * @param userMessage 用户输入
     * @param history     对话历史
     * @param onChunk     增量文本回调（每次收到新 token 时触发）
     * @param onComplete  完成回调（接收完整回复文本）
     * @param onError     错误回调
     */
    public void chatStream(String userMessage, List<Map<String, Object>> history,
                           Consumer<String> onChunk,
                           Consumer<String> onComplete,
                           Consumer<String> onError) {
        if (!aiConfig.isReady()) {
            onError.accept("AI 服务未配置或 API Key 无效");
            return;
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(buildSystemMessage());
        if (history != null && !history.isEmpty()) {
            int maxMessages = aiConfig.getMaxHistoryRounds() * 2;
            int start = Math.max(0, history.size() - maxMessages);
            messages.addAll(history.subList(start, history.size()));
        }
        Map<String, Object> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", userMessage);
        messages.add(userMsg);

        // 在后台线程执行流式请求
        new Thread(() -> {
            try {
                String fullResponse = streamLlm(messages, onChunk);
                onComplete.accept(fullResponse);
            } catch (Exception e) {
                log.error("[AiService] 流式对话失败", e);
                onError.accept(e.getMessage());
            }
        }, "ai-stream-request").start();
    }

    /**
     * SSE 流式请求（v4.3）
     * <p>
     * 向 LLM API 发送 stream=true 请求，解析 SSE 事件流。
     * 每个 data chunk 解析后调用 onChunk 回调。
     * 注意：当前流式模式不支持 Function Calling（需先 callLlm 检查 tool_calls）。
     *
     * @return 完整的助理回复文本
     */
    private String streamLlm(List<Map<String, Object>> messages, Consumer<String> onChunk) throws IOException {
        JSONObject body = new JSONObject();
        body.set("model", aiConfig.getModel());
        body.set("messages", messages);
        body.set("stream", true);
        body.set("stream_options", new JSONObject().set("include_usage", true));

        String url = aiConfig.getChatEndpoint();
        HttpURLConnection conn = null;
        StringBuilder fullContent = new StringBuilder();

        try {
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + aiConfig.getApiKey());
            conn.setDoOutput(true);
            conn.setConnectTimeout(aiConfig.getTimeout() * 1000);
            conn.setReadTimeout(aiConfig.getTimeout() * 1000);

            // 写入请求体
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int status = conn.getResponseCode();
            if (status != 200) {
                String errBody = readStream(conn.getErrorStream());
                log.error("[AiService] 流式请求失败: status={}, key={}", status, aiConfig.getMaskedApiKey());
                throw new IOException("LLM API " + status + ": " + (errBody.length() > 300 ? errBody.substring(0, 300) + "..." : errBody));
            }

            // 逐行解析 SSE
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("data: ")) {
                        String data = line.substring(6).trim();
                        if ("[DONE]".equals(data)) break;

                        try {
                            JSONObject chunk = JSONUtil.parseObj(data);
                            JSONArray choices = chunk.getJSONArray("choices");
                            if (choices != null && !choices.isEmpty()) {
                                JSONObject choice = choices.getJSONObject(0);
                                JSONObject delta = choice.getJSONObject("delta");
                                if (delta != null) {
                                    String content = delta.getStr("content");
                                    if (content != null && !content.isEmpty()) {
                                        fullContent.append(content);
                                        onChunk.accept(content);
                                    }
                                }
                            }
                        } catch (Exception e) {
                            // 跳过无法解析的 chunk
                            log.trace("[AiService] 跳过无法解析的 SSE chunk: {}", data);
                        }
                    }
                }
            }
        } finally {
            if (conn != null) conn.disconnect();
        }

        if (fullContent.length() == 0) {
            return "[!] LLM 返回空内容。";
        }
        return fullContent.toString();
    }

    /** 从 InputStream 读取全部内容 */
    private String readStream(InputStream is) throws IOException {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    // ════════════════════════════════════════════════════════════
    // LLM 调用（支持 Function Calling 递归）
    // ════════════════════════════════════════════════════════════

    /**
     * 调用 LLM，处理工具调用递归
     *
     * @param messages 消息列表
     * @param depth    当前递归深度
     * @return 最终回复文本
     */
    private String callLlm(List<Map<String, Object>> messages, int depth) throws IOException {
        if (depth >= MAX_CALL_DEPTH) {
            log.warn("[AiService] 达到最大递归深度 {}，返回最后 content", MAX_CALL_DEPTH);
            return "[!] 工具调用递归过深，已中止。（最多 " + MAX_CALL_DEPTH + " 轮）";
        }

        // 构建请求体
        JSONObject body = new JSONObject();
        body.set("model", aiConfig.getModel());
        body.set("messages", messages);

        // 附带工具定义
        JSONArray toolDefs = toolRegistry.getToolDefinitions();
        if (toolDefs != null && !toolDefs.isEmpty()) {
            body.set("tools", toolDefs);
            body.set("tool_choice", "auto");
        }

        String responseJson = httpPost(aiConfig.getChatEndpoint(), body.toString(), aiConfig.getTimeout() * 1000);
        JSONObject response = JSONUtil.parseObj(responseJson);

        // 记录 Token 消耗
        tokenTracker.recordUsage(aiConfig.getModel(), responseJson);

        // 解析 choices
        JSONArray choices = response.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            log.error("[AiService] LLM 返回无 choices: {}", responseJson);
            return "[!] LLM 返回异常，无有效回复。";
        }

        JSONObject firstChoice = choices.getJSONObject(0);
        JSONObject message = firstChoice.getJSONObject("message");
        if (message == null) {
            log.error("[AiService] LLM 返回无 message: {}", responseJson);
            return "[!] LLM 返回异常，无消息内容。";
        }

        // 检查是否有 tool_calls
        JSONArray toolCalls = message.getJSONArray("tool_calls");

        if (toolCalls != null && !toolCalls.isEmpty()) {
            // 有工具调用：将 assistant 消息加入历史
            Map<String, Object> assistantMsg = new LinkedHashMap<>();
            assistantMsg.put("role", "assistant");
            assistantMsg.put("content", message.getStr("content", ""));
            assistantMsg.put("tool_calls", message.get("tool_calls"));
            messages.add(assistantMsg);

            // 执行每个工具调用并添加 tool 消息
            for (int i = 0; i < toolCalls.size(); i++) {
                JSONObject toolCall = toolCalls.getJSONObject(i);
                String callId = toolCall.getStr("id");
                JSONObject func = toolCall.getJSONObject("function");
                String funcName = func.getStr("name");
                String funcArgs = func.getStr("arguments");

                log.info("[AiService] 工具调用 [{}/{}]: {} args={}", depth + 1, funcName, funcName, funcArgs);
                tokenTracker.recordToolCall();

                String toolResult = toolRegistry.execute(funcName, funcArgs);

                Map<String, Object> toolMsg = new LinkedHashMap<>();
                toolMsg.put("role", "tool");
                toolMsg.put("tool_call_id", callId);
                toolMsg.put("content", toolResult);
                messages.add(toolMsg);
            }

            // 递归调用 LLM 获取最终回复
            return callLlm(messages, depth + 1);
        }

        // 无工具调用，返回纯文本
        return parseContent(message);
    }

    // ════════════════════════════════════════════════════════════
    // 辅助方法
    // ════════════════════════════════════════════════════════════

    /**
     * 构建系统消息
     */
    private Map<String, Object> buildSystemMessage() {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("role", "system");
        msg.put("content", aiConfig.getSystemPrompt());
        return msg;
    }

    /**
     * 从 assistant message 中提取文本内容
     */
    private String parseContent(JSONObject message) {
        String content = message.getStr("content");
        if (content != null && !content.isEmpty()) {
            return content;
        }
        // 尝试从 refusal 或其他字段解析
        return "[!] LLM 返回空内容。";
    }

    // ════════════════════════════════════════════════════════════
    // HTTP 客户端
    // ════════════════════════════════════════════════════════════

    /**
     * HTTP POST 请求
     */
    private String httpPost(String url, String body, int timeoutMs) throws IOException {
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;
        try {
            httpClient = HttpClients.createDefault();
            RequestConfig config = RequestConfig.custom()
                    .setConnectTimeout(timeoutMs)
                    .setConnectionRequestTimeout(timeoutMs)
                    .setSocketTimeout(timeoutMs)
                    .build();

            HttpPost post = new HttpPost(url);
            post.setConfig(config);
            post.setHeader("Content-Type", "application/json");
            post.setHeader("Authorization", "Bearer " + aiConfig.getApiKey());
            post.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));

            response = httpClient.execute(post);
            String result = EntityUtils.toString(response.getEntity(), "UTF-8");

            int status = response.getStatusLine().getStatusCode();
            if (status != 200) {
                // 日志中不输出完整 API Key
                log.error("[AiService] LLM API 调用失败: status={}, key={}", status, aiConfig.getMaskedApiKey());
                throw new IOException("LLM API " + status + ": " + (result.length() > 500 ? result.substring(0, 500) + "..." : result));
            }
            return result;
        } finally {
            if (response != null) { try { response.close(); } catch (IOException e) { /* ignore */ } }
            if (httpClient != null) { try { httpClient.close(); } catch (IOException e) { /* ignore */ } }
        }
    }

    // ════════════════════════════════════════════════════════════
    // 工具实现已全部迁移到 tools/ 目录下的独立 @Component 类（v3.10）
    // ════════════════════════════════════════════════════════════
}
