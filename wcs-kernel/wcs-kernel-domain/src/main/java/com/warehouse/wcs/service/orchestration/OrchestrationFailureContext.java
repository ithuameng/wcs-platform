package com.warehouse.wcs.service.orchestration;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 编排失败原因共享上下文（Spring 单例）。
 *
 * <p>各编排协作组件（策略链编排 {@link StrategyChainPlanner}、指定车直连编排
 * {@link DirectTaskPlanner}、出库目标位分配）
 * 统一把最近一次失败原因写入本组件，供 {@link TaskOrchestrator} 门面对外查询
 * （WMS 接口展示 / VACATE 腾位兜底判断），语义与拆分前一致。</p>
 */
@Component
public class OrchestrationFailureContext {

    /**
     * 结构化失败码：资源被其他在途任务锁定（源位/目标位/入库来源位 LOCKED）。
     * <p>供上层（WMS 调用方）按码判定"暂时不可用、可稍后重试"，而非当成永久性失败。
     * 该值需与 WES 侧常量保持一致。</p>
     */
    public static final int CODE_RESOURCE_LOCKED = 40901;

    /**
     * 结构化失败码：目标库区/栈暂无可用空位（目标栈无空位、目标位非空闲、接驳位或回迁位不足）。
     * <p>与 40901 同属"暂时不可用"：等目标库区释放（出库腾位、前序任务完成）后重试即可成功，
     * 上层（WMS 调用方）应据此自动排队重试而非判为永久失败。该值需与 WES 侧常量保持一致。</p>
     */
    public static final int CODE_TARGET_FULL = 40903;

    /** 最近一次编排的失败原因（供外部查询） */
    private volatile List<String> lastFailureReasons = Collections.emptyList();

    /** 最近一次编排失败的结构化码（无码为 null；非锁定类失败通常为 null） */
    private volatile Integer lastFailureCode;

    /**
     * 最近一次出库编排是否因"自动分配出库缓存区/目标缓存区无位置可用"而失败。
     * <p>供 {@code TaskCommandService} 判断是否需要触发腾位（VACATE）兜底，
     * 避免依赖失败文案字符串匹配。</p>
     */
    private volatile boolean lastOutboundTargetNoFree = false;

    /** 写入失败原因列表（多策略失败时为多条），同时清空结构化码 */
    public void setFailureReasons(List<String> reasons) {
        this.lastFailureReasons = reasons != null ? reasons : Collections.emptyList();
        this.lastFailureCode = null;
    }

    /** 写入单条失败原因（最常见场景），同时清空结构化码 */
    public void setSingleFailureReason(String reason) {
        this.lastFailureReasons = Collections.singletonList(reason);
        this.lastFailureCode = null;
    }

    /** 写入单条失败原因 + 结构化失败码（可据码自动重试的场景） */
    public void setSingleFailure(String reason, Integer failureCode) {
        this.lastFailureReasons = Collections.singletonList(reason);
        this.lastFailureCode = failureCode;
    }

    public List<String> getLastFailureReasons() {
        return lastFailureReasons;
    }

    /** 最近一次编排失败的结构化码；无码返回 null */
    public Integer getLastFailureCode() {
        return lastFailureCode;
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
