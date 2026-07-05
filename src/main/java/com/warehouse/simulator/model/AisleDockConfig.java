package com.warehouse.simulator.model;

import lombok.Builder;
import lombok.Value;

import java.util.Collections;
import java.util.Set;

/**
 * 巷道指定接驳位配置 — 运行时不可变模型
 *
 * 每个巷道可分别配置入库和出库的指定接驳位列表。
 * 启用后入库/出库编排时只从指定接驳位中查找，
 * 未启用则沿用现有的按巷道+排优先级查找逻辑。
 */
@Value
@Builder(toBuilder = true)
public class AisleDockConfig {

    /** 巷道编码，如 A01 */
    String aisleCode;

    /** 是否启用入库指定接驳位 */
    @Builder.Default
    boolean inboundEnabled = false;

    /** 入库指定接驳位编码集合（空集合表示未配置） */
    @Builder.Default
    Set<String> inboundDockCodes = Collections.emptySet();

    /** 是否启用出库指定接驳位 */
    @Builder.Default
    boolean outboundEnabled = false;

    /** 出库指定接驳位编码集合（空集合表示未配置） */
    @Builder.Default
    Set<String> outboundDockCodes = Collections.emptySet();

    /**
     * 入库指定接驳位是否有效（已启用且有配置接驳位）
     */
    public boolean isInboundActive() {
        return inboundEnabled && inboundDockCodes != null && !inboundDockCodes.isEmpty();
    }

    /**
     * 出库指定接驳位是否有效（已启用且有配置接驳位）
     */
    public boolean isOutboundActive() {
        return outboundEnabled && outboundDockCodes != null && !outboundDockCodes.isEmpty();
    }

    /**
     * 创建一个空配置（无任何指定接驳位），用于返回默认值
     */
    public static AisleDockConfig empty(String aisleCode) {
        return AisleDockConfig.builder()
                .aisleCode(aisleCode)
                .inboundEnabled(false)
                .outboundEnabled(false)
                .build();
    }
}
