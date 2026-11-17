package com.warehouse.wcs.service.orchestration;

/**
 * PLC_WRITE 步骤的 stepConfig 规格。
 *
 * <p>对应 stepConfig JSON：</p>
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
 * <p>执行语义：写成功即步骤完成（同步动作，不占车辆）；重试路径（队列重投 / 异常单
 * 断点续做）会<b>重新写入</b>——指令类写入天然幂等（写同一值），脉冲回执会再次触发。</p>
 */
public class PlcWriteSpec {

    /** PLC 设备编码 */
    private String device;

    /** 写入的变量名（按点表配置） */
    private String tag;

    /** 写入值（字符串形式） */
    private String value;

    /** 脉冲回零时长（毫秒）：>0 时写入后延迟自动回写 "0"；0/null 为保持写入 */
    private Long pulseMs;

    /** 写后回读校验：归一化不一致时步骤失败（默认 false） */
    private Boolean verify;

    // ---------- 语义兜底取值 ----------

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
    public Boolean getVerify() { return verify; }
    public void setVerify(Boolean verify) { this.verify = verify; }
}
