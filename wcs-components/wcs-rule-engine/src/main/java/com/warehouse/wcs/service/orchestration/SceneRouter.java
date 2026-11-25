package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.warehouse.wcs.spi.HotAisleProvider;
import com.warehouse.wcs.spi.RackModeProvider;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.*;

/**
 * 场景路由器
 *
 * 根据当前激活的场景配置，决定：
 *   1. 是否允许某类任务（入库/出库/移库）
 *   2. 是否启用直运模式
 *   3. 使用哪种 AGV 类型
 *   4. 接驳位策略（NORMAL/SKIP/NO_DOCK）
 */
@Component
public class SceneRouter implements HotAisleProvider, RackModeProvider {

    private static final Logger log = LoggerFactory.getLogger(SceneRouter.class);

    private final SceneConfigProvider sceneConfigService;
    private final PositionService positionService;

    /** 直运配置的正则 */
    private static final Pattern DIRECT_AISLE_PATTERN = Pattern.compile("\\(([^)]+)\\)");

    public SceneRouter(SceneConfigProvider sceneConfigService, PositionService positionService) {
        this.sceneConfigService = sceneConfigService;
        this.positionService = positionService;
    }

    /**
     * 获取当前激活的场景配置
     */
    public SceneConfig getActiveScene() {
        return sceneConfigService.getActiveScene();
    }

    // ==================== 任务类型校验 ====================

    /**
     * 校验入库任务是否允许
     * @throws IllegalStateException 如果不允许
     */
    public void checkInboundAllowed() {
        SceneConfig scene = getActiveScene();
        if (!scene.isInboundEnabled()) {
            throw new IllegalStateException("当前场景 '" + scene.getSceneName() + "' 不允许入库操作");
        }
    }

    /**
     * 校验出库任务是否允许
     */
    public void checkOutboundAllowed() {
        SceneConfig scene = getActiveScene();
        if (!scene.isOutboundEnabled()) {
            throw new IllegalStateException("当前场景 '" + scene.getSceneName() + "' 不允许出库操作");
        }
    }

    /**
     * 校验移库任务是否允许
     */
    public void checkMoveAllowed() {
        SceneConfig scene = getActiveScene();
        if (!scene.isMoveEnabled()) {
            throw new IllegalStateException("当前场景 '" + scene.getSceneName() + "' 不允许移库操作");
        }
    }

    /**
     * 校验补空架任务是否允许
     */
    public void checkReplenishAllowed() {
        SceneConfig scene = getActiveScene();
        if (!scene.isReplenishEnabled()) {
            throw new IllegalStateException("当前场景 '" + scene.getSceneName() + "' 不允许补空架操作");
        }
    }

    /** 按方向编码校验场景是否允许该任务 */
    public void checkDirectionAllowed(String directionCode) {
        SceneConfig scene = getActiveScene();
        if (scene == null || !scene.isDirectionEnabled(directionCode)) {
            throw new IllegalStateException("当前场景 '" + (scene == null ? "未知" : scene.getSceneName())
                    + "' 不允许任务方向 " + directionCode);
        }
    }

    // ==================== 直运判断 ====================

    /**
     * 判断指定巷道+排号是否为直运模式
     */
    public boolean isDirectAisle(String aisleCode, Integer rowNo) {
        SceneConfig scene = getActiveScene();

        // 全域直运
        if (scene.isGlobalDirect()) {
            return true;
        }

        // 无直运配置
        if (scene.getDirectAisles() == null || scene.getDirectAisles().isEmpty()) {
            return false;
        }

        if (aisleCode == null) return false;

        Map<String, Set<Integer>> config = parseDirectAisleConfig(scene.getDirectAisles());
        Set<Integer> rows = config.get(aisleCode);
        if (rows == null) return false;
        // 空集合 = 全巷道直运
        if (rows.isEmpty()) return true;
        // 非空集合 = 仅匹配指定排号
        return rowNo != null && rows.contains(rowNo);
    }

    // ==================== AGV 类型判断 ====================

