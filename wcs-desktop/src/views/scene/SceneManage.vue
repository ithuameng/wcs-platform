<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from "vue";
import {
  Plus,
  ArrowLeft,
  Save,
  Pencil,
  Trash2,
  Zap,
  X,
  Search,
  CircleCheck,
  ChevronDown,
  Bot,
  Truck,
  PackageOpen,
  PackageCheck,
  ArrowLeftRight,
  RefreshCw,
  Layers,
  Gauge,
  Map,
  Workflow,
  Globe,
  Link2,
  Activity,
  Box,
  AlertTriangle,
} from "lucide-vue-next";
import {
  listScenes,
  listStrategies,
  saveScene,
  activateSceneByCode,
  deleteScene,
  validateScene,
} from "@/api/scene";
import type { SceneConfig, StrategyMeta, ValidateIssue, FlowRule } from "@/api/scene";
import { listActiveDirections } from "@/api/directions";
import type { Direction } from "@/api/directions";
import { toast } from "@/composables/useToast";
import { confirm, useConfirm } from "@/composables/useConfirm";
import ConfirmModal from "@/components/ConfirmModal.vue";
import EmptyState from "@/components/EmptyState.vue";
import DropdownSelect from "@/components/DropdownSelect.vue";
import { ZONE_OPTIONS, POSITION_STATE_OPTIONS, POSITION_STATE_TEXT } from "@/types";
const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

type View = "list" | "detail";

const view = ref<View>("list");
const scenes = ref<SceneConfig[]>([]);
const strategies = ref<StrategyMeta[]>([]);
const directions = ref<Direction[]>([]);
const activeSceneCode = ref("");

const currentSceneCode = ref("");
const isEditing = ref(false);
const isNewScene = ref(false);

const form = reactive<Record<string, any>>(blankForm());
const flowRules = reactive<Record<string, FlowRule>>({});
const inboundLabels = reactive<Record<string, string>>({});

// 任务流向规则：区域下拉选项（ZoneType 枚举）与状态下拉选项（货位状态枚举）
const zoneOptions = computed(() => ZONE_OPTIONS.map((z) => ({ value: z.code, label: z.label })));
const STATE_COLORS: Record<string, string> = {
  FREE: "#9ca3af", // 空闲-灰
  HAS_RACK: "#3b82f6", // 有空架无货-蓝
  HAS_RACK_GOODS: "#22c55e", // 有货-绿
  LOCKED: "#f59e0b", // 锁定-橘黄
};
const stateOptions = computed(() =>
  POSITION_STATE_OPTIONS.map((s) => ({ value: s, label: POSITION_STATE_TEXT[s], color: STATE_COLORS[s] }))
);
const DOCK_STRATEGY_TEXT: Record<string, string> = {
  NORMAL: "正常两段式（潜伏+搬运经接驳位）",
  SKIP: "跳过接驳位",
  NO_DOCK: "无接驳位仓库",
};
/** 查看态摘要：补偿配置文案 */
const COMPENSATION_MODE_TEXT: Record<string, string> = {
  NONE: "不补偿",
  AUTO: "自动补偿",
  MANUAL: "人工补偿",
};
const COMPENSATION_MODE_DESC: Record<string, string> = {
  NONE: "失败即回传，货留车上人工处理",
  AUTO: "失败即自动下发反向搬运",
  MANUAL: "失败后挂起，等人工决策去向",
};
const COMPENSATION_TARGET_TEXT: Record<string, string> = {
  ORIGIN: "退回原货位",
  ABNORMAL_AREA: "送异常区",
  HOLD: "原地待人工",
};
const COMPENSATION_TARGET_DESC: Record<string, string> = {
  ORIGIN: "账实不变，对 WMS 无影响",
  ABNORMAL_AREA: "货位变化，需回传 WMS",
  HOLD: "保持车上，等人工处理",
};

function setFlowRule(tt: string, key: keyof FlowRule, val: string | string[]) {
  const rule = flowRules[tt];
  if (!rule) return;
  if (key === "sourceZones") {
    // 源位区域变化时自动同步任务标签：新增区域补默认值，移除区域清理标签
    const zones = (val as string[]) || [];
    const labels = (rule.taskLabels || {}) as Record<string, string>;
    const next: Record<string, string> = {};
    for (const z of zones) next[z] = labels[z] || z;
    (rule as any).taskLabels = next;
  }
  (rule as any)[key] = val;
}

// ==================== 数据加载 ====================

function blankForm() {
  return {
    sceneCode: "",
    sceneName: "",
    description: "",
    latentEnabled: true,
    carryEnabled: true,
    inboundEnabled: true,
    outboundEnabled: true,
    moveEnabled: true,
    replenishEnabled: false,
    inboundStrategyChain: [] as string[],
    outboundStrategyChain: [] as string[],
    replenishStrategyChain: [] as string[],
    moveStrategyChain: [] as string[],
    enabledDirections: [] as string[],
    strategyChains: {} as Record<string, string[]>,
    directAisles: "",
    globalDirect: false,
    dockStrategy: "NORMAL",
    noRackMode: false,
    compensationMode: "NONE",
    compensationTarget: "ORIGIN",
    replenishAutoStart: false,
    replenishThreshold: 3,
    replenishIntervalSec: 30,
    orderPoolEnabled: false,
    accumulationSeconds: 300,
    maxActiveChannels: 1,
    maxWaitMinutes: 30,
    retryIntervalMs: 3000,
    timeoutCheckIntervalMs: 30000,
    aislePriorityEnabled: false,
    aislePriorityMaxWaitMs: 600000,
    hotAisleEnabled: false,
    highPriorityAisles: "",
    hotAisleBoostFactor: 2,
  };
}

function defaultFlowRules(): Record<string, FlowRule> {
  return {
    INBOUND: {
      sourceZones: ["INBOUND_BUFFER", "OUTBOUND_BUFFER"],
      targetZones: ["STORAGE"],
      sourceExpect: "HAS_RACK_GOODS",
      targetExpect: "FREE",
      taskLabels: { INBOUND_BUFFER: "入库", OUTBOUND_BUFFER: "余料回库" },
    },
    OUTBOUND: {
      sourceZones: ["STORAGE"],
      targetZones: ["OUTBOUND_BUFFER"],
      sourceExpect: "HAS_RACK_GOODS",
      targetExpect: "FREE",
      taskLabels: { STORAGE: "出库" },
    },
    REPLENISH: {
      sourceZones: ["DOCK", "OUTBOUND_BUFFER"],
      targetZones: ["INBOUND_BUFFER"],
      sourceExpect: "HAS_RACK",
      targetExpect: "FREE",
      taskLabels: { DOCK: "跨区补空架", OUTBOUND_BUFFER: "跨区补空架" },
    },
    MOVE: {
      sourceZones: ["STORAGE"],
      targetZones: ["STORAGE"],
      sourceExpect: "HAS_RACK_GOODS",
      targetExpect: "FREE",
      taskLabels: { STORAGE: "移库" },
    },
  };
}

function defaultInboundLabels(): Record<string, string> {
  return { INBOUND_BUFFER: "入库", OUTBOUND_BUFFER: "余料回库" };
}

/** 新增方向在 taskFlowRules 中可能没有键，补空规则避免 UI 选择被丢弃 */
function ensureFlowRules() {
  for (const code of flowCodes.value) {
    if (!flowRules[code]) {
      flowRules[code] = {
        sourceZones: [], targetZones: [], sourceExpect: "", targetExpect: "", taskLabels: {},
      };
    }
  }
}

async function refreshAll() {
  try {
    const res = await listScenes();
    if (res.success) {
      scenes.value = res.data || [];
      const active = scenes.value.find((s) => s.active);
      activeSceneCode.value = active?.sceneCode || "";
    }
  } catch (e: any) {
    toast("error", e?.message || e);
  }
}

async function fetchStrategies() {
  try {
    const res = await listStrategies();
    if (res.success && Array.isArray(res.data)) {
      strategies.value = res.data.sort((a, b) => a.name.localeCompare(b.name));
    }
  } catch {
    // 接口失败时保持空列表（面板显示"策略列表为空"）
  }
}

// ==================== 视图切换 ====================

function backToList() {
  if (isEditing.value && !isNewScene.value) {
    confirm({
      title: "返回列表",
      message: "当前有未保存的修改，确定返回吗？",
      danger: true,
      confirmText: "返回",
    }).then((ok) => {
      if (ok) doBackToList();
    });
    return;
  }
  doBackToList();
}

function doBackToList() {
  isEditing.value = false;
  isNewScene.value = false;
  currentSceneCode.value = "";
  view.value = "list";
}

function openSceneDetail(code: string) {
  currentSceneCode.value = code;
  isEditing.value = false;
  isNewScene.value = false;
  view.value = "detail";
  loadSceneIntoForm();
}

function openNewScene() {
  createBlankScene();
}

// ==================== 表单填充 ====================

function fillForm(scene: SceneConfig) {
  Object.assign(form, blankForm());
  Object.assign(form, {
    sceneCode: scene.sceneCode || "",
    sceneName: scene.sceneName || "",
    description: scene.description || "",
    latentEnabled: !!scene.latentEnabled,
    carryEnabled: !!scene.carryEnabled,
    inboundEnabled: !!scene.inboundEnabled,
    outboundEnabled: !!scene.outboundEnabled,
    moveEnabled: !!scene.moveEnabled,
    replenishEnabled: !!scene.replenishEnabled,
    inboundStrategyChain: [...(scene.inboundStrategyChain || [])],
    outboundStrategyChain: [...(scene.outboundStrategyChain || [])],
    replenishStrategyChain: [...(scene.replenishStrategyChain || [])],
    moveStrategyChain: [...(scene.moveStrategyChain || [])],
    directAisles: scene.directAisles || "",
    globalDirect: !!scene.globalDirect,
    dockStrategy: scene.dockStrategy || "NORMAL",
    noRackMode: !!scene.noRackMode,
    compensationMode: scene.compensationMode || "NONE",
    compensationTarget: scene.compensationTarget || "ORIGIN",
    replenishAutoStart: !!scene.replenishAutoStart,
    replenishThreshold: scene.replenishThreshold ?? 3,
    replenishIntervalSec: scene.replenishIntervalSec ?? 30,
    orderPoolEnabled: !!scene.orderPoolEnabled,
    accumulationSeconds: scene.accumulationSeconds ?? 300,
    maxActiveChannels: scene.maxActiveChannels ?? 1,
    maxWaitMinutes: scene.maxWaitMinutes ?? 30,
    retryIntervalMs: scene.retryIntervalMs ?? 3000,
    timeoutCheckIntervalMs: scene.timeoutCheckIntervalMs ?? 30000,
    aislePriorityEnabled: !!scene.aislePriorityEnabled,
    aislePriorityMaxWaitMs: scene.aislePriorityMaxWaitMs ?? 600000,
    hotAisleEnabled: !!scene.hotAisleEnabled,
    highPriorityAisles: scene.highPriorityAisles || "",
    hotAisleBoostFactor: scene.hotAisleBoostFactor ?? 2,
  });
  const legacyEnabled: Record<string, boolean> = {
    INBOUND: !!scene.inboundEnabled, OUTBOUND: !!scene.outboundEnabled,
    MOVE: !!scene.moveEnabled, REPLENISH: !!scene.replenishEnabled,
  };
  const enabled = scene.enabledDirections?.length
    ? [...scene.enabledDirections]
    : Object.keys(legacyEnabled).filter((k) => legacyEnabled[k]);
  const chains: Record<string, string[]> = { ...(scene.strategyChains || {}) };
  if (!Object.keys(chains).length) {
    if (scene.inboundStrategyChain?.length) chains.INBOUND = [...scene.inboundStrategyChain];
    if (scene.outboundStrategyChain?.length) chains.OUTBOUND = [...scene.outboundStrategyChain];
    if (scene.replenishStrategyChain?.length) chains.REPLENISH = [...scene.replenishStrategyChain];
    if (scene.moveStrategyChain?.length) chains.MOVE = [...scene.moveStrategyChain];
  }
  form.enabledDirections = enabled;
  form.strategyChains = chains;
  for (const d of directions.value) {
    form[`dir_${d.code}`] = enabled.includes(d.code);
    form[`chain_${d.code}`] = [...(chains[d.code] || [])];
  }
  parseFlowRules(scene.taskFlowRules, scene.inboundTaskLabels);
  syncDirectAisleList(form.directAisles);
}

