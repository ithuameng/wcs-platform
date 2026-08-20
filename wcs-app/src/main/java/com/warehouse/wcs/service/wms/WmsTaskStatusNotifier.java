package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.TaskStatusNotifier;
import org.springframework.stereotype.Component;

/**
 * 任务状态通知 SPI 的 WMS 适配实现。
 *
 * <p>将编排框架的任务状态变更（CREATED / EXECUTING / DONE / FAILED / CANCELLED）
 * 透传给 {@link WmsCallbackService}，由其完成对 WMS 的回调通知。</p>
 */
@Component
public class WmsTaskStatusNotifier implements TaskStatusNotifier {

    private final WmsCallbackService wmsCallbackService;

    public WmsTaskStatusNotifier(WmsCallbackService wmsCallbackService) {
        this.wmsCallbackService = wmsCallbackService;
    }

    @Override
    public void notifyStatus(TaskPlan plan, String status) {
        wmsCallbackService.notifyStatus(plan, status);
    }

    @Override
    public void notifyPooledOrderStatus(String taskNo, String status, TaskSource source,
                                        String taskType, String fromCode, String toCode) {
        wmsCallbackService.notifyPooledOrderStatus(taskNo, status, source, taskType, fromCode, toCode);
    }
}
