<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from "vue";
import { RefreshCw, Search, Trash2, Zap, X, AlertTriangle, Filter } from "lucide-vue-next";
import { getOrderPool, cancelPoolOrder, forceOrchestrate, clearPool } from "@/api/ops";
import type { OrderPoolSnapshot, PooledOrder, OrderStatus } from "@/types";
import { ORDER_STATUS_TEXT, ORDER_STATUS_ORDER } from "@/types";

// ===== 数据 =====
const snapshot = ref<OrderPoolSnapshot | null>(null);
const loading = ref(false);
const offline = ref(false);
const lastError = ref<string | null>(null);
const lastUpdate = ref<number | null>(null);

// ===== 筛选 =====
const statusFilter = ref<OrderStatus | "ALL">("ALL");
const aisleFilter = ref<string | null>(null);
const keyword = ref("");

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
const confirmText = ref("");
const confirmDanger = ref(false);
const confirmBusy = ref(false);
let confirmAction: (() => Promise<void>) | null = null;
function askConfirm(opts: {
  title: string;
  text: string;
  danger?: boolean;
  onOk: () => Promise<void>;
}) {
  confirmTitle.value = opts.title;
  confirmText.value = opts.text;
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
    lastUpdate.value = Date.now();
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

// ===== 每秒 tick（驱动相对时间与倒计时环平滑） =====
const tick = ref(Date.now());
let tickTimer: number | null = null;

onMounted(() => {
  load();
  startTimer();
  tickTimer = window.setInterval(() => {
    tick.value = Date.now();
  }, 1000);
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
  return orders.value.filter((o) => {
    if (statusFilter.value !== "ALL" && o.status !== statusFilter.value) return false;
    if (aisleFilter.value && o.aisle !== aisleFilter.value) return false;
    if (kw) {
      const hay = `${o.taskNo} ${o.aisle ?? ""} ${o.from ?? ""} ${o.to ?? ""} ${o.taskType} ${o.priority}`.toLowerCase();
      if (!hay.includes(kw)) return false;
    }
    return true;
  });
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
  if (!s.counting) return s.remainingSeconds;
  const elapsed = lastUpdate.value ? Math.floor((tick.value - lastUpdate.value) / 1000) : 0;
  return Math.max(0, s.remainingSeconds - elapsed);
});
const ringPct = computed(() => {
  const s = snapshot.value;
  if (!s || !s.accumulationSeconds) return 0;
  return Math.max(0, Math.min(100, (displayRemaining.value / s.accumulationSeconds) * 100));
});
const ringOffset = computed(() => C * (1 - ringPct.value / 100));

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
  return o.status === "POOLING" || o.status === "FAILED";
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
    text: `确认取消订单 ${o.taskNo} 吗？该订单将移出蓄单池。`,
    danger: true,
    onOk: async () => {
      await runOp(() => cancelPoolOrder(o.taskNo), "已取消");
    },
  });
}
function onForce() {
  askConfirm({
    title: "立即编排",
    text: "确认立即对蓄单池执行一次编排（忽略蓄单倒计时）？",
    onOk: async () => {
      await runOp(forceOrchestrate, "已触发编排");
    },
  });
}
function onClear() {
  askConfirm({
    title: "清空蓄单池",
    text: "此操作将丢弃蓄单池内所有订单且不可恢复，确认清空？",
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
  const aisles = Object.entries(aisleMap).map(([aisle, count]) => ({ aisle, count }));
  return {
    currentSize: orders.length,
    totalPooledCount: 38,
    aisleCount: aisles.length,
    counting: true,
    remainingSeconds: 8,
    accumulationSeconds: 15,
    timerEnabled: true,
    maxActiveChannels: 4,
    activeChannels: ["A-01", "A-02"],
    silentChannels: ["A-03", "A-04"],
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
            <div class="kpi-num ok">{{ snapshot?.activeChannels?.length ?? 0 }}</div>
            <div class="kpi-label">活跃通道</div>
          </div>
          <div class="kpi">
            <div class="kpi-num muted">{{ snapshot?.silentChannels?.length ?? 0 }}</div>
            <div class="kpi-label">静默通道</div>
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

          <div class="tbl-scroll">
            <table class="tbl" v-if="filtered.length">
              <thead>
                <tr>
                  <th style="width: 96px">状态</th>
                  <th>任务单号</th>
                  <th style="width: 76px">类型</th>
                  <th style="width: 70px">巷道</th>
                  <th>路径</th>
                  <th style="width: 56px">优先级</th>
                  <th style="width: 150px">入池时间</th>
                  <th style="width: 72px">操作</th>
                </tr>
              </thead>
              <tbody>
                <template v-for="o in filtered" :key="o.taskNo">
                  <tr class="order-row" :class="rowClass(o.status)">
                    <td>
                      <span class="s-dot" :class="statusDotClass(o.status)"></span
                      >{{ ORDER_STATUS_TEXT[o.status as OrderStatus] ?? o.status }}
                    </td>
                    <td class="mono" :class="{ danger: o.status === 'FAILED' }">{{ o.taskNo }}</td>
                    <td><span class="tag" :class="typeClass(o.taskType)">{{ typeText(o.taskType) }}</span></td>
                    <td class="mono">{{ o.aisle ?? "--" }}</td>
                    <td class="path">
                      <span class="mono">{{ o.from ?? "--" }}</span>
                      <span class="arrow">→</span>
                      <span class="mono">{{ o.to ?? "--" }}</span>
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
                    <td colspan="8">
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
          <div class="ring-wrap" :class="{ counting: snapshot?.counting }">
            <svg viewBox="0 0 120 120" class="ring">
              <circle class="ring-bg" cx="60" cy="60" :r="R" />
              <circle
                class="ring-fg"
                cx="60"
                cy="60"
                :r="R"
                :stroke-dasharray="C"
                :stroke-dashoffset="ringOffset"
              />
            </svg>
            <div class="ring-center">
              <div class="ring-num">{{ displayRemaining }}<span class="ring-unit">s</span></div>
              <div class="ring-label">{{ snapshot?.counting ? "蓄单倒计时" : "待命" }}</div>
            </div>
          </div>
          <div class="ring-meta">
            <div class="rm-row">
              <span>状态</span>
              <b :class="snapshot?.counting ? 'ok' : 'muted'">{{
                snapshot?.counting ? "蓄单中" : "就绪"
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
              <span>最大活跃通道</span>
              <b>{{ snapshot?.maxActiveChannels ?? 0 }}</b>
            </div>
          </div>
        </div>

        <!-- 通道分布 -->
        <div class="card aisle-card">
          <div class="side-title">通道分布</div>
          <div v-if="aisleBars.length" class="aisle-list">
            <div
              v-for="a in aisleBars"
              :key="a.aisle"
              class="aisle-bar"
              :class="{ active: aisleFilter === a.aisle, hot: snapshot?.activeChannels?.includes(a.aisle) }"
              @click="toggleAisle(a.aisle)"
            >
              <span class="aisle-name mono">{{ a.aisle }}</span>
              <span class="aisle-track"><span class="aisle-fill" :style="{ width: a.pct + '%' }"></span></span>
              <span class="aisle-count">{{ a.count }}</span>
            </div>
          </div>
          <div v-else class="side-empty">暂无通道数据</div>
          <div class="chan-legend">
            <span><i class="lg hot"></i>活跃通道 {{ snapshot?.activeChannels?.length ?? 0 }}</span>
            <span><i class="lg silent"></i>静默 {{ snapshot?.silentChannels?.length ?? 0 }}</span>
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
    <div v-if="confirmOpen" class="modal-mask" @click.self="!confirmBusy && (confirmOpen = false)">
      <div class="modal" :class="{ danger: confirmDanger }">
        <div class="modal-title">
          <AlertTriangle v-if="confirmDanger" :size="17" class="mt-ic" />
          {{ confirmTitle }}
          <button class="modal-x" :disabled="confirmBusy" @click="confirmOpen = false">
            <X :size="15" />
          </button>
        </div>
        <div class="modal-body">{{ confirmText }}</div>
        <div class="modal-actions">
          <button class="btn-mini" :disabled="confirmBusy" @click="confirmOpen = false">取消</button>
          <button class="btn-mini danger" :disabled="confirmBusy" @click="doConfirm">
            {{ confirmBusy ? "处理中…" : "确认" }}
          </button>
        </div>
      </div>
    </div>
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
  box-shadow: var(--shadow-sm);
  padding: 12px 14px;
  text-align: center;
}
.kpi.clickable {
  cursor: pointer;
}
.kpi.clickable:hover {
  border-color: var(--primary);
}
.kpi-num {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-1);
  font-family: var(--mono);
}
.kpi-num.ok {
  color: var(--success);
}
.kpi-num.muted {
  color: var(--text-muted);
}
.kpi-label {
  font-size: 12px;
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
  padding: 5px 10px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  cursor: pointer;
  font-size: 12px;
  color: var(--text-2);
  transition: all 0.12s;
}
.chip:hover {
  border-color: var(--primary);
}
.chip.active {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary);
  font-weight: 600;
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
  border-radius: 999px;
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
  padding: 6px 10px 6px 28px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--text-1);
  font-size: 13px;
  width: 200px;
  outline: none;
}
.search input:focus {
  border-color: var(--primary);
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
  padding: 5px 8px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--text-1);
  font-size: 12px;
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
.tbl {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.tbl th {
  text-align: center;
  vertical-align: middle;
  padding: 9px 10px;
  color: var(--text-muted);
  font-weight: 600;
  border-bottom: 1px solid var(--border);
  background: var(--surface-2);
  position: sticky;
  top: 0;
  z-index: 1;
  white-space: nowrap;
}
.tbl td {
  text-align: center;
  vertical-align: middle;
  padding: 8px 10px;
  border-bottom: 1px solid var(--border);
  color: var(--text-1);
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

/* 空状态 */
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 48px 0;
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
.ring-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}
.ring-num {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-1);
  font-family: var(--mono);
  line-height: 1;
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
.rm-row b.muted {
  color: var(--text-muted);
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
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.12s;
}
.aisle-bar:hover {
  background: var(--surface-2);
}
.aisle-bar.active {
  background: var(--primary-soft);
}
.aisle-name {
  width: 50px;
  font-size: 12px;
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
.aisle-bar.hot .aisle-fill {
  background: var(--success);
}
.aisle-count {
  width: 26px;
  text-align: right;
  font-size: 12px;
  color: var(--text-2);
  font-family: var(--mono);
}
.side-empty {
  font-size: 12px;
  color: var(--text-muted);
  padding: 8px 0;
}
.chan-legend {
  display: flex;
  gap: 14px;
  margin-top: 10px;
  font-size: 11px;
  color: var(--text-muted);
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
.lg.hot {
  background: var(--success);
}
.lg.silent {
  background: var(--text-muted);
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

/* 标签 */
.tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
}
.tag-primary {
  background: var(--primary-soft);
  color: var(--primary);
}
.tag-warning {
  background: var(--warning-soft);
  color: var(--warning);
}
.tag-info {
  background: var(--info-soft);
  color: var(--info);
}

/* 按钮 */
.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: 8px;
  border: 1px solid var(--primary);
  background: var(--primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 0.12s;
}
.btn:hover {
  opacity: 0.9;
}
.btn.danger {
  background: var(--danger);
  border-color: var(--danger);
  color: #fff !important;
}
.btn.danger:hover {
  background: var(--danger-600, #c91b1b);
  border-color: var(--danger-600, #c91b1b);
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
  border-radius: 8px;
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
.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2000;
}
.modal {
  width: 380px;
  max-width: 90vw;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  box-shadow: var(--shadow-md);
  padding: 16px 18px;
}
.modal.danger {
  border-top: 3px solid var(--danger);
}
.modal-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 700;
  color: var(--text-1);
  margin-bottom: 10px;
}
.mt-ic {
  color: var(--danger);
}
.modal-x {
  margin-left: auto;
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
}
.modal-body {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.6;
  margin-bottom: 16px;
}
.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
