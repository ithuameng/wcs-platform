package com.warehouse.simulator.service.pool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.simulator.entity.ActiveChannelEntity;
import com.warehouse.simulator.mapper.ActiveChannelMapper;
import com.warehouse.simulator.service.orchestration.SceneRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 活跃/静默通道管理器（Spring Bean）
 *
 * 职责：
 *   1. 根据各通道订单数，选取前 N 个通道作为活跃通道
 *   2. 其余通道为静默通道，暂不编排
 *   3. 活跃通道在蓄单周期内锁定不变，直到该通道订单全部处理完
 *   4. 活跃通道持久化到数据库，重启后恢复
 *   5. 支持配置最大活跃通道数
 *
 * 通道定义：storageAisleCode（巷道编码，如 A01, A02...）
 */
@Component
public class ActiveChannelManager {

    private static final Logger log = LoggerFactory.getLogger(ActiveChannelManager.class);

    /** 最大活跃通道数（并发控制 N），默认 3。可通过 {@link #setMaxActiveChannels(int)} 热更新 */
    private volatile int maxActiveChannels;

    /** 当前活跃通道列表（有序，按订单数从多到少） */
    private volatile List<String> activeChannels = Collections.emptyList();

    /** 当前静默通道列表 */
    private volatile List<String> silentChannels = Collections.emptyList();

    /** 上次计算的通道分布摘要（用于脏检查） */
    private volatile String lastFingerprint = "";

    /** 数据库持久化 Mapper（可选注入） */
    private final ActiveChannelMapper activeChannelMapper;

    /** 场景路由器（用于热力巷道判断） */
    private final SceneRouter sceneRouter;

    public ActiveChannelManager(
            @Value("${wcs.order-pool.max-active-channels:3}") int maxActiveChannels,
            ActiveChannelMapper activeChannelMapper,
            @Lazy SceneRouter sceneRouter) {
        this.maxActiveChannels = maxActiveChannels;
        this.activeChannelMapper = activeChannelMapper;
        this.sceneRouter = sceneRouter;
        log.info("[通道管理] 初始化完成，最大活跃通道数={}", maxActiveChannels);
    }

    /**
     * 启动时从数据库恢复活跃通道
     * <p>
     * 如果 DB 中有记录则直接恢复，跳过首次 recalculate 以避免重启后活跃通道变化
     */
    @PostConstruct
    public void restoreFromDb() {
        if (activeChannelMapper == null) {
            log.warn("[通道管理] ActiveChannelMapper 未注入，跳过数据库恢复");
            return;
        }

        try {
            List<ActiveChannelEntity> entities = activeChannelMapper.selectList(
                    new LambdaQueryWrapper<ActiveChannelEntity>()
                            .orderByAsc(ActiveChannelEntity::getSortOrder));

            if (entities == null || entities.isEmpty()) {
                log.info("[通道管理] 数据库中无活跃通道记录，等待首次入池触发");
                return;
            }

            List<String> restored = entities.stream()
                    .map(ActiveChannelEntity::getAisleCode)
                    .collect(Collectors.toList());

            this.activeChannels = Collections.unmodifiableList(restored);
            this.silentChannels = Collections.emptyList();

            log.info("[通道管理] 从数据库恢复活跃通道: active={}", restored);
        } catch (Exception e) {
            log.error("[通道管理] 数据库恢复活跃通道失败，将以空状态启动", e);
        }
    }

    // ==================== 核心 API ====================

