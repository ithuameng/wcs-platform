package com.warehouse.wcs.kernel.model;

/**
 * 异常单只读视图：领域层通过它访问异常单，不依赖持久层实体。
 */
public interface ExceptionView {

    String getExceptionNo();

    String getTaskNo();

    Integer getStepNo();

    String getStepId();

    String getType();

    String getStatus();

    String getPositionCode();

    String getFromPosition();

    String getToPosition();

    String getDescription();
}
