package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.StepKind;
import org.springframework.stereotype.Component;

/** 车辆搬运种类元信息（存量唯一种类，S2 框架化登记） */
@Component
public class VehicleMoveDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.VEHICLE_MOVE.name();
    }

    @Override
    public String displayName() {
        return StepKind.VEHICLE_MOVE.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return true;
    }

    @Override
    public java.util.Set<StepOps> availableOps() {
        // 车辆步骤独有：模拟取货完成回调 + 失败补偿
        return StepOps.of(StepOps.PICKUP, StepOps.RETRY, StepOps.FORCE_COMPLETE,
                StepOps.COMPENSATE, StepOps.CANCEL);
    }

    @Override
    public StepRetrySpec retrySpec() {
        // 车辆移动是最典型的"物理未动、可原样重发"场景：退避缩短到 15s、允许 5 次，
        // 尽量熬过 RCS 瞬时不可用；仍只对全局白名单内的失败类型（下发失败/超时/设备离线）生效。
        return StepRetrySpec.of(5, 15000L);
    }
}
