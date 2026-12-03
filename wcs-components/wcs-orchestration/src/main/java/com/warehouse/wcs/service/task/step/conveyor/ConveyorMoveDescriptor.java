package com.warehouse.wcs.service.task.step.conveyor;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/** 输送线搬运（CONVEYOR_MOVE）种类元信息：启动输送线并等到位，不占车辆，无取货概念 */
@Component
public class ConveyorMoveDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.CONVEYOR_MOVE.name();
    }

    @Override
    public String displayName() {
        return StepKind.CONVEYOR_MOVE.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
