package com.warehouse.wcs.service.task.step.write;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/** PLC 写入种类元信息：不占车辆，无取货概念 */
@Component
public class PlcWriteDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.PLC_WRITE.name();
    }

    @Override
    public String displayName() {
        return StepKind.PLC_WRITE.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
