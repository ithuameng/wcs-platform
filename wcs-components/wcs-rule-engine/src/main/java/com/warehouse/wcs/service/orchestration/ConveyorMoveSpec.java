package com.warehouse.wcs.service.orchestration;

/**
 * CONVEYOR_MOVE 步骤的 stepConfig 规格（输送线搬运）。
 *
 * <p>语义：向输送线 PLC 下发一次启动指令，随后等待"到位"信号满足期望值即完成；
 * 一个步骤内封装「启动 + 到位确认」，不占用车辆。到位等待直接复用
 * {@link SignalWaitSpec} 的语义（{@link #toWaitSpec()}）。</p>
 *
 * <pre>{@code
 * {
 *   "device": "CONV-01",           // 输送线 PLC 设备编码（启动 + 到位同一设备）
 *   "startTag": "Conv1.Start",     // 启动点位
 *   "startValue": "1",             // 启动写入值（默认 "1"）
 *   "startPulseMs": 0,             // >0 脉冲启动（写后自动回零）；0/null 常置
 *   "doneTag": "Conv1.AtTarget",   // 到位点位
 *   "doneExpect": "1",             // 到位期望值（默认 "1"）
 *   "timeout": "PT10M",            // ISO-8601 时长，必填
 *   "onTimeout": "SUSPEND",        // SUSPEND(默认) / FAIL
 *   "fanout": false                // 默认 false：首次匹配消费
 * }
 * }</pre>
 */
public class ConveyorMoveSpec {

    /** 输送线 PLC 设备编码（启动与到位同一设备） */
    private String device;

    /** 启动点位（写启动指令） */
    private String startTag;

    /** 启动写入值（缺省 "1"） */
    private String startValue;

    /** 启动脉冲时长(ms)；>0 时写后自动回零，0/null 为保持写入 */
    private Long startPulseMs;

    /** 到位点位（等到达信号） */
    private String doneTag;

    /** 到位期望值（缺省 "1"） */
    private String doneExpect;

    /** 到位超时阈值（ISO-8601，如 PT10M）；运行时强制必填 */
    private String timeout;

    /** 超时处理：SUSPEND（默认，挂起待人工）/ FAIL（走失败补偿） */
    private String onTimeout;

    /** 到位信号是否可被多个任务共享消费；默认 false（首次匹配消费） */
    private Boolean fanout;

    // ---------- 语义兜底取值 ----------

    public String effectiveStartValue() {
        return startValue != null && !startValue.trim().isEmpty() ? startValue.trim() : "1";
    }

    public String effectiveDoneExpect() {
        return doneExpect != null && !doneExpect.trim().isEmpty() ? doneExpect.trim() : "1";
    }

    /**
     * 到位等待规格：把"等到位"映射为一次信号等待（LEVEL 判定，重启安全），
     * 交 {@code SignalWaitManager} 统一处理超时挂起 / 恢复 / 事件轮询 / fanout。
     */
    public SignalWaitSpec toWaitSpec() {
        SignalWaitSpec wait = new SignalWaitSpec();
        wait.setDevice(device);
        wait.setTag(doneTag);
        wait.setExpect(effectiveDoneExpect());
        wait.setMode("LEVEL");
        wait.setTimeout(timeout);
        wait.setOnTimeout(onTimeout);
        wait.setFanout(fanout);
        return wait;
    }

    // ---------- Getter / Setter ----------

    public String getDevice() { return device; }
    public void setDevice(String device) { this.device = device; }
    public String getStartTag() { return startTag; }
    public void setStartTag(String startTag) { this.startTag = startTag; }
    public String getStartValue() { return startValue; }
    public void setStartValue(String startValue) { this.startValue = startValue; }
    public Long getStartPulseMs() { return startPulseMs; }
    public void setStartPulseMs(Long startPulseMs) { this.startPulseMs = startPulseMs; }
    public String getDoneTag() { return doneTag; }
    public void setDoneTag(String doneTag) { this.doneTag = doneTag; }
    public String getDoneExpect() { return doneExpect; }
    public void setDoneExpect(String doneExpect) { this.doneExpect = doneExpect; }
    public String getTimeout() { return timeout; }
    public void setTimeout(String timeout) { this.timeout = timeout; }
    public String getOnTimeout() { return onTimeout; }
    public void setOnTimeout(String onTimeout) { this.onTimeout = onTimeout; }
    public Boolean getFanout() { return fanout; }
    public void setFanout(Boolean fanout) { this.fanout = fanout; }
}
