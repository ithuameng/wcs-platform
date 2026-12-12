package com.warehouse.wcs.kernel.port;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.service.position.UnownedLockRecoverResult;
import com.warehouse.wcs.spi.PositionPort;

import java.util.List;

/**
 * 无主任务锁巡检端口：在通用库位端口之上补充巡检与恢复能力。
 */
public interface UnownedLockPort extends PositionPort {

    List<Position> findUnownedLocks();

    UnownedLockRecoverResult recoverUnownedLock(String code);
}
