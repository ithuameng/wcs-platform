package com.warehouse.wcs.controller;

import cn.hutool.core.util.StrUtil;
import com.warehouse.wcs.dto.RcsCallbackEvent;
import com.warehouse.wcs.dto.RcsPermissionRequest;
import com.warehouse.wcs.dto.RcsPermissionResult;
import com.warehouse.wcs.dto.RcsPickPermissionDto;
import com.warehouse.wcs.dto.RcsResultDto;
import com.warehouse.wcs.dto.RcsTaskReturnDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * RCS 回调接口
 * <p>
 * 接收真实 RCS 系统的任务状态回传与权限申请，通过 batchNumber 匹配到对应的 TaskStep，
 * 触发 StepExecutor 完成后续的锁释放和步骤推进。
 *
 * <p><b>多厂商入站定位（统一端点 + 实例键变量）：</b>厂商差异体现在两个层面——回调路径
 * 与报文格式。路径模板固定为 {@code /rcs/callback/{instanceKey}} 与
 * {@code /rcs/permission/{instanceKey}}，由 {@code instanceKey} 反查 {@link RcsInstance}
 * 后交给对应 {@link AgvDriver} 解析报文；各厂商只需在「RCS 配置」页把自身的回调地址
 * 配成上述带 key 的路径即可，无需新增 Controller。</p>
 *
 * <p>存量路径 {@code /rcsTaskResultBack}、{@code /rcsLoadUnLoadPermission} 继续保留
 * （内置 legacy 协议，直接绑定 DTO），供老现场不改配置平滑升级。</p>
 *
 * <p><b>回调来源校验：</b>实例可配置来源 IP 白名单（{@code callback_ip_whitelist}）与回调校验令牌
 * （{@code t_rcs_instance.callback_token}）：白名单非空时仅允许命中 IP；令牌非空时入站请求必须携带
 * 匹配值（Header {@code X-RCS-Token} 或 Query {@code token}）。两者均未配置则放行，以兼容存量现场。
 * 响应体可由 {@code callback_response_body} 定制（支持 {@code {code}} / {@code {msg}} 占位符）。</p>
 */
@RestController
public class RcsController {

    private static final Logger log = LoggerFactory.getLogger(RcsController.class);

    private final StepExecutor stepExecutor;
    private final TaskPlanStore taskPlanStore;
    private final PositionService positionService;
    /** 门面驱动（@Primary）：按实例 adapter 路由到具体厂商实现 */
    private final AgvDriver agvDriver;
    /** 实例键 → 实例 的路由表 */
    private final RcsRouter rcsRouter;

    public RcsController(StepExecutor stepExecutor, TaskPlanStore taskPlanStore,
                         PositionService positionService, AgvDriver agvDriver, RcsRouter rcsRouter) {
        this.stepExecutor = stepExecutor;
        this.taskPlanStore = taskPlanStore;
        this.positionService = positionService;
        this.agvDriver = agvDriver;
        this.rcsRouter = rcsRouter;
    }

    // ==================== 入站：统一端点（多厂商） ====================

    /**
     * RCS 任务状态回传（统一端点，按 instanceKey 定位厂商驱动解析）。
     *
     * @param instanceKey 实例键（t_rcs_instance.instance_key）
     * @param rawBody     厂商原始回调报文
     * @return code=0 表示接收成功
     */
    @PostMapping(value = "/rcs/callback/{instanceKey}", produces = MediaType.APPLICATION_JSON_VALUE)
    public String rcsCallback(@PathVariable("instanceKey") String instanceKey,
                              @RequestBody(required = false) String rawBody,
                              HttpServletRequest httpRequest) {
        RcsInstance target = rcsRouter.byKey(instanceKey);
        if (target == null) {
            log.warn("RCS 回调: 未知实例 instanceKey={}", instanceKey);
            return taskReturnJson(null, 1, "未知 RCS 实例: " + instanceKey);
        }
        if (!verifyCallbackAuth(target, httpRequest)) {
            log.warn("RCS 回调鉴权失败: instanceKey={}, remote={}", instanceKey, httpRequest.getRemoteAddr());
            return taskReturnJson(target, 4, "回调鉴权失败");
        }
        RcsCallbackEvent event;
        try {
            event = agvDriver.parseCallback(target, rawBody);
        } catch (Exception e) {
            log.warn("RCS 回调解析失败: instanceKey={}, body={}, err={}", instanceKey, rawBody, e.getMessage());
            return taskReturnJson(target, 2, "回调报文解析失败: " + e.getMessage());
        }
        if (event == null || !event.isComplete()) {
            log.warn("RCS 回调缺少必要字段: instanceKey={}, body={}", instanceKey, rawBody);
            return taskReturnJson(target, 3, "回调报文缺少 batchNumber/status");
        }
        log.info("收到RCS回调[{}]: batchNumber={}, status={}, loadCompleted={}", instanceKey,
                event.getBatchNumber(), event.getStatus(), event.getLoadCompleted());
        stepExecutor.handleRcsCallback(event.getBatchNumber(), event.getStatus(), event.getLoadCompleted());
        return taskReturnJson(target, 0, "success");
    }

