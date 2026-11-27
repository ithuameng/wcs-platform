package com.warehouse.wcs.controller;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统运行信息 REST API
 *
 * <p>路径前缀：/api/system
 * <ul>
 *   <li>GET /api/system/info —— 当前激活 profile、是否仿真模式等运行信息（前端顶部提示条用）</li>
 * </ul>
 *
 * <p>说明：与 {@code com.warehouse.wcs.simulator.SimulationController} 不同，
 * 本接口在任何 profile 下都存在（非仿真模式返回 simulation=false），
 * 便于前端始终能判断当前是否处于仿真模式。
 */
@RestController
@RequestMapping("/api/system")
public class SystemInfoController {

    /** 仿真模式 profile 名（对应 application-simulator.yml） */
    private static final String SIMULATOR_PROFILE = "simulator";

    private final Environment environment;

    public SystemInfoController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/info")
    public Map<String, Object> info() {
        String[] activeProfiles = environment.getActiveProfiles();
        List<String> profiles = Arrays.asList(activeProfiles);

        // 双保险：profile 名命中，或 wcs.simulation.enabled=true 任一成立即视为仿真模式
        boolean simulation = profiles.contains(SIMULATOR_PROFILE)
                || environment.acceptsProfiles(Profiles.of(SIMULATOR_PROFILE))
                || Boolean.TRUE.equals(environment.getProperty("wcs.simulation.enabled", Boolean.class));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("appName", environment.getProperty("spring.application.name", "wcs-platform"));
        data.put("profiles", profiles);
        data.put("profileText", profiles.isEmpty() ? "default" : String.join(",", profiles));
        data.put("simulation", simulation);
        data.put("plcSimulation",
                Boolean.TRUE.equals(environment.getProperty("wcs.simulation.plc.enabled", Boolean.class)));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }
}
