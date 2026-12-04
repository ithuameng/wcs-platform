<script setup lang="ts">
import { ref, computed, reactive, watch, nextTick, onMounted, onUnmounted, markRaw } from "vue";
import { VueFlow, useVueFlow, MarkerType } from "@vue-flow/core";
import type { Node, Edge, Connection } from "@vue-flow/core";
import { Background } from "@vue-flow/background";
import { Controls } from "@vue-flow/controls";
import { MiniMap } from "@vue-flow/minimap";
import { Plus, Save, FolderOpen, FilePlus2, LayoutGrid, CheckCircle2, AlertTriangle, SlidersHorizontal, ShieldCheck, FileCode2, Copy, Trash2, Layers, X, Info, Workflow, Search, ChevronDown } from "lucide-vue-next";

import "@vue-flow/core/dist/style.css";
import "@vue-flow/core/dist/theme-default.css";
import "@vue-flow/controls/dist/style.css";
import "@vue-flow/minimap/dist/style.css";

import FlowNodeCard from "./FlowNodeCard.vue";
import { toast } from "@/composables/useToast";
import type { NodeTypeSchema, SelectOption, ConditionGroup, ConditionRow, EdgeSemantic, GraphParamDef, PlanGraphDefinition, CompiledStep, SearchRule, SignalConditionRow, SignalWriteRow } from "@/types/flow";
import { NODE_CATALOG, NODE_CATEGORY_META, CONDITION_OPS, CONDITION_FIELDS, VALUELESS_OPS, POSITION_STATE_OPTIONS, VEHICLE_CLASS_OPTIONS, SEARCH_ALGO_OPTIONS, SEARCH_ALGO_NEEDS_AISLE, SEARCH_ALGO_NEEDS_ROW, SEARCH_ALGO_ROLE, SEARCH_ROLE_OPTIONS, getConditionField, getNodeType, createDefaultParams, createSearchRule, createSignalCondition, createSignalWrite, mergeNodeTypes, SIGNAL_FIELD_SENTINEL, SIGNAL_FIELD_OPS, isSignalField, splitSignalField, buildSignalField, describeSignalField } from "./nodeCatalog";
import { compileGraph, autoLayout } from "./compiler";
import { createEmptyGraph, cloneGraph } from "./graphUtils";
import { listGraphs, saveGraph, deleteGraph, setGraphEnabled, fetchNodeTypes, readDraft, writeDraft, clearDraft, parseElGraph, renderElText, fetchElSample, type GraphSummary } from "@/api/orchestration";
import { getDevices, getVariables } from "@/api/plc";
import type { PlcDevice, PlcVariable } from "@/types/plc";
import EmptyState from "@/components/EmptyState.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useFlowNav } from "@/composables/useFlowNav";
import { listActiveDirections } from "@/api/directions";
import { confirm, useConfirm } from "@/composables/useConfirm";

/* ============ Vue Flow 画布 store ============ */
const FLOW_ID = "task-flow-designer";
const vf = useVueFlow(FLOW_ID);
const { nodes, edges, addNodes, addEdges, removeNodes, removeEdges, findNode, screenToFlowCoordinate, fitView } = vf;
const nodeTypes: any = { flowNode: markRaw(FlowNodeCard) };
const wrapRef = ref<HTMLElement | null>(null);

/* ============ 图元数据 ============ */
const meta = reactive({ graphCode: "", strategyName: "", displayName: "", directionCode: "", description: "" });
const graphParams = ref<GraphParamDef[]>([]);
const directions = ref<{ code: string; displayName: string }[]>([]);
const catalog = ref<NodeTypeSchema[]>(NODE_CATALOG);
const categories = ["trigger", "vehicle", "signal", "conveyor", "device", "logic", "end"] as const;

function nodesOf(cat: string) {
  return catalog.value.filter((s) => s.category === cat);
}

/* ============ 边样式与语义 ============ */
function edgeStyle(on: EdgeSemantic) {
  const color = on === "fail" ? "var(--danger)" : on === "pass" ? "var(--success)" : "var(--border-strong)";
  return { stroke: color, strokeWidth: 1.6 };
}
function edgeLabel(on: EdgeSemantic) {
  return on === "pass" ? "满足" : on === "fail" ? "不满足" : undefined;
}
function buildEdge(source: string, target: string, on: EdgeSemantic, id: string): Edge {
  return {
    id,
    source,
    target,
    sourceHandle: on === "pass" ? "pass" : on === "fail" ? "fail" : undefined,
    type: "smoothstep",
    label: edgeLabel(on),
    labelBgPadding: [4, 2] as [number, number],
    labelBgBorderRadius: 4,
    animated: on !== "always",
    markerEnd: MarkerType.ArrowClosed,
    style: edgeStyle(on),
    data: { on },
  } as Edge;
}

let edgeSeq = 0;
function onConnect(conn: Connection) {
  if (!conn.source || !conn.target) return;
  const src = findNode(conn.source) as any;
  const type = src?.data?.nodeType;
  let on: EdgeSemantic = "always";
  if (type === "GUARD") on = conn.sourceHandle === "fail" ? "fail" : "pass";

  if (type === "GUARD") {
    const dup = edges.value.find((e) => e.source === conn.source && ((e.data as any)?.on ?? "always") === on);
    if (dup) { toast("error", on === "pass" ? "「满足」分支已连线" : "「不满足」分支已连线"); return; }
  } else if (type === "PARALLEL_FORK") {
    const dup = edges.value.find((e) => e.source === conn.source && e.target === conn.target);
    if (dup) { toast("error", "该分支已连线"); return; }
  } else {
    const exist = edges.value.find((e) => e.source === conn.source);
    if (exist) { toast("error", "主线出边必须唯一，请先删除已有连线"); return; }
  }
  addEdges([buildEdge(conn.source, conn.target, on, `e-${Date.now()}-${edgeSeq++}`)]);
}

/* ============ 节点增删 ============ */
let nodeSeq = 0;
function spawnNode(schema: NodeTypeSchema, pos: { x: number; y: number }) {
  if (schema.singleton && nodes.value.some((n) => (n.data as any)?.nodeType === schema.type)) {
    toast("error", `「${schema.displayName}」节点已存在`);
    return;
  }
  let p = { ...pos };
  while (nodes.value.some((n) => Math.abs(n.position.x - p.x) < 10 && Math.abs(n.position.y - p.y) < 20)) {
    p = { x: p.x, y: p.y + 124 };
  }
  const node = {
    id: `${schema.type.toLowerCase()}-${Date.now()}-${nodeSeq++}`,
    type: "flowNode",
    position: p,
    data: { nodeType: schema.type, label: schema.displayName, params: createDefaultParams(schema), invalid: false, invalidMsg: "" },
  } as unknown as Node;
  addNodes([node]);
  selectedNodeId.value = node.id;
  rightTab.value = "props";
}

function centerPos() {
  const el = wrapRef.value;
  if (!el) return { x: 160, y: 120 };
  const r = el.getBoundingClientRect();
  const p = screenToFlowCoordinate({ x: r.left + r.width / 2 - 110, y: r.top + r.height / 2 - 30 });
  return { x: p.x, y: p.y };
}

function onDragStart(e: DragEvent, schema: NodeTypeSchema) {
  e.dataTransfer?.setData("application/wcs-node", schema.type);
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "move";
}
function onDrop(e: DragEvent) {
  e.preventDefault();
  const type = e.dataTransfer?.getData("application/wcs-node");
  if (!type) return;
  const schema = getNodeType(type);
  if (!schema) return;
  const p = screenToFlowCoordinate({ x: e.clientX, y: e.clientY });
  spawnNode(schema, { x: p.x - 110, y: p.y - 30 });
}
function onDragOver(e: DragEvent) {
  e.preventDefault();
  if (e.dataTransfer) e.dataTransfer.dropEffect = "move";
}

/* ============ 选中态 ============ */
const selectedNodeId = ref<string | null>(null);
const selectedEdgeId = ref<string | null>(null);
const rightTab = ref<"props" | "check" | "plan">("props");
const selectedNode = computed(() => nodes.value.find((n) => n.id === selectedNodeId.value) ?? null);
const selectedEdge = computed(() => edges.value.find((e) => e.id === selectedEdgeId.value) ?? null);
const selectedSchema = computed<NodeTypeSchema | undefined>(() => {
  const t = (selectedNode.value?.data as any)?.nodeType;
  return t ? getNodeType(t) : undefined;
});
const editParams = computed<Record<string, any>>(() => ((selectedNode.value?.data as any)?.params ?? {}) as Record<string, any>);

function onNodeClick(e: any) {
  selectedNodeId.value = e?.node?.id ?? null;
  selectedEdgeId.value = null;
  rightTab.value = "props";
}
function onEdgeClick(e: any) {
  selectedEdgeId.value = e?.edge?.id ?? null;
  selectedNodeId.value = null;
  rightTab.value = "props";
}
function onPaneClick() {
  selectedNodeId.value = null;
  selectedEdgeId.value = null;
}
function removeSelectedNode() {
  const n = selectedNode.value;
  if (!n) return;
  const t = (n.data as any)?.nodeType;
  if (t === "START" || t === "END") { toast("error", "触发器 / 结束节点不可删除"); return; }
  removeNodes([n.id]);
  selectedNodeId.value = null;
}
function removeSelectedEdge() {
  const e = selectedEdge.value;
  if (!e) return;
  removeEdges([e.id]);
  selectedEdgeId.value = null;
}
function onKeydown(ev: KeyboardEvent) {
  // Ctrl/Cmd + O：快速打开图库切换（输入框内也生效）
  if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === "o") {
    ev.preventDefault();
    openLibMenu();
    return;
  }
  // Esc：关闭图库下拉（焦点不在搜索框时也能关）
  if (ev.key === "Escape" && libMenuOpen.value) {
    closeLibMenu();
    return;
  }
  const el = ev.target as HTMLElement | null;
  if (el && (el.tagName === "INPUT" || el.tagName === "TEXTAREA" || el.tagName === "SELECT" || el.isContentEditable)) return;
  if (ev.key !== "Delete" && ev.key !== "Backspace") return;
  if (selectedNodeId.value) { ev.preventDefault(); removeSelectedNode(); }
  else if (selectedEdgeId.value) { ev.preventDefault(); removeSelectedEdge(); }
}

/* ============ 图定义 / 编译 ============ */
const graph = computed<PlanGraphDefinition>(() => ({
  graphCode: meta.graphCode,
  strategyName: meta.strategyName,
  displayName: meta.displayName,
  directionCode: meta.directionCode,
  description: meta.description,
  graphParams: graphParams.value.map((p) => ({ ...p })),
  nodes: nodes.value.map((n) => ({
    nodeId: n.id,
    nodeType: String((n.data as any)?.nodeType ?? ""),
    label: String((n.data as any)?.label ?? ""),
    position: { x: n.position?.x ?? 0, y: n.position?.y ?? 0 },
    params: ((n.data as any)?.params ?? {}) as Record<string, any>,
  })),
  edges: edges.value.map((e) => ({
    edgeId: e.id,
    source: e.source,
    target: e.target,
    on: (((e.data as any)?.on ?? "always") as EdgeSemantic),
  })),
}));

