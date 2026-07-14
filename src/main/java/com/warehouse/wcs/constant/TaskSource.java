package com.warehouse.wcs.constant;

/**
 * 任务来源枚举 — 用于区分 TaskPlan 是「WMS 下发」还是「系统内部生成」。
 *
 * 只有 WMS 下发的任务才需要向其回调任务状态（notifyStatus），
 * 系统内部任务（自动补货、腾位、GUI 手动等）不应回调 WMS。
 */
public enum TaskSource {
    /** WMS 系统下发的任务（入库/出库/移库/取消等） */
    WMS,
    /** 系统内部生成（自动补空架、腾位兜底、GUI 手动下发等） */
    SYSTEM
}
