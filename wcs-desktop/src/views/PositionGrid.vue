<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch, reactive, nextTick } from "vue";
import type { CSSProperties } from "vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import CopyCode from "@/components/CopyCode.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import {
  RefreshCw,
  Search,
  Layers3,
  Boxes,
  CircleDot,
  LayoutGrid,
  Plus,
  X,
  Pencil,
  Unlock,
  Check,
  Copy,
  Navigation,
  PackageOpen,
  PackagePlus,
  ArrowUpRight,
  ArrowDownLeft,
  ArrowRightLeft,
  Send,
  ChevronRight,
  LockKeyhole,
  UnlockKeyhole,
} from "lucide-vue-next";
import { getPositions, createTask, updateLocation, forceUnlockLocation, getZoneTypes, getAgv, getOrderPool, cancelPoolOrder as apiCancelPoolOrder, lockLocation, releaseLocationLocks, getLocationLocks, releaseLocationLock } from "@/api/ops";
import type { Position, TaskCreateRequest, LocationForm, PositionState, ZoneTypeRecord, AgvStatus, PooledOrder, OrderStatus, LocationLockRecord } from "@/types";
import { POSITION_STATE_TEXT, ZONE_OPTIONS, ORDER_STATUS_TEXT, LOCATION_LOCK_TYPE_OPTIONS, LOCK_RELEASE_MODE_OPTIONS } from "@/types";
import Drawer from "@/components/Drawer.vue";
import Modal from "@/components/Modal.vue";
import { useCrossHighlight } from "@/composables/useCrossHighlight";

const STATE_DESC = {
  FREE: "将库位状态设为空闲",
  HAS_RACK: "将库位状态设为空架",
  HAS_RACK_GOODS: "将库位状态设为有货",
  LOCKED: "将库位状态设为锁定",
} as const;

defineProps<{ title?: string }>();

const positions = ref<Position[]>([]);
const loading = ref(false);
const usingMock = ref(false);
const search = ref("");
const layer = ref(1);
const autoRefresh = ref(true);
const selected = ref<Position | null>(null);

// ===== 网格缩放：拖动矩阵右下角调整格子尺寸（14~48px），双击复位 =====
const cellSize = ref(24);
const cellSizeLabel = computed(() => `${Math.round(cellSize.value)}px`);
const gridViewStyle = computed<CSSProperties>(() => ({ "--cell-size": `${cellSize.value}px` } as CSSProperties));
const resizing = ref(false);
let resizeOrigin = { x: 0, y: 0, size: 24 };
let pendingSize: number | null = null;
let resizeRaf = 0;
function applyPendingSize() {
  resizeRaf = 0;
  if (pendingSize == null) return;
  cellSize.value = pendingSize;
  pendingSize = null;
}
function onGridResizeDown(e: PointerEvent) {
  resizing.value = true;
  resizeOrigin = { x: e.clientX, y: e.clientY, size: cellSize.value };
  pendingSize = null;
  (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
}
function onGridResizeMove(e: PointerEvent) {
  if (!resizing.value) return;
  const dx = e.clientX - resizeOrigin.x;
  const dy = e.clientY - resizeOrigin.y;
  // 面板宽度 = 列数 × 格宽，横向按 1:1 折算 → 手柄右下角始终贴着鼠标移动
  const cols = Math.max(1, globalMaxCol.value);
  const fromX = dx / cols;
  const rowCount = gridRows.value.filter((r) => r.type === "row").length;
  const fromY = rowCount ? dy / rowCount : fromX;
  // 以主拖动轴为准，斜向拖动时避免两轴互相抵消
  const delta = Math.abs(dx) >= Math.abs(dy) ? fromX : fromY;
  pendingSize = Math.min(48, Math.max(14, resizeOrigin.size + delta));
  if (!resizeRaf) resizeRaf = requestAnimationFrame(applyPendingSize);
}
function onGridResizeUp(e: PointerEvent) {
  if (resizeRaf) { cancelAnimationFrame(resizeRaf); resizeRaf = 0; }
  applyPendingSize();
  resizing.value = false;
  const el = e.currentTarget as HTMLElement;
  if (el.hasPointerCapture?.(e.pointerId)) el.releasePointerCapture(e.pointerId);
}
function resetGridSize() {
  if (resizeRaf) { cancelAnimationFrame(resizeRaf); resizeRaf = 0; }
  pendingSize = null;
  cellSize.value = 24;
}

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// 跨页面联动：接收 TaskMonitor 高亮要求
const crossHL = useCrossHighlight();

// 高亮库位码集合
const crossCodes = computed(() => crossHL?.codes.value ?? new Set<string>());

// 高亮关联的任务号
const crossTaskNo = computed(() => crossHL?.taskNo.value);

// 起点库位编码（用于显示"起"标记）
const crossStartCode = computed(() => crossHL?.fromCode.value ?? null);
// 终点库位编码（用于显示"终"标记）
const crossEndCode = computed(() => crossHL?.toCode.value ?? null);

// ===== 蓄单池叠加：网格上感知池内待编排订单 =====
const poolOrders = ref<PooledOrder[]>([]);
const poolDrawerOpen = ref(false);
/** 池内仍有效、等待编排的订单状态（已编排/已取消不叠加到网格） */
const POOL_ACTIVE_STATUSES: string[] = ["POOLING", "ORCHESTRATING", "FAILED"];

const activePoolOrders = computed(() =>
  poolOrders.value.filter((o) => POOL_ACTIVE_STATUSES.includes(o.status))
);

/** 库位编码 → 关联池内订单（from 记为"待出"，to 记为"待入"） */
const poolIndex = computed(() => {
  const m = new Map<string, { inCount: number; outCount: number; orders: PooledOrder[] }>();
  const put = (code: string | null | undefined, kind: "in" | "out", o: PooledOrder) => {
    if (!code) return;
    let e = m.get(code);
    if (!e) {
      e = { inCount: 0, outCount: 0, orders: [] };
      m.set(code, e);
    }
    if (!e.orders.includes(o)) e.orders.push(o);
    if (kind === "in") e.inCount++;
    else e.outCount++;
  };
  for (const o of activePoolOrders.value) {
    put(o.from, "out", o);
    put(o.to, "in", o);
  }
  return m;
});

const poolSummary = computed(() => {
  let inbound = 0;
  let outbound = 0;
  for (const o of activePoolOrders.value) {
    if ((o.taskType || "").toUpperCase().includes("OUTBOUND")) outbound++;
    else inbound++;
  }
  return { inbound, outbound, positions: poolIndex.value.size };
});

/** 网格角标：返回该库位关联的池内订单数量与类型配色 */
function poolMark(p: Position) {
  if (p._empty) return null;
  const e = poolIndex.value.get(p.code);
  if (!e) return null;
  const cls = e.inCount > 0 && e.outCount > 0 ? "both" : e.inCount > 0 ? "in" : "out";
  return { count: e.orders.length, cls, inCount: e.inCount, outCount: e.outCount };
}

function cellTitle(p: Position): string {
  if (p._empty) return "";
  const base = `${p.code} · ${p.zoneDesc || p.zone}`;
  const parts: string[] = [];
  if (p.businessLock) parts.push(`业务锁：${p.businessLock}`);
  const m = poolMark(p);
  if (m) {
    const pool: string[] = [];
    if (m.inCount) pool.push(`待入 ${m.inCount}`);
    if (m.outCount) pool.push(`待出 ${m.outCount}`);
    parts.push(`蓄单池 ${pool.join(" / ")}`);
  }
  return parts.length ? `${base} · ${parts.join(" · ")}` : base;
}

const selectedPoolOrders = computed(() =>
  selected.value ? poolIndex.value.get(selected.value.code)?.orders ?? [] : []
);

function poolTypeText(t: string): string {
  const s = (t || "").toUpperCase();
  if (s.includes("OUTBOUND")) return "出库";
  if (s.includes("INBOUND")) return "入库";
  if (s.includes("MOVE")) return "移库";
  return t || "--";
}

function poolTypeClass(t: string): string {
  const s = (t || "").toUpperCase();
  if (s.includes("OUTBOUND")) return "out";
  if (s.includes("INBOUND")) return "in";
  return "move";
}

function canCancelPoolOrder(o: PooledOrder): boolean {
  // 与蓄单池页面口径一致
  return o.status === "POOLING" || o.status === "FAILED" || o.status === "ORCHESTRATING";
}

/** 优先级分级配色：<=10 紧急、<=50 较高、其余普通 */
function poolPriClass(p: number | null | undefined): string {
  const v = typeof p === "number" && !isNaN(p) ? p : 99;
  if (v <= 10) return "urgent";
  if (v <= 50) return "high";
  return "normal";
}

function fmtPoolTime(v: any): string {
  if (v == null) return "";
  const ts = typeof v === "number" ? v : typeof v === "string" ? new Date(v).getTime() : 0;
  if (!ts || isNaN(ts)) return "";
  const d = new Date(ts);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}

/** 拉取蓄单池快照（失败时静默忽略，不影响网格） */
async function loadPool() {
  try {
    const snap = await getOrderPool();
    poolOrders.value = snap.orders ?? [];
  } catch {
    poolOrders.value = [];
  }
}

/** 定位到订单关联库位（优先源位） */
function locatePoolOrder(o: PooledOrder) {
  const code = o.from || o.to;
  if (!code) return;
  const p = positions.value.find((x) => x.code === code);
  if (!p) return;
  poolDrawerOpen.value = false;
  selected.value = p;
}

async function askCancelPoolOrder(o: PooledOrder) {
  const ok = await confirm({
    title: "取消池内订单",
    message: `确认取消蓄单池订单 ${o.taskNo}？取消后该任务不再下发。`,
    danger: true,
  });
  if (!ok) return;
  try {
    const res = await apiCancelPoolOrder(o.taskNo);
    if (res.success) {
      await loadPool();
    } else {
      taskMsg.value = { text: res.message || "取消失败", ok: false };
    }
  } catch (e: any) {
    taskMsg.value = { text: e?.response?.data?.message || e?.message || "取消失败", ok: false };
  }
}

// 统计：全部位置中有多少匹配高亮码
const crossTotalInGrid = computed(() => {
  const codes = crossCodes.value;
  if (codes.size === 0) return 0;
  const allCodes = new Set(positions.value.map((p) => p.code));
  let n = 0;
  for (const c of codes) if (allCodes.has(c)) n++;
  return n;
});

// ============ 库区类型（动态加载） ============
const zoneTypes = ref<ZoneTypeRecord[]>([]);
async function loadZoneTypes() {
  try {
    const res = await getZoneTypes();
    if (res.success && res.data) zoneTypes.value = res.data;
  } catch { /* 用静态 ZONES 兜底 */ }
}
const ZONES = computed(() => {
  const list = zoneTypes.value.length
    ? zoneTypes.value.map((z) => ({ code: z.zoneCode, label: z.zoneName }))
    : [
        { code: "INBOUND_BUFFER", label: "入库缓存区" },
        { code: "OUTBOUND_BUFFER", label: "出库缓存区" },
        { code: "OUTBOUND_RACK_BUFFER", label: "出库空架缓存区" },
        { code: "DOCK", label: "接驳区" },
        { code: "STORAGE", label: "存储区" },
      ];
  return [{ code: "", label: "全部区域" }, ...list];
});

// ===== 抽屉编辑模式 =====
const editingMode = ref(false);
const eSubmitting = ref(false);
const form = reactive<LocationForm>({
  code: "", zone: "", aisle: "", row: null, col: null, layer: null, state: "FREE", pallet: "",
});
const eMsg = ref({ text: "", ok: false });

function normalizeStates(raw: unknown): PositionState[] {
  if (!raw) return [];
  if (typeof raw === "string") return raw.split(",").filter(Boolean) as PositionState[];
  return (raw as PositionState[]).filter(Boolean);
}

const availableStates = computed(() => {
  // 业务锁（P4-3）：LOCKED 只能由任务 casLock 产生，人工设置会被后端拒绝
  // （会产生无持锁任务的无主锁），冻结库位请走业务锁
  const selectable: Position["state"][] = ["FREE", "HAS_RACK", "HAS_RACK_GOODS"];
  const zt = zoneTypes.value.find((z) => z.zoneCode === form.zone);
  if (zt && zt.allowedStates) {
    const allowed = normalizeStates(zt.allowedStates);
    return selectable.filter((s) => allowed.includes(s));
  }
  let states = selectable;
  if (form.zone === "STORAGE") states = states.filter((s) => s !== "HAS_RACK");
  else if (form.zone === "OUTBOUND_RACK_BUFFER") states = states.filter((s) => s !== "FREE");
  return states;
});

function openEdit() {
  if (!selected.value) return;
  const p = selected.value;
  form.code = p.code;
  form.zone = p.zone;
  form.aisle = p.aisle || "";
  form.row = p.row ?? null;
  form.col = p.col ?? null;
  form.layer = p.level ?? null;
  form.state = p.state;
  form.pallet = p.trayCode || "";
  eMsg.value = { text: "", ok: false };
  editingMode.value = true;
}

function cancelEdit() {
  editingMode.value = false;
  eMsg.value = { text: "", ok: false };
}

watch(
  () => form.zone,
  () => {
    if (editingMode.value && availableStates.value.indexOf(form.state as PositionState) === -1) {
      form.state = availableStates.value[0];
    }
  },
);

async function submitEdit() {
  if (!selected.value) return;
  eSubmitting.value = true;
  try {
    const res = await updateLocation(selected.value.code, { ...form });
    if (res.success) {
      eMsg.value = { text: res.message || "保存成功", ok: true };
      editingMode.value = false;
      load();
    } else {
      eMsg.value = { text: res.message || "保存失败", ok: false };
    }
  } catch (e: any) {
    eMsg.value = { text: e?.response?.data?.message || e?.message || "请求失败", ok: false };
  } finally {
    eSubmitting.value = false;
  }
}

async function askUnlock() {
  if (!selected.value) return;
  const code = selected.value.code;
  const ok = await confirm({
    title: "强制解锁",
    message: `确认强制解锁库位 ${code}？`,
    danger: true,
  });
  if (!ok) return;
  try {
    const res = await forceUnlockLocation(code);
    if (res.success) {
      editingMode.value = false;
      selected.value = null;
      load();
    }
  } catch (e: any) {
    /* ignore */
  }
}

// ===== 右键快速切换库位状态 =====
const ctxMenu = ref<{
  show: boolean;
  x: number;
  y: number;
  position: Position | null;
}>({ show: false, x: 0, y: 0, position: null });

const ctxStates = computed(() => {
  const pos = ctxMenu.value.position;
  if (!pos) return [];
  // 任务锁定中的库位禁止任何状态修改（后端拒绝），提供空列表并显示引导提示
  if (pos.state === "LOCKED") return [];
  // 业务锁（P4-3）：不再提供「改为锁定」——人工造 LOCKED 会被后端拒绝（无主锁），
  // 冻结库位请使用业务锁（质检扣留 / 人工挂起 / 隔离）
  let states: Position["state"][] = ["FREE", "HAS_RACK", "HAS_RACK_GOODS"];
  // 按库区类型的允许状态过滤（与新增/编辑表单 availableStates 同口径）
  const zt = zoneTypes.value.find((z) => z.zoneCode === pos.zone);
  if (zt && zt.allowedStates) {
    const allowed = normalizeStates(zt.allowedStates);
    states = states.filter((s) => allowed.includes(s));
  } else {
    // 兜底：库区类型未配置允许状态时沿用内置约束
    if (pos.zone === "STORAGE") states = states.filter((s) => s !== "HAS_RACK");
    if (pos.zone === "OUTBOUND_RACK_BUFFER") states = states.filter((s) => s !== "FREE");
  }
  return states.filter((s) => s !== pos.state);
});

const ctxMenuEl = ref<HTMLElement | null>(null);
/** 菜单渲染后按真实尺寸计算的位置，保证不会被视口边界裁切 */
const ctxMenuPos = ref({ left: 0, top: 0, ready: false });

watch(
  () => [ctxMenu.value.show, ctxMenu.value.x, ctxMenu.value.y] as const,
  ([show]) => {
    if (!show) {
      ctxMenuPos.value.ready = false;
      return;
    }
    const el = ctxMenuEl.value;
    if (!el) return;
    const margin = 8;
    // offsetWidth/offsetHeight 不受入场动画 transform 影响，取的是完整尺寸
    const { offsetWidth: w, offsetHeight: h } = el;
    ctxMenuPos.value = {
      left: Math.max(margin, Math.min(ctxMenu.value.x, window.innerWidth - w - margin)),
      top: Math.max(margin, Math.min(ctxMenu.value.y, window.innerHeight - h - margin)),
      ready: true,
    };
  },
  { flush: "post" }
);

const ctxMenuStyle = computed<CSSProperties>(() => {
  const p = ctxMenuPos.value;
  // 测量完成前先隐藏，避免菜单在错误位置闪一下
  if (!p.ready) {
    return { left: ctxMenu.value.x + "px", top: ctxMenu.value.y + "px", visibility: "hidden" };
  }
  return { left: p.left + "px", top: p.top + "px" };
});

function onCellContextMenu(e: MouseEvent, p: Position) {
  if (creatingTask.value || p._empty) return;
  e.preventDefault();
  closeCtxSubmenu();
  ctxMenu.value = { show: true, x: e.clientX, y: e.clientY, position: p };
}

function closeCtxMenu() {
  closeCtxSubmenu();
  ctxMenu.value.show = false;
}

async function ctxUpdateState(state: Position["state"]) {
  const p = ctxMenu.value.position;
  if (!p) return;
  closeCtxMenu();
  try {
    const res = await updateLocation(p.code, {
      code: p.code,
      zone: p.zone,
      aisle: p.aisle || "",
      row: p.row ?? null,
      col: p.col ?? null,
      layer: p.level ?? null,
      state,
      pallet: p.trayCode || "",
    });
    if (res.success) {
      showToast(`已修改为「${POSITION_STATE_TEXT[state]}」`, "ok");
      load();
    } else {
      showToast(res.message || "修改失败", "err");
    }
  } catch (e: any) {
    showToast(e?.response?.data?.message || e?.message || "请求失败", "err");
  }
}

async function ctxCopyCode() {
  const p = ctxMenu.value.position;
  if (!p) return;
  closeCtxMenu();
  try {
    await navigator.clipboard.writeText(p.code);
    showToast(`已复制库位编码 ${p.code}`, "ok");
  } catch {
    showToast("复制失败", "err");
  }
}

// ===== 右键快捷创建任务 =====
function ctxQuickCreateTask(type: TaskCreateRequest["taskType"]) {
  const p = ctxMenu.value.position;
  if (!p) return;
  recordCtxTask(type);
  closeCtxMenu();

  // 出库：右击位置 = 起点(fromCode)，目标位置可选（不选则系统自动分配）
  // 入库：右击位置 = 起点(fromCode)；移库：右击位置 = 起点(fromCode)
  // 统一进入创建模式，方便用户点击网格指定目标库位
  enterQuickCreateMode(type, p);
}

function enterQuickCreateMode(type: TaskCreateRequest["taskType"], pos: Position) {
  creatingTask.value = true;
  taskType.value = type;
  taskEnd.value = null;
  taskStart.value = null;
  taskMaxHeight.value = null;
  taskPriority.value = null;
  taskRobotId.value = "";
  taskMsg.value = { text: "", ok: false };

  if (type === "INBOUND") {
    // 入库：右击位置 = 起点(fromCode)，还需选终点
    taskStart.value = pos;
    taskMsg.value = { text: `已选起点: ${pos.code}，请点击目标库位`, ok: true };
  } else if (type === "MOVE") {
    // 移库：右击位置 = 起点(fromCode)，还需选终点
    taskStart.value = pos;
    taskMsg.value = { text: `已选起点: ${pos.code}，请点击目标库位`, ok: true };
  } else if (type === "OUTBOUND") {
    // 出库：起点已选，目标位置可选（不选则系统自动分配）
    taskStart.value = pos;
    taskMsg.value = {
      text: `已选起点: ${pos.code}，可提交（点击目标库位可指定目标位置，不选则自动分配）`,
      ok: true,
    };
  } else if (type === "P2P") {
    // 点对点：右击位置 = 起点(A)，还需选车辆 + 终点(B)
    taskStart.value = pos;
    if (agvList.value.length === 0) loadAgv();
    taskMsg.value = { text: `已选起点: ${pos.code}，请选择指定车辆并点击目标库位`, ok: true };
  } else if (type === "MULTI_POINT") {
    // 多点：右击位置 = 起点(P0)，依次点击追加途经点/终点（点已选点=从该点截断）
    taskStart.value = pos;
    taskWaypoints.value = [pos.code];
    if (agvList.value.length === 0) loadAgv(); // 品类下拉选项来自车队配置
    taskMsg.value = { text: `已选起点: ${pos.code}，继续点击追加途经点（≥2 个点后可提交）`, ok: true };
  } else if (isPrimitiveTask(type)) {
    // 车辆原语（AGV移动/取货/卸货）：无起点语义，右击位置 = 目标点位，只差选车
    taskEnd.value = pos;
    if (agvList.value.length === 0) loadAgv();
    taskMsg.value = { text: `已选目标位: ${pos.code}（点击其他库位可改选），请选择车辆后提交`, ok: true };
  }
}

/** 是否车辆原语任务（AGV 移动/取货/卸货：单步直连，无 sourceCode，robotId 必填） */
function isPrimitiveTask(type: TaskCreateRequest["taskType"]): boolean {
  return type === "AGV_MOVE" || type === "AGV_LOAD" || type === "AGV_UNLOAD";
}

/** 右键菜单原语入口禁用判断：按格子状态预校验，避免点了必被后端拒绝 */
function ctxPrimitiveDisabled(type: TaskCreateRequest["taskType"]): boolean {
  const pos = ctxMenu.value.position;
  if (!pos || pos._empty) return type !== "AGV_MOVE"; // 移动允许任意点位
  if (type === "AGV_LOAD") {
    // 取货：目标位须有货（有空架 / 空架有货）
    return pos.state !== "HAS_RACK" && pos.state !== "HAS_RACK_GOODS";
  }
  if (type === "AGV_UNLOAD") {
    // 卸货：目标位须空闲（任务锁定中的格子状态为 LOCKED，同样不放货）
    return pos.state !== "FREE";
  }
  return false;
}

// ===== 右键菜单：二级子菜单 + 上下文过滤 + 最近使用 =====
type CtxSubmenu = "tasks" | "states" | "lock";
const ctxSubmenu = ref<CtxSubmenu | null>(null);
const ctxSubmenuAnchor = ref<{ left: number; right: number; top: number } | null>(null);
const ctxSubmenuEl = ref<HTMLElement | null>(null);
const ctxSubmenuMeasuredTop = ref<number | null>(null);
let ctxSubmenuTimer: number | undefined;

function openCtxSubmenu(name: CtxSubmenu, e: MouseEvent) {
  if (ctxSubmenuTimer) window.clearTimeout(ctxSubmenuTimer);
  const r = (e.currentTarget as HTMLElement).getBoundingClientRect();
  ctxSubmenuAnchor.value = { left: r.left, right: r.right, top: r.top };
  ctxSubmenuMeasuredTop.value = null;
  ctxSubmenu.value = name;
  // 浮层渲染后按真实高度重新定位，保证底部一两个选项不会被视口裁掉
  nextTick(() => {
    const h = ctxSubmenuEl.value?.offsetHeight ?? 0;
    if (h) {
      ctxSubmenuMeasuredTop.value = Math.max(8, Math.min(r.top - 6, window.innerHeight - h - 8));
    }
  });
}
function cancelCtxSubmenuClose() {
  if (ctxSubmenuTimer) window.clearTimeout(ctxSubmenuTimer);
}
function scheduleCtxSubmenuClose() {
  cancelCtxSubmenuClose();
  // 留一点时间让鼠标从触发器移到子菜单
  ctxSubmenuTimer = window.setTimeout(() => { ctxSubmenu.value = null; }, 140);
}
function closeCtxSubmenu() {
  cancelCtxSubmenuClose();
  ctxSubmenu.value = null;
}
/** 子菜单渲染在主菜单外部，避免被主菜单的 overflow 裁切；贴边时自动翻到左侧 */
const ctxSubmenuStyle = computed<CSSProperties>(() => {
  const a = ctxSubmenuAnchor.value;
  if (!a) return { visibility: "hidden" } as CSSProperties;
  const subW = 268;
  const gap = 6;
  const left = a.right + gap + subW <= window.innerWidth - 8
    ? a.right + gap
    : Math.max(8, a.left - subW - gap);
  const top = ctxSubmenuMeasuredTop.value ?? Math.max(8, Math.min(a.top - 6, window.innerHeight - 360));
  return { left: `${left}px`, top: `${top}px`, width: `${subW}px` } as CSSProperties;
});

interface CtxTaskItem {
  type: TaskCreateRequest["taskType"];
  label: string;
  desc: string;
  icon: any;
  cls: string;
  primitive?: boolean;
}
const ctxTaskItems: CtxTaskItem[] = [
  { type: "OUTBOUND", label: "出库任务", desc: "从该库位出库，可指定目标位", icon: ArrowUpRight, cls: "out" },
  { type: "INBOUND", label: "入库任务", desc: "从该库位入库到目标位", icon: ArrowDownLeft, cls: "in" },
  { type: "MOVE", label: "移库任务", desc: "从该库位移到另一库位", icon: ArrowRightLeft, cls: "move" },
  { type: "P2P", label: "点对点搬运", desc: "指定车辆，从该库位搬到另一库位", icon: Send, cls: "p2p" },
  { type: "MULTI_POINT", label: "多点搬运", desc: "依次选点，拆分为多段连续搬运", icon: ArrowRightLeft, cls: "move" },
  { type: "AGV_MOVE", label: "移动", desc: "空车移动到该点位，不动库位账", icon: Navigation, cls: "prim-move", primitive: true },
  { type: "AGV_LOAD", label: "取货", desc: "指定车辆到该位取货（须有货）", icon: PackageOpen, cls: "prim-load", primitive: true },
  { type: "AGV_UNLOAD", label: "卸货", desc: "车上货卸到该位（须空闲）", icon: PackagePlus, cls: "prim-unload", primitive: true },
];
const CTX_RECENT_KEY = "wcs-ctx-recent-tasks";
const ctxRecent = ref<string[]>([]);
try {
  const saved = localStorage.getItem(CTX_RECENT_KEY);
  if (saved) ctxRecent.value = JSON.parse(saved).filter((t: any) => typeof t === "string");
} catch { /* 忽略损坏的本地记录 */ }
function recordCtxTask(type: string) {
  ctxRecent.value = [type, ...ctxRecent.value.filter((t) => t !== type)].slice(0, 3);
  try { localStorage.setItem(CTX_RECENT_KEY, JSON.stringify(ctxRecent.value)); } catch { /* 隐私模式忽略 */ }
}
function ctxRecentRank(type: string): number {
  const i = ctxRecent.value.indexOf(type);
  return i < 0 ? 99 : i;
}
/** 任务锁或业务锁中的库位不允许新建任务，直接隐藏对应入口 */
const ctxCreateBlocked = computed(() => {
  const p = ctxMenu.value.position;
  return !!p && (p.state === "LOCKED" || !!p.businessLock);
});
const ctxVisibleTasks = computed(() =>
  ctxTaskItems
    .filter((t) => !ctxCreateBlocked.value && (!t.primitive || !ctxPrimitiveDisabled(t.type)))
    .sort((a, b) => ctxRecentRank(a.type) - ctxRecentRank(b.type))
);
const ctxQuickTasks = computed(() => ctxVisibleTasks.value.filter((t) => !t.primitive));
const ctxPrimitiveTasks = computed(() => ctxVisibleTasks.value.filter((t) => t.primitive));

// ===== 业务锁管理：与表格管理页同款的锁类型 / 释放方式 / 原因 =====
const ctxLockOpen = ref(false);
const ctxLockTarget = ref("");
const ctxLocks = ref<LocationLockRecord[]>([]);
const ctxLockBusy = ref(false);
const ctxLockSubmitting = ref(false);
const ctxLockForm = reactive({
  lockType: "QC" as string,
  lockReason: "",
  releaseMode: "MANUAL" as string,
  releaseMinutes: 1440,
});

async function loadCtxLocks() {
  if (!ctxLockTarget.value) return;
  ctxLockBusy.value = true;
  try {
    ctxLocks.value = await getLocationLocks(ctxLockTarget.value);
  } catch {
    ctxLocks.value = [];
  } finally {
    ctxLockBusy.value = false;
  }
}
function openCtxLockDialog() {
  const p = ctxMenu.value.position;
  if (!p) return;
  closeCtxMenu();
  ctxLockTarget.value = p.code;
  Object.assign(ctxLockForm, { lockType: "QC", lockReason: "", releaseMode: "MANUAL", releaseMinutes: 1440 });
  ctxLockOpen.value = true;
  loadCtxLocks();
}
async function submitCtxLock() {
  if (ctxLockSubmitting.value) return;
  const payload: { lockType: string; lockReason?: string; releaseMode: string; releaseMinutes?: number } = {
    lockType: ctxLockForm.lockType,
    releaseMode: ctxLockForm.releaseMode,
  };
  const reason = ctxLockForm.lockReason.trim();
  if (reason) payload.lockReason = reason;
  if (ctxLockForm.releaseMode === "TIME") {
    if (!ctxLockForm.releaseMinutes || ctxLockForm.releaseMinutes <= 0) {
      showToast("请填写有效的释放时长（分钟）", "err");
      return;
    }
    payload.releaseMinutes = ctxLockForm.releaseMinutes;
  }
  ctxLockSubmitting.value = true;
  try {
    const res = await lockLocation(ctxLockTarget.value, payload);
    showToast(res.message || "已加业务锁", "ok");
    await loadCtxLocks();
    load();
  } catch (e: any) {
    showToast(e?.response?.data?.message || e?.message || "加锁失败", "err");
  } finally {
    ctxLockSubmitting.value = false;
  }
}
async function releaseCtxLock(lock: LocationLockRecord) {
  const ok = await confirm({
    title: "解除业务锁",
    message: `确认解除库位 ${lock.locationCode} 的「${lock.lockTypeDesc}」锁？`,
    danger: true,
    confirmText: "解除",
  });
  if (!ok) return;
  try {
    const res = await releaseLocationLock(lock.lockId);
    showToast(res.message || "已解除", "ok");
    await loadCtxLocks();
    load();
  } catch (e: any) {
    showToast(e?.response?.data?.message || e?.message || "解除失败", "err");
  }
}
async function ctxReleaseBizLock() {
  const p = ctxMenu.value.position;
  if (!p) return;
  closeCtxMenu();
  const ok = await confirm({
    title: "解除业务锁",
    message: `确认解除库位 ${p.code} 的全部业务锁？`,
    danger: true,
    confirmText: "解除",
  });
  if (!ok) return;
  try {
    const res = await releaseLocationLocks(p.code);
    showToast(res.message || "已解除业务锁", "ok");
    load();
  } catch (e: any) {
    showToast(e?.response?.data?.message || e?.message || "解除失败", "err");
  }
}
async function ctxForceUnlock() {
  const p = ctxMenu.value.position;
  if (!p) return;
  closeCtxMenu();
  const ok = await confirm({
    title: "强制解锁",
    message: `确认强制解锁库位 ${p.code}？（${p.lockTask ? "锁定任务：" + p.lockTask : "当前未锁定"}）`,
    danger: true,
    confirmText: "解锁",
  });
  if (!ok) return;
  try {
    const res = await forceUnlockLocation(p.code);
    showToast(res.message || "解锁成功", "ok");
    load();
  } catch (e: any) {
    showToast(e?.response?.data?.message || e?.message || "解锁失败", "err");
  }
}

const taskUnloadState = ref("HAS_RACK_GOODS"); // AGV_UNLOAD 落架状态
const taskPalletCode = ref(""); // AGV_UNLOAD 托盘码（可选）

// ===== Toast =====
const toasts = ref<{ id: number; text: string; type: string }[]>([]);
let toastId = 0;
function showToast(text: string, type: "ok" | "err" | "info" = "info") {
  const id = ++toastId;
  toasts.value.push({ id, text, type });
  setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }, 3200);
}

