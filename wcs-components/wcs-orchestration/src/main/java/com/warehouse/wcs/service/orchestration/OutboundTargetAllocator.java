package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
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
 * <p>供蓄单池（OrderPoolOrchestrator）在入池前调用：自动预分配目标缓存区位置，
 * 或校验并锁定 WMS 指定的目标位置。校验口径与 {@link StrategyChainPlanner}
 * 的出库编排保持一致。</p>
 *
 * <p>自动分配的选位规则支持项目定制：注册 {@link TargetAllocatorSpi} 插件
 * （按 priority 升序尝试，首个非 null 即终局），无插件或全部放弃时回退内置默认逻辑。</p>
 */
@Component
public class OutboundTargetAllocator {

    private static final Logger log = LoggerFactory.getLogger(OutboundTargetAllocator.class);

    private final PositionService positionService;
    private final SceneRouter sceneRouter;
    private final FlowRuleSupport flowRuleSupport;
    private final OrchestrationFailureContext failureContext;
    private final ObjectProvider<TargetAllocatorSpi> allocatorSpiProvider;

    @Autowired
    public OutboundTargetAllocator(PositionService positionService,
                                   SceneRouter sceneRouter,
                                   FlowRuleSupport flowRuleSupport,
                                   OrchestrationFailureContext failureContext,
                                   ObjectProvider<TargetAllocatorSpi> allocatorSpiProvider) {
        this.positionService = positionService;
        this.sceneRouter = sceneRouter;
        this.flowRuleSupport = flowRuleSupport;
        this.failureContext = failureContext;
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
     * 自动分配出库目标缓存位（唯一实现，StrategyChainPlanner 与蓄单池共用）。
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
     * 指定目标位区域校验口径的唯一来源：StrategyChainPlanner 与 {@link #validateAndLockOutboundTarget} 共用，
     * 避免双份实现漂移。
     */
    public List<String> resolveAllowedTargetZones(TaskFlowRules.FlowRule rule, ZoneType defaultTargetZone) {
        return (rule != null && rule.getTargetZones() != null && !rule.getTargetZones().isEmpty())
                ? rule.getTargetZones()
                : Collections.singletonList(defaultTargetZone.name());
    }

    /**
     * 为出库任务预分配目标缓存区位置（供蓄单池入池前调用）。
     *
     * 目标区域从 SceneConfig.taskFlowRules 读取，不再硬编码 OUTBOUND_BUFFER。
     */
    public String preAllocateOutboundBuffer(String storageCode, String taskNo) {
        String storageAisle = positionService.getAisleCode(storageCode);
        Position storagePos = positionService.getPosition(storageCode);
        Integer storageRowNo = storagePos != null ? storagePos.getRowNo() : null;

        // 从配置获取目标区域
        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = flowRuleSupport.getFlowRule(scene, DirectionRegistry.OUTBOUND);
        String targetZoneCode = rule != null ? rule.getTargetZone() : "OUTBOUND_BUFFER";
        ZoneType targetZone = flowRuleSupport.getZoneType(targetZoneCode, ZoneType.OUTBOUND_BUFFER);

        boolean isDirect = sceneRouter != null
                ? sceneRouter.isDirectAisle(storageAisle, storageRowNo)
                : false;

        // 无空架直运：由场景配置的 noRackMode / NO_DOCK 决定
        boolean isNoRack = isDirect && sceneRouter != null && sceneRouter.isNoRackMode();

        PositionState targetState = isNoRack ? PositionState.FREE
                : isDirect ? PositionState.HAS_RACK
                  : PositionState.FREE;

        AllocatedTarget allocated = autoAllocateOutboundBuffer(taskNo, storageCode, storageAisle, storageRowNo,
                isDirect, isNoRack, targetZone, targetState);
        if (allocated == null) {
            log.warn("[出库预分配] {} 无可用位置: zone={}, state={}, taskNo={}",
                    isDirect ? "直运" : "普通", targetZoneCode, targetState.name(), taskNo);
            return null;
        }

        log.info("[出库预分配] {} 已锁定 {}: {}, taskNo={}, aisle={}, state={}",
                isDirect ? "直运" : "普通",
                targetState == PositionState.HAS_RACK ? "HAS_RACK" : "FREE",
                allocated.code, taskNo, storageAisle, targetState.name());
        return allocated.code;
    }

    /**
     * 校验并锁定 WMS 指定的出库目标位置（蓄单池入池时调用）。
     * <p>
     * 校验口径与 {@link #preAllocateOutboundBuffer} / {@link StrategyChainPlanner#buildOutboundPlan} 保持一致：
     * <ul>
     *   <li>直运巷道 → 期望 HAS_RACK，区域允许 OUTBOUND_RACK_BUFFER 或规则 targetZone</li>
     *   <li>无架直运 / 普通出库 → 期望 FREE，区域必须为规则 targetZone（默认 OUTBOUND_BUFFER）</li>
     * </ul>
     * 校验通过后对该位置执行 CAS 预锁（任务执行时 {@code tryLockSourceTarget} 再锁为可重入幂等）。
     *
     * @param targetCode  WMS 指定的目标位置
     * @param storageCode 出库源位
     * @param taskNo      任务号
     * @return 校验通过返回 targetCode；失败返回 null 并通过 {@link #getLastFailureSummary()} 记录原因
     */
    public String validateAndLockOutboundTarget(String targetCode, String storageCode, String taskNo) {
        Position targetPos = positionService.getPosition(targetCode);
        if (targetPos == null) {
            failureContext.setSingleFailureReason("WMS 指定目标位置不存在: " + targetCode);
            return null;
        }

        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = flowRuleSupport.getFlowRule(scene, DirectionRegistry.OUTBOUND);
        String targetZoneCode = rule != null ? rule.getTargetZone() : "OUTBOUND_BUFFER";
        ZoneType targetZone = flowRuleSupport.getZoneType(targetZoneCode, ZoneType.OUTBOUND_BUFFER);

        String storageAisle = positionService.getAisleCode(storageCode);
        Position storagePos = positionService.getPosition(storageCode);
        Integer storageRowNo = storagePos != null ? storagePos.getRowNo() : null;
        boolean isDirect = sceneRouter != null
                ? sceneRouter.isDirectAisle(storageAisle, storageRowNo)
                : false;
        boolean isNoRack = isDirect && sceneRouter != null && sceneRouter.isNoRackMode();

        PositionState targetState = isNoRack ? PositionState.FREE
                : isDirect ? PositionState.HAS_RACK
                  : PositionState.FREE;

        // 区域校验：直运允许预留区或规则目标区；普通/无架直运必须为规则目标区
        List<String> allowedZones = resolveAllowedTargetZones(rule, targetZone);
        String actualZoneName = targetPos.getZoneType().name();
        boolean zoneOk;
        if (isDirect && !isNoRack) {
            zoneOk = targetPos.getZoneType() == ZoneType.OUTBOUND_RACK_BUFFER
                    || allowedZones.contains(actualZoneName);
        } else {
            zoneOk = targetPos.getZoneType() == targetZone;
        }
        if (!zoneOk) {
            failureContext.setSingleFailureReason(String.format(
                    "WMS 指定目标位置区域不符: %s 期望区域=%s 实际区域=%s",
                    targetCode, String.join(",", allowedZones), targetPos.getZoneCode()));
            return null;
        }

        // 状态 CAS 锁定（可重入：触发编排时 tryLockSourceTarget 再锁幂等）
        if (!positionService.lockPosition(targetCode, targetState, taskNo)) {
            failureContext.setSingleFailureReason(String.format(
                    "WMS 指定目标位置状态不符合: %s 期望=%s 实际=%s lockedBy=%s",
                    targetCode, targetState.name(), targetPos.getState().name(),
                    targetPos.getLockedByTask()));
            return null;
        }
        log.info("[出库目标位] WMS 指定目标位已校验并锁定: {} (区域={}, 期望状态={}), taskNo={}",
                targetCode, targetPos.getZoneCode(), targetState.name(), taskNo);
        return targetCode;
    }

    /** 获取最近一次编排的失败原因摘要文本（适合直接展示） */
    public String getLastFailureSummary() {
        return failureContext.getLastFailureSummary();
    }
}
