package com.warehouse.wcs.spi;

/**
 * 载具台账钩子 SPI（P4-4）。
 *
 * <p>背景：库位↔载具（托盘/货架）的绑定关系真相源是 {@code Position.palletCode}，
 * 由 {@code PositionService.setPalletCode} 单点写入。台账（t_asset）需要跟着这份真相走，
 * 但 resource-lock 不该反向依赖台账模块，因此用本 SPI 反向回调：</p>
 *
 * <pre>
 *   PositionService ──(可选注入)──&gt; AssetLedgerHook ←──实现── wcs-asset.AssetLedgerHookImpl
 * </pre>
 *
 * <p>未装配实现（未引入 wcs-asset 或关闭 wcs.asset.enabled）时静默降级，
 * 不影响任何现有业务逻辑。</p>
 */
public interface AssetLedgerHook {

    /**
     * 某库位上的载具码发生变化（绑定 / 解绑 / 转移到别处都会触发）。
     *
     * @param positionCode   发生变化的库位
     * @param zoneCode       该库位所属区域编码（台账按区域统计用，可为 null）
     * @param oldPalletCode  变化前的载具码（可能为 null）
     * @param newPalletCode  变化后的载具码（可能为 null，表示该库位已无载具）
     */
    default void onPalletChanged(String positionCode, String zoneCode,
                                 String oldPalletCode, String newPalletCode) {
    }

    /**
     * 载具被任务占用（取货完成，载具随车在途）。
     *
     * @param taskNo     任务号
     * @param palletCode 载具码（可为空，调用方无法确定载具时不上报）
     */
    default void onTaskOccupy(String taskNo, String palletCode) {
    }

    /**
     * 任务结束（完成/取消），释放该任务占用的载具。
     *
     * @param taskNo 任务号
     */
    default void onTaskFinished(String taskNo) {
    }
}
