package com.warehouse.wcs.kernel.port;

import com.warehouse.wcs.model.LocationLock;

import java.util.List;

/**
 * 业务锁查询端口：派单门禁读取锁状态，不依赖锁服务实现。
 */
public interface LocationLockProvider {

    boolean hasLock(String locationCode);

    String summary(String locationCode);

    List<LocationLock> listByLocation(String locationCode);
}
