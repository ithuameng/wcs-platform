package com.warehouse.wcs.service.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.constant.TaskStatus;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.AisleTaskCompletionCallback;
import com.warehouse.wcs.spi.TaskStatusNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务计划存储（Spring Bean）
 *
 * 双写策略：内存（ConcurrentHashMap）+ 数据库（MySQL）
 *   - 内存为主工作副本，保证执行路径高性能
 *   - 数据库为持久化层，每次任务/步骤状态变更同步写入
 *   - 启动分两阶段恢复：
 *     Phase 1 (@PostConstruct)：从 DB 恢复到 planMap，进行中步骤标记 FAILED
 *     Phase 2 (@EventListener ApplicationReadyEvent)：所有 Bean 就绪后，
 *      将恢复的任务重新提交到 AGV 队列继续执行
 */
@Component
public class TaskPlanStore implements com.warehouse.wcs.service.exception.ExceptionStepKindResolver, TaskPlanStorePort {

    private static final Logger log = LoggerFactory.getLogger(TaskPlanStore.class);

    private final TaskPlanMapper taskPlanMapper;
    private final TaskStepMapper taskStepMapper;
    private final AgvTaskQueue agvTaskQueue;

    /** 步骤种类注册表（判断 requiresVehicle；与 runtime 链路存在间接循环依赖，延迟注入） */
    @Autowired
    @Lazy
    private com.warehouse.wcs.service.task.step.StepKindRegistry stepKindRegistry;

    /** 补偿服务（@Lazy 打断循环依赖）：链式取消时接驳位遗留支架自动回迁，无 LIFO 链的取消为空操作 */
    @Autowired(required = false)
    @Lazy
    private CompensationService compensationService;

    /** 步骤执行器（非车辆步骤恢复直发；StepExecutor 与本类相互依赖，延迟注入） */
    @Autowired
    @Lazy
    private StepExecutor stepExecutor;

    /** 任务状态通知 SPI（可选依赖，WMS 对接方注入；框架自身不依赖任何外部系统） */
    private TaskStatusNotifier taskStatusNotifier;

    /** 巷道任务完成回调（可选依赖，蓄单池启用时由 OrderPoolOrchestrator 注入） */
    private AisleTaskCompletionCallback aisleTaskCompletionCallback;

    // 内存存储：key=taskNo, value=TaskPlan
    // 使用 ConcurrentHashMap 保证多线程（AGV 回调 + 监控 + 主线程）下的并发安全
    private final Map<String, TaskPlan> planMap = new ConcurrentHashMap<>();

    public TaskPlanStore(TaskPlanMapper taskPlanMapper,
                         TaskStepMapper taskStepMapper,
                         AgvTaskQueue agvTaskQueue) {
        this.taskPlanMapper = taskPlanMapper;
        this.taskStepMapper = taskStepMapper;
        this.agvTaskQueue = agvTaskQueue;
    }

    @Autowired(required = false)
    @Lazy
    public void setTaskStatusNotifier(TaskStatusNotifier notifier) {
        this.taskStatusNotifier = notifier;
    }

    @Autowired(required = false)
    @Lazy
    public void setAisleTaskCompletionCallback(AisleTaskCompletionCallback callback) {
        this.aisleTaskCompletionCallback = callback;
    }

    /** 任务状态通知：有 SPI 实现则通知，无则跳过（框架可脱离 WMS 独立运行） */
    private void notifyStatus(TaskPlan plan, String status) {
        if (taskStatusNotifier == null) {
            return;
        }
        try {
            taskStatusNotifier.notifyStatus(plan, status);
        } catch (Exception e) {
            log.warn("任务状态通知失败: taskNo={}, status={}, error={}",
                    plan.getTaskNo(), status, e.getMessage());
        }
    }

    // ==================== 启动恢复 ====================

    /**
     * Phase 1：从数据库恢复未完成的任务计划到内存 planMap。
     *
     * 恢复策略：
     *   1. CREATED 状态（未开始执行）→ 恢复到 planMap，等待 Phase 2 提交到队列
     *   2. EXECUTING 步骤：
     *      a. agvCommandId 已设置 → AGV 指令已下发，保留 EXECUTING 状态和原 cmdId，
     *         Phase 2 恢复时重新注册回调，不重复生成指令
     *      b. agvCommandId 为空 → 未下发指令（仅 CAS 锁定完成），
     *         重置为 PENDING 安全重试
     *   3. DONE / FAILED 终态 → 忽略，不恢复
     *
     * 安全重试的前提条件（由 PositionService 保证）：
     *   - 启动时 LOCKED 库位 → 恢复到 preLockState（syncStateToDb 已持久化该字段）
     *   - StepExecutor Phase 1 校验会在执行前再次验证位置状态，兜底保护
     */
    @PostConstruct
    public void recoverFromDb() {
        try {
            // 查询所有非终态任务计划（CREATED / EXECUTING / FAILED）
            // FAILED 任务也需要恢复进内存以便在监控面板展示
            // CANCELLED 为终态，不恢复
            List<TaskPlanEntity> activePlans = taskPlanMapper.selectList(
                    new LambdaQueryWrapper<TaskPlanEntity>()
                            .notIn(TaskPlanEntity::getStatus, "DONE", "CANCELLED")
                            // 确定性：固定恢复优先级，避免 DB 返回顺序影响抢占结果
                            .orderByAsc(TaskPlanEntity::getTaskNo));

            if (activePlans.isEmpty()) {
                log.info("无待恢复的任务计划");
                return;
            }

            int recoveredCount = 0;
            int dbErrorCount = 0;

            for (TaskPlanEntity planEntity : activePlans) {
                try {
                    if (recoverSinglePlan(planEntity)) {
                        recoveredCount++;
                    }
                } catch (Exception e) {
                    log.error("恢复任务 {} 失败（跳过此任务，继续恢复下一个）: {}", planEntity.getTaskNo(), e.getMessage(), e);
                    dbErrorCount++;
                }
            }

            log.info("Phase 1 任务恢复完成: 成功={}, 失败={}", recoveredCount, dbErrorCount);

        } catch (Exception e) {
            log.error("任务恢复异常，planMap 将为空，依赖 WMS 重新下发", e);
        }
    }

