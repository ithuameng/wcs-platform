package com.warehouse.wcs.service.task.step;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Phase 3：下发 AGV 指令（通过 RCS/AGV HTTP 接口）。
 *
 * <p>流程：</p>
 * <ol>
 *   <li>检查 requestData 是否为空</li>
 *   <li>多 AGV 模式：注入 robotId 到请求体</li>
 *   <li>标记步骤为 EXECUTING，持久化</li>
 *   <li>通过 AgvDriver.dispatchTask() 下发到真实 RCS</li>
 *   <li>若 AgvDriver 未启用，跳过下发，记为成功</li>
 * </ol>
 *
 * <p>成功后调用方需将步骤注册到 pendingSteps 等待 RCS 异步回调。</p>
 */
@Component
public class DispatchHandler implements StepHandler {

    private static final Logger log = LoggerFactory.getLogger(DispatchHandler.class);

    private final AgvDriver agvDriver;
    private final TaskPlanStore taskPlanStore;
    private final ObjectProvider<RcsRouter> rcsRouterProvider;

    public DispatchHandler(AgvDriver agvDriver, TaskPlanStore taskPlanStore,
                           ObjectProvider<RcsRouter> rcsRouterProvider) {
        this.agvDriver = agvDriver;
        this.taskPlanStore = taskPlanStore;
        this.rcsRouterProvider = rcsRouterProvider;
    }

    /** 无目标实例时从数据库默认实例读选车模式（rcs_assign），不再读已迁移的 yml key */
    private boolean resolveRcsAssign() {
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        RcsInstance inst = router != null ? router.defaultInstance() : null;
        return inst != null && inst.isRcsAssign();
    }

    @Override
    public boolean execute(TaskStep step) {
        // 恢复路径：AGV 指令已存在，跳过下发
        if (ValidateHandler.isResume(step)) {
            return true;
        }

        // 1. 检查 requestData
        String requestData = step.getRequestData();
        if (requestData == null || requestData.isEmpty()) {
            fail(step, "requestData为空，无法下发AGV指令");
            return false;
        }

        // 2. 多 RCS：按 step 品类路由目标实例，由其 rcs-assign 决定是否注入 robotId
        //    自主分配模式：不注入 robotId（RCS 凭 robotTags 选车）；旧模式按 assignedAgvId 注入
        RcsInstance target = resolveInstance(step);
        boolean assign = target != null ? target.isRcsAssign() : resolveRcsAssign();
        String finalRequestData;
        if (assign) {
            finalRequestData = requestData;
        } else {
            finalRequestData = injectRobotId(requestData, step.getAssignedAgvId());
        }
        step.setRequestData(finalRequestData);

        // 3. 标记执行中 + 持久化
        step.setStatus(StepStatus.EXECUTING);
        String cmdId = step.getStepId();
        step.setAgvCommandId(cmdId);
        step.setAgvStatus(0);
        taskPlanStore.onStepExecuting(step);

        log.info("Phase 3 下发AGV指令: cmdId={}, agv={}, request={}", cmdId, step.getAssignedAgvId(), finalRequestData);

        // 4. 通过 AgvDriver 下发到目标实例
        if (agvDriver.isEnabled(target)) {
            try {
                // TODO RCS接收状态控制-恢复：下发前调用 RCS 的"恢复接收任务"接口（针对本步骤
                //  assignedAgvId 对应的车），解除上一次下发后设置的"暂停接收"，否则 RCS 会拒绝新任务。
                //  首次下发（该车此前未被暂停）时恢复接口应可幂等调用或按 RCS 语义忽略。
                String result = agvDriver.dispatchTask(target, finalRequestData);
                log.info("AgvDriver响应: {}", result);
                step.setResponseData(result);

                // 检查响应 code 是否为非 0
                JSONObject resp = JSONUtil.parseObj(result);
                Integer code = resp.getInt("code");
                if (code != null && code != 0) {
                    String msg = resp.getStr("msg", "AGV返回异常");
                    fail(step, msg);
                    return false;
                }
            } catch (Exception e) {
                fail(step, "AGV下发失败: " + e.getMessage());
                return false;
            }
        } else {
            log.info("AgvDriver未启用(isEnabled=false)，跳过下发，默认成功");
            step.setResponseData("{\"driverEnabled\":false,\"result\":\"skipped\"}");
        }

        // TODO RCS接收状态控制-暂停：下发成功后立即调用 RCS 的"暂停接收任务"接口（针对本车），
        //  防止 RCS 在该车空闲窗口自动触发充电/回库等后台任务导致现场异常。
        //  调用失败需告警但不阻断流程（AGV 已在执行本任务）。

        log.info("Phase 3 下发AGV指令完成 ✓");
        return true;
    }

    /**
     * 按 step 品类路由目标 RCS 实例；无路由器实现时返回 null（调用方回落全局开关）。
     */
    private RcsInstance resolveInstance(TaskStep step) {
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        if (router == null) {
            return null;
        }
        try {
            return router.resolve(step.getVehicleClass());
        } catch (Exception e) {
            log.warn("RCS 实例路由失败，回落全局开关: {}", e.getMessage());
            return null;
        }
    }

    private String injectRobotId(String requestData, String agvId) {
        if (agvId == null || agvId.isEmpty()) return requestData;
        try {
            JSONObject obj = JSONUtil.parseObj(requestData);
            obj.set("robotId", agvId);
            return obj.toString();
        } catch (Exception e) {
            log.warn("injectRobotId 解析 requestData 失败，保持原文: {}", e.getMessage());
            return requestData;
        }
    }

    private void fail(TaskStep step, String reason) {
        log.error("步骤失败: {} (AGV={})", reason, step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);
        taskPlanStore.onStepFailed(step);
    }
}
