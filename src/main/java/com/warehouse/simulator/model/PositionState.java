package com.warehouse.simulator.model;

/**
 * 缓存区 / 接驳位 / 存储区 位置状态
 *
 * 业务规则（三区域语义差异）：
 *
 * ┌────────────────┬──────────────────────────────────────────────────┐
 * │ 区域            │ 语义                                             │
 * ├────────────────┼──────────────────────────────────────────────────┤
 * │ INBOUND_BUFFER │ FREE(无架无货) / HAS_RACK(空架无货)              │
 * │                │ HAS_RACK_GOODS(有货等入库) / LOCKED               │
 * │ OUTBOUND_BUFFER│ FREE(无架无货) / HAS_RACK(空架无货)              │
 * │                │ HAS_RACK_GOODS(有货已出库) / LOCKED               │
 * │ DOCK           │ FREE(无架无货) / HAS_RACK(空架无货等入库)        │
 * │                │ HAS_RACK_GOODS(有货等出库) / LOCKED               │
 * │ STORAGE        │ FREE(无货可放入) / HAS_RACK_GOODS(有货等出库)    │
 * │                │ LOCKED / ★ HAS_RACK 永久禁止                      │
 * └────────────────┴──────────────────────────────────────────────────┘
 *
 * - 潜伏AGV 只能顶空架：操作前提是源位为 HAS_RACK，目标位为 FREE
 * - 搬运AGV 只能取空架上的货：操作前提是源位为 HAS_RACK_GOODS，目标位为 HAS_RACK
 */
public enum PositionState {

    FREE            (0, "空闲无空架"),
    HAS_RACK        (1, "有空架无货"),
    HAS_RACK_GOODS  (2, "空架有货"),
    LOCKED          (3, "任务锁定中");

    private final int code;
    private final String desc;

    PositionState(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() { return code; }
    public String getDesc() { return desc; }

    public static PositionState fromCode(int code) {
        for (PositionState s : values()) {
            if (s.code == code) return s;
        }
        throw new IllegalArgumentException("未知位置状态: " + code);
    }

    // ==================== 各区域出入库可用性判断 ====================

    /** 接驳位是否可用于入库（必须是 FREE） */
    public static boolean isDockAvailableForInbound(PositionState state) {
        return state == PositionState.FREE;
    }

    /** 接驳位是否可用于出库（必须是 HAS_RACK） */
    public static boolean isDockAvailableForOutbound(PositionState state) {
        return state == PositionState.HAS_RACK;
    }

    /** 入库缓存位是否可用于入库（必须是 HAS_RACK_GOODS，上面有货才能入库） */
    public static boolean isInboundBufferAvailableForInbound(PositionState state) {
        return state == PositionState.HAS_RACK_GOODS;
    }

    /** 出库缓存位是否可用于出库（必须是 FREE，作为出库货物落点） */
    public static boolean isOutboundBufferAvailableForOutbound(PositionState state) {
        return state == PositionState.FREE;
    }

    /** 存储区是否可用于入库（必须是 FREE） */
    public static boolean isStorageAvailableForInbound(PositionState state) {
        return state == PositionState.FREE;
    }

    /** 存储区是否可用于出库（必须是 HAS_RACK_GOODS） */
    public static boolean isStorageAvailableForOutbound(PositionState state) {
        return state == PositionState.HAS_RACK_GOODS;
    }

    // ==================== 区域合法性统一校验 ====================

    /**
     * 判断指定状态在指定区域是否合法
     * 委托给 ZoneType.isValidState() 实现，保持单一事实来源。
     */
    public static boolean isValidForZone(PositionState state, ZoneType zoneType) {
        if (state == null || zoneType == null) return false;
        return zoneType.isValidState(state);
    }
}
