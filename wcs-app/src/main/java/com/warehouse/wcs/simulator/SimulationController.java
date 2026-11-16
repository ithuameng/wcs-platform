package com.warehouse.wcs.simulator;

import com.warehouse.wcs.plc.sim.VirtualPlcServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
 * <p>
 * PLC 相关的仿真端点（内存 dump / 启停场景 / 断连故障注入）见
 * {@code com.warehouse.wcs.plc.sim.PlcSimulationController}（/api/simulation/plc/*）。
 */
@RestController
@RequestMapping("/api/simulation")
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "true")
public class SimulationController {

    private static final Logger log = LoggerFactory.getLogger(SimulationController.class);

    private final VirtualAgvDriver virtualAgvDriver;

    /** PLC 仿真服务器（wcs.plc.enabled=false 时为 null，属正常情况） */
    @Autowired(required = false)
    private VirtualPlcServer virtualPlcServer;

    public SimulationController(VirtualAgvDriver virtualAgvDriver) {
        this.virtualAgvDriver = virtualAgvDriver;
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
        status.put("plcSimulatedDevices", virtualPlcServer != null ? virtualPlcServer.listAll().size() : 0);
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
            case "PLC_DISCONNECT": {
                // PLC 断连故障注入：停止对应设备的虚拟协议服务器，驱动栈将读到连接失败
                String deviceCode = "random".equalsIgnoreCase(targetId) ? null : targetId;
                if (virtualPlcServer == null) {
                    result.put("message", "PLC 仿真未启用（wcs.plc.enabled=false 或未配置模拟设备）");
                    break;
                }
                if (deviceCode == null && !virtualPlcServer.listAll().isEmpty()) {
                    deviceCode = virtualPlcServer.listAll().get(0).getDeviceCode();
                }
                if (deviceCode == null) {
                    result.put("message", "无模拟 PLC 设备可注入断连故障");
                    break;
                }
                virtualPlcServer.stop(deviceCode);
                result.put("message", "PLC 断连故障已注入: " + deviceCode);
                break;
            }
            case "AGV_OFFLINE":
                virtualAgvDriver.setFaultInjectEnabled(true);
                result.put("message", "已激活AGV异常故障注入（概率80%：60%可恢复离线自动恢复 / 20%明确失败触发补偿）");
                break;
            case "NETWORK_DELAY":
                virtualAgvDriver.setFaultInjectEnabled(true);
                result.put("message", "已激活网络延迟故障注入（概率50%，延迟5-15s）");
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
        if (virtualPlcServer != null) {
            virtualPlcServer.restartAll();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "仿真状态已重置");
        result.put("activeAgvCount", virtualAgvDriver.getActiveAgvCount());
        result.put("pendingTasks", virtualAgvDriver.getPendingTaskCount());
        return result;
    }
}