// ===== 任务创建模式 =====
const creatingTask = ref(false);
const taskType = ref<TaskCreateRequest["taskType"]>("INBOUND");
const taskStart = ref<Position | null>(null);
const taskEnd = ref<Position | null>(null);
const taskWaypoints = ref<string[]>([]); // 多点任务点位序列（含起点）
const taskMaxHeight = ref<number | null>(null);
// 蓄单池编排优先级：留空则不传，后端默认 99（数值越小越优先）
const taskPriority = ref<number | null>(null);
const taskSubmitting = ref(false);
const taskMsg = ref({ text: "", ok: false });
const taskRobotId = ref(""); // 点对点 / 多点指定车辆（段间同车）

// 车队状态（点对点 / 多点选车下拉共用）
const agvList = ref<AgvStatus[]>([]);
const agvLoading = ref(false);

async function loadAgv() {
  try {
    agvLoading.value = true;
    agvList.value = await getAgv();
  } catch {
    agvList.value = [];
  } finally {
    agvLoading.value = false;
  }
}


function isTaskSelected(p: Position): "start" | "end" | "way" | null {
  if (p._empty) return null;
  if (taskType.value === "MULTI_POINT") {
    const idx = taskWaypoints.value.indexOf(p.code);
    if (idx === 0) return "start";
    if (idx > 0 && idx === taskWaypoints.value.length - 1) return "end";
    if (idx > 0) return "way"; // 途经点单独高亮，多点选择时可见已选网格
    return null;
  }
  if (isPrimitiveTask(taskType.value)) {
    // 原语任务只有一个目标位，按 end 高亮
    return taskEnd.value && taskEnd.value.code === p.code ? "end" : null;
  }
  if (taskStart.value && taskStart.value.code === p.code) return "start";
  if (taskEnd.value && taskEnd.value.code === p.code) return "end";
  return null;
}

/** 任务路径序号徽标：多点任务按选择顺序 1/2/3…，两点任务显示 起/终 */
function taskOrderLabel(p: Position): string | null {
  if (p._empty) return null;
  if (taskType.value === "MULTI_POINT") {
    const idx = taskWaypoints.value.indexOf(p.code);
    return idx < 0 ? null : String(idx + 1);
  }
  const role = isTaskSelected(p);
  return role === "start" ? "起" : role === "end" ? "终" : null;
}