    /**
     * 是否启用潜伏AGV
     */
    public boolean isLatentEnabled() {
        return getActiveScene().isLatentEnabled();
    }

    /**
     * 是否启用搬运AGV
     */
    public boolean isCarryEnabled() {
        return getActiveScene().isCarryEnabled();
    }

    // ==================== 接驳位策略 ====================

    /**
     * 是否跳过接驳位（纯搬运直达或全域直运）
     */
    public boolean isSkipDock() {
        return getActiveScene().isSkipDock();
    }

    /**
     * 是否无接驳位
     */
    public boolean isNoDock() {
        return getActiveScene().isNoDock();
    }

    /**
     * 当前仓库是否处于无空架模式
     * <p>满足任一条件即为无空架模式：
     * <ul>
     *   <li>dockStrategy 为 NO_DOCK（无接驳位，天然无空架）</li>
     *   <li>场景配置 noRackMode=true（固定支架模式：有接驳位但支架常驻、无移动空架）</li>
     * </ul>
     * SKIP（跳过接驳位）仍会留空架，不属于无空架模式。
     */
    @Override
    public boolean isNoRackMode() {
        SceneConfig scene = getActiveScene();
        return scene.isNoDock() || scene.isNoRackMode();
    }

    /**
     * 是否允许出库缓存区腾位（VACATE）兜底。
     * <p>腾位兜底语义：出库缓存区（OUTBOUND_BUFFER）无 FREE 位置时，将缓存区内可移动空架
     * （HAS_RACK）搬到其它区域腾出位置。该能力仅在仓库存在"可移动空架"时才有意义，
     * 因此与无空架模式互斥：
     * <ul>
     *   <li>移动支架场景（STANDARD）：允许腾位</li>
     *   <li>直接搬运场景（DIRECT_CARRY_NO_RACK / NO_DOCK）：无空架，禁止腾位</li>
     *   <li>固定支架场景（FIXED_DOCK / noRackMode=true）：支架常驻，禁止腾位</li>
     * </ul>
     */
    public boolean isOutboundVacateEnabled() {
        return !isNoRackMode();
    }

    // ==================== 热力巷道 ====================

    /**
     * 判断指定巷道是否为热力巷道（高优先级调度）
     * <p>
     * 热力巷道由场景配置中的 highPriorityAisles 白名单决定。
     * 仅当 hotAisleEnabled=true 时才生效。
     */
    public boolean isHotAisle(String aisleCode) {
        SceneConfig scene = getActiveScene();
        if (!scene.isHotAisleEnabled()) {
            return false;
        }
        String aisles = scene.getHighPriorityAisles();
        if (aisles == null || aisles.isEmpty()) {
            return false;
        }
        if (aisleCode == null) return false;
        return Arrays.asList(aisles.split(",")).stream()
                .anyMatch(a -> a.trim().equalsIgnoreCase(aisleCode));
    }

    /**
     * 获取热力巷道排单优先级倍率
     */
    public int getHotAisleBoostFactor() {
        return getActiveScene().getHotAisleBoostFactor();
    }

    /**
     * 热力巷道功能是否启用
     */
    public boolean isHotAisleEnabled() {
        return getActiveScene().isHotAisleEnabled();
    }

    // ==================== 解析直运配置 ====================

    private static Map<String, Set<Integer>> parseDirectAisleConfig(String config) {
        if (config == null || config.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Set<Integer>> result = new LinkedHashMap<>();
        Matcher matcher = DIRECT_AISLE_PATTERN.matcher(config);
        while (matcher.find()) {
            String group = matcher.group(1).trim();
            int commaIdx = group.indexOf(',');
            if (commaIdx > 0) {
                String aisle = group.substring(0, commaIdx).trim();
                String rowStr = group.substring(commaIdx + 1).trim();
                try {
                    int row = Integer.parseInt(rowStr);
                    result.computeIfAbsent(aisle, k -> new LinkedHashSet<>()).add(row);
                } catch (NumberFormatException ignored) {}
            } else {
                result.putIfAbsent(group, Collections.emptySet());
            }
        }
        return result;
    }
}
