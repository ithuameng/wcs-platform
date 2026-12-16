<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount, reactive, nextTick } from "vue";
import Modal from "@/components/Modal.vue";
import BlockDiagnostics from "./diagnostics/BlockDiagnostics.vue";
import CopyCode from "@/components/CopyCode.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import EmptyState from "@/components/EmptyState.vue";
import {
  Search,
  XCircle,
  RotateCcw,
  PackageCheck,
  CheckCircle2,
  Bot,
  AlertTriangle,
  Crosshair,
  ChevronDown,
  ArrowRight,
  Inbox,
  CircleDot,
  FileJson,
  GitFork,
  Undo2,
} from "lucide-vue-next";
import {
  getTasks,
  pickupStep,
  completeStep,
  retryStep,
  compensateStep,
  cancelTask,
} from "@/api/ops";
import type { TaskPlan, TaskStep, AgvStatus } from "@/types";
import { STEP_STATUS_TEXT } from "@/types";
import { getActiveScene } from "@/api/scene";
import {
  listExceptions,
  getExceptionActions,
  resolveException,
  type ResolveActionItem,
  type TaskExceptionItem,
} from "@/api/exceptions";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { toast } from "@/composables/useToast";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { useCrossHighlight } from "@/composables/useCrossHighlight";
import { useSplitNav } from "@/composables/useSplitNav";
import { useExceptionNav } from "@/composables/useExceptionNav";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

/* ================= 数据 ================= */
const tasks = ref<TaskPlan[]>([]);
const agvs = ref<AgvStatus[]>([]);
// AGV 车队展示开关：由后端 /api/ops/tasks 的 rcsAssign 决定
// （来自 t_rcs_instance.rcs_assign：false=WCS 选车显示，true=RCS 自主分配隐藏）
const showAgvFleet = ref(true);
const loading = ref(false);
const backendDown = ref(false);
const snapshotAt = ref(0);
const diagnosticsOpen = ref(false);
const diagnosticStepId = ref<string>();
const taskList = ref<HTMLElement>();

/* ================= 筛选 ================= */
const keyword = ref("");
const typeFilter = ref("ALL");
const statusFilter = ref<"ALL" | "EXECUTING" | "FAILED" | "BLOCKED">("ALL");

const taskTypes = computed(() => {
  const s = new Set<string>();
  tasks.value.forEach((t) => t.taskType && s.add(t.taskType));
  return [...s];
});

const filteredTasks = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return activeTasks.value.filter((t) => {
    if (typeFilter.value !== "ALL" && t.taskType !== typeFilter.value)
      return false;
    if (statusFilter.value === "FAILED" && !hasFailed(t)) return false;
    if (statusFilter.value === "EXECUTING" && !hasExecuting(t)) return false;
    if (statusFilter.value === "BLOCKED" && !t.steps.some(s => s.status === "BLOCKED")) return false;
    if (!kw) return true;
    const hay = [
      t.taskNo,
      t.fromCode,
      t.toCode,
      ...t.steps.flatMap((s) => [
        s.from,
        s.to,
        s.palletCode,
        s.assignedAgvId,
        s.stepId,
      ]),
    ]
      .filter(Boolean)
      .join(" ")
      .toLowerCase();
    return hay.includes(kw);
  });
});

function hasFailed(t: TaskPlan) {
  // 挂起（超时）与失败同属"需要人工处理"的步骤，一并纳入异常筛选
  return t.steps.some((s) => s.status === "FAILED" || s.status === "SUSPENDED");
}
function hasExecuting(t: TaskPlan) {
  return t.steps.some((s) => s.status === "EXECUTING");
}


interface ParLineInfo {
  /** 组内首行：fork 起笔（上横线接回主时间线） */
  first: boolean;
  /** 组内末行：join 收笔（下横线接回主时间线） */
  last: boolean;
}

/**
 * 并行组 fork/join 括号连线信息（taskNo → 逐行）。
 * 组内仅 1 行时不成组（无并行），不画括号。
 */
const parLineInfo = computed(() => {
  const map = new Map<string, (ParLineInfo | null)[]>();
  for (const t of tasks.value) {
    map.set(
      t.taskNo,
      t.steps.map((s, i) => {
        if (!s.parallelGroup) return null;
        const rows = t.steps
          .map((x, j) => (x.parallelGroup === s.parallelGroup ? j : -1))
          .filter((j) => j >= 0);
        if (rows.length < 2) return null;
        return { first: rows[0] === i, last: rows[rows.length - 1] === i };
      })
    );
  }
  return map;
});

function parLine(t: TaskPlan, i: number): ParLineInfo | null {
  return parLineInfo.value.get(t.taskNo)?.[i] ?? null;
}

// 跨页面联动：点击任务 → 高亮 PositionGrid 关联库位，并分屏显示（左监控 / 右网格）
const crossHL = useCrossHighlight();
const splitNav = useSplitNav();
const crossSelectedTaskNo = computed(() => crossHL?.taskNo.value ?? null);

function locateTask(t: TaskPlan) {
  if (!crossHL) return;
  if (crossHL.taskNo.value === t.taskNo) {
    crossHL.clear();
    splitNav?.closeSplit(); // 再次点击：退出分屏并展开侧边栏
    return;
  }
  const codes: string[] = [];
  if (t.fromCode) codes.push(t.fromCode);
  if (t.toCode) codes.push(t.toCode);
  for (const s of t.steps) {
    if (s.from) codes.push(s.from);
    if (s.to) codes.push(s.to);
  }
  crossHL.set(t.taskNo, codes, t.fromCode, t.toCode);
  splitNav?.openSplit("monitor", "grid");
}

// 失败步骤 → 异常单：按需查询，匹配后跳异常中心自动打开处置抽屉
const exNav = useExceptionNav();
const stepExceptionLoading = ref<string | null>(null);

/** 查询该步骤对应的待处置异常单（异常上报按 stepId 幂等，stepNo 仅作旧数据兜底；接口按 id 倒序，取首个即最新） */
async function findStepOpenException(t: TaskPlan, s: TaskStep): Promise<TaskExceptionItem | null> {
  const result = await listExceptions({ taskNo: t.taskNo, status: "OPEN", limit: 100 });
  return (
    result.rows.find((e) => e.stepId === s.stepId) ??
    result.rows.find((e) => e.stepNo === s.stepNo) ??
    null
  );
}

async function openStepException(t: TaskPlan, s: TaskStep) {
  if (stepExceptionLoading.value) return;
  stepExceptionLoading.value = s.stepId;
  try {
    const match = await findStepOpenException(t, s);
    if (!match) {
      toast("info", "该步骤暂无待处置异常单");
      return;
    }
    exNav?.navigateToException(match.exceptionNo);
  } catch (e: any) {
    toast("error", e?.message || "查询异常单失败");
  } finally {
    stepExceptionLoading.value = null;
  }
}

/* ========== 右键快捷处置：不跳页，直接在菜单内执行处置动作 ========== */
const stepMenu = reactive({
  open: false,
  x: 0,
  y: 0,
  loading: false,
  busy: null as string | null,
  exceptionNo: "",
  taskNo: "",
  stepId: "",
  actions: [] as ResolveActionItem[],
});

/** 菜单分组：处置动作在前，close（归档）单独成组并用分隔线隔开 */
const menuActions = computed(() => ({
  primary: stepMenu.actions.filter((a) => a.action !== "close"),
  closing: stepMenu.actions.filter((a) => a.action === "close"),
}));

function closeStepMenu() {
  if (!stepMenu.open) return;
  stepMenu.open = false;
  stepMenu.actions = [];
  stepMenu.exceptionNo = "";
  stepMenu.taskNo = "";
  stepMenu.stepId = "";
  stepMenu.busy = null;
}