function handleCellClick(p: Position) {
  if (!creatingTask.value) {
    editingMode.value = false;
    eMsg.value = { text: "", ok: false };
    selected.value = p;
    return;
  }
  if (p._empty) return;

  // 多点任务（S4）：依次点击追加点位；点击已选点=从该点截断（起点不可移除）
  if (taskType.value === "MULTI_POINT") {
    const idx = taskWaypoints.value.indexOf(p.code);
    if (idx > 0) {
      taskWaypoints.value = taskWaypoints.value.slice(0, idx);
    } else if (idx === -1) {
      taskWaypoints.value.push(p.code);
    }
    const n = taskWaypoints.value.length;
    taskMsg.value = {
      text: n < 2
        ? `已选起点: ${taskWaypoints.value[0]}，继续点击追加途经点`
        : `已选 ${n} 点: ${taskWaypoints.value.join(" → ")}，可提交`,
      ok: true,
    };
    return;
  }

  // 点击已被选中的 -> 取消选中
  if (taskStart.value?.code === p.code) {
    taskStart.value = null;
    taskEnd.value = null; // 重置终点
    taskMsg.value = { text: "", ok: false };
    return;
  }
  // 原语任务：只有目标位，点击即改选
  if (isPrimitiveTask(taskType.value)) {
    if (taskEnd.value?.code === p.code) {
      taskEnd.value = null;
      taskMsg.value = { text: "已取消目标位，请点击选择目标库位", ok: false };
      return;
    }
    taskEnd.value = p;
    taskMsg.value = {
      text: taskRobotId.value
        ? `已选目标位: ${p.code}，可提交`
        : `已选目标位: ${p.code}，请选择车辆后提交`,
      ok: true,
    };
    return;
  }
  if (taskEnd.value?.code === p.code) {
    taskEnd.value = null;
    taskMsg.value = taskType.value === "OUTBOUND"
      ? { text: "已取消目标位置，可提交（不选则自动分配）", ok: true }
      : { text: "", ok: false };
    return;
  }

  // 选择起点
  if (!taskStart.value) {
    taskStart.value = p;
    // 如果是入库到此模式（终点已预选），保留终点
    if (taskEnd.value) {
      taskMsg.value = { text: `已选: ${p.code} → ${taskEnd.value.code}，可提交`, ok: true };
    } else if (taskType.value === "OUTBOUND") {
      // 出库：目标位置可选，不选则系统自动分配
      taskMsg.value = {
        text: `已选起点: ${p.code}，可提交（点击目标库位可指定目标位置，不选则自动分配）`,
        ok: true,
      };
    } else {
      taskMsg.value = { text: `已选起点: ${p.code}，请点击终点`, ok: true };
    }
    return;
  }

  // 选择终点
  if (!taskEnd.value) {
    if (p.code === taskStart.value.code) {
      taskMsg.value = { text: "起点和终点不能相同", ok: false };
      return;
    }
    taskEnd.value = p;
    taskMsg.value = taskType.value === "P2P"
      ? { text: `已选: ${taskStart.value.code} → ${p.code}，请选择指定车辆后提交`, ok: true }
      : { text: `已选: ${taskStart.value.code} → ${p.code}，可提交`, ok: true };
    return;
  }
}

function resetTaskForm(clearMsg = false) {
  taskStart.value = null;
  taskEnd.value = null;
  taskWaypoints.value = [];
  taskMaxHeight.value = null;
  taskPriority.value = null;
  taskRobotId.value = "";
  taskUnloadState.value = "HAS_RACK_GOODS";
  taskPalletCode.value = "";
  if (clearMsg) taskMsg.value = { text: "", ok: false };
}

function enableCreateMode() {
  creatingTask.value = true;
  resetTaskForm(true);
}

function cancelCreateMode() {
  creatingTask.value = false;
  resetTaskForm(true);
}

// ===== 全局键盘：Esc 退出任务创建 / 关闭右键菜单 =====
function onKeydown(e: KeyboardEvent) {
  if (e.key !== "Escape") return;
  if (taskSubmitting.value) return; // 提交中不打断，避免误退出
  if (creatingTask.value) {
    cancelCreateMode();
    return;
  }
  if (ctxMenu.value.show) {
    closeCtxMenu();
  }
}

function onTaskTypeChange() {
  resetTaskForm(true);
}

async function submitTask() {
  // 原语任务：无起点语义，只要求目标位 + 车辆
  if (isPrimitiveTask(taskType.value)) {
    if (!taskEnd.value) {
      taskMsg.value = { text: "请先点击选择目标库位", ok: false };
      return;
    }
    if (!taskRobotId.value) {
      taskMsg.value = { text: "请选择指定车辆（原语任务必须指定车辆）", ok: false };
      return;
    }
    taskSubmitting.value = true;
    taskMsg.value = { text: "正在创建任务...", ok: true };
    try {
      const req: TaskCreateRequest = {
        taskType: taskType.value,
        fromCode: taskEnd.value.code, // 原语任务无起点，fromCode 占位传目标位（后端不校验）
        toCode: taskEnd.value.code,
        robotId: taskRobotId.value,
      };
      if (taskType.value === "AGV_UNLOAD") {
        req.unloadState = taskUnloadState.value;
        const pallet = taskPalletCode.value.trim();
        if (pallet) req.palletCode = pallet;
      }
      const res = await createTask(req);
      if (res.success) {
        taskMsg.value = { text: res.message || "任务已下发", ok: true };
        load();
        loadAgv();
      } else {
        taskMsg.value = { text: res.message || "创建失败", ok: false };
      }
    } catch (e: any) {
      taskMsg.value = { text: e?.message || "创建失败", ok: false };
    } finally {
      taskSubmitting.value = false;
    }
    return;
  }
  if (!taskStart.value) {
    taskMsg.value = { text: "请先选择起点", ok: false };
    return;
  }
  if ((taskType.value === "INBOUND" || taskType.value === "MOVE" || taskType.value === "P2P") && !taskEnd.value) {
    taskMsg.value = { text: "请选择目标库位", ok: false };
    return;
  }
  if (taskType.value === "MULTI_POINT" && taskWaypoints.value.length < 2) {
    taskMsg.value = { text: "多点任务至少需要 2 个位置点", ok: false };
    return;
  }
  if ((taskType.value === "P2P" || taskType.value === "MULTI_POINT") && !taskRobotId.value) {
    taskMsg.value = { text: "请选择指定车辆", ok: false };
    return;
  }
  taskSubmitting.value = true;
  taskMsg.value = { text: "正在创建任务...", ok: true };
  try {
    const req: TaskCreateRequest = {
      taskType: taskType.value,
      fromCode: taskStart.value.code,
    };
    if (taskType.value === "MULTI_POINT") {
      req.waypoints = taskWaypoints.value.slice(1); // fromCode 已含起点
    } else if (taskEnd.value) {
      req.toCode = taskEnd.value.code;
    }
    if (taskMaxHeight.value != null) req.maxHeight = taskMaxHeight.value;
    // 优先级仅入库/出库入池生效：留空不传，由后端按默认 99 处理
    if (typeof taskPriority.value === "number") req.priority = taskPriority.value;
    if (taskType.value === "P2P" || taskType.value === "MULTI_POINT") {
      req.robotId = taskRobotId.value; // 多点：段间同车（RCS 每段按 robotId 派发）
    }

    const res = await createTask(req);
    if (res.success) {
      const pooled = res.message && /蓄单池/.test(res.message);
      taskMsg.value = {
        text: `任务创建成功: ${res.taskNo || ""}${pooled ? "（已入蓄单池，等待编排）" : ""}`,
        ok: true,
      };
      resetTaskForm();
      load(); // 刷新库位
      loadPool(); // 刷新蓄单池角标（入库/出库会入池）
    } else {
      taskMsg.value = { text: res.message || "创建失败", ok: false };
    }
  } catch (e: any) {
    taskMsg.value = { text: e?.response?.data?.message || e?.message || "请求失败", ok: false };
  } finally {
    taskSubmitting.value = false;
  }
}

// v-model:open 桥接
const drawerOpen = computed({
  get: () => selected.value !== null,
  set: (v) => { if (!v) selected.value = null; },
});
let timer: number | undefined;

const selectedZone = ref("");

// 非存储区边框配色（存储区不动）
const ZONE_BORDER: Record<string, string> = {
  INBOUND_BUFFER: "var(--success)",
  OUTBOUND_BUFFER: "var(--warning)",
  OUTBOUND_RACK_BUFFER: "var(--info)",
  DOCK: "var(--accent)",
  ABNORMAL_AREA: "var(--danger)", // 异常区：danger 红，警示语义与其他库区区分
};
const ZONE_BORDER_COLORS = ["var(--success)", "var(--warning)", "var(--info)", "var(--accent)", "#ec4899", "#14b8a6"];
function zoneBorder(p: Position): string | undefined {
  if (p._empty || !p.zone || p.zone === "STORAGE") return undefined;
  if (ZONE_BORDER[p.zone]) return ZONE_BORDER[p.zone];
  // 动态区域用 hash 取色
  let hash = 0;
  for (let i = 0; i < p.zone.length; i++) hash = (hash * 31 + p.zone.charCodeAt(i)) | 0;
  return ZONE_BORDER_COLORS[Math.abs(hash) % ZONE_BORDER_COLORS.length];
}
/** 区域色条颜色通过变量传给 CSS，使左侧色条与同色微光共用一份色值 */
function cellStyle(p: Position): CSSProperties {
  const c = zoneBorder(p);
  return c ? ({ borderColor: c, "--zone-color": c } as CSSProperties) : {};
}

function zoneText(zone?: string): string {
  if (!zone) return "";
  const opt = ZONE_OPTIONS.find((z) => z.code === zone);
  return opt ? opt.label : zone;
}

const stateOrder: Position["state"][] = [
  "FREE",
  "HAS_RACK",
  "HAS_RACK_GOODS",
  "LOCKED",
];

// 状态突变脉冲：只对比真实数据的前后状态，首次加载/演示数据不闪
const changedCodes = ref<Set<string>>(new Set());
let prevStates = new Map<string, Position["state"]>();
let changeTimer: number | undefined;
function trackStateChanges(data: Position[]) {
  if (prevStates.size === 0) {
    prevStates = new Map(data.map((p) => [p.code, p.state]));
    return;
  }
  const changed = new Set<string>();
  for (const p of data) {
    if (prevStates.has(p.code) && prevStates.get(p.code) !== p.state) changed.add(p.code);
  }
  prevStates = new Map(data.map((p) => [p.code, p.state]));
  if (!changed.size) return;
  changedCodes.value = changed;
  if (changeTimer) window.clearTimeout(changeTimer);
  changeTimer = window.setTimeout(() => { changedCodes.value = new Set(); }, 800);
}

async function load() {
  loading.value = true;
  try {
    const data = await getPositions();
    positions.value = data;
    trackStateChanges(data);
    usingMock.value = false;
  } catch {
    positions.value = genMock();
    usingMock.value = true;
  } finally {
    loading.value = false;
  }
}

// ===== 派生数据 =====
// 仅按层过滤（层是"楼层"概念，仍做排除式过滤）
const layerFilteredPositions = computed(() => {
  return positions.value.filter((p) => {
    if (p.level != null && p.level !== layer.value) return false;
    return true;
  });
});

// 区域 + 搜索命中集合（高亮模式：不排除数据，只标记命中）
const matchCodes = computed<Set<string> | null>(() => {
  const kw = search.value.trim().toUpperCase();
  if (!selectedZone.value && !kw) return null;
  const set = new Set<string>();
  for (const p of layerFilteredPositions.value) {
    if (selectedZone.value && p.zone !== selectedZone.value) continue;
    if (kw && !p.code.toUpperCase().includes(kw) && !(p.trayCode ?? "").toUpperCase().includes(kw)) continue;
    set.add(p.code);
  }
  return set;
});

// 当前视图中可见的高亮库位数
const crossVisibleCount = computed(() => {
  const codes = crossCodes.value;
  if (codes.size === 0) return 0;
  const visible = new Set(layerFilteredPositions.value.map((p) => p.code));
  let n = 0;
  for (const c of codes) if (visible.has(c)) n++;
  return n;
});

// 当前视图是否还有未显示的高亮库位（在其他层级或区域）
const crossHasRemainder = computed(() => crossTotalInGrid.value > crossVisibleCount.value);

const layers = computed(() => {
  const s = new Set(positions.value.map((p) => p.level).filter((v) => v != null) as number[]);
  return [...s].sort((a, b) => a - b);
});

const zoneCounts = computed(() => {
  const map: Record<string, number> = {};
  for (const z of ZONES.value) map[z.code] = 0;
  for (const p of positions.value) {
    if (map[p.zone] != null) map[p.zone]++;
  }
  map[""] = positions.value.length;
  return map;
});

// 统计口径 = 全部库位（跨所有层），层级切换只影响网格渲染，不改统计数字
const stats = computed(() => {
  const c: Record<string, number> = { total: 0 };
  for (const s of stateOrder) c[s] = 0;
  for (const p of positions.value) {
    c.total++;
    if (c[p.state] != null) c[p.state]++;
  }
  return c;
});

const aisles = computed(() => {
  const s = new Set(
    layerFilteredPositions.value.map((p) => p.aisle).filter(Boolean) as string[]
  );
  return [...s].sort();
});

// 每个巷道的渲染矩阵：有坐标的按排/列；无坐标的按编码顺序平铺
const aisleLayouts = computed(() => {
  const out: Record<
    string,
    {
      hasCoords: boolean;
      maxRow: number;
      maxCol: number;
      cells: Position[];
    }
  > = {};
  for (const a of aisles.value) {
    const list = layerFilteredPositions.value.filter((p) => p.aisle === a);
    const withCoord = list.filter(
      (p) => p.row != null && p.col != null && p.row > 0 && p.col > 0
    );
    if (withCoord.length === 0) {
      out[a] = {
        hasCoords: false,
        maxRow: 1,
        maxCol: list.length,
        cells: [...list].sort((x, y) => x.code.localeCompare(y.code)),
      };
    } else {
      const maxRow = Math.max(1, ...withCoord.map((p) => p.row!));
      const maxCol = Math.max(1, ...withCoord.map((p) => p.col!));
      const map = new Map(withCoord.map((p) => [`${p.row}-${p.col}`, p]));
      const cells: Position[] = [];
      for (let r = 1; r <= maxRow; r++) {
        for (let c = 1; c <= maxCol; c++) {
          cells.push(
            map.get(`${r}-${c}`) ??
              ({ _empty: true, aisle: a, row: r, col: c } as any)
          );
        }
      }
      out[a] = { hasCoords: true, maxRow, maxCol, cells };
    }
  }
  return out;
});

// ===== 统一网格布局（真实工厂：排→巷道→排 连续排列，列头只在最上方）=====
const globalMaxCol = computed(() => {
  let m = 1;
  for (const a of aisles.value) {
    const layout = aisleLayouts.value[a];
    if (layout?.hasCoords && layout.maxCol > m) m = layout.maxCol;
  }
  return m;
});

interface GridRow {
  type: "row" | "sep";
  aisle: string;
  row?: number;
  cells?: Position[];
}

const gridRows = computed((): GridRow[] => {
  const rows: GridRow[] = [];
  for (const a of aisles.value) {
    const layout = aisleLayouts.value[a];
    if (!layout?.hasCoords) continue;
    for (let r = 1; r <= layout.maxRow; r++) {
      const cells: Position[] = [];
      for (let c = 1; c <= globalMaxCol.value; c++) {
        if (c > layout.maxCol) {
          cells.push({ _empty: true } as Position);
        } else {
          const idx = (r - 1) * layout.maxCol + (c - 1);
          cells.push(layout.cells[idx] as Position);
        }
      }
      rows.push({ type: "row", aisle: a, row: r, cells });
      // 巷道分隔标记固定显示在每个巷道第 1 排之后：
      // 即使该巷道只有 1 排（如 04 巷道仅有排 1），也要显示"XX · 巷道"，避免巷道标识消失
      if (r === 1) {
        rows.push({ type: "sep", aisle: a });
        // 单排巷道在巷道标记下方补一个空"排 2"：
        // 与多排巷道"排 1(空) → 巷道标记 → 排 2"的展示形态对称，排号仍然连续可见
        if (layout.maxRow === 1) {
          const blank: Position[] = [];
          for (let c = 1; c <= globalMaxCol.value; c++) {
            blank.push({ _empty: true } as Position);
          }
          rows.push({ type: "row", aisle: a, row: 2, cells: blank });
        }
      }
    }
  }
  return rows;
});

// 无坐标的平铺巷道
const flatAisles = computed(() =>
  aisles.value.filter((a) => !aisleLayouts.value[a]?.hasCoords)
);

