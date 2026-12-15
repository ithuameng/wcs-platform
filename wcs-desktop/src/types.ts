// ===== 库位 =====
export type PositionState = 'FREE' | 'HAS_RACK' | 'HAS_RACK_GOODS' | 'LOCKED';

export const POSITION_STATE_TEXT: Record<PositionState, string> = {
  FREE: '空闲',
  HAS_RACK: '有空架无货',
  HAS_RACK_GOODS: '有货',
  LOCKED: '锁定',
};

export interface PositionRaw {
  code: string;
  zone?: string;
  zoneDesc?: string;
  aisle?: string | null;
  row?: number | null;
  column?: number | null;
  layer?: number | null;
  laneCode?: string | null;
  stackCode?: string | null;
  depthIndex?: number | null;
  state?: string | null; // FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED
  lockedByTask?: string | null;
  preLockState?: string | null;
  palletCode?: string | null;
  /** 业务锁摘要（质检扣留/人工挂起/隔离），无锁为 null */
  businessLock?: string | null;
  [k: string]: any;
}

export interface Position {
  code: string;
  zone: string;
  zoneDesc: string;
  aisle: string;
  row?: number;
  col?: number;
  level?: number;
  laneCode?: string | null;
  stackCode?: string | null;
  depthIndex?: number | null;
  state: PositionState;
  status: PositionState;
  statusText: string;
  locked: boolean;
  lockTask: string | null;
  preLockState: string | null;
  trayCode: string | null;
  /** 业务锁摘要（P4-3）：与 state 无关，被业务锁的库位状态可能仍是空闲/有货 */
  businessLock: string | null;
  /** 网格空位标记（非真实库位） */
  _empty?: boolean;
}

// ===== 库位业务锁（P4-3） =====

export type LocationLockType = 'TASK' | 'QC' | 'HOLD' | 'ISOLATION';
export type LockReleaseMode = 'TIME' | 'MANUAL' | 'EVENT';

/** 库位业务锁类型下拉选项（TASK 一般由系统打，人工主要用后三个） */
export const LOCATION_LOCK_TYPE_OPTIONS: { code: LocationLockType; label: string; hint: string }[] = [
  { code: 'QC', label: '质检扣留', hint: '待检/待判定，禁止出入库' },
  { code: 'HOLD', label: '人工挂起', hint: '现场人为冻结，通常手动释放' },
  { code: 'ISOLATION', label: '隔离待处理', hint: '异常货/待处理货，禁止自动派单' },
  { code: 'TASK', label: '任务占位', hint: '跨天预约或外部预占' },
];

export const LOCK_RELEASE_MODE_OPTIONS: { code: LockReleaseMode; label: string }[] = [
  { code: 'MANUAL', label: '仅人工释放' },
  { code: 'TIME', label: '到期自动释放' },
  { code: 'EVENT', label: '外部事件释放' },
];

export interface LocationLockRecord {
  lockId: string;
  locationCode: string;
  lockType: LocationLockType;
  lockTypeDesc: string;
  lockReason: string | null;
  releaseMode: LockReleaseMode;
  releaseModeDesc: string;
  /** 到期时间（epoch millis） */
  releaseAt: number | null;
  releaseDesc: string;
  lockRef: string | null;
  lockedBy: string | null;
  createdAt: number;
  expired: boolean;
}

/** 库位区域下拉选项（ZoneType 枚举） */
export const ZONE_OPTIONS: { code: string; label: string }[] = [
  { code: "INBOUND_BUFFER", label: "入库缓存区" },
  { code: "OUTBOUND_BUFFER", label: "出库缓存区" },
  { code: "OUTBOUND_RACK_BUFFER", label: "出库空架缓存区" },
  { code: "CONVEYOR", label: "输送线区" },
  { code: "DOCK", label: "接驳区" },
  { code: "ABNORMAL_AREA", label: "异常区" },
  { code: "STORAGE", label: "存储区" },
];

// ===== 库区类型（管理页） =====
export interface ZoneTypeRecord {
  id?: number;
  zoneCode: string;
  zoneName: string;
  zoneCategory: string;
  allowedStates: string;
  sortOrder: number;
  enabled: boolean;
  createTime?: string;
  updateTime?: string;
}

export const POSITION_STATE_OPTIONS: PositionState[] = ["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"];

export const ZONE_CATEGORY_OPTIONS = ["BUFFER", "DOCK", "CONVEYOR", "STORAGE"];

