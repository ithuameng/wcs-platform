package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 任务编排调度器（Spring Bean）— 多场景配置化版本
 *
 * 职责：
 *   1. 根据当前激活的场景配置，选择策略链
 *   2. 前置校验 + 预锁源/目标位
 *   3. 委托具体策略构建步骤链
 *   4. 失败时回滚预锁
 *
 * 与旧版的关键区别：
 *   - 不再硬编码策略选择，改为从 SceneRouter + StrategyChainFactory 动态获取
 *   - 支持场景切换后实时生效
 */
@Component
public class TaskOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(TaskOrchestrator.class);

    private final PositionService positionService;
    private final SceneRouter sceneRouter;
    private final StrategyChainFactory strategyChainFactory;
    private final OrchestrationTraceStore traceStore;

    /** 最近一次编排的失败原因（供外部查询） */
    private volatile List<String> lastFailureReasons = Collections.emptyList();

    /**
     * 最近一次出库编排是否因"自动分配出库缓存区/目标缓存区无位置可用"而失败。
     * <p>供 {@code TaskCommandService} 判断是否需要触发腾位（VACATE）兜底，
     * 避免依赖失败文案字符串匹配。</p>
     */
    private volatile boolean lastOutboundTargetNoFree = false;

    /** AGV 车队配置（可选注入：点对点指定车任务按 robotId 解析车辆类型） */
    private AgvFleetConfig agvFleetConfig;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAgvFleetConfig(AgvFleetConfig agvFleetConfig) {
        this.agvFleetConfig = agvFleetConfig;
    }

    /**
     * Spring 注入构造器（生产环境用）
     */
    @org.springframework.beans.factory.annotation.Autowired
    public TaskOrchestrator(PositionService positionService,
                            SceneRouter sceneRouter,
                            StrategyChainFactory strategyChainFactory,
                            OrchestrationTraceStore traceStore) {
        this.positionService = positionService;
        this.sceneRouter = sceneRouter;
        this.strategyChainFactory = strategyChainFactory;
        this.traceStore = traceStore;
        log.info("TaskOrchestrator 初始化完成 (多场景配置化模式)");
    }



    // ==================== 入库编排 ====================

    /**
     * 构建入库任务计划（支持普通入库 + 余料回库 + 任意配置的缓存区入库）
     *
     * 所有区域映射、任务标签均从 SceneConfig.taskFlowRules 读取，不再硬编码。
     */
    public TaskPlan buildInboundPlan(String taskNo, String bufferCode, String storageCode) {
        // 场景权限校验
        if (sceneRouter != null) {
            sceneRouter.checkInboundAllowed();
        }

        // 从配置获取流向规则
        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = getInboundFlowRule(scene);

        // 动态检测源位区域类型
        Position bufferPos = positionService.getPosition(bufferCode);
        ZoneType sourceZone = bufferPos != null ? bufferPos.getZoneType() : ZoneType.INBOUND_BUFFER;
        String sourceZoneCode = sourceZone.getCode();

        // 校验源位区域是否在允许列表中
        if (rule != null && rule.getSourceZones() != null && !rule.getSourceZones().isEmpty()) {
            if (!rule.getSourceZones().contains(sourceZoneCode)) {
                log.error("[入库] 源位区域 {} 不在允许列表 {} 中，任务被拒绝",
                        sourceZoneCode, rule.getSourceZones());
                lastFailureReasons = Collections.singletonList("源位区域 " + sourceZoneCode + " 不在允许列表 " + rule.getSourceZones() + " 中");
                return null;
            }
        }

        // 任务标签（从配置读取）
        String taskLabel = getInboundTaskLabel(scene, sourceZoneCode);

        String storageAisle = positionService.getAisleCode(storageCode);
        Position storagePos = positionService.getPosition(storageCode);
        Integer storageRowNo = storagePos != null ? storagePos.getRowNo() : null;

        // 判断是否直运（场景配置驱动）
        boolean isDirect = sceneRouter != null
                ? sceneRouter.isDirectAisle(storageAisle, storageRowNo)
                : false;

        // 出库空架缓存区的货架只能回库到直运巷道存储位
        if (sourceZone == ZoneType.OUTBOUND_RACK_BUFFER && !isDirect) {
            log.error("[{}] 出库空架缓存区只允许回库到直运巷道，目标巷道 {} 非直运巷道，任务被拒绝",
                    taskLabel, storageAisle);
            lastFailureReasons = Collections.singletonList(
                    "出库空架缓存区货架只能回库到直运巷道，目标巷道 " + storageAisle + " 非直运巷道");
            return null;
        }

        // 获取策略链（场景配置驱动，策略由用户上传的插件 jar 提供）
        List<OrchestrationStrategy> chain;
        if (sceneRouter != null && strategyChainFactory != null) {
            chain = strategyChainFactory.buildInboundChain(scene);
        } else {
            // 独立测试模式下 strategyChainFactory 为 null，无策略可用
            chain = Collections.emptyList();
        }

        if (chain.isEmpty()) {
            log.error("[{}] 入库策略链为空，任务被拒绝", taskLabel);
            lastFailureReasons = Collections.singletonList("入库策略链为空，无可用策略");
            return null;
        }

        // 从规则获取期望状态
        PositionState sourceExpect = parseState(rule != null ? rule.getSourceExpect() : null, PositionState.HAS_RACK_GOODS);
        PositionState targetExpect = parseState(rule != null ? rule.getTargetExpect() : null, PositionState.FREE);
        ZoneType targetZone = getZoneType(rule != null ? rule.getTargetZone() : null, ZoneType.STORAGE);

        String label = taskLabel;
        OrchestrationResult result = buildWithStrategies(taskNo,
                bufferCode, sourceExpect, sourceZone,
                storageCode, targetExpect, targetZone,
                label, storageAisle, storageRowNo,
                "INBOUND",
                chain.toArray(new OrchestrationStrategy[0]));
        if (!result.isSuccess()) {
            lastFailureReasons = result.getFailureReasons();
            return null;
        }
        return result.getPlan();
    }

    // ==================== 出库编排 ====================

    /**
     * 构建出库任务计划
     *
     * 所有区域映射从 SceneConfig.taskFlowRules 读取。
     */
    public TaskPlan buildOutboundPlan(String taskNo, String storageCode, String targetBufferCode) {
        // 重置"目标无位置"标记（供调用方判断是否需要腾位兜底）
        lastOutboundTargetNoFree = false;
        // 场景权限校验
        if (sceneRouter != null) {
            sceneRouter.checkOutboundAllowed();
        }

        // 从配置获取流向规则
        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = getOutboundFlowRule(scene);

        String storageAisle = positionService.getAisleCode(storageCode);
        Position storagePos = positionService.getPosition(storageCode);
        Integer storageRowNo = storagePos != null ? storagePos.getRowNo() : null;

        boolean isDirect = sceneRouter != null
                ? sceneRouter.isDirectAisle(storageAisle, storageRowNo)
                : false;

        // 获取策略链（场景配置驱动，策略由用户上传的插件 jar 提供）
        List<OrchestrationStrategy> chain;
        if (sceneRouter != null && strategyChainFactory != null) {
            chain = strategyChainFactory.buildOutboundChain(scene);
        } else {
            // 独立测试模式下 strategyChainFactory 为 null，无策略可用
            chain = Collections.emptyList();
        }

        if (chain.isEmpty()) {
            log.error("[出库] 出库策略链为空，任务被拒绝");
            lastFailureReasons = Collections.singletonList("出库策略链为空，无可用策略");
            return null;
        }

        // 从规则获取目标区域
        String targetZoneCode = rule != null ? rule.getTargetZone() : "OUTBOUND_BUFFER";
        ZoneType targetZone = getZoneType(targetZoneCode, ZoneType.OUTBOUND_BUFFER);

        // 从规则获取源位期望状态
        PositionState sourceExpect = parseState(rule != null ? rule.getSourceExpect() : null, PositionState.HAS_RACK_GOODS);

        // 源位区域校验（与 buildInboundPlan 对称，从规则读取）
        ZoneType sourceZoneType = storagePos != null ? storagePos.getZoneType() : null;
        if (sourceZoneType != null && rule != null && rule.getSourceZones() != null
                && !rule.getSourceZones().isEmpty()
                && !rule.getSourceZones().contains(sourceZoneType.name())) {
            lastFailureReasons = Collections.singletonList(
                    "出库源位区域不允许: " + storageCode + " (实际=" + sourceZoneType.name()
                            + ", 允许=" + String.join(",", rule.getSourceZones()) + ")");
            return null;
        }

        // 判断是否为无空架直运场景（由场景配置的 noRackMode / NO_DOCK 决定）
        boolean isNoRackDirect = sceneRouter != null && sceneRouter.isNoRackMode();

        // 直运出库：目标位根据空架模式选择
        if (isDirect || isNoRackDirect) {
            PositionState targetState = isNoRackDirect ? PositionState.FREE : PositionState.HAS_RACK;
            boolean autoAllocated = false;
            if (targetBufferCode == null || targetBufferCode.isEmpty()) {
                // 直运出库优先用预留区 HAS_RACK，找不到则兜底普通出库区
                Position autoBuffer = null;
                if (!isNoRackDirect) {
                    autoBuffer = positionService.findAndLockByCodeAscending(
                            ZoneType.OUTBOUND_RACK_BUFFER, targetState, taskNo, null);
                    if (autoBuffer != null) {
                        targetZone = ZoneType.OUTBOUND_RACK_BUFFER;
                        log.info("[出库-直运] 优先使用预留区: {}", autoBuffer.getPositionCode());
                    }
                }
                if (autoBuffer == null) {
                    autoBuffer = positionService.findAndLockByCodeAscending(
                            targetZone, targetState, taskNo, null);
                }
                if (autoBuffer == null) {
                    log.error("[出库-直运] 自动分配{}失败：无 {} 位置可用", targetZoneCode, targetState.name());
                    lastOutboundTargetNoFree = true;
                    lastFailureReasons = Collections.singletonList("自动分配目标缓存区失败：无 " + targetState.name() + " 位置可用");
                    return null;
                }
                targetBufferCode = autoBuffer.getPositionCode();
                autoAllocated = true;
                log.info("[出库-直运] 自动分配缓存位: {} (区域={}, 状态={})", targetBufferCode, targetZone.getDesc(), targetState.name());
            }
            // 预分配场景：目标位区域必须符合流向规则（直运允许预留区或规则目标区，其余必须为规则目标区），
            // 校验通过后才按实际区域覆盖，避免指定任意区域绕过流向规则
            if (!autoAllocated && targetBufferCode != null) {
                Position actualTarget = positionService.getPosition(targetBufferCode);
                if (actualTarget != null) {
                    ZoneType actualZone = actualTarget.getZoneType();
                    // 允许目标区域列表：规则 targetZones，未配置时兜底默认出库区
                    List<String> allowedZones = (rule != null && rule.getTargetZones() != null
                            && !rule.getTargetZones().isEmpty())
                            ? rule.getTargetZones()
                            : Collections.singletonList("OUTBOUND_BUFFER");
                    boolean zoneOk = allowedZones.contains(actualZone.name())
                            || (!isNoRackDirect && actualZone == ZoneType.OUTBOUND_RACK_BUFFER);
                    if (!zoneOk) {
                        log.warn("[出库] 指定目标位区域不符流向规则: {} (实际={}, 允许={})",
                                targetBufferCode, actualZone.getDesc(), String.join(",", allowedZones));
                        lastFailureReasons = Collections.singletonList(String.format(
                                "出库任务指定目标位置区域不符: %s 期望区域=%s 实际区域=%s",
                                targetBufferCode, String.join(",", allowedZones), actualZone.getDesc()));
                        return null;
                    }
                    targetZone = actualZone;
                }
            }
            String label = isNoRackDirect ? "出库(直接搬运)" : "出库(直运)";
            log.info("[出库] {}巷道 {}，跳过接驳位，搬运AGV直达", isNoRackDirect ? "无空架" : "直运", storageAisle);
            OrchestrationResult result = buildWithStrategies(taskNo,
                    storageCode, sourceExpect, sourceZoneType,
                    targetBufferCode, targetState, targetZone,
                    label, storageAisle, storageRowNo,
                    "OUTBOUND",
                    chain.toArray(new OrchestrationStrategy[0]));
            if (!result.isSuccess() && autoAllocated) {
                positionService.unlockPosition(targetBufferCode, targetState, taskNo);
                log.warn("[出库-直运] 编排失败，已回滚自动分配的缓存位: {}", targetBufferCode);
            }
            if (!result.isSuccess()) {
                lastFailureReasons = result.getFailureReasons();
                return null;
            }
            return result.getPlan();
        }

        // 普通出库：目标位 FREE
        PositionState targetExpect = parseState(rule != null ? rule.getTargetExpect() : null, PositionState.FREE);
        boolean autoAllocated = false;
        if (targetBufferCode == null || targetBufferCode.isEmpty()) {
            Position autoBuffer = positionService.findAndLockByCodeAscending(
                    targetZone, targetExpect, taskNo, null);
            if (autoBuffer == null) {
                log.error("[出库] 自动分配{}失败：无 {} 位置可用", targetZoneCode, targetExpect.name());
                lastOutboundTargetNoFree = true;
                lastFailureReasons = Collections.singletonList("自动分配出库缓存区失败：无 " + targetExpect.name() + " 位置可用");
                return null;
            }
            targetBufferCode = autoBuffer.getPositionCode();
            autoAllocated = true;
            log.info("[出库] 自动分配缓存位: {} (编码排序第一个 {})", targetBufferCode, targetExpect.name());
        }

        OrchestrationResult result = buildWithStrategies(taskNo,
                storageCode, sourceExpect, sourceZoneType,
                targetBufferCode, targetExpect, targetZone,
                "出库", storageAisle, storageRowNo,
                "OUTBOUND",
                chain.toArray(new OrchestrationStrategy[0]));
        if (!result.isSuccess() && autoAllocated) {
            positionService.unlockPosition(targetBufferCode, targetExpect, taskNo);
            log.warn("[出库] 编排失败，已回滚自动分配的缓存位: {}", targetBufferCode);
        }
        if (!result.isSuccess()) {
            lastFailureReasons = result.getFailureReasons();
            return null;
        }
        return result.getPlan();
    }

    // ==================== 场景一：跨区补空架 ====================

    /**
     * 构建跨区补空架任务计划
     *
     * 源位区域校验改为从 SceneConfig.taskFlowRules 读取，不再硬编码 DOCK||OUTBOUND_BUFFER。
     */
    public TaskPlan buildReplenishPlan(String taskNo, String fromCode, String toInboundBuffer) {
        // 场景权限校验
        if (sceneRouter != null) {
            sceneRouter.checkReplenishAllowed();
        }

        // 从配置获取流向规则
        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = getReplenishFlowRule(scene);

        // 获取策略链（场景配置驱动，策略由用户上传的插件 jar 提供）
        List<OrchestrationStrategy> chain;
        if (sceneRouter != null && strategyChainFactory != null) {
            chain = strategyChainFactory.buildReplenishChain(scene);
        } else {
            // 独立测试模式下 strategyChainFactory 为 null，无策略可用
            chain = Collections.emptyList();
        }

        if (chain.isEmpty()) {
            log.error("[跨区补空架] 补空架策略链为空，任务被拒绝");
            lastFailureReasons = Collections.singletonList("补空架策略链为空，无可用策略");
            return null;
        }

        // 源位区域校验（配置驱动，不再硬编码）
        if (!validateReplenishSourceZone(fromCode, rule)) {
            lastFailureReasons = Collections.singletonList("补空架源位区域校验失败: " + fromCode);
            return null;
        }

        // 从规则获取目标区域和期望状态
        ZoneType targetZone = getZoneType(rule != null ? rule.getTargetZone() : null, ZoneType.INBOUND_BUFFER);
        PositionState sourceExpect = parseState(rule != null ? rule.getSourceExpect() : null, PositionState.HAS_RACK);
        PositionState targetExpect = parseState(rule != null ? rule.getTargetExpect() : null, PositionState.FREE);

        OrchestrationResult result = buildWithStrategies(taskNo,
                fromCode, sourceExpect, null,
                toInboundBuffer, targetExpect, targetZone,
                "跨区补空架", null, null,
                "REPLENISH",
                chain.toArray(new OrchestrationStrategy[0]));
        if (!result.isSuccess()) {
            lastFailureReasons = result.getFailureReasons();
            return null;
        }
        return result.getPlan();
    }

    /**
     * 补空架源位区域校验（配置驱动版本）
     *
     * 从 TaskFlowRules 读取允许的源位区域列表，替代硬编码的 DOCK||OUTBOUND_BUFFER。
     */
    private boolean validateReplenishSourceZone(String fromCode, TaskFlowRules.FlowRule rule) {
        Position pos = positionService.getPosition(fromCode);
        if (pos == null) {
            log.error("[跨区补空架] 源位不存在: {}", fromCode);
            return false;
        }
        ZoneType zone = pos.getZoneType();
        String zoneCode = zone.getCode();

        // 从配置获取允许的源位区域列表（空列表视为跳过校验，使用兜底默认值）
        List<String> allowedZones = (rule != null && rule.getSourceZones() != null && !rule.getSourceZones().isEmpty())
                ? rule.getSourceZones()
                : Arrays.asList("DOCK", "OUTBOUND_BUFFER"); // 兜底默认值

        if (!allowedZones.contains(zoneCode)) {
            log.error("[跨区补空架] 源位区域不合法! {} 期望={} 实际={}",
                    fromCode, allowedZones, zone.getDesc());
            return false;
        }
        log.info("[跨区补空架] 源位区域校验通过: {} (区域={})", fromCode, zone.getDesc());
        return true;
    }

    // ==================== 移库 ====================

    /**
     * 构建移库任务计划（存储区 A → 存储区 B）
     *
     * 区域映射从 SceneConfig.taskFlowRules 读取。
     */
    public TaskPlan buildMovePlan(String taskNo, String fromStorageCode, String toStorageCode) {
        // 场景权限校验
        if (sceneRouter != null) {
            sceneRouter.checkMoveAllowed();
        }

        // 从配置获取流向规则
        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = getMoveFlowRule(scene);

        // 获取策略链（场景配置驱动，策略由用户上传的插件 jar 提供）
        List<OrchestrationStrategy> chain;
        if (sceneRouter != null && strategyChainFactory != null) {
            chain = strategyChainFactory.buildMoveChain(scene);
        } else {
            // 独立测试模式下 strategyChainFactory 为 null，无策略可用
            chain = Collections.emptyList();
        }

        if (chain.isEmpty()) {
            log.error("[移库] 移库策略链为空，任务被拒绝");
            lastFailureReasons = Collections.singletonList("移库策略链为空，无可用策略");
            return null;
        }

        String storageAisle = positionService.getAisleCode(fromStorageCode);
        Position storagePos = positionService.getPosition(fromStorageCode);
        Integer storageRowNo = storagePos != null ? storagePos.getRowNo() : null;

        // 动态检测源位区域类型
        Position moveSrcPos = positionService.getPosition(fromStorageCode);
        ZoneType sourceZone = moveSrcPos != null ? moveSrcPos.getZoneType() : ZoneType.STORAGE;
        String sourceZoneCode = sourceZone.getCode();

        // 校验源位区域是否在允许列表中
        if (rule != null && rule.getSourceZones() != null && !rule.getSourceZones().isEmpty()) {
            if (!rule.getSourceZones().contains(sourceZoneCode)) {
                log.error("[移库] 源位区域 {} 不在允许列表 {} 中，任务被拒绝",
                        sourceZoneCode, rule.getSourceZones());
                lastFailureReasons = Collections.singletonList("源位区域 " + sourceZoneCode + " 不在允许列表 " + rule.getSourceZones() + " 中");
                return null;
            }
        }

        // 从规则获取目标区域与期望状态
        ZoneType targetZone = getZoneType(rule != null ? rule.getTargetZone() : null, ZoneType.STORAGE);
        PositionState sourceExpect = parseState(rule != null ? rule.getSourceExpect() : null, PositionState.HAS_RACK_GOODS);
        PositionState targetExpect = parseState(rule != null ? rule.getTargetExpect() : null, PositionState.FREE);

        OrchestrationResult result = buildWithStrategies(taskNo,
                fromStorageCode, sourceExpect, sourceZone,
                toStorageCode, targetExpect, targetZone,
                "移库", storageAisle, storageRowNo,
                "MOVE",
                chain.toArray(new OrchestrationStrategy[0]));
        if (!result.isSuccess()) {
            lastFailureReasons = result.getFailureReasons();
            return null;
        }
        return result.getPlan();
    }

    // ==================== 点对点指定车编排 ====================

    /**
     * 构建点对点指定车任务计划（任意区域 A → B，单步直达，指定车辆）。
     *
     * <p>用途：客户通过 WCS 指定某一台 AGV，将位置 A 的货架/货物搬到位置 B，
     * A/B 可为任意区域（STORAGE / 缓存区 / 接驳位 / ...），不受业务区间校验限制。</p>
     *
     * <p>与业务任务的区别：</p>
     * <ul>
     *   <li>不做区间校验：任意区域组合</li>
     *   <li>单步直达：不经过策略链、不选位、不换车接力</li>
     *   <li>指定车辆：由 robotId 决定执行车辆与步骤类型（LATENT/CARRY）</li>
     *   <li>状态推导：按源位当前状态自适应 —— 有货(HAS_RACK_GOODS)按带货搬运，
     *       空架(HAS_RACK)按空架搬运，其余状态拒绝</li>
     *   <li>requestData 直接携带 robotId（指定车优先于 RCS 自主分配开关）</li>
     * </ul>
     *
     * @param taskNo   任务号
     * @param fromCode 起点 A
     * @param toCode   终点 B
     * @param robotId  指定执行车辆 ID（必须存在于车队配置）
     * @return 任务计划；失败返回 null（通过 getLastFailureReasons 查询原因）
     */
    public TaskPlan buildP2PPlan(String taskNo, String fromCode, String toCode, String robotId) {
        // 0. 基础校验
        if (fromCode == null || fromCode.isEmpty() || toCode == null || toCode.isEmpty()) {
            lastFailureReasons = Collections.singletonList("起止位置不能为空");
            return null;
        }
        if (fromCode.equals(toCode)) {
            lastFailureReasons = Collections.singletonList("起点和终点不能相同: " + fromCode);
            return null;
        }
        if (robotId == null || robotId.isEmpty()) {
            lastFailureReasons = Collections.singletonList("未指定执行车辆 robotId");
            return null;
        }

        // 1. 指定车辆存在性 + 车辆品类推导（S1 品类配置化：支持任意品类，不再限定潜伏/搬运）
        String vehicleClass = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
        if (vehicleClass == null) {
            lastFailureReasons = Collections.singletonList("指定车辆不存在于车队配置: " + robotId);
            return null;
        }

        // 2. 位置存在性
        Position fromPos = positionService.getPosition(fromCode);
        Position toPos = positionService.getPosition(toCode);
        if (fromPos == null || toPos == null) {
            lastFailureReasons = Collections.singletonList("位置不存在: from=" + fromCode + ", to=" + toCode);
            return null;
        }

        // 3. 锁定竞争校验（防两任务同时预锁同一位置）
        if (fromPos.getLockedByTask() != null && !fromPos.getLockedByTask().equals(taskNo)) {
            lastFailureReasons = Collections.singletonList("源位已被其他任务锁定: " + fromCode);
            return null;
        }
        if (toPos.getLockedByTask() != null && !toPos.getLockedByTask().equals(taskNo)) {
            lastFailureReasons = Collections.singletonList("目标位已被其他任务锁定: " + toCode);
            return null;
        }

        // 4. 状态推导（按源位当前状态自适应）
        PositionState srcState = fromPos.getState();
        PositionState expectFrom, afterFrom, afterTo;
        String label;
        if (srcState == PositionState.HAS_RACK_GOODS) {
            // 带货搬运：货架+货物整体搬走，源位变 FREE，目标位放货
            expectFrom = PositionState.HAS_RACK_GOODS;
            afterFrom = PositionState.FREE;
            afterTo = PositionState.HAS_RACK_GOODS;
            label = "点对点搬运(带货)";
        } else if (srcState == PositionState.HAS_RACK) {
            // 空架搬运：空架搬走，源位变 FREE，目标位放空架
            expectFrom = PositionState.HAS_RACK;
            afterFrom = PositionState.FREE;
            afterTo = PositionState.HAS_RACK;
            label = "点对点搬运(空架)";
        } else {
            lastFailureReasons = Collections.singletonList(
                    "源位状态不可搬运: " + fromCode + " 当前=" + (srcState != null ? srcState.getDesc() : "未知"));
            return null;
        }

        // 目标位期望：接收方须为空（FREE）
        PositionState expectTo = PositionState.FREE;
        if (toPos.getState() != expectTo) {
            lastFailureReasons = Collections.singletonList(String.format(
                    "目标位状态不满足: %s 期望=%s 实际=%s",
                    toCode, expectTo.getDesc(), toPos.getState().getDesc()));
            return null;
        }

        // 5. zone-aware 状态合法性校验（如 STORAGE 区禁止 HAS_RACK）
        if (!PositionState.isValidForZone(afterFrom, fromPos.getZoneType())) {
            lastFailureReasons = Collections.singletonList(String.format(
                    "源位区域校验失败: %s(%s) 不允许 after=%s",
                    fromCode, fromPos.getZoneCode(), afterFrom.getDesc()));
            return null;
        }
        if (!PositionState.isValidForZone(afterTo, toPos.getZoneType())) {
            lastFailureReasons = Collections.singletonList(String.format(
                    "目标位区域校验失败: %s(%s) 不允许 after=%s",
                    toCode, toPos.getZoneCode(), afterTo.getDesc()));
            return null;
        }

        // 6. CAS 预锁源/目标位
        if (!positionService.lockPosition(fromCode, expectFrom, taskNo)) {
            lastFailureReasons = Collections.singletonList("源位预锁失败: " + fromCode + " 期望=" + expectFrom.getDesc());
            return null;
        }
        if (!positionService.lockPosition(toCode, expectTo, taskNo)) {
            positionService.unlockPosition(fromCode, expectFrom, taskNo);
            lastFailureReasons = Collections.singletonList("目标位预锁失败: " + toCode + " 期望=" + expectTo.getDesc());
            return null;
        }

        // 7. 构建单步计划（构建异常时回滚预锁）
        try {
            String stepId = StepBuilder.generateStepId();
            // 指定车：requestData 写入 robotId、不填 robotTags（指定车优先于 rcs-assign 开关，RCS 按 robotId 精确派发）
            // 注意：stepId 必须与 requestData.batchNumber 一致 —— RCS 回调按 batchNumber 匹配，
            //       pendingSteps 按 step.getStepId() 索引，两者不一致将导致回调无法匹配（任务卡 EXECUTING、取消被拒）
            String requestData = StepBuilder.buildRequestData(stepId, vehicleClass, fromCode, toCode, null, robotId);

            TaskStep step = new TaskStep(stepId, taskNo, 1, StepKind.VEHICLE_MOVE, vehicleClass, null,
                    fromCode, toCode,
                    expectFrom, expectTo, afterFrom, afterTo,
                    requestData, null, null, null);
            step.setAssignedAgvId(robotId);

            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType(label);
            plan.setFromCode(fromCode);
            plan.setToCode(toCode);
            plan.addStep(step);

            log.info("[P2P] 点对点指定车任务编排成功: taskNo={}, {} → {}, agv={}, {} → {}",
                    taskNo, fromCode, toCode, robotId, afterFrom.getDesc(), afterTo.getDesc());
            return plan;
        } catch (Exception e) {
            positionService.unlockPosition(fromCode, expectFrom, taskNo);
            positionService.unlockPosition(toCode, expectTo, taskNo);
            log.error("[P2P] 点对点任务构建异常，已回滚预锁: taskNo={}", taskNo, e);
            lastFailureReasons = Collections.singletonList("点对点任务构建异常: " + e.getMessage());
            return null;
        }
    }

    // ==================== 多点任务（S4 路线B：WCS 侧拆分下发） ====================

    /**
     * 构建多点任务计划（S4 路线B）：
     * 点位序列 P0→P1→…→Pn 拆分为 n 段连续 VEHICLE_MOVE 步骤（每段一次真实搬运，
     * 中间点段间落地再取起），同属一个 TaskPlan，前段完成由现有 advance 链自动投递下段。
     *
     * <p>设计要点：</p>
     * <ul>
     *   <li>段=标准 VEHICLE_MOVE 步骤：重试/强制完成/取消/断点恢复/历史展示全部复用
     *       现有机制，零新增运行时语义</li>
     *   <li>编排时预锁全部点位（起点=携带态、其余=FREE）：段间中间点保持被本任务锁定，
     *       其他任务无法抢占（Position.casLock 可重入，lockToken 均为 taskNo）</li>
     *   <li>携带态自适应起点状态：HAS_RACK_GOODS=带货 / HAS_RACK=空架，整条链同一语义</li>
     *   <li>robotId 可选：指定车时每段 requestData 携带 robotId，RCS 段间派同一台车；
     *       不指定则每段由 RCS 按品类自主选车（B 路线固有限制：段间可能换车）</li>
     * </ul>
     *
     * @param vehicleClass 车辆品类（大小写不敏感）；robotId 非空时以车队配置推导为准，
     *                     两者均空时默认 CARRY
     * @return 任务计划；失败返回 null（通过 getLastFailureReasons 查询原因）
     */
    public TaskPlan buildMultiPointPlan(String taskNo, List<String> waypoints,
                                        String vehicleClass, String robotId) {
        // 1. 入参校验
        if (waypoints == null || waypoints.size() < 2) {
            lastFailureReasons = Collections.singletonList("多点任务至少需要 2 个位置点");
            return null;
        }
        List<String> points = new ArrayList<>();
        for (String p : waypoints) {
            if (p == null || p.trim().isEmpty()) {
                lastFailureReasons = Collections.singletonList("多点任务存在空位置点");
                return null;
            }
            String code = p.trim();
            if (points.contains(code)) {
                lastFailureReasons = Collections.singletonList(
                        "多点任务位置点重复: " + code + "（同一点位只允许出现一次）");
                return null;
            }
            points.add(code);
        }

        // 2. 车辆品类推导：指定车 > 显式品类 > 默认 CARRY
        String vc;
        if (robotId != null && !robotId.isEmpty()) {
            vc = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
            if (vc == null) {
                lastFailureReasons = Collections.singletonList("指定车辆不存在于车队配置: " + robotId);
                return null;
            }
        } else {
            vc = (vehicleClass != null && !vehicleClass.trim().isEmpty())
                    ? vehicleClass.trim().toUpperCase() : "CARRY";
        }

        // 3. 位置存在性 + 携带态推导（自适应起点状态，整条链同一语义）
        List<Position> posList = new ArrayList<>(points.size());
        for (String code : points) {
            Position pos = positionService.getPosition(code);
            if (pos == null) {
                lastFailureReasons = Collections.singletonList("位置不存在: " + code);
                return null;
            }
            posList.add(pos);
        }

        PositionState srcState = posList.get(0).getState();
        final PositionState carry;
        if (srcState == PositionState.HAS_RACK_GOODS) {
            carry = PositionState.HAS_RACK_GOODS;   // 带货搬运
        } else if (srcState == PositionState.HAS_RACK) {
            carry = PositionState.HAS_RACK;         // 空架搬运
        } else {
            lastFailureReasons = Collections.singletonList(
                    "起点状态不可搬运: " + points.get(0) + " 当前="
                            + (srcState != null ? srcState.getDesc() : "未知"));
            return null;
        }

        // 4. zone 合法性校验（after 状态 × 点位区域）：起点变 FREE，其余点段间承载携带态
        for (int i = 0; i < points.size(); i++) {
            PositionState after = (i == 0) ? PositionState.FREE : carry;
            if (!PositionState.isValidForZone(after, posList.get(i).getZoneType())) {
                lastFailureReasons = Collections.singletonList(String.format(
                        "点位区域校验失败: %s(%s) 不允许 after=%s（多点链该点段间需承载 %s）",
                        points.get(i), posList.get(i).getZoneCode(), after.getDesc(), carry.getDesc()));
                return null;
            }
        }

        // 5. 预锁全部点位：起点=srcState，其余=FREE（CAS 失败即整体失败，按 taskNo 回滚）
        for (int i = 0; i < points.size(); i++) {
            PositionState expect = (i == 0) ? srcState : PositionState.FREE;
            if (!positionService.lockPosition(points.get(i), expect, taskNo)) {
                positionService.rollbackPositionsByTaskNo(taskNo);
                lastFailureReasons = Collections.singletonList(String.format(
                        "点位预锁失败: %s 期望=%s 实际=%s lockedBy=%s",
                        points.get(i), expect.getDesc(),
                        posList.get(i).getState().getDesc(), posList.get(i).getLockedByTask()));
                return null;
            }
        }

        // 6. 拆分构建 n-1 段 VEHICLE_MOVE（构建异常回滚全部预锁）
        try {
            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType("多点搬运");
            plan.setFromCode(points.get(0));
            plan.setToCode(points.get(points.size() - 1));

            int segments = points.size() - 1;
            for (int j = 1; j <= segments; j++) {
                String from = points.get(j - 1);
                String to = points.get(j);
                // 段语义：起点段取走（expect=srcState→after FREE），中间段接力
                // （from 段间已承载 carry），末段落定 carry
                PositionState expectFrom = (j == 1) ? srcState : carry;
                PositionState expectTo = PositionState.FREE;
                PositionState afterFrom = PositionState.FREE;
                PositionState afterTo = carry;

                String stepId = StepBuilder.generateStepId();
                // 指定车：每段 requestData 携带 robotId（RCS 段间派同一台车）；
                // stepId 与 requestData.batchNumber 一致（RCS 回调按 batchNumber 匹配，同 P2P 约束）
                String requestData = StepBuilder.buildRequestData(stepId, vc, from, to, null, robotId);

                TaskStep step = new TaskStep(stepId, taskNo, j, StepKind.VEHICLE_MOVE, vc, null,
                        from, to,
                        expectFrom, expectTo, afterFrom, afterTo,
                        requestData, null, null, null);
                if (robotId != null && !robotId.isEmpty()) {
                    step.setAssignedAgvId(robotId);
                }
                plan.addStep(step);
            }

            log.info("[多点] 任务编排成功: taskNo={}, 点位={}, 拆分 {} 段, 品类={}, robotId={}, 语义={}",
                    taskNo, String.join("→", points), segments, vc,
                    robotId != null ? robotId : "(RCS 自主)", carry == PositionState.HAS_RACK_GOODS ? "带货" : "空架");
            return plan;
        } catch (Exception e) {
            positionService.rollbackPositionsByTaskNo(taskNo);
            log.error("[多点] 任务构建异常，已回滚全部预锁: taskNo={}", taskNo, e);
            lastFailureReasons = Collections.singletonList("多点任务构建异常: " + e.getMessage());
            return null;
        }
    }

    /**
     * 根据车辆 ID 解析其车辆品类（S1 品类配置化：支持任意品类）。
     *
     * @return 匹配的品类编码（大写）；车辆不存在或车队配置缺失返回 null
     * @deprecated 由 {@code agvFleetConfig.classOfAgv(robotId)} 取代，保留兼容
     */
    @Deprecated
    private StepType resolveRobotType(String robotId) {
        String vc = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
        if (vc == null) {
            return null;
        }
        try {
            return StepType.valueOf(vc);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ==================== 通用编排模板 ====================

    /**
     * 通用编排模板：获取许可 → 区间校验 → 预锁 → 策略尝试 → 回滚
     *
     * @param sourceCode      源位编码
     * @param sourceExpect    源位期望状态
     * @param sourceZone      源位期望区域（null 表示不校验）
     * @param targetCode      目标位编码
     * @param targetExpect    目标位期望状态
     * @param targetZone      目标位期望区域（null 表示不校验）
     * @param taskTypeLabel   任务类型标签（日志用，同时传递给策略）
     * @param storageAisleCode 仓储位所在巷道（入库=目标存储位巷道，出库=源存储位巷道，补空架=null）
     * @param taskDirection   任务方向：INBOUND/OUTBOUND/REPLENISH/MOVE
     * @param strategies      策略列表，按优先级从高到低依次尝试
     */
    private OrchestrationResult buildWithStrategies(String taskNo,
                                                    String sourceCode, PositionState sourceExpect, ZoneType sourceZone,
                                                    String targetCode, PositionState targetExpect, ZoneType targetZone,
                                                    String taskTypeLabel, String storageAisleCode, Integer storageRowNo,
                                                    String taskDirection,
                                                    OrchestrationStrategy... strategies) {

        // ====== 创建追踪记录 ======
        OrchestrationTraceRecord trace = new OrchestrationTraceRecord(taskNo, taskTypeLabel, taskDirection);
        trace.setSourceCode(sourceCode);
        trace.setSourceExpect(sourceExpect);
        trace.setSourceZone(sourceZone);
        trace.setTargetCode(targetCode);
        trace.setTargetExpect(targetExpect);
        trace.setTargetZone(targetZone);
        trace.setStorageAisleCode(storageAisleCode);
        trace.setStorageRowNo(storageRowNo);

        PhaseTiming timing = new PhaseTiming();
        long totalStart = System.nanoTime();

        try {
            // ====== Phase 1: 区间校验 ======
            long phase1Start = System.nanoTime();
            if (!validateTaskZone(taskNo, sourceCode, sourceZone, targetCode, targetZone, taskTypeLabel)) {
                timing.setValidationNanos(System.nanoTime() - phase1Start);
                timing.setTotalNanos(System.nanoTime() - totalStart);
                trace.setPhaseTiming(timing);
                trace.setSuccess(false);
                trace.addFailureReason("区间校验失败: " + sourceCode + "→" + targetCode + " 与任务类型 " + taskTypeLabel + " 不匹配");
                trace.convertTimingToMs();
                traceStore.store(trace);
                List<String> reasons = Collections.singletonList(
                        "区间校验失败: " + sourceCode + "→" + targetCode + " 与任务类型 " + taskTypeLabel + " 不匹配");
                return OrchestrationResult.failure(reasons);
            }
            timing.setValidationNanos(System.nanoTime() - phase1Start);

            // 1.5 记录目标位是否已被本任务预锁（蓄单池预分配场景，避免编排失败时误释放）
            boolean targetWasPreLocked = targetCode != null && isPreLockedByThisTask(targetCode, taskNo);

            // ====== Phase 2: CAS预锁 ======
            long phase2Start = System.nanoTime();
            if (!tryLockSourceTarget(taskNo, sourceCode, sourceExpect, targetCode, targetExpect)) {
                timing.setPreLockNanos(System.nanoTime() - phase2Start);
                timing.setTotalNanos(System.nanoTime() - totalStart);
                trace.setPhaseTiming(timing);
                trace.setSuccess(false);
                trace.addFailureReason("源位/目标位预锁失败: 源=" + sourceCode + "(期望" + sourceExpect + "), 目标=" + targetCode + "(期望" + targetExpect + ")");
                trace.convertTimingToMs();
                traceStore.store(trace);
                List<String> reasons = Collections.singletonList(
                        "源位/目标位预锁失败: 源=" + sourceCode + "(期望" + sourceExpect + "), 目标=" + targetCode + "(期望" + targetExpect + ")");
                return OrchestrationResult.failure(reasons);
            }
            timing.setPreLockNanos(System.nanoTime() - phase2Start);

            // ====== Phase 3: 构建上下文 ======
            long phase3Start = System.nanoTime();
            String sourceZoneCode = sourceZone != null ? sourceZone.getCode() : null;
            OrchestrationContext ctx = new OrchestrationContext(
                    positionService, taskNo,
                    sourceCode, sourceExpect,
                    targetCode, targetExpect,
                    sourceZone,
                    sourceZoneCode,
                    taskDirection,
                    taskTypeLabel,
                    storageAisleCode,
                    storageRowNo);
            timing.setContextBuildNanos(System.nanoTime() - phase3Start);

            // ====== Phase 4: 依次尝试策略 ======
            for (int i = 0; i < strategies.length; i++) {
                OrchestrationStrategy strategy = strategies[i];
                String strategyName = strategy.getClass().getSimpleName();

                // 初始化策略追踪
                ctx.initStrategyTrace(i, strategyName);
                long strategyStart = System.nanoTime();

                TaskPlan plan = strategy.build(ctx);

                long strategyTime = System.nanoTime() - strategyStart;
                timing.addStrategyBuildNanos(strategyTime);

                // 将策略追踪加入记录
                StrategyDecisionTrace st = ctx.getCurrentStrategyTrace();
                if (st != null) {
                    st.setBuildTimeNanos(strategyTime);
                    // 安全兜底：策略未自报 trace 时自动填充，避免追踪链出现"空记录"
                    autoFillStrategyTrace(st, strategyName, plan);
                    trace.addStrategyTrace(st);
                }

                if (plan != null) {
                    // 策略成功
                    timing.setTotalNanos(System.nanoTime() - totalStart);
                    trace.setPhaseTiming(timing);
                    trace.setSuccess(true);
                    trace.setFinalStrategy(strategyName);
                    trace.convertTimingToMs();
                    traceStore.store(trace);
                    return OrchestrationResult.success(plan);
                }

                // 策略返回 null，记录失败原因（由策略自身写入 ctx）
                if (!ctx.hasFailureReasons()) {
                    ctx.addFailureReason(strategyName, "资源不满足（无可用的接驳位/缓存区位置）");
                }
            }

            // ====== Phase 5: 所有策略均失败 ======
            timing.setTotalNanos(System.nanoTime() - totalStart);
            log.error("{} 编排失败: 所有策略均无法执行", taskTypeLabel);
            List<String> reasons = new ArrayList<>(ctx.getFailureReasons());
            if (ctx.hasFailureReasons()) {
                for (String reason : ctx.getFailureReasons()) {
                    log.warn("  └─ 失败原因: {}", reason);
                }
            }

            // 目标位若是蓄单池预分配的（已由本任务预锁），不释放，保留给下一轮重试。
            // 注意：不能以 sourceExpect != null 作为前置条件——出库规则未配置源位期望状态时
            // parseState 返回 null，若因此走全量回滚会把预分配目标位锁释放，
            // 导致其他订单抢占同一 toCode（现场事故：TSK261014000201/219 同抢 B04-02-24-01）。
            if (targetWasPreLocked && targetCode != null) {
                // 源位若已被本任务锁定则一并回滚（sourceExpect 为 null 表示源位无需校验、未锁定）
                if (sourceExpect != null && sourceCode != null) {
                    positionService.unlockPosition(sourceCode, sourceExpect, taskNo);
                }
                log.info("[{}] 编排失败，仅回滚源位预锁 {}，保留预分配目标位锁: {}",
                        taskTypeLabel, sourceCode, targetCode);
            } else {
                rollbackSourceTargetLock(taskNo, sourceCode, sourceExpect, targetCode, targetExpect);
            }

            // 完成追踪记录
            trace.setPhaseTiming(timing);
            trace.setSuccess(false);
            trace.setFailureReasons(reasons);
            trace.convertTimingToMs();
            traceStore.store(trace);

            return OrchestrationResult.failure(reasons);

        } catch (Exception e) {
            timing.setTotalNanos(System.nanoTime() - totalStart);
            trace.setPhaseTiming(timing);
            trace.setSuccess(false);
            trace.addFailureReason("异常: " + e.getMessage());
            trace.convertTimingToMs();
            traceStore.store(trace);
            rollbackSourceTargetLock(taskNo, sourceCode, sourceExpect, targetCode, targetExpect);
            throw e;
        }
    }

    // ==================== 追踪安全兜底 ====================

    /**
     * 策略追踪自动补齐。
     *
     * 当某个策略实现未调用 ctx.currentStrategyTrace 的自报方法时，
     * 依然能保留一条有意义的基本追踪记录，防止"空记录"出现在前端。
     * 如果策略已完成自报（success=true 或 failureReason 非空），本方法不覆盖。
     */
    private void autoFillStrategyTrace(StrategyDecisionTrace st, String strategyName, TaskPlan plan) {
        // 策略已自报，跳过
        if (st.isSuccess() || st.getFailureReason() != null) {
            return;
        }
        if (plan != null) {
            // 返回了 plan 但未调 traceSuccess → 自动标记成功
            st.setSuccess(true);
            if (st.getSearchScope() == null || st.getSearchScope().isEmpty()) {
                st.setSearchScope(strategyName + " (未自报追踪)");
            }
        } else {
            // 返回 null 但未调 traceFailure → 自动标记失败
            st.setSuccess(false);
            st.setFailureReason("未命中");
            st.setFailureDetail("策略 " + strategyName + " 未实现深度追踪。"
                    + "若需详细信息，请在策略 build() 中调用 ctx.getCurrentStrategyTrace() 并执行 traceSuccess/traceFailure。");
        }
    }

    // ==================== 失败原因查询 ===================="

    /**
     * 获取最近一次编排的失败原因列表（供 WMS 接口查询）。
     * 每次调用编排方法后会更新此值。
     */
    public List<String> getLastFailureReasons() {
        return lastFailureReasons;
    }

    /**
     * 获取最近一次编排的失败原因摘要文本（适合直接展示）
     */
    public String getLastFailureSummary() {
        if (lastFailureReasons.isEmpty()) return "未知原因";
        if (lastFailureReasons.size() == 1) return lastFailureReasons.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lastFailureReasons.size(); i++) {
            if (i > 0) sb.append("\n");
            sb.append(i + 1).append(". ").append(lastFailureReasons.get(i));
        }
        return sb.toString();
    }

    /**
     * 最近一次出库编排是否因"自动分配出库缓存区/目标缓存区无位置可用"而失败。
     * <p>用于调用方判断是否需要触发腾位（VACATE）兜底，避免依赖失败文案字符串匹配。</p>
     */
    public boolean isLastOutboundTargetNoFree() {
        return lastOutboundTargetNoFree;
    }

    // ==================== 工具方法 ====================

    /**
     * 判断目标位是否已被本任务预锁定（蓄单池预分配场景）。
     * 编排失败时若目标位是预锁的，不应回滚——订单回池重试时仍需保留该锁。
     */
    private boolean isPreLockedByThisTask(String positionCode, String taskNo) {
        Position pos = positionService.getPosition(positionCode);
        return pos != null
                && pos.getState() == PositionState.LOCKED
                && taskNo.equals(pos.getLockedByTask());
    }

    /**
     * 回滚源/目标位预锁
     */
    private void rollbackSourceTargetLock(String taskNo,
                                          String fromCode, PositionState expectedFrom,
                                          String toCode, PositionState expectedTo) {
        if (expectedFrom != null && fromCode != null) {
            positionService.unlockPosition(fromCode, expectedFrom, taskNo);
        }
        if (expectedTo != null && toCode != null) {
            positionService.unlockPosition(toCode, expectedTo, taskNo);
        }
    }

    /**
     * 前置校验 + CAS 预锁
     */
    private boolean tryLockSourceTarget(String taskNo,
                                        String fromCode, PositionState expectedFrom,
                                        String toCode, PositionState expectedTo) {
        Position fromPos = positionService.getPosition(fromCode);
        Position toPos = positionService.getPosition(toCode);

        if (fromPos == null) {
            log.error("校验失败: 源位不存在 {}", fromCode);
            return false;
        }
        if (toPos == null) {
            log.error("校验失败: 目标位不存在 {}", toCode);
            return false;
        }

        if (expectedFrom != null) {
            if (!positionService.lockPosition(fromCode, expectedFrom, taskNo)) {
                log.error("源位预锁失败: {} 期望={} 实际={} lockedBy={}",
                        fromCode, expectedFrom.getDesc(), fromPos.getState().getDesc(),
                        fromPos.getLockedByTask());
                return false;
            }
            log.info("源位预锁成功: {} (→LOCKED, token={})", fromCode, taskNo);
        }

        if (expectedTo != null) {
            if (!positionService.lockPosition(toCode, expectedTo, taskNo)) {
                if (expectedFrom != null) {
                    positionService.unlockPosition(fromCode, expectedFrom, taskNo);
                    log.warn("已回滚源位预锁: {}", fromCode);
                }
                log.error("目标位预锁失败: {} 期望={} 实际={} lockedBy={}",
                        toCode, expectedTo.getDesc(), toPos.getState().getDesc(),
                        toPos.getLockedByTask());
                return false;
            }
            log.info("目标位预锁成功: {} (→LOCKED, token={})", toCode, taskNo);
        }

        return true;
    }

    /**
     * 校验源位/目标位所属区域是否与任务类型匹配，防止越界操作。
     *
     * 各区语义：
     *   入库：INBOUND_BUFFER → STORAGE
     *   出库：STORAGE → OUTBOUND_BUFFER
     *   跨区补空架：DOCK/OUTBOUND_BUFFER → INBOUND_BUFFER
     *
     * @return true=校验通过, false=区域不匹配
     */
    private boolean validateTaskZone(String taskNo,
                                     String sourceCode, ZoneType expectedSourceZone,
                                     String targetCode, ZoneType expectedTargetZone,
                                     String taskTypeLabel) {
        // 源位区域校验
        if (expectedSourceZone != null && sourceCode != null) {
            Position sourcePos = positionService.getPosition(sourceCode);
            if (sourcePos == null) {
                log.error("[{}] 区间校验失败: 源位不存在 {}", taskTypeLabel, sourceCode);
                return false;
            }
            if (sourcePos.getZoneType() != expectedSourceZone) {
                log.error("[{}] 源位区间越界! {} 期望区域={} 实际区域={}",
                        taskTypeLabel, sourceCode,
                        expectedSourceZone.getDesc(),
                        sourcePos.getZoneCode());
                return false;
            }
        }

        // 目标位区域校验
        if (expectedTargetZone != null && targetCode != null) {
            Position targetPos = positionService.getPosition(targetCode);
            if (targetPos == null) {
                log.error("[{}] 区间校验失败: 目标位不存在 {}", taskTypeLabel, targetCode);
                return false;
            }
            if (targetPos.getZoneType() != expectedTargetZone) {
                log.error("[{}] 目标位区间越界! {} 期望区域={} 实际区域={}",
                        taskTypeLabel, targetCode,
                        expectedTargetZone.getDesc(),
                        targetPos.getZoneCode());
                return false;
            }
        }

        log.info("[{}] 区间校验通过: {}→{}", taskTypeLabel, sourceCode, targetCode);
        return true;
    }

    // ==================== 预分配 ====================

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
        TaskFlowRules.FlowRule rule = getOutboundFlowRule(scene);
        String targetZoneCode = rule != null ? rule.getTargetZone() : "OUTBOUND_BUFFER";
        ZoneType targetZone = getZoneType(targetZoneCode, ZoneType.OUTBOUND_BUFFER);

        boolean isDirect = sceneRouter != null
                ? sceneRouter.isDirectAisle(storageAisle, storageRowNo)
                : false;

        // 无空架直运：由场景配置的 noRackMode / NO_DOCK 决定
        boolean isNoRack = isDirect && sceneRouter != null && sceneRouter.isNoRackMode();

        PositionState targetState = isNoRack ? PositionState.FREE
                : isDirect ? PositionState.HAS_RACK
                  : PositionState.FREE;

        // 直运出库优先用预留区 HAS_RACK，找不到则兜底普通出库区
        Position pos = null;
        if (isDirect && !isNoRack) {
            pos = positionService.findAndLockByCodeAscending(
                    ZoneType.OUTBOUND_RACK_BUFFER, targetState, taskNo, null);
            if (pos != null) {
                targetZone = ZoneType.OUTBOUND_RACK_BUFFER;
                log.info("[出库预分配] 直运优先使用预留区: {}", pos.getPositionCode());
            }
        }
        if (pos == null) {
            pos = positionService.findAndLockByCodeAscending(
                    targetZone, targetState, taskNo, null);
        }
        if (pos == null) {
            log.warn("[出库预分配] {} 无可用位置: zone={}, state={}, taskNo={}",
                    isDirect ? "直运" : "普通", targetZoneCode, targetState.name(), taskNo);
            return null;
        }

        log.info("[出库预分配] {} 已锁定 {}: {}, taskNo={}, aisle={}, state={}",
                isDirect ? "直运" : "普通",
                targetState == PositionState.HAS_RACK ? "HAS_RACK" : "FREE",
                pos.getPositionCode(), taskNo, storageAisle, targetState.name());
        return pos.getPositionCode();
    }

    /**
     * 校验并锁定 WMS 指定的出库目标位置（蓄单池入池时调用）。
     * <p>
     * 校验口径与 {@link #preAllocateOutboundBuffer} / {@link #buildOutboundPlan} 保持一致：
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
            lastFailureReasons = Collections.singletonList("WMS 指定目标位置不存在: " + targetCode);
            return null;
        }

        SceneConfig scene = sceneRouter != null ? sceneRouter.getActiveScene() : null;
        TaskFlowRules.FlowRule rule = getOutboundFlowRule(scene);
        String targetZoneCode = rule != null ? rule.getTargetZone() : "OUTBOUND_BUFFER";
        ZoneType targetZone = getZoneType(targetZoneCode, ZoneType.OUTBOUND_BUFFER);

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
        // 允许目标区域列表：规则 targetZones，未配置时兜底默认出库区
        List<String> allowedZones = (rule != null && rule.getTargetZones() != null
                && !rule.getTargetZones().isEmpty())
                ? rule.getTargetZones()
                : Collections.singletonList(targetZone.name());
        String actualZoneName = targetPos.getZoneType().name();
        boolean zoneOk;
        if (isDirect && !isNoRack) {
            zoneOk = targetPos.getZoneType() == ZoneType.OUTBOUND_RACK_BUFFER
                    || allowedZones.contains(actualZoneName);
        } else {
            zoneOk = targetPos.getZoneType() == targetZone;
        }
        if (!zoneOk) {
            lastFailureReasons = Collections.singletonList(String.format(
                    "WMS 指定目标位置区域不符: %s 期望区域=%s 实际区域=%s",
                    targetCode, String.join(",", allowedZones), targetPos.getZoneCode()));
            return null;
        }

        // 状态 CAS 锁定（可重入：触发编排时 tryLockSourceTarget 再锁幂等）
        if (!positionService.lockPosition(targetCode, targetState, taskNo)) {
            lastFailureReasons = Collections.singletonList(String.format(
                    "WMS 指定目标位置状态不符合: %s 期望=%s 实际=%s lockedBy=%s",
                    targetCode, targetState.name(), targetPos.getState().name(),
                    targetPos.getLockedByTask()));
            return null;
        }
        log.info("[出库目标位] WMS 指定目标位已校验并锁定: {} (区域={}, 期望状态={}), taskNo={}",
                targetCode, targetPos.getZoneCode(), targetState.name(), taskNo);
        return targetCode;
    }

    // ==================== 出库缓存区腾位 ====================

    /**
     * 当出库缓存区无 FREE 时，生成腾位任务：
     * 选 OUTBOUND_BUFFER 的 HAS_RACK，搬去目标位置。
     * <p>
     * 目标位置优先级：
     * 1. INBOUND_BUFFER FREE（入库缓存区空闲位置）
     * 2. DOCK FREE（接驳位空闲位置，按距离出库缓存区巷道由近到远排序）
     * <p>
     * 此方法不直接编排出库任务，而是生成一个独立的 MOVE 腾位任务；
     * WMS 下次重试出库时，OUTBOUND_BUFFER 已有 FREE 可使用。
     *
     * @param taskNo 腾位任务号（调用方生成，如 VACATE-yyMMdd-xxxxxx）
     * @return MOVE 类型的 TaskPlan，失败返回 null
     */
    public TaskPlan tryVacateOutboundBuffer(String taskNo) {
        // 1. 找出库缓存区的 HAS_RACK（任意一个，编码升序）
        Position source = positionService.findAndLockByCodeAscending(
                ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, taskNo, null);
        if (source == null) {
            log.warn("[腾位] 出库缓存区无 HAS_RACK 空架可搬，腾位失败");
            return null;
        }

        String sourceAisle = source.getAisleCode();

        // 2. 找目标位置：优先 INBOUND_BUFFER FREE，然后 DOCK FREE（按距离排序）
        Position target = findTargetForVacate(taskNo, sourceAisle);
        if (target == null) {
            positionService.unlockPosition(source.getPositionCode(), PositionState.HAS_RACK, taskNo);
            log.warn("[腾位] 所有位置均无 FREE，腾位失败；已回滚源位锁: {}",
                    source.getPositionCode());
            return null;
        }

        String sourceCode = source.getPositionCode();
        String targetCode = target.getPositionCode();

        log.info("[腾位] 来源={}(OUTBOUND_BUFFER HAS_RACK), 目标={}(目标区域 FREE), taskNo={}",
                sourceCode, targetCode, taskNo);

        // 3. 预锁保留到执行阶段（不再主动解锁）：
        //    - Position.casLock 可重入 + ValidateHandler 可重入感知 + lockToken 与编排预锁 token 一致
        //      （均为 taskNo），执行阶段由同一任务继续持有（LockHandler 无需改动）；
        //    - 与 OrderPoolOrchestrator 蓄单池"Keep 目标位锁"语义一致，消除"创建→执行"窗口内
        //      其他并发腾位/任务选中同一目标位的 TOCTOU 竞争（现场 VACATE-1793042573657 与
        //      TSK261014000201 同抢 B03-01-29-01 案例）；
        //    - 释放时机：成功 → AGV 送达后 onAgvCompleted 解锁；选位失败 → 上方已回滚 source；
        //      提交失败 → WmsTaskService.rollbackPositionsByTaskNo 兜底。

        // 4. 直接构造单步 LATENT 任务（不受 buildMovePlan/buildReplenishPlan 的区域限制）
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("出库缓存区腾位");
        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(positionService, stepId, taskNo, 1, StepType.LATENT,
                sourceCode, targetCode,
                PositionState.HAS_RACK, PositionState.FREE,   // expect
                PositionState.FREE, PositionState.HAS_RACK,    // after
                StepBuilder.buildRequestData(stepId, StepType.LATENT, sourceCode, targetCode),
                null));

        return plan;
    }

    /**
     * 寻找腾位任务的目标位置。
     * 优先级：
     * 1. INBOUND_BUFFER FREE（入库缓存区空闲位置）
     * 2. DOCK FREE（接驳位空闲位置，按距离出库缓存区巷道由近到远排序）
     */
    private Position findTargetForVacate(String taskNo, String sourceAisle) {
        // 1. 优先找 INBOUND_BUFFER FREE
        Position target = positionService.findAndLockByCodeAscending(
                ZoneType.INBOUND_BUFFER, PositionState.FREE, taskNo, null);
        if (target != null) {
            log.info("[腾位] 选中入库缓存区: {}", target.getPositionCode());
            return target;
        }

        // 2. INBOUND_BUFFER 没有，找 DOCK FREE（按距离排序）
        return findDockFreeForVacate(taskNo, sourceAisle);
    }

    /**
     * 寻找腾位任务的目标接驳位。
     * 策略：按距离出库缓存区巷道由近到远排序，依次尝试每个巷道。
     */
    private Position findDockFreeForVacate(String taskNo, String sourceAisle) {
        // 获取所有有接驳位的巷道
        List<String> allAisles = positionService.getAllAisleCodes();
        List<String> dockAisles = new ArrayList<>();

        // 过滤出有接驳位的巷道
        for (String aisle : allAisles) {
            Position dock = positionService.findAndLockExcluding(
                    ZoneType.DOCK, PositionState.FREE, taskNo, null, aisle);
            if (dock != null) {
                // 找到了，解锁（只是为了检查是否有接驳位）
                positionService.unlockPosition(dock.getPositionCode(), PositionState.FREE, taskNo);
                dockAisles.add(aisle);
            }
        }

        if (dockAisles.isEmpty()) {
            return null;
        }

        // 按距离排序
        int sourceNum = extractAisleNumber(sourceAisle);
        dockAisles.sort((a, b) -> {
            int distA = Math.abs(extractAisleNumber(a) - sourceNum);
            int distB = Math.abs(extractAisleNumber(b) - sourceNum);
            return Integer.compare(distA, distB);
        });

        // 按距离依次尝试每个巷道
        for (String aisle : dockAisles) {
            Position target = positionService.findAndLockExcluding(
                    ZoneType.DOCK, PositionState.FREE, taskNo, null, aisle);
            if (target != null) {
                log.info("[腾位] 选中接驳位巷道={}, 距离出库缓存区巷道{}={}个巷道",
                        aisle, sourceAisle, Math.abs(extractAisleNumber(aisle) - sourceNum));
                return target;
            }
        }

        return null;
    }

    /**
     * 提取巷道编码中的数字部分。
     * 如 "04" -> 4, "A01" -> 1, "B12" -> 12
     */
    private int extractAisleNumber(String aisle) {
        if (aisle == null) return 0;
        StringBuilder num = new StringBuilder();
        for (char c : aisle.toCharArray()) {
            if (Character.isDigit(c)) {
                num.append(c);
            }
        }
        return num.length() > 0 ? Integer.parseInt(num.toString()) : 0;
    }

    // ==================== 配置读取工具方法 ====================

    /** 从场景配置获取入库流向规则 */
    private TaskFlowRules.FlowRule getInboundFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getInbound();
    }

    /** 从场景配置获取出库流向规则 */
    private TaskFlowRules.FlowRule getOutboundFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getOutbound();
    }

    /** 从场景配置获取补空架流向规则 */
    private TaskFlowRules.FlowRule getReplenishFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getReplenish();
    }

    /** 从场景配置获取移库流向规则 */
    private TaskFlowRules.FlowRule getMoveFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getMove();
    }

    /** 解析流向规则（带缓存避免重复解析） */
    private TaskFlowRules parseFlowRules(SceneConfig scene) {
        if (scene == null) return TaskFlowRules.buildDefaults();
        return TaskFlowRules.parse(scene.getTaskFlowRules());
    }

    /** 根据源位区域编码获取入库任务标签 */
    private String getInboundTaskLabel(SceneConfig scene, String sourceZoneCode) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getInboundTaskLabel(sourceZoneCode);
    }

    /** 安全获取 ZoneType，兜底到默认值 */
    private ZoneType getZoneType(String code, ZoneType defaultZone) {
        if (code == null) return defaultZone;
        ZoneType zt = ZoneType.tryFromCode(code);
        return zt != null ? zt : defaultZone;
    }

    /** 安全解析 PositionState，空字符串返回 null 表示跳过状态校验 */
    private PositionState parseState(String stateName, PositionState defaultState) {
        if (stateName == null || stateName.isEmpty()) return null;
        try {
            return PositionState.valueOf(stateName);
        } catch (IllegalArgumentException e) {
            log.warn("未知状态: {}，使用默认值 {}", stateName, defaultState.name());
            return defaultState;
        }
    }

}