function toggleAuto() {
  autoRefresh.value = !autoRefresh.value;
  if (autoRefresh.value) startTimer();
  else stopTimer();
}
function startTimer() {
  stopTimer();
  timer = window.setInterval(() => {
    load();
    loadPool();
  }, 4000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
}

onMounted(() => {
  loadZoneTypes();
  load();
  loadPool();
  loadAgv();
  if (autoRefresh.value) startTimer();
  document.addEventListener("keydown", onKeydown);
});
onBeforeUnmount(() => {
  stopTimer();
  if (changeTimer) window.clearTimeout(changeTimer);
  if (resizeRaf) cancelAnimationFrame(resizeRaf);
  closeCtxSubmenu();
  document.removeEventListener("keydown", onKeydown);
});

// ===== 演示数据回退（精简版，避免密密麻麻） =====
function genMock(): Position[] {
  const out: Position[] = [];

  // 只生成少量巷道，每巷道少量列，展示布局即可
  const aisleList = ["A01", "A02"];
  const pickState = (): Position["state"] => {
    const r = Math.random();
    if (r < 0.5) return "FREE";
    if (r < 0.75) return "HAS_RACK_GOODS";
    if (r < 0.88) return "HAS_RACK";
    return "LOCKED";
  };
  function pickZone(aisle: string, col: number): { zone: Position["zone"]; zoneDesc: string } {
    if (aisle === "A02" && col >= 9) {
      return { zone: "DOCK", zoneDesc: "接驳区" };
    }
    return { zone: "STORAGE", zoneDesc: "存储区" };
  }
  for (const a of aisleList) {
    for (let r = 1; r <= 2; r++) {
      const cols = 10;
      for (let c = 1; c <= cols; c++) {
        for (let l = 1; l <= 2; l++) {
          const st = pickState();
          const z = pickZone(a, c);
          out.push({
            code: `${a}-R${r}-C${String(c).padStart(2, "0")}-L${l}`,
            zone: z.zone,
            zoneDesc: z.zoneDesc,
            aisle: a,
            row: r,
            col: c,
            level: l,
            state: st,
            status: st,
            statusText: POSITION_STATE_TEXT[st],
            locked: st === "LOCKED",
            lockTask:
              st === "LOCKED"
                ? `T${1000 + Math.floor(Math.random() * 8999)}`
                : null,
            trayCode:
              st === "HAS_RACK_GOODS"
                ? `P${5000 + Math.floor(Math.random() * 4999)}`
                : null,
            preLockState: null,
            businessLock: null,
          });
        }
      }
    }
  }

  // 缓存/接驳区（少量即可）
  const buffers: { zone: Position["zone"]; zoneDesc: string; prefix: string; count: number }[] = [
    { zone: "INBOUND_BUFFER", zoneDesc: "入库缓存区", prefix: "IB", count: 3 },
    { zone: "OUTBOUND_BUFFER", zoneDesc: "出库缓存区", prefix: "OB", count: 3 },
    { zone: "OUTBOUND_RACK_BUFFER", zoneDesc: "出库空架缓存区", prefix: "ORB", count: 2 },
    { zone: "DOCK", zoneDesc: "接驳区", prefix: "DK", count: 2 },
  ];
  for (const b of buffers) {
    for (let i = 1; i <= b.count; i++) {
      const r = Math.random();
      const st: Position["state"] =
        r < 0.6 ? "FREE" : r < 0.85 ? "HAS_RACK_GOODS" : "LOCKED";
      out.push({
        code: `${b.prefix}-${String(i).padStart(2, "0")}`,
        zone: b.zone,
        zoneDesc: b.zoneDesc,
        aisle: b.prefix,
        state: st,
        status: st,
        statusText: POSITION_STATE_TEXT[st],
        locked: st === "LOCKED",
        lockTask:
          st === "LOCKED"
            ? `T${1000 + Math.floor(Math.random() * 8999)}`
            : null,
        trayCode:
          st === "HAS_RACK_GOODS"
            ? `P${5000 + Math.floor(Math.random() * 4999)}`
            : null,
        preLockState: null,
        businessLock: null,
      });
    }
  }

  return out;
}
</script>

<template>
  <div class="grid-view" :class="{ scaling: resizing }" :style="gridViewStyle">
    <!-- 工具栏 -->
    <div class="toolbar">
      <div class="stats">
        <div class="stat">
          <span class="stat-n">{{ stats.total }}</span
          ><span class="stat-l">总库位</span>
        </div>
        <div
          v-for="s in stateOrder"
          :key="s"
          class="stat"
          :class="s"
        >
          <span class="stat-n">{{ stats[s] ?? 0 }}</span>
          <span class="stat-l">{{ POSITION_STATE_TEXT[s] }}</span>
        </div>
      </div>

      <div class="tools">
        <div class="search">
          <Search :size="15" />
          <input
            class="input"
            v-model="search"
            placeholder="搜索库位编码 / 托盘码"
          />
        </div>

        <div class="layer-seg">
          <Layers3 :size="15" class="seg-ico" />
          <button
            v-for="l in layers.length ? layers : [1, 2, 3, 4]"
            :key="l"
            class="seg-btn"
            :class="{ on: layer === l }"
            @click="layer = l"
          >
            {{ l }} 层
          </button>
        </div>

        <button
          class="btn"
          :class="{ 'btn-primary': autoRefresh }"
          @click="toggleAuto"
        >
          <CircleDot :size="15" /> 自动刷新
        </button>
        <button class="btn btn-primary" :disabled="loading" @click="load">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <button
          class="btn task-create-btn"
          :class="{ on: creatingTask }"
          :disabled="usingMock"
          :title="usingMock ? '演示数据下不可创建任务' : ''"
          @click="creatingTask ? cancelCreateMode() : enableCreateMode()"
        >
          <Plus :size="15" /> {{ creatingTask ? "退出创建" : "创建任务" }}
        </button>
      </div>
    </div>

    <!-- 任务创建面板 -->
    <div v-if="creatingTask" class="task-panel">
      <div class="task-panel-row">
        <label>任务类型</label>
        <select v-model="taskType" @change="onTaskTypeChange" class="task-type-select">
          <option value="INBOUND">入库</option>
          <option value="OUTBOUND">出库</option>
          <option value="MOVE">移库</option>
          <option value="P2P">点对点搬运</option>
          <option value="MULTI_POINT">多点搬运</option>
          <option value="AGV_MOVE">移动</option>
          <option value="AGV_LOAD">取货</option>
          <option value="AGV_UNLOAD">卸货</option>
        </select>

        <template v-if="taskType === 'INBOUND' || taskType === 'OUTBOUND'">
          <label>优先级</label>
          <input
            type="number"
            v-model.number="taskPriority"
            class="task-height-input"
            placeholder="可选"
            min="0"
            title="数值越小越优先，不填默认 99"
          />
        </template>

        <template v-if="taskType !== 'OUTBOUND' && taskType !== 'P2P' && taskType !== 'MULTI_POINT' && !isPrimitiveTask(taskType)">
          <label>限高 (mm)</label>
          <input
            type="number"
            v-model.number="taskMaxHeight"
            class="task-height-input"
            placeholder="可选"
            min="0"
          />
        </template>
        <template v-else-if="taskType === 'OUTBOUND'">
          <span class="task-hint">目标位置可选，不选则自动分配</span>
        </template>
        <!-- 车辆原语任务：目标位（点击网格可改选）+ 车辆必选；UNLOAD 附落架状态/托盘码 -->
        <template v-else-if="isPrimitiveTask(taskType)">
          <span class="task-hint">
            {{ taskType === 'AGV_MOVE' ? "空车移动，不动库位账" : taskType === 'AGV_LOAD' ? "目标位须有货，取货后账目转出" : "目标位须空闲，卸货后按落架状态记账" }}
            · 点击网格可改选目标位
          </span>
          <label>指定车辆</label>
          <select v-model="taskRobotId" class="task-type-select" :disabled="agvLoading">
            <option value="" disabled>请选择车辆</option>
            <option v-for="a in agvList" :key="a.agvId" :value="a.agvId" :disabled="a.busy">
              {{ a.agvId }}（{{ a.type }}）{{ a.busy ? "· 忙碌" : "" }}
            </option>
          </select>
          <template v-if="taskType === 'AGV_UNLOAD'">
            <label>落架状态</label>
            <select v-model="taskUnloadState" class="task-type-select">
              <option value="HAS_RACK_GOODS">带货卸放（空架有货）</option>
              <option value="HAS_RACK">空架卸放（有空架无货）</option>
            </select>
            <input
              v-if="taskUnloadState === 'HAS_RACK_GOODS'"
              v-model="taskPalletCode"
              class="task-pallet-input"
              placeholder="托盘码（可选）"
            />
          </template>
        </template>
        <template v-else-if="taskType === 'P2P'">
          <label>指定车辆</label>
          <select v-model="taskRobotId" class="task-type-select" :disabled="agvLoading">
            <option value="" disabled>请选择车辆</option>
            <option v-for="a in agvList" :key="a.agvId" :value="a.agvId" :disabled="a.busy">
              {{ a.agvId }}（{{ a.type }}）{{ a.busy ? "· 忙碌" : "" }}
            </option>
          </select>
        </template>
        <template v-else-if="taskType === 'MULTI_POINT'">
          <label>指定车辆</label>
          <select v-model="taskRobotId" class="task-type-select" :disabled="agvLoading">
            <option value="" disabled>请选择车辆</option>
            <option v-for="a in agvList" :key="a.agvId" :value="a.agvId" :disabled="a.busy">
              {{ a.agvId }}（{{ a.type }}）{{ a.busy ? "· 忙碌" : "" }}
            </option>
          </select>
        </template>

        <template v-if="taskStart">
          <span class="task-tag start">
            <i class="task-tag-dot s"></i>起点: {{ taskStart.code }}
          </span>
        </template>
        <template v-if="taskType === 'MULTI_POINT' && taskWaypoints.length >= 2">
          <span class="task-tag end">
            <i class="task-tag-dot e"></i>共 {{ taskWaypoints.length }} 点 · 终点: {{ taskWaypoints[taskWaypoints.length - 1] }}
          </span>
        </template>
        <template v-if="taskEnd">
          <span class="task-tag end">
            <i class="task-tag-dot e"></i>{{ isPrimitiveTask(taskType) ? "目标位" : "终点" }}: {{ taskEnd.code }}
          </span>
        </template>

        <span class="task-spacer"></span>

        <button class="btn task-submit-btn" :disabled="taskSubmitting" @click="submitTask">
          <Send :size="14" /> 提交
        </button>
        <button class="btn task-cancel-btn" @click="cancelCreateMode">
          <X :size="14" /> 取消
        </button>
      </div>
      <div v-if="taskMsg.text" class="task-msg" :class="{ ok: taskMsg.ok }">
        {{ taskMsg.text }}
      </div>
    </div>

    <!-- 区域筛选 -->
    <div class="zone-tabs">
      <button
        v-for="z in ZONES"
        :key="z.code"
        class="tab"
        :class="{ on: selectedZone === z.code }"
        @click="selectedZone = z.code"
      >
        <LayoutGrid :size="14" />
        <span>{{ z.label }}</span>
        <span class="tab-count">{{ zoneCounts[z.code] ?? 0 }}</span>
      </button>
    </div>

    <!-- 跨页高亮通知条 -->
    <div v-if="crossTaskNo" class="cross-banner">
      <span>关联任务 {{ crossTaskNo }} &middot; 高亮 {{ crossVisibleCount }}/{{ crossTotalInGrid }} 个库位<span v-if="crossHasRemainder"> (其余在其他层级或区域)</span></span>
      <button class="cross-clear" @click="crossHL?.clear()">清除</button>
    </div>

    <!-- 蓄单池待编排提示条 -->
    <div v-if="activePoolOrders.length > 0" class="pool-banner">
      <span class="pool-banner-dot"></span>
      <span class="pool-banner-text">
        蓄单池待编排 <b>{{ activePoolOrders.length }}</b> 条
        <span class="pool-banner-sub">
          入库 {{ poolSummary.inbound }} · 出库 {{ poolSummary.outbound }} · 涉及 {{ poolSummary.positions }} 个库位
        </span>
      </span>
      <button class="pool-banner-btn" @click="poolDrawerOpen = true">查看订单</button>
    </div>

    <div v-if="usingMock" class="mock-tip">
      ⚠ 后端未连接，当前展示<strong>演示数据</strong>，仅供界面设计预览。
    </div>

    <!-- 图例 -->
    <div class="legend">
      <span v-for="s in stateOrder" :key="s" class="lg">
        <i class="sw" :class="s" />
        {{ POSITION_STATE_TEXT[s] }}
      </span>
      <span class="lg">
        <i class="sw biz-lock-sample" />
        业务锁（质检扣留 / 人工挂起 / 隔离）
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample inbound" />
        入库缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample outbound" />
        出库缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample orb" />
        出库空架缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample dock" />
        接驳区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample abnormal" />
        异常区
      </span>
      <span class="lg">
        <i class="sw pool-dot-sample" />
        蓄单池待编排：橙=待出 · 绿=待入（数字为订单数）
      </span>
    </div>

    <!-- 统一网格 - 真实工厂布局：列头只标一次，所有巷道排穿插排列 -->
    <div class="aisles">
      <!-- 有坐标的统一矩阵 -->
      <div
        v-if="gridRows.length > 0"
        class="matrix unified"
        :style="{
          gridTemplateColumns: `var(--row-header-width) repeat(${globalMaxCol}, var(--cell-size))`,
        }"
      >
        <!-- 列头（仅顶部一行） -->
        <div class="corner"></div>
        <div
          v-for="c in globalMaxCol"
          :key="'h' + c"
          class="col-h"
          :class="{ major: c % 5 === 0 }"
        >
          {{ c % 5 === 0 ? c : "" }}
        </div>

        <!-- 行数据（排 → 巷道分隔 → 排 → ...） -->
        <template v-for="(gr, gi) in gridRows" :key="gi">
          <template v-if="gr.type === 'sep'">
            <div class="aisle-sep">
              <span class="aisle-sep-line"></span>
              <span class="aisle-sep-text">{{ gr.aisle }} · 巷道</span>
              <span class="aisle-sep-line"></span>
            </div>
          </template>
          <template v-else>
            <div class="row-h">
              <span class="row-num">排{{ gr.row }}</span>
              <span class="row-aisle-tag">{{ gr.aisle }}</span>
            </div>
            <div
              v-for="(cell, ci) in gr.cells!"
              :key="ci"
              class="cell"
              :class="[
                cell._empty ? 'blank' : cell.state,
                !creatingTask && selected && selected.code === cell.code ? 'sel' : '',
                ctxMenu.show && ctxMenu.position?.code === cell.code ? 'ctx-sel' : '',
                zoneBorder(cell) ? 'zone-bd' : '',
                isTaskSelected(cell) === 'start' ? 'task-start' : '',
                isTaskSelected(cell) === 'end' ? 'task-end' : '',
                isTaskSelected(cell) === 'way' ? 'task-way' : '',
                crossCodes.has(cell.code) ? 'cross-hl' : '',
                crossStartCode === cell.code ? 'cross-start' : '',
                crossEndCode === cell.code ? 'cross-end' : '',
                changedCodes.has(cell.code) ? 'changed' : '',
                cell.businessLock ? 'biz-locked' : '',
                matchCodes && matchCodes.has(cell.code) ? 'hl' : '',
                matchCodes && !matchCodes.has(cell.code) ? 'dim' : '',
              ]"
              :style="cellStyle(cell)"
              :title="cellTitle(cell)"
              @click="!cell._empty && handleCellClick(cell)"
              @contextmenu.prevent="!cell._empty && onCellContextMenu($event, cell)"
            >
              <span
                v-if="taskOrderLabel(cell)"
                class="path-no"
                :class="isTaskSelected(cell) || ''"
              >{{ taskOrderLabel(cell) }}</span>
              <span v-if="cell.businessLock" class="biz-lock-veil" />
              <span
                v-if="cell.businessLock"
                class="biz-lock-mark"
                :title="'业务锁：' + cell.businessLock + '（禁止新任务占用）'"
              />
              <span
                v-if="poolMark(cell)"
                class="pool-badge"
                :class="poolMark(cell)!.cls"
              >{{ poolMark(cell)!.count }}</span>
            </div>
          </template>
        </template>
        <!-- 右下角拖拽手柄：调整格子尺寸，双击复位 -->
        <div
          class="grid-resizer"
          :class="{ on: resizing }"
          title="拖动缩放网格 · 双击复位到 24px"
          @pointerdown.prevent.stop="onGridResizeDown"
          @pointermove="onGridResizeMove"
          @pointerup="onGridResizeUp"
          @pointercancel="onGridResizeUp"
          @dblclick.stop="resetGridSize"
        >
          <span v-if="resizing" class="grid-size-tip">{{ cellSizeLabel }}</span>
        </div>
      </div>

      <!-- 无坐标的平铺区（缓存/接驳位） -->
      <div v-if="flatAisles.length > 0" class="flat-section">
        <div
          v-for="a in flatAisles"
          :key="a"
          class="flat-card"
        >
          <div class="flat-card-head">
            <Boxes :size="13" />
            <span class="flat-aisle-code">{{ a }}</span>
            <span class="flat-aisle-label">{{ zoneText(aisleLayouts[a]?.cells[0]?.zone) }}</span>
          </div>
          <div class="matrix flat">
            <div
              v-for="(p, idx) in aisleLayouts[a]?.cells"
              :key="idx"
              class="cell chip"
              :class="[
                p.state,
                !creatingTask && selected?.code === p.code ? 'sel' : '',
                ctxMenu.show && ctxMenu.position?.code === p.code ? 'ctx-sel' : '',
                isTaskSelected(p) === 'start' ? 'task-start' : '',
                isTaskSelected(p) === 'end' ? 'task-end' : '',
                isTaskSelected(p) === 'way' ? 'task-way' : '',
                crossCodes.has(p.code) ? 'cross-hl' : '',
                crossStartCode === p.code ? 'cross-start' : '',
                crossEndCode === p.code ? 'cross-end' : '',
                changedCodes.has(p.code) ? 'changed' : '',
                p.businessLock ? 'biz-locked' : '',
                matchCodes && matchCodes.has(p.code) ? 'hl' : '',
                matchCodes && !matchCodes.has(p.code) ? 'dim' : '',
              ]"
              :style="cellStyle(p)"
              :title="cellTitle(p)"
              @click="handleCellClick(p)"
              @contextmenu.prevent="onCellContextMenu($event, p)"
            >
              <span
                v-if="taskOrderLabel(p)"
                class="path-no"
                :class="isTaskSelected(p) || ''"
              >{{ taskOrderLabel(p) }}</span>
              <CopyCode :text="p.code" class="chip-code" />
              <span class="chip-state">{{ p.statusText }}</span>
              <span v-if="p.businessLock" class="biz-lock-veil" />
              <span
                v-if="p.businessLock"
                class="biz-lock-mark"
                :title="'业务锁：' + p.businessLock + '（禁止新任务占用）'"
              />
              <span
                v-if="poolMark(p)"
                class="pool-badge"
                :class="poolMark(p)!.cls"
              >{{ poolMark(p)!.count }}</span>
            </div>
          </div>
        </div>
      </div>

      <div v-if="positions.length === 0" class="empty-state">
        暂无库位数据，请先导入库位信息
      </div>
    </div>

    <!-- 详情抽屉 -->
    <Drawer v-model:open="drawerOpen" @close="editingMode = false">
      <template #title>
        <CopyCode :text="selected?.code || ''" class="drawer-code mono">
          {{ selected?.code }}
        </CopyCode>
      </template>

      <!-- 编辑模式 -->
      <div v-if="editingMode" class="form">
        <label class="fld">
          <span>区域</span>
          <select v-model="form.zone" class="inp select">
            <option v-for="z in ZONES.filter((z) => z.code)" :key="z.code" :value="z.code">{{ z.label }}</option>
          </select>
        </label>
        <label class="fld">
          <span>巷道</span>
          <input v-model="form.aisle" class="inp" placeholder="如 A01" />
        </label>
        <div class="row3">
          <label class="fld"><span>排</span><input v-model.number="form.row" class="inp" type="number" min="1" /></label>
          <label class="fld"><span>列</span><input v-model.number="form.col" class="inp" type="number" min="1" /></label>
          <label class="fld"><span>层</span><input v-model.number="form.layer" class="inp" type="number" min="1" /></label>
        </div>
        <label class="fld">
          <span>状态</span>
          <select v-model="form.state" class="inp select">
            <option v-for="s in availableStates" :key="s" :value="s">{{ POSITION_STATE_TEXT[s] }}</option>
          </select>
        </label>
        <label class="fld">
          <span>托盘码</span>
          <input v-model="form.pallet" class="inp" placeholder="可选" />
        </label>
        <div v-if="eMsg.text" class="drawer-msg" :class="{ ok: eMsg.ok }">{{ eMsg.text }}</div>
      </div>

      <!-- 查看模式 -->
      <div v-else class="kv">
        <div>
          <label>状态</label>
          <b :class="(selected?.state || '') + '-txt'">{{ selected?.statusText }}</b>
        </div>
        <div>
          <label>区域</label>
          <b>{{ selected?.zoneDesc || "—" }}</b>
        </div>
        <div>
          <label>巷道</label>
          <b>{{ selected?.aisle || "—" }}</b>
        </div>
        <div>
          <label>排 / 列 / 层</label>
          <b>
            {{ selected?.row != null ? `排${selected.row}` : "—" }}
            {{ selected?.col != null ? `· 列${selected.col}` : "" }}
            {{ selected?.level != null ? `· ${selected.level}层` : "" }}
          </b>
        </div>
        <div>
          <label>托盘码</label>
          <b class="mono">{{ selected?.trayCode ?? "—" }}</b>
        </div>
        <div>
          <label>锁定任务</label>
          <b class="mono">{{ selected?.lockTask ?? "—" }}</b>
        </div>
        <div v-if="selected?.businessLock">
          <label>业务锁</label>
          <b class="biz-lock-text">{{ selected.businessLock }}</b>
        </div>
        <div v-if="selected?.preLockState">
          <label>锁前状态</label>
          <b class="mono">{{ POSITION_STATE_TEXT[selected.preLockState as PositionState] ?? selected.preLockState }}</b>
        </div>

        <div v-if="selectedPoolOrders.length" class="kv-pool">
          <div class="pool-block-head">
            <span class="pool-block-bar"></span>
            <span class="pool-block-title">蓄单池订单</span>
            <span class="pool-block-count">{{ selectedPoolOrders.length }}</span>
            <span class="pool-block-hint">待编排</span>
          </div>
          <div class="pool-list">
            <div
              v-for="o in selectedPoolOrders"
              :key="o.taskNo"
              class="pool-card"
              :class="poolTypeClass(o.taskType)"
            >
              <div class="pool-card-top">
                <span class="pool-type" :class="poolTypeClass(o.taskType)">
                  <i class="pool-type-dot"></i>{{ poolTypeText(o.taskType) }}
                </span>
                <span class="pool-no mono">{{ o.taskNo }}</span>
                <span class="pool-state" :class="'ps-' + (o.status || '').toLowerCase()">
                  <i class="pool-state-dot"></i>{{ ORDER_STATUS_TEXT[o.status as OrderStatus] ?? o.status }}
                </span>
              </div>
              <div class="pool-route">
                <span class="pool-code">{{ o.from ?? "—" }}</span>
                <span class="pool-arrow">→</span>
                <span class="pool-code" :class="{ auto: !o.to }">{{ o.to ?? "出池分配" }}</span>
              </div>
              <div class="pool-card-foot">
                <span class="pool-pri" :class="poolPriClass(o.priority)" title="优先级：数值越小越优先">
                  P{{ o.priority }}
                </span>
                <span v-if="o.aisle" class="pool-meta">
                  <span class="pool-meta-k">巷道</span>{{ o.aisle }}
                </span>
                <span v-if="fmtPoolTime(o.createTime)" class="pool-meta">{{ fmtPoolTime(o.createTime) }}</span>
                <button v-if="canCancelPoolOrder(o)" class="pool-cancel" @click="askCancelPoolOrder(o)">
                  取消
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <template #footer>
        <template v-if="editingMode">
          <button class="btn-mini ghost" @click="cancelEdit">取消</button>
          <button class="btn-mini primary" :disabled="eSubmitting" @click="submitEdit">
            <Check :size="14" /> 保存
          </button>
        </template>
        <template v-else>
          <button class="btn-mini ghost" @click="askUnlock" :disabled="!selected?.locked">
            <Unlock :size="14" /> 强制解锁
          </button>
          <button class="btn-mini primary" @click="openEdit">
            <Pencil :size="14" /> 编辑
          </button>
        </template>
      </template>
    </Drawer>

    <!-- 蓄单池订单抽屉 -->
    <Drawer v-model:open="poolDrawerOpen">
      <template #title>蓄单池待编排订单（{{ activePoolOrders.length }}）</template>
      <div v-if="activePoolOrders.length" class="pool-summary">
        <span class="pool-summary-item in">入库 {{ poolSummary.inbound }}</span>
        <span class="pool-summary-item out">出库 {{ poolSummary.outbound }}</span>
        <span class="pool-summary-tip">点击订单可定位到库位</span>
      </div>

      <div class="pool-list">
        <div
          v-for="o in activePoolOrders"
          :key="o.taskNo"
          class="pool-card clickable"
          :class="poolTypeClass(o.taskType)"
          @click="locatePoolOrder(o)"
        >
          <div class="pool-card-top">
            <span class="pool-type" :class="poolTypeClass(o.taskType)">
              <i class="pool-type-dot"></i>{{ poolTypeText(o.taskType) }}
            </span>
            <span class="pool-no mono">{{ o.taskNo }}</span>
            <span class="pool-state" :class="'ps-' + (o.status || '').toLowerCase()">
              <i class="pool-state-dot"></i>{{ ORDER_STATUS_TEXT[o.status as OrderStatus] ?? o.status }}
            </span>
          </div>
          <div class="pool-route">
            <span class="pool-code">{{ o.from ?? "—" }}</span>
            <span class="pool-arrow">→</span>
            <span class="pool-code" :class="{ auto: !o.to }">{{ o.to ?? "出池分配" }}</span>
          </div>
          <div class="pool-card-foot">
            <span class="pool-pri" :class="poolPriClass(o.priority)" title="优先级：数值越小越优先">
              P{{ o.priority }}
            </span>
            <span v-if="o.aisle" class="pool-meta">
              <span class="pool-meta-k">巷道</span>{{ o.aisle }}
            </span>
            <span v-if="fmtPoolTime(o.createTime)" class="pool-meta">{{ fmtPoolTime(o.createTime) }}</span>
            <button v-if="canCancelPoolOrder(o)" class="pool-cancel" @click.stop="askCancelPoolOrder(o)">
              取消
            </button>
          </div>
        </div>
        <div v-if="!activePoolOrders.length" class="pool-empty">暂无待编排订单</div>
      </div>
    </Drawer>

    <!-- 业务锁管理：锁类型 / 释放方式 / 原因 与表格管理页一致 -->
    <Modal v-model:open="ctxLockOpen" :title="`业务锁 · ${ctxLockTarget}`" :width="560" :busy="ctxLockSubmitting">
      <div class="ctx-lock-form">
        <div class="row2">
          <label class="fld">
            <span>锁类型</span>
            <select v-model="ctxLockForm.lockType" class="inp select">
              <option
                v-for="t in LOCATION_LOCK_TYPE_OPTIONS"
                :key="t.code"
                :value="t.code"
                :title="t.hint"
              >{{ t.label }}</option>
            </select>
          </label>
          <label class="fld">
            <span>释放方式</span>
            <select v-model="ctxLockForm.releaseMode" class="inp select">
              <option
                v-for="m in LOCK_RELEASE_MODE_OPTIONS"
                :key="m.code"
                :value="m.code"
              >{{ m.label }}</option>
            </select>
          </label>
        </div>
        <div class="row2">
          <label class="fld">
            <span>锁原因</span>
            <input v-model="ctxLockForm.lockReason" class="inp" placeholder="如 质检待判定 / 客户退货待处理" />
          </label>
          <label v-if="ctxLockForm.releaseMode === 'TIME'" class="fld">
            <span>释放时长（分钟）</span>
            <input v-model.number="ctxLockForm.releaseMinutes" class="inp" type="number" min="1" />
          </label>
        </div>
      </div>

      <div class="ctx-lock-list">
        <div class="ctx-lock-list-head">当前业务锁</div>
        <div v-if="ctxLockBusy" class="ctx-lock-muted">加载中…</div>
        <div v-else-if="!ctxLocks.length" class="ctx-lock-muted">该库位当前没有业务锁</div>
        <div v-for="l in ctxLocks" :key="l.lockId" class="ctx-lock-item">
          <div class="ctx-lock-item-main">
            <b>{{ l.lockTypeDesc }}</b>
            <span>{{ l.lockReason || "—" }}</span>
            <span>{{ l.releaseDesc }}</span>
          </div>
          <button class="btn-mini danger" :disabled="ctxLockSubmitting" @click="releaseCtxLock(l)">解除</button>
        </div>
      </div>

      <template #footer>
        <button class="btn-mini ghost" @click="ctxLockOpen = false">关闭</button>
        <button class="btn-mini primary" :disabled="ctxLockSubmitting" @click="submitCtxLock">
          <LockKeyhole :size="14" /> 加锁
        </button>
      </template>
    </Modal>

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

    <!-- 右键菜单：主菜单只保留 4 项，其余收进二级菜单 -->
    <div v-if="ctxMenu.show" class="ctx-backdrop" @click="closeCtxMenu" @click.right.prevent="closeCtxMenu" />
    <div
      v-if="ctxMenu.show"
      ref="ctxMenuEl"
      class="ctx-menu"
      :style="ctxMenuStyle"
      @click.stop
    >
      <div class="ctx-menu-title">{{ ctxMenu.position?.code }}</div>
      <button class="ctx-menu-item ctx-menu-copy" @click="ctxCopyCode">
        <Copy :size="14" />
        复制库位编码
      </button>
      <div class="ctx-menu-sep" />
      <div
        class="ctx-group"
        @mouseenter="openCtxSubmenu('tasks', $event)"
        @mouseleave="scheduleCtxSubmenuClose"
      >
        <button
          class="ctx-menu-item ctx-menu-parent"
          :class="{ on: ctxSubmenu === 'tasks' }"
          @click="openCtxSubmenu('tasks', $event)"
        >
          <Plus :size="15" /> 创建任务
          <ChevronRight class="ctx-chevron" :size="14" />
        </button>
      </div>
      <div
        class="ctx-group"
        @mouseenter="openCtxSubmenu('states', $event)"
        @mouseleave="scheduleCtxSubmenuClose"
      >
        <button
          class="ctx-menu-item ctx-menu-parent"
          :class="{ on: ctxSubmenu === 'states' }"
          @click="openCtxSubmenu('states', $event)"
        >
          <Pencil :size="15" /> 修改状态
          <ChevronRight class="ctx-chevron" :size="14" />
        </button>
      </div>
      <div
        class="ctx-group"
        @mouseenter="openCtxSubmenu('lock', $event)"
        @mouseleave="scheduleCtxSubmenuClose"
      >
        <button
          class="ctx-menu-item ctx-menu-parent"
          :class="{ on: ctxSubmenu === 'lock' }"
          @click="openCtxSubmenu('lock', $event)"
        >
          <LockKeyhole :size="15" /> 业务锁 / 解锁
          <ChevronRight class="ctx-chevron" :size="14" />
        </button>
      </div>
    </div>

    <!-- 二级菜单渲染在主菜单外，避免被主菜单的 overflow 裁切 -->
    <div
      v-if="ctxMenu.show && ctxSubmenu"
      ref="ctxSubmenuEl"
      class="ctx-submenu"
      :style="ctxSubmenuStyle"
      @mouseenter="cancelCtxSubmenuClose"
      @mouseleave="scheduleCtxSubmenuClose"
      @click.stop
    >
      <template v-if="ctxSubmenu === 'tasks'">
        <div v-if="ctxCreateBlocked" class="ctx-menu-hint">
          当前库位被业务锁或任务占用，禁止新建任务。可在「业务锁 / 解锁」中处理。
        </div>
        <template v-else>
          <div class="ctx-menu-section">常用任务</div>
          <button
            v-for="t in ctxQuickTasks"
            :key="t.type"
            class="ctx-menu-item ctx-task"
            :class="t.cls"
            @click="ctxQuickCreateTask(t.type)"
          >
            <span class="ctx-task-icon"><component :is="t.icon" :size="16" /></span>
            <div class="ctx-task-body">
              <span class="ctx-task-label">{{ t.label }}</span>
              <span class="ctx-task-desc">{{ t.desc }}</span>
            </div>
            <span v-if="ctxRecentRank(t.type) < 2" class="ctx-recent">常用</span>
          </button>
          <div class="ctx-menu-sep" />
          <div class="ctx-menu-section">车辆原语</div>
          <button
            v-for="t in ctxPrimitiveTasks"
            :key="t.type"
            class="ctx-menu-item ctx-task"
            :class="t.cls"
            @click="ctxQuickCreateTask(t.type)"
          >
            <span class="ctx-task-icon"><component :is="t.icon" :size="16" /></span>
            <div class="ctx-task-body">
              <span class="ctx-task-label">{{ t.label }}</span>
              <span class="ctx-task-desc">{{ t.desc }}</span>
            </div>
            <span v-if="ctxRecentRank(t.type) < 2" class="ctx-recent">常用</span>
          </button>
        </template>
      </template>

      <template v-else-if="ctxSubmenu === 'states'">
        <div class="ctx-menu-section">修改库位状态</div>
        <div v-if="ctxStates.length === 0" class="ctx-menu-hint">
          任务锁定中的库位禁止修改状态；如需冻结库位请使用「业务锁」，如需释放请「强制解锁」
        </div>
        <button
          v-for="s in ctxStates"
          :key="s"
          class="ctx-menu-item ctx-state"
          :class="s.toLowerCase()"
          @click="ctxUpdateState(s)"
        >
          <span class="ctx-state-icon" :class="s.toLowerCase()" />
          <div class="ctx-state-body">
            <span class="ctx-state-label">{{ POSITION_STATE_TEXT[s] }}</span>
            <span class="ctx-state-desc">{{ STATE_DESC[s] }}</span>
          </div>
        </button>
      </template>

      <template v-else>
        <div class="ctx-menu-section">业务锁</div>
        <button class="ctx-menu-item" @click="openCtxLockDialog">
          <LockKeyhole :size="15" /> 管理业务锁…
        </button>
        <button v-if="ctxMenu.position?.businessLock" class="ctx-menu-item" @click="ctxReleaseBizLock">
          <UnlockKeyhole :size="15" /> 解除全部业务锁
        </button>
        <template v-if="ctxMenu.position?.locked">
          <div class="ctx-menu-sep" />
          <button class="ctx-menu-item" @click="ctxForceUnlock">
            <Unlock :size="15" /> 强制解锁（任务锁）
          </button>
        </template>
      </template>
    </div>
  </div>
  <!-- Toast -->
  <div class="toasts">
    <transition-group name="toast">
      <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">{{ t.text }}</div>
    </transition-group>
  </div>
