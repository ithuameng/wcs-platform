/**
 * 可视化任务流程设计器 —— 数据模型
 *
 * 契约对齐（逐字段可追溯到后端，前端不臆造）：
 * - StepKind      ← wcs-core  model/StepKind.java        （VEHICLE_MOVE / SIGNAL_WAIT / SIGNAL_WRITE / CONVEYOR_MOVE / DEVICE_MOVE）
 * - VehicleClass  ← wcs-core  model/StepType.java        （LATENT 潜伏AGV / CARRY 搬运AGV）
 * - PositionState ← wcs-core  model/PositionState.java   （FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED）
 * - stepConfig    ← wcs-rule-engine SignalWaitSpec.java / SignalWriteSpec.java / ConveyorMoveSpec.java / DeviceMoveSpec.java
 * - 编译产物       ← wcs-core  model/TaskStep.java        （kind × vehicleClass × stepConfig 正交）
 */

/** 步骤种类：与后端 StepKind 枚举名严格一致 */
export type StepKind =
  | "VEHICLE_MOVE"
  | "SIGNAL_WAIT"
  | "SIGNAL_WRITE"
  | "CONVEYOR_MOVE"
  | "DEVICE_MOVE"
  | "RUNTIME_GUARD";

/** 车辆品类：与后端 StepType 枚举名严格一致 */
export type VehicleClass = "LATENT" | "CARRY";

/** 库位状态：与后端 PositionState 枚举名严格一致 */
export type PositionState = "FREE" | "HAS_RACK" | "HAS_RACK_GOODS" | "LOCKED";

/** 节点分类（面板分组 + 配色） */
export type NodeCategory = "trigger" | "vehicle" | "signal" | "conveyor" | "device" | "logic" | "end";

export interface SelectOption {
  label: string;
  value: string;
}

/**
 * 资源搜索规则（TARGET_SEARCH 节点的 rules 数组元素）
 *
 * 契约对齐后端 PlanGraphCompiler.parseRules / PositionSearch.Rule：
 * 所有字段均支持 $变量。
 * - algo      ：搜索算法（ANY / SAME_AISLE / SAME_ROW / EXACT_ROW / NEAREST_AISLE / CODE_ASC / CODE_DESC / DESIGNATED / AISLE_DOCK_CONFIG）
 * - aisle     ：巷道编码（排级 / 巷道级算法必填，可填 $aisle）
 * - rowNo     ：排号（排级算法必填）
 * - codes     ：指定编码列表（DESIGNATED 必填，逗号/分号/空格分隔）
 * - role      ：AISLE_DOCK_CONFIG 专用方向角色（INBOUND / OUTBOUND，留空取当前流向）
 * - zoneType  ：规则级库区覆盖（留空用节点级 zoneType，用于跨库区降级）
 * - expectState：规则级候选状态覆盖（留空用节点级 expectState）
 */
export interface SearchRule {
  algo: string;
  aisle: string;
  rowNo: string;
  codes: string;
  role?: string;
  zoneType?: string;
  expectState?: string;
}

/** 信号等待的单条条件（对齐后端 SignalWaitSpec.Condition） */
export interface SignalConditionRow {
  device: string;
  tag: string;
  expect: string;
  mode?: string;
}

/** 信号写入的单条写入（对齐后端 SignalWriteSpec.WriteItem） */
export interface SignalWriteRow {
  device: string;
  tag: string;
  value: string;
  pulseMs?: number | string;
}

/** 节点参数字段声明（决定属性面板渲染形态） */
export interface ParamFieldSchema {
  key: string;
  label: string;
  type:
    | "text"
    | "number"
    | "select"
    | "switch"
    | "textarea"
    | "condition"
    | "rules"
    | "signalConditions"
    | "signalWrites";
  options?: SelectOption[];
  placeholder?: string;
  hint?: string;
  defaultValue?: string | number | boolean;
  required?: boolean;
  /** 仅当依赖字段命中给定值时才显示（联动收起） */
  showWhen?: { key: string; in: Array<string | number | boolean | null> };
  /** number 类型的单位后缀 */
  unit?: string;
  /** 动态下拉数据源（由设计器从数据库加载；保留当前值作为兜底选项） */
  dynamicOptions?: "plcDevices" | "plcVariables" | "strategies";
}

