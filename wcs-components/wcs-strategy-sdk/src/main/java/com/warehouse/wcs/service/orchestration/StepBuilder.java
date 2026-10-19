package com.warehouse.wcs.service.orchestration;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.constant.CommonConst;
import com.warehouse.wcs.dto.RcsTaskDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.utils.SnowflakeIdGenerator;

/**
 * 步骤构建工具类
 * <p>
 * 提供 buildStep / validateZone 等公共方法，
 * 供所有编排策略（入库/出库/跨区等）复用。
 */
public final class StepBuilder {

    private StepBuilder() {
        // 工具类，禁止实例化
    }

    /**
     * 构建一个任务步骤，包含区域合法性校验。
     *
     * @param requestData 请求参数（JSON），AGV 下发时使用。
     */
    public static TaskStep buildStep(PositionService ps, String stepId,
                                     String taskNo, int stepNo, StepType type,
                                     String from, String to,
                                     PositionState expectFrom, PositionState expectTo,
                                     PositionState afterFrom, PositionState afterTo,
                                     String requestData, String storageAisleCode) {
        validateZone(ps, from, afterFrom, stepNo, "afterFrom");
        validateZone(ps, to, afterTo, stepNo, "afterTo");

        return new TaskStep(stepId, taskNo, stepNo, type, from, to,
                expectFrom, expectTo, afterFrom, afterTo,
                requestData, null, null, storageAisleCode);
    }

    /**
     * 生成步骤唯一 ID，使用雪花算法保证全局唯一、时间有序。
     *
     * @return STEP_ + 19位雪花ID
     */
    public static String generateStepId() {
        return SnowflakeIdGenerator.nextStepId();
    }

    /**
     * 状态标签（空值显示 "-"，供追踪摘要使用）
     */
    public static String stateLabel(PositionState state) {
        return state != null ? state.name() : "-";
    }

    /**
     * 构建 AGV 下发请求参数（JSON）。
     * 根据步骤的基本信息拼装请求体，供下游 RCS 系统使用。
     */
    public static String buildRequestData(String stepId, StepType type, String from, String to) {
        return buildRequestData(stepId, type, from, to, null);
    }

    /**
     * 构建 AGV 下发请求参数（JSON）。
     * 根据步骤的基本信息拼装请求体，供下游 RCS 系统使用。
     * maxHeight 非空时（入库任务最后一步）写入货架高度上限 shelfHeightUpperLimit。
     * robotTags 根据步骤类型区分：LATENT→"1"（潜伏），CARRY→"2"（搬运）。
     */
    public static String buildRequestData(String stepId, StepType type, String from, String to, Integer maxHeight) {
        return buildRequestData(stepId, type, from, to, maxHeight, null);
    }

    /**
     * 构建 AGV 下发请求参数（JSON），支持指定车辆场景。
     * <p>
     * robotId 非空时（指定车任务）：请求体写入 robotId 供 RCS 精确派发，
     * <b>不填 robotTags</b>（robotTags 仅用于 RCS 自主选车，与指定车语义冲突）；
     * robotId 为空时保持原逻辑：按步骤类型填写 robotTags（LATENT→"1"，CARRY→"2"）。
     *
     * @param robotId 指定执行车辆 ID，为空则交由 RCS 按 robotTags 自主选车
     */
    public static String buildRequestData(String stepId, StepType type, String from, String to,
                                          Integer maxHeight, String robotId) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(CommonConst.RCS_TYPE.TRANSPORT);
        rcsTaskDto.setSourceCode(from);
        rcsTaskDto.setTargetCode(to);
        if (robotId != null && !robotId.isEmpty()) {
            // 指定车：只写 robotId，不填 robotTags
            rcsTaskDto.setRobotId(robotId);
        } else {
            rcsTaskDto.setRobotTags(type == StepType.LATENT ? CommonConst.ROBOT_TAG.LATENT : CommonConst.ROBOT_TAG.CARRY);
        }
        if (maxHeight != null) {
            rcsTaskDto.setShelfHeightUpperLimit(maxHeight);
        }
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /**
     * 校验位置的目标状态是否允许在当前位置的区域内
     */
    public static void validateZone(PositionService ps, String code, PositionState state,
                                    int stepNo, String field) {
        if (state == null) return;
        Position pos = ps.getPosition(code);
        if (pos != null && !PositionState.isValidForZone(state, pos.getZoneType())) {
            throw new IllegalStateException(String.format(
                    "编排错误: %s(%s) 区域不允许 %s=%s (步骤 #%d)",
                    code, pos.getZoneCode(), field, state.getDesc(), stepNo));
        }
    }
}
