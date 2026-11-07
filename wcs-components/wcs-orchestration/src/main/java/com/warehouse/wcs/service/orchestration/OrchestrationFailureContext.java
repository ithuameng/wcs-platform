package com.warehouse.wcs.service.orchestration;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 编排失败原因共享上下文（Spring 单例）。
 *
 * <p>各编排协作组件（策略链编排 {@link StrategyChainPlanner}、指定车直连编排
 * {@link DirectTaskPlanner}、出库目标位分配 {@link OutboundTargetAllocator}）
 * 统一把最近一次失败原因写入本组件，供 {@link TaskOrchestrator} 门面对外查询
 * （WMS 接口展示 / VACATE 腾位兜底判断），语义与拆分前一致。</p>
 */
@Component
public class OrchestrationFailureContext {

    /** 最近一次编排的失败原因（供外部查询） */
    private volatile List<String> lastFailureReasons = Collections.emptyList();

    /**
     * 最近一次出库编排是否因"自动分配出库缓存区/目标缓存区无位置可用"而失败。
     * <p>供 {@code TaskCommandService} 判断是否需要触发腾位（VACATE）兜底，
     * 避免依赖失败文案字符串匹配。</p>
     */
    private volatile boolean lastOutboundTargetNoFree = false;

    /** 写入失败原因列表（多策略失败时为多条） */
    public void setFailureReasons(List<String> reasons) {
        this.lastFailureReasons = reasons != null ? reasons : Collections.emptyList();
    }

    /** 写入单条失败原因（最常见场景） */
    public void setSingleFailureReason(String reason) {
        this.lastFailureReasons = Collections.singletonList(reason);
    }

    public List<String> getLastFailureReasons() {
        return lastFailureReasons;
    }

    /** 获取最近一次编排的失败原因摘要文本（适合直接展示） */
    public String getLastFailureSummary() {
        if (lastFailureReasons.isEmpty()) return "未知原因";
        if (lastFailureReasons.size() == 1) return lastFailureReasons.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lastFailureReasons.size(); i++) {
            if (i > 0) sb.append("\n");
            sb.append(i + 1).append(". ").append(lastFailureReasons.get(i));
        }
        return sb.toString();
    }

    public void setLastOutboundTargetNoFree(boolean noFree) {
        this.lastOutboundTargetNoFree = noFree;
    }

    public boolean isLastOutboundTargetNoFree() {
        return lastOutboundTargetNoFree;
    }
}
