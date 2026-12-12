package com.warehouse.wcs.service.orchestration;

/**
 * DEVICE_MOVE 步骤的 stepConfig 规格（固定式设备搬运：堆垛机 / 穿梭车 / 提升机）。
 *
 * <p>语义：向固定式设备的控制系统下发一次搬运任务，随后等待其异步回调即完成；
 * 一个步骤内封装「下发 + 等待回调」，<b>不占用车辆</b>。与 {@code VEHICLE_MOVE} 同构，
 * 差异仅在"执行者"是固定式设备而非 AGV：下发走 {@code AgvDriver}（按 {@link #device}
 * 路由到对应 RCS 实例/协议驱动），完成走既有的 RCS 异步回调链路
 * （{@code /rcs/callback/{instanceKey} → handleRcsCallback}）。</p>
 *
 * <p><b>协议走驱动适配</b>：本规格只声明"下发给哪个设备、执行什么动作"，厂商字段映射
 * （成功码、字段命名、报文包裹）收敛在 {@code AgvDriver} 实现内，标准步骤零厂商耦合。</p>
 *
 * <pre>{@code
 * {
 *   "device": "STACKER-01",    // 设备实例编码（RCS 实例 key，决定驱动协议与地址）；为空走默认实例
 *   "command": "MOVE"          // 动作编码，写入下发报文的 type 字段（如 MOVE/PICK/PUT）
 * }
 * }</pre>
 *
 * <p>下发报文体（{@code requestData}）在编译期由 {@code stepBuilder.buildDeviceRequestData}
 * 组装为规范 RCS 任务报文（batchNumber + type + sourceCode + targetCode），厂商差异由驱动覆写。</p>
 */
public class DeviceMoveSpec {

    /** 设备实例编码（= RCS 实例 key，用于定位协议驱动与地址）；为空或未配置多实例时走默认实例 */
    private String device;

    /** 动作编码，写入下发报文的 type 字段（如 MOVE / PICK / PUT） */
    private String command;

    // ---------- Getter / Setter ----------

    public String getDevice() {
        return device;
    }

    public void setDevice(String device) {
        this.device = device;
    }

    public String getCommand() {
        return command;
    }

    public void setCommand(String command) {
        this.command = command;
    }
}
