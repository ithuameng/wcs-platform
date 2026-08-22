package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.CustomStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.config.spi.CustomStrategyProvider;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import com.warehouse.wcs.strategy.sdk.StrategyPackRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 策略链工厂
 *
 * 根据场景配置中的策略名称，动态组装策略执行链。
 * 支持：
 *   - 按场景编码查找策略列表
 *   - 策略不存在时的安全降级
 *   - 策略注册与扩展
 *   - 自定义策略（低代码编排）动态注册
 */
@Component
public class StrategyChainFactory {

    private static final Logger log = LoggerFactory.getLogger(StrategyChainFactory.class);

    /** 策略注册表：策略名 → 策略实例 */
    private final Map<String, OrchestrationStrategy> strategyRegistry = new LinkedHashMap<>();

    /** 自定义策略注册表（懒加载缓存） */
    private final Map<String, DynamicCustomStrategy> customStrategyCache = new ConcurrentHashMap<>();

    /** 插件策略注册表（由 StrategyPackRegistrar 加载的外部 Jar，ConcurrentHashMap 支持与热重载并发读写） */
    private final Map<String, OrchestrationStrategy> pluginStrategyRegistry = new ConcurrentHashMap<>();

    /** 内置策略的能力清单（从策略实例自声明动态构建，不再硬编码） */
    private final Map<String, StrategyCapability> builtinCapabilities;

    /** Jar 级插件加载器 */
    private final StrategyPackRegistrar packRegistrar = new StrategyPackRegistrar();

    private CustomStrategyProvider customStrategyService;

    /**
     * Spring 自动注入所有 OrchestrationStrategy 实现类。
     *
     * 策略名优先取 {@code @StrategyMetadata.name()}，
     * 未标注时回退到类的 simpleName。
     */
    public StrategyChainFactory(List<OrchestrationStrategy> strategies) {
        Map<String, StrategyCapability> caps = new LinkedHashMap<>();
        for (OrchestrationStrategy strategy : strategies) {
            // 跳过 DynamicCustomStrategy，它是由 CustomStrategyService 动态创建的实例，不应注册为内置策略
            if (strategy instanceof DynamicCustomStrategy) continue;

            // 优先取 @StrategyMetadata.name()，回退到 getSimpleName()
            String name = resolveStrategyName(strategy.getClass());
            strategyRegistry.put(name, strategy);

            // 从策略自声明获取能力
            StrategyCapability cap = strategy.getCapability();
            if (cap != null) {
                caps.put(name, cap);
            }
            log.info("注册编排策略: {} (class={})", name, strategy.getClass().getSimpleName());
        }
        this.builtinCapabilities = Collections.unmodifiableMap(caps);
        log.info("策略链工厂初始化完成，共注册 {} 个内置策略，{} 个有自声明能力", strategyRegistry.size(), caps.size());
    }

    /**
     * 解析策略名称：@StrategyMetadata.name() > getSimpleName()
     */
    private String resolveStrategyName(Class<?> clazz) {
        StrategyMetadata meta = clazz.getAnnotation(StrategyMetadata.class);
        if (meta != null && !meta.name().isEmpty()) {
            return meta.name();
        }
        return clazz.getSimpleName();
    }

    /**
     * 启动后扫描 plugins/ 目录，加载第三方策略 Jar。
     */
    @PostConstruct
    public void loadPluginStrategies() {
        try {
            List<OrchestrationStrategy> plugins = packRegistrar.scanAndLoad(null);
            for (OrchestrationStrategy plugin : plugins) {
                String name = resolveStrategyName(plugin.getClass());
                pluginStrategyRegistry.put(name, plugin);
                log.info("加载插件策略: {} (plugins/ 目录)", name);
            }
            if (!plugins.isEmpty()) {
                log.info("从插件目录加载了 {} 个策略", plugins.size());
            }
        } catch (Exception e) {
            log.warn("扫描 plugins/ 目录失败（无 plugins/ 目录时可忽略）: {}", e.getMessage());
        }
    }

    /**
     * 热重载全部插件策略：卸载所有插件 ClassLoader，重新扫描 plugins/ 目录。
     * 供前端上传/重载 API 调用，无需重启应用。
     *
     * @return 本次加载出的策略名列表
     */
    public synchronized List<String> reloadPlugins() {
        packRegistrar.unloadAll();
        pluginStrategyRegistry.clear();
        List<String> names = new ArrayList<>();
        try {
            List<OrchestrationStrategy> plugins = packRegistrar.scanAndLoad(null);
            for (OrchestrationStrategy plugin : plugins) {
                String name = resolveStrategyName(plugin.getClass());
                if (pluginStrategyRegistry.containsKey(name)) {
                    log.warn("插件策略名称冲突，已覆盖: {}", name);
                }
                pluginStrategyRegistry.put(name, plugin);
                names.add(name);
                log.info("热重载加载插件策略: {} (plugins/ 目录)", name);
            }
            log.info("插件策略热重载完成，共加载 {} 个策略", names.size());
        } catch (Exception e) {
            log.warn("热重载插件策略失败: {}", e.getMessage());
        }
        return names;
    }

