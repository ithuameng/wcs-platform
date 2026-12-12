package com.warehouse.wcs.spi;

/**
 * 预占位回滚回调：蓄单池在取消订单 / 清空池时，需要把已预占用的库位状态回滚。
 * 由业务层（PositionService）实现，使蓄单池框架与具体库位服务解耦、可被任意场景复用。
 */
public interface PositionRollback {

    /**
     * 按任务号回滚预占位库位，返回回滚的库位数。
     */
    int rollbackPositionsByTaskNo(String taskNo);
}
