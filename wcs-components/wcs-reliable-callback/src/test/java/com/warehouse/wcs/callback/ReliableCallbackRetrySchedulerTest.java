package com.warehouse.wcs.callback;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * ReliableCallbackRetryScheduler 测试：重试调度与状态决策。
 * 通过 mock 静态 HttpClientUtils 验证「成功→SUCCESS / 失败未超次→继续 / 失败超次→ABANDONED」。
 * <p>由旧版 WmsCallbackRetrySchedulerTest 迁移而来——重构后重试调度
 * 从 app 的 scheduler 下沉到本模块的 ReliableCallbackRetryScheduler。
 *
 * 注意：调度器的持久化使用 MyBatis-Plus LambdaUpdateWrapper，
 * 该 Wrapper 依赖实体的 TableInfo 缓存。纯单元测试无 Spring 上下文，需在 @BeforeAll 手动初始化。
 */
class ReliableCallbackRetrySchedulerTest {

    private WmsCallbackRetryMapper retryMapper;
    private ReliableCallbackService callbackService;
    private ReliableCallbackConfig config;
    private ReliableCallbackRetryScheduler scheduler;

    @BeforeAll
    static void initEntityTableInfo() {
        // 手动注册 WmsCallbackRetryEntity 的 TableInfo，使 LambdaUpdateWrapper 可解析列名
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(configuration, "WmsCallbackRetryEntity");
        assistant.setCurrentNamespace("com.warehouse.wcs.mapper.WmsCallbackRetryMapper");
        TableInfoHelper.initTableInfo(assistant, WmsCallbackRetryEntity.class);
    }

    @BeforeEach
    void setUp() {
        retryMapper = mock(WmsCallbackRetryMapper.class);
        callbackService = mock(ReliableCallbackService.class);
        config = new ReliableCallbackConfig();
        config.setEnabled(true);
        config.setRetryEnabled(true);
        config.setUrl("http://wms/callback");
        config.setTimeOut(3000);
        config.setMaxRetries(5);
        scheduler = new ReliableCallbackRetryScheduler(retryMapper, callbackService, config);
    }

    private WmsCallbackRetryEntity record(String status, int retryCount, int maxRetries, String payload) {
        WmsCallbackRetryEntity e = new WmsCallbackRetryEntity();
        e.setId(1L);
        e.setTaskNo("T1");
        e.setTaskStatus(status);
        e.setRetryCount(retryCount);
        e.setMaxRetries(maxRetries);
        e.setPayloadJson(payload);
        e.setRetryStatus(WmsCallbackRetryEntity.STATUS_PENDING);
        return e;
    }

    @Test
    @DisplayName("扫描：回调关闭时不查询")
    void retry_disabled_noScan() {
        config.setEnabled(false);
        scheduler.retryFailedCallbacks();
        verify(retryMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("扫描：重试开关关闭时不查询（重构后新增的独立开关）")
    void retry_retryDisabled_noScan() {
        config.setRetryEnabled(false);
        scheduler.retryFailedCallbacks();
        verify(retryMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("扫描：无待重试记录 → 不更新")
    void retry_noRecords() {
        when(retryMapper.selectList(any())).thenReturn(Collections.emptyList());
        scheduler.retryFailedCallbacks();
        verify(retryMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("重试：HTTP 成功 → 标记 SUCCESS")
    void retry_success() {
        List<WmsCallbackRetryEntity> records = Arrays.asList(record("DONE", 0, 5, "{}"));
        when(retryMapper.selectList(any())).thenReturn(records);

        try (MockedStatic<HttpClientUtils> ms = mockStatic(HttpClientUtils.class)) {
            ms.when(() -> HttpClientUtils.sendPost(anyString(), anyString(), anyInt()))
                    .thenReturn("ok");

            scheduler.retryFailedCallbacks();

            ArgumentCaptor<LambdaUpdateWrapper<WmsCallbackRetryEntity>> cap =
                    ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
            verify(retryMapper).update(isNull(), cap.capture());
            String sqlSet = cap.getValue().getSqlSet();
            // SET 子句仅含 retry_status，且绑定值为 SUCCESS
            assertThat(sqlSet).contains("retry_status");
            assertThat(sqlSet).doesNotContain("retry_count");
            assertThat(sqlSet).doesNotContain("next_retry_time");
            assertThat(boundValues(cap.getValue())).contains("SUCCESS");
        }
    }

    @Test
    @DisplayName("重试：HTTP 失败且未超次数 → 递增计数继续等待")
    void retry_continueAfterFailure() {
        List<WmsCallbackRetryEntity> records = Arrays.asList(record("DONE", 3, 5, "{}"));
        when(retryMapper.selectList(any())).thenReturn(records);
        when(callbackService.getBackoffSec(anyInt())).thenReturn(60);

        try (MockedStatic<HttpClientUtils> ms = mockStatic(HttpClientUtils.class)) {
            ms.when(() -> HttpClientUtils.sendPost(anyString(), anyString(), anyInt()))
                    .thenThrow(new RuntimeException("conn refused"));

            scheduler.retryFailedCallbacks();

            ArgumentCaptor<LambdaUpdateWrapper<WmsCallbackRetryEntity>> cap =
                    ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
            verify(retryMapper).update(isNull(), cap.capture());
            String sqlSet = cap.getValue().getSqlSet();
            // 继续：更新 retry_count / last_error / next_retry_time，但不改 retry_status
            assertThat(sqlSet).contains("retry_count");
            assertThat(sqlSet).contains("last_error");
            assertThat(sqlSet).contains("next_retry_time");
            assertThat(sqlSet).doesNotContain("retry_status");
            assertThat(boundValues(cap.getValue()))
                    .doesNotContain("SUCCESS").doesNotContain("ABANDONED");
            // 退避间隔取自 ReliableCallbackService（第 4 次重试）
            verify(callbackService).getBackoffSec(4);
        }
    }

    @Test
    @DisplayName("重试：HTTP 失败且超次数 → 标记 ABANDONED")
    void retry_abandoned() {
        List<WmsCallbackRetryEntity> records = Arrays.asList(record("DONE", 4, 5, "{}"));
        when(retryMapper.selectList(any())).thenReturn(records);

        try (MockedStatic<HttpClientUtils> ms = mockStatic(HttpClientUtils.class)) {
            ms.when(() -> HttpClientUtils.sendPost(anyString(), anyString(), anyInt()))
                    .thenThrow(new RuntimeException("conn refused"));

            scheduler.retryFailedCallbacks();

            ArgumentCaptor<LambdaUpdateWrapper<WmsCallbackRetryEntity>> cap =
                    ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
            verify(retryMapper).update(isNull(), cap.capture());
            String sqlSet = cap.getValue().getSqlSet();
            // 放弃：更新 retry_status / retry_count / last_error，但不含 next_retry_time
            assertThat(sqlSet).contains("retry_status");
            assertThat(sqlSet).contains("retry_count");
            assertThat(sqlSet).contains("last_error");
            assertThat(sqlSet).doesNotContain("next_retry_time");
            assertThat(boundValues(cap.getValue())).contains("ABANDONED");
        }
    }

    /**
     * 反射读取 LambdaUpdateWrapper 内部 paramNameValuePairs 中绑定的参数值，
     * 用于佐证 SET 子句里 retryStatus 实际写入的是 SUCCESS / ABANDONED（而非占位符）。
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
}
