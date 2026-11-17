import http from "./http";
import { unwrap } from "./http";

/** 载具状态：空闲 / 任务占用中 / 丢失 */
export type AssetStatus = "IDLE" | "IN_USE" | "MISSING";

export const ASSET_STATUS_TEXT: Record<string, string> = {
  IDLE: "空闲",
  IN_USE: "占用中",
  MISSING: "丢失",
};

/** 载具台账行（t_asset） */
export interface AssetItem {
  id: number;
  assetCode: string;
  assetType: string | null;
  status: AssetStatus | string;
  positionCode: string | null;
  zoneCode: string | null;
  bindTaskNo: string | null;
  rcsCode: string | null;
  enabled: number | null;
  remark: string | null;
  createBy?: string | null;
  createTime?: string | null;
  updateTime?: string | null;
}

/** 载具类型字典行（t_asset_type） */
export interface AssetTypeItem {
  id: number | null;
  typeCode: string;
  typeName: string | null;
  heightMm: number | null;
  enabled: number | null;
  sortNo: number | null;
  remark: string | null;
}

/** 按区域聚合的统计行 */
export interface AssetZoneStat {
  zoneCode: string;
  idle: number;
  inUse: number;
  missing: number;
  total: number;
}

export interface AssetStats {
  total: number;
  idle: number;
  inUse: number;
  missing: number;
  byZone: AssetZoneStat[];
}

export interface AssetListQuery {
  zoneCode?: string;
  assetType?: string;
  status?: string;
  keyword?: string;
  limit?: number;
  /** 偏移量（从 0 开始），与 limit 配合实现分页 */
  offset?: number;
}

/** 分页查询结果：当前页数据 + 同筛选条件下的总条数 */
export interface AssetPageResult {
  rows: AssetItem[];
  total: number;
}

/** 业务写操作：后端统一返回 { success, message, data? } */
async function postOp(url: string, body?: unknown, params?: Record<string, unknown>): Promise<string> {
  const res: any = await http.post(url, body, params ? { params } : undefined);
  const r = res?.data;
  if (r && typeof r === "object" && r.success === false) {
    throw new Error(r.message || "操作失败");
  }
  return (r && typeof r === "object" && r.message) || "操作成功";
}

// ===== 查询 =====

/** 台账列表（默认最多 200 条） */
export async function listAssets(query: AssetListQuery = {}): Promise<AssetItem[]> {
  const r: any = await http.get("/asset/list", { params: query }).then(unwrap);
  if (Array.isArray(r)) return r as AssetItem[];
  if (Array.isArray(r?.data)) return r.data as AssetItem[];
  return [];
}

/**
 * 台账分页查询（列表 + 总数）。
 *
 * <p>与 {@link listAssets} 走同一接口，只是额外取回 {@code total}；
 * 不能用 unwrap（它只返回 data，会丢掉 total），这里直接读原始报文。</p>
 */
export async function listAssetsPaged(query: AssetListQuery = {}): Promise<AssetPageResult> {
  const res: any = await http.get("/asset/list", { params: query });
  const payload = res?.data;
  if (payload && typeof payload === "object" && payload.success === false) {
    throw new Error(payload.message || "台账加载失败");
  }
  const rows: AssetItem[] = Array.isArray(payload?.data)
    ? payload.data
    : Array.isArray(payload)
      ? payload
      : [];
  const total = Number(payload?.total ?? rows.length) || 0;
  return { rows, total };
}

/** 总量 + 按区域明细 */
export async function getAssetStats(): Promise<AssetStats> {
  const r: any = await http.get("/asset/stats").then(unwrap);
  return {
    total: r?.total ?? 0,
    idle: r?.idle ?? 0,
    inUse: r?.inUse ?? 0,
    missing: r?.missing ?? 0,
    byZone: Array.isArray(r?.byZone) ? r.byZone : [],
  };
}

/** 载具类型字典 */
export async function listAssetTypes(): Promise<AssetTypeItem[]> {
  const r: any = await http.get("/asset/types").then(unwrap);
  if (Array.isArray(r)) return r as AssetTypeItem[];
  if (Array.isArray(r?.data)) return r.data as AssetTypeItem[];
  return [];
}

// ===== 台账维护 =====

/** 新增/修改载具（带 id 为修改；编码与位置不走此接口） */
export function saveAsset(asset: Partial<AssetItem>): Promise<string> {
  return postOp("/asset/save", asset);
}

/** 删除载具（仅空闲且未绑定库位/未被任务占用） */
export function deleteAsset(assetCode: string): Promise<string> {
  return postOp(`/asset/delete/${encodeURIComponent(assetCode)}`);
}

/** 标记丢失（保留最后已知位置） */
export function markAssetMissing(assetCode: string, remark?: string): Promise<string> {
  return postOp(`/asset/${encodeURIComponent(assetCode)}/missing`, null, remark ? { remark } : undefined);
}

/** 标记找回 → 转回空闲 */
export function markAssetFound(assetCode: string, remark?: string): Promise<string> {
  return postOp(`/asset/${encodeURIComponent(assetCode)}/found`, null, remark ? { remark } : undefined);
}

/** 从当前库位快照反补台账（首次启用时执行一次） */
export async function syncAssetsFromPositions(): Promise<{ message: string; scanned: number; registered: number }> {
  const res: any = await http.post("/asset/sync-positions");
  const r = res?.data;
  if (r && typeof r === "object" && r.success === false) {
    throw new Error(r.message || "反补失败");
  }
  return {
    message: r?.message || "反补完成",
    scanned: r?.scanned ?? 0,
    registered: r?.registered ?? 0,
  };
}

// ===== 库位绑定（真相源在库位侧） =====

/** 把载具绑定到库位 */
export function bindAsset(assetCode: string, positionCode: string): Promise<string> {
  return postOp(`/asset/${encodeURIComponent(assetCode)}/bind`, null, { positionCode });
}

/** 从库位解绑载具（positionCode 缺省取台账当前库位） */
export function unbindAsset(assetCode: string, positionCode?: string): Promise<string> {
  return postOp(
    `/asset/${encodeURIComponent(assetCode)}/unbind`,
    null,
    positionCode ? { positionCode } : undefined,
  );
}

// ===== 类型字典维护 =====

export function saveAssetType(type: AssetTypeItem): Promise<string> {
  return postOp("/asset/type/save", type);
}

export function deleteAssetType(id: number): Promise<string> {
  return postOp(`/asset/type/delete/${id}`);
}
