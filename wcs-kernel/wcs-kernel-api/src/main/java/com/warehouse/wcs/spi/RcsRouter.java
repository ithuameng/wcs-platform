package com.warehouse.wcs.spi;

import java.util.List;

/**
 * RCS 路由 SPI（多 RCS / 多厂商支持）。
 *
 * <p>职责：把 {@code vehicleClass}（车辆品类）解析为具体 {@link RcsInstance}。
 * 队列层（{@code AgvTaskQueue}，决定选不选车）与下发层（{@code DispatchHandler} /
 * {@code StepExecutor}，决定注入不注入 robotId、用哪套协议与地址）<b>必须共用同一份路由结果</b>，
 * 否则会出现"队列按指定车排队、下发却不注入 robotId"的半截状态。</p>
 *
 * <p>实现由组合根（wcs-app）装配；未提供实现时调用方回退存量全局开关。</p>
 */
public interface RcsRouter {

    /**
     * 路由：车辆品类 → RCS 实例。
     *
     * <p>未配置品类→实例映射时返回 {@code default} 实例；映射到不存在的实例 key 时
     * 记录错误日志并回落 {@code default}（保持可用性，避免整站停摆）。</p>
     *
     * @return 目标实例；无任何实例时可能为 {@code null}（调用方需判空回退）
     */
    RcsInstance resolve(String vehicleClass);

    /** 便捷判断：该品类是否由 RCS 自主选车（true=不注入 robotId）。 */
    boolean isRcsAssign(String vehicleClass);

    /** 按实例 key 取实例；未知返回 {@code null}。 */
    RcsInstance byKey(String key);

    /** 默认实例（key=default），供无品类上下文的全局判断使用；无实例时返回 {@code null}。 */
    default RcsInstance defaultInstance() {
        return byKey("default");
    }

    /** 全部实例（含 {@code default}），保持配置顺序。 */
    List<RcsInstance> instances();
}
