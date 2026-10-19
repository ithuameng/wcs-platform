package com.warehouse.wcs.spi;

/**
 * 空架模式提供者 SPI
 *
 * <p>用于判断当前仓库是否处于"无空架"模式。
 * 在无空架模式下，整个仓库没有 HAS_RACK 中间状态，
 * 库位状态直接在 FREE ⟷ HAS_RACK_GOODS 之间转换。
 *
 * <p>由 wcs-rule-engine 的 SceneRouter 实现（基于当前场景配置的 dockStrategy 与 noRackMode）。
 */
public interface RackModeProvider {

    /**
     * 当前仓库是否处于无空架模式
     * <p>当场景配置为 NO_DOCK（无接驳位），或场景开启 noRackMode
     * （固定支架模式：接驳区支架常驻、无移动空架）时返回 true，
     * 表示仓库不需要移动空架，托盘直接绑定/解绑库位。
     */
    boolean isNoRackMode();
}