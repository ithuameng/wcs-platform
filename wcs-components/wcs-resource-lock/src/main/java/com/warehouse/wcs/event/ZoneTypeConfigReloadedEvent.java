package com.warehouse.wcs.event;

/**
 * 区域类型配置（t_zone_type）重新加载完成事件。
 *
 * <p>由 {@code ZoneTypeConfigService.reload()} 发布，库位服务监听后刷新
 * 每个 Position 的区域配置快照，使区域管理页对 allowedStates 的改动即时生效，
 * 无需重启。</p>
 */
public class ZoneTypeConfigReloadedEvent {

    /** 本次加载后的区域数量（仅用于日志/排查） */
    private final int zoneCount;

    public ZoneTypeConfigReloadedEvent(int zoneCount) {
        this.zoneCount = zoneCount;
    }

    public int getZoneCount() {
        return zoneCount;
    }
}
