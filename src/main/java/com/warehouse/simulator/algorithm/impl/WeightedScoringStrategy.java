package com.warehouse.simulator.algorithm.impl;

import com.warehouse.simulator.algorithm.AgvScoreCalculator;
import com.warehouse.simulator.algorithm.AgvSelectionStrategy;
import com.warehouse.simulator.model.AgvDetailInfo;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.model.StepType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 多因子权重评分策略（<b>推荐作为默认策略</b>）。
 *
 * <p>综合距离、电量、负载、任务均衡度、区域匹配五个维度，
 * 为每台空闲 AGV 打分，选得分最高的执行任务。</p>
 *
 * <h3>适用场景</h3>
 * <ul>
 *   <li>5~30 台 AGV 的中等规模仓库</li>
 *   <li>需要兼顾效率 + 防饥饿 + 电量管理的场景</li>
 *   <li>可通过调整权重适配不同业务优先级</li>
 * </ul>
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * // 距离为王（出库优先）
 * AgvScoreCalculator calc = AgvScoreCalculator.builder()
 *     .distanceWeight(60).loadWeight(10).batteryWeight(15)
 *     .taskCountWeight(10).zoneMatchWeight(5).build();
 *
 * // 均衡策略
 * AgvScoreCalculator calc = AgvScoreCalculator.builder()
 *     .distanceWeight(40).zoneMatchWeight(20).taskCountWeight(15).build();
 *
 * AgvSelectionStrategy strategy = new WeightedScoringStrategy(calc,
 *         targetX, targetY, targetAisle);
 * }</pre>
 *
 * <p><b>需要以下数据源:</b> AGV 坐标、电量、负载、任务统计、区域信息、任务起点/巷道</p>
 *
 * @see AgvScoreCalculator
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class WeightedScoringStrategy implements AgvSelectionStrategy {

    private static final Logger log = LoggerFactory.getLogger(WeightedScoringStrategy.class);

    private final AgvScoreCalculator calculator;
    private final double targetX;
    private final double targetY;
    private final String targetAisle;

    /**
     * @param calculator   评分引擎（含各维度权重配置）
     * @param targetX      任务起点 X 坐标
     * @param targetY      任务起点 Y 坐标
     * @param targetAisle  任务目标巷道（用于区域匹配）
     */
    public WeightedScoringStrategy(AgvScoreCalculator calculator,
                                    double targetX, double targetY, String targetAisle) {
        this.calculator = calculator;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetAisle = targetAisle;
    }

    @Override
    public AgvDetailInfo selectBest(StepType agvType, TaskStep step, List<AgvDetailInfo> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;
        return calculator.selectBest(candidates, targetX, targetY, targetAisle);
    }

    @Override
    public String getName() {
        return String.format("权重评分(距离:%.0f 负载:%.0f 电量:%.0f 任务:%.0f 区域:%.0f)",
                calculator.getDistanceWeight(), calculator.getLoadWeight(),
                calculator.getBatteryWeight(), calculator.getTaskCountWeight(),
                calculator.getZoneMatchWeight());
    }
}
