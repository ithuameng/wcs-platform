import http from "./http";
import { unwrap } from "./http";
import type {
  PlcDevice,
  PlcVariable,
  PlcProduct,
  PlcProductVariable,
  PlcRule,
  PlcRuleCondition,
  PlcRuleWrite,
  PlcAlarm,
  AlarmPageResult,
  AlarmTodayStats,
  PlcHealth,
  SyncDiff,
  RuleEvalResult,
  PlcRuleFireHistory,
  IoDeviceInfo,
  IoEngineStatus,
  AuditPageResult,
  VariableHistoryResult,
} from "@/types/plc";

// ==================== 设备 ====================
export function getDevices(): Promise<PlcDevice[]> {
  return http.get("/plc/device/list").then(unwrap);
}

export function saveDevice(d: Partial<PlcDevice>): Promise<PlcDevice> {
  return http.post("/plc/device/save", d).then(unwrap);
}

export function deleteDevice(deviceCode: string): Promise<any> {
  return http.post(`/plc/device/delete/${encodeURIComponent(deviceCode)}`).then((r) => r.data);
}

export function connectDevice(deviceCode: string): Promise<any> {
  return http.post(`/plc/device/connect/${encodeURIComponent(deviceCode)}`).then((r) => r.data);
}

export function disconnectDevice(deviceCode: string): Promise<any> {
  return http.post(`/plc/device/disconnect/${encodeURIComponent(deviceCode)}`).then((r) => r.data);
}

export function reconnectDevice(deviceCode: string): Promise<any> {
  return http.post(`/plc/device/reconnect/${encodeURIComponent(deviceCode)}`).then((r) => r.data);
}

export function connectAllDevices(): Promise<Record<string, boolean>> {
  return http.post("/plc/device/connect-all").then(unwrap);
}

export function getDeviceStatus(): Promise<Record<string, boolean>> {
  return http.get("/plc/device/status").then(unwrap);
}

export function getDeviceGroups(): Promise<{ groupName: string; count: number }[]> {
  return http.get("/plc/device/groups").then(unwrap);
}

export function setDeviceGroup(deviceCodes: string[], groupName: string): Promise<any> {
  return http.post("/plc/device/group/set", { deviceCodes, groupName }).then((r) => r.data);
}

export function batchConnect(deviceCodes: string[]): Promise<{ success: string[]; failed: string[] }> {
  return http.post("/plc/device/batch-connect", { deviceCodes }).then(unwrap);
}

export function batchDisconnect(deviceCodes: string[]): Promise<{ success: string[]; failed: string[] }> {
  return http.post("/plc/device/batch-disconnect", { deviceCodes }).then(unwrap);
}

export function batchWrite(deviceCodes: string[], varName: string, value: any): Promise<{ success: string[]; failed: string[] }> {
  return http.post("/plc/device/batch-write", { deviceCodes, varName, value }).then(unwrap);
}

export function getDeviceHealth(deviceCode: string): Promise<PlcHealth> {
  return http.get(`/plc/device/health/${encodeURIComponent(deviceCode)}`).then(unwrap);
}

export function getAllDeviceHealth(): Promise<Record<string, PlcHealth>> {
  return http.get("/plc/device/health-all").then(unwrap);
}

// ==================== 变量点表 ====================
export function getVariables(deviceCode?: string): Promise<PlcVariable[]> {
  return http.get("/plc/variable/list", { params: { deviceCode } }).then(unwrap);
}

export function saveVariable(v: Partial<PlcVariable>): Promise<PlcVariable> {
  return http.post("/plc/variable/save", v).then(unwrap);
}

export function togglePoll(id: number, pollEnable: boolean): Promise<PlcVariable> {
  return http.post("/plc/variable/toggle-poll", { id, pollEnable }).then(unwrap);
}

export function deleteVariable(id: number): Promise<any> {
  return http.post(`/plc/variable/delete/${id}`).then((r) => r.data);
}

export function reloadVariables(): Promise<any> {
  return http.post("/plc/variable/reload").then((r) => r.data);
}

/** 下载变量点表 Excel（直接触发浏览器下载） */
export async function downloadVariablesExcel(deviceCode: string): Promise<void> {
  const res = await http.get(`/plc/variable/export/${encodeURIComponent(deviceCode)}`, { responseType: "blob" });
  saveBlob(res.data, `点表_${deviceCode}.xlsx`);
}

/** 下载全部设备点表 Excel */
export async function downloadAllVariablesExcel(): Promise<void> {
  const res = await http.get("/plc/variable/export-all", { responseType: "blob" });
  saveBlob(res.data, "全部设备点表.xlsx");
}

/** 批量读取变量实时值 */
export function readVarsBatch(deviceCode: string, varNames: string[]): Promise<Record<string, any>> {
  return http.post("/plc/variable/read-batch", { deviceCode, varNames }).then(unwrap);
}

