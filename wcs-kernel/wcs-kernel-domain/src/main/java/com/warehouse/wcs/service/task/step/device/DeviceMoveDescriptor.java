package com.warehouse.wcs.service.task.step.device;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/** 设备搬运（DEVICE_MOVE）种类元信息：向固定式设备下发搬运任务并等回调，不占车辆，无取货概念 */
@Component
public class DeviceMoveDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.DEVICE_MOVE.name();
    }

    @Override
    public String displayName() {
        return StepKind.DEVICE_MOVE.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
