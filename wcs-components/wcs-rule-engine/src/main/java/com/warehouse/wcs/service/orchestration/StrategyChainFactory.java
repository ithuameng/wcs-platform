package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.model.SceneConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * <p>策略直接在项目中开发：实现 {@link OrchestrationStrategy} 并添加
 * {@link StrategyMetadata} 注解，作为 Spring Bean 自动注册。
 */
@Component
public class StrategyChainFactory {

    private static final Logger log = LoggerFactory.getLogger(StrategyChainFactory.class);

    /** 策略注册表：策略名 → 策略实例 */
    private final Map<String, OrchestrationStrategy> strategyRegistry = new LinkedHashMap<>();

    /** 已注册策略的能力清单（从策略实例自声明动态构建，不再硬编码） */
    private final Map<String, StrategyCapability> builtinCapabilities;

    /**
     * Spring 自动注入所有 OrchestrationStrategy 实现类。
     *
     * 策略名优先取 {@code @StrategyMetadata.name()}，
     * 未标注时回退到类的 simpleName。
     */
    public StrategyChainFactory(List<OrchestrationStrategy> strategies) {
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
            OrchestrationStrategy strategy = strategyRegistry.get(name);
            if (strategy != null) {
                chain.add(strategy);
            } else {
                log.warn("策略 '{}' 未注册，跳过", name);
            }
        }
        return chain;
    }

    /**
     * 按方向编码构建策略链（唯一映射点）。
     *
     * <p>方向编码 → SceneConfig 策略链存储字段的映射集中在此处；自定义方向
     * （注册表已注册但 SceneConfig 暂无对应存储列）返回空链。新增方向的
     * 策略链存储扩展时只改本方法。</p>
     */
    public List<OrchestrationStrategy> buildChain(SceneConfig scene, String directionCode) {
        String code = directionCode == null ? "" : directionCode.trim().toUpperCase(Locale.ROOT);
        List<String> names;
        switch (code) {
            case DirectionRegistry.INBOUND:  names = scene.getInboundStrategyChain(); break;
            case DirectionRegistry.OUTBOUND: names = scene.getOutboundStrategyChain(); break;
            case DirectionRegistry.REPLENISH: names = scene.getReplenishStrategyChain(); break;
            case DirectionRegistry.MOVE:     names = scene.getMoveStrategyChain(); break;
            default:
                log.warn("方向 {} 未定义策略链存储字段，返回空链", directionCode);
                names = Collections.emptyList();
        }
        return buildChain(names);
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
     * 获取所有已注册的策略名称
     */
    public Set<String> getRegisteredStrategyNames() {
        log.debug("当前可用策略: {}", strategyRegistry.keySet());
        return Collections.unmodifiableSet(new LinkedHashSet<>(strategyRegistry.keySet()));
    }

    /**
     * 按名称获取策略实例
     */
    public OrchestrationStrategy getStrategy(String name) {
        return strategyRegistry.get(name);
    }

    /**
     * 获取策略的 @StrategyMetadata 元信息（名称、描述、分组等）
     */
    public StrategyMetadata getStrategyMetadata(String name) {
        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) return s.getClass().getAnnotation(StrategyMetadata.class);
        return null;
    }

    /**
     * 获取策略能力信息（从策略自声明或 getCapability() 获取）
     */
    public StrategyCapability getStrategyCapability(String name) {
        StrategyCapability cap = builtinCapabilities.get(name);
        if (cap != null) return cap;

        OrchestrationStrategy s = strategyRegistry.get(name);
        if (s != null) {
            cap = s.getCapability();
            if (cap != null) return cap;
        }

        return null;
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
