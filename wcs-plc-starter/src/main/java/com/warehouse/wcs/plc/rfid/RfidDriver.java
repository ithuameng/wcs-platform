package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.sim.VirtualPlcServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RFID 读写器驱动。
 *
 * <p>协议标识：RFID
 *
 * <p>变量地址约定（对应 t_plc_variable.var_address）：
 * <pre>
 *   EPC           → 当前读取到的 EPC 标签 ID（STRING，仅返回单个标签）
 *   ALL_EPCS      → 所有可见标签的 EPC，逗号分隔（STRING，如 "E280116060000201,E280116060000205"）
 *   ANTENNA       → 天线端口号（INT）
 *   RSSI          → 信号强度（INT，单位 dBm）
 *   TAG_COUNT     → 最近一次盘点读取到的标签数量（INT）
 *   LAST_READ_EPC → 最近一次读取的 EPC（STRING）
 *   LAST_READ_TIME → 最近一次读取时间（STRING，格式 HH:mm:ss.SSS）
 *   INVENTORY     → 触发盘点命令（WRITE 类型，写入 true 触发一次盘点）
 * </pre>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(RfidDriver.class);

    @Autowired(required = false)
    private VirtualPlcServer virtualPlcServer;

    @Value("${wcs.simulation.enabled:false}")
    private boolean simulationEnabled;

    @Override
    public String getProtocol() {
        return "RFID";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        // 仿真模式：从虚拟 PLC 内存读取
        if (simulationEnabled && virtualPlcServer != null && virtualPlcServer.isAlive(deviceCode)) {
            return virtualPlcServer.readValue(deviceCode, address, type, strLength);
        }

        // TODO: 对接真实 RFID 读写器
        // 根据实际设备协议选择实现方式：
        //
        // 方案一：LLRP 协议（EPCglobal 标准，适合 Impinj/Zebra 等主流 UHF 读写器）
        //   - 依赖：org.llrp:llrp-toolkit 或厂商 SDK
        //   - 流程：建立 TCP 连接 → RO_SPEC 配置 → 上报标签报告 → 解析 EPC/RSSI/ANTENNA
        //   - 参考：Impinj Octane SDK / Zebra RFID SDK
        //
        // 方案二：Modbus TCP（适合工业现场集成）
        //   - 通过 Modbus 保持寄存器读取标签数据
        //   - 地址映射参考设备手册
        //
        // 方案三：厂商私有 SDK（海康/大华/博思得等）
        //   - 集成厂商提供的 Java SDK
        //   - 通常通过 TCP/UDP 或串口通信
        //
        // 示例接入框架（以 LLRP 为例）：
        //   LLRPConnector connector = new LLRPConnector(deviceIp, port);
        //   TagReport report = connector.inventory();
        //   return extractValue(report, address);

        throw new UnsupportedOperationException(
                "RFID 真实协议尚未实现，请先启用仿真模式 (wcs.simulation.enabled=true) " +
                "或在 RfidDriver 中接入真实 RFID 读写器 SDK");
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        // 仿真模式：写入虚拟 PLC 内存
        if (simulationEnabled && virtualPlcServer != null && virtualPlcServer.get(deviceCode) != null) {
            virtualPlcServer.writeValue(deviceCode, address, type, rawValue);
            log.info("RFID(仿真) 写入 device={} address={} value={}", deviceCode, address, rawValue);
            return;
        }

        // TODO: 对接真实 RFID 读写器
        // 写入命令（如 INVENTORY 触发盘点、写入标签数据等）
        if ("INVENTORY".equalsIgnoreCase(address)) {
            // 触发盘点：向读写器发送盘点命令
            // 真实实现示例：
            //   LLRPConnector connector = getConnector(deviceCode);
            //   connector.startInventory();
            throw new UnsupportedOperationException(
                    "RFID 真实协议写入尚未实现，请先启用仿真模式");
        }

        log.warn("RFID 驱动暂不支持写入 address={}", address);
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new HashMap<>();
        for (PlcVariableEntity v : vars) {
            try {
                Object value = read(deviceCode, v.getVarAddress(),
                        PlcDataType.of(v.getDataType()), v.getStrLength());
                result.put(v.getVarName(), value);
            } catch (Exception e) {
                log.warn("RFID 批量读取失败 varName={}: {}", v.getVarName(), e.getMessage());
                result.put(v.getVarName(), null);
            }
        }
        return result;
    }
}