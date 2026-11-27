package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.core.PlcLatestValueCache;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.sim.VirtualPlcServer;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcDeviceStatsService;
import com.warehouse.wcs.plc.service.PlcVariableExcelService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.springframework.beans.factory.ObjectProvider;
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
    private final com.warehouse.wcs.plc.opcua.OpcUaConnectionManager opcUaConnectionManager;
    private final PlcIoRouter ioRouter;
    private final PlcLatestValueCache valueCache;
    /** 仿真服务器仅在仿真模式装配；生产环境 getIfAvailable() 返回 null */
    private final ObjectProvider<VirtualPlcServer> virtualPlcServerProvider;

    /** 手动写值后暂停信号引擎覆盖的时长（30s 足够人工调试观察，过期自动恢复动画） */
    private static final long SIM_MANUAL_LOCK_MS = 30_000L;

    public PlcController(PlcDeviceService deviceService,
                         PlcVariableService variableService,
                         PlcVariableExcelService variableExcelService,
                         PlcDeviceStatsService statsService,
                         S7ConnectionManager connectionManager,
                         ModbusConnectionManager modbusConnectionManager,
                         com.warehouse.wcs.plc.opcua.OpcUaConnectionManager opcUaConnectionManager,
                         PlcIoRouter ioRouter,
                         PlcLatestValueCache valueCache,
                         ObjectProvider<VirtualPlcServer> virtualPlcServerProvider) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.variableExcelService = variableExcelService;
        this.statsService = statsService;
        this.connectionManager = connectionManager;
        this.modbusConnectionManager = modbusConnectionManager;
        this.opcUaConnectionManager = opcUaConnectionManager;
        this.ioRouter = ioRouter;
        this.valueCache = valueCache;
        this.virtualPlcServerProvider = virtualPlcServerProvider;
    }

    /** 仿真模式下锁定被手动写入的通道，避免虚拟信号引擎在下一个 500ms 周期覆盖 */
    private void lockSimChannel(String deviceCode, String address) {
        try {
            VirtualPlcServer server = virtualPlcServerProvider.getIfAvailable();
            if (server != null) {
                server.lockChannel(deviceCode, address, SIM_MANUAL_LOCK_MS);
            }
        } catch (Exception ignored) {
            // 锁定失败不影响写值本身
        }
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
            doDisconnect(deviceCode);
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
            doDisconnect(deviceCode);
            doConnect(deviceCode);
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
            for (PlcDeviceEntity d : deviceService.listAll()) {
                if (!"OPC_UA".equalsIgnoreCase(d.getProtocol())) continue;
                try {
                    opcUaConnectionManager.connect(d.getDeviceCode());
                    data.put(d.getDeviceCode(), "connected");
                } catch (Exception e) {
                    data.put(d.getDeviceCode(), "failed: " + e.getMessage());
                }
            }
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
            for (Map<String, Object> s : opcUaConnectionManager.statusAll()) {
                String code = String.valueOf(s.get("deviceCode"));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("deviceCode", code);
                item.put("connected", s.get("connected"));
                item.put("lastError", s.get("lastError"));
                data.put(code, item);
            }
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
            List<PlcVariableEntity> vars = new ArrayList<>();
            for (PlcVariableEntity v : variableService.listAll()) {
                if (deviceCode != null && !deviceCode.equals(v.getDeviceCode())) {
                    continue;
                }
                vars.add(v);
            }
            // 缓存来自 ConcurrentHashMap，顺序不稳定；对外返回时按变量名升序，保证点表页面展示有序
            vars.sort(Comparator.comparing(PlcVariableEntity::getVarName,
                    Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcVariableEntity v : vars) {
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
     *
     * <p>采集引擎覆盖的变量（pollEnable=1）直接取 {@link PlcLatestValueCache} 最新值，
     * 命中即零 PLC 通讯；缓存未命中（WRITE-only / 未启用轮询）的变量才回源真实读。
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
            Map<String, Object> values = new LinkedHashMap<>();
            List<PlcVariableEntity> missing = new ArrayList<>();
            for (PlcVariableEntity v : vars) {
                Object cached = valueCache.get(deviceCode, v.getVarName());
                if (cached != null) {
                    values.put(v.getVarName(), cached);
                } else {
                    missing.add(v);
                }
            }
            if (!missing.isEmpty()) {
                values.putAll(ioRouter.readVarsBatch(deviceCode, missing));
            }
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
            // 仿真模式：锁定通道，防止虚拟信号引擎立即覆盖手动写入值
            lockSimChannel(deviceCode, address);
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
            // 仿真模式：按变量名取地址并锁定，防止信号引擎覆盖；同时刷新实时值缓存
            PlcVariableEntity variable = variableService.getByVarName(deviceCode, varName);
            if (variable != null) {
                lockSimChannel(deviceCode, variable.getVarAddress());
            }
            valueCache.put(deviceCode, varName, value);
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
                        // 仿真模式：每台设备都锁定通道并刷新缓存
                        PlcVariableEntity variable = variableService.getByVarName(code, varName);
                        if (variable != null) {
                            lockSimChannel(code, variable.getVarAddress());
                        }
                        valueCache.put(code, varName, value);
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
        String proto = protoOf(deviceCode);
        if ("MODBUS_TCP".equalsIgnoreCase(proto)) {
            modbusConnectionManager.connect(deviceCode);
        } else if ("OPC_UA".equalsIgnoreCase(proto)) {
            opcUaConnectionManager.connect(deviceCode);
        } else {
            connectionManager.connect(deviceCode);
        }
        statsService.recordConnect(deviceCode);
    }

    /** 单设备断开逻辑（批量/单设备共用） */
    private void doDisconnect(String deviceCode) {
        String proto = protoOf(deviceCode);
        if ("MODBUS_TCP".equalsIgnoreCase(proto)) {
            modbusConnectionManager.disconnect(deviceCode);
        } else if ("OPC_UA".equalsIgnoreCase(proto)) {
            opcUaConnectionManager.disconnect(deviceCode);
        } else {
            connectionManager.disconnect(deviceCode);
        }
        statsService.recordDisconnect(deviceCode);
    }

    /** 按设备编码取协议（不存在按 S7 兜底） */
    private String protoOf(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && dev.getProtocol() != null ? dev.getProtocol() : "S7";
    }

    // ==================== 工具 ====================

    /** 按设备 protocol 判断是否为 Modbus 设备（路由连接管理用） */
    private boolean isModbus(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) return false;
        String proto = dev.getProtocol();
        return "MODBUS_TCP".equalsIgnoreCase(proto);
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
        String proto = d.getProtocol();
        boolean connected;
        if ("MODBUS_TCP".equalsIgnoreCase(proto)) {
            connected = modbusConnectionManager.isConnected(d.getDeviceCode());
        } else if ("OPC_UA".equalsIgnoreCase(proto)) {
            connected = opcUaConnectionManager.isConnected(d.getDeviceCode());
        } else {
            connected = connectionManager.isConnected(d.getDeviceCode());
        }
        m.put("connected", connected);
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