function parseFlowRules(taskFlowRules?: string, inboundTaskLabels?: string) {
  try {
    const parsed = JSON.parse(taskFlowRules || "{}");
    for (const k of Object.keys(flowRules)) delete flowRules[k];
    Object.assign(flowRules, defaultFlowRules());
    for (const k of Object.keys(parsed)) {
      const r = parsed[k];
      if (r && typeof r === "object") {
        if (!Array.isArray(r.targetZones)) {
          r.targetZones = typeof r.targetZone === "string"
            ? r.targetZone.split(",").map((s: string) => s.trim()).filter(Boolean)
            : [];
        }
        delete r.targetZone;
      }
      flowRules[k] = r;
    }
  } catch {
    Object.assign(flowRules, defaultFlowRules());
  }
  try {
    const parsed = JSON.parse(inboundTaskLabels || "{}");
    for (const k of Object.keys(inboundLabels)) delete inboundLabels[k];
    Object.assign(inboundLabels, defaultInboundLabels());
    for (const k of Object.keys(parsed)) inboundLabels[k] = parsed[k];
  } catch {
    Object.assign(inboundLabels, defaultInboundLabels());
  }
  ensureFlowRules();
}

function loadSceneIntoForm() {
  const scene = scenes.value.find((s) => s.sceneCode === currentSceneCode.value);
  if (scene) fillForm(scene);
}

// ==================== 直运巷道结构化编辑 ====================

const directAisleList = ref<string[]>([]);
const directAisleInput = ref("");

function parseAisles(s: string): string[] {
  return (s.match(/\([^)]*\)/g) || [])
    .map((m) => m.replace(/^\(|\)$/g, "").trim())
    .filter(Boolean);
}

function syncDirectAisleList(raw: string) {
  directAisleList.value = parseAisles(raw);
}

function serializeDirectAisles() {
  form.directAisles = directAisleList.value.map((a) => `(${a})`).join(",");
}

function addDirectAisle() {
  const v = directAisleInput.value.trim().replace(/[()]/g, "");
  if (!v) return;
  if (!/^\d{1,3}(,\d{1,3})?$/.test(v)) {
    return toast("error", "巷道格式应为 数字 或 数字,排号，例如 03 或 03,1");
  }
  if (directAisleList.value.includes(v)) {
    return toast("info", `巷道 (${v}) 已存在`);
  }
  directAisleList.value.push(v);
  directAisleInput.value = "";
  serializeDirectAisles();
}

function removeDirectAisle(i: number) {
  directAisleList.value.splice(i, 1);
  serializeDirectAisles();
}

// ==================== 摘要视图辅助 ====================

function directionLabel(code: string): string {
  return directions.value.find((d) => d.code === code)?.displayName || code;
}

function zoneText(zones?: string[]): string {
  return zones?.length ? zones.join("、") : "—";
}

function stateText(rule?: FlowRule): string {
  const labels: string[] = [];
  if (rule?.sourceExpect) labels.push(`源 ${POSITION_STATE_TEXT[rule.sourceExpect as keyof typeof POSITION_STATE_TEXT] || rule.sourceExpect}`);
  if (rule?.targetExpect) labels.push(`目标 ${POSITION_STATE_TEXT[rule.targetExpect as keyof typeof POSITION_STATE_TEXT] || rule.targetExpect}`);
  return labels.length ? labels.join(" · ") : "—";
}

function labelText(rule?: FlowRule): string {
  const labels = rule?.taskLabels;
  if (!labels || !Object.keys(labels).length) return "—";
  return Object.entries(labels)
    .map(([k, v]) => `${k} → ${v}`)
    .join("；");
}

function sceneById(code: string): SceneConfig | undefined {
  return scenes.value.find((s) => s.sceneCode === code);
}

// ==================== 卡片列表 ====================

function chainSummaryText(s: SceneConfig): string {
  const parts: string[] = [];
  const map = s.strategyChains || {};
  for (const d of directions.value) {
    const names = map[d.code] || [];
    if (names.length) parts.push(`${names.length} 个${d.displayName}策略`);
  }
  if (!parts.length) {
    if (s.inboundStrategyChain?.length) parts.push(`${s.inboundStrategyChain.length} 个入库策略`);
    if (s.outboundStrategyChain?.length) parts.push(`${s.outboundStrategyChain.length} 个出库策略`);
  }
  return parts.length ? parts.join(" · ") : "无策略链";
}

function paramsText(s: SceneConfig): string {
  const parts: string[] = [];
  if (s.orderPoolEnabled) parts.push(`蓄单${s.accumulationSeconds}s`);
  if (s.replenishEnabled && s.replenishAutoStart) parts.push(`自动补架×${s.replenishThreshold}`);
  if (s.maxActiveChannels && s.maxActiveChannels > 1) parts.push(`${s.maxActiveChannels}通道`);
  return parts.join("  ");
}

/** 旧四列方向布尔字段 ↔ 方向编码（enabledDirections 缺失时的回退，与后端 SceneConfig 语义一致） */
const LEGACY_DIR_FIELDS: Record<string, string> = {
  INBOUND: "inboundEnabled",
  OUTBOUND: "outboundEnabled",
  MOVE: "moveEnabled",
  REPLENISH: "replenishEnabled",
};

/** 场景实际启用的任务方向：优先 enabledDirections，为空时回退旧四列布尔 */
function enabledDirsOf(s: SceneConfig): Direction[] {
  const raw = s.enabledDirections;
  const codes: string[] = Array.isArray(raw) && raw.length
    ? raw
    : Object.keys(LEGACY_DIR_FIELDS).filter((c) => !!(s as any)[LEGACY_DIR_FIELDS[c]]);
  return directions.value.filter((d) => codes.includes(d.code));
}

// ==================== 新建场景 ====================

function createBlankScene() {
  Object.assign(form, blankForm());
  // 新增场景时初始化流向规则与任务标签，否则 setFlowRule 因 rule 不存在而丢弃选择
  for (const k of Object.keys(flowRules)) delete flowRules[k];
  Object.assign(flowRules, defaultFlowRules());
  for (const k of Object.keys(inboundLabels)) delete inboundLabels[k];
  Object.assign(inboundLabels, defaultInboundLabels());
  form.enabledDirections = [];
  form.strategyChains = {};
  for (const d of directions.value) {
    form[`dir_${d.code}`] = true;
    form[`chain_${d.code}`] = [];
  }
  ensureFlowRules();
  directAisleList.value = [];
  directAisleInput.value = "";
  isNewScene.value = true;
  isEditing.value = true;
  currentSceneCode.value = "";
  view.value = "detail";
}

// ==================== 能力开关 ====================

const CAP_CARDS: { key: string; label: string; icon: any; cls: string }[] = [
  { key: "latentEnabled", label: "潜伏AGV", icon: Bot, cls: "on-blue" },
  { key: "carryEnabled", label: "搬运AGV", icon: Truck, cls: "on-orange" },
];

/** 方向字典驱动：表单字段用 dir_<CODE> / chain_<CODE> 承载，旧四列仍同步下发以兼容 */
const BUILTIN_ICONS: Record<string, any> = {
  INBOUND: PackageOpen,
  OUTBOUND: PackageCheck,
  REPLENISH: RefreshCw,
  MOVE: ArrowLeftRight,
};
const BUILTIN_COLORS: Record<string, string> = {
  INBOUND: "on-orange",
  OUTBOUND: "on-cyan",
  REPLENISH: "on-pink",
  MOVE: "on-purple",
};

const TASK_CARDS = computed(() => directions.value.map((d) => ({
  key: `dir_${d.code}`,
  label: d.displayName,
  icon: BUILTIN_ICONS[d.code] || Workflow,
  cls: BUILTIN_COLORS[d.code] || "on-blue",
})));

// ==================== 策略链 ====================

const CHAIN_KEYS = computed(() => directions.value.map((d) => ({
  key: `chain_${d.code}`,
  label: `${d.displayName}策略链`,
  icon: BUILTIN_ICONS[d.code] || Workflow,
})));

const flowCodes = computed(() => directions.value.map((d) => d.code));

function getStrategyDisplay(name: string): string {
  const found = strategies.value.find((s) => s.name === name);
  if (found && found.displayName && found.displayName !== name) return found.displayName;
  return name;
}

function strategyCompat(name: string, item?: StrategyMeta) {
  const s = item || strategies.value.find((x) => x.name === name);
  if (!s) return { ok: true };
  const latentOk = !s.needsLatent || form.latentEnabled;
  const carryOk = !s.needsCarry || form.carryEnabled;
  return {
    ok: latentOk && carryOk,
    latentOk,
    carryOk,
    needsLatent: !!s.needsLatent,
    needsCarry: !!s.needsCarry,
    agvTypes: s.agvTypes || "",
  };
}

/** 策略元信息：全部来自后端 /scene/strategies，前端不再维护策略清单字典 */
function metaOf(name: string) {
  const s = strategies.value.find((x) => x.name === name);
  return { steps: (s?.stepCount ?? "?") as number | "?", agvLabel: s?.agvTypes || "自定义" };
}

/** 链节点的小车类型圆点：由后端能力标记（needsLatent/needsCarry）推导 */
function agvDotClass(name: string): string {
  const s = strategies.value.find((x) => x.name === name);
  if (!s) return "";
  if (s.needsLatent && s.needsCarry) return "both";
  if (s.needsLatent) return "latent";
  if (s.needsCarry) return "carry";
  return "";
}

/** 策略图标：按名称语义推导（纯装饰，不参与业务判定；自定义策略统一 🧩） */
function strategyEmoji(s: StrategyMeta): string {
  if (!s?.isBuiltin) return "🧩";
  const n = s.name || "";
  if (n.includes("Inbound")) return "📥";
  if (n.includes("Outbound")) return "📤";
  if (n.includes("Replenish")) return "🔄";
  if (n.includes("Move")) return "↔️";
  return "🚀";
}

const chainDrag = ref<{ key: string; idx: number } | null>(null);
const chainDropConsumed = ref(false);
const paletteDrag = ref<string | null>(null);
const chainHover = ref<string | null>(null);

function onChainNodeDragStart(key: string, idx: number, e: DragEvent) {
  chainDrag.value = { key, idx };
  chainDropConsumed.value = false;
  e.dataTransfer?.setData("text/plain", `chain:${key}:${idx}`);
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "move";
}
function onChainNodeDragEnd() {
  if (!chainDropConsumed.value && chainDrag.value) {
    const { key, idx } = chainDrag.value;
    const list: string[] = form[key];
    if (list && idx < list.length) {
      const name = list[idx];
      list.splice(idx, 1);
      toast("info", `已从策略链移除 "${getStrategyDisplay(name)}"`);
    }
  }
  chainDrag.value = null;
  chainDropConsumed.value = false;
}
function onChainNodeDragOver(e: DragEvent) {
  e.preventDefault();
  if (e.dataTransfer) e.dataTransfer.dropEffect = "move";
}
function onChainNodeDrop(key: string, idx: number, e: DragEvent) {
  e.preventDefault();
  e.stopPropagation();
  const drag = chainDrag.value;
  if (!drag || drag.key !== key || drag.idx === idx) return;
  const list: string[] = form[key];
  if (!list || drag.idx >= list.length) return;
  const [item] = list.splice(drag.idx, 1);
  const targetIdx = drag.idx < idx ? idx - 1 : idx;
  list.splice(targetIdx, 0, item);
  chainDropConsumed.value = true;
  chainDrag.value = null;
}
function removeChainItem(key: string, idx: number) {
  const list: string[] = form[key];
  if (list) list.splice(idx, 1);
}

// ==================== 策略面板 ====================

const GROUP_LABELS: Record<string, string> = {
  INBOUND: "📥 入库策略",
  OUTBOUND: "📤 出库策略",
  REPLENISH: "🔄 补空架策略",
  MOVE: "📦 移库策略",
  UNIVERSAL: "🌐 通用策略",
};
const GROUP_ORDER = computed(() => {
  const base = ["INBOUND", "OUTBOUND", "REPLENISH", "MOVE"];
  const extras = new Set<string>();
  directions.value.forEach((d) => extras.add(d.code));
  strategies.value.forEach((s) => { if (s.taskType) extras.add(s.taskType); });
  const tail = [...extras].filter((c) => !base.includes(c) && c !== "UNIVERSAL");
  return [...base, ...tail, "UNIVERSAL"];
});

const paletteOpen = ref(true);
const paletteSearch = ref("");

const groupedStrategies = computed(() => {
  const groups: Record<string, StrategyMeta[]> = {};
  strategies.value.forEach((s) => {
    const type = s.taskType || "UNIVERSAL";
    if (!groups[type]) groups[type] = [];
    groups[type].push(s);
  });
  return groups;
});

const filteredGroups = computed(() => {
  const q = paletteSearch.value.toLowerCase();
  const result: { type: string; items: StrategyMeta[] }[] = [];
  for (const type of GROUP_ORDER.value) {
    const items = (groupedStrategies.value[type] || []).filter((s) => {
      if (!q) return true;
      return (s.displayName || s.name).toLowerCase().includes(q);
    });
    if (items.length) result.push({ type, items });
  }
  return result;
});

