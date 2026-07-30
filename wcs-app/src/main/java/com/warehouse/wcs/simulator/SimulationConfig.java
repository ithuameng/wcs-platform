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
}