const compiled = computed(() => compileGraph(graph.value));
const errorDiags = computed(() => compiled.value.diagnostics.filter((d) => d.level === "error"));
const errorCount = computed(() => errorDiags.value.length);

watch(
  compiled,
  () => {
    const map = new Map<string, string>();
    for (const d of errorDiags.value) if (d.nodeId) map.set(d.nodeId, d.message);
    for (const n of nodes.value) {
      const msg = map.get(n.id);
      (n.data as any).invalid = !!msg;
      (n.data as any).invalidMsg = msg ?? "";
    }
  },
  { immediate: true },
);

/* ============ 草稿：编辑中自动暂存，避免刷新丢内容 ============ */
const draftPaused = ref(true); // 挂载/恢复决策期间暂停，避免覆盖待恢复的草稿
/** 当前画布是否有未保存改动：切换策略图前据此提示，避免误丢编辑 */
const dirty = ref(false);
let draftTimer: number | undefined;
function hasDraftContent(g: PlanGraphDefinition): boolean {
  return !!(g.graphCode || g.strategyName || g.displayName || g.nodes.length || g.edges.length);
}
watch(graph, (g) => {
  if (draftPaused.value) return;
  dirty.value = true;
  if (draftTimer !== undefined) window.clearTimeout(draftTimer);
  draftTimer = window.setTimeout(() => {
    draftTimer = undefined;
    if (draftPaused.value || !hasDraftContent(g)) return;
    writeDraft(cloneGraph(g));
  }, 800);
});
/** 保存成功/载入已存图时暂停一轮，防止 watch 把刚清掉的草稿又写回来 */
function pauseDraftForTick() {
  draftPaused.value = true;
  dirty.value = false;
  if (draftTimer !== undefined) {
    window.clearTimeout(draftTimer);
    draftTimer = undefined;
  }
  nextTick(() => { draftPaused.value = false; });
}
function onBeforeUnload(e: BeforeUnloadEvent) {
  const draft = readDraft();
  if (!draft || !hasDraftContent(draft.graph)) return;
  e.preventDefault();
  e.returnValue = "";
}

/** 载入图时的节点位置快照：重置布局用，保存后不更新（语义=回到本次打开时的样子） */
let initialPositions: Record<string, { x: number; y: number }> = {};

/* ============ 应用图到画布 ============ */
function applyGraph(def: PlanGraphDefinition) {
  meta.graphCode = def.graphCode ?? "";
  meta.strategyName = def.strategyName ?? "";
  meta.displayName = def.displayName ?? "";
  meta.directionCode = def.directionCode ?? "";
  meta.description = def.description ?? "";
  graphParams.value = (def.graphParams ?? []).map((p) => ({ ...p }));

  const ns = (def.nodes ?? []).map((n) => ({
    id: n.nodeId,
    type: "flowNode",
    position: { x: n.position.x, y: n.position.y },
    data: { nodeType: n.nodeType, label: n.label, params: JSON.parse(JSON.stringify(n.params ?? {})), invalid: false, invalidMsg: "" },
  })) as unknown as Node[];
  const es = (def.edges ?? []).map((e) => buildEdge(e.source, e.target, e.on ?? "always", e.edgeId)) as Edge[];

  initialPositions = Object.fromEntries(
    ns.map((n) => [n.id, { x: n.position.x, y: n.position.y }]),
  );
  vf.setNodes(ns);
  vf.setEdges(es);
  selectedNodeId.value = null;
  selectedEdgeId.value = null;
  if (ns.length) {
    nextTick(() => fitView({ padding: 0.22, duration: 320 }));
  }
}

/* ============ EL 文本视图 ============ */
const elOpen = ref(false);
const elText = ref("");
const elBusy = ref(false);
const elError = ref("");

/** 打开文本视图：优先渲染当前画布，画布为空时给示例 */
async function openElView() {
  elOpen.value = true;
  elError.value = "";
  if (elText.value.trim()) return;
  try {
    elText.value = await renderElText(graph.value);
  } catch {
    elText.value = "";
  }
  if (!elText.value.trim()) {
    elText.value = await fetchElSample();
  }
}

/** 从当前画布生成 EL 文本 */
async function onElRender() {
  elBusy.value = true;
  elError.value = "";
  try {
    elText.value = await renderElText(graph.value);
    toast("success", "已从当前画布生成 EL 文本");
  } catch (e: any) {
    elError.value = e?.message || "渲染失败";
    toast("error", elError.value);
  } finally {
    elBusy.value = false;
  }
}

/** 把 EL 文本应用到画布 */
async function onElApply() {
  elBusy.value = true;
  elError.value = "";
  try {
    const def = await parseElGraph(elText.value);
    applyGraph(def);
    elOpen.value = false;
    toast("success", "已应用到画布");
  } catch (e: any) {
    elError.value = e?.message || "解析失败";
    toast("error", elError.value);
  } finally {
    elBusy.value = false;
  }
}

/** 载入示例 EL */
async function onElSample() {
  const s = await fetchElSample();
  if (s) {
    elText.value = s;
    elError.value = "";
  }
}

/** 复制 EL 文本 */
async function onElCopy() {
  try {
    await navigator.clipboard.writeText(elText.value);
    toast("success", "已复制到剪贴板");
  } catch {
    toast("error", "复制失败");
  }
}

/* ============ 工具栏动作 ============ */
const saving = ref(false);
const library = ref<GraphSummary[]>([]);
const togglingCode = ref("");

/* ---------- 图库下拉快速切换 ---------- */
const libMenuOpen = ref(false);
const libLoading = ref(false);
const libQuery = ref("");
const libActive = ref(0);
const libRootEl = ref<HTMLElement | null>(null);
const libSearchEl = ref<HTMLInputElement | null>(null);

const libFiltered = computed(() => {
  const q = libQuery.value.trim().toLowerCase();
  if (!q) return library.value;
  return library.value.filter((g) =>
    [g.displayName, g.strategyName, g.graphCode, g.directionCode]
      .some((v) => String(v ?? "").toLowerCase().includes(q)),
  );
});
/** 图库列表：按更新时间倒序；键盘上下键导航顺序同此 */
const libNav = computed(() =>
  libFiltered.value
    .slice()
    .sort((a, b) => String(b.updateTime ?? "").localeCompare(String(a.updateTime ?? ""))),
);
function navIndexOf(code: string) {
  return libNav.value.findIndex((g) => g.graphCode === code);
}
watch(libQuery, () => { libActive.value = 0; });
watch(libNav, (list) => {
  if (libActive.value >= list.length) libActive.value = Math.max(0, list.length - 1);
});

/* 图库删除二次确认 */
const {
  open: confirmOpen,
  title: confirmTitle,
  message: confirmMessage,
  danger: confirmDanger,
  confirmText: confirmOkText,
  cancelText: confirmCancelText,
  busy: confirmBusy,
  onOk: onConfirmOk,
  onCancel: onConfirmCancel,
} = useConfirm();