function onPaletteItemDragStart(s: StrategyMeta, e: DragEvent) {
  paletteDrag.value = s.name;
  e.dataTransfer?.setData("text/plain", `palette:${s.name}`);
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "copy";
}
function onPaletteItemDragEnd() {
  paletteDrag.value = null;
}
function onChainCanvasDragOver(key: string, e: DragEvent) {
  e.preventDefault();
  if (e.dataTransfer) e.dataTransfer.dropEffect = "copy";
  chainHover.value = key;
}
function onChainCanvasDragLeave() {
  chainHover.value = null;
}
function onChainCanvasDrop(key: string, e: DragEvent) {
  e.preventDefault();
  chainHover.value = null;
  if (!paletteDrag.value) return;
  if (!form[key]) form[key] = [];
  if (form[key].includes(paletteDrag.value)) {
    toast("info", `"${getStrategyDisplay(paletteDrag.value)}" 已在链中`);
    return;
  }
  form[key].push(paletteDrag.value);
  toast("success", `已添加 "${getStrategyDisplay(paletteDrag.value)}" 到策略链`);
}

// ==================== 策略/伪代码弹窗 ====================

const strategyModalOpen = ref(false);
const strategyModalTarget = ref<string | null>(null);
const strategyModalSearch = ref("");

const sortedStrategies = computed(() => {
  const list = [...strategies.value];
  if (strategyModalSearch.value) {
    const q = strategyModalSearch.value.toLowerCase();
    return list.filter((s) => (s.displayName || s.name).toLowerCase().includes(q));
  }
  return list.sort((a, b) => Number(strategyCompat(a.name, a).ok) - Number(strategyCompat(b.name, b).ok));
});

function showStrategyModal(target: string | null) {
  strategyModalTarget.value = target;
  strategyModalSearch.value = "";
  strategyModalOpen.value = true;
}

function addStrategyFromModal(name: string) {
  const target = strategyModalTarget.value;
  if (!target) return;
  if (!form[target]) form[target] = [];
  if (form[target].includes(name)) {
    toast("info", `策略 "${name}" 已存在`);
    return;
  }
  form[target].push(name);
  toast("success", `已添加策略: ${name}`);
}

// ==================== 校验弹窗 ====================

const validateOpen = ref(false);
const validateIssues = ref<ValidateIssue[]>([]);
const validateErrors = ref(0);
const validateWarnings = ref(0);
let pendingSaveData: any = null;

const issuesList = computed(() => {
  const errors = validateIssues.value.filter((i) => i.severity === "error");
  const warnings = validateIssues.value.filter((i) => i.severity === "warning");
  return [...errors, ...warnings];
});

// ==================== 保存 ====================

function isOn(key: string): boolean {
  return !!form[key];
}

function setTaskLabel(taskType: string, zone: string, label: string) {
  const rule = flowRules[taskType];
  if (!rule) return;
  if (!rule.taskLabels) rule.taskLabels = {};
  const trimmed = label.trim();
  if (trimmed) rule.taskLabels[zone] = trimmed;
  else delete rule.taskLabels[zone];
}

function currentFormData(): any {
  const flowJson = JSON.stringify(flowRules);
  const labelsJson = JSON.stringify(inboundLabels);
  const enabledDirections = directions.value
    .filter((d) => !!form[`dir_${d.code}`])
    .map((d) => d.code);
  const strategyChains: Record<string, string[]> = {};
  for (const d of directions.value) {
    strategyChains[d.code] = [...(form[`chain_${d.code}`] || [])];
  }
  const legacyEnabled = (code: string) => enabledDirections.includes(code);
  return {
    sceneCode: (form.sceneCode || "").trim(),
    sceneName: (form.sceneName || "").trim(),
    description: (form.description || "").trim(),
    latentEnabled: isOn("latentEnabled"),
    carryEnabled: isOn("carryEnabled"),
    inboundEnabled: legacyEnabled("INBOUND"),
    outboundEnabled: legacyEnabled("OUTBOUND"),
    moveEnabled: legacyEnabled("MOVE"),
    replenishEnabled: legacyEnabled("REPLENISH"),
    inboundStrategyChain: strategyChains.INBOUND || [],
    outboundStrategyChain: strategyChains.OUTBOUND || [],
    replenishStrategyChain: strategyChains.REPLENISH || [],
    moveStrategyChain: strategyChains.MOVE || [],
    enabledDirections,
    strategyChains,
    directAisles: (form.directAisles || "").trim(),
    globalDirect: isOn("globalDirect"),
    dockStrategy: form.dockStrategy || "NORMAL",
    noRackMode: isOn("noRackMode"),
    compensationMode: form.compensationMode || "NONE",
    compensationTarget: form.compensationTarget || "ORIGIN",
    replenishAutoStart: isOn("replenishAutoStart"),
    replenishThreshold: parseInt(form.replenishThreshold) || 3,
    replenishIntervalSec: parseInt(form.replenishIntervalSec) || 30,
    orderPoolEnabled: isOn("orderPoolEnabled"),
    accumulationSeconds: parseInt(form.accumulationSeconds) || 300,
    maxActiveChannels: parseInt(form.maxActiveChannels) || 1,
    maxWaitMinutes: parseInt(form.maxWaitMinutes) || 30,
    retryIntervalMs: parseInt(form.retryIntervalMs) || 3000,
    timeoutCheckIntervalMs: parseInt(form.timeoutCheckIntervalMs) || 30000,
    aislePriorityEnabled: isOn("aislePriorityEnabled"),
    aislePriorityMaxWaitMs: parseInt(form.aislePriorityMaxWaitMs) || 600000,
    hotAisleEnabled: isOn("hotAisleEnabled"),
    highPriorityAisles: (form.highPriorityAisles || "").trim(),
    hotAisleBoostFactor: parseInt(form.hotAisleBoostFactor) || 2,
    taskFlowRules: flowJson,
    inboundTaskLabels: labelsJson,
  };
}

async function saveSceneFn() {
  const data = currentFormData();
  if (!data.sceneCode) return toast("error", "场景编码不能为空");
  if (!data.sceneName) return toast("error", "场景名称不能为空");
  if (isNewScene.value && scenes.value.find((s) => s.sceneCode === data.sceneCode)) {
    return toast("error", "场景编码已存在");
  }
  try {
    const vres = await validateScene(data);
    if (vres.success && vres.data?.issues && vres.data.issues.length > 0) {
      pendingSaveData = data;
      validateIssues.value = vres.data.issues;
      validateErrors.value = vres.data.errorCount ?? vres.data.issues.filter((i) => i.severity === "error").length;
      validateWarnings.value = vres.data.warningCount ?? vres.data.issues.filter((i) => i.severity === "warning").length;
      validateOpen.value = true;
      return;
    }
  } catch {
    // 校验接口不可用时直接保存
  }
  await doSaveScene(data);
}

async function doSaveScene(data: any) {
  try {
    const res = await saveScene(data);
    if (res.success) {
      toast("success", `场景 "${data.sceneName}" 已保存`);
      isEditing.value = false;
      isNewScene.value = false;
      await refreshAll();
      currentSceneCode.value = data.sceneCode;
      loadSceneIntoForm();
    } else {
      toast("error", "保存失败: " + (res.message || "未知错误"));
    }
  } catch (e: any) {
    toast("error", "保存失败: " + (e?.message || e));
  }
  validateOpen.value = false;
  pendingSaveData = null;
}

// ==================== 激活 / 删除 ====================

async function activateScene(code: string) {
  const scene = scenes.value.find((s) => s.sceneCode === code);
  const name = scene?.sceneName || code;
  const ok = await confirm({
    title: "确认切换场景",
    message: `确定要激活场景「${name}」吗？切换后所有新任务将使用新场景的规则编排。`,
    danger: true,
    confirmText: "确认切换",
  });
  if (!ok) return;
  try {
    const res = await activateSceneByCode(code);
    if (res.success) {
      toast("success", "场景已切换: " + (res.data?.sceneName || name));
      await refreshAll();
    } else {
      toast("error", "激活失败: " + (res.message || "未知错误"));
    }
  } catch (e: any) {
    toast("error", "激活失败: " + (e?.message || e));
  }
}

// ==================== 分区导航（一次只显示一个分区） ====================

const SEC_NAV = [
  { id: "sec-basic", label: "基本信息", group: "场景定义", icon: Layers },
  { id: "sec-capability", label: "能力与任务", group: "场景定义", icon: Bot },
  { id: "sec-dock", label: "接驳直运", group: "场景定义", icon: Link2 },
  { id: "sec-compensation", label: "失败补偿", group: "场景定义", icon: AlertTriangle },
  { id: "sec-chain", label: "策略链", group: "编排规则", icon: Workflow },
  { id: "sec-flow", label: "流向规则", group: "编排规则", icon: Map },
  { id: "sec-param", label: "调度参数", group: "运行参数", icon: Gauge },
];
const secNavGroups = computed(() => {
  const groups: { name: string; items: (typeof SEC_NAV)[number][] }[] = [];
  for (const s of SEC_NAV) {
    let g = groups.find((x) => x.name === s.group);
    if (!g) {
      g = { name: s.group, items: [] };
      groups.push(g);
    }
    g.items.push(s);
  }
  return groups;
});
const activeSec = ref("sec-basic");

function scrollToSec(id: string) {
  activeSec.value = id;
  // Tab 模式下不再按锚点滚动，仅回到页面顶部
  window.scrollTo({ top: 0, behavior: "smooth" });
}

async function confirmDelete(code: string) {
  const scene = scenes.value.find((s) => s.sceneCode === code);
  if (!scene) return;
  if (scene.active) return toast("error", "不能删除当前激活的场景");
  const ok = await confirm({
    title: "确认删除",
    message: `确定要删除场景「${scene.sceneName}」吗？此操作不可撤销。`,
    danger: true,
    confirmText: "确认删除",
  });
  if (!ok) return;
  try {
    const res = await deleteScene(scene.id!);
    if (res.success) {
      toast("success", `场景 "${scene.sceneName}" 已删除`);
      if (currentSceneCode.value === code) {
        currentSceneCode.value = "";
        doBackToList();
      }
      await refreshAll();
    } else {
      toast("error", "删除失败: " + (res.message || "未知错误"));
    }
  } catch (e: any) {
    toast("error", "删除失败: " + (e?.message || e));
  }
}

// ==================== 快捷键 ====================

function onKeydown(e: KeyboardEvent) {
  if (e.ctrlKey && e.key.toLowerCase() === "s") {
    e.preventDefault();
    if ((isEditing.value || isNewScene.value) && view.value === "detail") saveSceneFn();
  }
  if (e.key === "Escape") {
    if (strategyModalOpen.value) strategyModalOpen.value = false;
    else if (validateOpen.value) validateOpen.value = false;
    else if (view.value === "detail" && isEditing.value) cancelEdit();
  }
}

function enterEdit() {
  isEditing.value = true;
}
function cancelEdit() {
  isEditing.value = false;
  if (isNewScene.value) {
    doBackToList();
    return;
  }
  loadSceneIntoForm();
}

// ==================== 启动 ====================

