package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * RFID 读写器仿真端点。
 *
 * <p>在内存中维护一份虚拟标签数据，模拟 RFID 读写器盘点的行为：
 * <ul>
 *   <li>每隔 2 秒随机刷新可见标签列表</li>
 *   <li>标签数量在 1~5 之间随机变化，模拟真实环境下标签进出读写范围</li>
 *   <li>EPC 从预定义的标签池中随机选取</li>
 *   <li>支持多标签读取：ALL_EPCS 返回逗号分隔的所有可见标签 EPC</li>
 *   <li>ANTENNA / RSSI / TAG_COUNT 等辅助字段同步更新</li>
 *   <li>写入 INVENTORY=true 可立即触发一次盘点刷新</li>
 * </ul>
 *
 * <p>注意：RFID 无标准协议服务器（不像 S7/Modbus 有内嵌 TCP 服务器），
 * 本端点直接通过 {@link VirtualPlcServer} 注册，由 {@link com.warehouse.wcs.plc.rfid.RfidDriver}
 * 在仿真模式下读取内存数据。真实部署时 RfidDriver 需对接实际读写器 SDK。
 */
public class RfidSimEndpoint implements PlcSimEndpoint {

    private static final Logger log = LoggerFactory.getLogger(RfidSimEndpoint.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /**
     * 预定义标签池（模拟 15 个不同的 EPC 标签）。
     * EPC 格式为 24 位十六进制数（96 位 EPC 编码），符合 EPC Gen2 标准。
     */
    private static final List<String> TAG_POOL = Collections.unmodifiableList(Arrays.asList(
            "E280116060000201", "E280116060000202", "E280116060000203",
            "E280116060000204", "E280116060000205", "E280116060000206",
            "E280116060000207", "E280116060000208", "E280116060000209",
            "E280119080000301", "E280119080000302", "E280119080000303",
            "E280119080000304", "E280119080000305", "E280119080000306"
    ));

    private final String deviceCode;
    private final int port;
    private volatile boolean alive = false;

    /** 当前标签数据快照（address → value） */
    private final Map<String, Object> tagData = new HashMap<>();
    private Timer refreshTimer;

    // ==================== 构造 ====================

    public RfidSimEndpoint(String deviceCode, int port) {
        this.deviceCode = deviceCode;
        this.port = port;
    }

    // ==================== PlcSimEndpoint 接口 ====================

    @Override
    public String getDeviceCode() {
        return deviceCode;
    }

    @Override
    public String getProtocol() {
        return "RFID";
    }

    @Override
    public int getPort() {
        return port;
    }

    @Override
    public boolean isAlive() {
        return alive;
    }

    @Override
    public synchronized void start() {
        if (alive) {
            return;
        }
        alive = true;
        // 首次立即刷新数据
        refreshTags();
        // 定时器每 2 秒刷新一次
        refreshTimer = new Timer("rfid-sim-" + deviceCode, true);
        refreshTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                refreshTags();
            }
        }, 2000, 2000);
        log.info("[RfidSimEndpoint] 已启动 device={} port={}", deviceCode, port);
    }

    @Override
    public synchronized void stop() {
        alive = false;
        if (refreshTimer != null) {
            refreshTimer.cancel();
            refreshTimer = null;
        }
        log.info("[RfidSimEndpoint] 已停止 device={}", deviceCode);
    }

    @Override
    public void restart() {
        stop();
        start();
    }

    @Override
    public Object read(String address, PlcDataType type, Integer strLength) {
        Object value = tagData.get(address.toUpperCase());
        if (value == null) {
            // 根据类型返回默认值
            if (type == PlcDataType.STRING) return "";
            if (type == PlcDataType.BOOL) return false;
            return 0;
        }
        // 按请求类型转换
        if (type == PlcDataType.INT && value instanceof Integer) {
            return ((Integer) value).shortValue();
        }
        return value;
    }

    @Override
    public void write(String address, PlcDataType type, Object value) {
        String addr = address.toUpperCase();
        if ("INVENTORY".equals(addr) && "true".equals(String.valueOf(value))) {
            // 写入 INVENTORY=true 触发立即盘点
            refreshTags();
            log.info("[RfidSimEndpoint] INVENTORY 触发盘点 device={}", deviceCode);
        } else {
            tagData.put(addr, value);
        }
    }

    // ==================== 内部 ====================

    /**
     * 刷新标签数据：重新生成可见标签列表，更新所有字段。
     *
     * <p>每次刷新会：
     * <ol>
     *   <li>随机决定本次可见标签数量（1~5 个）</li>
     *   <li>从标签池随机选取指定数量的标签</li>
     *   <li>随机选一个作为当前 EPC（兼容单标签读取场景）</li>
     *   <li>更新 ALL_EPCS、ANTENNA、RSSI、TAG_COUNT 等全部字段</li>
     * </ol>
     */
    private synchronized void refreshTags() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // 随机决定可见标签数量（1~5 个）
        int count = rnd.nextInt(1, 6);

        // 从标签池随机选取
        List<String> shuffled = new ArrayList<>(TAG_POOL);
        Collections.shuffle(shuffled, new Random(rnd.nextLong()));
        List<String> visibleTags = shuffled.subList(0, count);

        // 随机选一个作为当前 EPC（兼容单标签读取）
        String currentEpc = visibleTags.get(rnd.nextInt(visibleTags.size()));

        // 更新所有字段
        tagData.put("EPC", currentEpc);
        tagData.put("ALL_EPCS", String.join(",", visibleTags));
        tagData.put("ANTENNA", rnd.nextInt(1, 5));            // 天线 1~4
        tagData.put("RSSI", rnd.nextInt(-90, -19));           // RSSI -90 ~ -20 dBm
        tagData.put("TAG_COUNT", visibleTags.size());
        tagData.put("LAST_READ_EPC", currentEpc);
        tagData.put("LAST_READ_TIME", LocalTime.now().format(TIME_FMT));
    }
}