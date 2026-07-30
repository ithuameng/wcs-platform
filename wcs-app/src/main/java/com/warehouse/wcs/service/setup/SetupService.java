package com.warehouse.wcs.service.setup;

import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.mapper.SceneConfigMapper;
import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.position.LocationManageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 初始化向导编排服务
 *
 * 两步完成初始化：
 *   1. 激活仓库场景模板
 *   2. 批量生成库位网格
 *
 * 注意：AGV 配置、WMS 回调等通过手动修改 application.yml 完成。
 */
@Service
public class SetupService {

    private static final Logger log = LoggerFactory.getLogger(SetupService.class);

    private final SceneConfigService sceneConfigService;
    private final SceneConfigMapper sceneConfigMapper;
    private final LocationManageService locationManageService;

    public SetupService(SceneConfigService sceneConfigService,
                        SceneConfigMapper sceneConfigMapper,
                        LocationManageService locationManageService) {
        this.sceneConfigService = sceneConfigService;
        this.sceneConfigMapper = sceneConfigMapper;
        this.locationManageService = locationManageService;
    }

    /**
     * 一键完成系统初始化
     */
    @Transactional
    public Map<String, Object> complete(SetupRequest setupRequest) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> steps = new ArrayList<>();

        try {
            // Step 1: 激活场景模板
            activateScene(setupRequest.getSceneCode(), steps);

            // Step 2: 生成库位网格
            generatePositions(setupRequest.getPositionGrid(), steps);

            result.put("success", true);
            result.put("message", "初始化完成");
            result.put("steps", steps);
            log.info("系统初始化完成，执行步骤: {}", steps);

        } catch (Exception e) {
            log.error("初始化失败: {}", e.getMessage(), e);
            result.put("success", false);
            result.put("message", "初始化失败: " + e.getMessage());
            result.put("steps", steps);
        }

