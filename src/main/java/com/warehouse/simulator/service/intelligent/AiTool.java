package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONObject;

/**
 * AI 工具接口（v3.5）
 * <p>
 * 每个 AI Function Calling 工具实现此接口后，
 * 由 {@link ToolRegistry} 自动发现、注册和调度。
 * <p>
 * 工具描述和参数 Schema 可从 YAML 配置文件加载，
 * 也可在实现类中硬编码。推荐使用 YAML 以实现运行时配置。
 */
public interface AiTool {

    /** 工具唯一名称，对应 OpenAI Function Calling 的 function.name */
    String getName();

    /** 工具描述（给 LLM 看的），可从 YAML 加载或直接返回 */
    String getDescription();

    /** 参数 JSON Schema（给 LLM 看的），可从 YAML 加载或直接返回 */
    JSONObject getParametersSchema();

    /**
     * 执行工具，返回 JSON 字符串（工具调用结果）。
     * <p>
     * 返回格式建议为 JSON，会直接作为 tool 消息返回给 LLM。
     *
     * @param args 工具参数（LLM 生成的 JSON 参数对象）
     * @return 工具执行结果 JSON 字符串
     * @throws Exception 执行异常
     */
    String execute(JSONObject args) throws Exception;

    /**
     * 默认方法：获取完整的工具定义 JSON（OpenAI 格式）
     */
    default JSONObject toToolDefinition() {
        JSONObject tool = new JSONObject();
        tool.set("type", "function");
        JSONObject func = new JSONObject();
        func.set("name", getName());
        func.set("description", getDescription());
        func.set("parameters", getParametersSchema());
        tool.set("function", func);
        return tool;
    }
}
