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
  Scale,
  Braces,
  Box,
} from "lucide-vue-next";
import {
  listScenes,
  listTemplates,
  listStrategies,
  saveScene,
  activateSceneByCode,
  deleteScene,
  validateScene,
} from "@/api/scene";
import type { SceneConfig, StrategyMeta, Template, ValidateIssue, FlowRule } from "@/api/scene";
import { toast } from "@/composables/useToast";
import { confirm, useConfirm } from "@/composables/useConfirm";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import DropdownSelect from "@/components/DropdownSelect.vue";
import { ZONE_OPTIONS, POSITION_STATE_OPTIONS, POSITION_STATE_TEXT } from "@/types";
import {
  STRATEGY_DESC,
  STRATEGY_META,
} from "./strategyPseudo";
import SceneCompare from "./SceneCompare.vue";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

type View = "list" | "wizard" | "detail";

const mainTab = ref<"config" | "compare">("config");

const view = ref<View>("list");
const scenes = ref<SceneConfig[]>([]);
const templates = ref<Template[]>([]);
const strategies = ref<StrategyMeta[]>([]);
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
    directAisles: "",
    globalDirect: false,
    dockStrategy: "NORMAL",
    noRackMode: false,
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

async function refreshAll() {
  try {
    const res = await listScenes();
    if (res.success) {
      scenes.value = res.data || [];
      const active = scenes.value.find((s) => s.active);
      activeSceneCode.value = active?.sceneCode || "";
    }
  } catch (e: any) {
    toast("error", "加载场景列表失败: " + (e?.message || e));
  }
}

async function fetchStrategies() {
  try {
    const res = await listStrategies();
    if (res.success && Array.isArray(res.data)) {
      strategies.value = res.data.sort((a, b) => a.name.localeCompare(b.name));
    }
  } catch {
    // 忽略
  }
}

