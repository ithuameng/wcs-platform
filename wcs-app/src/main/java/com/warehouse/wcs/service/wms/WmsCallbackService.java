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
        req.setStatus(status);
        req.setTaskType(plan.getTaskType());
        req.setFromCode(plan.getFromCode());
        req.setToCode(plan.getToCode());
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
