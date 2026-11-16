package com.warehouse.wcs.plc.core;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 设备连接退避器（P4-1）。
 *
 * <p>解决的问题：设备离线后，每次读写都会走到 {@code createAndConnect}，
 * 每次 TCP connect 都要等满连接超时（数秒）。轮询周期 500ms、多台离线设备并存时，
 * 连接尝试会持续堆积 → 连接风暴 + IO 线程饥饿，在线设备也被拖慢。
 *
 * <p>退避策略（与 RFID 通道门已验证的固件保护策略一致）：
 * <pre>
 *   连续失败 1~2 次 → 等待 200ms   （网络抖动后秒级恢复，不牺牲恢复速度）
 *   连续失败 3 次   → 等待 400ms
 *   连续失败 4 次   → 等待 800ms
 *   连续失败 5 次+  → 等待 1000ms  （封顶，避免无限拉长导致恢复过慢）
 * </pre>
 *
 * <p>设计要点：
 * <ul>
 *   <li>时间由调用方传入（{@code now}），便于单测不依赖真实时钟；</li>
 *   <li>状态按 deviceCode 隔离，一台设备离线不影响其他设备重连；</li>
 *   <li>连接成功后整条状态直接移除，不留残留；</li>
 *   <li>手动重连（人工点击）不走这里，由调用方直接连，成功后自然清零。</li>
 * </ul>
 */
public class ConnectionBackoff {

    /** 前 2 次失败使用的快速重试间隔 */
    private final long firstDelayMs;
    /** 指数拉长的封顶值 */
    private final long maxDelayMs;

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public ConnectionBackoff(long firstDelayMs, long maxDelayMs) {
        this.firstDelayMs = Math.max(0, firstDelayMs);
        this.maxDelayMs = Math.max(this.firstDelayMs, maxDelayMs);
    }

    /** 单设备的退避状态 */
    private static final class State {
        /** 连续连接失败次数 */
        int streak;
        /** 允许发起下一次连接的时间戳 */
        long nextConnectAt;
        /** 最近一次失败原因 */
        String lastError;
    }

    /**
     * 当前是否处于退避窗口内（窗口内不应发起真实 TCP 连接）。
     */
    public boolean isBlocked(String deviceCode, long now) {
        State s = states.get(deviceCode);
        return s != null && now < s.nextConnectAt;
    }

    /**
     * 距允许下一次连接还需等待的毫秒数；不在退避窗口内返回 0。
     */
    public long remainingMs(String deviceCode, long now) {
        State s = states.get(deviceCode);
        if (s == null) {
            return 0L;
        }
        long remaining = s.nextConnectAt - now;
        return Math.max(0L, remaining);
    }

    /** 连续失败次数（成功后被清零） */
    public int failStreak(String deviceCode) {
        State s = states.get(deviceCode);
        return s == null ? 0 : s.streak;
    }

    /** 最近一次连接失败原因 */
    public String lastError(String deviceCode) {
        State s = states.get(deviceCode);
        return s == null ? null : s.lastError;
    }

    /** 下次允许连接的时间戳（无退避记录返回 0） */
    public long nextConnectAt(String deviceCode) {
        State s = states.get(deviceCode);
        return s == null ? 0L : s.nextConnectAt;
    }

    /** 连接成功：清空该设备全部退避状态 */
    public void onSuccess(String deviceCode) {
        states.remove(deviceCode);
    }

    /**
     * 连接失败：累加失败次数并按策略设置下一次允许连接的时间。
     *
     * @return 本次设置的等待时长（ms）
     */
    public long onFailure(String deviceCode, String error, long now) {
        State s = states.computeIfAbsent(deviceCode, k -> new State());
        synchronized (s) {
            s.streak++;
            s.lastError = error;
            long delay = delayFor(s.streak);
            s.nextConnectAt = now + delay;
            return delay;
        }
    }

    /**
     * 第 {@code streak} 次连续失败后应等待的时长。
     * 前 2 次固定 200ms，之后每次翻倍，封顶 {@code maxDelayMs}。
     */
    long delayFor(int streak) {
        if (streak <= 2) {
            return firstDelayMs;
        }
        // 3 次 → first<<1，4 次 → first<<2 ...
        int shift = Math.min(streak - 2, 20);
        long delay = firstDelayMs << shift;
        if (delay <= 0) {
            // 左移溢出保护
            return maxDelayMs;
        }
        return Math.min(delay, maxDelayMs);
    }
}
