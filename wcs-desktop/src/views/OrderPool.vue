<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from "vue";
import { RefreshCw, Search, Trash2, Zap, X, AlertTriangle, Filter, ArrowUp, ArrowDown, CheckSquare, Square } from "lucide-vue-next";
import { getOrderPool, cancelPoolOrder, forceOrchestrate, clearPool } from "@/api/ops";
import type { OrderPoolSnapshot, PooledOrder, OrderStatus } from "@/types";
import { ORDER_STATUS_TEXT, ORDER_STATUS_ORDER } from "@/types";
import ConfirmModal from "@/components/ConfirmModal.vue";

// ===== 数据 =====
const snapshot = ref<OrderPoolSnapshot | null>(null);
const loading = ref(false);
const offline = ref(false);
const lastError = ref<string | null>(null);
const lastUpdate = ref<number | null>(null);
/** 本轮倒计时的本地截止时刻（null 表示未在倒计时）；用于绝对时间倒数，避免刷新后重新起算 */
const countdownDeadline = ref<number | null>(null);
/** 下次编排重试的本地截止时刻（null 表示当前不在重试等待）；刷新页面不重置 */
const retryDeadline = ref<number | null>(null);

// ===== 筛选 =====
const statusFilter = ref<OrderStatus | "ALL">("ALL");
const aisleFilter = ref<string | null>(null);
const keyword = ref("");

// ===== 排序 =====
type SortKey = "priority" | "createTime" | "aisle" | null;
type SortDir = "asc" | "desc";
const sortKey = ref<SortKey>(null);
const sortDir = ref<SortDir>("asc");

// ===== 多选 =====
const selected = ref<Set<string>>(new Set());

// ===== Toast =====
const toasts = ref<{ id: number; type: "success" | "error" | "info"; text: string }[]>([]);
let toastId = 0;
function toast(type: "success" | "error" | "info", text: string, ttl = 2800) {
  const id = ++toastId;
  toasts.value.push({ id, type, text });
  setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }, ttl);
}

// ===== 确认弹窗 =====
const confirmOpen = ref(false);
const confirmTitle = ref("");
const confirmMessage = ref("");
const confirmDanger = ref(false);
const confirmBusy = ref(false);
let confirmAction: (() => Promise<void>) | null = null;
function askConfirm(opts: {
  title: string;
  message: string;
  danger?: boolean;
  onOk: () => Promise<void>;
}) {
  confirmTitle.value = opts.title;
  confirmMessage.value = opts.message;
  confirmDanger.value = opts.danger ?? false;
  confirmAction = opts.onOk;
  confirmOpen.value = true;
}
async function doConfirm() {
  if (!confirmAction) return;
  confirmBusy.value = true;
  try {
    await confirmAction();
  } finally {
    confirmBusy.value = false;
    confirmOpen.value = false;
    confirmAction = null;
  }
}
function cancelConfirm() {
  if (confirmBusy.value) return;
  confirmOpen.value = false;
  confirmAction = null;
}

// ===== 轮询 =====
const interval = ref(2);
const paused = ref(false);
let timer: number | null = null;
async function load() {
  loading.value = true;
  try {
    const r = await getOrderPool();
    snapshot.value = r;
    offline.value = false;
    lastError.value = null;
    const localNow = Date.now();
    lastUpdate.value = localNow;
    // 用后端剩余毫秒换算出本轮倒计时的"本地截止时刻"，
    // 之后本地按绝对时间倒数，不再依赖"快照剩余秒数 - 已过秒数"的推算
    const leftMs =
      typeof r.remainingMillis === "number"
        ? r.remainingMillis
        : r.counting
          ? r.remainingSeconds * 1000
          : 0;
    countdownDeadline.value = r.counting && leftMs > 0 ? localNow + leftMs : null;
    // 重试等待：用后端剩余毫秒换算出"下次重试"的本地截止时刻，刷新后从真实进度继续倒数
    const retryMs = typeof r.nextRetryRemainingMs === "number" ? r.nextRetryRemainingMs : 0;
    retryDeadline.value = retryMs > 0 ? localNow + retryMs : null;
    // 清理已不在池中的选中项
    const currentTaskNos = new Set(r.orders.map((o) => o.taskNo));
    for (const tno of [...selected.value]) {
      if (!currentTaskNos.has(tno)) selected.value.delete(tno);
    }
  } catch (e: any) {
    offline.value = true;
    lastError.value = e?.message ?? "加载失败";
    if (!snapshot.value) snapshot.value = demoData();
  } finally {
    loading.value = false;
  }
}
function startTimer() {
  stopTimer();
  if (paused.value) return;
  timer = window.setInterval(load, interval.value * 1000);
}
function stopTimer() {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
}
watch([interval, paused], () => {
  if (paused.value) stopTimer();
  else startTimer();
});

// ===== 本地时钟 tick（驱动相对时间与倒计时环平滑推进） =====
const tick = ref(Date.now());
let tickTimer: number | null = null;

onMounted(() => {
  load();
  startTimer();
  // 500ms 粒度：倒计时环随本地时钟平滑推进，秒数跳变误差 ≤0.5s
  tickTimer = window.setInterval(() => {
    tick.value = Date.now();
  }, 500);
});
onUnmounted(() => {
  stopTimer();
  if (tickTimer) clearInterval(tickTimer);
});

// ===== 派生数据 =====
const statusCounts = computed<Record<string, number>>(() => snapshot.value?.statusCounts ?? {});
const orders = computed<PooledOrder[]>(() => snapshot.value?.orders ?? []);
const hasFilter = computed(
  () => statusFilter.value !== "ALL" || !!aisleFilter.value || !!keyword.value.trim()
);

const filtered = computed<PooledOrder[]>(() => {
  const kw = keyword.value.trim().toLowerCase();
  let list = orders.value.filter((o) => {
    if (statusFilter.value !== "ALL" && o.status !== statusFilter.value) return false;
    if (aisleFilter.value && o.aisle !== aisleFilter.value) return false;
    if (kw) {
      const hay = `${o.taskNo} ${o.aisle ?? ""} ${o.from ?? ""} ${o.to ?? ""} ${o.taskType} ${o.priority}`.toLowerCase();
      if (!hay.includes(kw)) return false;
    }
    return true;
  });
  // 排序
  if (sortKey.value) {
    const key = sortKey.value;
    const dir = sortDir.value === "asc" ? 1 : -1;
    list = [...list].sort((a, b) => {
      let va: any, vb: any;
      if (key === "priority") {
        va = a.priority;
        vb = b.priority;
      } else if (key === "aisle") {
        va = a.aisle ?? "";
        vb = b.aisle ?? "";
      } else if (key === "createTime") {
        va = toTimestamp(a.createTime);
        vb = toTimestamp(b.createTime);
      }
      if (va < vb) return -1 * dir;
      if (va > vb) return 1 * dir;
      return 0;
    });
  }
  return list;
});

