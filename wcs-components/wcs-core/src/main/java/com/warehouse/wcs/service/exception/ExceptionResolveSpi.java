package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.model.ExceptionType;

/**
 * 异常处置 SPI（P2-2）。
 *
 * <p>新增处置方式 = 新增一个实现类（Spring Bean），异常中心页面自动出现该按钮，
 * 不需要改 ExceptionService、不需要改 Controller、不需要改前端。</p>
 *
 * <p>约定：{@link #resolve} 正常返回视为处置成功，抛出异常视为处置失败（异常单保持 OPEN）。</p>
 */
public interface ExceptionResolveSpi {

    /**
     * 动作标识（唯一，前端按钮以它为 key，如 resume / restore / localize）
     */
    String action();

    /**
     * 动作显示名（异常中心按钮文案）
     */
    String actionDesc();

    /**
     * 是否支持该异常类型
     */
    boolean support(ExceptionType type);

    /**
     * 是否支持该异常类型 + 步骤类型（kind）。
     *
     * <p>处置动作的可用性除了看异常类型，还要看出问题的步骤是什么种类：
     * 落位/归位等"搬运营救"类动作只对 VEHICLE_MOVE 有意义，对
     * SIGNAL_WAIT / SIGNAL_WRITE（不占车、不动货）执行只会报错或造成状态错乱。</p>
     *
     * @param type     异常类型
     * @param stepKind 步骤种类（StepKind.name()）；查不到步骤时为 null——
     *                 此时按"不支持"处理（执行也会因步骤不存在而失败）
     */
    default boolean support(ExceptionType type, String stepKind) {
        return support(type);
    }

    /**
     * 执行处置。
     *
     * @param exception 异常单（含 taskNo / stepId / positionCode 等定位信息）
     * @param params    附加参数 JSON 或纯文本，可为 null（由具体实现解释，如指定目标库位）
     */
    void resolve(TaskExceptionEntity exception, String params);
}
