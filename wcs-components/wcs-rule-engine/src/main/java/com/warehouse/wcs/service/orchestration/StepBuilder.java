package com.warehouse.wcs.service.orchestration;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.constant.CommonConst;
import com.warehouse.wcs.dto.RcsTaskDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
import com.warehouse.wcs.spi.RobotTagResolver;
import com.warehouse.wcs.utils.SnowflakeIdGenerator;

/**
 * 步骤构建工具类
 * <p>
 * 提供 buildStep / validateZone 等公共方法，
 * 供所有编排策略（入库/出库/跨区等）复用。
 */
public final class StepBuilder {

    /** robotTag 解析器（S1 品类配置化）：由组合根装配 VehicleClassRegistry；未注册时回退存量硬编码 */
    private static volatile RobotTagResolver robotTagResolver;

    /** 编码映射解析器：由组合根装配 LocationMappingWiring；未注册时点位码原样下发 */
    private static volatile LocationCodeMappingProvider locationCodeMappingProvider;

    private StepBuilder() {
        // 工具类，禁止实例化
    }

    /** 启动时由 wcs-app 组合根调用（见 RobotTagWiring） */
    public static void setRobotTagResolver(RobotTagResolver resolver) {
        robotTagResolver = resolver;
    }

    /** 启动时由 wcs-app 组合根调用（见 LocationMappingWiring） */
    public static void setLocationCodeMappingProvider(LocationCodeMappingProvider provider) {
        locationCodeMappingProvider = provider;
    }

    /** 内部库位码 → RCS 点位码；未配置映射时原样返回 */
    private static String toRcsCode(String locationCode) {
        LocationCodeMappingProvider provider = locationCodeMappingProvider;
        return provider != null ? provider.toExternalOrDefault(LocationCodeMappingProvider.SYSTEM_RCS, locationCode)
                : locationCode;
    }

    /**
     * 解析 robotTag：优先注册表（rcs.vehicle-classes 配置），未注册/未命中回退存量硬编码
     * （LATENT→"2"，其余→"1"，与改造前三元表达式行为一致）。
     */
    private static String resolveRobotTag(String vehicleClass) {
        RobotTagResolver resolver = robotTagResolver;
        if (resolver != null) {
            String tag = resolver.robotTag(vehicleClass);
            if (tag != null) {
                return tag;
            }
        }
        return StepType.LATENT.name().equals(vehicleClass)
                ? CommonConst.ROBOT_TAG.LATENT : CommonConst.ROBOT_TAG.CARRY;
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
        return buildStep(ps, stepId, taskNo, stepNo, type, from, to,
                expectFrom, expectTo, afterFrom, afterTo,
                requestData, storageAisleCode, false);
    }

