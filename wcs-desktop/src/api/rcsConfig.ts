import http, { unwrap } from "./http";

/**
 * RCS 配置 API（实例 + 车辆品类）。
 *
 * 后端：`RcsConfigController`，路径前缀 `/api/rcs-config`（http 的 baseURL 已含 /api）。
 * 配置权威在数据库；保存/删除写库后后端会自动重载到内存**即时生效**（无需重启），
 * `reloadRcsConfig()` 用于手动兜底重载；全局总闸 `setRcsGlobalEnabled()` 热切换并持久化。
 */

/** RCS 实例配置（页面表单口径，与 t_rcs_instance 一一对应） */
export interface RcsInstanceConfig {
  id?: number | null;
  /** 实例唯一键（路由 key），default 为兜底实例 */
  instanceKey: string;
  instanceName?: string | null;
  /** 适配器类型：legacy=内置 HTTP 老协议 */
  adapter?: string | null;
  ip?: string | null;
  port?: number | null;
  addOrderUrl?: string | null;
  cancelOrderUrl?: string | null;
  timeoutMs?: number | null;
  /** 实例软开关 */
  enabled?: boolean | null;
  /** 选车模式：true=RCS 自主选车（不注入 robotId） */
  rcsAssign?: boolean | null;
  callbackPath?: string | null;
  /** 取卸货权限申请路径；留空=按实例自动生成 `/rcs/permission/{instanceKey}` */
  permissionPath?: string | null;
  /** 回调校验令牌：留空=不校验来源（兼容存量）；非空=入站回调必须携带 */
  callbackToken?: string | null;
  /** 恢复接收任务接口路径（出站）；留空表示该实例无需接收控制 */
  resumeUrl?: string | null;
  /** 暂停接收任务接口路径（出站）；留空表示该实例无需接收控制 */
  pauseUrl?: string | null;
  /** 出站自定义请求头（每行 `key: value`）；留空=仅默认头 */
  extraHeaders?: string | null;
  /** 出站 Content-Type；留空=application/json;charset=UTF-8 */
  contentType?: string | null;
  /** 入站回调来源 IP 白名单（逗号分隔，支持 `192.168.1.*` 前缀通配）；留空=不限制 */
  callbackIpWhitelist?: string | null;
  /** 入站回调响应体定制（支持 `{code}` / `{msg}` 占位符）；留空=默认 {"code":0,"msg":"success"} */
  callbackResponseBody?: string | null;
  remark?: string | null;
  sortNo?: number | null;
}

/** 运行期实例（/overview.instances 与 /runtime-instances 返回的 RcsInstance SPI 形态） */
export interface RcsRuntimeInstance {
  key: string;
  adapter?: string;
  ip?: string;
  port?: number;
  enabled?: boolean;
  rcsAssign?: boolean;
  callbackPath?: string;
  /** 取卸货权限申请路径（运行期生效值） */
  permissionPath?: string;
  /** 回调校验令牌（页面不回显，仅用于「是否已开启校验」的判断） */
  callbackToken?: string;
  resumeUrl?: string;
  pauseUrl?: string;
}

/** 车辆品类配置（页面表单口径，与 t_rcs_vehicle_class 一一对应） */
export interface RcsVehicleClassConfig {
  id?: number | null;
  classCode: string;
  className?: string | null;
  robotTag?: string | null;
  enabled?: boolean | null;
  areaLimit?: string | null;
  /** 所属 RCS 实例 key；空=default */
  rcsInstance?: string | null;
  remark?: string | null;
  sortNo?: number | null;
}

/** 品类 → 实例 的运行期解析结果 */
export interface RcsRoutingItem {
  classCode: string;
  className?: string | null;
  enabled: boolean;
  robotTag?: string | null;
  configuredInstance?: string | null;
  resolvedInstance?: string | null;
  resolvedAssign?: boolean;
  resolvedEnabled?: boolean;
}

/** AGV 车队配置（与 t_agv_fleet 一一对应） */
export interface AgvFleetItem {
  id?: number | null;
  /** AGV 唯一编号 */
  agvId: string;
  /** 车辆品类（大写） */
  vehicleClass: string;
  agvName?: string | null;
  enabled?: boolean | null;
  sortNo?: number | null;
  remark?: string | null;
}

/** 适配器在某个多厂商扩展点上的覆写情况（能力矩阵的一格） */
export interface RcsAdapterCapability {
  /** 扩展点方法名（如 buildDispatchRequest） */
  key: string;
  /** 中文短名（如 出站报文组装） */
  label: string;
  /** 分组标题（出站报文 / 入站解析 / 多实例透传 / 补充动作），同组在表头合并 */
  group: string;
  /** 风险等级：HIGH=厂商语义必然不同；MID=默认空操作会「假成功」；LOW=默认委托属正常 */
  risk: "HIGH" | "MID" | "LOW" | string;
  /** 继承默认实现会导致什么后果 */
  hint: string;
  /** 该适配器是否自行实现了该扩展点 */
  overridden: boolean;
}