</template>

<style scoped>
.grid-view {
  --cell-size: 24px;
  --row-header-width: 34px;
  /* 库位状态语义色：淡底 + 同色描边，深浅主题各一套 */
  --st-free-bg: var(--surface-3);
  --st-free-line: var(--border-strong);
  --st-rack-bg: rgba(59, 130, 246, 0.16);
  --st-rack-line: rgba(59, 130, 246, 0.8);
  --st-goods-bg: rgba(217, 119, 6, 0.2);
  --st-goods-line: rgba(217, 119, 6, 0.85);
  --st-locked-bg: rgba(220, 38, 38, 0.17);
  --st-locked-line: rgba(220, 38, 38, 0.85);
  display: flex;
  flex-direction: column;
  gap: 16px;
  height: 100%;
}
[data-theme="dark"] .grid-view {
  --st-free-bg: #1b2438;
  --st-free-line: #3b4863;
  --st-rack-bg: rgba(59, 130, 246, 0.24);
  --st-rack-line: #60a5fa;
  --st-goods-bg: rgba(245, 158, 11, 0.22);
  --st-goods-line: #fbbf24;
  --st-locked-bg: rgba(248, 113, 113, 0.2);
  --st-locked-line: #f87171;
}

/* 工具栏 */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}
.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 80px;
  padding: 8px 10px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-sm);
}
.stat-n {
  font-size: 19px;
  font-weight: 700;
  color: var(--text);
  line-height: 1.1;
}
.stat-l {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
  text-align: center;
  white-space: nowrap;
}
.stat.FREE .stat-n {
  color: var(--text-2);
}
.stat.HAS_RACK .stat-n {
  color: #1d4ed8;
}
.stat.HAS_RACK_GOODS .stat-n {
  color: #15803d;
}
.stat.LOCKED .stat-n {
  color: #ea580c;
}

.tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.search {
  display: flex;
  align-items: center;
  gap: 6px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  padding: 0 10px;
  color: var(--text-muted);
  transition: border-color 0.15s;
}
/* 聚焦时与表格管理页一致：仅边框变主题色 */
.search:focus-within {
  border-color: var(--primary);
}
.search .input {
  border: none !important;
  box-shadow: none !important;
  outline: none !important;
  width: 180px;
}
/* 搜索框聚焦不显示聚焦环（光晕/描边），仅由外层容器显示边框色 */
.search .input:focus,
.search .input:focus-visible {
  outline: none !important;
  box-shadow: none !important;
  border: none !important;
}

.layer-seg {
  display: flex;
  align-items: center;
  gap: 2px;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  padding: 3px;
}
.seg-ico {
  color: var(--text-muted);
  margin: 0 4px 0 2px;
}
.seg-btn {
  border: none;
  background: transparent;
  padding: 5px 11px;
  border-radius: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.14s;
}
.seg-btn:hover {
  color: var(--text);
}
.seg-btn.on {
  background: var(--surface);
  color: var(--primary-600);
  box-shadow: var(--shadow-sm);
}

.spin {
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* 区域筛选 */
.zone-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.14s;
}
.tab:hover {
  border-color: var(--border-strong);
  color: var(--text);
}
.tab.on {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary-600);
}
.tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  padding: 0 5px;
  height: 18px;
  border-radius: 9px;
  background: var(--surface-3);
  font-size: 11px;
  color: var(--text-2);
}
.tab.on .tab-count {
  background: var(--primary);
  color: var(--surface);
}

.mock-tip {
  background: var(--warning-soft);
  color: var(--warning);
  border: 1px solid var(--warning);
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  font-size: 13px;
}

/* ===== 任务创建面板 ===== */
.task-create-btn.on {
  background: var(--warning-soft);
  color: var(--warning);
  border-color: var(--warning);
}
.task-panel {
  background: var(--surface);
  border: 1px solid var(--primary);
  border-radius: var(--radius);
  padding: 10px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.task-panel-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.task-panel-row label {
  font-size: 13px;
  color: var(--text-2);
  white-space: nowrap;
}
.task-type-select {
  padding: 4px 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text);
  font-size: 13px;
  cursor: pointer;
}
.task-height-input {
  width: 90px;
  padding: 4px 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text);
  font-size: 13px;
}
/* AGV卸货托盘码输入：文本比限高数字长，单独放宽 */
.task-pallet-input {
  width: 170px;
  padding: 4px 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text);
  font-size: 13px;
}
.task-hint {
  color: var(--text-muted, #999);
  font-size: 12.5px;
}
.task-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 12px;
  font-size: 12.5px;
  font-weight: 600;
}
.task-tag.start {
  background: var(--primary-soft);
  color: var(--primary-600);
  border: 1px solid var(--primary);
}
.task-tag.end {
  background: var(--success-soft);
  color: var(--success);
  border: 1px solid var(--success);
}
.task-tag-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.task-tag-dot.s {
  background: var(--primary);
}
.task-tag-dot.e {
  background: var(--success);
}
.task-spacer {
  flex: 1;
}
.task-submit-btn {
  padding: 5px 14px;
  background: var(--primary);
  color: #fff;
  border: none;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}
.task-submit-btn:hover {
  background: var(--primary-600);
}
.task-submit-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.task-cancel-btn {
  padding: 5px 14px;
  background: var(--surface-2);
  color: var(--text-2);
  border: 1px solid var(--border);
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}
.task-cancel-btn:hover {
  border-color: var(--text-2);
  color: var(--text);
}
.task-msg {
  font-size: 12.5px;
  padding: 4px 10px;
  border-radius: 6px;
  background: var(--warning-soft);
  color: var(--warning);
  border: 1px solid var(--warning);
}
.task-msg.ok {
  background: var(--success-soft);
  color: var(--success);
  border: 1px solid var(--success);
}

/* 任务模式下的 cell 标识（!important 压过 .cell.FREE 等状态类的 box-shadow） */
.cell.task-start {
  box-shadow: 0 0 0 2px var(--primary), 0 0 8px rgba(0,102,255,.35) !important;
  z-index: 2;
  position: relative;
}
.cell.task-end {
  box-shadow: 0 0 0 2px var(--success), 0 0 8px rgba(34,197,94,.35) !important;
  z-index: 2;
  position: relative;
}
.cell.task-way {
  box-shadow: 0 0 0 2px var(--warning), 0 0 6px rgba(234,179,8,.3) !important;
  z-index: 1;
  position: relative;
}
.cell.task-invalid {
  opacity: 0.35;
  cursor: not-allowed;
}
/* 任务路径序号徽标：多点按选择顺序 1/2/3…，两点任务显示 起/终 */
.path-no {
  position: absolute;
  top: -6px;
  right: -6px;
  z-index: 8;
  box-sizing: border-box;
  min-width: 14px;
  height: 14px;
  padding: 0 2px;
  border-radius: 7px;
  border: 1px solid rgba(255, 255, 255, 0.85);
  background: var(--primary);
  color: #fff;
  font-size: 9px;
  font-weight: 800;
  line-height: 12px;
  text-align: center;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.3);
  pointer-events: none;
}
.path-no.start { background: var(--primary); }
.path-no.end { background: var(--success); }
.path-no.way { background: var(--warning); color: #1f2937; }
.cell.chip .path-no { top: -7px; right: -7px; }

/* 抽屉表单 */
.drawer-code {
  font-family: var(--font-mono);
  font-size: 15px;
}
.kv {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.kv div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.kv label {
  font-size: 11px;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.5px;
}
.kv b {
  font-size: 15px;
  color: var(--text);
}
.form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.fld {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: var(--text-2);
}
.fld .inp, .fld .select {
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text);
  font-size: 14px;
  font-family: inherit;
}
.fld .inp:focus, .fld .select:focus {
  border-color: var(--primary);
  outline: none;
}
.row3 {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 10px;
}
.row2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.btn-mini.danger {
  color: var(--danger);
  border-color: var(--danger);
}
.btn-mini.danger:hover { background: var(--danger-soft); }
.ctx-lock-form { display: flex; flex-direction: column; gap: 12px; }
.ctx-lock-list {
  margin-top: 14px;
  border-top: 1px solid var(--border);
  padding-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.ctx-lock-list-head {
  font-size: 12px;
  font-weight: 700;
  color: var(--text-2);
}
.ctx-lock-muted { font-size: 12px; color: var(--text-muted); }
.ctx-lock-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 6px 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  font-size: 12px;
}
.ctx-lock-item-main { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ctx-lock-item-main b { color: var(--danger); }
.ctx-lock-item-main span { color: var(--text-muted); }
.drawer-msg {
  font-size: 13px;
  padding: 6px 10px;
  border-radius: 6px;
  background: var(--warning-soft);
  color: var(--warning);
  border: 1px solid var(--warning);
}
.drawer-msg.ok {
  background: var(--success-soft);
  color: var(--success);
  border: 1px solid var(--success);
}
.btn-mini {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
}
.btn-mini:hover { border-color: var(--text-2); color: var(--text); }
.btn-mini.primary {
  background: var(--primary);
  color: #fff;
  border-color: var(--primary);
}
.btn-mini.primary:hover { background: var(--primary-600); }
.btn-mini.ghost {
  background: transparent;
  border-color: transparent;
  color: var(--text-2);
}
.btn-mini.ghost:hover { color: var(--text); background: var(--surface-2); }
.btn-mini:disabled { opacity: 0.5; cursor: not-allowed; }

/* 图例 */
.legend {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
}
.lg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--text-2);
}
.sw {
  flex: none;
  width: 13px;
  height: 13px;
  border-radius: 4px;
  border: 1px solid transparent;
  background-repeat: no-repeat;
  background-position: center;
  background-size: contain;
}
/* 空闲：小色块（网格中空闲位无图标） */
.sw.FREE {
  background-color: var(--surface-3);
  border-color: var(--border-strong);
}
/* 业务锁图例：红底禁止符，与格子角标同款 */
.sw.biz-lock-sample {
  position: relative;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: var(--danger);
  box-shadow: 0 0 0 1px var(--danger-soft);
}
.sw.biz-lock-sample::after {
  content: "";
  position: absolute;
  top: 4px;
  left: 2px;
  width: 6px;
  height: 2px;
  border-radius: 1px;
  background: #fff;
  transform: rotate(-45deg);
}
/* 空架：蓝色空货架图标（与网格一致） */
.sw.HAS_RACK {
  width: 16px;
  height: 16px;
  border: none;
  border-radius: 0;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='14' height='14' viewBox='0 0 14 14'%3E%3Crect x='0' y='8' width='14' height='2.5' rx='0.6' fill='%233b82f6'/%3E%3Crect x='2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3Crect x='10.2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3C/svg%3E");
}
/* 有货：纸箱图标（与网格存储区一致） */
.sw.HAS_RACK_GOODS {
  width: 17px;
  height: 17px;
  border: none;
  border-radius: 0;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='20' viewBox='0 0 20 20'%3E%3Cdefs%3E%3ClinearGradient id='pgb' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23e5ad66'/%3E%3Cstop offset='55%25' stop-color='%23bd7a2e'/%3E%3Cstop offset='100%25' stop-color='%23935414'/%3E%3C/linearGradient%3E%3ClinearGradient id='pgl' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23f9e0b8'/%3E%3Cstop offset='100%25' stop-color='%23e0b273'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect x='2' y='4.8' width='16' height='13.6' rx='1.7' fill='url(%23pgb)'/%3E%3Crect x='2' y='4.8' width='16' height='2.4' rx='1.2' fill='url(%23pgl)'/%3E%3Crect x='9.25' y='4.8' width='1.5' height='13.6' fill='%23fdf1d9' opacity='0.9'/%3E%3Crect x='12.3' y='9.6' width='4.5' height='3.7' rx='0.6' fill='%23fbf6ea'/%3E%3Crect x='13' y='10.5' width='3.1' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='13' y='11.6' width='2.2' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='2.9' y='8.2' width='1.1' height='9.2' rx='0.55' fill='white' opacity='0.18'/%3E%3Crect x='2' y='17.4' width='16' height='1.2' rx='0.6' fill='%236b3c10' opacity='0.25'/%3E%3C/svg%3E");
}
/* 锁定：铜锁图标（与网格一致） */
.sw.LOCKED {
  width: 15px;
  height: 17px;
  border: none;
  border-radius: 0;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='14' viewBox='0 0 12 14'%3E%3Cdefs%3E%3ClinearGradient id='lockBody' x1='0' y1='0' x2='1' y2='0'%3E%3Cstop offset='0%25' stop-color='%23d4a373'/%3E%3Cstop offset='50%25' stop-color='%23b87333'/%3E%3Cstop offset='100%25' stop-color='%239a5a20'/%3E%3C/linearGradient%3E%3ClinearGradient id='lockShackle' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23c0c0c0'/%3E%3Cstop offset='50%25' stop-color='%23888888'/%3E%3Cstop offset='100%25' stop-color='%23666666'/%3E%3C/linearGradient%3E%3C/defs%3E%3Cpath d='M3 6.5V5a3 3 0 0 1 6 0v1.5' fill='none' stroke='url(%23lockShackle)' stroke-width='2' stroke-linecap='round'/%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='url(%23lockBody)'/%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='none' stroke='%237a3a10' stroke-width='0.4'/%3E%3Ccircle cx='6' cy='9.5' r='0.7' fill='%234a1a08'/%3E%3Cpath d='M6 10v1.5' stroke='%234a1a08' stroke-width='0.5'/%3E%3Crect x='2.2' y='6.3' width='1.5' height='5' rx='0.5' fill='white' opacity='0.15'/%3E%3C/svg%3E");
}
/* 右键菜单 */
.ctx-backdrop {
  position: fixed;
  inset: 0;
  z-index: 600;
}
.ctx-menu {
  position: fixed;
  z-index: 601;
  box-sizing: border-box;
  min-width: 170px;
  /* 视口很窄时也不超出屏幕，避免出现横向滚动条 */
  max-width: calc(100vw - 16px);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 8px;
  box-shadow: 0 8px 24px rgba(0,0,0,.14);
  padding: 4px;
  animation: ctx-in .15s ease;
  /* 窗口比菜单还矮时允许菜单自身纵向滚动，保证每一项都能看到 */
  max-height: calc(100vh - 16px);
  overflow-y: auto;
  /* 固定裁掉横向溢出，永远不出现横向滚动条 */
  overflow-x: hidden;
  overscroll-behavior: contain;
}
@keyframes ctx-in {
  from { opacity: 0; transform: scale(.94); }
  to { opacity: 1; transform: scale(1); }
}
.ctx-menu-title {
  padding: 6px 10px 4px;
  font-size: 11px;
  font-weight: 600;
  color: var(--text-2);
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ctx-menu-copy {
  color: var(--primary);
  font-weight: 500;
}
.ctx-menu-copy:hover {
  background: rgba(96, 165, 250, 0.1);
}
.ctx-menu-item {
  display: flex;
  align-items: center;
  width: 100%;
  padding: 6px 10px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: var(--text);
  font-size: 13px;
  cursor: pointer;
  gap: 8px;
}
.ctx-menu-item:hover {
  background: var(--surface-2);
}
.ctx-menu-item .sw {
  flex-shrink: 0;
}
.ctx-menu-sep {
  height: 1px;
  background: var(--border);
  margin: 4px 10px;
}

/* 二级菜单：触发器与浮层 */
.ctx-group { position: relative; }
.ctx-menu-parent { font-weight: 600; }
.ctx-menu-parent.on { background: var(--surface-2); color: var(--primary-600); }
.ctx-chevron { margin-left: auto; color: var(--text-muted); }
.ctx-submenu {
  position: fixed;
  z-index: 602;
  box-sizing: border-box;
  max-height: calc(100vh - 16px);
  overflow-y: auto;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 8px;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.18);
  padding: 4px;
  animation: ctx-in 0.12s ease;
}
.ctx-recent {
  flex: none;
  margin-left: auto;
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--primary-soft);
  color: var(--primary-600);
  font-size: 10px;
  font-weight: 700;
}

/* 右键任务创建快捷入口 & 状态修改入口 */
.ctx-menu-section {
  font-size: 10px;
  text-transform: uppercase;
  letter-spacing: 0.8px;
  color: var(--text-muted);
  padding: 6px 14px 4px;
  font-weight: 600;
}
/* 状态修改不可用时的引导提示 */
.ctx-menu-hint {
  padding: 8px 14px 10px;
  max-width: 260px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--text-muted);
}

.ctx-menu-item.ctx-task,
.ctx-menu-item.ctx-state {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 6px;
  margin: 2px 8px;
  box-sizing: border-box;
  /* 允许内容收缩换行，不撑破菜单宽度 */
  min-width: 0;
  /* 统一宽度：所有选项卡片与菜单同宽（减去左右 margin），悬停描边框不再随内容变化 */
  width: calc(100% - 16px);
  transition: background 0.15s ease, border-color 0.15s ease;
  border: 1px solid transparent;
}
.ctx-menu-item.ctx-task:hover,
.ctx-menu-item.ctx-state:hover {
  background: rgba(255, 255, 255, 0.04);
}

