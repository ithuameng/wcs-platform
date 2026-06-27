package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import javax.annotation.PostConstruct;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * AI 工具注册中心（v3.10）
 * <p>
 * 从 tools.yml 加载所有工具的 name/description/parameters，
 * 并提供统一的工具定义查询和执行调度。
 * <p>
 * 工具执行器通过以下方式注册：
 * <ul>
 *   <li><b>工具自注册</b>：实现 {@link AiTool} 接口的 {@code @Component} Bean 在 {@code @PostConstruct} 中调用 {@link #registerExecutor}</li>
 *   <li><b>手动注册</b>：调用 {@link #registerExecutor(String, Function)}</li>
 * </ul>
 * <p>
 * 设计目标：
 * <ul>
 *   <li>工具描述和参数 Schema → 集中在 tools.yml 中可配置</li>
 *   <li>工具执行逻辑 → 独立 {@code @Component} 类实现 {@link AiTool}</li>
 *   <li>AiService.java 只保留核心 LLM 交互逻辑</li>
 * </ul>
 *
 * @see AiTool
 */
@Component
public class ToolRegistry implements ApplicationListener<ContextRefreshedEvent> {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    /** 工具名称 → 工具定义（YAML 加载） */
    private final Map<String, ToolDef> toolDefs = new LinkedHashMap<>();

    /** 工具名称 → 执行器（由各 AiTool Bean 或手动注册） */
    private final Map<String, Function<JSONObject, String>> executors = new ConcurrentHashMap<>();

    /** 标记为危险的工具名称集合（需要用户二次确认才能执行） */
    private final Set<String> dangerousTools = ConcurrentHashMap.newKeySet();

    /** 已有内部 confirm 逻辑的工具（不需要 ToolRegistry 再次拦截） */
    private static final Set<String> INTERNAL_CONFIRM_TOOLS = Collections.singleton("system_reset");

    /** 日期占位符 */
    private String today = "";
    private String todayShort = "";

    /**
     * 工具定义数据类
     */
    public static class ToolDef {
        public final String name;
        public final String description;
        public final JSONObject parameters;
        public final boolean dangerous;

        public ToolDef(String name, String description, JSONObject parameters, boolean dangerous) {
            this.name = name;
            this.description = description;
            this.parameters = parameters;
            this.dangerous = dangerous;
        }
    }

    @PostConstruct
    public void init() {
        this.today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        this.todayShort = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        loadFromYaml();

        log.info("[ToolRegistry] 已加载 {} 个工具定义 (YAML)，等待执行器注册...", toolDefs.size());
    }

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        log.info("[ToolRegistry] 全部就绪 — 工具定义: {}，执行器: {}", toolDefs.size(), executors.size());
    }

    // ════════════════════════════════════════════════════════════
    // YAML 加载
    // ════════════════════════════════════════════════════════════

    @SuppressWarnings("unchecked")
    private void loadFromYaml() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("tools.yml")) {
            if (in == null) {
                log.warn("[ToolRegistry] tools.yml 未找到，跳过工具加载");
                return;
            }
            Yaml yaml = new Yaml();
            Map<String, Object> root = yaml.load(in);
            if (root == null) return;

            Map<String, Object> agv = (Map<String, Object>) root.get("agv");
            if (agv == null) return;
            Map<String, Object> ai = (Map<String, Object>) agv.get("ai");
            if (ai == null) return;
            List<Map<String, Object>> tools = (List<Map<String, Object>>) ai.get("tools");
            if (tools == null) return;

            for (Map<String, Object> t : tools) {
                String name = (String) t.get("name");
                String desc = (String) t.get("description");
                String paramsStr = (String) t.get("parameters");
                boolean dangerous = Boolean.TRUE.equals(t.get("dangerous"));

                if (name == null || desc == null || paramsStr == null) {
                    log.warn("[ToolRegistry] 跳过工具定义不完整: {}", name);
                    continue;
                }

                // 替换日期占位符
                desc = desc.replace("${today}", today).replace("${todayShort}", todayShort);
                paramsStr = paramsStr.replace("${today}", today).replace("${todayShort}", todayShort);

                JSONObject parameters = JSONUtil.parseObj(paramsStr);
                toolDefs.put(name, new ToolDef(name, desc, parameters, dangerous));
                if (dangerous) {
                    dangerousTools.add(name);
                }
            }
        } catch (Exception e) {
            log.error("[ToolRegistry] 加载 tools.yml 失败", e);
        }
    }

    // ════════════════════════════════════════════════════════════
    // 公共 API
    // ════════════════════════════════════════════════════════════

    /**
     * 获取所有工具定义（OpenAI Function Calling 格式）
     */
    public JSONArray getToolDefinitions() {
        JSONArray tools = new JSONArray();
        for (ToolDef def : toolDefs.values()) {
            JSONObject tool = new JSONObject();
            tool.set("type", "function");
            JSONObject func = new JSONObject();
            func.set("name", def.name);
            func.set("description", def.description);
            func.set("parameters", def.parameters);
            tool.set("function", func);
            tools.add(tool);
        }
        return tools;
    }

    /**
     * 注册工具执行器
     *
     * @param toolName 工具名称（与 tools.yml 中的 name 一致）
     * @param executor 执行器函数，输入 JSONObject args，返回 JSON 结果字符串
     */
    public void registerExecutor(String toolName, Function<JSONObject, String> executor) {
        executors.put(toolName, executor);
        log.info("[ToolRegistry] 注册执行器: {}", toolName);
    }

    /**
     * 批量注册执行器
     */
    public void registerExecutors(Map<String, Function<JSONObject, String>> executorMap) {
        executors.putAll(executorMap);
        log.info("[ToolRegistry] 批量注册 {} 个执行器", executorMap.size());
    }

    /**
     * 执行指定工具
     *
     * @param name    工具名称
     * @param argsJson 参数 JSON 字符串
     * @return 工具执行结果 JSON 字符串
     */
    public String execute(String name, String argsJson) {
        JSONObject args = JSONUtil.parseObj(argsJson);
        Function<JSONObject, String> executor = executors.get(name);
        if (executor == null) {
            return "{\"error\": \"工具 " + name + " 未注册执行器\"}";
        }

        // 危险操作二次确认拦截（已有内部确认逻辑的工具跳过）
        if (isDangerous(name) && !INTERNAL_CONFIRM_TOOLS.contains(name)) {
            String confirm = args.getStr("confirm", "");
            if (!"YES".equalsIgnoreCase(confirm)) {
                log.warn("[ToolRegistry] 危险操作 {} 被拦截（缺少确认），需用户二次确认", name);
                return "{\"needsConfirmation\":true,\"toolName\":\"" + name + "\",\"message\":\"⚠️ 危险操作拦截：此操作可能影响系统正常运行。请回复\"确认\"后重新调用 " + name + "（参数中添加 confirm=\\\"YES\\\"）\"}";
            }
        }

        try {
            return executor.apply(args);
        } catch (Exception e) {
            log.error("[ToolRegistry] 工具执行失败: {}", name, e);
            return "{\"error\": \"" + e.getMessage() + "\"}";
        }
    }

    /**
     * 判断工具是否为危险操作
     */
    public boolean isDangerous(String toolName) {
        return dangerousTools.contains(toolName);
    }

    /**
     * 获取所有危险工具名称列表
     */
    public Set<String> getDangerousToolNames() {
        return Collections.unmodifiableSet(dangerousTools);
    }

    /**
     * 获取工具数量
     */
    public int getToolCount() {
        return toolDefs.size();
    }

    /**
     * 获取所有工具名称
     */
    public Set<String> getToolNames() {
        return toolDefs.keySet();
    }

    /**
     * 获取当前日期字符串（yyyyMMdd）
     */
    public String getToday() {
        return today;
    }

    /**
     * 获取当前短日期字符串（yyMMdd）
     */
    public String getTodayShort() {
        return todayShort;
    }

    /**
     * 根据工具名称获取工具定义（供 AiTool 实现类获取描述和参数 Schema）
     */
    public ToolDef getToolDef(String name) {
        return toolDefs.get(name);
    }
}