/** 下载导入模板 Excel */
export async function downloadVariableTemplate(): Promise<void> {
  const res = await http.get("/plc/variable/template", { responseType: "blob" });
  saveBlob(res.data, "变量点表导入模板.xlsx");
}

export function importVariables(deviceCode: string, file: File): Promise<{ successCount: number; failCount: number; errors?: { row: number; message: string }[] }> {
  const fd = new FormData();
  fd.append("file", file);
  return http
    .post(`/plc/variable/import/${encodeURIComponent(deviceCode)}`, fd, {
      headers: { "Content-Type": "multipart/form-data" },
    })
    .then(unwrap);
}

function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

// ==================== 手动读写 ====================
export function readAddress(deviceCode: string, address: string, type: string, length?: number): Promise<any> {
  return http.get("/plc/read", { params: { deviceCode, address, type, length } }).then(unwrap);
}

export function writeAddress(deviceCode: string, address: string, type: string, value: any): Promise<any> {
  return http.post("/plc/write", { deviceCode, address, type, value }).then((r) => r.data);
}

export function readVar(deviceCode: string, varName: string): Promise<any> {
  return http.get("/plc/read-var", { params: { deviceCode, varName } }).then(unwrap);
}

export function writeVar(deviceCode: string, varName: string, value: any): Promise<any> {
  return http.post("/plc/write-var", { deviceCode, varName, value }).then((r) => r.data);
}

// ==================== 产品物模型 ====================
export function getProtocols(): Promise<string[]> {
  return http.get("/plc/product/protocols").then(unwrap);
}

export function getProducts(protocol?: string): Promise<PlcProduct[]> {
  return http.get("/plc/product/list", { params: { protocol } }).then(unwrap);
}

export function saveProduct(p: Partial<PlcProduct>): Promise<PlcProduct> {
  return http.post("/plc/product/save", p).then(unwrap);
}

export function deleteProduct(productCode: string): Promise<any> {
  return http.post(`/plc/product/delete/${encodeURIComponent(productCode)}`).then((r) => r.data);
}

export function getProductVariables(productCode: string): Promise<PlcProductVariable[]> {
  return http.get(`/plc/product/${encodeURIComponent(productCode)}/variables`).then(unwrap);
}

export function replaceProductVariables(productCode: string, points: PlcProductVariable[]): Promise<any> {
  return http.post(`/plc/product/${encodeURIComponent(productCode)}/variables/replace`, points).then((r) => r.data);
}

export function syncDiff(productCode: string): Promise<SyncDiff> {
  return http.post(`/plc/product/${encodeURIComponent(productCode)}/sync-diff`).then(unwrap);
}

export function syncApply(productCode: string): Promise<{ devices: string[]; changed: number }> {
  return http.post(`/plc/product/${encodeURIComponent(productCode)}/sync-apply`).then(unwrap);
}

export function syncToDevices(productCode: string): Promise<any> {
  return http.post(`/plc/product/${encodeURIComponent(productCode)}/sync`).then((r) => r.data);
}

// ==================== 规则引擎 ====================
export function getRules(): Promise<PlcRule[]> {
  return http.get("/plc/rule/list").then(unwrap);
}

export function saveRule(r: Partial<PlcRule>): Promise<PlcRule> {
  return http.post("/plc/rule/save", r).then(unwrap);
}

export function deleteRule(id: number): Promise<any> {
  return http.post(`/plc/rule/delete/${id}`).then((r) => r.data);
}

export function getConditions(ruleId: number): Promise<PlcRuleCondition[]> {
  return http.get("/plc/rule/condition/list", { params: { ruleId } }).then(unwrap);
}

export function saveCondition(c: Partial<PlcRuleCondition>): Promise<PlcRuleCondition> {
  return http.post("/plc/rule/condition/save", c).then(unwrap);
}

export function deleteCondition(id: number): Promise<any> {
  return http.post(`/plc/rule/condition/delete/${id}`).then((r) => r.data);
}

export function getWrites(ruleId: number): Promise<PlcRuleWrite[]> {
  return http.get("/plc/rule/write/list", { params: { ruleId } }).then(unwrap);
}

export function saveWrite(w: Partial<PlcRuleWrite>): Promise<PlcRuleWrite> {
  return http.post("/plc/rule/write/save", w).then(unwrap);
}

export function deleteWrite(id: number): Promise<any> {
  return http.post(`/plc/rule/write/delete/${id}`).then((r) => r.data);
}

export function evaluateRule(ruleCode: string): Promise<RuleEvalResult> {
  return http.post(`/plc/rule/evaluate/${encodeURIComponent(ruleCode)}`).then(unwrap);
}

/** 模拟执行——传入 mock 值代替 PLC 实时值，预览规则是否满足 */
export function simulateRule(ruleCode: string, mockValues: Record<string, any>): Promise<RuleEvalResult> {
  return http.post("/plc/rule/simulate", { ruleCode, mockValues }).then(unwrap);
}