/* 快捷创建 hover */
.ctx-menu-item.ctx-task.out:hover {
  border-color: rgba(245, 158, 11, 0.25);
  background: rgba(245, 158, 11, 0.06);
}
.ctx-menu-item.ctx-task.in:hover {
  border-color: rgba(16, 185, 129, 0.25);
  background: rgba(16, 185, 129, 0.06);
}
.ctx-menu-item.ctx-task.move:hover {
  border-color: rgba(59, 130, 246, 0.25);
  background: rgba(59, 130, 246, 0.06);
}
.ctx-menu-item.ctx-task.p2p:hover {
  border-color: rgba(139, 92, 246, 0.25);
  background: rgba(139, 92, 246, 0.06);
}
/* 车辆原语 hover：移动=青、取货=琥珀、卸货=紫 */
.ctx-menu-item.ctx-task.prim-move:hover {
  border-color: rgba(6, 182, 212, 0.25);
  background: rgba(6, 182, 212, 0.06);
}
.ctx-menu-item.ctx-task.prim-load:hover {
  border-color: rgba(245, 158, 11, 0.25);
  background: rgba(245, 158, 11, 0.06);
}
.ctx-menu-item.ctx-task.prim-unload:hover {
  border-color: rgba(168, 85, 247, 0.25);
  background: rgba(168, 85, 247, 0.06);
}
/* 原语入口按格子状态预校验：状态不符时禁用并弱化 */
.ctx-menu-item.ctx-task:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.ctx-menu-item.ctx-task:disabled:hover {
  border-color: transparent;
  background: transparent;
}

/* 状态修改 hover */
.ctx-menu-item.ctx-state.free:hover {
  border-color: rgba(148, 163, 184, 0.25);
  background: rgba(148, 163, 184, 0.06);
}
.ctx-menu-item.ctx-state.has_rack:hover {
  border-color: rgba(59, 130, 246, 0.25);
  background: rgba(59, 130, 246, 0.06);
}
.ctx-menu-item.ctx-state.has_rack_goods:hover {
  border-color: rgba(16, 185, 129, 0.25);
  background: rgba(16, 185, 129, 0.06);
}
.ctx-menu-item.ctx-state.locked:hover {
  border-color: rgba(249, 115, 22, 0.25);
  background: rgba(249, 115, 22, 0.06);
}

.ctx-task-icon,
.ctx-state-icon {
  width: 30px;
  height: 30px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

/* 快捷创建图标 */
.ctx-task.out .ctx-task-icon {
  background: rgba(245, 158, 11, 0.12);
  color: #fbbf24;
}
.ctx-task.in .ctx-task-icon {
  background: rgba(16, 185, 129, 0.12);
  color: #6ee7b7;
}
.ctx-task.move .ctx-task-icon {
  background: rgba(59, 130, 246, 0.12);
  color: #93c5fd;
}
.ctx-task.p2p .ctx-task-icon {
  background: rgba(139, 92, 246, 0.12);
  color: #c4b5fd;
}

/* 状态修改图标：与网格中格子内的状态图标保持一致 */
.ctx-state-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  flex: none;
  background-repeat: no-repeat;
  background-position: center;
}
/* 空闲：网格中为空底色小块 */
.ctx-state-icon.free::after {
  content: "";
  display: block;
  width: 12px;
  height: 12px;
  border-radius: 3px;
  border: 1px solid var(--border-strong);
  background: var(--surface-3);
}
/* 空架：蓝色空货架（与网格一致） */
.ctx-state-icon.has_rack {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='14' height='14' viewBox='0 0 14 14'%3E%3Crect x='0' y='8' width='14' height='2.5' rx='0.6' fill='%233b82f6'/%3E%3Crect x='2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3Crect x='10.2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3C/svg%3E");
  background-size: 16px 16px;
}
/* 有货：纸箱图标（与网格存储区一致） */
.ctx-state-icon.has_rack_goods {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='20' viewBox='0 0 20 20'%3E%3Cdefs%3E%3ClinearGradient id='mgb' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23e5ad66'/%3E%3Cstop offset='55%25' stop-color='%23bd7a2e'/%3E%3Cstop offset='100%25' stop-color='%23935414'/%3E%3C/linearGradient%3E%3ClinearGradient id='mgl' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23f9e0b8'/%3E%3Cstop offset='100%25' stop-color='%23e0b273'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect x='2' y='4.8' width='16' height='13.6' rx='1.7' fill='url(%23mgb)'/%3E%3Crect x='2' y='4.8' width='16' height='2.4' rx='1.2' fill='url(%23mgl)'/%3E%3Crect x='9.25' y='4.8' width='1.5' height='13.6' fill='%23fdf1d9' opacity='0.9'/%3E%3Crect x='12.3' y='9.6' width='4.5' height='3.7' rx='0.6' fill='%23fbf6ea'/%3E%3Crect x='13' y='10.5' width='3.1' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='13' y='11.6' width='2.2' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='2.9' y='8.2' width='1.1' height='9.2' rx='0.55' fill='white' opacity='0.18'/%3E%3Crect x='2' y='17.4' width='16' height='1.2' rx='0.6' fill='%236b3c10' opacity='0.25'/%3E%3C/svg%3E");
  background-size: 18px 18px;
}
/* 锁定：铜锁图标（与网格一致） */
.ctx-state-icon.locked {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='14' viewBox='0 0 12 14'%3E%3Cdefs%3E%3ClinearGradient id='mlockBody' x1='0' y1='0' x2='1' y2='0'%3E%3Cstop offset='0%25' stop-color='%23d4a373'/%3E%3Cstop offset='50%25' stop-color='%23b87333'/%3E%3Cstop offset='100%25' stop-color='%239a5a20'/%3E%3C/linearGradient%3E%3ClinearGradient id='mlockShackle' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23c0c0c0'/%3E%3Cstop offset='50%25' stop-color='%23888888'/%3E%3Cstop offset='100%25' stop-color='%23666666'/%3E%3C/linearGradient%3E%3C/defs%3E%3Cpath d='M3 6.5V5a3 3 0 0 1 6 0v1.5' fill='none' stroke='url(%23mlockShackle)' stroke-width='2' stroke-linecap='round'/%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='url(%23mlockBody)'/%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='none' stroke='%237a3a10' stroke-width='0.4'/%3E%3Ccircle cx='6' cy='9.5' r='0.7' fill='%234a1a08'/%3E%3Cpath d='M6 10v1.5' stroke='%234a1a08' stroke-width='0.5'/%3E%3Crect x='2.2' y='6.3' width='1.5' height='5' rx='0.5' fill='white' opacity='0.15'/%3E%3C/svg%3E");
  background-size: 13px 15px;
}

.ctx-task-body,
.ctx-state-body {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  line-height: 1.2;
  /* 占满剩余宽度并可收缩，长描述自动换行而不是横向溢出 */
  flex: 1 1 auto;
  min-width: 0;
}

.ctx-task-label,
.ctx-state-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-1);
}

.ctx-task-desc,
.ctx-state-desc {
  font-size: 11px;
  color: var(--text-muted);
  max-width: 100%;
  white-space: normal;
  overflow-wrap: anywhere;
}

/* 网格 */
.aisles {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 8px;
  flex: 1;
  min-height: 0;
}

/* 统一网格容器 */
.matrix.unified {
  position: relative;
  display: grid;
  gap: 3px;
  min-width: max-content;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 12px 14px 14px;
  box-shadow: var(--shadow-sm);
  width: fit-content;
}
/* 右下角缩放手柄：斜纹三角，拖动改 --cell-size；absolute 不占网格单元 */
.grid-resizer {
  position: absolute;
  right: 1px;
  bottom: 1px;
  z-index: 9;
  /* 22px 命中区，比视觉三角大，拖动更容易抓住 */
  width: 22px;
  height: 22px;
  border-radius: 4px;
  cursor: nwse-resize;
  touch-action: none;
  user-select: none;
  background-color: transparent;
  background-image:
    linear-gradient(135deg, transparent 46%, var(--border-strong) 46%, var(--border-strong) 54%, transparent 54%),
    linear-gradient(135deg, transparent 68%, var(--border-strong) 68%, var(--border-strong) 76%, transparent 76%);
  transition: background-color 0.15s;
}
.grid-resizer:hover,
.grid-resizer.on {
  background-color: var(--primary-soft);
  background-image:
    linear-gradient(135deg, transparent 46%, var(--primary) 46%, var(--primary) 54%, transparent 54%),
    linear-gradient(135deg, transparent 68%, var(--primary) 68%, var(--primary) 76%, transparent 76%);
}
.grid-size-tip {
  position: absolute;
  right: 26px;
  bottom: 2px;
  padding: 2px 7px;
  border-radius: 5px;
  background: var(--primary);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  line-height: 15px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  pointer-events: none;
  box-shadow: var(--shadow-sm);
}
/* 拖动期间关掉格子过渡/动画和 hover 变形，避免跟手延迟 */
.grid-view.scaling .cell,
.grid-view.scaling .chip {
  transition: none !important;
  pointer-events: none;
}
.grid-view.scaling .cell.hl,
.grid-view.scaling .cell.changed,
.grid-view.scaling .cell.cross-hl {
  animation: none !important;
}
/* 巷道分隔 - 窄通道带：暗底 + 居中巷道号，强化"排—巷道—排"空间结构 */
.aisle-sep {
  grid-column: 1 / -1;
  display: flex;
  align-items: center;
  gap: 12px;
  height: 24px;
  padding: 0 16px;
  border-radius: 5px;
  background: linear-gradient(90deg, transparent, rgba(167, 139, 250, 0.1) 10%, rgba(167, 139, 250, 0.1) 90%, transparent);
  border-top: 1px dashed rgba(167, 139, 250, 0.28);
  border-bottom: 1px dashed rgba(167, 139, 250, 0.28);
  color: #a78bfa;
}
.aisle-sep-line {
  flex: 1;
  height: 0;
  border-bottom: 1px dashed rgba(167, 139, 250, 0.35);
}
.aisle-sep-text {
  font-family: var(--font-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 2px;
  white-space: nowrap;
}
[data-theme="light"] .aisle-sep {
  color: #7c3aed;
  background: linear-gradient(90deg, transparent, rgba(124, 58, 237, 0.07) 10%, rgba(124, 58, 237, 0.07) 90%, transparent);
  border-color: rgba(124, 58, 237, 0.28);
}
[data-theme="light"] .aisle-sep-line {
  border-color: rgba(124, 58, 237, 0.35);
}

.matrix {
  display: grid;
  gap: 3px;
  min-width: max-content;
}
.matrix.flat {
  grid-template-columns: repeat(auto-fill, minmax(78px, 1fr));
}

/* 无坐标平铺区 */
.flat-section {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.flat-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 10px 14px 12px;
  box-shadow: var(--shadow-sm);
  width: fit-content;
}
.flat-card-head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
  color: var(--text-2);
  font-size: 11px;
}
.flat-aisle-code {
  font-family: var(--font-mono);
  font-weight: 700;
  font-size: 13px;
  color: var(--text);
  letter-spacing: 0.5px;
}
.flat-aisle-label {
  color: var(--text-muted);
  font-size: 10px;
}

.corner {
  background: transparent;
}
.col-h {
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
  line-height: 20px;
  height: 20px;
}
.col-h.major {
  color: var(--text-2);
  font-weight: 600;
}
.row-h {
  font-size: 13px;
  color: var(--text-2);
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
}
.row-num {
  font-weight: 700;
}
.row-aisle-tag {
  font-size: 9px;
  font-weight: 400;
  color: var(--text-muted);
  background: var(--bg-2);
  padding: 0 3px;
  border-radius: 3px;
  display: none;
}
.cell {
  box-sizing: border-box;
  width: var(--cell-size);
  height: var(--cell-size);
  border-radius: 4px;
  border: 1px solid var(--border-strong);
  cursor: pointer;
  transition: transform 0.1s, box-shadow 0.1s;
  position: relative;
  background: var(--surface-3);
  box-shadow: var(--st-ring, inset 0 0 0 1px transparent), inset 0 0 0 1px rgba(255, 255, 255, 0.04);
}
/* 状态双层编码：淡语义底 + 同色 1px 内描边，图标保留 */
.cell.FREE {
  background: var(--st-free-bg);
  --st-ring: inset 0 0 0 1px var(--st-free-line);
}
.cell.HAS_RACK {
  background: var(--st-rack-bg);
  --st-ring: inset 0 0 0 1px var(--st-rack-line);
}
.cell.HAS_RACK::after {
  content: "";
  position: absolute;
  inset: 0;
  background: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='14' height='14' viewBox='0 0 14 14'%3E%3Crect x='0' y='8' width='14' height='2.5' rx='0.6' fill='%233b82f6'/%3E%3Crect x='2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3Crect x='10.2' y='10' width='1.8' height='3.5' rx='0.3' fill='%233b82f6'/%3E%3C/svg%3E") center / calc(var(--cell-size) * 0.72) no-repeat;
  pointer-events: none;
  opacity: 0.95;
}
.cell.HAS_RACK_GOODS {
  background: var(--st-goods-bg);
  --st-ring: inset 0 0 0 1px var(--st-goods-line);
}
.cell.HAS_RACK_GOODS::after {
  content: "";
  position: absolute;
  inset: 0;
  /* 存储区：仅显示货箱（渐变纸箱 + 折盖 + 封箱胶带 + 面单） */
  background: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='20' viewBox='0 0 20 20'%3E%3Cdefs%3E%3ClinearGradient id='pgb' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23e5ad66'/%3E%3Cstop offset='55%25' stop-color='%23bd7a2e'/%3E%3Cstop offset='100%25' stop-color='%23935414'/%3E%3C/linearGradient%3E%3ClinearGradient id='pgl' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23f9e0b8'/%3E%3Cstop offset='100%25' stop-color='%23e0b273'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect x='2' y='4.8' width='16' height='13.6' rx='1.7' fill='url(%23pgb)'/%3E%3Crect x='2' y='4.8' width='16' height='2.4' rx='1.2' fill='url(%23pgl)'/%3E%3Crect x='9.25' y='4.8' width='1.5' height='13.6' fill='%23fdf1d9' opacity='0.9'/%3E%3Crect x='12.3' y='9.6' width='4.5' height='3.7' rx='0.6' fill='%23fbf6ea'/%3E%3Crect x='13' y='10.5' width='3.1' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='13' y='11.6' width='2.2' height='0.6' rx='0.3' fill='%23a89e88'/%3E%3Crect x='2.9' y='8.2' width='1.1' height='9.2' rx='0.55' fill='white' opacity='0.18'/%3E%3Crect x='2' y='17.4' width='16' height='1.2' rx='0.6' fill='%236b3c10' opacity='0.25'/%3E%3C/svg%3E") center / calc(var(--cell-size) * 0.82) no-repeat;
  /* 图标整体上移，抵消底部投影的视觉下坠，使其在格内视觉居中 */
  background-position: center calc(50% - 1.6px);
  pointer-events: none;
  opacity: 1;
  filter: drop-shadow(0 1px 1px rgba(60, 30, 0, 0.3));
}
/* 非存储区：显示货架 + 货箱（同款纸箱置于蓝色货架横梁上） */
.cell.HAS_RACK_GOODS.zone-bd::after {
  background: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='20' viewBox='0 0 20 20'%3E%3Cdefs%3E%3ClinearGradient id='sgb' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23e5ad66'/%3E%3Cstop offset='55%25' stop-color='%23bd7a2e'/%3E%3Cstop offset='100%25' stop-color='%23935414'/%3E%3C/linearGradient%3E%3ClinearGradient id='sgl' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23f9e0b8'/%3E%3Cstop offset='100%25' stop-color='%23e0b273'/%3E%3C/linearGradient%3E%3ClinearGradient id='sgr' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%2360a5fa'/%3E%3Cstop offset='100%25' stop-color='%233b82f6'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect x='4.3' y='1.5' width='11.4' height='8.6' rx='1.3' fill='url(%23sgb)'/%3E%3Crect x='4.3' y='1.5' width='11.4' height='1.7' rx='0.9' fill='url(%23sgl)'/%3E%3Crect x='9.4' y='1.5' width='1.2' height='8.6' fill='%23fdf1d9' opacity='0.9'/%3E%3Crect x='11.6' y='4.6' width='3.2' height='2.6' rx='0.5' fill='%23fbf6ea'/%3E%3Crect x='1.3' y='10.4' width='17.4' height='2.3' rx='0.7' fill='url(%23sgr)'/%3E%3Crect x='1.3' y='10.4' width='17.4' height='0.7' rx='0.35' fill='white' opacity='0.22'/%3E%3Crect x='3.1' y='12.5' width='1.8' height='4.8' rx='0.4' fill='%233b82f6'/%3E%3Crect x='15.1' y='12.5' width='1.8' height='4.8' rx='0.4' fill='%233b82f6'/%3E%3C/svg%3E") center / calc(var(--cell-size) * 0.82) no-repeat;
  background-position: center calc(50% + 0.6px);
}
.cell.LOCKED {
  background: var(--st-locked-bg);
  --st-ring: inset 0 0 0 1px var(--st-locked-line);
}
.cell.LOCKED::after {
  content: "";
  position: absolute;
  inset: 0;
  background: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='14' viewBox='0 0 12 14'%3E%3Cdefs%3E%3ClinearGradient id='lockBody' x1='0' y1='0' x2='1' y2='0'%3E%3Cstop offset='0%25' stop-color='%23d4a373'/%3E%3Cstop offset='50%25' stop-color='%23b87333'/%3E%3Cstop offset='100%25' stop-color='%239a5a20'/%3E%3C/linearGradient%3E%3ClinearGradient id='lockShackle' x1='0' y1='0' x2='0' y2='1'%3E%3Cstop offset='0%25' stop-color='%23c0c0c0'/%3E%3Cstop offset='50%25' stop-color='%23888888'/%3E%3Cstop offset='100%25' stop-color='%23666666'/%3E%3C/linearGradient%3E%3C/defs%3E%3C!-- shackle --%3E%3Cpath d='M3 6.5V5a3 3 0 0 1 6 0v1.5' fill='none' stroke='url(%23lockShackle)' stroke-width='2' stroke-linecap='round'/%3E%3C!-- body --%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='url(%23lockBody)'/%3E%3C!-- body border --%3E%3Crect x='1.5' y='6' width='9' height='7' rx='1.2' fill='none' stroke='%237a3a10' stroke-width='0.4'/%3E%3C!-- keyhole --%3E%3Ccircle cx='6' cy='9.5' r='0.7' fill='%234a1a08'/%3E%3Cpath d='M6 10v1.5' stroke='%234a1a08' stroke-width='0.5'/%3E%3C!-- highlight --%3E%3Crect x='2.2' y='6.3' width='1.5' height='5' rx='0.5' fill='white' opacity='0.15'/%3E%3C/svg%3E") center / calc(var(--cell-size) * 0.72) no-repeat;
  pointer-events: none;
  filter: drop-shadow(0 1px 1px rgba(0,0,0,0.2));
}
.cell.blank {
  background: transparent;
  border-color: transparent;
  pointer-events: none;
}
/* 过滤/搜索未命中 → 低透明度弱化 */
.cell.dim {
  opacity: 0.2;
  filter: grayscale(0.7);
  transition: opacity 0.2s, filter 0.2s;
}
.cell.dim:hover {
  opacity: 0.55;
  filter: grayscale(0.3);
}
/* 状态突变：仅在真实状态变化时闪一次描边（800ms 后移除 class） */
@keyframes state-changed {
  0%   { box-shadow: var(--st-ring), 0 0 0 0 rgba(59, 130, 246, 0.7); }
  60%  { box-shadow: var(--st-ring), 0 0 0 4px rgba(59, 130, 246, 0); }
  100% { box-shadow: var(--st-ring), 0 0 0 0 rgba(59, 130, 246, 0); }
}
.cell.changed {
  animation: state-changed 0.8s ease-out;
  z-index: 4;
}
/* 过滤/搜索命中 → 橙色呼吸高亮 */
@keyframes breathe {
  0%, 100% { box-shadow: 0 0 0 1px rgba(234,88,12,.6), 0 0 6px rgba(234,88,12,.3); }
  50%      { box-shadow: 0 0 0 3px rgba(234,88,12,1), 0 0 14px rgba(234,88,12,.6); }
}
.cell.hl {
  animation: breathe 1.6s ease-in-out infinite;
  z-index: 1;
  position: relative;
}
.cell.chip {
  box-sizing: border-box;
  width: auto;
  height: auto;
  min-height: 44px;
  padding: 6px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
}
.chip-code {
  font-size: 11px;
  font-weight: 700;
  color: var(--text);
  font-family: var(--mono);
}
/* CopyCode 在 chip 中的图标缩小 */
.chip-code .copy-icon {
  width: 14px;
  height: 14px;
}
.chip-state {
  font-size: 10px;
  color: var(--text-2);
}
.cell:not(.blank):hover {
  transform: scale(1.06);
  box-shadow: var(--shadow-md);
  position: relative;
  z-index: 2;
}
.cell.sel {
  outline: 2px solid var(--primary);
  outline-offset: 1px;
  z-index: 3;
}
/* 右键菜单目标库位：与左键选中一致的蓝色边框 */
.cell.ctx-sel,
.chip.ctx-sel {
  outline: 2px solid var(--primary);
  outline-offset: 1px;
  z-index: 3;
}

