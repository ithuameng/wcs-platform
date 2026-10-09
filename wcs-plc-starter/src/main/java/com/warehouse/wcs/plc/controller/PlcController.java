package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcDeviceStatsService;
import com.warehouse.wcs.plc.service.PlcVariableExcelService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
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
    private final PlcVariableExcelService variableExcelService;
    private final PlcDeviceStatsService statsService;
    private final S7ConnectionManager connectionManager;
    private final ModbusConnectionManager modbusConnectionManager;
    private final ModbusRfidConnectionManager rfidConnectionManager;
    private final PlcIoRouter ioRouter;
    private final com.warehouse.wcs.plc.modbus.IoModuleDriver ioModuleDriver;
    private final IoPollEngine ioPollEngine;

    public PlcController(PlcDeviceService deviceService,
                         PlcVariableService variableService,
                         PlcVariableExcelService variableExcelService,
                         PlcDeviceStatsService statsService,
                         S7ConnectionManager connectionManager,
                         ModbusConnectionManager modbusConnectionManager,
                         ModbusRfidConnectionManager rfidConnectionManager,
                         PlcIoRouter ioRouter,
                         com.warehouse.wcs.plc.modbus.IoModuleDriver ioModuleDriver,
                         IoPollEngine ioPollEngine) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.variableExcelService = variableExcelService;
        this.statsService = statsService;
        this.connectionManager = connectionManager;
        this.modbusConnectionManager = modbusConnectionManager;
        this.rfidConnectionManager = rfidConnectionManager;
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
            if (isRfid(deviceCode)) {
                rfidConnectionManager.disconnect(deviceCode);
            } else if (isModbus(deviceCode)) {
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
            doConnect(deviceCode);
            return result(true, "连接成功");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/disconnect/{deviceCode}")
    public Map<String, Object> disconnect(@PathVariable String deviceCode) {
        try {
            doDisconnect(deviceCode);
            return result(true, "已断开");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/device/reconnect/{deviceCode}")
    public Map<String, Object> reconnect(@PathVariable String deviceCode) {
        try {
            if (isRfid(deviceCode)) {
                rfidConnectionManager.reconnect(deviceCode);
            } else if (isModbus(deviceCode)) {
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
            data.putAll(rfidConnectionManager.connectAllEnabled());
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
            data.putAll(rfidConnectionManager.status());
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

    // ==================== 变量点表 Excel 导入/导出 ====================

    /**
     * 导出设备点表为 Excel
     */
    @GetMapping("/variable/export/{deviceCode}")
    public ResponseEntity<byte[]> exportVariable(@PathVariable String deviceCode) {
        try {
            byte[] bytes = variableExcelService.exportVariables(deviceCode);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            String filename = URLEncoder.encode("点表_" + deviceCode + ".xlsx", "UTF-8");
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
            headers.setContentLength(bytes.length);
            return ResponseEntity.ok().headers(headers).body(bytes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 导出全部设备点表为 Excel
     */
    @GetMapping("/variable/export-all")
    public ResponseEntity<byte[]> exportAllVariable() {
        try {
            byte[] bytes = variableExcelService.exportAllVariables();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            String filename = URLEncoder.encode("全部设备点表.xlsx", "UTF-8");
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
            headers.setContentLength(bytes.length);
            return ResponseEntity.ok().headers(headers).body(bytes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 下载 Excel 导入模板
     */
    @GetMapping("/variable/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try {
            byte[] bytes = variableExcelService.downloadTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            String filename = URLEncoder.encode("变量点表导入模板.xlsx", "UTF-8");
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
            headers.setContentLength(bytes.length);
            return ResponseEntity.ok().headers(headers).body(bytes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 导入 Excel 点表到指定设备
     */
    @PostMapping("/variable/import/{deviceCode}")
    public Map<String, Object> importVariable(@PathVariable String deviceCode,
                                               @RequestParam("file") MultipartFile file) {
        try {
            Map<String, Object> importResult = variableExcelService.importVariables(deviceCode, file);
            if (importResult != null && importResult.get("successCount") != null) {
                variableService.reloadCache();
            }
            return ok("data", importResult);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 批量读取（实时值） ====================

    /**
     * 按变量名列表批量读取实时值（点表实时值列用）。
     * body: { deviceCode, varNames: [...] } → data: { varName: value }
     */
    @PostMapping("/variable/read-batch")
    public Map<String, Object> readVarsBatch(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            @SuppressWarnings("unchecked")
            List<String> varNames = (List<String>) body.get("varNames");
            if (deviceCode == null || deviceCode.isEmpty() || varNames == null || varNames.isEmpty()) {
                return fail("deviceCode 与 varNames 不能为空");
            }
            List<PlcVariableEntity> vars = new ArrayList<>();
            for (String name : varNames) {
                PlcVariableEntity v = variableService.getByVarName(deviceCode, name);
                if (v != null) {
                    vars.add(v);
                }
            }
            if (vars.isEmpty()) {
                return ok("data", new HashMap<String, Object>());
            }
            Map<String, Object> values = ioRouter.readVarsBatch(deviceCode, vars);
            return ok("data", values);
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
            statsService.recordWrite(deviceCode, true);
            return result(true, "写入成功");
        } catch (Exception e) {
            String deviceCode = (String) body.get("deviceCode");
            statsService.recordWrite(deviceCode, false);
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
            statsService.recordWrite(deviceCode, true);
            return result(true, "写入成功");
        } catch (Exception e) {
            String deviceCode = (String) body.get("deviceCode");
            statsService.recordWrite(deviceCode, false);
            return fail(e.getMessage());
        }
    }

    // ==================== 设备健康统计 ====================

    @GetMapping("/device/health/{deviceCode}")
    public Map<String, Object> deviceHealth(@PathVariable String deviceCode) {
        try {
            Map<String, Object> health = statsService.getDeviceHealth(deviceCode);
            return ok("data", health);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/device/health-all")
    public Map<String, Object> allDeviceHealth() {
        try {
            Map<String, Object> allHealth = statsService.getAllDeviceHealthList();
            return ok("data", allHealth);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 设备分组与批量控制 ====================

    /** 列出所有分组及设备数 */
    @GetMapping("/device/groups")
    public Map<String, Object> deviceGroups() {
        try {
            return ok("data", deviceService.listGroups());
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 批量设置设备分组 */
    @PostMapping("/device/group/set")
    public Map<String, Object> setDeviceGroup(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<String> deviceCodes = (List<String>) body.get("deviceCodes");
            String groupName = (String) body.get("groupName");
            deviceService.setGroup(deviceCodes, groupName);
            return result(true, "分组已更新");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 批量连接设备 */
    @PostMapping("/device/batch-connect")
    public Map<String, Object> batchConnect(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<String> deviceCodes = (List<String>) body.get("deviceCodes");
            List<String> success = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            if (deviceCodes != null) {
                for (String code : deviceCodes) {
                    try {
                        doConnect(code);
                        success.add(code);
                    } catch (Exception ex) {
                        failed.add(code + "(" + ex.getMessage() + ")");
                    }
                }
            }
            Map<String, Object> data = new HashMap<>();
            data.put("success", success);
            data.put("failed", failed);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 批量断开设备 */
    @PostMapping("/device/batch-disconnect")
    public Map<String, Object> batchDisconnect(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<String> deviceCodes = (List<String>) body.get("deviceCodes");
            List<String> success = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            if (deviceCodes != null) {
                for (String code : deviceCodes) {
                    try {
                        doDisconnect(code);
                        success.add(code);
                    } catch (Exception ex) {
                        failed.add(code + "(" + ex.getMessage() + ")");
                    }
                }
            }
            Map<String, Object> data = new HashMap<>();
            data.put("success", success);
            data.put("failed", failed);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 批量写值（向同一变量名的一组设备下发相同值） */
    @PostMapping("/device/batch-write")
    public Map<String, Object> batchWrite(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<String> deviceCodes = (List<String>) body.get("deviceCodes");
            String varName = (String) body.get("varName");
            Object value = body.get("value");
            if (varName == null || varName.isEmpty()) {
                return fail("varName 不能为空");
            }
            List<String> success = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            if (deviceCodes != null) {
                for (String code : deviceCodes) {
                    try {
                        ioRouter.writeVar(code, varName, value);
                        statsService.recordWrite(code, true);
                        success.add(code);
                    } catch (Exception ex) {
                        statsService.recordWrite(code, false);
                        failed.add(code + "(" + ex.getMessage() + ")");
                    }
                }
            }
            Map<String, Object> data = new HashMap<>();
            data.put("success", success);
            data.put("failed", failed);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 单设备连接逻辑（批量/单设备共用） */
    private void doConnect(String deviceCode) {
        if (isRfid(deviceCode)) {
            rfidConnectionManager.connect(deviceCode);
        } else if (isModbus(deviceCode)) {
            modbusConnectionManager.connect(deviceCode);
        } else {
            connectionManager.connect(deviceCode);
        }
        if (ioPollEngine != null) {
            ioPollEngine.resume(deviceCode);
        }
        statsService.recordConnect(deviceCode);
    }

    /** 单设备断开逻辑（批量/单设备共用） */
    private void doDisconnect(String deviceCode) {
        if (isRfid(deviceCode)) {
            rfidConnectionManager.disconnect(deviceCode);
        } else if (isModbus(deviceCode)) {
            modbusConnectionManager.disconnect(deviceCode);
            if ("MODBUS_IO".equalsIgnoreCase(deviceService.getByDeviceCode(deviceCode).getProtocol())) {
                ioModuleDriver.disconnect(deviceCode);
                if (ioPollEngine != null) {
                    ioPollEngine.pause(deviceCode);
                }
            }
        } else {
            connectionManager.disconnect(deviceCode);
        }
        statsService.recordDisconnect(deviceCode);
    }

    // ==================== 工具 ====================

    /** 按设备 protocol 判断是否为 Modbus 设备（路由连接管理用） */
    private boolean isModbus(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) return false;
        String proto = dev.getProtocol();
        return "MODBUS_TCP".equalsIgnoreCase(proto) || "MODBUS_IO".equalsIgnoreCase(proto);
    }

    /** 判断是否为 RFID 读写器设备（路由 ModbusRfidConnectionManager 用） */
    private boolean isRfid(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && "RFID_MODBUS".equalsIgnoreCase(dev.getProtocol());
    }

    /** 判断是否为 IO 模块设备（状态取 IO 轮询引擎，而非 Modbus 连接管理器） */
    private boolean isModbusIo(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && "MODBUS_IO".equalsIgnoreCase(dev.getProtocol());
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
        m.put("connected", isModbusIo(d.getDeviceCode())
                ? (ioPollEngine != null && ioPollEngine.isConnected(d.getDeviceCode()))
                : isRfid(d.getDeviceCode())
                        ? rfidConnectionManager.isConnected(d.getDeviceCode())
                        : isModbus(d.getDeviceCode())
                                ? modbusConnectionManager.isConnected(d.getDeviceCode())
                                : connectionManager.isConnected(d.getDeviceCode()));
        m.put("groupName", d.getGroupName());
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
