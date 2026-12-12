package com.warehouse.wcs.spi;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 库位读写端口。
 *
 * <p>领域层只依赖该接口；持久化、缓存、锁语义由适配器实现。
 */
public interface PositionPort {

    Position getPosition(String code);

    Map<String, Position> getAllPositions();

    List<Position> findAllByZoneAndState(ZoneType zone, PositionState state);

    String getAisleCode(String positionCode);

    List<String> getAllAisleCodes();

    Position findAndLock(ZoneType zone, PositionState state, String taskId);

    Position findAndLock(ZoneType zone, PositionState state, String taskId, String aisleCode);

    Position findAndLockExcluding(ZoneType zone, PositionState state, String taskId, Set<String> excludes);

    Position findAndLockExcluding(ZoneType zone, PositionState state, String taskId,
                                  Set<String> excludes, String aisleCode);

    Position findAndLockByAisleAndRow(ZoneType zone, PositionState state, String taskId,
                                      String aisleCode, Integer rowNo, Set<String> excludes);

    Position findAndLockByAisleAndRow(ZoneType zone, PositionState state, String taskId,
                                      String aisleCode, Integer rowNo);

    Position findAndLockExactRow(ZoneType zone, PositionState state, String taskId,
                                 String aisleCode, Integer rowNo, Set<String> excludes);

    Position findAndLockExactRow(ZoneType zone, PositionState state, String taskId,
                                 String aisleCode, Integer rowNo);

    Position findAndLockInDesignatedCodes(ZoneType zone, PositionState state,
                                          String taskId, Set<String> designatedCodes);

    Position findAndLockInNearestAisle(ZoneType zone, PositionState state,
                                       String targetAisle, String taskId, Set<String> excludes);

    Position findAndLockInNearestAisle(ZoneType zone, PositionState state,
                                       String targetAisle, String taskId);

    Position findAndLockByCodeAscending(ZoneType zone, PositionState state,
                                        String taskId, Set<String> excludes);

    Position findAndLockByCodeDescending(ZoneType zone, PositionState state,
                                         String taskId, Set<String> excludes);

    int countByZoneAndState(ZoneType zone, PositionState state);

    int countLockedByZoneAndState(ZoneType zone, PositionState state);

    boolean lockPosition(String code, PositionState expectedState, String taskId);

    boolean unlockPosition(String code, PositionState newState, String taskId);

    boolean unlockPosition(String code, PositionState newState, String taskId, boolean allowLifoStorageRack);

    boolean updatePreLockState(String code, PositionState newPreLockState, String taskId);

    boolean updatePreLockState(String code, PositionState newPreLockState, String taskId,
                               boolean allowLifoStorageRack);

    boolean updateState(String code, PositionState newState);

    boolean updateState(String code, PositionState newState, boolean allowLifoStorageRack);

    void setPalletCode(String positionCode, String palletCode);

    int rollbackPositionsByTaskNo(String taskNo);

    int rollbackPositionsByTaskNo(String taskNo, boolean allowLifoStorageRack);

    int rollbackPositionsByTaskNoKeep(String taskNo, String keepCode);
}
