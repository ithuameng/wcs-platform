package com.warehouse.wcs.kernel.concurrent;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 内核线程工厂 —— 统一内核内部线程的命名与守护属性。
 *
 * <p>内核各调度器/队列此前各自 {@code new Thread(r, "...")}，存在三处隐患：
 * 线程名无统一前缀难以排查、部分线程非守护线程会阻止宿主 JVM 退出、
 * 各写各的导致无法按前缀统一观测。</p>
 *
 * <p>本类只提供线程工厂，不持有任何运行期状态，因此可以被直接 new 出来的组件
 * 和 Spring 管理的 Bean 共同使用。线程名格式：{@code wcs-<用途>-<序号>}。</p>
 *
 * @author WCS Platform
 */
public final class WcsThreadFactory {

    /** 内核线程统一前缀，便于日志与线程 dump 过滤。 */
    public static final String PREFIX = "wcs-";

    private WcsThreadFactory() {
    }

    /**
     * 创建守护线程工厂。内核后台线程一律守护化：
     * 宿主若漏掉关闭回调，JVM 仍能正常退出，不会挂死。
     */
    public static ThreadFactory named(String purpose) {
        return new NamedFactory(purpose, true);
    }

    /** 创建非守护线程工厂，仅用于必须阻止 JVM 退出的场景。 */
    public static ThreadFactory namedNonDaemon(String purpose) {
        return new NamedFactory(purpose, false);
    }

    private static final class NamedFactory implements ThreadFactory {

        private final String purpose;
        private final boolean daemon;
        private final AtomicInteger sequence = new AtomicInteger();

        private NamedFactory(String purpose, boolean daemon) {
            this.purpose = purpose;
            this.daemon = daemon;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, PREFIX + purpose + "-" + sequence.incrementAndGet());
            thread.setDaemon(daemon);
            return thread;
        }
    }
}
