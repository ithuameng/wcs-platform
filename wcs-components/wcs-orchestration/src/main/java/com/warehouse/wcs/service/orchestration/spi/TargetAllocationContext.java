package com.warehouse.wcs.service.orchestration.spi;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;

/**
 * 出库目标位选位上下文（只读快照）。
 *
 * @param taskNo       任务号
 * @param storageCode  出库源位编码
 * @param storageAisle 源位所在巷道
 * @param storageRowNo 源位排号
 * @param direct       是否直运巷道
 * @param noRackDirect 是否无空架直运（noRackMode）
 * @param targetZone   流向规则默认目标区（规则 targetZone，未配置为 OUTBOUND_BUFFER）
 * @param targetState  目标位期望状态（直运非无架=HAS_RACK，无架直运/普通=FREE）
 */
public record TargetAllocationContext(
        String taskNo,
        String storageCode,
        String storageAisle,
        Integer storageRowNo,
        boolean direct,
        boolean noRackDirect,
        ZoneType targetZone,
        PositionState targetState) {
}
