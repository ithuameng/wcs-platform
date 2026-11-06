package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 车辆搬运运行时——S2 从 StepExecutor 平移的运输执行逻辑（<b>逻辑不改，仅搬移</b>）。
 *
 * <p>职责：恢复识别（已有 AGV 指令 → 直接注册等待回调）+ 同步责任链
 * {@link ValidateHandler} → {@link LockHandler} → {@link DispatchHandler}
 * + 注册等待 RCS 回调。</p>
 *
 * <p>RCS 回调处理（status 4/5/6 分流、取货完成、位置状态迁移、失败补偿、步骤推进）
 * 仍在外壳 {@link com.warehouse.wcs.service.task.StepExecutor} 中，
 * 本类只通过 {@link StepCompletionGateway} 交互——与老路径行为逐字段一致。</p>
 */
@Component
public class VehicleMoveRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(VehicleMoveRuntime.class);

    private final PositionService positionService;

    /** 同步责任链（不可变注册顺序，与老路径硬编码顺序一致） */
    private final List<StepHandler> syncChain;

    public VehicleMoveRuntime(PositionService positionService,
                              ValidateHandler validateHandler,
                              LockHandler lockHandler,
                              DispatchHandler dispatchHandler) {
        this.positionService = positionService;
        List<StepHandler> chain = new ArrayList<>(3);
        chain.add(validateHandler);
        chain.add(lockHandler);
        chain.add(dispatchHandler);
        this.syncChain = Collections.unmodifiableList(chain);
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.VEHICLE_MOVE.name());
    }

    @Override
    public void start(StepContext ctx) {
        TaskStep step = ctx.step();

        // 恢复路径：AGV 指令已下发，库位锁已保留，跳过责任链 → 直接注册等待回调
        if (ValidateHandler.isResume(step)) {
            registerResume(ctx, step);
            return;
        }

        // 同步责任链：Validate → Lock → Dispatch（顺序与老路径一致）
        for (StepHandler handler : syncChain) {
            handler.logEnter(log, step);
            boolean cont = handler.execute(step);
            if (!cont) {
                // 步骤失败，释放 AGV（直通模式按类型释放，旧模式按槽位释放）
                ctx.gateway().releaseVehicle(step);
                return;
            }
            handler.logExit(log, step);
        }

        // 责任链成功：注册待回调映射，等待 RCS 异步回调
        ctx.gateway().registerPendingCallback(step.getStepId(), step);
    }

    /**
     * 重启恢复：仅处理"已有 AGV 指令"的 EXECUTING 步骤（注册等待回调，幂等）。
     *
     * <p>无 AGV 指令的 EXECUTING / PENDING 步骤恢复仍由
     * TaskPlanStore.resumeExecution 经队列路径触发（Phase 2a/2b → start），
     * 此处<b>不重复触发整链执行</b>，避免二次下发。</p>
     */
    @Override
    public void rehydrate(StepContext ctx) {
        TaskStep step = ctx.step();
        if (ValidateHandler.isResume(step)) {
            log.info("rehydrate 恢复注册: stepId={}, taskNo={}, cmdId={}",
                    step.getStepId(), step.getTaskNo(), step.getAgvCommandId());
            registerResume(ctx, step);
        }
        // 非 resume 状态：交由队列恢复路径，此处跳过
    }

    /** 与老路径 executeStep 恢复分支逐行一致：位置校验失败 → failStep；成功 → 注册等待回调 */
    private void registerResume(StepContext ctx, TaskStep step) {
        Position fromPos = positionService.getPosition(step.getFromPosition());
        Position toPos = positionService.getPosition(step.getToPosition());
        if (fromPos == null || toPos == null) {
            ctx.gateway().failStep(step, "恢复失败: 位置不存在 from=" + step.getFromPosition()
                    + ", to=" + step.getToPosition());
            return;
        }
        log.info("恢复模式: AGV指令已存在(cmdId={})，跳过Phase 1/2/3，直接注册等待RCS回调", step.getAgvCommandId());
        ctx.gateway().registerPendingCallback(step.getStepId(), step);
    }
}
