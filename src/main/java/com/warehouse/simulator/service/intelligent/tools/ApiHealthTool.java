package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.entity.ApiLogEntity;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.wms.ApiLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * api_health 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 * 查询 WMS + RCS 接口调用日志并分析健康状态。
 */
@Component
public class ApiHealthTool implements AiTool {
    private final ApiLogService apiLogService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ApiHealthTool.class);

    public ApiHealthTool(ApiLogService apiLogService, ToolRegistry toolRegistry) {
        this.apiLogService = apiLogService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("api_health", this::execute);
        log.info("[ApiHealthTool] 已注册");
    }

    @Override
    public String getName() {
        return "api_health";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("api_health");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("api_health");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    int limit = args.getInt("limit", 100);
                    String filterApiPath = args.getStr("filterApiPath", null);

                    List<ApiLogEntity> logs = apiLogService.query(null, null, null, null, Math.min(limit, 1000));

                    if (logs.isEmpty()) {
                        JSONObject empty = new JSONObject();
                        empty.set("message", "暂无接口调用日志（WMS+RCS）");
                        return empty.toString();
                    }

                    // 按 API 路径聚合
                    Map<String, int[]> apiStats = new LinkedHashMap<>(); // apiPath -> [total, success, failed, totalMs]
                    Map<String, List<String>> apiErrors = new LinkedHashMap<>();

                    for (ApiLogEntity log : logs) {
                        String path = log.getApiPath() != null ? log.getApiPath() : "未知";
                        if (filterApiPath != null && !path.contains(filterApiPath)) continue;

                        apiStats.computeIfAbsent(path, k -> new int[4]);
                        int[] s = apiStats.get(path);
                        s[0]++; // total
                        if (log.getSuccess() != null && log.getSuccess() == 1) {
                            s[1]++; // success
                        } else {
                            s[2]++; // failed
                        }
                        if (log.getDurationMs() != null) {
                            s[3] += log.getDurationMs(); // totalMs
                        }
                        // 收集失败原因
                        if (log.getErrorMessage() != null && !log.getErrorMessage().isEmpty()
                                && (log.getSuccess() == null || log.getSuccess() == 0)) {
                            apiErrors.computeIfAbsent(path, k -> new ArrayList<>()).add(log.getErrorMessage());
                        }
                    }

                    JSONObject result = new JSONObject();
                    result.set("analyzedLogs", logs.size());
                    result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    // 总体指标
                    int totalOk = 0, totalFail = 0;
                    long totalMs = 0;
                    for (int[] s : apiStats.values()) { totalOk += s[1]; totalFail += s[2]; totalMs += s[3]; }
                    int totalCalls = totalOk + totalFail;
                    result.set("totalCalls", totalCalls);
                    result.set("successRate", totalCalls > 0
                            ? Math.round((double) totalOk / totalCalls * 1000) / 10.0 : 0);
                    result.set("avgDurationMs", totalCalls > 0
                            ? Math.round((double) totalMs / totalCalls) : 0);

                    // 按 API 路径明细
                    JSONArray apiDetails = new JSONArray();
                    List<String> alertApis = new ArrayList<>();
                    for (Map.Entry<String, int[]> e : apiStats.entrySet()) {
                        int[] s = e.getValue();
                        JSONObject api = new JSONObject();
                        api.set("apiPath", e.getKey());
                        api.set("total", s[0]);
                        api.set("success", s[1]);
                        api.set("failed", s[2]);
                        double rate = s[0] > 0 ? (double) s[1] / s[0] * 100 : 0;
                        api.set("successRate", Math.round(rate * 10) / 10.0);
                        api.set("avgDurationMs", s[0] > 0 ? Math.round((double) s[3] / s[0]) : 0);

                        // 失败原因 Top3
                        List<String> errs = apiErrors.getOrDefault(e.getKey(), Collections.emptyList());
                        if (!errs.isEmpty()) {
                            Map<String, Integer> errCounts = new LinkedHashMap<>();
                            for (String err : errs) {
                                String shortErr = err.length() > 80 ? err.substring(0, 80) + "..." : err;
                                errCounts.merge(shortErr, 1, Integer::sum);
                            }
                            List<Map.Entry<String, Integer>> topErrors = errCounts.entrySet().stream()
                                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                                    .limit(3).collect(java.util.stream.Collectors.toList());
                            JSONArray topE = new JSONArray();
                            for (Map.Entry<String, Integer> te : topErrors) {
                                JSONObject ei = new JSONObject();
                                ei.set("error", te.getKey());
                                ei.set("count", te.getValue());
                                topE.add(ei);
                            }
                            api.set("topErrors", topE);
                        }
                        apiDetails.add(api);

                        if (rate < 95) alertApis.add(e.getKey() + " (成功率" + String.format("%.0f%%", rate) + ")");
                    }
                    result.set("apiDetails", apiDetails);

                    // 告警
                    JSONArray alerts = new JSONArray();
                    if (!alertApis.isEmpty()) {
                        for (String a : alertApis) alerts.add("[注意] " + a);
                    }
                    if (result.getDouble("avgDurationMs") > 3000) {
                        alerts.add("[注意] 全局平均耗时 " + result.getInt("avgDurationMs") + "ms 偏高");
                    }
                    result.set("alerts", alerts);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[api_health] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
