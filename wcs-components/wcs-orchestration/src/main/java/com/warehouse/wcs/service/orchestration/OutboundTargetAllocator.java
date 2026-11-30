package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.orchestration.spi.TargetAllocationContext;
import com.warehouse.wcs.service.orchestration.spi.TargetAllocatorSpi;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 出库目标位分配（Spring Bean）。
 *
 * <p>供 {@link StrategyChainPlanner} 在出库编排时自动分配目标缓存区位置
 * （直运预留区优先 / 编码升序）。自动分配的选位规则支持项目定制：注册
 * {@link TargetAllocatorSpi} 插件（按 priority 升序尝试，首个非 null 即终局），
 * 无插件或全部放弃时回退内置默认逻辑。</p>
 */
@Component
public class OutboundTargetAllocator {

    private static final Logger log = LoggerFactory.getLogger(OutboundTargetAllocator.class);

    private final PositionService positionService;
    private final ObjectProvider<TargetAllocatorSpi> allocatorSpiProvider;

    @Autowired
    public OutboundTargetAllocator(PositionService positionService,
                                   ObjectProvider<TargetAllocatorSpi> allocatorSpiProvider) {
        this.positionService = positionService;
        this.allocatorSpiProvider = allocatorSpiProvider;
    }

    // ==================== 共享口径（唯一实现，StrategyChainPlanner 出库编排复用） ====================

    /** 自动分配结果：位置编码 + 实际生效目标区域（直运预留区优先时区域会被覆盖） */
    public static class AllocatedTarget {
        public final String code;
        public final ZoneType zone;

        public AllocatedTarget(String code, ZoneType zone) {
            this.code = code;
            this.zone = zone;
        }
    }

    /**
     * 自动分配出库目标缓存位（出库编排唯一实现）。
     *
     * <p>Phase 1 — SPI 插件链（项目定制选位）：按 priority 升序依次尝试，
     * 首个返回非 null 即终局；返回的候选位由本方法按 targetState CAS 锁定
     * （同任务重复锁定幂等可重入），锁定失败视为放弃继续下一插件，插件异常捕获跳过。</p>
     *
     * <p>Phase 2 — 内置默认逻辑（无插件或全部放弃时）：</p>
     * <ul>
     *   <li>直运非无架：优先预留区 OUTBOUND_RACK_BUFFER，找不到兜底 targetZone</li>
     *   <li>无架直运 / 普通出库：直接在 targetZone 内按编码升序分配</li>
     * </ul>
     *
     * 分配成功即完成 CAS 锁定；无可用位置返回 null（调用方负责写失败原因）。
     */
    public AllocatedTarget autoAllocateOutboundBuffer(String taskNo, String storageCode, String storageAisle,
                                                      Integer storageRowNo, boolean isDirect, boolean isNoRackDirect,
                                                      ZoneType targetZone, PositionState targetState) {
        // Phase 1：SPI 插件链
        for (TargetAllocatorSpi spi : sortedSpiChain()) {
            String candidate;
            try {
                candidate = spi.allocate(new TargetAllocationContext(
                        taskNo, storageCode, storageAisle, storageRowNo,
                        isDirect, isNoRackDirect, targetZone, targetState));
            } catch (Exception e) {
                log.error("[出库-选位] SPI {} 执行异常，跳过", spi.name(), e);
                continue;
            }
            if (candidate == null) {
                continue;
            }
            if (!positionService.lockPosition(candidate, targetState, taskNo)) {
                log.warn("[出库-选位] SPI {} 返回的 {} 锁定失败(状态不符或已被占)，继续下一插件", spi.name(), candidate);
                continue;
            }
            Position pos = positionService.getPosition(candidate);
            ZoneType actualZone = pos != null ? pos.getZoneType() : targetZone;
            log.info("[出库-选位] SPI {} 选定目标位: {} (区域={}, 状态={})",
                    spi.name(), candidate, actualZone.getDesc(), targetState.name());
            return new AllocatedTarget(candidate, actualZone);
        }

        // Phase 2：内置默认逻辑
        // 直运出库优先用预留区，找不到则兜底 targetZone
        Position pos = null;
        ZoneType actualZone = targetZone;
        if (isDirect && !isNoRackDirect) {
            pos = positionService.findAndLockByCodeAscending(
                    ZoneType.OUTBOUND_RACK_BUFFER, targetState, taskNo, null);
            if (pos != null) {
                actualZone = ZoneType.OUTBOUND_RACK_BUFFER;
                log.info("[出库-直运] 优先使用预留区: {}", pos.getPositionCode());
            }
        }
        if (pos == null) {
            pos = positionService.findAndLockByCodeAscending(
                    targetZone, targetState, taskNo, null);
        }
        if (pos == null) {
            return null;
        }
        return new AllocatedTarget(pos.getPositionCode(), actualZone);
    }

    /** SPI 插件链：按 priority 升序（priority() 优先于 Spring @Order） */
    private List<TargetAllocatorSpi> sortedSpiChain() {
        return allocatorSpiProvider.orderedStream()
                .sorted(Comparator.comparingInt(TargetAllocatorSpi::priority))
                .collect(Collectors.toList());
    }

    /**
     * 统一计算出库允许目标区域列表：规则 targetZones，未配置时兜底规则默认区域。
     * 指定目标位区域校验口径的唯一来源（出库编排复用），避免双份实现漂移。
     */
    public List<String> resolveAllowedTargetZones(TaskFlowRules.FlowRule rule, ZoneType defaultTargetZone) {
        return (rule != null && rule.getTargetZones() != null && !rule.getTargetZones().isEmpty())
                ? rule.getTargetZones()
                : Collections.singletonList(defaultTargetZone.name());
    }
}
