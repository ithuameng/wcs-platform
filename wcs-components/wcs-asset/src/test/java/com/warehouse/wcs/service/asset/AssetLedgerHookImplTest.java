package com.warehouse.wcs.service.asset;

import com.warehouse.wcs.spi.AssetLedgerHook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 载具台账钩子容错单测（P4-4）。
 *
 * <p>核心约束：台账是观察者，同步失败绝不能让库位状态机/任务执行失败，
 * 也不能因为一次失败就放弃后续同步。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssetLedgerHookImplTest {

    @Mock
    private AssetService assetService;

    private AssetLedgerHookImpl hook;

    @BeforeEach
    void setUp() {
        hook = new AssetLedgerHookImpl(assetService);
    }

    @Test
    @DisplayName("正常路径：三类事件分别转调台账服务")
    void delegatesAllEvents() {
        hook.onPalletChanged("P1", "Z1", "OLD", "NEW");
        hook.onTaskOccupy("T1", "TPL-1");
        hook.onTaskFinished("T1");

        verify(assetService).applyPalletBinding("P1", "Z1", "OLD", "NEW");
        verify(assetService).occupy("T1", "TPL-1");
        verify(assetService).releaseByTask("T1");
    }

    @Test
    @DisplayName("台账异常不外抛：未建表/DB 抖动不影响主流程")
    void swallowsServiceException() {
        doThrow(new RuntimeException("table t_asset doesn't exist"))
                .when(assetService).applyPalletBinding(anyString(), anyString(), anyString(), anyString());

        assertThatCode(() -> hook.onPalletChanged("P1", "Z1", null, "TPL-1"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("首次失败后仍继续同步后续事件")
    void keepsWorkingAfterFailure() {
        doThrow(new RuntimeException("db down")).when(assetService).occupy(anyString(), anyString());

        hook.onTaskOccupy("T1", "TPL-1");
        hook.onTaskOccupy("T2", "TPL-2");

        verify(assetService, times(2)).occupy(anyString(), anyString());
    }
}
