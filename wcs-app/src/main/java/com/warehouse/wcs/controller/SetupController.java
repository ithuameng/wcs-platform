package com.warehouse.wcs.controller;

import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.setup.SetupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 初始化向导 REST API
 *
 * 路径前缀：/api/setup
 *
 * 提供端点：
 *   1. GET  /api/setup/status     — 查询系统是否已完成初始化
 *   2. GET  /api/setup/templates  — 获取场景模板列表
 *   3. POST /api/setup/complete   — 一键完成初始化
 */
@RestController
@RequestMapping("/api/setup")
public class SetupController {

    private static final Logger log = LoggerFactory.getLogger(SetupController.class);

    private final SetupService setupService;
    private final SceneConfigService sceneConfigService;

    public SetupController(SetupService setupService,
                           SceneConfigService sceneConfigService) {
        this.setupService = setupService;
        this.sceneConfigService = sceneConfigService;
    }

    /**
     * 查询系统初始化状态
     *
     * 检测场景模板是否已激活，作为初始化完成的标志。
     */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", setupService.getStatus());
        return result;
    }

    /**
     * 获取可用场景模板列表
     */
    @GetMapping("/templates")
    public Map<String, Object> templates() {
        List<com.warehouse.wcs.model.SceneConfig> scenes = sceneConfigService.listAll();
        List<Map<String, Object>> data = new ArrayList<>();
        for (com.warehouse.wcs.model.SceneConfig scene : scenes) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sceneCode", scene.getSceneCode());
            item.put("sceneName", scene.getSceneName());
            item.put("description", scene.getDescription());
            // 根据场景能力推导标签列表
            List<String> chips = new ArrayList<>();
            if (scene.isInboundEnabled()) chips.add("入库");
            if (scene.isOutboundEnabled()) chips.add("出库");
            if (scene.isMoveEnabled()) chips.add("移库");
            if (scene.isReplenishEnabled()) chips.add("补空架");
            if (scene.isLatentEnabled()) chips.add("潜伏AGV");
            if (scene.isCarryEnabled()) chips.add("搬运AGV");
            if (scene.isGlobalDirect()) chips.add("全域直运");
            item.put("chips", chips);
            data.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    /**
     * 一键完成系统初始化
     *
     * 请求体示例：
     * {
     *   "sceneCode": "STANDARD",
     *   "positionGrid": {
     *     "aisleMin": 1, "aisleMax": 6,
     *     "rowMin": 1,   "rowMax": 2,
     *     "colMin": 1,   "colMax": 15,
     *     "layerMin": 1, "layerMax": 4
     *   }
     * }
     */
    @PostMapping("/complete")
    public Map<String, Object> complete(@RequestBody SetupService.SetupRequest request) {
        log.info("收到初始化请求: sceneCode={}, hasGrid={}",
                request.getSceneCode(), request.getPositionGrid() != null);

        Map<String, Object> result = setupService.complete(request);

        // 初始化成功后刷新 SceneConfig 缓存
        if (Boolean.TRUE.equals(result.get("success"))) {
            try {
                sceneConfigService.init();
                log.info("场景缓存已刷新");
            } catch (Exception e) {
                log.warn("刷新场景缓存失败: {}", e.getMessage());
            }
        }

        return result;
    }
}
