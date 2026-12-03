import {
  Play,
  Flag,
  ArrowRightLeft,
  Radio,
  Zap,
  MoveRight,
  Bot,
  ShieldCheck,
  Search,
  Workflow,
  GitFork,
  GitMerge,
} from "lucide-vue-next";
import type {
  ConditionFieldOption,
  ConditionGroup,
  NodeCategory,
  NodeTypeSchema,
  SearchRule,
  SelectOption,
  SignalConditionRow,
  SignalWriteRow,
} from "@/types/flow";

/**
 * 节点目录（画布左栏面板的唯一事实源）
 * 本目录是后端 StepKindDescriptor 的前端镜像；后端 /graph/node-types 上线后
 * 由 mergeNodeTypes() 覆盖 displayName / ops，实现「新增步骤种类零前端改动」。
 */

export const NODE_CATEGORY_META: Record<
  NodeCategory,
  { label: string; tone: string }
> = {
  trigger: { label: "触发", tone: "var(--text-muted)" },
  vehicle: { label: "车辆动作", tone: "var(--primary)" },
  signal: { label: "信号交互", tone: "var(--warning)" },
  conveyor: { label: "输送搬运", tone: "var(--success)" },
  device: { label: "设备搬运", tone: "var(--info)" },
  logic: { label: "逻辑控制", tone: "var(--info)" },
  end: { label: "结束", tone: "var(--text-muted)" },
};

export const POSITION_STATE_OPTIONS: SelectOption[] = [
  { label: "FREE · 空闲无空架", value: "FREE" },
  { label: "HAS_RACK · 有空架无货", value: "HAS_RACK" },
  { label: "HAS_RACK_GOODS · 空架有货", value: "HAS_RACK_GOODS" },
  { label: "LOCKED · 任务锁定中", value: "LOCKED" },
];

export const POSITION_STATE_OPTIONS_OPTIONAL: SelectOption[] = [
  { label: "不校验", value: "" },
  ...POSITION_STATE_OPTIONS,
];

export const VEHICLE_CLASS_OPTIONS: SelectOption[] = [
  { label: "LATENT · 潜伏 AGV", value: "LATENT" },
  { label: "CARRY · 搬运 AGV", value: "CARRY" },
];

/** 候选状态（资源搜索）：LOCKED 不可作为搜索目标，故剔除 */
export const POSITION_STATE_SEARCH_OPTIONS: SelectOption[] = POSITION_STATE_OPTIONS.filter(
  (o) => o.value !== "LOCKED",
);

/** 库区类型：与后端 ZoneType 枚举严格一致（资源搜索仅支持内置库区类型） */
export const ZONE_TYPE_OPTIONS: SelectOption[] = [
  { label: "INBOUND_BUFFER · 入库缓存区", value: "INBOUND_BUFFER" },
  { label: "OUTBOUND_BUFFER · 出库缓存区", value: "OUTBOUND_BUFFER" },
  { label: "OUTBOUND_RACK_BUFFER · 出库空架缓存区", value: "OUTBOUND_RACK_BUFFER" },
  { label: "DOCK · 接驳位", value: "DOCK" },
  { label: "STORAGE · 存储区", value: "STORAGE" },
];

/**
 * 搜索算法：与后端 PositionSearch 常量一一对应（findAndLock*）
 * ANY / SAME_AISLE / SAME_ROW / EXACT_ROW / NEAREST_AISLE / CODE_ASC / CODE_DESC / DESIGNATED / AISLE_DOCK_CONFIG
 */
export const SEARCH_ALGO_OPTIONS: SelectOption[] = [
  { label: "ANY · 首个可用", value: "ANY" },
  { label: "SAME_AISLE · 同巷道不限排", value: "SAME_AISLE" },
  { label: "SAME_ROW · 同巷道同排优先", value: "SAME_ROW" },
  { label: "EXACT_ROW · 仅同巷道同排", value: "EXACT_ROW" },
  { label: "NEAREST_AISLE · 就近巷道扩散", value: "NEAREST_AISLE" },
  { label: "CODE_ASC · 编码升序", value: "CODE_ASC" },
  { label: "CODE_DESC · 编码降序（取远）", value: "CODE_DESC" },
  { label: "DESIGNATED · 指定编码列表", value: "DESIGNATED" },
  {
    label: "AISLE_DOCK_CONFIG · 接驳位配置驱动",
    value: "AISLE_DOCK_CONFIG",
  },
];

