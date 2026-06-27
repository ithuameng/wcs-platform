package com.warehouse.simulator.algorithm.impl;

import com.warehouse.simulator.algorithm.AgvSelectionStrategy;
import com.warehouse.simulator.algorithm.DistanceCalculator;
import com.warehouse.simulator.model.AgvDetailInfo;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.model.StepType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 最早完成时间策略。
 *
 * <p>综合考虑 AGV 当前任务剩余时间 + 空驶到任务起点的时间，
 * 选出<b>最早可以开始执行新任务</b>的那台 AGV。</p>
 *
 * <h3>核心公式</h3>
 * <pre>{@code
 * eta = remainingTaskTime + (曼哈顿距离 / avgSpeed × 1000) + loadingCost
 * }</pre>
 * 选 eta 最小的 AGV。
 *
 * <h3>⚠ 重要：两种使用模式</h3>
 * <table>
 *   <tr><th>模式</th><th>candidates 内容</th><th>行为</th></tr>
 *   <tr><td>空闲 AGV 选择</td><td>仅空闲 AGV</td>
 *       <td>所有 AGV 的 remainingTaskTime=0 → <b>退化为最短距离策略</b></td></tr>
 *   <tr><td>全局 AGV 选择 ★</td><td>在线 AGV（含忙碌）</td>
 *       <td>忙碌 AGV 有剩余时间，真正体现出"最早完成"的价值</td></tr>
 * </table>
 * <p>只有在<b>全局模式</b>（candidates 包含忙碌 AGV）下才体现此策略的真正优势。
 * 如果始终从空闲 AGV 中选，建议直接用 {@link ShortestDistanceStrategy}。</p>
 *
 * <h3>适用场景</h3>
 * <ul>
 *   <li>任务密集、所有 AGV 都在忙 → 新任务来了，等谁先空出来就派给谁</li>
 *   <li>更关注任务吞吐量而非单任务响应速度</li>
 * </ul>
 *
 * <h3>与 ShortestDistance 的区别</h3>
 * <table>
 *   <tr><th>ShortestDistance</th><th>EarliestCompletion</th></tr>
 *   <tr><td>只看距离</td><td>距离 + 当前任务剩余时间</td></tr>
 *   <tr><td>适合空闲 AGV 多时</td><td>适合 AGV 多台同时忙碌的密集场景</td></tr>
 *   <tr><td>candidates=空闲 AGV</td><td>candidates=<b>在线 AGV（含忙碌）</b></td></tr>
 * </table>
 *
 * <p><b>需要以下数据源:</b> AGV 坐标、速度、当前任务剩余时间, 任务起点坐标，装载附加时间</p>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class EarliestCompletionStrategy implements AgvSelectionStrategy {

    private static final Logger log = LoggerFactory.getLogger(EarliestCompletionStrategy.class);

    private final double targetX;
    private final double targetY;
    /** 装载/卸载附加时间（ms），如货叉升降时间 */
    private final long loadingCostMs;

    /**
     * @param targetX       任务起点 X
     * @param targetY       任务起点 Y
     * @param loadingCostMs 装载附加时间（ms）
     */
    public EarliestCompletionStrategy(double targetX, double targetY, long loadingCostMs) {
        this.targetX = targetX;
        this.targetY = targetY;
        this.loadingCostMs = loadingCostMs;
    }

    public EarliestCompletionStrategy(double targetX, double targetY) {
        this(targetX, targetY, 0);
    }

    @Override
    public AgvDetailInfo selectBest(StepType agvType, TaskStep step, List<AgvDetailInfo> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        AgvDetailInfo best = null;
        long minEta = Long.MAX_VALUE;

        for (AgvDetailInfo agv : candidates) {
            // 空驶到任务起点的预估时间
            long travelTime = DistanceCalculator.estimateArrivalTime(
                    agv, targetX, targetY, loadingCostMs);

            // 总 ETA = 当前任务剩余时间 + 空驶时间
            long eta = agv.getRemainingTaskTime() + travelTime;

            if (eta < minEta) {
                minEta = eta;
                best = agv;
            }
        }

        if (log.isInfoEnabled() && best != null) {
            log.info("{}: ETA={}ms → 选中 {} (剩余任务={}ms, 行程={}ms)",
                    getName(), minEta, best.getAgvId(),
                    best.getRemainingTaskTime(),
                    DistanceCalculator.estimateArrivalTime(best, targetX, targetY, loadingCostMs));
        }
        return best;
    }

    @Override
    public String getName() {
        return "最早完成优先(EarliestCompletion)";
    }
}
