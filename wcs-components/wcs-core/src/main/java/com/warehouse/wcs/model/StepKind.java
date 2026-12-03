package com.warehouse.wcs.model;

/**
 * 步骤种类（做什么）——与车辆品类（vehicleClass，谁来做）正交。
 *
 * <p>S0 仅引入 VEHICLE_MOVE（存量唯一种类，保证零行为变化）；
 * S3 起按步骤执行框架扩展非车辆种类（如 SIGNAL_WAIT 信号等待）。</p>
 */
public enum StepKind {
    /** 车辆搬运：下发一次 RCS 运输任务并等待回调（存量唯一种类） */
    VEHICLE_MOVE("车辆搬运"),
    /** 信号等待：等待外部信号（PLC 点位等）满足期望值后完成，不占车辆（S3） */
    SIGNAL_WAIT("信号等待"),
    /** PLC 写入：向 PLC 点位写入指令值（可选写后回读校验），写成功即完成，不占车辆 */
    SIGNAL_WRITE("信号写入"),
    /** 输送线搬运：向输送线 PLC 下发启动指令并等待"到位"信号满足，不占车辆（S3） */
    CONVEYOR_MOVE("输送线搬运"),
    /** 设备搬运：向固定式设备（堆垛机/穿梭车/提升机）驱动下发搬运任务并等待回调完成，不占车辆（S4） */
    DEVICE_MOVE("设备搬运"),
    /** 运行期分支：步骤执行时按实时上下文求值条件，选中一条分支、跳过另一条（S5） */
    RUNTIME_GUARD("运行期分支");

    private final String desc;

    StepKind(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}
