import http from "./http";
import { unwrap } from "./http";
import type {
  Position,
  PositionRaw,
  TasksResponse,
  AgvStatus,
  ControlStatus,
  OpResult,
  OrderPoolSnapshot,
  LocationForm,
  BatchGenerateForm,
  LifoGenerateForm,
  HistoryResponse,
  ApiLogResponse,
  CallbackResponse,
  AvailableDocksResponse,
  AisleDockListResponse,
  TaskCreateRequest,
  ZoneTypeRecord,
  UnownedLockCheckStatus,
  LocationLockRecord,
  LocationCodeMapping,
  LocationMappingImportResult,
  LocationVersionListResponse,
  LocationVersionImportResponse,
} from "@/types";
import { POSITION_STATE_TEXT } from "@/types";

// ===== 库位 =====
/** 一次性拉取全部库位（不分页），供网格视图使用 */
export async function getPositions(filter?: {
  zone?: string;
  state?: string;
  aisle?: string;
  keyword?: string;
}): Promise<Position[]> {
  const r: any = await http
    .get("/ops/locations/all", { params: { ...filter } })
    .then(unwrap);
  const list: PositionRaw[] = r.locations ?? r.data ?? r ?? [];
  return list.map(normalizePosition);
}

function normalizePosition(p: PositionRaw): Position {
  const state = (p.state ?? 'FREE').toUpperCase() as Position['state'];
  const safeState: Position['state'] =
    state === 'FREE' || state === 'HAS_RACK' || state === 'HAS_RACK_GOODS' || state === 'LOCKED'
      ? state
      : 'FREE';
  return {
    code: p.code,
    zone: p.zone ?? '',
    zoneDesc: p.zoneDesc ?? p.zone ?? '',
    // 后端显式返回的 aisle（含 null）一律以它为准：null/空 = 无巷道（地堆区）。
    // 仅当后端根本没返回该字段（undefined）时，才回退按编码猜测，避免把「列」误当巷道
    aisle: p.aisle === undefined ? (p.code?.split('-')[2] ?? '') : (p.aisle ?? ''),
    row: p.row ?? undefined,
    col: p.column ?? undefined,
    level: p.layer ?? undefined,
    laneCode: p.laneCode ?? null,
    stackCode: p.stackCode ?? null,
    depthIndex: p.depthIndex ?? null,
    state: safeState,
    status: safeState,
    statusText: POSITION_STATE_TEXT[safeState],
    locked: safeState === 'LOCKED' || (p.lockedByTask != null && p.lockedByTask !== ''),
    lockTask: p.lockedByTask ?? null,
    preLockState: p.preLockState ?? null,
    trayCode: p.palletCode ?? null,
    businessLock: p.businessLock ?? null,
  };
}

// ===== 库位管理（增删改 / 解锁 / 初始化 / 批量生成） =====
/** 新增库位 */
export function createLocation(form: LocationForm): Promise<OpResult> {
  const body: Record<string, unknown> = {
    locationCode: form.code,
    zoneType: form.zone,
    state: form.state,
    aisleCode: form.aisle,
    rowNo: form.row,
    columnNo: form.col,
    layerNo: form.layer,
    laneCode: form.laneCode,
    stackCode: form.stackCode,
    depthIndex: form.depthIndex,
  };
  if (form.pallet !== undefined && form.pallet !== null && form.pallet !== "") {
    body.palletCode = form.pallet;
  }
  return http.post("/ops/locations", body).then((r) => r.data);
}

/** 修改库位 */
export function updateLocation(code: string, form: LocationForm): Promise<OpResult> {
  const body: Record<string, unknown> = {
    zoneType: form.zone,
    state: form.state,
    aisleCode: form.aisle,
    rowNo: form.row,
    columnNo: form.col,
    layerNo: form.layer,
    laneCode: form.laneCode,
    stackCode: form.stackCode,
    depthIndex: form.depthIndex,
  };
  if (form.pallet !== undefined && form.pallet !== null) {
    body.palletCode = form.pallet;
  }
  return http.put(`/ops/locations/${encodeURIComponent(code)}`, body).then((r) => r.data);
}

