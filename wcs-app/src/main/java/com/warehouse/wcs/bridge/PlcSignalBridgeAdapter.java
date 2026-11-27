package com.warehouse.wcs.bridge;

import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.modbus.ModbusPlcIoService;
import com.warehouse.wcs.plc.s7.S7ReadWriteService;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import com.warehouse.wcs.plc.sim.VirtualPlcServer;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * PlcSignalBridge 适配器——把 wcs-plc-starter 的订阅/读写能力桥接给 wcs-orchestration。
 *
 * <p>订阅：转发 {@link PlcDataPublisher} 全量变量变更事件；
 * 读写：按设备 protocol 路由到 S7 / Modbus 双栈（protocol 为空默认 S7）；
 * 脉冲：写 value 后延迟 pulseMs 自动回写 "0"（单线程调度，不阻塞完成链）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcSignalBridgeAdapter implements PlcSignalBridge {

    private static final Logger log = LoggerFactory.getLogger(PlcSignalBridgeAdapter.class);

    private static final long SIM_SIGNAL_LOCK_MS = 30_000L;

    private final PlcDataPublisher publisher;
    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final S7ReadWriteService s7Service;
    private final ModbusPlcIoService modbusService;
    /** 仿真模式专用；生产环境无该 Bean，getIfAvailable() 返回 null */
    private final ObjectProvider<VirtualPlcServer> virtualPlcServerProvider;

    /** ACK 脉冲还原调度（单线程即可，量级极低） */
    private final ScheduledExecutorService pulseExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "plc-ack-pulse");
                t.setDaemon(true);
                return t;
            });

    public PlcSignalBridgeAdapter(PlcDataPublisher publisher,
                                  PlcDeviceService deviceService,
                                  PlcVariableService variableService,
                                  S7ReadWriteService s7Service,
                                  ModbusPlcIoService modbusService,
                                  ObjectProvider<VirtualPlcServer> virtualPlcServerProvider) {
        this.publisher = publisher;
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.s7Service = s7Service;
        this.modbusService = modbusService;
        this.virtualPlcServerProvider = virtualPlcServerProvider;
    }

    /** 仿真模式下锁定业务写入的通道，避免虚拟信号引擎覆盖任务信号 */
    private void lockSimChannel(String device, String varName) {
        try {
            VirtualPlcServer server = virtualPlcServerProvider.getIfAvailable();
            if (server == null) {
                return;
            }
            var variable = variableService.getByVarName(device, varName);
            if (variable != null) {
                server.lockChannel(device, variable.getVarAddress(), SIM_SIGNAL_LOCK_MS);
            }
        } catch (Exception ignored) {
            // 锁定失败不影响信号写入本身
        }
    }

    @Override
    public boolean isAvailable() {
        return true; // Bean 仅在 wcs.plc.enabled=true 时存在
    }

    @Override
    public void registerListener(SignalListener listener) {
        publisher.register(event -> {
            try {
                listener.onSignal(event.getDeviceCode(), event.getVarName(),
                        stringify(event.getValue()), stringify(event.getPreviousValue()));
            } catch (Exception e) {
                log.error("信号监听器回调异常: {}", event, e);
            }
        });
    }

    @Override
    public String readSignal(String device, String tag) {
        try {
            Object v = route(device).readVar(device, tag);
            return stringify(v);
        } catch (Exception e) {
            log.warn("readSignal 失败: device={}, tag={}, err={}", device, tag, e.getMessage());
            return null;
        }
    }

    @Override
    public void writeSignal(String device, String tag, String value, Long pulseMs) {
        route(device).writeVar(device, tag, value);
        lockSimChannel(device, tag);
        long pulse = pulseMs != null ? pulseMs : 0;
        if (pulse > 0) {
            pulseExecutor.schedule(() -> {
                try {
                    route(device).writeVar(device, tag, "0");
                    // 脉冲还原同样续锁，避免 0 值在下个仿真周期被动画覆盖
                    lockSimChannel(device, tag);
                    log.info("ACK 脉冲还原: device={}, tag={} → 0 (pulseMs={})", device, tag, pulse);
                } catch (Exception e) {
                    log.warn("ACK 脉冲还原失败: device={}, tag={}, err={}", device, tag, e.getMessage());
                }
            }, pulse, TimeUnit.MILLISECONDS);
        }
    }

    /** 变量读写统一视图（S7 / Modbus 两栈方法签名一致） */
    private interface PlcVarIo {
        Object readVar(String deviceCode, String varName);

        void writeVar(String deviceCode, String varName, Object rawValue);
    }

    /** 按设备 protocol 路由：S7（默认）/ MODBUS */
    private PlcVarIo route(String device) {
        boolean modbus = false;
        try {
            PlcDeviceEntity dev = deviceService.getByDeviceCode(device);
            String protocol = dev != null ? dev.getProtocol() : null;
            modbus = protocol != null && protocol.toUpperCase().contains("MODBUS");
            if (protocol == null) {
                log.debug("设备 protocol 为空，默认按 S7 处理: device={}", device);
            }
        } catch (Exception e) {
            log.warn("设备查询失败，默认按 S7 处理: device={}, err={}", device, e.getMessage());
        }
        return modbus ? wrap(this.modbusService) : wrap(this.s7Service);
    }

    private PlcVarIo wrap(S7ReadWriteService s) {
        return new PlcVarIo() {
            @Override
            public Object readVar(String deviceCode, String varName) {
                return s.readVar(deviceCode, varName);
            }

            @Override
            public void writeVar(String deviceCode, String varName, Object rawValue) {
                s.writeVar(deviceCode, varName, rawValue);
            }
        };
    }

    private PlcVarIo wrap(ModbusPlcIoService m) {
        return new PlcVarIo() {
            @Override
            public Object readVar(String deviceCode, String varName) {
                return m.readVar(deviceCode, varName);
            }

            @Override
            public void writeVar(String deviceCode, String varName, Object rawValue) {
                m.writeVar(deviceCode, varName, rawValue);
            }
        };
    }

    private static String stringify(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