/** 新增/编辑库位表单（提交时映射到后端字段名） */
export interface LocationForm {
  code: string; // 新增用 locationCode
  zone: string; // 区域 code（ZoneType）
  aisle: string; // 巷道编码
  row: number | null;
  col: number | null;
  layer: number | null;
  laneCode: string;
  stackCode: string;
  depthIndex: number | null;
  state: PositionState | string; // 状态 code
  pallet: string; // 托盘码（编辑用 palletCode）
}

export interface BatchGenSegment {
  enabled: boolean;
  prefix: string;
  pad: number;
}

export interface BatchGenerateForm {
  globalPrefix: string;
  separator: string;
  globalSuffix: string;
  /** 未勾选巷道分段时，直接指定巷道编码写入 aisle_code */
  aisleCode: string;
  segments: Record<string, BatchGenSegment>;
  range: Record<string, number>;
}

/** 地堆 LIFO 批量生成：lane × stack × depth */
export interface LifoGenerateForm {
  zoneType: string;
  state: PositionState;
  globalPrefix: string;
  separator: string;
  globalSuffix: string;
  lane: { prefix: string; pad: number; min: number; max: number };
  /** SAME_AS_LANE=栈同通道；FIXED_SUFFIX=通道+固定后缀；RANGE=通道+序号多栈 */
  stackMode: 'SAME_AS_LANE' | 'FIXED_SUFFIX' | 'RANGE';
  stack: { fixedCode: string; prefix: string; pad: number; min: number; max: number };
  depth: { prefix: string; pad: number; min: number; max: number };
  /** 层维度：真实 layer_no；排=depth，列=stack 序号 */
  grid: { layerPrefix: string; pad: number; min: number; max: number };
  /** 网格显示分组：无巷道 / 每个通道一组 / 固定巷道 */
  display: {
    aisleMode: 'NONE' | 'LANE' | 'FIXED';
    aisleCode: string;
    /** 深度显示方向：同向 / 通道交替反向 / 全部反向 */
    directionMode: 'SAME' | 'ALTERNATE' | 'REVERSE_ALL';
    /** 整块在网格中向右偏移的列数，用于上下块错位布局 */
    columnOffset: number;
    /** 每 N 列空 1 列；0 表示不启用间隔列 */
    columnGapEvery: number;
  };
}

// ===== 任务 =====
export type StepStatus =
  | 'PENDING'
  | 'BLOCKED'
  | 'SUSPENDED'
  | 'EXECUTING'
  | 'DONE'
  | 'FAILED'
  | 'COMPENSATED'
  | 'CANCELLED';

export const STEP_STATUS_TEXT: Record<StepStatus, string> = {
  PENDING: '待执行',
  BLOCKED: '已阻塞',
  SUSPENDED: '已挂起',
  EXECUTING: '执行中',
  DONE: '已完成',
  FAILED: '失败',
  COMPENSATED: '已补偿',
  CANCELLED: '已取消',
};

/** 最近一次派单门禁观测。重启后首次重扫前可能缺失。 */
export interface DispatchBlock {
  cause: 'DEVICE_OFFLINE' | 'TASK_LOCK' | 'BUSINESS_LOCK' | 'STATE_MISMATCH' | 'OPEN_EXCEPTION' | 'GUARD';
  resource: string | null;
  ownerTaskNo?: string;
  ownerConfirmed?: boolean;
  since: number;
  checkedAt: number;
}

export interface TaskStep {
  stepNo: number;
  stepId: string;
  pickupCompleted?: boolean;
  /** 步骤种类（S2+）：VEHICLE_MOVE / SIGNAL_WAIT / ...；旧数据缺省视为 VEHICLE_MOVE */
  kind?: string;
  kindDesc?: string;
  vehicleClass?: string | null;
  /** 后端按 kind 下发的可用运维操作（PICKUP/RETRY/FORCE_COMPLETE/CANCEL）；缺省=全可用 */
  availableOps?: string[];
  stepConfig?: string | null;
  stepType: 'LATENT' | 'CARRY' | string;
  stepTypeDesc?: string;
  status: StepStatus | string;
  from?: string | null;
  to?: string | null;
  assignedAgvId?: string | null;
  storageAisleCode?: string | null;
  palletCode?: string | null;
  failReason?: string | null;
  dispatchBlock?: DispatchBlock;
  requestData?: string | null;
  responseData?: string | null;
  /** 并行组ID（并行汇聚算子）；null/缺省=串行步骤 */
  parallelGroup?: string | null;
  /** 分支序号（0 起）；仅并行组内有效 */
  branchNo?: number;
  /** 任务链编号（LIFO 倒库链）；普通任务为 null */
  chainNo?: string | null;
  /** 链内步骤序号（1 起）；普通任务为 null */
  seqNo?: number | null;
  /** 步骤业务角色：REHANDLE_OUT / TARGET_MOVE / REHANDLE_BACK / INBOUND / MOVE；普通任务为 null */
  stepRole?: string | null;
  /** 补偿运行视图：该步骤正在执行反向搬运时非 null（补偿步骤不落库，仅经此暴露） */
  compensation?: {
    compStepId: string;
    fromPosition: string | null;
    toPosition: string | null;
    agvStatus: number | null;
  } | null;
  [k: string]: any;
}

