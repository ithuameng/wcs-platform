package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.callback.CallbackRequest;
import com.warehouse.wcs.callback.ReliableCallbackService;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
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
    private final LocationCodeMappingProvider mappingProvider;

    public WmsCallbackService(ReliableCallbackService reliableCallbackService,
                              LocationCodeMappingProvider mappingProvider) {
        this.reliableCallbackService = reliableCallbackService;
        this.mappingProvider = mappingProvider;
    }

    /** 内部库位码 → WMS 外部编码（未配置映射时原样返回） */
    private String toExternalCode(String locationCode) {
        return mappingProvider.toExternalOrDefault(LocationCodeMappingProvider.SYSTEM_WMS, locationCode);
    }

    /** 任务状态变更时回写 WMS（仅 WMS 下发任务） */
    public void notifyStatus(TaskPlan plan, String status) {
        if (plan.getSource() != TaskSource.WMS) {
            return;
        }
        String externalStatus = toExternalStatus(status);
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo(plan.getTaskNo());
        req.setStatus(externalStatus);
        req.setTaskType(plan.getTaskType());
        req.setFromCode(toExternalCode(plan.getFromCode()));
        req.setToCode(toExternalCode(plan.getToCode()));
        // 链号透传（P3-3）：LIFO 倒库链任务携带，普通任务该字段为 null 不下发，老上游忽略即可
        if (plan.getChainNo() != null) {
            req.addPayload("chainNo", plan.getChainNo());
        }
        attachProgress(req, plan, externalStatus);
        reliableCallbackService.notifyStatus(req);
    }

    /**
     * 进度字段扩展（P3-3）：在回调报文里附带段级进度，老上游忽略新字段即可。
     *
     * <p>字段：</p>
     * <ul>
     *   <li>{@code stage}：对外状态（CREATED / EXECUTING / DONE / FAILED / CANCELLED），便于上游统一判读；</li>
     *   <li>{@code totalSegs}：任务总段数（= 计划步骤数）；</li>
     *   <li>{@code segNo}：当前/失败段号（1-based；CREATED 为 0，DONE 等于 totalSegs）；</li>
     *   <li>{@code progress}：已完成百分比 0~100（CREATED=0、DONE=100）。</li>
     * </ul>
     *
     * <p><b>已知边界</b>：可靠回调的幂等键是 {@code (taskNo, status)}，因此同一任务
     * EXECUTING 只上报一次 —— 多段任务的中途进度不会逐段推送，段级信息主要体现在
     * FAILED（哪一段失败）与 DONE（总段数）上。若上游需要逐段跟踪，需新增独立的
     * 进度通道（非状态回调），本类不擅自扩展对外契约。</p>
     */
    private void attachProgress(CallbackRequest req, TaskPlan plan, String externalStatus) {
        int total = plan.getTotalSteps();
        if (total <= 0) {
            return;
        }
        String stage = externalStatus == null ? null : externalStatus.trim().toUpperCase();
        int completed = Math.max(0, Math.min(plan.getCurrentStepIndex(), total));
        int segNo;
        int progress;
        if ("CREATED".equals(stage)) {
            segNo = 0;
            progress = 0;
        } else if ("DONE".equals(stage)) {
            segNo = total;
            progress = 100;
        } else {
            segNo = Math.min(completed + 1, total);
            progress = (int) Math.round(completed * 100.0 / total);
        }
        req.addPayload("stage", stage != null ? stage : externalStatus);
        req.addPayload("totalSegs", total);
        req.addPayload("segNo", segNo);
        req.addPayload("progress", progress);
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
        req.setFromCode(toExternalCode(fromCode));
        req.setToCode(toExternalCode(toCode));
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
