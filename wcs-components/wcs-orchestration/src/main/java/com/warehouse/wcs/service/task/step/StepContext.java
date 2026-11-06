package com.warehouse.wcs.service.task.step;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.TaskStep;

/**
 * 步骤执行上下文——StepRuntime 与执行器外壳之间的交互面。
 *
 * <p>一次 start/rehydrate 调用对应一个实例：runtime 通过 {@link #gateway()} 的出口
 * 声明注册/失败/完成意图，通过 {@link #parseConfig(Class)} 解析 stepConfig
 * （kind 专属参数 JSON，S0 起随步骤持久化）。</p>
 */
public final class StepContext {

    private final TaskStep step;
    private final StepCompletionGateway gateway;

    public StepContext(TaskStep step, StepCompletionGateway gateway) {
        this.step = step;
        this.gateway = gateway;
    }

    public TaskStep step() {
        return step;
    }

    /** 步骤专属参数原文（JSON，可为 null——缺省语义由 runtime 决定） */
    public String configJson() {
        return step.getStepConfig();
    }

    /**
     * 解析 stepConfig 为指定类型；为空时返回 null。
     *
     * @throws IllegalArgumentException JSON 不合法或字段不匹配（失败策略由 runtime 决定，
     *         通常应转 gateway.failStep 而非让异常逃逸）
     */
    public <T> T parseConfig(Class<T> type) {
        String json = configJson();
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return JSONUtil.toBean(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("stepConfig 解析失败: " + e.getMessage(), e);
        }
    }

    public StepCompletionGateway gateway() {
        return gateway;
    }
}
