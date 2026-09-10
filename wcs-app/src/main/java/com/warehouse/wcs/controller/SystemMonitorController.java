package com.warehouse.wcs.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统资源监控接口。
 * 返回当前 JVM 进程的 CPU 占用率和内存占用率，供前端顶栏展示。
 */
@RestController
@RequestMapping("/api/system")
public class SystemMonitorController {

    private final MemoryMXBean memoryMXBean;
    private final ThreadMXBean threadMXBean;

    public SystemMonitorController() {
        this.memoryMXBean = ManagementFactory.getMemoryMXBean();
        this.threadMXBean = ManagementFactory.getThreadMXBean();
    }

    @GetMapping("/resource")
    public Map<String, Object> getResource() {
        Map<String, Object> result = new LinkedHashMap<>();

        // JVM 堆内存
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        long heapUsed = heapUsage.getUsed();
        long heapMax = heapUsage.getMax();
        int heapPercent = heapMax > 0 ? (int) (heapUsed * 100 / heapMax) : 0;

        // JVM 非堆内存
        MemoryUsage nonHeapUsage = memoryMXBean.getNonHeapMemoryUsage();
        long nonHeapUsed = nonHeapUsage.getUsed();
        long nonHeapMax = nonHeapUsage.getMax();
        int nonHeapPercent = nonHeapMax > 0 ? (int) (nonHeapUsed * 100 / nonHeapMax) : 0;

        // JVM 进程 CPU 占用率（com.sun.management.OperatingSystemMXBean）
        int processCpuPercent = 0;
        int systemCpuPercent = 0;
        long totalPhysicalMemory = 0;
        long freePhysicalMemory = 0;
        try {
            com.sun.management.OperatingSystemMXBean osBean =
                    (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

            // 进程 CPU（0~1 浮点，转百分比）
            double pcpu = osBean.getProcessCpuLoad();
            if (pcpu >= 0) {
                processCpuPercent = (int) Math.round(pcpu * 100);
            }

            // 系统 CPU
            double scpu = osBean.getSystemCpuLoad();
            if (scpu >= 0) {
                systemCpuPercent = (int) Math.round(scpu * 100);
            }

            totalPhysicalMemory = osBean.getTotalPhysicalMemorySize();
            freePhysicalMemory = osBean.getFreePhysicalMemorySize();
        } catch (Exception ignored) {
            // 非 HotSpot JVM 可能不支持 com.sun.management 接口
        }

        // 系统内存使用率
        int systemMemPercent = totalPhysicalMemory > 0
                ? (int) ((totalPhysicalMemory - freePhysicalMemory) * 100 / totalPhysicalMemory)
                : 0;

        // 线程数
        int threadCount = threadMXBean.getThreadCount();

        result.put("success", true);
        result.put("data", Map.of(
                "processCpu", processCpuPercent,
                "systemCpu", systemCpuPercent,
                "heapUsed", heapUsed,
                "heapMax", heapMax,
                "heapPercent", heapPercent,
                "nonHeapPercent", nonHeapPercent,
                "systemMemPercent", systemMemPercent,
                "threadCount", threadCount
        ));

        return result;
    }
}