async function openStepExceptionMenu(t: TaskPlan, s: TaskStep, ev: MouseEvent) {
  // 仅异常/挂起步骤提供快捷处置，其余保留浏览器默认菜单
  if (!(s.status === "FAILED" || s.status === "SUSPENDED")) return;
  ev.preventDefault();
  ev.stopPropagation();
  if (stepExceptionLoading.value || stepMenu.busy) return;

  // 先定位再加载：菜单即时出现并展示加载态
  const MENU_W = 180;
  const MENU_H = 180;
  stepMenu.x = Math.max(4, Math.min(ev.clientX, window.innerWidth - MENU_W - 4));
  stepMenu.y = Math.max(4, Math.min(ev.clientY, window.innerHeight - MENU_H - 4));
  stepMenu.open = true;
  stepMenu.loading = true;
  stepMenu.busy = null;
  stepMenu.actions = [];
  stepMenu.exceptionNo = "";
  stepMenu.taskNo = t.taskNo;
  stepMenu.stepId = s.stepId;
  stepExceptionLoading.value = s.stepId;
  try {
    const match = await findStepOpenException(t, s);
    if (!match) {
      toast("info", "该步骤暂无待处置异常单");
      closeStepMenu();
      return;
    }
    stepMenu.exceptionNo = match.exceptionNo;
    stepMenu.actions = await getExceptionActions(match.exceptionNo);
  } catch (e: any) {
    toast("error", e?.message || "获取可用处置动作失败");
    closeStepMenu();
  } finally {
    stepMenu.loading = false;
    stepExceptionLoading.value = null;
  }
}

async function runStepResolve(action: ResolveActionItem) {
  // 先固化目标：确认弹窗期间菜单可能被外部点击关闭
  const exceptionNo = stepMenu.exceptionNo;
  if (!exceptionNo || stepMenu.busy) return;
  const isClose = action.action === "close";
  const ok = await confirm({
    title: isClose ? "关闭异常单" : "执行处置动作",
    message: isClose
      ? `确认关闭异常单 ${exceptionNo}？（不再处置，仅归档）`
      : `确认对 ${exceptionNo} 执行「${action.actionDesc}」？\n执行后将按所选处置方式收口该异常单。`,
    danger: !isClose,
    confirmText: isClose ? "关闭" : "执行",
  });
  if (!ok) return;

  stepMenu.busy = action.action;
  try {
    await resolveException(exceptionNo, action.action);
    toast("success", `已执行「${action.actionDesc}」，异常单状态已更新`);
    closeStepMenu();
    await refresh();
  } catch (e: any) {
    toast("error", e?.message || "处置失败");
  } finally {
    stepMenu.busy = null;
  }
}

function onStepMenuKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") closeStepMenu();
}
/** 页面任意点击/滚动/缩放时收起菜单（菜单内点击已 stop 冒泡） */
function dismissStepMenu() {
  if (stepMenu.open) closeStepMenu();
}

/** 已完成/已取消/已补偿收尾的任务不应再显示 */
function isTaskActive(t: TaskPlan): boolean {
  if (t.steps.length === 0) return true;
  const anyCancelled = t.steps.some((s) => s.status === "CANCELLED");
  if (anyCancelled) return false;
  // SKIPPED（运行期分支未选中）不产生物理动作，与 DONE 一样视为已收尾
  const allDone = t.steps.every((s) => s.status === "DONE" || s.status === "SKIPPED");
  if (allDone) return false;
  // 有已补偿步骤且不再存在需要人工/系统处理的环节（无 FAILED/EXECUTING/SUSPENDED/PENDING/BLOCKED）
  // → 视为已收尾（补偿是终态，任务不会再推进）
  const anyCompensated = t.steps.some((s) => s.status === "COMPENSATED");
  if (anyCompensated) {
    const liveStates = ["EXECUTING", "FAILED", "SUSPENDED", "PENDING", "BLOCKED"];
    const hasLive = t.steps.some((s) => liveStates.includes(s.status as string));
    if (!hasLive) return false;
  }
  return true;
}

/** 活跃任务：正在执行的优先，其余按 taskNo 升序（代理创建时间） */
const activeTasks = computed(() =>
  [...tasks.value.filter(isTaskActive)].sort((a, b) => {
    const aExec = hasExecuting(a);
    const bExec = hasExecuting(b);
    if (aExec && !bExec) return -1;
    if (!aExec && bExec) return 1;
    return a.taskNo.localeCompare(b.taskNo);
  })
);

/* ================= 统计 ================= */
const stats = computed(() => {
  let executing = 0,
    blocked = 0,
    failed = 0,
    pending = 0,
    completed = 0;
  for (const t of activeTasks.value)
    for (const s of t.steps) {
      if (s.status === "EXECUTING") executing++;
      else if (s.status === "BLOCKED") blocked++;
      else if (s.status === "FAILED" || s.status === "SUSPENDED") failed++;
      else if (s.status === "PENDING") pending++;
    }
  completed = tasks.value.length - activeTasks.value.length;
  const busy = agvs.value.filter((a) => a.busy).length;
  return { total: activeTasks.value.length, executing, blocked, failed, pending, completed, busy };
});

const latentAgvs = computed(() =>
  agvs.value.filter((a) => a.type?.includes("潜伏"))
);
const carryAgvs = computed(() =>
  agvs.value.filter((a) => !a.type?.includes("潜伏"))
);

/* ================= AGV 详情弹窗 ================= */
const selectedAgv = ref<AgvStatus | null>(null);

interface AgvTaskInfo {
  task: TaskPlan;
  steps: TaskStep[];
}
const agvDetail = computed(() => {
  if (!selectedAgv.value) return null;
  const aid = selectedAgv.value.agvId;

  // 查找该 AGV 涉及的所有活跃任务及其步骤
  const tasksWithSteps: AgvTaskInfo[] = activeTasks.value
    .map((t) => {
      const matching = t.steps.filter((s) => s.assignedAgvId === aid);
      return matching.length > 0 ? { task: t, steps: matching } : null;
    })
    .filter(Boolean) as AgvTaskInfo[];

  // 当前正在执行的步骤
  const executingStep = tasksWithSteps
    .flatMap((t) => t.steps)
    .find((s) => s.status === "EXECUTING");

  // 待执行的步骤
  const pendingSteps = tasksWithSteps
    .flatMap((t) => t.steps)
    .filter((s) => s.status === "PENDING");

  // 失败的步骤
  const failedSteps = tasksWithSteps
    .flatMap((t) => t.steps)
    .filter((s) => s.status === "FAILED");

  return {
    agv: selectedAgv.value,
    tasksWithSteps,
    executingStep,
    pendingSteps,
    failedSteps,
  };
});

function openAgvDetail(a: AgvStatus) {
  selectedAgv.value = a;
}
function closeAgvDetail() {
  selectedAgv.value = null;
}

/* ================= 折叠 ================= */
const collapsed = ref<Set<string>>(new Set());
function toggleCollapse(taskNo: string) {
  const s = new Set(collapsed.value);
  s.has(taskNo) ? s.delete(taskNo) : s.add(taskNo);
  collapsed.value = s;
}

function openDiagnostics(stepId?: string) {
  diagnosticStepId.value = stepId;
  diagnosticsOpen.value = true;
}

async function locateDiagnosticTask(taskNo: string) {
  if (!activeTasks.value.some(t => t.taskNo === taskNo)) {
    toast("info", "该任务已离开活跃列表，请在任务历史中查看");
    return;
  }
  diagnosticsOpen.value = false;
  statusFilter.value = "ALL";
  typeFilter.value = "ALL";
  keyword.value = taskNo;
  collapsed.value.delete(taskNo);
  await nextTick();
  taskList.value?.querySelector(`[data-task-no="${CSS.escape(taskNo)}"]`)?.scrollIntoView({ block: "nearest" });
}

/* ================= 轮询 ================= */
/** 自动刷新间隔（秒），0 = 关闭自动刷新 */
const pollInterval = ref(2);
let timer: number | undefined;

async function refresh(silent = true) {
  if (!silent) loading.value = true;
  try {
    const r = await getTasks();
    snapshotAt.value = r.generatedAt;
    tasks.value = r.tasks ?? [];
    agvs.value = r.agv ?? [];
    // 所有 RCS 实例均为自主选车（rcs_assign=1）时隐藏 AGV 车队面板
    showAgvFleet.value = r.rcsAssign !== true;
    backendDown.value = false;
  } catch (e: any) {
    // 离线：保留最后一次成功数据供只读查看；仅进入离线态时报一次错，避免轮询刷屏
    if (!backendDown.value) toast("error", e?.message || "加载任务失败");
    backendDown.value = true;
  } finally {
    loading.value = false;
  }
}

