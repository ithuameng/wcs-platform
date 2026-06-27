package com.warehouse.simulator.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.io.Serializable;

/**
 * RCS 取卸货权限申请请求
 * <p>
 * AGV 行驶至距取货点/卸货点一定距离后，RCS 调用此接口向 WCS 申请是否允许执行取/卸货动作。
 * batchNumber 对应当前步骤的 stepId，taskType 区分取货(PICK)还是卸货(PLACE)。
 */
@Data
public class RcsPickPermissionDto implements Serializable {

    /**
     * 批次号（对应步骤 stepId，下发给 RCS 时的 batchNumber）
     */
    @NotBlank(message = "batchNumber 不能为空")
    private String batchNumber;

    /**
     * 任务类型：PICK=取货，PLACE=卸货
     */
    @NotBlank(message = "taskType 不能为空")
    @Pattern(regexp = "PICK|PLACE", message = "taskType 必须为 PICK 或 PLACE")
    private String taskType;
}
