package com.warehouse.wcs.kernel.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 内核运行期配置。
 *
 * <p>所有开关与阈值集中在本类，宿主只需在 {@code application.yml} 中写 {@code wcs.*}
 * 即可调整内核行为；属性名与历史 {@code @Value} 键完全一致，升级不需要改配置。</p>
 *
 * <p>模块级启停开关（{@code wcs.kernel.*.enabled}）不在此类中，
 * 它们由各自动配置类的 {@code @ConditionalOnProperty} 直接消费，
 * 关闭时整个模块不注册 Bean。</p>
 *
 * @author WCS Platform
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "wcs")
public class WcsKernelProperties {

    /** 步骤自动重试（{@code wcs.retry.*}） */
    private Retry retry = new Retry();

    /** 下发门禁与 BLOCKED 重扫（{@code wcs.gate.*}） */
    private Gate gate = new Gate();

    /** 蓄单池（{@code wcs.order-pool.*}） */
    private OrderPool orderPool = new OrderPool();

    /** 无主锁巡检（{@code wcs.unowned-lock-check.*}） */
    private UnownedLockCheck unownedLockCheck = new UnownedLockCheck();

    /** 步骤超时看门狗（{@code wcs.watchdog.*}） */
    private Watchdog watchdog = new Watchdog();

    /** 信号等待联动（{@code wcs.signal-link.*}） */
    private SignalLink signalLink = new SignalLink();

    /** 巷道优先级（{@code wcs.aisle-priority.*}） */
    private AislePriority aislePriority = new AislePriority();

    /** 车辆锁粒度（{@code wcs.vehicle-lock.*}） */
    private VehicleLock vehicleLock = new VehicleLock();

    /**
     * 自动补空架阈值（{@code wcs.replenish-threshold}）。
     * <p>历史扁平键名，保持兼容；场景配置激活后由数据库场景值覆盖。
     */
    private int replenishThreshold = 2;

    /** 自动补空架扫描间隔秒（{@code wcs.replenish-interval-sec}） */
    private int replenishIntervalSec = 30;

    /** 启动后是否自动开启补空架（{@code wcs.replenish-auto-start}） */
    private boolean replenishAutoStart = false;

    /** 步骤自动重试策略。 */
    @Getter
    @Setter
    public static class Retry {

        /** 是否启用自动重试。默认关闭：失败落异常单等人工处置。 */
        private boolean enabled = true;

        /** 最大重试次数（不含首次执行）。0 表示不重试。 */
        private int maxAttempts = 3;

        /** 首次重试的退避基数（毫秒）。 */
        private long backoffBaseMs = 30000L;

        /** 退避倍数：base × multiplier^(n-1)。 */
        private double multiplier = 2.0d;

        /** 退避上限（毫秒）。 */
        private long maxBackoffMs = 300000L;

        /** 可重试失败类型白名单（{@code ExceptionType} 枚举名，逗号分隔）。 */
        private String retryableTypes = "DISPATCH_FAIL,TIMEOUT,DEVICE_OFFLINE";
    }

    /** 下发门禁。 */
    @Getter
    @Setter
    public static class Gate {

        /** 总开关：false 时门禁直接放行，回到只靠 ValidateHandler 校验的行为。 */
        private boolean enabled = true;

        /** BLOCKED 步骤自动重扫开关。 */
        private boolean rescanEnabled = true;

        /** 首次重扫延迟（毫秒），给任务加载/设备连接留时间。 */
        private long rescanInitialDelayMs = 60000L;

        /** 重扫间隔（毫秒）。 */
        private long rescanIntervalMs = 30000L;
    }

    /** 蓄单池。 */
    @Getter
    @Setter
    public static class OrderPool {

        /** 是否启用蓄单池编排。 */
        private boolean enabled = false;

        /** 单巷道最大等待时间（分钟）。 */
        private long maxWaitMinutes = 30L;

        /** 编排失败重试间隔（毫秒）。 */
        private long retryIntervalMs = 3000L;

        /** 超时检查间隔（毫秒）。 */
        private long timeoutCheckIntervalMs = 30000L;

        /** 启动时是否预热巷道执行器。 */
        private boolean prewarmEnabled = true;

        /** 蓄单时长（秒）：订单在池中聚集到该时长后参与编排。 */
        private int accumulationSeconds = 60;

        /** 最大活跃通道数。 */
        private int maxActiveChannels = 3;
    }

    /** 无主锁巡检。 */
    @Getter
    @Setter
    public static class UnownedLockCheck {

        /** 是否启用巡检。 */
        private boolean enabled = true;

        /** 巡检间隔（秒）。 */
        private int intervalSec = 60;

        /** 是否自动恢复无主锁。默认关闭，观察判定准确后再开。 */
        private boolean autoRecover = false;

        /** 仅在库位被阻塞时才恢复。 */
        private boolean recoverOnlyWhenBlocked = true;

        /** 判定窗口（分钟）：锁超过该时长仍无主才认为异常。 */
        private int blockWindowMin = 10;

        /** 连续确认轮次，避免瞬时抖动误恢复。 */
        private int confirmCycles = 2;
    }

    /** 步骤超时看门狗。 */
    @Getter
    @Setter
    public static class Watchdog {

        /** 是否启用。 */
        private boolean enabled = true;

        /** 步骤执行超时（分钟）。 */
        private int stepTimeoutMinutes = 10;

        /** 扫描间隔（秒）。 */
        private int scanIntervalSec = 60;
    }

    /** 信号等待联动（PLC 点位约定）。 */
    @Getter
    @Setter
    public static class SignalLink {

        /** 联动设备编码。 */
        private String device = "SIM-PLC-01";

        /** 等待信号点位。 */
        private String waitTag = "agvArrived";

        /** 等待信号期望值（PLC 点位值，多为数字/布尔字面量）。 */
        private String waitExpect = "1";

        /** 等待信号超时时长。 */
        private Duration waitTimeout = Duration.ofMinutes(1);

        /** 放行信号点位。 */
        private String writeTag = "ready";

        /** 放行信号写入值。 */
        private String writeValue = "1";

        /** 放行信号脉宽（毫秒），0 表示不自动复位。 */
        private long writePulseMs = 500L;
    }

    /** 巷道优先级调度。 */
    @Getter
    @Setter
    public static class AislePriority {

        /** 是否启用巷道优先级。 */
        private boolean enabled = false;

        /** 单巷道最长等待（毫秒），超过后让位给其他巷道。 */
        private long maxWaitMs = 30000L;
    }

    /** 车辆锁粒度。 */
    @Getter
    @Setter
    public static class VehicleLock {

        /** {@code step}=步骤级锁（默认），{@code task}=任务级锁。 */
        private String granularity = "step";
    }
}
