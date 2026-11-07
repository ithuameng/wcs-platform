package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 方向编排构建器注册表 — 按 {@link DirectionRegistry} 方向编码分发到
 * 对应的 {@link DirectionPlanBuilder}（Spring 自动收集全部实现 Bean）。
 *
 * <p>供 {@link TaskOrchestrator#buildPlan} 与蓄单池编排等"只知道方向编码"
 * 的调用方使用；未注册构建器的方向抛 {@link IllegalArgumentException}。</p>
 */
@Component
public class DirectionPlanBuilderRegistry {

    private static final Logger log = LoggerFactory.getLogger(DirectionPlanBuilderRegistry.class);

    private final Map<String, DirectionPlanBuilder> builders = new LinkedHashMap<>();

    public DirectionPlanBuilderRegistry(List<DirectionPlanBuilder> builderBeans) {
        for (DirectionPlanBuilder builder : builderBeans) {
            DirectionPlanBuilder old = builders.put(builder.direction(), builder);
            if (old != null) {
                log.warn("方向 {} 的编排构建器被覆盖: {} → {}",
                        builder.direction(), old.getClass().getSimpleName(), builder.getClass().getSimpleName());
            } else {
                log.info("注册方向编排构建器: {} → {}",
                        builder.direction(), builder.getClass().getSimpleName());
            }
        }
        log.info("方向编排构建器注册完成，共 {} 个方向: {}", builders.size(), builders.keySet());
    }

    /** 已注册构建器的方向编码快照 */
    public Map<String, DirectionPlanBuilder> getBuilders() {
        return Collections.unmodifiableMap(builders);
    }

    /**
     * 按方向编码分发编排。
     *
     * @throws IllegalArgumentException 方向未注册编排构建器
     */
    public TaskPlan build(String directionCode, DirectionPlanRequest request) {
        DirectionPlanBuilder builder = directionCode == null ? null : builders.get(
                directionCode.trim().toUpperCase(java.util.Locale.ROOT));
        if (builder == null) {
            throw new IllegalArgumentException("任务方向 " + directionCode
                    + " 未注册编排构建器（已注册: " + builders.keySet() + "）");
        }
        return builder.build(request);
    }
}
