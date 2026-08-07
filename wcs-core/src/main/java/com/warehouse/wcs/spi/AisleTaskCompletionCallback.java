package com.warehouse.wcs.spi;

/**
 * 巷道任务完成回调接口
 * <p>
 * 当某个任务的所有步骤都执行完毕（DONE）或被取消（CANCELLED）时，
 * 由 TaskPlanStore 回调通知蓄单池编排器。
 * <p>
 * 用于实现"同一巷道所有任务完成后才切换到下一个巷道"的调度策略。
 */
public interface AisleTaskCompletionCallback {

    /**
     * 任务完成回调
     *
     * @param taskNo    任务单号
     * @param aisleCode 任务所属巷道编码（来自 TaskStep.storageAisleCode）
     * @param success   true=所有步骤 DONE；false=任务被 CANCELLED
     */
    void onTaskFinished(String taskNo, String aisleCode, boolean success);
}
