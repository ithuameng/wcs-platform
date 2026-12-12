package com.warehouse.wcs.spi;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;

/**
 * 任务状态通知 SPI（框架扩展点）
 *
 * <p>任务计划在生命周期各阶段（CREATED / EXECUTING / DONE / FAILED / CANCELLED）产生状态变更时，
 * 由 {@code TaskPlanStorePort} 回调此接口。框架自身不依赖任何外部系统，
 * 由对接方（如 WMS 适配层）实现本接口完成状态上报。</p>
 *
 * <p>可选依赖：未注入实现时框架静默跳过通知，可脱离 WMS 独立运行。</p>
 */
public interface TaskStatusNotifier {

    /**
     * 通知任务状态变更
     *
     * @param plan   任务计划
     * @param status 状态码：CREATED / EXECUTING / DONE / FAILED / CANCELLED
     */
    void notifyStatus(TaskPlan plan, String status);

    /**
     * 通知蓄单池订单状态变更（无任务计划时使用，如蓄单池内订单被取消）。
     * <p>默认空实现：宿主无需该通知时可不重写。</p>
     *
     * @param taskNo   任务号
     * @param status   状态（如 CANCELLED）
     * @param source   任务来源
     * @param taskType 任务类型（INBOUND/OUTBOUND）
     * @param fromCode 源位置（可选）
     * @param toCode   目标位置（可选）
     */
    default void notifyPooledOrderStatus(String taskNo, String status, TaskSource source,
                                         String taskType, String fromCode, String toCode) {
        // 默认不处理
    }
}