/** 需要巷道的算法 */
export const SEARCH_ALGO_NEEDS_AISLE = ["SAME_AISLE", "NEAREST_AISLE", "SAME_ROW", "EXACT_ROW"];
/** 需要排号的算法 */
export const SEARCH_ALGO_NEEDS_ROW = ["SAME_ROW", "EXACT_ROW"];
/**
 * 接驳位配置驱动搜索：按巷道接驳位配置自动选择搜索方式，巷道/排号取当前存储位上下文；
 * 方向角色未填写时取当前流向（INBOUND / OUTBOUND）。
 */
export const SEARCH_ALGO_ROLE = ["AISLE_DOCK_CONFIG"];

/** 搜索方向角色（AISLE_DOCK_CONFIG 专用，留空取当前流向） */
export const SEARCH_ROLE_OPTIONS: SelectOption[] = [
  { label: "跟随当前流向", value: "" },
  { label: "INBOUND · 入库", value: "INBOUND" },
  { label: "OUTBOUND · 出库", value: "OUTBOUND" },
];

/** 新建一条搜索规则（默认 ANY） */
export function createSearchRule(): SearchRule {
  return {
    algo: "ANY",
    aisle: "",
    rowNo: "",
    codes: "",
    role: "",
    zoneType: "",
    expectState: "",
  };
}

/** 新建一条信号等待条件（默认 LEVEL / 期望 1） */
export function createSignalCondition(): SignalConditionRow {
  return { device: "", tag: "", expect: "1", mode: "LEVEL" };
}

/** 新建一条信号写入项（默认保持写入） */
export function createSignalWrite(): SignalWriteRow {
  return { device: "", tag: "", value: "1", pulseMs: "" };
}

const POS_STATE_FIELD = (key: string, label: string, hint?: string) => ({
  key,
  label,
  type: "select" as const,
  options: POSITION_STATE_OPTIONS_OPTIONAL,
  hint,
});

