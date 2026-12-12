package com.warehouse.wcs.service.task.step.runtimeguard;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import org.springframework.stereotype.Component;

/**
 * 运行期分支（RUNTIME_GUARD）种类元信息：求值实时条件、择一分支，无物理动作、不占车辆。
 *
 * <p>无取货概念；允许取消/重试/强制完成（默认操作集）。重试对守卫本身无副作用，
 * 重新求值即可；强制完成由外壳推进（未选中分支已在首次求值时跳过）。</p>
 */
@Component
public class RuntimeGuardDescriptor implements StepKindDescriptor {

    @Override
    public String kind() {
        return StepKind.RUNTIME_GUARD.name();
    }

    @Override
    public String displayName() {
        return StepKind.RUNTIME_GUARD.getDesc();
    }

    @Override
    public boolean requiresVehicle() {
        return false;
    }
}
