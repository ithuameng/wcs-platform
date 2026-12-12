package com.warehouse.wcs.model;

import lombok.Builder;
import lombok.Value;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * 巷道指定接驳位配置 — 运行时不可变模型
 *
 * 支持两级配置（同一方向内互斥，二选一；入库与出库互相独立）：
 * <ul>
 *   <li><b>巷道级</b>：{@link #inboundDockCodes} / {@link #outboundDockCodes}（原有字段）</li>
 *   <li><b>排级</b>：{@link #inboundDockCodesByRow} / {@link #outboundDockCodesByRow}（新增字段）</li>
 * </ul>
 * 入库方向：{@link #hasInboundRowLevelConfig()} 为 true 时排级生效，巷道级入库配置被忽略；
 * 出库方向：{@link #hasOutboundRowLevelConfig()} 为 true 时排级生效，巷道级出库配置被忽略。
 * 两个方向可分别取不同的级别（如入库排级 + 出库巷道级）。
 */
@Value
@Builder(toBuilder = true)
public class AisleDockConfig {

    /** 巷道编码，如 A01 */
    String aisleCode;

    // ==================== 巷道级配置（原有字段） ====================

    /** 是否启用入库指定接驳位（巷道级） */
    @Builder.Default
    boolean inboundEnabled = false;

    /** 入库指定接驳位编码集合（巷道级，空集合表示未配置） */
    @Builder.Default
    Set<String> inboundDockCodes = Collections.emptySet();

    /** 是否启用出库指定接驳位（巷道级） */
    @Builder.Default
    boolean outboundEnabled = false;

    /** 出库指定接驳位编码集合（巷道级，空集合表示未配置） */
    @Builder.Default
    Set<String> outboundDockCodes = Collections.emptySet();

    // ==================== 排级配置（新增字段） ====================

    /**
     * 入库指定接驳位，按排号分组。
     * 例：{1: {"DOCK_A01_1", "DOCK_A01_2"}, 2: {"DOCK_A01_3"}}
     * 空 Map 表示该巷道未启用排级配置，沿用巷道级配置。
     */
    @Builder.Default
    Map<Integer, Set<String>> inboundDockCodesByRow = Collections.emptyMap();

    /**
     * 出库指定接驳位，按排号分组。
     * 空 Map 表示该巷道未启用排级配置，沿用巷道级配置。
     */
    @Builder.Default
    Map<Integer, Set<String>> outboundDockCodesByRow = Collections.emptyMap();

    // ==================== 巷道级方法（原有） ====================

    /**
     * 入库指定接驳位是否有效（巷道级：已启用且有配置接驳位）
     */
    public boolean isInboundActive() {
        return inboundEnabled && inboundDockCodes != null && !inboundDockCodes.isEmpty();
    }

    /**
     * 出库指定接驳位是否有效（巷道级：已启用且有配置接驳位）
     */
    public boolean isOutboundActive() {
        return outboundEnabled && outboundDockCodes != null && !outboundDockCodes.isEmpty();
    }

    // ==================== 排级方法（新增） ====================

    /**
     * 是否启用了排级配置（任一方向）。
     * <p>仅用于状态总览（前端徽章/日志）。判定具体业务时请使用
     * {@link #hasInboundRowLevelConfig()} / {@link #hasOutboundRowLevelConfig()}，
     * 因为入库与出库的配置级别互相独立。
     */
    public boolean hasRowLevelConfig() {
        return hasInboundRowLevelConfig() || hasOutboundRowLevelConfig();
    }

    /**
     * 入库是否启用了排级配置（与巷道级入库配置互斥，二选一）。
     */
    public boolean hasInboundRowLevelConfig() {
        return inboundDockCodesByRow != null && !inboundDockCodesByRow.isEmpty();
    }

    /**
     * 出库是否启用了排级配置（与巷道级出库配置互斥，二选一）。
     */
    public boolean hasOutboundRowLevelConfig() {
        return outboundDockCodesByRow != null && !outboundDockCodesByRow.isEmpty();
    }

    /**
     * 指定排的入库接驳位是否已配置（排级模式）
     */
    public boolean isInboundActiveForRow(Integer rowNo) {
        if (rowNo == null || inboundDockCodesByRow == null) return false;
        Set<String> codes = inboundDockCodesByRow.get(rowNo);
        return codes != null && !codes.isEmpty();
    }

    /**
     * 指定排的出库接驳位是否已配置（排级模式）
     */
    public boolean isOutboundActiveForRow(Integer rowNo) {
        if (rowNo == null || outboundDockCodesByRow == null) return false;
        Set<String> codes = outboundDockCodesByRow.get(rowNo);
        return codes != null && !codes.isEmpty();
    }

    /**
     * 获取指定排的入库指定接驳位编码（排级模式）
     */
    public Set<String> getInboundDockCodesForRow(Integer rowNo) {
        if (rowNo == null || inboundDockCodesByRow == null) return Collections.emptySet();
        return inboundDockCodesByRow.getOrDefault(rowNo, Collections.emptySet());
    }

    /**
     * 获取指定排的出库指定接驳位编码（排级模式）
     */
    public Set<String> getOutboundDockCodesForRow(Integer rowNo) {
        if (rowNo == null || outboundDockCodesByRow == null) return Collections.emptySet();
        return outboundDockCodesByRow.getOrDefault(rowNo, Collections.emptySet());
    }

    // ==================== 工厂方法 ====================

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
