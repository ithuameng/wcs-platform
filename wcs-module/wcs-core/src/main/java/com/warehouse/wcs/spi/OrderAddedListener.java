package com.warehouse.wcs.spi;

import com.warehouse.wcs.model.PooledOrder;

/**
 * 蓄单池订单入池监听器
 * <p>
 * 当新订单加入蓄单池时回调，用于通知编排器：
 * 如果新订单属于当前正在处理的巷道，则触发继续编排。
 */
public interface OrderAddedListener {

    /**
     * 新订单入池通知
     *
     * @param order 刚入池的订单
     */
    void onOrderAdded(PooledOrder order);
}
