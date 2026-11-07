package com.warehouse.wcs.service.orchestration;

/**
 * 方向化编排请求参数 — {@link DirectionPlanBuilder#build} 的统一入参。
 *
 * <p>把四个内置方向差异化的入参归一为 (taskNo, fromCode, toCode)：
 * 出库的 toCode 可为空（由 OutboundTargetAllocator 自动分配），
 * 补空架的 toCode 为接驳位/入库缓存位编码。</p>
 */
public final class DirectionPlanRequest {

    /** 任务号 */
    private final String taskNo;
    /** 源位置编码（入库=接驳/缓存位，出库/移库=存储位，补空架=满架位） */
    private final String fromCode;
    /** 目标位置编码（出库可为空 → 自动分配；补空架=入库缓存位） */
    private final String toCode;

    public DirectionPlanRequest(String taskNo, String fromCode, String toCode) {
        this.taskNo = taskNo;
        this.fromCode = fromCode;
        this.toCode = toCode;
    }

    public static DirectionPlanRequest of(String taskNo, String fromCode, String toCode) {
        return new DirectionPlanRequest(taskNo, fromCode, toCode);
    }

    public String getTaskNo() { return taskNo; }

    public String getFromCode() { return fromCode; }

    public String getToCode() { return toCode; }

    @Override
    public String toString() {
        return "DirectionPlanRequest{taskNo=" + taskNo + ", from=" + fromCode + ", to=" + toCode + "}";
    }
}
