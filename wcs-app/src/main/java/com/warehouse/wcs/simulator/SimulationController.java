package com.warehouse.wcs.simulator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 仿真模式 REST API
 * <p>
 * 提供状态查询、倍速控制、故障注入和重置功能。
 * 仅在 wcs.simulation.enabled=true 时生效。
 */
@RestController
@RequestMapping("/api/simulation")
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "true")
public class SimulationController {

    private static final Logger log = LoggerFactory.getLogger(SimulationController.class);

    private final VirtualAgvDriver virtualAgvDriver;
    private final VirtualPlcDriver virtualPlcDriver;

    public SimulationController(VirtualAgvDriver virtualAgvDriver,
                                VirtualPlcDriver virtualPlcDriver) {
        this.virtualAgvDriver = virtualAgvDriver;
        this.virtualPlcDriver = virtualPlcDriver;
        log.info("[SimulationController] 仿真API已就绪");
    }

    // ==================== 状态查询 ====================

    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("simulationEnabled", true);
        status.put("speedMultiplier", virtualAgvDriver.getSpeedMultiplier());
        status.put("activeAgvCount", virtualAgvDriver.getActiveAgvCount());
        status.put("completedTaskCount", virtualAgvDriver.getCompletedCount());
        status.put("pendingTaskCount", virtualAgvDriver.getPendingTaskCount());
        status.put("faultInjectEnabled", virtualAgvDriver.isFaultInjectEnabled());
        status.put("plcDeviceValues", virtualPlcDriver.getDeviceValueCount());
        status.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        return status;
    }

    // ==================== 倍速控制 ====================

    @PostMapping("/speed/{factor}")
    public Map<String, Object> setSpeed(@PathVariable double factor) {
        virtualAgvDriver.setSpeedMultiplier(factor);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("speedMultiplier", virtualAgvDriver.getSpeedMultiplier());
        result.put("message", "仿真倍速已设置为 " + factor + "x");
        return result;
    }

    @GetMapping("/speed")
    public Map<String, Object> getSpeed() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("speedMultiplier", virtualAgvDriver.getSpeedMultiplier());
        return result;
    }

    // ==================== 故障注入 ====================

    @PostMapping("/fault-inject/{enabled}")
    public Map<String, Object> toggleFaultInjection(@PathVariable boolean enabled) {
        virtualAgvDriver.setFaultInjectEnabled(enabled);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("faultInjectEnabled", enabled);
        result.put("message", "故障注入已" + (enabled ? "启用" : "禁用"));
        return result;
    }

    @PostMapping("/fault-inject")
    public Map<String, Object> injectFault(@RequestBody Map<String, Object> body) {
        String type = (String) body.getOrDefault("type", "AGV_OFFLINE");
        String targetId = (String) body.getOrDefault("targetId", "random");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("faultType", type);
        result.put("targetId", targetId);

        switch (type.toUpperCase()) {
            case "PLC_DISCONNECT":
                virtualPlcDriver.clearAll();
                result.put("message", "PLC设备数据已清空，模拟断连");
                break;
            case "AGV_OFFLINE":
                virtualAgvDriver.setFaultInjectEnabled(true);
                result.put("message", "已激活AGV离线故障注入（概率5%）");
                break;
            case "NETWORK_DELAY":
                virtualAgvDriver.setFaultInjectEnabled(true);
                result.put("message", "已激活网络延迟故障注入（概率10%，延迟5-15s）");
                break;
            default:
                result.put("message", "故障类型 " + type + " 未实现，已启用通用故障注入");
                virtualAgvDriver.setFaultInjectEnabled(true);
        }
        return result;
    }

    // ==================== 重置 ====================

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        virtualPlcDriver.clearAll();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "仿真状态已重置");
        result.put("activeAgvCount", virtualAgvDriver.getActiveAgvCount());
        result.put("pendingTasks", virtualAgvDriver.getPendingTaskCount());
        return result;
    }
}
