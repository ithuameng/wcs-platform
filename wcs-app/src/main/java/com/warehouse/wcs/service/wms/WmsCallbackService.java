package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.callback.CallbackRequest;
import com.warehouse.wcs.callback.ReliableCallbackService;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * WMS 回调适配器（wcs-app 业务侧）
 *
 * 这是 wcs-reliable-callback 通用框架在 WMS 场景下的薄封装：
 *   - 仅对「WMS 下发」的任务回写（业务策略，框架不关心）；
 *   - 将 TaskPlan 翻译成通用的 {@link CallbackRequest} 后委托给 {@link ReliableCallbackService}。
 *
 * 对外暴露与原 WmsCallbackService 完全一致的方法签名，因此
 * TaskPlanStore / DashboardController / WmsCallbackPanel 等调用方均无需改动。
 */
@Service
public class WmsCallbackService {

    private final ReliableCallbackService reliableCallbackService;

    public WmsCallbackService(ReliableCallbackService reliableCallbackService) {
        this.reliableCallbackService = reliableCallbackService;
    }

    /** 任务状态变更时回写 WMS（仅 WMS 下发任务） */
    public void notifyStatus(TaskPlan plan, String status) {
        if (plan.getSource() != TaskSource.WMS) {
            return;
        }
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo(plan.getTaskNo());
        req.setStatus(toExternalStatus(status));
        req.setTaskType(plan.getTaskType());
        req.setFromCode(plan.getFromCode());
        req.setToCode(plan.getToCode());
        reliableCallbackService.notifyStatus(req);
    }

    /**
     * 蓄单池订单状态变更时回写 WMS（仅 WMS 下发任务）。
     *
     * @param taskNo   任务号
     * @param status   状态（如 CANCELLED）
     * @param source   任务来源
     * @param taskType 任务类型（INBOUND/OUTBOUND）
     * @param fromCode 源位置（可选）
     * @param toCode   目标位置（可选）
     */
    /**
     * 内部状态 → 对外任务状态映射。
     *
     * <p>对外契约只有 CREATED / EXECUTING / DONE / FAILED / CANCELLED 五个值。
     * COMPENSATED（已补偿）是 WCS 内部状态：从 WMS 视角这次搬运并没有成功，
     * 绝不能报 DONE（会造成库位账实不符），统一上报 FAILED 让 WMS 侧自行处置。</p>
     */
    private String toExternalStatus(String status) {
        if (status == null) {
            return null;
        }
        String s = status.trim().toUpperCase();
        if ("COMPENSATED".equals(s) || "COMPENSATING".equals(s)) {
            return "FAILED";
        }
        return status;
    }

    public void notifyPooledOrderStatus(String taskNo, String status, TaskSource source,
                                         String taskType, String fromCode, String toCode) {
        if (source != TaskSource.WMS) {
            return;
        }
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo(taskNo);
        req.setStatus(toExternalStatus(status));
        req.setTaskType(taskType);
        req.setFromCode(fromCode);
        req.setToCode(toCode);
        reliableCallbackService.notifyStatus(req);
    }

    public List<WmsCallbackRetryEntity> queryCallbacks(String taskNo, String retryStatus,
                                                        LocalDateTime startTime, LocalDateTime endTime, int limit) {
        return reliableCallbackService.queryCallbacks(taskNo, retryStatus, startTime, endTime, limit);
    }

    public void resetRetry(Long id) {
        reliableCallbackService.resetRetry(id);
    }

    public Map<String, Long> countByStatus(String taskNo, LocalDateTime startTime, LocalDateTime endTime) {
        return reliableCallbackService.countByStatus(taskNo, startTime, endTime);
    }
}