async function fetchDirections() {
  try {
    const res = await listActiveDirections();
    if (res.success) {
      directions.value = res.data || [];
      ensureFlowRules();
      if (view.value === "detail") loadSceneIntoForm();
    } else {
      toast("error", res.message || "加载任务方向失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "加载任务方向失败");
  }
}

onMounted(() => {
  fetchDirections();
  refreshAll();
  fetchStrategies();
  document.addEventListener("keydown", onKeydown);
});
onBeforeUnmount(() => {
  document.removeEventListener("keydown", onKeydown);
});
</script>

<template>
  <div class="page" :class="{ 'page-empty': view === 'list' && !scenes.length }">
    <!-- ===== 场景配置视图 ===== -->
      <template v-if="view === 'list'">
      <div class="head card">
        <div class="stats head-stats">
          <span class="head-metric"><strong>{{ scenes.length }}</strong> 个场景</span>
          <span class="head-sep" />
          <span class="head-metric">当前激活 <code class="mono">{{ activeSceneCode || "—" }}</code></span>
        </div>
        <div class="filters">
          <button class="btn btn-primary" @click="openNewScene"><Plus :size="15" /> 新建场景</button>
        </div>
      </div>

      <div v-if="scenes.length" class="scene-grid">
        <div
          v-for="(s, i) in scenes"
          :key="s.sceneCode"
          class="scene-card"
          :class="{ active: s.active }"
          @click="openSceneDetail(s.sceneCode)"
        >
          <div class="card-accent-strip"></div>
          <div class="card-body">
            <div class="card-head">
              <div class="card-head-left">
                <span class="card-index">{{ String(i + 1).padStart(2, '0') }}</span>
                <div class="card-name-area">
                  <div class="card-name">{{ s.sceneName }}</div>
                  <div class="card-code mono">{{ s.sceneCode }}</div>
                </div>
              </div>
              <span v-if="s.active" class="card-active-badge">
                <Zap :size="11" /> 激活
              </span>
            </div>

            <div class="card-desc">{{ s.description || '暂无描述' }}</div>

            <div class="card-chips-section">
              <div class="chips-label">能力</div>
              <div class="card-chips">
                <span v-if="s.latentEnabled" class="chip chip-cap chip-latent"><Bot :size="11" /> 潜伏</span>
                <span v-if="s.carryEnabled" class="chip chip-cap chip-carry"><Truck :size="11" /> 搬运</span>
                <span v-for="d in enabledDirsOf(s)" :key="d.code" class="chip chip-cap">
                  <component :is="BUILTIN_ICONS[d.code] || Workflow" :size="11" /> {{ d.displayName }}
                </span>
              </div>
            </div>

            <div class="card-chips-section">
              <div class="chips-label">策略</div>
              <div class="card-chips">
                <span v-if="s.globalDirect" class="chip chip-feat chip-feat-on"><Globe :size="11" /> 全域直运</span>
                <span v-if="s.noRackMode" class="chip chip-feat chip-feat-on"><Box :size="11" /> 固定支架</span>
                <span v-if="s.orderPoolEnabled" class="chip chip-feat chip-feat-on">蓄单池</span>
                <span v-if="s.hotAisleEnabled" class="chip chip-feat chip-feat-on">热力巷道</span>
                <span v-if="s.aislePriorityEnabled" class="chip chip-feat chip-feat-on">巷道优先</span>
                <span v-if="!s.globalDirect && !s.noRackMode && !s.orderPoolEnabled && !s.hotAisleEnabled && !s.aislePriorityEnabled" class="chip chip-feat chip-feat-off">无策略</span>
              </div>
            </div>

            <div class="card-footer">
              <span class="card-summary">
                <span>{{ chainSummaryText(s) }}</span>
                <template v-if="paramsText(s)">
                  <span class="dot-sep" /> <span>{{ paramsText(s) }}</span>
                </template>
              </span>
            </div>
          </div>
        </div>
      </div>

      <EmptyState
        v-if="!scenes.length"
        class="scene-empty"
        title="还没有任何场景"
        hint="点击右上角「新建场景」，创建第一个场景配置"
      />
    </template>

    <!-- ===== 详情 / 编辑 ===== -->
    <template v-else>
      <div class="head card detail-head">
        <div class="stats">
          <button class="btn" @click="backToList()"><ArrowLeft :size="15" /> 返回</button>
          <span class="head-title">{{ isNewScene ? "新建场景" : form.sceneName || currentSceneCode }}</span>
          <span class="badge" :class="currentSceneCode && sceneById(currentSceneCode)?.active ? 'badge-success' : 'badge-muted'">
            {{ currentSceneCode && sceneById(currentSceneCode)?.active ? '当前激活' : '未激活' }}
          </span>
        </div>
        <div class="filters">
          <template v-if="isEditing || isNewScene">
            <button class="btn btn-primary" @click="saveSceneFn"><Save :size="15" /> 保存更改</button>
            <button class="btn" @click="cancelEdit"><X :size="15" /> 取消</button>
          </template>
          <template v-else>
            <button class="btn" @click="enterEdit"><Pencil :size="15" /> 编辑配置</button>
            <button v-if="currentSceneCode && !sceneById(currentSceneCode)?.active" class="btn btn-warn" @click="activateScene(currentSceneCode)">
              <Zap :size="15" /> 激活此场景
            </button>
            <button v-if="currentSceneCode && !sceneById(currentSceneCode)?.active" class="btn btn-danger" @click="confirmDelete(currentSceneCode)">
              <Trash2 :size="15" /> 删除
            </button>
            <button class="btn" @click="showStrategyModal(null)"><Search :size="15" /> 可用策略</button>
          </template>
        </div>
      </div>

      <div class="detail-layout">
        <!-- 左侧分区导航：一次只显示一个分区，避免超长表单 -->
        <nav class="detail-side">
          <div v-for="g in secNavGroups" :key="g.name" class="ds-group">
            <div class="ds-group-label">{{ g.name }}</div>
            <button
              v-for="s in g.items"
              :key="s.id"
              class="ds-item"
              :class="{ active: activeSec === s.id }"
              @click="scrollToSec(s.id)"
            >
              <component :is="s.icon" :size="15" class="ds-ic" />
              <span>{{ s.label }}</span>
            </button>
          </div>
          <div class="ds-foot">
            <span class="ds-foot-key">Ctrl</span> + <span class="ds-foot-key">S</span> 保存
          </div>
        </nav>

        <div class="detail-content">
        <!-- 编辑态：完整表单 -->
        <template v-if="isEditing || isNewScene">
        <div class="detail-main">
          <!-- 基本信息 -->
          <div class="card sec" id="sec-basic" v-show="activeSec === 'sec-basic'">
            <div class="sec-head"><Layers :size="16" class="sec-ic" /> 基本信息</div>
            <div class="form-row">
              <label class="field">
                <span class="field-lbl">场景名称</span>
                <input v-model="form.sceneName" class="input" :disabled="!isEditing && !isNewScene" placeholder="例如：标准入库场景" />
              </label>
              <label class="field">
                <span class="field-lbl">场景编码</span>
                <input v-model="form.sceneCode" class="input" :disabled="(!isNewScene && !isEditing) || (!isNewScene && isEditing)" placeholder="例如：INBOUND_001" />
              </label>
            </div>
            <label class="field field-tall">
              <span class="field-lbl">描述</span>
              <textarea v-model="form.description" class="input" rows="2" :disabled="!isEditing && !isNewScene" placeholder="描述此场景的用途和特点"></textarea>
            </label>
          </div>

          <!-- AGV能力 + 任务开关 -->
          <div class="two-col" id="sec-capability" v-show="activeSec === 'sec-capability'">
            <div class="card sec">
              <div class="sec-head"><Bot :size="16" class="sec-ic" /> AGV 能力</div>
              <div class="cap-grid">
                <div
                  v-for="c in CAP_CARDS"
                  :key="c.key"
                  class="cap-card"
                  :class="{ [c.cls]: form[c.key] }"
                  :style="{ cursor: isEditing || isNewScene ? 'pointer' : 'default' }"
                  @click="isEditing || isNewScene ? form[c.key] = !form[c.key] : null"
                >
              <component :is="c.icon" :size="18" class="cap-icon" /> {{ c.label }}
                </div>
              </div>
            </div>
            <div class="card sec">
              <div class="sec-head"><Activity :size="16" class="sec-ic" /> 任务开关</div>
              <div v-if="TASK_CARDS.length" class="cap-grid">
                <div
                  v-for="c in TASK_CARDS"
                  :key="c.key"
                  class="cap-card"
                  :class="{ [c.cls]: form[c.key] }"
                  :style="{ cursor: isEditing || isNewScene ? 'pointer' : 'default' }"
                  @click="isEditing || isNewScene ? form[c.key] = !form[c.key] : null"
                >
              <component :is="c.icon" :size="18" class="cap-icon" /> {{ c.label }}
                </div>
              </div>
              <div v-else class="cap-empty">当前没有启用中的任务方向，请先到「任务方向 · 方向字典」页启用后再配置</div>
            </div>
          </div>

          <!-- 接驳位 & 直运 -->
          <div class="card sec" id="sec-dock" v-show="activeSec === 'sec-dock'">
            <div class="sec-head"><Link2 :size="16" class="sec-ic" /> 接驳位 &amp; 直运</div>
            <div class="form-row">
              <label class="field dock-field">
                <span class="field-lbl">接驳位策略</span>
                <select v-model="form.dockStrategy" class="input" :disabled="!isEditing && !isNewScene">
                  <option value="NORMAL">NORMAL — 正常两段式（潜伏+搬运经接驳位）</option>
                  <option value="SKIP">SKIP — 跳过接驳位</option>
                  <option value="NO_DOCK">NO_DOCK — 无接驳位仓库</option>
                </select>
              </label>
              <div class="cap-grid inline">
                <div
                  class="cap-card"
                  :class="{ 'on-pink': form.globalDirect }"
                  :style="{ cursor: isEditing || isNewScene ? 'pointer' : 'default' }"
                  @click="isEditing || isNewScene ? form.globalDirect = !form.globalDirect : null"
                >
                  <Globe :size="16" class="cap-icon" /> 全域直运
                  </div>
                  <div
                  class="cap-card"
                  :class="{ 'on-pink': form.noRackMode }"
                  :style="{ cursor: isEditing || isNewScene ? 'pointer' : 'default' }"
                  @click="isEditing || isNewScene ? form.noRackMode = !form.noRackMode : null"
                  >
                  <Box :size="16" class="cap-icon" /> 无移动空架
                  </div>
                  </div>
            </div>
            <div class="field full">
              <span class="field-lbl">直运巷道 <small class="muted">点击标签可移除</small></span>
              <div class="aisle-editor">
                <div class="aisle-chips">
                  <template v-for="(a, i) in directAisleList" :key="a">
                    <span class="aisle-chip" @click="removeDirectAisle(i)" title="点击移除">({{ a }})<span class="aisle-del">✕</span></span>
                  </template>
                  <span v-if="!directAisleList.length" class="aisle-empty">未配置直运巷道</span>
                </div>
                <div class="aisle-add">
                  <input v-model="directAisleInput" class="input" placeholder="巷道号，可选排号：03 或 03,1" @keydown.enter.prevent="addDirectAisle" />
                  <button class="btn btn-xs" @click="addDirectAisle"><Plus :size="12" /> 添加</button>
                </div>
              </div>
            </div>
          </div>

          <!-- 失败补偿 -->
          <div class="card sec" id="sec-compensation" v-show="activeSec === 'sec-compensation'">
            <div class="sec-head"><AlertTriangle :size="16" class="sec-ic" /> 失败补偿 <small class="muted">步骤失败且货已在车上时的去向</small></div>
            <div class="form-row">
              <label class="field">
                <span class="field-lbl">补偿模式</span>
                <select v-model="form.compensationMode" class="input" :disabled="!isEditing && !isNewScene">
                  <option value="NONE">NONE — 不补偿（失败即回传，货留车上人工处理）</option>
                  <option value="AUTO">AUTO — 自动补偿（失败即下发反向搬运）</option>
                  <option value="MANUAL">MANUAL — 人工补偿（失败后挂起等人工决策）</option>
                </select>
              </label>
              <label class="field">
                <span class="field-lbl">补偿落点</span>
                <select
                  v-model="form.compensationTarget"
                  class="input"
                  :disabled="(!isEditing && !isNewScene) || form.compensationMode === 'NONE'"
                >
                  <option value="ORIGIN">ORIGIN — 退回原货位（账实不变）</option>
                  <option value="ABNORMAL_AREA">ABNORMAL_AREA — 送异常区（货位变化需回传）</option>
                  <option value="HOLD">HOLD — 原地待人工</option>
                </select>
              </label>
            </div>
            <div class="hint muted" style="font-size:12px;line-height:1.7;">
              补偿是「反向搬运」而非回滚：取货前失败的步骤不会补偿；补偿只尝试一次，失败自动降级为人工处理。
              选择「送异常区」前需先在库位管理中创建 ABNORMAL_AREA 区域的库位。
            </div>
          </div>

          <!-- 策略链配置 -->
          <div class="card sec chain-sec" id="sec-chain" v-show="activeSec === 'sec-chain'">
            <div class="sec-head">
              <Workflow :size="16" class="sec-ic" /> 策略链配置
              <small class="muted">直运巷道自动使用 DirectCarryStrategy</small>
            </div>
            <div v-if="isEditing || isNewScene" class="chain-layout">
              <div class="chain-main">
                <div v-for="ck in CHAIN_KEYS" :key="ck.key" class="chain-editor">
                  <div class="chain-label"><component :is="ck.icon" :size="14" /> {{ ck.label }}</div>
                  <div
                    class="chain-canvas"
                    :class="{ 'drag-hover': chainHover === ck.key }"
                    @dragover.prevent="onChainCanvasDragOver(ck.key, $event)"
                    @dragleave="onChainCanvasDragLeave"
                    @drop.prevent="onChainCanvasDrop(ck.key, $event)"
                  >
                    <template v-if="form[ck.key].length">
                      <div
                        v-for="(name, idx) in form[ck.key]"
                        :key="name + idx"
                        class="chain-node"
                        :class="{ dragging: chainDrag?.key === ck.key && chainDrag.idx === idx }"
                        :title="name"
                        draggable="true"
                        @dragstart="onChainNodeDragStart(ck.key, idx, $event)"
                        @dragend="onChainNodeDragEnd"
                        @dragover.prevent="onChainNodeDragOver($event)"
                        @drop.prevent="onChainNodeDrop(ck.key, idx, $event)"
                      >
                        <span class="cn-step" :class="['cn-step-' + (idx % 5 + 1), agvDotClass(name) ? '' : '']">
                          {{ idx + 1 }}<span v-if="agvDotClass(name)" class="cn-step-type" :class="agvDotClass(name)" />
                        </span>
                        <div class="cn-info">
                          <span class="cn-name">{{ getStrategyDisplay(name) }}</span>
                          <span class="cn-meta">
                            <span v-if="metaOf(name).steps !== '?'" class="cn-badge" :class="{ warn: !strategyCompat(name).ok }">{{ metaOf(name).steps }} 步</span>
                            <span v-if="metaOf(name).agvLabel" class="cn-agv">AGV · {{ metaOf(name).agvLabel }}</span>
                          </span>
                        </div>
                        <span class="cn-del" title="移除" @click.stop="removeChainItem(ck.key, idx)">✕</span>
                      </div>
                      <span v-for="(_, idx) in form[ck.key]" :key="'arr' + idx" class="chain-arrow" v-show="false" />
                    </template>
                    <span v-else class="chain-canvas-empty">从右侧策略面板拖拽添加到这里</span>
                  </div>
                  <div class="chain-hint" v-if="isEditing || isNewScene">从右侧面板拖入添加，拖出框外移除</div>
                </div>
              </div>

              <!-- 策略面板 -->
              <div class="strategy-palette">
                <div class="palette-head" @click="paletteOpen = !paletteOpen">
                  <Workflow :size="14" class="ph-ic" /> 策略面板 <span class="ph-count">{{ strategies.length }}个</span>
                  <ChevronDown :size="14" class="ph-toggle-icon" :class="{ open: paletteOpen }" />
                </div>
                <div v-show="paletteOpen" class="palette-body">
                  <div class="palette-search">
                    <Search :size="13" />
                    <input v-model="paletteSearch" class="input" placeholder="搜索策略..." />
                  </div>
                  <div v-for="g in filteredGroups" :key="g.type" class="palette-group">
                    <div class="palette-group-label">{{ GROUP_LABELS[g.type] || g.type }}</div>
                    <div
                      v-for="s in g.items"
                      :key="s.name"
                      class="palette-item"
                      :class="{ incompat: !strategyCompat(s.name, s).ok }"
                      :title="(s.description || '') + (strategyCompat(s.name, s).ok ? '' : ' — ⚠不兼容')"
                      draggable="true"
                      @dragstart="onPaletteItemDragStart(s, $event)"
                      @dragend="onPaletteItemDragEnd"
                    >
                      <span class="pi-icon">{{ s.isBuiltin ? "●" : "◇" }}</span>
                      <span class="pi-info">
                        <span class="pi-name">{{ s.displayName || s.name }}</span>
                        <span class="pi-meta">
                          <span v-if="s.stepCount" class="pi-badge">{{ s.stepCount }}步</span>
                          <span v-if="s.agvTypes">{{ s.agvTypes }}</span>
                        </span>
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            </div>


          </div>

          <!-- 任务流向规则 -->
          <div class="card sec" id="sec-flow" v-show="activeSec === 'sec-flow'">
            <div class="sec-head"><Map :size="16" class="sec-ic" /> 任务流向规则 <small class="muted">定义各任务类型的区域映射</small></div>
            <div class="two-col">
              <div v-for="tt in flowCodes" :key="tt" class="flow-rule">
                <div class="flow-rule-title">{{ directionLabel(tt) }} 流向 <small class="muted">{{ tt }}</small></div>
                <div class="form-row">
                  <label class="field">
                    <span class="field-lbl">源位区域</span>
                    <DropdownSelect
                      multiple
                      :options="zoneOptions"
                      :model-value="flowRules[tt]?.sourceZones || []"
                      :disabled="!isEditing && !isNewScene"
                      placeholder="选择源位区域（可多选）"
                      @update:model-value="setFlowRule(tt, 'sourceZones', $event)"
                    />
                  </label>
                  <label class="field">
                    <span class="field-lbl">目标区域</span>
                    <DropdownSelect
                      multiple
                      :options="zoneOptions"
                      :model-value="flowRules[tt]?.targetZones || []"
                      :disabled="!isEditing && !isNewScene"
                      placeholder="选择目标区域（可多选）"
                      @update:model-value="setFlowRule(tt, 'targetZones', $event)"
                    />
                  </label>
                </div>
                <div class="form-row">
                  <label class="field">
                    <span class="field-lbl">源位期望状态</span>
                    <DropdownSelect
                      :options="stateOptions"
                      :model-value="flowRules[tt]?.sourceExpect || ''"
                      :disabled="!isEditing && !isNewScene"
                      placeholder="选择源位期望状态"
                      @update:model-value="setFlowRule(tt, 'sourceExpect', $event)"
                    />
                  </label>
                  <label class="field">
                    <span class="field-lbl">目标期望状态</span>
                    <DropdownSelect
                      :options="stateOptions"
                      :model-value="flowRules[tt]?.targetExpect || ''"
                      :disabled="!isEditing && !isNewScene"
                      placeholder="选择目标期望状态"
                      @update:model-value="setFlowRule(tt, 'targetExpect', $event)"
                    />
                  </label>
                </div>
                <div v-if="isEditing || isNewScene" class="task-labels">
                  <div class="tl-title">任务标签映射（按源位区域）</div>
                  <div class="tl-items">
                    <span v-for="zone in flowRules[tt]?.sourceZones || []" :key="zone" class="tl-item">
                      <span class="tl-zone mono">{{ zone }}:</span>
                      <input class="input tl-input" :value="flowRules[tt]?.taskLabels?.[zone] ?? zone" @change="setTaskLabel(tt, zone, ($event.target as HTMLInputElement).value)" />
                    </span>
                  </div>
                  <small class="muted">标签随源位区域自动同步，可在此按需修改</small>
                </div>
              </div>
            </div>
          </div>

          <!-- 调度参数 -->
          <div class="card sec" id="sec-param" v-show="activeSec === 'sec-param'">
            <div class="sec-head"><Gauge :size="16" class="sec-ic" /> 调度参数</div>
            <div class="param-grid">
              <div class="param-col" :class="{ off: !form.replenishAutoStart }">
                <div class="switch-row">
                  <span class="switch-lbl"><span class="p-ic">🔄</span> 自动补空架</span>
                  <button class="switch" :class="{ on: form.replenishAutoStart }" type="button" @click="form.replenishAutoStart = !form.replenishAutoStart" title="开关自动补空架"><span class="switch-thumb"></span></button>
                </div>
                <div class="param-row">
                  <label class="field">
                    <span class="field-lbl">补空阈值</span>
                    <div class="num-wrap">
                      <input v-model.number="form.replenishThreshold" type="number" class="input num-input" :disabled="!form.replenishAutoStart" />
                      <span class="num-unit">架</span>
                    </div>
                  </label>
                  <label class="field">
                    <span class="field-lbl">检查间隔</span>
                    <div class="num-wrap">
                      <input v-model.number="form.replenishIntervalSec" type="number" class="input num-input" :disabled="!form.replenishAutoStart" />
                      <span class="num-unit">秒</span>
                    </div>
                  </label>
                </div>
              </div>
              <div class="param-col" :class="{ off: !form.orderPoolEnabled }">
                <div class="switch-row">
                  <span class="switch-lbl"><span class="p-ic">📦</span> 蓄单池</span>
                  <button class="switch" :class="{ on: form.orderPoolEnabled }" type="button" @click="form.orderPoolEnabled = !form.orderPoolEnabled" title="开关蓄单池"><span class="switch-thumb"></span></button>
                </div>
                <div class="param-row">
                  <label class="field">
                    <span class="field-lbl">蓄单时长</span>
                    <div class="num-wrap">
                      <input v-model.number="form.accumulationSeconds" type="number" class="input num-input" :disabled="!form.orderPoolEnabled" />
                      <span class="num-unit">秒</span>
                    </div>
                  </label>
                  <label class="field">
                    <span class="field-lbl">最大通道数</span>
                    <div class="num-wrap">
                      <input v-model.number="form.maxActiveChannels" type="number" class="input num-input" :disabled="!form.orderPoolEnabled" />
                      <span class="num-unit">通道</span>
                    </div>
                  </label>
                </div>
                <div class="param-row second">
                  <label class="field">
                    <span class="field-lbl">单巷道等待</span>
                    <div class="num-wrap">
                      <input v-model.number="form.maxWaitMinutes" type="number" class="input num-input" :disabled="!form.orderPoolEnabled" title="单巷道最大等待时间(分钟)，超时强制切换" />
                      <span class="num-unit">分</span>
                    </div>
                  </label>
                  <label class="field">
                    <span class="field-lbl">回退重试间隔</span>
                    <div class="num-wrap">
                      <input v-model.number="form.retryIntervalMs" type="number" class="input num-input" :disabled="!form.orderPoolEnabled" />
                      <span class="num-unit">ms</span>
                    </div>
                  </label>
                  <label class="field">
                    <span class="field-lbl">超时检查间隔</span>
                    <div class="num-wrap">
                      <input v-model.number="form.timeoutCheckIntervalMs" type="number" class="input num-input" :disabled="!form.orderPoolEnabled" />
                      <span class="num-unit">ms</span>
                    </div>
                  </label>
                </div>
              </div>
              <div class="param-col" :class="{ off: !form.aislePriorityEnabled }">
                <div class="switch-row">
                  <span class="switch-lbl"><span class="p-ic">🎯</span> 巷道优先</span>
                  <button class="switch" :class="{ on: form.aislePriorityEnabled }" type="button" @click="form.aislePriorityEnabled = !form.aislePriorityEnabled" title="开关巷道优先"><span class="switch-thumb"></span></button>
                </div>
                <div class="param-row">
                  <label class="field">
                    <span class="field-lbl">防饥饿等待</span>
                    <div class="num-wrap">
                      <input v-model.number="form.aislePriorityMaxWaitMs" type="number" class="input num-input" :disabled="!form.aislePriorityEnabled" />
                      <span class="num-unit">ms</span>
                    </div>
                  </label>
                </div>
              </div>
              <div class="param-col" :class="{ off: !form.hotAisleEnabled }">
                <div class="switch-row">
                  <span class="switch-lbl"><span class="p-ic">🔥</span> 热力巷道</span>
                  <button class="switch" :class="{ on: form.hotAisleEnabled }" type="button" @click="form.hotAisleEnabled = !form.hotAisleEnabled" title="开关热力巷道"><span class="switch-thumb"></span></button>
                </div>
                <div class="param-row">
                  <label class="field">
                    <span class="field-lbl">优先巷道</span>
                    <input v-model="form.highPriorityAisles" class="input num-input" :disabled="!form.hotAisleEnabled" placeholder="例: A01,A02" />
                  </label>
                  <label class="field">
                    <span class="field-lbl">加权倍率</span>
                    <div class="num-wrap">
                      <input v-model.number="form.hotAisleBoostFactor" type="number" class="input num-input" :disabled="!form.hotAisleEnabled" />
                      <span class="num-unit">×</span>
                    </div>
                  </label>
                </div>
              </div>
            </div>
          </div>
        </div>
        </template>

        <!-- ===== 查看态：配置摘要 ===== -->
        <template v-else>
          <div class="detail-main">
            <div class="card sec summary-card" id="sec-basic" v-show="activeSec === 'sec-basic'">
              <div class="sec-head"><Layers :size="16" class="sec-ic" /> 基本信息</div>
              <div class="sum-kv">
                <div class="sum-row"><span class="sum-key">场景名称</span><span class="sum-val">{{ form.sceneName || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">场景编码</span><span class="sum-val mono">{{ form.sceneCode || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">描述</span><span class="sum-val">{{ form.description || '—' }}</span></div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-capability" v-show="activeSec === 'sec-capability'">
              <div class="sec-head"><Bot :size="16" class="sec-ic" /> 能力与任务</div>
              <div class="sum-chips">
                <span class="sum-chip" :class="form.latentEnabled ? 'on-blue' : ''">潜伏 AGV · {{ form.latentEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.carryEnabled ? 'on-orange' : ''">搬运 AGV · {{ form.carryEnabled ? '启用' : '停用' }}</span>
                <span
                  v-for="d in directions"
                  :key="d.code"
                  class="sum-chip"
                  :class="form[`dir_${d.code}`] ? (BUILTIN_COLORS[d.code] || 'on-blue') : ''"
                >{{ d.displayName }} · {{ form[`dir_${d.code}`] ? '启用' : '停用' }}</span>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-dock" v-show="activeSec === 'sec-dock'">
              <div class="sec-head"><Link2 :size="16" class="sec-ic" /> 接驳位 &amp; 直运</div>
              <div class="sum-kv">
                <div class="sum-row"><span class="sum-key">接驳位策略</span><span class="sum-val">{{ DOCK_STRATEGY_TEXT[form.dockStrategy] || form.dockStrategy || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">全域直运</span><span class="sum-val">{{ form.globalDirect ? '开启' : '关闭' }}</span></div>
                <div class="sum-row"><span class="sum-key">无移动空架</span><span class="sum-val">{{ form.noRackMode ? '开启' : '关闭' }}</span></div>
                <div class="sum-row"><span class="sum-key">直运巷道</span><span class="sum-val mono">{{ form.directAisles || '—' }}</span></div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-compensation" v-show="activeSec === 'sec-compensation'">
              <div class="sec-head"><AlertTriangle :size="16" class="sec-ic" /> 失败补偿 <small class="muted">步骤失败且货已在车上时的去向</small></div>
              <div class="sum-kv">
                <div class="sum-row">
                  <span class="sum-key">补偿模式</span>
                  <span class="sum-val">
                    <span class="badge" :class="form.compensationMode === 'NONE' ? 'badge-muted' : 'badge-success'">
                      {{ COMPENSATION_MODE_TEXT[form.compensationMode] || form.compensationMode }}
                    </span>
                    <span class="muted" style="margin-left:8px;">{{ COMPENSATION_MODE_DESC[form.compensationMode] || '—' }}</span>
                  </span>
                </div>
                <div class="sum-row">
                  <span class="sum-key">补偿落点</span>
                  <span class="sum-val">
                    <template v-if="form.compensationMode !== 'NONE'">
                      {{ COMPENSATION_TARGET_TEXT[form.compensationTarget] || form.compensationTarget }}
                      <span class="muted" style="margin-left:8px;">{{ COMPENSATION_TARGET_DESC[form.compensationTarget] || '—' }}</span>
                    </template>
                    <span v-else class="muted">不适用（未启用补偿）</span>
                  </span>
                </div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-chain" v-show="activeSec === 'sec-chain'">
              <div class="sec-head"><Workflow :size="16" class="sec-ic" /> 策略链</div>
              <div class="chain-main readonly">
                <div v-for="ck in CHAIN_KEYS" :key="ck.key" class="chain-editor">
                  <div class="chain-label">{{ ck.label }}</div>
                  <div class="chain-canvas readonly">
                    <template v-if="form[ck.key].length">
                      <div v-for="(name, idx) in form[ck.key]" :key="name + idx" class="chain-node readonly" :title="name">
                        <span class="cn-step" :class="'cn-step-' + (idx % 5 + 1)">{{ idx + 1 }}</span>
                        <div class="cn-info">
                          <span class="cn-name">{{ getStrategyDisplay(name) }}</span>
                          <span class="cn-meta"><span class="cn-agv">AGV · {{ metaOf(name).agvLabel }}</span></span>
                        </div>
                      </div>
                    </template>
                    <span v-else class="chain-canvas-empty">— 空 —</span>
                  </div>
                </div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-flow" v-show="activeSec === 'sec-flow'">
              <div class="sec-head"><Map :size="16" class="sec-ic" /> 任务流向规则</div>
              <div class="flow-grid">
                <div v-for="tt in flowCodes" :key="tt" class="flow-card">
                  <div class="flow-name">{{ directionLabel(tt) }} <small class="muted">{{ tt }}</small></div>
                  <div class="sum-kv">
                    <div class="sum-row"><span class="sum-key">源位区域</span><span class="sum-val">{{ zoneText(flowRules[tt]?.sourceZones) }}</span></div>
                    <div class="sum-row"><span class="sum-key">目标区域</span><span class="sum-val">{{ zoneText(flowRules[tt]?.targetZones) }}</span></div>
                    <div class="sum-row"><span class="sum-key">期望状态</span><span class="sum-val">{{ stateText(flowRules[tt]) }}</span></div>
                    <div class="sum-row"><span class="sum-key">任务标签</span><span class="sum-val">{{ labelText(flowRules[tt]) }}</span></div>
                  </div>
                </div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-param" v-show="activeSec === 'sec-param'">
              <div class="sec-head"><Gauge :size="16" class="sec-ic" /> 调度参数</div>
              <div class="sum-kv">
                <div class="sum-row">
                  <span class="sum-key">自动补空架</span>
                  <span class="sum-val">{{ form.replenishAutoStart ? `开启 · 阈值 ${form.replenishThreshold} 架 · 每 ${form.replenishIntervalSec} 秒检查` : '关闭' }}</span>
                </div>
                <div class="sum-row">
                  <span class="sum-key">蓄单池</span>
                  <span class="sum-val">{{ form.orderPoolEnabled ? `开启 · 蓄单 ${form.accumulationSeconds} 秒 · ${form.maxActiveChannels} 通道 · 单巷道等待 ${form.maxWaitMinutes} 分` : '关闭' }}</span>
                </div>
                <div class="sum-row">
                  <span class="sum-key">巷道优先</span>
                  <span class="sum-val">{{ form.aislePriorityEnabled ? `开启 · 防饥饿等待 ${form.aislePriorityMaxWaitMs} ms` : '关闭' }}</span>
                </div>
                <div class="sum-row">
                  <span class="sum-key">热力巷道</span>
                  <span class="sum-val">{{ form.hotAisleEnabled ? `开启 · ${form.highPriorityAisles || '未指定巷道'} · 加权 ×${form.hotAisleBoostFactor}` : '关闭' }}</span>
                </div>
              </div>
            </div>
          </div>
        </template>
        </div>
      </div>
    </template>

    <!-- ===== 策略列表弹窗 ===== -->
    <div v-if="strategyModalOpen" class="modal-mask" @click.self="strategyModalOpen = false">
      <div class="modal-panel">
        <div class="modal-head">
          <span>📋 可用策略 <small class="muted">（共 {{ strategies.length }} 个）</small></span>
          <button class="icon-btn" @click="strategyModalOpen = false"><X :size="16" /></button>
        </div>
        <div class="modal-search">
          <Search :size="13" />
          <input v-model="strategyModalSearch" class="input" placeholder="搜索策略..." />
        </div>
        <div class="strategy-list">
          <div v-if="!sortedStrategies.length" class="muted center-pad">策略列表为空</div>
          <div v-for="item in sortedStrategies" :key="item.name" class="strategy-item" :style="{ opacity: strategyCompat(item.name, item).ok ? 1 : 0.65 }">
            <div class="s-icon" :class="item.taskType?.toLowerCase() || 'custom'">{{ strategyEmoji(item) }}</div>
            <div class="s-info">
              <div class="s-name">
                {{ item.displayName || item.name }}
                <span v-if="!item.isBuiltin" class="s-custom">🧩 自定义</span>
                <span v-if="item.needsLatent" class="compat-tag latent">潜伏</span>
                <span v-if="item.needsCarry" class="compat-tag carry">搬运</span>
                <span v-if="item.needsDock" class="compat-tag dock">接驳</span>
                <span class="compat-badge" :class="strategyCompat(item.name, item).ok ? 'compat-ok' : 'compat-error'">
                  {{ strategyCompat(item.name, item).ok ? '✅ 兼容' : '⚠ 不兼容' }}
                </span>
              </div>
              <div class="s-desc">{{ item.description || '暂无描述' }}</div>
              <div class="s-meta">
                <span class="step-badge">{{ metaOf(item.name).steps }} 步</span>
                <span class="step-badge">{{ metaOf(item.name).agvLabel }}</span>
                <span v-if="!item.hasCapability" class="step-badge warn">能力未注册</span>
                <span v-if="item.simpleClassName" class="s-src mono" :title="item.className">{{ item.simpleClassName }}</span>
              </div>
            </div>
            <div class="s-actions">
              <button v-if="strategyModalTarget" class="btn btn-primary btn-xs" @click="addStrategyFromModal(item.name)"><Plus :size="13" /> 添加</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- ===== 校验弹窗 ===== -->
    <div v-if="validateOpen" class="modal-mask" @click.self="validateOpen = false">
      <div class="modal-panel">
        <div class="modal-head">
          <span>🔍 配置校验 — {{ validateErrors }} 个错误，{{ validateWarnings }} 个警告</span>
          <button class="icon-btn" @click="validateOpen = false"><X :size="16" /></button>
        </div>
        <div v-if="!issuesList.length" class="validate-pass"><CircleCheck :size="16" /> 配置校验通过，可以保存</div>
        <div class="validate-list">
          <div v-for="(issue, i) in issuesList" :key="i" class="validate-issue" :class="issue.severity">
            <span class="v-icon">{{ issue.severity === 'error' ? '❌' : '⚠️' }}</span>
            <span class="v-text"><b>{{ issue.strategy }}</b>：{{ issue.reason }}</span>
            <span v-if="issue.chain" class="v-tag">{{ issue.chain }}</span>
          </div>
        </div>
        <div class="modal-foot">
          <span class="v-summary muted">共 {{ issuesList.length }} 个问题（{{ validateErrors }} 错误 / {{ validateWarnings }} 警告）</span>
          <button class="btn" @click="validateOpen = false">关闭</button>
          <button class="btn" :class="validateErrors > 0 ? 'btn-warn' : 'btn-primary'" @click="doSaveScene(pendingSaveData)">
            {{ validateErrors > 0 ? '⚠ 忽略错误并保存' : '💾 仍然保存' }}
          </button>
        </div>
      </div>
    </div>

    <ConfirmModal
      :open="confirmOpen"
      :title="confirmTitle"
      :message="confirmMessage"
      :danger="confirmDanger"
      :confirm-text="confirmOkText"
      :cancel-text="confirmCancelText"
      :busy="confirmBusy"
      @update:open="confirmOpen = $event"
      @confirm="onOk"
      @cancel="onCancel"
    />
  </div>
</template>

<script lang="ts">
// 任务标签辅助函数（供模板使用）
export default { name: "SceneManage" };
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
/* 空列表才给确定高度，空态面板才能撑满剩余空间；详情态保持 auto 由外层滚动 */
.page-empty { height: 100%; }

.head { padding: 12px 16px; display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.stats { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); color: var(--text); letter-spacing: -0.01em; font-variant-numeric: tabular-nums; }
.stat .lbl { font-size: 12px; color: var(--text-2); font-weight: 400; letter-spacing: 0; }
.stat-active { border-color: var(--border-strong); }
.stat-active .num { color: var(--success); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hint-text { font-size: 12px; color: var(--text-muted); }
.muted { color: var(--text-muted); font-weight: 400; }

/* ===== 场景卡片 ===== */
.scene-grid {
  display: grid;
  /* 头部已压缩为单行，去掉旧布局用来抵消大 padding 的负 margin */
  margin-top: 0;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 16px;
}
.scene-card {
  position: relative; cursor: pointer;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
  transition: background 0.15s ease, border-color 0.15s ease;
}
.scene-card:hover {
  border-color: var(--border-strong);
  background: var(--surface-2);
}

/* 激活场景的顶部彩色条 */
.card-accent-strip {
  height: 3px;
  background: var(--border);
  transition: all 0.3s;
}
.scene-card:hover .card-accent-strip {
  background: var(--border-strong);
}
.scene-card.active {
  border-color: var(--success);
}
.scene-card.active .card-accent-strip {
  background: var(--success);
}

.card-body {
  padding: 18px 20px 14px;
  display: flex; flex-direction: column; gap: 12px;
}

.card-head {
  display: flex; justify-content: space-between; align-items: flex-start; gap: 10px;
}
.card-head-left { display: flex; align-items: flex-start; gap: 10px; }
.card-index {
  font-family: var(--mono); font-size: 15px; font-weight: 600;
  color: var(--text-muted); opacity: 0.55; line-height: 1;
  flex-shrink: 0; min-width: 22px;
}
.scene-card.active .card-index { color: var(--success); opacity: 0.9; }
.card-name-area { display: flex; flex-direction: column; gap: 2px; }
.card-name { font-size: 14px; font-weight: 600; color: var(--text); line-height: 1.3; }
.card-code { font-size: 11px; color: var(--text-muted); font-family: var(--mono); opacity: 0.6; }

.card-active-badge {
  display: inline-flex; align-items: center; gap: 4px;
  font-size: 11.5px;
  background: var(--success-soft);
  color: var(--success);
  border: 1px solid color-mix(in srgb, var(--success) 30%, transparent);
  padding: 1px 7px; border-radius: var(--radius-sm);
  font-weight: 500; line-height: 1.7; white-space: nowrap;
  flex-shrink: 0;
}

.card-desc {
  font-size: 12.5px; color: var(--text-2); line-height: 1.55;
  min-height: 20px;
}

/* Chips 分区 */
.card-chips-section {
  display: flex; flex-direction: column; gap: 6px;
}
.chips-label {
  font-size: 11px; font-weight: 500; letter-spacing: 0;
  color: var(--text-muted);
}
.card-chips { display: flex; gap: 5px; flex-wrap: wrap; }

.chip {
  display: inline-flex; align-items: center; gap: 4px;
  font-size: 11.5px; padding: 1px 7px; border-radius: var(--radius-sm);
  font-weight: 500;
}
/* 统一规格：半透明语义底 + 1px 半透明同色描边 */
.chip-cap {
  background: var(--surface-3); color: var(--text-2);
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.chip-latent { color: var(--accent); background: var(--accent-soft); border-color: color-mix(in srgb, var(--accent) 30%, transparent); }
.chip-carry { color: var(--warning); background: var(--warning-soft); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }

.chip-feat {
  background: var(--surface-3); color: var(--text-2);
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.chip-feat-on {
  background: var(--primary-soft);
  color: var(--primary);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
}
.chip-feat-off {
  opacity: 0.5;
}

.card-footer {
  margin-top: 2px; padding-top: 10px;
  border-top: 1px solid var(--border);
}
.card-summary {
  display: flex; align-items: center; gap: 4px;
  font-size: 11px; color: var(--text-muted);
  flex-wrap: wrap;
}
.dot-sep { width: 3px; height: 3px; border-radius: 50%; background: var(--text-muted); opacity: 0.3; }

.scene-empty {
  flex: 1;
  min-height: 260px;
  border: 2px dashed var(--border);
  border-radius: var(--radius-lg);
  background: var(--surface);
}

/* ===== 详情 ===== */
.detail-layout { display: grid; grid-template-columns: 184px minmax(0, 1fr); gap: 18px; align-items: start; }
.detail-main { display: flex; flex-direction: column; gap: 16px; }
.scroll-fab {
  position: fixed;
  right: 28px;
  bottom: 28px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  z-index: 50;
}
.fab-btn {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  color: var(--text-2);
  cursor: pointer;
  transition: background 0.12s ease, border-color 0.12s ease, color 0.12s ease;
  font-size: 15px;
  line-height: 1;
}
.fab-btn:hover {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.fab-btn:active {
  transform: translateY(0);
}
.btn-warn { color: var(--warning); border-color: var(--warning-soft); }
.btn-warn:hover { background: var(--warning); border-color: var(--warning); color: #fff; }

.sec { padding: 14px 18px; display: flex; flex-direction: column; gap: 12px; }
.sec-head {
  display: flex; align-items: center; gap: 8px; font-weight: 600; font-size: 13px;
  color: var(--text); flex-wrap: wrap;
  padding-bottom: 10px; border-bottom: 1px solid var(--border);
}
.sec-ic { color: var(--primary); flex-shrink: 0; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.form-row { display: flex; gap: 14px; flex-wrap: wrap; }
.field { display: flex; flex-direction: column; gap: 5px; flex: 1; min-width: 180px; }
.field.full { flex-basis: 100%; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
textarea.input { resize: vertical; font-family: inherit; }
.dock-field { max-width: 460px; }

.cap-grid { display: flex; gap: 10px; flex-wrap: wrap; }
.cap-grid.inline { align-self: flex-end; margin-bottom: -2px; }
.cap-empty {
  font-size: 12.5px; color: var(--text-muted); line-height: 1.6;
  padding: 8px 12px; border: 1px dashed var(--border); border-radius: var(--radius);
}
.cap-card {
  display: inline-flex; align-items: center; gap: 7px;
  padding: 7px 13px; border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2); font-size: 12.5px; font-weight: 500;
  transition: background 0.12s ease, border-color 0.12s ease, color 0.12s ease; user-select: none;
}
.cap-card:hover { border-color: var(--border-strong); }
.cap-card.on-blue {
  border-color: var(--primary-soft);
  background: var(--primary-soft);
  color: var(--primary);
}
.cap-card.on-orange {
  border-color: var(--warning-soft);
  background: var(--warning-soft);
  color: var(--warning);
}
.cap-card.on-cyan {
  border-color: var(--accent-soft);
  background: var(--accent-soft);
  color: var(--accent);
}
.cap-card.on-purple {
  border-color: var(--info-soft);
  background: var(--info-soft);
  color: var(--info);
}
.cap-card.on-pink {
  border-color: var(--danger-soft);
  background: var(--danger-soft);
  color: var(--danger);
}
.cap-card.sm { padding: 5px 10px; font-size: 12px; }
.cap-icon { flex-shrink: 0; }

/* ===== 策略链 ===== */
.chain-layout { display: grid; grid-template-columns: 1fr 280px; gap: 16px; }
.chain-main { display: flex; flex-direction: column; gap: 14px; }
.chain-main.readonly { gap: 14px; }
.chain-editor { display: flex; flex-direction: column; gap: 8px; }
.chain-label {
  font-size: 12.5px; font-weight: 600; color: var(--text);
  display: flex; align-items: center; gap: 6px;
}
.chain-canvas {
  min-height: 48px; display: flex; align-items: center; gap: 4px; flex-wrap: wrap;
  border: 1px dashed var(--border-strong); border-radius: var(--radius);
  padding: 8px 10px; background: var(--surface-2); transition: border-color 0.15s ease, background 0.15s ease;
}
.chain-canvas.drag-hover {
  border-color: var(--primary); background: var(--primary-soft);
}
.chain-canvas.readonly { border-style: solid; background: var(--surface-2); }
.chain-canvas-empty { font-size: 12px; color: var(--text-muted); opacity: 0.6; }
.chain-hint { font-size: 11px; color: var(--text-muted); }
.chain-node {
  display: inline-flex; align-items: center; gap: 8px;
  border: 1px solid var(--border); border-radius: var(--radius);
  background: var(--surface); padding: 5px 10px;
  cursor: grab; transition: border-color 0.12s ease, background 0.12s ease; max-width: 260px;
}
.chain-node:hover { border-color: var(--border-strong); }
.chain-node.dragging { opacity: 0.5; }
.chain-node.readonly { cursor: default; }
.chain-node.readonly:hover { border-color: var(--border); }
.cn-step {
  width: 22px; height: 22px; display: inline-flex; align-items: center; justify-content: center;
  border-radius: var(--radius-sm); font-size: 11px; font-weight: 600; color: #fff; position: relative; flex-shrink: 0;
}
.cn-step-1 { background: var(--primary); }
.cn-step-2 { background: var(--info); }
.cn-step-3 { background: var(--success); }
.cn-step-4 { background: var(--warning); }
.cn-step-5 { background: var(--danger); }
.cn-step-n { background: var(--text-muted); }
.cn-step-type { position: absolute; right: -2px; bottom: -2px; width: 8px; height: 8px; border-radius: 50%; border: 2px solid var(--surface); }
.cn-step-type.latent { background: var(--accent); }
.cn-step-type.carry { background: var(--warning); }
.cn-step-type.both { background: var(--info); }
.cn-info { display: flex; flex-direction: column; min-width: 0; }
.cn-name { font-size: 12.5px; font-weight: 600; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cn-meta { display: flex; align-items: center; gap: 6px; }
.cn-badge { font-size: 10.5px; padding: 1px 5px; border-radius: var(--radius-sm); background: var(--primary-soft); color: var(--primary); border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent); }
.cn-badge.warn { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.cn-agv { font-size: 10px; color: var(--text-muted); }
.cn-del {
  width: 18px; height: 18px; display: inline-flex; align-items: center; justify-content: center;
  border-radius: var(--radius-sm); color: var(--text-muted); font-size: 11px; cursor: pointer; flex-shrink: 0;
}
.cn-del:hover { color: var(--danger); background: var(--danger-soft); }

/* ===== 策略面板 ===== */
.strategy-palette {
  border: 1px solid var(--border); border-radius: var(--radius);
  background: var(--surface-2); overflow: hidden; align-self: flex-start;
  position: sticky; top: 12px; max-height: calc(100vh - 120px);
}
.palette-head {
  display: flex; align-items: center; gap: 6px; padding: 9px 12px;
  font-size: 12.5px; font-weight: 600; color: var(--text); cursor: pointer;
  border-bottom: 1px solid var(--border); background: var(--surface);
}
.ph-count { font-size: 11px; color: var(--text-muted); font-weight: 500; margin-left: auto; }
.ph-toggle-icon { transition: transform 0.2s; color: var(--text-muted); }
.ph-toggle-icon.open { transform: rotate(180deg); }
.palette-body { padding: 8px; overflow-y: auto; max-height: calc(100vh - 180px); }
.palette-search { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; color: var(--text-muted); }
.palette-search .input { flex: 1; }
.palette-group { margin-bottom: 8px; }
.palette-group-label { font-size: 11px; font-weight: 500; color: var(--text-muted); margin: 6px 0 4px; }
.palette-item {
  display: flex; align-items: center; gap: 8px; padding: 6px 9px;
  border-radius: var(--radius-sm); cursor: grab; transition: background 0.12s ease;
}
.palette-item:hover { background: var(--surface-3); }
.palette-item.incompat { opacity: 0.6; }
.palette-item.dragging { opacity: 0.4; }
.pi-icon { font-size: 13px; }
.pi-info { display: flex; flex-direction: column; min-width: 0; }
.pi-name { font-size: 12.5px; font-weight: 500; color: var(--text); }
.pi-meta { display: flex; gap: 6px; font-size: 10px; color: var(--text-muted); }
.pi-badge { padding: 0 4px; border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent); border-radius: var(--radius-sm); background: var(--primary-soft); color: var(--primary); }

/* ===== 任务流向 ===== */
.flow-rule {
  padding: 12px 14px; border: 1px solid var(--border);
  border-radius: var(--radius); background: var(--surface-2);
  display: flex; flex-direction: column; gap: 12px;
}
.flow-rule-title { font-size: 12.5px; font-weight: 600; color: var(--text); }
.task-labels { display: flex; flex-direction: column; gap: 6px; }
.tl-title { font-size: 12px; font-weight: 500; color: var(--text-2); }
.tl-items { display: flex; flex-wrap: wrap; gap: 6px; }
.tl-item { display: inline-flex; align-items: center; gap: 5px; padding: 1px 7px; background: var(--primary-soft); border: 1px solid var(--primary-soft); border-radius: var(--radius-sm); font-size: 11.5px; }
.tl-zone { color: var(--text-2); }
.tl-input { width: 90px; padding: 2px 6px; font-size: 11px; }
.read-labels { font-size: 11px; line-height: 1.8; }

/* ===== 调度参数 ===== */
.param-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 14px; }
.param-col { display: flex; flex-direction: column; gap: 10px; }
.param-title { font-size: 12px; font-weight: 600; color: var(--text-muted); }
.param-row { display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap; }
.param-row.second { margin-top: 4px; }
.num-input { width: 90px; }

/* ===== 弹窗 ===== */
.modal-mask {
  position: fixed; inset: 0; z-index: 1000; background: rgba(0, 0, 0, 0.45);
  display: flex; align-items: center; justify-content: center; padding: 20px;
}
.modal-panel {
  width: 560px; max-width: 100%; max-height: 84vh; display: flex; flex-direction: column;
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius);
  box-shadow: var(--shadow-lg); overflow: hidden;
}
.modal-panel.wide { width: 720px; }
.modal-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 11px 14px; border-bottom: 1px solid var(--border); font-weight: 600; font-size: 13px; color: var(--text); }
.icon-btn { width: 26px; height: 26px; display: grid; place-items: center; border: 1px solid var(--border); border-radius: var(--radius-sm); background: transparent; color: var(--text-muted); cursor: pointer; }
.icon-btn:hover { color: var(--text); border-color: var(--border-strong); background: var(--surface-2); }
.modal-search { display: flex; align-items: center; gap: 6px; padding: 10px 14px; color: var(--text-muted); border-bottom: 1px solid var(--border); }
.modal-search .input { flex: 1; }
.strategy-list { overflow-y: auto; padding: 8px; display: flex; flex-direction: column; gap: 6px; }
.center-pad { text-align: center; padding: 24px; }
.strategy-item {
  display: flex; align-items: center; gap: 10px; padding: 9px 12px;
  border: 1px solid var(--border); border-radius: var(--radius);
  background: var(--surface-2); transition: border-color 0.12s ease;
}
.strategy-item:hover { border-color: var(--border-strong); }
.s-icon { width: 28px; height: 28px; display: grid; place-items: center; border-radius: var(--radius-sm); font-size: 14px; background: var(--surface-3); flex-shrink: 0; }
.s-icon.inbound { background: var(--primary-soft); }
.s-icon.outbound { background: var(--warning-soft); }
.s-icon.replenish { background: var(--success-soft); }
.s-icon.move { background: var(--accent-soft); }
.s-icon.carry { background: var(--info-soft); }
.s-info { flex: 1; min-width: 0; }
.s-name { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font-size: 12.5px; font-weight: 500; color: var(--text); }
/* 卡片内紧凑型元标签：字号保持 10.5px 适配布局，色系与描边统一 */
.s-custom { font-size: 10.5px; color: var(--info); background: var(--info-soft); padding: 1px 5px; border: 1px solid color-mix(in srgb, var(--info) 30%, transparent); border-radius: var(--radius-sm); font-weight: 500; }
.s-desc { font-size: 11.5px; color: var(--text-2); margin-top: 2px; }
.s-meta { display: flex; gap: 6px; margin-top: 4px; }
.step-badge { font-size: 10.5px; padding: 1px 5px; border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent); border-radius: var(--radius-sm); background: var(--surface-3); color: var(--text-2); font-weight: 500; }
.step-badge.warn { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.s-src { font-size: 10.5px; color: var(--text-muted); align-self: center; }
.compat-tag { font-size: 10.5px; padding: 1px 5px; border: 1px solid transparent; border-radius: var(--radius-sm); font-weight: 500; }
.compat-tag.latent { background: var(--accent-soft); color: var(--accent); border-color: color-mix(in srgb, var(--accent) 30%, transparent); }
.compat-tag.carry { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.compat-tag.dock { background: var(--info-soft); color: var(--info); border-color: color-mix(in srgb, var(--info) 30%, transparent); }
.compat-badge { font-size: 10.5px; padding: 1px 5px; border: 1px solid transparent; border-radius: var(--radius-sm); font-weight: 500; }
.compat-ok { background: var(--success-soft); color: var(--success); border-color: color-mix(in srgb, var(--success) 30%, transparent); }
.compat-error { background: var(--danger-soft); color: var(--danger); border-color: color-mix(in srgb, var(--danger) 30%, transparent); }
.s-actions { display: flex; flex-direction: column; gap: 6px; flex-shrink: 0; }
.btn-xs { padding: 0 8px; font-size: 11.5px; }

.code-info { display: flex; gap: 6px; padding: 12px 16px 0; }
.code-block {
  margin: 12px 16px; padding: 14px 16px; overflow: auto;
  background: #0b1120; color: #d1d5db; border-radius: var(--radius-sm);
  font-family: var(--mono); font-size: 12px; line-height: 1.7; flex: 1;
}
.code-block code { white-space: pre; }
.code-foot { font-size: 11px; color: var(--text-muted); padding: 10px 16px 14px; }

.validate-pass { display: flex; align-items: center; justify-content: center; gap: 8px; padding: 24px; color: var(--success); font-weight: 600; }
.validate-list { overflow-y: auto; padding: 12px 14px; display: flex; flex-direction: column; gap: 8px; }
.validate-issue { display: flex; align-items: flex-start; gap: 8px; padding: 8px 10px; border-radius: var(--radius-sm); font-size: 12.5px; line-height: 1.5; }
.validate-issue.error { background: var(--danger-soft); color: var(--danger); }
.validate-issue.warning { background: var(--warning-soft); color: var(--warning); }
.v-icon { flex-shrink: 0; }
.v-text { flex: 1; }
.v-tag { font-size: 10.5px; padding: 1px 5px; border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent); border-radius: var(--radius-sm); background: var(--surface-3); color: var(--text-2); font-weight: 500; flex-shrink: 0; }
.modal-foot { display: flex; align-items: center; gap: 10px; padding: 12px 16px; border-top: 1px solid var(--border); }
.v-summary { margin-right: auto; font-size: 11px; }

/* ===== 分区锚点导航 ===== */
.sec-nav {
  display: flex; align-items: center; gap: 4px; flex-wrap: wrap;
  padding: 6px; margin-bottom: 12px;
  position: sticky; top: 10px; z-index: 30;
  background: color-mix(in srgb, var(--surface) 92%, transparent);
  backdrop-filter: blur(8px);
  border: 1px solid var(--border); border-radius: var(--radius-sm);
}
.sec-nav-btn {
  padding: 5px 12px; border-radius: 6px; font-size: 12px; font-weight: 600;
  color: var(--text-muted); background: transparent; border: none; cursor: pointer;
  transition: all 0.15s;
}
.sec-nav-btn:hover { color: var(--text); background: var(--surface-3); }
.sec-nav-btn.active { color: var(--primary); background: var(--primary-soft); }
.card.sec { scroll-margin-top: 76px; }

/* ===== 统一开关 ===== */
.switch-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.switch-lbl { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; font-weight: 600; color: var(--text); }
.p-ic { font-size: 12px; }
.switch {
  position: relative; width: 32px; height: 18px; border-radius: var(--radius-sm);
  background: var(--surface-3); border: 1px solid var(--border-strong);
  cursor: pointer; transition: background 0.15s, border-color 0.15s; padding: 0; flex-shrink: 0;
}
.switch:hover { border-color: var(--text-muted); }
.switch-thumb {
  position: absolute; top: 2px; left: 2px; width: 14px; height: 14px;
  border-radius: 50%; background: #fff; box-shadow: 0 1px 3px rgba(0, 0, 0, 0.25);
  transition: transform 0.2s;
}
.switch.on { background: var(--primary); border-color: var(--primary); }
.switch.on .switch-thumb { transform: translateX(16px); }
.param-col.off { opacity: 0.55; }

/* ===== 数字单位 ===== */
.num-wrap { position: relative; display: inline-flex; align-items: center; }
.num-wrap .num-input { padding-right: 26px; }
.num-unit {
  position: absolute; right: 8px; font-size: 10px; color: var(--text-muted);
  pointer-events: none; font-weight: 600;
}

/* ===== 直运巷道编辑器 ===== */
.aisle-editor { display: flex; flex-direction: column; gap: 8px; }
.aisle-chips { display: flex; flex-wrap: wrap; gap: 6px; min-height: 24px; }
.aisle-chip {
  display: inline-flex; align-items: center; gap: 4px;
  padding: 1px 7px; border-radius: var(--radius-sm); font-size: 11.5px; font-family: var(--mono);
  background: var(--primary-soft); border: 1px solid var(--primary-soft); color: var(--primary);
  cursor: pointer; transition: background 0.12s, border-color 0.12s, color 0.12s;
}
.aisle-chip:hover { background: var(--danger-soft); border-color: color-mix(in srgb, var(--danger) 30%, transparent); color: var(--danger); }
.aisle-del { font-size: 10px; }
.aisle-empty { font-size: 12px; color: var(--text-muted); align-self: center; }
.aisle-add { display: flex; align-items: center; gap: 8px; }
.aisle-add .input { flex: 1; max-width: 260px; }

/* ===== 查看态摘要 ===== */
.summary-card .sec-head { margin-bottom: 14px; }
.sum-kv { display: flex; flex-direction: column; }
.sum-row {
  display: grid; grid-template-columns: 108px minmax(0, 1fr);
  align-items: baseline; gap: 12px;
  padding: 7px 0; border-bottom: 1px dashed rgba(148, 163, 184, 0.14);
}
.sum-row:last-child { border-bottom: none; }
.sum-key { flex-shrink: 0; width: 96px; font-size: 12px; font-weight: 600; color: var(--text-muted); }
.sum-val { font-size: 12.5px; color: var(--text); word-break: break-all; }
.sum-val.mono { font-family: var(--mono); }
.sum-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.sum-chip {
  display: inline-flex; align-items: center; gap: 4px;
  padding: 1px 7px; border-radius: var(--radius-sm); font-size: 11.5px; font-weight: 500; line-height: 1.7;
  background: var(--surface-3); color: var(--text-2);
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.sum-chip.on-blue { background: var(--primary-soft); color: var(--primary); border-color: color-mix(in srgb, var(--primary) 30%, transparent); }
.sum-chip.on-orange { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.sum-chip.on-green { background: var(--success-soft); color: var(--success); border-color: color-mix(in srgb, var(--success) 30%, transparent); }
.sum-chip.on-purple { background: var(--accent-soft); color: var(--accent); border-color: color-mix(in srgb, var(--accent) 30%, transparent); }
.sum-chip.on-pink { background: var(--danger-soft); color: var(--danger); border-color: color-mix(in srgb, var(--danger) 30%, transparent); }
.flow-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; }
.flow-card {
  padding: 11px 13px; border: 1px solid var(--border);
  border-radius: var(--radius); background: var(--surface-2);
}
.flow-name { font-size: 12.5px; font-weight: 600; color: var(--text); margin-bottom: 4px; }
.flow-card .sum-key { width: 80px; }

@media (max-width: 900px) {
  .two-col { grid-template-columns: 1fr; }
  .chain-layout { grid-template-columns: 1fr; }
  .strategy-palette { position: static; }
}

@media (max-width: 640px) {
  /* 360px 卡片下限在窄屏会溢出，降为单列自适应 */
  .scene-grid {
    grid-template-columns: minmax(0, 1fr) !important;
  }
  .sec {
    padding: 14px;
  }
  .form-row {
    gap: 10px;
  }
}

/* ===== 重构：Linear 风格紧凑布局 ===== */
.head-stats { gap: 12px; }
.head-metric { font-size: 12.5px; color: var(--text-2); white-space: nowrap; }
.head-metric strong { font-size: 15px; font-weight: 600; color: var(--text); font-family: var(--mono); margin-right: 4px; }
.head-metric code {
  font-size: 12px; color: var(--text); background: var(--surface-2);
  border: 1px solid var(--border); border-radius: 4px; padding: 1px 6px;
}
.head-sep { width: 1px; height: 16px; background: var(--border-strong); }
.head-title {
  font-size: 13.5px; font-weight: 600; color: var(--text);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 320px;
}

.detail-side {
  position: sticky; top: 12px;
  display: flex; flex-direction: column; gap: 14px;
  padding: 10px 8px;
  border: 1px solid var(--border); border-radius: var(--radius);
  background: var(--surface);
}
.ds-group { display: flex; flex-direction: column; gap: 2px; }
.ds-group-label {
  padding: 2px 10px 6px;
  font-size: 10px; font-weight: 600; letter-spacing: 0.06em;
  color: var(--text-muted); text-transform: uppercase;
}
.ds-item {
  display: flex; align-items: center; gap: 9px; width: 100%;
  padding: 7px 10px; border: 1px solid transparent; border-radius: 6px;
  background: transparent; color: var(--text-2);
  font-size: 12.5px; font-weight: 500; text-align: left; cursor: pointer;
  transition: background 0.12s ease, color 0.12s ease;
}
.ds-item:hover { color: var(--text); background: var(--surface-3); }
.ds-item.active { color: var(--primary); background: var(--primary-soft); }
.ds-ic { flex-shrink: 0; color: var(--text-muted); }
.ds-item.active .ds-ic { color: var(--primary); }
.ds-foot {
  display: flex; align-items: center; gap: 3px;
  padding: 8px 10px 2px; border-top: 1px solid var(--border);
  font-size: 10.5px; color: var(--text-muted);
}
.ds-foot-key {
  padding: 0 4px; border: 1px solid var(--border); border-radius: 4px;
  background: var(--surface-2); font-family: var(--mono);
}
.detail-content { min-width: 0; }

/* 顶层字段行：标签固定宽度、横向排布，减少纵向留白 */
.detail-content .sec > .form-row > .field,
.detail-content .sec > .field {
  flex-direction: row; align-items: center; gap: 12px; min-width: 0;
}
.detail-content .sec > .form-row > .field > .field-lbl,
.detail-content .sec > .field > .field-lbl {
  width: 104px; flex-shrink: 0;
}
.detail-content .sec > .form-row > .field > .input,
.detail-content .sec > .field > .input,
.detail-content .sec > .field > .aisle-editor {
  flex: 1; min-width: 0;
}
.detail-content .sec > .field.field-tall { align-items: flex-start; }
.detail-content .sec > .field.field-tall > .field-lbl { margin-top: 7px; }
.detail-content .sec > .form-row > .cap-grid.inline { flex: 1; align-self: center; margin-bottom: 0; }
.detail-content .dock-field { max-width: none; }

.flow-card .sum-row { grid-template-columns: 76px minmax(0, 1fr); }
.summary-card .sec-head { margin-bottom: 8px; }
.p-ic { display: none; }
.ph-ic { color: var(--text-muted); flex-shrink: 0; }

@media (max-width: 1000px) {
  .detail-layout { grid-template-columns: 1fr; }
  .detail-side {
    position: static; flex-direction: row; flex-wrap: wrap;
    align-items: center; gap: 8px;
  }
  .ds-group { flex-direction: row; align-items: center; }
  .ds-group-label, .ds-foot { display: none; }
  .ds-item { width: auto; }
}
@media (max-width: 700px) {
  .detail-content .sec > .form-row > .field,
  .detail-content .sec > .field { flex-direction: column; align-items: stretch; gap: 5px; }
  .detail-content .sec > .form-row > .field > .field-lbl,
  .detail-content .sec > .field > .field-lbl { width: auto; }
}
</style>
