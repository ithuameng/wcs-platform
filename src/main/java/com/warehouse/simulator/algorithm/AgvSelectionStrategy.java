package com.warehouse.simulator.algorithm;

import com.warehouse.simulator.model.AgvDetailInfo;
import com.warehouse.simulator.model.StepType;
import com.warehouse.simulator.model.TaskStep;

import java.util.List;

/**
 * AGV 选择策略接口（预留 — 策略模式扩展点）
 *
 * <p>当 {@link AgvTaskQueue#submit(StepType, TaskStep)} 需要从多台空闲 AGV 中
 * 选择一台执行任务时，注入此策略实现即可替换默认的"先到先得"逻辑。</p>
 *
 * <h3>设计意图</h3>
 * <ol>
 *   <li>当前 <b>先到先得</b>：遍历 idle AGV 列表，碰见第一台空闲的就上。不做选择。</li>
 *   <li>后期接入真实 AGV 数据后：从空闲 AGV 中选<b>最优</b>的那台，按此接口执行。</li>
 * </ol>
 *
 * <h3>candidates 两种模式</h3>
 * <table>
 *   <tr><th>模式</th><th>candidates 内容</th><th>适用策略</th></tr>
 *   <tr><td>空闲选择</td><td>仅空闲 AGV（online + idle）</td>
 *       <td>ShortestDistance / WeightedScoring / ZonePartition</td></tr>
 *   <tr><td>全局选择</td><td>所有在线 AGV（含忙碌）</td>
 *       <td>EarliestCompletion（才能真正发挥价值）</td></tr>
 * </table>
 * <p>⚠ 在"空闲选择"模式下，所有 AGV 的 hasLoad=false、remainingTaskTime=0，
 * 因此负载和剩余时间维度无区分度，应忽略。</p>
 *
 * <h3>集成方式</h3>
 * <pre>{@code
 * // AgvTaskQueue 中注入
 * private final AgvSelectionStrategy strategy;
 *
 * public void submit(StepType agvType, TaskStep step) {
 *     // 用策略选最优 AGV，而不是遍历撞第一台
 *     AgvDetailInfo selected = strategy.selectBest(agvType, step, idleAgvs);
 *     ...
 * }
 * }</pre>
 *
 * <h3>可用实现</h3>
 * <ul>
 *   <li>{@link com.warehouse.simulator.algorithm.impl.ShortestDistanceStrategy} — 选距离任务起点最近的</li>
 *   <li>{@link com.warehouse.simulator.algorithm.impl.WeightedScoringStrategy} — 多因子权重评分（推荐）</li>
 *   <li>{@link com.warehouse.simulator.algorithm.impl.EarliestCompletionStrategy} — 选最早能完成的</li>
 *   <li>{@link com.warehouse.simulator.algorithm.impl.ZonePartitionStrategy} — 区域分区优先</li>
 * </ul>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public interface AgvSelectionStrategy {

    /**
     * 从空闲 AGV 列表中选出最优的一台来执行任务。
     *
     * @param agvType    任务所需 AGV 类型（潜伏/搬运）
     * @param step       待执行的任务步骤（含起点/终点/巷道等信息）
     * @param candidates 当前空闲的 AGV 列表（已过滤在线 + 电量充足）
     * @return 最优 AGV，如果无法选出返回 null
     */
    AgvDetailInfo selectBest(StepType agvType, TaskStep step, List<AgvDetailInfo> candidates);

    /**
     * 策略名称（用于日志和调试）。
     */
    String getName();
}
