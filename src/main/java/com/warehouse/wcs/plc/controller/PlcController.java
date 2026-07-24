package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLC(S7 / Modbus) 对接模块 REST API
 *
 * 路径前缀：/api/plc
 *
 * 功能：
 *   1. 设备管理：保存/列表/删除/连接/断开/重连/状态
 *   2. 变量点表：保存/列表/删除
 *   3. 手动读写：按地址或按变量名读/写（调试用）
 *   4. 缓存刷新
 *
 * 所有接口统一返回 Map{success, data, message}。
 */
@RestController
@RequestMapping("/api/plc")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcController {

    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final S7ConnectionManager connectionManager;
    private final ModbusConnectionManager modbusConnectionManager;
    private final PlcIoRouter ioRouter;
    private final com.warehouse.wcs.plc.modbus.IoModuleDriver ioModuleDriver;
    private final IoPollEngine ioPollEngine;

    public PlcController(PlcDeviceService deviceService,
                         PlcVariableService variableService,
                         S7ConnectionManager connectionManager,
                         ModbusConnectionManager modbusConnectionManager,
                         PlcIoRouter ioRouter,
                         com.warehouse.wcs.plc.modbus.IoModuleDriver ioModuleDriver,
                         IoPollEngine ioPollEngine) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.connectionManager = connectionManager;
        this.modbusConnectionManager = modbusConnectionManager;
        this.ioRouter = ioRouter;
        this.ioModuleDriver = ioModuleDriver;
        this.ioPollEngine = ioPollEngine;
    }

    // ==================== 设备管理 ====================

    @PostMapping("/device/save")
    public Map<String, Object> saveDevice(@RequestBody PlcDeviceEntity entity) {
        try {
            PlcDeviceEntity saved = deviceService.save(entity);
            return ok("data", toDeviceMap(saved));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/device/list")
    public Map<String, Object> listDevice() {
        try {
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcDeviceEntity d : deviceService.listAll()) {
                data.add(toDeviceMap(d));
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/delete/{deviceCode}")
    public Map<String, Object> deleteDevice(@PathVariable String deviceCode) {
        try {
            boolean ok = deviceService.delete(deviceCode);
            if (isModbus(deviceCode)) {
                modbusConnectionManager.disconnect(deviceCode);
            } else {
                connectionManager.disconnect(deviceCode);
            }
            return result(ok, ok ? "删除成功" : "设备不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/connect/{deviceCode}")
    public Map<String, Object> connect(@PathVariable String deviceCode) {
        try {
            if (isModbus(deviceCode)) {
                modbusConnectionManager.connect(deviceCode);
            } else {
                connectionManager.connect(deviceCode);
            }
            if (ioPollEngine != null) {
                ioPollEngine.resume(deviceCode);
            }
            return result(true, "连接成功");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/disconnect/{deviceCode}")
    public Map<String, Object> disconnect(@PathVariable String deviceCode) {
        try {
            if (isModbus(deviceCode)) {
                modbusConnectionManager.disconnect(deviceCode);
                // IO 模块使用独立连接池，需额外清理
                if ("MODBUS_IO".equalsIgnoreCase(deviceService.getByDeviceCode(deviceCode).getProtocol())) {
                    ioModuleDriver.disconnect(deviceCode);
                    if (ioPollEngine != null) {
                        ioPollEngine.pause(deviceCode);
                    }
                }
            } else {
                connectionManager.disconnect(deviceCode);
            }
            return result(true, "已断开");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/reconnect/{deviceCode}")
    public Map<String, Object> reconnect(@PathVariable String deviceCode) {
        try {
            if (isModbus(deviceCode)) {
                modbusConnectionManager.reconnect(deviceCode);
            } else {
                connectionManager.reconnect(deviceCode);
            }
            return result(true, "重连成功");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/connect-all")
    public Map<String, Object> connectAll() {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.putAll(connectionManager.connectAllEnabled());
            data.putAll(modbusConnectionManager.connectAllEnabled());
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/device/status")
    public Map<String, Object> status() {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.putAll(connectionManager.status());
            data.putAll(modbusConnectionManager.status());
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/reload")
    public Map<String, Object> reloadDevice() {
        try {
            deviceService.reloadCache();
            return result(true, "设备缓存已刷新");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 变量点表 ====================

    @PostMapping("/variable/save")
    public Map<String, Object> saveVariable(@RequestBody PlcVariableEntity entity) {
        try {
            PlcVariableEntity saved = variableService.save(entity);
            return ok("data", toVarMap(saved));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/variable/toggle-poll")
    public Map<String, Object> togglePoll(@RequestBody Map<String, Object> body) {
        try {
            Long id = ((Number) body.get("id")).longValue();
            Boolean pollEnable = (Boolean) body.get("pollEnable");
            PlcVariableEntity v = variableService.togglePoll(id, pollEnable);
            return ok("data", toVarMap(v));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/variable/list")
    public Map<String, Object> listVariable(@RequestParam(required = false) String deviceCode) {
        try {
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcVariableEntity v : variableService.listAll()) {
                if (deviceCode != null && !deviceCode.equals(v.getDeviceCode())) {
                    continue;
                }
                data.add(toVarMap(v));
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/variable/delete/{id}")
    public Map<String, Object> deleteVariable(@PathVariable Long id) {
        try {
            boolean ok = variableService.delete(id);
            return result(ok, ok ? "删除成功" : "变量不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/variable/reload")
    public Map<String, Object> reloadVariable() {
        try {
            variableService.reloadCache();
            return result(true, "变量缓存已刷新");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 手动读写（调试） ====================

    @GetMapping("/read")
    public Map<String, Object> read(@RequestParam String deviceCode,
                                    @RequestParam String address,
                                    @RequestParam String type,
                                    @RequestParam(required = false) Integer length) {
        try {
            Object value = ioRouter.read(deviceCode, address, PlcDataType.of(type), length);
            return ok("data", value);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/write")
    public Map<String, Object> write(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            String address = (String) body.get("address");
            String type = (String) body.get("type");
            Object value = body.get("value");
            ioRouter.write(deviceCode, address, PlcDataType.of(type), value);
            return result(true, "写入成功");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/read-var")
    public Map<String, Object> readVar(@RequestParam String deviceCode, @RequestParam String varName) {
        try {
            Object value = ioRouter.readVar(deviceCode, varName);
            return ok("data", value);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/write-var")
    public Map<String, Object> writeVar(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            String varName = (String) body.get("varName");
            Object value = body.get("value");
            ioRouter.writeVar(deviceCode, varName, value);
            return result(true, "写入成功");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 工具 ====================

    /** 按设备 protocol 判断是否为 Modbus 设备（路由连接管理用） */
    private boolean isModbus(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) return false;
        String proto = dev.getProtocol();
        return "MODBUS_TCP".equalsIgnoreCase(proto) || "MODBUS_IO".equalsIgnoreCase(proto);
    }

    private Map<String, Object> toDeviceMap(PlcDeviceEntity d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("deviceCode", d.getDeviceCode());
        m.put("deviceName", d.getDeviceName());
        m.put("productCode", d.getProductCode());
        m.put("ip", d.getIp());
        m.put("port", d.getPort());
        m.put("rack", d.getRack());
        m.put("slot", d.getSlot());
        m.put("plcType", d.getPlcType());
        m.put("protocol", d.getProtocol() != null ? d.getProtocol() : "S7");
        m.put("modbusUnitId", d.getModbusUnitId() != null ? d.getModbusUnitId() : 1);
        m.put("connectTimeout", d.getConnectTimeout());
        m.put("receiveTimeout", d.getReceiveTimeout());
        m.put("enabled", d.getEnabled());
        m.put("connected", isModbus(d.getDeviceCode())
                ? modbusConnectionManager.isConnected(d.getDeviceCode())
                : connectionManager.isConnected(d.getDeviceCode()));
        m.put("remark", d.getRemark());
        return m;
    }

    private Map<String, Object> toVarMap(PlcVariableEntity v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getId());
        m.put("deviceCode", v.getDeviceCode());
        m.put("varName", v.getVarName());
        m.put("varAddress", v.getVarAddress());
        m.put("dataType", v.getDataType());
        m.put("readWrite", v.getReadWrite());
        m.put("writeVerify", v.getWriteVerify());
        m.put("pollEnable", v.getPollEnable());
        m.put("pollInterval", v.getPollInterval());
        m.put("strLength", v.getStrLength());
        m.put("remark", v.getRemark());
        return m;
    }

    private Map<String, Object> ok(String key, Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put(key, data);
        return r;
    }

    private Map<String, Object> result(boolean success, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", success);
        r.put("message", message);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
