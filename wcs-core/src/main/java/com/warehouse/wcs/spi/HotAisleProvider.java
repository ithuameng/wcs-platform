package com.warehouse.wcs.spi;

/**
 * 热力巷道权重提供方：蓄单池在通道优先级排序时，可对"热力巷道"加权以提升吞吐。
 * 由业务层（SceneRouter）实现，使蓄单池框架与具体场景路由解耦、可被任意场景复用。
 */
public interface HotAisleProvider {

    boolean isHotAisleEnabled();

    int getHotAisleBoostFactor();

    boolean isHotAisle(String aisleCode);
}