export const NODE_CATALOG: NodeTypeSchema[] = [
  {
    type: "START",
    displayName: "任务触发",
    category: "trigger",
    icon: Play,
    desc: "编排入口，策略被调用时从这里开始",
    emitsStep: false,
    tone: "var(--text-muted)",
    pinned: true,
    singleton: true,
    params: [],
  },
  {
    type: "VEHICLE_MOVE",
    displayName: "车辆搬运",
    category: "vehicle",
    icon: ArrowRightLeft,
    desc: "下发一次 RCS 运输任务并等待回调",
    emitsStep: true,
    stepKind: "VEHICLE_MOVE",
    tone: "var(--primary)",
    params: [
      {
        key: "vehicleClass",
        label: "车辆品类",
        type: "select",
        options: VEHICLE_CLASS_OPTIONS,
        required: true,
      },
      {
        key: "fromPosition",
        label: "起点位置",
        type: "text",
        placeholder: "$source 或具体库位编码",
        hint: "支持 $source / $target / $rowNo / $sourceZone / $targetZone 等运行期变量",
        required: true,
      },
      {
        key: "toPosition",
        label: "目标位置",
        type: "text",
        placeholder: "$target 或具体库位编码",
        required: true,
      },
      {
        key: "storageAisleCode",
        label: "仓储位巷道",
        type: "text",
        placeholder: "留空则不参与蓄单池巷道优先调度",
      },
      POS_STATE_FIELD("expectFromState", "前置·起点状态", "可填 $sourceExpect 引用流向规则"),
      POS_STATE_FIELD("expectToState", "前置·目标状态", "可填 $targetExpect 引用流向规则"),
      POS_STATE_FIELD(
        "afterFromState",
        "完成后·起点变为",
        "可填 $sourceAfter 引用流向规则（入库保留空架 / 出库清空）",
      ),
      POS_STATE_FIELD("afterToState", "完成后·目标变为", "可填 $targetAfter 引用流向规则"),
      {
        key: "maxHeight",
        label: "最大堆高",
        type: "number",
        placeholder: "0 表示不限制",
        unit: "层",
      },
    ],
  },
  {
    type: "SIGNAL_WAIT",
    displayName: "信号等待",
    category: "signal",
    icon: Radio,
    desc: "等待 PLC 点位满足期望值，不占用车辆",
    emitsStep: true,
    stepKind: "SIGNAL_WAIT",
    tone: "var(--warning)",
    params: [
      { key: "device", label: "PLC 设备编码", type: "select", dynamicOptions: "plcDevices", required: true },
      { key: "tag", label: "点位名称 tag", type: "select", dynamicOptions: "plcVariables", required: true, hint: "按所选设备过滤点表" },
      {
        key: "expect",
        label: "期望值",
        type: "text",
        placeholder: "1",
        defaultValue: "1",
        required: true,
      },
      {
        key: "mode",
        label: "判定方式",
        type: "select",
        defaultValue: "LEVEL",
        options: [
          { label: "LEVEL · 电平保持", value: "LEVEL" },
          { label: "EDGE · 边沿触发", value: "EDGE" },
        ],
      },
      {
        key: "timeout",
        label: "超时时长",
        type: "text",
        placeholder: "PT10M",
        defaultValue: "PT10M",
        hint: "ISO-8601 时长格式，如 PT30S / PT10M",
        required: true,
      },
      {
        key: "onTimeout",
        label: "超时处理",
        type: "select",
        defaultValue: "SUSPEND",
        options: [
          { label: "SUSPEND · 挂起待人工", value: "SUSPEND" },
          { label: "FAIL · 直接失败", value: "FAIL" },
        ],
      },
      {
        key: "fanout",
        label: "完成后广播",
        type: "switch",
        defaultValue: false,
        hint: "开启后信号满足时会通知蓄单池继续编排",
      },
      {
        key: "logic",
        label: "多条件逻辑",
        type: "select",
        defaultValue: "ALL",
        options: [
          { label: "ALL · 全部满足才继续", value: "ALL" },
          { label: "ANY · 任一满足即继续", value: "ANY" },
        ],
        hint: "仅在下方「等待条件」非空时生效",
      },
      {
        key: "conditions",
        label: "等待条件（多信号）",
        type: "signalConditions",
        hint: "留空则使用上方单信号配置；添加条件后同时监听全部点位，覆盖上方单信号配置",
      },
    ],
  },
  {
    type: "SIGNAL_WRITE",
    displayName: "信号写入",
    category: "signal",
    icon: Zap,
    desc: "向 PLC 点位写值（如亮灯 / 放行）",
    emitsStep: true,
    stepKind: "SIGNAL_WRITE",
    tone: "var(--warning)",
    params: [
      { key: "device", label: "PLC 设备编码", type: "select", dynamicOptions: "plcDevices", required: true },
      { key: "tag", label: "点位名称 tag", type: "select", dynamicOptions: "plcVariables", required: true, hint: "按所选设备过滤点表" },
      { key: "value", label: "写入值", type: "text", required: true },
      {
        key: "pulseMs",
        label: "脉冲时长",
        type: "number",
        placeholder: "0 表示常置",
        hint: "大于 0 时写值后自动恢复原值",
        unit: "ms",
      },
      {
        key: "verify",
        label: "写入后回读校验",
        type: "switch",
        defaultValue: true,
      },
      {
        key: "writes",
        label: "批量写入（多信号）",
        type: "signalWrites",
        hint: "留空则使用上方单写配置；添加写入项后按列表顺序逐条下发，覆盖上方单写配置。任一条失败整步失败",
      },
    ],
  },
  {
    type: "CONVEYOR_MOVE",
    displayName: "输送线搬运",
    category: "conveyor",
    icon: MoveRight,
    desc: "向输送线 PLC 下发启动指令并等待到位信号，不占用车辆",
    emitsStep: true,
    stepKind: "CONVEYOR_MOVE",
    tone: "var(--success)",
    params: [
      {
        key: "device",
        label: "输送线 PLC 设备",
        type: "select",
        dynamicOptions: "plcDevices",
        required: true,
      },
      {
        key: "startTag",
        label: "启动点位",
        type: "select",
        dynamicOptions: "plcVariables",
        required: true,
        hint: "按所选设备过滤点表；写启动值即启动输送线",
      },
      {
        key: "startValue",
        label: "启动写入值",
        type: "text",
        placeholder: "1",
        defaultValue: "1",
      },
      {
        key: "startPulseMs",
        label: "启动脉冲时长",
        type: "number",
        placeholder: "0 表示常置",
        hint: "大于 0 时写启动值后自动恢复原值",
        unit: "ms",
      },
      {
        key: "doneTag",
        label: "到位点位",
        type: "select",
        dynamicOptions: "plcVariables",
        required: true,
        hint: "货物到达目标后置位的到位信号",
      },
      {
        key: "doneExpect",
        label: "到位期望值",
        type: "text",
        placeholder: "1",
        defaultValue: "1",
      },
      {
        key: "timeout",
        label: "到位超时时长",
        type: "text",
        placeholder: "PT10M",
        defaultValue: "PT10M",
        hint: "ISO-8601 时长格式，如 PT30S / PT10M；必填防永久等待",
        required: true,
      },
      {
        key: "onTimeout",
        label: "超时处理",
        type: "select",
        defaultValue: "SUSPEND",
        options: [
          { label: "SUSPEND · 挂起待人工", value: "SUSPEND" },
          { label: "FAIL · 直接失败", value: "FAIL" },
        ],
      },
      {
        key: "fanout",
        label: "到位后广播",
        type: "switch",
        defaultValue: false,
        hint: "开启后到位信号满足时会通知蓄单池继续编排",
      },
    ],
  },
  {
    type: "DEVICE_MOVE",
    displayName: "设备搬运",
    category: "device",
    icon: Bot,
    desc: "向固定式设备（堆垛机/穿梭车/提升机）下发搬运任务并等待回调，不占用车辆",
    emitsStep: true,
    stepKind: "DEVICE_MOVE",
    tone: "var(--info)",
    params: [
      {
        key: "device",
        label: "设备实例编码",
        type: "text",
        placeholder: "STACKER-01",
        hint: "对应 RCS 配置页的实例 key（决定驱动协议与地址）；留空走默认实例。支持 $变量",
        required: true,
      },
      {
        key: "command",
        label: "动作编码",
        type: "text",
        placeholder: "MOVE / PICK / PUT",
        hint: "写入下发报文的 type 字段，协议无关；厂商字段映射由驱动适配。支持 $变量",
        required: true,
      },
      {
        key: "fromPosition",
        label: "起点位置",
        type: "text",
        placeholder: "$source 或具体库位编码",
        hint: "可选；留空取当前核心位。支持 $source / $target 等运行期变量",
      },
      {
        key: "toPosition",
        label: "目标位置",
        type: "text",
        placeholder: "$target 或具体库位编码",
        hint: "可选；留空取当前核心位",
      },
      {
        key: "storageAisleCode",
        label: "仓储位巷道",
        type: "text",
        placeholder: "留空则不参与蓄单池巷道优先调度",
      },
      POS_STATE_FIELD("expectFromState", "前置·起点状态"),
      POS_STATE_FIELD("expectToState", "前置·目标状态"),
      POS_STATE_FIELD("afterFromState", "完成后·起点变为"),
      POS_STATE_FIELD("afterToState", "完成后·目标变为"),
    ],
  },
  {
    type: "GUARD",
    displayName: "条件守卫",
    category: "logic",
    icon: ShieldCheck,
    desc: "不满足则本策略让位（交给链上下一个策略）",
    emitsStep: false,
    tone: "var(--info)",
    params: [
      { key: "condition", label: "条件表达式", type: "condition" },
      {
        key: "failAction",
        label: "不满足时",
        type: "select",
        defaultValue: "yield",
        options: [
          { label: "让位给链上下一个策略", value: "yield" },
          { label: "直接判定任务失败", value: "fail" },
        ],
      },
    ],
  },
  {
    type: "RUNTIME_GUARD",
    displayName: "运行期分支",
    category: "logic",
    icon: GitFork,
    desc: "任务执行时按实时条件择一分支继续（检测 NG 走异常处置、OK 走主线），条件可读 PLC 信号点位，需汇聚到并行汇聚节点",
    emitsStep: true,
    stepKind: "RUNTIME_GUARD",
    tone: "var(--info)",
    params: [
      { key: "condition", label: "条件表达式", type: "condition" },
      {
        key: "onEvalError",
        label: "求值异常时",
        type: "select",
        defaultValue: "FAIL",
        options: [
          { label: "FAIL · 判定步骤失败", value: "FAIL" },
          { label: "FALSE · 按不满足分支继续", value: "FALSE" },
        ],
        hint: "表达式语法/求值出错时的兜底策略",
      },
    ],
  },
  {
    type: "TARGET_SEARCH",
    displayName: "资源搜索",
    category: "logic",
    icon: Search,
    desc: "编排期在指定库区搜索候选库位并预锁（对应 findAndLock）",
    emitsStep: false,
    tone: "var(--success)",
    params: [
      {
        key: "zoneType",
        label: "目标库区类型",
        type: "select",
        options: ZONE_TYPE_OPTIONS,
        defaultValue: "OUTBOUND_BUFFER",
        required: true,
      },
      {
        key: "expectState",
        label: "候选状态",
        type: "select",
        options: POSITION_STATE_SEARCH_OPTIONS,
        defaultValue: "FREE",
        required: true,
        hint: "不含 LOCKED（锁定中的库位不可被搜索）",
      },
      {
        key: "rules",
        label: "搜索规则链（多级降级）",
        type: "rules",
        required: true,
        hint: "按顺序依次尝试，首个命中即停止；全部未命中则整条策略让位给链上下一条。AISLE_DOCK_CONFIG 按当前存储位巷道的接驳位配置自动选择搜索方式",
      },
      {
        key: "excludes",
        label: "排除库位编码",
        type: "text",
        placeholder: "$source, DOCK_99",
        hint: "逗号/分号/空格分隔，每条规则均生效（可引用 $变量）",
      },
      {
        key: "bindTo",
        label: "结果绑定变量",
        type: "text",
        placeholder: "$target",
        defaultValue: "$target",
        required: true,
        hint: "命中后写入该变量；后续步骤用 $变量 引用，可用 $变量.aisle / $变量.rowNo",
      },
    ],
  },
  {
    type: "PARALLEL_FORK",
    displayName: "并行分叉",
    category: "logic",
    icon: GitFork,
    desc: "开启多条并行分支，各分支同时执行，全部到达汇聚点后继续",
    emitsStep: false,
    tone: "var(--info)",
    params: [],
  },
  {
    type: "PARALLEL_JOIN",
    displayName: "并行汇聚",
    category: "logic",
    icon: GitMerge,
    desc: "等待所有并行分支到达后放行后续主线",
    emitsStep: false,
    tone: "var(--info)",
    params: [],
  },
  {
    type: "SUB_CHAIN",
    displayName: "子流程",
    category: "logic",
    icon: Workflow,
    desc: "内联展开另一张启用中的策略图，复用已有编排（可多层嵌套）",
    emitsStep: false,
    tone: "var(--info)",
    params: [
      {
        key: "strategyName",
        label: "被引用策略",
        type: "select",
        dynamicOptions: "strategies",
        required: true,
        hint: "引用另一张启用中的策略图，编译期在本节点位置内联展开；支持多层嵌套（最深 10 层），禁止循环引用",
      },
    ],
  },
  {
    type: "END",
    displayName: "编排结束",
    category: "end",
    icon: Flag,
    desc: "计划产出结束，交给执行器",
    emitsStep: false,
    tone: "var(--text-muted)",
    pinned: true,
    singleton: true,
    params: [],
  },
];

