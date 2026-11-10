import http from "./http";
import { unwrap } from "./http";

export interface AuditLogItem {
  id: number;
  username: string;
  module: string;
  action: string;
  method: string;
  path: string;
  params: string | null;
  result: string | null;
  success: number;
  errorMessage: string | null;
  ip: string | null;
  durationMs: number | null;
  createTime: string;
}

/** 查询操作审计日志 */
export async function getAuditLogs(params: Record<string, any>): Promise<AuditLogItem[]> {
  const r: any = await http.get("/audit/logs", { params }).then(unwrap);
  const logs = Array.isArray(r) ? r : (r?.logs ?? []);
  return logs as AuditLogItem[];
}
