package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.RagService;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * query_code_rag 工具 — BM25 语义搜索源码（v4.3）
 * <p>
 * 使用 RagService 的倒排索引+BM25评分进行语义级源码搜索，
 * 比 query_source_code 的关键词分词搜索提供更精准的语义匹配。
 */
@Component
public class QueryCodeRagTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(QueryCodeRagTool.class);
    private final RagService ragService;
    private final ToolRegistry toolRegistry;

    public QueryCodeRagTool(RagService ragService, ToolRegistry toolRegistry) {
        this.ragService = ragService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_code_rag", this::execute);
        log.info("[QueryCodeRagTool] 已注册");
    }

    @Override
    public String getName() { return "query_code_rag"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_code_rag");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_code_rag");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String query = args.getStr("query");
            int limit = args.getInt("limit", 15);

            if (query == null || query.trim().isEmpty()) {
                return "{\"error\": \"query 参数不能为空\"}";
            }

            if (!ragService.isIndexed()) {
                return "{\"error\": \"RAG索引尚未完成\",\"status\":\"indexing\",\"hint\":\"请等待几秒后重试\"}";
            }

            JSONObject result = ragService.search(query.trim(), limit);
            result.set("tool", "query_code_rag");
            return result.toString();
        } catch (Exception e) {
            log.error("[query_code_rag] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
