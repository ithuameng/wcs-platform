package com.warehouse.wcs.service.task.step.signal;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/** 信号等待种类元信息：不占车辆，无取货概念 */
@Component
public class SignalWaitDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.SIGNAL_WAIT.name();
    }

    @Override
    public String displayName() {
        return StepKind.SIGNAL_WAIT.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
