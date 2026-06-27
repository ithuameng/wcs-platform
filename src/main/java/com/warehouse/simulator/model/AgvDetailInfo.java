package com.warehouse.simulator.model;

/**
 * AGV 详细信息模型（预留 — 后期对接真实 AGV 系统时使用）
 *
 * <p>目前系统中仅持有 {@code agvId} 和 {@code busy} 状态。当未来 AGV 系统提供
 * 实时接口（RCS / MQTT / OPC-UA）后，通过实现 {@link com.warehouse.simulator.algorithm.AgvDataSource}
 * 将此模型填充完整，即可启用各种智能调度算法。</p>
 *
 * <h3>字段说明</h3>
 * <table>
 *   <tr><th>字段</th><th>类型</th><th>说明</th></tr>
 *   <tr><td>agvId</td><td>String</td><td>AGV 唯一标识，如 LATENT-01</td></tr>
 *   <tr><td>type</td><td>StepType</td><td>AGV 类型（潜伏/搬运）</td></tr>
 *   <tr><td>busy</td><td>boolean</td><td>是否正在执行任务</td></tr>
 *   <tr><td>online</td><td>boolean</td><td>是否在线（通信正常）</td></tr>
 *   <tr><td>x, y</td><td>double</td><td>当前坐标（单位：米）</td></tr>
 *   <tr><td>heading</td><td>double</td><td>当前朝向角度（0-360°）</td></tr>
 *   <tr><td>speed</td><td>double</td><td>当前速度（m/s）</td></tr>
 *   <tr><td>battery</td><td>int</td><td>当前电量百分比（0-100）</td></tr>
 *   <tr><td>loadWeight</td><td>double</td><td>当前负载重量（kg）</td></tr>
 *   <tr><td>hasLoad</td><td>boolean</td><td>是否载货</td></tr>
 *   <tr><td>currentZone</td><td>String</td><td>当前所在调度区域编号</td></tr>
 *   <tr><td>taskCount</td><td>int</td><td>当日已完成任务数</td></tr>
 *   <tr><td>totalMileage</td><td>double</td><td>累计行驶里程（m）</td></tr>
 *   <tr><td>lastReportTime</td><td>long</td><td>最近一次状态上报时间戳（ms）</td></tr>
 *   <tr><td>remainingTaskTime</td><td>long</td><td>当前任务预计剩余时间（ms），空闲时为 0</td></tr>
 *   <tr><td>positionCode</td><td>String</td><td>当前所在库位编码（如果有）</td></tr>
 *   <tr><td>charging</td><td>boolean</td><td>是否正在充电</td></tr>
 * </table>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class AgvDetailInfo {

    // ── 基础标识 ──
    /** AGV 唯一标识 */
    private String agvId;
    /** AGV 类型 */
    private StepType type;
    /** 是否正在执行任务 */
    private boolean busy;
    /** 是否在线 */
    private boolean online;

    // ── 位置信息 ──
    /** X 坐标（米） */
    private double x;
    /** Y 坐标（米） */
    private double y;
    /** 朝向角度（0-360°） */
    private double heading;
    /** 当前所在库位编码 */
    private String positionCode;
    /** 当前所在调度区域 */
    private String currentZone;

    // ── 运动状态 ──
    /** 当前速度（m/s） */
    private double speed;
    /** 最大速度（m/s） */
    private double maxSpeed = 1.5;

    // ── 能源/负载 ──
    /** 电量百分比（0-100） */
    private int battery = 100;
    /** 低电量阈值 */
    private int lowBatteryThreshold = 20;
    /** 是否正在充电 */
    private boolean charging;
    /** 是否载货 */
    private boolean hasLoad;
    /** 负载重量（kg） */
    private double loadWeight;
    /** 最大负载（kg） */
    private double maxLoadWeight = 500;

    // ── 任务统计 ──
    /** 当日已完成任务数 */
    private int taskCount;
    /** 累计行驶里程（m） */
    private double totalMileage;
    /** 当前任务预计剩余时间（ms），空闲时为 0 */
    private long remainingTaskTime;

    // ── 时间 ──
    /** 最近一次状态上报时间戳 */
    private long lastReportTime;

    // ── 构造函数 ──

    public AgvDetailInfo() {}

    /** 最小化构造（仅标识信息） */
    public AgvDetailInfo(String agvId, StepType type) {
        this.agvId = agvId;
        this.type = type;
        this.online = true;
    }

    /** 完整构造 */
    public AgvDetailInfo(String agvId, StepType type, double x, double y,
                         int battery, boolean hasLoad, String currentZone) {
        this.agvId = agvId;
        this.type = type;
        this.x = x;
        this.y = y;
        this.battery = battery;
        this.hasLoad = hasLoad;
        this.currentZone = currentZone;
        this.online = true;
    }

    // ── 便捷判断方法 ──

    /** 是否可用（在线 + 电量充足 + 未在充电） */
    public boolean isAvailable() {
        return online && battery >= lowBatteryThreshold && !charging;
    }

    /** 是否低电量 */
    public boolean isLowBattery() {
        return battery < lowBatteryThreshold;
    }

    /** 是否空闲（在线 + 不忙） */
    public boolean isIdle() {
        return online && !busy;
    }

    // ── Getter / Setter ──

    public String getAgvId() { return agvId; }
    public void setAgvId(String agvId) { this.agvId = agvId; }

    public StepType getType() { return type; }
    public void setType(StepType type) { this.type = type; }

    public boolean isBusy() { return busy; }
    public void setBusy(boolean busy) { this.busy = busy; }

    public boolean isOnline() { return online; }
    public void setOnline(boolean online) { this.online = online; }

    public double getX() { return x; }
    public void setX(double x) { this.x = x; }

    public double getY() { return y; }
    public void setY(double y) { this.y = y; }

    public double getHeading() { return heading; }
    public void setHeading(double heading) { this.heading = heading; }

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

    public String getCurrentZone() { return currentZone; }
    public void setCurrentZone(String currentZone) { this.currentZone = currentZone; }

    public double getSpeed() { return speed; }
    public void setSpeed(double speed) { this.speed = speed; }

    public double getMaxSpeed() { return maxSpeed; }
    public void setMaxSpeed(double maxSpeed) { this.maxSpeed = maxSpeed; }

    public int getBattery() { return battery; }
    public void setBattery(int battery) { this.battery = battery; }

    public int getLowBatteryThreshold() { return lowBatteryThreshold; }
    public void setLowBatteryThreshold(int lowBatteryThreshold) { this.lowBatteryThreshold = lowBatteryThreshold; }

    public boolean isCharging() { return charging; }
    public void setCharging(boolean charging) { this.charging = charging; }

    public boolean isHasLoad() { return hasLoad; }
    public void setHasLoad(boolean hasLoad) { this.hasLoad = hasLoad; }

    public double getLoadWeight() { return loadWeight; }
    public void setLoadWeight(double loadWeight) { this.loadWeight = loadWeight; }

    public double getMaxLoadWeight() { return maxLoadWeight; }
    public void setMaxLoadWeight(double maxLoadWeight) { this.maxLoadWeight = maxLoadWeight; }

    public int getTaskCount() { return taskCount; }
    public void setTaskCount(int taskCount) { this.taskCount = taskCount; }

    public double getTotalMileage() { return totalMileage; }
    public void setTotalMileage(double totalMileage) { this.totalMileage = totalMileage; }

    public long getRemainingTaskTime() { return remainingTaskTime; }
    public void setRemainingTaskTime(long remainingTaskTime) { this.remainingTaskTime = remainingTaskTime; }

    public long getLastReportTime() { return lastReportTime; }
    public void setLastReportTime(long lastReportTime) { this.lastReportTime = lastReportTime; }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("AgvDetailInfo{");
        sb.append("id=").append(agvId);
        sb.append(", type=").append(type != null ? type.getDesc() : "null");
        sb.append(", pos=(").append(String.format("%.1f,%.1f", x, y)).append(")");
        sb.append(", battery=").append(battery).append("%");
        sb.append(", busy=").append(busy);
        sb.append(", online=").append(online);
        sb.append(", load=").append(hasLoad ? loadWeight + "kg" : "empty");
        sb.append(", zone=").append(currentZone);
        if (remainingTaskTime > 0) {
            sb.append(", remain=").append(remainingTaskTime).append("ms");
        }
        sb.append(", tasks=").append(taskCount);
        sb.append(", mileage=").append(String.format("%.0f", totalMileage)).append("m");
        sb.append('}');
        return sb.toString();
    }
}
