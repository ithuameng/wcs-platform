import http from "./http";
import { unwrap } from "./http";

/** 异常单（P2-1） */
export interface TaskExceptionItem {
  id: number;
  exceptionNo: string;
  taskNo: string;
  stepNo: number | null;
  stepId: string | null;
  type: string;
  positionCode: string | null;
  fromPosition: string | null;
  toPosition: string | null;
  description: string | null;
  status: "OPEN" | "RESOLVED" | "CLOSED" | string;
  resolveAction: string | null;
  resolveBy: string | null;
  resolveTime: string | null;
  createBy: string | null;
  createTime: string | null;
}

/** 处置动作（由后端 SPI 实现自注册） */
export interface ResolveActionItem {
  action: string;
  actionDesc: string;
}

export interface ExceptionListResult {
  total: number;
  rows: TaskExceptionItem[];
  /** 全局待处置数（不受筛选影响） */
  openCount: number;
  /** 全局已处置数（RESOLVED） */
  resolvedCount: number;
  /** 全局已关闭数（CLOSED） */
  closedCount: number;
}

/** 异常单列表 */
export async function listExceptions(params: Record<string, any>): Promise<ExceptionListResult> {
  const r: any = await http.get("/exceptions", { params }).then(unwrap);
  return {
    total: r?.total ?? 0,
    rows: Array.isArray(r?.rows) ? (r.rows as TaskExceptionItem[]) : [],
    openCount: r?.openCount ?? 0,
    resolvedCount: r?.resolvedCount ?? 0,
    closedCount: r?.closedCount ?? 0,
  };
}

/** 待处置数量 */
export async function getExceptionSummary(): Promise<number> {
  const r: any = await http.get("/exceptions/summary").then(unwrap);
  return r?.openCount ?? 0;
}

/** 单条异常单详情 */
export async function getException(exceptionNo: string): Promise<TaskExceptionItem> {
  return http.get(`/exceptions/${encodeURIComponent(exceptionNo)}`).then(unwrap);
}

/** 某异常单可用的处置动作 */
export async function getExceptionActions(exceptionNo: string): Promise<ResolveActionItem[]> {
  const r: any = await http.get(`/exceptions/${encodeURIComponent(exceptionNo)}/actions`).then(unwrap);
  return Array.isArray(r) ? (r as ResolveActionItem[]) : [];
}

/** 执行处置 */
export async function resolveException(
  exceptionNo: string,
  action: string,
  params?: string
): Promise<TaskExceptionItem> {
  return http
    .post(`/exceptions/${encodeURIComponent(exceptionNo)}/resolve`, null, {
      params: { action, ...(params ? { params } : {}) },
    })
    .then(unwrap);
}

/** 批量关闭结果 */
export interface BatchCloseResult {
  closedCount: number;
  skipped: Array<{ exceptionNo: string; reason: string }>;
}

/** 批量关闭（归档，不执行处置动作） */
export async function batchCloseExceptions(exceptionNos: string[]): Promise<BatchCloseResult> {
  const r: any = await http.post("/exceptions/batch-close", { exceptionNos }).then(unwrap);
  return {
    closedCount: r?.closedCount ?? 0,
    skipped: Array.isArray(r?.skipped) ? (r.skipped as BatchCloseResult["skipped"]) : [],
  };
}
