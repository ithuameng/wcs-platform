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
import com.warehouse.wcs.service.RuntimeConfigService;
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
import java.util.function.Function;

/**
 * RCS 配置 REST API（RCS 实例 + 车辆品类可视化维护）。
 *
 * <p>路径前缀：{@code /api/rcs-config}。</p>
 *
 * <p>配置权威在数据库（{@code t_rcs_instance} / {@code t_rcs_vehicle_class}）。
 * 保存/删除写库后<b>自动重载到内存即时生效</b>（重载失败仅告警，可点 {@code POST /reload} 重试）；
 * 全局总闸支持热切换并持久化到 {@code t_sys_config}（重启后仍生效）。</p>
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
    private final RuntimeConfigService runtimeConfigService;

    public RcsConfigController(RcsConfigService rcsConfigService,
                               VehicleClassRegistry vehicleClassRegistry,
                               RcsInstanceRegistry rcsInstanceRegistry,
                               RcsApiConfig rcsApiConfig,
                               RcsDriverDispatcher rcsDriverDispatcher,
                               AgvFleetConfig agvFleetConfig,
                               RuntimeConfigService runtimeConfigService) {
        this.rcsConfigService = rcsConfigService;
        this.vehicleClassRegistry = vehicleClassRegistry;
        this.rcsInstanceRegistry = rcsInstanceRegistry;
        this.rcsApiConfig = rcsApiConfig;
        this.rcsDriverDispatcher = rcsDriverDispatcher;
        this.agvFleetConfig = agvFleetConfig;
        this.runtimeConfigService = runtimeConfigService;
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
        data.put("permissionUrls", permissionUrls(request));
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
            StringBuilder message = new StringBuilder(reloadAfterWrite("保存"));
            if (saved != null && StrUtil.isNotBlank(saved.getCallbackPath())) {
                message.append("；回调地址 ").append(saved.getCallbackPath());
            }
            if (saved != null && StrUtil.isNotBlank(saved.getPermissionPath())) {
                message.append("；权限申请地址 ").append(saved.getPermissionPath());
            }
            String adapter = StrUtil.trim(saved != null ? saved.getAdapter() : null);
            if (StrUtil.isNotBlank(adapter) && !rcsDriverDispatcher.supports(adapter)) {
                message.append("；注意：本环境未注册适配器「").append(adapter).append("」，下发时将回落 ")
                        .append(RcsDriverDispatcher.DEFAULT_ADAPTER).append(" 驱动，请确认已部署对应厂商驱动");
            }
            result.put("message", message.toString());
            return result;
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/instances/delete/{instanceKey}")
    public Map<String, Object> deleteInstance(@PathVariable String instanceKey) {
        try {
            String key = StrUtil.trim(instanceKey);
            List<String> refs = classesReferencing(key);
            if (!refs.isEmpty()) {
                return fail("实例「" + key + "」被车辆品类引用，无法删除：" + String.join(", ", refs)
                        + "（请先把这些品类的所属实例改到其它实例或删除后再删）");
            }
            rcsConfigService.delete(key);
            Map<String, Object> result = ok();
            result.put("message", reloadAfterWrite("删除"));
            return result;
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 连接测试：对该实例的 ip:port 做 TCP 探活（只测端口可达性，不发任何业务请求）。
     *
     * <p>两种调用方式：</p>
     * <ul>
     *   <li>抽屉表单：直接 POST 表单里的 {@code ip}/{@code port}（可测"还没保存"的草稿地址）；</li>
     *   <li>列表一键探活：只 POST {@code instanceKey}，后端取<b>已保存</b>配置的地址探测。</li>
     * </ul>
     */
    @PostMapping("/instances/test")
    public Map<String, Object> testInstance(@RequestBody RcsInstanceEntity form) {
        String host = form != null ? StrUtil.trim(form.getIp()) : null;
        Integer port = form != null ? form.getPort() : null;
        Integer timeoutMs = form != null ? form.getTimeoutMs() : null;

        // 只给了 instanceKey（列表内一键探活）：取已保存配置的地址
        String label = null;
        if ((StrUtil.isBlank(host) || port == null) && form != null) {
            String key = StrUtil.trim(form.getInstanceKey());
            RcsInstanceEntity saved = rcsConfigService.get(key);
            if (saved != null) {
                host = StrUtil.trim(saved.getIp());
                port = saved.getPort();
                timeoutMs = saved.getTimeoutMs();
                label = saved.getInstanceKey();
            }
        }
        if (StrUtil.isBlank(host) || port == null) {
            return fail("请先填写 RCS 地址与端口");
        }
        int timeout = timeoutMs != null && timeoutMs > 0 ? Math.min(timeoutMs, 5000) : 2000;
        String target = (label != null ? label + " " : "") + host + ":" + port;
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeout);
            long ms = System.currentTimeMillis() - start;
            Map<String, Object> result = ok();
            result.put("message", "端口可达 " + target + "（" + ms + " ms）");
            return result;
        } catch (Exception e) {
            long ms = System.currentTimeMillis() - start;
            log.warn("RCS 连接测试失败 {}:{}（{}ms）: {}", host, port, ms, e.getMessage());
            return fail("连接失败 " + target + "（" + ms + " ms）: " + e.getMessage());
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
            if (StrUtil.isNotBlank(mapped) && !rcsConfigService.existsInDb(mapped)) {
                return fail("所属 RCS 实例不存在: " + mapped + "（请先在「RCS 实例」页新增）");
            }
            RcsVehicleClassEntity saved = vehicleClassRegistry.save(form);
            Map<String, Object> result = ok();
            result.put("data", saved);
            result.put("message", reloadAfterWrite("保存"));
            return result;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/vehicle-classes/delete/{classCode}")
    public Map<String, Object> deleteVehicleClass(@PathVariable String classCode) {
        try {
            String code = StrUtil.trim(classCode);
            List<String> refs = fleetReferencing(code);
            if (!refs.isEmpty()) {
                return fail("车辆品类「" + code + "」被 AGV 车队引用，无法删除：" + String.join(", ", refs)
                        + "（请先删除或改绑这些 AGV）");
            }
            vehicleClassRegistry.delete(code);
            Map<String, Object> result = ok();
            result.put("message", reloadAfterWrite("删除"));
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
            saved.put("message", reloadAfterWrite("保存"));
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
            result.put("message", reloadAfterWrite("删除"));
            return result;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    // ────────────────────────── 全局总闸 ──────────────────────────

    /**
     * 热切换 RCS 全局总闸（{@code rcs.global.enabled}）：false=所有实例均不真发 HTTP（演练/停机），
     * 并持久化到 {@code t_sys_config}，重启后仍生效。立即生效，无需重启。
     */
    @PostMapping("/global-enabled")
    public Map<String, Object> setGlobalEnabled(@RequestBody(required = false) Map<String, Object> body) {
        Object raw = body != null ? body.get("enabled") : null;
        if (raw == null) {
            return fail("缺少参数 enabled");
        }
        boolean enabled = raw instanceof Boolean ? (Boolean) raw : Boolean.parseBoolean(String.valueOf(raw));
        try {
            boolean now = runtimeConfigService.setGlobalRcsEnabled(enabled);
            Map<String, Object> result = ok();
            result.put("data", now);
            result.put("message", now
                    ? "已开启 RCS 全局下发（立即生效）"
                    : "已关闭 RCS 全局下发：所有实例均不真发 HTTP（立即生效）");
            return result;
        } catch (Exception e) {
            log.warn("切换 RCS 全局开关失败: {}", e.getMessage(), e);
            return fail("切换失败：" + e.getMessage());
        }
    }

    // ────────────────────────── 重载 ──────────────────────────

    /** 重载配置到内存（等效于重启后端，无需重启进程） */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        reloadRegistries();
        Map<String, Object> result = ok();
        result.put("message", "已重载到内存：" + rcsConfigService.describe());
        return result;
    }

    // ────────────────────────── 内部 ──────────────────────────

    /** 从数据库全量重建各内存注册表 */
    private void reloadRegistries() {
        rcsConfigService.reload();
        vehicleClassRegistry.reload();
        agvFleetConfig.reload();
        rcsInstanceRegistry.rebuild();
        rcsDriverDispatcher.refresh();
    }

    /** 写库成功后统一重载到内存，使配置即时生效；重载失败仅告警（数据已入库，可点「重载到内存」重试） */
    private String reloadAfterWrite(String action) {
        try {
            reloadRegistries();
            return action + "成功，已即时生效";
        } catch (Exception e) {
            log.warn("配置已入库但重载到内存失败: {}", e.getMessage(), e);
            return action + "成功，但重载到内存失败：" + e.getMessage() + "（数据已入库，可点「重载到内存」重试）";
        }
    }

    /** 引用了该 RCS 实例的车辆品类 code 列表（删除实例前引用校验用） */
    private List<String> classesReferencing(String instanceKey) {
        List<String> refs = new ArrayList<>();
        if (StrUtil.isBlank(instanceKey)) {
            return refs;
        }
        for (RcsVehicleClassEntity vc : vehicleClassRegistry.listAll()) {
            if (instanceKey.equals(StrUtil.trim(vc.getRcsInstance()))) {
                refs.add(vc.getClassCode());
            }
        }
        return refs;
    }

    /** 引用了该车辆品类的 AGV 列表（删除品类前引用校验用） */
    private List<String> fleetReferencing(String classCode) {
        List<String> refs = new ArrayList<>();
        if (StrUtil.isBlank(classCode)) {
            return refs;
        }
        for (AgvFleetEntity agv : agvFleetConfig.listAll()) {
            if (classCode.equals(StrUtil.trim(agv.getVehicleClass()))) {
                refs.add(StrUtil.blankToDefault(agv.getAgvId(), "id=" + agv.getId()));
            }
        }
        return refs;
    }

    /** 各实例的入站回调地址（相对路径 + 按当前请求 host 拼好的完整 URL），供页面展示与一键复制 */
    private Map<String, Object> callbackUrls(HttpServletRequest request) {
        return inboundUrls(request, RcsInstance::getCallbackPath);
    }

    /** 各实例的入站取卸货权限申请地址（相对路径 + 完整 URL），供页面展示与一键复制 */
    private Map<String, Object> permissionUrls(HttpServletRequest request) {
        return inboundUrls(request, RcsInstance::getPermissionPath);
    }

    /**
     * 各实例的入站地址（回调 / 权限申请共用）：相对路径取实例生效中的配置项，
     * 完整 URL 按当前请求的 scheme/host/context 拼接，供页面展示与一键复制。
     */
    private Map<String, Object> inboundUrls(HttpServletRequest request, Function<RcsInstance, String> pathOf) {
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        Map<String, Object> map = new LinkedHashMap<>();
        for (RcsInstance inst : rcsInstanceRegistry.instances()) {
            String path = pathOf.apply(inst);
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