export interface TaskPlan {
  taskNo: string;
  taskType: string;
  source: string | null;
  /** 任务链编号（LIFO 倒库链）；普通任务为 null */
  chainNo?: string | null;
  fromCode?: string | null;
  toCode?: string | null;
  totalSteps: number;
  currentStepIndex: number;
  currentStepNo?: number | null;
  doneSteps: number;
  steps: TaskStep[];
  cancelRejectReason?: string | null;
}

/** 任务创建请求（运营端） */
export interface TaskCreateRequest {
  /** 方向字典中的任意方向码，或 P2P/MULTI_POINT/AGV_* 特殊直连模式 */
  taskType: string;
  fromCode: string;
  toCode?: string;
  maxHeight?: number;
  /** 蓄单池编排优先级：数值越小越优先，不传默认 99（仅入库/出库入池生效） */
  priority?: number;
  /** 点对点任务：指定执行车辆 ID（如 CARRY-01）；多点任务可选用（段间同车） */
  robotId?: string;
  /** AGV_UNLOAD：卸货落架状态（HAS_RACK 空架 / HAS_RACK_GOODS 带货，默认带货） */
  unloadState?: string;
  /** AGV_UNLOAD + HAS_RACK_GOODS：卸货托盘码（可选，记账到目标位） */
  palletCode?: string;
  /** 多点任务：途经点+终点序列（不含 fromCode 起点，按经过顺序） */
  waypoints?: string[];
  /** 多点任务：车辆品类（可空默认 CARRY；指定 robotId 时以后者为准） */
  vehicleClass?: string;
}

/** 通用操作结果 { success, message } */
export interface OpResult {
  success: boolean;
  message?: string;
  [k: string]: any;
}

// ===== 库位版本管控 =====
export interface LocationVersionRecord {
  warehouseCode: string;
  warehouseName: string;
  description?: string;
  locationCount: number;
  active: boolean;
  /** 当前生效版本有新上传待生效 */
  pending: boolean;
  updateTime?: string | null;
}

export interface LocationVersionListResponse extends OpResult {
  versions: LocationVersionRecord[];
  activeWarehouseCode: string | null;
  activeWarehouseName: string | null;
  hasPreSwitch: boolean;
  currentLocationCount: number;
}

export interface LocationVersionImportResponse extends OpResult {
  warehouseCode?: string;
  warehouseName?: string;
  successCount?: number;
  skippedCount?: number;
  errors?: string[];
  pending?: boolean;
}

// ===== 历史任务 =====
export type HistoryStatus = 'DONE' | 'FAILED' | 'CANCELLED';

export const HISTORY_STATUS_TEXT: Record<HistoryStatus, string> = {
  DONE: '已完成',
  FAILED: '失败',
  CANCELLED: '已取消',
};

export const HISTORY_STATUS_ORDER: HistoryStatus[] = ['DONE', 'FAILED', 'CANCELLED'];

export const TASK_TYPE_TEXT: Record<string, string> = {
  INBOUND: '入库',
  OUTBOUND: '出库',
  CROSS_AREA_REPLENISH: '补空架',
  MOVE: '移库',
  RETURN_MATERIAL: '余料回库',
};

export const TASK_TYPE_OPTIONS: string[] = ['INBOUND', 'OUTBOUND', 'CROSS_AREA_REPLENISH', 'MOVE', 'RETURN_MATERIAL'];

/** 历史步骤（来自 DB 实体，字段与活跃任务不同） */
export interface HistoryStep {
  stepId: string;
  taskNo: string;
  stepNo: number;
  /** 步骤种类（S0+ 存量默认 VEHICLE_MOVE）；监控接口 /tasks 用 kind */
  kind?: string;
  /** 步骤种类：历史接口 /history 直接序列化 TaskStepEntity，字段名为 stepKind */
  stepKind?: string | null;
  /** 步骤配置 JSON（SIGNAL_WAIT=监听条件 / SIGNAL_WRITE=写入清单；车辆步骤为编排产物） */
  stepConfig?: string | null;
  stepType?: string | null;
  fromPosition?: string | null;
  toPosition?: string | null;
  status: string;
  failReason?: string | null;
  agvCommandId?: string | null;
  assignedAgvId?: string | null;
  requestData?: string | null;
  responseData?: string | null;
  palletCode?: string | null;
  createTime?: any;
  updateTime?: any;
}

