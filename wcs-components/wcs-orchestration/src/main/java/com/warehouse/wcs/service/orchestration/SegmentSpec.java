package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;

/**
 * 多段编排的单段模板（P3-1）。
 *
 * <p>一个 {@code SegmentSpec} 描述任务中的一段：谁来做（{@code vehicleClass} / {@code robotId}）、
 * 做什么（{@code stepKind}）、从哪里到哪里、承载态与状态期望如何。</p>
 *
 * <p>所有状态字段均可留空，由 {@link MultiSegmentPlanBuilder} 按"链条承载"语义统一推导：</p>
 * <ul>
 *   <li>首段 {@code expectFromState} 默认取起点当前状态（HAS_RACK_GOODS / HAS_RACK）；</li>
 *   <li>中间段 {@code expectFromState} 默认取承载态（上一段落在此点）；</li>
 *   <li>{@code afterFromState} 默认 FREE（取走即清空），{@code afterToState} 默认承载态（放下）。</li>
 * </ul>
 *
 * <p>{@code stepKind} 为非车辆步骤（如 SIGNAL_WAIT）时，该段不产生位移：
 * 起点/终点自动沿用链条当前点位，{@code stepConfig} 承载该种类的专属参数（如
 * {@link SignalWaitSpec} 的 JSON）。</p>
 */
public class SegmentSpec {

    /** 步骤种类，默认 VEHICLE_MOVE */
    private StepKind stepKind = StepKind.VEHICLE_MOVE;

    /** 本段车辆品类（LATENT / CARRY / ...）；为空则取全局默认值 */
    private String vehicleClass;

    /** 本段指定车辆 ID（可空）；非空时 RCS 精确派车，品类由车队配置推导 */
    private String robotId;

    /** 本段起点；首段必填，后续段留空即自动衔接上一段终点 */
    private String fromPosition;

    /** 本段终点；车辆步骤必填 */
    private String toPosition;

    /** 链条承载态（HAS_RACK_GOODS / HAS_RACK）；为空则按起点当前状态推导，仅首段生效 */
    private PositionState carryState;

    /** 源位期望状态；为空按链条推导 */
    private PositionState expectFromState;

    /** 目标位期望状态；为空默认 FREE */
    private PositionState expectToState;

    /** 完成后源位状态；为空默认 FREE */
    private PositionState afterFromState;

    /** 完成后目标位状态；为空默认承载态 */
    private PositionState afterToState;

    /** 本段 RCS 请求的高度上限（可空） */
    private Integer maxHeight;

    /** 本段专属参数 JSON（非车辆步骤必填，如 SIGNAL_WAIT 的 device/tag/expect/timeout） */
    private String stepConfig;

    /** 本段仓储位所在巷道编码（可空，入库末段常用） */
    private String storageAisleCode;

    public SegmentSpec() {
    }

    /** 便捷构造：车辆搬运用 A → B */
    public static SegmentSpec move(String vehicleClass, String from, String to) {
        SegmentSpec spec = new SegmentSpec();
        spec.vehicleClass = vehicleClass;
        spec.fromPosition = from;
        spec.toPosition = to;
        return spec;
    }

    /** 便捷构造：信号等待段（在链条当前点位等待，stepConfig 见 {@link SignalWaitSpec}） */
    public static SegmentSpec signalWait(String stepConfig) {
        SegmentSpec spec = new SegmentSpec();
        spec.stepKind = StepKind.SIGNAL_WAIT;
        spec.stepConfig = stepConfig;
        return spec;
    }

    /** 便捷构造：信号写入段（在链条当前点位写指令，stepConfig 见 {@link SignalWriteSpec}） */
    public static SegmentSpec signalWrite(String stepConfig) {
        SegmentSpec spec = new SegmentSpec();
        spec.stepKind = StepKind.SIGNAL_WRITE;
        spec.stepConfig = stepConfig;
        return spec;
    }

    // ---------- 链式设置（便于编排代码与反序列化后补齐） ----------

    public SegmentSpec vehicle(String vehicleClass) {
        this.vehicleClass = vehicleClass;
        return this;
    }

    public SegmentSpec robot(String robotId) {
        this.robotId = robotId;
        return this;
    }

    public SegmentSpec carry(PositionState carryState) {
        this.carryState = carryState;
        return this;
    }

    public SegmentSpec maxHeight(Integer maxHeight) {
        this.maxHeight = maxHeight;
        return this;
    }

    public SegmentSpec aisle(String storageAisleCode) {
        this.storageAisleCode = storageAisleCode;
        return this;
    }

    public SegmentSpec config(String stepConfig) {
        this.stepConfig = stepConfig;
        return this;
    }

    // ---------- Getter / Setter ----------

    public StepKind getStepKind() { return stepKind; }
    public void setStepKind(StepKind stepKind) { this.stepKind = stepKind; }

    public String getVehicleClass() { return vehicleClass; }
    public void setVehicleClass(String vehicleClass) { this.vehicleClass = vehicleClass; }

    public String getRobotId() { return robotId; }
    public void setRobotId(String robotId) { this.robotId = robotId; }

    public String getFromPosition() { return fromPosition; }
    public void setFromPosition(String fromPosition) { this.fromPosition = fromPosition; }

    public String getToPosition() { return toPosition; }
    public void setToPosition(String toPosition) { this.toPosition = toPosition; }

    public PositionState getCarryState() { return carryState; }
    public void setCarryState(PositionState carryState) { this.carryState = carryState; }

    public PositionState getExpectFromState() { return expectFromState; }
    public void setExpectFromState(PositionState expectFromState) { this.expectFromState = expectFromState; }

    public PositionState getExpectToState() { return expectToState; }
    public void setExpectToState(PositionState expectToState) { this.expectToState = expectToState; }

    public PositionState getAfterFromState() { return afterFromState; }
    public void setAfterFromState(PositionState afterFromState) { this.afterFromState = afterFromState; }

    public PositionState getAfterToState() { return afterToState; }
    public void setAfterToState(PositionState afterToState) { this.afterToState = afterToState; }

    public Integer getMaxHeight() { return maxHeight; }
    public void setMaxHeight(Integer maxHeight) { this.maxHeight = maxHeight; }

    public String getStepConfig() { return stepConfig; }
    public void setStepConfig(String stepConfig) { this.stepConfig = stepConfig; }

    public String getStorageAisleCode() { return storageAisleCode; }
    public void setStorageAisleCode(String storageAisleCode) { this.storageAisleCode = storageAisleCode; }

    @Override
    public String toString() {
        return String.format("SegmentSpec{%s %s %s→%s, carry=%s, robot=%s}",
                stepKind, vehicleClass, fromPosition, toPosition, carryState, robotId);
    }
}