/** 删除库位 */
export function deleteLocation(code: string): Promise<OpResult> {
  return http.delete(`/ops/locations/${encodeURIComponent(code)}`).then((r) => r.data);
}

/** 批量删除库位（锁定/业务锁库位由后端跳过并在 message 中提示） */
export function batchDeleteLocations(codes: string[]): Promise<OpResult> {
  return http.post("/ops/locations/batch-delete", { codes }).then((r) => r.data);
}

/** 强制解锁库位 */
export function forceUnlockLocation(code: string): Promise<OpResult> {
  return http
    .post(`/ops/locations/${encodeURIComponent(code)}/force-unlock`)
    .then((r) => r.data);
}

/** 一键初始化全部库位（危险操作） */
export function initializeLocations(): Promise<OpResult> {
  return http.post("/ops/locations/initialize").then((r) => r.data);
}

// ===== 库位业务锁（P4-3） =====

/** 查询某库位的业务锁 */
export async function getLocationLocks(code: string): Promise<LocationLockRecord[]> {
  const r: any = await http
    .get(`/ops/locations/${encodeURIComponent(code)}/locks`)
    .then(unwrap);
  return r.locks ?? [];
}

/** 查询全部业务锁（锁管理列表） */
export async function getAllLocationLocks(): Promise<LocationLockRecord[]> {
  const r: any = await http.get("/ops/location-locks").then(unwrap);
  return r.locks ?? [];
}

/** 加业务锁 */
export function lockLocation(
  code: string,
  payload: {
    lockType: string;
    lockReason?: string;
    releaseMode?: string;
    releaseMinutes?: number;
    lockRef?: string;
  },
): Promise<OpResult & { lock?: LocationLockRecord }> {
  return http.post(`/ops/locations/${encodeURIComponent(code)}/locks`, payload).then((r) => r.data);
}

/** 按 lockId 解除业务锁 */
export function releaseLocationLock(lockId: string): Promise<OpResult> {
  return http
    .post(`/ops/location-locks/${encodeURIComponent(lockId)}/release`)
    .then((r) => r.data);
}

/** 按库位解除业务锁（lockType 可选，缺省解全部） */
export function releaseLocationLocks(code: string, lockType?: string): Promise<OpResult> {
  const params = lockType ? { lockType } : undefined;
  return http
    .post(`/ops/locations/${encodeURIComponent(code)}/locks/release`, null, { params })
    .then((r) => r.data);
}

/** 按规则批量生成库位 */
export function batchGenerateLocations(form: BatchGenerateForm): Promise<OpResult> {
  return http.post("/ops/locations/batch-generate", { ...form }).then((r) => r.data);
}

/** 批量生成库位（实时预览） */
export function previewGenerateLocations(form: BatchGenerateForm): Promise<
  OpResult & { preview?: string; count?: number; aisleEnabled?: boolean; aisle?: string | null }
> {
  return http.post("/ops/locations/batch-generate-preview", { ...form }).then((r) => r.data);
}

/** 地堆 LIFO 批量生成 */
export function batchGenerateLifoLocations(form: LifoGenerateForm): Promise<OpResult & {
  generated?: number;
  skipped?: number;
  total?: number;
}> {
  return http.post("/ops/locations/lifo-batch-generate", { ...form }).then((r) => r.data);
}

/** 地堆 LIFO 批量生成预览 */
export function previewGenerateLifoLocations(form: LifoGenerateForm): Promise<
  OpResult & { preview?: string; count?: number; zoneCode?: string; state?: string; layerMin?: number; layerMax?: number }
> {
  return http.post("/ops/locations/lifo-batch-generate-preview", { ...form }).then((r) => r.data);
}

/** 修复已生成 LIFO 库位的网格坐标（排=深度，列=栈序号） */
export function repairLifoGridCoords(layer = 1): Promise<OpResult & {
  repaired?: number;
  skippedLocked?: number;
  total?: number;
}> {
  return http.post("/ops/locations/lifo-repair-grid", { grid: { layer } }).then((r) => r.data);
}

