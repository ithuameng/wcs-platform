package com.warehouse.simulator.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * WMS 回调配置
 * 当 TaskPlan 创建或状态变更时，向 WMS 回调接口发送通知
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "wms.callback")
public class WmsCallbackConfig {

    /** 是否启用回调通知 */
    private Boolean enabled = false;

    /** WMS 回调接口完整 URL */
    private String url;

    /** 回调超时时间（毫秒） */
    private Integer timeOut = 3000;

    // ========== 重试配置 ==========

    /** 是否启用失败重试（失败时写入 DB 记录表，由定时任务扫描重发） */
    private Boolean retryEnabled = true;

    /** 最大重试次数，超出后标记为 ABANDONED */
    private Integer maxRetries = 5;

    /**
     * 重试退避间隔（秒），逗号分隔，按重试次数索引。
     * 例如 "30,60,120,300,600" 表示第1次重试等30秒，第2次等60秒...
     * 多余次数使用最后一个值。
     */
    private String retryBackoffSec = "30,60,120,300,600";
}
