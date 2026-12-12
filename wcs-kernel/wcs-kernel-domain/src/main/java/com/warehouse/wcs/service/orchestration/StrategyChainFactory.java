package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.service.orchestration.StepBuilder;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.kernel.model.OrchestrationGraphView;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.orchestration.graph.GraphBasedStrategy;
import com.warehouse.wcs.kernel.port.OrchestrationGraphProvider;
import com.warehouse.wcs.service.orchestration.graph.SubChainResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 策略链工厂
 *
 * 根据场景配置中的策略名称，动态组装策略执行链。
 * 支持：
 *   - 按场景编码查找策略列表
 *   - 策略不存在时的安全降级
 *   - 策略注册与扩展
 *
 * <p>策略来源分两级：<b>策略图优先</b>（可视化设计器保存到 t_orchestration_graph 的 JSON，
 * 命中启用中的图即用 {@link GraphBasedStrategy} 执行），未命中再回落项目中开发的
 * Java 策略（实现 {@link OrchestrationStrategy} 并添加 {@link StrategyMetadata} 注解，
 * 作为 Spring Bean 自动注册）。因此「画图即策略」，无需为每个策略编写 Java 类。</p>
 */
@Component
public class StrategyChainFactory {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(StrategyChainFactory.class);

    /** 策略注册表：策略名 → 策略实例 */
    private final Map<String, OrchestrationStrategy> strategyRegistry = new LinkedHashMap<>();

    /** 已注册策略的能力清单（从策略实例自声明动态构建，不再硬编码） */
    private final Map<String, StrategyCapability> builtinCapabilities;

    /** 策略图仓储（可选，无数据库宿主时降级为仅 Java 策略） */
    private final ObjectProvider<OrchestrationGraphProvider> graphServiceProvider;

    /** 接驳位配置提供者（可选，供图策略的「接驳位配置」搜索规则使用） */
    private final ObjectProvider<AisleDockProvider> aisleDockProvider;

