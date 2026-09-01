package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 虚拟信号引擎——按点表持续生成"像真实 PLC"的信号，驱动轮询/规则/事件链路。
 *
 * <p>纯内存动画，写入 {@link VirtualPlcServer} 管理的端点内存；驱动栈（PlcPollEngine /
 * IoPollEngine）读到变化后照常发布 PlcDataEvent，规则引擎照常评估。
 * 若业务把服务器 stop（故障注入），本引擎自动跳过该设备，驱动读到断连。
 *
 * <p>动画规则（按变量名关键词匹配，全部配置化无关）：
 * <pre>
 *   temp    → 温度爬升回落正弦（S7 30~95℃ 触发超温报警；MODBUS 20~30℃ 环境温）
 *   hum     → 环境湿度摆动 30~70%
 *   speed   → 电机转速 1450±35 rpm
 *   fault   → 故障码，小概率非 0
 *   ready   → 系统就绪恒 true
 *   run     → 输送线运行：startCmd 置 1 后为 true，stopCmd 置 1 后为 false
 *   arrived → AGV 到位：5s 置位 / 5s 复位 方波
 *   MODBUS_IO → 8 路光电离散输入按各自周期错相翻转
 * </pre>
 */
public class VirtualSignalEngine {

    private static final Logger log = LoggerFactory.getLogger(VirtualSignalEngine.class);

    private static final Pattern MB_BIT_ADDR = Pattern.compile("^1[xX](\\d+)$");
    private static final long TICK = 500;

    private final VirtualPlcServer plcServer;
    private final PlcVariableService variableService;
    private final java.util.Random random = new java.util.Random();

    private final Map<String, Boolean> lastRunState = new ConcurrentHashMap<>();
    private final Map<String, Long> startTime = new ConcurrentHashMap<>();

    private volatile List<PlcDeviceEntity> devices = java.util.Collections.emptyList();
    private ScheduledExecutorService scheduler;

    public VirtualSignalEngine(VirtualPlcServer plcServer, PlcVariableService variableService) {
        this.plcServer = plcServer;
        this.variableService = variableService;
    }

