package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.config.WmsCallbackConfig;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.model.TaskPlan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * WmsCallbackService 测试（缺口 C 一部分）：退避间隔解析（纯逻辑）与回调开关。
 */
class WmsCallbackServiceTest {

    private WmsCallbackRetryMapper retryMapper;
    private WmsCallbackConfig config;

    @BeforeEach
    void setUp() {
        retryMapper = mock(WmsCallbackRetryMapper.class);
        config = new WmsCallbackConfig();
        config.setEnabled(false);
        config.setRetryEnabled(true);
        config.setUrl("http://wms/callback");
        config.setTimeOut(3000);
        config.setMaxRetries(5);
    }

    @Test
    @DisplayName("parseBackoffSec：null/空 → 默认退避数组")
    void parseBackoffSec_default() {
        assertThat(WmsCallbackService.parseBackoffSec(null))
                .containsExactly(30, 60, 120, 300, 600);
        assertThat(WmsCallbackService.parseBackoffSec(""))
                .containsExactly(30, 60, 120, 300, 600);
    }

    @Test
    @DisplayName("parseBackoffSec：正常逗号分隔解析")
    void parseBackoffSec_normal() {
        assertThat(WmsCallbackService.parseBackoffSec("10,20,30"))
                .containsExactly(10, 20, 30);
    }

    @Test
    @DisplayName("parseBackoffSec：含非法值 → 回退默认")
    void parseBackoffSec_invalid() {
        assertThat(WmsCallbackService.parseBackoffSec("a,10"))
                .containsExactly(30, 60, 120, 300, 600);
    }

    @Test
    @DisplayName("getBackoffSec：索引边界与超出取最后")
    void getBackoffSec_bounds() {
        config.setRetryBackoffSec("5,10,15");
        WmsCallbackService svc = new WmsCallbackService(config, retryMapper);
        assertThat(svc.getBackoffSec(0)).isEqualTo(5);
        assertThat(svc.getBackoffSec(1)).isEqualTo(10);
        assertThat(svc.getBackoffSec(2)).isEqualTo(15);
        assertThat(svc.getBackoffSec(100)).isEqualTo(15);
    }

    @Test
    @DisplayName("构造器：将 retryBackoffSec 解析为退避数组")
    void constructor_parsesBackoff() {
        config.setRetryBackoffSec("1,2,3,4,5");
        WmsCallbackService svc = new WmsCallbackService(config, retryMapper);
        assertThat(svc.getBackoffSec(4)).isEqualTo(5);
    }

    @Test
    @DisplayName("notifyStatus：回调关闭时不发送、不写库")
    void notifyStatus_disabled() {
        config.setEnabled(false);
        WmsCallbackService svc = new WmsCallbackService(config, retryMapper);
        TaskPlan plan = new TaskPlan("T1");

        svc.notifyStatus(plan, "CREATED");

        verify(retryMapper, never()).insert(any());
    }
}