function startTimer() {
  stopTimer();
  if (pollInterval.value <= 0) return;
  timer = window.setInterval(refresh, pollInterval.value * 1000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
  timer = undefined;
}
watch(pollInterval, startTimer);

/** 场景配置的补偿落点（MANUAL 模式下人工补偿按钮的推荐预选，仅作高亮提示） */
const sceneCompensationTarget = ref<"ORIGIN" | "ABNORMAL_AREA" | null>(null);

onMounted(() => {
  refresh(false);
  startTimer();
  // 右键菜单的外部收起：点击任意处、滚动（捕获滚动）或窗口缩放
  window.addEventListener("click", dismissStepMenu);
  window.addEventListener("scroll", dismissStepMenu, true);
  window.addEventListener("resize", dismissStepMenu);
  window.addEventListener("keydown", onStepMenuKeydown);
  // 拉取激活场景的补偿落点配置（MANUAL 模式的推荐项），失败静默（不影响监控）
  getActiveScene()
    .then((s: any) => {
      const t = s?.compensationTarget;
      sceneCompensationTarget.value = t === "ORIGIN" || t === "ABNORMAL_AREA" ? t : null;
    })
    .catch(() => { sceneCompensationTarget.value = null; });
});
onBeforeUnmount(() => {
  stopTimer();
  window.removeEventListener("click", dismissStepMenu);
  window.removeEventListener("scroll", dismissStepMenu, true);
  window.removeEventListener("resize", dismissStepMenu);
  window.removeEventListener("keydown", onStepMenuKeydown);
});

/* ================= 操作 ================= */
const pendingOp = ref<Set<string>>(new Set());
function opKey(kind: string, id: string) {
  return `${kind}:${id}`;
}
function isPending(kind: string, id: string) {
  return pendingOp.value.has(opKey(kind, id));
}

/** 按钮可用性：后端按 kind 下发 availableOps；未下发（旧数据/mock）默认全可用 */
function hasOp(s: TaskStep, op: string) {
  return !s.availableOps || s.availableOps.includes(op);
}

/** 非车辆步骤判定（SIGNAL_WAIT 等）：徽章/按钮文案分流 */
function isNonVehicle(s: TaskStep) {
  return !!s.kind && s.kind !== 'VEHICLE_MOVE';
}

async function runOp(
  kind: string,
  id: string,
  fn: () => Promise<{ success: boolean; message?: string }>
) {
  const key = opKey(kind, id);
  if (pendingOp.value.has(key)) return;
  pendingOp.value = new Set(pendingOp.value).add(key);
  try {
    const r = await fn();
    toast(r.success ? "success" : "error", r.message || (r.success ? "操作成功" : "操作失败"));
    if (r.success) await refresh();
  } catch (e: any) {
    toast("error", e?.message || "请求失败，请检查服务连接");
  } finally {
    const s = new Set(pendingOp.value);
    s.delete(key);
    pendingOp.value = s;
  }
}

async function onPickup(s: TaskStep) {
  const ok = await confirm({
    title: "取货完成",
    message: `确认步骤 ${s.stepId} 取货已完成？`,
  });
  if (!ok) return;
  runOp("pickup", s.stepId, () => pickupStep(s.stepId));
}
async function onComplete(s: TaskStep) {
  const isFailed = s.status === "FAILED" || s.status === "SUSPENDED";
  const failMsg = `步骤 ${s.stepId} 当前为异常状态\n原因：${s.failReason || "未知原因"}\n\n`;
  // 弹窗详情按步骤种类分流：车辆步骤的源位/托盘处理语义不适用于 SIGNAL_WAIT 等非车辆步骤
  let detail: string;
  if (isNonVehicle(s)) {
    detail = isFailed
      ? "非车辆步骤人工放行：\n· 跳过信号等待，直接完成该步并推进任务\n· 不涉及源位释放与托盘码转移"
      : "确认手动完成该步骤并推进任务？";
  } else {
    // 强制完成按取货状态分流：已取货只动目标位，未取货会一并处理源位
    detail = !isFailed
      ? "确认手动完成该步骤？"
      : s.pickupCompleted
        ? "该步取货已完成，强制完成将：\n· 更新目标位状态\n· 转移托盘码\n· 源位保持取货后结果不变"
        : "该步取货未完成，强制完成会同时按取货完成处理源位：\n· 释放源位\n· 完成时转移托盘码\n\n⚠ 若 AGV 实际未送达，请改用「重试」";
  }
  const message = isFailed ? `${failMsg}${detail}` : detail;
  const ok = await confirm({
    title: isFailed ? "强制完成异常步骤" : "手动完成",
    message,
    danger: true,
    confirmText: isFailed ? (isNonVehicle(s) ? "确认放行" : "确认强制完成") : "确认完成",
  });
  if (!ok) return;
  runOp("complete", s.stepId, () => completeStep(s.stepId));
}
function onRetry(s: TaskStep) {
  runOp("retry", s.stepId, () => retryStep(s.stepId));
}

/** 人工补偿：下发反向搬运把货退回落点 */
async function onCompensate(s: TaskStep, target: 'ORIGIN' | 'ABNORMAL_AREA') {
  const label = target === 'ORIGIN' ? '退回原货位' : '送异常区';
  const ok = await confirm({
    title: `补偿：${label}`,
    message:
      `将下发一次反向搬运，把 AGV 上的货物${label}。\n\n` +
      `· 补偿只尝试一次，失败自动转人工\n` +
      `· 任务对外状态仍为失败，不会向 WMS 报成功`,
    confirmText: "确认下发",
  });
  if (!ok) return;
  runOp("compensate", s.stepId, () => compensateStep(s.stepId, target));
}

/* 取消任务：二次确认 */
async function askCancel(t: TaskPlan) {
  const ok = await confirm({
    title: "取消任务",
    message: `确定取消任务 ${t.taskNo}（${t.taskType}）吗？已执行的步骤不会回滚，锁定的库位将按取消流程释放。`,
    danger: true,
    confirmText: "确认取消",
    cancelText: "再想想",
  });
  if (!ok) return;
  runOp("cancel", t.taskNo, () => cancelTask(t.taskNo));
}

/* ================= Toast：全局统一（App.vue 根层） ================= */

/* ================= 显示辅助 ================= */
function typeColor(taskType: string): string {
  if (taskType?.includes("出库")) return "var(--warning)";
  if (taskType?.includes("移库"))
    return "var(--info)";
  return "var(--primary)";
}
function statusText(s: string) {
  return (STEP_STATUS_TEXT as any)[s] ?? s;
}

function statusBadge(s: string) {
  switch (s) {
    case "DONE":
      return "badge-success";
    case "EXECUTING":
      return "badge-primary";
    case "BLOCKED":
      return "badge-warning";
    case "SUSPENDED":
      return "badge-muted";
    case "FAILED":
      return "badge-danger";
    case "COMPENSATED":
      return "badge-warning";
    case "CANCELLED":
      return "badge-muted";
    case "SKIPPED":
      return "badge-muted";
    default:
      return "badge-muted";
  }
}

// 请求/响应参数展开/收起
const rawOpen = ref(new Set<string>());
function toggleRaw(step: TaskStep) {
  if (rawOpen.value.has(step.stepId)) {
    rawOpen.value.delete(step.stepId);
  } else {
    rawOpen.value.add(step.stepId);
  }
}
function fmtJson(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

/**
 * 非车辆步骤（SIGNAL_WAIT / SIGNAL_WRITE / CONVEYOR_MOVE / DEVICE_MOVE）的"读写地址"摘要。
 * 车辆步骤的参数在 requestData/responseData，非车辆步骤全部放在 stepConfig，
 * 解析后给出人可读的 设备.点位 = 期望值 / ← 写入值，供步骤行直接展示。
 * 兼容单条件与批量格式（conditions[] / writes[]，见 SignalWaitSpec / SignalWriteSpec）；
 * CONVEYOR_MOVE 为单设备启动+到位两信号（见 ConveyorMoveSpec）；
 * DEVICE_MOVE 为设备实例 + 动作编码，下发报文在 requestData（见 DeviceMoveSpec）。
 */
function stepConfigAddr(s: TaskStep): string {
  if (!s.stepConfig) return "";
  let cfg: any;
  try {
    cfg = JSON.parse(s.stepConfig);
  } catch {
    return s.stepConfig;
  }
  const addr = (o: any) => `${o?.device || "?"}.${o?.tag || "?"}`;
  if (s.kind === "SIGNAL_WRITE") {
    const items: any[] = Array.isArray(cfg.writes) && cfg.writes.length
      ? cfg.writes
      : [{ device: cfg.device, tag: cfg.tag, value: cfg.value }];
    const parts = items.map((w) => `${addr(w)} ← ${w.value ?? "?"}`);
    return (items.length > 1 ? `写 ${items.length} 点 · ` : "写 ") + parts.join("，");
  }
  if (s.kind === "SIGNAL_WAIT") {
    const items: any[] = Array.isArray(cfg.conditions) && cfg.conditions.length
      ? cfg.conditions
      : [{ device: cfg.device, tag: cfg.tag, expect: cfg.expect }];
    const parts = items.map((c) => `${addr(c)} = ${c.expect ?? "?"}`);
    const prefix = items.length > 1 ? `等 ${cfg.logic === "ANY" ? "任一" : "全部"} · ` : "等 ";
    return prefix + parts.join("，");
  }
  if (s.kind === "CONVEYOR_MOVE") {
    // device 同时承载启动与到位两条信号（ConveyorMoveSpec）
    const start = addr({ device: cfg.device, tag: cfg.startTag });
    const done = addr({ device: cfg.device, tag: cfg.doneTag });
    const pulse = Number(cfg.startPulseMs) > 0 ? `（脉冲 ${cfg.startPulseMs}ms）` : "";
    return `启动 ${start} ← ${cfg.startValue ?? "1"}${pulse}，等 ${done} = ${cfg.doneExpect ?? "1"}`;
  }
  if (s.kind === "DEVICE_MOVE") {
    // 设备实例 + 动作编码；位置/回调参数在 requestData（DeviceMoveSpec）
    return `${cfg.device || "?"}：${cfg.command || "?"} → 等回调`;
  }
  // 未来新增的非车辆 kind：兜底展示原始配置文本
  return typeof s.stepConfig === "string" ? s.stepConfig : "";
}

function progressPct(t: TaskPlan) {
  if (!t.totalSteps) return 0;
  return Math.round((t.doneSteps / t.totalSteps) * 100);
}

</script>

<template>
  <div class="monitor">
    <!-- 顶部：统计 + 筛选 -->
    <div class="head card">
      <div class="stats">
        <button
          class="stat"
          :class="{ on: statusFilter === 'ALL' }"
          @click="statusFilter = 'ALL'"
        >
          <span class="num">{{ stats.total }}</span>
          <span class="lbl">活跃任务</span>
        </button>
        <button
          class="stat s-exec"
          :class="{ on: statusFilter === 'EXECUTING' }"
          @click="statusFilter = statusFilter === 'EXECUTING' ? 'ALL' : 'EXECUTING'"
        >
          <span class="num">{{ stats.executing }}</span>
          <span class="lbl">执行中步骤</span>
        </button>
        <button
          class="stat s-blocked"
          :class="{ on: statusFilter === 'BLOCKED' }"
          @click="statusFilter = statusFilter === 'BLOCKED' ? 'ALL' : 'BLOCKED'"
        >
          <span class="num">{{ stats.blocked }}</span>
          <span class="lbl">阻塞步骤</span>
        </button>
        <button
          class="stat s-fail"
          :class="{ on: statusFilter === 'FAILED' }"
          @click="statusFilter = statusFilter === 'FAILED' ? 'ALL' : 'FAILED'"
        >
          <span class="num">{{ stats.failed }}</span>
          <span class="lbl">失败步骤</span>
        </button>
        <div class="stat plain">
          <span class="num">{{ stats.pending }}</span>
          <span class="lbl">待执行</span>
        </div>
        <div class="stat plain">
          <span class="num">{{ stats.completed }}</span>
          <span class="lbl">已完成</span>
        </div>
        <div v-if="showAgvFleet && agvs.length" class="stat plain">
          <span class="num">{{ stats.busy }}/{{ agvs.length }}</span>
          <span class="lbl">AGV 忙碌</span>
        </div>
      </div>

      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input
            v-model="keyword"
            class="input"
            placeholder="任务号 / 库位 / 托盘 / AGV"
          />
        </div>
        <select v-model="typeFilter" class="input">
          <option value="ALL">全部类型</option>
          <option v-for="t in taskTypes" :key="t" :value="t">{{ t }}</option>
        </select>
        <button class="btn" :class="{ 'btn-glow': stats.blocked }" @click="openDiagnostics()">
          <GitFork :size="14" /> 阻塞诊断
        </button>
        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 1, 2, 5]"
          :loading="loading"
          @refresh="refresh(false)"
        />
      </div>

    </div>

    <div class="body">
      <!-- 任务列表 -->
      <div ref="taskList" class="tasks">
        <EmptyState
          v-if="!filteredTasks.length"
          class="card list-empty"
          :title="tasks.length ? '没有符合筛选条件的任务' : '当前没有活跃任务'"
          :hint="tasks.length ? '试试调整筛选条件或关键字' : ''"
        />

        <div
          v-for="t in filteredTasks"
          :key="t.taskNo"
          :data-task-no="t.taskNo"
          class="task card"
          :class="{ 'has-fail': hasFailed(t), 'cross-selected': crossSelectedTaskNo === t.taskNo }"
        >
          <div class="bar" :style="{ background: typeColor(t.taskType) }" />
          <div class="t-head">
            <div class="t-title">
              <button class="fold" @click="toggleCollapse(t.taskNo)">
                <ChevronDown
                  :size="16"
                  :style="{
                    transform: collapsed.has(t.taskNo) ? 'rotate(-90deg)' : '',
                    transition: 'transform .15s',
                  }"
                />
              </button>
              <CopyCode :text="t.taskNo" class="tno mono" />
              <span
                class="badge"
                :style="{
                  background: typeColor(t.taskType) + '1a',
                  color: typeColor(t.taskType),
                }"
                >{{ t.taskType }}</span
              >
              <span class="badge badge-muted">{{ t.source ?? "-" }}</span>
              <span v-if="hasFailed(t)" class="badge badge-danger">
                <AlertTriangle :size="12" /> 有失败
              </span>
            </div>
            <div class="t-actions">
              <span class="route mono">
                {{ t.fromCode || "自动分配" }}
                <ArrowRight :size="13" />
                {{ t.toCode || "自动分配" }}
              </span>
              <button
                class="btn btn-locate"
                :class="{ on: crossSelectedTaskNo === t.taskNo }"
                title="定位关联库位（分屏显示网格）"
                @click="locateTask(t)"
              >
                <Crosshair :size="14" />
              </button>
              <button
                class="btn btn-cancel"
                :disabled="isPending('cancel', t.taskNo) || !!t.cancelRejectReason"
                :title="t.cancelRejectReason || '取消整个任务'"
                @click="askCancel(t)"
              >
                <XCircle :size="14" /> 取消
              </button>
            </div>
          </div>

          <div class="progress">
            <div class="p-track">
              <div
                class="p-fill"
                :style="{
                  width: progressPct(t) + '%',
                  background: typeColor(t.taskType),
                }"
              />
            </div>
            <span class="p-txt mono">{{ t.doneSteps }}/{{ t.totalSteps }} 步</span>
          </div>

          <div v-if="!collapsed.has(t.taskNo)" class="steps">
            <div
              v-for="(s, si) in t.steps"
              :key="s.stepId"
              class="step"
              :class="[s.status, { current: s.stepNo === t.currentStepNo }]"
            >
              <div class="s-rail">
                <!-- 并行组 fork/join 括号：首行上横线（fork）、末行下横线（join）接回主时间线 -->
                <span
                  v-if="parLine(t, si)"
                  class="par-bracket"
                  :class="{ first: parLine(t, si)?.first, last: parLine(t, si)?.last }"
                />
                <span class="s-dot" :class="s.status">
                  <CircleDot v-if="s.status === 'EXECUTING'" :size="9" />
                </span>
              </div>
              <div class="s-main">
                <div class="s-line1">
                  <span class="s-no">
                    步骤 {{ s.stepNo }}
                  </span>
                  <span
                    class="badge"
                    :class="!isNonVehicle(s) && s.stepType === 'LATENT' ? 'badge-info' : 'badge-primary'"
                    >{{ s.kindDesc || s.stepTypeDesc || s.stepType }}</span
                  >
                  <span class="badge" :class="statusBadge(s.status)">
                    {{ statusText(s.status) }}
                    <template v-if="s.status === 'EXECUTING' && s.pickupCompleted"
                      >·已取货</template
                    >
                    <template v-else-if="s.status === 'EXECUTING' && isNonVehicle(s)"
                      >·等待信号</template
                    >
                    <template
                      v-else-if="s.status === 'EXECUTING' && s.failReason && s.failReason.includes('挂起')"
                      >·已挂起</template
                    >
                  </span>
                  <!-- 补偿运行徽标：反向搬运下发中（补偿步骤不进任务步骤列表，经 compensation 视图暴露） -->
                  <span
                    v-if="s.compensation"
                    class="badge badge-warning comp-badge"
                    :title="`反向搬运执行中: ${s.compensation.fromPosition || '-'} → ${s.compensation.toPosition || '-'}（RCS状态 ${s.compensation.agvStatus ?? '-'}）`"
                  >
                    <Undo2 :size="11" /> 补偿中 · 至 {{ s.compensation.toPosition || "-" }}
                  </span>
                  <span class="s-route mono">
                    {{ s.from || "-" }} <ArrowRight :size="12" /> {{ s.to || "-" }}
                  </span>
                  <div class="s-actions">
                    <div class="s-ops">
                      <template v-if="s.status === 'EXECUTING'">
                        <button
                          v-if="!s.pickupCompleted && hasOp(s, 'PICKUP')"
                          class="btn"
                          :disabled="isPending('pickup', s.stepId)"
                          title="模拟 RCS 取货完成回调"
                          @click="onPickup(s)"
                        >
                          <PackageCheck :size="14" /> 取货完成
                        </button>
                      </template>
                      <!-- 手动完成：车辆步骤 EXECUTING=模拟 RCS 完成回调；FAILED/SUSPENDED=异常兜底；
                           非车辆步骤=人工放行（跳过信号等待直接推进） -->
                      <button
                        v-if="(s.status === 'EXECUTING' || s.status === 'FAILED' || s.status === 'SUSPENDED') && hasOp(s, 'FORCE_COMPLETE')"
                        class="btn"
                        :class="{ 'btn-force': s.status === 'FAILED' || s.status === 'SUSPENDED' }"
                        :disabled="isPending('complete', s.stepId)"
                        :title="
                          isNonVehicle(s)
                            ? '人工放行：跳过信号等待直接完成并推进任务'
                            : s.status === 'FAILED'
                              ? '强制完成异常步骤（重试仍失败时使用，按 AGV 已送达处理并推进任务）'
                              : s.status === 'SUSPENDED'
                                ? '人工确认 AGV 实际已送达（超时挂起最常见的原因是回调丢失），按完成处理并推进任务'
                                : '模拟 RCS 任务完成回调'
                        "
                        @click="onComplete(s)"
                      >
                        <CheckCircle2 :size="14" />
                        {{ isNonVehicle(s) && s.status === 'EXECUTING' ? '人工放行' : '手动完成' }}
                      </button>
                      <button
                        v-if="s.status === 'FAILED' || s.status === 'SUSPENDED'"
                        class="btn btn-retry"
                        :disabled="isPending('retry', s.stepId)"
                        :title="
                          s.status === 'SUSPENDED'
                            ? isNonVehicle(s)
                              ? '重新投递该步骤（新 stepId 重投，旧的等待自动作废）'
                              : '确认车没动过时重发（新 stepId 重投，旧回调自动作废）'
                            : ''
                        "
                        @click="onRetry(s)"
                      >
                        <RotateCcw :size="14" /> 重试
                      </button>
                      <!-- 失败补偿：仅当货已在车上（取货完成）才有意义 -->
                      <template v-if="s.status === 'FAILED' && s.pickupCompleted && hasOp(s, 'COMPENSATE')">
                        <button
                          class="btn btn-retry"
                          :class="{ 'btn-recommended': sceneCompensationTarget === 'ORIGIN' }"
                          :disabled="isPending('compensate', s.stepId)"
                          :title="`下发反向搬运，把车上的货退回取货前的原货位（事务闭环）${sceneCompensationTarget === 'ORIGIN' ? '（场景配置推荐）' : ''}`"
                          @click="onCompensate(s, 'ORIGIN')"
                        >
                          <Undo2 :size="14" /> 退回原位{{ sceneCompensationTarget === 'ORIGIN' ? ' ★' : '' }}
                        </button>
                        <button
                          class="btn btn-retry"
                          :class="{ 'btn-recommended': sceneCompensationTarget === 'ABNORMAL_AREA' }"
                          :disabled="isPending('compensate', s.stepId)"
                          :title="`下发反向搬运，把车上的货送到异常区（需先配置 ABNORMAL_AREA 库位）${sceneCompensationTarget === 'ABNORMAL_AREA' ? '（场景配置推荐）' : ''}`"
                          @click="onCompensate(s, 'ABNORMAL_AREA')"
                        >
                          <AlertTriangle :size="14" /> 送异常区{{ sceneCompensationTarget === 'ABNORMAL_AREA' ? ' ★' : '' }}
                        </button>
                      </template>
                    </div>
                    <button
                      v-if="s.requestData || s.responseData || s.stepConfig"
                      class="s-raw-toggle"
                      :class="{ open: rawOpen.has(s.stepId) }"
                      :title="rawOpen.has(s.stepId) ? '收起步骤参数' : '查看步骤参数（请求/响应/读写配置）'"
                      @click="toggleRaw(s)"
                    >
                      <FileJson :size="13" />
                    </button>
                  </div>
                </div>
                <div class="s-line2">
                  <span v-if="s.assignedAgvId" class="meta">
                    <Bot :size="13" /> {{ s.assignedAgvId }}
                  </span>
                  <!-- 非车辆步骤：直接展示读写地址（设备.点位 与 期望/写入值），无需展开即可看到 -->
                  <span v-if="stepConfigAddr(s)" class="meta mono s-addr" :title="s.stepConfig || ''">
                    <Crosshair :size="13" /> {{ stepConfigAddr(s) }}
                  </span>
                  <span v-if="s.palletCode" class="meta mono">托盘 {{ s.palletCode }}</span>
                  <button v-if="s.status === 'BLOCKED'" class="fail-reason block-reason"
                          title="查看该步骤的等待路径和关联任务" @click.stop="openDiagnostics(s.stepId)">
                    <GitFork :size="13" /> {{ s.failReason || '等待门禁复查' }} · 查看诊断
                  </button>
                  <span
                    v-else-if="s.failReason"
                    class="fail-reason"
                    :class="{
                      'is-clickable': s.status === 'FAILED' || s.status === 'SUSPENDED',
                      'is-loading': stepExceptionLoading === s.stepId,
                    }"
                    :title="s.failReason + '\n左键打开异常单 · 右键快捷处置'"
                    :role="s.status === 'FAILED' || s.status === 'SUSPENDED' ? 'button' : undefined"
                    :tabindex="s.status === 'FAILED' || s.status === 'SUSPENDED' ? 0 : undefined"
                    @click.stop="(s.status === 'FAILED' || s.status === 'SUSPENDED') && openStepException(t, s)"
                    @keydown.enter.stop="(s.status === 'FAILED' || s.status === 'SUSPENDED') && openStepException(t, s)"
                    @contextmenu="(s.status === 'FAILED' || s.status === 'SUSPENDED') && openStepExceptionMenu(t, s, $event)"
                  >
                    <AlertTriangle :size="13" /> {{ s.failReason }}
                  </span>
                </div>
                <div v-if="rawOpen.has(s.stepId)" class="s-raw-body">
                  <!-- 非车辆步骤的 stepConfig：完整读写配置（设备/点位/期望值或写入值/超时等） -->
                  <div v-if="s.stepConfig" class="s-raw-block">
                    <div class="s-raw-label">
                      {{
                        s.kind === "SIGNAL_WRITE"
                          ? "写入配置（设备 / 点位 / 值）"
                          : s.kind === "SIGNAL_WAIT"
                            ? "等待配置（设备 / 点位 / 期望值）"
                            : s.kind === "DEVICE_MOVE"
                              ? "设备配置（实例 / 动作）"
                              : "步骤参数"
                      }}
                    </div>
                    <pre class="s-raw-json">{{ fmtJson(s.stepConfig) }}</pre>
                  </div>
                  <div v-if="s.requestData" class="s-raw-block">
                    <div class="s-raw-label">请求参数</div>
                    <pre class="s-raw-json">{{ fmtJson(s.requestData) }}</pre>
                  </div>
                  <div v-if="s.responseData" class="s-raw-block">
                    <div class="s-raw-label">返回参数</div>
                    <pre class="s-raw-json">{{ fmtJson(s.responseData) }}</pre>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- AGV 侧栏 -->
      <aside v-if="showAgvFleet && agvs.length" class="agv-panel card">
        <div class="a-title">AGV 车队</div>
        <div class="a-group" v-if="latentAgvs.length">
          <div class="a-group-t">潜伏 AGV</div>
          <div
            v-for="a in latentAgvs"
            :key="a.agvId"
            class="a-row"
            :class="{ busy: a.busy }"
            @click="openAgvDetail(a)"
          >
            <span class="a-light" />
            <span class="a-id mono">{{ a.agvId }}</span>
            <span class="a-state">{{ a.busy ? "忙碌" : "空闲" }}</span>
            <span v-if="a.queueSize" class="a-q mono">队列 {{ a.queueSize }}</span>
          </div>
        </div>
        <div class="a-group" v-if="carryAgvs.length">
          <div class="a-group-t">搬运 AGV</div>
          <div
            v-for="a in carryAgvs"
            :key="a.agvId"
            class="a-row"
            :class="{ busy: a.busy }"
            @click="openAgvDetail(a)"
          >
            <span class="a-light" />
            <span class="a-id mono">{{ a.agvId }}</span>
            <span class="a-state">{{ a.busy ? "忙碌" : "空闲" }}</span>
            <span v-if="a.queueSize" class="a-q mono">队列 {{ a.queueSize }}</span>
          </div>
        </div>
      </aside>
    </div>

    <Modal v-model:open="diagnosticsOpen" :width="1120">
      <template #title><GitFork :size="16" /> 阻塞诊断 <span class="badge badge-muted">只读</span></template>
      <BlockDiagnostics v-if="diagnosticsOpen" :tasks="activeTasks" :generated-at="snapshotAt"
                        :offline="backendDown" :initial-step-id="diagnosticStepId" @locate="locateDiagnosticTask" />
    </Modal>

    <!-- 确认弹窗 -->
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

    <!-- 失败原因右键快捷处置 -->
    <Teleport to="body">
      <Transition name="ctx-fade">
        <div
          v-if="stepMenu.open"
          class="ctx-menu"
          :style="{ left: stepMenu.x + 'px', top: stepMenu.y + 'px' }"
          @click.stop
          @contextmenu.prevent
        >
          <div v-if="stepMenu.loading" class="ctx-empty">加载中…</div>
          <div v-else-if="!stepMenu.actions.length" class="ctx-empty">无可用的处置动作</div>
          <template v-else>
            <button
              v-for="a in menuActions.primary"
              :key="a.action"
              class="ctx-item"
              :disabled="stepMenu.busy !== null"
              @click="runStepResolve(a)"
            >
              <span class="ctx-text">{{ a.actionDesc }}</span>
              <span v-if="stepMenu.busy === a.action" class="ctx-more">执行中</span>
            </button>
            <div v-if="menuActions.closing.length" class="ctx-sep" />
            <button
              v-for="a in menuActions.closing"
              :key="a.action"
              class="ctx-item is-close"
              :disabled="stepMenu.busy !== null"
              @click="runStepResolve(a)"
            >
              <span class="ctx-text">{{ a.actionDesc }}</span>
              <span v-if="stepMenu.busy === a.action" class="ctx-more">执行中</span>
            </button>
          </template>
        </div>
      </Transition>
    </Teleport>

    <!-- AGV 详情弹窗 -->
    <Teleport to="body">
      <Transition name="modal-fade">
        <div v-if="showAgvFleet && agvDetail" class="agv-overlay" @click.self="closeAgvDetail">
          <div class="agv-modal">
            <div class="agv-modal-head">
              <div class="agv-modal-title">
                <Bot :size="20" />
                <span class="mono">{{ agvDetail.agv.agvId }}</span>
                <span class="badge" :class="agvDetail.agv.busy ? 'badge-warning' : 'badge-success'">
                  {{ agvDetail.agv.busy ? "忙碌" : "空闲" }}
                </span>
                <span class="badge badge-muted">{{ agvDetail.agv.type }}</span>
              </div>
              <button class="agv-modal-close" @click="closeAgvDetail">
                <XCircle :size="18" />
              </button>
            </div>

            <div class="agv-modal-body">
              <!-- 统计概览 -->
              <div class="agv-stats">
                <div class="agv-stat">
                  <span class="agv-stat-num mono">{{ agvDetail.agv.queueSize }}</span>
                  <span class="agv-stat-lbl">队列任务</span>
                </div>
                <div class="agv-stat">
                  <span class="agv-stat-num mono">{{ agvDetail.tasksWithSteps.length }}</span>
                  <span class="agv-stat-lbl">关联任务</span>
                </div>
                <div class="agv-stat has-fail" v-if="agvDetail.failedSteps.length">
                  <span class="agv-stat-num mono">{{ agvDetail.failedSteps.length }}</span>
                  <span class="agv-stat-lbl">失败步骤</span>
                </div>
              </div>

              <!-- 当前执行 -->
              <div v-if="agvDetail.executingStep" class="agv-section">
                <div class="agv-section-title">
                  <CircleDot :size="14" /> 当前执行
                </div>
                <div class="agv-step-card executing">
                  <div class="asc-line">
                    <span class="mono asc-task-no">{{
                      tasks.find(t => t.steps.some(s => s.stepId === agvDetail!.executingStep!.stepId))?.taskNo ?? ""
                    }}</span>
                    <span class="badge badge-primary">{{ agvDetail.executingStep.stepTypeDesc || agvDetail.executingStep.stepType }}</span>
                  </div>
                  <div class="asc-route mono">
                    {{ agvDetail.executingStep.from || "-" }}
                    <ArrowRight :size="12" />
                    {{ agvDetail.executingStep.to || "-" }}
                  </div>
                  <div class="asc-meta">
                    <span v-if="agvDetail.executingStep.palletCode">托盘 {{ agvDetail.executingStep.palletCode }}</span>
                    <span v-if="agvDetail.executingStep.pickupCompleted" class="meta-tag">已取货</span>
                    <span v-else class="meta-tag pending">待取货</span>
                  </div>
                </div>
              </div>

              <!-- 待执行队列 -->
              <div v-if="agvDetail.pendingSteps.length" class="agv-section">
                <div class="agv-section-title">
                  <Inbox :size="14" /> 待执行队列 ({{ agvDetail.pendingSteps.length }})
                </div>
                <div
                  v-for="s in agvDetail.pendingSteps"
                  :key="s.stepId"
                  class="agv-step-card"
                >
                  <div class="asc-line">
                    <span class="mono asc-task-no">{{
                      tasks.find(t => t.steps.some(ss => ss.stepId === s.stepId))?.taskNo
                    }}</span>
                    <span class="badge" :class="s.stepType === 'LATENT' ? 'badge-info' : 'badge-primary'">{{ s.stepTypeDesc || s.stepType }}</span>
                    <span class="badge badge-muted">步骤 {{ s.stepNo }}</span>
                  </div>
                  <div class="asc-route mono">
                    {{ s.from || "-" }}
                    <ArrowRight :size="12" />
                    {{ s.to || "-" }}
                  </div>
                  <div class="asc-meta" v-if="s.palletCode">
                    <span>托盘 {{ s.palletCode }}</span>
                  </div>
                </div>
              </div>

              <!-- 失败步骤 -->
              <div v-if="agvDetail.failedSteps.length" class="agv-section">
                <div class="agv-section-title fail">
                  <AlertTriangle :size="14" /> 失败步骤 ({{ agvDetail.failedSteps.length }})
                </div>
                <div
                  v-for="s in agvDetail.failedSteps"
                  :key="s.stepId"
                  class="agv-step-card failed"
                >
                  <div class="asc-line">
                    <span class="mono asc-task-no">{{
                      tasks.find(t => t.steps.some(ss => ss.stepId === s.stepId))?.taskNo
                    }}</span>
                    <span class="badge badge-danger">{{ statusText(s.status) }}</span>
                  </div>
                  <div class="asc-route mono">
                    {{ s.from || "-" }}
                    <ArrowRight :size="12" />
                    {{ s.to || "-" }}
                  </div>
                  <div v-if="s.failReason" class="asc-fail">{{ s.failReason }}</div>
                </div>
              </div>

              <!-- 无任务 -->
              <EmptyState
                v-if="!agvDetail.executingStep && !agvDetail.pendingSteps.length && !agvDetail.failedSteps.length"
                size="sm"
                title="当前无关联活跃任务"
              />
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>

  </div>
