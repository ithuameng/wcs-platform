package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/**
 * query_source_code 工具实现类（v2 - 智能多词搜索）
 * <p>
 * 核心增强：
 * <ul>
 *   <li>智能分词：将中英文混合关键词拆分为多个子词分别搜索</li>
 *   <li>相关性评分：文件匹配的子词越多，排名越靠前</li>
 *   <li>上下文展示：返回匹配行及前后2行上下文</li>
 * </ul>
 * <p>
 * 示例：用户输入 "调用RCS接口" →
 *   拆分为 [调用, rcs, 接口] 三个子词分别搜索，
 *   StepExecutor.java 同时命中 "下发AGV指令到RCS"+"HttpClientUtils.sendPost"
 *   → 高评分排到结果前列。
 */
@Component
public class QuerySourceCodeTool implements AiTool {

    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QuerySourceCodeTool.class);

    /** 支持搜索的文件扩展名 */
    private static final Set<String> TEXT_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".java", ".yml", ".yaml", ".xml", ".html", ".htm", ".css", ".js",
            ".json", ".properties", ".sql", ".md", ".txt", ".gradle", ".pom",
            ".toml", ".cfg", ".conf"
    ));

    /** 忽略的目录名 */
    private static final Set<String> IGNORE_DIRS = new HashSet<>(Arrays.asList(
            "target", ".git", "node_modules", ".idea", "logs", ".codebuddy", "__pycache__"
    ));

    /** 上下文行数 */
    private static final int CONTEXT_LINES = 2;

    public QuerySourceCodeTool(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_source_code", this::execute);
        log.info("[QuerySourceCodeTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_source_code";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_source_code");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_source_code");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String rawKeyword = args.getStr("keyword");
            if (rawKeyword == null || rawKeyword.trim().isEmpty()) {
                return "{\"error\": \"keyword 不能为空\"}";
            }

            String searchType = args.getStr("searchType", "content");
            int limit = args.getInt("limit", 20);
            if (limit <= 0) limit = 20;
            if (limit > 50) limit = 50;

            // 智能分词
            List<String> tokens = tokenize(rawKeyword.trim());
            log.info("[QuerySourceCodeTool] 搜索: raw={}, tokens={}", rawKeyword, tokens);

            Path projectRoot = resolveProjectRoot();
            Path srcDir = projectRoot.resolve("src");
            if (!Files.exists(srcDir) || !Files.isDirectory(srcDir)) {
                return "{\"error\": \"源码目录不存在: " + srcDir.toAbsolutePath() + "\"}";
            }

            JSONArray results;
            if ("file".equals(searchType)) {
                results = searchByFileNameMulti(srcDir, tokens, limit);
            } else {
                results = searchByContentMulti(srcDir, tokens, limit);
            }

            JSONObject resp = new JSONObject();
            resp.set("searchType", searchType);
            resp.set("rawKeyword", rawKeyword.trim());
            resp.set("tokens", new JSONArray(tokens));
            resp.set("totalFound", results.size());
            resp.set("results", results);
            return resp.toString();

        } catch (Exception e) {
            log.error("[query_source_code] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }

    // ==================== 智能分词 ====================

    /**
     * 将用户输入拆分为多个搜索子词。
     * 规则：
     * <ul>
     *   <li>按空格/标点切分</li>
     *   <li>中英文混合处拆分（如 "RCS接口" → ["rcs", "接口"]）</li>
     *   <li>驼峰命名拆分（如 "addOrder" → 保留原词 + 拆分 "add", "order"）</li>
     *   <li>去重、去空、去单字符</li>
     * </ul>
     */
    static List<String> tokenize(String keyword) {
        Set<String> set = new LinkedHashSet<>();

        // 1. 按空白、标点切分
        String[] parts = keyword.split("[\\s,，。；;、！!？?：:（）()\\[\\]【】\"'\\-_=+]+");
        for (String part : parts) {
            if (part.isEmpty()) continue;
            // 中英文混合拆分
            splitMixed(part, set);
        }

        // 2. 驼峰/下划线拆分子词
        Set<String> extra = new LinkedHashSet<>();
        for (String t : set) {
            List<String> camelParts = splitCamelCase(t);
            for (String cp : camelParts) {
                if (cp.length() >= 2) extra.add(cp.toLowerCase());
            }
        }
        set.addAll(extra);

        // 3. 去单字符
        List<String> result = new ArrayList<>();
        for (String t : set) {
            if (t.length() >= 2) result.add(t.toLowerCase());
        }
        return result;
    }

    /** 拆分中英文混合词（如 "RCS接口" → "RCS", "接口"） */
    private static void splitMixed(String word, Set<String> result) {
        StringBuilder buf = new StringBuilder();
        int state = 0; // 0=未知, 1=英文/数字, 2=中文
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            int curState;
            if (Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN) {
                curState = 2;
            } else if (Character.isLetterOrDigit(c) || c == '_' || c == '.') {
                curState = 1;
            } else {
                curState = 0;
            }
            if (curState != state && buf.length() > 0) {
                result.add(buf.toString());
                buf.setLength(0);
            }
            state = curState;
            if (curState != 0) buf.append(c);
        }
        if (buf.length() > 0) {
            result.add(buf.toString());
        }
    }

    /** 拆分驼峰/下划线命名（如 "addOrder" → ["add","order"]，"rcs_add_order" → ["rcs","add","order"]） */
    static List<String> splitCamelCase(String s) {
        List<String> result = new ArrayList<>();
        if (s.length() < 2) return result;
        // 下划线拆分
        String[] us = s.split("[_\\-]");
        for (String u : us) {
            if (u.isEmpty()) continue;
            // 驼峰拆分
            int last = 0;
            for (int i = 1; i < u.length(); i++) {
                if (Character.isUpperCase(u.charAt(i))) {
                    if (i > last) result.add(u.substring(last, i));
                    last = i;
                }
            }
            if (last < u.length()) result.add(u.substring(last));
        }
        return result;
    }

    // ==================== 文件搜索 ====================

    private Path resolveProjectRoot() {
        String userDir = System.getProperty("user.dir");
        Path path = Paths.get(userDir);
        if (path.getFileName() != null && "target".equals(path.getFileName().toString())) {
            path = path.getParent();
        }
        return path;
    }

    /** 多词文件名搜索：按匹配的子词数评分排序 */
    private JSONArray searchByFileNameMulti(Path srcDir, List<String> tokens, int limit) throws IOException {
        // 收集所有匹配：filePath → 命中的子词集合
        Map<String, Set<String>> fileMatches = new LinkedHashMap<>();

        Files.walkFileTree(srcDir, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (IGNORE_DIRS.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                String fileName = file.getFileName().toString().toLowerCase();
                String relPath = srcDir.getParent().relativize(file).toString().replace('\\', '/');
                for (String token : tokens) {
                    if (fileName.contains(token)) {
                        fileMatches.computeIfAbsent(relPath, k -> new LinkedHashSet<>()).add(token);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });

        return sortAndBuildResults(fileMatches, limit, "文件");
    }

    /** 多词内容搜索：按匹配的子词数评分，带上下文 */
    private JSONArray searchByContentMulti(Path srcDir, List<String> tokens, int limit) throws IOException {
        // 第一阶段：收集所有文件的内容，记录每行的匹配信息
        List<MatchItem> allMatches = new ArrayList<>();

        Files.walkFileTree(srcDir, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (IGNORE_DIRS.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!isTextFile(file)) return FileVisitResult.CONTINUE;
                try {
                    collectFileMatches(file, srcDir.getParent(), tokens, allMatches);
                } catch (IOException ignored) {
                }
                return FileVisitResult.CONTINUE;
            }
        });

        // 第二阶段：按评分排序，取 top N，构建带上下文的结果
        allMatches.sort((a, b) -> {
            int scoreCmp = Integer.compare(b.score, a.score);
            if (scoreCmp != 0) return scoreCmp;
            return a.relPath.compareTo(b.relPath);
        });

        // 去重：同文件同行的匹配只保留最高分的一条
        Map<String, MatchItem> uniqueMap = new LinkedHashMap<>();
        for (MatchItem m : allMatches) {
            String key = m.relPath + ":" + m.lineNum;
            MatchItem existing = uniqueMap.get(key);
            if (existing == null || m.score > existing.score) {
                uniqueMap.put(key, m);
            }
        }

        JSONArray results = new JSONArray();
        int count = 0;
        for (MatchItem m : uniqueMap.values()) {
            if (count >= limit) break;
            JSONObject item = new JSONObject();
            item.set("file", m.relPath);
            item.set("line", m.lineNum);
            item.set("content", m.matchedLine);
            item.set("score", m.score);
            item.set("matchedTokens", new JSONArray(m.matchedTokens));
            if (!m.contextBefore.isEmpty()) {
                item.set("contextBefore", new JSONArray(m.contextBefore));
            }
            if (!m.contextAfter.isEmpty()) {
                item.set("contextAfter", new JSONArray(m.contextAfter));
            }
            results.add(item);
            count++;
        }
        return results;
    }

    /** 辅助数据类：一次匹配记录 */
    private static class MatchItem {
        final String relPath;
        final int lineNum;
        final String matchedLine;
        final Set<String> matchedTokens = new LinkedHashSet<>();
        final List<String> contextBefore = new ArrayList<>();
        final List<String> contextAfter = new ArrayList<>();
        int score = 0;

        MatchItem(String relPath, int lineNum, String matchedLine) {
            this.relPath = relPath;
            this.lineNum = lineNum;
            this.matchedLine = matchedLine;
        }
    }

    /** 收集单个文件中所有匹配行 */
    private void collectFileMatches(Path file, Path projectRoot, List<String> tokens,
                                     List<MatchItem> allMatches) throws IOException {
        String relPath = projectRoot.relativize(file).toString().replace('\\', '/');
        // 跳过不可读文件
        if (!Files.isReadable(file)) return;

        // 一次性读入所有行（项目源码文件一般不大）
        List<String> allLines;
        try {
            allLines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return; // 跳过编码问题文件
        }

        for (int i = 0; i < allLines.size(); i++) {
            String line = allLines.get(i);
            String lowerLine = line.toLowerCase();

            // 计算该行命中了哪些子词
            Set<String> hitTokens = new LinkedHashSet<>();
            for (String token : tokens) {
                if (lowerLine.contains(token)) {
                    hitTokens.add(token);
                }
            }
            if (hitTokens.isEmpty()) continue;

            // 命中越多子词，评分越高（多词命中权重更大）
            int score = hitTokens.size() * 10;
            // 如果同时命中中英文混合的多个词，额外加分（说明相关性高）
            boolean hasChinese = false, hasEnglish = false;
            for (String t : hitTokens) {
                for (char c : t.toCharArray()) {
                    if (Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN) hasChinese = true;
                    else hasEnglish = true;
                }
            }
            if (hasChinese && hasEnglish && hitTokens.size() >= 2) score += 5;

            // 截断过长行
            String displayLine = line.length() > 250 ? line.substring(0, 250) + "..." : line.trim();

            MatchItem item = new MatchItem(relPath, i + 1, displayLine);
            item.matchedTokens.addAll(hitTokens);
            item.score = score;

            // 收集上下文
            for (int j = Math.max(0, i - CONTEXT_LINES); j < i; j++) {
                String ctx = allLines.get(j);
                item.contextBefore.add(ctx.length() > 200 ? ctx.substring(0, 200) + "..." : ctx);
            }
            for (int j = i + 1; j <= Math.min(allLines.size() - 1, i + CONTEXT_LINES); j++) {
                String ctx = allLines.get(j);
                item.contextAfter.add(ctx.length() > 200 ? ctx.substring(0, 200) + "..." : ctx);
            }

            allMatches.add(item);
        }
    }

    // ==================== 辅助方法 ====================

    /** 按评分排序构建结果（文件名搜索用） */
    private JSONArray sortAndBuildResults(Map<String, Set<String>> fileMatches, int limit, String matchType) {
        // 按命中子词数降序排列
        List<Map.Entry<String, Set<String>>> sorted = new ArrayList<>(fileMatches.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()));

        JSONArray results = new JSONArray();
        int count = 0;
        for (Map.Entry<String, Set<String>> entry : sorted) {
            if (count >= limit) break;
            JSONObject item = new JSONObject();
            item.set("file", entry.getKey());
            item.set("score", entry.getValue().size() * 10);
            item.set("matchedTokens", new JSONArray(entry.getValue()));
            item.set("matched", matchType + "匹配");
            results.add(item);
            count++;
        }
        return results;
    }

    private boolean isTextFile(Path file) {
        String fileName = file.getFileName().toString().toLowerCase();
        for (String ext : TEXT_EXTENSIONS) {
            if (fileName.endsWith(ext)) return true;
        }
        return false;
    }
}
