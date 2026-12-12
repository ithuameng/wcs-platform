package com.warehouse.wcs.constant;

/**
 * 任务来源枚举 — 用于区分 TaskPlan 的来源与是否回调 WMS。
 *
 * <p>只有 WMS 下发的任务才需要向其回调任务状态（notifyStatus），
 * 系统内部任务与外部系统（MES/ERP/WES 等）通过通用接口下发的任务均不回调 WMS。</p>
 */
public enum TaskSource {
    /** WMS 系统下发的任务（回调 WMS） */
    WMS,
    /** 系统内部生成（自动补空架、腾位兜底、GUI 手动下发等） */
    SYSTEM,
    /** 非 WMS 上游通过通用接口下发的任务（不回调 WMS） */
    EXTERNAL
}
