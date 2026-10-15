package com.warehouse.wcs.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 运营台前端偏好持久化接口 — 将浏览器 localStorage 中的界面配置
 * （快捷键 / 隐藏菜单 / 主题 / 页面布局）同步到后端单机 JSON 文件，
 * 浏览器清缓存、换浏览器/换机器后，前端启动时自动拉取恢复，无需重新配置。
 *
 * 接口：
 *   GET /api/ops/prefs   拉取全部偏好  { prefs: { key: JSON串 } }
 *   PUT /api/ops/prefs   全量保存偏好  { prefs: { key: JSON串 } }
 *
 * 存储：${wcs.prefs.file-path:data/prefs.json}（默认工作目录下 data 目录）。
 * 单机部署场景足够，多浏览器并发按 last-write-wins 处理。
 */
@RestController
@RequestMapping("/api/ops/prefs")
public class PreferenceController {

    private static final Logger log = LoggerFactory.getLogger(PreferenceController.class);

    /** 单 key 长度上限，防止异常数据撑爆文件 */
    private static final int MAX_KEY_LEN = 128;
    /** 单 value 长度上限（1MB） */
    private static final int MAX_VALUE_LEN = 1_000_000;

    private final ObjectMapper objectMapper;
    private final File storeFile;
    private final ReentrantLock lock = new ReentrantLock();
    private Map<String, String> prefs;

    public PreferenceController(ObjectMapper objectMapper,
                                @Value("${wcs.prefs.file-path:data/prefs.json}") String filePath) {
        this.objectMapper = objectMapper;
        this.storeFile = new File(filePath);
    }

    @GetMapping
    public Map<String, Object> get() {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("prefs", snapshot());
        return resp;
    }

    @PutMapping
    public Map<String, Object> put(@RequestBody Map<String, Object> body) {
        try {
            Object prefsObj = body.get("prefs");
            if (!(prefsObj instanceof Map)) {
                return err("prefs 字段必须为 JSON 对象");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> incoming = (Map<String, Object>) prefsObj;

            Map<String, String> cleaned = new HashMap<>();
            for (Map.Entry<String, Object> e : incoming.entrySet()) {
                String key = e.getKey();
                if (key == null || key.isEmpty() || key.length() > MAX_KEY_LEN) continue;
                Object value = e.getValue();
                String sv = value == null ? null : String.valueOf(value);
                if (sv == null || sv.length() > MAX_VALUE_LEN) continue;
                cleaned.put(key, sv);
            }
            save(cleaned);
            return ok("偏好已保存 " + cleaned.size() + " 项");
        } catch (Exception e) {
            log.error("保存前端偏好失败", e);
            return err("保存失败: " + e.getMessage());
        }
    }

    private Map<String, String> snapshot() {
        lock.lock();
        try {
            return new HashMap<>(load());
        } finally {
            lock.unlock();
        }
    }

    private void save(Map<String, String> incoming) {
        lock.lock();
        try {
            Map<String, String> merged = new HashMap<>(load());
            merged.putAll(incoming);
            write(merged);
            this.prefs = merged;
        } catch (IOException e) {
            throw new IllegalStateException("写入偏好文件失败", e);
        } finally {
            lock.unlock();
        }
    }

    private Map<String, String> load() {
        if (prefs != null) return prefs;
        if (!storeFile.exists()) return new HashMap<>();
        try {
            Map<String, String> m = objectMapper.readValue(storeFile,
                    new TypeReference<Map<String, String>>() {});
            prefs = m != null ? m : new HashMap<>();
        } catch (IOException e) {
            log.warn("读取偏好文件失败，按空配置处理: {}", storeFile.getAbsolutePath(), e);
            prefs = new HashMap<>();
        }
        return prefs;
    }

    /** 原子写：先写临时文件再 rename，避免进程中断留下半截 JSON */
    private void write(Map<String, String> data) throws IOException {
        File dir = storeFile.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            log.warn("创建偏好目录失败: {}", dir.getAbsolutePath());
        }
        File tmp = new File(storeFile.getAbsolutePath() + ".tmp");
        objectMapper.writeValue(tmp, data);
        if (!tmp.renameTo(storeFile) && !storeFile.exists()) {
            // rename 失败（如跨文件系统）且目标不存在时，直接写目标文件兜底
            objectMapper.writeValue(storeFile, data);
        }
    }

    private Map<String, Object> ok(String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", true);
        m.put("message", message);
        return m;
    }

    private Map<String, Object> err(String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", false);
        m.put("message", message);
        return m;
    }
}
