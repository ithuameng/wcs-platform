<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from "vue";
import { Plus, ArrowLeft, Save, Pencil, Trash2, X, Search, ChevronDown, GripVertical } from "lucide-vue-next";
import {
  listCustomStrategies,
  getCustomStrategy,
  saveCustomStrategy,
  deleteCustomStrategy,
  getStrategyAtoms,
} from "@/api/scene";
import type { CustomStrategy, CustomStep } from "@/api/scene";
import { toast } from "@/composables/useToast";
import { confirm, useConfirm } from "@/composables/useConfirm";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 常量与映射 ====================

const ZONE_LABEL: Record<string, string> = {
  INBOUND_BUFFER: "入库缓存区",
  OUTBOUND_BUFFER: "出库缓存区",
  OUTBOUND_RACK_BUFFER: "出库空架缓存区",
  DOCK: "接驳位",
  STORAGE: "存储区",
};
const AGV_LABEL: Record<string, string> = { LATENT: "潜伏AGV", CARRY: "搬运AGV" };
const AGV_ICON: Record<string, string> = { LATENT: "🐢", CARRY: "🏗️" };

const SCOPE_LABEL: Record<string, string> = {
  SAME_AISLE: "同巷道",
  SAME_ROW: "同排精确",
  SAME_ROW_PREFERRED: "同排优先(可跨排)",
  NEAREST_AISLE: "附近巷道",
  CODE_ASC: "编码升序",
  CODE_DESC: "编码降序",
  DESIGNATED: "指定编码",
  ANY: "任意位置",
};

const TASK_TYPE_MAP: Record<string, string> = { 入库: "INBOUND", 出库: "OUTBOUND", 补空架: "REPLENISH", 移库: "MOVE" };

const DEFAULT_ZONES = [
  { value: "INBOUND_BUFFER", label: "入库缓存区" },
  { value: "OUTBOUND_BUFFER", label: "出库缓存区" },
  { value: "OUTBOUND_RACK_BUFFER", label: "出库空架缓存区" },
  { value: "DOCK", label: "接驳位" },
  { value: "STORAGE", label: "存储区" },
];
const DEFAULT_STATES = [
  { value: "FREE", label: "空闲无空架" },
  { value: "HAS_RACK", label: "有空架无货" },
  { value: "HAS_RACK_GOODS", label: "空架有货" },
];
const DEFAULT_STEP_TYPES = [
  { value: "LATENT", label: "潜伏AGV" },
  { value: "CARRY", label: "搬运AGV" },
];

interface Atom {
  value: string;
  label: string;
}

// ==================== 快速预设模板 ====================

interface QuickPreset {
  id: string;
  title: string;
  desc: string;
  tags: string[];
  icon: string;
  color: string;
  ribbon?: string;
  steps: any[];
}