export function getNodeType(type: string): NodeTypeSchema | undefined {
  return NODE_CATALOG.find((n) => n.type === type);
}

/** 生成节点默认参数（含条件字段的结构化默认值） */
export function createDefaultParams(schema: NodeTypeSchema): Record<string, any> {
  const params: Record<string, any> = {};
  for (const f of schema.params) {
    if (f.type === "condition") {
      params[f.key] = { logic: "AND", rows: [] };
    } else if (f.type === "rules") {
      params[f.key] = [createSearchRule()];
    } else if (f.type === "signalConditions") {
      params[f.key] = [];
    } else if (f.type === "signalWrites") {
      params[f.key] = [];
    } else if (f.type === "switch") {
      params[f.key] = f.defaultValue ?? false;
    } else if (f.type === "number") {
      params[f.key] = f.defaultValue ?? "";
    } else {
      params[f.key] = f.defaultValue ?? "";
    }
  }
  return params;
}

// ===== 守卫条件：白名单字段目录（变量空间 = OrchestrationContext） =====

export const CONDITION_OPS: SelectOption[] = [
  { label: "等于", value: "eq" },
  { label: "不等于", value: "ne" },
  { label: "属于", value: "in" },
  { label: "非空", value: "notEmpty" },
  { label: "为空", value: "isEmpty" },
  { label: "为真", value: "isTrue" },
  { label: "为假", value: "isFalse" },
];

