package com.warehouse.wcs.controller;

import cn.hutool.core.util.StrUtil;
import com.warehouse.wcs.agv.RcsConfigService;
import com.warehouse.wcs.agv.RcsDriverDispatcher;
import com.warehouse.wcs.agv.RcsInstanceRegistry;
import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.config.RcsApiConfig;
import com.warehouse.wcs.config.VehicleClassRegistry;
import com.warehouse.wcs.entity.AgvFleetEntity;
import com.warehouse.wcs.entity.RcsInstanceEntity;
import com.warehouse.wcs.entity.RcsVehicleClassEntity;
import com.warehouse.wcs.spi.RcsInstance;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RCS 配置 REST API（RCS 实例 + 车辆品类可视化维护）。
 *
 * <p>路径前缀：{@code /api/rcs-config}。</p>
 *
 * <p>配置权威在数据库（{@code t_rcs_instance} / {@code t_rcs_vehicle_class}）。
 * 保存/删除只写库，<b>不</b>自动刷新内存缓存——改完需重启后端，或在页面点
 * 「重载到内存」（{@code POST /reload}）立即生效。</p>
 */
@RestController
@RequestMapping("/api/rcs-config")
public class RcsConfigController {

    private static final Logger log = LoggerFactory.getLogger(RcsConfigController.class);

    private final RcsConfigService rcsConfigService;
    private final VehicleClassRegistry vehicleClassRegistry;
    private final RcsInstanceRegistry rcsInstanceRegistry;
    private final RcsApiConfig rcsApiConfig;
    private final RcsDriverDispatcher rcsDriverDispatcher;
    private final AgvFleetConfig agvFleetConfig;

    public RcsConfigController(RcsConfigService rcsConfigService,
                               VehicleClassRegistry vehicleClassRegistry,
                               RcsInstanceRegistry rcsInstanceRegistry,
                               RcsApiConfig rcsApiConfig,
                               RcsDriverDispatcher rcsDriverDispatcher,
                               AgvFleetConfig agvFleetConfig) {
        this.rcsConfigService = rcsConfigService;
        this.vehicleClassRegistry = vehicleClassRegistry;
        this.rcsInstanceRegistry = rcsInstanceRegistry;
        this.rcsApiConfig = rcsApiConfig;
        this.rcsDriverDispatcher = rcsDriverDispatcher;
        this.agvFleetConfig = agvFleetConfig;
    }

    // ────────────────────────── 总览 ──────────────────────────

    /** 总览：全局开关 + 实例列表 + 回调地址 + 品类列表 + 品类→实例解析结果 */
    @GetMapping("/overview")
    public Map<String, Object> overview(HttpServletRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("globalEnabled", rcsApiConfig != null && Boolean.TRUE.equals(rcsApiConfig.getEnabled()));
        data.put("instances", rcsInstanceRegistry.instances());
        data.put("instanceKeys", rcsConfigService.keys());
        data.put("callbackUrls", callbackUrls(request));
        data.put("vehicleClasses", vehicleClassRegistry.listAll());
        data.put("routing", routing());
        data.put("adapters", rcsDriverDispatcher.describe());
        Map<String, Object> result = ok();
        result.put("data", data);
        return result;
    }

    /** 当前运行期（内存缓存）的实例列表——与页面列表区分，用于对比"已保存 vs 已生效" */
    @GetMapping("/runtime-instances")
    public Map<String, Object> runtimeInstances() {
        Map<String, Object> result = ok();
        result.put("data", rcsInstanceRegistry.instances());
        return result;
    }

    /** 品类 → 实例 的运行期解析结果（展示"这个品类到底走哪台 RCS"） */
    @GetMapping("/routing")
    public Map<String, Object> routingApi() {
        Map<String, Object> result = ok();
        result.put("data", routing());
        return result;
    }