    /**
     * 根据各通道订单数重新计算活跃/静默通道，并持久化到数据库
     *
     * @param aisleOrderCounts 各通道订单数列表（已按订单数降序）
     * @return 活跃通道列表
     */
    public List<String> recalculate(List<Map.Entry<String, Integer>> aisleOrderCounts) {
        // 过滤掉订单数为 0 的通道（空列表残留的兜底）
        List<Map.Entry<String, Integer>> counts = aisleOrderCounts == null
                ? Collections.emptyList()
                : aisleOrderCounts.stream()
                        .filter(e -> e.getValue() != null && e.getValue() > 0)
                        .collect(Collectors.toList());

        if (counts.isEmpty()) {
            clearActiveState();
            return activeChannels;
        }

        // 热力巷道加权排序：对白名单中的巷道订单数乘以倍率，使其更容易进入活跃通道前列
        if (sceneRouter != null && sceneRouter.isHotAisleEnabled()) {
            int boostFactor = sceneRouter.getHotAisleBoostFactor();
            counts = new ArrayList<>(counts); // 防御性拷贝，避免修改调用方列表
            counts.sort((a, b) -> {
                int weightA = a.getValue() * (sceneRouter.isHotAisle(a.getKey()) ? boostFactor : 1);
                int weightB = b.getValue() * (sceneRouter.isHotAisle(b.getKey()) ? boostFactor : 1);
                return Integer.compare(weightB, weightA); // 降序
            });
            log.debug("[通道管理] 热力巷道已启用，加权排序: boostFactor={}", boostFactor);
        }

        // 脏检查：如果通道分布没变，避免重复计算
        String fingerprint = buildFingerprint(counts);
        if (fingerprint.equals(lastFingerprint)) {
            return activeChannels;
        }

        List<String> newActive = new ArrayList<>();
        List<String> newSilent = new ArrayList<>();

        int limit = Math.min(maxActiveChannels, counts.size());
        for (int i = 0; i < counts.size(); i++) {
            String aisle = counts.get(i).getKey();
            if (i < limit) {
                newActive.add(aisle);
            } else {
                newSilent.add(aisle);
            }
        }

        this.activeChannels = Collections.unmodifiableList(newActive);
        this.silentChannels = Collections.unmodifiableList(newSilent);
        this.lastFingerprint = fingerprint;

        // 持久化到数据库
        persistActiveChannels(newActive);

        log.info("[通道管理] 活跃通道更新: active={}, silent={}",
                newActive, newSilent);
        return this.activeChannels;
    }

    /**
     * 获取当前活跃通道列表（只读）
     */
    public List<String> getActiveChannels() {
        return activeChannels;
    }

    /**
     * 获取当前静默通道列表（只读）
     */
    public List<String> getSilentChannels() {
        return silentChannels;
    }

    /**
     * 判断指定通道是否为活跃通道
     */
    public boolean isActive(String aisleCode) {
        return activeChannels.contains(aisleCode);
    }

    /**
     * 获取活跃通道数量
     */
    public int getActiveCount() {
        return activeChannels.size();
    }

    /**
     * 获取静默通道数量
     */
    public int getSilentCount() {
        return silentChannels.size();
    }

    /**
     * 获取最大活跃通道数配置
     */
    public int getMaxActiveChannels() {
        return maxActiveChannels;
    }

    /**
     * 热更新最大活跃通道数（由 SceneConfigService 在场景加载/切换/编辑时同步）
     */
    public void setMaxActiveChannels(int maxChannels) {
        if (maxChannels <= 0) return;
        int old = this.maxActiveChannels;
        this.maxActiveChannels = maxChannels;
        if (old != maxChannels) {
            log.info("[通道管理] 最大活跃通道数已更新: {} → {}", old, maxChannels);
        }
    }

    /**
     * 清空状态（系统重置用），同时清理数据库记录
     */
    public void reset() {
        clearActiveState();
        log.info("[通道管理] 已重置");
    }

    // ==================== 内部工具 ====================

    private void clearActiveState() {
        activeChannels = Collections.emptyList();
        silentChannels = Collections.emptyList();
        lastFingerprint = "";
        deletePersistedChannels();
    }

    private String buildFingerprint(List<Map.Entry<String, Integer>> counts) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : counts) {
            sb.append(e.getKey()).append(':').append(e.getValue()).append(';');
        }
        return sb.toString();
    }

    // ==================== 持久化 ====================

    private void persistActiveChannels(List<String> aisles) {
        if (activeChannelMapper == null) return;
        try {
            // 先删后插，保证与内存状态一致
            activeChannelMapper.delete(new LambdaQueryWrapper<>());
            for (int i = 0; i < aisles.size(); i++) {
                ActiveChannelEntity entity = new ActiveChannelEntity();
                entity.setAisleCode(aisles.get(i));
                entity.setSortOrder(i);
                activeChannelMapper.insert(entity);
            }
            log.debug("[通道管理] 活跃通道已持久化: {}", aisles);
        } catch (Exception e) {
            log.error("[通道管理] 持久化活跃通道失败", e);
        }
    }

    private void deletePersistedChannels() {
        if (activeChannelMapper == null) return;
        try {
            activeChannelMapper.delete(new LambdaQueryWrapper<>());
            log.debug("[通道管理] 持久化活跃通道已清空");
        } catch (Exception e) {
            log.error("[通道管理] 清空持久化活跃通道失败", e);
        }
    }
}