/** 批量导入 CSV 库位数据（新建或更新，LOCKED 跳过保护） */
export function importLocations(csv: string): Promise<OpResult & {
  successCount?: number; skipLockedCount?: number; errorCount?: number; errors?: string[]
}> {
  return http.post("/ops/locations/import", { csv }).then((r) => r.data);
}

// ===== 库位版本管控 =====
/** 版本列表 + 当前现场概况 */
export function getLocationVersions(): Promise<LocationVersionListResponse> {
  return http.get("/ops/location-versions/list").then((r) => r.data);
}

/** 上传 / 覆盖仓库版本（只入库不生效） */
export function importLocationVersion(warehouseCode: string, warehouseName: string, csv: string): Promise<LocationVersionImportResponse> {
  return http.post("/ops/location-versions/import", { warehouseCode, warehouseName, csv }).then((r) => r.data);
}

/** 新建空仓库并立即切换过去（随后在表格里逐个新增库位） */
export function createEmptyLocationVersion(warehouseCode: string, warehouseName: string): Promise<OpResult> {
  return http.post("/ops/location-versions/create-empty", { warehouseCode, warehouseName }).then((r) => r.data);
}

/** 显式切换到目标仓库（硬守卫由后端判定） */
export function switchLocationVersion(warehouseCode: string): Promise<OpResult> {
  return http.post("/ops/location-versions/switch", { warehouseCode }).then((r) => r.data);
}

/** 回退到切换前现场（可反复来回） */
export function rollbackLocationVersion(): Promise<OpResult> {
  return http.post("/ops/location-versions/rollback").then((r) => r.data);
}

/** 删除仓库版本（当前生效版本禁止删除） */
export function deleteLocationVersion(warehouseCode: string): Promise<OpResult> {
  return http.delete(`/ops/location-versions/${encodeURIComponent(warehouseCode)}`).then((r) => r.data);
}

// ===== 任务 =====
export function getTasks(): Promise<TasksResponse> {
  return http.get("/ops/tasks").then(unwrap);
}

export function getAgv(): Promise<AgvStatus[]> {
  return http.get("/ops/agv").then(unwrap);
}

/** 模拟 RCS 取货完成回调 */
export function pickupStep(stepId: string): Promise<OpResult> {
  return http.post(`/ops/tasks/${stepId}/pickup`).then((r) => r.data);
}

/** 模拟 RCS 任务完成回调 */
export function completeStep(stepId: string): Promise<OpResult> {
  return http.post(`/ops/tasks/${stepId}/complete`).then((r) => r.data);
}

/** 重试 FAILED 步骤 */
export function retryStep(stepId: string): Promise<OpResult> {
  return http.post(`/ops/tasks/${stepId}/retry`).then((r) => r.data);
}

/** 人工补偿失败步骤：把车上的货退回原货位或送异常区 */
export function compensateStep(stepId: string, target: 'ORIGIN' | 'ABNORMAL_AREA'): Promise<OpResult> {
  return http.post(`/ops/tasks/${stepId}/compensate`, null, { params: { target } }).then((r) => r.data);
}

/** 人工确认原地待处理：不下发搬运，仅释放 AGV 并回传 WMS */
export function holdStep(stepId: string): Promise<OpResult> {
  return http.post(`/ops/tasks/${stepId}/hold`).then((r) => r.data);
}

/** 取消任务 */
export function cancelTask(taskNo: string): Promise<OpResult> {
  return http.post(`/ops/tasks/${taskNo}/cancel`).then((r) => r.data);
}

/** 运营端创建任务（source=SYSTEM，不回调 WMS） */
export function createTask(req: TaskCreateRequest): Promise<OpResult> {
  return http.post("/ops/task/create", req).then((r) => r.data);
}