</template>

<style scoped>
.monitor {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

/* ===== 顶栏 ===== */
.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
/* 与网格视图（PositionGrid）及其它管理页统计卡完全一致：8/14、radius-sm、gap 2 */
.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 92px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: inherit;
  cursor: pointer;
  font-family: inherit;
  transition: background 0.12s, border-color 0.12s;
}
.stat.plain {
  cursor: default;
}
.stat:not(.plain):hover {
  border-color: var(--border-strong);
  background: var(--surface-3);
}
.stat.on:not(.plain) {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.stat .num {
  font-size: 19px;
  font-weight: 600;
  font-family: var(--mono);
  color: var(--text);
  font-variant-numeric: tabular-nums;
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-exec .num {
  color: var(--primary);
}
.stat.s-blocked .num { color: var(--warning); }
.stat.s-blocked.on { border-color: var(--warning); background: var(--warning-soft); }
.stat.s-fail .num {
  color: var(--danger);
}
.stat.s-fail.on {
  border-color: var(--danger);
  background: var(--danger-soft);
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.search {
  position: relative;
  display: flex;
  align-items: center;
}
.search svg {
  position: absolute;
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
.search .input {
  padding-left: 32px;
  width: 240px;
}
.upd {
  margin-left: auto;
  font-size: 12px;
  color: var(--text-muted);
}
.offline {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  border-radius: var(--radius-sm);
  background: var(--warning-soft);
  color: var(--warning);
  font-size: 13px;
  font-weight: 500;
}

/* ===== 主体 ===== */
.body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 14px;
  align-items: flex-start;
}
.tasks {
  flex: 1;
  min-width: 0;
  align-self: stretch;
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  padding-right: 4px;
  scrollbar-width: thin;
}
.tasks::-webkit-scrollbar {
  width: 6px;
}
.tasks::-webkit-scrollbar-thumb {
  background: var(--border-strong);
  border-radius: var(--radius-sm);
}
.tasks::-webkit-scrollbar-thumb:hover {
  background: var(--text-muted);
}

.list-empty {
  flex: 1;
  min-height: 320px;
}

/* ===== 任务卡片 ===== */
.task {
  position: relative;
  padding: 11px 14px 11px 16px;
  overflow: hidden;
  flex-shrink: 0;
}
.task.has-fail {
  border-color: var(--danger-soft);
}
.task.cross-selected {
  border-color: var(--warning);
  background: linear-gradient(to right, var(--warning-soft), transparent 50%);
}
.bar {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
}
.t-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.t-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.fold {
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--text-muted);
  padding: 2px;
  display: grid;
  place-items: center;
}
.tno {
  font-size: 14px;
  font-weight: 600;
}
.tno .copy-icon {
  width: 16px;
  height: 16px;
  margin-left: 2px;
}
.t-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.route {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: var(--text-2);
  background: var(--surface-2);
  border: 1px solid var(--border);
  padding: 2px 9px;
  border-radius: var(--radius-sm);
}
.btn-cancel:hover:not(:disabled) {
  border-color: var(--danger);
  color: var(--danger);
  background: var(--danger-soft);
}

.btn-locate {
  background: transparent;
  border: 1px solid var(--border);
  color: var(--text-muted);
  height: 26px;
  padding: 0 8px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.btn-locate:hover {
  border-color: var(--warning);
  color: var(--warning);
  background: var(--warning-soft);
}
.btn-locate.on {
  background: var(--warning);
  color: #fff;
  border-color: var(--warning);
}

/* 进度 */
.progress {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 10px 0 4px;
}
.p-track {
  flex: 1;
  height: 4px;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  overflow: hidden;
}
.p-fill {
  height: 100%;
  border-radius: var(--radius-sm);
  transition: width 0.4s ease;
}
.p-txt {
  font-size: 12px;
  color: var(--text-2);
}

/* ===== 步骤时间线 ===== */
.steps {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
}
.step {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 8px 5px 0;
  border-radius: var(--radius-sm);
  border-left: 3px solid transparent;
}
.step.current {
  background: var(--surface-2);
}
.step.EXECUTING {
  background: var(--primary-soft);
  border-left: 3px solid var(--primary);
}
.s-rail {
  width: 22px;
  flex-shrink: 0;
  /* 自身撑满行高以绘制贯穿的时间线，圆点则在轨内垂直居中 */
  align-self: stretch;
  display: flex;
  justify-content: center;
  align-items: center;
  position: relative;
}
.s-rail::before {
  content: "";
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: repeating-linear-gradient(
    0deg,
    var(--border) 0px,
    var(--border) 4px,
    transparent 4px,
    transparent 7px
  );
  opacity: 0.6;
}
/* 圆点已垂直居中，虚线按行中心对接圆点中心（与行高无关，不再用固定像素） */
.step:first-child .s-rail::before {
  top: 50%;
}
.step:last-child .s-rail::before {
  bottom: 50%;
}
/* 并行组 fork/join 括号：竖线贯穿组区间，首/末行横线接回主时间线圆点 */
.par-bracket {
  position: absolute;
  /* 上下各外延到 .step 内边距（8px/5px）里，使相邻行的竖线无缝相接 */
  top: -8px;
  bottom: -5px;
  left: -5px;
  width: 22px; /* 右端落到轨道中线（圆点中心），横线恰好接入圆点 */
  border-left: 1.5px solid var(--text-muted);
  opacity: 0.85;
  pointer-events: none;
}
.par-bracket.first {
  top: 50%;
  border-top: 1.5px solid var(--text-muted);
  border-top-left-radius: 9px;
}
.par-bracket.last {
  bottom: 50%;
  border-bottom: 1.5px solid var(--text-muted);
  border-bottom-left-radius: 9px;
}
.s-dot {
  position: relative;
  z-index: 1;
  flex-shrink: 0;
  width: 13px;
  height: 13px;
  border-radius: 50%;
  background: var(--surface);
  border: 2px solid var(--border-strong);
  display: grid;
  place-items: center;
  color: #fff;
}
.s-dot.DONE {
  background: var(--success);
  border-color: var(--success);
}
.s-dot.EXECUTING {
  background: var(--primary);
  border-color: var(--primary);
  animation: pulse 1.4s ease-in-out infinite;
  box-shadow: 0 0 6px var(--primary-soft);
}
.s-dot.FAILED {
  background: var(--danger);
  border-color: var(--danger);
}
.s-dot.CANCELLED {
  background: var(--text-muted);
  border-color: var(--text-muted);
}
@keyframes pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 color-mix(in srgb, var(--primary) 35%, transparent);
  }
  50% {
    box-shadow: 0 0 0 6px transparent;
  }
}

.s-main {
  flex: 1;
  min-width: 0;
}
.s-line1 {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.s-no {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
/* 补偿中徽标：呼吸动画提示反向搬运正在进行 */
.comp-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  animation: comp-pulse 1.6s ease-in-out infinite;
}
@keyframes comp-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.55;
  }
}
@media (prefers-reduced-motion: reduce) {
  .comp-badge {
    animation: none;
  }
}
.s-route {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12.5px;
  color: var(--text-2);
}
.s-line2 {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  margin-top: 3px;
}
.meta {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-muted);
}
/* 非车辆步骤读写地址摘要：与灰色元信息区分，长内容允许换行 */
.s-addr {
  color: var(--primary);
  background: var(--primary-soft);
  border: 1px solid color-mix(in srgb, var(--primary) 24%, transparent);
  border-radius: 4px;
  padding: 1px 7px;
  max-width: 100%;
  overflow-wrap: anywhere;
}
.fail-reason {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--danger);
  background: var(--danger-soft);
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  white-space: normal;
  word-break: break-word;
  line-height: 1.4;
}
.fail-reason.block-reason {
  border: 1px solid transparent;
  background: var(--warning-soft);
  color: var(--warning);
  cursor: pointer;
  font-family: inherit;
  text-align: left;
}
.block-reason:hover { border-color: var(--warning); }
/* 失败原因本身即异常单入口：hover 只做轻微提示，不改变尺寸 */
.fail-reason.is-clickable {
  cursor: pointer;
  transition: background 0.12s ease, box-shadow 0.12s ease;
}
.fail-reason.is-clickable:hover {
  background: color-mix(in srgb, var(--danger) 20%, transparent);
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--danger) 45%, transparent);
}
.fail-reason.is-loading {
  cursor: wait;
  opacity: 0.75;
}
.s-actions {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
  flex-wrap: nowrap;
}
.s-raw-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  color: var(--text-muted);
  cursor: pointer;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  user-select: none;
  transition: all 0.15s;
}
.s-raw-toggle:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.s-raw-toggle.open {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.s-raw-body {
  margin-top: 8px;
  padding: 10px;
  background: var(--surface-3);
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-strong);
}
.s-raw-block + .s-raw-block {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--border);
}
.s-raw-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: 6px;
}
.s-raw-json {
  margin: 0;
  padding: 8px 10px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: 4px;
  font-size: 11px;
  font-family: ui-monospace, "Cascadia Code", "Fira Code", Consolas, monospace;
  line-height: 1.5;
  color: var(--text);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 260px;
  overflow: auto;
}
.s-ops {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.s-ops .btn {
  padding: 4px 10px;
  font-size: 12.5px;
}
/* 阻塞诊断按钮：有阻塞时用警示色光晕持续提示，但保留普通按钮形态 */
.btn-glow {
  color: var(--warning);
  border-color: color-mix(in srgb, var(--warning) 65%, var(--border));
  background: var(--warning-soft);
  box-shadow: 0 0 0 1px color-mix(in srgb, var(--warning) 22%, transparent),
              0 0 12px color-mix(in srgb, var(--warning) 35%, transparent);
  animation: btn-glow-pulse 1.4s ease-in-out infinite;
}
.btn-glow:hover {
  border-color: var(--warning);
  background: var(--warning-soft);
  filter: brightness(1.05);
}
@keyframes btn-glow-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 1px color-mix(in srgb, var(--warning) 20%, transparent),
                0 0 10px color-mix(in srgb, var(--warning) 30%, transparent);
  }
  50% {
    box-shadow: 0 0 0 2px color-mix(in srgb, var(--warning) 32%, transparent),
                0 0 20px color-mix(in srgb, var(--warning) 55%, transparent);
  }
}
@media (prefers-reduced-motion: reduce) {
  .btn-glow {
    animation: none;
    box-shadow: 0 0 0 1px color-mix(in srgb, var(--warning) 28%, transparent),
                0 0 14px color-mix(in srgb, var(--warning) 42%, transparent);
  }
}
.btn-retry:hover:not(:disabled) {
  border-color: var(--warning);
  color: var(--warning);
  background: var(--warning-soft);
}
/* 场景配置推荐的补偿落点：主色描边 + 轻底色提示 */
.btn-recommended {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
}
.btn-recommended:hover:not(:disabled) {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
  filter: brightness(1.05);
}
.btn-force:hover:not(:disabled) {
  border-color: var(--success);
  color: var(--success);
  background: var(--success-soft);
}

