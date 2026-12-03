package com.warehouse.wcs.model;

import lombok.Builder;
import lombok.Value;

import java.util.Set;

/**
 * 库位区域类型配置快照 — 运行时不可变对象
 *
 * 替代硬编码的 ZoneType 枚举，区域类型改为数据库配置驱动。
 * 启动时从 t_zone_type 表加载，运行时不可变。
 */
@Value
@Builder(toBuilder = true)
public class ZoneTypeConfig {

    /** 区域编码，如 INBOUND_BUFFER */
    String zoneCode;

    /** 区域显示名称 */
    String zoneName;

    /** 区域大类：BUFFER / DOCK / CONVEYOR / STORAGE */
    String zoneCategory;

    /** 允许的位置状态集合 */
    Set<PositionState> allowedStates;

    /** 排序权重 */
    int sortOrder;

    /** 是否启用 */
    boolean enabled;

    // ==================== 便捷判断方法 ====================

    public boolean isBuffer() {
        return "BUFFER".equals(zoneCategory);
    }

    public boolean isDock() {
        return "DOCK".equals(zoneCategory);
    }

    public boolean isStorage() {
        return "STORAGE".equals(zoneCategory);
    }

    /** 输送线区（非存储、非缓存：不做上架选位，只作搬运中继） */
    public boolean isConveyor() {
        return "CONVEYOR".equals(zoneCategory);
    }

    /**
     * 判断指定状态在此区域是否合法
     */
    public boolean isValidState(PositionState state) {
        return state != null && allowedStates.contains(state);
    }
}
