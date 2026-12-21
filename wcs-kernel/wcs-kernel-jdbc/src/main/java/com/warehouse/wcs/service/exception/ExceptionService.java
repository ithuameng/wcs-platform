package com.warehouse.wcs.service.exception;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.mapper.TaskExceptionMapper;
import com.warehouse.wcs.model.ExceptionStatus;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.TaskStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务异常单服务（P2-1）。
 *
 * <p>职责收敛为三件事：记录事实、查询、按 SPI 处置。具体"怎么处置"由
 * {@link ExceptionResolveSpi} 实现决定，本类不认识任何业务动作。</p>
 */
@Service
public class ExceptionService implements ExceptionCommandPort {

    private static final Logger log = LoggerFactory.getLogger(ExceptionService.class);

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static final AtomicInteger SEQ = new AtomicInteger(0);

    /** 单次查询上限，防止异常单历史累积后一次拉全表 */
    private static final int MAX_LIMIT = 500;

    private final TaskExceptionMapper exceptionMapper;

    private final List<ExceptionResolveSpi> handlers;

    /** 步骤类型解析器（上层模块注册；无 Bean 时 kind 视为 null，搬运营救类动作不可用） */
    private final ObjectProvider<ExceptionStepKindResolver> kindResolverProvider;

    /** 生命周期事件发布（新建/处置/关闭 → NotificationSseBridge 转 SSE 推送顶栏铃铛） */
    private final ApplicationEventPublisher eventPublisher;

    public ExceptionService(TaskExceptionMapper exceptionMapper,
                            List<ExceptionResolveSpi> handlers,
                            ObjectProvider<ExceptionStepKindResolver> kindResolverProvider,
                            ApplicationEventPublisher eventPublisher) {
        this.exceptionMapper = exceptionMapper;
        this.handlers = handlers != null ? handlers : Collections.emptyList();
        this.kindResolverProvider = kindResolverProvider;
        this.eventPublisher = eventPublisher;
    }

    // ------------------------------------------------------------------ 记录

    /**
     * 上报异常（幂等：同一 stepId 已有 OPEN 单时直接返回既有单，不重复建）。
     *
     * <p>异常上报本身不允许影响主流程：内部捕获异常只记日志，
     * 保证"落异常单失败"不会把一次步骤失败放大成线程异常。</p>
     */
    public TaskExceptionEntity report(ExceptionType type, String taskNo, Integer stepNo, String stepId,
                                      String positionCode, String fromPosition, String toPosition,
                                      String description) {
        ExceptionType resolvedType = type != null ? type : ExceptionType.STEP_FAIL;
        try {
            TaskExceptionEntity existing = findOpen(stepId, taskNo);
            if (existing != null) {
                return existing;
            }
            TaskExceptionEntity entity = new TaskExceptionEntity();
            entity.setExceptionNo(nextNo());
            entity.setTaskNo(taskNo);
            entity.setStepNo(stepNo);
            entity.setStepId(stepId);
            entity.setType(resolvedType.name());
            entity.setPositionCode(positionCode);
            entity.setFromPosition(fromPosition);
            entity.setToPosition(toPosition);
            entity.setDescription(description);
            entity.setStatus(ExceptionStatus.OPEN.name());
            exceptionMapper.insert(entity);
            log.warn("[异常单] 新建 {} type={} taskNo={} stepNo={} pos={} desc={}",
                    entity.getExceptionNo(), resolvedType, taskNo, stepNo, positionCode, description);
            eventPublisher.publishEvent(new ExceptionCreatedEvent(entity));
            return entity;
        } catch (Exception e) {
            log.error("[异常单] 上报失败（不影响主流程） taskNo={} stepNo={} type={}", taskNo, stepNo, resolvedType, e);
            return null;
        }
    }