    public void start(List<PlcDeviceEntity> devices) {
        if (devices == null || devices.isEmpty()) {
            return;
        }
        this.devices = devices;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "virtual-plc-signal");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(this::animate, 1000, TICK, TimeUnit.MILLISECONDS);
        log.info("[VirtualSignalEngine] 信号引擎已启动，共 {} 台虚拟PLC设备", devices.size());
    }

    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        log.info("[VirtualSignalEngine] 信号引擎已停止");
    }

    /** 运行中替换设备快照（新增/删除设备后调用，下次 tick 生效） */
    public void updateDevices(List<PlcDeviceEntity> devices) {
        this.devices = devices == null ? java.util.Collections.emptyList() : devices;
    }

    // ==================== 动画主循环 ====================

    private void animate() {
        for (PlcDeviceEntity dev : devices) {
            String code = dev.getDeviceCode();
            PlcSimEndpoint ep = plcServer.get(code);
            if (ep == null || !ep.isAlive()) {
                continue; // 服务器被停（断连故障注入）时跳过
            }
            long t = startTime.computeIfAbsent(code, k -> System.currentTimeMillis());
            try {
                animateDevice(dev, variableService.getByDeviceCode(code), t);
            } catch (Exception e) {
                log.debug("[VirtualSignalEngine] 设备 {} 动画异常: {}", code, e.getMessage());
            }
        }
    }

    private void animateDevice(PlcDeviceEntity dev, List<PlcVariableEntity> vars, long t) {
        if (vars == null || vars.isEmpty()) {
            return;
        }
        String code = dev.getDeviceCode();
        String proto = protocol(dev);
        Boolean startCmd = readCommandBit(code, vars, "start");
        Boolean stopCmd = readCommandBit(code, vars, "stop");

        for (PlcVariableEntity v : vars) {
            if (isWriteOnly(v)) {
                continue; // 业务→PLC 的命令位不主动动画
            }
            Object val = nextValue(code, proto, v, t, startCmd, stopCmd);
            if (val == null) {
                continue;
            }
            // 手动写入过的通道在锁定期内不再被动画覆盖
            if (plcServer.isLocked(code, v.getVarAddress())) {
                continue;
            }
            try {
                plcServer.writeValue(code, v.getVarAddress(), PlcDataType.of(v.getDataType()), val);
            } catch (Exception e) {
                log.debug("[VirtualSignalEngine] 写入失败 {} {}: {}",
                        code, v.getVarAddress(), e.getMessage());
            }
        }
    }

    // ==================== 单变量取值 ====================

    private Object nextValue(String code, String proto, PlcVariableEntity v, long t,
                             Boolean startCmd, Boolean stopCmd) {
        String name = v.getVarName() == null ? "" : v.getVarName().toLowerCase();
        PlcDataType type = PlcDataType.of(v.getDataType());

        if ("MODBUS_IO".equals(proto)) {
            int idx = discreteIndex(v.getVarAddress());
            if (idx < 0 || type != PlcDataType.BOOL) {
                return null;
            }
            long period = 3000L + idx * 700L;            // 每通道周期不同
            long offset = idx * 1500L;                   // 错相，避免 8 路同时翻转
            return ((t + offset) / period) % 2 == 0;
        }

        if (type == PlcDataType.BOOL) {
            if (name.contains("run")) {
                return computeRun(code, startCmd, stopCmd);
            }
            if (name.contains("ready")) {
                return true;
            }
            if (name.contains("arrived")) {
                return ((t / 10000L) % 2) == 0;          // 5s 置位 / 5s 复位
            }
            return null;
        }

        if (name.contains("temp")) {
            boolean mb = "MODBUS_TCP".equals(proto);
            double base = mb ? 25 : 62.5;
            double amp = mb ? 5 : 32.5;                  // S7: 30~95℃
            long period = mb ? 60000 : 90000;
            double val = base + amp * Math.sin(2 * Math.PI * t / period) + random.nextGaussian() * 0.3;
            return quantize(val, type);
        }
        if (name.contains("hum")) {
            double val = 50 + 20 * Math.sin(2 * Math.PI * t / 90000) + random.nextGaussian() * 0.5;
            return quantize(val, type);
        }
        if (name.contains("speed")) {
            double val = 1450 + 35 * Math.sin(2 * Math.PI * t / 5000) + random.nextGaussian() * 2;
            return quantize(val, type);
        }
        if (name.contains("fault")) {
            return random.nextInt(300) == 0 ? 1 : 0;     // 大部分时间 0，偶发故障码
        }
        return null;
    }

    /** 命令位回显：startCmd=1 → run=true；stopCmd=1 → run=false；否则保持上次 */
    private boolean computeRun(String code, Boolean startCmd, Boolean stopCmd) {
        boolean run = Boolean.TRUE.equals(lastRunState.get(code));
        if (Boolean.TRUE.equals(startCmd)) {
            run = true;
        }
        if (Boolean.TRUE.equals(stopCmd)) {
            run = false;
        }
        lastRunState.put(code, run);
        return run;
    }

    // ==================== 工具 ====================

    private boolean isWriteOnly(PlcVariableEntity v) {
        String rw = v.getReadWrite();
        return rw != null && "WRITE".equalsIgnoreCase(rw.trim());
    }

    private Boolean readCommandBit(String code, List<PlcVariableEntity> vars, String keyword) {
        for (PlcVariableEntity v : vars) {
            String n = v.getVarName() == null ? "" : v.getVarName().toLowerCase();
            if (n.contains(keyword)) {
                try {
                    Object val = plcServer.readValue(code, v.getVarAddress(), PlcDataType.BOOL, null);
                    if (val instanceof Boolean) {
                        return (Boolean) val;
                    }
                    return Boolean.valueOf(String.valueOf(val));
                } catch (Exception e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** MODBUS_IO 离散输入 1xN → N；非 1x 地址返回 -1 */
    private int discreteIndex(String address) {
        if (address == null) {
            return -1;
        }
        Matcher m = MB_BIT_ADDR.matcher(address.trim());
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    private Object quantize(double val, PlcDataType type) {
        if (type == PlcDataType.REAL || type == PlcDataType.LREAL) {
            return (float) (Math.round(val * 10) / 10.0);
        }
        return (int) Math.round(val);
    }

    private String protocol(PlcDeviceEntity dev) {
        return dev.getProtocol() == null ? "S7" : dev.getProtocol().toUpperCase();
    }
}
