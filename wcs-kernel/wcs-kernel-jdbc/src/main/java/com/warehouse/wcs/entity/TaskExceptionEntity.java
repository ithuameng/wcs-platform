package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.warehouse.wcs.kernel.model.ExceptionView;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 任务异常单（P2-1）。
 *
 * <p>步骤失败不再只是任务表上的一个 FAILED 状态：每次失败沉淀成一张可查询、可跟踪、
 * 可处置的异常单，处置结果回写 {@link #resolveAction} / {@link #resolveBy} / {@link #resolveTime}。</p>
 *
 * <p>查询只记事实（任务、步骤、类型、位置、描述），不记尚未发生的处置结果。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_task_exception")
public class TaskExceptionEntity extends BaseEntity implements ExceptionView {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 异常单号（唯一，EXC + 时间戳 + 序号） */
    private String exceptionNo;

    /** 任务单号 */
    private String taskNo;

    /** 步骤序号 */
    private Integer stepNo;

    /** 步骤唯一ID（用于回查步骤、做幂等） */
    private String stepId;

    /** 异常类型，取值见 {@link com.warehouse.wcs.model.ExceptionType} */
    private String type;

    /** 受影响库位（货可能在此位，或本该到达此位） */
    private String positionCode;

    /** 失败步骤的源位置 */
    private String fromPosition;

    /** 失败步骤的目标位置 */
    private String toPosition;

    /** 失败描述（原始 failReason，不做加工） */
    private String description;

    /** 状态，取值见 {@link com.warehouse.wcs.model.ExceptionStatus} */
    private String status;

    /** 处置动作（resume / restore / localize / close ...，由处置 SPI 自注册） */
    private String resolveAction;

    /** 处置人 */
    private String resolveBy;

    /** 处置时间 */
    private LocalDateTime resolveTime;
}
