package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * PLC 应用层心跳（P4-1）。
 *
 * <p>为什么需要：{@link com.warehouse.wcs.plc.engine.PlcPollEngine} 的离线判定依赖 pollEnable=1 的变量，
 * 因此<b>没有轮询变量的设备永远检测不到离线</b>——现场表现为"设备断网了，看板还是在线"。
 *
 * <p>探测范围（只补轮询的空缺，不重复劳动）：
 * <ul>
 *   <li>跳过已被轮询覆盖的设备（pollEnable=1 变量存在）——它们由轮询失败计数负责；</li>
 *   <li>跳过节拍内刚通信成功过的设备（静默未超 {@code heartbeatSilentTimeoutMs}）；</li>
 *   <li>其余设备主动探测一次。</li>
 * </ul>
 *
 * <p>探测手段按优先级：
 * <ol>
 *   <li>读该设备任一可读变量——真正过一遍协议栈，能反映"链路 + 设备响应"是否都活；</li>
 *   <li>无可读变量时退化为连接状态判定（{@code checkConnected}）。</li>
 * </ol>
 *
 * <p>探测结果统一交给 {@link DeviceOfflineDetector#onHeartbeat}，
 * 与轮询共用同一份 failStreak / 离线事件，不会出现两套在线状态。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcHeartbeatMonitor {

    private static final Logger log = LoggerFactory.getLogger(PlcHeartbeatMonitor.class);

    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final PlcIoRouter ioRouter;
    private final DeviceOfflineDetector offlineDetector;
    private final ModbusConnectionManager modbusConnectionManager;
    private final S7ConnectionManager s7ConnectionManager;
    private final com.warehouse.wcs.plc.opcua.OpcUaConnectionManager opcUaConnectionManager;
    private final PlcReliabilityConfig reliability;
    /** 心跳总开关（wcs.plc.reliability.heartbeat-enabled） */
    private final boolean enabled;

    public PlcHeartbeatMonitor(PlcDeviceService deviceService,
                               PlcVariableService variableService,
                               PlcIoRouter ioRouter,
                               DeviceOfflineDetector offlineDetector,
                               ModbusConnectionManager modbusConnectionManager,
                               S7ConnectionManager s7ConnectionManager,
                               com.warehouse.wcs.plc.opcua.OpcUaConnectionManager opcUaConnectionManager,
                               PlcReliabilityConfig reliability,
                               @Value("${wcs.plc.reliability.heartbeat-enabled:true}") boolean enabled) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.ioRouter = ioRouter;
        this.offlineDetector = offlineDetector;
        this.modbusConnectionManager = modbusConnectionManager;
        this.s7ConnectionManager = s7ConnectionManager;
        this.opcUaConnectionManager = opcUaConnectionManager;
        this.reliability = reliability;
        this.enabled = enabled;
    }

    /**
     * 心跳探测节拍。
     *
     * <p>首延迟默认 15s，等启动期的 connectAllEnabled 完成，避免把"启动中"误判成离线。
     */
    @Scheduled(initialDelayString = "${wcs.plc.reliability.heartbeat-initial-delay-ms:15000}",
               fixedDelayString = "${wcs.plc.reliability.heartbeat-interval-ms:5000}")
    public void probe() {
        if (!enabled) {
            return;
        }
        List<PlcDeviceEntity> devices = deviceService.listAll();
        if (devices == null || devices.isEmpty()) {
            return;
        }

        // 已被轮询覆盖的设备交给 PlcPollEngine，不重复探测
        Set<String> polled = new HashSet<>();
        List<PlcVariableEntity> pollVars = variableService.listPollEnabled();
        if (pollVars != null) {
            for (PlcVariableEntity v : pollVars) {
                polled.add(v.getDeviceCode());
            }
        }

        long now = System.currentTimeMillis();
        long silentTimeout = reliability.getHeartbeatSilentTimeoutMs();
        int probed = 0;
        int failed = 0;

        for (PlcDeviceEntity dev : devices) {
            if (Boolean.FALSE.equals(dev.getEnabled())) {
                continue;
            }
            String code = dev.getDeviceCode();
            if (polled.contains(code)) {
                continue;
            }
            // 静默未超时不探测：说明近期有通信，链路正常
            Long lastOk = offlineDetector.getLastSuccessAt(code);
            if (lastOk != null && now - lastOk < silentTimeout) {
                continue;
            }
            probed++;
            String failure = probeDevice(dev);
            if (failure == null) {
                offlineDetector.onHeartbeat(code, true, null);
            } else {
                failed++;
                offlineDetector.onHeartbeat(code, false, failure);
            }
        }

        if (probed > 0) {
            log.info("PLC 心跳探测完成: 探测 {} 台，失败 {} 台", probed, failed);
        }
    }

    /**
     * 探测单台设备。
     *
     * @return {@code null} 表示通信正常；否则返回失败原因
     */
    private String probeDevice(PlcDeviceEntity dev) {
        String code = dev.getDeviceCode();
        List<PlcVariableEntity> vars = variableService.getByDeviceCode(code);
        if (vars != null) {
            for (PlcVariableEntity v : vars) {
                if (!isReadable(v.getReadWrite())) {
                    continue;
                }
                try {
                    ioRouter.read(code, v.getVarAddress(),
                            PlcDataType.of(v.getDataType()), v.getStrLength());
                    return null;
                } catch (Exception e) {
                    return "心跳读取 " + v.getVarName() + " 失败: " + e.getMessage();
                }
            }
        }
        // 没有任何可读变量：退化为连接状态判定
        String proto = dev.getProtocol();
        boolean connected;
        if ("MODBUS_TCP".equalsIgnoreCase(proto)) {
            connected = modbusConnectionManager.isConnected(code);
        } else if ("OPC_UA".equalsIgnoreCase(proto)) {
            connected = opcUaConnectionManager.isConnected(code);
        } else {
            connected = s7ConnectionManager.isConnected(code);
        }
        return connected ? null : "无可用心跳变量且连接未建立";
    }

    /** 只读与读写变量可用于心跳；方向为空按可读处理（探测本身不写，无风险） */
    private boolean isReadable(String readWrite) {
        if (readWrite == null || readWrite.trim().isEmpty()) {
            return true;
        }
        return "READ".equalsIgnoreCase(readWrite) || "READ_WRITE".equalsIgnoreCase(readWrite);
    }
}
