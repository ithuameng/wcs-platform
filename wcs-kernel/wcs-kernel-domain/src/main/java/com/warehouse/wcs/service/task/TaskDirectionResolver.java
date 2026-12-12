package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.TaskFlowRules;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.spi.PositionPort;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 任务方向判定器 — 根据 fromCode/toCode 所属区域自动判定任务方向。
 *
 * <p>判定基准是场景配置中的任务流向规则（{@link SceneConfig#getTaskFlowRules()}），
 * 不做任何硬编码区域判断，兼容自定义库区（区域编码 = Position.zoneCode）。</p>
 *
 * <p>判定顺序由 {@link DirectionRegistry#wmsResolvable()}（按 resolveOrder 升序）驱动，
 * 不再硬编码 INBOUND → OUTBOUND → MOVE：注册新方向并置 {@code wmsResolvable=true}
 * + 配置流向规则后自动参与判定。REPLENISH（补空架）为 WCS 内部任务，不参与判定。</p>
 *
 * <p>特殊语义保留：toCode 为空时仅匹配支持自动分配目标位的方向（内置为出库，
 * 由 {@code supportsAutoTarget} 声明）。</p>
 */
@Component
public class TaskDirectionResolver {

    private static final Logger log = LoggerFactory.getLogger(TaskDirectionResolver.class);

    private final PositionPort positionPort;
    private final ObjectProvider<SceneConfigProvider> sceneConfigProvider;
    private final DirectionRegistry directionRegistry;

    public TaskDirectionResolver(PositionPort positionPort,
                                 ObjectProvider<SceneConfigProvider> sceneConfigProvider,
                                 DirectionRegistry directionRegistry) {
        this.positionPort = positionPort;
        this.sceneConfigProvider = sceneConfigProvider;
        this.directionRegistry = directionRegistry;
    }

    /**
     * 判定任务方向。
     *
     * @param fromCode 源位置编码（必填）
     * @param toCode   目标位置编码（可选；支持自动分配目标的方向不传则系统自动分配）
     * @return 判定结果，{@link Resolution#isAllowed()} 为 false 时 reason 为拒绝原因
     */
    public Resolution resolve(String fromCode, String toCode) {
        TaskFlowRules rules = loadRules();

        // 1. 源位置必须存在
        Position fromPos = positionPort.getPosition(fromCode);
        if (fromPos == null) {
            return Resolution.rejected("源位置不存在: " + fromCode);
        }
        String fromZone = fromPos.getZoneCode();

        // 2. toCode 为空 → 仅匹配支持自动分配目标位的方向；需遍历全部方向，
        //    否则新增方向排在内置方向之后时会被前一个方向的不匹配提前拒绝。
        if (StringUtils.isBlank(toCode)) {
            StringBuilder rejectReasons = new StringBuilder();
            for (TaskDirection direction : directionRegistry.wmsResolvable()) {
                if (!direction.isSupportsAutoTarget()) {
                    continue;
                }
                TaskFlowRules.FlowRule rule = rules.getRule(direction.getCode());
                if (sourceContains(rule, fromZone)) {
                    return Resolution.allowed(direction.getCode(), fromZone, null);
                }
                if (rejectReasons.length() > 0) rejectReasons.append("；");
                rejectReasons.append(String.format("%s仅支持源区域 %s",
                        direction.getDisplayName(),
                        formatZones(rule != null ? rule.getSourceZones() : null)));
            }
            if (rejectReasons.length() > 0) {
                return Resolution.rejected("流向不允许: " + fromZone + " → (系统自动分配目标)，" + rejectReasons);
            }
            return Resolution.rejected("toCode 为空，且没有注册支持自动分配目标位的方向");
        }

        // 3. 源 == 目标 → 拒绝（防呆，防止移库等空转任务）
        if (fromCode.equals(toCode)) {
            return Resolution.rejected("源位置与目标位置相同，任务无意义: " + fromCode);
        }

        // 4. 目标位置必须存在
        Position toPos = positionPort.getPosition(toCode);
        if (toPos == null) {
            return Resolution.rejected("目标位置不存在: " + toCode);
        }
        String toZone = toPos.getZoneCode();

        // 5. 按注册表优先级依次匹配各方向流向规则（REPLENISH 为 WCS 内部任务，不参与判定）
        for (TaskDirection direction : directionRegistry.wmsResolvable()) {
            if (matches(rules.getRule(direction.getCode()), fromZone, toZone)) {
                return Resolution.allowed(direction.getCode(), fromZone, toZone);
            }
        }

        // 6. 其余一律拒绝
        String message = String.format("流向不允许: %s → %s。允许的组合: %s",
                fromZone, toZone, allowedSummary(rules));
        log.warn("[TaskDirectionResolver] {}", message);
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

    /** 按注册表顺序生成允许组合摘要（方向元数据驱动，不再三方向硬编码） */
    private String allowedSummary(TaskFlowRules rules) {
        StringBuilder sb = new StringBuilder();
        for (TaskDirection direction : directionRegistry.wmsResolvable()) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            TaskFlowRules.FlowRule rule = rules.getRule(direction.getCode());
            sb.append(direction.getDisplayName()).append('[')
                    .append(formatZones(rule != null ? rule.getSourceZones() : null))
                    .append("→")
                    .append(formatZones(rule != null ? rule.getTargetZones() : null))
                    .append(']');
        }
        return sb.length() > 0 ? sb.toString() : "-";
    }

    private String formatZones(List<String> zones) {
        return zones == null || zones.isEmpty() ? "-" : String.join("/", zones);
    }

    // ================= 场景配置 =================

    private TaskFlowRules loadRules() {
        SceneConfigProvider provider = sceneConfigProvider != null
                ? sceneConfigProvider.getIfAvailable() : null;
        SceneConfig scene = provider != null ? provider.getActiveScene() : null;
        return TaskFlowRules.parse(scene != null ? scene.getTaskFlowRules() : null);
    }

    /**
     * 判定结果 — 允许（携带方向编码）或拒绝（携带原因）。
     */
    @Getter
    public static class Resolution {
        /** 判定出的任务方向编码（见 {@link DirectionRegistry}）；null 表示拒绝 */
        private final String directionCode;
        /** 源区域编码（判定成功时有值） */
        private final String fromZone;
        /** 目标区域编码（判定成功且有 toCode 时有值，自动分配时为空） */
        private final String toZone;
        /** 拒绝原因（拒绝时有值） */
        private final String reason;

        private Resolution(String directionCode, String fromZone, String toZone, String reason) {
            this.directionCode = directionCode;
            this.fromZone = fromZone;
            this.toZone = toZone;
            this.reason = reason;
        }

        static Resolution allowed(String directionCode, String fromZone, String toZone) {
            return new Resolution(directionCode, fromZone, toZone, null);
        }

        static Resolution rejected(String reason) {
            return new Resolution(null, null, null, reason);
        }

        /** @return 是否允许该流向 */
        public boolean isAllowed() {
            return directionCode != null;
        }
    }
}
