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
 * 最短行驶距离优先策略。
 *
 * <p>从空闲 AGV 中选出离任务起点<b>曼哈顿距离最短</b>的那台。</p>
 *
 * <h3>适用场景</h3>
 * <ul>
 *   <li>AGV 数量少（3~5 台）且空间不大时，效果接近最优</li>
 *   <li>追求单任务响应速度优先于整体吞吐量</li>
 *   <li>作为权重评分策略中 {@code distanceWeight=100} 的特例</li>
 * </ul>
 *
 * <h3>局限性</h3>
 * <ul>
 *   <li>不考虑电量，可能让低电量 AGV 跑远路</li>
 *   <li>长期可能导致远端 AGV "饥饿"</li>
 *   <li>不考虑负载均衡</li>
 * </ul>
 *
 * <p><b>需要以下数据源:</b> AGV 实时坐标（x, y）、任务起点坐标（targetX, targetY）</p>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class ShortestDistanceStrategy implements AgvSelectionStrategy {

    private static final Logger log = LoggerFactory.getLogger(ShortestDistanceStrategy.class);

    // 任务起点坐标（实际项目中从 step 或 Position 获取）
    // 当前预留：需要后期将 step 关联的 Position 坐标映射进来
    private final double targetX;
    private final double targetY;

    /**
     * @param targetX 任务起点 X 坐标
     * @param targetY 任务起点 Y 坐标
     */
    public ShortestDistanceStrategy(double targetX, double targetY) {
        this.targetX = targetX;
        this.targetY = targetY;
    }

    @Override
    public AgvDetailInfo selectBest(StepType agvType, TaskStep step, List<AgvDetailInfo> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        AgvDetailInfo best = null;
        double minDist = Double.MAX_VALUE;

        for (AgvDetailInfo agv : candidates) {
            double dist = DistanceCalculator.manhattan(agv, targetX, targetY);
            if (dist < minDist) {
                minDist = dist;
                best = agv;
            }
        }

        if (log.isInfoEnabled() && best != null) {
            log.info("{}: 最短距离={}m → 选中 {}", getName(), String.format("%.1f", minDist), best.getAgvId());
        }
        return best;
    }

    @Override
    public String getName() {
        return "最短距离优先(ShortestDistance)";
    }
}