// ===== 历史任务 =====
/** 查询历史任务 */
export function getTaskHistory(params: {
  taskType?: string;
  status?: string;
  taskNo?: string;
  /** 源位置编码（模糊匹配） */
  fromCode?: string;
  /** 目标位置编码（模糊匹配） */
  toCode?: string;
  /** 开始时间，格式 yyyy-MM-ddTHH:mm:ss */
  startTime?: string;
  /** 结束时间，格式 yyyy-MM-ddTHH:mm:ss */
  endTime?: string;
  limit?: number;
  includeRunning?: boolean;
}): Promise<HistoryResponse> {
  return http.get("/ops/history", { params }).then(unwrap);
}

// ===== 接口日志 =====
export function getApiLogs(params: {
  startTime?: string;
  endTime?: string;
  success?: number | null;
  keyword?: string;
  apiDesc?: string;
  limit?: number;
}): Promise<ApiLogResponse> {
  return http.get("/ops/logs", { params }).then(unwrap);
}

// ===== 蓄单池 =====
/** 蓄单池快照 */
export function getOrderPool(): Promise<OrderPoolSnapshot> {
  return http.get("/ops/order-pool").then(unwrap);
}

/** 取消单个池内订单 */
export function cancelPoolOrder(taskNo: string): Promise<OpResult> {
  return http
    .post("/ops/order-pool/cancel", null, { params: { taskNo } })
    .then((r) => r.data);
}

/** 立即编排 */
export function forceOrchestrate(): Promise<OpResult> {
  return http.post("/ops/order-pool/force-orchestrate").then((r) => r.data);
}

/** 清空蓄单池（危险操作） */
export function clearPool(): Promise<OpResult> {
  return http.post("/ops/order-pool/clear").then((r) => r.data);
}

// ===== 回调记录 =====
export function getCallbacks(params: {
  taskNo?: string;
  status?: string;
  startTime?: string;
  endTime?: string;
  limit?: number;
}): Promise<CallbackResponse> {
  return http.get("/ops/callbacks", { params }).then(unwrap);
}

export function resetCallbackRetry(id: number): Promise<OpResult> {
  return http.post(`/ops/callbacks/${id}/retry`).then((r) => r.data);
}

// ===== 接驳位配置 =====
export function getAvailableDocks(): Promise<AvailableDocksResponse> {
  return http.get("/aisle-dock-config/available-docks").then(unwrap);
}

export function getDockConfigs(): Promise<AisleDockListResponse> {
  return http.get("/aisle-dock-config/list").then(unwrap);
}

export function saveDockConfig(payload: {
  aisleCode: string;
  inboundEnabled: boolean;
  outboundEnabled: boolean;
  inboundDockCodes: string[];
  outboundDockCodes: string[];
  inboundDockCodesByRow?: Record<string, string[]>;
  outboundDockCodesByRow?: Record<string, string[]>;
}): Promise<OpResult> {
  return http.post("/aisle-dock-config/save", payload).then((r) => r.data);
}

export function deleteDockConfig(aisleCode: string): Promise<OpResult> {
  return http.post(`/aisle-dock-config/delete/${encodeURIComponent(aisleCode)}`).then((r) => r.data);
}

export function reloadDockConfig(): Promise<OpResult> {
  return http.post("/aisle-dock-config/reload").then((r) => r.data);
}

// ===== 库位编码映射 =====
export function getLocationMappings(): Promise<LocationCodeMapping[]> {
  return http.get("/ops/location-mappings/list").then(unwrap);
}

export function saveLocationMapping(payload: {
  systemType: string;
  externalCode: string;
  locationCode: string;
  enabled: boolean;
  remark?: string;
}): Promise<OpResult> {
  return http.post("/ops/location-mappings/save", payload).then((r) => r.data);
}

export function deleteLocationMapping(id: number): Promise<OpResult> {
  return http.post(`/ops/location-mappings/delete/${id}`).then((r) => r.data);
}

export function importLocationMappings(csv: string): Promise<LocationMappingImportResult> {
  return http.post("/ops/location-mappings/import", { csv }).then((r) => r.data);
}

export function reloadLocationMappings(): Promise<OpResult> {
  return http.post("/ops/location-mappings/reload").then((r) => r.data);
}

