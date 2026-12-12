package com.warehouse.wcs.spi;

/**
 * 方向字典的持久化无关视图。
 *
 * <p>由数据库实体或宿主配置实现，方向注册表只依赖该接口。
 */
public interface DirectionDefinition {

    String getCode();

    String getDisplayName();

    Boolean getEnabled();

    Boolean getUserCreatable();

    Boolean getApiCreatable();

    Boolean getAutoResolvable();

    Boolean getWmsResolvable();

    Boolean getRequiresTargetCode();

    Boolean getSupportsAutoTarget();

    String getAisleSource();

    Boolean getSupportsDirectAisle();

    Integer getResolveOrder();

    String getDescription();
}
