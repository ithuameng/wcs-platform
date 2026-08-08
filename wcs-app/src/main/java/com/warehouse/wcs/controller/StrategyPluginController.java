package com.warehouse.wcs.controller;

import com.warehouse.wcs.service.orchestration.StrategyChainFactory;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import com.warehouse.wcs.strategy.sdk.StrategyPackRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 策略插件管理 REST API
 *
 * 提供前端上传策略 Jar 并热更新的能力，无需重启应用：
 * <ul>
 *   <li>上传：校验后落盘到 plugins/ 目录并立即热加载</li>
 *   <li>列表：展示已安装插件及其中的策略</li>
 *   <li>重载：重新扫描单个或全部插件</li>
 *   <li>删除：卸载并删除指定插件</li>
 *   <li>模板下载：打包策略开发模板源码（strategy-template）供第三方快速开发</li>
 * </ul>
 * 路径前缀：/api/plugin
 */
@RestController
@RequestMapping("/api/plugin")
public class StrategyPluginController {

    private static final Logger log = LoggerFactory.getLogger(StrategyPluginController.class);

    /** 上传 Jar 大小上限（50MB） */
    private static final long MAX_JAR_SIZE = 50L * 1024 * 1024;

    private final StrategyChainFactory strategyChainFactory;

    public StrategyPluginController(StrategyChainFactory strategyChainFactory) {
        this.strategyChainFactory = strategyChainFactory;
    }

