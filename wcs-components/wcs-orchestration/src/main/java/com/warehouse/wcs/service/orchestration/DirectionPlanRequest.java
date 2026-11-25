package com.warehouse.wcs.service.orchestration;

/**
 * 方向化编排请求参数 — 所有方向统一归一为 (directionCode, taskNo, fromCode, toCode)。
 */
public final class DirectionPlanRequest {

    /** 任务方向编码 */
    private final String directionCode;
    /** 任务号 */
    private final String taskNo;
    /** 源位置编码 */
    private final String fromCode;
    /** 目标位置编码（支持自动分配的方向可为空） */
    private final String toCode;

    public DirectionPlanRequest(String directionCode, String taskNo, String fromCode, String toCode) {
        this.directionCode = directionCode;
        this.taskNo = taskNo;
        this.fromCode = fromCode;
        this.toCode = toCode;
    }

    public static DirectionPlanRequest of(String directionCode, String taskNo, String fromCode, String toCode) {
        return new DirectionPlanRequest(directionCode, taskNo, fromCode, toCode);
    }

    public String getDirectionCode() { return directionCode; }
    public String getTaskNo() { return taskNo; }
    public String getFromCode() { return fromCode; }
    public String getToCode() { return toCode; }

    @Override
    public String toString() {
        return "DirectionPlanRequest{direction=" + directionCode + ", taskNo=" + taskNo
                + ", from=" + fromCode + ", to=" + toCode + "}";
    }
}