    /**
     * 取卸货权限申请（统一端点，按 instanceKey 定位厂商驱动解析/格式化响应）。
     *
     * @param instanceKey 实例键
     * @param rawBody     厂商原始权限申请报文
     * @return 厂商期望格式的权限响应报文（JSON 文本）
     */
    @PostMapping(value = "/rcs/permission/{instanceKey}", produces = MediaType.APPLICATION_JSON_VALUE)
    public String rcsPermission(@PathVariable("instanceKey") String instanceKey,
                                @RequestBody(required = false) String rawBody,
                                HttpServletRequest httpRequest) {
        RcsInstance target = rcsRouter.byKey(instanceKey);
        if (target == null) {
            log.warn("取卸货权限申请: 未知实例 instanceKey={}", instanceKey);
            return RcsPermissionResult.error(1, "未知 RCS 实例: " + instanceKey).toJson();
        }
        if (!verifyCallbackAuth(target, httpRequest)) {
            log.warn("取卸货权限申请鉴权失败: instanceKey={}, remote={}", instanceKey, httpRequest.getRemoteAddr());
            return RcsPermissionResult.error(4, "回调鉴权失败").toJson();
        }
        RcsPermissionRequest request;
        try {
            request = agvDriver.parsePermission(target, rawBody);
        } catch (Exception e) {
            log.warn("取卸货权限申请解析失败: instanceKey={}, body={}, err={}", instanceKey, rawBody, e.getMessage());
            return RcsPermissionResult.error(2, "权限申请报文解析失败: " + e.getMessage()).toJson();
        }
        if (request == null || StrUtil.isBlank(request.getBatchNumber())
                || StrUtil.isBlank(request.getTaskType())) {
            log.warn("取卸货权限申请缺少必要字段: instanceKey={}, body={}", instanceKey, rawBody);
            return RcsPermissionResult.error(3, "权限申请报文缺少 batchNumber/taskType").toJson();
        }
        log.info("收到取卸货权限申请[{}]: batchNumber={}, taskType={}", instanceKey,
                request.getBatchNumber(), request.getTaskType());
        RcsPermissionResult result = evaluatePermission(request.getBatchNumber(), request.getTaskType());
        return agvDriver.formatPermissionResponse(target, result);
    }

    // ==================== 入站：legacy 端点（内置协议，保留兼容） ====================

    /**
     * RCS 指令任务回传（legacy 固定路径）。
     * <p>
     * RCS 在任务状态变更时回调此接口，batchNumber 对应下发时的 stepId。
     *
     * @param rcsResultDto batchNumber=流水号, status=订单状态(0-6)
     * @return 固定返回 code=0 表示接收成功
     */
    @PostMapping("/rcsTaskResultBack")
    public RcsTaskReturnDto rcsTaskResultBack(@RequestBody @Valid RcsResultDto rcsResultDto) {
        log.info("收到RCS回调: batchNumber={}, status={}", rcsResultDto.getBatchNumber(), rcsResultDto.getStatus());

        stepExecutor.handleRcsCallback(rcsResultDto.getBatchNumber(), rcsResultDto.getStatus(),
                rcsResultDto.getLoadCompleted());

        return taskReturn(0, "success");
    }

    /**
     * 取卸货权限申请（legacy 固定路径）。
     *
     * @param dto batchNumber=步骤ID, taskType=LOAD|UNLOAD
     * @return allowed=true/false，拒绝时附带 reason 和 positionCode
     */
    @PostMapping("/rcsLoadUnLoadPermission")
    public RcsPermissionResult rcsLoadUnLoadPermission(@RequestBody @Valid RcsPickPermissionDto dto) {
        String batchNumber = dto.getBatchNumber();
        String taskType = dto.getTaskType();
        log.info("收到取卸货权限申请: batchNumber={}, taskType={}", batchNumber, taskType);

        return evaluatePermission(batchNumber, taskType);
    }

