package com.warehouse.wcs.spi;

/**
 * 派单就绪守卫 SPI（P4-4 通用“设备就绪证”）。
 *
 * <p>门禁的其余几条证都是平台自身能判的（库位状态、任务锁、业务锁、异常单），
 * 唯独“现场设备现在能不能接活”是项目侧的事实：输送线还在运行、接驳位有货、
 * 堆垛机端部无货、检测位未就绪……这些都不是库位状态能表达的。</p>
 *
 * <p>本 SPI 把这些“跨设备、运行期、点位级”的就绪判断收口成一个可插拔的证：
 * 项目侧实现并注册为 Spring Bean（通常内部再查 PLC 实时点位 / 设备状态缓存），
 * {@code DispatchGate} 在派单前调用；返回非空即视为阻塞（BLOCKED，等条件恢复自动继续），
 * 而非失败。</p>
 *
 * <p><b>与 {@link DeviceOnlineProvider} 的分工</b>：后者只回答“这台设备通不通”（在线/离线）；
 * 本 SPI 回答“这台设备现在能不能干这个活”（业务就绪）。两者互补，都是可选实现。</p>
 *
 * <p><b>缺省口径</b>：没有实现 Bean 时门禁跳过本证——设备接入是项目差异项，
 * 缺一个 Bean 就把整条派单链路卡死，比漏检更危险（与 {@code DeviceOnlineProvider} 同口径）。</p>
 */
@FunctionalInterface
public interface DispatchGuardProvider {

    /**
     * 派单前就绪校验。
     *
     * @param ctx 上下文（含本步骤、源位/目标位库位对象，可能为 null）
     * @return {@code null} 或空白 = 放行；非空字符串 = 阻塞原因（原样展示给现场，请写人话）
     */
    String check(DispatchGuardContext ctx);
}