    /** 构建步骤；LIFO 倒库链可显式允许 STORAGE 区出现 HAS_RACK。 */
    public static TaskStep buildStep(PositionService ps, String stepId,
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

    /** @deprecated 语义收窄为车辆品类，新代码用 {@link #buildRequestData(String, String, String, String)} */
    @Deprecated
    public static String buildRequestData(String stepId, StepType type, String from, String to) {
        return buildRequestData(stepId, type.name(), from, to, null, null);
    }

    /** @deprecated 语义收窄为车辆品类，新代码用 {@link #buildRequestData(String, String, String, String, Integer)} */
    @Deprecated
    public static String buildRequestData(String stepId, StepType type, String from, String to, Integer maxHeight) {
        return buildRequestData(stepId, type.name(), from, to, maxHeight, null);
    }

    /** @deprecated 语义收窄为车辆品类，新代码用 {@link #buildRequestData(String, String, String, String, Integer, String)} */
    @Deprecated
    public static String buildRequestData(String stepId, StepType type, String from, String to,
                                          Integer maxHeight, String robotId) {
        return buildRequestData(stepId, type.name(), from, to, maxHeight, robotId);
    }

    /** @see #buildRequestData(String, String, String, String, Integer, String) */
    public static String buildRequestData(String stepId, String vehicleClass, String from, String to) {
        return buildRequestData(stepId, vehicleClass, from, to, null, null);
    }

    /** @see #buildRequestData(String, String, String, String, Integer, String) */
    public static String buildRequestData(String stepId, String vehicleClass, String from, String to, Integer maxHeight) {
        return buildRequestData(stepId, vehicleClass, from, to, maxHeight, null);
    }

    /**
     * 构建 AGV 下发请求参数（JSON），支持指定车辆场景（S1 起按车辆品类 String 解析 robotTags）。
     * <p>
     * robotId 非空时（指定车任务）：请求体写入 robotId 供 RCS 精确派发，
     * <b>不填 robotTags</b>（robotTags 仅用于 RCS 自主选车，与指定车语义冲突）；
     * robotId 为空时按车辆品类填写 robotTags（经 VehicleClassRegistry 配置解析，
     * 未配置时回退 LATENT→"2"、其余→"1" 的存量映射）。
     *
     * @param robotId 指定执行车辆 ID，为空则交由 RCS 按 robotTags 自主选车
     */
    public static String buildRequestData(String stepId, String vehicleClass, String from, String to,
                                          Integer maxHeight, String robotId) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(CommonConst.RCS_TYPE.TRANSPORT);
        rcsTaskDto.setSourceCode(toRcsCode(from));
        rcsTaskDto.setTargetCode(toRcsCode(to));
        if (robotId != null && !robotId.isEmpty()) {
            // 指定车：只写 robotId，不填 robotTags
            rcsTaskDto.setRobotId(robotId);
        } else {
            rcsTaskDto.setRobotTags(resolveRobotTag(vehicleClass));
        }
        if (maxHeight != null) {
            rcsTaskDto.setShelfHeightUpperLimit(maxHeight);
        }
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /**
     * 构建原语类任务（MOVE 移动 / LOAD 取货 / UNLOAD 卸货，见 {@link CommonConst.RCS_TYPE}）的
     * RCS 请求体（JSON）。
     *
     * <p>与运输任务（TRANSPORT）的区别：</p>
     * <ul>
     *   <li><b>不下发 sourceCode</b>：原语动作由车辆在当前位置/目标点直接执行，
     *       RCS 不需要起点点位；</li>
     *   <li><b>必须指定 robotId</b>：原语动作对车辆有明确要求（空车移动 / 到位取货 /
     *       车上卸货），不走 robotTags 自主选车，请求体只写 robotId、不填 robotTags；</li>
     *   <li>不写 shelfHeightUpperLimit（原语动作不涉及货架搬运高度约束）。</li>
     * </ul>
     *
     * @param rcsType    RCS 原语类型（CommonConst.RCS_TYPE.MOVE / LOAD / UNLOAD）
     * @param targetCode 目标点位编码（移动目的地 / 取货位 / 卸货位）
     * @param robotId    指定执行车辆 ID（必填，调用方负责校验）
     */
    public static String buildPrimitiveRequestData(String stepId, String rcsType,
                                                   String targetCode, String robotId) {
        RcsTaskDto rcsTaskDto = new RcsTaskDto();
        rcsTaskDto.setBatchNumber(stepId);
        rcsTaskDto.setType(rcsType);
        rcsTaskDto.setTargetCode(toRcsCode(targetCode));
        // 原语任务必填 robotId：不填 robotTags（与指定车语义一致，RCS 精确派发）
        rcsTaskDto.setRobotId(robotId);
        return JSONUtil.toJsonStr(rcsTaskDto);
    }

    /**
     * 构建固定式设备搬运（DEVICE_MOVE）的下发请求体（JSON）。
     *
     * <p>与 AGV 运输任务同构：{@code batchNumber=stepId} 作为异步回调的关联键
     * （驱动侧 {@code buildDispatchRequest} 负责映射到厂商字段，{@code parseCallback} 反向映射回来），
     * {@code type} 为动作编码（MOVE/PICK/PUT 等，协议无关），
     * {@code sourceCode}/{@code targetCode} 为内部库位码经 RCS 编码映射后的点位码。</p>
     *
     * <p>不含 robotId / robotTags —— 设备搬运无需选车，交给固定式设备执行。</p>
     *
     * @param stepId  步骤 ID（= batchNumber，回调关联键）
     * @param command 动作编码（写入 type 字段）
     * @param from    起点库位码（可空）
     * @param to      目标库位码（可空）
     */
    public static String buildDeviceRequestData(String stepId, String command, String from, String to) {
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

    /**
     * 校验位置的目标状态是否允许在当前位置的区域内
     */
    public static void validateZone(PositionService ps, String code, PositionState state,
                                    int stepNo, String field) {
        validateZone(ps, code, state, stepNo, field, false);
    }

    /** 校验状态在区域内是否合法；LIFO 倒库链可显式允许 STORAGE 区的 HAS_RACK。 */
    public static void validateZone(PositionService ps, String code, PositionState state,
                                    int stepNo, String field, boolean allowLifoStorageRack) {
        if (state == null) return;
        Position pos = ps.getPosition(code);
        if (pos != null && !PositionState.isValidForZone(
                state, pos.getZoneType(), allowLifoStorageRack)) {
            throw new IllegalStateException(String.format(
                    "编排错误: %s(%s) 区域不允许 %s=%s (步骤 #%d)",
                    code, pos.getZoneCode(), field, state.getDesc(), stepNo));
        }
    }
}
