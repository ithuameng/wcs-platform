package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.modbus.IoModuleClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.*;

/**
 * IO 无线模块（光电传感器）REST API。
 *
 * <p>路径前缀：/api/io-module
 *
 * <p>功能：
 *   1. 连通性测试
 *   2. 读取 8 路离散输入原始值（bit0~bit7）
 *   3. 按工位映射读取传感器状态（通光/遮挡 + 占用/空闲）
 *
 * <p>使用裸 Socket Modbus TCP（功能码 02），适配非标端口的无线 IO 模块。
 */
@RestController
@RequestMapping("/api/io-module")
public class IoModuleController {

    private static final Logger log = LoggerFactory.getLogger(IoModuleController.class);

    /** 默认 8 通道标签 */
    private static final String[] DEFAULT_STATIONS = {
            "CH-01", "CH-02", "CH-03", "CH-04", "CH-05", "CH-06", "CH-07", "CH-08"
    };

    /** IO 轮询引擎（可能为 null，取决于 wcs.io-module.enabled 开关） */
    @Autowired(required = false)
    private IoPollEngine pollEngine;

    /**
     * 测试 IO 模块连通性。
     * GET /api/io-module/ping?ip=10.0.0.2&port=10001&unitId=1
     */
    @GetMapping("/ping")
    public Map<String, Object> ping(@RequestParam String ip,
                                    @RequestParam(defaultValue = "10001") int port,
                                    @RequestParam(defaultValue = "1") int unitId) {
        try {
            IoModuleClient client = new IoModuleClient(ip, port, unitId, 2000, 2000);
            boolean ok = client.testConnect();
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
     *
     * @return {"success":true, "data":{"bits":[1,1,0,1,1,0,1,0], "hex":"0xDA", "connected":true}}
     */
    @GetMapping("/raw")
    public Map<String, Object> readRaw(@RequestParam String ip,
                                       @RequestParam(defaultValue = "10001") int port,
                                       @RequestParam(defaultValue = "1") int unitId) {
        try {
            IoModuleClient client = new IoModuleClient(ip, port, unitId);
            int[] bits = client.readAllBits();

            int dataByte = bitsToByte(bits);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("bits", bits);
            data.put("hex", "0x" + Integer.toHexString(dataByte).toUpperCase());
            data.put("connected", true);
            return success(data);
        } catch (IOException e) {
            log.warn("IO模块读取失败 {}:{} — {}", ip, port, e.getMessage());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("connected", false);
            data.put("error", e.getMessage());
            return success(data);
        } catch (Exception e) {
            return fail("读取失败: " + e.getMessage());
        }
    }

    /**
     * 按工位映射读取传感器状态。
     * GET /api/io-module/status?ip=10.0.0.2&port=10001
     *
     * @param stations 自定义工位映射（逗号分隔），可选，默认用8工位映射
     */
    @GetMapping("/status")
    public Map<String, Object> readStatus(@RequestParam String ip,
                                          @RequestParam(defaultValue = "10001") int port,
                                          @RequestParam(defaultValue = "1") int unitId,
                                          @RequestParam(required = false) String stations) {
        try {
            String[] mapping = parseStations(stations);
            IoModuleClient client = new IoModuleClient(ip, port, unitId);
            Map<String, Map<String, Object>> statusMap = client.readStationStatus(mapping);

            // 汇总统计
            int occupiedCount = 0;
            for (Map<String, Object> s : statusMap.values()) {
                if (Boolean.TRUE.equals(s.get("occupied"))) occupiedCount++;
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("stations", statusMap);
            data.put("totalChannels", mapping.length);
            data.put("occupiedChannels", occupiedCount);
            data.put("idleChannels", mapping.length - occupiedCount);
            data.put("connected", true);
            return success(data);
        } catch (IOException e) {
            log.warn("IO模块读取失败 {}:{} — {}", ip, port, e.getMessage());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("connected", false);
            data.put("error", e.getMessage());
            return success(data);
        } catch (Exception e) {
            return fail("读取失败: " + e.getMessage());
        }
    }

    /**
     * 获取默认工位映射列表。
     * GET /api/io-module/stations
     */
    @GetMapping("/stations")
    public Map<String, Object> getDefaultStations() {
        // 优先使用引擎配置的站映射
        String[] stations = (pollEngine != null)
                ? pollEngine.getStationMapping().toArray(new String[0])
                : DEFAULT_STATIONS;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", stations.length);
        data.put("stations", stations);
        return success(data);
    }

    /**
     * 读取后台引擎缓存的最近一次通道状态（不触发新轮询）。
     * 仅当 wcs.io-module.enabled=true 且引擎运行时有效。
     * GET /api/io-module/engine
     *
     * @return 引擎运行状态 + 各通道缓存值
     */
    @GetMapping("/engine")
    public Map<String, Object> engineStatus() {
        if (pollEngine == null) {
            return fail("IO模块后台轮询引擎未启用（wcs.io-module.enabled=false）");
        }
        Map<Integer, Boolean> state = pollEngine.getCachedState();
        Map<String, Object> channels = new LinkedHashMap<>();
        List<String> mapping = pollEngine.getStationMapping();
        for (int i = 0; i < 8; i++) {
            String label = i < mapping.size() ? mapping.get(i) : "CH-" + String.format("%02d", i + 1);
            Boolean val = state.get(i);
            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("value", val);
            ch.put("occupied", val != null && !val);
            channels.put(label, ch);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ip", pollEngine.getIp());
        data.put("port", pollEngine.getPort());
        data.put("connected", pollEngine.isConnected());
        data.put("lastPollTime", pollEngine.getLastPollTime());
        data.put("lastError", pollEngine.getLastError());
        data.put("channels", channels);
        return success(data);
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

    private Map<String, Object> success(Map<String, Object> data) {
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
