package com.warehouse.simulator.algorithm.impl;

import com.warehouse.simulator.algorithm.AgvSelectionStrategy;
import com.warehouse.simulator.algorithm.DistanceCalculator;
import com.warehouse.simulator.model.AgvDetailInfo;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.model.StepType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * 区域分区调度策略（预留 — 大规模 AGV 场景使用）。
 *
 * <p>将仓库按巷道/区域划分为多个分区，每个分区绑定固定的 AGV。
 * 任务优先由目标巷道所在分区的 AGV 执行，减少跨区长距离行驶，提升整体吞吐量。</p>
 *
 * <h3>核心思想</h3>
 * <ol>
 *   <li>将仓库巷道按 K-Means / 等分 / 手动划分为 N 个分区</li>
 *   <li>每个分区分配 M 台 AGV（可以重叠或专用）</li>
 *   <li>任务到达 → 查找目标巷道所属分区 → 在该分区的空闲 AGV 中选距离最近的</li>
 *   <li>如果本分区全忙 → 借用相邻分区的空闲 AGV（跨区优先）</li>
 *   <li>如果相邻也全忙 → 全局最近空闲 AGV</li>
 * </ol>
 *
 * <h3>适用场景</h3>
 * <ul>
 *   <li>50+ 台 AGV 的大规模仓库</li>
 *   <li>巷道多（8+）且 AGV 跨区行驶成本高</li>
 *   <li>任务有明显的分区聚集特征</li>
 * </ul>
 *
 * <h3>配置示例</h3>
 * <pre>{@code
 * ZonePartitionStrategy strategy = new ZonePartitionStrategy();
 * strategy.addZone("ZONE_A", Arrays.asList("A", "B", "C", "D"),   // 巷道 A-D
 *                   Arrays.asList("LATENT-01", "LATENT-02"));
 * strategy.addZone("ZONE_B", Arrays.asList("E", "F", "G", "H"),
 *                   Arrays.asList("LATENT-03", "LATENT-04"));
 * strategy.addZone("ZONE_C", Arrays.asList("I", "J", "K", "L"),
 *                   Arrays.asList("LATENT-05", "LATENT-06"));
 * }</pre>
 *
 * <p><b>需要以下数据源:</b> AGV 坐标、AGV 当前所在分区，任务目标巷道编码</p>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public class ZonePartitionStrategy implements AgvSelectionStrategy {

    private static final Logger log = LoggerFactory.getLogger(ZonePartitionStrategy.class);

    /** 分区定义：分区名 → 巷道列表 */
    private final Map<String, List<String>> zoneAisles = new LinkedHashMap<>();

    /** 分区 AGV 绑定：分区名 → 该分区负责的 AGV ID 集合 */
    private final Map<String, Set<String>> zoneAgvs = new LinkedHashMap<>();

    /** 巷道 → 分区名反向索引 */
    private final Map<String, String> aisleToZone = new HashMap<>();

    // ── 分区配置方法 ──

    /**
     * 添加一个分区。
     *
     * @param zoneName   分区名（如 "ZONE_A"）
     * @param aisles     该分区覆盖的巷道列表（如 ["A","B","C","D"]）
     * @param agvIds     该分区绑定（可用）的 AGV ID 列表
     */
    public void addZone(String zoneName, List<String> aisles, List<String> agvIds) {
        zoneAisles.put(zoneName, new ArrayList<>(aisles));
        zoneAgvs.put(zoneName, new HashSet<>(agvIds));
        for (String aisle : aisles) {
            aisleToZone.put(aisle.toUpperCase(), zoneName);
        }
        log.info("添加分区: {} 巷道={} AGV={}", zoneName, aisles, agvIds);
    }

    /**
     * 获取巷道所属的分区名。
     * @param aisleCode 巷道编码，如 "A"
     * @return 分区名，未找到返回 null
     */
    public String getZoneForAisle(String aisleCode) {
        if (aisleCode == null) return null;
        return aisleToZone.get(aisleCode.toUpperCase());
    }

    @Override
    public AgvDetailInfo selectBest(StepType agvType, TaskStep step, List<AgvDetailInfo> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        // 1. 确定任务目标巷道所在分区
        String targetAisle = step.getStorageAisleCode();
        String targetZone = getZoneForAisle(targetAisle);

        if (targetZone == null) {
            // 巷道未配置分区 → 回退到最短距离
            log.info("{} 巷道未分区，回退最短距离选择", targetAisle != null ? targetAisle : "null");
            return selectShortest(candidates);
        }

        // 2. 在本分区的空闲 AGV 中选距离最近的
        Set<String> zoneAgvIds = zoneAgvs.get(targetZone);
        AgvDetailInfo best = selectBestInZone(candidates, zoneAgvIds);
        if (best != null) {
            log.info("{} 巷道={} 分区={} → 本区AGV {}", getName(),
                    targetAisle, targetZone, best.getAgvId());
            return best;
        }

        // 3. 本区全忙 → 借用相邻分区
        List<String> neighborZones = getNeighborZones(targetZone);
        if (!neighborZones.isEmpty()) {
            for (String nb : neighborZones) {
                best = selectBestInZone(candidates, zoneAgvs.get(nb));
                if (best != null) {
                    log.info("{} 巷道={} 分区={} 本区忙 → 借用邻区{} AGV {}",
                            getName(), targetAisle, targetZone, nb, best.getAgvId());
                    return best;
                }
            }
        }

        // 4. 相邻也全忙 → 全局最短距离
        best = selectShortest(candidates);
        log.info("{} 巷道={} 全局忙 → 全局最短 AGV {}",
                getName(), targetAisle, best != null ? best.getAgvId() : "null");
        return best;
    }

    /**
     * 在指定分区的 AGV 集合中选距离终点最近的。
     */
    private AgvDetailInfo selectBestInZone(List<AgvDetailInfo> candidates, Set<String> zoneAgvIds) {
        if (zoneAgvIds == null || zoneAgvIds.isEmpty()) return null;

        AgvDetailInfo best = null;
        double minDist = Double.MAX_VALUE;

        for (AgvDetailInfo agv : candidates) {
            if (!zoneAgvIds.contains(agv.getAgvId())) continue;
            double dist = DistanceCalculator.manhattan(
                    agv.getX(), agv.getY(), 0, 0); // TODO: 接入真实任务坐标
            if (dist < minDist) {
                minDist = dist;
                best = agv;
            }
        }
        return best;
    }

    /**
     * 全局最短距离 AGV。
     */
    private AgvDetailInfo selectShortest(List<AgvDetailInfo> candidates) {
        AgvDetailInfo best = null;
        double minDist = Double.MAX_VALUE;
        for (AgvDetailInfo agv : candidates) {
            double dist = DistanceCalculator.manhattan(agv.getX(), agv.getY(), 0, 0); // TODO: 接入真实坐标
            if (dist < minDist) {
                minDist = dist;
                best = agv;
            }
        }
        return best;
    }

    /**
     * 获取相邻分区列表（按配置顺序，本分区前一个 + 后一个）。
     */
    private List<String> getNeighborZones(String zoneName) {
        List<String> result = new ArrayList<>();
        List<String> keys = new ArrayList<>(zoneAisles.keySet());
        int idx = keys.indexOf(zoneName);
        if (idx > 0) result.add(keys.get(idx - 1));           // 前一个
        if (idx >= 0 && idx < keys.size() - 1) result.add(keys.get(idx + 1)); // 后一个
        return result;
    }

    @Override
    public String getName() {
        return String.format("区域分区优先(ZonePartition, %d分区, %d巷道)",
                zoneAisles.size(), aisleToZone.size());
    }

    // ── 查询方法 ──

    /** 查看全部分区定义 */
    public Map<String, List<String>> getZoneDefinitions() {
        return Collections.unmodifiableMap(zoneAisles);
    }

    /** 查看各分区绑定的 AGV */
    public Map<String, Set<String>> getZoneAgvBindings() {
        return Collections.unmodifiableMap(zoneAgvs);
    }
}
