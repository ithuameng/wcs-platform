package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import com.warehouse.wcs.plc.sim.VirtualPlcServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** Modbus bit 地址：0x 线圈（可读写）/ 1x 离散输入（只读） */
    private static final Pattern MB_BIT_ADDR = Pattern.compile("^([01])[xX]([0-9]+)$");

    @Autowired(required = false)
    private PlcDeviceService deviceService;
    @Autowired(required = false)
    private PlcVariableService variableService;
    /** 仿真模式下注入虚拟 PLC 服务器：写离散输入(1x)时转发到虚拟内存，便于联调 */
    @Autowired(required = false)
    private VirtualPlcServer virtualPlcServer;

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
        // Modbus 标准地址：0xN 线圈 / 1xN 离散输入 → 取偏移
        Matcher m = MB_BIT_ADDR.matcher(s);
        if (m.matches()) {
            return Integer.parseInt(m.group(2));
        }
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

    /** 是否为 1x 离散输入（只读区，光电输入信号） */
    private boolean isDiscreteInput(String address) {
        if (address == null) {
            return false;
        }
        Matcher m = MB_BIT_ADDR.matcher(address.trim().toUpperCase());
        return m.matches() && "1".equals(m.group(1));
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
        int bit = parseBitIndex(address);
        if (bit < 0) {
            throw new IllegalArgumentException("IO 地址无效（应为 0x/1x 偏移或通道号）: " + address);
        }
        // 1x 离散输入是光电信号（只读区），标准 Modbus 无写离散输入功能码。
        // 仿真模式下转发到虚拟 PLC 内存，让前端手动写入/规则写入可直接控制光电状态。
        if (isDiscreteInput(address)) {
            if (virtualPlcServer != null && virtualPlcServer.get(deviceCode) != null) {
                virtualPlcServer.writeValue(deviceCode, address, type, rawValue);
                // 手动写入后锁定该通道，防止仿真信号引擎自动翻转覆盖
                virtualPlcServer.lockChannel(deviceCode, address, 60_000L);
                log.info("IO 离散输入(仿真)已写入并锁定60s deviceCode={} address={} value={}", deviceCode, address, rawValue);
                return;
            }
            throw new IllegalStateException("IO 离散输入(1x)为只读区，无法写入: " + address
                    + "（光电信号由传感器产生，请通过仿真接口写虚拟 PLC 内存）");
        }
        int unitId = resolveUnitId(deviceCode);
        boolean value = Boolean.parseBoolean(String.valueOf(rawValue));
        try {
            getClient(deviceCode).writeCoil(unitId, bit, value);
        } catch (Exception e) {
            log.error("IO 写入失败 deviceCode={} coil={}: {}", deviceCode, bit, e.getMessage());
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

    /** 获取工位映射（优先缓存 → 数据库持久化配置 → 设备点表 READ+BOOL 变量名 → 默认 8 通道） */
    public List<String> getStationMapping(String deviceCode) {
        if (stationMappingCache.containsKey(deviceCode)) {
            return stationMappingCache.get(deviceCode);
        }
        // 数据库持久化配置（重启后保留）
        if (deviceService != null) {
            PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
            if (dev != null) {
                List<String> fromDb = com.warehouse.wcs.plc.service.PlcDeviceService.parseStationMapping(dev.getStationMapping());
                if (fromDb != null) {
                    stationMappingCache.put(deviceCode, fromDb);
                    return fromDb;
                }
            }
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
        // 持久化到数据库，重启后端后仍保留
        if (deviceService != null) {
            try {
                deviceService.saveStationMapping(deviceCode, stations);
            } catch (Exception e) {
                log.warn("IO 工位映射持久化失败（仅内存生效） deviceCode={}: {}", deviceCode, e.getMessage());
            }
        }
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
