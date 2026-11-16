package com.warehouse.wcs.simulator;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 仿真模式配置（从 application-simulator.yml 读取）
 */
@Configuration
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "true")
@ConfigurationProperties(prefix = "wcs.simulation")
public class SimulationConfig {

    /** 是否启用仿真模式 */
    private boolean enabled = false;

    /** 默认倍速：1.0=正常, 64.0=极速 */
    private double speedMultiplier = 1.0;

    /** 模拟 AGV 数量 */
    private int agvCount = 5;

    /** 模拟库位数量 */
    private int positionCount = 200;

    /** 是否启用故障注入 */
    private boolean faultInject = false;

    /**
     * AGV 异常中「可恢复离线」的占比（0~1），其余为「明确失败」（触发 WCS 补偿接管）。
     * 默认 0.75（即异常总概率 80% 中：60% 可恢复离线 / 20% 明确失败）。
     * 测试补偿链路时可调成 0（异常全部走 status=5）。
     */
    private double faultRecoverableRatio = 0.25;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public double getSpeedMultiplier() { return speedMultiplier; }
    public void setSpeedMultiplier(double speedMultiplier) { this.speedMultiplier = speedMultiplier; }

    public int getAgvCount() { return agvCount; }
    public void setAgvCount(int agvCount) { this.agvCount = agvCount; }

    public int getPositionCount() { return positionCount; }
    public void setPositionCount(int positionCount) { this.positionCount = positionCount; }

    public boolean isFaultInject() { return faultInject; }
    public void setFaultInject(boolean faultInject) { this.faultInject = faultInject; }

    public double getFaultRecoverableRatio() { return faultRecoverableRatio; }
    public void setFaultRecoverableRatio(double faultRecoverableRatio) { this.faultRecoverableRatio = faultRecoverableRatio; }
}
