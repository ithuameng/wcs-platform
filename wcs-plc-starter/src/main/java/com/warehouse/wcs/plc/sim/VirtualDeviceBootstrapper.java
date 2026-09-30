package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 虚拟 PLC 设备启动装配器。
 *
 * <p>仿真模式下扫描 t_plc_device 的全部设备，为每台在进程内启动对应的协议服务器
 * （S7 → S7PlcSimEndpoint；MODBUS_TCP / MODBUS_IO → ModbusPlcSimEndpoint），
 * 预填点表初始值，并启动 {@link VirtualSignalEngine} 持续生成信号。
 * 随后现有驱动栈（S7Driver/ModbusDriver/IoModuleDriver）通过 127.0.0.1:port 直连即可。
 *
 * <p>开关：wcs.simulation.enabled=true 且 wcs.plc.enabled=true 时生效；
 * 可用 wcs.simulation.plc.enabled=false 单独关闭 PLC 仿真（AGV 仿真不受影响）。
 *
 * <p>端口被占用（如已运行真实仿真器/软件）时跳过该设备并记录告警，不阻塞启动。
 */
@Component
@ConditionalOnExpression("${wcs.simulation.enabled:false} && ${wcs.plc.enabled:true}")
public class VirtualDeviceBootstrapper {

    private static final Logger log = LoggerFactory.getLogger(VirtualDeviceBootstrapper.class);

    private static final Pattern DB_REF = Pattern.compile("DB(\\d+)\\.");

    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;
    private final VirtualPlcServer virtualPlcServer;

    @Value("${wcs.simulation.plc.enabled:true}")
    private boolean plcSimEnabled = true;

    private VirtualSignalEngine signalEngine;

    public VirtualDeviceBootstrapper(PlcDeviceService deviceService,
                                     PlcVariableService variableService,
                                     VirtualPlcServer virtualPlcServer) {
        this.deviceService = deviceService;
        this.variableService = variableService;
        this.virtualPlcServer = virtualPlcServer;
    }

    @PostConstruct
    public void bootstrap() {
        if (!plcSimEnabled) {
            log.info("[VirtualDeviceBootstrapper] wcs.simulation.plc.enabled=false，跳过 PLC 仿真");
            return;
        }
        List<PlcDeviceEntity> devices = deviceService.listAll();
        if (devices.isEmpty()) {
            log.info("[VirtualDeviceBootstrapper] t_plc_device 无设备，PLC 仿真未启动");
            return;
        }
        List<PlcDeviceEntity> simulated = new ArrayList<>();
        for (PlcDeviceEntity dev : devices) {
            try {
                startDevice(dev);
                simulated.add(dev);
            } catch (Exception e) {
                log.error("[VirtualDeviceBootstrapper] 启动虚拟PLC {} 失败: {}", dev.getDeviceCode(), e.getMessage());
            }
        }
        if (!simulated.isEmpty()) {
            signalEngine = new VirtualSignalEngine(virtualPlcServer, variableService);
            signalEngine.start(simulated);
        }
    }

    /**
     * 按当前 t_plc_device 重建全部虚拟 PLC（含点表预填）。
     *
     * <p>新增 / 删除 / 修改设备或点表后调用，无需重启服务。
     * 已注册端点先全部停止释放端口，再从库重建；随后重启信号引擎覆盖全部设备。
     */
    public synchronized Map<String, Object> refresh() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (!plcSimEnabled) {
            result.put("message", "wcs.simulation.plc.enabled=false，PLC 仿真未启用");
            return result;
        }
        if (signalEngine != null) {
            signalEngine.stop();
            signalEngine = null;
        }
        List<PlcSimEndpoint> previous = new ArrayList<>(virtualPlcServer.listAll());
        for (PlcSimEndpoint ep : previous) {
            virtualPlcServer.unregister(ep.getDeviceCode());
        }