    private boolean recoverSinglePlan(TaskPlanEntity planEntity) {
        // 查询该任务的所有步骤（按 stepNo 升序）
        List<TaskStepEntity> stepEntities = taskStepMapper.selectList(
                new LambdaQueryWrapper<TaskStepEntity>()
                        .eq(TaskStepEntity::getTaskNo, planEntity.getTaskNo())
                        .orderByAsc(TaskStepEntity::getStepNo));

        TaskPlan plan = new TaskPlan(planEntity.getTaskNo());
        plan.setChainNo(planEntity.getChainNo());
        plan.setTaskType(planEntity.getTaskType());
        plan.setFromCode(planEntity.getFromCode());
        plan.setToCode(planEntity.getToCode());
        plan.setSource(planEntity.getSource() != null
                ? TaskSource.valueOf(planEntity.getSource()) : null);

        // 如果是 FAILED 任务，仅加载供展示，不恢复执行
        boolean alreadyFailed = "FAILED".equals(planEntity.getStatus());

        int maxCompletedStepNo = 0;   // 最后一个成功完成的步骤号
        int retriedCount = 0;         // 被重置为 PENDING 的中断步骤数
        int failedStepNo = 0;         // FAILED 任务的失败步骤号

        for (TaskStepEntity se : stepEntities) {
            TaskStep step = rebuildStepFromEntity(se);

            if (alreadyFailed) {
                // FAILED 任务：保持所有步骤原样，不做任何恢复处理
                if ("DONE".equals(se.getStatus())) {
                    maxCompletedStepNo = step.getStepNo();
                } else if ("FAILED".equals(se.getStatus())) {
                    failedStepNo = step.getStepNo();
                }
            } else if ("EXECUTING".equals(se.getStatus())) {
                if (se.getAgvCommandId() != null && !se.getAgvCommandId().isEmpty()) {
                    // AGV 指令已下发 → 保留 EXECUTING 状态和原 cmdId，无需重新下发
                    log.info("步骤 {} AGV指令已下发(cmdId={})，保留执行中状态", se.getStepId(), se.getAgvCommandId());
                } else {
                    // 未下发 AGV 指令（仅 CAS 锁定完成）→ 安全重置 PENDING 重试
                    step.setStatus(StepStatus.PENDING);
                    step.setAgvCommandId(null);
                    retriedCount++;
                    se.setStatus("PENDING");
                    se.setAgvCommandId(null);
                    taskStepMapper.updateById(se);
                    log.info("步骤 {} 重置为 PENDING（未下发AGV指令，可安全重试）", se.getStepId());
                }
            } else if ("DONE".equals(se.getStatus())) {
                maxCompletedStepNo = step.getStepNo();
            }

            plan.addStep(step);
        }

        // 恢复到执行中断点：取"首个未妥善落定的步骤"作为待执行指针。
        // 串行场景等价于 maxCompletedStepNo（完成步骤恒为前缀）；
        // 并行汇聚场景下不会跳过尚未完成的分支（maxCompletedStepNo 会落在组内更深的位置）。
        int nextIndex = 0;
        List<TaskStep> allSteps = plan.getAllSteps();
        for (int i = 0; i < allSteps.size(); i++) {
            if (TaskPlan.isSettled(allSteps.get(i).getStatus())) {
                nextIndex = i + 1;
            } else {
                break;
            }
        }
        plan.advancePastStep(nextIndex);
        planMap.put(plan.getTaskNo(), plan);

        // FAILED 任务：保持 FAILED 状态，仅用于展示
        if (alreadyFailed) {
            log.info("失败任务 {} 已加载供展示，失败步骤 #{}, 进度={}/{}",
                    planEntity.getTaskNo(), failedStepNo, maxCompletedStepNo, plan.getTotalSteps());
            return false;
        }

        // 更新计划状态为 CREATED（表示尚未完成）
        planEntity.setStatus("CREATED");
        taskPlanMapper.updateById(planEntity);

        TaskStep currentStep = plan.getCurrentStep();
        if (currentStep != null) {
            log.info("任务 {} 恢复成功，待提交步骤 #{}, 进度={}/{}{}",
                    planEntity.getTaskNo(), currentStep.getStepNo(),
                    maxCompletedStepNo, plan.getTotalSteps(),
                    retriedCount > 0 ? ", 重置步骤=" + retriedCount + "个" : "");
            return true;
        } else {
            // 所有步骤已完成，标记计划为 DONE
            planEntity.setStatus("DONE");
            taskPlanMapper.updateById(planEntity);
            log.info("任务 {} 所有步骤已全部完成，标记为 DONE", planEntity.getTaskNo());
            return false;
        }
    }

