package com.warehouse.wcs.plc.modbus;

import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * IO 模块驱动——8 路光电传感器离散输入读取。
 *
 * <p>专门处理 MODBUS_IO 产品类型（功能码 02 离散输入）。
 * 相比 ModbusDriver，本驱动：
 *   - 只支持读离散输入（BOOL 类型 8 通道）
 *   - 不支持写操作（IO 模块为纯输入设备）
 *   - 通过 IoPollEngine 维护 ModbusTcp 连接
 *
 * <p>输入地址格式：
 *   - Boolean 地址为通道索引 0~7（简单数字，不携带面积前缀）
 *   - 也可支持 Modbus 标准地址: 1x0, 1x1, ..., 1x7
 *
 * <p>替代原有裸 Socket 的 IoModuleClient，纳入统一 Driver 体系。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class IoModuleDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(IoModuleDriver.class);

    /** 默认 8 通道标签 */
    private static final String[] DEFAULT_STATIONS = {
            "CH-01", "CH-02", "CH-03", "CH-04", "CH-05", "CH-06", "CH-07", "CH-08"
    };

    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;

    /** IO 模块 ModbusTcp 连接（由 IoPollEngine 初始化并维护） */
    private volatile ModbusTcp modbusClient;

    /** IO 模块 IP */
    private volatile String ioIp;
    /** IO 模块端口 */
    private volatile int ioPort = 10001;
    /** IO 模块 unitId */
    private volatile int ioUnitId = 1;

    /** 设备编码 → 站映射列表的缓存 */
    private final Map<String, List<String>> stationMappingCache = new HashMap<>();

    public IoModuleDriver(PlcDeviceService deviceService,
                          PlcVariableService variableService) {
        this.deviceService = deviceService;
        this.variableService = variableService;
    }

    @Override
    public String getProtocol() {
        return "MODBUS_IO";
    }

    /**
     * 由 IoPollEngine 初始化时调用，配置连接参数和 ModbusTcp 实例。
     */
    public void configure(String ip, int port, int unitId, ModbusTcp client) {
        this.ioIp = ip;
        this.ioPort = port;
        this.ioUnitId = unitId;
        this.modbusClient = client;
        log.info("[IoModuleDriver] 已配置 IO 模块 {}:{}, unitId={}", ip, port, unitId);
    }

    /**
     * 读取 IO 模块的指定离散输入通道。
     *
     * @param deviceCode 设备编码
     * @param address    通道地址，格式：0~7（通道索引）
     * @param type       必须为 BOOL
     * @param strLength  忽略
     * @return true=通光无货，false=遮挡有货
     */
    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        if (type != PlcDataType.BOOL) {
            throw new IllegalArgumentException("IO模块只支持BOOL类型读取");
        }
        int channelIndex = parseChannelIndex(address);
        int unitId = resolveUnitId(deviceCode);
        try {
            List<Boolean> bits = getClient().readDiscreteInput(unitId, 0, Math.max(channelIndex + 1, 8));
            return channelIndex < bits.size() ? bits.get(channelIndex) : false;
        } catch (Exception e) {
            log.error("IoModuleDriver 读取失败 device={}, channel={}: {}", deviceCode, channelIndex, e.getMessage());
            throw new RuntimeException("IO模块读取失败: " + e.getMessage(), e);
        }
    }

    /**
     * IO 模块不支持写操作。
     */
    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        throw new UnsupportedOperationException("IO模块（MODBUS_IO）为纯输入设备，不支持写操作");
    }

    /**
     * 批量读取所有 8 通道状态——一次 Modbus 请求读取全部 8 位。
     */
    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            int unitId = resolveUnitId(deviceCode);
            List<Boolean> bits = getClient().readDiscreteInput(unitId, 0, 8);
            List<String> stations = getStationMapping(deviceCode);

            for (int i = 0; i < 8; i++) {
                String label = i < stations.size() ? stations.get(i) : "CH-" + String.format("%02d", i + 1);
                result.put(label, i < bits.size() ? bits.get(i) : false);
            }
            result.put("_raw_bits", bits);
        } catch (Exception e) {
            log.warn("IoModuleDriver 批量读取失败 device={}: {}", deviceCode, e.getMessage());
            for (int i = 0; i < 8; i++) {
                String label = i < DEFAULT_STATIONS.length ? DEFAULT_STATIONS[i] : "CH-" + String.format("%02d", i + 1);
                result.put(label, null);
            }
        }
        return result;
    }

    /**
     * 获取设备的站映射标签列表。
     */
    public List<String> getStationMapping(String deviceCode) {
        return stationMappingCache.computeIfAbsent(deviceCode, code -> {
            List<PlcVariableEntity> vars = variableService.getByDeviceCode(code);
            if (vars != null && !vars.isEmpty()) {
                List<String> mapping = new ArrayList<>();
                for (PlcVariableEntity v : vars) {
                    if ("READ".equals(v.getReadWrite()) && "BOOL".equals(v.getDataType())) {
                        mapping.add(v.getVarName() != null ? v.getVarName() : "CH-" + v.getVarAddress());
                    }
                }
                if (mapping.size() >= 8) {
                    return mapping.subList(0, 8);
                }
            }
            return new CopyOnWriteArrayList<>(Arrays.asList(DEFAULT_STATIONS));
        });
    }

    /**
     * 更新站映射。
     */
    public void updateStationMapping(String deviceCode, List<String> stations) {
        stationMappingCache.put(deviceCode, new ArrayList<>(stations));
        log.info("IO模块站映射已更新 device={}, mapping={}", deviceCode, stations);
    }

    /**
     * 清除站映射缓存。
     */
    public void clearStationMapping(String deviceCode) {
        stationMappingCache.remove(deviceCode);
    }

    // ==================== 内部工具 ====================

    private ModbusTcp getClient() {
        ModbusTcp c = modbusClient;
        if (c == null) {
            throw new IllegalStateException("IO模块尚未配置连接（请检查 IoPollEngine 是否启动）");
        }
        return c;
    }

    /**
     * 解析通道索引。支持：
     *   "0"~"7" → 0~7
     *   "1x0"~"1x7" → 0~7
     */
    private int parseChannelIndex(String address) {
        String addr = address.trim();
        if (addr.toLowerCase().startsWith("1x")) {
            return Integer.parseInt(addr.substring(2));
        }
        return Integer.parseInt(addr);
    }

    private int resolveUnitId(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev != null && dev.getModbusUnitId() != null) {
            return dev.getModbusUnitId();
        }
        return ioUnitId;
    }
}
