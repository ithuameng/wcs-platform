package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * RAG 语义搜索服务（v4.3）
 * <p>
 * 启动时索引所有项目源码文件，构建倒排索引+TF-IDF评分，
 * 支持自然语言查询源码。
 * <p>
 * 工作原理：
 * 1. 启动时扫描 src/ 下所有 .java/.yml/.xml/.html/.sql 文件
 * 2. 按逻辑块（方法/类/配置节）切片，每个切片作为独立文档
 * 3. 构建倒排索引：word → documentIds
 * 4. 搜索时用 BM25 评分，返回 Top-K 匹配文档
 */
@Component
public class RagService {
    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    /** 文档片段 */
    public static class RagDocument {
        public final String id;
        public final String filePath;
        public final int startLine;
        public final int endLine;
        public final String content;
        public final String title; // 类名/方法名/配置节名

        public RagDocument(String id, String filePath, int start, int end, String content, String title) {
            this.id = id;
            this.filePath = filePath;
            this.startLine = start;
            this.endLine = end;
            this.content = content;
            this.title = title;
        }
    }

    /** 所有文档 */
    private final List<RagDocument> documents = Collections.synchronizedList(new ArrayList<>());

    /** 倒排索引: word → documentIds */
    private final Map<String, Set<Integer>> invertedIndex = new ConcurrentHashMap<>();

    /** 文档频率: word → 出现此词的文档数 */
    private final Map<String, Integer> dfMap = new ConcurrentHashMap<>();

    private int totalDocs = 0;
    private volatile boolean indexed = false;

