package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.StepKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 步骤种类注册表——启动时自动收集所有 {@link StepRuntime} / {@link StepKindDescriptor} Bean，
 * 建立 kind → 实现 映射；重复注册直接抛异常拒绝启动（fail-fast）。
 *
 * <p>执行器外壳按 {@code step.getKind()} 从此处分发；新增步骤种类只需新增插件实现类，
 * 本类与外壳零改动。</p>
 */
@Component
public class StepKindRegistry {

    private static final Logger log = LoggerFactory.getLogger(StepKindRegistry.class);

    private final Map<String, StepRuntime> runtimeMap = new ConcurrentHashMap<>();
    private final Map<String, StepKindDescriptor> descriptorMap = new ConcurrentHashMap<>();

    public StepKindRegistry(List<StepRuntime> runtimes, List<StepKindDescriptor> descriptors) {
        for (StepRuntime rt : runtimes) {
            for (String kind : rt.supportedKinds()) {
                StepRuntime prev = runtimeMap.putIfAbsent(kind, rt);
                if (prev != null) {
                    throw new IllegalStateException("StepKind 重复注册: " + kind
                            + " → " + prev.getClass().getName() + " / " + rt.getClass().getName());
                }
            }
        }
        for (StepKindDescriptor d : descriptors) {
            StepKindDescriptor prev = descriptorMap.putIfAbsent(d.kind(), d);
            if (prev != null) {
                throw new IllegalStateException("StepKindDescriptor 重复注册: " + d.kind()
                        + " → " + prev.getClass().getName() + " / " + d.getClass().getName());
            }
        }
        log.info("StepKindRegistry 初始化: runtimes={}, descriptors={}",
                runtimeMap.keySet(), descriptorMap.keySet());
    }

    /** kind 对应的执行插件；未注册返回 null（外壳须给出明确失败，不得静默吞掉） */
    public StepRuntime resolveRuntime(StepKind kind) {
        return kind == null ? null : runtimeMap.get(kind.name());
    }

    /** kind 对应的元信息；未注册返回 null */
    public StepKindDescriptor descriptor(StepKind kind) {
        return kind == null ? null : descriptorMap.get(kind.name());
    }

    public boolean hasRuntime(StepKind kind) {
        return resolveRuntime(kind) != null;
    }
}
