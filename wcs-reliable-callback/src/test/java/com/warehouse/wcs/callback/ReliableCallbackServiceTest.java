package com.warehouse.wcs.callback;

import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * ReliableCallbackService 测试：退避间隔解析（纯逻辑）与回调开关。
 * <p>由旧版 WmsCallbackServiceTest 迁移而来——重构后退避/重试逻辑
 * 从 app 的 WmsCallbackService 下沉到本模块的通用框架。
 */
class ReliableCallbackServiceTest {

    private WmsCallbackRetryMapper retryMapper;
    private ReliableCallbackConfig config;

    @BeforeEach
    void setUp() {
        retryMapper = mock(WmsCallbackRetryMapper.class);
        config = new ReliableCallbackConfig();
        config.setEnabled(false);
        config.setRetryEnabled(true);
        config.setUrl("http://wms/callback");
        config.setTimeOut(3000);
        config.setMaxRetries(5);
    }

    @Test
    @DisplayName("parseBackoffSec：null/空 → 默认退避数组")
    void parseBackoffSec_default() {
        assertThat(ReliableCallbackService.parseBackoffSec(null))
                .containsExactly(30, 60, 120, 300, 600);
        assertThat(ReliableCallbackService.parseBackoffSec(""))
                .containsExactly(30, 60, 120, 300, 600);
    }

    @Test
    @DisplayName("parseBackoffSec：正常逗号分隔解析")
    void parseBackoffSec_normal() {
        assertThat(ReliableCallbackService.parseBackoffSec("10,20,30"))
                .containsExactly(10, 20, 30);
    }

    @Test
    @DisplayName("parseBackoffSec：含非法值 → 回退默认")
    void parseBackoffSec_invalid() {
        assertThat(ReliableCallbackService.parseBackoffSec("a,10"))
                .containsExactly(30, 60, 120, 300, 600);
    }

    @Test
    @DisplayName("getBackoffSec：索引边界与超出取最后")
    void getBackoffSec_bounds() {
        config.setRetryBackoffSec("5,10,15");
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper);
        assertThat(svc.getBackoffSec(0)).isEqualTo(5);
        assertThat(svc.getBackoffSec(1)).isEqualTo(10);
        assertThat(svc.getBackoffSec(2)).isEqualTo(15);
        assertThat(svc.getBackoffSec(100)).isEqualTo(15);
    }

    @Test
    @DisplayName("构造器：将 retryBackoffSec 解析为退避数组")
    void constructor_parsesBackoff() {
        config.setRetryBackoffSec("1,2,3,4,5");
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper);
        assertThat(svc.getBackoffSec(4)).isEqualTo(5);
    }

    @Test
    @DisplayName("notifyStatus：回调关闭时不发送、不写库")
    void notifyStatus_disabled() {
        config.setEnabled(false);
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper);
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo("T1");
        req.setStatus("CREATED");

        svc.notifyStatus(req);

        verify(retryMapper, never()).insert(any(WmsCallbackRetryEntity.class));
    }

    @Test
    @DisplayName("notifyStatus：URL 未配置时跳过、不写库（新增用例）")
    void notifyStatus_noUrl() {
        config.setEnabled(true);
        config.setUrl("");
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper);
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo("T1");
        req.setStatus("CREATED");

        svc.notifyStatus(req);

        verify(retryMapper, never()).insert(any(WmsCallbackRetryEntity.class));
    }

    @Test
    @DisplayName("notifyStatus：(taskNo,status) 幂等冲突 → 静默跳过不抛异常（新增用例）")
    void notifyStatus_idempotent() {
        config.setEnabled(true);
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper);
        when(retryMapper.insert(any(WmsCallbackRetryEntity.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("dup (task_no,task_status)"));
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo("T1");
        req.setStatus("DONE");

        // 不应向上抛出 DuplicateKeyException
        svc.notifyStatus(req);

        verify(retryMapper).insert(any(WmsCallbackRetryEntity.class));
    }
}