/** 无值运算符：不需要填写值 */
export const VALUELESS_OPS = ["notEmpty", "isEmpty", "isTrue", "isFalse"];

const OPS_WITH_VALUE = ["eq", "ne", "in"];
const OPS_FLAG = ["isTrue", "isFalse"];
const OPS_TEXT = ["eq", "ne", "in", "notEmpty", "isEmpty"];

// ===== 运行期信号条件字段（RUNTIME_GUARD 专用） =====
// 字段值形如 signals['设备码.tag']，由后端 GuardVars.signals 承载点位快照；
// 仅执行到该步时读取一次（快照判定，不等待），需"等信号到位"时前置 SIGNAL_WAIT。
// 比较口径与 SIGNAL_WAIT 一致：PLC 布尔 true/false 归一为 1/0。

/** 信号字段前缀 */
export const SIGNAL_FIELD_PREFIX = "signals['";
/** 信号字段后缀 */
export const SIGNAL_FIELD_SUFFIX = "']";
/** 条件字段下拉中的信号哨兵值（选中后转为 signals['设备码.tag']） */
export const SIGNAL_FIELD_SENTINEL = "__signal__";
/** 信号字段支持的运算符（信号值为字符串，故不含 isTrue/isFalse） */
export const SIGNAL_FIELD_OPS = OPS_TEXT;