/* ===== AGV 侧栏 ===== */
.agv-panel {
  width: 220px;
  flex-shrink: 0;
  padding: 14px;
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.a-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.a-group-t {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.6px;
  color: var(--text-muted);
  margin-bottom: 6px;
}
.a-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  cursor: pointer;
  transition: background 0.12s;
}
.a-row:hover {
  background: var(--surface-2);
}
.a-light {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--success);
  box-shadow: 0 0 0 3px var(--success-soft);
}
.a-row.busy .a-light {
  background: var(--warning);
  box-shadow: 0 0 0 3px var(--warning-soft);
  animation: blink 1.2s ease-in-out infinite;
}
@keyframes blink {
  50% {
    opacity: 0.45;
  }
}
.a-id {
  font-weight: 600;
}
.a-state {
  color: var(--text-muted);
  font-size: 12px;
}
.a-q {
  margin-left: auto;
  font-size: 11px;
  color: var(--text-2);
  background: var(--surface-3);
  padding: 1px 6px;
  border-radius: var(--radius-sm);
}
.a-empty {
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
  padding: 16px 0;
}

/* ===== AGV 详情弹窗 ===== */
.modal-fade-enter-active,
.modal-fade-leave-active {
  transition: all 0.2s ease;
}
.modal-fade-enter-from,
.modal-fade-leave-to {
  opacity: 0;
}
.modal-fade-enter-from .agv-modal,
.modal-fade-leave-to .agv-modal {
  transform: scale(0.95) translateY(8px);
}

