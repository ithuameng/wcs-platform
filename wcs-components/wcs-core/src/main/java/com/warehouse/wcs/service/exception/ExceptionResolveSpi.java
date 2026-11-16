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
     * 执行处置。
     *
     * @param exception 异常单（含 taskNo / stepId / positionCode 等定位信息）
     * @param params    附加参数 JSON 或纯文本，可为 null（由具体实现解释，如指定目标库位）
     */
    void resolve(TaskExceptionEntity exception, String params);
}
