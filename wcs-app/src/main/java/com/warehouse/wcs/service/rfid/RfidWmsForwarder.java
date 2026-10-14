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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * RFID 通道门过门事件 → WMS 校验转发器（WCS 主动 REST 回调）。
 *
 * <p>消费 {@link RfidGpiGateService} 发布的 {@code PlcDataEvent(varName=GATE)}，
 * 将过门触发事件（deviceCode/eventType/epcList/edgeTime）转发给 WMS
 * {@code POST /conn/rfid/gate} 做业务校验（方向由 WMS 按标签状态判定，WCS 不判向）：
 * <ul>
 *   <li><b>实时校验</b>：光电触发后同步 POST WMS 拿校验结果，按 WMS 结果
 *       驱动 GPO 声光（PASS→亮绿 {@code gpo-green-hold-ms} 默认 3s / FAIL→亮红
 *       {@code gpo-red-hold-ms} 默认 3s，点亮后定时自动熄灭，<b>不随光电复位提前熄灭</b>，
 *       保证告警/放行灯亮满 hold 时长）+ SSE 推送 CHECK 事件；</li>
 *   <li><b>无标签直放</b>：光电触发盘点未读取到任何标签时，跳过 WMS 校验
 *       直接亮绿 {@code gpo-green-hold-ms}（无可校验对象，按放行处理）；</li>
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
    private final long gpoGreenHoldMs;
    private final long gpoRedHoldMs;
    /** deviceCode → 当前亮灯的自动熄灭时刻（并发覆盖时旧定时任务自判失效） */
    private final Map<String, Long> lightExpireAt = new ConcurrentHashMap<>();
    /**
     * deviceCode → 上次点亮的 GPO 通道值（gpoGreenValue/gpoRedValue）。
     * 用于跳过冗余熄灭写：仅当"上次亮的是本次的对侧灯"才需先熄灭，重复同色触发
     * 或设备从未点亮时直接跳过 offCh 的 IOSET，断连窗口内少一次短连接（固件单连接单命令）。
     */
    private final Map<String, Integer> lastOnCh = new ConcurrentHashMap<>();

    /** 过门转发执行器：单线程保证多趟过门校验顺序一致 */
    private ScheduledExecutorService forwardExecutor;

    public RfidWmsForwarder(RfidIosetClient iosetClient,
                            SsePushService ssePush,
                            ReliableCallbackService callbackService,
                            ObjectMapper objectMapper,
                            @Value("${wms.rfid.enabled:true}") boolean wmsEnabled,
                            @Value("${wms.rfid.gate-url:}") String gateUrl,
                            @Value("${wms.rfid.time-out:3000}") int timeOut,
                            @Value("${wms.rfid.max-retries:3}") int maxRetries,
                            @Value("${wcs.rfid.gate.gpo-light:true}") boolean gpoLight,
                            @Value("${wcs.rfid.gate.gpo-green-value:2}") int gpoGreenValue,
                            @Value("${wcs.rfid.gate.gpo-red-value:1}") int gpoRedValue,
                            @Value("${wcs.rfid.gate.gpo-green-hold-ms:3000}") long gpoGreenHoldMs,
                            @Value("${wcs.rfid.gate.gpo-red-hold-ms:3000}") long gpoRedHoldMs) {
        this.iosetClient = iosetClient;
        this.ssePush = ssePush;
        this.callbackService = callbackService;
        this.objectMapper = objectMapper;
        this.wmsEnabled = wmsEnabled;
        this.gateUrl = gateUrl == null ? "" : gateUrl.trim();
        this.timeOut = Math.max(500, timeOut);
        this.maxRetries = Math.max(1, maxRetries);
        this.gpoLight = gpoLight;
        this.gpoGreenValue = gpoGreenValue & 0xFFFF;
        this.gpoRedValue = gpoRedValue & 0xFFFF;
        this.gpoGreenHoldMs = Math.max(0, gpoGreenHoldMs);
        this.gpoRedHoldMs = Math.max(0, gpoRedHoldMs);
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
        log.info("RFID 过门校验转发器已启动：gateUrl={} timeout={}ms maxRetries={} GPO绿=ch{} 红=ch{}（绿灯{}ms/红灯{}ms到期自动熄灭）",
                gateUrl, timeOut, maxRetries, gpoGreenValue, gpoRedValue, gpoGreenHoldMs, gpoRedHoldMs);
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
        // 复位事件（eventType=CLEAR）：光电全通、物体已完全离开闸门，无校验语义，忽略
        // （GPO 校验灯不随光电复位提前熄灭，亮满 hold 时长后由定时任务自动熄灭）
        if (RfidGpiGateService.EVENT_TYPE_CLEAR.equals(payload.eventType)) {
            return;
        }
        // 仅处理触发事件（方向由 WMS 业务判定，WCS 不再判向）
        if (!RfidGpiGateService.EVENT_TYPE_TRIGGER.equals(payload.eventType)) {
            return;
        }
        // 打点：TRIGGER 事件到达转发器时刻（2026-10-14 链路耗时排查：edgeTs → 事件到达 → GPO 指令）
        long recvTs = System.currentTimeMillis();
        log.info("RFID 通道门事件到达转发器 device={} edgeTs={} 事件链路耗时={}ms 标签={}",
                payload.deviceCode, payload.edgeTime, recvTs - payload.edgeTime,
                payload.epcList == null ? 0 : payload.epcList.size());
        // 触发盘点未读取到任何标签：无可校验对象，跳过 WMS 校验直接放行绿灯（到期自动熄灭）
        if (payload.epcList == null || payload.epcList.isEmpty()) {
            log.info("RFID 通道门触发但未读取到标签 device={}，直接放行绿灯（不转发 WMS 校验）",
                    payload.deviceCode);
            applyCheckLight(payload.deviceCode, true, payload.edgeTime);
            pushNoTagPass(payload.deviceCode);
            return;
        }
        // 幂等事件ID：同一次过门（设备+触发时刻）唯一
        String eventId = payload.deviceCode + "_" + payload.edgeTime;
        forwardExecutor.schedule(() -> forward(eventId, payload), 0, TimeUnit.MILLISECONDS);
    }

    // ==================== 转发 & 校验灯 & SSE ====================

    /** 同步 POST WMS 校验 → 驱动 GPO 校验灯 + SSE；失败挂可靠回调重试 */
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
            log.info("RFID 过门校验响应 device={} eventId={} resp={}",
                    p.deviceCode, eventId, resp);

            CheckOutcome outcome = parseCheckOutcome(resp);
            applyCheckLight(p.deviceCode, outcome.pass, p.edgeTime);
            pushCheck(p.deviceCode, eventId, outcome);
        } catch (Exception e) {
            // 网络/超时等非确定性失败 → 可靠回调兜底（WMS 端幂等去重，重放安全）
            log.warn("RFID 过门校验转发失败 device={} eventId={}，转入可靠回调重试: {}",
                    p.deviceCode, eventId, e.getMessage());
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
            // WMS 按标签状态判定的实际方向（IN/OUT），供前端展示，非 WCS 预置
            outcome.direction = data.path("direction").asText(null);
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
     * 按 WMS 校验结果驱动 GPO 声光：PASS→亮绿 {@code gpo-green-hold-ms} / FAIL→亮红
     * {@code gpo-red-hold-ms}（先熄灭对侧灯），点亮后定时自动熄灭。
     * <p>并发覆盖：同设备连续过门时，新点亮会刷新 {@link #lightExpireAt}，旧定时任务
     * 到期发现时刻已变更则跳过熄灭，保证每次灯态保持完整的 hold 时长。
     * <p>灯不随光电复位（物体离开）提前熄灭，始终亮满 hold 时长（红灯告警 / 绿灯放行
     * 需保持完整提示时间）。
     * <p>点亮失败重试：IOSET 每次新建短连接，第一次过门后设备短暂断连窗口（清点叠加）
     * 恰逢第二次过门时点亮可能失败（2026-10-14 现场"灯灭后快速折返灯不亮"），
     * 失败 300ms 后重试一次补亮，仍失败则放弃（待下一次过门），保证不反复打点。
     * <p>edgeTs：光电沿时刻（GATE 事件 payload），用于输出"光电沿→GPO 指令"链路总耗时。
     */
    private void applyCheckLight(String deviceCode, boolean pass, long edgeTs) {
        if (!gpoLight) {
            return;
        }
        int onCh = pass ? gpoGreenValue : gpoRedValue;
        int offCh = pass ? gpoRedValue : gpoGreenValue;
        long holdMs = pass ? gpoGreenHoldMs : gpoRedHoldMs;
        // 打点：给 GPO 发指令时刻（IOSET 指令发出前）
        long gpoSendTs = System.currentTimeMillis();
        // 跳过冗余熄灭写（2026-10-14 链路耗时优化）：仅当上次点亮的正是本次对侧灯时才需先熄灭；
        // 重复同色触发或首次亮灯时对侧灯本就没亮，跳过 offCh 的 IOSET 短连接
        //（断连窗口内每次短连接都可能重连阻塞数百 ms，能少一次是一次）。
        boolean needOff = lastOnCh.containsKey(deviceCode)
                && lastOnCh.get(deviceCode).intValue() == offCh;
        if (needOff) {
            iosetClient.write(deviceCode, offCh, false);
        }
        if (!iosetClient.write(deviceCode, onCh, true)) {
            log.warn("RFID GPO 校验灯点亮失败 device={} color={}（光电沿→GPO 指令 {}ms，IOSET 无响应，300ms 后重试一次）",
                    deviceCode, pass ? "GREEN" : "RED", gpoSendTs - edgeTs);
            long retryExpireAt = System.currentTimeMillis() + holdMs;
            forwardExecutor.schedule(() -> {
                if (!iosetClient.write(deviceCode, onCh, true)) {
                    log.warn("RFID GPO 校验灯重试仍失败 device={} color={}（放弃，待下一次过门）",
                            deviceCode, pass ? "GREEN" : "RED");
                    return;
                }
                lightExpireAt.put(deviceCode, retryExpireAt);
                lastOnCh.put(deviceCode, onCh);
                log.info("RFID GPO 校验灯重试点亮成功 device={} color={} hold={}ms（光电沿→GPO 指令 {}ms，到期自动熄灭）",
                        deviceCode, pass ? "GREEN" : "RED", holdMs, gpoSendTs - edgeTs);
                scheduleExtinguish(deviceCode, retryExpireAt, holdMs);
            }, 300, TimeUnit.MILLISECONDS);
            return;
        }
        long expireAt = System.currentTimeMillis() + holdMs;
        lightExpireAt.put(deviceCode, expireAt);
        lastOnCh.put(deviceCode, onCh);
        log.info("RFID GPO 校验灯已点亮 device={} color={} hold={}ms（光电沿→GPO 指令 {}ms，到期自动熄灭）",
                deviceCode, pass ? "GREEN" : "RED", holdMs, gpoSendTs - edgeTs);
        scheduleExtinguish(deviceCode, expireAt, holdMs);
    }

    /** 亮灯到期自动熄灭：时刻已被新点亮刷新则跳过（并发覆盖时旧定时任务自判失效） */
    private void scheduleExtinguish(String deviceCode, long expireAt, long holdMs) {
        if (holdMs <= 0) {
            return;
        }
        forwardExecutor.schedule(() -> {
            Long cur = lightExpireAt.get(deviceCode);
            if (cur != null && cur.longValue() == expireAt) {
                lightExpireAt.remove(deviceCode);
                lastOnCh.remove(deviceCode);
                iosetClient.write(deviceCode, gpoGreenValue, false);
                iosetClient.write(deviceCode, gpoRedValue, false);
                log.info("RFID GPO 校验灯已自动熄灭 device={}（hold 到期）", deviceCode);
            }
        }, holdMs, TimeUnit.MILLISECONDS);
    }

    /** SSE 推送过门校验结果（topic=rfid, event=CHECK），供前端监控页实时展示 PASS/FAIL */
    private void pushCheck(String deviceCode, String eventId, CheckOutcome o) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("deviceCode", deviceCode);
            payload.put("direction", o.direction);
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

    /** 无标签直放：SSE 推送 CHECK(PASS) 供前端展示（未走 WMS 校验） */
    private void pushNoTagPass(String deviceCode) {
        CheckOutcome o = new CheckOutcome();
        o.pass = true;
        o.message = "未读取到标签，直接放行";
        pushCheck(deviceCode, deviceCode + "_NOTAG_" + System.currentTimeMillis(), o);
    }

    // ==================== 内部结构 ====================

    /** GATE 事件 payload（对齐 RfidGpiGateService.publishGate 的 JSON 结构） */
    private static class GateEventPayload {
        public String deviceCode;
        public String eventType;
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
        String direction;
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
