package com.warehouse.wcs.constant;

/**
 * 任务来源枚举 — 用于区分 TaskPlan 是「WMS 下发」还是「系统/人工内部生成」。
 *
 * 只有 WMS 下发的任务才需要向其回调任务状态（notifyStatus），
 * 自动补货、腾位、GUI 手动等内部任务不应回调 WMS。
 */
public enum TaskSource {
    /** WMS 系统下发的任务（入库/出库/移库/取消等） */
    WMS,
    /** 系统内部自动生成（自动补空架、腾位兜底等） */
    SYSTEM,
    /** GUI 人工手动下发 */
    MANUAL
}
