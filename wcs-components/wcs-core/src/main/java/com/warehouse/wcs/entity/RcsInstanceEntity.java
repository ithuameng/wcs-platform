package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * RCS 实例配置实体 — 映射 t_rcs_instance 表。
 *
 * <p>取代原 {@code application.yml} 的 {@code rcs.*} 与 {@code rcs.instances.*}：
 * 实例地址、接口路径、超时、选车模式、回调路径全部入库，由配置页
 * （{@code /api/rcs-config}）可视化维护。</p>
 *
 * <p>{@code instanceKey} 即路由 key：车辆品类的 {@code rcs_instance} 指向它；
 * 未指向任何实例时统一回落 {@code default} 实例。</p>
 */
@Data
@TableName("t_rcs_instance")
public class RcsInstanceEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 实例唯一键（如 default / vendor-a），即原 rcs.instances.<key> 的 key */
    private String instanceKey;

    /** 实例显示名（页面展示用） */
    private String instanceName;

    /** 适配器类型标识：legacy=内置 HTTP 老协议；后续厂商各注册自己的值 */
    private String adapter;

    /** RCS 地址主机 */
    private String ip;

    /** RCS 地址端口 */
    private Integer port;

    /** 下单接口路径（含 token 等查询串，保持与存量一致） */
    private String addOrderUrl;

    /** 取消接口路径（含 token 等查询串） */
    private String cancelOrderUrl;

    /** HTTP 超时（ms） */
    private Integer timeoutMs;

    /** 实例软开关（false=跳过真实 HTTP 下发） */
    private Boolean enabled;

    /** 该实例是否由 RCS 自主选车（true=不注入 robotId） */
    private Boolean rcsAssign;

    /** 该实例回调路径（每实例独立回调；空=按实例自动生成 /rcs/callback/{instanceKey}） */
    private String callbackPath;

    /** 该实例取卸货权限申请路径（空=按实例自动生成 /rcs/permission/{instanceKey}） */
    private String permissionPath;

    /** 回调校验令牌：非空时入站回调必须携带（Query token 或 Header X-RCS-Token）；空=不校验来源 */
    private String callbackToken;

    /** 恢复接收任务接口路径（出站，含 token 等查询串；为空表示该实例无需接收控制） */
    private String resumeUrl;

    /** 暂停接收任务接口路径（出站，含 token 等查询串；为空表示该实例无需接收控制） */
    private String pauseUrl;

    /**
     * 出站自定义请求头（每行一条 {@code key: value}；空=仅默认头）。
     *
     * <p>用于对接需要固定鉴权头/租户头的厂商 RCS，会覆盖同名默认头。</p>
     */
    private String extraHeaders;

    /** 出站 Content-Type（空=application/json;charset=UTF-8） */
    private String contentType;

    /** 入站回调来源 IP 白名单（逗号分隔，支持精确 IP 与 {@code 192.168.1.*} 前缀通配；空=不限制） */
    private String callbackIpWhitelist;

    /** 入站回调响应体定制（空=默认 {"code":0,"msg":"success"}）；支持 JSON 模板字符串 */
    private String callbackResponseBody;

    /** 备注（现场可读） */
    private String remark;

    /** 排序权重（页面列表顺序） */
    private Integer sortNo;
}
