// ===== PLC 设备 =====
export interface PlcDevice {
  id: number;
  deviceCode: string;
  deviceName: string;
  productCode?: string | null;
  ip: string;
  port: number;
  rack?: number | null;
  slot?: number | null;
  plcType?: string | null;
  protocol: string; // S7 / MODBUS_TCP / MODBUS_IO
  modbusUnitId?: number | null;
  connectTimeout?: number | null;
  receiveTimeout?: number | null;
  enabled: boolean;
  connected: boolean;
  groupName?: string | null;
  remark?: string | null;
  createTime?: any;
  updateTime?: any;
}

// ===== 变量点表 =====
export interface PlcVariable {
  id: number;
  deviceCode: string;
  varName: string;
  varAddress: string;
  dataType: string;
  readWrite: string; // READ / WRITE / READ_WRITE
  writeVerify?: boolean | null;
  pollEnable?: boolean | null;
  pollInterval?: number | null;
  strLength?: number | null;
  remark?: string | null;
  createTime?: any;
  updateTime?: any;
}

// ===== 产品物模型 =====
export interface PlcProduct {
  id?: number;
  productCode: string;
  productName: string;
  protocol: string;
  plcType?: string | null;
  defaultIp?: string | null;
  defaultPort?: number | null;
  defaultRack?: number | null;
  defaultSlot?: number | null;
  defaultUnitId?: number | null;
  defaultPollInterval?: number | null;
  enabled: boolean;
  remark?: string | null;
  createTime?: any;
  updateTime?: any;
}

export interface PlcProductVariable {
  id?: number;
  productCode?: string;
  varName: string;
  varAddress: string;
  dataType: string;
  readWrite?: string | null;
  writeVerify?: boolean | null;
  pollEnable?: boolean | null;
  pollInterval?: number | null;
  strLength?: number | null;
  remark?: string | null;
}

export interface ProductDiff {
  deviceCode: string;
  added: string[];
  modified: { varName: string; fields: string }[];
  deprecated: string[];
}

export interface SyncDiff {
  productCode: string;
  version?: number | null;
  devices: ProductDiff[];
}

// ===== 规则引擎 =====
export interface PlcRule {
  id?: number;
  ruleCode: string;
  ruleName: string;
  enabled: boolean;
  triggerMode: string; // EDGE / LEVEL
  debounceMs?: number | null;
  logicExpr?: string | null;
  holdMs?: number | null;
  cooldownMs?: number | null;
  errorPolicy?: string | null; // FAIL / SKIP
  actionType: string; // WEBHOOK / EVENT / WRITE（逗号分隔）
  actionConfig?: string | null;
  payloadTemplate?: string | null;
  description?: string | null;
  conditionCount?: number;
  createTime?: any;
  updateTime?: any;
}

export interface PlcRuleCondition {
  id?: number;
  ruleId?: number;
  deviceCode: string;
  varName?: string | null;
  varAddress?: string | null;
  dataType?: string | null;
  operator: string; // EQ NE GT GE LT LE TRUE FALSE
  expectedValue?: string | null;
  alias?: string | null;
  bitIndex?: number | null;
  seq?: number | null;
  description?: string | null;
}

export interface PlcRuleWrite {
  id?: number;
  ruleId?: number;
  deviceCode: string;
  varName?: string | null;
  varAddress?: string | null;
  dataType?: string | null;
  writeValue: string;
  seq?: number | null;
  description?: string | null;
}

export interface RuleEvalDetail {
  deviceCode?: string;
  varName?: string;
  varAddress?: string;
  operator?: string;
  expectedValue?: string;
  alias?: string;
  value?: any;
  ok: boolean;
  error?: string;
}

export interface RuleEvalResult {
  ruleCode: string;
  satisfied: boolean;
  captured?: any;
  detail: RuleEvalDetail[];
}

// ===== 规则触发历史 =====
export interface PlcRuleFireHistory {
  id: number;
  ruleCode: string;
  ruleName?: string | null;
  deviceCode?: string | null;
  satisfied: boolean;
  triggered: boolean;
  captured?: string | null;
  detail?: string | null;
  actionType?: string | null;
  createTime?: string | null;
}

// ===== 告警 =====
export interface PlcAlarm {
  id: number;
  ruleCode?: string | null;
  deviceCode?: string | null;
  varName?: string | null;
  alarmLevel: string; // CRITICAL MAJOR MINOR INFO
  alarmType?: string | null;
  alarmStatus: string; // ACTIVE ACK CLOSED SHELVED
  alarmMessage?: string | null;
  snapshotValue?: string | null;
  ackBy?: string | null;
  ackTime?: any;
  ackRemark?: string | null;
  recoveredAt?: any;
  createTime?: any;
  updateTime?: any;
}

export interface AlarmPageResult {
  records: PlcAlarm[];
  total: number;
  page: number;
  size: number;
}

export interface AlarmTodayStats {
  total: number;
  active: number;
}

