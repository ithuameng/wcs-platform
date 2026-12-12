package com.warehouse.wcs.spi;

/**
 * 设备在线状态提供者（P4-2 派单门禁的可选依赖）。
 *
 * <p>平台自身不知道"这台车/这台 PLC 到底通不通"——这是现场接入层的事实，
 * 由项目侧实现并注册为 Spring Bean（例如从 PLC 心跳、RCS 车队状态、MQTT 保活中取）。</p>
 *
 * <p><b>平台在没有实现时按"在线"放行</b>：设备接入是项目差异项，
 * 缺一个 Bean 就把整条派单链路卡死，比漏检更危险。反过来，
 * 一旦项目提供了实现，判离线即拒绝下发，不再下发到一台已经掉线的车。</p>
 */
public interface DeviceOnlineProvider {

    /**
     * 设备/机器人当前是否在线。
     *
     * @param deviceCode AGV 编号或设备编码（可能为空：RCS 自主选车时平台不指定具体车）
     * @return true=在线可派；false=离线，应当拒绝下发
     */
    boolean isOnline(String deviceCode);
}