const QUICK_PRESETS: QuickPreset[] = [
  {
    id: "normal-inbound",
    title: "标准入库 (2步)",
    desc: "潜伏+搬运协作，经接驳位入库",
    tags: ["入库", "2步", "串联"],
    icon: "📥",
    color: "blue",
    steps: [
      { stepType: "LATENT", fromZone: "INBOUND_BUFFER", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "DOCK", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "潜伏AGV搬至接驳位", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "" },
      { stepType: "CARRY", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "HAS_RACK", toZone: "STORAGE", toExpect: "", toAfter: "HAS_RACK_GOODS", label: "搬运AGV搬至存储区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "" },
    ],
  },
  {
    id: "inbound-clear",
    title: "腾位入库 (3步)",
    desc: "目标巷道无FREE接驳位时先腾空架。含降级查找链示例",
    tags: ["入库", "3步", "腾位", "串联", "降级链"],
    icon: "🧹",
    color: "purple",
    ribbon: "腾位",
    steps: [
      {
        stepType: "LATENT", fromZone: "DOCK", fromExpect: "HAS_RACK", fromAfter: "FREE", toZone: "INBOUND_BUFFER", toExpect: "FREE", toAfter: "HAS_RACK", label: "腾位:空架→缓存区", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "", primaryScope: "CODE_ASC",
        fallbackSources: [
          { zone: "INBOUND_BUFFER", expectState: "FREE", scope: "CODE_ASC", excludeCodes: "" },
          { zone: "DOCK", expectState: "FREE", scope: "SAME_AISLE", excludeCodes: "" },
          { zone: "DOCK", expectState: "FREE", scope: "NEAREST_AISLE", excludeCodes: "" },
        ],
      },
      { stepType: "LATENT", fromZone: "INBOUND_BUFFER", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "DOCK", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "入库:货物→接驳位", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "" },
      { stepType: "CARRY", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "HAS_RACK", toZone: "STORAGE", toExpect: "", toAfter: "HAS_RACK_GOODS", label: "搬运:接驳位→存储区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "" },
    ],
  },
  {
    id: "normal-outbound",
    title: "标准出库 (2步)",
    desc: "搬运+潜伏协作，经接驳位出库",
    tags: ["出库", "2步", "串联"],
    icon: "📤",
    color: "orange",
    steps: [
      { stepType: "CARRY", fromZone: "STORAGE", fromExpect: "", fromAfter: "FREE", toZone: "DOCK", toExpect: "HAS_RACK", toAfter: "HAS_RACK_GOODS", label: "搬运AGV搬至接驳位", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "" },
      { stepType: "LATENT", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "OUTBOUND_BUFFER", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "潜伏AGV搬至出库缓存区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "" },
    ],
  },
  {
    id: "outbound-replenish",
    title: "补空架出库 (3步)",
    desc: "源巷道无空架接驳位时先补空架。含降级查找链示例",
    tags: ["出库", "3步", "补空架", "串联", "降级链"],
    icon: "🔄",
    color: "green",
    ribbon: "降级链",
    steps: [
      {
        stepType: "LATENT", fromZone: "OUTBOUND_BUFFER", fromExpect: "HAS_RACK", fromAfter: "FREE", toZone: "DOCK", toExpect: "FREE", toAfter: "HAS_RACK", label: "补空架:空架→接驳位", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "", designatedCodes: "", primaryScope: "SAME_ROW_PREFERRED",
        fallbackSources: [
          { zone: "OUTBOUND_BUFFER", expectState: "HAS_RACK", scope: "CODE_ASC", excludeCodes: "", designatedCodes: "" },
          { zone: "DOCK", expectState: "HAS_RACK", scope: "NEAREST_AISLE", excludeCodes: "", designatedCodes: "" },
        ],
      },
      { stepType: "CARRY", fromZone: "STORAGE", fromExpect: "", fromAfter: "FREE", toZone: "DOCK", toExpect: "HAS_RACK", toAfter: "HAS_RACK_GOODS", label: "出库:货物→接驳位", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "", fallbackSources: [] },
      { stepType: "LATENT", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "OUTBOUND_BUFFER", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "回收:接驳位→缓存区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "", fallbackSources: [] },
    ],
  },
  {
    id: "direct-inbound",
    title: "直运入库 (1步)",
    desc: "搬运AGV直达存储区，不经接驳位",
    tags: ["入库", "1步", "直运"],
    icon: "🚀",
    color: "blue",
    steps: [
      { stepType: "CARRY", fromZone: "INBOUND_BUFFER", fromExpect: "HAS_RACK_GOODS", fromAfter: "HAS_RACK", toZone: "STORAGE", toExpect: "", toAfter: "HAS_RACK_GOODS", label: "搬运AGV直达存储区", usePrevToAsFrom: false, dynamicSourceAfter: true, excludeCodes: "" },
    ],
  },
  {
    id: "latent-inbound",
    title: "纯潜伏入库 (1步)",
    desc: "潜伏AGV直达存储区，不经接驳位",
    tags: ["入库", "1步", "纯潜伏"],
    icon: "🐢",
    color: "blue",
    steps: [
      { stepType: "LATENT", fromZone: "INBOUND_BUFFER", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "STORAGE", toExpect: "", toAfter: "HAS_RACK_GOODS", label: "潜伏AGV直达存储区", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "" },
    ],
  },
  {
    id: "direct-outbound",
    title: "直运出库 (1步)",
    desc: "搬运AGV从存储区直达出库缓存区",
    tags: ["出库", "1步", "直运"],
    icon: "🚀",
    color: "orange",
    steps: [
      { stepType: "CARRY", fromZone: "STORAGE", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "OUTBOUND_BUFFER", toExpect: "", toAfter: "HAS_RACK_GOODS", label: "搬运AGV直达出库缓存区", usePrevToAsFrom: false, dynamicSourceAfter: true, excludeCodes: "" },
    ],
  },
  {
    id: "replenish",
    title: "跨区补空架 (1步)",
    desc: "从接驳位搬空架到入库缓存区",
    tags: ["补空架", "1步"],
    icon: "🪣",
    color: "purple",
    steps: [
      { stepType: "LATENT", fromZone: "DOCK", fromExpect: "HAS_RACK", fromAfter: "FREE", toZone: "INBOUND_BUFFER", toExpect: "FREE", toAfter: "HAS_RACK", label: "空架:接驳位→入库缓存区", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "" },
    ],
  },
  {
    id: "fixed-dock-inbound",
    title: "固定支架入库 (2步)",
    desc: "潜伏AGV放货至固定支架，搬运AGV转运至存储位（支架常驻）",
    tags: ["入库", "2步", "固定支架"],
    icon: "🛗",
    color: "blue",
    steps: [
      { stepType: "LATENT", fromZone: "INBOUND_BUFFER", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "DOCK", toExpect: "HAS_RACK", toAfter: "HAS_RACK_GOODS", label: "潜伏AGV放货至固定支架", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "", designatedCodes: "", primaryScope: "", fallbackSources: [] },
      { stepType: "CARRY", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "HAS_RACK", toZone: "STORAGE", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "搬运AGV转运至存储区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "", designatedCodes: "", primaryScope: "", fallbackSources: [] },
    ],
  },
  {
    id: "fixed-dock-outbound",
    title: "固定支架出库 (2步)",
    desc: "搬运AGV放货至固定支架，潜伏AGV直接搬走（支架留位）",
    tags: ["出库", "2步", "固定支架"],
    icon: "🛗",
    color: "orange",
    steps: [
      { stepType: "CARRY", fromZone: "STORAGE", fromExpect: "HAS_RACK_GOODS", fromAfter: "FREE", toZone: "DOCK", toExpect: "HAS_RACK", toAfter: "HAS_RACK_GOODS", label: "搬运AGV放货至固定支架", usePrevToAsFrom: false, dynamicSourceAfter: false, excludeCodes: "", designatedCodes: "", primaryScope: "", fallbackSources: [] },
      { stepType: "LATENT", fromZone: "DOCK", fromExpect: "HAS_RACK_GOODS", fromAfter: "HAS_RACK", toZone: "OUTBOUND_BUFFER", toExpect: "FREE", toAfter: "HAS_RACK_GOODS", label: "潜伏AGV搬至出库缓存区", usePrevToAsFrom: true, dynamicSourceAfter: false, excludeCodes: "", designatedCodes: "", primaryScope: "", fallbackSources: [] },
    ],
  },
];

// ==================== 状态 ====================

type View = "list" | "editor";

const view = ref<View>("list");
const strategies = ref<CustomStrategy[]>([]);

const filterType = ref("all");
const filterSearch = ref("");
const filterVisible = ref(false);

const atoms = reactive<{ stepTypes: Atom[]; zoneTypes: Atom[]; positionStates: Atom[] }>({
  stepTypes: [...DEFAULT_STEP_TYPES],
  zoneTypes: [...DEFAULT_ZONES],
  positionStates: [...DEFAULT_STATES],
});

const editingId = ref<number | null>(null);
const form = reactive({
  strategyName: "",
  displayName: "",
  description: "",
  taskType: "INBOUND",
  enabled: true,
});
const stepDefs = ref<CustomStep[]>([]);
const stepCollapsed = ref<Record<number, boolean>>({});
const stepDragIdx = ref(-1);

const chainExplainOpen = ref(false);

// ==================== 数据加载 ====================

async function refreshList() {
  try {
    const res = await listCustomStrategies();
    if (res.success) strategies.value = res.data || [];
  } catch (e: any) {
    toast("error", "加载策略列表失败: " + (e?.message || e));
  }
}

async function fetchAtoms() {
  try {
    const res = await getStrategyAtoms();
    if (res.success && res.data) {
      const d = res.data;
      if (Array.isArray(d.stepTypes) && d.stepTypes.length) atoms.stepTypes = d.stepTypes;
      if (Array.isArray(d.zoneTypes) && d.zoneTypes.length) atoms.zoneTypes = d.zoneTypes;
      if (Array.isArray(d.positionStates) && d.positionStates.length) atoms.positionStates = d.positionStates;
    }
  } catch {
    // 保留默认值
  }
}

// ==================== 过滤 ====================

const filteredStrategies = computed(() => {
  const q = filterSearch.value.trim().toLowerCase();
  return strategies.value.filter((s) => {
    if (filterType.value !== "all" && s.taskType !== filterType.value) return false;
    if (q) {
      const name = (s.strategyName || "").toLowerCase();
      const display = (s.displayName || "").toLowerCase();
      const desc = (s.description || "").toLowerCase();
      if (!name.includes(q) && !display.includes(q) && !desc.includes(q)) return false;
    }
    return true;
  });
});

const filterCounts = computed(() => {
  const counts: Record<string, number> = { all: strategies.value.length };
  for (const t of ["INBOUND", "OUTBOUND", "REPLENISH", "MOVE"]) {
    counts[t] = strategies.value.filter((s) => s.taskType === t).length;
  }
  return counts;
});

function setFilter(type: string) {
  filterType.value = type;
  filterVisible.value = filterType.value !== "all" || !!filterSearch.value.trim();
}

function resetFilter() {
  filterType.value = "all";
  filterSearch.value = "";
  filterVisible.value = false;
}

// ==================== 列表卡片 ====================

function stepTypeClass(type?: string): string {
  return (type || "CARRY").toLowerCase();
}

function taskChipClass(taskType?: string): string {
  const t = taskType || "INBOUND";
  if (t === "INBOUND") return "chip-INBOUND";
  if (t === "OUTBOUND") return "chip-OUTBOUND";
  if (t === "REPLENISH") return "chip-REPLENISH";
  return "chip-MOVE";
}

function pipelineSteps(s: CustomStrategy) {
  return (s.steps || []).slice(0, 6);
}

// ==================== 编辑器 ====================

function blankStep(isAfterFirst: boolean): CustomStep {
  return {
    stepNo: 0,
    stepType: "CARRY",
    fromZone: isAfterFirst ? "DOCK" : "INBOUND_BUFFER",
    fromExpect: "HAS_RACK_GOODS",
    fromAfter: "HAS_RACK",
    toZone: isAfterFirst ? "STORAGE" : "DOCK",
    toExpect: isAfterFirst ? "" : "FREE",
    toAfter: "HAS_RACK_GOODS",
    label: "",
    usePrevToAsFrom: isAfterFirst,
    dynamicSourceAfter: false,
    excludeCodes: "",
    designatedCodes: "",
    primaryScope: "",
    fallbackSources: [],
  };
}

function renumberSteps() {
  stepDefs.value.forEach((s, i) => (s.stepNo = i + 1));
}

function addStep() {
  const isAfterFirst = stepDefs.value.length > 0;
  stepDefs.value.push(blankStep(isAfterFirst));
  renumberSteps();
}

function removeStep(idx: number) {
  stepDefs.value.splice(idx, 1);
  renumberSteps();
}

function setStepType(idx: number, type: string) {
  stepDefs.value[idx].stepType = type;
}

function stepIsChainFrom(idx: number): boolean {
  const s = stepDefs.value[idx];
  return idx > 0 && !!s.usePrevToAsFrom;
}

function getChainHint(s: CustomStep, taskType: string): string {
  const sourceZoneMap: Record<string, string> = { INBOUND: "INBOUND_BUFFER", OUTBOUND: "STORAGE", REPLENISH: "DOCK", MOVE: "STORAGE" };
  const sourceZone = sourceZoneMap[taskType];
  if (s.fromZone === sourceZone) return "(同源区 → 使用原始源位)";
  return "(异源区 → 使用上一步目标位)";
}

function getStepFlowLabel(fromStep: CustomStep, toStep: CustomStep): string {
  if (toStep.usePrevToAsFrom) {
    return `${ZONE_LABEL[fromStep.toZone] || fromStep.toZone} → ${ZONE_LABEL[toStep.toZone] || toStep.toZone}`;
  }
  return "";
}

function stepSourceZone(): string {
  const sourceZoneMap: Record<string, string> = { INBOUND: "INBOUND_BUFFER", OUTBOUND: "STORAGE", REPLENISH: "DOCK", MOVE: "STORAGE" };
  return sourceZoneMap[form.taskType] || "INBOUND_BUFFER";
}

function flowChainMark(s: CustomStep, idx: number): string {
  if (idx > 0 && s.usePrevToAsFrom) {
    return s.fromZone === stepSourceZone() ? "back" : "chain";
  }
  if (idx > 0) return "indep";
  return "";
}

function flowChainText(mark: string): string {
  if (mark === "back") return "🔄 回源";
  if (mark === "chain") return "🔗 串联";
  if (mark === "indep") return "🎯 独立";
  return "";
}

function fallbackSummary(s: CustomStep): string {
  return (s.fallbackSources || [])
    .map((fb) => `${ZONE_LABEL[fb.zone] || fb.zone}[${fb.expectState || "?"}] ${SCOPE_LABEL[fb.scope] || fb.scope}`)
    .join(" → ");
}

// ==================== 降级源编辑器 ====================

function addFallback(idx: number) {
  const s = stepDefs.value[idx];
  if (!s.fallbackSources) s.fallbackSources = [];
  s.fallbackSources.push({ zone: "DOCK", expectState: "HAS_RACK", scope: "NEAREST_AISLE", excludeCodes: "", designatedCodes: "" });
}

function removeFallback(stepIdx: number, fbIdx: number) {
  stepDefs.value[stepIdx].fallbackSources?.splice(fbIdx, 1);
}

// ==================== Step 拖拽排序 ====================

function onStepDragStart(e: DragEvent, idx: number) {
  stepDragIdx.value = idx;
  e.dataTransfer?.setData("text/plain", String(idx));
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "move";
}

function onStepDragEnd() {
  stepDragIdx.value = -1;
}

function onStepDrop(e: DragEvent, idx: number) {
  e.preventDefault();
  const from = stepDragIdx.value;
  if (from < 0 || from === idx) return;
  const [item] = stepDefs.value.splice(from, 1);
  const targetIdx = from < idx ? idx - 1 : idx;
  stepDefs.value.splice(targetIdx, 0, item);
  stepDragIdx.value = -1;
  stepCollapsed.value = {};
  renumberSteps();
}

// ==================== Step 折叠 ====================

function toggleStepCollapse(idx: number) {
  stepCollapsed.value[idx] = !stepCollapsed.value[idx];
}

// ==================== 快速预设 ====================

function loadPreset(id: string) {
  const preset = QUICK_PRESETS.find((p) => p.id === id);
  if (!preset) return;
  editingId.value = null;
  stepDefs.value = preset.steps.map((s, i) => ({
    stepNo: i + 1,
    stepType: s.stepType || "CARRY",
    fromZone: s.fromZone || "",
    fromExpect: s.fromExpect || "",
    fromAfter: s.fromAfter || "",
    toZone: s.toZone || "",
    toExpect: s.toExpect || "",
    toAfter: s.toAfter || "",
    label: s.label || "",
    usePrevToAsFrom: !!s.usePrevToAsFrom,
    dynamicSourceAfter: !!s.dynamicSourceAfter,
    excludeCodes: s.excludeCodes || "",
    designatedCodes: s.designatedCodes || "",
    primaryScope: s.primaryScope || "",
    fallbackSources: s.fallbackSources || [],
  }));
  stepCollapsed.value = {};
  form.taskType = TASK_TYPE_MAP[preset.tags[0]] || "INBOUND";
  form.strategyName = "";
  form.displayName = "";
  form.description = `快速预设: ${preset.title} - ${preset.desc}`;
  form.enabled = true;
  view.value = "editor";
  toast("success", `已加载预设模板: ${preset.title}`);
}

// ==================== 新建 / 编辑 / 返回 ====================

function createNew() {
  editingId.value = null;
  form.strategyName = "";
  form.displayName = "";
  form.description = "";
  form.taskType = "INBOUND";
  form.enabled = true;
  stepDefs.value = [];
  stepCollapsed.value = {};
  view.value = "editor";
}

async function editStrategy(id: number) {
  try {
    const res = await getCustomStrategy(id);
    if (!res.success || !res.data) {
      toast("error", "加载失败: " + (res.message || "未知错误"));
      return;
    }
    const s = res.data;
    editingId.value = s.id ?? id;
    form.strategyName = s.strategyName || "";
    form.displayName = s.displayName || "";
    form.description = s.description || "";
    form.taskType = s.taskType || "INBOUND";
    form.enabled = s.enabled !== false;
    if (Array.isArray(s.steps)) {
      stepDefs.value = s.steps.map((st, i) => normalizeStep(st, i));
    } else if (s.stepDefinitions) {
      try {
        const parsed = JSON.parse(s.stepDefinitions);
        stepDefs.value = Array.isArray(parsed) ? parsed.map((st: any, i: number) => normalizeStep(st, i)) : [];
      } catch {
        stepDefs.value = [];
      }
    } else {
      stepDefs.value = [];
    }
    stepCollapsed.value = {};
    view.value = "editor";
  } catch (e: any) {
    toast("error", "加载失败: " + (e?.message || e));
  }
}

function normalizeStep(st: any, i: number): CustomStep {
  return {
    stepNo: st.stepNo ?? i + 1,
    stepType: st.stepType || "CARRY",
    fromZone: st.fromZone || "",
    fromExpect: st.fromExpect || "",
    fromAfter: st.fromAfter || "",
    toZone: st.toZone || "",
    toExpect: st.toExpect || "",
    toAfter: st.toAfter || "",
    label: st.label || "",
    usePrevToAsFrom: !!st.usePrevToAsFrom,
    dynamicSourceAfter: !!st.dynamicSourceAfter,
    excludeCodes: st.excludeCodes || "",
    designatedCodes: st.designatedCodes || "",
    primaryScope: st.primaryScope || "",
    fallbackSources: st.fallbackSources || [],
  };
}

function backToList() {
  view.value = "list";
  editingId.value = null;
  refreshList();
}

// ==================== 校验 ====================

function nameValidation(): string {
  const name = form.strategyName.trim();
  if (!name) return "请输入策略名称";
  if (!/^[A-Za-z][A-Za-z0-9_]*$/.test(name)) return "仅支持英文字母、数字、下划线，且以字母开头";
  return "";
}

const nameHint = computed(() => {
  if (!form.strategyName.trim()) return { text: "英文命名，用于在策略链中引用", ok: true };
  const v = nameValidation();
  return v ? { text: v, ok: false } : { text: "✓ 格式正确", ok: true };
});

// ==================== 保存 / 删除 ====================

async function saveStrategy() {
  if (!form.strategyName.trim()) return toast("error", "请输入策略名称");
  if (!form.displayName.trim()) return toast("error", "请输入显示名称");
  const v = nameValidation();
  if (v) return toast("error", "策略名称格式不正确: " + v);

  renumberSteps();
  const body = {
    id: editingId.value ?? undefined,
    strategyName: form.strategyName.trim(),
    displayName: form.displayName.trim(),
    description: form.description.trim(),
    taskType: form.taskType,
    enabled: form.enabled,
    stepDefinitions: stepDefs.value,
  };

  try {
    const res = await saveCustomStrategy(body);
    if (res.success) {
      toast("success", `策略已保存: ${form.displayName.trim()}`);
      await refreshList();
      view.value = "list";
      editingId.value = null;
    } else {
      toast("error", "保存失败: " + (res.message || "未知错误"));
    }
  } catch (e: any) {
    toast("error", "保存失败: " + (e?.message || e));
  }
}

async function confirmDelete(id: number, name: string) {
  const ok = await confirm({
    title: "确认删除",
    message: `确定要删除策略「${name}」吗？此操作不可撤销。`,
    danger: true,
    confirmText: "确认删除",
  });
  if (!ok) return;
  try {
    const res = await deleteCustomStrategy(id);
    if (res.success) {
      toast("success", "已删除");
      await refreshList();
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
    if (view.value === "editor") saveStrategy();
  }
  if (e.key === "Escape" && view.value === "editor") {
    backToList();
  }
}

// ==================== 启动 ====================

onMounted(() => {
  refreshList();
  fetchAtoms();
  document.addEventListener("keydown", onKeydown);
});
onBeforeUnmount(() => document.removeEventListener("keydown", onKeydown));
</script>

<template>
  <div class="page">
    <!-- ===== 工具栏 ===== -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ strategies.length }}</span><span class="lbl">自定义策略总数</span></div>
        <div class="stat" :class="{ active: view === 'editor' }"><span class="num">{{ view === 'editor' ? '✏️' : '—' }}</span><span class="lbl">{{ view === 'editor' ? (editingId ? '编辑策略' : '新建策略') : '列表视图' }}</span></div>
      </div>
      <div class="filters">
        <template v-if="view === 'list'">
          <button class="btn btn-primary" @click="createNew"><Plus :size="15" /> 新建策略</button>
        </template>
        <template v-else>
          <button class="btn" @click="backToList"><ArrowLeft :size="15" /> 返回列表</button>
        </template>
      </div>
    </div>

    <!-- ===== 列表视图 ===== -->
    <template v-if="view === 'list'">
      <div class="card filter-bar">
        <div class="search-box">
          <Search :size="13" class="search-icon" />
          <input v-model="filterSearch" class="input" placeholder="搜索策略名称或描述..." @input="filterVisible = true" />
        </div>
        <span class="filter-chip" :class="{ active: filterType === 'all' }" @click="setFilter('all')">全部<span class="fc-count">{{ filterCounts.all }}</span></span>
        <span class="filter-chip" :class="{ active: filterType === 'INBOUND' }" @click="setFilter('INBOUND')">📥 入库<span class="fc-count">{{ filterCounts.INBOUND }}</span></span>
        <span class="filter-chip" :class="{ active: filterType === 'OUTBOUND' }" @click="setFilter('OUTBOUND')">📤 出库<span class="fc-count">{{ filterCounts.OUTBOUND }}</span></span>
        <span class="filter-chip" :class="{ active: filterType === 'REPLENISH' }" @click="setFilter('REPLENISH')">🔄 补空架<span class="fc-count">{{ filterCounts.REPLENISH }}</span></span>
        <span class="filter-chip" :class="{ active: filterType === 'MOVE' }" @click="setFilter('MOVE')">📦 移库<span class="fc-count">{{ filterCounts.MOVE }}</span></span>
        <span v-if="filterVisible" class="filter-reset visible" @click="resetFilter">✕ 清除筛选</span>
      </div>

      <div v-if="!strategies.length" class="empty-box">
        <span class="empty-icon">🧩</span>
        <p>暂无自定义策略</p>
        <p class="hint">点击「新建策略」或从下方「快速预设模板」开始编排</p>
        <button class="btn btn-primary" @click="createNew"><Plus :size="15" /> 创建第一个策略</button>
        <div class="onboarding">
          <div class="gstep"><span class="gs-num">1</span>点击「新建策略」或选择快速模板</div>
          <span class="gs-arrow">→</span>
          <div class="gstep"><span class="gs-num">2</span>拖拽编排 AGV 搬运动作步骤</div>
          <span class="gs-arrow">→</span>
          <div class="gstep"><span class="gs-num">3</span>设置串联关系与降级查找链</div>
          <span class="gs-arrow">→</span>
          <div class="gstep"><span class="gs-num">4</span>保存后在场景链中组合调用</div>
        </div>
      </div>

      <template v-else>
        <div v-if="!filteredStrategies.length" class="empty-box">
          <span class="empty-icon">🔍</span>
          <p>没有匹配的策略</p>
          <p class="hint">试试调整筛选条件</p>
          <button class="btn btn-ghost" @click="resetFilter"><X :size="15" /> 清除筛选</button>
        </div>
        <div v-else class="strategy-grid">
          <div v-for="s in filteredStrategies" :key="s.id" class="strategy-card" @click="editStrategy(s.id!)">
            <div class="card-head">
              <div class="ch-left">
                <div class="ch-name">{{ s.displayName || s.strategyName }}</div>
                <div class="ch-meta">
                  <code class="mono ch-code">{{ s.strategyName }}</code>
                  <span class="status-dot" :class="s.enabled ? 'on' : 'off'" />
                  <span class="ch-status">{{ s.enabled ? '已启用' : '已禁用' }}</span>
                </div>
              </div>
              <span class="task-chip" :class="taskChipClass(s.taskType)">{{ s.taskType || 'INBOUND' }}</span>
            </div>
            <div class="card-body">
              <div class="ch-desc">{{ s.description || '无描述' }}</div>
              <div v-if="pipelineSteps(s).length" class="pipeline-preview">
                <span v-for="(st, i) in pipelineSteps(s)" :key="i" class="pp-step" :class="stepTypeClass(st.stepType)">{{ st.stepNo || '?' }}</span>
                <span class="pp-arrow" v-for="i in Math.max(0, pipelineSteps(s).length - 1)" :key="'a' + i">›</span>
                <span v-if="(s.stepCount || pipelineSteps(s).length) > 6" class="pp-more">+{{ (s.stepCount || pipelineSteps(s).length) - 6 }}</span>
              </div>
            </div>
            <div class="card-foot">
              <span class="steps-badge">📋 {{ s.stepCount || pipelineSteps(s).length || 0 }} 步编排</span>
              <div class="actions" @click.stop>
                <button class="btn btn-sm btn-ghost" @click="editStrategy(s.id!)"><Pencil :size="13" /></button>
                <button class="btn btn-sm btn-danger" @click="confirmDelete(s.id!, s.displayName || s.strategyName)"><Trash2 :size="13" /></button>
              </div>
            </div>
          </div>
        </div>
      </template>

      <!-- 快速预设模板 -->
      <div class="quick-presets">
        <div class="qp-header">
          <div class="qp-icon">⚡</div>
          <div>
            <h3>快速预设模板</h3>
            <div class="qp-desc">选择一个模板快速开始，步骤 &amp; 串联关系自动填入编辑器</div>
          </div>
        </div>
        <div class="preset-grid">
          <div v-for="p in QUICK_PRESETS" :key="p.id" class="preset-card" @click="loadPreset(p.id)">
            <span v-if="p.ribbon" class="preset-ribbon">{{ p.ribbon }}</span>
            <div class="preset-icon" :class="p.color">{{ p.icon }}</div>
            <div class="preset-title">
              {{ p.title }}
              <span class="preset-steps-indicator">{{ p.steps.length }}步骤</span>
            </div>
            <div class="preset-desc">{{ p.desc }}</div>
            <div class="preset-tags">
              <span v-for="t in p.tags" :key="t" class="preset-tag">{{ t }}</span>
            </div>
          </div>
        </div>
      </div>
    </template>

    <!-- ===== 编辑器视图 ===== -->
    <template v-else>
      <div class="card editor">
        <div class="editor-title">
          <div class="edit-icon">🧩</div>
          <span>{{ editingId ? '编辑: ' + (form.displayName || form.strategyName) : '新建自定义策略' }}</span>
        </div>

        <div class="form-row">
          <label class="field">
            <span class="field-lbl">策略名称 <span class="required">*</span></span>
            <input v-model="form.strategyName" class="input" placeholder="如 MyFastInbound" />
            <span class="hint" :class="nameHint.ok ? 'hint-ok' : 'hint-err'">{{ nameHint.text }}</span>
          </label>
          <label class="field">
            <span class="field-lbl">显示名称 <span class="required">*</span></span>
            <input v-model="form.displayName" class="input" placeholder="如 快速入库策略" />
          </label>
        </div>
        <div class="form-row">
          <label class="field">
            <span class="field-lbl">适用任务类型</span>
            <select v-model="form.taskType" class="input">
              <option value="INBOUND">📥 入库 INBOUND</option>
              <option value="OUTBOUND">📤 出库 OUTBOUND</option>
              <option value="REPLENISH">🔄 补空架 REPLENISH</option>
              <option value="MOVE">📦 移库 MOVE</option>
            </select>
          </label>
          <label class="field">
            <span class="field-lbl">状态</span>
            <select v-model="form.enabled" class="input">
              <option :value="true">✅ 启用</option>
              <option :value="false">⛔ 禁用</option>
            </select>
          </label>
        </div>
        <label class="field full">
          <span class="field-lbl">描述</span>
          <textarea v-model="form.description" class="input" rows="2" placeholder="描述此策略的作用和适用场景"></textarea>
        </label>

        <!-- 串联模式说明 -->
        <div class="chain-explain">
          <div class="ce-head" @click="chainExplainOpen = !chainExplainOpen">
            <ChevronDown :size="14" class="ce-toggle" :class="{ open: chainExplainOpen }" />
            💡 串联模式说明（第2步起生效）
          </div>
          <div v-show="chainExplainOpen" class="mode-grid">
            <div class="mode-item mode-a">
              <div class="mode-icon">🔗</div>
              <div class="mode-title">A. 普通串联</div>
              <div class="mode-desc">源位=上一步目标位。适用于接驳位中转场景。</div>
              <div class="mode-example">例：入库 Step2 搬运AGV 接驳位→存储区</div>
            </div>
            <div class="mode-item mode-b">
              <div class="mode-icon">📍</div>
              <div class="mode-title">B. 同源区回源</div>
              <div class="mode-desc">虽然串联，但源位=原始任务源位。当配置的源区=任务源区时自动触发。</div>
              <div class="mode-example">例：腾位 Step2 潜伏AGV 入库缓存区(有货)→接驳位</div>
            </div>
            <div class="mode-item mode-c">
              <div class="mode-icon">🎯</div>
              <div class="mode-title">C. 独立查找</div>
              <div class="mode-desc">不串联，按区域类型+期望状态自动匹配可用位。</div>
              <div class="mode-example">例：腾位 Step1 潜伏AGV 接驳位(空架)→入库缓存区</div>
            </div>
          </div>
        </div>

        <!-- 实时流程图预览 -->
        <div class="flow-preview">
          <div class="flow-header">📊 实时预览</div>
          <div v-if="!stepDefs.length" class="flow-empty">📭 暂无步骤，添加步骤后此处将显示完整流程图</div>
          <div v-else class="flow-row">
            <template v-for="(s, idx) in stepDefs" :key="idx">
              <div class="flow-step">
                <span class="flow-step-no">{{ idx + 1 }}</span>
                <span class="flow-tag" :class="stepTypeClass(s.stepType)">{{ AGV_ICON[s.stepType] || '🏗️' }} {{ AGV_LABEL[s.stepType] || s.stepType }}</span>
                <span class="flow-zone">{{ ZONE_LABEL[s.fromZone] || s.fromZone }}</span>
                <span v-if="s.fromExpect" class="flow-state">[{{ s.fromExpect }}]</span>
                <span class="flow-state">→{{ s.fromAfter }}</span>
                <span class="flow-arrow">→</span>
                <span class="flow-zone">{{ ZONE_LABEL[s.toZone] || s.toZone }}</span>
                <span v-if="s.toExpect" class="flow-state">[{{ s.toExpect }}]</span>
                <span class="flow-state">→{{ s.toAfter }}</span>
                <span v-if="s.primaryScope" class="flow-fallback-tag primary">🎯 {{ SCOPE_LABEL[s.primaryScope] || s.primaryScope }}</span>
                <span v-if="flowChainMark(s, idx)" class="flow-chain-marker" :class="flowChainMark(s, idx)">{{ flowChainText(flowChainMark(s, idx)) }}</span>
                <span v-if="s.fallbackSources?.length" class="flow-fallback-tag" :title="'降级链: ' + fallbackSummary(s)">⬇️ {{ s.fallbackSources.length }}级降级</span>
                <span v-if="s.label" class="flow-label">{{ s.label }}</span>
              </div>
              <div v-if="idx < stepDefs.length - 1" class="flow-connector"><span class="fc-line" /><span class="fc-arrow">›</span></div>
            </template>
          </div>
          <div class="flow-footer">📌 实际运行时，源位/目标位由后端根据巷道、状态自动精确匹配。以上为逻辑示意。</div>
        </div>

        <!-- 步骤编排 -->
        <div class="step-section">
          <div class="section-label"><span class="label-icon">📋</span> 步骤编排</div>
          <div class="section-hint">每个 Step 定义一个 AGV 搬运动作 — 配置源位和目标位的区域类型、期望状态与完成后状态变更。拖拽卡片可调整顺序。</div>
        </div>

        <div v-if="!stepDefs.length" class="flow-empty steps-empty">📭 暂无步骤，点击下方「＋ 添加步骤」或从上方快速预设模板开始</div>
        <div v-else class="step-pipeline">
          <template v-for="(s, idx) in stepDefs" :key="idx">
            <div
              class="step-card"
              :class="{ dragging: stepDragIdx === idx, 'drag-over': false, collapsed: stepCollapsed[idx] }"
              draggable="true"
              @dragstart="onStepDragStart($event, idx)"
              @dragend="onStepDragEnd"
              @dragover.prevent
              @drop.prevent="onStepDrop($event, idx)"
            >
              <div class="step-header">
                <span class="step-drag-handle" title="拖拽排序"><GripVertical :size="16" /></span>
                <span class="step-num" :class="idx === 0 ? 'step-1' : idx === stepDefs.length - 1 ? 'step-last' : 'step-mid'">{{ idx + 1 }}</span>
                <div class="step-type-toggle">
                  <span class="st-option" :class="{ 'active-latent': s.stepType === 'LATENT' }" @click="setStepType(idx, 'LATENT')">🐢 潜伏</span>
                  <span class="st-option" :class="{ 'active-carry': s.stepType === 'CARRY' }" @click="setStepType(idx, 'CARRY')">🏗️ 搬运</span>
                </div>
                <input v-model="s.label" class="input step-label-input" placeholder="步骤标签（可选）" />
                <div v-if="idx > 0" class="chain-toggle">
                  <label class="chain-check">
                    <input v-model="s.usePrevToAsFrom" type="checkbox" /> 🔗 串联上一步
                  </label>
                  <span v-if="s.usePrevToAsFrom" class="chain-hint">{{ getChainHint(s, form.taskType) }}</span>
                </div>
                <span class="step-summary">
                  <span class="ss-tag" :class="s.stepType === 'LATENT' ? 'ss-latent' : 'ss-carry'">{{ AGV_ICON[s.stepType] || '🏗️' }}{{ AGV_LABEL[s.stepType] || s.stepType }}</span>
                  <span class="ss-tag ss-from">{{ ZONE_LABEL[s.fromZone] || s.fromZone }}</span>
                  <span class="ss-arrow">→</span>
                  <span class="ss-tag ss-to">{{ ZONE_LABEL[s.toZone] || s.toZone }}</span>
                  <span v-if="s.usePrevToAsFrom" class="ss-meta">🔗串联</span>
                  <span v-else-if="idx > 0" class="ss-meta">🎯独立</span>
                </span>
                <button class="step-collapse-btn" :class="{ collapsed: stepCollapsed[idx] }" title="折叠/展开" @click="toggleStepCollapse(idx)"><ChevronDown :size="14" /></button>
                <button class="remove-step" title="删除此步骤" @click="removeStep(idx)"><X :size="14" /></button>
              </div>
              <div class="step-body">
                <div class="step-row">
                  <div class="step-block" :class="stepIsChainFrom(idx) ? 'block-disabled' : ''">
                    <div class="step-block-label">📍 源位 FROM</div>
                    <select v-model="s.fromZone" class="step-zone-select" :disabled="stepIsChainFrom(idx)">
                      <option v-for="z in atoms.zoneTypes" :key="z.value" :value="z.value">{{ z.label }}</option>
                    </select>
                    <div class="step-state-row">
                      <span class="st-label" title="期望状态">期望</span>
                      <select v-model="s.fromExpect" :disabled="stepIsChainFrom(idx)">
                        <option value="">不限</option>
                        <option v-for="st in atoms.positionStates" :key="st.value" :value="st.value">{{ st.value }}</option>
                      </select>
                      <span class="st-arrow">→</span>
                      <span class="st-label" title="完成后状态">完成</span>
                      <select v-model="s.fromAfter" :disabled="stepIsChainFrom(idx)">
                        <option value="">—</option>
                        <option v-for="st in atoms.positionStates" :key="st.value" :value="st.value">{{ st.value }}</option>
                      </select>
                    </div>
                    <label v-if="idx === 0 && !s.usePrevToAsFrom" class="dynamic-toggle">
                      <input v-model="s.dynamicSourceAfter" type="checkbox" /> 🔄 动态后状态（入库留空架/出库不留）
                    </label>
                    <div v-if="s.fromZone === 'INBOUND_BUFFER' || s.fromZone === 'OUTBOUND_BUFFER'" class="exclude-row">
                      <span class="exclude-label">排除编码（逗号分隔）</span>
                      <input v-model="s.excludeCodes" class="input exclude-input" placeholder="如 B01-01-01" />
                    </div>
                    <div v-if="!stepIsChainFrom(idx)" class="scope-row">
                      <span class="scope-label">主查找策略</span>
                      <select v-model="s.primaryScope" class="input scope-input">
                        <option value="">默认（区域自动选择）</option>
                        <option value="SAME_AISLE">同巷道</option>
                        <option value="SAME_ROW">同排精确</option>
                        <option value="SAME_ROW_PREFERRED">同排优先（可跨排）</option>
                        <option value="NEAREST_AISLE">附近巷道扩散</option>
                        <option value="CODE_ASC">编码升序</option>
                        <option value="CODE_DESC">编码降序</option>
                        <option value="DESIGNATED">指定编码</option>
                        <option value="ANY">任意位置</option>
                      </select>
                    </div>
                  </div>
                  <div class="step-arrow-center"><span>➡</span></div>
                  <div class="step-block">
                    <div class="step-block-label">📍 目标 TO</div>
                    <select v-model="s.toZone" class="step-zone-select">
                      <option v-for="z in atoms.zoneTypes" :key="z.value" :value="z.value">{{ z.label }}</option>
                    </select>
                    <div class="step-state-row">
                      <span class="st-label" title="期望状态">期望</span>
                      <select v-model="s.toExpect">
                        <option value="">不限</option>
                        <option v-for="st in atoms.positionStates" :key="st.value" :value="st.value">{{ st.value }}</option>
                      </select>
                      <span class="st-arrow">→</span>
                      <span class="st-label" title="完成后状态">完成</span>
                      <select v-model="s.toAfter">
                        <option value="">—</option>
                        <option v-for="st in atoms.positionStates" :key="st.value" :value="st.value">{{ st.value }}</option>
                      </select>
                    </div>
                    <div v-if="s.toZone === 'INBOUND_BUFFER' || s.toZone === 'OUTBOUND_BUFFER'" class="exclude-row">
                      <span class="exclude-label">排除编码（逗号分隔）</span>
                      <input v-model="s.excludeCodes" class="input exclude-input" placeholder="如 B01-01-01" />
                    </div>
                    <div class="scope-row">
                      <span class="scope-label">主查找策略</span>
                      <select v-model="s.primaryScope" class="input scope-input">
                        <option value="">默认（区域自动选择）</option>
                        <option value="SAME_AISLE">同巷道</option>
                        <option value="NEAREST_AISLE">附近巷道扩散</option>
                        <option value="CODE_ASC">编码升序</option>
                        <option value="CODE_DESC">编码降序</option>
                        <option value="ANY">任意位置</option>
                      </select>
                    </div>
                  </div>
                </div>
                <div class="fallback-section">
                  <div class="fallback-header"><span>⚠️</span> 降级查找链（主源位找不到时依次尝试）</div>
                  <div class="fallback-hint">例如：补空架出库 → 先查出库缓存区 → 再查附近巷道接驳位</div>
                  <div v-if="s.fallbackSources?.length" class="fallback-list">
                    <div v-for="(fb, fi) in s.fallbackSources" :key="fi" class="fallback-item">
                      <span class="fb-level">{{ fi + 1 }}</span>
                      <span class="fb-label">区域</span>
                      <select v-model="fb.zone" class="input fb-input">
                        <option value="">-</option>
                        <option v-for="z in atoms.zoneTypes" :key="z.value" :value="z.value">{{ z.label }}</option>
                      </select>
                      <span class="fb-arrow">▸</span>
                      <span class="fb-label">状态</span>
                      <select v-model="fb.expectState" class="input fb-input sm">
                        <option value="">不限</option>
                        <option v-for="st in atoms.positionStates" :key="st.value" :value="st.value">{{ st.value }}</option>
                      </select>
                      <span class="fb-arrow">▸</span>
                      <span class="fb-label">范围</span>
                      <select v-model="fb.scope" class="input fb-input sm">
                        <option value="SAME_AISLE">同巷道</option>
                        <option value="NEAREST_AISLE">附近巷道</option>
                        <option value="CODE_ASC">编码升序</option>
                        <option value="CODE_DESC">编码降序</option>
                        <option value="ANY">任意位置</option>
                      </select>
                      <button class="fb-remove" title="移除此降级源" @click="removeFallback(idx, fi)"><X :size="13" /></button>
                    </div>
                  </div>
                  <div v-if="!s.fallbackSources?.length" class="fallback-none">无降级源</div>
                  <button class="btn-add-fallback" @click="addFallback(idx)">＋ 添加降级源</button>
                </div>
              </div>
            </div>
            <div v-if="idx < stepDefs.length - 1" class="step-connector">
              <div class="sc-line" />
              <span class="sc-arrow">▼</span>
              <span class="sc-label">{{ getStepFlowLabel(stepDefs[idx], stepDefs[idx + 1]) }}</span>
            </div>
          </template>
        </div>

        <button class="btn btn-outline add-step-btn" @click="addStep"><Plus :size="15" /> 添加步骤</button>

        <div class="editor-actions">
          <button class="btn btn-primary" @click="saveStrategy"><Save :size="15" /> 保存策略</button>
          <button class="btn" @click="backToList"><X :size="15" /> 取消</button>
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
  </div>
</template>

<script lang="ts">
export default { name: "CustomStrategy" };
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 20px; font-weight: 700; font-family: var(--mono); color: var(--text); }
.stat.active .num { color: var(--warning); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }

/* ===== 过滤栏 ===== */
.filter-bar { padding: 12px 14px; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.search-box { position: relative; flex: 1; min-width: 220px; max-width: 380px; }
.search-box .input { width: 100%; padding-left: 32px; }
.search-icon { position: absolute; left: 11px; top: 50%; transform: translateY(-50%); color: var(--text-muted); pointer-events: none; }
.filter-chip {
  padding: 5px 12px; border-radius: 999px; font-size: 12px; font-weight: 600;
  cursor: pointer; white-space: nowrap; transition: all 0.15s;
  background: var(--surface-2); color: var(--text-muted); border: 1px solid var(--border);
}
.filter-chip:hover { border-color: var(--border-strong); color: var(--text-2); }
.filter-chip.active { background: var(--primary-soft); color: var(--primary); border-color: var(--primary); }
.fc-count { font-size: 11px; padding: 0 6px; border-radius: 10px; background: rgba(148, 163, 184, 0.15); margin-left: 4px; }
.filter-chip.active .fc-count { background: rgba(37, 99, 235, 0.12); }
.filter-reset { font-size: 11px; color: var(--danger); cursor: pointer; padding: 5px 10px; border-radius: 6px; }
.filter-reset:hover { background: var(--danger-soft); }

/* ===== 空状态 ===== */
.empty-box {
  min-height: 240px; border: 2px dashed var(--border); border-radius: var(--radius-lg);
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
  color: var(--text-muted); text-align: center; background: var(--surface); padding: 30px 20px;
}
.empty-box p { margin: 0; }
.empty-box .hint { font-size: 12px; }
.empty-icon { font-size: 40px; opacity: 0.5; }
.onboarding { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; justify-content: center; margin-top: 18px; padding: 16px 20px; background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius); }
.gstep { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--text-2); }
.gs-num { width: 24px; height: 24px; border-radius: 50%; background: var(--primary); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 11px; }
.gs-arrow { color: var(--text-muted); font-size: 14px; }

/* ===== 策略卡片 ===== */
.strategy-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 14px; }
.strategy-card {
  border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface);
  box-shadow: var(--shadow-sm); cursor: pointer; display: flex; flex-direction: column;
  transition: all 0.18s ease; overflow: hidden; position: relative;
}
.strategy-card::before {
  content: ''; position: absolute; top: 0; left: 0; right: 0; height: 3px;
  background: linear-gradient(90deg, var(--primary), var(--accent), var(--success));
  opacity: 0; transition: opacity 0.18s;
}
.strategy-card:hover { transform: translateY(-2px); border-color: var(--primary); box-shadow: var(--shadow-md); }
.strategy-card:hover::before { opacity: 1; }
.card-head { padding: 16px 18px 0; display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.ch-left { flex: 1; min-width: 0; }
.ch-name { font-size: 15px; font-weight: 700; color: var(--text); display: flex; align-items: center; gap: 8px; }
.ch-meta { display: flex; align-items: center; gap: 6px; margin-top: 5px; font-size: 11px; color: var(--text-muted); }
.ch-code { font-size: 10.5px; background: var(--surface-3); padding: 2px 7px; border-radius: 4px; }
.status-dot { width: 8px; height: 8px; border-radius: 50%; display: inline-block; }
.status-dot.on { background: var(--success); box-shadow: 0 0 8px var(--success-soft); }
.status-dot.off { background: var(--danger); opacity: 0.55; }
.task-chip { font-size: 10px; font-weight: 700; padding: 3px 10px; border-radius: 999px; white-space: nowrap; letter-spacing: 0.4px; }
.chip-INBOUND { background: var(--accent-soft); color: var(--accent); border: 1px solid var(--accent); }
.chip-OUTBOUND { background: var(--warning-soft); color: var(--warning); border: 1px solid var(--warning); }
.chip-REPLENISH { background: var(--info-soft); color: var(--info); border: 1px solid var(--info); }
.chip-MOVE { background: var(--primary-soft); color: var(--primary); border: 1px solid var(--primary); }
.card-body { padding: 10px 18px 0; flex: 1; display: flex; flex-direction: column; gap: 10px; }
.ch-desc { font-size: 12.5px; color: var(--text-2); min-height: 32px; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.pipeline-preview { display: flex; align-items: center; gap: 5px; padding: 7px 10px; border-radius: var(--radius-sm); background: var(--surface-2); border: 1px solid var(--border); overflow-x: auto; }
.pp-step { width: 20px; height: 20px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 10px; font-weight: 700; flex-shrink: 0; color: #fff; }
.pp-step.latent { background: var(--accent); }
.pp-step.carry { background: var(--warning); }
.pp-arrow { color: var(--text-muted); font-size: 12px; flex-shrink: 0; }
.pp-more { font-size: 10px; color: var(--text-muted); flex-shrink: 0; }
.card-foot { display: flex; align-items: center; justify-content: space-between; padding: 12px 18px; margin-top: 10px; border-top: 1px solid var(--border); }
.steps-badge { display: inline-flex; align-items: center; gap: 4px; background: var(--primary-soft); color: var(--primary); font-size: 11px; padding: 3px 10px; border-radius: 999px; font-weight: 600; }
.actions { display: flex; gap: 6px; }
.btn-sm { padding: 5px 10px; }
.btn-danger { color: var(--danger); border-color: var(--danger-soft); }
.btn-danger:hover { background: var(--danger); border-color: var(--danger); color: #fff; }
.btn-outline { color: var(--primary); border-color: var(--primary); background: transparent; }
.btn-outline:hover { background: var(--primary-soft); }

/* ===== 快速预设 ===== */
.quick-presets {
  border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface);
  padding: 20px 22px; position: relative; overflow: hidden;
}
.quick-presets::before {
  content: ''; position: absolute; top: 0; left: 0; right: 0; height: 2px;
  background: linear-gradient(90deg, transparent, var(--info), var(--primary), var(--success), transparent);
  opacity: 0.6;
}
.qp-header { display: flex; align-items: center; gap: 10px; margin-bottom: 4px; }
.qp-icon {
  width: 36px; height: 36px; border-radius: 10px;
  background: linear-gradient(135deg, var(--info), var(--primary));
  display: flex; align-items: center; justify-content: center; font-size: 18px;
  box-shadow: 0 0 16px var(--info-soft);
}
.qp-header h3 { font-size: 15px; font-weight: 700; margin: 0; }
.qp-desc { font-size: 12px; color: var(--text-muted); margin-bottom: 16px; line-height: 1.5; }
.preset-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: 12px; }
.preset-card {
  border: 1px solid var(--border); border-radius: var(--radius); padding: 16px 18px;
  cursor: pointer; transition: all 0.18s; position: relative; overflow: hidden;
  background: var(--surface-2); display: flex; flex-direction: column;
}
.preset-card:hover { transform: translateY(-2px); border-color: var(--primary); box-shadow: var(--shadow-md); }
.preset-ribbon { position: absolute; top: 8px; right: -22px; font-size: 9px; background: var(--info); color: #fff; padding: 2px 26px; transform: rotate(45deg); font-weight: 600; }
.preset-icon { font-size: 24px; width: 42px; height: 42px; border-radius: 10px; display: flex; align-items: center; justify-content: center; margin-bottom: 10px; }
.preset-icon.blue { background: var(--primary-soft); }
.preset-icon.green { background: var(--success-soft); }
.preset-icon.purple { background: var(--info-soft); }
.preset-icon.orange { background: var(--warning-soft); }
.preset-title { font-weight: 700; font-size: 13.5px; display: flex; align-items: center; gap: 8px; }
.preset-steps-indicator { font-size: 10px; color: var(--text-muted); background: var(--surface); padding: 2px 8px; border-radius: 10px; border: 1px solid var(--border); }
.preset-desc { font-size: 12px; color: var(--text-2); line-height: 1.5; margin: 6px 0 10px; }
.preset-tags { margin-top: auto; display: flex; gap: 5px; flex-wrap: wrap; }
.preset-tag { font-size: 10px; padding: 2px 8px; border-radius: 4px; background: var(--primary-soft); color: var(--primary); font-weight: 500; }

/* ===== 编辑器 ===== */
.editor { padding: 28px 30px; max-width: 980px; margin: 0 auto; display: flex; flex-direction: column; gap: 18px; }
.editor-title { font-size: 19px; font-weight: 700; display: flex; align-items: center; gap: 12px; }
.edit-icon {
  width: 38px; height: 38px; border-radius: 10px;
  background: linear-gradient(135deg, var(--info), var(--primary));
  display: flex; align-items: center; justify-content: center; font-size: 17px;
  box-shadow: 0 0 20px var(--info-soft);
}
.form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; font-weight: 600; color: var(--text-2); }
.required { color: var(--danger); }
.hint { font-size: 11px; }
.hint-ok { color: var(--success); }
.hint-err { color: var(--danger); }
textarea.input { resize: vertical; font-family: inherit; }

/* 串联说明 */
.chain-explain { border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface-2); overflow: hidden; }
.ce-head {
  padding: 12px 16px; cursor: pointer; user-select: none; font-size: 13px; font-weight: 600; color: var(--primary);
  display: flex; align-items: center; gap: 6px;
}
.ce-toggle { transition: transform 0.2s; }
.ce-toggle.open { transform: rotate(90deg); }
.mode-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; padding: 0 16px 14px; }
.mode-item { padding: 12px; border-radius: var(--radius-sm); font-size: 12px; line-height: 1.6; border: 1px solid var(--border); background: var(--surface); }
.mode-icon { font-size: 20px; margin-bottom: 6px; }
.mode-title { font-weight: 700; font-size: 13px; margin-bottom: 4px; }
.mode-desc { color: var(--text-2); font-size: 11px; }
.mode-example { color: var(--warning); font-size: 10px; margin-top: 5px; font-style: italic; }
.mode-a { border-left: 3px solid var(--primary); }
.mode-b { border-left: 3px solid var(--warning); }
.mode-c { border-left: 3px solid var(--info); }