// ===== 健康统计 =====
export interface PlcHealth {
  deviceCode: string;
  currentStatus: string; // ONLINE / OFFLINE / ERROR
  lastOnlineTime?: any;
  lastOfflineTime?: any;
  connectCount?: number;
  disconnectCount?: number;
  readSuccessCount?: number;
  readTotalCount?: number;
  readSuccessRate?: number;
  writeSuccessCount?: number;
  writeTotalCount?: number;
  writeSuccessRate?: number;
  healthScore?: number;
}

// ===== IO 模块 =====
export interface IoDeviceInfo {
  deviceCode: string;
  deviceName: string;
  ip: string;
  port: number;
  modbusUnitId?: number | null;
  stationMapping: string[];
}

export interface IoEngineStatus {
  deviceCode: string;
  ip?: string;
  port?: number;
  connected: boolean;
  lastPollTime?: any;
  lastError?: string | null;
  stations: { index: number; value: boolean | null; occupied: boolean; station: string }[];
  totalChannels: number;
  occupiedChannels: number;
  idleChannels: number;
}

// ===== 变量值历史 =====
export interface VariableHistoryPoint {
  time: string;
  value: string;
}

export interface VariableHistoryResult {
  deviceCode: string;
  varName: string;
  points: VariableHistoryPoint[];
  total: number;
}

// ===== 审计日志 =====
export interface AuditLogItem {
  id?: number;
  operator?: string | null;
  operateType?: string | null;
  targetType?: string | null;
  description?: string | null;
  requestParams?: string | null;
  afterData?: string | null;
  success?: number; // 1=成功 0=失败
  durationMs?: number;
  errorMessage?: string | null;
  clientIp?: string | null;
  createTime?: any;
}

export interface AuditPageResult {
  records: AuditLogItem[];
  total: number;
  page: number;
  size: number;
}

// ==================== 常量 ====================
export const PLC_PROTOCOLS = ["S7", "MODBUS_TCP", "MODBUS_IO", "RFID"] as const;
export const PLC_PROTOCOL_TEXT: Record<string, string> = {
  S7: "西门子 S7",
  MODBUS_TCP: "Modbus TCP",
  MODBUS_IO: "IO 模块",
  RFID: "RFID 读写器",
};

export const PLC_TYPES = ["S7-1200", "S7-1500", "S7-300", "S7-400", "S7-200", "S7-200_SMART"] as const;

export const PLC_DATA_TYPES = ["BOOL", "INT", "UINT", "DINT", "UDINT", "REAL", "LREAL", "BYTE", "STRING"] as const;

export const PLC_RW_OPTIONS = ["READ", "WRITE", "READ_WRITE"] as const;
export const PLC_RW_TEXT: Record<string, string> = {
  READ: "只读",
  WRITE: "只写",
  READ_WRITE: "读写",
};

export const ALARM_LEVEL_META: Record<string, { label: string; color: string; soft: string }> = {
  CRITICAL: { label: "致命", color: "var(--danger)", soft: "var(--danger-soft)" },
  MAJOR: { label: "严重", color: "var(--warning)", soft: "var(--warning-soft)" },
  MINOR: { label: "一般", color: "var(--info)", soft: "var(--info-soft)" },
  INFO: { label: "提示", color: "var(--text-muted)", soft: "var(--surface-3)" },
};

export const ALARM_STATUS_META: Record<string, { label: string; cls: string }> = {
  ACTIVE: { label: "活动", cls: "badge-danger" },
  ACK: { label: "已确认", cls: "badge-warning" },
  CLOSED: { label: "已关闭", cls: "badge-muted" },
  SHELVED: { label: "已静默", cls: "badge-info" },
};

export const ALARM_TYPE_TEXT: Record<string, string> = {
  OVER_LIMIT: "超限",
  COMM_FAIL: "通信失败",
  STUCK: "卡阻",
  CUSTOM: "自定义",
};

export const RULE_TRIGGER_MODES = ["EDGE", "LEVEL"] as const;
export const RULE_TRIGGER_TEXT: Record<string, string> = {
  EDGE: "边沿触发",
  LEVEL: "电平触发",
};

export const RULE_ERROR_POLICIES = ["FAIL", "SKIP"] as const;

export const RULE_OPERATORS = ["EQ", "NE", "GT", "GE", "LT", "LE", "TRUE", "FALSE"] as const;
export const RULE_OPERATOR_TEXT: Record<string, string> = {
  EQ: "等于",
  NE: "不等于",
  GT: "大于",
  GE: "大于等于",
  LT: "小于",
  LE: "小于等于",
  TRUE: "为真",
  FALSE: "为假",
};

export const AUDIT_OPERATE_TYPES = ["SAVE", "DELETE", "UPDATE", "IMPORT", "EXPORT", "WRITE", "WRITE_VAR", "GROUP", "CONNECT"] as const;
export const AUDIT_TARGET_TYPES = ["DEVICE", "VARIABLE", "PRODUCT", "RULE", "OTHER"] as const;
