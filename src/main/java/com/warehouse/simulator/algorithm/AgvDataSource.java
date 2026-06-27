package com.warehouse.simulator.algorithm;

import com.warehouse.simulator.model.AgvDetailInfo;
import com.warehouse.simulator.model.StepType;

import java.util.List;

/**
 * AGV 数据源接口（预留 — 后期对接真实 AGV 系统时实现）
 *
 * <p>当前系统中 AGV 只持有 {@code agvId + busy} 两个状态。后期对接真实 RCS / MQTT / OPC-UA 后，
 * 实现此接口即可将完整的 AGV 实时信息（坐标、电量、速度、里程等）注入调度算法。</p>
 *
 * <h3>典型实现方案</h3>
 * <pre>{@code
 * @Component
 * public class RcsAgvDataSource implements AgvDataSource {
 *     // 定时轮询 RCS 接口
 *     @Scheduled(fixedDelay = 500)
 *     public void refresh() { ... }
 *
 *     public List<AgvDetailInfo> getIdleAgvs(StepType type) {
 *         return cache.values().stream()
 *             .filter(a -> a.getType() == type && a.isIdle())
 *             .collect(toList());
 *     }
 * }
 * }</pre>
 *
 * @author AGV Simulator Team
 * @since 2026-06
 */
public interface AgvDataSource {

    /**
     * 获取所有 AGV 的详细信息。
     * <p>返回的列表应包含所有配置中的 AGV，即使有些当前离线也应返回
     * （标记 {@code online=false}），这样算法可以做全局决策（如排除离线 AGV）。</p>
     */
    List<AgvDetailInfo> getAllAgvDetails();

    /**
     * 按类型获取所有 AGV 详细信息。
     * @param type AGV 类型（LATENT / CARRY）
     */
    List<AgvDetailInfo> getAgvDetailsByType(StepType type);

    /**
     * 获取指定 AGV 的详细信息。
     * @param agvId AGV 唯一标识
     * @return AGV 详情，如果 AGV 不存在或离线返回 null
     */
    AgvDetailInfo getAgvDetail(String agvId);

    /**
     * 获取指定类型中所有空闲且可用的 AGV。
     * <p>空闲 = 在线 + 不忙 + 电量充足 + 未在充电</p>
     * @param type AGV 类型
     */
    List<AgvDetailInfo> getIdleAgvs(StepType type);

    /**
     * 获取指定类型中所有在线的 AGV（含忙碌）。
     * @param type AGV 类型
     */
    List<AgvDetailInfo> getOnlineAgvs(StepType type);

    /**
     * 检查数据源是否可用（是否已连接真实 AGV 系统）。
     * <p>如果返回 false，调度算法应回退到当前的先到先得模式。</p>
     */
    boolean isReady();
}
