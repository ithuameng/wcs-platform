package com.warehouse.wcs.controller;

import com.warehouse.wcs.config.UpdateJarProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务更新 REST API
 *
 * <p>路径前缀：/api/update
 * <ul>
 *   <li>GET  /api/update/info   —— 当前更新配置（页面展示用）</li>
 *   <li>POST /api/update/upload —— 上传 jar 包：校验 → 原子替换 → 延迟重启</li>
 * </ul>
 *
 * <p>实现要点：
 * <ol>
 *   <li>先写同目录临时文件，成功后再原子 move，上传中断不会破坏正在运行的 jar</li>
 *   <li>重启由独立 daemon 线程延迟 2 秒执行，确保本次 HTTP 响应先完整写回客户端</li>
 *   <li>脚本不可用时不影响 jar 替换，仅提示需手动重启</li>
 * </ol>
 */
@RestController
@RequestMapping("/api/update")
public class UpdateController {

    private static final Logger log = LoggerFactory.getLogger(UpdateController.class);

    /** 重启前延迟，等待本次请求响应写完 */
    private static final long RESTART_DELAY_MS = 2000L;

    private final UpdateJarProperties properties;

    public UpdateController(UpdateJarProperties properties) {
        this.properties = properties;
    }

    /** 当前更新配置，供页面展示 */
    @GetMapping("/info")
    public Map<String, Object> info() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", properties.isEnabled());
        data.put("name", properties.getName());
        data.put("jarDir", properties.getJarDir());
        data.put("scriptPath", properties.getScriptPath());
        data.put("jarDirExists", Files.isDirectory(Paths.get(properties.getJarDir())));
        data.put("scriptExists", Files.isRegularFile(Paths.get(properties.getScriptPath())));
        result.put("data", data);
        return result;
    }

    /** 上传 jar 包并触发重启 */
    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file) {
        Map<String, Object> result = new LinkedHashMap<>();

        if (!properties.isEnabled()) {
            return fail(result, "服务更新功能已禁用（upload.enabled=false）");
        }
        if (file == null || file.isEmpty()) {
            return fail(result, "上传文件为空");
        }

        String original = file.getOriginalFilename();
        if (original == null || original.trim().isEmpty()) {
            return fail(result, "无法识别上传文件名");
        }
        // 只取纯文件名，规避 ../ 之类的目录穿越
        String fileName;
        try {
            fileName = Paths.get(original).getFileName().toString();
        } catch (Exception e) {
            return fail(result, "非法文件名：" + original);
        }

        if (!fileName.toLowerCase().endsWith(".jar")) {
            return fail(result, "只支持 .jar 文件");
        }
        String expected = properties.getName();
        if (expected != null && !expected.isEmpty() && !fileName.equals(expected)) {
            return fail(result, "文件名必须为 " + expected + "，当前为 " + fileName);
        }

        Path dir;
        Path target;
        try {
            dir = Paths.get(properties.getJarDir()).toAbsolutePath().normalize();
            target = dir.resolve(fileName).normalize();
        } catch (Exception e) {
            return fail(result, "部署目录配置有误：" + properties.getJarDir());
        }
        if (!Files.isDirectory(dir)) {
            return fail(result, "部署目录不存在：" + dir);
        }
        if (!target.startsWith(dir)) {
            return fail(result, "非法的目标路径：" + target);
        }

        // 1. 先落临时文件（同目录，保证 move 是同一文件系统的原子操作）
        Path tmp = dir.resolve(fileName + ".uploading");
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            deleteQuietly(tmp);
            log.error("写入临时文件失败: {}", tmp, e);
            return fail(result, "写入临时文件失败：" + e.getMessage());
        }

        // 2. 简单校验是不是一个合法 jar（ZIP 魔数 PK）
        if (!looksLikeZip(tmp)) {
            deleteQuietly(tmp);
            return fail(result, "文件不是有效的 jar 包（ZIP 结构校验失败）");
        }

        // 3. 原子替换
        try {
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            deleteQuietly(tmp);
            log.error("替换 jar 失败: {} -> {}", tmp, target, e);
            return fail(result, "替换 jar 失败：" + e.getMessage());
        }

        log.info("jar 包已替换: {} ({} 字节)", target, file.getSize());

        // 4. 延迟重启
        boolean scriptReady = properties.getScriptPath() != null
                && Files.isRegularFile(Paths.get(properties.getScriptPath()));
        if (scriptReady) {
            restartDelayed(RESTART_DELAY_MS);
        }

        result.put("success", true);
        result.put("message", scriptReady
                ? "上传成功，服务将在 " + (RESTART_DELAY_MS / 1000) + " 秒后重启"
                : "上传成功，但重启脚本不存在（" + properties.getScriptPath() + "），请手动重启服务");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", fileName);
        data.put("size", file.getSize());
        data.put("target", target.toString());
        data.put("restarting", scriptReady);
        result.put("data", data);
        return result;
    }

    /** 延迟执行重启脚本（独立 daemon 线程，避免被 Spring 优雅停机流程取消） */
    private void restartDelayed(long delayMs) {
        final String scriptPath = properties.getScriptPath();
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            try {
                ProcessBuilder pb;
                String os = System.getProperty("os.name", "").toLowerCase();
                if (os.contains("win")) {
                    pb = new ProcessBuilder("cmd", "/c", scriptPath, "restart");
                } else {
                    pb = new ProcessBuilder("/bin/sh", scriptPath, "restart");
                }
                pb.redirectErrorStream(true);
                pb.inheritIO();
                Process process = pb.start();
                log.info("已启动重启脚本: {} restart (pid={})", scriptPath, process.pid());
            } catch (Exception e) {
                log.error("执行重启脚本失败: {}", scriptPath, e);
            }
        }, "wcs-restart-after-update");
        t.setDaemon(true);
        t.start();
    }

    /** 校验 ZIP 魔数（jar 本质是 zip） */
    private boolean looksLikeZip(Path path) {
        byte[] head = new byte[4];
        try (InputStream in = Files.newInputStream(path)) {
            int read = in.read(head);
            if (read < 4) {
                return false;
            }
            return head[0] == 'P' && head[1] == 'K'
                    && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6));
        } catch (IOException e) {
            return false;
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 清理临时文件失败不阻塞主流程
        }
    }

    private Map<String, Object> fail(Map<String, Object> result, String message) {
        result.put("success", false);
        result.put("message", message);
        return result;
    }
}