/** 已注册的 AGV 驱动适配器（协议标识 → 实现类），由后端 RcsDriverDispatcher 提供 */
export interface RcsAdapterInfo {
  /** 协议标识，与实例表单的 adapter 字段对应 */
  adapter: string;
  /** 实现类简名 */
  driver: string;
  /** 是否内置 legacy 协议 */
  builtin?: boolean;
  /** 该驱动当前是否启用（受 rcs.enabled 等总闸影响） */
  enabled?: boolean;
  /** 多厂商扩展点覆写矩阵（反射扫描 AgvDriver 默认方法得出）；旧版后端不返回 */
  capabilities?: RcsAdapterCapability[];
  /** 非内置适配器「高风险且未覆写」的方法名清单：会静默套用 legacy 内置语义 */
  silentLegacyRisks?: string[];
}

/** 实例的入站地址（回调 / 权限申请共用）：path 为相对路径，url 为后端按当前 host 拼出的完整地址 */
export interface RcsCallbackUrl {
  path: string;
  url: string | null;
}

export interface RcsOverview {
  globalEnabled: boolean;
  instances: RcsRuntimeInstance[];
  instanceKeys: string[];
  /** 实例 key → 回调地址（页面展示与一键复制） */
  callbackUrls?: Record<string, RcsCallbackUrl>;
  /** 实例 key → 取卸货权限申请地址（页面展示与一键复制） */
  permissionUrls?: Record<string, RcsCallbackUrl>;
  vehicleClasses: RcsVehicleClassConfig[];
  routing: RcsRoutingItem[];
  /** 当前运行环境已注册的适配器 */
  adapters?: RcsAdapterInfo[];
}

export interface RcsOpResult {
  success: boolean;
  message?: string;
  data?: any;
}

// ===== 总览 =====
export function getRcsOverview(): Promise<RcsOverview> {
  return http.get("/rcs-config/overview").then(unwrap) as Promise<RcsOverview>;
}

// ===== RCS 实例 =====
export function listRcsInstances(): Promise<RcsInstanceConfig[]> {
  return http.get("/rcs-config/instances").then(unwrap) as Promise<RcsInstanceConfig[]>;
}

export function saveRcsInstance(form: RcsInstanceConfig): Promise<RcsOpResult> {
  return http.post("/rcs-config/instances/save", form).then((r) => r.data);
}

export function deleteRcsInstance(instanceKey: string): Promise<RcsOpResult> {
  return http.post(`/rcs-config/instances/delete/${encodeURIComponent(instanceKey)}`).then((r) => r.data);
}

/**
 * TCP 探活（只测端口可达性，不发业务请求）。
 *
 * 两种用法：① 传表单（含 `ip`/`port`）测抽屉里正在编辑的草稿地址；
 * ② 只传 `{ instanceKey }` 测已保存实例的地址（列表内一键探活）。
 */
export function testRcsInstance(form: Partial<RcsInstanceConfig>): Promise<RcsOpResult> {
  return http.post("/rcs-config/instances/test", form).then((r) => r.data);
}

// ===== 适配器 =====
/** 当前运行环境已注册的 AGV 驱动适配器（新增厂商驱动后自动出现，无需改前端） */
export function listRcsAdapters(): Promise<RcsAdapterInfo[]> {
  return http.get("/rcs-config/adapters").then(unwrap) as Promise<RcsAdapterInfo[]>;
}

// ===== 车辆品类 =====
export function listVehicleClasses(): Promise<RcsVehicleClassConfig[]> {
  return http.get("/rcs-config/vehicle-classes").then(unwrap) as Promise<RcsVehicleClassConfig[]>;
}

export function saveVehicleClass(form: RcsVehicleClassConfig): Promise<RcsOpResult> {
  return http.post("/rcs-config/vehicle-classes/save", form).then((r) => r.data);
}

export function deleteVehicleClass(classCode: string): Promise<RcsOpResult> {
  return http.post(`/rcs-config/vehicle-classes/delete/${encodeURIComponent(classCode)}`).then((r) => r.data);
}

// ===== AGV 车队 =====
export function listAgvFleet(): Promise<AgvFleetItem[]> {
  return http.get("/rcs-config/agv-fleet").then(unwrap) as Promise<AgvFleetItem[]>;
}

/** 当前内存已生效的车队：品类 → AGV ID 列表 */
export function getRuntimeAgvFleet(): Promise<Record<string, string[]>> {
  return http.get("/rcs-config/runtime-agv-fleet").then(unwrap) as Promise<Record<string, string[]>>;
}

export function saveAgvFleet(form: AgvFleetItem): Promise<RcsOpResult> {
  return http.post("/rcs-config/agv-fleet/save", form).then((r) => r.data);
}

export function deleteAgvFleet(id: number): Promise<RcsOpResult> {
  return http.post(`/rcs-config/agv-fleet/delete/${id}`).then((r) => r.data);
}

// ===== 重载 =====
/** 重载配置到内存（等效于重启后端，手动兜底） */
export function reloadRcsConfig(): Promise<RcsOpResult> {
  return http.post("/rcs-config/reload").then((r) => r.data);
}

// ===== 全局总闸 =====
/** 热切换 RCS 全局下发开关（false=所有实例均不真发 HTTP），并持久化，立即生效 */
export function setRcsGlobalEnabled(enabled: boolean): Promise<RcsOpResult> {
  return http.post("/rcs-config/global-enabled", { enabled }).then((r) => r.data);
}
