package com.warehouse.wcs.plc.core;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * PLC 通道可靠性参数（P4-1）。
 *
 * <p>三组参数对应三个真实故障场景：
 * <ul>
 *   <li><b>写后回读</b>：PLC 写命令返回成功只代表报文发出，值要在下一个扫描周期才落进 DB/寄存器。
 *       写完立刻回读必然读到旧值 → 误报校验失败。故回读前必须等待 {@code writeVerifyDelayMs}，
 *       不一致时重写一次（{@code writeVerifyMaxAttempts=2} 表示首写 + 重试一次）。</li>
 *   <li><b>重连退避</b>：设备离线时轮询每 500ms 触发一次重连，每次 TCP connect 都要等连接超时，
 *       会形成连接风暴并把 IO 线程全部拖死。前 {@code 2} 次失败按 {@code reconnectFirstDelayMs}
 *       快速重试（保证网络抖动后秒级恢复），之后指数拉长到 {@code reconnectMaxDelayMs} 封顶。
 *       该策略与 RFID 通道门已验证的固件保护策略一致。</li>
 *   <li><b>应用层心跳</b>：轮询只覆盖 pollEnable=1 的变量，没有轮询变量的设备永远检测不到离线。
 *       心跳监控对"无人轮询且近期无成功通信"的设备主动探测一次，
 *       静默超过 {@code heartbeatSilentTimeoutMs} 即触发探测。</li>
 * </ul>
 *
 * <p>全部参数可通过 {@code wcs.plc.reliability.*} 覆盖，默认值即现场推荐值。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcReliabilityConfig {

    /** 写后回读等待时长（ms）——须大于现场 PLC 一个扫描周期 */
    private final long writeVerifyDelayMs;
    /** 写入尝试总次数（1 = 关闭重试，仅首写；2 = 首写 + 重试一次） */
    private final int writeVerifyMaxAttempts;
    /** 重连退避：前 2 次失败的等待时长（ms） */
    private final long reconnectFirstDelayMs;
    /** 重连退避：指数拉长的上限（ms） */
    private final long reconnectMaxDelayMs;
    /** 心跳静默超时（ms）——超过该时长无成功通信才主动探测 */
    private final long heartbeatSilentTimeoutMs;

    public PlcReliabilityConfig(
            @Value("${wcs.plc.reliability.write-verify-delay-ms:200}") long writeVerifyDelayMs,
            @Value("${wcs.plc.reliability.write-verify-max-attempts:2}") int writeVerifyMaxAttempts,
            @Value("${wcs.plc.reliability.reconnect-first-delay-ms:200}") long reconnectFirstDelayMs,
            @Value("${wcs.plc.reliability.reconnect-max-delay-ms:1000}") long reconnectMaxDelayMs,
            @Value("${wcs.plc.reliability.heartbeat-silent-timeout-ms:10000}") long heartbeatSilentTimeoutMs) {
        this.writeVerifyDelayMs = Math.max(0, writeVerifyDelayMs);
        this.writeVerifyMaxAttempts = Math.max(1, writeVerifyMaxAttempts);
        this.reconnectFirstDelayMs = Math.max(0, reconnectFirstDelayMs);
        // 上限不得低于首次延迟，否则退避会"越退越快"
        this.reconnectMaxDelayMs = Math.max(this.reconnectFirstDelayMs, reconnectMaxDelayMs);
        this.heartbeatSilentTimeoutMs = Math.max(1000, heartbeatSilentTimeoutMs);
    }

    /** 测试用：全部取现场推荐默认值 */
    public static PlcReliabilityConfig defaults() {
        return new PlcReliabilityConfig(200, 2, 200, 1000, 10000);
    }

    public long getWriteVerifyDelayMs() {
        return writeVerifyDelayMs;
    }

    public int getWriteVerifyMaxAttempts() {
        return writeVerifyMaxAttempts;
    }

    public long getReconnectFirstDelayMs() {
        return reconnectFirstDelayMs;
    }

    public long getReconnectMaxDelayMs() {
        return reconnectMaxDelayMs;
    }

    public long getHeartbeatSilentTimeoutMs() {
        return heartbeatSilentTimeoutMs;
    }

    /** 新建一个退避器，参数取本配置 */
    public ConnectionBackoff newBackoff() {
        return new ConnectionBackoff(reconnectFirstDelayMs, reconnectMaxDelayMs);
    }
}