// ===== 仿真实验室（仅倍速 + 故障注入 + 状态） =====
export interface SimulationStatus {
  simulationEnabled: boolean;
  speedMultiplier: number;
  activeAgvCount: number;
  completedTaskCount: number;
  pendingTaskCount: number;
  faultInjectEnabled: boolean;
  plcDeviceValues: number;
  timestamp: string;
}

export function getSimulationStatus(): Promise<SimulationStatus> {
  return http.get("/simulation/status").then((r) => r.data);
}

export function setSpeed(speed: number): Promise<OpResult> {
  return http.post(`/simulation/speed/${speed}`).then((r) => r.data);
}

export function toggleFaultInject(enable: boolean): Promise<OpResult> {
  return http.post(`/simulation/fault-inject/${enable}`).then((r) => r.data);
}

export function injectFault(type: string): Promise<OpResult> {
  return http.post("/simulation/fault-inject", { type }).then((r) => r.data);
}

export function resetSimulation(): Promise<OpResult> {
  return http.post("/simulation/reset").then((r) => r.data);
}

// ===== 系统控制 =====
export function getControlStatus(): Promise<ControlStatus> {
  return http.get("/ops/control").then(unwrap);
}

/** 开启/关闭自动补空架 */
export function toggleReplenish(enable: boolean): Promise<OpResult> {
  return http
    .post("/ops/replenish", null, { params: { enable } })
    .then((r) => r.data);
}

// ===== 无主锁巡检 =====

/** 无主锁巡检状态：开关配置 + 当前无主锁明细 */
export function getUnownedLockCheckStatus(): Promise<UnownedLockCheckStatus> {
  return http.get("/ops/unowned-lock-check/status").then(unwrap);
}

/** 开启 / 关闭无主锁巡检 */
export function toggleUnownedLockCheck(enabled: boolean): Promise<OpResult> {
  return http
    .post("/ops/unowned-lock-check/toggle", null, { params: { enabled } })
    .then((r) => r.data);
}

/** 立即执行一次无主锁巡检（不受 enabled 开关限制） */
export function scanUnownedLockNow(): Promise<OpResult> {
  return http.post("/ops/unowned-lock-check/scan").then((r) => r.data);
}

// ===== 库区类型 =====

/** 获取区域类型列表（从内存快照，只含启用的） */
export function getZoneTypes(): Promise<{ success: boolean; data: ZoneTypeRecord[] }> {
  return http.get("/zone-type/list").then((r) => r.data);
}

/** 获取区域类型列表（从 DB 全量，含禁用项） */
export function getZoneTypesFromDb(): Promise<{ success: boolean; data: ZoneTypeRecord[] }> {
  return http.get("/zone-type/db-list").then((r) => r.data);
}

/** 新增或更新区域类型 */
export function saveZoneType(entity: ZoneTypeRecord): Promise<{ success: boolean; message?: string; data?: ZoneTypeRecord }> {
  return http.post("/zone-type/save", entity).then((r) => r.data);
}

/** 删除区域类型 */
export function deleteZoneType(id: number): Promise<{ success: boolean; message?: string }> {
  return http.post(`/zone-type/delete/${id}`).then((r) => r.data);
}

/** 从 DB 重新加载区域类型到内存缓存 */
export function reloadZoneTypes(): Promise<{ success: boolean; message?: string }> {
  return http.post("/zone-type/reload").then((r) => r.data);
}

// ===== 日志下载 =====
export interface LogFileMeta {
  name: string;
  size: number;
  lastModified: number;
  gz: boolean;
}

/** 日志文件列表（.log 当前文件 + .log.*.gz 归档） */
export function getLogFiles(): Promise<{ dir: string; files: LogFileMeta[] }> {
  return http.get("/ops/log-files").then(unwrap);
}

/** 下载日志原文件（.gz 保持压缩包），走 axios 以携带 JWT */
export function downloadLogFile(name: string): Promise<Blob> {
  return http
    .get("/ops/log-files/download", { params: { name }, responseType: "blob", timeout: 120000 })
    .then((r) => r.data as Blob);
}
