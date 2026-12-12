package com.warehouse.wcs.spi;

/**
 * 库位编码映射 SPI
 *
 * <p>产品化扩展点：把外部系统（WMS / RCS）的库位码、点位码转换为 WCS 内部库位码，
 * 以及反向回写。默认实现为 {@code LocationCodeMappingService}（查表 + 内存缓存）；
 * 特殊项目可另行注册实现（如前缀拼接、正则规则），注册为 Spring Bean 后
 * 由组合根注入到各边界。未命中一律返回 {@code null}，由 default 方法回退原值，
 * 保证未配置映射的项目行为与改造前完全一致。</p>
 */
public interface LocationCodeMappingProvider {

    /** 系统类型：WMS */
    String SYSTEM_WMS = "WMS";
    /** 系统类型：RCS */
    String SYSTEM_RCS = "RCS";

    /** 外部码 → 内部库位码；未命中返回 null */
    String toInternal(String systemType, String externalCode);

    /** 内部库位码 → 外部码；未命中返回 null */
    String toExternal(String systemType, String locationCode);

    /** 外部码 → 内部码，未命中原样返回（null 仍返回 null） */
    default String toInternalOrDefault(String systemType, String externalCode) {
        if (externalCode == null) {
            return null;
        }
        String mapped = toInternal(systemType, externalCode);
        return mapped == null || mapped.isEmpty() ? externalCode : mapped;
    }

    /** 内部码 → 外部码，未命中原样返回（null 仍返回 null） */
    default String toExternalOrDefault(String systemType, String locationCode) {
        if (locationCode == null) {
            return null;
        }
        String mapped = toExternal(systemType, locationCode);
        return mapped == null || mapped.isEmpty() ? locationCode : mapped;
    }
}