/** 历史任务摘要（对应 HistorySummary） */
export interface HistoryItem {
  taskNo: string;
  taskType: string;
  status: string;
  totalSteps: number;
  doneSteps: number;
  durationSeconds: number | null;
  createTime: any;
  updateTime: any;
  fromCode?: string | null;
  toCode?: string | null;
  plan?: {
    source?: string | null;
  };
  steps: HistoryStep[];
}

export interface HistoryResponse {
  total: number;
  history: HistoryItem[];
}

// ===== 蓄单池 =====
export type OrderStatus =
    | 'POOLING'
    | 'ORCHESTRATING'
    | 'ORCHESTRATED'
    | 'FAILED'
    | 'CANCELLED';

export const ORDER_STATUS_TEXT: Record<OrderStatus, string> = {
  POOLING: '蓄单中',
  ORCHESTRATING: '编排中',
  ORCHESTRATED: '已编排',
  FAILED: '编排失败',
  CANCELLED: '已取消',
};

/** 蓄单池状态顺序（用于筛选器与统计展示） */
export const ORDER_STATUS_ORDER: OrderStatus[] = [
  'POOLING',
  'ORCHESTRATING',
  'ORCHESTRATED',
  'FAILED',
  'CANCELLED',
];

export interface PooledOrder {
  taskNo: string;
  taskType: string;
  from: string | null;
  to: string | null;
  aisle: string | null;
  priority: number;
  status: OrderStatus | string;
  createTime: any; // LocalDateTime：数组/字符串/数字多种形态
  failReason?: string | null;
}

export interface AisleCount {
  aisle: string;
  count: number;
  activeTasks?: number;
}

export interface OrchestrateStats {
  totalCount: number;
  successCount: number;
  failCount: number;
  remainingCount: number;
  durationMs: number;
}

export interface OrderPoolSnapshot {
  currentSize: number;
  totalPooledCount: number;
  aisleCount: number;
  counting: boolean;
  remainingSeconds: number;
  /** 剩余毫秒（精确倒计时，后端不支持时为空） */
  remainingMillis?: number;
  accumulationSeconds: number;
  timerEnabled: boolean;
  maxActiveChannels: number;
  activeChannels: string[];
  silentChannels: string[];
  poolEnabled?: boolean;
  orchestrating?: boolean;
  currentAisle?: string | null;
  activeAisles?: string[];
  currentAisleActiveTasks?: number;
  retryIntervalMs?: number;
  /** 距下次编排重试的剩余毫秒（重试等待期间的精确倒计时，后端不支持时为空） */
  nextRetryRemainingMs?: number;
  /** 是否处于重试节奏（失败后固定速率重试），后端不支持时按池内 FAILED 订单兜底判断 */
  retrying?: boolean;
  prewarmEnabled?: boolean;
  pendingNextAisle?: string | null;
  lastStats?: OrchestrateStats;
  statusCounts: Record<string, number>;
  aisles: AisleCount[];
  orders: PooledOrder[];
  generatedAt: number;
}

export interface AgvStatus {
  agvId: string;
  type: string;
  busy: boolean;
  queueSize: number;
}

export interface TasksResponse {
  tasks: TaskPlan[];
  agv: AgvStatus[];
  /** 来自 t_rcs_instance.rcs_assign：true=RCS 自主分配（隐藏 AGV 车队面板）；false/缺省=WCS 选车（显示） */
  rcsAssign?: boolean;
  generatedAt: number;
}

// ===== 接口日志 =====
export interface ApiLogItem {
  id?: number;
  apiPath: string;
  apiDesc: string;
  requestBody: string | null;
  responseBody: string | null;
  success: number; // 0=失败 1=成功
  errorMessage: string | null;
  durationMs: number;
  createTime: any;
}

export interface ApiLogResponse {
  total: number;
  logs: ApiLogItem[];
}