// 通道分布（按订单数降序），用于侧栏条形图
const aisleBars = computed(() => {
  const arr = [...(snapshot.value?.aisles ?? [])];
  arr.sort((a, b) => b.count - a.count);
  const max = arr.length ? arr[0].count : 1;
  return arr.map((a) => ({ ...a, pct: max ? Math.round((a.count / max) * 100) : 0 }));
});

// 倒计时环（本地平滑递减）
const R = 52;
const C = 2 * Math.PI * R;
const displayRemaining = computed(() => {
  const s = snapshot.value;
  if (!s) return 0;
  const dl = countdownDeadline.value;
  if (dl != null) {
    // 绝对时间倒数：向上取整到秒（剩 19.2s 显示 20s），到点瞬间归零，符合常规倒计时语义
    return Math.max(0, Math.ceil((dl - tick.value) / 1000));
  }
  return Math.max(0, s.remainingSeconds);
});
const ringPct = computed(() => {
  const s = snapshot.value;
  if (!s || !s.accumulationSeconds) return 0;
  const dl = countdownDeadline.value;
  const leftMs = dl != null ? Math.max(0, dl - tick.value) : (s.remainingSeconds ?? 0) * 1000;
  return Math.max(0, Math.min(100, (leftMs / (s.accumulationSeconds * 1000)) * 100));
});
const ringOffset = computed(() => C * (1 - ringPct.value / 100));
// 距下次编排重试的剩余秒数（重试等待中基于绝对截止时刻倒数，刷新页面不重置）
const retryRemaining = computed(() => {
  const dl = retryDeadline.value;
  if (dl == null) return 0;
  return Math.max(0, Math.ceil((dl - tick.value) / 1000));
});

// 编排器综合状态
// 区分"重试中"(失败订单反复重试) 和 "执行中"(编排成功后等 AGV 回调)
// 判断依据：orchestrating=true 且 池内存在 FAILED 订单 → 重试中
const poolPhase = computed<"off" | "idle" | "counting" | "orchestrating" | "retrying">(() => {
  const s = snapshot.value;
  if (!s) return "idle";
  if (s.poolEnabled === false) return "off";

  // 判断活跃巷道是否有 FAILED 订单（仅活跃巷道的FAILED才算"重试中"，
  // 避免编排器已换批但旧巷道残留FAILED导致状态显示错误）
  const activeAisles = s.activeChannels ?? [];
  const activeHasFailed = activeAisles.length > 0 && (s.orders ?? []).some(
    (o) => o.aisle != null && activeAisles.includes(o.aisle) && o.status === "FAILED"
  );

  // 后端明确的重试节奏优先：重试循环内订单会被 poll 出池，池内 FAILED 判断会
  // 在"重试中/编排中"之间来回切换导致动画反复重启，故以后端标志为准
  if (s.retrying || activeHasFailed) return "retrying";
  if (s.orchestrating) return "orchestrating";
  // 编排器未在编排中：如果活跃巷道有执行中任务，说明在等 AGV 回调，也是"编排中"
  if ((s.currentAisleActiveTasks ?? 0) > 0) {
    return "orchestrating";
  }
  if (s.counting) return "counting";
  return "idle";
});

// 重试间隔（毫秒）：后端真实生效值，是倒计时与动画的唯一基准
const retryTotalMs = computed(() => snapshot.value?.retryIntervalMs ?? 3000);
// 重试等待剩余比例 0~1（1=刚进入本轮等待，0=到点该重试）
const retryRemainRatio = computed(() => {
  const dl = retryDeadline.value;
  const total = retryTotalMs.value;
  if (dl == null || total <= 0) return 0;
  const remain = Math.max(0, dl - tick.value);
  return Math.max(0, Math.min(1, remain / total));
});
// 重试进度环：随剩余时间收缩，一圈严格等于一次重试间隔（不再用 CSS 无限动画）
const retryOffset = computed(() => C * (1 - retryRemainRatio.value));
// 重试间隔秒数（用于界面展示后端真实生效值，便于核对配置）
const retryIntervalSec = computed(() => Math.round(retryTotalMs.value / 1000));

// 主编排巷道列表（maxActiveChannels>1 时为多个；兼容旧接口：无 activeAisles 时回退到 currentAisle 单值）
const currentAisles = computed<string[]>(() => {
  const s = snapshot.value;
  const list = s?.activeAisles?.length ? s.activeAisles : s?.currentAisle ? [s.currentAisle] : [];
  return list.filter(Boolean) as string[];
});

// 上一轮编排统计
const lastStats = computed(() => snapshot.value?.lastStats ?? null);

