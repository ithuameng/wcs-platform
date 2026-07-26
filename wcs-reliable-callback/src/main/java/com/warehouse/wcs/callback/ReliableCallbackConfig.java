package com.warehouse.wcs.callback;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 可靠回调（出站通知）配置
 *
 * 框架只关心「往哪个 URL 发什么报文、失败怎么退避重试」，不绑定任何业务语义，
 * 因此可被 WMS 回写、支付通知、第三方 Webhook 等任意场景复用。
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "wms.callback")
public class ReliableCallbackConfig {

    /** 是否启用回调通知 */
    private Boolean enabled = false;

    /** 回调接口完整 URL */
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
     * 例如 "30,60,120,300,600" 表示第 1 次重试等 30 秒，第 2 次等 60 秒...
     * 多余次数使用最后一个值。
     */
    private String retryBackoffSec = "30,60,120,300,600";
}
