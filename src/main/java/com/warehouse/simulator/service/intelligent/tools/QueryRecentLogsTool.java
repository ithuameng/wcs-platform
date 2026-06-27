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

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * query_recent_logs 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class QueryRecentLogsTool implements AiTool {
    private final ApiLogService apiLogService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryRecentLogsTool.class);

    public QueryRecentLogsTool(ApiLogService apiLogService, ToolRegistry toolRegistry) {
        this.apiLogService = apiLogService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_recent_logs", this::execute);
        log.info("[QueryRecentLogsTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_recent_logs";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_recent_logs");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_recent_logs");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    boolean successOnly = args.getBool("successOnly", false);
                    int limit = args.getInt("limit", 20);

                    List<ApiLogEntity> logs =
                            apiLogService.query(null, null, null, null, limit);

                    JSONArray result = new JSONArray();
                    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
                    int count = 0;
                    for (ApiLogEntity logEntry : logs) {
                        if (count >= limit) break;
                        if (successOnly && logEntry.getSuccess() != 1) continue;

                        JSONObject item = new JSONObject();
                        item.set("apiPath", logEntry.getApiPath());
                        item.set("apiDesc", logEntry.getApiDesc());
                        item.set("success", logEntry.getSuccess());
                        item.set("durationMs", logEntry.getDurationMs());
                        item.set("errorMessage", logEntry.getErrorMessage());
                        if (logEntry.getCreateTime() != null) {
                            item.set("time", logEntry.getCreateTime().format(fmt));
                        }
                        result.add(item);
                        count++;
                    }

                    JSONObject wrapper = new JSONObject();
                    wrapper.set("logs", result);
                    wrapper.set("count", count);
                    return wrapper.toString();
                }
        } catch (Exception e) {
            log.error("[query_recent_logs] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