// ===== 渲染辅助 =====
function typeText(t: string): string {
  if (!t) return "--";
  const s = t.toUpperCase();
  if (s.includes("INBOUND")) return "入库";
  if (s.includes("OUTBOUND")) return "出库";
  if (s.includes("MOVE")) return "移库";
  if (t.includes("补空架")) return "补空架";
  return t;
}
function typeClass(t: string): string {
  const s = (t || "").toUpperCase();
  if (s.includes("OUTBOUND") || (t || "").includes("出库")) return "tag-warning";
  if (s.includes("MOVE") || (t || "").includes("移库") || (t || "").includes("补空架"))
    return "tag-info";
  return "tag-primary";
}
function statusDotClass(st: string): string {
  switch (st) {
    case "POOLING":
      return "s-pooling";
    case "ORCHESTRATING":
      return "s-orchestrating";
    case "ORCHESTRATED":
      return "s-orchestrated";
    case "FAILED":
      return "s-failed";
    case "CANCELLED":
      return "s-cancelled";
    default:
      return "s-pooling";
  }
}
function rowClass(st: string): string {
  switch (st) {
    case "POOLING":
      return "st-pooling";
    case "ORCHESTRATING":
      return "st-orchestrating";
    case "ORCHESTRATED":
      return "st-orchestrated";
    case "FAILED":
      return "st-failed";
    case "CANCELLED":
      return "st-cancelled";
    default:
      return "st-pooling";
  }
}
function canCancel(o: PooledOrder): boolean {
  // 后端支持取消 POOLING/FAILED/ORCHESTRATING(暂存区)
  return o.status === "POOLING" || o.status === "FAILED" || o.status === "ORCHESTRATING";
}
function toTimestamp(v: any): number {
  if (v == null) return 0;
  if (typeof v === "number") return v;
  if (typeof v === "string") {
    const d = new Date(v);
    return isNaN(d.getTime()) ? 0 : d.getTime();
  }
  if (Array.isArray(v)) {
    const [y, M, d, h = 0, m = 0, s = 0] = v as number[];
    return new Date(y, (M || 1) - 1, d || 1, h, m, s).getTime();
  }
  return 0;
}
function fmtTime(v: any): string {
  if (v == null) return "--";
  if (typeof v === "string") {
    const d = new Date(v);
    return isNaN(d.getTime()) ? v : fmtDate(d);
  }
  if (typeof v === "number") return fmtDate(new Date(v));
  if (Array.isArray(v)) {
    const [y, M, d, h = 0, m = 0, s = 0] = v as number[];
    const p = (n: number) => String(n).padStart(2, "0");
    return `${y}-${p(M)}-${p(d)} ${p(h)}:${p(m)}:${p(s)}`;
  }
  return String(v);
}
function fmtDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(
    d.getMinutes()
  )}:${p(d.getSeconds())}`;
}
function relTime(v: any): string {
  let d: Date | null = null;
  if (typeof v === "string") d = new Date(v);
  else if (typeof v === "number") d = new Date(v);
  else if (Array.isArray(v)) {
    const [y, M, dd, h = 0, m = 0, s = 0] = v as number[];
    d = new Date(y, (M || 1) - 1, dd || 1, h, m, s);
  }
  if (!d || isNaN(d.getTime())) return "";
  const diff = Math.floor((tick.value - d.getTime()) / 1000);
  if (diff < 0) return "刚刚";
  if (diff < 60) return `${diff}秒前`;
  if (diff < 3600) return `${Math.floor(diff / 60)}分钟前`;
  if (diff < 86400) return `${Math.floor(diff / 3600)}小时前`;
  return `${Math.floor(diff / 86400)}天前`;
}
function fmtNow(ts: number | null): string {
  return ts ? fmtDate(new Date(ts)) : "--";
}
function fmtDuration(ms: number): string {
  if (!ms || ms < 0) return "--";
  if (ms < 1000) return `${ms}ms`;
  if (ms < 60000) return `${(ms / 1000).toFixed(1)}s`;
  return `${Math.floor(ms / 60000)}m${Math.floor((ms % 60000) / 1000)}s`;
}

// ===== 交互 =====
function toggleStatus(s: OrderStatus | "ALL") {
  statusFilter.value = statusFilter.value === s ? "ALL" : s;
}
function toggleAisle(a: string) {
  aisleFilter.value = aisleFilter.value === a ? null : a;
}
function resetFilter() {
  statusFilter.value = "ALL";
  aisleFilter.value = null;
  keyword.value = "";
}
function toggleSort(key: NonNullable<SortKey>) {
  if (sortKey.value === key) {
    sortDir.value = sortDir.value === "asc" ? "desc" : "asc";
  } else {
    sortKey.value = key;
    sortDir.value = "asc";
  }
}
function sortIcon(key: NonNullable<SortKey>): string {
  if (sortKey.value !== key) return "";
  return sortDir.value === "asc" ? "asc" : "desc";
}

// ===== 多选 =====
function toggleSelect(taskNo: string) {
  if (selected.value.has(taskNo)) selected.value.delete(taskNo);
  else selected.value.add(taskNo);
  // 触发响应式
  selected.value = new Set(selected.value);
}
function toggleSelectAll() {
  const cancellable = filtered.value.filter(canCancel);
  const allSelected = cancellable.every((o) => selected.value.has(o.taskNo));
  if (allSelected) {
    cancellable.forEach((o) => selected.value.delete(o.taskNo));
  } else {
    cancellable.forEach((o) => selected.value.add(o.taskNo));
  }
  selected.value = new Set(selected.value);
}
const allFilteredSelected = computed(() => {
  const cancellable = filtered.value.filter(canCancel);
  return cancellable.length > 0 && cancellable.every((o) => selected.value.has(o.taskNo));
});
const someFilteredSelected = computed(() => {
  return filtered.value.some((o) => selected.value.has(o.taskNo));
});

async function runOp(fn: () => Promise<any>, okText: string) {
  try {
    const r = await fn();
    if (r?.success) toast("success", r.message || okText);
    else toast("error", r?.message || "操作失败");
  } catch (e: any) {
    toast("error", e?.response?.data?.message || e?.message || "操作失败");
  } finally {
    load();
  }
}
function onCancel(o: PooledOrder) {
  askConfirm({
    title: "取消订单",
    message: `确认取消订单 ${o.taskNo} 吗？该订单将移出蓄单池。`,
    danger: true,
    onOk: async () => {
      await runOp(() => cancelPoolOrder(o.taskNo), "已取消");
    },
  });
}
function onBatchCancel() {
  const taskNos = [...selected.value];
  if (taskNos.length === 0) return;
  askConfirm({
    title: "批量取消",
    message: `确认取消选中的 ${taskNos.length} 个订单吗？`,
    danger: true,
    onOk: async () => {
      let ok = 0;
      let fail = 0;
      for (const tno of taskNos) {
        try {
          const r = await cancelPoolOrder(tno);
          if (r?.success) ok++;
          else fail++;
        } catch {
          fail++;
        }
      }
      selected.value = new Set();
      toast(ok > 0 ? "success" : "error", `批量取消完成：成功 ${ok}，失败 ${fail}`);
      load();
    },
  });
}
function onForce() {
  askConfirm({
    title: "立即编排",
    message: "确认立即对蓄单池执行一次编排（忽略蓄单倒计时）？",
    onOk: async () => {
      await runOp(forceOrchestrate, "已触发编排");
    },
  });
}
function onClear() {
  askConfirm({
    title: "清空蓄单池",
    message: "此操作将丢弃蓄单池内所有订单且不可恢复，确认清空？",
    danger: true,
    onOk: async () => {
      await runOp(clearPool, "已清空");
    },
  });
}

// ===== 演示数据（后端不可用时兜底） =====
function demoData(): OrderPoolSnapshot {
  const now = Date.now();
  const arr = (secAgo: number): number[] => {
    const d = new Date(now - secAgo * 1000);
    return [d.getFullYear(), d.getMonth() + 1, d.getDate(), d.getHours(), d.getMinutes(), d.getSeconds()];
  };
  const orders: PooledOrder[] = [
    { taskNo: "R20260727-1001", taskType: "入库", from: "A-FREE-1", to: "A-01-1-1", aisle: "A-01", priority: 5, status: "POOLING", createTime: arr(12) },
    { taskNo: "R20260727-1002", taskType: "入库", from: "A-FREE-2", to: "A-01-2-3", aisle: "A-01", priority: 5, status: "POOLING", createTime: arr(30) },
    { taskNo: "R20260727-1003", taskType: "出库", from: "A-02-1-2", to: "A-OUT-1", aisle: "A-02", priority: 8, status: "ORCHESTRATING", createTime: arr(45), failReason: null },
    { taskNo: "R20260727-1004", taskType: "移库", from: "A-02-3-1", to: "A-02-5-1", aisle: "A-02", priority: 3, status: "ORCHESTRATED", createTime: arr(60) },
    { taskNo: "R20260727-1005", taskType: "入库", from: "A-03-1-1", to: "A-03-2-2", aisle: "A-03", priority: 6, status: "FAILED", createTime: arr(120), failReason: "巷道 A-03 当前无可用潜伏车，编排超时" },
    { taskNo: "R20260727-1006", taskType: "出库", from: "A-04-2-1", to: "A-OUT-2", aisle: "A-04", priority: 9, status: "CANCELLED", createTime: arr(200) },
    { taskNo: "R20260727-1007", taskType: "入库", from: "A-01-3-1", to: "A-01-4-2", aisle: "A-01", priority: 4, status: "POOLING", createTime: arr(8) },
    { taskNo: "R20260727-1008", taskType: "移库", from: "A-03-2-1", to: "A-03-3-2", aisle: "A-03", priority: 2, status: "POOLING", createTime: arr(20) },
  ];
  const statusCounts: Record<string, number> = {};
  for (const o of orders) statusCounts[o.status] = (statusCounts[o.status] ?? 0) + 1;
  const aisleMap: Record<string, number> = {};
  for (const o of orders) if (o.aisle) aisleMap[o.aisle] = (aisleMap[o.aisle] ?? 0) + 1;
  const aisles = Object.entries(aisleMap).map(([aisle, count]) => ({ aisle, count, activeTasks: aisle === "A-01" ? 2 : 0 }));
  return {
    currentSize: orders.length,
    totalPooledCount: 38,
    aisleCount: aisles.length,
    counting: false,
    remainingSeconds: 0,
    accumulationSeconds: 15,
    timerEnabled: true,
    maxActiveChannels: 4,
    activeChannels: ["A-01", "A-02"],
    silentChannels: ["A-03", "A-04"],
    poolEnabled: true,
    orchestrating: true,
    currentAisle: "A-01",
    activeAisles: ["A-01", "A-02"],
    currentAisleActiveTasks: 2,
    retryIntervalMs: 3000,
    prewarmEnabled: true,
    pendingNextAisle: "A-02",
    lastStats: { totalCount: 8, successCount: 6, failCount: 1, remainingCount: 1, durationMs: 3200 },
    statusCounts,
    aisles,
    orders,
    generatedAt: now,
  };
}
</script>

<template>
  <div class="pool-view">
    <!-- 离线提示 -->
    <div v-if="offline" class="offline-bar">
      <AlertTriangle :size="15" />
      <span>后端服务不可用，当前展示的是演示数据。恢复后将自动刷新。</span>
    </div>

    <!-- 蓄单池关闭提示 -->
    <div v-if="snapshot && snapshot.poolEnabled === false" class="offline-bar" style="background: var(--surface-3); color: var(--text-muted); border-color: var(--border)">
      <AlertTriangle :size="15" />
      <span>蓄单池功能未启用，订单走即时编排路径。池内数据仅供查看。</span>
    </div>

    <!-- 预热目标巷道提示 -->
    <div v-if="snapshot?.pendingNextAisle" class="prewarm-bar">
      <Zap :size="15" />
      <span>
        预热中：<b class="mono">{{ snapshot.pendingNextAisle }}</b> 巷道已开始提前编排，
        <span v-if="snapshot.currentAisle" class="mono">{{ snapshot.currentAisle }}</span> 收尾后将自动切换
      </span>
    </div>

    <div class="layout">
      <!-- 主区 -->
      <section class="main">
        <!-- KPI -->
        <div class="kpis">
          <div class="kpi" :class="{ clickable: hasFilter }" @click="resetFilter()">
            <div class="kpi-num">{{ snapshot?.currentSize ?? 0 }}</div>
            <div class="kpi-label">当前池内</div>
          </div>
          <div class="kpi">
            <div class="kpi-num">{{ snapshot?.totalPooledCount ?? 0 }}</div>
            <div class="kpi-label">累计入池</div>
          </div>
          <div class="kpi">
            <div class="kpi-num">{{ snapshot?.aisleCount ?? 0 }}</div>
            <div class="kpi-label">巷道数</div>
          </div>
          <div class="kpi">
            <div class="kpi-num mono" :class="{ ok: (snapshot?.activeChannels?.length ?? 0) > 0 }">
              {{ snapshot?.activeChannels?.length ?? 0 }}/{{ snapshot?.maxActiveChannels ?? 0 }}
            </div>
            <div class="kpi-label">活跃通道</div>
          </div>
          <div class="kpi kpi-current">
            <div class="kpi-num mono" :class="{ ok: currentAisles.length, warn: snapshot?.orchestrating && !currentAisles.length }">
              {{ currentAisles.length ? currentAisles.join("  ") : (snapshot?.orchestrating ? "选巷中" : "—") }}
            </div>
            <div class="kpi-label">{{ snapshot?.orchestrating && !currentAisles.length ? "主编排巷道（选巷中）" : "主编排巷道" }}</div>
          </div>
        </div>

        <!-- 筛选栏 -->
        <div class="card filterbar">
          <div class="chips">
            <button
              v-for="st in ORDER_STATUS_ORDER"
              :key="st"
              class="chip"
              :class="{ active: statusFilter === st }"
              @click="toggleStatus(st)"
            >
              <span class="c-dot" :class="statusDotClass(st)"></span>
              {{ ORDER_STATUS_TEXT[st] }}
              <span class="c-count">{{ statusCounts[st] ?? 0 }}</span>
            </button>
          </div>
          <div class="filter-right">
            <div class="search">
              <Search :size="14" class="search-ic" />
              <input v-model="keyword" placeholder="搜索任务号/巷道/路径…" />
            </div>
            <button v-if="selected.size > 0" class="btn-mini danger" @click="onBatchCancel">
              <Trash2 :size="13" /> 批量取消({{ selected.size }})
            </button>
            <button v-if="hasFilter" class="btn-mini" @click="resetFilter">
              <Filter :size="13" /> 重置
            </button>
          </div>
        </div>

        <!-- 订单表格 -->
        <div class="card table-card">
          <div class="table-head">
            <div class="th-title">
              池内订单
              <span class="th-count">{{ filtered.length }} / {{ orders.length }}</span>
            </div>
            <div class="th-tools">
              <select v-model="interval" :disabled="paused" title="刷新间隔">
                <option :value="1">1s</option>
                <option :value="2">2s</option>
                <option :value="5">5s</option>
              </select>
              <button class="btn-mini" :class="{ active: paused }" @click="paused = !paused">
                {{ paused ? "已暂停" : "自动" }}
              </button>
              <button class="btn-mini" :disabled="loading" @click="load()">
                <RefreshCw :size="13" :class="{ spin: loading }" /> 刷新
              </button>
              <span class="last-update">更新于 {{ fmtNow(lastUpdate) }}</span>
            </div>
          </div>

          <div class="tbl-scroll" :class="{ 'is-empty': !filtered.length }">
            <table class="tbl" v-if="filtered.length">
              <thead>
                <tr>
                  <th style="width: 36px" class="th-check">
                    <button class="check-btn" :class="{ checked: allFilteredSelected, indeterminate: someFilteredSelected && !allFilteredSelected }" @click="toggleSelectAll" title="全选可取消订单">
                      <CheckSquare v-if="allFilteredSelected" :size="14" />
                      <Square v-else :size="14" />
                    </button>
                  </th>
                  <th style="width: 96px">状态</th>
                  <th>任务单号</th>
                  <th style="width: 76px">类型</th>
                  <th style="width: 70px" class="th-sortable" @click="toggleSort('aisle')">
                    巷道
                    <ArrowUp v-if="sortIcon('aisle') === 'asc'" :size="11" class="sort-ic" />
                    <ArrowDown v-if="sortIcon('aisle') === 'desc'" :size="11" class="sort-ic" />
                  </th>
                  <th>路径</th>
                  <th style="width: 56px" class="th-sortable" @click="toggleSort('priority')">
                    优先级
                    <ArrowUp v-if="sortIcon('priority') === 'asc'" :size="11" class="sort-ic" />
                    <ArrowDown v-if="sortIcon('priority') === 'desc'" :size="11" class="sort-ic" />
                  </th>
                  <th style="width: 150px" class="th-sortable" @click="toggleSort('createTime')">
                    入池时间
                    <ArrowUp v-if="sortIcon('createTime') === 'asc'" :size="11" class="sort-ic" />
                    <ArrowDown v-if="sortIcon('createTime') === 'desc'" :size="11" class="sort-ic" />
                  </th>
                  <th style="width: 110px">操作</th>
                </tr>
              </thead>
              <tbody>
                <template v-for="o in filtered" :key="o.taskNo">
                  <tr class="order-row" :class="rowClass(o.status)">
                    <td class="td-check">
                      <button v-if="canCancel(o)" class="check-btn" :class="{ checked: selected.has(o.taskNo) }" @click="toggleSelect(o.taskNo)">
                        <CheckSquare v-if="selected.has(o.taskNo)" :size="14" />
                        <Square v-else :size="14" />
                      </button>
                    </td>
                    <td>
                      <span class="s-dot" :class="statusDotClass(o.status)"></span
                      >{{ ORDER_STATUS_TEXT[o.status as OrderStatus] ?? o.status }}
                    </td>
                    <td class="mono" :class="{ danger: o.status === 'FAILED' }">{{ o.taskNo }}</td>
                    <td><span class="tag" :class="typeClass(o.taskType)">{{ typeText(o.taskType) }}</span></td>
                    <td class="mono">
                      {{ o.aisle ?? "--" }}
                      <span v-if="o.aisle != null && (snapshot?.activeChannels ?? []).includes(o.aisle)" class="cur-tag">活跃</span>
                      <span v-else-if="o.aisle != null && (snapshot?.silentChannels ?? []).includes(o.aisle)" class="silent-tag">静默</span>
                    </td>
                    <td class="path">
                      <span class="mono">{{ o.from ?? "--" }}</span>
                      <span class="arrow">→</span>
                      <span class="mono" :class="{ muted: !o.to }">{{ o.to ?? "待分配" }}</span>
                    </td>
                    <td class="pri">{{ o.priority }}</td>
                    <td class="time">
                      {{ relTime(o.createTime) }}
                      <div class="sub">{{ fmtTime(o.createTime) }}</div>
                    </td>
                    <td class="ops-cell">
                      <button v-if="canCancel(o)" class="btn-mini danger" @click="onCancel(o)">
                        取消
                      </button>
                      <span v-else class="muted">—</span>
                    </td>
                  </tr>
                  <tr v-if="o.status === 'FAILED' && o.failReason" class="reason-row">
                    <td colspan="9">
                      <span class="reason-label">失败原因</span>{{ o.failReason }}
                    </td>
                  </tr>
                </template>
              </tbody>
            </table>

            <div v-else class="empty">
              <div class="empty-ic">∅</div>
              <div v-if="hasFilter">没有符合筛选条件的订单</div>
              <div v-else>蓄单池当前为空</div>
              <button v-if="hasFilter" class="btn-mini" @click="resetFilter">清除筛选</button>
            </div>
          </div>
        </div>
      </section>

      <!-- 侧栏 -->
      <aside class="side">
        <!-- 倒计时环 -->
        <div class="card ring-card">
          <div
            class="ring-wrap"
            :class="{ counting: poolPhase === 'counting', orchestrating: poolPhase === 'orchestrating', retrying: poolPhase === 'retrying', off: poolPhase === 'off' }"
          >
            <svg viewBox="0 0 120 120" class="ring">
              <circle class="ring-bg" cx="60" cy="60" :r="R" />
              <circle
                v-if="poolPhase === 'counting'"
                class="ring-fg"
                cx="60"
                cy="60"
                :r="R"
                :stroke-dasharray="C"
                :stroke-dashoffset="ringOffset"
              />
              <circle
                v-else-if="poolPhase === 'orchestrating'"
                class="ring-fg ring-orchestrating"
                cx="60"
                cy="60"
                :r="R"
                :stroke-dasharray="C"
                stroke-dashoffset="0"
              />
              <!-- 重试倒计时环：剩余比例驱动，一圈严格等于一次重试间隔 -->
              <circle
                v-else-if="poolPhase === 'retrying'"
                class="ring-fg ring-retrying"
                cx="60"
                cy="60"
                :r="R"
                :stroke-dasharray="C"
                :stroke-dashoffset="retryOffset"
              />
            </svg>
            <div class="ring-center">
              <template v-if="poolPhase === 'retrying'">
                <template v-if="retryRemaining > 0">
                  <div class="ring-num warn">{{ retryRemaining }}<span class="ring-unit">s</span></div>
                  <div class="ring-label">下次重试</div>
                </template>
                <div v-else class="ring-label">重试中…</div>
              </template>
              <template v-else-if="poolPhase === 'orchestrating'">
                <div class="ring-icon-static">
                  <RefreshCw :size="28" />
                </div>
                <div class="ring-label">编排中</div>
              </template>
              <template v-else-if="poolPhase === 'counting'">
                <div class="ring-num">{{ displayRemaining }}<span class="ring-unit">s</span></div>
                <div class="ring-label">蓄单倒计时</div>
              </template>
              <template v-else-if="poolPhase === 'off'">
                <div class="ring-num muted">关</div>
                <div class="ring-label">蓄单池未启用</div>
              </template>
              <template v-else>
                <div class="ring-num muted">0<span class="ring-unit">s</span></div>
                <div class="ring-label">待命</div>
              </template>
            </div>
          </div>
          <div class="ring-meta">
            <div class="rm-row">
              <span>状态</span>
              <b :class="poolPhase === 'retrying' ? 'warn' : poolPhase === 'orchestrating' ? 'ok' : poolPhase === 'counting' ? 'ok' : 'muted'">{{
                poolPhase === 'retrying' ? '重试中' : poolPhase === 'orchestrating' ? '编排中' : poolPhase === 'counting' ? '蓄单中' : poolPhase === 'off' ? '已关闭' : '就绪'
              }}</b>
            </div>
            <div class="rm-row">
              <span>定时器</span>
              <b>{{ snapshot?.timerEnabled ? "启用" : "停用" }}</b>
            </div>
            <div class="rm-row">
              <span>蓄单时长</span>
              <b>{{ snapshot?.accumulationSeconds ?? 0 }}s</b>
            </div>
            <div class="rm-row">
              <span>重试间隔</span>
              <b :class="poolPhase === 'retrying' ? 'warn' : 'muted'">{{ retryIntervalSec }}s</b>
            </div>
            <div class="rm-row">
              <span>预热目标</span>
              <b v-if="snapshot?.pendingNextAisle" class="ok">{{ snapshot.pendingNextAisle }}</b>
              <b v-else class="muted">{{ snapshot?.prewarmEnabled === false ? "已关闭" : "未激活" }}</b>
            </div>
          </div>
        </div>

        <!-- 上一轮编排统计 -->
        <div v-if="lastStats && lastStats.totalCount > 0" class="card stats-card">
          <div class="side-title">上一轮编排</div>
          <div class="stats-grid">
            <div class="stat-item">
              <div class="stat-val">{{ lastStats.totalCount }}</div>
              <div class="stat-label">总数</div>
            </div>
            <div class="stat-item">
              <div class="stat-val ok">{{ lastStats.successCount }}</div>
              <div class="stat-label">成功</div>
            </div>
            <div class="stat-item">
              <div class="stat-val" :class="{ danger: lastStats.failCount > 0 }">{{ lastStats.failCount }}</div>
              <div class="stat-label">失败</div>
            </div>
            <div class="stat-item">
              <div class="stat-val muted">{{ lastStats.remainingCount }}</div>
              <div class="stat-label">剩余</div>
            </div>
          </div>
          <div class="stat-duration">耗时 {{ fmtDuration(lastStats.durationMs) }}</div>
        </div>

        <!-- 通道分布 -->
        <div class="card aisle-card">
          <div class="side-title">通道分布</div>
          <div v-if="aisleBars.length" class="aisle-list">
            <div
              v-for="a in aisleBars"
              :key="a.aisle"
              class="aisle-bar"
              :class="{ active: aisleFilter === a.aisle, current: (snapshot?.activeChannels ?? []).includes(a.aisle) }"
              @click="toggleAisle(a.aisle)"
            >
              <span class="aisle-name mono">{{ a.aisle }}</span>
              <span class="aisle-track">
                <span class="aisle-fill" :style="{ width: a.pct + '%' }"></span>
              </span>
              <span class="aisle-count">{{ a.count }}</span>
              <span v-if="a.activeTasks && a.activeTasks > 0" class="aisle-tasks" :title="`${a.activeTasks} 个任务执行中`">{{ a.activeTasks }}</span>
              <span v-if="(snapshot?.activeChannels ?? []).includes(a.aisle)" class="aisle-cur-tag">活跃</span>
              <span v-else-if="(snapshot?.silentChannels ?? []).includes(a.aisle)" class="aisle-silent-tag" title="静默通道，订单等待下一批编排">静默</span>
              <span v-if="snapshot?.pendingNextAisle === a.aisle" class="aisle-pre-tag" title="该巷道正在预热，收尾后自动切换">预热中</span>
            </div>
          </div>
          <div v-else class="side-empty">暂无通道数据</div>
          <div class="chan-legend">
            <span><i class="lg current"></i>活跃</span>
            <span><i class="lg silent"></i>静默</span>
            <span><i class="lg pending"></i>待编排</span>
          </div>
        </div>

        <!-- 操作 -->
        <div class="card op-card">
          <div class="side-title">操作</div>
          <button class="btn block" @click="onForce">
            <Zap :size="15" /> 立即编排
          </button>
          <button class="btn block danger" @click="onClear">
            <Trash2 :size="15" /> 清空蓄单池
          </button>
          <p class="hint">清空为危险操作，需二次确认。</p>
        </div>
      </aside>
    </div>

    <!-- Toast -->
    <div class="toasts">
      <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">
        <span>{{ t.text }}</span>
        <button class="toast-x" @click="toasts = toasts.filter((x) => x.id !== t.id)">
          <X :size="13" />
        </button>
      </div>
    </div>

    <!-- 确认弹窗 -->
    <ConfirmModal
      :open="confirmOpen"
      :title="confirmTitle"
      :message="confirmMessage"
      :danger="confirmDanger"
      :busy="confirmBusy"
      @update:open="confirmOpen = $event"
      @confirm="doConfirm"
      @cancel="cancelConfirm"
    />
  </div>
</template>

<style scoped>
.pool-view {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
}

/* 离线提示 */
.offline-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: var(--radius);
  background: var(--warning-soft);
  color: var(--warning);
  font-size: 13px;
  border: 1px solid var(--warning);
}

/* 预热提示 */
.prewarm-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: var(--radius);
  background: var(--info-soft);
  color: var(--info);
  font-size: 13px;
  border: 1px solid var(--info);
}
.prewarm-bar b {
  color: var(--info);
  font-weight: 600;
}

.layout {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 12px;
  flex: 1;
  min-height: 0;
}
.main {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
}
.side {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
  overflow-y: auto;
}

.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
  padding: 12px 14px;
}

/* KPI */
.kpis {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
}
.kpi {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 10px;
  text-align: center;
  transition: background 0.12s, border-color 0.12s;
}
.kpi.clickable {
  cursor: pointer;
}
.kpi.clickable:hover {
  border-color: var(--border-strong);
  background: var(--surface-2);
}
.kpi-current {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.kpi-num {
  font-size: 19px;
  font-weight: 600;
  color: var(--text-1);
  font-family: var(--mono);
  letter-spacing: -0.01em;
}
.kpi-num.ok {
  color: var(--success);
}
.kpi-num.muted {
  color: var(--text-muted);
}
.kpi-num.warn {
  color: var(--warning);
  font-size: 18px;
  animation: kpiWarnPulse 1.5s ease-in-out infinite;
}
@keyframes kpiWarnPulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.55; }
}
.kpi-label {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
}

/* 筛选栏 */
.filterbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.chips {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 10px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--surface);
  cursor: pointer;
  font-size: 12px;
  color: var(--text-2);
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}
.chip:hover {
  border-color: var(--border-strong);
  background: var(--surface-2);
}
.chip.active {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary);
  font-weight: 500;
}
.c-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.c-count {
  font-family: var(--mono);
  font-size: 11px;
  background: var(--surface-3);
  border-radius: var(--radius-sm);
  padding: 0 6px;
  color: var(--text-2);
}
.chip.active .c-count {
  background: var(--surface);
  color: var(--primary);
}
.filter-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.search {
  position: relative;
  display: flex;
  align-items: center;
}
.search-ic {
  position: absolute;
  left: 9px;
  color: var(--text-muted);
}
.search input {
  height: 30px;
  padding: 0 10px 0 28px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
  color: var(--text-1);
  font-size: 12.5px;
  font-family: inherit;
  width: 200px;
  outline: none;
  transition: border-color 0.12s, box-shadow 0.12s;
}
.search input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px var(--primary-soft);
}

/* 表格 */
.table-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 0;
}
.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 11px 14px;
  border-bottom: 1px solid var(--border);
  gap: 10px;
  flex-wrap: wrap;
}
.th-title {
  font-weight: 600;
  color: var(--text-1);
}
.th-count {
  font-family: var(--mono);
  font-size: 12px;
  color: var(--text-muted);
  margin-left: 8px;
}
.th-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.th-tools select {
  height: 28px;
  padding: 0 8px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
  color: var(--text-1);
  font-size: 12px;
  font-family: inherit;
  outline: none;
}
.last-update {
  font-size: 11px;
  color: var(--text-muted);
  font-family: var(--mono);
}
.tbl-scroll {
  flex: 1;
  overflow: auto;
  min-height: 0;
}
.tbl-scroll.is-empty {
  display: flex;
  flex-direction: column;
}
.tbl {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.tbl th {
  text-align: center;
  vertical-align: middle;
  padding: 8px 10px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  border-bottom: 1px solid var(--border);
  background: var(--surface-2);
  position: sticky;
  top: 0;
  z-index: 1;
  white-space: nowrap;
}
.th-sortable {
  cursor: pointer;
  user-select: none;
}
.th-sortable:hover {
  color: var(--primary);
}
.sort-ic {
  vertical-align: middle;
  margin-left: 2px;
}
.th-check {
  padding: 9px 6px !important;
}
.tbl td {
  text-align: center;
  vertical-align: middle;
  padding: 8px 10px;
  border-bottom: 1px solid var(--border);
  color: var(--text-1);
}
.td-check {
  padding: 8px 6px !important;
}
.check-btn {
  display: inline-flex;
  align-items: center;
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--text-muted);
  padding: 2px;
  border-radius: 4px;
  transition: all 0.12s;
}
.check-btn:hover {
  color: var(--primary);
}
.check-btn.checked {
  color: var(--primary);
}
.check-btn.indeterminate {
  color: var(--primary);
}
.order-row:hover {
  background: var(--surface-2);
}
.s-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 6px;
}
.s-pooling {
  background: var(--primary);
}
.s-orchestrating {
  background: var(--warning);
}
.s-orchestrated {
  background: var(--success);
}
.s-failed {
  background: var(--danger);
}
.s-cancelled {
  background: var(--text-muted);
}
.mono {
  font-family: var(--mono);
}
.danger {
  color: var(--danger) !important;
}
.muted {
  color: var(--text-muted);
}
.path .arrow {
  color: var(--text-muted);
  margin: 0 6px;
}
.pri {
  font-family: var(--mono);
  font-weight: 600;
}
.time {
  line-height: 1.4;
}
.time .sub {
  font-size: 11px;
  color: var(--text-muted);
  font-family: var(--mono);
}
.ops-cell {
  white-space: nowrap;
}
.ops-cell .btn-mini {
  margin-left: 4px;
}
.st-failed.order-row {
  background: var(--danger-soft);
}
.reason-row td {
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12px;
  padding-top: 0;
  padding-bottom: 10px;
}
.reason-label {
  font-weight: 600;
  margin-right: 8px;
}
/* 角标统一规格：半透明语义底 + 1px 同色描边 + 11.5px/500 */
.cur-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--warning) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--warning-soft);
  color: var(--warning);
  margin-left: 4px;
  font-family: var(--mono);
}
.silent-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-2);
  margin-left: 4px;
  font-family: var(--mono);
}

/* 空状态 */
.empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-muted);
  font-size: 13px;
}
.empty-ic {
  font-size: 32px;
  opacity: 0.4;
}

/* 侧栏卡片 */
.side-title {
  font-weight: 600;
  color: var(--text-1);
  margin-bottom: 10px;
  font-size: 13px;
}
.ring-card {
  display: flex;
  align-items: center;
  gap: 14px;
}
.ring-wrap {
  position: relative;
  width: 120px;
  height: 120px;
  flex-shrink: 0;
}
.ring-wrap.counting::after {
  content: "";
  position: absolute;
  inset: -6px;
  border-radius: 50%;
  border: 2px solid var(--primary);
  animation: ringPulse 1.6s ease-out infinite;
}
.ring-wrap.orchestrating::after {
  content: "";
  position: absolute;
  inset: -6px;
  border-radius: 50%;
  border: 2px solid var(--success);
  animation: ringPulse 1.6s ease-out infinite;
}
/* 重试状态不再使用无限扩散/旋转动画：倒计时与进度环均由后端剩余时间驱动，避免视觉周期与真实节奏脱节 */
.ring-wrap.off {
  opacity: 0.5;
}
@keyframes ringPulse {
  0% {
    opacity: 0.55;
    transform: scale(1);
  }
  100% {
    opacity: 0;
    transform: scale(1.16);
  }
}
.ring {
  width: 120px;
  height: 120px;
  transform: rotate(-90deg);
}
.ring-bg {
  fill: none;
  stroke: var(--border);
  stroke-width: 10;
}
.ring-fg {
  fill: none;
  stroke: var(--primary);
  stroke-width: 10;
  stroke-linecap: round;
  transition: stroke-dashoffset 0.9s linear;
}
.ring-orchestrating {
  stroke: var(--success);
}
.ring-retrying {
  stroke: var(--warning);
  /* 进度环由剩余时间驱动（0.5s 线性过渡），不再用无限旋转动画 */
  transition: stroke-dashoffset 0.5s linear;
}
.ring-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}
.ring-num {
  font-size: 24px;
  font-weight: 600;
  color: var(--text-1);
  font-family: var(--mono);
  line-height: 1;
  font-variant-numeric: tabular-nums;
}
.ring-num.muted {
  color: var(--text-muted);
}
.ring-num.warn {
  color: var(--warning);
}
.ring-unit {
  font-size: 14px;
  color: var(--text-muted);
  margin-left: 2px;
}
.ring-label {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 4px;
}
.ring-icon-static {
  color: var(--success);
}
.ring-meta {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.rm-row {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-muted);
}
.rm-row b {
  color: var(--text-1);
  font-weight: 600;
}
.rm-row b.ok {
  color: var(--success);
}
.rm-row b.warn {
  color: var(--warning);
}
.rm-row b.muted {
  color: var(--text-muted);
}

/* 编排统计 */
.stats-card {
  padding: 10px 14px;
}
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}
.stat-item {
  text-align: center;
}
.stat-val {
  font-size: 18px;
  font-weight: 600;
  font-family: var(--mono);
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}
.stat-val.ok {
  color: var(--success);
}
.stat-val.danger {
  color: var(--danger);
}
.stat-val.muted {
  color: var(--text-muted);
}
.stat-label {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
}
.stat-duration {
  text-align: center;
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 8px;
  font-family: var(--mono);
}

/* 通道分布 */
.aisle-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.aisle-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background 0.12s;
  position: relative;
}
.aisle-bar:hover {
  background: var(--surface-2);
}
.aisle-bar.active {
  background: var(--primary-soft);
}
.aisle-bar.current {
  background: var(--warning-soft);
  border: 1px solid var(--warning);
  box-shadow: 0 0 0 2px rgba(var(--warning-rgb, 245, 158, 11), 0.15);
  animation: aisleCurrentPulse 2s ease-in-out infinite;
}
@keyframes aisleCurrentPulse {
  0%, 100% {
    box-shadow: 0 0 0 2px rgba(245, 158, 11, 0.15);
  }
  50% {
    box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.25);
  }
}
.aisle-name {
  width: 44px;
  font-size: 12px;
  flex-shrink: 0;
}
.aisle-track {
  flex: 1;
  height: 8px;
  background: var(--surface-3);
  border-radius: 4px;
  overflow: hidden;
}
.aisle-fill {
  display: block;
  height: 100%;
  background: var(--primary);
  border-radius: 4px;
  transition: width 0.5s;
}
.aisle-bar.current .aisle-fill {
  background: var(--warning);
}
.aisle-count {
  width: 22px;
  text-align: right;
  font-size: 12px;
  color: var(--text-2);
  font-family: var(--mono);
  flex-shrink: 0;
}
.aisle-tasks {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--warning) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--warning-soft);
  color: var(--warning);
  font-family: var(--mono);
  flex-shrink: 0;
  min-width: 16px;
  text-align: center;
}
.aisle-cur-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--warning) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--warning-soft);
  color: var(--warning);
  flex-shrink: 0;
  animation: aisleTagPulse 1.5s ease-in-out infinite;
}
.aisle-pre-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--info) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--info-soft);
  color: var(--info);
  flex-shrink: 0;
  animation: aisleTagPulse 1.5s ease-in-out infinite;
}
.aisle-silent-tag {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-2);
  flex-shrink: 0;
}
@keyframes aisleTagPulse {
  0%, 100% {
    opacity: 1;
  }
  50% {
    opacity: 0.6;
  }
}
.side-empty {
  font-size: 12px;
  color: var(--text-muted);
  padding: 8px 0;
}
.chan-legend {
  display: flex;
  gap: 12px;
  margin-top: 10px;
  font-size: 11px;
  color: var(--text-muted);
  flex-wrap: wrap;
}
.chan-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.lg {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.lg.current {
  background: var(--warning);
}
.lg.silent {
  background: var(--text-muted);
  opacity: 0.5;
}
.lg.pending {
  background: var(--primary);
  opacity: 0.4;
}

/* 操作 */
.op-card .btn.block {
  width: 100%;
  margin-bottom: 8px;
}
.hint {
  font-size: 11px;
  color: var(--text-muted);
  margin: 4px 0 0;
}

/* 标签：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.tag {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.tag-primary {
  background: var(--primary-soft);
  color: var(--primary);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
}
.tag-warning {
  background: var(--warning-soft);
  color: var(--warning);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
}
.tag-info {
  background: var(--info-soft);
  color: var(--info);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
}

/* 按钮 */
.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: var(--radius);
  border: 1px solid var(--primary);
  background: var(--primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.12s ease, border-color 0.12s ease;
}
/* Linear 风格 hover：同色系平滑加深一档（color-mix 基于当前主题色，深浅主题表现一致） */
.btn:hover {
  background: color-mix(in srgb, var(--primary) 85%, #000);
  border-color: color-mix(in srgb, var(--primary) 85%, #000);
  color: #fff;
}
.btn.danger {
  background: var(--danger);
  border-color: var(--danger);
  color: #fff !important;
}
.btn.danger:hover {
  background: color-mix(in srgb, var(--danger) 85%, #000);
  border-color: color-mix(in srgb, var(--danger) 85%, #000);
  color: #fff !important;
}
.btn-mini {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  font-size: 12px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.12s;
}
.btn-mini:hover {
  border-color: var(--primary);
  color: var(--primary);
}
.btn-mini.active {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary);
}
.btn-mini.danger {
  color: var(--danger);
  border-color: var(--danger);
}
.btn-mini.danger:hover {
  background: var(--danger);
  color: #fff;
}
.btn-mini:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.spin {
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* Toast */
.toasts {
  position: fixed;
  right: 18px;
  bottom: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  z-index: 1000;
}
.toast {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 200px;
  max-width: 340px;
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--surface);
  border: 1px solid var(--border);
  box-shadow: var(--shadow-md);
  font-size: 13px;
  color: var(--text-1);
  animation: toastIn 0.18s ease;
}
.toast.success {
  border-left: 3px solid var(--success);
}
.toast.error {
  border-left: 3px solid var(--danger);
}
.toast.info {
  border-left: 3px solid var(--primary);
}
.toast-x {
  margin-left: auto;
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
}
@keyframes toastIn {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
}
/* ===== 移动端适配 ===== */
@media (max-width: 900px) {
  /* 放弃「固定高度 + 内部滚动」的桌面模式，改为整页自然流：
     否则单列 grid 两行会分摊固定高度，订单表格区被侧栏挤压塌陷 */
  .pool-view {
    height: auto;
    min-height: 100%;
  }
  /* 主区 + 右侧栏 → 单列堆叠（侧栏落到主表格下方） */
  .layout {
    grid-template-columns: minmax(0, 1fr) !important;
    flex: none;
  }
  /* 订单表格不再吃剩余高度，自给上限内部滚动，保证一定可见 */
  .table-card {
    flex: none;
  }
  .tbl-scroll {
    flex: none;
    max-height: 58vh;
    min-height: 220px;
  }
  .side {
    max-height: none !important;
    overflow: visible;
  }
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr)) !important;
    gap: 8px !important;
  }
}
</style>
