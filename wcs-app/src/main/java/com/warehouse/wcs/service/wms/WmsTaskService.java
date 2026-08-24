package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.TaskCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * WMS 任务服务（宿主薄壳）。
 *
 * <p>业务编排/取消/腾位逻辑已下沉至框架模块 wcs-accumulation-pool 的
 * {@link TaskCommandService}（由 wcs-orchestration 自动配置扫描注册），
 * 本类仅保留方法签名委托，保证 Controller 调用方零改动。</p>
 */
@Service
public class WmsTaskService {

    private static final Logger log = LoggerFactory.getLogger(WmsTaskService.class);

    private final TaskCommandService taskCommandService;

    public WmsTaskService(TaskCommandService taskCommandService) {
        this.taskCommandService = taskCommandService;
        log.debug("[WMS-Task] 薄壳初始化，编排逻辑委托 TaskCommandService");
    }

    // ================= 任务接收 =================

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode) {
        return taskCommandService.processOutbound(taskNo, fromCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode, source);
    }

    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return taskCommandService.processMove(taskNo, fromCode, toCode, maxHeight);
    }

    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return taskCommandService.processMove(taskNo, fromCode, toCode, maxHeight, source);
    }

    // ================= 任务取消 =================

    public Map<String, Object> cancelTask(String taskNo) {
        return taskCommandService.cancelTask(taskNo);
    }

    public String getCancelRejectReason(TaskPlan plan) {
        return taskCommandService.getCancelRejectReason(plan);
    }
}