export function isSignalField(field: string | undefined): boolean {
  return (
    !!field &&
    field.startsWith(SIGNAL_FIELD_PREFIX) &&
    field.endsWith(SIGNAL_FIELD_SUFFIX)
  );
}

/** 拆分 signals['设备码.tag'] → { device, tag }（按首个 . 切分，与后端解析一致） */
export function splitSignalField(field: string): { device: string; tag: string } {
  if (!isSignalField(field)) return { device: "", tag: "" };
  const key = field.slice(
    SIGNAL_FIELD_PREFIX.length,
    field.length - SIGNAL_FIELD_SUFFIX.length,
  );
  const dot = key.indexOf(".");
  if (dot <= 0) return { device: key, tag: "" };
  return { device: key.slice(0, dot), tag: key.slice(dot + 1) };
}

/** 拼装 signals['设备码.tag']；编辑中的半成品（缺设备/点位）亦可生成 */
export function buildSignalField(device: string, tag: string): string {
  const d = (device ?? "").trim();
  const t = (tag ?? "").trim();
  return `${SIGNAL_FIELD_PREFIX}${d}${t ? "." + t : ""}${SIGNAL_FIELD_SUFFIX}`;
}

/** signals['设备码.tag'] → 人话（画布副标题 / 条件摘要共用） */
export function describeSignalField(field: string): string {
  const { device, tag } = splitSignalField(field);
  if (!device && !tag) return "信号点位";
  return `信号 ${device}${tag ? "." + tag : ""}`;
}

