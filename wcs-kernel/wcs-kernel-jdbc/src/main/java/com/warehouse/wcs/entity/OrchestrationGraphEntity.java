package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.warehouse.wcs.kernel.model.OrchestrationGraphView;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 编排策略图定义 — 映射 t_orchestration_graph 表。
 *
 * <p>可视化流程设计器产出的 {@code PlanGraphDefinition} 以 JSON 原样存放于 {@link #payload}，
 * 冗余出 {@link #strategyName} / {@link #directionCode} 两列用于运行期按名查图与场景绑定。</p>
 *
 * <p>场景配置的策略链中写入 {@code strategyName}，StrategyChainFactory 即可按名命中图策略，
 * 无需为每个策略编写 Java 类。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_orchestration_graph")
public class OrchestrationGraphEntity extends BaseEntity implements OrchestrationGraphView {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 图编码（全局唯一） */
    private String graphCode;

    /** 策略标识（场景策略链引用名，全局唯一） */
    private String strategyName;

    /** 策略显示名称 */
    private String displayName;

    /** 方向编码：INBOUND / OUTBOUND / REPLENISH / MOVE 等 */
    private String directionCode;

    /** 策略说明 */
    private String description;

    /** 是否启用：1 启用 / 0 停用 */
    private Integer enabled;

    /**
     * 编排版本号（快照锁定用）。
     *
     * <p>每次保存（含覆盖）自增 1；编排期读取到的图连同该版本号一并锁定，
     * 并写入编排追踪（{@link com.warehouse.wcs.model.StrategyDecisionTrace#getGraphVersion()}），
     * 因此运行中修改图定义不会影响已开始编排的任务，且事后可追溯"该任务用的是第几版"。</p>
     */
    private Integer version;

    /** 图定义 JSON（PlanGraphDefinition 原样序列化） */
    private String payload;
}