    /**
     * Phase 2：所有 Bean 就绪后，将恢复的任务重新提交到 AGV 队列继续执行。
     *
     * 使用 ApplicationReadyEvent 而非 @PostConstruct 的原因：
     * StepExecutor 需要在 @PostConstruct 中向 AgvTaskQueue 注册回调，
     * 但 TaskPlanStore 和 StepExecutor 存在相互注入关系，@DependsOn 会导致循环依赖。
     * ApplicationReadyEvent 在所有 Bean 完全初始化后才触发，保证回调已注册。
     *
     * 许可恢复策略：
     * EXECUTING 任务（AGV 物理执行中）和 PENDING 任务（等待下发）都必须预占许可。
     * 否则新 WMS 任务会在恢复期间抢占许可，导致一台 AGV 同时收到两条指令。
     * 补空架任务不限流，不预占许可。
     */
    /**
     * 计划只读快照（门禁重扫线程用；外部不要直接访问 planMap）。
     */
    public List<TaskPlan> snapshotPlans() {
        return new ArrayList<>(planMap.values());
    }

    /**
     * 按 stepId 查内存中的步骤（看门狗拿 DB 超时行后需要回写内存对象）。
     *
     * @return 不在内存计划中的返回 null（历史残留步骤）
     */
    public TaskStep findStep(String stepId) {
        if (stepId == null || stepId.trim().isEmpty()) {
            return null;
        }
        for (TaskPlan plan : planMap.values()) {
            for (TaskStep step : plan.getAllSteps()) {
                if (stepId.equals(step.getStepId())) {
                    return step;
                }
            }
        }
        return null;
    }

    /**
     * 异常单步骤类型解析（{@link com.warehouse.wcs.service.exception.ExceptionStepKindResolver}）：
     * stepId → StepKind.name()，供异常中心按步骤类型过滤处置动作
     * （落位/归位等搬运营救动作只对 VEHICLE_MOVE 有意义）。查不到返回 null。
     */
    @Override
    public String kindOf(String stepId) {
        TaskStep step = findStep(stepId);
        return step != null && step.getKind() != null ? step.getKind().name() : null;
    }

    @Order(0)
    @EventListener(ApplicationReadyEvent.class)
    public void resumeExecution() {
        // ===== Phase 2a: 先提交 EXECUTING 任务（已有 AGV 指令，抢占忙闲标记） =====
        // CRITICAL: EXECUTING 必须优先提交，否则 PENDING 任务可能先抢占 AGV 忙闲标记，
        // 导致一台 AGV 同时接收到恢复重发的指令和新编排的指令。
        // S3：非车辆步骤（SIGNAL_WAIT/SIGNAL_WRITE）不进 AGV 队列——EXECUTING 的等待/写入步骤
        // 由 StepExecutor.rehydrateExecutingSteps(@Order(2)) 经 runtime.rehydrate 幂等恢复，
        // 此处跳过，避免 vehicleClass=null 被队列拒绝。
        int resumedCount = 0;
        // 确定性：按 taskNo 排序，避免 ConcurrentHashMap 迭代序影响恢复优先级
        for (TaskPlan plan : sortedPlans()) {
            // 并行汇聚：一个计划可能有多个就绪步骤（各分支头），需逐个处理
            for (TaskStep currentStep : plan.getReadySteps()) {
                if (!currentStep.getStatus().isExecuting()) continue;

                try {
                    if (isNonVehicleStep(currentStep)) {
                        log.info("Phase 2a 恢复: 任务 {} 步骤 #{} 非车辆步骤({})，由 runtime rehydrate 恢复",
                                plan.getTaskNo(), currentStep.getStepNo(), stepLabel(currentStep));
                        continue;
                    }
                    agvTaskQueue.submit(currentStep.getVehicleClass(), currentStep);
                    resumedCount++;
                    log.info("Phase 2a 恢复执行: 任务 {} 步骤 #{} → {} 队列 (已有AGV指令, cmdId={})",
                            plan.getTaskNo(), currentStep.getStepNo(),
                            stepLabel(currentStep), currentStep.getAgvCommandId());
                } catch (Exception e) {
                    log.error("恢复提交失败(EXECUTING): 任务 {} 步骤 #{}", plan.getTaskNo(), currentStep.getStepNo(), e);
                }
            }
        }

        // ===== Phase 2b: 再提交 PENDING 任务（入队等待，AGV 空闲后依次执行） =====
        int submittedCount = 0;
        for (TaskPlan plan : sortedPlans()) {
            for (TaskStep currentStep : plan.getReadySteps()) {
                if (!currentStep.getStatus().isPending()) continue;

                try {
                    if (isNonVehicleStep(currentStep)) {
                        // S3：非车辆步骤不进 AGV 队列（vehicleClass=null 会被队列拒绝），直接进入执行器
                        log.info("Phase 2b 恢复执行: 任务 {} 步骤 #{} → 直接执行(非车辆步骤 {})",
                                plan.getTaskNo(), currentStep.getStepNo(), stepLabel(currentStep));
                        stepExecutor.executeStep(currentStep);
                    } else {
                        agvTaskQueue.submit(currentStep.getVehicleClass(), currentStep);
                        log.info("Phase 2b 恢复执行: 任务 {} 步骤 #{} → {} 队列",
                                plan.getTaskNo(), currentStep.getStepNo(), stepLabel(currentStep));
                    }
                    submittedCount++;
                } catch (Exception e) {
                    log.error("恢复提交失败(PENDING): 任务 {} 步骤 #{}", plan.getTaskNo(), currentStep.getStepNo(), e);
                }
            }
        }

        if (submittedCount + resumedCount > 0) {
            log.info("Phase 2 执行恢复完成: 恢复执行={}, 新提交={}", resumedCount, submittedCount);
        }
    }