        List<PlcDeviceEntity> devices = deviceService.listAll();
        List<String> started = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (PlcDeviceEntity dev : devices) {
            try {
                startDevice(dev);
                started.add(dev.getDeviceCode());
            } catch (Exception e) {
                skipped.add(dev.getDeviceCode() + "：" + e.getMessage());
            }
        }
        if (!started.isEmpty()) {
            signalEngine = new VirtualSignalEngine(virtualPlcServer, variableService);
            signalEngine.start(devices);
        }
        result.put("total", devices.size());
        result.put("started", started);
        result.put("skipped", skipped);
        log.info("[VirtualDeviceBootstrapper] 刷新完成：total={}, started={}, skipped={}",
                devices.size(), started.size(), skipped.size());
        return result;
    }

    @PreDestroy
    public void shutdown() {
        if (signalEngine != null) {
            signalEngine.stop();
        }
        virtualPlcServer.stopAll();
    }

    // ==================== 端点创建 ====================

    /**
     * 为单台设备创建并注册虚拟 PLC 端点，预填点表初始值。
     * 端口被占 / 协议不支持 / 点表异常时抛出，由调用方决定是否跳过。
     */
    public void startDevice(PlcDeviceEntity dev) {
        String proto = dev.getProtocol() == null ? "S7" : dev.getProtocol().toUpperCase();
        List<PlcVariableEntity> vars = variableService.getByDeviceCode(dev.getDeviceCode());

        switch (proto) {
            case "S7":
                createS7Endpoint(dev, vars);
                break;
            case "MODBUS_TCP":
            case "MODBUS_IO":
                createModbusEndpoint(dev, proto, vars);
                break;
            case "RFID_MODBUS":
                createModbusRfidEndpoint(dev, vars);
                break;
            default:
                throw new IllegalArgumentException("不支持的协议: " + proto);
        }
        if (signalEngine != null) {
            // 运行中补充新设备：让信号引擎也覆盖到它
            signalEngine.updateDevices(deviceService.listAll());
        }
    }

    private void createS7Endpoint(PlcDeviceEntity dev, List<PlcVariableEntity> vars) {
        int port = dev.getPort() != null ? dev.getPort() : 102;
        S7PlcSimEndpoint ep = new S7PlcSimEndpoint(dev.getDeviceCode(), port);
        // 确保点表引用的 DB 区存在（S7PLCServer 默认只有 DB1）
        if (vars != null) {
            for (PlcVariableEntity v : vars) {
                Matcher m = DB_REF.matcher(v.getVarAddress() == null ? "" : v.getVarAddress());
                while (m.find()) {
                    ep.ensureDbArea(Integer.parseInt(m.group(1)));
                }
            }
        }
        ep.start();
        virtualPlcServer.register(ep);
        seed(dev, ep, vars);
    }

    private void createModbusEndpoint(PlcDeviceEntity dev, String proto, List<PlcVariableEntity> vars) {
        int port = dev.getPort() != null ? dev.getPort() : 502;
        ModbusPlcSimEndpoint ep = new ModbusPlcSimEndpoint(dev.getDeviceCode(), port, proto, 2000);
        ep.start();
        virtualPlcServer.register(ep);
        seed(dev, ep, vars);
    }

    /**
     * Modbus TCP RFID 读写器仿真（RFID_MODBUS）：内嵌 ModbusTcpServer，
     * 驱动栈经 127.0.0.1:port 直连，0x0190 读返回盘点字节数、0x0200 区返回标签流。
     * 端口默认 502；与 MODBUS_TCP 仿真设备同机共存时请配置不同端口。
     */
    private void createModbusRfidEndpoint(PlcDeviceEntity dev, List<PlcVariableEntity> vars) {
        int port = dev.getPort() != null ? dev.getPort() : 502;
        ModbusRfidSimEndpoint ep = new ModbusRfidSimEndpoint(dev.getDeviceCode(), port);
        ep.start();
        virtualPlcServer.register(ep);
        // 端点内部定时生成标签数据（寄存器语义），无需预填
    }

    // ==================== 初始值预填 ====================

    private void seed(PlcDeviceEntity dev, PlcSimEndpoint ep, List<PlcVariableEntity> vars) {
        if (vars == null) {
            return;
        }
        int count = 0;
        for (PlcVariableEntity v : vars) {
            try {
                PlcDataType type = PlcDataType.of(v.getDataType());
                Object init = initialValue(dev.getProtocol(), v, type);
                ep.write(v.getVarAddress(), type, init);
                count++;
            } catch (Exception e) {
                log.debug("[VirtualDeviceBootstrapper] 预填 {}/{} 失败: {}",
                        dev.getDeviceCode(), v.getVarName(), e.getMessage());
            }
        }
        log.info("[VirtualDeviceBootstrapper] 设备 {} 预填 {} 个点位", dev.getDeviceCode(), count);
    }

    private Object initialValue(String protocol, PlcVariableEntity v, PlcDataType type) {
        String name = v.getVarName() == null ? "" : v.getVarName().toLowerCase();
        String proto = protocol == null ? "S7" : protocol.toUpperCase();

        if ("MODBUS_IO".equals(proto)) {
            if (type == PlcDataType.BOOL) {
                int idx = discreteIndex(v.getVarAddress());
                return idx >= 0 && idx % 2 == 0; // 初始隔路通光，方便直接看到差异
            }
            return typeDefault(type);
        }
        if (type == PlcDataType.BOOL) {
            if (name.contains("ready") || name.contains("run")) {
                return true;
            }
            return false;
        }
        if (type == PlcDataType.REAL || type == PlcDataType.LREAL) {
            if (name.contains("temp")) return 30.0f;
            if (name.contains("hum")) return 50.0f;
            if (name.contains("speed")) return 1450.0f;
            return 0.0f;
        }
        if (type == PlcDataType.INT || type == PlcDataType.UINT
                || type == PlcDataType.DINT || type == PlcDataType.UDINT) {
            return 0;
        }
        return typeDefault(type);
    }

    private Object typeDefault(PlcDataType type) {
        switch (type) {
            case BOOL:   return false;
            case BYTE:   return (byte) 0;
            case INT:    return (short) 0;
            case UINT:   return 0;
            case DINT:   return 0;
            case UDINT:  return 0L;
            case REAL:   return 0.0f;
            case LREAL:  return 0.0d;
            case STRING: return "";
            default:     return null;
        }
    }

    private int discreteIndex(String address) {
        if (address == null) {
            return -1;
        }
        Matcher m = Pattern.compile("^1[xX](\\d+)$").matcher(address.trim());
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }
}