/** API 描述下拉选项（对齐 JavaFX DESC_MAP） */
export const API_DESC_OPTIONS: { key: string; label: string }[] = [
  { key: "bindRack", label: "空架绑定仓位" },
  { key: "bindPallet", label: "托盘绑定仓位" },
  { key: "unbindRack", label: "空架解绑仓位" },
  { key: "unbindPallet", label: "托盘解绑仓位" },
  { key: "inboundTask", label: "接收入库任务" },
  { key: "outboundTask", label: "接收出库任务" },
  { key: "moveTask", label: "接收移库任务" },
  { key: "cancelTask", label: "取消任务" },
  { key: "rcsTaskResultBack", label: "RCS指令任务回传" },
  { key: "rcsLoadUnLoadPermission", label: "RCS取卸货权限申请" },
  { key: "rcsDispatchTask", label: "RCS任务下发" },
  { key: "rcsCancelTask", label: "RCS取消任务" },
];

// ===== 回调记录 =====
export interface CallbackItem {
  id: number;
  taskNo: string;
  taskStatus: string;
  payloadJson: string | null;
  retryCount: number;
  maxRetries: number;
  lastError: string | null;
  retryStatus: string; // SENDING | PENDING | SUCCESS | ABANDONED
  nextRetryTime: any;
  createTime: any;
  updateTime: any;
}

export interface CallbackResponse {
  total: number;
  callbacks: CallbackItem[];
}

export const CALLBACK_STATUS_MAP: Record<string, { label: string; color: string }> = {
  SENDING: { label: "发送中", color: "#f59e0b" },
  PENDING: { label: "待重试", color: "#ef4444" },
  SUCCESS: { label: "成功", color: "#22c55e" },
  FAILED: { label: "业务失败", color: "#ef4444" },
  ABANDONED: { label: "已放弃", color: "#6b7280" },
};

// ===== 接驳位配置 =====
export interface DockDTO {
  code: string;
  aisle: string;
  rowNo: number | null;
  columnNo: number | null;
  layerNo: number | null;
  state?: string;
}

export interface AisleDockConfig {
  id?: number;
  aisleCode: string;
  inboundEnabled: boolean;
  outboundEnabled: boolean;
  inboundDockCodes: string[];
  outboundDockCodes: string[];
  inboundActive?: boolean;
  outboundActive?: boolean;
  /** 是否启用了排级配置（任一方向，仅用于总览） */
  hasRowLevelConfig?: boolean;
  /** 入库是否走排级（与巷道级入库互斥） */
  inboundRowLevel?: boolean;
  /** 出库是否走排级（与巷道级出库互斥） */
  outboundRowLevel?: boolean;
  /** 排级入库接驳位：rowNo → 接驳位编码列表 */
  inboundDockCodesByRow?: Record<string, string[]>;
  /** 排级出库接驳位：rowNo → 接驳位编码列表 */
  outboundDockCodesByRow?: Record<string, string[]>;
  createTime?: any;
  updateTime?: any;
}

export type AvailableDocksResponse = Record<string, DockDTO[]>;

export type AisleDockListResponse = AisleDockConfig[];

// ===== 库位编码映射（产品化适配外部 WMS / RCS） =====
export interface LocationCodeMapping {
  id?: number;
  systemType: string;
  externalCode: string;
  locationCode: string;
  enabled?: boolean;
  remark?: string;
  createTime?: any;
  updateTime?: any;
}

export interface LocationMappingImportResult {
  success: boolean;
  successCount?: number;
  skipCount?: number;
  errorCount?: number;
  errors?: string[];
  message?: string;
}

// ===== 系统控制 =====
export interface ReplenishStatus {
  enabled: boolean;
  threshold: number;
  intervalSec: number;
}

export interface ControlStatus {
  replenish: ReplenishStatus;
  agv: AgvStatus[];
}

// ===== 无主锁巡检 =====

/** 单个无主锁库位明细（state=LOCKED 但 lockedBy=null） */
export interface UnownedLockItem {
  code: string;
  zone: string;
  state: string;
  lockedBy: string | null;
  lockedAt: number;
  preLockState: string | null;
  palletCode: string | null;
}

/** 无主锁巡检状态：开关配置 + 当前检测到的无主锁 */
export interface UnownedLockCheckStatus {
  enabled: boolean;
  intervalSec: number;
  /** false = dry-run，只告警不自动恢复 */
  autoRecover: boolean;
  /** true = 仅当已证实阻塞任务编排时才自动恢复 */
  recoverOnlyWhenBlocked: boolean;
  blockWindowMin: number;
  confirmCycles: number;
  /** 待连续确认的库位 code → 已连续确认次数 */
  pending: Record<string, number>;
  unownedCount: number;
  unownedLocks: UnownedLockItem[];
}

export interface SystemStatus {
  running?: boolean;
  autoRefill?: boolean;
  [k: string]: any;
}
