package com.warehouse.wcs.spi;

import lombok.Builder;
import lombok.Getter;

/**
 * 单个 RCS 实例描述符（多 RCS / 多厂商支持）。
 *
 * <p>一个实例 = 一套独立的 RCS 系统（含自己的地址、协议、选车模式、回调路径）。
 * 车辆品类通过 {@code rcs.vehicle-classes.<CLASS>.rcs-instance} 指向某个实例；
 * 未配置映射时统一走 {@code default} 实例（= 存量单厂商配置，行为逐比特不变）。</p>
 *
 * <p>不可变对象，由组合根在启动时构建，运行期只读。</p>
 */
@Getter
@Builder
public class RcsInstance {

    /** 实例唯一键，如 {@code default} / {@code vendor-a} */
    private final String key;

    /**
     * 适配器类型标识 = AGV 驱动分发键（大小写不敏感，空值视为 {@code legacy}）。
     *
     * <p>{@code legacy}=内置 HTTP 老协议；厂商驱动通过 {@code AgvDriver#adapter()} 注册自己的值，
     * 本字段填哪个标识，任务就交给哪个驱动下发（未注册时回落 {@code legacy} 并记错误日志）。</p>
     */
    private final String adapter;

    /** RCS 地址主机 */
    private final String ip;

    /** RCS 地址端口 */
    private final Integer port;

    /** 下单接口路径（含 token 等查询串，保持与存量一致） */
    private final String addOrderUrl;

    /** 取消接口路径（含 token 等查询串） */
    private final String cancelOrderUrl;

    /** HTTP 超时（ms） */
    private final Integer timeOutMs;

    /** 实例运行时软开关（false=跳过真实 HTTP 下发） */
    private final boolean enabled;

    /** 该实例是否由 RCS 自主选车（true=不注入 robotId，由 RCS 凭 robotTags 调度） */
    private final boolean rcsAssign;

    /** 该实例的回调路径（每实例独立回调） */
    private final String callbackPath;

    /** 该实例的取卸货权限申请路径（每实例独立） */
    private final String permissionPath;

    /**
     * 回调校验令牌：非空时入站回调必须携带匹配值（Query {@code token} 或 Header
     * {@code X-RCS-Token}）；为空表示不校验来源（兼容存量现场）。
     */
    private final String callbackToken;

    /** 恢复接收任务接口路径（出站，含 token 等查询串；为空表示该实例无需接收控制） */
    private final String resumeUrl;

    /** 暂停接收任务接口路径（出站，含 token 等查询串；为空表示该实例无需接收控制） */
    private final String pauseUrl;

    /** 出站自定义请求头（每行一条 {@code key: value}；空=仅默认头） */
    private final String extraHeaders;

    /** 出站 Content-Type（空=application/json;charset=UTF-8） */
    private final String contentType;

    /** 入站回调来源 IP 白名单（逗号分隔，支持精确 IP 与前缀通配；空=不限制） */
    private final String callbackIpWhitelist;

    /** 入站回调响应体定制（空=默认 {"code":0,"msg":"success"}） */
    private final String callbackResponseBody;
}
