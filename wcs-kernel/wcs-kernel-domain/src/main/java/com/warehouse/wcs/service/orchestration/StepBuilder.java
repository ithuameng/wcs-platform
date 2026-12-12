package com.warehouse.wcs.service.orchestration;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.constant.CommonConst;
import com.warehouse.wcs.dto.RcsTaskDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
import com.warehouse.wcs.spi.PositionPort;
import com.warehouse.wcs.spi.RobotTagResolver;
import com.warehouse.wcs.utils.SnowflakeIdGenerator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 步骤构建器。
 *
 * <p>无状态部分（ID/状态标签/区域校验/步骤组装）保持静态工具方法；
 * 需要宿主扩展的 robotTag 与点位编码映射由实例构造器注入，避免静态可变全局状态。</p>
 */
@Component
public final class StepBuilder {

    private final RobotTagResolver robotTagResolver;
    private final LocationCodeMappingProvider locationCodeMappingProvider;

    public StepBuilder(ObjectProvider<RobotTagResolver> robotTagResolvers,
                       ObjectProvider<LocationCodeMappingProvider> codeMappings) {
        this.robotTagResolver = robotTagResolvers == null ? null : robotTagResolvers.getIfAvailable();
        this.locationCodeMappingProvider = codeMappings == null ? null : codeMappings.getIfAvailable();
    }

    /** 无扩展宿主使用的默认构建器（仅内置兜底，无点位映射）。 */
    public static StepBuilder defaults() {
        return new StepBuilder(null, null);
    }

    /** 内部库位码 → RCS 点位码；未配置映射时原样返回 */
    private String toRcsCode(String locationCode) {
        return locationCodeMappingProvider != null
                ? locationCodeMappingProvider.toExternalOrDefault(
                        LocationCodeMappingProvider.SYSTEM_RCS, locationCode)
                : locationCode;
    }

    /** 解析 robotTag：优先宿主解析器，未命中回退内置映射 */
    private String resolveRobotTag(String vehicleClass) {
        if (robotTagResolver != null) {
            String tag = robotTagResolver.robotTag(vehicleClass);
            if (tag != null) {
                return tag;
            }
        }
        return StepType.LATENT.name().equals(vehicleClass)
                ? CommonConst.ROBOT_TAG.LATENT : CommonConst.ROBOT_TAG.CARRY;
    }

    /** 构建一个任务步骤，包含区域合法性校验。 */
    public static TaskStep buildStep(PositionPort ps, String stepId,
                                     String taskNo, int stepNo, StepType type,
                                     String from, String to,
                                     PositionState expectFrom, PositionState expectTo,
                                     PositionState afterFrom, PositionState afterTo,
                                     String requestData, String storageAisleCode) {
        return buildStep(ps, stepId, taskNo, stepNo, type, from, to,
                expectFrom, expectTo, afterFrom, afterTo,
                requestData, storageAisleCode, false);
    }

    /** LIFO 倒库链可显式允许 STORAGE 区出现 HAS_RACK。 */
    public static TaskStep buildStep(PositionPort ps, String stepId,
                                     String taskNo, int stepNo, StepType type,
                                     String from, String to,
                                     PositionState expectFrom, PositionState expectTo,
                                     PositionState afterFrom, PositionState afterTo,
                                     String requestData, String storageAisleCode,
                                     boolean allowLifoStorageRack) {
        validateZone(ps, from, afterFrom, stepNo, "afterFrom", allowLifoStorageRack);
        validateZone(ps, to, afterTo, stepNo, "afterTo", allowLifoStorageRack);

        return new TaskStep(stepId, taskNo, stepNo, type, from, to,
                expectFrom, expectTo, afterFrom, afterTo,
                requestData, null, null, storageAisleCode);
    }

    /** 生成步骤唯一 ID，使用雪花算法保证全局唯一、时间有序。 */
    public static String generateStepId() {
        return SnowflakeIdGenerator.nextStepId();
    }

    /** 状态标签（空值显示 "-"，供追踪摘要使用） */
    public static String stateLabel(PositionState state) {
        return state != null ? state.name() : "-";
    }

    /** @deprecated 语义收窄为车辆品类，新代码用 {@link #buildRequestData(String, String, String, String)} */
    @Deprecated
    public String buildRequestData(String stepId, StepType type, String from, String to) {
        return buildRequestData(stepId, type.name(), from, to, null, null);
    }

    /** @deprecated 语义收窄为车辆品类 */
    @Deprecated
    public String buildRequestData(String stepId, StepType type, String from, String to, Integer maxHeight) {
        return buildRequestData(stepId, type.name(), from, to, maxHeight, null);
    }

    /** @deprecated 语义收窄为车辆品类 */
    @Deprecated
    public String buildRequestData(String stepId, StepType type, String from, String to,
                                   Integer maxHeight, String robotId) {
        return buildRequestData(stepId, type.name(), from, to, maxHeight, robotId);
    }

    public String buildRequestData(String stepId, String vehicleClass, String from, String to) {
        return buildRequestData(stepId, vehicleClass, from, to, null, null);
    }

    public String buildRequestData(String stepId, String vehicleClass, String from, String to, Integer maxHeight) {
        return buildRequestData(stepId, vehicleClass, from, to, maxHeight, null);
    }

    /** 构建 AGV 下发请求参数（JSON）。robotId 非空时精确派车，否则按品类填写 robotTags。 */
    public String buildRequestData(String stepId, String vehicleClass, String from, String to,
                                   Integer maxHeight, String robotId) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(CommonConst.RCS_TYPE.TRANSPORT);
        rcsTaskDto.setSourceCode(toRcsCode(from));
        rcsTaskDto.setTargetCode(toRcsCode(to));
        if (robotId != null && !robotId.isEmpty()) {
            rcsTaskDto.setRobotId(robotId);
        } else {
            rcsTaskDto.setRobotTags(resolveRobotTag(vehicleClass));
        }
        if (maxHeight != null) {
            rcsTaskDto.setShelfHeightUpperLimit(maxHeight);
        }
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /** 构建原语类任务（MOVE / LOAD / UNLOAD）的 RCS 请求体。 */
    public String buildPrimitiveRequestData(String stepId, String rcsType,
                                            String targetCode, String robotId) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(rcsType);
        rcsTaskDto.setTargetCode(toRcsCode(targetCode));
        rcsTaskDto.setRobotId(robotId);
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /** 构建固定式设备搬运（DEVICE_MOVE）的下发请求体。 */
    public String buildDeviceRequestData(String stepId, String command, String from, String to) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(command);
        if (from != null && !from.isEmpty()) {
            rcsTaskDto.setSourceCode(toRcsCode(from));
        }
        if (to != null && !to.isEmpty()) {
            rcsTaskDto.setTargetCode(toRcsCode(to));
        }
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /** 校验位置的目标状态是否允许在当前位置的区域内 */
    public static void validateZone(PositionPort ps, String code, PositionState state,
                                    int stepNo, String field) {
        validateZone(ps, code, state, stepNo, field, false);
    }

    /** LIFO 倒库链可显式允许 STORAGE 区的 HAS_RACK。 */
    public static void validateZone(PositionPort ps, String code, PositionState state,
                                    int stepNo, String field, boolean allowLifoStorageRack) {
        if (state == null) return;
        Position pos = ps.getPosition(code);
        if (pos != null && !pos.isStateAllowed(state, allowLifoStorageRack)) {
            throw new IllegalStateException(String.format(
                    "编排错误: %s(%s) 区域不允许 %s=%s (步骤 #%d)",
                    code, pos.getZoneCode(), field, state.getDesc(), stepNo));
        }
    }
}
