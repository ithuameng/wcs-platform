package com.warehouse.wcs.service.asset;

import com.warehouse.wcs.spi.AssetLedgerHook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 载具台账钩子实现（P4-4）。
 *
 * <p>三条原则：</p>
 * <ol>
 *   <li><b>绝不抛异常</b>：台账是"观察者"，任何同步失败都不能让库位状态机或任务执行失败；</li>
 *   <li><b>幂等</b>：重复上报不产生重复行（{@code asset_code} 唯一 + 先查后写）；</li>
 *   <li><b>可关闭</b>：{@code wcs.asset.enabled=false} 时本 Bean 不装配，kernel 侧自动降级。</li>
 * </ol>
 */
@Component
@ConditionalOnProperty(name = "wcs.asset.enabled", havingValue = "true", matchIfMissing = true)
public class AssetLedgerHookImpl implements AssetLedgerHook {

    private static final Logger log = LoggerFactory.getLogger(AssetLedgerHookImpl.class);

    private final AssetService assetService;

    /** 只把第一次失败打成 warn，避免未建表时刷屏 */
    private final AtomicBoolean warned = new AtomicBoolean(false);

    public AssetLedgerHookImpl(AssetService assetService) {
        this.assetService = assetService;
    }

    @Override
    public void onPalletChanged(String positionCode, String zoneCode,
                                String oldPalletCode, String newPalletCode) {
        guard("库位绑定变更", () -> assetService.applyPalletBinding(
                positionCode, zoneCode, oldPalletCode, newPalletCode));
    }

    @Override
    public void onTaskOccupy(String taskNo, String palletCode) {
        guard("任务占用", () -> assetService.occupy(taskNo, palletCode));
    }

    @Override
    public void onTaskFinished(String taskNo) {
        guard("任务释放", () -> assetService.releaseByTask(taskNo));
    }

    private void guard(String scene, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            if (warned.compareAndSet(false, true)) {
                log.warn("[载具台账] {} 同步失败（后续同类错误降为 debug；请确认已执行 scripts/sql/upgrade-asset.sql）: {}",
                        scene, e.toString(), e);
            } else {
                log.debug("[载具台账] {} 同步失败: {}", scene, e.getMessage());
            }
        }
    }
}