/* 非存储区：加粗左侧色条 + 同色微光，与状态描边叠加而非互相覆盖 */
.cell.zone-bd {
  border-left-width: 3px;
  box-shadow: var(--st-ring, inset 0 0 0 1px transparent), inset 4px 0 8px -4px var(--zone-color);
}
/* 图例采样块 */
.zone-bd-sample {
  background: var(--surface-3);
  border-width: 2px;
}
.zone-bd-sample.inbound { border-color: var(--success); }
.zone-bd-sample.outbound { border-color: var(--warning); }
.zone-bd-sample.orb { border-color: var(--info); }
.zone-bd-sample.dock { border-color: var(--accent); }
.zone-bd-sample.abnormal { border-color: var(--danger); }
.empty-state {
  width: 100%;
  padding: 40px;
  text-align: center;
  color: var(--text-muted);
  background: var(--surface);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius);
  flex: 1;
  min-height: 320px;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* 状态文字色 */
.FREE-txt {
  color: var(--text-2);
}
.HAS_RACK-txt {
  color: #1d4ed8;
}
.HAS_RACK_GOODS-txt {
  color: #15803d;
}
.LOCKED-txt {
  color: #ea580c;
}

.drawer-code {
  font-size: 16px;
  font-weight: 700;
  color: var(--text);
}
.drawer-code .copy-icon {
  width: 20px;
  height: 20px;
  margin-left: 6px;
}
.kv {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.kv > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}
.kv label {
  font-size: 12px;
  color: var(--text-muted);
}
.kv b {
  font-size: 14px;
  color: var(--text);
  font-weight: 600;
}

/* ===== 跨页高亮联动 ===== */
.cross-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 12px;
  margin: 0 0 2px;
  background: rgba(234, 88, 12, 0.08);
  border: 1px solid rgba(234, 88, 12, 0.25);
  border-radius: 6px;
  font-size: 12.5px;
  color: var(--text-2);
}
.cross-banner strong {
  color: var(--warning);
  font-family: var(--mono);
}
.cross-clear {
  background: transparent;
  border: 1px solid rgba(234, 88, 12, 0.3);
  border-radius: 4px;
  padding: 3px 10px;
  font-size: 12px;
  color: var(--warning);
  cursor: pointer;
  transition: all 0.15s;
}
.cross-clear:hover {
  background: var(--warning);
  color: #fff;
}

/* 高亮脉冲动画 */
@keyframes cross-pulse {
  0%, 100% {
    box-shadow: 0 0 0 2px var(--warning), 0 0 8px rgba(234, 88, 12, 0.35);
  }
  50% {
    box-shadow: 0 0 0 3px var(--warning), 0 0 16px rgba(234, 88, 12, 0.6);
  }
}
.cell.cross-hl,
.chip.cross-hl {
  z-index: 5;
  animation: cross-pulse 1.5s ease-in-out infinite;
}

/* 起点/终点标记：在 cell 左上角显示 "起"/"终" 小徽标 */
.cell.cross-start::before,
.cell.cross-end::before {
  content: "";
  position: absolute;
  top: -7px;
  left: -7px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  font-size: 9px;
  font-weight: 800;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 10;
  line-height: 1;
  box-shadow: 0 1px 3px rgba(0,0,0,0.3);
}
.cell.cross-start::before {
  content: "起";
  background: var(--primary, #2563eb);
}
.cell.cross-end::before {
  content: "终";
  background: var(--success, #16a34a);
}

/* Toast */
.toasts {
  position: fixed;
  top: 18px;
  right: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  z-index: 99;
}
.toast {
  padding: 10px 16px;
  border-radius: 10px;
  font-size: 13px;
  color: #fff;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
  min-width: 160px;
}
.toast.ok { background: #16a34a; }
.toast.err { background: #dc2626; }
.toast.info { background: #2563eb; }
.toast-enter-active,
.toast-leave-active { transition: 0.25s; }
.toast-enter-from,
.toast-leave-to { opacity: 0; transform: translateX(20px); }

/* ===== 蓄单池待编排叠加 ===== */
.pool-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 12px;
  border-radius: 6px;
  background: linear-gradient(90deg, rgba(139, 92, 246, 0.14), rgba(139, 92, 246, 0.04));
  border: 1px solid rgba(139, 92, 246, 0.3);
  font-size: 12.5px;
  color: var(--text-2);
}
.pool-banner-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #8b5cf6;
  flex: none;
  animation: pool-pulse 1.8s ease-out infinite;
}
@keyframes pool-pulse {
  0% { box-shadow: 0 0 0 0 rgba(139, 92, 246, 0.5); }
  70% { box-shadow: 0 0 0 7px rgba(139, 92, 246, 0); }
  100% { box-shadow: 0 0 0 0 rgba(139, 92, 246, 0); }
}
.pool-banner-text {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
}
.pool-banner-text b {
  color: #8b5cf6;
  font-family: var(--font-mono);
  font-size: 13px;
}
.pool-banner-sub {
  font-size: 11.5px;
  color: var(--text-muted);
}
.pool-banner-btn {
  margin-left: auto;
  padding: 3px 10px;
  font-size: 12px;
  color: #8b5cf6;
  background: transparent;
  border: 1px solid rgba(139, 92, 246, 0.35);
  border-radius: 4px;
  cursor: pointer;
  transition: all 0.15s;
}
.pool-banner-btn:hover {
  background: #8b5cf6;
  color: #fff;
}

/* 业务锁 = 业务上禁用：整格斜纹遮罩 + 状态图标淡化 + 红色禁止符 */
.biz-lock-veil {
  position: absolute;
  inset: 0;
  z-index: 5;
  border-radius: inherit;
  background: repeating-linear-gradient(
    135deg,
    rgba(100, 116, 139, 0) 0 3px,
    rgba(100, 116, 139, 0.3) 3px 5px
  );
  pointer-events: none;
}
.cell.biz-locked::after,
.cell.biz-locked.zone-bd::after { opacity: 0.28; }
.biz-lock-mark {
  position: absolute;
  left: -5px;
  bottom: -5px;
  z-index: 7;
  box-sizing: border-box;
  width: 13px;
  height: 13px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.95);
  background: var(--danger);
  box-shadow: 0 0 0 1px var(--danger-soft), 0 1px 3px rgba(0, 0, 0, 0.35);
  pointer-events: none;
}
.biz-lock-mark::after {
  content: "";
  position: absolute;
  top: 5px;
  left: 2px;
  width: 7px;
  height: 2px;
  border-radius: 1px;
  background: #fff;
  transform: rotate(-45deg);
}
.cell.chip .biz-lock-mark { left: -6px; bottom: -6px; }
.biz-lock-text { color: var(--danger); font-weight: 700; }

/* 单元格 / 平铺卡片的池内订单角标 */
.pool-badge {
  position: absolute;
  top: -5px;
  right: -5px;
  box-sizing: border-box;
  min-width: 12px;
  height: 12px;
  padding: 0 2px;
  border-radius: 6px;
  border: 1px solid rgba(255, 255, 255, 0.75);
  font-size: 8px;
  font-weight: 800;
  line-height: 10px;
  text-align: center;
  color: #fff;
  z-index: 6;
  pointer-events: none;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.35);
}
.pool-badge.in { background: #16a34a; }
.pool-badge.out { background: #ea580c; }
.pool-badge.both { background: linear-gradient(135deg, #ea580c, #16a34a); }
.pool-dot-sample {
  background: linear-gradient(135deg, #ea580c, #16a34a);
  border-color: transparent;
}

/* ===== 蓄单池订单卡片（库位详情 / 订单抽屉共用） ===== */
.kv-pool {
  display: block !important;
  padding-bottom: 0 !important;
  border-bottom: none !important;
}
/* 注意：.kv div 是 0,1,1 优先级的全局列布局，卡片内行布局需提高特异性覆盖 */
.kv-pool .pool-block-head {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 7px;
  margin-bottom: 10px;
}
.pool-block-bar {
  flex: none;
  width: 3px;
  height: 13px;
  border-radius: 2px;
  background: linear-gradient(180deg, #a78bfa, #7c3aed);
}
.pool-block-title {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text);
  letter-spacing: 0.2px;
}
.pool-block-count {
  box-sizing: border-box;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: rgba(139, 92, 246, 0.14);
  color: #a78bfa;
  font-family: var(--font-mono);
  font-size: 11px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
}
.pool-block-hint {
  margin-left: auto;
  font-size: 11px;
  color: var(--text-muted);
}

/* 抽屉顶部统计 */
.pool-summary {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  padding: 8px 11px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface-2);
  font-size: 11.5px;
}
.pool-summary-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--text-2);
}
.pool-summary-item::before {
  content: "";
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}
.pool-summary-item.in { color: #16a34a; }
.pool-summary-item.out { color: #ea580c; }
.pool-summary-tip {
  margin-left: auto;
  font-size: 11px;
  color: var(--text-muted);
}

.pool-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.kv-pool .pool-list {
  gap: 10px;
}

/* 订单卡片 */
.pool-list .pool-card {
  --pool-accent: #8b5cf6;
  display: block;
  gap: 0;
  position: relative;
  padding: 10px 12px 9px 13px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface-2);
  transition: border-color 0.18s, box-shadow 0.18s, transform 0.18s;
}
.pool-card::before {
  content: "";
  position: absolute;
  left: 0;
  top: 9px;
  bottom: 9px;
  width: 3px;
  border-radius: 0 3px 3px 0;
  background: var(--pool-accent);
  opacity: 0.9;
}
.pool-card.in { --pool-accent: #16a34a; }
.pool-card.out { --pool-accent: #ea580c; }
.pool-card.move { --pool-accent: #2563eb; }
.pool-card.clickable {
  cursor: pointer;
}
.pool-card.clickable:hover {
  border-color: var(--pool-accent);
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.1);
}

.pool-list .pool-card-top {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 8px;
}
.pool-type {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex: none;
  padding: 2px 8px 2px 7px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.35;
}
.pool-type-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}
.pool-type.in { color: #16a34a; background: rgba(22, 163, 74, 0.12); }
.pool-type.out { color: #ea580c; background: rgba(234, 88, 12, 0.12); }
.pool-type.move { color: #2563eb; background: rgba(37, 99, 235, 0.12); }

.pool-no {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pool-state {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex: none;
  font-size: 11px;
  color: var(--text-muted);
}
.pool-state-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}
.pool-state.ps-pooling { color: #0284c7; }
.pool-state.ps-orchestrating { color: #7c3aed; }
.pool-state.ps-orchestrated { color: #059669; }
.pool-state.ps-failed { color: #dc2626; }
.pool-state.ps-cancelled { color: var(--text-muted); }

.pool-list .pool-route {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 6px;
  margin: 9px 0 8px;
  font-family: var(--font-mono);
  font-size: 11.5px;
}
.pool-code {
  max-width: 46%;
  padding: 2px 7px;
  border: 1px solid var(--border);
  border-radius: 5px;
  background: var(--surface-3);
  color: var(--text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pool-code.auto {
  border-style: dashed;
  background: transparent;
  color: var(--text-muted);
  font-family: inherit;
  font-size: 11px;
}
.pool-arrow {
  flex: none;
  color: var(--text-muted);
  font-size: 11px;
}

.pool-list .pool-card-foot {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding-top: 8px;
  border-top: 1px dashed var(--border);
  font-size: 11px;
  color: var(--text-muted);
}
.pool-pri {
  flex: none;
  padding: 1px 7px;
  border-radius: 5px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  font-weight: 700;
  color: var(--text-2);
  background: var(--surface-3);
}
.pool-pri.high { color: #b45309; background: rgba(234, 179, 8, 0.16); }
.pool-pri.urgent { color: #b91c1c; background: rgba(239, 68, 68, 0.14); }
.pool-meta {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  white-space: nowrap;
}
.pool-meta-k {
  opacity: 0.65;
}
.pool-cancel {
  margin-left: auto;
  padding: 2px 10px;
  font-size: 11px;
  border: 1px solid rgba(220, 38, 38, 0.28);
  border-radius: 5px;
  background: transparent;
  color: #dc2626;
  cursor: pointer;
  transition: all 0.15s;
}
.pool-cancel:hover {
  background: #dc2626;
  border-color: #dc2626;
  color: #fff;
}
.pool-empty {
  padding: 24px;
  text-align: center;
  font-size: 12.5px;
  color: var(--text-muted);
}
/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  .grid-view {
    /* 内联 style 优先级更高，这里用 !important 保持窄屏默认 22px */
    --cell-size: 22px !important;
    --row-header-width: 28px;
    gap: 10px;
    /* 自然文档流：不再固定高度，格子区完整展开（竖向随页面滚），
       避免被换行后的工具栏挤压成一条缝 */
    height: auto;
    min-height: 100%;
  }
  /* 统计条单行横滑：不换行霸占大半屏 */
  .toolbar .stats {
    flex-wrap: nowrap;
    overflow-x: auto;
    scrollbar-width: none;
  }
  .toolbar .stats::-webkit-scrollbar {
    display: none;
  }
  /* 格子画布（min-width: max-content）横向在自身容器内滚动；
     高度由内容撑开，不出竖向滚动条 */
  .aisles {
    flex: none;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }
  .row3 {
    grid-template-columns: 1fr !important;
  }
}
</style>