    /**
     * 获取插件目录与已安装插件列表（含每个 Jar 内的策略信息）。
     */
    @GetMapping("/list")
    public Map<String, Object> listPlugins() {
        StrategyPackRegistrar registrar = strategyChainFactory.getPackRegistrar();
        String pluginDir = strategyChainFactory.getPluginDir();

        List<Map<String, Object>> jars = new ArrayList<>();
        File dir = new File(pluginDir);
        if (dir.isDirectory()) {
            File[] files = dir.listFiles((f, name) -> name.toLowerCase().endsWith(".jar"));
            if (files != null) {
                Arrays.sort(files, Comparator.comparing(File::getName));
                for (File jar : files) {
                    jars.add(describeJar(jar, registrar));
                }
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("pluginDir", pluginDir);
        data.put("jarCount", jars.size());
        data.put("jars", jars);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    /**
     * 下载策略开发模板源码（zip）。
     *
     * <p>从 classpath 读取 {@code strategy-template/} 下的模板工程
     * （pom.xml + 示例策略源码 + 测试），打包为 zip 返回给前端下载，
     * 便于第三方开发者快速开始编写自己的策略。
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] zip = buildTemplateZip();
        if (zip == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=error.txt")
                    .contentType(MediaType.TEXT_PLAIN)
                    .body("策略模板资源不存在，请确认 wcs-app 已打包 strategy-template 源码".getBytes(StandardCharsets.UTF_8));
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=wcs-strategy-template.zip")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(zip);
    }

    /**
     * 将 classpath 下 {@code strategy-template/} 的全部模板文件打包为 zip。
     */
    private byte[] buildTemplateZip() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:strategy-template/**/*");
            if (resources.length == 0) {
                return null;
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(baos)) {
                Arrays.sort(resources, Comparator.comparing(StrategyPluginController::entryNameOf));
                for (Resource r : resources) {
                    String url = r.getURL().toString();
                    // jar 中的目录条目 URL 以 "/" 结尾
                    if (url.endsWith("/")) {
                        continue;
                    }
                    // IDE/解包运行：classpath 下的文件系统目录（isFile 为 false）
                    if ("file".equals(r.getURL().getProtocol()) && !r.isFile()) {
                        continue;
                    }
                    if (!r.isReadable()) {
                        continue;
                    }
                    String entryName = entryNameOf(r);
                    if (entryName.isEmpty()) {
                        continue;
                    }
                    zos.putNextEntry(new ZipEntry(entryName));
                    try (InputStream in = r.getInputStream()) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            zos.write(buf, 0, n);
                        }
                    }
                    zos.closeEntry();
                }
            }
            return baos.toByteArray();
        } catch (IOException e) {
            log.error("生成策略模板 zip 失败", e);
            return null;
        }
    }

    /**
     * 从资源 URL 中提取相对 {@code strategy-template/} 的条目名。
     */
    private static String entryNameOf(Resource r) {
        try {
            String url = r.getURL().toString();
            int idx = url.indexOf("strategy-template/");
            return idx >= 0 ? url.substring(idx + "strategy-template/".length()) : "";
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * 上传策略 Jar 并热加载。
     *
     * @param file 策略 Jar 文件（multipart 字段名 "file"）
     */
    @PostMapping("/upload")
    public Map<String, Object> uploadPlugin(@RequestParam("file") MultipartFile file) {
        Map<String, Object> result = new LinkedHashMap<>();

        if (file == null || file.isEmpty()) {
            result.put("success", false);
            result.put("message", "请选择要上传的 Jar 文件");
            return result;
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || !originalName.toLowerCase().endsWith(".jar")) {
            result.put("success", false);
            result.put("message", "仅支持上传 .jar 文件");
            return result;
        }
        if (file.getSize() > MAX_JAR_SIZE) {
            result.put("success", false);
            result.put("message", "文件大小超过限制（50MB）");
            return result;
        }

        // 魔数校验：Jar/Zip 文件头必须为 "PK"
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            result.put("success", false);
            result.put("message", "读取上传文件失败: " + e.getMessage());
            return result;
        }
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') {
            result.put("success", false);
            result.put("message", "文件不是有效的 Zip/Jar 格式");
            return result;
        }

        String fileName = sanitizeFileName(originalName);
        String pluginDir = strategyChainFactory.getPluginDir();
        Path target = Paths.get(pluginDir, fileName);
        Path tmp = null;

        try {
            Files.createDirectories(Paths.get(pluginDir));

            // 若已加载同名 Jar，先卸载释放文件句柄（Windows 上覆盖 Jar 需要）
            strategyChainFactory.uninstallPlugin(target.toFile());

            // 先写临时文件再原子替换，避免上传中断导致半个 Jar 落盘
            tmp = Files.createTempFile(Paths.get(pluginDir), fileName + ".", ".tmp");
            Files.write(tmp, bytes);
            atomicReplace(tmp, target);
            tmp = null;

            // 热加载
            List<String> loaded = strategyChainFactory.installPlugin(target.toFile());
            if (loaded.isEmpty()) {
                strategyChainFactory.uninstallPlugin(target.toFile());
                Files.deleteIfExists(target);
                result.put("success", false);
                result.put("message", "Jar 中没有合法的策略类（需实现 OrchestrationStrategy 并标注 @StrategyMetadata）");
                return result;
            }

            result.put("success", true);
            result.put("message", "插件上传并热加载成功: " + fileName + "（" + loaded.size() + " 个策略）");
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("jarName", fileName);
            data.put("strategies", loaded);
            result.put("data", data);
            return result;
        } catch (Exception e) {
            log.error("上传插件失败: {}", fileName, e);
            // 清理临时文件与已落盘的半成品
            if (tmp != null) {
                try { Files.deleteIfExists(tmp); } catch (IOException ignored) { }
            }
            result.put("success", false);
            result.put("message", "上传插件失败: " + e.getMessage());
            return result;
        }
    }

    /**
     * 重新扫描 plugins/ 目录，重载全部插件。
     */
    @PostMapping("/reload")
    public Map<String, Object> reloadAll() {
        List<String> loaded = strategyChainFactory.reloadPlugins();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("strategies", loaded);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "插件目录已重新扫描，共加载 " + loaded.size() + " 个策略");
        result.put("data", data);
        return result;
    }

    /**
     * 重载单个插件 Jar。
     */
    @PostMapping("/reload/{jarName}")
    public Map<String, Object> reloadJar(@PathVariable String jarName) {
        Map<String, Object> result = new LinkedHashMap<>();

        File jar = resolveJarFile(jarName);
        if (jar == null || !jar.isFile()) {
            result.put("success", false);
            result.put("message", "插件不存在: " + jarName);
            return result;
        }

        List<String> loaded = strategyChainFactory.installPlugin(jar);
        if (loaded.isEmpty()) {
            result.put("success", false);
            result.put("message", "插件重新加载失败: " + jarName + "（无合法策略类）");
            return result;
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("jarName", jarName);
        data.put("strategies", loaded);

        result.put("success", true);
        result.put("message", "插件已重载: " + jarName + "（" + loaded.size() + " 个策略）");
        result.put("data", data);
        return result;
    }

    /**
     * 卸载并删除指定插件 Jar。
     */
    @PostMapping("/delete/{jarName}")
    public Map<String, Object> deletePlugin(@PathVariable String jarName) {
        Map<String, Object> result = new LinkedHashMap<>();

        File jar = resolveJarFile(jarName);
        if (jar == null || !jar.isFile()) {
            result.put("success", false);
            result.put("message", "插件不存在: " + jarName);
            return result;
        }

        try {
            strategyChainFactory.uninstallPlugin(jar);
            Files.deleteIfExists(jar.toPath());
            result.put("success", true);
            result.put("message", "插件已卸载并删除: " + jarName);
            return result;
        } catch (IOException e) {
            log.error("删除插件失败: {}", jarName, e);
            result.put("success", false);
            result.put("message", "删除插件失败: " + e.getMessage());
            return result;
        }
    }

    /**
     * 描述单个 Jar 及其中的策略信息（供前端展示）。
     */
    private Map<String, Object> describeJar(File jar, StrategyPackRegistrar registrar) {
        Map<String, Object> map = new LinkedHashMap<>();
        String jarPath = jar.getAbsolutePath();

        map.put("name", jar.getName());
        map.put("size", jar.length());
        map.put("path", jarPath);
        map.put("loaded", registrar.listLoadedJars().contains(jarPath));

        List<Map<String, Object>> strategies = new ArrayList<>();
        for (String name : registrar.getStrategiesByJar(jarPath)) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("name", name);

            StrategyMetadata meta = strategyChainFactory.getStrategyMetadata(name);
            if (meta != null) {
                s.put("displayName", meta.displayName());
                s.put("description", meta.description());
                s.put("group", meta.group());
            }

            StrategyCapability cap = strategyChainFactory.getStrategyCapability(name);
            if (cap != null) {
                s.put("taskType", cap.taskType);
                s.put("stepCount", cap.stepCount);
                s.put("needsLatent", cap.needsLatent);
                s.put("needsCarry", cap.needsCarry);
            }

            s.putIfAbsent("displayName", name);
            s.putIfAbsent("taskType", "");
            strategies.add(s);
        }
        map.put("strategies", strategies);
        return map;
    }

    /**
     * 在插件目录内安全解析 Jar 文件（防目录穿越）。
     */
    private File resolveJarFile(String jarName) {
        String safe = sanitizeFileName(jarName);
        String pluginDir = strategyChainFactory.getPluginDir();
        return new File(pluginDir, safe);
    }

    /**
     * 原子替换目标文件。Windows 上若旧 ClassLoader 尚未完全释放文件句柄，
     * 替换会短暂失败，这里做有限次重试。
     */
    private void atomicReplace(Path src, Path dst) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(200);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw last;
    }

    /**
     * 清洗文件名：去掉路径部分，替换非法字符，确保以 .jar 结尾。
     */
    private String sanitizeFileName(String name) {
        String n = name.replace('\\', '/');
        int idx = n.lastIndexOf('/');
        if (idx >= 0) {
            n = n.substring(idx + 1);
        }
        n = n.replaceAll("[^a-zA-Z0-9._\\-]", "_");
        if (!n.toLowerCase().endsWith(".jar")) {
            n += ".jar";
        }
        return n;
    }
}
