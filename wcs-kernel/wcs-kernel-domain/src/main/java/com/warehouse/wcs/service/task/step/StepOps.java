package com.warehouse.wcs.service.task.step;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 步骤级运维操作——前端任务监控页按钮可用性的唯一事实源。
 *
 * <p>由 {@link StepKindDescriptor#availableOps()} 按 kind 声明，后端在步骤 DTO 中下发
 * {@code availableOps}，前端只认声明不硬编码 kind 判断。未声明时后端兜底为
 * 除 PICKUP 外的通用操作。</p>
 */
public enum StepOps {
    /** 模拟取货完成回调（纯车辆概念，仅 VEHICLE_MOVE） */
    PICKUP,
    /** 重试失败步骤 */
    RETRY,
    /** 强制完成 / 人工放行（文案由前端按 kind 呈现） */
    FORCE_COMPLETE,
    /** 失败补偿：下发反向搬运把车上的货退回原货位或送异常区（仅车辆步骤、且已取货） */
    COMPENSATE,
    /** 取消 */
    CANCEL;

    public static Set<StepOps> of(StepOps... ops) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(ops)));
    }
}