    /**
     * 安装/加载单个插件 Jar（上传后调用），并注册其中的策略。
     * 若该 Jar 之前已加载，会先卸载旧 ClassLoader 与旧策略，实现热替换。
     *
     * @param jarFile 已落盘到 plugins/ 目录的 Jar 文件
     * @return 本次加载出的策略名列表（空表示 Jar 中没有合法策略）
     */
    public synchronized List<String> installPlugin(File jarFile) {
        uninstallPlugin(jarFile);
        List<String> names = new ArrayList<>();
        try {
            List<OrchestrationStrategy> loaded = packRegistrar.loadFromJar(jarFile);
            for (OrchestrationStrategy plugin : loaded) {
                String name = resolveStrategyName(plugin.getClass());
                if (pluginStrategyRegistry.containsKey(name)) {
                    log.warn("插件策略名称冲突，已覆盖: {} (jar={})", name, jarFile.getName());
                }
                pluginStrategyRegistry.put(name, plugin);
                names.add(name);
                log.info("安装插件策略: {} (jar={})", name, jarFile.getName());
            }
        } catch (Exception e) {
            log.warn("安装插件 {} 失败: {}", jarFile.getName(), e.getMessage());
        }
        return names;
    }

    /**
     * 卸载单个插件 Jar：移除其注册的策略并关闭对应 ClassLoader。
     */
    public synchronized void uninstallPlugin(File jarFile) {
        String jarPath = jarFile.getAbsolutePath();
        for (String name : packRegistrar.getStrategiesByJar(jarPath)) {
            pluginStrategyRegistry.remove(name);
            log.info("卸载插件策略: {} (jar={})", name, jarFile.getName());
        }
        packRegistrar.unload(jarPath);
    }

    /**
     * 获取当前插件的加载器，供 Controller 管理插件目录使用。
     */
    public StrategyPackRegistrar getPackRegistrar() {
        return packRegistrar;
    }

    /**
     * 获取插件存放目录（上传的 Jar 落盘位置，与扫描目录一致）。
     */
    public String getPluginDir() {
        return packRegistrar.resolvePluginDir();
    }

    /**
     * 延迟注入 CustomStrategyService（避免循环依赖）
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCustomStrategyService(CustomStrategyProvider customStrategyService) {
        this.customStrategyService = customStrategyService;
    }

    /**
     * 刷新自定义策略缓存（保存自定义策略后调用）
     */
    public void refreshCustomStrategies() {
        customStrategyCache.clear();
        if (customStrategyService != null) {
            List<CustomStrategy> customStrategies = customStrategyService.listEnabled();
            for (CustomStrategy cs : customStrategies) {
                DynamicCustomStrategy dcs = new DynamicCustomStrategy(cs.getStrategyName(), cs.getTaskType(), cs.getSteps());
                customStrategyCache.put(cs.getStrategyName(), dcs);
                log.info("注册自定义策略: {} (类型={})", cs.getStrategyName(), cs.getTaskType());
            }
        }
    }

    /**
     * 根据策略名称列表构建策略链
     *
     * @param strategyNames 策略类名列表，如 ["NormalInboundStrategy", "InboundWithClearStrategy"]
     * @return 可执行的策略链（按优先级从高到低排列）
     */
    public List<OrchestrationStrategy> buildChain(List<String> strategyNames) {
        if (strategyNames == null || strategyNames.isEmpty()) {
            return Collections.emptyList();
        }

        List<OrchestrationStrategy> chain = new ArrayList<>();
        for (String name : strategyNames) {
            // 优先从内置策略查找
            OrchestrationStrategy strategy = strategyRegistry.get(name);
            if (strategy != null) {
                chain.add(strategy);
                continue;
            }
            // 从插件策略查找
            strategy = pluginStrategyRegistry.get(name);
            if (strategy != null) {
                chain.add(strategy);
                continue;
            }
            // 从自定义策略查找
            DynamicCustomStrategy dcs = customStrategyCache.get(name);
            if (dcs != null) {
                chain.add(dcs);
                continue;
            }
            // 懒加载：从数据库加载
            if (customStrategyService != null) {
                CustomStrategy cs = customStrategyService.getByName(name);
                if (cs != null && cs.isEnabled() && cs.getSteps() != null && !cs.getSteps().isEmpty()) {
                    dcs = new DynamicCustomStrategy(cs.getStrategyName(), cs.getTaskType(), cs.getSteps());
                    customStrategyCache.put(name, dcs);
                    chain.add(dcs);
                    continue;
                }
            }
            log.warn("策略 '{}' 未注册，跳过", name);
        }
        return chain;
    }

    /**
     * 根据场景配置构建入库策略链
     */
    public List<OrchestrationStrategy> buildInboundChain(SceneConfig scene) {
        return buildChain(scene.getInboundStrategyChain());
    }

    /**
     * 根据场景配置构建出库策略链
     */
    public List<OrchestrationStrategy> buildOutboundChain(SceneConfig scene) {
        return buildChain(scene.getOutboundStrategyChain());
    }