/* ===== 实时流程图 ===== */
.flow-preview { border: 1px solid var(--primary); border-radius: var(--radius); padding: 18px 20px; background: var(--primary-soft); }
.flow-header { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 700; color: var(--primary-600); margin-bottom: 14px; }
.flow-header::after { content: ''; flex: 1; height: 1px; background: linear-gradient(90deg, var(--primary), transparent); }
.flow-empty { text-align: center; color: var(--text-muted); font-size: 13px; padding: 30px; border: 2px dashed var(--border-strong); border-radius: var(--radius-sm); font-style: italic; }
.flow-row { display: flex; align-items: center; overflow-x: auto; padding: 6px 0; }
.flow-step {
  display: flex; align-items: center; gap: 7px; padding: 9px 12px;
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm);
  font-size: 12px; flex-shrink: 0; white-space: nowrap;
}
.flow-step-no { background: var(--primary); color: #fff; width: 24px; height: 24px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 11px; flex-shrink: 0; }
.flow-tag { padding: 2px 8px; border-radius: 4px; font-size: 10px; font-weight: 600; }
.flow-tag.latent { background: var(--accent-soft); color: var(--accent); }
.flow-tag.carry { background: var(--warning-soft); color: var(--warning); }
.flow-zone { font-size: 10px; padding: 2px 7px; border-radius: 4px; background: var(--info-soft); color: var(--info); }
.flow-state { font-size: 10px; color: var(--text-muted); }
.flow-arrow { color: var(--text-muted); font-size: 15px; flex-shrink: 0; }
.flow-chain-marker { display: inline-flex; align-items: center; gap: 3px; font-size: 10px; padding: 1px 6px; border-radius: 3px; }
.flow-chain-marker.chain { color: var(--accent); background: var(--accent-soft); }
.flow-chain-marker.back { color: var(--warning); background: var(--warning-soft); }
.flow-chain-marker.indep { color: var(--text-muted); background: var(--surface-3); }
.flow-fallback-tag { display: inline-flex; align-items: center; gap: 3px; font-size: 9px; padding: 1px 5px; border-radius: 3px; background: var(--warning-soft); color: var(--warning); }
.flow-fallback-tag.primary { background: var(--accent-soft); color: var(--accent); }
.flow-label { font-size: 9px; color: var(--text-muted); }
.flow-connector { display: flex; align-items: center; padding: 0 4px; flex-shrink: 0; position: relative; }
.flow-connector .fc-line { width: 20px; height: 2px; background: linear-gradient(90deg, var(--primary-soft), var(--info-soft)); position: relative; }
.fc-arrow { color: var(--text-muted); font-size: 10px; }
.flow-footer { margin-top: 12px; padding-top: 10px; border-top: 1px solid var(--border-strong); font-size: 11px; color: var(--text-muted); }

/* ===== 步骤编排 ===== */
.step-section { margin-top: 6px; }
.section-label { font-size: 16px; font-weight: 700; display: flex; align-items: center; gap: 10px; }
.label-icon { width: 30px; height: 30px; border-radius: 8px; background: var(--primary-soft); display: flex; align-items: center; justify-content: center; font-size: 15px; }
.section-hint { font-size: 12px; color: var(--text-muted); margin-top: 6px; line-height: 1.6; }
.steps-empty { margin-top: 8px; }

.step-pipeline { display: flex; flex-direction: column; position: relative; }
.step-pipeline::before {
  content: ''; position: absolute; left: 38px; top: 42px; bottom: 42px; width: 2px;
  background: linear-gradient(180deg, var(--primary), var(--success), var(--info));
  opacity: 0.18;
}
.step-card {
  position: relative; z-index: 1; background: var(--surface-2);
  border: 1px solid var(--border); border-radius: var(--radius); padding: 18px 20px;
  transition: all 0.15s;
}
.step-card:hover { border-color: var(--border-strong); }
.step-card.dragging { opacity: 0.35; transform: scale(0.98); }
.step-card.collapsed .step-body { display: none; }
.step-card.collapsed .step-footer { display: none; }
.step-card.collapsed .fallback-section { display: none; }
.step-header { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.step-drag-handle { cursor: grab; color: var(--text-muted); opacity: 0.4; transition: opacity 0.15s; display: flex; flex-shrink: 0; }
.step-card:hover .step-drag-handle { opacity: 0.85; color: var(--accent); }
.step-num { width: 32px; height: 32px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 13px; flex-shrink: 0; color: #fff; }
.step-num.step-1 { background: linear-gradient(135deg, var(--success), #0ea878); box-shadow: 0 0 12px var(--success-soft); }
.step-num.step-mid { background: linear-gradient(135deg, var(--primary), #3b6fd4); box-shadow: 0 0 12px var(--primary-soft); }
.step-num.step-last { background: linear-gradient(135deg, var(--info), var(--info)); box-shadow: 0 0 12px var(--info-soft); }
.step-type-toggle { display: inline-flex; align-items: center; gap: 3px; padding: 3px; border-radius: 8px; background: var(--surface); border: 1px solid var(--border); flex-shrink: 0; }
.st-option { padding: 3px 10px; border-radius: 6px; font-size: 11px; font-weight: 600; cursor: pointer; color: var(--text-muted); white-space: nowrap; transition: all 0.15s; }
.st-option:hover { background: var(--surface-3); color: var(--text-2); }
.st-option.active-latent { background: var(--accent-soft); color: var(--accent); box-shadow: 0 0 8px var(--accent-soft); }
.st-option.active-carry { background: var(--warning-soft); color: var(--warning); box-shadow: 0 0 8px var(--warning-soft); }
.step-label-input { flex: 1; min-width: 120px; font-size: 12px; }
.chain-toggle { display: flex; align-items: center; gap: 6px; }
.chain-check { display: flex; align-items: center; gap: 5px; font-size: 11px; color: var(--text-2); cursor: pointer; padding: 4px 10px; border-radius: 999px; border: 1px solid var(--border); white-space: nowrap; }
.chain-check input { accent-color: var(--primary); }
.chain-hint { font-size: 10px; color: var(--primary); padding: 2px 8px; background: var(--primary-soft); border-radius: 4px; }
.step-summary { display: inline-flex; align-items: center; gap: 6px; font-size: 11px; color: var(--text-2); }
.step-card.collapsed .step-summary { display: inline-flex !important; }
.ss-tag { font-size: 10px; padding: 2px 8px; border-radius: 4px; font-weight: 500; white-space: nowrap; }
.ss-latent { background: var(--accent-soft); color: var(--accent); }
.ss-carry { background: var(--warning-soft); color: var(--warning); }
.ss-from { background: var(--primary-soft); color: var(--primary); }
.ss-to { background: var(--success-soft); color: var(--success); }
.ss-arrow { color: var(--text-muted); font-size: 12px; }
.ss-meta { font-size: 10px; color: var(--text-muted); }
.step-collapse-btn { width: 28px; height: 28px; display: flex; align-items: center; justify-content: center; border: 1px solid var(--border); border-radius: 6px; background: transparent; color: var(--text-muted); cursor: pointer; flex-shrink: 0; transition: all 0.15s; }
.step-collapse-btn:hover { border-color: var(--primary); color: var(--primary); background: var(--primary-soft); }
.step-collapse-btn.collapsed { transform: rotate(-90deg); }
.remove-step { width: 28px; height: 28px; display: flex; align-items: center; justify-content: center; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--danger); cursor: pointer; flex-shrink: 0; opacity: 0.7; transition: all 0.15s; }
.remove-step:hover { opacity: 1; border-color: var(--danger); background: var(--danger-soft); }

.step-body { display: flex; flex-direction: column; margin-top: 16px; }
.step-row { display: flex; align-items: stretch; gap: 10px; }
.step-block { flex: 1; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 12px 14px; display: flex; flex-direction: column; gap: 8px; }
.step-block.block-disabled { opacity: 0.7; }
.step-block-label { font-size: 10px; font-weight: 700; color: var(--text-2); }
.step-zone-select { width: 100%; padding: 5px 9px; font-size: 11.5px; }
.step-state-row { display: flex; align-items: center; gap: 4px; font-size: 11px; }
.step-state-row select { flex: 1; min-width: 0; font-size: 10.5px; padding: 4px 6px; }
.st-step select { font-size: 10.5px; }
.st-label { font-size: 10px; color: var(--text-muted); white-space: nowrap; }
.st-arrow { color: var(--primary); font-size: 10px; flex-shrink: 0; }
.step-arrow-center { display: flex; align-items: center; justify-content: center; padding: 0 3px; color: var(--text-muted); font-size: 20px; position: relative; flex-shrink: 0; }
.step-arrow-center span { background: var(--surface-2); border-radius: 50%; width: 30px; height: 30px; display: flex; align-items: center; justify-content: center; }
.dynamic-toggle { display: flex; align-items: center; gap: 5px; font-size: 10.5px; color: var(--text-muted); cursor: pointer; white-space: nowrap; }
.dynamic-toggle input { accent-color: var(--warning); }
.exclude-row { display: flex; flex-direction: column; gap: 3px; }
.exclude-label { font-size: 10px; color: var(--text-muted); }
.exclude-input { font-size: 11px; padding: 4px 8px; width: 100%; }
.scope-row { display: flex; flex-direction: column; gap: 3px; }
.scope-label { font-size: 10px; color: var(--text-muted); }
.scope-input { font-size: 11px; padding: 4px 8px; width: 100%; }

/* ===== 降级源 ===== */
.fallback-section { margin-top: 14px; padding-top: 14px; border-top: 1px dashed var(--border-strong); }
.fallback-header { display: flex; align-items: center; gap: 6px; margin-bottom: 4px; font-size: 12px; font-weight: 600; color: var(--warning); }
.fallback-hint { font-size: 11px; color: var(--text-muted); margin-bottom: 10px; }
.fallback-list { display: flex; flex-direction: column; gap: 6px; margin-bottom: 8px; }
.fallback-item { display: flex; align-items: center; gap: 6px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 8px 10px; }
.fb-level { font-size: 10px; font-weight: 700; color: var(--warning); background: var(--warning-soft); border-radius: 50%; width: 22px; height: 22px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.fb-label { font-size: 10px; color: var(--text-muted); flex-shrink: 0; }
.fb-input { font-size: 11px; padding: 4px 8px; min-width: 0; }
.fb-input.sm { flex: 1; }
.fb-arrow { color: var(--warning); font-size: 10px; flex-shrink: 0; }
.fb-remove { background: none; border: none; color: var(--danger); cursor: pointer; padding: 2px; opacity: 0.6; flex-shrink: 0; display: flex; }
.fb-remove:hover { opacity: 1; }
.fallback-none { font-size: 11px; color: var(--text-muted); padding: 2px 0 6px; }
.fb-designated-row { flex: 1 1 100%; display: flex; flex-direction: column; gap: 3px; }
.btn-add-fallback { font-size: 11px; padding: 4px 12px; color: var(--warning); background: var(--warning-soft); border: 1px solid var(--warning); border-radius: var(--radius-sm); cursor: pointer; }
.btn-add-fallback:hover { background: var(--warning); color: #fff; }

/* ===== 连接线 ===== */
.step-connector { display: flex; align-items: center; justify-content: center; height: 38px; position: relative; z-index: 1; }
.step-connector .sc-line { width: 2px; height: 26px; background: linear-gradient(180deg, rgba(37, 99, 235, 0.3), rgba(22, 163, 74, 0.4)); }
.sc-arrow { position: absolute; bottom: 2px; color: var(--success); font-size: 10px; opacity: 0.7; }
.sc-label { position: absolute; left: 52px; font-size: 10px; color: var(--text-muted); white-space: nowrap; }

.add-step-btn { margin-top: 12px; align-self: flex-start; }
.editor-actions { display: flex; gap: 10px; margin-top: 24px; padding-top: 20px; border-top: 1px solid var(--border); }

@media (max-width: 900px) {
  .form-row { grid-template-columns: 1fr; }
  .mode-grid { grid-template-columns: 1fr; }
  .step-row { flex-direction: column; }
  .step-arrow-center { padding: 6px 0; }
}
</style>
