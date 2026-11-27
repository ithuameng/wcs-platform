package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLC 仿真 REST API（内存 dump / 场景启停 / 断连故障注入）。
 *
 * <p>路径前缀：/api/simulation/plc
 *
 * <p>仅在 wcs.simulation.enabled=true 且 wcs.plc.enabled=true 时生效。
 * 与真实设备操作（PlcController）互补：这里直接操作进程内虚拟 PLC
 * 内存与服务器生命周期，用于演示与联调。
 */
@RestController
@RequestMapping("/api/simulation/plc")
@ConditionalOnExpression("${wcs.simulation.enabled:false} && ${wcs.plc.enabled:true}")
public class PlcSimulationController {

    private static final Logger log = LoggerFactory.getLogger(PlcSimulationController.class);

    private final VirtualPlcServer virtualPlcServer;
    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final VirtualDeviceBootstrapper bootstrapper;

    public PlcSimulationController(VirtualPlcServer virtualPlcServer,
                                   PlcDeviceService deviceService,
                                   PlcVariableService variableService,
                                   VirtualDeviceBootstrapper bootstrapper) {
        this.virtualPlcServer = virtualPlcServer;
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.bootstrapper = bootstrapper;
    }

    /** 所有被仿真设备的运行概览 */
    @GetMapping("/status")
    public Map<String, Object> status() {
        List<Map<String, Object>> devices = new ArrayList<>();
        for (PlcSimEndpoint ep : virtualPlcServer.listAll()) {
            PlcDeviceEntity dev = deviceService.getByDeviceCode(ep.getDeviceCode());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("deviceCode", ep.getDeviceCode());
            m.put("protocol", ep.getProtocol());
            m.put("ip", dev != null ? dev.getIp() : "127.0.0.1");
            m.put("port", ep.getPort());
            m.put("running", ep.isAlive());
            m.put("deviceName", dev != null ? dev.getDeviceName() : null);
            m.put("pointCount", variableService.getByDeviceCode(ep.getDeviceCode()).size());
            devices.add(m);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("simulatedDevices", devices);
        data.put("total", devices.size());
        return success(data);
    }

    /** 读取某设备点表当前值（内存 dump） */
    @GetMapping("/{deviceCode}")
    public Map<String, Object> dump(@PathVariable String deviceCode) {
        PlcSimEndpoint ep = virtualPlcServer.get(deviceCode);
        if (ep == null) {
            return fail("该设备未被仿真: " + deviceCode);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        List<PlcVariableEntity> vars = variableService.getByDeviceCode(deviceCode);
        for (PlcVariableEntity v : vars) {
            try {
                Object val = virtualPlcServer.readValue(deviceCode, v.getVarAddress(),
                        PlcDataType.of(v.getDataType()), v.getStrLength());
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("address", v.getVarAddress());
                item.put("dataType", v.getDataType());
                item.put("value", val);
                values.put(v.getVarName(), item);
            } catch (Exception e) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("address", v.getVarAddress());
                item.put("error", e.getMessage());
                values.put(v.getVarName(), item);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deviceCode", deviceCode);
        data.put("protocol", ep.getProtocol());
        data.put("running", ep.isAlive());
        data.put("values", values);
        return success(data);
    }

    /** 启动某设备的虚拟 PLC 服务器（恢复连接） */
    @PostMapping("/{deviceCode}/start")
    public Map<String, Object> start(@PathVariable String deviceCode) {
        try {
            virtualPlcServer.start(deviceCode);
            return success("已启动: " + deviceCode);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 停止某设备的虚拟 PLC 服务器（断连故障注入） */
    @PostMapping("/{deviceCode}/stop")
    public Map<String, Object> stop(@PathVariable String deviceCode) {
        try {
            virtualPlcServer.stop(deviceCode);
            return success("已停止（断连注入）: " + deviceCode);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 重启某设备的虚拟 PLC 服务器 */
    @PostMapping("/{deviceCode}/restart")
    public Map<String, Object> restart(@PathVariable String deviceCode) {
        try {
            virtualPlcServer.restart(deviceCode);
            return success("已重启: " + deviceCode);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 按当前 t_plc_device 重建全部虚拟 PLC（新增/删除/修改设备后调用，无需重启服务） */
    @PostMapping("/refresh")
    public Map<String, Object> refresh() {
        return success(bootstrapper.refresh());
    }

    /** 为单台设备创建虚拟 PLC（端口被占/协议不支持时返回跳过原因） */
    @PostMapping("/device/{deviceCode}/create")
    public Map<String, Object> create(@PathVariable String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            return fail("设备不存在: " + deviceCode);
        }
        if (virtualPlcServer.get(deviceCode) != null) {
            return fail("该设备已在仿真运行，如需重建请先 /stop 或调 /refresh");
        }
        try {
            bootstrapper.startDevice(dev);
            return success("已创建虚拟PLC: " + deviceCode);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 直接写入虚拟 PLC 内存。
     * Body:
     *   {"deviceCode":"DEV-S7-01","varName":"speedSet","value":1200}
     *   或
     *   {"deviceCode":"DEV-S7-01","address":"DB1.DBD12","dataType":"REAL","value":1200}
     */
    @PostMapping("/write")
    public Map<String, Object> write(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            if (deviceCode == null || deviceCode.isEmpty()) {
                return fail("deviceCode 不能为空");
            }
            String address;
            PlcDataType type;
            Integer strLength = null;
            String varName = (String) body.get("varName");
            if (varName != null && !varName.isEmpty()) {
                PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
                if (v == null) {
                    return fail("设备下无此变量: " + deviceCode + "/" + varName);
                }
                address = v.getVarAddress();
                type = PlcDataType.of(v.getDataType());
                strLength = v.getStrLength();
            } else {
                address = (String) body.get("address");
                String dt = (String) body.get("dataType");
                if (address == null || dt == null) {
                    return fail("需提供 varName 或 address+dataType");
                }
                type = PlcDataType.of(dt);
            }
            virtualPlcServer.writeValue(deviceCode, address, type, body.get("value"));
            // 手动写入后锁定通道，否则信号引擎会在下个 500ms 周期覆盖该值
            virtualPlcServer.lockChannel(deviceCode, address, 30_000L);
            Object actual = virtualPlcServer.readValue(deviceCode, address, type, strLength);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("deviceCode", deviceCode);
            data.put("address", address);
            data.put("dataType", type);
            data.put("value", actual);
            return success(data);
        } catch (Exception e) {
            log.warn("[PlcSimulation] 写入失败: {}", e.getMessage());
            return fail(e.getMessage());
        }
    }

    // ==================== 工具 ====================

    private Map<String, Object> success(Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
