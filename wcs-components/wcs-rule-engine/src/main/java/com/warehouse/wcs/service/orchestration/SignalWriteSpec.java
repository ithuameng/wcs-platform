package com.warehouse.wcs.service.orchestration;

import java.util.List;

/**
 * SIGNAL_WRITE 步骤的 stepConfig 规格。
 *
 * <p>对应 stepConfig JSON（单写入，存量格式）：</p>
 * <pre>{@code
 * {
 *   "device": "PLC-01",          // 必填：信号源设备编码
 *   "tag": "Station3.Go",        // 必填：写入的变量名（按点表配置）
 *   "value": "1",                // 必填：写入值（字符串形式，按点表数据类型解释）
 *   "pulseMs": 500,              // 可选：>0 时写入后延迟自动回写 "0"（脉冲语义，如放行指令）
 *   "verify": false              // 可选：写后回读校验（默认 false；开启后写入值与回读值
 *                                //   归一化不一致 → 步骤失败，可被重试/异常处置接管）
 * }
 * }</pre>
 *
 * <p>批量写入（配方场景）——一个步骤内连续下发一组写报文，无任务推进间隔，
 * 设备侧按"整组齐了才动作"约定避免半套参数的中间态：</p>
 * <pre>{@code
 * {
 *   "writes": [                                   // 非空时覆盖顶层单写字段
 *     { "device": "PLC-01", "tag": "R.Mode",  "value": "3" },
 *     { "device": "PLC-01", "tag": "R.Slot",  "value": "7" },
 *     { "device": "PLC-01", "tag": "R.Speed", "value": "1200", "pulseMs": null }
 *   ],
 *   "verify": true                // 批量时对每条写入逐一回读校验
 * }
 * }</pre>
 *
 * <p>执行语义：按顺序逐条写（记录进度日志），任一条失败整步失败（failStep）；
 * 重试路径（队列重投 / 异常单断点续做）会<b>整组重新写入</b>——指令类写入天然幂等
 * （写同一值），脉冲回执会再次触发。verify 开启时每条写后回读比对。</p>
 */
public class SignalWriteSpec {

    // ---------- 顶层单写字段（存量格式；writes 非空时忽略） ----------

    /** PLC 设备编码 */
    private String device;

    /** 写入的变量名（按点表配置） */
    private String tag;

    /** 写入值（字符串形式） */
    private String value;

    /** 脉冲回零时长（毫秒）：>0 时写入后延迟自动回写 "0"；0/null 为保持写入 */
    private Long pulseMs;

    // ---------- 批量写（可选） ----------

    /** 批量写入列表；非空时覆盖顶层单写字段 */
    private List<WriteItem> writes;

    /** 写后回读校验：归一化不一致时步骤失败（默认 false）；批量写对每条逐一校验 */
    private Boolean verify;

    /** 批量写入条目（device/tag/value 必填；pulseMs 可选） */
    public static class WriteItem {
        private String device;
        private String tag;
        private String value;
        private Long pulseMs;

        public String getDevice() { return device; }
        public void setDevice(String device) { this.device = device; }
        public String getTag() { return tag; }
        public void setTag(String tag) { this.tag = tag; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public Long getPulseMs() { return pulseMs; }
        public void setPulseMs(Long pulseMs) { this.pulseMs = pulseMs; }
    }

    // ---------- 语义兜底取值 ----------

    /**
     * 生效写入列表：writes 非空返回之，否则由顶层单写字段构造单条列表
     * （存量格式兼容——runtime 只处理列表，不感知两种来源）。
     */
    public List<WriteItem> effectiveWrites() {
        if (writes != null && !writes.isEmpty()) {
            return writes;
        }
        WriteItem single = new WriteItem();
        single.setDevice(device);
        single.setTag(tag);
        single.setValue(value);
        single.setPulseMs(pulseMs);
        return List.of(single);
    }

    public boolean effectiveVerify() {
        return Boolean.TRUE.equals(verify);
    }

    // ---------- Getter / Setter ----------

    public String getDevice() { return device; }
    public void setDevice(String device) { this.device = device; }
    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public Long getPulseMs() { return pulseMs; }
    public void setPulseMs(Long pulseMs) { this.pulseMs = pulseMs; }
    public List<WriteItem> getWrites() { return writes; }
    public void setWrites(List<WriteItem> writes) { this.writes = writes; }
    public Boolean getVerify() { return verify; }
    public void setVerify(Boolean verify) { this.verify = verify; }
}
