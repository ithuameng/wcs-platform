package com.warehouse.wcs.callback;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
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

    @Test
    @DisplayName("首次发送失败：retryCount 置 1 并进入 PENDING（修复多容忍 1 次的问题）")
    void notifyStatus_firstFail_countsRetry() {
        config.setEnabled(true);
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper, syncExecutor());
        when(retryMapper.insert(any(WmsCallbackRetryEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, WmsCallbackRetryEntity.class).setId(1L);
            return 1;
        });
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo("T1");
        req.setStatus("DONE");

        try (MockedStatic<HttpClientUtils> ms = mockStatic(HttpClientUtils.class)) {
            ms.when(() -> HttpClientUtils.sendPost(anyString(), anyString(), anyInt()))
                    .thenThrow(new RuntimeException("conn refused"));

            svc.notifyStatus(req);

            ArgumentCaptor<LambdaUpdateWrapper<WmsCallbackRetryEntity>> cap =
                    ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
            verify(retryMapper).update(isNull(), cap.capture());
            // 首次失败已计入：retry_count=1，且进入 PENDING（而非直接 ABANDONED）
            assertThat(boundValues(cap.getValue()))
                    .contains(1, WmsCallbackRetryEntity.STATUS_PENDING);
        }
    }

    @Test
    @DisplayName("maxRetries=1：首次发送失败直接 ABANDONED，不进 PENDING 额外尝试")
    void notifyStatus_firstFail_maxRetriesOne_abandoned() {
        config.setEnabled(true);
        ReliableCallbackService svc = new ReliableCallbackService(config, retryMapper, syncExecutor());
        when(retryMapper.insert(any(WmsCallbackRetryEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, WmsCallbackRetryEntity.class).setId(1L);
            return 1;
        });
        CallbackRequest req = new CallbackRequest();
        req.setTaskNo("T1");
        req.setStatus("DONE");
        req.setMaxRetries(1);

        try (MockedStatic<HttpClientUtils> ms = mockStatic(HttpClientUtils.class)) {
            ms.when(() -> HttpClientUtils.sendPost(anyString(), anyString(), anyInt()))
                    .thenThrow(new RuntimeException("conn refused"));

            svc.notifyStatus(req);

            ArgumentCaptor<LambdaUpdateWrapper<WmsCallbackRetryEntity>> cap =
                    ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
            verify(retryMapper).update(isNull(), cap.capture());
            assertThat(boundValues(cap.getValue()))
                    .contains(WmsCallbackRetryEntity.STATUS_ABANDONED);
        }
    }

    /**
     * 反射读取 LambdaUpdateWrapper 内部 paramNameValuePairs 中绑定的参数值，
     * 用于佐证 SET 子句里实际写入的 retryCount / retryStatus（而非占位符）。
     */
    @SuppressWarnings("unchecked")
    private static java.util.Collection<Object> boundValues(LambdaUpdateWrapper<WmsCallbackRetryEntity> wrapper) {
        try {
            java.lang.reflect.Field f =
                    com.baomidou.mybatisplus.core.conditions.AbstractWrapper.class
                            .getDeclaredField("paramNameValuePairs");
            f.setAccessible(true);
            return ((java.util.Map<String, Object>) f.get(wrapper)).values();
        } catch (Exception e) {
            throw new RuntimeException("读取绑定参数失败", e);
        }
    }

    /**
     * 立即执行任务的同步执行器：让回调链路在测试线程内同步跑完，
     * 保证 HttpClientUtils 的静态 mock 生效并可同步断言 update 调用。
     */
    private static ExecutorService syncExecutor() {
        return new AbstractExecutorService() {
            @Override public void execute(Runnable command) { command.run(); }
            @Override public void shutdown() { }
            @Override public List<Runnable> shutdownNow() { return Collections.emptyList(); }
            @Override public boolean isShutdown() { return false; }
            @Override public boolean isTerminated() { return false; }
            @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
        };
    }
}
