package com.warehouse.wcs.annotation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.ImportSelector;
import org.springframework.core.annotation.AnnotationAttributes;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.util.ClassUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link EnableWcs} 的自动配置导入选择器。
 * <p>根据 {@link EnableWcs} 各开关属性，动态导入对应子框架的自动配置类：
 * <ul>
 *   <li>采用 <b>String 类名 + classpath 探测</b>的方式导入，宿主未引入某子框架依赖时自动跳过（不抛 NoClassDefFoundError）；</li>
 *   <li>与 AutoConfiguration.imports 自动加载叠加时，Spring 对同一配置类只实例化一次，自动去重。</li>
 * </ul>
 *
 * @author WCS Platform
 */
public class WcsImportSelector implements ImportSelector {

    private static final Logger log = LoggerFactory.getLogger(WcsImportSelector.class);

    /** 各子框架自动配置类全限定名（wcs-orchestration / wcs-robot-task-queue 未注册 spring.factories，由本选择器负责激活） */
    private static final String ORCHESTRATION = "com.warehouse.wcs.service.orchestration.OrchestrationAutoConfiguration";
    private static final String ROBOT_TASK_QUEUE = "com.warehouse.wcs.queue.RobotTaskQueueAutoConfiguration";
    private static final String RESOURCE_LOCK = "com.warehouse.wcs.service.position.ResourceLockAutoConfiguration";
    private static final String RULE_ENGINE = "com.warehouse.wcs.service.orchestration.RuleEngineAutoConfiguration";
    private static final String ACCUMULATION_POOL = "com.warehouse.wcs.service.pool.AccumulationPoolAutoConfiguration";
    private static final String RELIABLE_CALLBACK = "com.warehouse.wcs.callback.ReliableCallbackAutoConfiguration";
    private static final String PLC = "com.warehouse.wcs.plc.PlcAutoConfiguration";

    @Override
    public String[] selectImports(AnnotationMetadata importingClassMetadata) {
        AnnotationAttributes attributes = AnnotationAttributes.fromMap(
                importingClassMetadata.getAnnotationAttributes(EnableWcs.class.getName()));
        if (attributes == null) {
            // 防御：注解属性读取失败时按全开处理
            log.warn("[WCS] 读取 @EnableWcs 属性失败，按全部启用处理。");
            return allImports();
        }

        List<String> imports = new ArrayList<>();
        addIfEnabled(imports, attributes, "orchestration", ORCHESTRATION);
        addIfEnabled(imports, attributes, "robotTaskQueue", ROBOT_TASK_QUEUE);
        addIfEnabled(imports, attributes, "resourceLock", RESOURCE_LOCK);
        addIfEnabled(imports, attributes, "ruleEngine", RULE_ENGINE);
        addIfEnabled(imports, attributes, "accumulationPool", ACCUMULATION_POOL);
        addIfEnabled(imports, attributes, "reliableCallback", RELIABLE_CALLBACK);
        addIfEnabled(imports, attributes, "plc", PLC);
        return imports.toArray(new String[0]);
    }

    /** 属性开启且类在 classpath 时才导入 */
    private void addIfEnabled(List<String> imports, AnnotationAttributes attributes, String property, String className) {
        if (!attributes.getBoolean(property)) {
            log.info("[WCS] @EnableWcs.{} 已关闭，跳过导入 {}。", property, className);
            return;
        }
        if (ClassUtils.isPresent(className, getClass().getClassLoader())) {
            imports.add(className);
        } else {
            log.info("[WCS] 宿主未引入 {} 依赖，跳过导入。", className);
        }
    }

    private String[] allImports() {
        List<String> imports = new ArrayList<>();
        addIfPresent(imports, ORCHESTRATION);
        addIfPresent(imports, ROBOT_TASK_QUEUE);
        addIfPresent(imports, RESOURCE_LOCK);
        addIfPresent(imports, RULE_ENGINE);
        addIfPresent(imports, ACCUMULATION_POOL);
        addIfPresent(imports, RELIABLE_CALLBACK);
        addIfPresent(imports, PLC);
        return imports.toArray(new String[0]);
    }

    private void addIfPresent(List<String> imports, String className) {
        if (ClassUtils.isPresent(className, getClass().getClassLoader())) {
            imports.add(className);
        }
    }
}
