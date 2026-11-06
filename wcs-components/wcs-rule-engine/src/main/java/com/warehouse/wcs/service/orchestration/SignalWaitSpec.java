package com.warehouse.wcs.service.orchestration;

/**
 * SIGNAL_WAIT 步骤的 stepConfig 规格（计划 4.4 节）。
 *
 * <p>对应 stepConfig JSON：</p>
 * <pre>{@code
 * {
 *   "device": "PLC-01",
 *   "tag": "Station3.AllowIn",
 *   "expect": "1",
 *   "mode": "LEVEL",              // LEVEL(默认) / EDGE
 *   "fanout": false,              // 默认 false：信号首次匹配即消费，防止满盘信号放行多任务
 *   "timeout": "PT10M",           // ISO-8601 时长，必填
 *   "onTimeout": "SUSPEND",       // SUSPEND(默认) / FAIL
 *   "ack": { "writeTag": "Station3.AllowInAck", "value": "1", "pulseMs": 500 }  // 可选
 * }
 * }</pre>
 */
public class SignalWaitSpec {

    /** 信号源设备编码（PLC 设备） */
    private String device;

    /** 信号点变量名（按点表配置） */
    private String tag;

    /** 期望值（字符串比较，通常为 "1"） */
    private String expect;

    /** 匹配模式：LEVEL（默认，当前值匹配即完成，重启安全）/ EDGE（等待一次跳变） */
    private String mode;

    /** 一个信号是否可被多个任务共享消费；默认 false（首次匹配消费） */
    private Boolean fanout;

    /** 超时阈值（ISO-8601，如 PT10M）；运行时强制必填 */
    private String timeout;

    /** 超时处理：SUSPEND（默认，挂起待人工）/ FAIL（走失败补偿） */
    private String onTimeout;

    /** 可选：匹配后回写 PLC 确认位 */
    private Ack ack;

    public static class Ack {
        private String writeTag;
        private String value;
        private Long pulseMs;

        public String getWriteTag() { return writeTag; }
        public void setWriteTag(String writeTag) { this.writeTag = writeTag; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public Long getPulseMs() { return pulseMs; }
        public void setPulseMs(Long pulseMs) { this.pulseMs = pulseMs; }
    }

    // ---------- 语义兜底取值 ----------

    public String effectiveMode() {
        return "EDGE".equalsIgnoreCase(mode) ? "EDGE" : "LEVEL";
    }

    public boolean effectiveFanout() {
        return Boolean.TRUE.equals(fanout);
    }

    public String effectiveOnTimeout() {
        return "FAIL".equalsIgnoreCase(onTimeout) ? "FAIL" : "SUSPEND";
    }

    // ---------- Getter / Setter ----------

    public String getDevice() { return device; }
    public void setDevice(String device) { this.device = device; }
    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    public String getExpect() { return expect; }
    public void setExpect(String expect) { this.expect = expect; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public Boolean getFanout() { return fanout; }
    public void setFanout(Boolean fanout) { this.fanout = fanout; }
    public String getTimeout() { return timeout; }
    public void setTimeout(String timeout) { this.timeout = timeout; }
    public String getOnTimeout() { return onTimeout; }
    public void setOnTimeout(String onTimeout) { this.onTimeout = onTimeout; }
    public Ack getAck() { return ack; }
    public void setAck(Ack ack) { this.ack = ack; }
}