    /** 是否非车辆步骤（SIGNAL_WAIT/SIGNAL_WRITE 等不占车的 kind；种类未注册时按车辆步骤处理） */
    private boolean isNonVehicleStep(TaskStep step) {
        com.warehouse.wcs.service.task.step.StepKindDescriptor desc =
                stepKindRegistry.descriptor(step.getKind());
        return desc != null && !desc.requiresVehicle();
    }

    /** 步骤标签（日志用）：非车辆步骤用 kind 描述，车辆步骤用品类描述，容忍 null（修复非车辆步骤 NPE） */
    private String stepLabel(TaskStep step) {
        if (step.getKind() != null && step.getKind() != StepKind.VEHICLE_MOVE) {
            return step.getKind().getDesc();
        }
        return step.getStepType() != null ? step.getStepType().getDesc() : StepKind.VEHICLE_MOVE.getDesc();
    }

    // ==================== 任务计划 CRUD ====================

    /** 保存任务计划（内存 + 数据库双写），返回 true 表示成功 */
    @Transactional(rollbackFor = Exception.class)
    public boolean savePlan(TaskPlan plan) {
        if (plan == null) {
            log.error("拒绝保存：plan 为 null");
            return false;
        }

        // 1. 先写入内存（保证后续 getPlan 立即可用）
        planMap.put(plan.getTaskNo(), plan);
        log.info("保存任务计划(内存): {}", plan);

        // 2. 持久化到数据库（失败则回滚内存并返回 false）
        try {
            persistPlan(plan);
            // 通知任务状态 SPI：任务已创建
            notifyStatus(plan, "CREATED");
            return true;
        } catch (Exception e) {
            log.error("任务计划持久化失败 taskNo={}，回滚内存", plan.getTaskNo(), e);
            planMap.remove(plan.getTaskNo());
            // 异常在事务内被吞掉，若不标记回滚 Spring 仍会提交半截计划（任务单 + 前 N 步），
            // 造成"创建失败但库里有 CREATED 计划"的脏数据（重启后还会被恢复执行）
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            }
            return false;
        }
    }

    /**
     * 检查任务号是否已存在（先内存后数据库）
     * 内存查不到时兜底查 DB，防止重启后旧任务号残留导致位置锁浪费。
     */
    public boolean exists(String taskNo) {
        if (planMap.containsKey(taskNo)) {
            return true;
        }
        // 内存中不存在，查数据库兜底
        try {
            return taskPlanMapper.selectCount(
                    new LambdaQueryWrapper<TaskPlanEntity>()
                            .eq(TaskPlanEntity::getTaskNo, taskNo)) > 0;
        } catch (Exception e) {
            log.warn("DB查重失败 taskNo={}, 按不存在处理", taskNo, e);
            return false;
        }
    }

    /** 根据任务单号获取任务计划 */
    public TaskPlan getPlan(String taskNo) {
        return planMap.get(taskNo);
    }

    /** 获取所有任务计划 */
    public Collection<TaskPlan> getAllPlans() {
        return sortedPlans();
    }

    /** 稳定顺序快照：ConcurrentHashMap 迭代序不确定，恢复/巡检一律走这里 */
    private List<TaskPlan> sortedPlans() {
        List<TaskPlan> plans = new ArrayList<>(planMap.values());
        plans.sort(Comparator.comparing(TaskPlan::getTaskNo,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return plans;
    }

    /**
     * 根据 stepId 在所有任务计划中查找对应的 TaskStep。
     * 遍历 planMap 找到匹配的步骤。
     *
     * @param stepId 步骤唯一ID（即 batchNumber）
     * @return 匹配的 TaskStep，或 null
     */
    public TaskStep findStepByStepId(String stepId) {
        if (stepId == null) return null;
        for (TaskPlan plan : planMap.values()) {
            for (TaskStep step : plan.getAllSteps()) {
                if (stepId.equals(step.getStepId())) {
                    return step;
                }
            }
        }
        return null;
    }

    /** 清除所有任务计划（内存 + 数据库） */
    public void clearAll() {
        int count = planMap.size();
        planMap.clear();
        try {
            taskStepMapper.delete(null);   // 清空步骤表
            taskPlanMapper.delete(null);   // 清空计划表
        } catch (Exception e) {
            log.error("清空数据库任务表失败", e);
        }
        log.info("已清除 {} 个任务计划（内存 + 数据库）", count);
    }

    /**
     * 取消指定任务计划（内存移除 + 数据库标记 CANCELLED）。
     * 调用此方法前，应已完成仓位回滚和 AGV 队列清理。
     *
     * @param taskNo 任务单号
     */
    public void cancelPlan(String taskNo) {
        TaskPlan plan = planMap.remove(taskNo);
        if (plan == null) {
            log.warn("取消任务失败: 任务不存在 {}", taskNo);
            return;
        }

        try {
            // 标记计划为 CANCELLED
            TaskPlanEntity planEntity = new TaskPlanEntity();
            planEntity.setStatus("CANCELLED");
            taskPlanMapper.update(planEntity,
                    new LambdaUpdateWrapper<TaskPlanEntity>()
                            .eq(TaskPlanEntity::getTaskNo, taskNo));

            // 标记所有非 DONE 步骤为 CANCELLED
            for (TaskStep step : plan.getAllSteps()) {
                if (!step.getStatus().isDone()) {
                    TaskStepEntity stepEntity = new TaskStepEntity();
                    stepEntity.setStatus("CANCELLED");
                    stepEntity.setFailReason("任务已取消");
                    taskStepMapper.update(stepEntity,
                            new LambdaUpdateWrapper<TaskStepEntity>()
                                    .eq(TaskStepEntity::getStepId, step.getStepId()));
                }
            }
            log.info("任务计划已取消: taskNo={}, 类型={}, 总步骤={}",
                    taskNo, plan.getTaskType(), plan.getTotalSteps());

            // LIFO 链式取消补偿（P3-2）：接驳位上遗留的支架自动生成回迁补偿。
            // 非 LIFO 计划推导结果为空，天然空操作；发起失败只告警，不阻断取消流程。
            if (compensationService != null) {
                try {
                    int compensated = compensationService.compensateChainCancellation(plan);
                    if (compensated > 0) {
                        log.warn("链式取消补偿已发起: taskNo={}, 接驳位回迁补偿={} 个", taskNo, compensated);
                    }
                } catch (Exception e) {
                    log.warn("链式取消补偿发起失败（需人工处理接驳位遗留支架）: taskNo={}", taskNo, e);
                }
            }

            // 通知任务状态 SPI：任务已取消
            notifyStatus(plan, "CANCELLED");

            // 通知蓄单池编排器：该任务已取消（不算成功完成）
            if (aisleTaskCompletionCallback != null) {
                String aisleCode = null;
                if (plan.getAllSteps() != null && !plan.getAllSteps().isEmpty()) {
                    aisleCode = plan.getAllSteps().get(0).getStorageAisleCode();
                }
                try {
                    final String ac = aisleCode;
                    aisleTaskCompletionCallback.onTaskFinished(taskNo, ac, false);
                } catch (Exception ex) {
                    log.warn("巷道任务取消回调异常: taskNo={}", taskNo, ex);
                }
            }
        } catch (Exception e) {
            log.error("取消任务持久化失败: taskNo={}，回滚内存", taskNo, e);
            planMap.put(taskNo, plan);  // DB 失败回滚内存
        }
    }

    // ==================== 步骤状态持久化 ====================

    /**
     * 步骤进入执行中状态时调用（Phase 3）
     * 由 StepExecutor 在设置 EXECUTING 后调用
     */
    public void onStepExecuting(TaskStep step) {
        try {
            updateStepInDb(step);
            updatePlanStatusInDb(step.getTaskNo(), "EXECUTING");
            log.debug("步骤持久化(EXECUTING): stepId={}", step.getStepId());
            // 通知任务状态 SPI：任务开始执行
            TaskPlan plan = planMap.get(step.getTaskNo());
            if (plan != null) {
                notifyStatus(plan, "EXECUTING");
            }
        } catch (Exception e) {
            log.error("步骤状态持久化失败(EXECUTING): stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 步骤完成时调用（Phase 5）
     * 由 StepExecutor 在设置 DONE 后调用
     *
     * 注意：此时 plan.advancePastStep() / onStepCompleted() 尚未被调用，currentStepIndex 仍指向
     *       当前步骤的索引（而非下一步），因此 hasNextStep() 会返回错误结果。
     *       改为按"计划是否全部妥善落定"判断（兼容串行与并行汇聚两种图）。
     */
    public void onStepDone(TaskStep step) {
        try {
            updateStepInDb(step);

            // 计划内所有步骤均妥善落定（DONE/CANCELLED/COMPENSATED）才算任务完成；
            // 串行场景等价于旧的 stepNo >= totalSteps（完成步骤恒为前缀）。
            TaskPlan plan = planMap.get(step.getTaskNo());
            if (plan != null && plan.isCompleted()) {
                updatePlanStatusInDb(step.getTaskNo(), "DONE");
                // 通知任务状态 SPI：任务已完成
                notifyStatus(plan, "DONE");
                // 通知蓄单池编排器：该巷道的一个任务全部完成
                if (aisleTaskCompletionCallback != null) {
                    try {
                        aisleTaskCompletionCallback.onTaskFinished(
                                step.getTaskNo(), step.getStorageAisleCode(), true);
                    } catch (Exception ex) {
                        log.warn("巷道任务完成回调异常: taskNo={}", step.getTaskNo(), ex);
                    }
                }
            }
            log.debug("步骤持久化(DONE): stepId={}", step.getStepId());
        } catch (Exception e) {
            log.error("步骤状态持久化失败(DONE): stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 步骤失败时调用
     * 由 StepExecutor 在设置 FAILED 后调用
     */
    public void onStepFailed(TaskStep step) {
        onStepFailed(step, true);
    }

    /**
     * 步骤失败时调用（可控是否回传 WMS）。
     *
     * <p>补偿流程接管时传 {@code notifyWms=false}：先落库置 FAILED，但把对外回传推迟到
     * 补偿有结果之后，避免 WMS 先收到 FAILED、随后又收到一次状态。</p>
     */
    public void onStepFailed(TaskStep step, boolean notifyWms) {
        try {
            updateStepInDb(step);
            updatePlanStatusInDb(step.getTaskNo(), "FAILED");
            log.debug("步骤持久化(FAILED): stepId={}, notifyWms={}", step.getStepId(), notifyWms);
            if (notifyWms) {
                // 通知任务状态 SPI：任务执行失败
                TaskPlan plan = planMap.get(step.getTaskNo());
                if (plan != null) {
                    notifyStatus(plan, "FAILED");
                }
            }
        } catch (Exception e) {
            log.error("步骤状态持久化失败(FAILED): stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 步骤补偿完成时调用（status=COMPENSATED）。
     *
     * <p>计划状态保持 FAILED 不变（对外语义：这次搬运没成功）。此时才补发一次 FAILED 回传，
     * 让 WMS 拿到补偿后的最终货位信息。COMPENSATED 不进入对外契约。</p>
     */
    public void onStepCompensated(TaskStep step) {
        try {
            updateStepInDb(step);
            log.debug("步骤持久化(COMPENSATED): stepId={}", step.getStepId());
            TaskPlan plan = planMap.get(step.getTaskNo());
            if (plan != null) {
                notifyStatus(plan, "FAILED");
            }
        } catch (Exception e) {
            log.error("步骤状态持久化失败(COMPENSATED): stepId={}", step.getStepId(), e);
        } finally {
            // 补偿完成即任务收尾：必须释放蓄单编排器中的活跃任务占位，
            // 否则 getActiveTaskCount() 恒大于 0，蓄单池会一直停留在"编排中"且该巷道无法退出活跃集合。
            // 放在 finally 中，即使步骤落库失败也要释放，避免池状态永久卡死。
            if (aisleTaskCompletionCallback != null) {
                try {
                    aisleTaskCompletionCallback.onTaskFinished(
                            step.getTaskNo(), step.getStorageAisleCode(), false);
                } catch (Exception ex) {
                    log.warn("巷道任务补偿完成回调异常: taskNo={}", step.getTaskNo(), ex);
                }
            }
        }
    }

    /**
     * 步骤被取消时调用（仅持久化，不触发WMS回调）。
     * 由 StepExecutor.cancelExecutingStep() 调用，
     * 取消流程的WMS回调统一由 cancelPlan() 中的 CANCELLED 状态触发。
     */
    public void onStepCancelled(TaskStep step) {
        try {
            updateStepInDb(step);
            log.debug("步骤持久化(CANCELLED): stepId={}", step.getStepId());
        } catch (Exception e) {
            log.error("步骤状态持久化失败(CANCELLED): stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 步骤被派单门禁阻塞时调用（status=BLOCKED）。
     *
     * <p>不改变计划状态、不通知 WMS：这一步还什么都没做，对外不应出现任何状态。
     * 门禁条件恢复后由重扫线程放行回 PENDING 重新投递。</p>
     */
    public void onStepBlocked(TaskStep step) {
        try {
            updateStepInDb(step);
            log.debug("步骤持久化(BLOCKED): stepId={}", step.getStepId());
        } catch (Exception e) {
            log.error("步骤状态持久化失败(BLOCKED): stepId={}", step.getStepId(), e);
        }
    }

    /** 步骤由 BLOCKED 放行为 PENDING 时调用（仅持久化） */
    public void onStepUnblocked(TaskStep step) {
        try {
            updateStepInDb(step);
            log.info("步骤解除阻塞回到PENDING: stepId={}, taskNo={}", step.getStepId(), step.getTaskNo());
        } catch (Exception e) {
            log.error("步骤解除阻塞持久化失败: stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 步骤被运行期分支跳过时调用（S5：仅持久化，不通知 WMS、不改计划状态）。
     * 跳过步骤未产生任何物理动作，对外不应出现失败/完成状态。
     */
    public void onStepSkipped(TaskStep step) {
        try {
            updateStepInDb(step);
            log.info("步骤持久化(SKIPPED): stepId={}, taskNo={} #{}",
                    step.getStepId(), step.getTaskNo(), step.getStepNo());
        } catch (Exception e) {
            log.error("步骤持久化失败(SKIPPED): stepId={}, taskNo={}", step.getStepId(), step.getTaskNo(), e);
        }
    }

    /**
     * 步骤挂起时调用（status=SUSPENDED）。
     *
     * <p>与看门狗的超时挂起同一语义：不失败、不取消、不回传 WMS——
     * 步骤尚未产生对外结果，只是"暂时推进不了、等人工/外部事件"。
     * 挂起步骤不阻塞完成出口（回调迟到/人工放行仍可推到 DONE）。</p>
     */
    public void onStepSuspended(TaskStep step) {
        try {
            updateStepInDb(step);
            log.info("步骤持久化(SUSPENDED): stepId={}, taskNo={} #{}",
                    step.getStepId(), step.getTaskNo(), step.getStepNo());
        } catch (Exception e) {
            log.error("步骤状态持久化失败(SUSPENDED): stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 替换步骤 ID：删除旧 DB 记录，插入新记录（stepId 已变更）。
     * 由 StepExecutor.retryFailedStep() 调用
     */
    public void replaceStepId(TaskStep step, String oldStepId) {
        try {
            taskStepMapper.delete(
                    new LambdaQueryWrapper<TaskStepEntity>()
                            .eq(TaskStepEntity::getStepId, oldStepId));
            taskStepMapper.insert(toStepEntity(step));
            log.info("步骤ID替换: {} → {}", oldStepId, step.getStepId());
        } catch (Exception e) {
            log.error("步骤ID替换失败: oldStepId={}, newStepId={}", oldStepId, step.getStepId(), e);
        }
    }

    /**
     * 步骤重试时调用：重置为 PENDING 并持久化
     * 由 StepExecutor.retryFailedStep() 调用
     */
    public void onStepResetToPending(TaskStep step) {
        try {
            updateStepInDb(step);
            updatePlanStatusInDb(step.getTaskNo(), "CREATED");
            log.info("步骤重试重置为PENDING: stepId={}", step.getStepId());
        } catch (Exception e) {
            log.error("步骤重试持久化失败: stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 同步 plan.currentStepIndex 到数据库（每步完成后调用）。
     * 确保 DB 中的进度信息与内存一致，运维和恢复时可准确判断进度。
     */
    public void updatePlanCurrentStepIndex(String taskNo, int stepIndex) {
        try {
            TaskPlanEntity entity = new TaskPlanEntity();
            entity.setCurrentStepIndex(stepIndex);
            taskPlanMapper.update(entity,
                    new LambdaUpdateWrapper<TaskPlanEntity>()
                            .eq(TaskPlanEntity::getTaskNo, taskNo));
        } catch (Exception e) {
            log.error("同步currentStepIndex到DB失败: taskNo={}, stepIndex={}", taskNo, stepIndex, e);
        }
    }

    /**
     * 持久化步骤的 agvStatus（RCS 中间状态回调时调用）。
     * 防止崩溃后 agvStatus 丢失，恢复时能准确获知 AGV 状态。
     */
    public void onStepAgvStatusUpdate(TaskStep step) {
        try {
            updateStepInDb(step);
        } catch (Exception e) {
            log.error("步骤agvStatus持久化失败: stepId={}", step.getStepId(), e);
        }
    }

    /**
     * 持久化步骤的 palletCode（取货完成时调用）
     * 确保重启后托盘码不会丢失
     */
    public void persistStepPalletCode(TaskStep step) {
        try {
            updateStepInDb(step);
            log.debug("palletCode持久化: stepId={}, pallet={}", step.getStepId(), step.getPalletCode());
        } catch (Exception e) {
            log.error("palletCode持久化失败: stepId={}", step.getStepId(), e);
        }
    }

    /** 持久化取货完成标记到 DB（用于重启后恢复 fromReleasedSteps） */
    public void persistPickupCompleted(TaskStep step) {
        try {
            TaskStepEntity entity = new TaskStepEntity();
            entity.setPickupCompleted(1);
            taskStepMapper.update(entity,
                    new LambdaUpdateWrapper<TaskStepEntity>()
                            .eq(TaskStepEntity::getStepId, step.getStepId()));
            log.debug("取货完成标记持久化: stepId={}", step.getStepId());
        } catch (Exception e) {
            log.error("取货完成标记持久化失败: stepId={}", step.getStepId(), e);
        }
    }

    // ==================== 统计 ====================

    /** 统计当前活跃任务数（非 DONE 的任务计划） */
    public int countActivePlans() {
        int count = 0;
        for (TaskPlan plan : planMap.values()) {
            TaskStep currentStep = plan.getCurrentStep();
            if (currentStep != null && !currentStep.getStatus().isDone()) {
                count++;
            }
        }
        return count;
    }

    /** 统计当前执行中的补空架任务数（用于防止重复下发）。
     *  <p>
     *  同时检查内存 planMap 和数据库 t_task_plan 表，
     *  防止重启后内存中未恢复的任务导致自动补空架重复生成相同任务。
     *  </p>
     */
    public int countReplenishInFlight() {
        int count = 0;
        for (TaskPlan plan : planMap.values()) {
            if ("跨区补空架".equals(plan.getTaskType())) {
                TaskStep currentStep = plan.getCurrentStep();
                if (currentStep != null && !currentStep.getStatus().isDone()) {
                    count++;
                }
            }
        }
        // 同时查询数据库中未被恢复到内存的补空架任务（如步骤已 DONE 但计划未终态，或恢复失败的）
        try {
            long dbCount = taskPlanMapper.selectCount(
                    new LambdaQueryWrapper<TaskPlanEntity>()
                            .eq(TaskPlanEntity::getTaskType, "跨区补空架")
                            .notIn(TaskPlanEntity::getStatus, TaskStatus.terminalNames()));
            count = Math.max(count, (int) dbCount);
        } catch (Exception e) {
            log.warn("查询数据库补空架任务数失败: {}", e.getMessage());
        }
        return count;
    }

    // ==================== 调试 ====================

    /** 打印所有任务计划（调试用） */
    public void printAllPlans() {
        StringBuilder sb = new StringBuilder("\n========== 任务计划列表 ==========\n");
        for (TaskPlan plan : planMap.values()) {
            sb.append(plan).append("\n");
            for (TaskStep step : plan.getAllSteps()) {
                sb.append("  -> ").append(step).append("\n");
            }
        }
        sb.append("=================================\n");
        log.info(sb.toString());
    }

    // ==================== 内部方法：对象转换 ====================

    private void persistPlan(TaskPlan plan) {
        // 插入计划
        TaskPlanEntity planEntity = toPlanEntity(plan);
        taskPlanMapper.insert(planEntity);

        // 批量插入步骤
        for (TaskStep step : plan.getAllSteps()) {
            TaskStepEntity stepEntity = toStepEntity(step);
            taskStepMapper.insert(stepEntity);
        }
        log.info("任务计划持久化成功: taskNo={}, steps={}", plan.getTaskNo(), plan.getTotalSteps());
    }

    private void updateStepInDb(TaskStep step) {
        TaskStepEntity entity = toStepEntity(step);
        taskStepMapper.update(entity,
                new LambdaUpdateWrapper<TaskStepEntity>()
                        .eq(TaskStepEntity::getStepId, step.getStepId()));
    }

    private void updatePlanStatusInDb(String taskNo, String status) {
        TaskPlanEntity entity = new TaskPlanEntity();
        entity.setStatus(status);
        taskPlanMapper.update(entity,
                new LambdaUpdateWrapper<TaskPlanEntity>()
                        .eq(TaskPlanEntity::getTaskNo, taskNo));
    }

    /**
     * 从 DB 实体重建 TaskStep 领域对象
     */
    private TaskStep rebuildStepFromEntity(TaskStepEntity se) {
        // S0 容错解析：step_kind 缺列/脏值回退默认 VEHICLE_MOVE；
        // step_type 列语义收窄为车辆品类（vehicleClass），存量数据两者等价
        StepKind kind = parseStepKind(se.getStepKind(), se.getStepId());
        PositionState expectFrom = se.getExpectFromState() != null
                ? PositionState.valueOf(se.getExpectFromState()) : null;
        PositionState expectTo = se.getExpectToState() != null
                ? PositionState.valueOf(se.getExpectToState()) : null;
        PositionState afterFrom = se.getAfterFromState() != null
                ? PositionState.valueOf(se.getAfterFromState()) : null;
        PositionState afterTo = se.getAfterToState() != null
                ? PositionState.valueOf(se.getAfterToState()) : null;

        TaskStep step = new TaskStep(
                se.getStepId(),          // 使用持久化的 stepId
                se.getTaskNo(),
                se.getStepNo(),
                kind,
                se.getStepType(),
                se.getStepConfig(),
                se.getFromPosition(),
                se.getToPosition(),
                expectFrom,
                expectTo,
                afterFrom,
                afterTo,
                se.getRequestData(),
                se.getResponseData(),
                se.getAgvStatus(),
                se.getStorageAisleCode());

        // 恢复可变字段
        if (se.getAgvCommandId() != null) {
            step.setAgvCommandId(se.getAgvCommandId());
        }
        step.setStatus(StepStatus.valueOf(se.getStatus()));
        step.setFailReason(se.getFailReason());
        step.setAssignedAgvId(se.getAssignedAgvId());
        step.setPalletCode(se.getPalletCode());
        step.setMaxHeight(se.getMaxHeight());
        // 恢复 LIFO 链字段
        step.setChainNo(se.getChainNo());
        step.setSeqNo(se.getSeqNo());
        step.setStepRole(se.getStepRole());
        // 恢复并行汇聚元数据
        if (se.getParallelGroup() != null && !se.getParallelGroup().isEmpty()) {
            step.setParallelGroup(se.getParallelGroup());
            step.setBranchNo(se.getBranchNo() != null ? se.getBranchNo() : 0);
        }
        // 恢复取货完成标记
        if (se.getPickupCompleted() != null && se.getPickupCompleted() == 1) {
            step.setPickupCompleted(true);
        }

        return step;
    }

    /** step_kind 容错解析：缺列/脏值回退 VEHICLE_MOVE，避免历史数据或枚举演进导致重启恢复失败 */
    private static StepKind parseStepKind(String value, String stepId) {
        if (value == null || value.isEmpty()) {
            return StepKind.VEHICLE_MOVE;
        }
        // 枚举更名兼容：SIGNAL_WRITE 前身为 PLC_WRITE，存量 DB 行（未迁移的历史步骤）仍存旧值
        if ("PLC_WRITE".equals(value)) {
            return StepKind.SIGNAL_WRITE;
        }
        try {
            return StepKind.valueOf(value);
        } catch (IllegalArgumentException e) {
            log.warn("未知 step_kind={}，回退 VEHICLE_MOVE: stepId={}", value, stepId);
            return StepKind.VEHICLE_MOVE;
        }
    }

    private TaskPlanEntity toPlanEntity(TaskPlan plan) {
        TaskPlanEntity entity = new TaskPlanEntity();
        entity.setTaskNo(plan.getTaskNo());
        entity.setChainNo(plan.getChainNo());
        entity.setTaskType(plan.getTaskType());
        entity.setCurrentStepIndex(plan.getCurrentStepIndex());
        entity.setTotalSteps(plan.getTotalSteps());
        entity.setStatus("CREATED");
        entity.setFromCode(plan.getFromCode());
        entity.setToCode(plan.getToCode());
        entity.setSource(plan.getSource() != null ? plan.getSource().name() : null);
        return entity;
    }

    private TaskStepEntity toStepEntity(TaskStep step) {
        TaskStepEntity entity = new TaskStepEntity();
        entity.setStepId(step.getStepId());
        entity.setTaskNo(step.getTaskNo());
        entity.setStepNo(step.getStepNo());
        // vehicleClass 为主存储；step_type 列语义收窄为车辆品类（S0 存量路径两者等值）
        entity.setStepType(step.getVehicleClass() != null ? step.getVehicleClass()
                : (step.getStepType() != null ? step.getStepType().name() : null));
        entity.setStepKind(step.getKind() != null ? step.getKind().name() : StepKind.VEHICLE_MOVE.name());
        entity.setStepConfig(step.getStepConfig());
        entity.setFromPosition(step.getFromPosition());
        entity.setToPosition(step.getToPosition());
        entity.setExpectFromState(step.getExpectFromState() != null ? step.getExpectFromState().name() : null);
        entity.setExpectToState(step.getExpectToState() != null ? step.getExpectToState().name() : null);
        entity.setAfterFromState(step.getAfterFromState() != null ? step.getAfterFromState().name() : null);
        entity.setAfterToState(step.getAfterToState() != null ? step.getAfterToState().name() : null);
        entity.setAgvCommandId(step.getAgvCommandId());
        entity.setStatus(step.getStatus().name());
        entity.setFailReason(step.getFailReason());
        entity.setRequestData(step.getRequestData());
        entity.setResponseData(step.getResponseData());
        entity.setAssignedAgvId(step.getAssignedAgvId());
        entity.setAgvStatus(step.getAgvStatus());
        entity.setPalletCode(step.getPalletCode());
        entity.setPickupCompleted(step.isPickupCompleted() ? 1 : 0);
        entity.setStorageAisleCode(step.getStorageAisleCode());
        entity.setMaxHeight(step.getMaxHeight());
        entity.setParallelGroup(step.getParallelGroup());
        entity.setBranchNo(step.isParallel() ? step.getBranchNo() : null);
        entity.setChainNo(step.getChainNo());
        entity.setSeqNo(step.getSeqNo());
        entity.setStepRole(step.getStepRole());
        return entity;
    }
}