async function loadTemplates() {
  try {
    const res = await listTemplates();
    if (res.success) templates.value = res.data || [];
  } catch {
    templates.value = [];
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
  view.value = "wizard";
  loadTemplates();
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
  if (s.inboundStrategyChain?.length) parts.push(`${s.inboundStrategyChain.length} 个入库策略`);
  if (s.outboundStrategyChain?.length) parts.push(`${s.outboundStrategyChain.length} 个出库策略`);
  return parts.length ? parts.join(" · ") : "无策略链";
}

function paramsText(s: SceneConfig): string {
  const parts: string[] = [];
  if (s.orderPoolEnabled) parts.push(`蓄单${s.accumulationSeconds}s`);
  if (s.replenishEnabled && s.replenishAutoStart) parts.push(`自动补架×${s.replenishThreshold}`);
  if (s.maxActiveChannels && s.maxActiveChannels > 1) parts.push(`${s.maxActiveChannels}通道`);
  return parts.join("  ");
}

// ==================== 向导 ====================

function selectWizard(type: string) {
  const tpl = templates.value.find((t) => t.templateType === type);
  if (!tpl) return;
  fillForm({
    sceneCode: "",
    sceneName: tpl.sceneName || "",
    description: tpl.description || "",
    latentEnabled: !!tpl.latentEnabled,
    carryEnabled: !!tpl.carryEnabled,
    inboundEnabled: !!tpl.inboundEnabled,
    outboundEnabled: !!tpl.outboundEnabled,
    moveEnabled: !!tpl.moveEnabled,
    replenishEnabled: !!tpl.replenishEnabled,
    inboundStrategyChain: tpl.inboundStrategyChain || [],
    outboundStrategyChain: tpl.outboundStrategyChain || [],
    replenishStrategyChain: tpl.replenishStrategyChain || [],
    moveStrategyChain: tpl.moveStrategyChain || [],
    directAisles: tpl.directAisles || "",
    globalDirect: !!tpl.globalDirect,
    dockStrategy: tpl.dockStrategy || "NORMAL",
    noRackMode: !!tpl.noRackMode,
    replenishAutoStart: !!tpl.replenishAutoStart,
    replenishThreshold: tpl.replenishThreshold ?? 3,
    replenishIntervalSec: tpl.replenishIntervalSec ?? 30,
    orderPoolEnabled: !!tpl.orderPoolEnabled,
    accumulationSeconds: tpl.accumulationSeconds ?? 300,
    maxActiveChannels: tpl.maxActiveChannels ?? 1,
    maxWaitMinutes: tpl.maxWaitMinutes ?? 30,
    retryIntervalMs: tpl.retryIntervalMs ?? 3000,
    timeoutCheckIntervalMs: tpl.timeoutCheckIntervalMs ?? 30000,
    aislePriorityEnabled: !!tpl.aislePriorityEnabled,
    aislePriorityMaxWaitMs: tpl.aislePriorityMaxWaitMs ?? 600000,
    hotAisleEnabled: !!tpl.hotAisleEnabled,
    highPriorityAisles: tpl.highPriorityAisles || "",
    hotAisleBoostFactor: tpl.hotAisleBoostFactor ?? 2,
    taskFlowRules: tpl.taskFlowRules,
    inboundTaskLabels: tpl.inboundTaskLabels,
  } as any);
  if (type === "blank") {
    form.sceneName = "";
    form.sceneCode = "";
    form.description = "";
  } else {
    form.sceneCode = "";
  }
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

const TASK_CARDS: { key: string; label: string; icon: any; cls: string }[] = [
  { key: "inboundEnabled", label: "入库", icon: PackageOpen, cls: "on-orange" },
  { key: "outboundEnabled", label: "出库", icon: PackageCheck, cls: "on-cyan" },
  { key: "moveEnabled", label: "移库", icon: ArrowLeftRight, cls: "on-purple" },
  { key: "replenishEnabled", label: "补空架", icon: RefreshCw, cls: "on-pink" },
];

// ==================== 策略链 ====================

const CHAIN_KEYS: { key: string; label: string; icon: any }[] = [
  { key: "inboundStrategyChain", label: "入库策略链", icon: PackageOpen },
  { key: "outboundStrategyChain", label: "出库策略链", icon: PackageCheck },
  { key: "replenishStrategyChain", label: "补空架策略链", icon: RefreshCw },
  { key: "moveStrategyChain", label: "移库策略链", icon: ArrowLeftRight },
];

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

function metaOf(name: string) {
  const m = STRATEGY_META[name];
  const s = strategies.value.find((x) => x.name === name);
  return { steps: (s?.stepCount ?? m?.steps ?? "?") as number | "?", agv: m?.agv || "carry", agvLabel: s?.agvTypes || m?.agvLabel || "自定义" };
}

function agvDotClass(name: string): string {
  const m = STRATEGY_META[name];
  if (m?.agv && m.agv.includes("latent") && m.agv.includes("carry")) return "both";
  if (m?.agv && m.agv.includes("latent")) return "latent";
  if (m?.agv && m.agv.includes("carry")) return "carry";
  return "";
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
const GROUP_ORDER = ["INBOUND", "OUTBOUND", "REPLENISH", "MOVE", "UNIVERSAL"];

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
  for (const type of GROUP_ORDER) {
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
  return {
    sceneCode: (form.sceneCode || "").trim(),
    sceneName: (form.sceneName || "").trim(),
    description: (form.description || "").trim(),
    latentEnabled: isOn("latentEnabled"),
    carryEnabled: isOn("carryEnabled"),
    inboundEnabled: isOn("inboundEnabled"),
    outboundEnabled: isOn("outboundEnabled"),
    moveEnabled: isOn("moveEnabled"),
    replenishEnabled: isOn("replenishEnabled"),
    inboundStrategyChain: form.inboundStrategyChain,
    outboundStrategyChain: form.outboundStrategyChain,
    replenishStrategyChain: form.replenishStrategyChain,
    moveStrategyChain: form.moveStrategyChain,
    directAisles: (form.directAisles || "").trim(),
    globalDirect: isOn("globalDirect"),
    dockStrategy: form.dockStrategy || "NORMAL",
    noRackMode: isOn("noRackMode"),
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

function scrollTo(pos: "top" | "bottom") {
  if (pos === "top") {
    document.querySelector(".detail-head")?.scrollIntoView({ behavior: "smooth" });
  } else {
    const sections = document.querySelectorAll(".detail-main > .card, .detail-main > .summary-card");
    if (sections.length) sections[sections.length - 1].scrollIntoView({ behavior: "smooth", block: "end" });
  }
}

// ==================== 分区锚点导航 ====================

const SEC_NAV = [
  { id: "sec-basic", label: "基本信息" },
  { id: "sec-capability", label: "能力与任务" },
  { id: "sec-dock", label: "接驳直运" },
  { id: "sec-chain", label: "策略链" },
  { id: "sec-flow", label: "流向规则" },
  { id: "sec-param", label: "调度参数" },
];
const activeSec = ref("sec-basic");

function scrollToSec(id: string) {
  activeSec.value = id;
  document.getElementById(id)?.scrollIntoView({ behavior: "smooth", block: "start" });
}

function onDetailScroll() {
  let current = "sec-basic";
  for (const s of SEC_NAV) {
    const el = document.getElementById(s.id);
    if (el && el.getBoundingClientRect().top <= 100) current = s.id;
  }
  activeSec.value = current;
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

onMounted(() => {
  refreshAll();
  fetchStrategies();
  document.addEventListener("keydown", onKeydown);
  // capture 阶段监听可捕获任意滚动容器的 scroll，用于分区导航高亮
  window.addEventListener("scroll", onDetailScroll, { capture: true, passive: true });
});
onBeforeUnmount(() => {
  document.removeEventListener("keydown", onKeydown);
  window.removeEventListener("scroll", onDetailScroll, { capture: true } as any);
});
</script>

<template>
  <div class="page">
    <!-- ===== Tab 栏 ===== -->
    <div class="tab-bar">
      <button class="tab-bar-btn" :class="{ active: mainTab === 'config' }" @click="mainTab = 'config'">
        <Braces :size="14" /> 场景配置
      </button>
      <button class="tab-bar-btn" :class="{ active: mainTab === 'compare' }" @click="mainTab = 'compare'">
        <Scale :size="14" /> 场景对比
      </button>
    </div>

    <!-- ===== 场景配置视图 ===== -->
    <template v-if="mainTab === 'config'">
      <template v-if="view === 'list'">
      <div class="head card">
        <div class="stats">
          <div class="stat"><span class="num">{{ scenes.length }}</span><span class="lbl">场景总数</span></div>
          <div class="stat stat-active"><span class="num">{{ activeSceneCode || '—' }}</span><span class="lbl">{{ activeSceneCode ? '当前激活场景' : '无激活场景' }}</span></div>
        </div>
        <div class="filters">
          <button class="btn btn-primary" @click="openNewScene"><Plus :size="15" /> 新建场景</button>
        </div>
      </div>

      <div class="scene-grid">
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
                <span v-if="s.inboundEnabled" class="chip chip-cap"><PackageOpen :size="11" /> 入库</span>
                <span v-if="s.outboundEnabled" class="chip chip-cap"><PackageCheck :size="11" /> 出库</span>
                <span v-if="s.moveEnabled" class="chip chip-cap"><ArrowLeftRight :size="11" /> 移库</span>
                <span v-if="s.replenishEnabled" class="chip chip-cap"><RefreshCw :size="11" /> 补架</span>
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

      <div v-if="!scenes.length" class="empty-box">
        <span class="empty-icon">📭</span>
        <p>还没有任何场景</p>
        <p class="hint">创建第一个场景配置，开始编排您的仓库任务</p>
        <button class="btn btn-primary" @click="openNewScene"><Plus :size="15" /> 创建第一个场景</button>
      </div>
    </template>

    <!-- ===== 新建向导 ===== -->
    <template v-else-if="view === 'wizard'">
      <div class="head card wizard-head">
        <div class="stats">
          <div class="stat"><span class="num">🚀</span><span class="lbl">快速配置向导</span></div>
        </div>
        <div class="filters">
          <span class="hint-text">选择一个模板快速开始，或从空白创建</span>
          <button class="btn" @click="doBackToList()"><ArrowLeft :size="15" /> 返回列表</button>
        </div>
      </div>
      <div class="wizard-grid">
        <div v-for="tpl in templates" :key="tpl.templateType" class="wizard-card" @click="selectWizard(tpl.templateType)">
          <div class="w-icon">{{ tpl.icon }}</div>
          <div class="w-name">{{ tpl.sceneName }}</div>
          <div class="w-desc">{{ tpl.description }}</div>
          <div class="w-chips">
            <span v-for="c in tpl.chips || []" :key="c" class="chip">{{ c }}</span>
          </div>
          <div class="w-tag"><span class="badge badge-primary">{{ tpl.tag }}</span></div>
        </div>
      </div>
    </template>

    <!-- ===== 详情 / 编辑 ===== -->
    <template v-else>
      <div class="head card detail-head">
        <div class="stats">
          <button class="btn" @click="backToList()"><ArrowLeft :size="15" /> 返回</button>
          <div class="stat" :class="{ 'stat-editing': isEditing || isNewScene }"><span class="num">{{ isNewScene ? '+' : isEditing ? 'E' : 'R' }}</span><span class="lbl">{{ isNewScene ? '创建新场景' : isEditing ? '编辑模式' : '查看模式' }}</span></div>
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

      <!-- 分区锚点导航 -->
      <div class="sec-nav">
        <button
          v-for="s in SEC_NAV"
          :key="s.id"
          class="sec-nav-btn"
          :class="{ active: activeSec === s.id }"
          @click="scrollToSec(s.id)"
        >
          {{ s.label }}
        </button>
      </div>

      <div class="scroll-fab">
        <button class="fab-btn" @click="scrollTo('top')" title="回到顶部"><span>&#8593;</span></button>
        <button class="fab-btn" @click="scrollTo('bottom')" title="跳转到底部"><span>&#8595;</span></button>
      </div>

      <div class="detail-layout">
        <!-- 编辑态：完整表单 -->
        <template v-if="isEditing || isNewScene">
        <div class="detail-main">
          <!-- 基本信息 -->
          <div class="card sec" id="sec-basic">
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
            <label class="field">
              <span class="field-lbl">描述</span>
              <textarea v-model="form.description" class="input" rows="2" :disabled="!isEditing && !isNewScene" placeholder="描述此场景的用途和特点"></textarea>
            </label>
          </div>

          <!-- AGV能力 + 任务开关 -->
          <div class="two-col" id="sec-capability">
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
              <div class="cap-grid">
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
            </div>
          </div>

          <!-- 接驳位 & 直运 -->
          <div class="card sec" id="sec-dock">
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

          <!-- 策略链配置 -->
          <div class="card sec chain-sec" id="sec-chain">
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
                            <span v-if="metaOf(name).steps !== '?'" class="cn-badge" :class="{ warn: !strategyCompat(name).ok }">📋 {{ metaOf(name).steps }}步</span>
                            <span v-if="metaOf(name).agvLabel" class="cn-agv">🤖 {{ metaOf(name).agvLabel }}</span>
                          </span>
                        </div>
                        <span class="cn-del" title="移除" @click.stop="removeChainItem(ck.key, idx)">✕</span>
                      </div>
                      <span v-for="(_, idx) in form[ck.key]" :key="'arr' + idx" class="chain-arrow" v-show="false" />
                    </template>
                    <span v-else class="chain-canvas-empty">📥 从右侧策略面板拖拽添加到这里</span>
                  </div>
                  <div class="chain-hint" v-if="isEditing || isNewScene">💡 从右侧策略面板拖拽添加，拖出框外移除</div>
                </div>
              </div>

              <!-- 策略面板 -->
              <div class="strategy-palette">
                <div class="palette-head" @click="paletteOpen = !paletteOpen">
                  🧩 策略面板 <span class="ph-count">{{ strategies.length }}个</span>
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
                      <span class="pi-icon">{{ s.isBuiltin ? '⚙' : '🧩' }}</span>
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
          <div class="card sec" id="sec-flow">
            <div class="sec-head"><Map :size="16" class="sec-ic" /> 任务流向规则 <small class="muted">定义各任务类型的区域映射</small></div>
            <div class="two-col">
              <div v-for="tt in (['INBOUND', 'OUTBOUND', 'REPLENISH', 'MOVE'] as const)" :key="tt" class="flow-rule">
                <div class="flow-rule-title">{{ tt === 'INBOUND' ? '📥 入库' : tt === 'OUTBOUND' ? '📤 出库' : tt === 'REPLENISH' ? '🔄 补空架' : '↔️ 移库' }} 流向</div>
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
                  <div class="tl-title">🏷 任务标签映射 (按源位区域)</div>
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
          <div class="card sec" id="sec-param">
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
            <div class="card sec summary-card" id="sec-basic">
              <div class="sec-head"><Layers :size="16" class="sec-ic" /> 基本信息</div>
              <div class="sum-kv">
                <div class="sum-row"><span class="sum-key">场景名称</span><span class="sum-val">{{ form.sceneName || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">场景编码</span><span class="sum-val mono">{{ form.sceneCode || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">描述</span><span class="sum-val">{{ form.description || '—' }}</span></div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-capability">
              <div class="sec-head"><Bot :size="16" class="sec-ic" /> 能力与任务</div>
              <div class="sum-chips">
                <span class="sum-chip" :class="form.latentEnabled ? 'on-blue' : ''">潜伏 AGV · {{ form.latentEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.carryEnabled ? 'on-orange' : ''">搬运 AGV · {{ form.carryEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.inboundEnabled ? 'on-green' : ''">入库 · {{ form.inboundEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.outboundEnabled ? 'on-green' : ''">出库 · {{ form.outboundEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.moveEnabled ? 'on-purple' : ''">移库 · {{ form.moveEnabled ? '启用' : '停用' }}</span>
                <span class="sum-chip" :class="form.replenishEnabled ? 'on-pink' : ''">补空架 · {{ form.replenishEnabled ? '启用' : '停用' }}</span>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-dock">
              <div class="sec-head"><Link2 :size="16" class="sec-ic" /> 接驳位 &amp; 直运</div>
              <div class="sum-kv">
                <div class="sum-row"><span class="sum-key">接驳位策略</span><span class="sum-val">{{ DOCK_STRATEGY_TEXT[form.dockStrategy] || form.dockStrategy || '—' }}</span></div>
                <div class="sum-row"><span class="sum-key">全域直运</span><span class="sum-val">{{ form.globalDirect ? '开启' : '关闭' }}</span></div>
                <div class="sum-row"><span class="sum-key">无移动空架</span><span class="sum-val">{{ form.noRackMode ? '开启' : '关闭' }}</span></div>
                <div class="sum-row"><span class="sum-key">直运巷道</span><span class="sum-val mono">{{ form.directAisles || '—' }}</span></div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-chain">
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
                          <span class="cn-meta"><span class="cn-agv">🤖 {{ metaOf(name).agvLabel }}</span></span>
                        </div>
                      </div>
                    </template>
                    <span v-else class="chain-canvas-empty">— 空 —</span>
                  </div>
                </div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-flow">
              <div class="sec-head"><Map :size="16" class="sec-ic" /> 任务流向规则</div>
              <div class="flow-grid">
                <div v-for="(tt, i) in ['INBOUND', 'OUTBOUND', 'REPLENISH', 'MOVE']" :key="tt" class="flow-card">
                  <div class="flow-name">{{ ['入库', '出库', '补空架', '移库'][i] }}</div>
                  <div class="sum-kv">
                    <div class="sum-row"><span class="sum-key">源位区域</span><span class="sum-val">{{ zoneText(flowRules[tt]?.sourceZones) }}</span></div>
                    <div class="sum-row"><span class="sum-key">目标区域</span><span class="sum-val">{{ zoneText(flowRules[tt]?.targetZones) }}</span></div>
                    <div class="sum-row"><span class="sum-key">期望状态</span><span class="sum-val">{{ stateText(flowRules[tt]) }}</span></div>
                    <div class="sum-row"><span class="sum-key">任务标签</span><span class="sum-val">{{ labelText(flowRules[tt]) }}</span></div>
                  </div>
                </div>
              </div>
            </div>

            <div class="card sec summary-card" id="sec-param">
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
            <div class="s-icon" :class="item.taskType?.toLowerCase() || 'custom'">{{ STRATEGY_DESC[item.name] ? (item.name.includes('Inbound') ? '📥' : item.name.includes('Outbound') ? '📤' : item.name.includes('Replenish') ? '🔄' : item.name.includes('Move') ? '↔️' : '🚀') : '🧩' }}</div>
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
              <div class="s-desc">{{ STRATEGY_DESC[item.name] || item.description || '暂无描述' }}</div>
              <div class="s-meta">
                <span class="step-badge">{{ metaOf(item.name).steps }} 步</span>
                <span class="step-badge">{{ metaOf(item.name).agvLabel }}</span>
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
    </template>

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
    <ToastHost />

    <!-- ===== 场景对比视图 ===== -->
    <SceneCompare v-if="mainTab === 'compare'" />

  </div>
</template>

<script lang="ts">
// 任务标签辅助函数（供模板使用）
export default { name: "SceneManage" };
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }

/* Tab 栏 */
.tab-bar {
  display: flex; gap: 4px;
  padding: 4px; border-radius: 10px;
  background: var(--surface-2); border: 1px solid var(--border);
}
.tab-bar-btn {
  flex: 1; display: flex; align-items: center; justify-content: center; gap: 6px;
  padding: 8px 16px; border: none; border-radius: 7px;
  background: transparent; color: var(--text-2);
  font-size: 13px; font-weight: 500; cursor: pointer;
  transition: all 0.15s;
}
.tab-bar-btn:hover { color: var(--text); background: var(--surface-3); }
.tab-bar-btn.active {
  background: var(--surface);
  color: var(--primary); font-weight: 600;
  box-shadow: 0 1px 3px rgba(0,0,0,0.08);
}

.head { padding: 20px 24px; display: flex; flex-direction: column; gap: 14px; }
.stats { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; }
.stat {
  display: flex; flex-direction: column; gap: 4px; min-width: 100px;
  padding: 12px 18px; border-radius: 12px;
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 22px; font-weight: 800; font-family: var(--mono); color: var(--text); letter-spacing: -0.5px; }
.stat .lbl { font-size: 11.5px; color: var(--text-2); font-weight: 500; letter-spacing: 0.5px; text-transform: uppercase; }
.stat-active { background: linear-gradient(135deg, rgba(16, 185, 129, 0.08), rgba(16, 185, 129, 0.02)); border-color: var(--success-soft); }
.stat-active .num { color: var(--success); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hint-text { font-size: 12px; color: var(--text-muted); }
.muted { color: var(--text-muted); font-weight: 400; }

/* ===== 动画 ===== */
@keyframes activeGlow {
  0%, 100% { box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.2); }
  50% { box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.08), 0 0 0 8px rgba(16, 185, 129, 0.03); }
}
@keyframes accentSlide {
  0% { background-position: 0% 50%; }
  50% { background-position: 100% 50%; }
  100% { background-position: 0% 50%; }
}

/* ===== 场景卡片 ===== */
.scene-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 16px;
}
.scene-card {
  position: relative; cursor: pointer;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  overflow: hidden;
  transition: all 0.25s cubic-bezier(0.4, 0, 0.2, 1);
  box-shadow: 0 1px 3px rgba(0,0,0,0.06);
}
.scene-card:hover {
  transform: translateY(-2px);
  border-color: var(--primary);
  box-shadow: 0 8px 24px rgba(0,0,0,0.1), 0 0 0 1px var(--primary-soft);
}

/* 激活场景的顶部彩色条 */
.card-accent-strip {
  height: 3px;
  background: var(--border);
  transition: all 0.3s;
}
.scene-card:hover .card-accent-strip {
  background: linear-gradient(90deg, var(--primary), #818cf8, var(--primary));
  background-size: 200% 100%;
  animation: accentSlide 2s ease infinite;
}
.scene-card.active {
  border-color: var(--success);
  box-shadow: 0 2px 8px rgba(16, 185, 129, 0.15);
  animation: activeGlow 3s ease-in-out infinite;
}
.scene-card.active .card-accent-strip {
  background: linear-gradient(90deg, var(--success), #34d399, var(--success));
  background-size: 200% 100%;
  animation: accentSlide 2s ease infinite;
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
  font-family: var(--mono); font-size: 18px; font-weight: 800;
  color: var(--text-muted); opacity: 0.5; line-height: 1;
  flex-shrink: 0; min-width: 24px;
}
.scene-card.active .card-index { color: var(--success); opacity: 0.8; }
.card-name-area { display: flex; flex-direction: column; gap: 2px; }
.card-name { font-size: 15px; font-weight: 700; color: var(--text); line-height: 1.3; }
.card-code { font-size: 11px; color: var(--text-muted); font-family: var(--mono); opacity: 0.6; }

.card-active-badge {
  display: inline-flex; align-items: center; gap: 4px;
  font-size: 10.5px;
  background: #059669;
  color: #fff;
  padding: 3px 10px; border-radius: 999px;
  font-weight: 700; white-space: nowrap;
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
  font-size: 10px; font-weight: 700; letter-spacing: 0.8px;
  color: var(--text-muted); text-transform: uppercase;
}
.card-chips { display: flex; gap: 5px; flex-wrap: wrap; }

.chip {
  display: inline-flex; align-items: center; gap: 4px;
  font-size: 11px; padding: 3px 9px; border-radius: 5px;
  font-weight: 500;
}
.chip-cap {
  background: var(--surface-2); color: var(--text-2);
  border: 1px solid var(--border);
}
.chip-latent { color: #7c3aed; background: rgba(124, 58, 237, 0.06); border-color: rgba(124, 58, 237, 0.15); }
.chip-carry { color: #d97706; background: rgba(217, 119, 6, 0.06); border-color: rgba(217, 119, 6, 0.15); }

.chip-feat {
  background: var(--surface-2); color: var(--text-muted);
  border: 1px solid var(--border);
}
.chip-feat-on {
  background: rgba(99, 102, 241, 0.06);
  color: var(--primary);
  border-color: rgba(99, 102, 241, 0.18);
}
.chip-feat-off {
  opacity: 0.4;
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

.empty-box {
  min-height: 260px; border: 2px dashed var(--border); border-radius: var(--radius-lg);
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
  color: var(--text-muted); text-align: center; background: var(--surface);
}
.empty-box p { margin: 0; }
.empty-box .hint { font-size: 12px; }
.empty-icon { font-size: 40px; opacity: 0.5; }

/* ===== 向导 ===== */
.wizard-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 16px; }
.wizard-card {
  border: 1px solid var(--border); border-radius: 10px;
  background: var(--surface);
  padding: 24px 22px; cursor: pointer; display: flex; flex-direction: column; gap: 10px;
  box-shadow: 0 1px 3px rgba(0,0,0,0.06); transition: all 0.25s cubic-bezier(0.4, 0, 0.2, 1);
}
.wizard-card:hover { transform: translateY(-2px); border-color: var(--primary); box-shadow: 0 6px 20px rgba(0,0,0,0.1); }
.w-icon { font-size: 36px; opacity: 0.85; }
.w-name { font-size: 15px; font-weight: 700; color: var(--text); }
.w-desc { font-size: 12.5px; color: var(--text-2); line-height: 1.7; flex: 1; }
.w-chips { display: flex; gap: 5px; flex-wrap: wrap; }
.w-tag { margin-top: 4px; }

/* ===== 详情 ===== */
.detail-layout { display: flex; flex-direction: column; gap: 16px; }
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
  width: 36px;
  height: 36px;
  border: none;
  border-radius: 10px;
  background: var(--surface);
  color: var(--text-2);
  box-shadow: 0 2px 8px rgba(0,0,0,0.12);
  cursor: pointer;
  transition: all 0.15s ease;
  font-size: 16px;
  line-height: 1;
}
.fab-btn:hover {
  background: var(--primary);
  color: #fff;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.3);
  transform: translateY(-1px);
}
.fab-btn:active {
  transform: translateY(0);
}
.btn-warn { color: var(--warning); border-color: var(--warning-soft); }
.btn-warn:hover { background: var(--warning); border-color: var(--warning); color: #fff; }

.sec { padding: 18px 20px; display: flex; flex-direction: column; gap: 14px; }
.sec-head {
  display: flex; align-items: center; gap: 8px; font-weight: 700; font-size: 14px;
  color: var(--text); flex-wrap: wrap;
  padding-bottom: 12px; border-bottom: 1px solid rgba(148, 163, 184, 0.1);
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
.cap-grid.inline { align-self: flex-end; padding-bottom: 4px; }
.cap-card {
  display: inline-flex; align-items: center; gap: 7px;
  padding: 10px 16px; border-radius: 10px;
  border: 1px solid rgba(148, 163, 184, 0.12);
  background: var(--surface-2);
  color: var(--text-2); font-size: 13px; font-weight: 600;
  transition: all 0.25s cubic-bezier(0.4, 0, 0.2, 1); user-select: none;
}
.cap-card:hover { border-color: var(--primary); transform: translateY(-1px); }
.cap-card.on-blue {
  border-color: rgba(99, 102, 241, 0.3);
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.12), rgba(99, 102, 241, 0.04));
  color: var(--primary);
  box-shadow: 0 0 12px rgba(99, 102, 241, 0.1);
}
.cap-card.on-orange {
  border-color: rgba(245, 158, 11, 0.3);
  background: linear-gradient(135deg, rgba(245, 158, 11, 0.12), rgba(245, 158, 11, 0.04));
  color: var(--warning);
  box-shadow: 0 0 12px rgba(245, 158, 11, 0.08);
}
.cap-card.on-cyan {
  border-color: rgba(6, 182, 212, 0.3);
  background: linear-gradient(135deg, rgba(6, 182, 212, 0.12), rgba(6, 182, 212, 0.04));
  color: var(--accent);
  box-shadow: 0 0 12px rgba(6, 182, 212, 0.08);
}
.cap-card.on-purple {
  border-color: rgba(139, 92, 246, 0.3);
  background: linear-gradient(135deg, rgba(139, 92, 246, 0.12), rgba(139, 92, 246, 0.04));
  color: var(--info);
  box-shadow: 0 0 12px rgba(139, 92, 246, 0.08);
}
.cap-card.on-pink {
  border-color: rgba(236, 72, 153, 0.3);
  background: linear-gradient(135deg, rgba(236, 72, 153, 0.12), rgba(236, 72, 153, 0.04));
  color: #db2777;
  box-shadow: 0 0 12px rgba(236, 72, 153, 0.08);
}
.cap-card.sm { padding: 8px 13px; font-size: 12px; }
.cap-icon { flex-shrink: 0; }

/* ===== 策略链 ===== */
.chain-layout { display: grid; grid-template-columns: 1fr 280px; gap: 16px; }
.chain-main { display: flex; flex-direction: column; gap: 14px; }
.chain-main.readonly { gap: 14px; }
.chain-editor { display: flex; flex-direction: column; gap: 8px; }
.chain-label {
  font-size: 12.5px; font-weight: 700; color: var(--text);
  display: flex; align-items: center; gap: 6px;
}
.chain-canvas {
  min-height: 56px; display: flex; align-items: center; gap: 4px; flex-wrap: wrap;
  border: 1px dashed rgba(148, 163, 184, 0.15); border-radius: 10px;
  padding: 10px 12px; background: var(--surface-2); transition: all 0.2s;
}
.chain-canvas.drag-hover {
  border-color: var(--primary); background: rgba(99, 102, 241, 0.05);
  box-shadow: 0 0 14px rgba(99, 102, 241, 0.1);
}
.chain-canvas.readonly { border-style: solid; background: var(--surface-2); }
.chain-canvas-empty { font-size: 12px; color: var(--text-muted); opacity: 0.6; }
.chain-hint { font-size: 11px; color: var(--text-muted); }
.chain-node {
  display: inline-flex; align-items: center; gap: 8px;
  border: 1px solid rgba(148, 163, 184, 0.15); border-radius: 10px;
  background: var(--surface); padding: 7px 12px;
  cursor: grab; transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1); max-width: 260px;
}
.chain-node:hover { border-color: var(--primary); box-shadow: 0 2px 8px rgba(0,0,0,0.08); transform: translateY(-1px); }
.chain-node.dragging { opacity: 0.5; transform: scale(0.95); }
.chain-node.readonly { cursor: default; }
.chain-node.readonly:hover { transform: none; box-shadow: none; }
.cn-step {
  width: 22px; height: 22px; display: inline-flex; align-items: center; justify-content: center;
  border-radius: 6px; font-size: 11px; font-weight: 700; color: #fff; position: relative; flex-shrink: 0;
}
.cn-step-1 { background: #3b82f6; }
.cn-step-2 { background: #8b5cf6; }
.cn-step-3 { background: #10b981; }
.cn-step-4 { background: #f59e0b; }
.cn-step-5 { background: #ec4899; }
.cn-step-n { background: #64748b; }
.cn-step-type { position: absolute; right: -2px; bottom: -2px; width: 8px; height: 8px; border-radius: 50%; border: 2px solid var(--surface); }
.cn-step-type.latent { background: var(--accent); }
.cn-step-type.carry { background: var(--warning); }
.cn-step-type.both { background: var(--info); }
.cn-info { display: flex; flex-direction: column; min-width: 0; }
.cn-name { font-size: 12.5px; font-weight: 600; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cn-meta { display: flex; align-items: center; gap: 6px; }
.cn-badge { font-size: 10px; padding: 0 5px; border-radius: 4px; background: var(--primary-soft); color: var(--primary); }
.cn-badge.warn { background: var(--warning-soft); color: var(--warning); }
.cn-agv { font-size: 10px; color: var(--text-muted); }
.cn-del {
  width: 18px; height: 18px; display: inline-flex; align-items: center; justify-content: center;
  border-radius: 5px; color: var(--text-muted); font-size: 11px; cursor: pointer; flex-shrink: 0;
}
.cn-del:hover { color: var(--danger); background: var(--danger-soft); }

/* ===== 策略面板 ===== */
.strategy-palette {
  border: 1px solid rgba(148, 163, 184, 0.12); border-radius: 12px;
  background: var(--surface-2); overflow: hidden; align-self: flex-start;
  position: sticky; top: 12px; max-height: calc(100vh - 120px);
}
.palette-head {
  display: flex; align-items: center; gap: 6px; padding: 12px 14px;
  font-size: 13px; font-weight: 700; color: var(--text); cursor: pointer;
  border-bottom: 1px solid rgba(148, 163, 184, 0.1); background: var(--surface);
}
.ph-count { font-size: 11px; color: var(--text-muted); font-weight: 500; margin-left: auto; }
.ph-toggle-icon { transition: transform 0.2s; color: var(--text-muted); }
.ph-toggle-icon.open { transform: rotate(180deg); }
.palette-body { padding: 10px; overflow-y: auto; max-height: calc(100vh - 180px); }
.palette-search { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; color: var(--text-muted); }
.palette-search .input { flex: 1; padding: 5px 9px; }
.palette-group { margin-bottom: 8px; }
.palette-group-label { font-size: 11px; font-weight: 700; color: var(--text-muted); margin: 6px 0 4px; }
.palette-item {
  display: flex; align-items: center; gap: 8px; padding: 7px 10px;
  border-radius: 8px; cursor: grab; transition: all 0.2s;
}
.palette-item:hover { background: var(--surface-3); transform: translateX(2px); }
.palette-item.incompat { opacity: 0.6; }
.palette-item.dragging { opacity: 0.4; }
.pi-icon { font-size: 13px; }
.pi-info { display: flex; flex-direction: column; min-width: 0; }
.pi-name { font-size: 12px; font-weight: 600; color: var(--text); }
.pi-meta { display: flex; gap: 6px; font-size: 10px; color: var(--text-muted); }
.pi-badge { padding: 0 4px; border-radius: 3px; background: var(--primary-soft); color: var(--primary); }

/* ===== 任务流向 ===== */
.flow-rule {
  padding: 14px 16px; border: 1px solid rgba(148, 163, 184, 0.1);
  border-radius: 12px; background: var(--surface-2);
  display: flex; flex-direction: column; gap: 12px;
}
.flow-rule-title { font-size: 13px; font-weight: 700; color: var(--text); }
.task-labels { display: flex; flex-direction: column; gap: 6px; }
.tl-title { font-size: 12px; font-weight: 600; color: var(--text-2); }
.tl-items { display: flex; flex-wrap: wrap; gap: 6px; }
.tl-item { display: inline-flex; align-items: center; gap: 5px; padding: 4px 8px; background: var(--primary-soft); border: 1px solid var(--primary); border-radius: 8px; font-size: 11px; }
.tl-zone { color: var(--text-2); }
.tl-input { width: 90px; padding: 2px 6px; font-size: 11px; }
.read-labels { font-size: 11px; line-height: 1.8; }

/* ===== 调度参数 ===== */
.param-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 14px; }
.param-col { display: flex; flex-direction: column; gap: 10px; }
.param-title { font-size: 12px; font-weight: 700; color: var(--text-muted); }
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
.modal-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 14px 16px; border-bottom: 1px solid var(--border); font-weight: 700; font-size: 14px; color: var(--text); }
.icon-btn { width: 28px; height: 28px; display: grid; place-items: center; border: 1px solid var(--border); border-radius: 7px; background: transparent; color: var(--text-muted); cursor: pointer; }
.icon-btn:hover { color: var(--primary); border-color: var(--primary); }
.modal-search { display: flex; align-items: center; gap: 6px; padding: 10px 14px; color: var(--text-muted); border-bottom: 1px solid var(--border); }
.modal-search .input { flex: 1; }
.strategy-list { overflow-y: auto; padding: 8px; display: flex; flex-direction: column; gap: 6px; }
.center-pad { text-align: center; padding: 24px; }
.strategy-item {
  display: flex; align-items: center; gap: 12px; padding: 12px 14px;
  border: 1px solid rgba(148, 163, 184, 0.1); border-radius: 10px;
  background: var(--surface-2); transition: border-color 0.2s;
}
.strategy-item:hover { border-color: var(--primary); }
.s-icon { width: 36px; height: 36px; display: grid; place-items: center; border-radius: 10px; font-size: 16px; background: var(--surface-3); flex-shrink: 0; }
.s-icon.inbound { background: var(--primary-soft); }
.s-icon.outbound { background: var(--warning-soft); }
.s-icon.replenish { background: var(--success-soft); }
.s-icon.move { background: var(--accent-soft); }
.s-icon.carry { background: var(--info-soft); }
.s-info { flex: 1; min-width: 0; }
.s-name { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font-size: 13px; font-weight: 600; color: var(--text); }
.s-custom { font-size: 10px; color: var(--info); background: var(--info-soft); padding: 1px 6px; border-radius: 4px; font-weight: 600; }
.s-desc { font-size: 11.5px; color: var(--text-2); margin-top: 2px; }
.s-meta { display: flex; gap: 6px; margin-top: 4px; }
.step-badge { font-size: 10px; padding: 1px 7px; border-radius: 4px; background: var(--surface-3); color: var(--text-2); font-weight: 600; }
.compat-tag { font-size: 10px; padding: 1px 6px; border-radius: 4px; font-weight: 600; }
.compat-tag.latent { background: var(--accent-soft); color: var(--accent); }
.compat-tag.carry { background: var(--warning-soft); color: var(--warning); }
.compat-tag.dock { background: var(--info-soft); color: var(--info); }
.compat-badge { font-size: 10px; padding: 1px 6px; border-radius: 4px; font-weight: 600; }
.compat-ok { background: var(--success-soft); color: var(--success); }
.compat-error { background: var(--danger-soft); color: var(--danger); }
.s-actions { display: flex; flex-direction: column; gap: 6px; flex-shrink: 0; }
.btn-xs { padding: 4px 9px; font-size: 11.5px; }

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
.validate-issue { display: flex; align-items: flex-start; gap: 8px; padding: 8px 10px; border-radius: 8px; font-size: 12.5px; line-height: 1.5; }
.validate-issue.error { background: var(--danger-soft); color: var(--danger); }
.validate-issue.warning { background: var(--warning-soft); color: var(--warning); }
.v-icon { flex-shrink: 0; }
.v-text { flex: 1; }
.v-tag { font-size: 10px; padding: 1px 6px; border-radius: 4px; background: var(--surface); color: var(--text-2); font-weight: 600; flex-shrink: 0; }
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
.switch-lbl { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; font-weight: 700; color: var(--text); }
.p-ic { font-size: 12px; }
.switch {
  position: relative; width: 36px; height: 20px; border-radius: 10px;
  background: var(--surface-3); border: 1px solid var(--border);
  cursor: pointer; transition: background 0.2s; padding: 0; flex-shrink: 0;
}
.switch:hover { border-color: var(--primary); }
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
  padding: 3px 8px; border-radius: 6px; font-size: 12px; font-family: var(--mono);
  background: var(--primary-soft); border: 1px solid var(--primary); color: var(--primary);
  cursor: pointer; transition: all 0.15s;
}
.aisle-chip:hover { background: var(--danger-soft); border-color: var(--danger); color: var(--danger); }
.aisle-del { font-size: 10px; }
.aisle-empty { font-size: 12px; color: var(--text-muted); align-self: center; }
.aisle-add { display: flex; align-items: center; gap: 8px; }
.aisle-add .input { flex: 1; max-width: 260px; }

/* ===== 查看态摘要 ===== */
.summary-card .sec-head { margin-bottom: 14px; }
.sum-kv { display: flex; flex-direction: column; }
.sum-row {
  display: flex; align-items: baseline; gap: 12px;
  padding: 7px 0; border-bottom: 1px dashed rgba(148, 163, 184, 0.14);
}
.sum-row:last-child { border-bottom: none; }
.sum-key { flex-shrink: 0; width: 96px; font-size: 12px; font-weight: 600; color: var(--text-muted); }
.sum-val { font-size: 12.5px; color: var(--text); word-break: break-all; }
.sum-val.mono { font-family: var(--mono); }
.sum-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.sum-chip {
  display: inline-flex; align-items: center; gap: 4px;
  padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600;
  background: var(--surface-3); color: var(--text-muted); border: 1px solid var(--border);
}
.sum-chip.on-blue { background: var(--primary-soft); color: var(--primary); border-color: var(--primary); }
.sum-chip.on-orange { background: var(--warning-soft); color: var(--warning); border-color: var(--warning); }
.sum-chip.on-green { background: var(--success-soft); color: var(--success); border-color: var(--success); }
.sum-chip.on-purple { background: var(--accent-soft); color: var(--accent); border-color: var(--accent); }
.sum-chip.on-pink { background: var(--danger-soft); color: var(--danger); border-color: var(--danger); }
.flow-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; }
.flow-card {
  padding: 12px 14px; border: 1px solid rgba(148, 163, 184, 0.12);
  border-radius: 10px; background: var(--surface-2);
}
.flow-name { font-size: 13px; font-weight: 700; color: var(--text); margin-bottom: 4px; }
.flow-card .sum-key { width: 80px; }

@media (max-width: 900px) {
  .two-col { grid-template-columns: 1fr; }
  .chain-layout { grid-template-columns: 1fr; }
  .strategy-palette { position: static; }
}
</style>