    /**
     * 当前运行环境已注册的 AGV 驱动适配器（协议标识 → 实现类）。
     *
     * <p>页面用它渲染「适配器」下拉；新增厂商 = 后端新增一个 {@code AgvDriver} 实现，
     * 该实现会出现在这里，无需改前端。</p>
     */
    @GetMapping("/adapters")
    public Map<String, Object> adapters() {
        Map<String, Object> result = ok();
        result.put("data", rcsDriverDispatcher.describe());
        return result;
    }

    // ────────────────────────── RCS 实例 ──────────────────────────

    @GetMapping("/instances")
    public Map<String, Object> listInstances() {
        Map<String, Object> result = ok();
        result.put("data", rcsConfigService.listAll());
        return result;
    }

    @PostMapping("/instances/save")
    public Map<String, Object> saveInstance(@RequestBody RcsInstanceEntity form) {
        try {
            RcsInstanceEntity saved = rcsConfigService.save(form);
            Map<String, Object> result = ok();
            result.put("data", saved);
            String message = "保存成功（重启后端或点「重载到内存」后生效）";
            if (saved != null && StrUtil.isNotBlank(saved.getCallbackPath())) {
                message += "；回调地址 " + saved.getCallbackPath();
            }
            String adapter = StrUtil.trim(saved != null ? saved.getAdapter() : null);
            if (StrUtil.isNotBlank(adapter) && !rcsDriverDispatcher.supports(adapter)) {
                message += "；注意：本环境未注册适配器「" + adapter + "」，下发时将回落 "
                        + RcsDriverDispatcher.DEFAULT_ADAPTER + " 驱动，请确认已部署对应厂商驱动";
            }
            result.put("message", message);
            return result;
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/instances/delete/{instanceKey}")
    public Map<String, Object> deleteInstance(@PathVariable String instanceKey) {
        try {
            rcsConfigService.delete(instanceKey);
            Map<String, Object> result = ok();
            result.put("message", "删除成功（重启后端或点「重载到内存」后生效）");
            return result;
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 连接测试：对该实例的 ip:port 做 TCP 探活（只测端口可达性，不发任何业务请求）。
     */
    @PostMapping("/instances/test")
    public Map<String, Object> testInstance(@RequestBody RcsInstanceEntity form) {
        String host = form != null ? StrUtil.trim(form.getIp()) : null;
        Integer port = form != null ? form.getPort() : null;
        if (StrUtil.isBlank(host) || port == null) {
            return fail("请先填写 RCS 地址与端口");
        }
        int timeout = form.getTimeoutMs() != null && form.getTimeoutMs() > 0
                ? Math.min(form.getTimeoutMs(), 5000) : 2000;
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeout);
            long ms = System.currentTimeMillis() - start;
            Map<String, Object> result = ok();
            result.put("message", "端口可达 " + host + ":" + port + "（" + ms + " ms）");
            return result;
        } catch (Exception e) {
            long ms = System.currentTimeMillis() - start;
            log.warn("RCS 连接测试失败 {}:{}（{}ms）: {}", host, port, ms, e.getMessage());
            Map<String, Object> result = fail("连接失败（" + ms + " ms）: " + e.getMessage());
            return result;
        }
    }

    // ────────────────────────── 车辆品类 ──────────────────────────

    @GetMapping("/vehicle-classes")
    public Map<String, Object> listVehicleClasses() {
        Map<String, Object> result = ok();
        result.put("data", vehicleClassRegistry.listAll());
        return result;
    }

    @PostMapping("/vehicle-classes/save")
    public Map<String, Object> saveVehicleClass(@RequestBody RcsVehicleClassEntity form) {
        try {
            String mapped = form != null ? StrUtil.trim(form.getRcsInstance()) : null;
            if (StrUtil.isNotBlank(mapped) && !rcsConfigService.keyExists(mapped)) {
                return fail("所属 RCS 实例不存在: " + mapped + "（请先在「RCS 实例」页新增）");
            }
            RcsVehicleClassEntity saved = vehicleClassRegistry.save(form);
            Map<String, Object> result = ok();
            result.put("data", saved);
            result.put("message", "保存成功（重启后端或点「重载到内存」后生效）");
            return result;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/vehicle-classes/delete/{classCode}")
    public Map<String, Object> deleteVehicleClass(@PathVariable String classCode) {
        try {
            vehicleClassRegistry.delete(classCode);
            Map<String, Object> result = ok();
            result.put("message", "删除成功（重启后端或点「重载到内存」后生效）");
            return result;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    // ────────────────────────── AGV 车队 ──────────────────────────

    @GetMapping("/agv-fleet")
    public Map<String, Object> listAgvFleet() {
        Map<String, Object> result = ok();
        result.put("data", agvFleetConfig.listAll());
        return result;
    }

    /** 当前内存已生效的车队（品类 → AGV ID 列表），与页面列表对比「已保存 vs 已生效」 */
    @GetMapping("/runtime-agv-fleet")
    public Map<String, Object> runtimeAgvFleet() {
        Map<String, Object> result = ok();
        result.put("data", agvFleetConfig.runtimeFleet());
        return result;
    }

    @PostMapping("/agv-fleet/save")
    public Map<String, Object> saveAgvFleet(@RequestBody AgvFleetEntity form) {
        try {
            Map<String, Object> saved = agvFleetConfig.save(
                    form != null ? form.getId() : null,
                    form != null ? form.getAgvId() : null,
                    form != null ? form.getVehicleClass() : null,
                    form != null ? form.getAgvName() : null,
                    form != null ? form.getEnabled() : null,
                    form != null ? form.getSortNo() : null,
                    form != null ? form.getRemark() : null);
            saved.put("message", "保存成功（重启后端或点「重载到内存」后生效）");
            return saved;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/agv-fleet/delete/{id}")
    public Map<String, Object> deleteAgvFleet(@PathVariable Long id) {
        try {
            if (!agvFleetConfig.delete(id)) {
                return fail("记录不存在或已被删除");
            }
            Map<String, Object> result = ok();
            result.put("message", "删除成功（重启后端或点「重载到内存」后生效）");
            return result;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    // ────────────────────────── 重载 ──────────────────────────

    /** 重载配置到内存（等效于重启后端，无需重启进程） */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        rcsConfigService.reload();
        vehicleClassRegistry.reload();
        agvFleetConfig.reload();
        rcsInstanceRegistry.rebuild();
        rcsDriverDispatcher.refresh();
        Map<String, Object> result = ok();
        result.put("message", "已重载到内存：" + rcsConfigService.describe());
        return result;
    }

    // ────────────────────────── 内部 ──────────────────────────

    /**
     * 各实例的入站回调地址：相对路径取实例生效中的 {@code callbackPath}，
     * 完整 URL 按当前请求的 scheme/host/context 拼接，供页面展示与一键复制。
     */
    private Map<String, Object> callbackUrls(HttpServletRequest request) {
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        Map<String, Object> map = new LinkedHashMap<>();
        for (RcsInstance inst : rcsInstanceRegistry.instances()) {
            String path = inst.getCallbackPath();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("path", path);
            item.put("url", StrUtil.isBlank(path) ? null : base + path);
            map.put(inst.getKey(), item);
        }
        return map;
    }

    /** 品类 → 实例解析结果（页面展示"这个品类实际走哪个实例"） */
    private List<Map<String, Object>> routing() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (RcsVehicleClassEntity vc : vehicleClassRegistry.listAll()) {
            String code = vc.getClassCode();
            RcsInstance inst = rcsInstanceRegistry.resolve(code);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("classCode", code);
            item.put("className", vc.getClassName());
            item.put("enabled", Boolean.TRUE.equals(vc.getEnabled()));
            item.put("robotTag", vehicleClassRegistry.robotTag(code));
            item.put("configuredInstance", vc.getRcsInstance());
            item.put("resolvedInstance", inst != null ? inst.getKey() : null);
            item.put("resolvedAssign", inst != null && inst.isRcsAssign());
            item.put("resolvedEnabled", inst != null && inst.isEnabled());
            list.add(item);
        }
        return list;
    }

    private static Map<String, Object> ok() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        return result;
    }

    private static Map<String, Object> fail(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", message);
        return result;
    }
}