    /** 搜索文件类型 */
    private static final Set<String> INDEX_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".java", ".yml", ".yaml", ".xml", ".html", ".sql", ".properties", ".json"
    ));

    /** 忽略的目录 */
    private static final Set<String> IGNORE_DIRS = new HashSet<>(Arrays.asList(
            "target", ".git", "node_modules", "__pycache__", ".idea", "logs"
    ));

    /** 中文+英文分词正则 */
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "[\\u4e00-\\u9fff]+|[a-zA-Z][a-zA-Z0-9_]*|[0-9]+"
    );

    @PostConstruct
    public void init() {
        new Thread(this::buildIndex, "rag-indexer").start();
    }

    /** 构建索引 */
    public void buildIndex() {
        long start = System.currentTimeMillis();
        documents.clear();
        invertedIndex.clear();
        dfMap.clear();
        totalDocs = 0;

        try {
            // 尝试多个可能的源码目录
            List<Path> srcDirs = findSourceDirs();
            for (Path srcDir : srcDirs) {
                indexDirectory(srcDir, srcDir);
            }

            // 构建倒排索引
            for (int i = 0; i < documents.size(); i++) {
                RagDocument doc = documents.get(i);
                Set<String> words = tokenize(doc.content);
                for (String w : words) {
                    invertedIndex.computeIfAbsent(w, k -> ConcurrentHashMap.newKeySet()).add(i);
                    dfMap.merge(w, 1, Integer::sum);
                }
            }
            totalDocs = documents.size();

            indexed = true;
            long elapsed = System.currentTimeMillis() - start;
            log.info("[RagService] 索引完成: {} 个文档, {} 个词条, 耗时 {}ms",
                    totalDocs, invertedIndex.size(), elapsed);
        } catch (Exception e) {
            log.error("[RagService] 索引构建失败", e);
        }
    }

    private List<Path> findSourceDirs() {
        List<Path> dirs = new ArrayList<>();
        String userDir = System.getProperty("user.dir");
        Path srcMain = Paths.get(userDir, "src", "main");
        Path srcRoot = Paths.get(userDir, "src");

        if (Files.isDirectory(srcMain)) dirs.add(srcMain);
        else if (Files.isDirectory(srcRoot)) dirs.add(srcRoot);

        // 也扫描 resources 和 sql 目录
        Path resources = Paths.get(userDir, "src", "main", "resources");
        if (Files.isDirectory(resources)) dirs.add(resources);
        Path sql = Paths.get(userDir, "sql");
        if (Files.isDirectory(sql)) dirs.add(sql);

        return dirs;
    }

    private void indexDirectory(Path dir, Path baseDir) throws IOException {
        try (Stream<Path> stream = Files.walk(dir, 5)) {
            stream.filter(Files::isRegularFile)
                    .filter(f -> {
                        String name = f.getFileName().toString();
                        int dot = name.lastIndexOf('.');
                        return dot > 0 && INDEX_EXTENSIONS.contains(name.substring(dot).toLowerCase());
                    })
                    .filter(f -> {
                        // 忽略指定目录
                        for (Path p : f) {
                            if (IGNORE_DIRS.contains(p.getFileName().toString())) return false;
                        }
                        return true;
                    })
                    .forEach(f -> {
                        try {
                            indexFile(f, baseDir);
                        } catch (Exception e) {
                            log.trace("[RagService] 索引文件失败: {}", f, e);
                        }
                    });
        }
    }

    private void indexFile(Path file, Path baseDir) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            String relPath = baseDir.relativize(file).toString().replace('\\', '/');

            // 按逻辑块切片
            List<int[]> chunks = splitIntoChunks(lines);

            for (int[] chunk : chunks) {
                int start = chunk[0], end = chunk[1];
                StringBuilder sb = new StringBuilder();
                for (int i = start; i < end && i < lines.size(); i++) {
                    sb.append(lines.get(i)).append('\n');
                }
                String content = sb.toString().trim();
                if (content.length() < 10) continue;

                // 提取标题（第一行非空行）
                String title = "";
                for (int i = start; i < end && i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (!line.isEmpty() && !line.startsWith("//") && !line.startsWith("*") &&
                            !line.startsWith("/*") && !line.startsWith("#")) {
                        title = line.length() > 80 ? line.substring(0, 80) + "..." : line;
                        break;
                    }
                }

                String id = relPath + "#L" + (start + 1) + "-" + (end + 1);
                documents.add(new RagDocument(id, relPath, start + 1, end + 1, content, title));
            }
        } catch (Exception e) {
            log.trace("[RagService] 读取文件失败: {}", file, e);
        }
    }

    /**
     * 将文件按逻辑块切分：
     * - .java: 按方法/类边界（空行 + 下一个 public/private/protected/@ 开头）
     * - .yml/.yaml: 按顶级键
     * - 其他: 按段落（连续非空行）
     */
    private List<int[]> splitIntoChunks(List<String> lines) {
        List<int[]> chunks = new ArrayList<>();
        int chunkStart = 0;
        boolean inBlock = false;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();

            // 空行作为分隔
            if (line.isEmpty()) {
                if (inBlock && i - chunkStart >= 3) {
                    chunks.add(new int[]{chunkStart, i});
                    inBlock = false;
                }
                continue;
            }

            if (!inBlock) {
                chunkStart = i;
                inBlock = true;
            }

            // 类/方法边界
            boolean isBoundary = line.matches("^(public|private|protected|@|class |interface |enum |## |CREATE TABLE|DROP TABLE) .*");
            if (isBoundary && i > chunkStart + 2 && inBlock) {
                chunks.add(new int[]{chunkStart, i});
                chunkStart = i;
            }

            // 大块强制切分
            if (i - chunkStart > 80 && inBlock) {
                chunks.add(new int[]{chunkStart, i});
                chunkStart = i;
            }
        }

        if (inBlock && lines.size() - chunkStart >= 2) {
            chunks.add(new int[]{chunkStart, lines.size()});
        }

        return chunks;
    }

    /** 分词：中英文混合 */
    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        java.util.regex.Matcher m = TOKEN_PATTERN.matcher(text.toLowerCase());
        while (m.find()) {
            String token = m.group();
            if (token.length() >= 2) {
                tokens.add(token);
                // 驼峰命名拆分
                if (token.matches("[a-z][a-zA-Z0-9_]+") && !token.equals(token.toLowerCase())) {
                    for (String part : token.split("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")) {
                        if (part.length() >= 2) tokens.add(part.toLowerCase());
                    }
                }
            }
        }
        return tokens;
    }

    /**
     * BM25 语义搜索
     * @param query 自然语言查询
     * @param limit 返回条数
     * @return 搜索结果 JSON
     */
    public JSONObject search(String query, int limit) {
        if (!indexed) {
            return new JSONObject().set("error", "索引尚未完成，请稍后再试")
                    .set("indexed", false);
        }

        if (totalDocs == 0) {
            return new JSONObject().set("error", "未找到可索引的源码文件")
                    .set("indexed", true).set("totalDocs", 0);
        }

        Set<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return new JSONObject().set("error", "查询分词后无有效词条").set("totalDocs", totalDocs);
        }

        // BM25 评分
        double k1 = 1.2, b = 0.75;
        double avgdl = documents.stream().mapToInt(d -> tokenize(d.content).size()).average().orElse(100);

        // 候选文档：包含至少一个查询词的文档
        Set<Integer> candidateIds = new HashSet<>();
        for (String qt : queryTokens) {
            Set<Integer> ids = invertedIndex.get(qt);
            if (ids != null) candidateIds.addAll(ids);
        }

        // 计算每个候选文档的 BM25 分数
        List<ScoredDoc> scored = new ArrayList<>();
        for (int docId : candidateIds) {
            RagDocument doc = documents.get(docId);
            Set<String> docTokens = tokenize(doc.content);
            double score = 0;

            for (String qt : queryTokens) {
                int df = dfMap.getOrDefault(qt, 0);
                if (df == 0) continue;
                double idf = Math.log((totalDocs - df + 0.5) / (df + 0.5) + 1);

                // 词频
                int tf = 0;
                for (String dt : docTokens) {
                    if (dt.equals(qt)) tf++;
                }

                double docLen = docTokens.size();
                double numerator = tf * (k1 + 1);
                double denominator = tf + k1 * (1 - b + b * docLen / avgdl);
                score += idf * numerator / denominator;
            }

            // 标题匹配加权
            String titleLow = doc.title.toLowerCase();
            for (String qt : queryTokens) {
                if (titleLow.contains(qt)) score += 1.5;
            }

            if (score > 0) {
                scored.add(new ScoredDoc(doc, score));
            }
        }

        // 排序
        scored.sort((d1, d2) -> Double.compare(d2.score, d1.score));

        // 构建结果
        JSONObject result = new JSONObject();
        result.set("query", query);
        result.set("totalDocs", totalDocs);
        result.set("queryTokens", queryTokens.stream().limit(10).collect(Collectors.toList()));

        JSONArray hits = new JSONArray();
        int topN = Math.min(limit, scored.size());
        for (int i = 0; i < topN; i++) {
            ScoredDoc sd = scored.get(i);
            RagDocument doc = sd.doc;

            JSONObject hit = new JSONObject();
            hit.set("rank", i + 1);
            hit.set("score", Math.round(sd.score * 1000.0) / 1000.0);
            hit.set("file", doc.filePath);
            hit.set("title", doc.title);
            hit.set("lines", "L" + doc.startLine + "-" + doc.endLine);

            // 截断内容（每行最多100字符，总共最多15行）
            String[] contentLines = doc.content.split("\n");
            StringBuilder preview = new StringBuilder();
            for (int j = 0; j < Math.min(15, contentLines.length); j++) {
                String cl = contentLines[j];
                if (cl.length() > 120) cl = cl.substring(0, 120) + "...";
                preview.append(cl).append('\n');
            }
            hit.set("preview", preview.toString().trim());
            hits.add(hit);
        }

        result.set("hits", hits);
        result.set("foundCount", hits.size());
        result.set("scoredCandidates", scored.size());
        return result;
    }

    /** 评分文档 */
    private static class ScoredDoc {
        final RagDocument doc;
        final double score;
        ScoredDoc(RagDocument doc, double score) { this.doc = doc; this.score = score; }
    }

    /** 是否已完成索引 */
    public boolean isIndexed() { return indexed; }
    public int getDocumentCount() { return totalDocs; }
}
