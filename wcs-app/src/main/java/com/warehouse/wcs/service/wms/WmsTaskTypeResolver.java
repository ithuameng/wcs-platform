package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.TaskType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.TaskFlowRules;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.position.PositionService;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * WMS 任务类型判定器 — 根据 fromCode/toCode 所属区域自动判定任务类型。
 *
 * <p>判定基准是场景配置中的任务流向规则（{@link SceneConfig#getTaskFlowRules()}），
 * 不做任何硬编码区域判断，兼容自定义库区（区域编码 = Position.zoneCode）。</p>
 *
 * <p>允许的组合（由 INBOUND / OUTBOUND / MOVE 三类规则配置驱动）：</p>
 * <ul>
 *   <li>出库：from ∈ OUTBOUND.sourceZones 且 (toCode 为空 或 to ∈ OUTBOUND.targetZones)</li>
 *   <li>入库：from ∈ INBOUND.sourceZones 且 to ∈ INBOUND.targetZones</li>
 *   <li>移库：from ∈ MOVE.sourceZones 且 to ∈ MOVE.targetZones（且 from ≠ to）</li>
 * </ul>
 *
 * <p>其余组合一律拒绝。REPLENISH（补空架）为 WCS 内部任务，不在本判定范围内。</p>
 */
@Component
public class WmsTaskTypeResolver {

    private static final Logger log = LoggerFactory.getLogger(WmsTaskTypeResolver.class);

    private final PositionService positionService;
    private final SceneConfigProvider sceneConfigProvider;

    public WmsTaskTypeResolver(PositionService positionService,
                               SceneConfigProvider sceneConfigProvider) {
        this.positionService = positionService;
        this.sceneConfigProvider = sceneConfigProvider;
    }

    /**
     * 判定任务类型。
     *
     * @param fromCode 源位置编码（必填）
     * @param toCode   目标位置编码（可选；出库不传则系统自动分配目标）
     * @return 判定结果，{@link Resolution#isAllowed()} 为 false 时 reason 为拒绝原因
     */
    public Resolution resolve(String fromCode, String toCode) {
        TaskFlowRules rules = loadRules();

        // 1. 源位置必须存在
        Position fromPos = positionService.getPosition(fromCode);
        if (fromPos == null) {
            return Resolution.rejected("源位置不存在: " + fromCode);
        }
        String fromZone = fromPos.getZoneCode();

        // 2. toCode 为空 → 出库（目标自动分配）
        if (StringUtils.isBlank(toCode)) {
            TaskFlowRules.FlowRule outbound = rules.getRule(TaskType.OUTBOUND.name());
            if (sourceContains(outbound, fromZone)) {
                return Resolution.allowed(TaskType.OUTBOUND, fromZone, null);
            }
            return Resolution.rejected(String.format(
                    "流向不允许: %s → (系统自动分配目标)，出库仅支持源区域 %s",
                    fromZone, formatZones(outbound != null ? outbound.getSourceZones() : null)));
        }

        // 3. 源 == 目标 → 拒绝（防呆，防止移库等空转任务）
        if (fromCode.equals(toCode)) {
            return Resolution.rejected("源位置与目标位置相同，任务无意义: " + fromCode);
        }

        // 4. 目标位置必须存在
        Position toPos = positionService.getPosition(toCode);
        if (toPos == null) {
            return Resolution.rejected("目标位置不存在: " + toCode);
        }
        String toZone = toPos.getZoneCode();

        // 5. 依次匹配入库/出库/移库规则（REPLENISH 为 WCS 内部任务，不参与判定）
        if (matches(rules.getRule(TaskType.INBOUND.name()), fromZone, toZone)) {
            return Resolution.allowed(TaskType.INBOUND, fromZone, toZone);
        }
        if (matches(rules.getRule(TaskType.OUTBOUND.name()), fromZone, toZone)) {
            return Resolution.allowed(TaskType.OUTBOUND, fromZone, toZone);
        }
        if (matches(rules.getRule(TaskType.MOVE.name()), fromZone, toZone)) {
            return Resolution.allowed(TaskType.MOVE, fromZone, toZone);
        }

        // 6. 其余一律拒绝
        String message = String.format("流向不允许: %s → %s。允许的组合: %s",
                fromZone, toZone, allowedSummary(rules));
        log.warn("[WmsTaskTypeResolver] {}", message);
        return Resolution.rejected(message);
    }

    // ================= 规则匹配 =================

    private boolean sourceContains(TaskFlowRules.FlowRule rule, String zone) {
        return rule != null && contains(rule.getSourceZones(), zone);
    }

    private boolean targetContains(TaskFlowRules.FlowRule rule, String zone) {
        return rule != null && contains(rule.getTargetZones(), zone);
    }

    private boolean matches(TaskFlowRules.FlowRule rule, String fromZone, String toZone) {
        return sourceContains(rule, fromZone) && targetContains(rule, toZone);
    }

    private boolean contains(List<String> zones, String zone) {
        return zones != null && zone != null && zones.contains(zone);
    }

    // ================= 提示信息 =================

    private String allowedSummary(TaskFlowRules rules) {
        return String.format("入库[%s→%s] 出库[%s→%s] 移库[%s→%s]",
                formatZones(rules.getRule(TaskType.INBOUND.name()) != null
                        ? rules.getRule(TaskType.INBOUND.name()).getSourceZones() : null),
                formatZones(rules.getRule(TaskType.INBOUND.name()) != null
                        ? rules.getRule(TaskType.INBOUND.name()).getTargetZones() : null),
                formatZones(rules.getRule(TaskType.OUTBOUND.name()) != null
                        ? rules.getRule(TaskType.OUTBOUND.name()).getSourceZones() : null),
                formatZones(rules.getRule(TaskType.OUTBOUND.name()) != null
                        ? rules.getRule(TaskType.OUTBOUND.name()).getTargetZones() : null),
                formatZones(rules.getRule(TaskType.MOVE.name()) != null
                        ? rules.getRule(TaskType.MOVE.name()).getSourceZones() : null),
                formatZones(rules.getRule(TaskType.MOVE.name()) != null
                        ? rules.getRule(TaskType.MOVE.name()).getTargetZones() : null));
    }

    private String formatZones(List<String> zones) {
        return zones == null || zones.isEmpty() ? "-" : String.join("/", zones);
    }

    // ================= 场景配置 =================

    private TaskFlowRules loadRules() {
        SceneConfig scene = sceneConfigProvider != null ? sceneConfigProvider.getActiveScene() : null;
        return TaskFlowRules.parse(scene != null ? scene.getTaskFlowRules() : null);
    }

    /**
     * 判定结果 — 允许（携带任务类型）或拒绝（携带原因）。
     */
    @Getter
    public static class Resolution {
        /** 判定出的任务类型；null 表示拒绝 */
        private final TaskType taskType;
        /** 源区域编码（判定成功时有值） */
        private final String fromZone;
        /** 目标区域编码（判定成功且有 toCode 时有值，自动分配时为空） */
        private final String toZone;
        /** 拒绝原因（拒绝时有值） */
        private final String reason;

        private Resolution(TaskType taskType, String fromZone, String toZone, String reason) {
            this.taskType = taskType;
            this.fromZone = fromZone;
            this.toZone = toZone;
            this.reason = reason;
        }

        static Resolution allowed(TaskType taskType, String fromZone, String toZone) {
            return new Resolution(taskType, fromZone, toZone, null);
        }

        static Resolution rejected(String reason) {
            return new Resolution(null, null, null, reason);
        }

        /** @return 是否允许该流向 */
        public boolean isAllowed() {
            return taskType != null;
        }
    }
}
