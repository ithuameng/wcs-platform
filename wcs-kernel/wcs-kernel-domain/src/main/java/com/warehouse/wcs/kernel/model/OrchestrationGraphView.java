package com.warehouse.wcs.kernel.model;

/**
 * 策略图只读视图：领域层编译/编排只读取这些字段。
 */
public interface OrchestrationGraphView {

    String getGraphCode();

    String getStrategyName();

    String getDisplayName();

    String getDirectionCode();

    String getDescription();

    String getPayload();

    Integer getEnabled();

    Integer getVersion();
}
