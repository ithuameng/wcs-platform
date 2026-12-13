package com.warehouse.wcs.kernel.health;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.kernel.metrics.WcsKernelMetrics;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.task.gate.DispatchGate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内核健康检查（{@code /actuator/health} 中的 {@code wcsKernel} 项）。
 *
 * <p>检查的是"装配是否真的生效"，而不是业务是否正常：内核作为库被嵌入，
 * 最常见的故障是某个模块被开关关掉、或宿主未提供必需 SPI 导致 Bean 缺失，
 * 此时进程还活着、健康检查却是绿的，问题要等到下单才暴露。这里把这类
 * 静默失配显式暴露出来。</p>
 *
 * <p>判定口径：某项能力在配置中被启用（开关默认值），但对应核心 Bean 不存在 → {@code DOWN}；
 * 开关明确关闭 → 只作为 detail 记录，不判 DOWN。</p>
 *
 * @author WCS Platform
 */
public class WcsKernelHealthIndicator implements HealthIndicator {

    private final WcsKernelProperties properties;
    private final WcsKernelMetrics metrics;
    private final ObjectProvider<TaskOrchestrator> orchestrator;
    private final ObjectProvider<AgvTaskQueue> taskQueue;
    private final ObjectProvider<DispatchGate> dispatchGate;

    public WcsKernelHealthIndicator(WcsKernelProperties properties,
                                    WcsKernelMetrics metrics,
                                    ObjectProvider<TaskOrchestrator> orchestrator,
                                    ObjectProvider<AgvTaskQueue> taskQueue,
                                    ObjectProvider<DispatchGate> dispatchGate) {
        this.properties = properties;
        this.metrics = metrics;
        this.orchestrator = orchestrator;
        this.taskQueue = taskQueue;
        this.dispatchGate = dispatchGate;
    }

    @Override
    public Health health() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("metrics", metrics.isEnabled() ? "micrometer" : "disabled");
        details.put("retry.enabled", properties.getRetry().isEnabled());
        details.put("gate.enabled", properties.getGate().isEnabled());
        details.put("orderPool.enabled", properties.getOrderPool().isEnabled());
        details.put("watchdog.enabled", properties.getWatchdog().isEnabled());

        boolean orchestratorPresent = orchestrator.getIfAvailable() != null;
        details.put("orchestrator", orchestratorPresent ? "present" : "absent");
        details.put("taskQueue", taskQueue.getIfAvailable() != null ? "present" : "absent");
        details.put("dispatchGate", dispatchGate.getIfAvailable() != null ? "present" : "absent");

        // 编排是内核底座：缺失说明相应的自动配置被关闭或 Bean 装配失败，任务根本无法建立
        if (!orchestratorPresent) {
            return Health.down()
                    .withDetail("reason", "TaskOrchestrator 缺失：编排模块未装配")
                    .withDetails(details)
                    .build();
        }
        return Health.up().withDetails(details).build();
    }
}
