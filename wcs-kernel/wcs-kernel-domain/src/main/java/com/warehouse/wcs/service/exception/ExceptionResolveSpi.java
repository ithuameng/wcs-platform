package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.kernel.model.ExceptionView;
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

    String action();

    String actionDesc();

    boolean support(ExceptionType type);

    default boolean support(ExceptionType type, String stepKind) {
        return support(type);
    }

    void resolve(ExceptionView exception, String params);
}
