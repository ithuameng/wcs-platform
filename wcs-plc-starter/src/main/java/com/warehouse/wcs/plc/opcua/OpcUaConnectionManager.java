package com.warehouse.wcs.plc.opcua;

import com.warehouse.wcs.plc.core.ConnectionBackoff;
import com.warehouse.wcs.plc.core.PlcReliabilityConfig;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.api.config.OpcUaClientConfig;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.security.SecurityPolicy;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MessageSecurityMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OPC UA 连接管理器——与 S7/ModbusConnectionManager 对称。
 *
 * <p>连接参数从设备表复用现有字段：
 * <ul>
 *   <li>ip + port → endpoint URL: opc.tcp://ip:port/UA/Server（路径可用 remark 里的 endpoint= 覆盖）</li>
 *   <li>remark 支持键值覆盖：endpoint=... / security=None|Basic128Rsa15|Basic256|Basic256Sha256
 *       / mode=None|Sign|SignAndEncrypt</li>
 *   <li>connectTimeout / receiveTimeout → 会话超时</li>
 * </ul>
 *
 * <p>懒连接 + 按设备隔离锁 + 退避快速失败，与现有两个管理器行为一致。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OpcUaConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(OpcUaConnectionManager.class);

    private final PlcDeviceService deviceService;
    private final ConcurrentHashMap<String, OpcUaClient> connections = new ConcurrentHashMap<>();
    private final java.util.Set<String> connectedDevices = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, String> lastError = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> connectLocks = new ConcurrentHashMap<>();
    private final ConnectionBackoff backoff;

    public OpcUaConnectionManager(PlcDeviceService deviceService, PlcReliabilityConfig reliability) {
        this.deviceService = deviceService;
        this.backoff = reliability.newBackoff();
    }

    /** 懒连接：缓存命中直接返回；退避窗口内快速失败 */
    public OpcUaClient getOrConnect(String deviceCode) {
        OpcUaClient client = connections.get(deviceCode);
        if (client != null && connectedDevices.contains(deviceCode)) return client;

        long now = System.currentTimeMillis();
        if (backoff.isBlocked(deviceCode, now)) {
            throw new IllegalStateException(String.format(
                    "OPC UA 连接退避中 device=%s 距下次重试 %dms 上次错误: %s",
                    deviceCode, backoff.remainingMs(deviceCode, now), backoff.lastError(deviceCode)));
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) throw new IllegalArgumentException("OPC UA 设备不存在: " + deviceCode);
        return createAndConnect(dev, now);
    }

    /** 人工连接：不受退避限制 */
    public OpcUaClient connect(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) throw new IllegalArgumentException("OPC UA 设备不存在: " + deviceCode);
        return createAndConnect(dev, System.currentTimeMillis());
    }

    public void disconnect(String deviceCode) {
        OpcUaClient client = connections.remove(deviceCode);
        connectedDevices.remove(deviceCode);
        if (client != null) {
            try { client.disconnect().get(); } catch (Exception ignored) {}
        }
        backoff.onSuccess(deviceCode);
        lastError.remove(deviceCode);
    }

    public void reconnect(String deviceCode) {
        disconnect(deviceCode);
        connect(deviceCode);
    }

    public int connectAllEnabled() {
        int count = 0;
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (!Boolean.TRUE.equals(dev.getEnabled())) continue;
            if (!"OPC_UA".equalsIgnoreCase(dev.getProtocol())) continue;
            try { connect(dev.getDeviceCode()); count++; }
            catch (Exception e) { log.warn("OPC UA 连接设备失败 {}: {}", dev.getDeviceCode(), e.getMessage()); }
        }
        return count;
    }

    public boolean isConnected(String deviceCode) {
        return connectedDevices.contains(deviceCode) && connections.containsKey(deviceCode);
    }

    public Map<String, Object> status(String deviceCode) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("deviceCode", deviceCode);
        m.put("connected", isConnected(deviceCode));
        m.put("lastError", lastError.get(deviceCode));
        m.put("failStreak", backoff.failStreak(deviceCode));
        return m;
    }

    public List<Map<String, Object>> statusAll() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (!"OPC_UA".equalsIgnoreCase(dev.getProtocol())) continue;
            list.add(status(dev.getDeviceCode()));
        }
        return list;
    }

    // ==================== 内部实现 ====================

    private OpcUaClient createAndConnect(PlcDeviceEntity dev, long now) {
        String code = dev.getDeviceCode();
        Object lock = connectLocks.computeIfAbsent(code, k -> new Object());
        synchronized (lock) {
            OpcUaClient existing = connections.get(code);
            if (existing != null && connectedDevices.contains(code)) return existing;

            String remark = dev.getRemark() != null ? dev.getRemark() : "";
            String endpoint = remarkValue(remark, "endpoint");
            if (endpoint == null || endpoint.isEmpty()) {
                int port = dev.getPort() != null ? dev.getPort() : 4840;
                endpoint = "opc.tcp://" + dev.getIp() + ":" + port + "/UA/Server";
            }
            SecurityPolicy policy = parsePolicy(remarkValue(remark, "security"));
            MessageSecurityMode mode = parseMode(remarkValue(remark, "mode"));
            int timeout = dev.getReceiveTimeout() != null ? dev.getReceiveTimeout() : 3000;

            try {
                // Milo 0.6.x：create(url, endpointFilter, configCustomizer) 内部发现端点并按过滤器选择
                OpcUaClient client = OpcUaClient.create(
                        endpoint,
                        endpoints -> endpoints.stream()
                                .filter(e -> e.getSecurityPolicyUri().equals(policy.getUri()))
                                .filter(e -> e.getSecurityMode() == mode)
                                .findFirst()
                                .or(() -> endpoints.stream().findFirst()),
                        configBuilder -> configBuilder
                                .setApplicationName(new LocalizedText("WCS", "WCS OPC UA Client"))
                                .setApplicationUri("urn:wcs:opcua:client:" + UUID.randomUUID())
                                .setRequestTimeout(org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger.valueOf(timeout))
                                .setConnectTimeout(org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger.valueOf(
                                        dev.getConnectTimeout() != null ? dev.getConnectTimeout() : 3000))
                                .build());
                client.connect().get(timeout, java.util.concurrent.TimeUnit.MILLISECONDS);
                connections.put(code, client);
                connectedDevices.add(code);
                lastError.remove(code);
                backoff.onSuccess(code);
                log.info("[OpcUa] 连接成功 device={} endpoint={}", code, endpoint);
                return client;
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                lastError.put(code, msg);
                backoff.onFailure(code, msg, now);
                throw new RuntimeException("OPC UA 连接失败 device=" + code + " endpoint=" + endpoint + ": " + msg, e);
            }
        }
    }

    /** 从 remark 解析 key=value（支持分号或换行分隔） */
    static String remarkValue(String remark, String key) {
        if (remark == null || remark.isBlank()) return null;
        for (String part : remark.split("[;\\r\\n]")) {
            String kv = part.trim();
            if (kv.toLowerCase().startsWith(key.toLowerCase() + "=")) {
                return kv.substring(key.length() + 1).trim();
            }
        }
        return null;
    }

    private static SecurityPolicy parsePolicy(String raw) {
        if (raw == null || raw.isBlank() || "None".equalsIgnoreCase(raw)) return SecurityPolicy.None;
        try { return SecurityPolicy.valueOf(raw); }
        catch (Exception e) { return SecurityPolicy.None; }
    }

    private static MessageSecurityMode parseMode(String raw) {
        if (raw == null || raw.isBlank() || "None".equalsIgnoreCase(raw)) return MessageSecurityMode.None;
        try { return MessageSecurityMode.valueOf(raw); }
        catch (Exception e) { return MessageSecurityMode.None; }
    }
}
