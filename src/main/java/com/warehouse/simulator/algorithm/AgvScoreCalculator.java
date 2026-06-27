package com.warehouse.simulator.algorithm;

import com.warehouse.simulator.model.AgvDetailInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * AGV 多因子权重评分引擎（预留 — 后期对接真实 AGV 数据后使用）
 *
 * <p>将多个维度的 AGV 信息归一化为 0~1 的得分，加权求和后选出最优 AGV。
 * 权重可通过 {@link Builder} 灵活配置，也支持 {@code application.yml} 读取。</p>
 *
 * <h3>评分维度</h3>
 * <table>
 *   <tr><th>维度</th><th>说明</th><th>默认权重</th><th>适用条件</th></tr>
 *   <tr><td>distance</td><td>距离目标点远近</td><td>55</td><td>始终有效 ✓</td></tr>
 *   <tr><td>zone</td><td>区域/巷道匹配</td><td>20</td><td>始终有效 ✓</td></tr>
 *   <tr><td>battery</td><td>电量</td><td>15</td><td>始终有效 ✓</td></tr>
 *   <tr><td>taskCount</td><td>当日累计任务均衡</td><td>10</td><td>始终有效（跨任务周期）</td></tr>
 *   <tr><td>load</td><td>当前是否载货</td><td>0 ⚠</td><td>仅 AGV 可同时接多任务时有效</td></tr>
 * </table>
 *
 * <p><b>⚠ load 维度说明：</b>在"单 AGV 单任务 + 从空闲 AGV 中选"的模型下，
 * 所有空闲 AGV 都是空载状态，此维度无区分度，默认权重为 0。
 * 当系统升级为 AGV 可并发执行多个子任务（如"去程载货、返程带货"）时，
 * 再启用此维度并设置非零权重。</p>
 *
 * <h3>YAML 配置示例</h3>
 * <pre>
 * wcs:
 *   scheduling:
 *     algorithm: WEIGHTED_SCORING
 *     weights:
 *       distance: 55
 *       zone-match: 20
 *       battery: 15
 *       task-count: 10
 *       # load: 0   # 单任务模式下无需启用
 * </pre>
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * // 单任务模型推荐配置（距离 + 区域 + 电量）
 * AgvScoreCalculator calc = AgvScoreCalculator.builder()
 *     .distanceWeight(55)
 *     .zoneMatchWeight(20)
 *     .batteryWeight(15)
 *     .taskCountWeight(10)
 *     .build();
 *
 * // 为每台空闲 AGV 打分
 * for (AgvDetailInfo agv : idleAgvs) {
 *     double score = calc.calculate(agv, targetX, targetY, step.getStorageAisleCode());
 *     log.info("{}: score={}", agv.getAgvId(), score);
 * }
 * }</pre>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class AgvScoreCalculator {

    private static final Logger log = LoggerFactory.getLogger(AgvScoreCalculator.class);

    // ── 权重（∑ = 100 为百分制，也可任意缩放） ──
    private final double distanceWeight;      // 距离权重
    private final double loadWeight;          // 负载权重
    private final double batteryWeight;       // 电量权重
    private final double taskCountWeight;     // 任务均衡权重
    private final double zoneMatchWeight;     // 区域匹配权重
    private final double totalWeight;

    // ── 算法参数 ──
    private final double maxDistance;         // 归一化用：仓库最大对角线距离（米）
    private final double minBatteryForScore;  // 电量低于此值额外扣分

    private AgvScoreCalculator(Builder builder) {
        this.distanceWeight = builder.distanceWeight;
        this.loadWeight = builder.loadWeight;
        this.batteryWeight = builder.batteryWeight;
        this.taskCountWeight = builder.taskCountWeight;
        this.zoneMatchWeight = builder.zoneMatchWeight;
        this.totalWeight = distanceWeight + loadWeight + batteryWeight
                + taskCountWeight + zoneMatchWeight;
        this.maxDistance = builder.maxDistance;
        this.minBatteryForScore = builder.minBatteryForScore;
    }

    /**
     * 对一台 AGV 计算综合得分。
     *
     * @param agv           AGV 详情
     * @param targetX       任务起点 X
     * @param targetY       任务起点 Y
     * @param targetAisle   任务目标巷道（用于区域匹配）
     * @return 综合得分（越高越好），0~totalWeight
     */
    public double calculate(AgvDetailInfo agv, double targetX, double targetY, String targetAisle) {
        double score = 0;

        // ── 1. 距离分（越近越高） ──
        if (distanceWeight > 0) {
            double dist = DistanceCalculator.manhattan(agv, targetX, targetY);
            // 归一化：距离越近 → 得分越高
            double distScore = 1.0 - Math.min(dist / maxDistance, 1.0);
            score += distScore * distanceWeight;
        }

        // ── 2. 负载分（越空越高） ──
        if (loadWeight > 0) {
            double loadRatio = agv.getLoadWeight() / Math.max(agv.getMaxLoadWeight(), 1.0);
            double loadScore = 1.0 - Math.min(loadRatio, 1.0);
            score += loadScore * loadWeight;
        }

        // ── 3. 电量分（越高越好） ──
        if (batteryWeight > 0) {
            double batt = agv.getBattery();
            if (batt < minBatteryForScore) {
                // 电量过低 → 大幅扣分
                score += (batt / minBatteryForScore) * 0.3 * batteryWeight;
            } else {
                score += (batt / 100.0) * batteryWeight;
            }
        }

        // ── 4. 任务均衡分（任务数越少越高） ──
        if (taskCountWeight > 0) {
            int tc = agv.getTaskCount();
            // 假设一天最多 200 个任务来归一化
            double taskScore = 1.0 - Math.min(tc / 200.0, 1.0);
            score += taskScore * taskCountWeight;
        }

        // ── 5. 区域匹配分（同区加分） ──
        if (zoneMatchWeight > 0) {
            if (targetAisle != null && targetAisle.equals(agv.getCurrentZone())) {
                score += zoneMatchWeight; // 完全匹配 → 满分
            } else if (targetAisle != null && agv.getCurrentZone() != null
                    && targetAisle.charAt(0) == agv.getCurrentZone().charAt(0)) {
                score += zoneMatchWeight * 0.5; // 巷道首字母相同 → 半分
            }
            // 跨区不加分
        }

        if (log.isDebugEnabled()) {
            log.debug("{}: score={:.1f}/{} (dist={:.1f}, load={:.1f}, batt={}%, tasks={}, zone={})",
                    agv.getAgvId(), score, totalWeight,
                    DistanceCalculator.manhattan(agv, targetX, targetY),
                    agv.isHasLoad() ? agv.getLoadWeight() : 0,
                    agv.getBattery(), agv.getTaskCount(), agv.getCurrentZone());
        }

        return score;
    }

    /**
     * 批量打分并选出最优。
     *
     * @param agvs          AGV 候选列表
     * @param targetX       任务起点 X
     * @param targetY       任务起点 Y
     * @param targetAisle   任务目标巷道
     * @return 得分最高的 AGV，如果列表为空返回 null
     */
    public AgvDetailInfo selectBest(Iterable<AgvDetailInfo> agvs,
                                     double targetX, double targetY, String targetAisle) {
        AgvDetailInfo best = null;
        double bestScore = -1;

        for (AgvDetailInfo agv : agvs) {
            double s = calculate(agv, targetX, targetY, targetAisle);
            if (s > bestScore) {
                bestScore = s;
                best = agv;
            }
        }

        if (log.isInfoEnabled() && best != null) {
            log.info("最优AGV: {} (score={:.1f}/{})", best.getAgvId(), bestScore, totalWeight);
        }
        return best;
    }

    // ── 权重获取 ──

    public double getDistanceWeight() { return distanceWeight; }
    public double getLoadWeight() { return loadWeight; }
    public double getBatteryWeight() { return batteryWeight; }
    public double getTaskCountWeight() { return taskCountWeight; }
    public double getZoneMatchWeight() { return zoneMatchWeight; }
    public double getTotalWeight() { return totalWeight; }

    // ── Builder ──

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private double distanceWeight = 55;
        private double loadWeight = 0;       // 单任务模型下无区分度，默认禁用
        private double batteryWeight = 15;
        private double taskCountWeight = 10;
        private double zoneMatchWeight = 20;
        private double maxDistance = 100.0;    // 默认仓库对角线 100 米
        private double minBatteryForScore = 20;

        /** 距离权重（默认 55） */
        public Builder distanceWeight(double w) { this.distanceWeight = w; return this; }
        /**
         * 负载权重（默认 0）。⚠ 仅在 AGV 可同时接多任务时启用。
         * 单任务模型下所有空闲 AGV 都是空载，此维度无区分度。
         */
        public Builder loadWeight(double w) { this.loadWeight = w; return this; }
        /** 电量权重（默认 15） */
        public Builder batteryWeight(double w) { this.batteryWeight = w; return this; }
        /** 任务均衡权重（默认 10，基于当日累计任务数做负载均衡） */
        public Builder taskCountWeight(double w) { this.taskCountWeight = w; return this; }
        /** 区域匹配权重（默认 20） */
        public Builder zoneMatchWeight(double w) { this.zoneMatchWeight = w; return this; }
        /** 仓库最大距离（归一化基准，默认 100m） */
        public Builder maxDistance(double d) { this.maxDistance = d; return this; }
        /** 电量评分阈值（默认 20%） */
        public Builder minBatteryForScore(double pct) { this.minBatteryForScore = pct; return this; }

        public AgvScoreCalculator build() {
            return new AgvScoreCalculator(this);
        }
    }
}
