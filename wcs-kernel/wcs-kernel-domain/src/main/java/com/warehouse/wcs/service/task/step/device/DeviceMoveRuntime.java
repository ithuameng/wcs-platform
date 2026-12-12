package com.warehouse.wcs.service.task.step.device;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.DeviceMoveSpec;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepRuntime;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;

/**
 * 固定式设备搬运运行时（DEVICE_MOVE）——一个步骤内封装「向设备驱动下发搬运任务 + 等待异步回调」，
 * 不占车辆。与 {@code VEHICLE_MOVE} 同构，差异仅在"执行者"是固定式设备（堆垛机/穿梭车/提升机）：
 *
 * <ul>
 *   <li><b>下发</b>：走 {@link AgvDriver}（按 stepConfig.device 路由到对应 RCS 实例/协议驱动），
 *       复用其出站报文组装与成功码判定；</li>
 *   <li><b>完成</b>：复用执行器外壳既有的 RCS 异步回调链路
 *       （{@code /rcs/callback/{instanceKey} → handleRcsCallback}）——含位置状态迁移、
 *       失败补偿、步骤推进，逐字段与车辆搬运一致；</li>
 *   <li><b>协议走驱动适配</b>：厂商字段映射、成功码、回调解析全在驱动内，本类零厂商耦合。</li>
 * </ul>
 *
 * <p>执行语义：start 解析 stepConfig → 校验 → 下发（batchNumber=stepId）→ 持久化指令 →
 * 注册待回调映射；外壳收到 status=4 即完成本步骤。</p>
 *
 * <p>重启恢复（rehydrate）：下发是副作用，按 {@link StepRuntime} 约定<b>不重放</b>——
 * 已有 agvCommandId 的 EXECUTING 步骤只重建"等待回调"注册；若崩溃恰发生在下发前，
 * 则由全局看门狗超时兜底转人工（与 VEHICLE_MOVE 口径一致）。</p>
 */
