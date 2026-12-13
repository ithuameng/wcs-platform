package com.warehouse.wcs.kernel.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * 内核指标门面（Micrometer 可选）。
 *
 * <p>内核作为库被嵌入宿主，不能强制宿主引入 actuator/micrometer，
 * 所以这里做成"有则写入、无则空转"的门面：宿主引入 micrometer 时，
 * 装配层注入真实 {@link MeterRegistry}；未引入时用 {@link #noop()}，
 * 内核埋点代码无需判空。</p>
 *
 * <p>指标命名统一前缀 {@code wcs.}，标签用短名（{@code direction} / {@code type} / {@code result}），
 * 便于运营看板聚合。</p>
 *
 * @author WCS Platform
 */
public class WcsKernelMetrics {

    private static final WcsKernelMetrics NOOP = new WcsKernelMetrics(null);

    private final MeterRegistry registry;

    private WcsKernelMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** 无计量器时的空实现，所有方法不产生副作用。 */
    public static WcsKernelMetrics noop() {
        return NOOP;
    }

    /** 按可用性选择实现：{@code null} 返回空实现。 */
    public static WcsKernelMetrics of(MeterRegistry registry) {
        return registry == null ? NOOP : new WcsKernelMetrics(registry);
    }

    public boolean isEnabled() {
        return registry != null;
    }

    /** 计数 +1。 */
    public void count(String name, String... tags) {
        count(name, 1.0d, tags);
    }

    /** 计数累加。 */
    public void count(String name, double amount, String... tags) {
        if (registry == null) {
            return;
        }
        Counter.builder(name).tags(tags).register(registry).increment(amount);
    }

    /** 记录一次耗时（纳秒）。 */
    public void time(String name, long nanos, String... tags) {
        if (registry == null) {
            return;
        }
        Timer.builder(name).tags(tags).register(registry).record(nanos, TimeUnit.NANOSECONDS);
    }

    /** 包裹一次调用并记录耗时。 */
    public <T> T time(String name, Supplier<T> action, String... tags) {
        if (registry == null) {
            return action.get();
        }
        long start = System.nanoTime();
        try {
            return action.get();
        } finally {
            time(name, System.nanoTime() - start, tags);
        }
    }

    /** 包裹一次调用并记录耗时（无返回值版本）。 */
    public void time(String name, Runnable action, String... tags) {
        time(name, () -> {
            action.run();
            return null;
        }, tags);
    }

    /**
     * 注册由 {@link AtomicLong} 支撑的 gauge（队列深度这类"读当前值"的指标）。
     * 调用方持有 {@code holder}，改值即可反映到指标；同一 name+tags 重复注册由 Micrometer 去重。
     */
    public void gauge(String name, AtomicLong holder, String... tags) {
        if (registry == null) {
            return;
        }
        Tags meterTags = Tags.of(tags);
        registry.gauge(name, meterTags, holder, AtomicLong::doubleValue);
    }

    /**
     * 注册由任意对象 + 取值函数支撑的 gauge。
     *
     * <p>适用于"当前值就在集合里"的场景（如队列深度），避免为了打点额外维护一个计数器。</p>
     */
    public <T> void gauge(String name, T state, ToDoubleFunction<T> valueFunction, String... tags) {
        if (registry == null) {
            return;
        }
        registry.gauge(name, Tags.of(tags), state, valueFunction);
    }
}
