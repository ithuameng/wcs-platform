package com.warehouse.wcs.model;

/**
 * 载具状态（P4-4 载具台账）。
 *
 * <p>状态只描述"载具是否被任务占用"，与库位承载态（{@link PositionState}）是两套语义：
 * 库位说有货/有架，载具台账说这具体是哪个托盘/货架、它在哪、是否在途。</p>
 */
public enum AssetStatus {

    /** 空闲：静止在某个库位，或已登记但尚未绑定库位 */
    IDLE("空闲"),

    /** 占用中：正在被任务搬运（在途 / 正在取放） */
    IN_USE("占用中"),

    /** 丢失：人工盘亏/损坏标记，不再参与水位统计与分配 */
    MISSING("丢失");

    private final String desc;

    AssetStatus(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}
