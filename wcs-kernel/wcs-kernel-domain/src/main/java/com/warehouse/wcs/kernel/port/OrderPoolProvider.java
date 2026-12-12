package com.warehouse.wcs.kernel.port;

import com.warehouse.wcs.model.PooledOrder;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 蓄单池查询/操作端口：编排器与命令服务通过它访问蓄单池，不依赖池服务实现。
 */
public interface OrderPoolProvider {

    boolean contains(String taskNo);

    boolean addOrder(PooledOrder order);

    int getCurrentSize();

    int getOrchestratingSize();

    boolean cancelOrder(String taskNo);

    PooledOrder getCancelledOrder(String taskNo);

    List<Map.Entry<String, Integer>> getAisleOrderCounts();

    PooledOrder pollByAisle(String aisleCode);

    PooledOrder pollByAisleMatching(String aisleCode, Predicate<PooledOrder> matcher);

    void confirmOrchestration(String taskNo);

    void rollbackOrchestration(String taskNo);

    List<PooledOrder> getOrdersByAisle(String aisleCode);

    List<PooledOrder> getAllOrders();
}