async function refreshLibrary() {
  library.value = await listGraphs();
}
/** 展开/收起图库下拉；展开时刷新列表并聚焦搜索框 */
async function openLibMenu() {
  libMenuOpen.value = !libMenuOpen.value;
  if (!libMenuOpen.value) return;
  libQuery.value = "";
  libActive.value = 0;
  libLoading.value = true;
  try {
    await refreshLibrary();
  } finally {
    libLoading.value = false;
  }
  await nextTick();
  libSearchEl.value?.focus();
}
function closeLibMenu() {
  libMenuOpen.value = false;
}
function scrollLibActiveIntoView() {
  libRootEl.value?.querySelector(".fd-lib-row.active")?.scrollIntoView({ block: "nearest" });
}
function onLibKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") { e.preventDefault(); closeLibMenu(); return; }
  if (!libNav.value.length) return;
  if (e.key === "ArrowDown") {
    e.preventDefault();
    libActive.value = Math.min(libActive.value + 1, libNav.value.length - 1);
    nextTick(scrollLibActiveIntoView);
  } else if (e.key === "ArrowUp") {
    e.preventDefault();
    libActive.value = Math.max(libActive.value - 1, 0);
    nextTick(scrollLibActiveIntoView);
  } else if (e.key === "Enter") {
    e.preventDefault();
    const g = libNav.value[libActive.value];
    if (g) onLibPick(g);
  }
}
/** 下拉中点击某条策略：带未保存改动时先确认，再载入 */
async function onLibPick(def: GraphSummary) {
  if (def.graphCode === meta.graphCode && !dirty.value) { closeLibMenu(); return; }
  if (dirty.value) {
    const ok = await confirm({
      title: "有未保存的改动",
      message: `当前流程「${meta.displayName || meta.graphCode || "未命名"}」有未保存的改动，载入「${def.displayName || def.graphCode}」将丢弃这些改动。`,
      danger: true,
      confirmText: "丢弃并载入",
      cancelText: "取消",
    });
    if (!ok) return;
  }
  applyFromLibrary(def);
}
function onDocClick(e: MouseEvent) {
  if (!libMenuOpen.value) return;
  // 注意：本文件的 Node 被 @vue-flow/core 同名类型遮蔽，这里用 HTMLElement 做元素判断
  const target = e.target as HTMLElement | null;
  if (libRootEl.value && target && !libRootEl.value.contains(target)) closeLibMenu();
}
async function loadDirections() {
  try {
    const r = await listActiveDirections();
    if (r && (r as any).success !== false) {
      directions.value = ((r as any).data ?? []).map((d: any) => ({ code: d.code, displayName: d.displayName || d.code }));
    }
  } catch { /* 方向字典不可用时保持空列表 */ }
}
function newGraph() {
  clearDraft();
  // 空白画布不算「编辑」，避免刚新建就被判为有未保存改动
  pauseDraftForTick();
  applyGraph(createEmptyGraph(meta.directionCode));
  toast("success", "已新建空白流程");
}
function onResetLayout() {
  const hasUntracked = nodes.value.some((n) => !initialPositions[n.id]);
  if (hasUntracked) {
    // 载入后新增的节点没有快照，整图退回算法排布兜底
    const pos = autoLayout(graph.value);
    vf.setNodes(nodes.value.map((n) => ({ ...n, position: pos[n.id] ?? n.position })) as Node[]);
  } else {
    vf.setNodes(nodes.value.map((n) => {
      const p = initialPositions[n.id];
      return { ...n, position: { x: p.x, y: p.y } };
    }) as Node[]);
  }
  nextTick(() => fitView({ padding: 0.22, duration: 320 }));
  toast("success", "已重置布局");
}
async function onSave() {
  if (!meta.strategyName.trim()) { toast("error", "请填写策略标识（strategyName）"); rightTab.value = "props"; return; }
  if (!meta.displayName.trim()) { toast("error", "请填写策略名称"); rightTab.value = "props"; return; }
  if (!meta.graphCode.trim()) meta.graphCode = meta.strategyName.trim();
  if (errorCount.value > 0) { toast("error", `存在 ${errorCount.value} 项校验错误，请先修正`); rightTab.value = "check"; return; }
  saving.value = true;
  try {
    await saveGraph(cloneGraph(graph.value));
    pauseDraftForTick();
    clearDraft();
    await refreshLibrary();
    toast("success", "策略已保存");
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}
function applyFromLibrary(def: PlanGraphDefinition) {
  pauseDraftForTick();
  clearDraft();
  applyGraph(cloneGraph(def));
  libMenuOpen.value = false;
  toast("success", `已载入「${def.displayName || def.graphCode}」`);
}
async function removeFromLibrary(def: PlanGraphDefinition) {
  const ok = await confirm({
    title: "确认删除",
    message: `确定要删除策略图「${def.displayName || def.graphCode}」吗？此操作不可撤销。`,
    danger: true,
    confirmText: "删除",
  });
  if (!ok) return;
  confirmBusy.value = true;
  try {
    await deleteGraph(def.graphCode);
    await refreshLibrary();
    toast("success", "已删除");
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  } finally {
    confirmBusy.value = false;
  }
}
async function toggleLibraryEnabled(def: GraphSummary) {
  if (togglingCode.value) return;
  const enabling = def.enabled === false;
  const name = def.displayName || def.graphCode;
  const ok = await confirm({
    title: enabling ? "确认启用" : "确认停用",
    message: enabling
      ? `确定要启用策略图「${name}」吗？启用后将参与任务编排。`
      : `确定要停用策略图「${name}」吗？停用后该策略图将不再参与任务编排。`,
    danger: !enabling,
    confirmText: enabling ? "启用" : "停用",
  });
  if (!ok) return;
  togglingCode.value = def.graphCode;
  confirmBusy.value = true;
  try {
    await setGraphEnabled(def.graphCode, enabling);
    await refreshLibrary();
    toast("success", enabling ? "已启用" : "已停用");
  } catch (e: any) {
    toast("error", e?.message || "操作失败");
  } finally {
    confirmBusy.value = false;
    togglingCode.value = "";
  }
}
async function copyPlan() {
  const payload = { graph: graph.value, plan: { steps: compiled.value.steps, guards: compiled.value.guards } };
  try {
    await navigator.clipboard.writeText(JSON.stringify(payload, null, 2));
    toast("success", "已复制编译结果 JSON");
  } catch {
    toast("error", "复制失败，请手动选择文本");
  }
}

/* ============ PLC 设备 / 点表选项（数据库加载） ============ */
const plcDevices = ref<PlcDevice[]>([]);
const plcVariables = ref<PlcVariable[]>([]);
const plcOptionsFailed = ref(false);
async function loadPlcOptions() {
  try {
    const [devices, variables] = await Promise.all([getDevices(), getVariables()]);
    plcDevices.value = Array.isArray(devices) ? devices : [];
    plcVariables.value = Array.isArray(variables) ? variables : [];
  } catch {
    // PLC 模块未启用 / 接口不可用时降级为文本输入，不阻断设计器
    plcOptionsFailed.value = true;
  }
}
/** 保留历史/自定义值作为选项，避免存量图里的手填值在下拉中消失 */
function withCurrentValue(options: SelectOption[], current: any): SelectOption[] {
  const value = current == null ? "" : String(current);
  if (!value || options.some((o) => o.value === value)) return options;
  return [{ label: `${value}（库中未找到）`, value }, ...options];
}
function plcDeviceOptions(current?: any): SelectOption[] {
  return withCurrentValue(
    plcDevices.value.map((d) => ({
      label: d.deviceName ? `${d.deviceCode} · ${d.deviceName}` : d.deviceCode,
      value: d.deviceCode,
    })),
    current,
  );
}
function plcVariableOptions(deviceCode: any, current?: any): SelectOption[] {
  const code = deviceCode == null ? "" : String(deviceCode);
  if (!code) {
    return [{ label: "请先选择设备", value: "" }, ...withCurrentValue([], current)];
  }
  const rows = plcVariables.value.filter((v) => code.startsWith("$") || v.deviceCode === code);
  return withCurrentValue(
    rows.map((v) => ({
      label: v.remark ? `${v.varName} · ${v.remark}` : `${v.varName} · ${v.dataType}`,
      value: v.varName,
    })),
    current,
  );
}
function onPlcDeviceChange(f: any, row: Record<string, any>) {
  if (f?.dynamicOptions === "plcDevices") row.tag = "";
}

/* ============ 子流程可引用策略选项（来自启用中的策略图） ============ */
function strategyOptions(current?: any): SelectOption[] {
  const opts = library.value
    .filter((g) => g.enabled !== false && g.graphCode !== meta.graphCode)
    .map((g) => ({
      label: g.displayName ? `${g.strategyName} · ${g.displayName}` : g.strategyName,
      value: g.strategyName,
    }));
  return withCurrentValue(opts, current);
}

/* ============ 参数表单纯函数 ============ */
function fieldVisible(f: any, p: Record<string, any>) {
  if (!f?.showWhen) return true;
  return f.showWhen.in.includes(p[f.showWhen.key]);
}
function paramOptions(f: any, p: Record<string, any>): SelectOption[] {
  if (f?.dynamicOptions === "plcDevices") return plcDeviceOptions(p?.device);
  if (f?.dynamicOptions === "plcVariables") return plcVariableOptions(p?.device, p?.tag);
  if (f?.dynamicOptions === "strategies") return strategyOptions(p?.strategyName);
  return typeof f.options === "function" ? f.options(p) : f.options ?? [];
}
function addGraphParam() {
  graphParams.value.push({ key: "", label: "", value: "" });
}
function removeGraphParam(i: number) {
  graphParams.value.splice(i, 1);
}

/* ---- 守卫条件编辑 ---- */
function ensureCond(): ConditionGroup {
  const p = editParams.value;
  if (!p.condition || !Array.isArray(p.condition.rows)) p.condition = { logic: "AND", rows: [] };
  return p.condition as ConditionGroup;
}
const condRows = computed<ConditionRow[]>(() => {
  const c = editParams.value.condition;
  return c && Array.isArray(c.rows) ? (c.rows as ConditionRow[]) : [];
});
const condLogic = computed(() => (editParams.value.condition?.logic as "AND" | "OR") ?? "AND");
function setCondLogic(v: "AND" | "OR") { ensureCond().logic = v; }
function addCondRow() { ensureCond().rows.push({ field: "direction", op: "eq", value: "" }); }
/** 追加一条 PLC 信号条件（运行期读取点位当前值分流） */
function addSignalCondRow() { ensureCond().rows.push({ field: buildSignalField("", ""), op: "eq", value: "1" }); }
function removeCondRow(i: number) { ensureCond().rows.splice(i, 1); }
function onCondFieldChange(row: ConditionRow) {
  const f = getConditionField(row.field);
  row.op = (f as any)?.ops?.[0] ?? "eq";
  row.value = "";
}
function onFieldChangeEvent(row: ConditionRow, ev: Event) {
  const value = (ev.target as HTMLSelectElement).value;
  if (value === SIGNAL_FIELD_SENTINEL) {
    row.field = buildSignalField("", "");
    row.op = "eq";
    row.value = "1";
    return;
  }
  row.field = value;
  onCondFieldChange(row);
}
/** 信号行：设备变更（下拉 change / 文本 input 共用） */
function onSignalDeviceChange(row: ConditionRow, ev: Event) {
  const device = (ev.target as HTMLInputElement | HTMLSelectElement).value;
  row.field = buildSignalField(device, splitSignalField(row.field).tag);
}
/** 信号行：点位变更（下拉 change / 文本 input 共用） */
function onSignalTagChange(row: ConditionRow, ev: Event) {
  const tag = (ev.target as HTMLInputElement | HTMLSelectElement).value;
  row.field = buildSignalField(splitSignalField(row.field).device, tag);
}
function condOps(row: ConditionRow): SelectOption[] {
  const f: any = isSignalField(row.field) ? { ops: SIGNAL_FIELD_OPS } : getConditionField(row.field);
  return CONDITION_OPS.filter((o) => !f || f.ops.includes(o.value));
}
function condValueOptions(row: ConditionRow): SelectOption[] | undefined {
  return (getConditionField(row.field) as any)?.options;
}
/** 条件字段下拉：PLC 信号点位仅运行期分支可用（编排期守卫无信号变量） */
const condFieldOptions = computed<SelectOption[]>(() =>
  selectedSchema.value?.type === "RUNTIME_GUARD"
    ? CONDITION_FIELDS
    : CONDITION_FIELDS.filter((f) => f.value !== SIGNAL_FIELD_SENTINEL),
);
function isValueless(op: string) { return VALUELESS_OPS.includes(op); }
const hasSignalCond = computed(() => condRows.value.some((r) => isSignalField(r.field)));
function condText(row: ConditionRow) {
  const label = isSignalField(row.field)
    ? describeSignalField(row.field)
    : getConditionField(row.field)?.label ?? row.field;
  const op = CONDITION_OPS.find((o) => o.value === row.op)?.label ?? row.op;
  const val = isValueless(row.op) ? "" : `「${row.value ?? ""}」`;
  return `${label} ${op}${val}`;
}

/* ---- 资源搜索：规则链编辑 ---- */
/** 取（必要时初始化）规则链数组 */
function ensureRules(): SearchRule[] {
  const p = editParams.value;
  if (!Array.isArray(p.rules)) p.rules = [createSearchRule()];
  return p.rules as SearchRule[];
}
const searchRules = computed<SearchRule[]>(() => {
  const r = editParams.value.rules;
  return Array.isArray(r) ? (r as SearchRule[]) : [];
});
function addSearchRule() {
  ensureRules().push(createSearchRule());
}
function removeSearchRule(i: number) {
  const rules = ensureRules();
  if (rules.length <= 1) return;
  rules.splice(i, 1);
}
function ruleNeedsAisle(algo: string) {
  return SEARCH_ALGO_NEEDS_AISLE.includes(algo);
}
function ruleNeedsRow(algo: string) {
  return SEARCH_ALGO_NEEDS_ROW.includes(algo);
}
function ruleNeedsRole(algo: string) {
  return SEARCH_ALGO_ROLE.includes(algo);
}

/* ---- 信号节点：多条件等待 / 批量写入 ---- */
const signalConditions = computed<SignalConditionRow[]>(() => {
  const c = editParams.value.conditions;
  return Array.isArray(c) ? (c as SignalConditionRow[]) : [];
});
const signalWrites = computed<SignalWriteRow[]>(() => {
  const w = editParams.value.writes;
  return Array.isArray(w) ? (w as SignalWriteRow[]) : [];
});
function ensureSignalConditions(): SignalConditionRow[] {
  const p = editParams.value;
  if (!Array.isArray(p.conditions)) p.conditions = [];
  return p.conditions as SignalConditionRow[];
}
function ensureSignalWrites(): SignalWriteRow[] {
  const p = editParams.value;
  if (!Array.isArray(p.writes)) p.writes = [];
  return p.writes as SignalWriteRow[];
}
function addSignalCondition() { ensureSignalConditions().push(createSignalCondition()); }
function removeSignalCondition(i: number) { ensureSignalConditions().splice(i, 1); }
function addSignalWrite() { ensureSignalWrites().push(createSignalWrite()); }
function removeSignalWrite(i: number) { ensureSignalWrites().splice(i, 1); }

/* ============ 计划预览渲染辅助 ============ */
/** 枚举 → 中文短名（沿用节点表单同一份字典，取「 · 」后半段） */
const stateCn = new Map(POSITION_STATE_OPTIONS.map((o) => [o.value, o.label.split(" · ")[1] ?? o.value]));
const vehicleCn = new Map(VEHICLE_CLASS_OPTIONS.map((o) => [o.value, o.label.split(" · ")[1] ?? o.value]));

function stateText(v: string | null) {
  return v ? stateCn.get(v) ?? v : "—";
}
function vehicleText(v: string | null) {
  return v ? vehicleCn.get(v) ?? v : "不限车型";
}

/** 库位状态迁移说明（仅列出配置过的项，避免空值刷屏） */
function migRows(s: CompiledStep) {
  const rows: Array<{ label: string; from: string; to: string; code: string }> = [];
  if (s.expectFromState || s.afterFromState) {
    rows.push({
      label: "起点",
      from: stateText(s.expectFromState),
      to: stateText(s.afterFromState),
      code: `${s.expectFromState ?? "—"} → ${s.afterFromState ?? "—"}`,
    });
  }
  if (s.expectToState || s.afterToState) {
    rows.push({
      label: "目标",
      from: stateText(s.expectToState),
      to: stateText(s.afterToState),
      code: `${s.expectToState ?? "—"} → ${s.afterToState ?? "—"}`,
    });
  }
  return rows;
}

/** stepConfig 的中文标签与取值字典 */
const CFG_LABEL: Record<string, string> = {
  device: "设备", tag: "点位", expect: "期望值", mode: "判定", timeout: "超时",
  onTimeout: "超时处理", fanout: "完成后广播", value: "写入值", pulseMs: "脉冲", verify: "回读校验",
  command: "动作",
};
const CFG_VALUE_CN: Record<string, string> = {
  LEVEL: "电平保持", EDGE: "边沿触发", SUSPEND: "挂起待人工", FAIL: "直接失败",
};

/** 非车辆步骤的 stepConfig 参数摘要（信号类 / 设备搬运；空值直接略过） */
function cfgRows(s: CompiledStep) {
  const c = s.stepConfig;
  if (!c) return [];
  const out: Array<{ label: string; value: string }> = [];
  for (const [k, label] of Object.entries(CFG_LABEL)) {
    const raw = c[k];
    if (raw === undefined || raw === null || raw === "" || raw === false) continue;
    const value = raw === true ? "开启" : CFG_VALUE_CN[String(raw)] ?? String(raw);
    out.push({ label, value: k === "pulseMs" ? `${value} ms` : value });
  }
  return out;
}

/* ============ 页面跳转载荷 ============ */
// inject 只能在 setup 期取：onMounted 的 await 之后 currentInstance 已复位，
// 此时再调 useFlowNav() 会退化为 null，导致带图跳转失效。
const flowNav = useFlowNav();

/* ============ 生命周期 ============ */
onMounted(async () => {
  window.addEventListener("keydown", onKeydown);
  window.addEventListener("beforeunload", onBeforeUnload);
  document.addEventListener("click", onDocClick);
  await Promise.all([refreshLibrary(), loadDirections(), loadPlcOptions()]);
  try {
    const dtos = await fetchNodeTypes();
    if (dtos && dtos.length) catalog.value = mergeNodeTypes(dtos);
  } catch { /* 后端节点注册表不可用时回落前端镜像 */ }
  // 带图跳转时直接打开指定策略图；否则呈现新建空白流程
  const pendingCode = flowNav ? flowNav.consume() : null;
  const pending = pendingCode ? library.value.find((g) => g.graphCode === pendingCode) : null;

  const draft = readDraft();
  let restored = false;
  if (draft && hasDraftContent(draft.graph)) {
    const when = new Date(draft.savedAt).toLocaleString();
    restored = await confirm({
      title: "恢复未保存的草稿",
      message: `检测到 ${when} 的草稿（${draft.graph.nodes.length} 个节点），是否恢复？选择「不恢复」将${pending ? "载入策略图" : "打开空白画布"}。`,
      confirmText: "恢复草稿",
      cancelText: "不恢复",
    });
  }
  if (restored && draft) {
    applyGraph(cloneGraph(draft.graph));
    toast("success", "已恢复草稿");
  } else {
    if (draft) clearDraft();
    // 载入已存图/空白画布不算「编辑」，避免刚拒绝恢复又立刻生成新草稿
    pauseDraftForTick();
    if (pending) {
      applyGraph(cloneGraph(pending));
      toast("success", `已载入「${pending.displayName || pending.graphCode}」`);
    } else {
      applyGraph(createEmptyGraph(""));
    }
  }
  draftPaused.value = false;
});
onUnmounted(() => {
  window.removeEventListener("keydown", onKeydown);
  window.removeEventListener("beforeunload", onBeforeUnload);
  document.removeEventListener("click", onDocClick);
  if (draftTimer !== undefined) window.clearTimeout(draftTimer);
  // confirm 为模块级单例，离开页面时关闭残留的确认框，避免下次进入误弹
  if (confirmOpen.value) onConfirmCancel();
});
</script>

<template>
  <div class="fd">
    <header class="fd-bar">
      <div class="fd-title">
        <span class="fd-title-icon"><Workflow :size="17" /></span>
        <div class="fd-title-txt">
          <strong>{{ meta.displayName || "未命名任务流程" }}</strong>
          <span class="fd-title-sub">
            <code>{{ meta.strategyName || "未命名标识" }}</code>
            <em v-if="meta.directionCode">· {{ meta.directionCode }}</em>
          </span>
        </div>
      </div>
      <div class="fd-actions">
        <button class="fd-btn" @click="newGraph"><FilePlus2 :size="14" /> 新建</button>
        <div ref="libRootEl" class="fd-lib-wrap">
          <button
            class="fd-btn"
            :class="{ 'fd-lib-on': libMenuOpen }"
            title="快速切换策略图（Ctrl+O）"
            @click="openLibMenu"
          >
            <FolderOpen :size="14" /> 图库
            <ChevronDown :size="13" class="fd-lib-caret" />
          </button>
          <Transition name="fd-lib">
            <div v-if="libMenuOpen" class="fd-lib-menu">
              <div class="fd-lib-search">
                <Search :size="13" class="fd-lib-search-ic" />
                <input
                  ref="libSearchEl"
                  v-model="libQuery"
                  class="fd-lib-input"
                  placeholder="搜索名称 / 标识 / 方向"
                  spellcheck="false"
                  @keydown="onLibKeydown"
                />
                <button v-if="libQuery" class="fd-icon-btn" title="清空" @click="libQuery = ''">
                  <X :size="12" />
                </button>
              </div>

              <div class="fd-lib-list">
                <p v-if="libLoading" class="fd-lib-empty">加载中…</p>
                <p v-else-if="!libNav.length" class="fd-lib-empty">
                  {{ libQuery ? "无匹配的策略图" : "暂无已保存的策略，先在画布中设计并保存" }}
                </p>
                <template v-for="g in libNav" :key="g.graphCode">
                  <div
                    class="fd-lib-row"
                    :class="{ active: navIndexOf(g.graphCode) === libActive, current: g.graphCode === meta.graphCode }"
                    @click="onLibPick(g)"
                    @mouseenter="libActive = navIndexOf(g.graphCode)"
                  >
                    <div class="fd-lib-txt">
                      <strong>
                        <span class="fd-lib-name">{{ g.displayName || g.graphCode }}</span>
                        <span v-if="g.graphCode === meta.graphCode" class="fd-lib-cur">当前</span>
                      </strong>
                      <small>
                        <code>{{ g.strategyName }}</code>
                        <em v-if="g.directionCode"> · {{ g.directionCode }}</em>
                        · {{ g.nodes?.length ?? 0 }} 节点 / {{ g.stepCount ?? "—" }} 步
                      </small>
                    </div>
                    <div class="fd-lib-ops">
                      <button
                        class="fd-lib-badge"
                        :class="g.enabled === false ? 'off' : 'on'"
                        :disabled="togglingCode === g.graphCode"
                        :title="g.enabled === false ? '点击启用' : '点击停用'"
                        @click.stop="toggleLibraryEnabled(g)"
                      >
                        {{ g.enabled === false ? "停用" : "启用" }}
                      </button>
                      <button class="fd-icon-btn danger" title="删除" @click.stop="removeFromLibrary(g)">
                        <Trash2 :size="13" />
                      </button>
                    </div>
                  </div>
                </template>
              </div>
            </div>
          </Transition>
        </div>
        <button class="fd-btn" @click="onResetLayout"><LayoutGrid :size="14" /> 重置布局</button>
        <button class="fd-btn" @click="openElView"><FileCode2 :size="14" /> 文本视图</button>
        <button class="fd-btn" :class="errorCount ? 'warn' : 'ok'" @click="rightTab = 'check'">
          <AlertTriangle v-if="errorCount" :size="14" />
          <CheckCircle2 v-else :size="14" />
          {{ errorCount ? `校验 ${errorCount} 项` : "校验通过" }}
        </button>
        <button class="fd-btn primary" :disabled="saving" @click="onSave">
          <Save :size="14" /> {{ saving ? "保存中…" : "保存策略" }}
        </button>
      </div>
    </header>

    <div class="fd-body">
      <aside class="fd-palette">
        <div class="fd-sec-title"><Layers :size="13" /> 节点库</div>
        <div v-for="cat in categories" :key="cat" class="fd-cat">
          <div class="fd-cat-head" :style="{ '--tone': NODE_CATEGORY_META[cat]?.tone || 'var(--primary)' }">
            {{ NODE_CATEGORY_META[cat]?.label || cat }}
          </div>
          <button
            v-for="s in nodesOf(cat)"
            :key="s.type"
            class="fd-pal-item"
            :style="{ '--tone': s.tone }"
            draggable="true"
            @dragstart="onDragStart($event, s)"
            @click="spawnNode(s, centerPos())"
          >
            <span class="fd-pal-icon"><component :is="s.icon" :size="14" /></span>
            <span class="fd-pal-txt">
              <span class="fd-pal-name">{{ s.displayName }}</span>
              <span class="fd-pal-desc">{{ s.desc }}</span>
            </span>
            <Plus class="fd-pal-plus" :size="13" />
          </button>
        </div>
        <p class="fd-hint">拖拽到画布，或点击直接添加</p>
      </aside>

      <div ref="wrapRef" class="fd-canvas" @drop="onDrop" @dragover="onDragOver">
        <VueFlow
          :id="FLOW_ID"
          :node-types="nodeTypes"
          :min-zoom="0.3"
          :max-zoom="1.7"
          :default-viewport="{ zoom: 0.95 }"
          @connect="onConnect"
          @node-click="onNodeClick"
          @edge-click="onEdgeClick"
          @pane-click="onPaneClick"
        >
          <Background :gap="20" :size="1.4" pattern-color="var(--border)" />
          <MiniMap :pannable="true" :zoomable="true" />
          <Controls />
        </VueFlow>
        <div v-if="nodes.length === 0" class="fd-canvas-empty">
          <EmptyState hint="从左侧拖入「任务触发」和「编排结束」节点开始编排" />
        </div>
        <div v-if="nodes.length > 0 && nodes.length <= 2" class="fd-canvas-tip">
          <Info :size="13" /> 从左侧拖入节点，按住手柄连线；守卫节点有「满足 / 不满足」两条出边
        </div>
      </div>

      <aside class="fd-side">
        <div class="fd-tabs">
          <button :class="{ on: rightTab === 'props' }" @click="rightTab = 'props'"><SlidersHorizontal :size="13" /> 属性</button>
          <button :class="{ on: rightTab === 'check' }" @click="rightTab = 'check'">
            <ShieldCheck :size="13" /> 校验
            <em v-if="errorCount" class="fd-badge">{{ errorCount }}</em>
          </button>
          <button :class="{ on: rightTab === 'plan' }" @click="rightTab = 'plan'"><FileCode2 :size="13" /> 计划</button>
        </div>

        <div class="fd-side-body">
          <template v-if="rightTab === 'props'">
            <section v-if="selectedNode" class="fd-block">
              <div class="fd-block-head" :style="{ '--tone': selectedSchema?.tone }">
                <component :is="selectedSchema?.icon" :size="14" />
                <strong>{{ selectedSchema?.displayName || "节点" }}</strong>
                <span class="fd-block-type">{{ selectedSchema?.type }}</span>
                <button class="fd-icon-btn" title="删除节点" @click="removeSelectedNode"><Trash2 :size="13" /></button>
              </div>
              <div class="fd-body-block">
                <div class="fd-field">
                  <span class="fd-field-label">显示名称</span>
                  <input v-model="(selectedNode.data as any).label" type="text" />
                </div>
                <div v-for="f in selectedSchema?.params || []" v-show="f.type !== 'condition' && fieldVisible(f, editParams)" :key="f.key" class="fd-field">
                  <span class="fd-field-label">{{ f.label }}<em v-if="f.required">*</em></span>
                  <select v-if="f.type === 'select' && !plcOptionsFailed" v-model="editParams[f.key]" @change="onPlcDeviceChange(f, editParams)">
                    <option v-for="o in paramOptions(f, editParams)" :key="o.value" :value="o.value">{{ o.label }}</option>
                  </select>
                  <input v-else-if="f.type === 'select' && plcOptionsFailed" v-model="editParams[f.key]" type="text" :placeholder="f.placeholder" />
                  <input v-else-if="f.type === 'number'" v-model.number="editParams[f.key]" type="number" :placeholder="f.placeholder" />
                  <label v-else-if="f.type === 'switch'" class="fd-switch">
                    <input v-model="editParams[f.key]" type="checkbox" />
                    <span>{{ editParams[f.key] ? "已开启" : "已关闭" }}</span>
                  </label>
                  <textarea v-else-if="f.type === 'textarea'" v-model="editParams[f.key]" rows="2" :placeholder="f.placeholder" />
                  <div v-else-if="f.type === 'rules'" class="fd-rules">
                    <div v-for="(r, ri) in searchRules" :key="ri" class="fd-rule">
                      <div class="fd-rule-head">
                        <span class="fd-rule-no">规则 {{ ri + 1 }}</span>
                        <button class="fd-icon-btn" title="删除规则" :disabled="searchRules.length <= 1" @click="removeSearchRule(ri)"><Trash2 :size="12" /></button>
                      </div>
                      <select v-model="r.algo">
                        <option v-for="o in SEARCH_ALGO_OPTIONS" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <div v-if="ruleNeedsAisle(r.algo) || ruleNeedsRow(r.algo)" class="fd-rule-grid">
                        <input v-if="ruleNeedsAisle(r.algo)" v-model="r.aisle" type="text" placeholder="巷道编码 或 $aisle" />
                        <input v-if="ruleNeedsRow(r.algo)" v-model="r.rowNo" type="text" placeholder="排号 如 2" />
                      </div>
                      <select v-if="ruleNeedsRole(r.algo)" v-model="r.role">
                        <option v-for="o in SEARCH_ROLE_OPTIONS" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-if="r.algo === 'DESIGNATED'" v-model="r.codes" type="text" placeholder="指定编码列表，逗号分隔：$owr_dock,$source" />
                    </div>
                    <button class="fd-add" @click="addSearchRule"><Plus :size="13" /> 添加降级规则</button>
                  </div>
                  <div v-else-if="f.type === 'signalConditions'" class="fd-rules">
                    <div v-for="(c, ci) in signalConditions" :key="ci" class="fd-rule">
                      <div class="fd-rule-head">
                        <span class="fd-rule-no">等待条件 {{ ci + 1 }}</span>
                        <button class="fd-icon-btn" title="删除条件" @click="removeSignalCondition(ci)"><Trash2 :size="12" /></button>
                      </div>
                      <select v-if="!plcOptionsFailed" v-model="c.device" @change="c.tag = ''">
                        <option v-for="o in plcDeviceOptions(c.device)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else v-model="c.device" type="text" placeholder="PLC 设备编码" />
                      <select v-if="!plcOptionsFailed" v-model="c.tag">
                        <option v-for="o in plcVariableOptions(c.device, c.tag)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else v-model="c.tag" type="text" placeholder="点位 tag" />
                      <div class="fd-rule-grid">
                        <input v-model="c.expect" type="text" placeholder="期望值 如 1" />
                        <select v-model="c.mode">
                          <option value="LEVEL">LEVEL · 电平保持</option>
                          <option value="EDGE">EDGE · 边沿触发</option>
                        </select>
                      </div>
                    </div>
                    <button class="fd-add" @click="addSignalCondition"><Plus :size="13" /> 添加等待条件</button>
                  </div>
                  <div v-else-if="f.type === 'signalWrites'" class="fd-rules">
                    <div v-for="(w, wi) in signalWrites" :key="wi" class="fd-rule">
                      <div class="fd-rule-head">
                        <span class="fd-rule-no">写入项 {{ wi + 1 }}</span>
                        <button class="fd-icon-btn" title="删除写入项" @click="removeSignalWrite(wi)"><Trash2 :size="12" /></button>
                      </div>
                      <select v-if="!plcOptionsFailed" v-model="w.device" @change="w.tag = ''">
                        <option v-for="o in plcDeviceOptions(w.device)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else v-model="w.device" type="text" placeholder="PLC 设备编码" />
                      <select v-if="!plcOptionsFailed" v-model="w.tag">
                        <option v-for="o in plcVariableOptions(w.device, w.tag)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else v-model="w.tag" type="text" placeholder="点位 tag" />
                      <div class="fd-rule-grid">
                        <input v-model="w.value" type="text" placeholder="写入值 如 1" />
                        <input v-model="w.pulseMs" type="number" placeholder="脉冲 ms，0=常置" />
                      </div>
                    </div>
                    <button class="fd-add" @click="addSignalWrite"><Plus :size="13" /> 添加写入项</button>
                  </div>
                  <input v-else v-model="editParams[f.key]" type="text" :placeholder="f.placeholder" />
                  <small v-if="f.hint" class="fd-hint">{{ f.hint }}</small>
                </div>

                <div v-if="selectedSchema?.type === 'GUARD' || selectedSchema?.type === 'RUNTIME_GUARD'" class="fd-cond">
                  <div class="fd-cond-head">
                    <span>满足条件</span>
                    <div class="fd-logic">
                      <button :class="{ on: condLogic === 'AND' }" @click="setCondLogic('AND')">全部满足</button>
                      <button :class="{ on: condLogic === 'OR' }" @click="setCondLogic('OR')">任一满足</button>
                    </div>
                  </div>
                  <div v-for="(row, i) in condRows" :key="i" class="fd-cond-row" :class="{ 'fd-cond-signal': isSignalField(row.field) }">
                    <template v-if="isSignalField(row.field)">
                      <select v-if="!plcOptionsFailed" :value="splitSignalField(row.field).device" @change="onSignalDeviceChange(row, $event)">
                        <option v-for="o in plcDeviceOptions(splitSignalField(row.field).device)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else :value="splitSignalField(row.field).device" type="text" placeholder="PLC 设备编码" @input="onSignalDeviceChange(row, $event)" />
                      <select v-if="!plcOptionsFailed" :value="splitSignalField(row.field).tag" @change="onSignalTagChange(row, $event)">
                        <option v-for="o in plcVariableOptions(splitSignalField(row.field).device, splitSignalField(row.field).tag)" :key="o.value" :value="o.value">{{ o.label }}</option>
                      </select>
                      <input v-else :value="splitSignalField(row.field).tag" type="text" placeholder="点位 tag" @input="onSignalTagChange(row, $event)" />
                    </template>
                    <select v-else :value="row.field" @change="onFieldChangeEvent(row, $event)">
                      <option v-for="c in condFieldOptions" :key="c.value" :value="c.value">{{ c.label }}</option>
                    </select>
                    <select v-model="row.op">
                      <option v-for="o in condOps(row)" :key="o.value" :value="o.value">{{ o.label }}</option>
                    </select>
                    <select v-if="condValueOptions(row)" v-model="row.value">
                      <option value="">（任意）</option>
                      <option v-for="o in condValueOptions(row)" :key="o.value" :value="o.value">{{ o.label }}</option>
                    </select>
                    <input v-else-if="!isValueless(row.op)" v-model="row.value" type="text" placeholder="值" />
                    <button class="fd-icon-btn" @click="removeCondRow(i)"><Trash2 :size="13" /></button>
                  </div>
                  <div class="fd-cond-actions">
                    <button class="fd-add" @click="addCondRow"><Plus :size="13" /> 添加条件</button>
                    <button v-if="selectedSchema?.type === 'RUNTIME_GUARD'" class="fd-add" @click="addSignalCondRow"><Plus :size="13" /> 添加信号条件</button>
                  </div>
                  <small v-if="selectedSchema?.type === 'RUNTIME_GUARD' && hasSignalCond" class="fd-hint">
                    信号为运行到该步时的瞬时快照；需等待信号到位请在前一节点用 SIGNAL_WAIT 先等待。
                  </small>
                  <p class="fd-expr">
                    <code>
                      if ({{
                        condRows.length
                          ? condRows.map(condText).join(condLogic === "AND" ? " 且 " : " 或 ")
                          : "无条件 · 恒成立"
                      }})
                    </code>
                  </p>
                </div>
              </div>
            </section>

            <section v-else-if="selectedEdge" class="fd-block">
              <div class="fd-block-head">
                <Workflow :size="14" />
                <strong>连线</strong>
                <button class="fd-icon-btn" title="删除连线" @click="removeSelectedEdge"><Trash2 :size="13" /></button>
              </div>
              <div class="fd-body-block">
                <div class="fd-kv"><span>分支语义</span><b>{{ (selectedEdge.data as any)?.on === "fail" ? "不满足" : (selectedEdge.data as any)?.on === "pass" ? "满足" : "默认主线" }}</b></div>
                <div class="fd-kv"><span>源 → 目标</span><b>{{ selectedEdge.source }} → {{ selectedEdge.target }}</b></div>
              </div>
            </section>

            <p v-else class="fd-tip"><Info :size="13" /> 未选中节点，可编辑下方策略信息</p>

            <details class="fd-fold" open>
              <summary>策略基础信息</summary>
              <div class="fd-body-block">
                <div class="fd-field">
                  <span class="fd-field-label">策略名称（displayName）<em>*</em></span>
                  <input v-model="meta.displayName" type="text" placeholder="潜伏车出库搬运" />
                </div>
                <div class="fd-field">
                  <span class="fd-field-label">策略标识（strategyName）<em>*</em></span>
                  <input v-model="meta.strategyName" type="text" placeholder="latent-outbound" />
                </div>
                <div class="fd-field">
                  <span class="fd-field-label">图编码（graphCode）</span>
                  <input v-model="meta.graphCode" type="text" placeholder="留空则同策略标识" />
                </div>
                <div class="fd-field">
                  <span class="fd-field-label">关联任务方向</span>
                  <select v-model="meta.directionCode">
                    <option value="">（不限方向）</option>
                    <option v-for="d in directions" :key="d.code" :value="d.code">{{ d.displayName }} · {{ d.code }}</option>
                  </select>
                </div>
                <div class="fd-field">
                  <span class="fd-field-label">说明</span>
                  <textarea v-model="meta.description" rows="2" placeholder="该流程适用的场景说明" />
                </div>
              </div>
            </details>

            <details class="fd-fold" open>
              <summary>图参数（{{ graphParams.length }}）</summary>
              <div class="fd-body-block">
                <div v-for="(p, i) in graphParams" :key="i" class="fd-gp-row">
                  <input v-model="p.key" type="text" placeholder="key" />
                  <input v-model="p.label" type="text" placeholder="标签" />
                  <input v-model="p.value" type="text" placeholder="默认值" />
                  <button class="fd-icon-btn" @click="removeGraphParam(i)"><Trash2 :size="13" /></button>
                </div>
                <button class="fd-add" @click="addGraphParam"><Plus :size="13" /> 添加参数</button>
                <p class="fd-hint">在节点参数中用 <code>$参数名</code> 引用，编译时展开为默认值</p>
              </div>
            </details>
          </template>

          <template v-else-if="rightTab === 'check'">
            <div v-if="!compiled.diagnostics.length" class="fd-pass">
              <CheckCircle2 :size="26" />
              <p>校验通过，可保存或查看编译计划</p>
            </div>
            <div v-for="(d, i) in compiled.diagnostics" :key="i" class="fd-diag" :class="d.level">
              <AlertTriangle v-if="d.level === 'error'" :size="14" />
              <Info v-else :size="14" />
              <div>
                <p>{{ d.message }}</p>
                <small v-if="d.nodeId" @click="selectedNodeId = d.nodeId!; rightTab = 'props'">定位节点 {{ d.nodeId }}</small>
              </div>
            </div>
          </template>

          <template v-else>
            <div class="fd-plan-head">
              <div>
                <b>{{ compiled.steps.length }}</b> 个步骤 · <b>{{ compiled.guards.length }}</b> 条守卫
              </div>
              <div class="fd-plan-actions">
                <button class="fd-btn" @click="onResetLayout"><LayoutGrid :size="13" /> 重置</button>
                <button class="fd-btn" @click="copyPlan"><Copy :size="13" /> 复制 JSON</button>
              </div>
            </div>
            <div v-for="(g, i) in compiled.guards" :key="i" class="fd-guard">
              <strong>{{ g.label || g.nodeId }}</strong>
              <button class="fd-guard-fail" :class="{ yield: g.onFail === 'yield' }">
                {{ g.onFail === "yield" ? "不满足 · 让位" : "不满足 · 失败" }}
              </button>
              <ul>
                <li v-for="(c, j) in g.condition.rows" :key="j">{{ condText(c) }}</li>
                <li v-if="!g.condition.rows?.length">无条件</li>
              </ul>
            </div>
            <ol class="fd-steps">
              <li v-for="s in compiled.steps" :key="s.stepNo" class="fd-step" :class="`k-${s.kind.toLowerCase()}`">
                <div class="fd-step-head">
                  <span class="fd-step-no">{{ s.stepNo }}</span>
                  <span class="fd-step-label">{{ s.label }}</span>
                </div>
                <div class="fd-step-meta">
                  <code class="fd-step-kind">{{ s.kind }}</code>
                  <span v-if="s.kind === 'VEHICLE_MOVE'" class="fd-step-veh" :title="s.vehicleClass || ''">
                    {{ vehicleText(s.vehicleClass) }}
                  </span>
                </div>
                <template v-if="s.kind === 'VEHICLE_MOVE'">
                  <div class="fd-step-route">
                    <code :title="s.fromPosition || ''">{{ s.fromPosition || "未指定" }}</code>
                    <em>→</em>
                    <code :title="s.toPosition || ''">{{ s.toPosition || "未指定" }}</code>
                  </div>
                  <ul v-if="migRows(s).length" class="fd-step-mig">
                    <li v-for="(m, j) in migRows(s)" :key="j" :title="m.code">
                      <span class="fd-mig-label">{{ m.label }}</span>
                      <span class="fd-mig-flow"><i>{{ m.from }}</i><em>→</em><b>{{ m.to }}</b></span>
                    </li>
                  </ul>
                  <p v-else class="fd-step-note">未配置库位状态校验 / 变更</p>
                  <p v-if="s.storageAisleCode" class="fd-step-note">
                    仓储位巷道 <code>{{ s.storageAisleCode }}</code>
                  </p>
                </template>
                <ul v-else-if="cfgRows(s).length" class="fd-step-cfg">
                  <li v-for="(c, j) in cfgRows(s)" :key="j">
                    <span>{{ c.label }}</span><b>{{ c.value }}</b>
                  </li>
                </ul>
              </li>
              <li v-if="!compiled.steps.length" class="fd-step-empty">暂无步骤，请先连线</li>
            </ol>
          </template>
        </div>
      </aside>
    </div>

    <div v-if="elOpen" class="fd-overlay" @click.self="elOpen = false">
      <div class="fd-dialog fd-el-dialog">
        <div class="fd-dialog-head">
          <strong>EL 文本视图</strong>
          <button class="fd-icon-btn" @click="elOpen = false"><X :size="14" /></button>
        </div>
        <div class="fd-dialog-body">
          <p class="fd-tip">
            <Info :size="13" />
            可读文本描述编排主链，支持
            <code>start / guard / search / move / wait / write / sub / end</code>，<code>#</code> 起始为注释。
          </p>
          <textarea v-model="elText" class="fd-el-text" spellcheck="false" placeholder='strategy X "名称" { start ... end }'></textarea>
          <p v-if="elError" class="fd-el-error"><AlertTriangle :size="13" /> {{ elError }}</p>
        </div>
        <div class="fd-el-foot">
          <button class="fd-btn" @click="onElSample">示例</button>
          <button class="fd-btn" @click="onElCopy"><Copy :size="14" /> 复制</button>
          <span class="fd-el-spacer" />
          <button class="fd-btn" :disabled="elBusy" @click="onElRender">从当前图生成</button>
          <button class="fd-btn primary" :disabled="elBusy" @click="onElApply"><CheckCircle2 :size="14" /> 应用到画布</button>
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
      @confirm="onConfirmOk"
      @cancel="onConfirmCancel"
    />
  </div>
</template>

<style scoped>
.fd {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  background: var(--bg);
  color: var(--text);
  font-size: 13px;
}

/* ---------- 顶栏 ---------- */
.fd-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-bottom: 1px solid var(--border);
  background: var(--surface);
  flex: none;
}
.fd-title { display: flex; align-items: center; gap: 10px; min-width: 0; }
.fd-title-icon {
  display: grid; place-items: center;
  width: 30px; height: 30px; border-radius: var(--radius-sm, 6px);
  background: var(--primary-soft, rgba(59,130,246,.12)); color: var(--primary);
}
.fd-title-txt { display: flex; flex-direction: column; min-width: 0; }
.fd-title-txt strong { font-size: 14px; }
.fd-title-sub { font-size: 11px; color: var(--text-muted); }
.fd-title-sub code { font-family: var(--mono, monospace); }
.fd-actions { margin-left: auto; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }

.fd-btn {
  display: inline-flex; align-items: center; gap: 5px;
  padding: 6px 11px; border-radius: var(--radius-sm, 6px);
  border: 1px solid var(--border-strong, var(--border));
  background: var(--surface-2, var(--surface));
  color: var(--text); font-size: 12px; cursor: pointer;
  transition: background .15s, border-color .15s, color .15s;
}
.fd-btn:hover { background: var(--surface-3, var(--surface-2)); border-color: var(--primary); }
.fd-btn:disabled { opacity: .55; cursor: not-allowed; }
.fd-btn.primary { background: var(--primary); border-color: var(--primary); color: #fff; }
.fd-btn.primary:hover { filter: brightness(1.06); }
.fd-btn.ok { color: var(--success); border-color: color-mix(in srgb, var(--success) 40%, transparent); }
.fd-btn.warn { color: var(--warning, #d97706); border-color: color-mix(in srgb, var(--warning, #d97706) 40%, transparent); }

.fd-icon-btn {
  display: grid; place-items: center; width: 24px; height: 24px;
  border: none; border-radius: 5px; background: transparent;
  color: var(--text-muted); cursor: pointer;
}
.fd-icon-btn:hover { background: var(--surface-3, var(--surface-2)); color: var(--text); }
.fd-icon-btn.danger:hover { color: var(--danger); }

/* ---------- 主体三栏 ---------- */
.fd-body { flex: 1; min-height: 0; display: grid; grid-template-columns: 216px 1fr 340px; }

/* 左：节点库 */
.fd-palette {
  border-right: 1px solid var(--border);
  background: var(--surface);
  padding: 10px; overflow-y: auto; min-height: 0;
}
.fd-sec-title {
  display: flex; align-items: center; gap: 6px;
  font-size: 11px; letter-spacing: .08em; text-transform: uppercase;
  color: var(--text-muted); margin-bottom: 8px;
}
.fd-cat { margin-bottom: 12px; }
.fd-cat-head {
  font-size: 11px; font-weight: 600; color: var(--tone, var(--primary));
  padding: 3px 0 5px; border-bottom: 1px dashed var(--border); margin-bottom: 6px;
}
.fd-pal-item {
  display: flex; align-items: center; gap: 8px; width: 100%;
  padding: 7px 8px; margin-bottom: 4px; text-align: left;
  border: 1px solid var(--border); border-left: 3px solid var(--tone, var(--primary));
  border-radius: var(--radius-sm, 6px); background: var(--surface-2, var(--surface));
  color: var(--text); cursor: grab;
  transition: border-color .15s, transform .1s, box-shadow .15s;
}
.fd-pal-item:hover { border-color: var(--tone, var(--primary)); box-shadow: 0 2px 8px rgba(0,0,0,.08); }
.fd-pal-item:active { cursor: grabbing; transform: scale(.985); }
.fd-pal-icon { display: grid; place-items: center; color: var(--tone, var(--primary)); flex: none; }
.fd-pal-txt { display: flex; flex-direction: column; min-width: 0; flex: 1; }
.fd-pal-name { font-size: 12px; font-weight: 500; }
.fd-pal-desc { font-size: 10.5px; color: var(--text-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fd-pal-plus { opacity: 0; color: var(--tone, var(--primary)); flex: none; transition: opacity .15s; }
.fd-pal-item:hover .fd-pal-plus { opacity: 1; }
.fd-hint { font-size: 10.5px; color: var(--text-dim, var(--text-muted)); margin: 4px 0 0; line-height: 1.5; }
.fd-hint code { font-family: var(--mono, monospace); background: var(--surface-3, var(--surface-2)); padding: 0 3px; border-radius: 3px; }

/* 中：画布 */
.fd-canvas { position: relative; min-width: 0; min-height: 0; background: var(--bg); }
.fd-canvas-empty {
  position: absolute; inset: 0; display: flex; flex-direction: column;
  align-items: center; justify-content: center; gap: 10px;
  color: var(--text-muted); pointer-events: none;
}
.fd-canvas-tip {
  position: absolute; left: 50%; bottom: 14px; transform: translateX(-50%);
  display: flex; align-items: center; gap: 6px;
  padding: 6px 12px; border-radius: 999px; font-size: 11.5px;
  background: var(--surface); border: 1px solid var(--border);
  color: var(--text-muted); box-shadow: 0 4px 16px rgba(0,0,0,.1);
}

/* 右：侧栏 */
.fd-side { display: flex; flex-direction: column; min-height: 0; border-left: 1px solid var(--border); background: var(--surface); }
.fd-tabs { display: flex; border-bottom: 1px solid var(--border); flex: none; }
.fd-tabs button {
  flex: 1; display: flex; align-items: center; justify-content: center; gap: 5px;
  padding: 9px 4px; font-size: 12px; cursor: pointer;
  border: none; background: transparent; color: var(--text-muted);
  border-bottom: 2px solid transparent;
}
.fd-tabs button:hover { color: var(--text); }
.fd-tabs button.on { color: var(--primary); border-bottom-color: var(--primary); background: var(--primary-soft, rgba(59,130,246,.08)); }
.fd-badge {
  font-style: normal; font-size: 10px; min-width: 15px; padding: 0 4px;
  border-radius: 8px; background: var(--danger); color: #fff;
}
.fd-side-body { flex: 1; min-height: 0; overflow-y: auto; padding: 10px; }

.fd-block { border: 1px solid var(--border); border-radius: var(--radius, 8px); overflow: hidden; margin-bottom: 10px; background: var(--surface-2, var(--surface)); }
.fd-block-head {
  display: flex; align-items: center; gap: 7px; padding: 8px 10px;
  background: var(--surface-3, var(--surface-2));
  border-bottom: 1px solid var(--border);
  border-left: 3px solid var(--tone, var(--primary));
  color: var(--tone, var(--text));
}
.fd-block-head strong { color: var(--text); font-size: 12.5px; }
.fd-block-type { font-family: var(--mono, monospace); font-size: 10px; color: var(--text-muted); background: var(--surface); padding: 1px 5px; border-radius: 4px; }
.fd-block-head .fd-icon-btn { margin-left: auto; }
.fd-body-block { padding: 10px; display: flex; flex-direction: column; gap: 9px; }

.fd-field { display: flex; flex-direction: column; gap: 4px; }
.fd-field-label { font-size: 11.5px; color: var(--text-muted); }
.fd-field-label em { color: var(--danger); font-style: normal; margin-left: 2px; }
.fd-field input[type="text"], .fd-field input[type="number"], .fd-field select, .fd-field textarea,
.fd-gp-row input, .fd-cond-row select, .fd-cond-row input {
  width: 100%; padding: 6px 8px; font-size: 12px; font-family: inherit;
  color: var(--text); background: var(--surface);
  border: 1px solid var(--border-strong, var(--border)); border-radius: var(--radius-sm, 6px);
}
.fd-field input:focus, .fd-field select:focus, .fd-field textarea:focus,
.fd-cond-row select:focus, .fd-cond-row input:focus { outline: none; border-color: var(--primary); }
.fd-field textarea { resize: vertical; }
.fd-switch { display: flex; align-items: center; gap: 7px; font-size: 12px; color: var(--text-muted); cursor: pointer; }
.fd-switch input { width: auto; }

.fd-tip { display: flex; align-items: center; gap: 6px; font-size: 11.5px; color: var(--text-muted); margin: 0 0 10px; }
.fd-kv { display: flex; justify-content: space-between; gap: 10px; font-size: 12px; }
.fd-kv span { color: var(--text-muted); }
.fd-kv b { font-weight: 500; word-break: break-all; text-align: right; }

.fd-fold { border: 1px solid var(--border); border-radius: var(--radius, 8px); margin-bottom: 10px; background: var(--surface-2, var(--surface)); }
.fd-fold > summary {
  padding: 8px 10px; font-size: 12px; font-weight: 500; cursor: pointer;
  color: var(--text); list-style: none; user-select: none;
}
.fd-fold > summary::-webkit-details-marker { display: none; }
.fd-fold > summary::before { content: "▸"; margin-right: 6px; color: var(--text-muted); display: inline-block; transition: transform .15s; }
.fd-fold[open] > summary::before { transform: rotate(90deg); }

/* 条件编辑 */
.fd-cond { border-top: 1px dashed var(--border); padding-top: 9px; }
.fd-cond-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 7px; font-size: 11.5px; color: var(--text-muted); }
.fd-logic { display: flex; gap: 4px; }
.fd-logic button {
  padding: 3px 7px; font-size: 10.5px; cursor: pointer;
  border: 1px solid var(--border); border-radius: 999px;
  background: var(--surface); color: var(--text-muted);
}
.fd-logic button.on { border-color: var(--primary); color: var(--primary); background: var(--primary-soft, rgba(59,130,246,.1)); }
.fd-cond-row { display: grid; grid-template-columns: 1fr 1fr 1fr auto; gap: 5px; margin-bottom: 6px; align-items: center; }
.fd-cond-row select, .fd-cond-row input { padding: 5px 6px; font-size: 11.5px; }
/* 信号条件行多一列（设备 + 点位） */
.fd-cond-row.fd-cond-signal { grid-template-columns: 1.1fr 1.1fr 1fr 1fr auto; }
.fd-cond-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.fd-add {
  display: inline-flex; align-items: center; gap: 5px; align-self: flex-start;
  padding: 5px 9px; font-size: 11.5px; cursor: pointer;
  border: 1px dashed var(--border-strong, var(--border)); border-radius: var(--radius-sm, 6px);
  background: transparent; color: var(--text-muted);
}
.fd-add:hover { color: var(--primary); border-color: var(--primary); }
.fd-expr { margin: 7px 0 0; }
.fd-expr code { font-family: var(--mono, monospace); font-size: 11px; color: var(--text-muted); word-break: break-all; }
.fd-gp-row { display: grid; grid-template-columns: 1fr 1fr 1fr auto; gap: 5px; align-items: center; }
.fd-gp-row input { padding: 5px 6px; font-size: 11.5px; }

/* 资源搜索：规则链编辑器 */
.fd-rules { display: flex; flex-direction: column; gap: 7px; }
.fd-rule {
  display: flex; flex-direction: column; gap: 6px; padding: 8px;
  border: 1px solid var(--border); border-left: 3px solid var(--success, var(--primary));
  border-radius: var(--radius-sm, 6px); background: var(--surface);
}
.fd-rule-head { display: flex; align-items: center; justify-content: space-between; }
.fd-rule-no { font-size: 11px; font-weight: 500; color: var(--text-muted); }
.fd-rule-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
.fd-rule-grid input:only-child { grid-column: 1 / -1; }

/* 校验 */
.fd-pass { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 34px 12px; color: var(--success); text-align: center; }
.fd-pass p { margin: 0; font-size: 12px; color: var(--text-muted); }
.fd-diag {
  display: flex; gap: 8px; padding: 9px 10px; margin-bottom: 7px;
  border: 1px solid var(--border); border-radius: var(--radius-sm, 6px);
  background: var(--surface-2, var(--surface)); font-size: 12px;
}
.fd-diag.error { border-color: color-mix(in srgb, var(--danger) 40%, var(--border)); color: var(--danger); }
.fd-diag.warning { border-color: color-mix(in srgb, var(--warning, #d97706) 40%, var(--border)); color: var(--warning, #d97706); }
.fd-diag p { margin: 0; color: var(--text); }
.fd-diag small { display: inline-block; margin-top: 3px; color: var(--primary); cursor: pointer; font-size: 11px; }

/* 计划预览 */
.fd-plan-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; font-size: 12px; color: var(--text-muted); }
.fd-plan-head b { color: var(--text); }
.fd-plan-actions { display: flex; gap: 6px; }
.fd-guard {
  position: relative; padding: 9px 10px; margin-bottom: 8px;
  border: 1px solid var(--border); border-left: 3px solid var(--warning, #d97706);
  border-radius: var(--radius-sm, 6px); background: var(--surface-2, var(--surface));
}
.fd-guard strong { font-size: 12px; }
.fd-guard-fail {
  position: absolute; top: 8px; right: 9px; font-size: 10px; padding: 2px 6px;
  border-radius: 999px; border: 1px solid var(--danger); color: var(--danger); background: transparent;
}
.fd-guard-fail.yield { border-color: var(--warning, #d97706); color: var(--warning, #d97706); }
.fd-guard ul { margin: 6px 0 0; padding-left: 16px; }
.fd-guard li { font-size: 11.5px; color: var(--text-muted); }

/* 步骤卡片：右栏仅 340px，用卡片纵向排布替代 6 列表格，避免列被压扁 */
.fd-steps { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
.fd-step {
  padding: 9px 10px; background: var(--surface-2, var(--surface));
  border: 1px solid var(--border); border-left: 3px solid var(--primary);
  border-radius: var(--radius-sm, 6px);
}
.fd-step.k-signal_wait, .fd-step.k-signal_write { border-left-color: var(--warning, #d97706); }
.fd-step.k-device_move { border-left-color: var(--info, #0284c7); }
.fd-step-head { display: flex; align-items: baseline; gap: 7px; }
.fd-step-no {
  flex: none; display: grid; place-items: center; min-width: 18px; height: 18px; padding: 0 4px;
  border-radius: 999px; font-family: var(--mono, monospace); font-size: 10.5px; font-weight: 600;
  color: var(--primary); background: var(--primary-soft, rgba(59,130,246,.14));
}
.fd-step-label { font-size: 12.5px; font-weight: 500; line-height: 1.45; word-break: break-word; }
.fd-step-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-top: 6px; }
.fd-step-kind {
  font-family: var(--mono, monospace); font-size: 10px; color: var(--primary);
  background: var(--surface); border: 1px solid var(--border);
  padding: 1px 6px; border-radius: 999px;
}
.fd-step-veh {
  font-size: 10.5px; color: var(--text-muted);
  background: var(--surface); border: 1px dashed var(--border-strong, var(--border));
  padding: 1px 6px; border-radius: 999px;
}
.fd-step-route { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-top: 7px; }
.fd-step-route code {
  font-family: var(--mono, monospace); font-size: 11px; color: var(--text);
  background: var(--surface); border: 1px solid var(--border);
  padding: 2px 6px; border-radius: 4px;
  max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.fd-step-route em { font-style: normal; font-size: 11px; color: var(--text-muted); }
.fd-step-mig {
  list-style: none; margin: 7px 0 0; padding: 7px 0 0;
  border-top: 1px dashed var(--border);
  display: flex; flex-direction: column; gap: 4px;
}
.fd-step-mig li { display: flex; align-items: center; gap: 8px; font-size: 11px; }
.fd-mig-label { flex: none; color: var(--text-muted); }
.fd-mig-flow { display: flex; align-items: center; gap: 5px; min-width: 0; }
.fd-mig-flow i { font-style: normal; color: var(--text-muted); }
.fd-mig-flow em { font-style: normal; font-size: 10px; color: var(--text-dim, var(--text-muted)); }
.fd-mig-flow b { font-weight: 600; color: var(--text); }
.fd-step-note { margin: 7px 0 0; font-size: 11px; color: var(--text-muted); }
.fd-step-note code { font-family: var(--mono, monospace); color: var(--text); }
.fd-step-cfg {
  list-style: none; margin: 7px 0 0; padding: 7px 0 0;
  border-top: 1px dashed var(--border);
  display: grid; grid-template-columns: auto 1fr; gap: 3px 10px;
}
.fd-step-cfg li { display: contents; }
.fd-step-cfg span { font-size: 11px; color: var(--text-muted); }
.fd-step-cfg b { font-size: 11px; font-weight: 500; font-family: var(--mono, monospace); color: var(--text); word-break: break-all; }
.fd-step-empty { text-align: center; color: var(--text-muted); padding: 22px 0; font-size: 11.5px; }

/* 图库弹窗 */
.fd-overlay { position: fixed; inset: 0; background: rgba(0,0,0,.45); display: grid; place-items: center; z-index: 60; }
.fd-dialog {
  width: 660px; max-width: calc(100vw - 40px); max-height: 76vh;
  display: flex; flex-direction: column;
  background: var(--surface); border: 1px solid var(--border);
  border-radius: var(--radius-lg, 12px); box-shadow: 0 20px 60px rgba(0,0,0,.3); overflow: hidden;
}
.fd-dialog-head { display: flex; align-items: center; padding: 11px 12px; border-bottom: 1px solid var(--border); }
.fd-dialog-head strong { flex: 1; font-size: 13px; }
.fd-dialog-body { padding: 12px; overflow-y: auto; }

.fd-el-dialog { width: 780px; }
.fd-el-dialog .fd-dialog-body { display: flex; flex-direction: column; flex: 1; min-height: 0; }
.fd-el-text {
  flex: 1; min-height: 320px; width: 100%; resize: vertical;
  padding: 10px 12px; border-radius: var(--radius-sm, 6px);
  border: 1px solid var(--border-strong, var(--border));
  background: var(--surface-2, var(--surface));
  color: var(--text); font-family: var(--mono, monospace);
  font-size: 12px; line-height: 1.6; white-space: pre; overflow: auto; tab-size: 2;
}
.fd-el-text:focus { outline: none; border-color: var(--primary); }
.fd-el-error {
  display: flex; align-items: center; gap: 6px; margin: 8px 0 0;
  font-size: 11.5px; color: var(--danger, #dc2626);
}
.fd-el-foot {
  display: flex; align-items: center; gap: 8px;
  padding: 10px 12px; border-top: 1px solid var(--border);
}
.fd-el-spacer { flex: 1; }
.fd-lib-txt { display: flex; flex-direction: column; gap: 2px; flex: 1; min-width: 0; }
.fd-lib-txt strong { display: flex; align-items: center; gap: 6px; min-width: 0; }
.fd-lib-txt small { color: var(--text-muted); font-size: 11px; }
.fd-lib-txt small em { font-style: normal; }
.fd-lib-txt code { font-family: var(--mono, monospace); }
/* 启用 / 停用：Linear 风格纯文字状态标签（主题色，不用硬编码色值） */
.fd-lib-badge {
  display: inline-flex; align-items: center; justify-content: center; flex: none;
  height: 22px; padding: 0 9px;
  border: 1px solid transparent; border-radius: 999px;
  font-family: inherit; font-size: 11px; font-weight: 500; line-height: 1;
  white-space: nowrap; cursor: pointer;
  transition: background .14s ease, color .14s ease;
}
.fd-lib-badge.on { color: var(--success); background: var(--success-soft); }
.fd-lib-badge.on:hover { background: color-mix(in srgb, var(--success) 20%, transparent); }
.fd-lib-badge.off { color: var(--text-muted); background: var(--surface-3, var(--surface-2)); }
.fd-lib-badge.off:hover { color: var(--text); background: color-mix(in srgb, var(--text-muted) 18%, transparent); }

/* ---------- 图库下拉快速切换 ---------- */
.fd-lib-wrap { position: relative; display: inline-flex; }
.fd-lib-caret { opacity: .65; transition: transform .18s ease; }
.fd-lib-on .fd-lib-caret { transform: rotate(180deg); }
.fd-lib-on { border-color: var(--primary) !important; background: var(--primary-soft, rgba(59,130,246,.12)) !important; color: var(--primary); }

.fd-lib-menu {
  position: absolute; top: calc(100% + 6px); right: 0;
  width: 492px; max-width: calc(100vw - 32px);
  display: flex; flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--border-strong, var(--border));
  border-radius: var(--radius, 8px);
  box-shadow: 0 16px 40px rgba(0,0,0,.28);
  z-index: 55; overflow: hidden;
}
.fd-lib-search {
  display: flex; align-items: center; gap: 6px;
  padding: 8px 10px; border-bottom: 1px solid var(--border);
  background: var(--surface-2, var(--surface));
}
.fd-lib-search-ic { color: var(--text-muted); flex: none; }
.fd-lib-input {
  flex: 1; min-width: 0; border: none; background: transparent;
  color: var(--text); font-size: 12.5px; font-family: inherit; outline: none;
}
.fd-lib-list { max-height: 340px; overflow-y: auto; padding: 5px; }
.fd-lib-row {
  display: flex; align-items: center; gap: 8px;
  padding: 7px 8px; border-radius: var(--radius-sm, 6px);
  cursor: pointer; border: 1px solid transparent;
}
.fd-lib-row.active { background: var(--surface-2, var(--surface)); border-color: var(--border); }
.fd-lib-row.current { border-color: color-mix(in srgb, var(--primary) 45%, transparent); }
.fd-lib-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fd-lib-cur {
  flex: none; font-size: 10px; font-weight: 500; color: var(--primary);
  background: var(--primary-soft, rgba(59,130,246,.12));
  padding: 0 6px; border-radius: 999px;
}
.fd-lib-ops { display: flex; align-items: center; gap: 6px; flex: none; }
.fd-lib-ops .fd-lib-badge:disabled { opacity: .55; cursor: progress; }
/* 删除：幽灵图标按钮，hover 才浮出淡红底 */
.fd-lib-ops .fd-icon-btn { width: 22px; height: 22px; border-radius: 6px; transition: background .14s ease, color .14s ease; }
.fd-lib-ops .fd-icon-btn.danger:hover { color: var(--danger); background: var(--danger-soft); }
.fd-lib-ops .fd-lib-badge:focus-visible,
.fd-lib-ops .fd-icon-btn:focus-visible { outline: 2px solid var(--primary); outline-offset: 1px; }
.fd-lib-empty { padding: 16px 10px; margin: 0; text-align: center; color: var(--text-muted); font-size: 12px; }

.fd-lib-enter-active, .fd-lib-leave-active { transition: opacity .14s ease, transform .14s ease; }
.fd-lib-enter-from, .fd-lib-leave-to { opacity: 0; transform: translateY(-5px) scale(.98); }

/* Vue Flow 局部微调 */
.fd-canvas :deep(.vue-flow__minimap) { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm, 6px); }
.fd-canvas :deep(.vue-flow__controls) { box-shadow: 0 2px 10px rgba(0,0,0,.12); }
.fd-canvas :deep(.vue-flow__controls-button) { background: var(--surface); border-color: var(--border); fill: var(--text); }
.fd-canvas :deep(.vue-flow__edge-textbg) { fill: var(--surface); }
.fd-canvas :deep(.vue-flow__edge-text) { fill: var(--text-muted); font-size: 10px; }
</style>
