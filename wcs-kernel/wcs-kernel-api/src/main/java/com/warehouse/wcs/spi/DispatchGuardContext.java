package com.warehouse.wcs.spi;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.TaskStep;

/**
 * 派单就绪守卫上下文（{@link DispatchGuardProvider#check(DispatchGuardContext)} 的入参）。
 *
 * <p>给实现方一次性提供“这一步要动哪里、动什么设备”，避免实现方为凑齐信息再查一遍库位：
 * 步骤本体（含 kind / from / to / 设备编码）+ 源位/目标位库位对象（可能为 null：位置不存在）。</p>
 */
public final class DispatchGuardContext {

    private final TaskStep step;
    private final Position fromPosition;
    private final Position toPosition;

    public DispatchGuardContext(TaskStep step, Position fromPosition, Position toPosition) {
        this.step = step;
        this.fromPosition = fromPosition;
        this.toPosition = toPosition;
    }

    /** 本步骤（非空） */
    public TaskStep getStep() {
        return step;
    }

    /** 源位库位对象（可能为 null：位置不存在/未配置） */
    public Position getFromPosition() {
        return fromPosition;
    }

    /** 目标位库位对象（可能为 null：位置不存在/未配置） */
    public Position getToPosition() {
        return toPosition;
    }

    /** 便捷：本步骤关联设备编码（AGV 编号 / 设备编码；RCS 自主选车时可能为空） */
    public String deviceCode() {
        return step == null ? null : step.getAssignedAgvId();
    }

    /** 便捷：源位库位编码（可能为空） */
    public String fromCode() {
        return step == null ? null : step.getFromPosition();
    }

    /** 便捷：目标位库位编码（可能为空） */
    public String toCode() {
        return step == null ? null : step.getToPosition();
    }

    @Override
    public String toString() {
        return String.format("DispatchGuardContext{step=%s %s→%s, device=%s}",
                step == null ? null : step.getKind(), fromCode(), toCode(), deviceCode());
    }
}
