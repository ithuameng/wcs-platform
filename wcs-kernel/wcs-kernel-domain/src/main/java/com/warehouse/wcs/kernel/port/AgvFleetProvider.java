package com.warehouse.wcs.kernel.port;

import java.util.List;
import java.util.Map;

/**
 * AGV 车队分组端口：队列按品类获取启用的 AGV ID 列表。
 */
public interface AgvFleetProvider {

    Map<String, List<String>> getFleetByClass();
}
