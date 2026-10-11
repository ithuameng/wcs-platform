package com.warehouse.wcs.service.rfid;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.callback.CallbackRequest;
import com.warehouse.wcs.callback.ReliableCallbackService;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.rfid.RfidGpiGateService;
import com.warehouse.wcs.plc.rfid.RfidIosetClient;
import com.warehouse.wcs.sse.SsePushService;
import com.warehouse.wcs.utils.HttpClientUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * RFID 通道门过门事件 → WMS 校验转发器（WCS 主动 REST 回调）。
 *
 * <p>消费 {@link RfidGpiGateService} 发布的 {@code PlcDataEvent(varName=GATE)}，
 * 将过门事件（deviceCode/direction/epcList/edgeTime）转发给 WMS
 * {@code POST /conn/rfid/gate} 做业务校验：
 * <ul>
 *   <li><b>快路径</b>：同步 POST 拿校验结果，按 WMS 结果驱动 GPO 声光
 *       （PASS→亮绿 / FAIL→亮红，点亮后保持至光电全通复位事件才熄灭；判向本身不输出 GPO）
 *       + SSE 推送 CHECK 事件；</li>
 *   <li><b>兜底重试</b>：同步 POST 网络失败（超时/不可达）时，挂接
 *       {@link ReliableCallbackService} 可靠回调重试（幂等键 eventId，
 *       由 WMS 端 event_id+epc 唯一索引去重，重放安全）。</li>
 * </ul>
 *
 * <p>开关：{@code wms.rfid.enabled=true}（默认开）+ {@code wms.rfid.gate-url} 必填；
 * 目标地址、重试次数、超时均独立于 {@code wms.callback.*} 全局配置。
 *
 * @author WCS Platform
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = "wcs.rfid.gate", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidWmsForwarder {

    private static final Logger log = LoggerFactory.getLogger(RfidWmsForwarder.class);

    private static final String SSE_TOPIC = "rfid";
    private static final String SSE_EVENT_CHECK = "CHECK";

    private final RfidIosetClient iosetClient;
    private final SsePushService ssePush;
    private final ReliableCallbackService callbackService;
    private final ObjectMapper objectMapper;

    // ==================== WMS 集成配置（wms.rfid.*） ====================
    private final boolean wmsEnabled;
    private final String gateUrl;
    private final int timeOut;
    private final int maxRetries;

    // ==================== GPO 声光配置（复用 wcs.rfid.gate.*，仅在 WMS 校验结果返回时联动） ====================
    private final boolean gpoLight;
    private final int gpoGreenValue;
    private final int gpoRedValue;
    /** 判向引擎：亮灯前现读 GPI 判断光电是否全通（物体是否已离开），防异步时序常亮 */
    private final RfidGpiGateService gpiGateService;

    /** 过门转发执行器：单线程保证多趟过门校验顺序一致 */
    private ScheduledExecutorService forwardExecutor;

    public RfidWmsForwarder(RfidIosetClient iosetClient,
                            SsePushService ssePush,
                            ReliableCallbackService callbackService,
                            ObjectMapper objectMapper,
                            RfidGpiGateService gpiGateService,
                            @Value("${wms.rfid.enabled:true}") boolean wmsEnabled,
                            @Value("${wms.rfid.gate-url:}") String gateUrl,
                            @Value("${wms.rfid.time-out:3000}") int timeOut,
                            @Value("${wms.rfid.max-retries:3}") int maxRetries,
                            @Value("${wcs.rfid.gate.gpo-light:true}") boolean gpoLight,
                            @Value("${wcs.rfid.gate.gpo-green-value:2}") int gpoGreenValue,
                            @Value("${wcs.rfid.gate.gpo-red-value:1}") int gpoRedValue) {
        this.iosetClient = iosetClient;
        this.ssePush = ssePush;
        this.callbackService = callbackService;
        this.objectMapper = objectMapper;
        this.gpiGateService = gpiGateService;
        this.wmsEnabled = wmsEnabled;
        this.gateUrl = gateUrl == null ? "" : gateUrl.trim();
        this.timeOut = Math.max(500, timeOut);
        this.maxRetries = Math.max(1, maxRetries);
        this.gpoLight = gpoLight;
        this.gpoGreenValue = gpoGreenValue & 0xFFFF;
        this.gpoRedValue = gpoRedValue & 0xFFFF;
    }

    @PostConstruct
    public void start() {
        forwardExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rfid-gate-forward");
            t.setDaemon(true);
            return t;
        });
        if (wmsEnabled && gateUrl.isEmpty()) {
            log.warn("RFID 过门校验转发已启用但 wms.rfid.gate-url 未配置，转发暂停（不联动 GPO 声光）");
        }
        log.info("RFID 过门校验转发器已启动：gateUrl={} timeout={}ms maxRetries={} GPO绿=ch{} 红=ch{}（点亮后由光电复位熄灭）",
                gateUrl, timeOut, maxRetries, gpoGreenValue, gpoRedValue);
    }

    @PreDestroy
    public void stop() {
        if (forwardExecutor != null) {
            forwardExecutor.shutdownNow();
        }
    }

    // ==================== 事件消费 ====================

    /**
     * 监听通道门 GATE 事件（含判向完成事件与光电复位事件）。
     * <p>复位事件（direction=null）无校验语义，直接忽略；判向事件异步转发 WMS。
     */
    @EventListener
    public void onGateEvent(PlcDataEvent event) {
        if (event == null || !RfidGpiGateService.EVENT_VAR.equals(event.getVarName())) {
            return;
        }
        if (!wmsEnabled || gateUrl.isEmpty()) {
            return;
        }
        GateEventPayload payload;
        try {
            payload = objectMapper.readValue(String.valueOf(event.getValue()), GateEventPayload.class);
        } catch (Exception e) {
            log.warn("RFID GATE 事件 payload 解析失败 device={}: {}",
                    event.getDeviceCode(), e.getMessage());
            return;
        }
        if (payload.deviceCode == null || payload.deviceCode.isBlank()) {
            return;
        }
        // 复位事件（direction=null）：光电全通、物体已完全离开闸门 → 熄灭 GPO 校验灯，无需转发校验
        if (payload.direction == null) {
            clearLight(payload.deviceCode);
            return;
        }
        if (!("IN".equals(payload.direction) || "OUT".equals(payload.direction))) {
            return;
        }
        // 幂等事件ID：同一次过门（设备+判向时刻）唯一
        String eventId = payload.deviceCode + "_" + payload.edgeTime;
        forwardExecutor.schedule(() -> forward(eventId, payload), 0, TimeUnit.MILLISECONDS);
    }

    // ==================== 转发 & 校验灯 & SSE ====================

    /** 快路径：同步 POST WMS 校验 → 驱动 GPO 校验灯 + SSE；失败挂可靠回调重试 */
    private void forward(String eventId, GateEventPayload p) {
        Map<String, Object> reqBody = new LinkedHashMap<>();
        reqBody.put("eventId", eventId);
        reqBody.put("deviceCode", p.deviceCode);
        reqBody.put("direction", p.direction);
        reqBody.put("epcList", p.epcList == null ? new ArrayList<>() : p.epcList);
        reqBody.put("edgeTime", p.edgeTime);

        try {
            String reqJson = objectMapper.writeValueAsString(reqBody);
            String resp = HttpClientUtils.sendPost(gateUrl, reqJson, timeOut);
            log.info("RFID 过门校验响应 device={} direction={} eventId={} resp={}",
                    p.deviceCode, p.direction, eventId, resp);

            CheckOutcome outcome = parseCheckOutcome(resp);
            applyCheckLight(p.deviceCode, outcome.pass);
            pushCheck(p.deviceCode, p.direction, eventId, outcome);
        } catch (Exception e) {
            // 网络/超时等非确定性失败 → 可靠回调兜底（WMS 端幂等去重，重放安全）
            log.warn("RFID 过门校验转发失败 device={} direction={} eventId={}，转入可靠回调重试: {}",
                    p.deviceCode, p.direction, eventId, e.getMessage());
            enqueueRetry(eventId, p);
        }
    }

    /**
     * 解析 WMS 校验响应（RuoYi R 包装 {@code {code:200,data:{passEpcs,failEpcs,matchedDocNumber}}}）。
     * <p>code != 200 视为确定性业务失败（驱动红灯、不入重试队列，避免对错误请求空转）。
     */
    private CheckOutcome parseCheckOutcome(String resp) {
        CheckOutcome outcome = new CheckOutcome();
        try {
            JsonNode root = objectMapper.readTree(resp);
            JsonNode codeNode = root.path("code");
            if (codeNode.isNumber() && codeNode.asInt() != 200) {
                JsonNode msgNode = root.path("msg");
                String msg = msgNode.isTextual() ? msgNode.asText()
                        : (codeNode.asText() + " 校验失败");
                outcome.pass = false;
                outcome.message = msg;
                return outcome;
            }
            JsonNode data = root.path("data");
            if (data.isMissingNode() || data.isNull()) {
                outcome.pass = false;
                outcome.message = "WMS 校验响应缺少 data";
                return outcome;
            }
            JsonNode passNode = data.path("passEpcs");
            if (passNode.isArray()) {
                passNode.forEach(n -> outcome.passEpcs.add(n.asText()));
            }
            JsonNode failNode = data.path("failEpcs");
            if (failNode.isArray()) {
                for (JsonNode f : failNode) {
                    outcome.failEpcs.add(new FailEpc(
                            f.path("epc").asText(), f.path("reason").asText()));
                }
            }
            outcome.matchedDocNumber = data.path("matchedDocNumber").asText(null);
            // WMS isAllPass() = failEpcs 为空（无标签过门也视为通过）
            outcome.pass = outcome.failEpcs.isEmpty();
        } catch (Exception e) {
            outcome.pass = false;
            outcome.message = "WMS 校验响应解析失败: " + e.getMessage();
            log.warn("RFID 过门校验响应解析失败: {}, resp={}", e.getMessage(), resp);
        }
        return outcome;
    }

    /** 挂接可靠回调：以 eventId 为幂等键，WMS 端 event_id+epc 唯一索引去重 */
    private void enqueueRetry(String eventId, GateEventPayload p) {
        try {
            CallbackRequest req = new CallbackRequest();
            req.setTaskNo(eventId);
            req.setStatus("GATE");
            req.setUrl(gateUrl);
            req.setMaxRetries(maxRetries);
            req.addPayload("eventId", eventId);
            req.addPayload("deviceCode", p.deviceCode);
            req.addPayload("direction", p.direction);
            req.addPayload("epcList", p.epcList == null ? new ArrayList<>() : p.epcList);
            req.addPayload("edgeTime", p.edgeTime);
            callbackService.notifyStatus(req);
        } catch (Exception e) {
            log.error("RFID 过门校验可靠回调入队失败 eventId={}: {}", eventId, e.getMessage());
        }
    }

    /**
     * 按 WMS 校验结果驱动 GPO 声光：PASS→亮绿 / FAIL→亮红（先熄灭对侧灯）。
     * <p>不延时自动熄灭——点亮后保持至光电全通复位事件（{@link #clearLight}）才熄灭，
     * 保证红灯+蜂鸣持续提醒到工作人员处理完、物体离开闸门为止。
     * <p>亮灯前现读光电：若物体已完全离开（判向→盘点→转发→校验的链路耗时可能晚于
     * 复位事件，异步时序洞），本轮无需提醒，直接保持熄灭，避免灯亮后等不到复位而常亮。
     */
    private void applyCheckLight(String deviceCode, boolean pass) {
        if (!gpoLight) {
            return;
        }
        if (gpiGateService.isPhotoGateClear(deviceCode)) {
            clearLight(deviceCode);
            return;
        }
        int onCh = pass ? gpoGreenValue : gpoRedValue;
        int offCh = pass ? gpoRedValue : gpoGreenValue;
        iosetClient.write(deviceCode, offCh, false);
        iosetClient.write(deviceCode, onCh, true);
    }

    /** 光电复位（物体完全离开闸门，光电全通）→ 熄灭 GPO 校验灯（绿/红通道均复位） */
    private void clearLight(String deviceCode) {
        if (!gpoLight) {
            return;
        }
        iosetClient.write(deviceCode, gpoGreenValue, false);
        iosetClient.write(deviceCode, gpoRedValue, false);
        log.info("RFID GPO 校验灯已熄灭 device={}（光电全通，物体已离开闸门）", deviceCode);
    }

    /** SSE 推送过门校验结果（topic=rfid, event=CHECK），供前端监控页实时展示 PASS/FAIL */
    private void pushCheck(String deviceCode, String direction, String eventId, CheckOutcome o) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("deviceCode", deviceCode);
            payload.put("direction", direction);
            payload.put("eventId", eventId);
            payload.put("pass", o.pass);
            payload.put("passEpcs", o.passEpcs);
            payload.put("failEpcs", o.failEpcs);
            payload.put("matchedDocNumber", o.matchedDocNumber);
            payload.put("message", o.message);
            payload.put("timestamp", System.currentTimeMillis());
            ssePush.publish(SSE_TOPIC, SSE_EVENT_CHECK, payload);
        } catch (Exception e) {
            log.warn("RFID 过门校验 SSE 推送失败 device={}: {}", deviceCode, e.getMessage());
        }
    }

    // ==================== 内部结构 ====================

    /** GATE 事件 payload（对齐 RfidGpiGateService.publishGate 的 JSON 结构） */
    private static class GateEventPayload {
        public String deviceCode;
        public String direction;
        public List<String> epcList;
        public long edgeTime;
    }

    /** WMS 校验结果解析对象 */
    private static class CheckOutcome {
        boolean pass;
        String message;
        List<String> passEpcs = new ArrayList<>();
        List<FailEpc> failEpcs = new ArrayList<>();
        String matchedDocNumber;
    }

    /** 失败标签明细（对齐 GateCheckResult.FailEpc） */
    private static class FailEpc {
        private final String epc;
        private final String reason;

        FailEpc(String epc, String reason) {
            this.epc = epc == null ? "" : epc;
            this.reason = reason == null ? "" : reason;
        }

        public String getEpc() {
            return epc;
        }

        public String getReason() {
            return reason;
        }
    }
}
