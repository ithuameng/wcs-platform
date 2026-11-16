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
}