    // ==================== 内部：共享逻辑 ====================

    /**
     * 入站回调来源校验。
     *
     * <p>实例配置了 {@code callbackToken} 时必须携带匹配值：优先 Header {@code X-RCS-Token}，
     * 其次 Query {@code token}（便于只支持配 URL 的 RCS）。未配置令牌则放行（兼容存量现场），
     * 仅 debug 日志提示可开启。</p>
     */
    private boolean verifyCallbackAuth(RcsInstance target, HttpServletRequest httpRequest) {
        if (!verifyCallbackIp(target, httpRequest)) {
            log.warn("实例 {} 入站回调来源 IP 不在白名单: remote={}", target.getKey(), httpRequest.getRemoteAddr());
            return false;
        }
        String expected = StrUtil.trim(target.getCallbackToken());
        if (StrUtil.isBlank(expected)) {
            log.debug("实例 {} 未配置回调校验令牌，入站回调跳过来源校验", target.getKey());
            return true;
        }
        String actual = StrUtil.trim(httpRequest.getHeader("X-RCS-Token"));
        if (StrUtil.isBlank(actual)) {
            actual = StrUtil.trim(httpRequest.getParameter("token"));
        }
        if (StrUtil.isBlank(actual)) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 入站来源 IP 白名单校验。
     *
     * <p>未配置白名单则放行；配置后仅允许精确 IP 或前缀通配（如 {@code 192.168.1.*}）命中。
     * 反向代理场景同时接受 {@code X-Forwarded-For} 首个地址。</p>
     */
    private boolean verifyCallbackIp(RcsInstance target, HttpServletRequest httpRequest) {
        String whitelist = StrUtil.trimToNull(target.getCallbackIpWhitelist());
        if (whitelist == null) {
            return true;
        }
        List<String> candidates = candidateIps(httpRequest);
        for (String rule : whitelist.split(",")) {
            String r = rule.trim();
            if (r.isEmpty()) {
                continue;
            }
            for (String candidate : candidates) {
                if (matchesIp(candidate, r)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 候选来源地址：remoteAddr + X-Forwarded-For 首个（反代场景） */
    private static List<String> candidateIps(HttpServletRequest httpRequest) {
        List<String> list = new ArrayList<>(2);
        String remote = StrUtil.trimToNull(httpRequest.getRemoteAddr());
        if (remote != null) {
            list.add(remote);
        }
        String xff = StrUtil.trimToNull(httpRequest.getHeader("X-Forwarded-For"));
        if (xff != null) {
            int comma = xff.indexOf(',');
            String first = StrUtil.trimToNull(comma > 0 ? xff.substring(0, comma) : xff);
            if (first != null) {
                list.add(first);
            }
        }
        return list;
    }

    /** 匹配单条白名单规则：{@code *} 全放行、以 {@code *} 结尾视为前缀匹配，否则精确匹配 */
    private static boolean matchesIp(String ip, String rule) {
        if (ip == null) {
            return false;
        }
        if ("*".equals(rule)) {
            return true;
        }
        if (rule.endsWith("*")) {
            return ip.startsWith(rule.substring(0, rule.length() - 1));
        }
        return ip.equals(rule);
    }

    /**
     * 回调响应体：实例配置了定制模板则套用（{@code {code}} / {@code {msg}} 占位符），
     * 否则用默认 DTO JSON（{@code {"code":0,"msg":"success"}}）。
     */
    private String taskReturnJson(RcsInstance target, int code, String msg) {
        String template = target != null ? StrUtil.trimToNull(target.getCallbackResponseBody()) : null;
        if (template != null) {
            return template.replace("{code}", String.valueOf(code))
                    .replace("{msg}", msg == null ? "" : msg);
        }
        return taskReturn(code, msg).toJson();
    }

    private RcsTaskReturnDto taskReturn(int code, String msg) {
        RcsTaskReturnDto dto = new RcsTaskReturnDto();
        dto.setCode(code);
        dto.setMsg(msg);
        return dto;
    }

    /**
     * 取卸货权限判定（统一端点与 legacy 端点共用）。
     * <p>
     * AGV 行驶至距取货点/卸货点一定距离后，RCS 调用此接口向 WCS 申请是否允许执行取/卸货动作。
     * WCS 根据步骤定义的期望状态（expectFromState / expectToState）与仓位有效状态进行比对：
     * <ul>
     *   <li>LOAD（取货）：比对 fromPosition 有效状态 == expectFromState</li>
     *   <li>UNLOAD（卸货）：比对 toPosition 有效状态 == expectToState</li>
     * </ul>
     * 有效状态规则（修复：编排预锁导致的死锁拒绝）：
     * <ul>
     *   <li>仓位未锁定 → 直接用当前 state 比对</li>
     *   <li>仓位被本任务锁定（编排阶段预锁，state=LOCKED）→ 用 preLockState（锁前业务状态）比对；
     *       否则任务持锁期间权限永远被拒，形成"等回调释放 → 回调等取卸货"的死锁</li>
     *   <li>仓位被其他任务锁定 → 直接拒绝</li>
     * </ul>
     * 一致则允许，不一致则拒绝，RCS 应持续轮询直至允许。
     * <p>
     * 仅执行中（EXECUTING）的步骤可被放行，防止已完成步骤被旧 batchNumber 重复放行。
     */
    private RcsPermissionResult evaluatePermission(String batchNumber, String taskType) {
        // 1. 根据 batchNumber（stepId）查找步骤
        TaskStep step = taskPlanStore.findStepByStepId(batchNumber);
        if (step == null) {
            log.warn("取卸货权限申请失败: 未找到步骤 batchNumber={}", batchNumber);
            return RcsPermissionResult.error(1, "未找到对应步骤: " + batchNumber);
        }

        // 1.1 仅执行中的步骤可放行（防已完成/已取消步骤被重复放行）
        if (!step.getStatus().isExecuting()) {
            String reason = String.format("步骤未在执行中: status=%s", step.getStatus());
            log.warn("取卸货权限申请拒绝: batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
            return RcsPermissionResult.denied(step.getFromPosition(), reason);
        }

        // 2. 根据 taskType 确定要校验的仓位编码和期望状态
        String positionCode;
        PositionState expectedState;

        if ("LOAD".equals(taskType)) {
            positionCode = step.getFromPosition();
            expectedState = step.getExpectFromState();
        } else {
            // UNLOAD
            positionCode = step.getToPosition();
            expectedState = step.getExpectToState();
        }

        if (positionCode == null) {
            log.warn("取卸货权限申请失败: {} 仓位为空 batchNumber={}", taskType, batchNumber);
            return RcsPermissionResult.error(2, taskType + " 仓位为空");
        }

        if (expectedState == null) {
            // 无期望状态约束（如存储区不校验），直接通过
            log.info("取卸货权限: {} 仓位={} 无期望状态约束，直接允许", taskType, positionCode);
            return RcsPermissionResult.allowed(positionCode);
        }

        // 3. 查询仓位实际状态
        Position position = positionService.getPosition(positionCode);
        if (position == null) {
            log.warn("取卸货权限申请失败: 仓位不存在 code={}", positionCode);
            return RcsPermissionResult.error(3, "仓位不存在: " + positionCode);
        }

        PositionState actualState = position.getState();

        // 4. 计算有效状态：本任务预锁的仓位用 preLockState 参与比对
        //    （编排阶段即 casLock 预锁源/目标位 → state=LOCKED，真实业务状态存于 preLockState）
        PositionState effectiveState = actualState;
        if (actualState == PositionState.LOCKED) {
            if (!step.getTaskNo().equals(position.getLockedByTask())) {
                String reason = String.format("仓位 %s 被其他任务锁定: lockedBy=%s",
                        positionCode, position.getLockedByTask());
                log.info("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
                return RcsPermissionResult.denied(positionCode, reason);
            }
            PositionState preLockState = position.getPreLockState();
            if (preLockState == null) {
                // 异常态：本任务持锁但锁前状态缺失，拒绝并提示人工检查，不猜测放行
                String reason = String.format("仓位 %s 由本任务锁定但锁前状态未知，需人工检查", positionCode);
                log.warn("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
                return RcsPermissionResult.denied(positionCode, reason);
            }
            effectiveState = preLockState;
        }

        // 5. 比对有效状态 vs 期望状态
        if (effectiveState == expectedState) {
            log.info("取卸货权限: 允许, batchNumber={}, taskType={}, position={}, 有效={}, 实际={}, 期望={}",
                    batchNumber, taskType, positionCode, effectiveState, actualState, expectedState);
            return RcsPermissionResult.allowed(positionCode);
        } else {
            String reason = String.format("仓位 %s 期望状态=%s，实际状态=%s（有效状态=%s）",
                    positionCode, expectedState, actualState, effectiveState);
            log.info("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
            return RcsPermissionResult.denied(positionCode, reason);
        }
    }
}