    /** 步骤失败上报（类型由失败原因保守推断） */
    public TaskExceptionEntity reportStepFailed(TaskStep step, String reason) {
        if (step == null) {
            return null;
        }
        return report(ExceptionType.fromReason(reason), step.getTaskNo(), step.getStepNo(), step.getStepId(),
                step.getToPosition(), step.getFromPosition(), step.getToPosition(),
                reason != null ? reason : "步骤执行失败");
    }

    /** 补偿链路异常上报（补偿失败/无落点等），统一归 COMPENSATION_FAIL */
    public TaskExceptionEntity reportCompensationFailed(TaskStep step, String reason) {
        if (step == null) {
            return null;
        }
        return report(ExceptionType.COMPENSATION_FAIL, step.getTaskNo(), step.getStepNo(), step.getStepId(),
                step.getToPosition(), step.getFromPosition(), step.getToPosition(),
                reason != null ? reason : "补偿执行失败");
    }

    // ------------------------------------------------------------------ 查询

    public TaskExceptionEntity getByNo(String exceptionNo) {
        if (exceptionNo == null || exceptionNo.trim().isEmpty()) {
            return null;
        }
        return exceptionMapper.selectOne(new LambdaQueryWrapper<TaskExceptionEntity>()
                .eq(TaskExceptionEntity::getExceptionNo, exceptionNo.trim()));
    }

    /** 分页查询异常单（依赖全局 PaginationInnerInterceptor 生成 LIMIT/OFFSET） */
    public Page<TaskExceptionEntity> listPage(String status, String type, String taskNo, String positionCode,
                                              int page, int size) {
        int safePage = page <= 0 ? 1 : page;
        int safeSize = size <= 0 ? 15 : Math.min(size, MAX_LIMIT);
        return exceptionMapper.selectPage(new Page<>(safePage, safeSize),
                buildListWrapper(status, type, taskNo, positionCode));
    }

    public List<TaskExceptionEntity> list(String status, String type, String taskNo, String positionCode, int limit) {
        int safeLimit = limit <= 0 ? 100 : Math.min(limit, MAX_LIMIT);
        LambdaQueryWrapper<TaskExceptionEntity> wrapper = buildListWrapper(status, type, taskNo, positionCode);
        wrapper.last("LIMIT " + safeLimit);
        return exceptionMapper.selectList(wrapper);
    }

