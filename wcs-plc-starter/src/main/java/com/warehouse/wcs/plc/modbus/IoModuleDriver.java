package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IO 无线模块（光电传感器）驱动 —— 通过 Modbus-TCP 读离散输入（功能码 02）。
 *
 * <p>产品化要点：
 *   - <b>不再硬编码单设备</b>，连接参数（IP/端口/从站）来自 {@code t_plc_device}，
 *     因此「产品模板 → 设备实例」模型可直接驱动：建好 MODBUS_IO 产品 + 设备即可自动轮询。
 *   - 连接按 deviceCode 缓存到 {@link #clientMap}，每台物理 IO 模块独立一条链路。
 *   - {@link #readVarsBatch} 优先按传入的点表（vars）以「变量名」为键返回，使通用
 *     PlcPollEngine 也能消费；未传 vars 时回退到 8 通道 + 工位映射。
 */
@Service
public class IoModuleDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(IoModuleDriver.class);

    public static final String PROTOCOL = "MODBUS_IO";
    public static final int IO_CHANNELS = 8;
    private static final List<String> DEFAULT_STATIONS =
            Arrays.asList("CH-01", "CH-02", "CH-03", "CH-04", "CH-05", "CH-06", "CH-07", "CH-08");

    @Autowired(required = false)
    private PlcDeviceService deviceService;
    @Autowired(required = false)
    private PlcVariableService variableService;

    /** 每台设备的 Modbus 连接（按 deviceCode 缓存） */
    private final Map<String, ModbusTcp> clientMap = new ConcurrentHashMap<>();

    /** 工位映射缓存（设备级，按 deviceCode 缓存） */
    private final Map<String, List<String>> stationMappingCache = new ConcurrentHashMap<>();

    @Override
    public String getProtocol() {
        return PROTOCOL;
    }

    public boolean supportsBatchRead() {
        return true;
    }

    public boolean isConnected(String deviceCode) {
        ModbusTcp c = clientMap.get(deviceCode);
        return c != null && c.checkConnected();
    }

    /** 断开指定设备连接并清理缓存 */
    public void disconnect(String deviceCode) {
        ModbusTcp c = clientMap.remove(deviceCode);
        if (c != null) {
            try { c.close(); } catch (Exception ignored) {}
        }
        stationMappingCache.remove(deviceCode);
        log.info("IO 模块已断开: deviceCode={}", deviceCode);
    }

    /** 按设备建立/复用 Modbus 连接（连接参数来自 t_plc_device） */
    private ModbusTcp getClient(String deviceCode) {
        ModbusTcp c = clientMap.get(deviceCode);
        if (c != null) {
            return c;
        }
        synchronized (clientMap) {
            c = clientMap.get(deviceCode);
            if (c != null) {
                return c;
            }
            PlcDeviceEntity dev = deviceService != null ? deviceService.getByDeviceCode(deviceCode) : null;
            if (dev == null) {
                throw new IllegalStateException("IO 模块设备不存在: " + deviceCode);
            }
            int port = dev.getPort() != null ? dev.getPort() : 10001;
            int ct = dev.getConnectTimeout() != null ? dev.getConnectTimeout() : 3000;
            int rt = dev.getReceiveTimeout() != null ? dev.getReceiveTimeout() : 3000;
            ModbusTcp client = new ModbusTcp(dev.getIp(), port);
            client.setConnectTimeout(ct);
            client.setReceiveTimeout(rt);
            client.setEnableReconnect(true);
            try {
                client.connect();
            } catch (Exception e) {
                log.warn("IoModuleDriver 连接设备 {} 失败: {}", deviceCode, e.getMessage());
            }
            clientMap.put(deviceCode, client);
            return client;
        }
    }

    private int resolveUnitId(String deviceCode) {
        if (deviceService != null) {
            PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
            if (dev != null && dev.getModbusUnitId() != null) {
                return dev.getModbusUnitId();
            }
        }
        return 1;
    }

    private int parseBitIndex(String address) {
        if (address == null) {
            return -1;
        }
        String s = address.trim().toUpperCase();
        if (s.startsWith("I")) {
            s = s.substring(1);
        }
        if (s.contains(".")) {
            s = s.split("\\.")[1];
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        int unitId = resolveUnitId(deviceCode);
        int channel = parseBitIndex(address);
        if (channel < 0 || channel >= IO_CHANNELS) {
            throw new IllegalArgumentException("IO 通道超出范围: " + address);
        }
        try {
            List<Boolean> bits = getClient(deviceCode).readDiscreteInput(unitId, channel, 1);
            return (bits != null && !bits.isEmpty()) ? bits.get(0) : null;
        } catch (Exception e) {
            log.error("IO 读取失败 deviceCode={} channel={}: {}", deviceCode, channel, e.getMessage());
            throw new RuntimeException("IO 读取失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        int unitId = resolveUnitId(deviceCode);
        int coil = parseBitIndex(address);
        if (coil < 0) {
            throw new IllegalArgumentException("IO 线圈地址无效: " + address);
        }
        boolean value = Boolean.parseBoolean(String.valueOf(rawValue));
        try {
            getClient(deviceCode).writeCoil(unitId, coil, value);
        } catch (Exception e) {
            log.error("IO 写入失败 deviceCode={} coil={}: {}", deviceCode, coil, e.getMessage());
            throw new RuntimeException("IO 写入失败: " + e.getMessage(), e);
        }
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        int unitId = resolveUnitId(deviceCode);
        List<String> stations = getStationMapping(deviceCode);
        try {
            List<Boolean> bits = getClient(deviceCode).readDiscreteInput(unitId, 0, IO_CHANNELS);
            Map<String, Object> result = new LinkedHashMap<>();
            if (vars != null && !vars.isEmpty()) {
                for (PlcVariableEntity v : vars) {
                    int idx = parseBitIndex(v.getVarAddress());
                    if (idx < 0 || idx >= IO_CHANNELS) {
                        continue;
                    }
                    result.put(v.getVarName(), bits.get(idx));
                }
            } else {
                for (int i = 0; i < IO_CHANNELS; i++) {
                    String label = i < stations.size() ? stations.get(i) : "CH-" + String.format("%02d", i + 1);
                    result.put(label, bits.get(i));
                }
            }
            List<Integer> raw = new ArrayList<>();
            for (Boolean b : bits) {
                raw.add(b ? 1 : 0);
            }
            result.put("_raw_bits", raw);
            return result;
        } catch (Exception e) {
            log.error("IO 批量读取失败 deviceCode={}: {}", deviceCode, e.getMessage());
            throw new RuntimeException("IO 批量读取失败: " + e.getMessage(), e);
        }
    }

    /** 获取工位映射（优先缓存 → 设备点表 READ+BOOL 变量名 → 默认 8 通道） */
    public List<String> getStationMapping(String deviceCode) {
        if (stationMappingCache.containsKey(deviceCode)) {
            return stationMappingCache.get(deviceCode);
        }
        List<String> names = new ArrayList<>();
        if (variableService != null && deviceService != null
                && deviceService.getByDeviceCode(deviceCode) != null) {
            for (PlcVariableEntity v : variableService.getByDeviceCode(deviceCode)) {
                if ("READ".equals(v.getReadWrite()) && "BOOL".equalsIgnoreCase(v.getDataType())) {
                    names.add(v.getVarName());
                }
            }
        }
        if (names.size() != IO_CHANNELS) {
            return new ArrayList<>(DEFAULT_STATIONS);
        }
        return names;
    }

    public void updateStationMapping(String deviceCode, List<String> stations) {
        if (stations == null || stations.size() != IO_CHANNELS) {
            throw new IllegalArgumentException("工位映射必须为 " + IO_CHANNELS + " 个通道");
        }
        stationMappingCache.put(deviceCode, new ArrayList<>(stations));
        log.info("IO 工位映射已更新 deviceCode={} mapping={}", deviceCode, stations);
    }

    public void clearStationMapping(String deviceCode) {
        if (deviceCode == null) {
            stationMappingCache.clear();
        } else {
            stationMappingCache.remove(deviceCode);
        }
    }
}
