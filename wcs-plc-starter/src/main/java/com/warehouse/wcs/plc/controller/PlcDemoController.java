package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLC(S7 / Modbus) 演示 / 快速体验 API
 *
 * 路径前缀：/api/plc-demo
 *
 * 方便你在不写代码的情况下快速验证整条链路：
 *   1. 查看当前配置概览（设备 + 变量 + 连接状态）
 *   2. 手动读一个地址 / 一个变量
 *   3. 向一个变量写值（下发命令）
 *
 * 通过 wcs.plc.demo.enabled=true 显式开启（默认关闭，生产环境不注册本 Controller）。
 *
 * 轮询发布链路：启动后开启轮询的变量一旦值变化，会在后台日志打印
 * "[PLC订阅示例] ..."，即 DemoPlcDataListener 已收到事件。
 */
@RestController
@RequestMapping("/api/plc-demo")
@ConditionalOnProperty(prefix = "wcs.plc.demo", name = "enabled", havingValue = "true")
public class PlcDemoController {

    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final S7ConnectionManager connectionManager;
    private final ModbusConnectionManager modbusConnectionManager;
    private final PlcIoRouter ioRouter;
    @Autowired(required = false)
    private IoPollEngine ioPollEngine;

    public PlcDemoController(PlcDeviceService deviceService,
                             PlcVariableService variableService,
                             S7ConnectionManager connectionManager,
                             ModbusConnectionManager modbusConnectionManager,
                             PlcIoRouter ioRouter) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.connectionManager = connectionManager;
        this.modbusConnectionManager = modbusConnectionManager;
        this.ioRouter = ioRouter;
    }

    /** 配置概览：设备 + 变量 + 连接状态 */
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> devices = new ArrayList<>();
        for (PlcDeviceEntity d : deviceService.listAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("deviceCode", d.getDeviceCode());
            m.put("ip", d.getIp());
            m.put("plcType", d.getPlcType());
            m.put("enabled", d.getEnabled());
            m.put("connected", isModbusIo(d.getDeviceCode())
                    ? (ioPollEngine != null && ioPollEngine.isConnected(d.getDeviceCode()))
                    : isModbus(d.getDeviceCode())
                            ? modbusConnectionManager.isConnected(d.getDeviceCode())
                            : connectionManager.isConnected(d.getDeviceCode()));
            devices.add(m);
        }
        List<Map<String, Object>> vars = new ArrayList<>();
        for (PlcVariableEntity v : variableService.listAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("deviceCode", v.getDeviceCode());
            m.put("varName", v.getVarName());
            m.put("varAddress", v.getVarAddress());
            m.put("dataType", v.getDataType());
            m.put("pollEnable", v.getPollEnable());
            vars.add(m);
        }
        data.put("devices", devices);
        data.put("variables", vars);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    /** 读一个地址（调试） */
    @GetMapping("/read")
    public Map<String, Object> read(@RequestParam String deviceCode,
                                    @RequestParam String address,
                                    @RequestParam String type,
                                    @RequestParam(required = false) Integer length) {
        try {
            Object value = ioRouter.read(deviceCode, address, PlcDataType.of(type), length);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", true);
            r.put("data", value);
            return r;
        } catch (Exception e) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", false);
            r.put("message", e.getMessage());
            return r;
        }
    }

    /** 读一个变量（按变量名） */
    @GetMapping("/read-var")
    public Map<String, Object> readVar(@RequestParam String deviceCode, @RequestParam String varName) {
        try {
            Object value = ioRouter.readVar(deviceCode, varName);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", true);
            r.put("data", value);
            return r;
        } catch (Exception e) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", false);
            r.put("message", e.getMessage());
            return r;
        }
    }

    /** 写一个变量（下发命令） */
    @PostMapping("/write-var")
    public Map<String, Object> writeVar(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            String varName = (String) body.get("varName");
            Object value = body.get("value");
            ioRouter.writeVar(deviceCode, varName, value);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", true);
            r.put("message", "写入成功");
            return r;
        } catch (Exception e) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("success", false);
            r.put("message", e.getMessage());
            return r;
        }
    }

    /** 按设备 protocol 判断是否为 Modbus 设备（路由连接状态用） */
    private boolean isModbus(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && "MODBUS_TCP".equalsIgnoreCase(dev.getProtocol());
    }

    /** 判断是否为 IO 模块设备（状态取 IO 轮询引擎） */
    private boolean isModbusIo(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && "MODBUS_IO".equalsIgnoreCase(dev.getProtocol());
    }
}
