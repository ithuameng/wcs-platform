package com.warehouse.simulator.dto;

import lombok.Data;

import javax.validation.constraints.*;
import java.io.Serializable;

@Data
public class RcsResultDto implements Serializable {

    /**
     * 外部订单编号
     */
    @NotBlank(message = "批次号为空")
    private String batchNumber;

    /**
     * 订单状态:  0:init 1:已分解 2:已派发 3:任务中 4:已完成 5:已取消 6:异常
     */
    @NotNull(message = "订单状态为空")
    private Integer status;

    /**
     * 是否取货完成（AGV 已将货物从源位取走）。
     * 仅 status=3（任务中）时有效：true 表示可以立即释放源仓位的锁并更新状态；
     * false 或 null 表示未取货或未知，保持源仓位锁定。
     */
    private Boolean pickupCompleted;
}