    /**
     * Spring 自动注入所有 OrchestrationStrategy 实现类。
     *
     * 策略名优先取 {@code @StrategyMetadata.name()}，
     * 未标注时回退到类的 simpleName。
     */
    public StrategyChainFactory(List<OrchestrationStrategy> strategies,
                                ObjectProvider<OrchestrationGraphProvider> graphServiceProvider,
                                ObjectProvider<AisleDockProvider> aisleDockProvider) {
        Map<String, StrategyCapability> caps = new LinkedHashMap<>();
        for (OrchestrationStrategy strategy : strategies) {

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
        this.graphServiceProvider = graphServiceProvider;
        this.aisleDockProvider = aisleDockProvider;
        log.info("策略链工厂初始化完成，共注册 {} 个策略，{} 个有自声明能力", strategyRegistry.size(), caps.size());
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
     * 根据策略名称列表构建策略链
     *
     * @param strategyNames 策略名列表（来自场景配置的策略链，策略在项目中直接开发注册）
     * @return 可执行的策略链（按优先级从高到低排列）
     */
    public List<OrchestrationStrategy> buildChain(List<String> strategyNames) {
        if (strategyNames == null || strategyNames.isEmpty()) {
            return Collections.emptyList();
        }

        List<OrchestrationStrategy> chain = new ArrayList<>();
        for (String name : strategyNames) {
            OrchestrationStrategy strategy = resolveStrategy(name);
            if (strategy != null) {
                chain.add(strategy);
            } else {
                log.warn("策略 '{}' 未注册（既无启用中的策略图，也无 Java 实现），跳过", name);
            }
        }
        return chain;
    }

    // ==================== 策略解析（图优先，Java 回落） ====================

    private OrchestrationGraphProvider graphService() {
        return graphServiceProvider == null ? null : graphServiceProvider.getIfAvailable();
    }

    /**
     * 按名解析策略：启用中的策略图优先，未命中回落 Java 注册表。
     *
     * <p>因此同名策略图可覆盖内置 Java 策略（画图即生效），覆盖时会打印告警便于排查。</p>
     */
    private OrchestrationStrategy resolveStrategy(String name) {
        OrchestrationGraphProvider graphService = graphService();
        OrchestrationGraphView graph = graphService == null ? null
                : graphService.findEnabledByStrategyName(name);
        if (graph != null) {
            if (strategyRegistry.containsKey(name)) {
                log.warn("策略 '{}' 同时存在 Java 实现与启用中的策略图，按图优先执行（graphCode={}）",
                        name, graph.getGraphCode());
            }
            return new GraphBasedStrategy(graph, aisleDockProvider(), subChainResolver(), stepBuilder);
        }
        return strategyRegistry.get(name);
    }

    /** 接驳位配置提供者（无宿主实现时为 null，图策略的接驳位配置搜索会自然搜不到） */
    private AisleDockProvider aisleDockProvider() {
        return aisleDockProvider == null ? null : aisleDockProvider.getIfAvailable();
    }

    /**
     * 子流程解析器：按策略名优先、图编码兜底解析<b>启用中</b>的策略图定义，
     * 供图策略编译期把 {@code SUB_CHAIN} 节点内联展开。
     *
     * <p>无数据库宿主（graphService 不可用）时返回 null，此时含子流程节点的图会编译失败，
     * 由调用方让位给策略链中的下一条策略。</p>
     */
    private SubChainResolver subChainResolver() {
        OrchestrationGraphProvider graphService = graphService();
        return graphService == null ? null : graphService::resolveEnabledDefinition;
    }

    /**
     * 按方向编码构建策略链（唯一映射点）。
     *
     * <p>方向编码 → SceneConfig 策略链存储字段的映射集中在此处；自定义方向
     * （注册表已注册但 SceneConfig 暂无对应存储列）返回空链。新增方向的
     * 策略链存储扩展时只改本方法。</p>
     */
    public List<OrchestrationStrategy> buildChain(SceneConfig scene, String directionCode) {
        if (scene == null) {
            return Collections.emptyList();
        }
        // SceneConfig 内部已完成新 Map → 旧四列的兼容回退，任意方向统一按编码读取。
        return buildChain(scene.getStrategyChainFor(directionCode));
    }

    /**
     * 根据场景配置构建入库策略链
     */
    public List<OrchestrationStrategy> buildInboundChain(SceneConfig scene) {
        return buildChain(scene, DirectionRegistry.INBOUND);
    }

    /**
     * 根据场景配置构建出库策略链
     */
    public List<OrchestrationStrategy> buildOutboundChain(SceneConfig scene) {
        return buildChain(scene, DirectionRegistry.OUTBOUND);
    }

    /**
     * 根据场景配置构建补空架策略链
     */
    public List<OrchestrationStrategy> buildReplenishChain(SceneConfig scene) {
        return buildChain(scene, DirectionRegistry.REPLENISH);
    }

    /**
     * 根据场景配置构建移库策略链
     */
    public List<OrchestrationStrategy> buildMoveChain(SceneConfig scene) {
        return buildChain(scene, DirectionRegistry.MOVE);
    }

    /**
     * 获取所有可用策略名称（Java 注册表 ∪ 启用中的策略图）
     */
    public Set<String> getRegisteredStrategyNames() {
        Set<String> names = new LinkedHashSet<>(strategyRegistry.keySet());
        OrchestrationGraphProvider graphService = graphService();
        if (graphService != null) {
            names.addAll(graphService.listEnabledStrategyNames());
        }
        log.debug("当前可用策略: {}", names);
        return Collections.unmodifiableSet(names);
    }

    /**
     * 按名称获取策略实例（图优先，Java 回落）
     */
    public OrchestrationStrategy getStrategy(String name) {
        return resolveStrategy(name);
    }

    /**
     * 获取策略的 @StrategyMetadata 元信息（名称、描述、分组等）。
     *
     * <p>策略图无 Java 注解，返回 null，调用方应通过 {@link #getStrategyGraph(String)}
     * 取策略图定义的显示名/描述兜底，再回落策略标识。</p>
     */
    public StrategyMetadata getStrategyMetadata(String name) {
        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) return s.getClass().getAnnotation(StrategyMetadata.class);
        return null;
    }

    /**
     * 按名称获取启用中的策略图定义（无该策略图或未启用时返回 null）。
     *
     * <p>策略图策略没有 Java 类，展示层用它补齐显示名与描述。</p>
     */
    public OrchestrationGraphView getStrategyGraph(String name) {
        OrchestrationGraphProvider graphService = graphService();
        return graphService == null ? null : graphService.findEnabledByStrategyName(name);
    }

    /**
     * 获取策略能力信息（策略图优先，其次 Java 策略自声明能力）。
     */
    public StrategyCapability getStrategyCapability(String name) {
        OrchestrationGraphProvider graphService = graphService();
        OrchestrationGraphView graph = graphService == null ? null
                : graphService.findEnabledByStrategyName(name);
        if (graph != null) {
            return graphCapability(graph);
        }

        StrategyCapability cap = builtinCapabilities.get(name);
        if (cap != null) return cap;

        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) {
            cap = s.getCapability();
            if (cap != null) return cap;
        }

        return null;
    }

    /** 从策略图推断能力：所需品类取自 VEHICLE_MOVE 节点的车辆类型，步数取自可产出步骤的节点数（均子流程感知） */
    private StrategyCapability graphCapability(OrchestrationGraphView graph) {
        OrchestrationGraphProvider graphService = graphService();
        SubChainResolver resolver = subChainResolver();
        Set<String> classes = graphService == null ? Collections.emptySet()
                : graphService.requiredVehicleClasses(graph.getPayload(), resolver);
        int stepCount = graphService == null ? 0 : graphService.stepCount(graph.getPayload(), resolver);
        String taskType = graph.getDirectionCode() != null ? graph.getDirectionCode() : "UNIVERSAL";
        return new StrategyCapability(graph.getStrategyName(), classes, false, stepCount, taskType);
    }

    // ==================== 策略兼容性校验 ====================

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
