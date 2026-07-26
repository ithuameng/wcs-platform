package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * 动态自定义策略执行器
 *
 * 将用户在前端编排的 Step 定义转换为实际 TaskPlan。
 * 作为 OrchestrationStrategy 的实现，可被 StrategyChainFactory 动态注册。
 */
public class DynamicCustomStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(DynamicCustomStrategy.class);

    private final String strategyName;
    private final String taskType;
    private final List<CustomStrategy.StepDef> stepDefs;

    public DynamicCustomStrategy(String strategyName, String taskType, List<CustomStrategy.StepDef> stepDefs) {
        this.strategyName = strategyName;
        this.taskType = taskType;
        this.stepDefs = stepDefs;
    }

    // ==================== Getter ====================

    public String getStrategyName() { return strategyName; }
    public String getTaskType() { return taskType; }
    public List<CustomStrategy.StepDef> getStepDefs() { return stepDefs; }
    public int getStepCount() { return stepDefs != null ? stepDefs.size() : 0; }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        if (stepDefs == null || stepDefs.isEmpty()) {
            log.warn("[{}] 自定义策略步骤定义为空", strategyName);
            ctx.addFailureReason(strategyName, "自定义策略步骤定义为空");
            return null;
        }

        TaskPlan plan = new TaskPlan(ctx.getTaskNo());
        PositionService ps = ctx.getPositionService();
        String sourceCode = ctx.getSourceCode();
        String targetCode = ctx.getTargetCode();
        String taskNo = ctx.getTaskNo();
        String storageAisle = ctx.getStorageAisleCode();
        Integer storageRowNo = ctx.getStorageRowNo();

        // 确定任务类型标签（优先级：用户配置 > OrchestrationContext > 自动推断）
        String taskTypeLabel = (taskType != null && !taskType.isEmpty()) ? taskType
                : (ctx.getTaskTypeLabel() != null ? ctx.getTaskTypeLabel() : determineTaskType(ctx));
        plan.setTaskType(taskTypeLabel);
        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        try {
            // 记录上一步的目标位，用于步骤间位置传递
            String prevToPos = null;
            // 记录每一步的 to 位，用于跨步引用（索引 = stepNo - 1）
            java.util.ArrayList<String> stepToPosList = new java.util.ArrayList<>();
            // 记录已通过精确锁定锁住的位置（需在失败时回滚）
            java.util.ArrayList<Position> lockedPositions = new java.util.ArrayList<>();

            for (int i = 0; i < stepDefs.size(); i++) {
                CustomStrategy.StepDef def = stepDefs.get(i);

                // 解析 AGV 类型
                StepType stepType = StepType.valueOf(def.getStepType().toUpperCase());

                // 解析状态枚举
                PositionState expectFrom = parseState(def.getFromExpect());
                PositionState expectTo = parseState(def.getToExpect());
                PositionState afterFrom = resolveSourceAfter(def, ctx);
                PositionState afterTo = parseState(def.getToAfter());

                // 决定 from/to 位置
                String fromPos, toPos;
                if (i == 0) {
                    // 第一步：判断是否需要动态查找源位
                    //   若配置了 fromZone 且与编排器源位区域不同（如腾位策略中源位是 DOCK 而非 INBOUND_BUFFER），
                    //   使用动态查找；否则使用编排器传入的源位（已预锁）
                    ZoneType stepFromZone = parseZone(def.getFromZone());
                    ZoneType sourceZoneType = ctx.getSourceZoneType();
                    if (stepFromZone != null && sourceZoneType != null && stepFromZone != sourceZoneType) {
                        // 腾位/非标准场景：从配置的 fromZone 动态查找源位
                        fromPos = resolveFromWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                        if (fromPos == null) {
                            log.error("[{}] 步骤 #1 源位解析失败: fromZone={}", strategyName, stepFromZone);
                            ctx.addFailureReason(strategyName, "步骤 #1 源位解析失败: fromZone=" + stepFromZone);
                            unlockAll(ps, lockedPositions, taskNo);
                            return null;
                        }
                    } else {
                        fromPos = sourceCode;
                    }
                    // 目标位：如果配置了 toZone 且非存储区，用精确锁定查找（如接驳位 DOCK）
                    // 否则使用编排器传入的目标位（如直运策略的目标存储区）
                    ZoneType stepToZone = parseZone(def.getToZone());
                    if (stepToZone != null && stepToZone != ZoneType.STORAGE) {
                        toPos = resolveToWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                        if (toPos == null) {
                            log.error("[{}] 步骤 #1 目标位解析失败: toZone={}", strategyName, stepToZone);
                            ctx.addFailureReason(strategyName, "步骤 #1 目标位解析失败: toZone=" + stepToZone);
                            unlockAll(ps, lockedPositions, taskNo);
                            return null;
                        }
                        // 目标存储位仍由编排器预锁，最后一步串联时直接使用 targetCode
                    } else {
                        toPos = targetCode;
                    }
                } else if (def.getUseStepToAsFrom() > 0) {
                    // 跨步引用：使用前面第 N 步的 to 位作为本步骤的 from 位
                    // 优先级高于 usePrevToAsFrom
                    int refStepNo = def.getUseStepToAsFrom();
                    if (refStepNo > stepToPosList.size()) {
                        log.error("[{}] 步骤 #{} 引用了不存在的步骤 #{} 的 to 位（当前仅完成 {} 步）",
                                strategyName, i + 1, refStepNo, stepToPosList.size());
                        ctx.addFailureReason(strategyName,
                                "步骤 #" + (i + 1) + " 引用了不存在的步骤 #" + refStepNo + " 的 to 位");
                        unlockAll(ps, lockedPositions, taskNo);
                        return null;
                    }
                    fromPos = stepToPosList.get(refStepNo - 1);
                    log.info("[{}] 跨步引用: 步骤 #{} 的 from 指向步骤 #{} 的 to ({})",
                            strategyName, i + 1, refStepNo, fromPos);
                    afterFrom = resolveChainFromAfter(ps, fromPos, stepType);

                    // 目标位：如果是最后一步且 toZone=STORAGE，使用编排器预锁的目标存储位
                    ZoneType stepToZone = parseZone(def.getToZone());
                    if (i == stepDefs.size() - 1 && stepToZone == ZoneType.STORAGE) {
                        toPos = targetCode;
                    } else {
                        toPos = resolveToWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                    }
                } else if (def.isUsePrevToAsFrom()) {
                    // 步骤串联：通常使用上一步的目标位作为本步骤的源位。
                    // 但腾位策略中，Step2 的源位应仍是原始 sourceCode（入库缓存区带货物），
                    // 而非 Step1 腾位目标（刚接收空架的缓存区）。
                    //
                    // 判断逻辑（按优先级）：
                    //   1. 若步骤配置的 fromZone 与编排器源区类型一致 → 使用原始 sourceCode
                    //   2. 若 fromZone 未配置，但 prevToPos 的区域与 sourceZoneType 不一致
                    //      （如 prevToPos 是缓存区空架，source 是缓存区有货）→ 使用原始 sourceCode
                    //   3. 否则 → 正常串联，使用 prevToPos
                    ZoneType stepFromZone2 = parseZone(def.getFromZone());
                    ZoneType sourceZoneType = ctx.getSourceZoneType();
                    boolean useSourceCode = false;
                    if (stepFromZone2 != null && stepFromZone2 == sourceZoneType) {
                        // 明确配置了与源区相同的 fromZone（如腾位策略 Step2 的 INBOUND_BUFFER）
                        useSourceCode = true;
                    } else if (stepFromZone2 == null && prevToPos != null && sourceZoneType != null) {
                        // fromZone 未配置时的安全保护：
                        // 如果 prevToPos 所在的区域与 sourceZoneType 相同，
                        // 且 prevToPos 的状态是 FREE（即上一步搬来了空架），
                        // 此时应使用原始 sourceCode（有货的源位）而非空架位
                        Position prevPos = ps.getPosition(prevToPos);
                        if (prevPos != null && prevPos.getZoneType() == sourceZoneType) {
                            useSourceCode = true;
                            log.info("[{}] 串联步骤 #{}: fromZone 未配置，prevToPos({}) 与 sourceZoneType({}) 同区，使用原始 sourceCode",
                                    strategyName, i + 1, prevToPos, sourceZoneType);
                        }
                    }
                    fromPos = useSourceCode ? sourceCode : prevToPos;
                    // 目标位：如果是最后一步且 toZone=STORAGE，使用编排器预锁的目标存储位
                    // 否则用精确锁定查找（如中间接驳步骤的目标 DOCK）
                    ZoneType stepToZone2 = parseZone(def.getToZone());
                    if (i == stepDefs.size() - 1 && stepToZone2 == ZoneType.STORAGE) {
                        toPos = targetCode;
                    } else {
                        toPos = resolveToWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                    }
                    // 串联步骤的 fromAfter：根据源位区域和步骤类型推断
                    // （CARRY 取走货物留空架=LOCKED/HAS_RACK，LATENT 搬走整个货架=FREE）
                    afterFrom = resolveChainFromAfter(ps, fromPos, stepType);
                } else {
                    // 独立步骤
                    fromPos = resolveFromWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                    toPos = resolveToWithAisleLock(ps, def, taskNo, storageAisle, storageRowNo, lockedPositions);
                }

                if (fromPos == null || toPos == null) {
                    log.error("[{}] 步骤 #{} 位置解析失败: from={}, to={}", strategyName, i + 1, fromPos, toPos);
                    ctx.addFailureReason(strategyName, "步骤 #" + (i + 1) + " 位置解析失败: from=" + fromPos + ", to=" + toPos);
                    // 回滚已锁定的位置
                    unlockAll(ps, lockedPositions, taskNo);
                    return null;
                }

                // 记录本步目标位，供下一步使用
                prevToPos = toPos;
                stepToPosList.add(toPos);

                // 生成 stepId
                String stepId = StepBuilder.generateStepId();

                // 构建请求数据
                String requestData = StepBuilder.buildRequestData(stepId, stepType, fromPos, toPos);

                // 构建 TaskStep
                TaskStep step = StepBuilder.buildStep(
                        ps, stepId, ctx.getTaskNo(), i + 1, stepType,
                        fromPos, toPos,
                        expectFrom, expectTo,
                        afterFrom, afterTo,
                        requestData, ctx.getStorageAisleCode());

                plan.addStep(step);
                log.debug("[{}] 自定义步骤 #{}: {} {} → {}", strategyName, i + 1, stepType, fromPos, toPos);
            }

            log.info("[{}] 自定义策略编排完成，共 {} 步", strategyName, plan.getTotalSteps());
            return plan;

        } catch (Exception e) {
            log.error("[{}] 自定义策略编排异常: {}", strategyName, e.getMessage(), e);
            ctx.addFailureReason(strategyName, "编排异常: " + e.getMessage());
            return null;
        }
    }

    /**
     * 解析目标位，使用可配置的主查找策略 + 降级链。
     */
    private String resolveToWithAisleLock(PositionService ps, CustomStrategy.StepDef def,
                                           String taskNo, String storageAisle, Integer storageRowNo,
                                           java.util.ArrayList<Position> lockedPositions) {
        ZoneType toZone = parseZone(def.getToZone());
        PositionState expectTo = parseState(def.getToExpect());
        Set<String> excludes = parseExcludes(def.getExcludeCodes());

        if (toZone == null) return null;

        // 主查找（使用 primaryScope 覆盖默认策略）
        String result = resolvePrimary(ps, toZone, expectTo, taskNo, storageAisle, storageRowNo, excludes, lockedPositions, def.getPrimaryScope());
        if (result != null) return result;

        // 降级链：按 fallbackSources 逐级尝试
        return resolveFallbackChain(ps, def.getFallbackSources(), taskNo, storageAisle, storageRowNo, lockedPositions, "目标位");
    }

    /**
     * 解析源位，使用可配置的主查找策略 + 降级链。
     */
    private String resolveFromWithAisleLock(PositionService ps, CustomStrategy.StepDef def,
                                             String taskNo, String storageAisle, Integer storageRowNo,
                                             java.util.ArrayList<Position> lockedPositions) {
        ZoneType fromZone = parseZone(def.getFromZone());
        PositionState expectFrom = parseState(def.getFromExpect());
        Set<String> excludes = parseExcludes(def.getExcludeCodes());

        if (fromZone == null) return null;

        // 主查找（使用 primaryScope 覆盖默认策略）
        String result = resolvePrimary(ps, fromZone, expectFrom, taskNo, storageAisle, storageRowNo, excludes, lockedPositions, def.getPrimaryScope());
        if (result != null) return result;

        // 降级链：按 fallbackSources 逐级尝试
        return resolveFallbackChain(ps, def.getFallbackSources(), taskNo, storageAisle, storageRowNo, lockedPositions, "源位");
    }

    /**
     * 主查找逻辑。
     * 当 primaryScope 不为空时，直接按指定 scope 查找（覆盖区域默认策略）。
     * 当 primaryScope 为空时，使用区域默认策略：
     *   - DOCK → SAME_AISLE（同巷道）
     *   - 缓存区 → CODE_ASC + 最近巷道兜底
     *   - 其他 → 简单查找
     */
    private String resolvePrimary(PositionService ps, ZoneType zone, PositionState expectState,
                                   String taskNo, String storageAisle, Integer storageRowNo,
                                   Set<String> excludes, java.util.ArrayList<Position> lockedPositions,
                                   String primaryScope) {
        // 如果配置了 primaryScope，直接按指定策略查找（跳过区域默认逻辑）
        if (primaryScope != null && !primaryScope.isEmpty()) {
            log.info("[{}] 主查找使用指定策略: zone={}, scope={}", strategyName, zone, primaryScope);
            Position pos = resolveByScope(ps, zone, expectState, taskNo, storageAisle, storageRowNo, excludes, primaryScope);
            if (pos != null) {
                lockedPositions.add(pos);
                return pos.getPositionCode();
            }
            return null;
        }

        // 区域默认策略
        if (zone == ZoneType.DOCK) {
            // 接驳位：必须与目标存储位在同一巷道（搬运AGV不能跨巷道作业）
            Position dock = ps.findAndLockByAisleAndRow(zone, expectState, taskNo, storageAisle, storageRowNo);
            if (dock != null) {
                lockedPositions.add(dock);
                return dock.getPositionCode();
            }
            // 降级：检查本任务已锁定的同巷道 DOCK（腾位场景中上一步锁定的 DOCK 即将变为 FREE）
            dock = findLockedByTaskInAisle(lockedPositions, ZoneType.DOCK, storageAisle);
            if (dock != null) {
                log.info("[{}] 复用本任务已锁定的接驳位: {} (巷道={})", strategyName, dock.getPositionCode(), storageAisle);
                return dock.getPositionCode();
            }
            log.warn("[{}] 同巷道{}无可用接驳位(期望状态={})", strategyName, storageAisle, expectState);
            return null;
        }

        if (zone == ZoneType.INBOUND_BUFFER || zone == ZoneType.OUTBOUND_BUFFER) {
            Position pos = ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);
            if (pos != null) {
                lockedPositions.add(pos);
                return pos.getPositionCode();
            }
            // 降级：缓存区无可用位，尝试最近巷道兜底
            if (storageAisle != null) {
                log.warn("[{}] {}无可用位(期望状态={})，降级到最近巷道查找", strategyName, zone, expectState);
                pos = ps.findAndLockInNearestAisle(zone, expectState, storageAisle, taskNo, excludes);
                if (pos != null) {
                    lockedPositions.add(pos);
                    return pos.getPositionCode();
                }
            }
            return null;
        }

        // 存储区或其他（如 STORAGE / OUTBOUND_RACK_BUFFER）：回退到带锁查找，
        // 与缓存区一致（编码升序 + 最近巷道兜底）。
        // 注意：原实现调用 resolvePositionByZone 仅返回编码而不预锁，并发下会被重复占用，属缺陷。
        Position pos = ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);
        if (pos != null) {
            lockedPositions.add(pos);
            return pos.getPositionCode();
        }
        // 降级：同巷道无可用位，向最近巷道扩散兜底
        if (storageAisle != null) {
            log.warn("[{}] {}无可用位(期望状态={})，降级到最近巷道查找", strategyName, zone, expectState);
            pos = ps.findAndLockInNearestAisle(zone, expectState, storageAisle, taskNo, excludes);
            if (pos != null) {
                lockedPositions.add(pos);
                return pos.getPositionCode();
            }
        }
        log.warn("[{}] {}无可用位(期望状态={})", strategyName, zone, expectState);
        return null;
    }

    /**
     * 按 fallbackSources 降级链逐级查找。
     * 每级根据 scope 调用不同的 PositionService 方法。
     */
    private String resolveFallbackChain(PositionService ps,
                                         List<CustomStrategy.FallbackSource> fallbackSources,
                                         String taskNo, String storageAisle, Integer storageRowNo,
                                         java.util.ArrayList<Position> lockedPositions,
                                         String positionLabel) {
        if (fallbackSources == null || fallbackSources.isEmpty()) return null;

        for (int i = 0; i < fallbackSources.size(); i++) {
            CustomStrategy.FallbackSource fb = fallbackSources.get(i);
            ZoneType zone = parseZone(fb.getZone());
            PositionState expectState = parseState(fb.getExpectState());
            Set<String> excludes = parseExcludes(fb.getExcludeCodes());
            String scope = fb.getScope() != null ? fb.getScope().toUpperCase() : "CODE_ASC";

            if (zone == null) {
                log.warn("[{}] 降级源 #{} zone 为空，跳过", strategyName, i + 1);
                continue;
            }

            log.info("[{}] {}降级查找 #{}/{}: zone={}, state={}, scope={}",
                    strategyName, positionLabel, i + 1, fallbackSources.size(), zone, expectState, scope);

            Position pos = resolveByScope(ps, zone, expectState, taskNo, storageAisle, storageRowNo, excludes, scope);
            if (pos != null) {
                lockedPositions.add(pos);
                log.info("[{}] {}降级查找命中 #{}: {} (zone={}, scope={})",
                        strategyName, positionLabel, i + 1, pos.getPositionCode(), zone, scope);
                return pos.getPositionCode();
            }
        }

        log.warn("[{}] {}所有降级源（共{}级）均未命中", strategyName, positionLabel, fallbackSources.size());
        return null;
    }

    /**
     * 根据 scope 执行不同的查找策略。
     */
    private Position resolveByScope(PositionService ps, ZoneType zone, PositionState expectState,
                                     String taskNo, String storageAisle, Integer storageRowNo,
                                     Set<String> excludes, String scope) {
        switch (scope) {
            case "SAME_AISLE":
                // 同巷道查找（DOCK 专用）
                if (storageAisle != null) {
                    return ps.findAndLockByAisleAndRow(zone, expectState, taskNo, storageAisle, storageRowNo, excludes);
                }
                return ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);

            case "NEAREST_AISLE":
                // 从源巷道向两侧扩散查找最近巷道
                if (storageAisle != null) {
                    return ps.findAndLockInNearestAisle(zone, expectState, storageAisle, taskNo, excludes);
                }
                return ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);

            case "CODE_ASC":
                // 按编码升序（缓存区常用）
                return ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);

            case "CODE_DESC":
                // 按编码降序（优先远巷道，补空架常用）
                return ps.findAndLockByCodeDescending(zone, expectState, taskNo, excludes);

            case "ANY":
                // 任意位置
                return ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);

            default:
                log.warn("[{}] 未知 scope: {}，回退到 CODE_ASC", strategyName, scope);
                return ps.findAndLockByCodeAscending(zone, expectState, taskNo, excludes);
        }
    }

    private ZoneType parseZone(String zoneName) {
        if (zoneName == null || zoneName.isEmpty()) return null;
        try {
            return ZoneType.valueOf(zoneName);
        } catch (IllegalArgumentException e) {
            log.warn("无法解析区域类型: {}", zoneName);
            return null;
        }
    }

    /**
     * 在已锁定列表中查找指定区域和巷道的库位。
     * 用于腾位场景中，后续步骤复用前序步骤锁定的库位。
     */
    private Position findLockedByTaskInAisle(java.util.ArrayList<Position> lockedPositions,
                                              ZoneType zone, String aisleCode) {
        if (lockedPositions == null || zone == null) return null;
        for (Position p : lockedPositions) {
            if (p.getZoneType() == zone
                    && (aisleCode == null || aisleCode.equals(p.getAisleCode()))) {
                return p;
            }
        }
        return null;
    }

    private void unlockAll(PositionService ps, java.util.ArrayList<Position> positions, String taskNo) {
        for (Position p : positions) {
            try {
                ps.unlockPosition(p.getPositionCode(), p.getPreLockState(), taskNo);
            } catch (Exception e) {
                log.warn("回滚解锁失败: {}", p.getPositionCode());
            }
        }
        positions.clear();
    }

    private PositionState parseState(String stateName) {
        if (stateName == null || stateName.isEmpty()) return null;
        try {
            return PositionState.valueOf(stateName);
        } catch (IllegalArgumentException e) {
            log.warn("无法解析状态: {}", stateName);
            return null;
        }
    }

    private String determineTaskType(OrchestrationContext ctx) {
        // 优先从上下文获取方向
        if (ctx.getTaskDirection() != null) return ctx.getTaskDirection();

        // 兜底：根据源位 ZoneType 推断
        ZoneType sourceZone = ctx.getSourceZoneType();
        if (sourceZone == null) return "MOVE";
        switch (sourceZone) {
            case INBOUND_BUFFER: return "INBOUND";
            case OUTBOUND_BUFFER: return "OUTBOUND";
            case STORAGE: return "OUTBOUND";
            case DOCK: return "REPLENISH";
            default: return "MOVE";
        }
    }

    /**
     * 为串联步骤推断 FROM 位的 afterFrom 状态。
     *
     * 串联步骤的 FROM 位即上一步的 TO 位（已被上一步设定为目标状态）。
     * 本步骤从该位取走货物/货架后，需设置正确的 afterFrom：
     *   - CARRY：取走货物，留下空架 → 若源位为 DOCK 则为 HAS_RACK，否则按区域允许的状态推断
     *   - LATENT：搬走整个货架 → FREE
     *   - 其他：保持 null（不修改）
     */
    private PositionState resolveChainFromAfter(PositionService ps, String fromPos, StepType stepType) {
        if (fromPos == null || stepType == null) return null;
        Position pos = ps.getPosition(fromPos);
        if (pos == null) return null;

        switch (stepType) {
            case CARRY:
                // 搬运AGV取走货物，留空架 → HAS_RACK
                return PositionState.HAS_RACK;
            case LATENT:
                // 潜伏AGV搬走整个货架 → FREE
                return PositionState.FREE;
            default:
                return null;
        }
    }

    /**
     * 解析源位完成后状态，支持动态判断。
     *
     * 当 dynamicSourceAfter=true 时，根据运行时源位区域决定：
     *   - 入库场景(源=INBOUND_BUFFER/OUTBOUND_BUFFER) → HAS_RACK（留空架）
     *   - 出库场景(源=STORAGE) → FREE（不留空架）
     */
    private PositionState resolveSourceAfter(CustomStrategy.StepDef def, OrchestrationContext ctx) {
        if (def.isDynamicSourceAfter()) {
            ZoneType sourceZone = ctx.getSourceZoneType();
            if (sourceZone == ZoneType.INBOUND_BUFFER || sourceZone == ZoneType.OUTBOUND_BUFFER) {
                return PositionState.HAS_RACK;  // 入库：留空架
            }
            return PositionState.FREE;  // 出库/移库：不留空架
        }
        return parseState(def.getFromAfter());
    }

    /**
     * 解析排除编码列表（逗号分隔），返回不可变 Set。
     */
    private Set<String> parseExcludes(String excludeCodes) {
        if (excludeCodes == null || excludeCodes.trim().isEmpty()) return null;
        Set<String> set = new HashSet<>();
        for (String code : excludeCodes.split(",")) {
            String trimmed = code.trim();
            if (!trimmed.isEmpty()) set.add(trimmed);
        }
        return set.isEmpty() ? null : set;
    }
}
