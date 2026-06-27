package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 对话历史持久化存储（v4.3）
 * <p>
 * 将 AI 对话历史存储在本地 JSON 文件中，支持：
 * - 按会话保存/加载/清除
 * - 自动轮转（保留最近 N 条会话）
 * - 限制单个会话最大消息数
 * <p>
 * 文件格式：.codebuddy/chat_history/{sessionId}.json
 * 每个文件是 JSON 数组，每条消息包含 role, content, timestamp
 */
@Component
public class ChatHistoryStore {
    private static final Logger log = LoggerFactory.getLogger(ChatHistoryStore.class);

    private final Path storeDir;
    private static final int MAX_SESSIONS = 50;
    private static final int MAX_MESSAGES_PER_SESSION = 200;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 内存缓存：sessionId → messages */
    private final Map<String, List<Map<String, Object>>> cache = new ConcurrentHashMap<>();

    public ChatHistoryStore() {
        // 存储在项目目录下的 .codebuddy/chat_history/
        String userDir = System.getProperty("user.dir");
        this.storeDir = Paths.get(userDir, ".codebuddy", "chat_history");
        try {
            Files.createDirectories(storeDir);
        } catch (IOException e) {
            log.error("[ChatHistory] 无法创建存储目录: {}", storeDir, e);
        }
        log.info("[ChatHistory] 对话历史存储目录: {}", storeDir.toAbsolutePath());
    }

    /**
     * 保存对话历史到文件
     */
    public void save(String sessionId, List<Map<String, Object>> messages) {
        if (messages == null || messages.isEmpty()) return;
        // 限制单会话最大消息数
        if (messages.size() > MAX_MESSAGES_PER_SESSION) {
            messages = messages.subList(messages.size() - MAX_MESSAGES_PER_SESSION, messages.size());
        }
        cache.put(sessionId, new ArrayList<>(messages));

        JSONArray arr = new JSONArray();
        String now = LocalDateTime.now().format(TS_FMT);
        for (Map<String, Object> msg : messages) {
            JSONObject obj = new JSONObject();
            obj.set("role", msg.getOrDefault("role", "unknown"));
            obj.set("content", msg.getOrDefault("content", ""));
            obj.set("timestamp", msg.getOrDefault("timestamp", now));
            arr.add(obj);
        }

        try {
            Path file = resolveFile(sessionId);
            Files.write(file, arr.toStringPretty().getBytes(StandardCharsets.UTF_8));
            log.debug("[ChatHistory] 已保存 {} 条消息到 {}", messages.size(), file.getFileName());
        } catch (IOException e) {
            log.error("[ChatHistory] 保存失败: {}", sessionId, e);
        }

        // 轮转清理旧会话
        cleanupOldSessions();
    }

    /**
     * 从文件加载对话历史
     */
    public List<Map<String, Object>> load(String sessionId) {
        // 先查缓存
        List<Map<String, Object>> cached = cache.get(sessionId);
        if (cached != null) return new ArrayList<>(cached);

        Path file = resolveFile(sessionId);
        if (!Files.exists(file)) return new ArrayList<>();

        try {
            String content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            JSONArray arr = JSONUtil.parseArray(content);
            List<Map<String, Object>> messages = new ArrayList<>();
            for (int i = 0; i < arr.size(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                Map<String, Object> msg = new LinkedHashMap<>();
                msg.put("role", obj.getStr("role", "unknown"));
                msg.put("content", obj.getStr("content", ""));
                msg.put("timestamp", obj.getStr("timestamp", ""));
                messages.add(msg);
            }
            cache.put(sessionId, messages);
            log.info("[ChatHistory] 已加载 {} 条历史消息: {}", messages.size(), sessionId);
            return messages;
        } catch (Exception e) {
            log.error("[ChatHistory] 加载失败: {}", sessionId, e);
            return new ArrayList<>();
        }
    }

    /**
     * 列出所有保存的会话
     */
    public List<String> listSessions() {
        try {
            return Files.list(storeDir)
                    .filter(Files::isRegularFile)
                    .filter(f -> f.getFileName().toString().endsWith(".json"))
                    .map(f -> extractSessionId(f.getFileName().toString()))
                    .sorted(Comparator.reverseOrder())
                    .limit(20)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("[ChatHistory] 列出会话失败", e);
            return Collections.emptyList();
        }
    }

    /**
     * 清除指定会话
     */
    public void clear(String sessionId) {
        cache.remove(sessionId);
        try {
            Files.deleteIfExists(resolveFile(sessionId));
            log.info("[ChatHistory] 已清除会话: {}", sessionId);
        } catch (IOException e) {
            log.error("[ChatHistory] 清除会话失败: {}", sessionId, e);
        }
    }

    /**
     * 清除所有会话
     */
    public void clearAll() {
        cache.clear();
        try {
            Files.list(storeDir).filter(Files::isRegularFile).forEach(f -> {
                try { Files.deleteIfExists(f); } catch (IOException ignored) {}
            });
            log.info("[ChatHistory] 已清除所有会话");
        } catch (IOException e) {
            log.error("[ChatHistory] 清除所有会话失败", e);
        }
    }

    /** 生成新会话ID */
    public String newSessionId() {
        return "chat_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
    }

    // ── 内部方法 ──

    private Path resolveFile(String sessionId) {
        return storeDir.resolve(sanitize(sessionId) + ".json");
    }

    private String sanitize(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private String extractSessionId(String filename) {
        if (filename.endsWith(".json")) filename = filename.substring(0, filename.length() - 5);
        return filename;
    }

    /** 轮转清理旧会话，保留最近 MAX_SESSIONS 个 */
    private void cleanupOldSessions() {
        try {
            List<Path> files = Files.list(storeDir)
                    .filter(Files::isRegularFile)
                    .filter(f -> f.getFileName().toString().endsWith(".json"))
                    .sorted((a, b) -> {
                        try {
                            return Long.compare(Files.getLastModifiedTime(b).toMillis(),
                                    Files.getLastModifiedTime(a).toMillis());
                        } catch (IOException e) { return 0; }
                    })
                    .collect(Collectors.toList());

            if (files.size() > MAX_SESSIONS) {
                for (int i = MAX_SESSIONS; i < files.size(); i++) {
                    Files.deleteIfExists(files.get(i));
                }
                log.info("[ChatHistory] 轮转清理了 {} 个旧会话", files.size() - MAX_SESSIONS);
            }
        } catch (IOException e) {
            log.error("[ChatHistory] 清理旧会话失败", e);
        }
    }
}