        return result;
    }

    /**
     * 获取当前初始化状态
     *
     * 检测逻辑：场景模板是否已激活（DB 中有 active=true 的记录）。
     */
    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        SceneConfigEntity active = sceneConfigMapper.selectActive();
        status.put("initialized", active != null);
        if (active != null) {
            status.put("activeScene", active.getSceneCode());
            status.put("activeSceneName", active.getSceneName());
        }
        return status;
    }

    // ==================== 私有步骤方法 ====================

    private void activateScene(String sceneCode, List<String> steps) {
        final String code = (sceneCode == null || sceneCode.trim().isEmpty())
                ? "STANDARD" : sceneCode.trim();

        SceneConfigEntity entity = sceneConfigMapper.selectByCode(code);
        if (entity == null) {
            // 尝试模糊匹配
            List<SceneConfigEntity> all = sceneConfigMapper.selectList(null);
            entity = all.stream()
                    .filter(e -> e.getSceneCode().equalsIgnoreCase(code))
                    .findFirst()
                    .orElse(null);
        }
        if (entity == null) {
            // 降级：激活第一个
            List<SceneConfigEntity> all = sceneConfigMapper.selectList(null);
            if (all != null && !all.isEmpty()) {
                entity = all.get(0);
                log.warn("未找到场景 {}，降级使用 {}", code, entity.getSceneCode());
            } else {
                throw new RuntimeException("数据库中无可用场景模板，请先执行 SQL 初始化");
            }
        }
        sceneConfigMapper.deactivateAll();
        sceneConfigMapper.activateById(entity.getId());
        steps.add("场景模板已激活: " + entity.getSceneCode() + " (" + entity.getSceneName() + ")");
        log.info("激活场景: {}", entity.getSceneCode());
    }

    private void generatePositions(PositionGridParams grid, List<String> steps) {
        if (grid == null) {
            grid = createDefaultGrid();
        }
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("prefix", grid.getPrefix());
        req.put("separator", grid.getSeparator());
        req.put("aislePrefix", grid.getAislePrefix());
        req.put("aislePad", grid.getAislePad());
        req.put("rowPad", grid.getRowPad());
        req.put("colPad", grid.getColPad());
        req.put("layerPad", grid.getLayerPad());
        req.put("aisleMin", grid.getAisleMin());
        req.put("aisleMax", grid.getAisleMax());
        req.put("rowMin", grid.getRowMin());
        req.put("rowMax", grid.getRowMax());
        req.put("colMin", grid.getColMin());
        req.put("colMax", grid.getColMax());
        req.put("layerMin", grid.getLayerMin());
        req.put("layerMax", grid.getLayerMax());

        Map<String, Object> genResult = locationManageService.batchGenerate(req);
        int generated = intOf(genResult.get("generated"), 0);
        int skipped = intOf(genResult.get("skipped"), 0);
        steps.add(String.format("库位网格已生成: 新增 %d 条，跳过 %d 条", generated, skipped));
    }

    // ==================== 工具方法 ====================

    private PositionGridParams createDefaultGrid() {
        PositionGridParams grid = new PositionGridParams();
        grid.setPrefix("ST");
        grid.setSeparator("-");
        grid.setAislePrefix("A");
        grid.setAislePad(2);
        grid.setRowPad(2);
        grid.setColPad(2);
        grid.setLayerPad(1);
        grid.setAisleMin(1);
        grid.setAisleMax(4);
        grid.setRowMin(1);
        grid.setRowMax(2);
        grid.setColMin(1);
        grid.setColMax(10);
        grid.setLayerMin(1);
        grid.setLayerMax(3);
        return grid;
    }

    private int intOf(Object val, int def) {
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof String) {
            try { return Integer.parseInt((String) val); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    // ==================== 内部模型类 ====================

    /**
     * 前端提交的初始化请求
     */
    public static class SetupRequest {
        private String sceneCode;
        private PositionGridParams positionGrid;

        public String getSceneCode() { return sceneCode; }
        public void setSceneCode(String sceneCode) { this.sceneCode = sceneCode; }

        public PositionGridParams getPositionGrid() { return positionGrid; }
        public void setPositionGrid(PositionGridParams positionGrid) { this.positionGrid = positionGrid; }
    }

    /**
     * 库位网格生成参数
     */
    public static class PositionGridParams {
        private String prefix = "ST";
        private String separator = "-";
        private String aislePrefix = "A";
        private int aislePad = 2;
        private int rowPad = 2;
        private int colPad = 2;
        private int layerPad = 1;
        private int aisleMin = 1;
        private int aisleMax = 4;
        private int rowMin = 1;
        private int rowMax = 2;
        private int colMin = 1;
        private int colMax = 10;
        private int layerMin = 1;
        private int layerMax = 3;

        public String getPrefix() { return prefix; }
        public void setPrefix(String prefix) { this.prefix = prefix; }
        public String getSeparator() { return separator; }
        public void setSeparator(String separator) { this.separator = separator; }
        public String getAislePrefix() { return aislePrefix; }
        public void setAislePrefix(String aislePrefix) { this.aislePrefix = aislePrefix; }
        public int getAislePad() { return aislePad; }
        public void setAislePad(int aislePad) { this.aislePad = aislePad; }
        public int getRowPad() { return rowPad; }
        public void setRowPad(int rowPad) { this.rowPad = rowPad; }
        public int getColPad() { return colPad; }
        public void setColPad(int colPad) { this.colPad = colPad; }
        public int getLayerPad() { return layerPad; }
        public void setLayerPad(int layerPad) { this.layerPad = layerPad; }
        public int getAisleMin() { return aisleMin; }
        public void setAisleMin(int aisleMin) { this.aisleMin = aisleMin; }
        public int getAisleMax() { return aisleMax; }
        public void setAisleMax(int aisleMax) { this.aisleMax = aisleMax; }
        public int getRowMin() { return rowMin; }
        public void setRowMin(int rowMin) { this.rowMin = rowMin; }
        public int getRowMax() { return rowMax; }
        public void setRowMax(int rowMax) { this.rowMax = rowMax; }
        public int getColMin() { return colMin; }
        public void setColMin(int colMin) { this.colMin = colMin; }
        public int getColMax() { return colMax; }
        public void setColMax(int colMax) { this.colMax = colMax; }
        public int getLayerMin() { return layerMin; }
        public void setLayerMin(int layerMin) { this.layerMin = layerMin; }
        public int getLayerMax() { return layerMax; }
        public void setLayerMax(int layerMax) { this.layerMax = layerMax; }
    }
}