.agv-overlay {
  position: fixed;
  inset: 0;
  z-index: 300;
  background: rgba(0, 0, 0, 0.6);
  display: flex;
  align-items: center;
  justify-content: center;
}
.agv-modal {
  width: 520px;
  max-height: 72vh;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-md);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: transform 0.2s ease;
}
.agv-modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
}
.agv-modal-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 17px;
  font-weight: 600;
  color: var(--text);
}
.agv-modal-close {
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--text-muted);
  padding: 4px;
  border-radius: var(--radius-sm);
  transition: all 0.14s;
}
.agv-modal-close:hover {
  color: var(--danger);
  background: var(--surface-2);
}

.agv-modal-body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.agv-stats {
  display: flex;
  gap: 10px;
}
.agv-stat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 12px 8px;
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  border: 1px solid var(--border);
}
.agv-stat.has-fail {
  border-color: var(--danger-soft);
  background: var(--danger-soft);
}
.agv-stat-num {
  font-size: 20px;
  font-weight: 600;
  color: var(--text);
  font-variant-numeric: tabular-nums;
}
.agv-stat.has-fail .agv-stat-num {
  color: var(--danger);
}
.agv-stat-lbl {
  font-size: 11px;
  color: var(--text-muted);
}

.agv-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.agv-section-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.agv-section-title.fail {
  color: var(--danger);
}