export const CONDITION_FIELDS: ConditionFieldOption[] = [
  {
    value: "direction",
    label: "任务方向",
    ops: OPS_WITH_VALUE,
    options: [
      { label: "INBOUND · 入库", value: "INBOUND" },
      { label: "OUTBOUND · 出库", value: "OUTBOUND" },
      { label: "REPLENISH · 补货", value: "REPLENISH" },
      { label: "MOVE · 移库", value: "MOVE" },
    ],
    hint: "对应 isInboundFlow() / isOutboundFlow()",
  },
  { value: "source.zoneType", label: "起点·库区类型", ops: OPS_TEXT, hint: "如 STORAGE / DOCK / CACHE" },
  { value: "target.zoneType", label: "目标·库区类型", ops: OPS_TEXT },
  {
    value: "source.state",
    label: "起点·库位状态",
    ops: OPS_WITH_VALUE,
    options: POSITION_STATE_OPTIONS,
  },
  {
    value: "target.state",
    label: "目标·库位状态",
    ops: OPS_WITH_VALUE,
    options: POSITION_STATE_OPTIONS,
  },
  {
    value: "source.hasRackGoods",
    label: "起点·载货空架",
    ops: OPS_FLAG,
    hint: "等同 source.state == HAS_RACK_GOODS",
  },
  {
    value: "target.hasRackGoods",
    label: "目标·载货空架",
    ops: OPS_FLAG,
  },
  { value: "target.isStorage", label: "目标在存储区", ops: OPS_FLAG },
  { value: "hasTargetCode", label: "任务已指定目标位", ops: OPS_FLAG },
  { value: "storageAisleCode", label: "仓储位巷道编码", ops: OPS_TEXT },
  { value: "taskType", label: "任务类型", ops: OPS_TEXT, hint: "如 MOVE / CARRY_RACK" },
  {
    value: SIGNAL_FIELD_SENTINEL,
    label: "PLC 信号点位（运行期读取）",
    ops: SIGNAL_FIELD_OPS,
    hint: "选中后填写设备编码 + 点位 tag，运行时读取其当前值；布尔 true 等同 1",
  },
];

export function getConditionField(field: string): ConditionFieldOption | undefined {
  return CONDITION_FIELDS.find((f) => f.value === field);
}

export function getOpLabel(op: string): string {
  return CONDITION_OPS.find((o) => o.value === op)?.label ?? op;
}

/** 条件表达式转人话（画布节点副标题 + 校验提示共用） */
export function describeCondition(cond: ConditionGroup | undefined): string {
  if (!cond || !cond.rows || cond.rows.length === 0) return "未配置条件";
  return cond.rows
    .map((r) => {
      const f = isSignalField(r.field)
        ? describeSignalField(r.field)
        : getConditionField(r.field)?.label ?? r.field;
      const op = getOpLabel(r.op);
      if (VALUELESS_OPS.includes(r.op)) return `${f} ${op}`;
      return `${f} ${op} ${r.value || "?"}`;
    })
    .join(cond.logic === "OR" ? " 或 " : " 且 ");
}

/** 后端节点类型 DTO → 合并进本地目录（后端未上线时本地目录独立工作） */
export interface NodeTypeDTO {
  kind: string;
  displayName?: string;
  requiresVehicle?: boolean;
  availableOps?: string[];
}

export function mergeNodeTypes(
  dtos: NodeTypeDTO[] | null | undefined,
): NodeTypeSchema[] {
  if (!dtos || !Array.isArray(dtos) || dtos.length === 0) return NODE_CATALOG;
  return NODE_CATALOG.map((n) => {
    const dto = dtos.find((d) => d.kind === n.stepKind);
    if (!dto) return n;
    return { ...n, displayName: dto.displayName || n.displayName };
  });
}