    /** 列表筛选条件（分页与非分页查询共用，避免口径漂移） */
    private LambdaQueryWrapper<TaskExceptionEntity> buildListWrapper(String status, String type,
                                                                     String taskNo, String positionCode) {
        LambdaQueryWrapper<TaskExceptionEntity> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getStatus, status.trim().toUpperCase());
        }
        if (type != null && !type.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getType, type.trim().toUpperCase());
        }
        if (taskNo != null && !taskNo.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getTaskNo, taskNo.trim());
        }
        if (positionCode != null && !positionCode.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getPositionCode, positionCode.trim());
        }
        return wrapper.orderByDesc(TaskExceptionEntity::getId);
    }

    public long countOpen() {
        return countByStatus(ExceptionStatus.OPEN);
    }

    public long countResolved() {
        return countByStatus(ExceptionStatus.RESOLVED);
    }

    public long countClosed() {
        return countByStatus(ExceptionStatus.CLOSED);
    }

    private long countByStatus(ExceptionStatus status) {
        Long n = exceptionMapper.selectCount(new LambdaQueryWrapper<TaskExceptionEntity>()
                .eq(TaskExceptionEntity::getStatus, status.name()));
        return n != null ? n : 0L;
    }

    /**
     * 补偿完成时自动关闭该步骤的关联 OPEN 异常单。
     *
     * <p>补偿成功意味着"货状态不确定"的账已经平了。若不自动关闭，派单门禁
     * （DispatchGate 按 {@link #hasOpenByPosition} 检查）会持续阻塞该库位的后续派单，
     * 逼着人工再去异常中心关一次单。此处按 stepId（兜底 taskNo+stepNo）定向关闭，
     * 留痕 action=AUTO_COMPENSATE、操作人=system，与人工处置语义区分。</p>
     *
     * @return 关闭的异常单数量（异常时返回 0，不影响补偿主流程）
     */
    public int autoResolveByStep(String taskNo, Integer stepNo, String stepId, String note) {
        try {
            LambdaQueryWrapper<TaskExceptionEntity> wrapper = new LambdaQueryWrapper<TaskExceptionEntity>()
                    .eq(TaskExceptionEntity::getStatus, ExceptionStatus.OPEN.name());
            if (stepId != null && !stepId.trim().isEmpty()) {
                wrapper.eq(TaskExceptionEntity::getStepId, stepId);
            } else if (taskNo != null && !taskNo.trim().isEmpty() && stepNo != null) {
                wrapper.eq(TaskExceptionEntity::getTaskNo, taskNo)
                        .eq(TaskExceptionEntity::getStepNo, stepNo);
            } else {
                return 0;
            }
            List<TaskExceptionEntity> opens = exceptionMapper.selectList(wrapper);
            for (TaskExceptionEntity entity : opens) {
                markResolved(entity, "AUTO_COMPENSATE", "system",
                        "补偿完成自动关闭" + (note != null && !note.isEmpty() ? "：" + note : ""));
            }
            if (!opens.isEmpty()) {
                log.info("[异常单] 补偿完成自动关闭 {} 张关联单: taskNo={} stepNo={}",
                        opens.size(), taskNo, stepNo);
            }
            return opens.size();
        } catch (Exception e) {
            log.error("[异常单] 补偿自动关闭失败（不影响主流程） taskNo={} stepNo={}", taskNo, stepNo, e);
            return 0;
        }
    }

    /**
     * 该库位是否存在未关闭的异常单（P4-2 派单门禁用）。
     *
     * <p>命中主库位、源位、目标位任一即视为"这个位置还有账没平"，
     * 在人工处置前不再对该位置派新单。</p>
     */
    public boolean hasOpenByPosition(String positionCode) {
        if (positionCode == null || positionCode.trim().isEmpty()) {
            return false;
        }
        String code = positionCode.trim();
        Long n = exceptionMapper.selectCount(new LambdaQueryWrapper<TaskExceptionEntity>()
                .eq(TaskExceptionEntity::getStatus, ExceptionStatus.OPEN.name())
                .and(w -> w.eq(TaskExceptionEntity::getPositionCode, code)
                        .or().eq(TaskExceptionEntity::getFromPosition, code)
                        .or().eq(TaskExceptionEntity::getToPosition, code)));
        return n != null && n > 0;
    }

    private TaskExceptionEntity findOpen(String stepId, String taskNo) {
        LambdaQueryWrapper<TaskExceptionEntity> wrapper = new LambdaQueryWrapper<TaskExceptionEntity>()
                .eq(TaskExceptionEntity::getStatus, ExceptionStatus.OPEN.name());
        if (stepId != null && !stepId.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getStepId, stepId);
        } else if (taskNo != null && !taskNo.trim().isEmpty()) {
            wrapper.eq(TaskExceptionEntity::getTaskNo, taskNo);
        } else {
            return null;
        }
        List<TaskExceptionEntity> list = exceptionMapper.selectList(wrapper.last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    // ------------------------------------------------------------------ 处置

    /**
     * 查询某异常单当前可用的处置动作（仅返回 support 该类型的实现）。
     */
    public List<Map<String, Object>> availableActions(String exceptionNo) {
        TaskExceptionEntity entity = getByNo(exceptionNo);
        if (entity == null) {
            throw new IllegalArgumentException("异常单不存在: " + exceptionNo);
        }
        ExceptionType type = ExceptionType.fromOrDefault(entity.getType());
        String stepKind = resolveStepKind(entity.getStepId());
        List<Map<String, Object>> actions = new ArrayList<>();
        for (ExceptionResolveSpi handler : handlers) {
            // 按 异常类型 + 步骤类型 双重过滤：落位/归位等搬运营救动作只对 VEHICLE_MOVE 显示
            if (handler.support(type, stepKind)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("action", handler.action());
                item.put("actionDesc", handler.actionDesc());
                actions.add(item);
            }
        }
        // 关闭是任何异常单都具备的动作，由本类直接处理，不走 SPI
        Map<String, Object> close = new LinkedHashMap<>();
        close.put("action", "close");
        close.put("actionDesc", "关闭（无需处置）");
        actions.add(close);
        return actions;
    }

    /**
     * 处置异常单：执行 SPI 动作，成功后置 RESOLVED 并留痕。
     *
     * <p>处置失败时不改状态（保持 OPEN），异常继续抛出由调用方提示。</p>
     */
    public TaskExceptionEntity resolve(String exceptionNo, String action, String params, String operator) {
        TaskExceptionEntity entity = require(exceptionNo);
        if (!ExceptionStatus.OPEN.name().equals(entity.getStatus())) {
            throw new IllegalStateException("异常单已处置或已关闭: " + exceptionNo);
        }
        if (action == null || action.trim().isEmpty()) {
            throw new IllegalArgumentException("处置动作不能为空");
        }
        String act = action.trim();

        if ("close".equalsIgnoreCase(act)) {
            return markClosed(entity, act, operator);
        }

        ExceptionType type = ExceptionType.fromOrDefault(entity.getType());
        String stepKind = resolveStepKind(entity.getStepId());
        ExceptionResolveSpi handler = handlers.stream()
                .filter(h -> act.equalsIgnoreCase(h.action()) && h.support(type, stepKind))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "异常类型 " + type + (stepKind != null ? "（步骤类型 " + stepKind + "）" : "")
                                + " 不支持处置动作: " + act));

        // 先落 RESOLVED 再执行处置动作：断点续做会立刻重新下发步骤，
        // 派单门禁查库判断是否存在未关闭异常单；若此时仍为 OPEN，重投步骤会被判 BLOCKED。
        markResolvedForDispatch(entity, act, operator);
        try {
            handler.resolve(entity, params);
        } catch (RuntimeException e) {
            revertResolved(entity);
            throw e;
        }
        log.info("[异常单] {} 处置完成 action={}({}) by={}",
                entity.getExceptionNo(), act, handler.actionDesc(), entity.getResolveBy());
        eventPublisher.publishEvent(new ExceptionResolvedEvent(entity));
        return entity;
    }

    /** 处置动作执行前先把异常单置为 RESOLVED，避免续做步骤被派单门禁再次判为 OPEN 阻塞 */
    private void markResolvedForDispatch(TaskExceptionEntity entity, String action, String operator) {
        entity.setStatus(ExceptionStatus.RESOLVED.name());
        entity.setResolveAction(action);
        entity.setResolveBy(resolveOperator(operator));
        entity.setResolveTime(LocalDateTime.now());
        exceptionMapper.updateById(entity);
    }

    /** 处置动作失败时回退到 OPEN，保持“处置失败不改状态”的语义 */
    private void revertResolved(TaskExceptionEntity entity) {
        entity.setStatus(ExceptionStatus.OPEN.name());
        entity.setResolveAction(null);
        entity.setResolveBy(null);
        entity.setResolveTime(null);
        exceptionMapper.updateById(entity);
    }

    private TaskExceptionEntity markResolved(TaskExceptionEntity entity, String action,
                                             String operator, String actionDesc) {
        entity.setStatus(ExceptionStatus.RESOLVED.name());
        entity.setResolveAction(action);
        entity.setResolveBy(resolveOperator(operator));
        entity.setResolveTime(LocalDateTime.now());
        exceptionMapper.updateById(entity);
        log.info("[异常单] {} 处置完成 action={}({}) by={}",
                entity.getExceptionNo(), action, actionDesc, entity.getResolveBy());
        eventPublisher.publishEvent(new ExceptionResolvedEvent(entity));
        return entity;
    }

    /**
     * 关闭异常单（无需处置，仅归档）：落 CLOSED 状态，与 SPI 处置的 RESOLVED 区分。
     */
    private TaskExceptionEntity markClosed(TaskExceptionEntity entity, String action, String operator) {
        entity.setStatus(ExceptionStatus.CLOSED.name());
        entity.setResolveAction(action);
        entity.setResolveBy(resolveOperator(operator));
        entity.setResolveTime(LocalDateTime.now());
        exceptionMapper.updateById(entity);
        log.info("[异常单] {} 已关闭（无需处置）by={}", entity.getExceptionNo(), entity.getResolveBy());
        eventPublisher.publishEvent(new ExceptionResolvedEvent(entity));
        return entity;
    }

    /**
     * 批量关闭异常单：仅归档（CLOSED），不执行任何 SPI 处置动作。
     *
     * <p>逐单独立处理：单张失败（不存在/已处置/落库异常）只跳过并记录原因，
     * 不回滚其余单——部分成功比整体退回更利于操作者一次看清全部问题单。</p>
     *
     * @return closedCount=关闭成功数；skipped=跳过明细（exceptionNo + reason）
     */
    public Map<String, Object> closeBatch(List<String> exceptionNos, String operator) {
        if (exceptionNos == null || exceptionNos.isEmpty()) {
            throw new IllegalArgumentException("未选择要关闭的异常单");
        }
        int closed = 0;
        List<Map<String, Object>> skipped = new ArrayList<>();
        for (String rawNo : exceptionNos) {
            String exceptionNo = rawNo == null ? "" : rawNo.trim();
            if (exceptionNo.isEmpty()) {
                continue;
            }
            try {
                TaskExceptionEntity entity = require(exceptionNo);
                if (!ExceptionStatus.OPEN.name().equals(entity.getStatus())) {
                    skipped.add(skipItem(exceptionNo, "已处置或已关闭"));
                    continue;
                }
                markClosed(entity, "batch_close", operator);
                closed++;
            } catch (IllegalArgumentException e) {
                skipped.add(skipItem(exceptionNo, "异常单不存在"));
            } catch (Exception e) {
                log.error("[异常单] 批量关闭单张失败: {}", exceptionNo, e);
                skipped.add(skipItem(exceptionNo, e.getMessage() != null ? e.getMessage() : "关闭失败"));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("closedCount", closed);
        result.put("skipped", skipped);
        log.info("[异常单] 批量关闭完成: 共 {} 单, 关闭 {}, 跳过 {}, operator={}",
                exceptionNos.size(), closed, skipped.size(), resolveOperator(operator));
        return result;
    }

    private Map<String, Object> skipItem(String exceptionNo, String reason) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("exceptionNo", exceptionNo);
        item.put("reason", reason);
        return item;
    }

    /** 解析异常单关联步骤的类型（StepKind.name()）；无解析器或查不到步骤返回 null */
    private String resolveStepKind(String stepId) {
        ExceptionStepKindResolver resolver = kindResolverProvider.getIfAvailable();
        if (resolver == null || stepId == null || stepId.trim().isEmpty()) {
            return null;
        }
        try {
            return resolver.kindOf(stepId);
        } catch (Exception e) {
            log.warn("[异常单] 步骤类型解析失败（按未知处理）: stepId={}", stepId, e);
            return null;
        }
    }

    private TaskExceptionEntity require(String exceptionNo) {
        TaskExceptionEntity entity = getByNo(exceptionNo);
        if (entity == null) {
            throw new IllegalArgumentException("异常单不存在: " + exceptionNo);
        }
        return entity;
    }

    private String resolveOperator(String operator) {
        if (operator != null && !operator.trim().isEmpty()) {
            return operator.trim();
        }
        String ctx = UserContext.get();
        return ctx != null && !ctx.trim().isEmpty() ? ctx : "system";
    }

    private String nextNo() {
        int seq = Math.abs(SEQ.getAndIncrement() % 1000);
        return "EXC" + LocalDateTime.now().format(NO_FMT) + String.format("%03d", seq);
    }
}
