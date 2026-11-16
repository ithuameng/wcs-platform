package com.warehouse.wcs.model;

/**
 * 异常单类型（P2-1）。
 *
 * <p>类型决定可用的处置动作：不同类型的异常适用的恢复手段不同，
 * 处置实现通过 {@link com.warehouse.wcs.service.exception.ExceptionResolveSpi#support(ExceptionType)}
 * 声明自己支持哪些类型。</p>
 */
public enum ExceptionType {

    /** 指令下发失败（AGV/RCS 拒单、通信异常） */
    DISPATCH_FAIL("下发失败"),

    /** 设备离线（AGV/PLC/接驳台失联） */
    DEVICE_OFFLINE("设备离线"),

    /** 取货失败（货未取到/取货位校验不通过） */
    PICK_FAIL("取货失败"),

    /** 放货失败 */
    DROP_FAIL("放货失败"),

    /** 资源锁冲突（库位被占用/被锁） */
    LOCK_CONFLICT("锁冲突"),

    /** 执行超时（下发后长时间无回调） */
    TIMEOUT("执行超时"),

    /** 补偿失败（反向搬运未能完成，货物状态不确定） */
    COMPENSATION_FAIL("补偿失败"),

    /** 通用步骤失败（无法归入以上类型时的兜底，不臆造分类） */
    STEP_FAIL("步骤失败"),

    /** 需要人工介入（如无可用补偿落点、异常区已满） */
    MANUAL("人工介入");

    private final String desc;

    ExceptionType(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /** 是否为补偿链路异常（补偿失败后处置动作受限） */
    public boolean isCompensationRelated() {
        return this == COMPENSATION_FAIL;
    }

    /** 是否必须人工介入（不可自动重试） */
    public boolean isManualOnly() {
        return this == MANUAL;
    }

    /** 安全解析，空值/非法值兜底到 STEP_FAIL */
    public static ExceptionType fromOrDefault(String value) {
        if (value != null) {
            for (ExceptionType t : values()) {
                if (t.name().equalsIgnoreCase(value.trim())) {
                    return t;
                }
            }
        }
        return STEP_FAIL;
    }

    /**
     * 由失败原因文本保守推断类型。
     *
     * <p>存量失败路径只携带一段 reason 文本，没有类型信息；此处按关键词做保守映射，
     * 判定不出时归 {@link #STEP_FAIL}，不猜测更具体的类型（避免误导处置决策）。</p>
     */
    public static ExceptionType fromReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            return STEP_FAIL;
        }
        String r = reason.toLowerCase();
        if (r.contains("超时") || r.contains("timeout")) {
            return TIMEOUT;
        }
        if (r.contains("离线") || r.contains("offline")) {
            return DEVICE_OFFLINE;
        }
        if (r.contains("锁") || r.contains("lock") || r.contains("占用")) {
            return LOCK_CONFLICT;
        }
        if (r.contains("补偿")) {
            return COMPENSATION_FAIL;
        }
        if (r.contains("取货")) {
            return PICK_FAIL;
        }
        if (r.contains("放货") || r.contains("落货") || r.contains("放置")) {
            return DROP_FAIL;
        }
        if (r.contains("下发")) {
            return DISPATCH_FAIL;
        }
        return STEP_FAIL;
    }
}
