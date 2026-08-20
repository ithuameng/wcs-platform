package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.OrchestrationTraceRecord;
import com.warehouse.wcs.model.TaskStep;

import java.util.List;

/**
 * 编排服务门面（框架对外的唯一入口）
 *
 * <p>将任务编排（TaskOrchestrator）、计划存储（TaskPlanStore）、步骤执行（StepExecutor）、
 * 追踪（OrchestrationTraceStore）组合为统一 API。业务方只需依赖本接口即可完成
 * WCS 核心调度，无需了解内部 5 阶段执行链 / 策略链细节。</p>
 */
public interface OrchestrationService {

    // ==================== 任务编排（构建任务计划） ====================

    /** 入库：缓冲区 → 库位 */
    TaskPlan buildInboundPlan(String taskNo, String bufferCode, String storageCode);

    /** 出库：库位 → 目标缓冲区 */
    TaskPlan buildOutboundPlan(String taskNo, String storageCode, String targetBufferCode);

    /** 补货：源库位 → 入库缓冲区 */
    TaskPlan buildReplenishPlan(String taskNo, String fromCode, String toInboundBuffer);

    /** 移库：库位 → 库位 */
    TaskPlan buildMovePlan(String taskNo, String fromStorageCode, String toStorageCode);

    /** 腾位兜底：出库缓冲区 → 巷道空架 */
    TaskPlan tryVacateOutboundBuffer(String taskNo);

    /** 出库前置：为待出库库位预占出库缓冲区 */
    String preAllocateOutboundBuffer(String storageCode, String taskNo);

    /** 最近一次编排失败的原因摘要（供业务方排错） */
    String getLastFailureSummary();

    // ==================== 计划存储 ====================

    /** 保存任务计划（内存 + 数据库双写），失败返回 false */
    boolean savePlan(TaskPlan plan);

    /** 任务计划是否存在（内存优先，其次数据库） */
    boolean exists(String taskNo);

    /** 获取任务计划（内存优先，其次数据库） */
    TaskPlan getPlan(String taskNo);

    /** 取消任务计划（仅终态落库，不推进执行） */
    void cancelPlan(String taskNo);

    // ==================== 步骤执行 ====================

    /** 提交步骤到 AGV 队列（由队列调度执行） */
    void submitStep(TaskStep step);

    /** 立即执行步骤（绕过队列，用于任务恢复/重试场景） */
    void executeStep(TaskStep step);

    /** 处理 AGV/RCS 任务结果回调 */
    void handleRcsCallback(String batchNumber, Integer status, Integer pickupCompleted);

    /** 步骤是否已完成取货（loadCompleted） */
    boolean isPickupCompleted(String stepId);

    /** 取消正在执行的步骤（下发取消指令给 RCS） */
    String cancelExecutingStep(String taskNo);

    /** 重试失败步骤 */
    void retryFailedStep(TaskStep step);

    // ==================== 编排追踪 ====================

    /** 最近的编排追踪记录 */
    List<OrchestrationTraceRecord> recentTraces(int limit);

    /** 指定任务号的编排追踪记录 */
    List<OrchestrationTraceRecord> tracesByTaskNo(String taskNo);
}
