package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.modbus.IoModuleDriver;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * IO 无线模块（光电传感器）REST API（产品化重构版）。
 *
 * <p>路径前缀：/api/io-module
 *
 * <p>产品化改进：
 *   - 底层使用 IoModuleDriver（通过 iot-communication 库的 ModbusTcp）替代裸 Socket
 *   - 支持工位映射的「保存」功能：POST /api/io-module/stations/save
 *   - 管理页加载时从服务端读取已保存的映射
 */
@RestController
@RequestMapping("/api/io-module")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class IoModuleController {

    private static final Logger log = LoggerFactory.getLogger(IoModuleController.class);

    /** 默认 8 通道标签 */
    private static final String[] DEFAULT_STATIONS = {
            "CH-01", "CH-02", "CH-03", "CH-04", "CH-05", "CH-06", "CH-07", "CH-08"
    };

    @Autowired(required = false)
    private IoPollEngine pollEngine;

    @Autowired
    private ModbusConnectionManager connectionManager;

    @Autowired
    private IoModuleDriver ioModuleDriver;

    @Autowired
    private PlcDeviceService deviceService;

    /**
     * 测试 IO 模块连通性。
     * GET /api/io-module/ping?ip=10.0.0.2&port=10001&unitId=1
     */
    @GetMapping("/ping")
    public Map<String, Object> ping(@RequestParam String ip,
                                    @RequestParam(defaultValue = "10001") int port,
                                    @RequestParam(defaultValue = "1") int unitId) {
        try {
            boolean ok = ModbusConnectionManager.testConnect(ip, port, 2000);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reachable", ok);
            data.put("ip", ip);
            data.put("port", port);
            return success(data);
        } catch (Exception e) {
            return fail("连通性测试失败: " + e.getMessage());
        }
    }

    /**
     * 读取 8 路离散输入原始 bit 值。
     * GET /api/io-module/raw?ip=10.0.0.2&port=10001
     */
    @GetMapping("/raw")
    public Map<String, Object> readRaw(@RequestParam String ip,
                                       @RequestParam(defaultValue = "10001") int port,
                                       @RequestParam(defaultValue = "1") int unitId) {
        if (ip == null || ip.trim().isEmpty() || port <= 0) {
            return fail("IP 或端口无效: ip=" + ip + ", port=" + port);
        }
        try {
            // 临时注册 + 连接
            connectionManager.registerDevice(ip, port, 3000, 3000);
            int[] bits = ModbusConnectionManager.readDiscreteInputs(ip, port, unitId, 0, 8);

            int dataByte = bitsToByte(bits);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("bits", bits);
            data.put("hex", "0x" + Integer.toHexString(dataByte).toUpperCase());
            data.put("connected", true);
            return success(data);
        } catch (Exception e) {
            return fail("读取失败: " + e.getMessage());
        }
    }

    /**
     * 按工位映射读取传感器状态。
     * GET /api/io-module/status?ip=10.0.0.2&port=10001&stations=CH-01,CH-02,...
     */
    @GetMapping("/status")
    public Map<String, Object> readStatus(@RequestParam String ip,
                                          @RequestParam(defaultValue = "10001") int port,
                                          @RequestParam(defaultValue = "1") int unitId,
                                          @RequestParam(required = false) String stations) {
        try {
            String[] mapping = parseStations(stations);
            connectionManager.registerDevice(ip, port, 3000, 3000);
            boolean[] bits = ModbusConnectionManager.readDiscreteInputsBoolArr(ip, port, unitId, 0, 8);

            Map<String, Map<String, Object>> statusMap = new LinkedHashMap<>();
            int occupiedCount = 0;
            for (int i = 0; i < mapping.length; i++) {
                boolean val = i < bits.length && bits[i];
                Map<String, Object> ch = new LinkedHashMap<>();
                ch.put("value", val);            // true=通光
                ch.put("occupied", !val);        // true=遮挡有货
                ch.put("index", i);
                statusMap.put(mapping[i], ch);
                if (!val) occupiedCount++;
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("stations", statusMap);
            data.put("totalChannels", mapping.length);
            data.put("occupiedChannels", occupiedCount);
            data.put("idleChannels", mapping.length - occupiedCount);
            data.put("connected", true);
            return success(data);
        } catch (Exception e) {
            return fail("读取失败: " + e.getMessage());
        }
    }

    /** 获取所有 MODBUS_IO 设备（供前端设备选择器） */
    @GetMapping("/devices")
    public Map<String, Object> listDevices() {
        List<Map<String, Object>> devices = new ArrayList<>();
        if (deviceService != null) {
            for (PlcDeviceEntity d : deviceService.listAll()) {
                if (!"MODBUS_IO".equalsIgnoreCase(d.getProtocol())) {
                    continue;
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deviceCode", d.getDeviceCode());
                m.put("deviceName", d.getDeviceName());
                m.put("ip", d.getIp());
                m.put("port", d.getPort());
                m.put("stationMapping", ioModuleDriver.getStationMapping(d.getDeviceCode()));
                devices.add(m);
            }
        }
        return success(devices);
    }

    /** 获取某设备的工位映射列表（deviceCode 缺省取第一个 MODBUS_IO 设备） */
    @GetMapping("/stations")
    public Map<String, Object> getDefaultStations(@RequestParam(required = false) String deviceCode) {
        String dc = resolveDeviceCode(deviceCode);
        List<String> stations = dc != null ? ioModuleDriver.getStationMapping(dc) : Arrays.asList(DEFAULT_STATIONS);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deviceCode", dc);
        data.put("count", stations.size());
        data.put("stations", stations);
        return success(data);
    }

    /**
     * 保存工位映射（设备级）。
     * POST /api/io-module/stations/save
     * Body: {"deviceCode":"...", "stations":["CH-01","CH-02",...]}
     */
    @PostMapping("/stations/save")
    public Map<String, Object> saveStations(@RequestBody Map<String, Object> body) {
        try {
            String deviceCode = (String) body.get("deviceCode");
            if (deviceCode == null || deviceCode.isEmpty()) {
                return fail("deviceCode 不能为空");
            }
            @SuppressWarnings("unchecked")
            List<String> stations = (List<String>) body.get("stations");
            if (stations == null || stations.isEmpty()) {
                return fail("stations 参数不能为空");
            }
            if (stations.size() != 8) {
                return fail("工位映射必须为 8 个通道");
            }

            ioModuleDriver.updateStationMapping(deviceCode, stations);
            log.info("工位映射已保存 deviceCode={} mapping={}", deviceCode, stations);

            return success(null);
        } catch (Exception e) {
            return fail("保存失败: " + e.getMessage());
        }
    }

    /** 读取后台引擎缓存的最近一次通道状态（设备级） */
    @GetMapping("/engine")
    public Map<String, Object> engineStatus(@RequestParam(required = false) String deviceCode) {
        String dc = resolveDeviceCode(deviceCode);
        if (dc == null) {
            return fail("无 MODBUS_IO 设备（请先在「产品模板」建 MODBUS_IO 产品并创建设备）");
        }
        if (pollEngine == null) {
            return fail("IO模块后台轮询引擎未启用（wcs.io-module.enabled=false）");
        }
        Map<Integer, Boolean> state = pollEngine.getCachedState(dc);
        List<String> mapping = pollEngine.getStationMapping(dc);
        List<Map<String, Object>> stationList = new ArrayList<>();
        int occupiedCount = 0;
        for (int i = 0; i < 8; i++) {
            String label = i < mapping.size() ? mapping.get(i) : "CH-" + String.format("%02d", i + 1);
            Boolean val = state.get(i);
            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("index", i);
            ch.put("value", val);
            ch.put("occupied", val != null && !val);
            ch.put("station", label);
            stationList.add(ch);
            if (val != null && !val) {
                occupiedCount++;
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deviceCode", dc);
        data.put("ip", pollEngine.getIp(dc));
        data.put("port", pollEngine.getPort(dc));
        data.put("connected", pollEngine.isConnected(dc));
        data.put("lastPollTime", pollEngine.getLastPollTime(dc));
        data.put("lastError", pollEngine.getLastError(dc));
        data.put("stations", stationList);
        data.put("totalChannels", 8);
        data.put("occupiedChannels", occupiedCount);
        data.put("idleChannels", 8 - occupiedCount);
        return success(data);
    }

    /** 解析 deviceCode：显式传入优先；否则取第一个 MODBUS_IO 设备 */
    private String resolveDeviceCode(String deviceCode) {
        if (deviceCode != null && !deviceCode.isEmpty()) {
            return deviceCode;
        }
        if (pollEngine != null) {
            return pollEngine.getFirstDeviceCode();
        }
        if (deviceService != null) {
            for (PlcDeviceEntity d : deviceService.listAll()) {
                if ("MODBUS_IO".equalsIgnoreCase(d.getProtocol())) {
                    return d.getDeviceCode();
                }
            }
        }
        return null;
    }

    // ==================== 工具 ====================

    private String[] parseStations(String stations) {
        if (stations == null || stations.trim().isEmpty()) {
            return DEFAULT_STATIONS;
        }
        return Arrays.stream(stations.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    private int bitsToByte(int[] bits) {
        int b = 0;
        for (int i = 0; i < Math.min(bits.length, 8); i++) {
            b |= (bits[i] & 1) << i;
        }
        return b;
    }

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