/** 节点类型声明（画布节点面板的唯一事实源） */
export interface NodeTypeSchema {
  /** 节点类型标识（同时也是 StepKind，或逻辑节点名） */
  type: string;
  displayName: string;
  category: NodeCategory;
  /** lucide 图标组件 */
  icon: any;
  desc: string;
  /** 是否产出 TaskStep（触发器 / 守卫 / 结束节点不产出） */
  emitsStep: boolean;
  /** 产出步骤时的 StepKind */
  stepKind?: StepKind;
  tone: string;
  params: ParamFieldSchema[];
  /** 画布上不可删除（触发器 / 结束） */
  pinned?: boolean;
  /** 单例（图上只允许一个） */
  singleton?: boolean;
}

// ===== 守卫条件 DSL（白名单式三元组，非自由脚本） =====
// 变量空间 = OrchestrationContext 的查询能力，后端求值，前端只负责编排与校验。

export interface ConditionRow {
  field: string;
  op: string;
  value: string;
}

export interface ConditionGroup {
  logic: "AND" | "OR";
  rows: ConditionRow[];
}

/** 条件字段目录（渲染成字段下拉，避免手写字段名拼错） */
export interface ConditionFieldOption {
  value: string;
  label: string;
  /** 可选取值范围；未提供则该字段自由文本输入 */
  options?: SelectOption[];
  /** 该字段支持的运算符 */
  ops: string[];
  hint?: string;
}

// ===== 图定义（画布唯一的存储格式） =====

export interface GraphNodeDef {
  nodeId: string;
  nodeType: string;
  label: string;
  position: { x: number; y: number };
  params: Record<string, any>;
}

/** 出边语义：
 * - always：无条件（步骤之间的串联）
 * - pass  ：守卫「条件满足」分支
 * - fail  ：守卫「条件不满足」分支（zhiwei 让位 return null / 或直接失败）
 */
export type EdgeSemantic = "always" | "pass" | "fail";

export interface GraphEdgeDef {
  edgeId: string;
  source: string;
  target: string;
  on: EdgeSemantic;
}

/** 图级参数：把原先写死在 application.yml 的配置收敛为图的输入 */
export interface GraphParamDef {
  key: string;
  label: string;
  value: string;
}

export interface PlanGraphDefinition {
  graphCode: string;
  strategyName: string;
  displayName: string;
  directionCode: string;
  description: string;
  graphParams: GraphParamDef[];
  nodes: GraphNodeDef[];
  edges: GraphEdgeDef[];
}

// ===== 编译产物（与后端 TaskPlan / TaskStep 对齐） =====

export interface CompiledStep {
  stepNo: number;
  nodeId: string;
  label: string;
  kind: StepKind;
  vehicleClass: string | null;
  fromPosition: string | null;
  toPosition: string | null;
  expectFromState: PositionState | null;
  expectToState: PositionState | null;
  afterFromState: PositionState | null;
  afterToState: PositionState | null;
  storageAisleCode: string | null;
  stepConfig: Record<string, any> | null;
  /** 并行组ID（并行汇聚算子）：同一 fork/join 内步骤共享；null 表示串行步骤 */
  parallelGroup: string | null;
  /** 分支序号（0 起）；仅并行组内有效，串行步骤恒为 0 */
  branchNo: number;
}

/** 守卫声明：编译进计划后由策略在 build() 开头求值，不满足即让位/失败 */
export interface GuardSpec {
  nodeId: string;
  label: string;
  condition: ConditionGroup;
  onFail: "yield" | "fail";
}

export interface Diagnostic {
  level: "error" | "warning";
  nodeId?: string;
  message: string;
}

export interface CompileResult {
  ok: boolean;
  steps: CompiledStep[];
  guards: GuardSpec[];
  diagnostics: Diagnostic[];
}
