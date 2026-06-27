package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * query_logs 工具 — 搜索系统日志文件（v4.3 新增）
 * <p>
 * 从 logs/ 目录搜索日志，支持按级别/关键词过滤。
 * 用于排查运行时错误和异常。
 */
@Component
public class QueryLogsTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(QueryLogsTool.class);
    private final ToolRegistry toolRegistry;

    private static final Pattern LOG_PATTERN = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}[.,]\\d{3}\\s+\\[([^\\]]+)\\]\\s+(\\w+)\\s+(\\S+)\\s+-\\s+(.*)$"
    );

    public QueryLogsTool(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_logs", this::execute);
        log.info("[QueryLogsTool] 已注册");
    }

    @Override
    public String getName() { return "query_logs"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_logs");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_logs");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String level = args.getStr("level", "").toUpperCase(); // ERROR/WARN/INFO/DEBUG
            String keyword = args.getStr("keyword", "");
            int limit = args.getInt("limit", 50);
            int tailLines = args.getInt("tailLines", 2000); // 默认读最新2000行

            Path logDir = Paths.get(System.getProperty("user.dir"), "logs");
            if (!Files.isDirectory(logDir)) {
                return "{\"error\": \"logs/ 目录不存在\"}";
            }

            // 找最新的 .log 文件
            Optional<Path> latestLog;
            try (Stream<Path> files = Files.list(logDir)) {
                latestLog = files
                        .filter(Files::isRegularFile)
                        .filter(f -> f.getFileName().toString().endsWith(".log"))
                        .filter(f -> !f.getFileName().toString().endsWith(".gz")) // 跳过压缩的
                        .max((a, b) -> {
                            try {
                                return Long.compare(Files.getLastModifiedTime(a).toMillis(),
                                        Files.getLastModifiedTime(b).toMillis());
                            } catch (IOException e) { return 0; }
                        });
            }

            if (!latestLog.isPresent()) {
                return "{\"error\": \"logs/ 目录下无 .log 文件\"}";
            }

            // 读取日志
            List<String> lines = Files.readAllLines(latestLog.get(), StandardCharsets.UTF_8);
            // 只取尾部
            if (lines.size() > tailLines) {
                lines = lines.subList(lines.size() - tailLines, lines.size());
            }

            JSONArray matches = new JSONArray();
            for (String line : lines) {
                // 级别过滤
                if (!level.isEmpty()) {
                    boolean levelMatch = line.contains(" " + level + " ") || line.contains("[" + level + "]");
                    if (!levelMatch) continue;
                }
                // 关键词过滤（大小写不敏感）
                if (!keyword.isEmpty()) {
                    if (!line.toLowerCase().contains(keyword.toLowerCase())) continue;
                }

                JSONObject entry = new JSONObject();
                // 尝试解析日志格式
                java.util.regex.Matcher m = LOG_PATTERN.matcher(line);
                if (m.find()) {
                    entry.set("timestamp", line.substring(0, 23));
                    entry.set("thread", m.group(1));
                    entry.set("level", m.group(2));
                    entry.set("logger", m.group(3));
                    entry.set("message", m.group(4));
                } else {
                    entry.set("message", line.length() > 200 ? line.substring(0, 200) + "..." : line);
                }
                matches.add(entry);

                if (matches.size() >= limit) break;
            }

            JSONObject result = new JSONObject();
            result.set("logFile", latestLog.get().getFileName().toString());
            result.set("levelFilter", level.isEmpty() ? "ALL" : level);
            result.set("keywordFilter", keyword.isEmpty() ? "none" : keyword);
            result.set("totalLines", lines.size());
            result.set("matchCount", matches.size());
            result.set("entries", matches);

            return result.toString();
        } catch (Exception e) {
            log.error("[query_logs] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