    /**
     * 根据场景配置构建补空架策略链
     */
    public List<OrchestrationStrategy> buildReplenishChain(SceneConfig scene) {
        return buildChain(scene.getReplenishStrategyChain());
    }

    /**
     * 根据场景配置构建移库策略链
     */
    public List<OrchestrationStrategy> buildMoveChain(SceneConfig scene) {
        return buildChain(scene.getMoveStrategyChain());
    }

    /**
     * 获取所有已注册的策略名称（含内置 + 自定义）
     */
    public Set<String> getRegisteredStrategyNames() {
        Set<String> all = new LinkedHashSet<>(strategyRegistry.keySet());
        all.addAll(pluginStrategyRegistry.keySet());
        all.addAll(customStrategyCache.keySet());
        if (customStrategyService != null) {
            try {
                customStrategyService.listEnabled().forEach(cs -> all.add(cs.getStrategyName()));
            } catch (Exception e) {
                log.warn("加载自定义策略列表失败: {}", e.getMessage());
            }
        }
        log.debug("当前可用策略: {}", all);
        return Collections.unmodifiableSet(all);
    }

    /**
     * 按名称获取策略实例
     */
    public OrchestrationStrategy getStrategy(String name) {
        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) return s;
        s = pluginStrategyRegistry.get(name);
        if (s != null) return s;
        return customStrategyCache.get(name);
    }

    /**
     * 获取插件策略的 @StrategyMetadata 元信息（名称、描述、分组等）。
     * 内置策略的元信息也可通过此方法获取。
     */
    public StrategyMetadata getStrategyMetadata(String name) {
        // 内置策略
        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) return s.getClass().getAnnotation(StrategyMetadata.class);

        // 插件策略
        s = pluginStrategyRegistry.get(name);
        if (s != null) return s.getClass().getAnnotation(StrategyMetadata.class);

        return null;
    }

    // ==================== 策略兼容性校验 ====================

    /**
     * 获取策略能力信息（内置策略从自声明获取，自定义策略从 DynamicCustomStrategy 推断）
     */
    public StrategyCapability getStrategyCapability(String name) {
        StrategyCapability cap = builtinCapabilities.get(name);
        if (cap != null) return cap;

        // 从插件策略获取（插件策略实现了 getCapability()）
        OrchestrationStrategy plugin = pluginStrategyRegistry.get(name);
        if (plugin != null) {
            cap = plugin.getCapability();
            if (cap != null) return cap;
        }

        // 从自定义策略推断
        DynamicCustomStrategy dcs = customStrategyCache.get(name);
        if (dcs != null) {
            return inferCustomCapability(name, dcs);
        }
        // 懒加载
        if (customStrategyService != null) {
            CustomStrategy cs = customStrategyService.getByName(name);
            if (cs != null && cs.getSteps() != null && !cs.getSteps().isEmpty()) {
                dcs = new DynamicCustomStrategy(cs.getStrategyName(), cs.getTaskType(), cs.getSteps());
                return inferCustomCapability(name, dcs);
            }
        }
        return null;
    }

    private StrategyCapability inferCustomCapability(String name, DynamicCustomStrategy dcs) {
        boolean latent = false, carry = false, needsDock = false;
        if (dcs.getStepDefs() != null) {
            for (CustomStrategy.StepDef step : dcs.getStepDefs()) {
                if ("LATENT".equals(step.getStepType())) latent = true;
                if ("CARRY".equals(step.getStepType())) carry = true;
                // 从步骤配置的 fromZone/toZone 中推断是否需要接驳位
                if ("DOCK".equalsIgnoreCase(step.getFromZone()) || "DOCK".equalsIgnoreCase(step.getToZone())) {
                    needsDock = true;
                }
            }
        }
        String taskType = dcs.getTaskType();
        return new StrategyCapability(name, latent, carry, needsDock, dcs.getStepCount(),
                taskType != null ? taskType : "UNIVERSAL");
    }

    /**
     * 校验策略链与场景 AGV 能力的兼容性。
     *
     * @param strategyNames 策略链名称列表
     * @param latentEnabled 场景是否启用潜伏AGV
     * @param carryEnabled  场景是否启用搬运AGV
     * @return 不兼容的策略名和原因列表，空列表表示全部兼容
     */
    public List<Map<String, String>> validateChainCompatibility(
            List<String> strategyNames, boolean latentEnabled, boolean carryEnabled) {
        List<Map<String, String>> issues = new ArrayList<>();
        if (strategyNames == null || strategyNames.isEmpty()) return issues;

        for (String name : strategyNames) {
            StrategyCapability cap = getStrategyCapability(name);
            if (cap == null) {
                Map<String, String> issue = new LinkedHashMap<>();
                issue.put("strategy", name);
                issue.put("reason", "策略未注册或已删除");
                issue.put("severity", "error");
                issues.add(issue);
                continue;
            }
            if (!cap.isCompatible(latentEnabled, carryEnabled)) {
                Map<String, String> issue = new LinkedHashMap<>();
                issue.put("strategy", name);
                issue.put("reason", cap.getIncompatibilityReason(latentEnabled, carryEnabled));
                issue.put("severity", "warning");
                issues.add(issue);
            }
        }
        return issues;
    }
}
