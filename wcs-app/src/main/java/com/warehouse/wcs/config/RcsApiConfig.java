package com.warehouse.wcs.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 全局 RCS 软开关（{@code rcs.enabled}）。
 *
 * <p>原 {@code rcs.ip/port/rcs-add-order-url/rcs-cancel-order-url/timeOut/rcs-assign}
 * 与 {@code rcs.instances.*} 已迁移至数据库 {@code t_rcs_instance}，
 * {@code rcs.vehicle-classes.*} 迁移至 {@code t_rcs_vehicle_class}，
 * 统一由「RCS 配置」页（{@code /api/rcs-config}）可视化维护。本类只保留全局总闸。</p>
 *
 * <p>语义：{@code false} 时所有实例都不真发 HTTP（无论实例自身 {@code enabled} 怎么配），
 * 用于仿真/记录模式试跑；{@code true} 时按各实例的 {@code enabled} 与地址决定是否下发。
 * 与「选车模式」（{@code rcs_assign}：WCS 选车 vs RCS 自主选车）正交，互不影响。</p>
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "rcs")
public class RcsApiConfig {

    /** 全局运行时软开关：false = 跳过所有实例的真实 HTTP 下发 */
    private Boolean enabled;
}
