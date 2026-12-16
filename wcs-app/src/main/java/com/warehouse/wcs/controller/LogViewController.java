package com.warehouse.wcs.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 日志文件下载接口（前端"日志下载"面板用，全部为 GET 读操作，不触发审计）。
 *
 * <p>能力：</p>
 * <ul>
 *   <li>列出日志目录下最近 5 天内的 .log 及 .log.*.gz 归档文件</li>
 *   <li>下载原样流式返回（.gz 保持压缩包）</li>
 * </ul>
 *
 * <p>安全：文件名禁止路径分隔符与 ..，且必须解析到日志目录内实际存在的 .log/.gz 文件，防目录穿越。</p>
 */
@RestController
@RequestMapping("/api/ops/log-files")
public class LogViewController {

    /** 允许下载的文件名白名单格式：xx.log 或 xx.log.2026-11-18.0.gz 这类归档 */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[\\w.\\-]+\\.(log|log\\.[\\w.\\-]*gz)$");

    /** 只展示最近 N 天内的日志文件（按文件最后修改时间） */
    private static final long RETENTION_DAYS = 5;

    /** 日志目录（相对路径按进程工作目录解析，与 logback logs/wcs-app.log 一致） */
    @Value("${wcs.log-viewer.dir:logs}")
    private String logDir;

    // ==================== 文件列表 ====================

    @GetMapping
    public Map<String, Object> list() {
        File dir = new File(logDir);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("dir", dir.getAbsolutePath());
        List<Map<String, Object>> files = new ArrayList<>();
        if (dir.isDirectory()) {
            long cutoff = System.currentTimeMillis() - RETENTION_DAYS * 24L * 60 * 60 * 1000;
            File[] arr = dir.listFiles();
            if (arr != null) {
                Arrays.stream(arr)
                        .filter(File::isFile)
                        .filter(f -> NAME_PATTERN.matcher(f.getName()).matches())
                        .filter(f -> f.lastModified() >= cutoff)
                        .sorted(Comparator.comparingLong(File::lastModified).reversed())
                        .forEach(f -> {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("name", f.getName());
                            m.put("size", f.length());
                            m.put("lastModified", f.lastModified());
                            m.put("gz", f.getName().endsWith(".gz"));
                            files.add(m);
                        });
            }
        }
        r.put("files", files);
        return r;
    }

    // ==================== 下载（原样流式返回） ====================

    @GetMapping("/download")
    public void download(@RequestParam String name, HttpServletResponse response) throws IOException {
        File file = resolve(name);
        response.setContentType("application/octet-stream");
        String encoded = java.net.URLEncoder.encode(file.getName(), StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encoded);
        response.setContentLengthLong(file.length());
        try (OutputStream out = response.getOutputStream()) {
            Files.copy(file.toPath(), out);
            out.flush();
        }
    }

    // ==================== 文件解析与安全校验 ====================

    /** 解析并校验文件：无路径分隔符、命中白名单格式、位于日志目录内 */
    private File resolve(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        String n = name.trim();
        if (n.contains("/") || n.contains("\\") || n.contains("..")) {
            throw new IllegalArgumentException("非法文件名");
        }
        if (!NAME_PATTERN.matcher(n).matches()) {
            throw new IllegalArgumentException("仅支持 .log 及 .log.*.gz 文件");
        }
        File dir = new File(logDir);
        File file = new File(dir, n);
        try {
            if (!file.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) {
                throw new IllegalArgumentException("非法文件路径");
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("路径解析失败");
        }
        if (!file.isFile()) {
            throw new IllegalArgumentException("文件不存在: " + n);
        }
        return file;
    }
}