/** 查询规则触发历史（最近 N 条） */
export function getFireHistory(ruleCode: string, limit?: number): Promise<PlcRuleFireHistory[]> {
  const params = new URLSearchParams({ ruleCode, ...(limit ? { limit: String(limit) } : {}) });
  return http.get(`/plc/rule/fire-history?${params}`).then(unwrap);
}

/** 查询规则触发历史（按时间范围，升序，用于图表） */
export function getFireHistoryChart(ruleCode: string, hours?: number): Promise<PlcRuleFireHistory[]> {
  const params = new URLSearchParams({ ruleCode, ...(hours ? { hours: String(hours) } : {}) });
  return http.get(`/plc/rule/fire-history/chart?${params}`).then(unwrap);
}

/** 查询所有规则的触发统计 */
export function getFireStats(): Promise<{ ruleCode: string; fireCount: number; lastFireTime: string }[]> {
  return http.get("/plc/rule/fire-history/stats").then(unwrap);
}

/** 查询动作执行日志（按触发历史ID） */
export function getActionLogs(historyId: number): Promise<{
  id: number; historyId: number; ruleCode: string; actionType: string;
  success: boolean; durationMs: number; errorMessage: string | null;
  actionSummary: string | null; createTime: string;
}[]> {
  return http.get(`/plc/rule/action-log/${historyId}`).then(unwrap);
}

/** 重试一条失败的动作 */
export function retryAction(logId: number): Promise<any> {
  return http.post(`/plc/rule/action-log/${logId}/retry`).then((r) => r.data);
}

// ==================== 变量值历史 ====================
export function getVariableHistory(params: {
  deviceCode: string;
  varName: string;
  start?: string;
  end?: string;
  limit?: number;
}): Promise<VariableHistoryResult> {
  return http.get("/plc/variable/history", { params }).then(unwrap);
}

// ==================== 告警 ====================
export function getAlarmList(params: {
  page?: number;
  size?: number;
  deviceCode?: string;
  alarmLevel?: string;
  alarmStatus?: string;
  startTime?: string;
  endTime?: string;
}): Promise<AlarmPageResult> {
  return http.get("/plc/alarm/list", { params }).then(unwrap);
}

export function getActiveAlarms(): Promise<PlcAlarm[]> {
  return http.get("/plc/alarm/active").then(unwrap);
}

export function getActiveAlarmCount(): Promise<number> {
  return http.get("/plc/alarm/active-count").then((r) => {
    const data = unwrap<{ count: number }>(r);
    return data?.count ?? 0;
  });
}

export function ackAlarm(id: number, operator: string, remark: string): Promise<any> {
  return http.post(`/plc/alarm/ack/${id}`, { operator, remark }).then((r) => r.data);
}

export function ackAlarms(ids: number[], operator: string, remark: string): Promise<{ ackCount: number }> {
  return http.post("/plc/alarm/ack-batch", { ids, operator, remark }).then(unwrap);
}

export function closeAlarm(id: number): Promise<any> {
  return http.post(`/plc/alarm/close/${id}`).then((r) => r.data);
}

export function shelveAlarm(id: number, operator: string): Promise<any> {
  return http.post(`/plc/alarm/shelve/${id}`, { operator }).then((r) => r.data);
}

export function getAlarmTodayStats(): Promise<AlarmTodayStats> {
  return http.get("/plc/alarm/today-stats").then(unwrap);
}

// ==================== IO 模块 ====================
export function ioPing(ip: string, port: number, unitId: number): Promise<{ reachable: boolean; ip: string; port: number }> {
  return http.get("/io-module/ping", { params: { ip, port, unitId } }).then(unwrap);
}

export function ioReadRaw(ip: string, port: number, unitId: number): Promise<{ bits: number[]; hex: string; connected: boolean }> {
  return http.get("/io-module/raw", { params: { ip, port, unitId } }).then(unwrap);
}

export function ioDevices(): Promise<IoDeviceInfo[]> {
  return http.get("/io-module/devices").then(unwrap);
}

export function ioStations(deviceCode?: string): Promise<{ deviceCode: string; count: number; stations: string[] }> {
  return http.get("/io-module/stations", { params: { deviceCode } }).then(unwrap);
}

export function ioSaveStations(deviceCode: string, stations: string[]): Promise<any> {
  return http.post("/io-module/stations/save", { deviceCode, stations }).then((r) => r.data);
}

export function ioEngineStatus(deviceCode?: string): Promise<IoEngineStatus> {
  return http.get("/io-module/engine", { params: { deviceCode } }).then(unwrap);
}

// ==================== 审计日志 ====================
export function getAuditLogs(params: {
  page?: number;
  size?: number;
  operator?: string;
  operateType?: string;
  targetType?: string;
  startTime?: string;
  endTime?: string;
}): Promise<AuditPageResult> {
  return http.get("/audit-log/list", { params }).then(unwrap);
}
