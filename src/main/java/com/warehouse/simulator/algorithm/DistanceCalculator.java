package com.warehouse.simulator.algorithm;

import com.warehouse.simulator.model.AgvDetailInfo;

/**
 * 距离计算工具类（纯工具，无状态）
 *
 * <p>提供仓库场景常用的距离估算方法。用于智能调度算法中评估 AGV 到达任务起点的
 * 代价。</p>
 *
 * <h3>适用场景</h3>
 * <ul>
 *   <li><b>曼哈顿距离</b>：适用于正交路网的仓库（AGV 只能沿 X / Y 轴走直线）</li>
 *   <li><b>欧几里得距离</b>：适用于自由路径的仓库（少见，供参考）</li>
 *   <li><b>基于库位坐标估算</b>：当没有精确的 x/y 坐标时，通过巷道/排/列粗略估算</li>
 * </ul>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public final class DistanceCalculator {

    private DistanceCalculator() { /* 工具类禁止实例化 */ }

    // ── 基础距离公式 ──

    /**
     * 曼哈顿距离（仓库最常用）。
     * <pre>{@code d = |x1-x2| + |y1-y2|}</pre>
     * 适合正交路网的 AGV 仓库。
     */
    public static double manhattan(double x1, double y1, double x2, double y2) {
        return Math.abs(x1 - x2) + Math.abs(y1 - y2);
    }

    /**
     * 曼哈顿距离（从 AGV 到指定坐标）。
     */
    public static double manhattan(AgvDetailInfo agv, double targetX, double targetY) {
        return manhattan(agv.getX(), agv.getY(), targetX, targetY);
    }

    /**
     * 欧几里得距离（直线距离）。
     * <pre>{@code d = √((x1-x2)² + (y1-y2)²)}</pre>
     */
    public static double euclidean(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * 欧几里得距离（从 AGV 到指定坐标）。
     */
    public static double euclidean(AgvDetailInfo agv, double targetX, double targetY) {
        return euclidean(agv.getX(), agv.getY(), targetX, targetY);
    }

    // ── 基于库位坐标估算距离（无精确 x/y 时使用） ──

    /**
     * 基于库位巷道信息估算曼哈顿距离。
     *
     * <p>假设：每条巷道宽约 4 米，每个排深约 2 米，每层高约 1.5 米。
     * 公式：<pre>{@code d ≈ |aisleDiff| × 4 + |rowDiff| × 2 + |layerDiff| × 1.5}</pre></p>
     *
     * @param agvAisle    AGV 所在巷道（如 "A"~"P"）
     * @param agvRow      AGV 所在排号
     * @param agvLayer    AGV 所在层号
     * @param targetAisle 目标巷道
     * @param targetRow   目标排号
     * @param targetLayer 目标层号
     * @return 估算曼哈顿距离（米）
     */
    public static double estimateByAisle(String agvAisle, int agvRow, int agvLayer,
                                          String targetAisle, int targetRow, int targetLayer) {
        int aisleDiff = aisleToIndex(targetAisle) - aisleToIndex(agvAisle);
        if (aisleDiff < 0) aisleDiff = -aisleDiff;
        int rowDiff = Math.abs(targetRow - agvRow);
        int layerDiff = Math.abs(targetLayer - agvLayer);
        return aisleDiff * 4.0 + rowDiff * 2.0 + layerDiff * 1.5;
    }

    /**
     * 将巷道字母转为数字索引（A=0, B=1, ...）。
     */
    public static int aisleToIndex(String aisleCode) {
        if (aisleCode == null || aisleCode.length() != 1) return 0;
        char c = Character.toUpperCase(aisleCode.charAt(0));
        return Math.max(c - 'A', 0);
    }

    // ── 时间估算 ──

    /**
     * 将距离转换为预估行驶时间。
     *
     * @param distance    距离（米）
     * @param avgSpeed    平均速度（m/s），通常 1.0~1.5
     * @param loadingCost 装载/卸载附加时间（ms）
     * @return 预估到达时间（ms）
     */
    public static long distanceToTime(double distance, double avgSpeed, long loadingCost) {
        return (long) (distance / avgSpeed * 1000) + loadingCost;
    }

    /**
     * 计算 AGV 到达目标点的预估时间。
     *
     * @param agv          AGV 详情
     * @param targetX      目标 X
     * @param targetY      目标 Y
     * @param loadingCost  装载/卸载附加时间（ms），空载为 0
     * @return 预估时间（ms）
     */
    public static long estimateArrivalTime(AgvDetailInfo agv, double targetX, double targetY,
                                            long loadingCost) {
        double distance = manhattan(agv, targetX, targetY);
        double avgSpeed = agv.getSpeed() > 0 ? agv.getSpeed() : agv.getMaxSpeed();
        return distanceToTime(distance, avgSpeed, loadingCost);
    }
}
