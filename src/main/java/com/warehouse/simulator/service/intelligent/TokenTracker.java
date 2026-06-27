package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Token 消耗追踪器（v4.3）
 * <p>
 * 追踪每次 LLM API 调用的 Token 消耗和成本：
 * - 从 LLM 响应中提取 usage 字段（prompt_tokens, completion_tokens, total_tokens）
 * - 按模型价格估算成本
 * - 提供累计统计查询
 * <p>
 * 模型价格（阿里云百炼，元/千tokens）：
 * - qwen-turbo:  输入 0.3/输出 3.0
 * - qwen-plus:   输入 2.0/输出 8.0
 * - qwen-max:    输入 20.0/输出 60.0
 */
@Component
public class TokenTracker {
    private static final Logger log = LoggerFactory.getLogger(TokenTracker.class);

    /** 累计 Token 计数 */
    private final AtomicLong totalPromptTokens = new AtomicLong(0);
    private final AtomicLong totalCompletionTokens = new AtomicLong(0);
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong totalToolCalls = new AtomicLong(0);

    /** 每次对话的 Token 记录 */
    private final List<TokenUsage> recentUsages = Collections.synchronizedList(new ArrayList<>());
    private static final int MAX_RECENT = 200;

    /** 模型价格表（元/千tokens） */
    private static final Map<String, double[]> MODEL_PRICES = new ConcurrentHashMap<>();
    static {
        // {inputPricePer1k, outputPricePer1k}
        MODEL_PRICES.put("qwen-turbo",  new double[]{0.0003, 0.003});
        MODEL_PRICES.put("qwen-plus",   new double[]{0.002, 0.008});
        MODEL_PRICES.put("qwen-max",    new double[]{0.02, 0.06});
        MODEL_PRICES.put("qwen2.5-72b", new double[]{0.004, 0.012});
    }

    public static class TokenUsage {
        public final String timestamp;
        public final String model;
        public final long promptTokens;
        public final long completionTokens;
        public final long totalTokens;
        public final double estimatedCost;

        public TokenUsage(String model, long prompt, long completion) {
            this.timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            this.model = model;
            this.promptTokens = prompt;
            this.completionTokens = completion;
            this.totalTokens = prompt + completion;
            this.estimatedCost = estimateCost(model, prompt, completion);
        }
    }

    /**
     * 记录一次 LLM 调用的 Token 消耗
     * @param model 模型名
     * @param responseJson LLM 原始响应 JSON（包含 usage 字段）
     */
    public void recordUsage(String model, String responseJson) {
        try {
            if (responseJson == null || responseJson.isEmpty()) return;
            cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject(responseJson);
            cn.hutool.json.JSONObject usage = resp.getJSONObject("usage");
            if (usage == null) {
                // 尝试从根级别找（流式响应在 stream_options 里）
                return;
            }
            long prompt = usage.getLong("prompt_tokens", 0L);
            long completion = usage.getLong("completion_tokens", 0L);
            long total = usage.getLong("total_tokens", prompt + completion);

            if (total > 0) {
                totalPromptTokens.addAndGet(prompt);
                totalCompletionTokens.addAndGet(completion);
                totalRequests.incrementAndGet();

                TokenUsage record = new TokenUsage(model, prompt, completion);
                recentUsages.add(record);
                while (recentUsages.size() > MAX_RECENT) {
                    recentUsages.remove(0);
                }

                log.debug("[TokenTracker] {} | prompt={} completion={} total={} cost=¥{:.6f}",
                        model, prompt, completion, total, record.estimatedCost);
            }
        } catch (Exception e) {
            log.warn("[TokenTracker] 解析 usage 失败: {}", e.getMessage());
        }
    }

    /** 记录工具调用次数 */
    public void recordToolCall() {
        totalToolCalls.incrementAndGet();
    }

    /** 获取累计统计 */
    public JSONObject getStats() {
        JSONObject stats = new JSONObject();
        stats.set("totalRequests", totalRequests.get());
        stats.set("totalPromptTokens", totalPromptTokens.get());
        stats.set("totalCompletionTokens", totalCompletionTokens.get());
        stats.set("totalTokens", totalPromptTokens.get() + totalCompletionTokens.get());
        stats.set("totalToolCalls", totalToolCalls.get());

        // 计算总成本
        double totalCost = 0;
        for (TokenUsage u : recentUsages) {
            totalCost += u.estimatedCost;
        }
        stats.set("estimatedTotalCostYuan", Math.round(totalCost * 10000.0) / 10000.0);

        // 最近N条详情
        cn.hutool.json.JSONArray recent = new cn.hutool.json.JSONArray();
        int start = Math.max(0, recentUsages.size() - 20);
        for (int i = start; i < recentUsages.size(); i++) {
            TokenUsage u = recentUsages.get(i);
            JSONObject item = new JSONObject();
            item.set("time", u.timestamp);
            item.set("promptTokens", u.promptTokens);
            item.set("completionTokens", u.completionTokens);
            item.set("costYuan", Math.round(u.estimatedCost * 1000000.0) / 1000000.0);
            recent.add(item);
        }
        stats.set("recentUsages", recent);

        return stats;
    }

    /** 估算成本 */
    public static double estimateCost(String model, long promptTokens, long completionTokens) {
        double[] prices = MODEL_PRICES.getOrDefault(model, new double[]{0.002, 0.008});
        return (promptTokens / 1000.0 * prices[0]) + (completionTokens / 1000.0 * prices[1]);
    }

    /** 获取当前 Token 消耗摘要 */
    public String getSummary() {
        return String.format("已请求%d次 | 输入%dk tokens 输出%dk tokens | 工具调用%d次 | 估算成本¥%.4f",
                totalRequests.get(),
                totalPromptTokens.get() / 1000,
                totalCompletionTokens.get() / 1000,
                totalToolCalls.get(),
                getStats().getDouble("estimatedTotalCostYuan", (double) 0));
    }
}