@Component
public class DeviceMoveRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(DeviceMoveRuntime.class);

    private final AgvDriver agvDriver;
    private final TaskPlanStorePort taskPlanStore;
    private final ObjectProvider<RcsRouter> rcsRouterProvider;

    public DeviceMoveRuntime(AgvDriver agvDriver, TaskPlanStorePort taskPlanStore,
                             ObjectProvider<RcsRouter> rcsRouterProvider) {
        this.agvDriver = agvDriver;
        this.taskPlanStore = taskPlanStore;
        this.rcsRouterProvider = rcsRouterProvider;
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.DEVICE_MOVE.name());
    }

    @Override
    public void start(StepContext ctx) {
        doStart(ctx);
    }

    @Override
    public void rehydrate(StepContext ctx) {
        TaskStep step = ctx.step();
        if (!isBlank(step.getAgvCommandId())) {
            log.info("DEVICE_MOVE rehydrate（不重放下发，仅重建等待回调）: stepId={}, cmdId={}",
                    step.getStepId(), step.getAgvCommandId());
            ctx.gateway().registerPendingCallback(step.getStepId(), step);
        }
        // 无 agvCommandId：崩溃发生在下发前，交由全局看门狗超时兜底，不在此重放
    }

    private void doStart(StepContext ctx) {
        TaskStep step = ctx.step();

        // 恢复识别：指令已下发则跳过下发（与 VEHICLE_MOVE 的 isResume 分支一致）
        if (!isBlank(step.getAgvCommandId())) {
            log.info("DEVICE_MOVE 恢复模式: cmdId={}，跳过下发，直接注册等待回调", step.getAgvCommandId());
            ctx.gateway().registerPendingCallback(step.getStepId(), step);
            return;
        }

        DeviceMoveSpec spec;
        try {
            spec = ctx.parseConfig(DeviceMoveSpec.class);
        } catch (IllegalArgumentException e) {
            ctx.gateway().failStep(step, "DEVICE_MOVE stepConfig 解析失败: " + e.getMessage());
            return;
        }
        if (spec == null) {
            ctx.gateway().failStep(step, "DEVICE_MOVE stepConfig 缺失");
            return;
        }
        if (isBlank(spec.getDevice()) || isBlank(spec.getCommand())) {
            ctx.gateway().failStep(step, "DEVICE_MOVE stepConfig 缺少必填项 device/command");
            return;
        }

        String requestData = step.getRequestData();
        if (isBlank(requestData)) {
            ctx.gateway().failStep(step, "DEVICE_MOVE requestData 为空，无法下发设备任务");
            return;
        }

        // 1) 按 device 解析目标实例（协议驱动由实例的 adapter 决定），组装厂商出站报文
        RcsInstance target = resolveInstance(spec.getDevice());
        // 设备搬运不指定车辆：robotId 传 null，由驱动决定是否需要额外字段
        String finalRequestData = agvDriver.buildDispatchRequest(target, requestData, null);
        step.setRequestData(finalRequestData);

        // 2) 持久化指令（非车辆 kind 的 EXECUTING 已由外壳置好，此处仅补 agvCommandId/agvStatus）
        String cmdId = step.getStepId();
        step.setAgvCommandId(cmdId);
        step.setAgvStatus(0);
        taskPlanStore.onStepExecuting(step);

        log.info("DEVICE_MOVE 下发设备任务: cmdId={}, device={}, adapter={}, request={}",
                cmdId, spec.getDevice(), target != null ? target.getAdapter() : "default", finalRequestData);

        // 3) 通过 AgvDriver 下发；成功判定交由驱动（适配各厂商成功码/字段差异）
        if (agvDriver.isEnabled(target)) {
            try {
                String result = agvDriver.dispatchTask(target, finalRequestData);
                log.info("设备驱动响应: {}", result);
                step.setResponseData(result);
                String failReason = agvDriver.checkDispatchResponse(target, result);
                if (failReason != null) {
                    ctx.gateway().failStep(step, "设备下发失败: " + failReason);
                    return;
                }
            } catch (Exception e) {
                ctx.gateway().failStep(step, "设备下发异常: " + e.getMessage());
                return;
            }
        } else {
            log.info("设备驱动未启用(isEnabled=false)，跳过下发，等待人工/回调");
            step.setResponseData("{\"driverEnabled\":false,\"result\":\"skipped\"}");
        }

        // 4) 注册待回调映射：batchNumber=stepId，等待设备异步回调 status=4 完成
        ctx.gateway().registerPendingCallback(cmdId, step);
    }

    @Override
    public boolean cancel(StepContext ctx) {
        TaskStep step = ctx.step();
        DeviceMoveSpec spec;
        try {
            spec = ctx.parseConfig(DeviceMoveSpec.class);
        } catch (IllegalArgumentException e) {
            log.warn("DEVICE_MOVE 取消时解析 stepConfig 失败，仍接受取消: {}", e.getMessage());
            return true;
        }
        String batchNumber = isBlank(step.getAgvCommandId()) ? step.getStepId() : step.getAgvCommandId();
        try {
            agvDriver.cancelTask(resolveInstance(spec == null ? null : spec.getDevice()), batchNumber);
        } catch (Exception e) {
            // 取消是 best-effort：设备侧取消失败不阻断 WCS 侧状态收口
            log.warn("DEVICE_MOVE 设备取消调用异常（忽略）: cmdId={}, {}", batchNumber, e.getMessage());
        }
        return true;
    }

    /** 按设备实例 key 路由到对应 RCS/设备驱动实例；未知 key 或空值回落默认实例 */
    private RcsInstance resolveInstance(String deviceKey) {
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        if (router == null) {
            return null;
        }
        if (isBlank(deviceKey)) {
            return router.defaultInstance();
        }
        RcsInstance instance = router.byKey(deviceKey);
        if (instance == null) {
            log.warn("设备实例「{}」未配置，回落默认实例", deviceKey);
            return router.defaultInstance();
        }
        return instance;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