.agv-step-card {
  padding: 10px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.agv-step-card.executing {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.agv-step-card.failed {
  border-color: var(--danger-soft);
}

.asc-line {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.asc-task-no {
  font-size: 13px;
  font-weight: 600;
}
.asc-route {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: var(--text-2);
}
.asc-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-muted);
}
.meta-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--success) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--success-soft);
  color: var(--success);
  white-space: nowrap;
}
.meta-tag.pending {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.asc-fail {
  font-size: 12px;
  color: var(--danger);
  background: var(--danger-soft);
  padding: 4px 8px;
  border-radius: var(--radius-sm);
  line-height: 1.4;
}
/* ===== 失败原因右键快捷处置菜单 ===== */
.ctx-menu {
  position: fixed;
  z-index: 400;
  min-width: 132px;
  max-width: 240px;
  padding: 4px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 8px;
  box-shadow: var(--shadow-md);
}
.ctx-empty {
  padding: 6px 10px;
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
}
.ctx-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  width: 100%;
  padding: 6px 10px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: var(--text);
  font-family: inherit;
  font-size: 13px;
  line-height: 1.4;
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  transition: background 0.12s;
}
.ctx-item:hover:not(:disabled) {
  background: var(--surface-3);
}
.ctx-item:disabled {
  opacity: 0.5;
  cursor: default;
}
.ctx-item.is-close {
  color: var(--text-2);
}
.ctx-text {
  overflow: hidden;
  text-overflow: ellipsis;
}
.ctx-more {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--primary);
}
.ctx-sep {
  height: 1px;
  margin: 4px 6px;
  background: var(--border);
}
.ctx-fade-enter-active,
.ctx-fade-leave-active {
  transition: opacity 0.1s ease, transform 0.1s ease;
}
.ctx-fade-enter-from,
.ctx-fade-leave-to {
  opacity: 0;
  transform: scale(0.97);
}

/* 语义徽章统一走全局 style.css 的 .badge / .badge-*（含 1px 同色描边） */
/* ===== 移动端适配 ===== */
@media (max-width: 900px) {
  /* 多列主体 → 纵向堆叠，任务流占满剩余高度 */
  .body {
    flex-direction: column;
  }
}
</style>
