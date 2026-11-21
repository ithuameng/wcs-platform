package com.warehouse.wcs.service.task.step.write;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/** 信号写入（SIGNAL_WRITE）种类元信息：向 PLC 点位写指令值，不占车辆，无取货概念 */
@Component
public class SignalWriteDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.SIGNAL_WRITE.name();
    }

    @Override
    public String displayName() {
        return StepKind.SIGNAL_WRITE.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
