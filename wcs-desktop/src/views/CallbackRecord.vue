<template>
  <div class="callback-page">
    <!-- ========== 顶部：统计 + 筛选（与任务监控页同一套视觉） ========== -->
    <div class="head card">
      <div class="stats">
        <button class="stat" :class="{ on: !statusFilter }" @click="statusFilter = ''; page = 1">
          <span class="num">{{ statusCounts.total }}</span>
          <span class="lbl">回调总数</span>
        </button>
        <button
          class="stat s-sending"
          :class="{ on: statusFilter === 'SENDING' }"
          @click="toggleStatus('SENDING')"
        >
          <span class="num">{{ statusCounts.SENDING || 0 }}</span>
          <span class="lbl">发送中</span>
        </button>
        <button
          class="stat s-pending"
          :class="{ on: statusFilter === 'PENDING' }"
          @click="toggleStatus('PENDING')"
        >
          <span class="num">{{ statusCounts.PENDING || 0 }}</span>
          <span class="lbl">待重试</span>
        </button>
        <button
          class="stat s-failed"
          :class="{ on: statusFilter === 'FAILED' }"
          @click="toggleStatus('FAILED')"
        >
          <span class="num">{{ statusCounts.FAILED || 0 }}</span>
          <span class="lbl">业务失败</span>
        </button>
        <button
          class="stat s-success"
          :class="{ on: statusFilter === 'SUCCESS' }"
          @click="toggleStatus('SUCCESS')"
        >
          <span class="num">{{ statusCounts.SUCCESS || 0 }}</span>
          <span class="lbl">成功</span>
        </button>
        <button
          class="stat s-abandoned"
          :class="{ on: statusFilter === 'ABANDONED' }"
          @click="toggleStatus('ABANDONED')"
        >
          <span class="num">{{ statusCounts.ABANDONED || 0 }}</span>
          <span class="lbl">已放弃</span>
        </button>
      </div>

      <div class="filters">
        <div class="date-range">
          <input type="datetime-local" step="1" v-model="startTime" class="inp-date" title="开始时间" @change="doSearch" />
          <span class="sep">—</span>
          <input type="datetime-local" step="1" v-model="endTime" class="inp-date" title="结束时间" @change="doSearch" />
        </div>
        <select v-model="statusFilter" class="inp-sel" @change="doSearch">
          <option v-for="s in statusOptions" :key="s.key" :value="s.key">{{ s.label }}</option>
        </select>
        <div class="search">
          <Search :size="15" />
          <input v-model="keyword" class="inp-search" placeholder="搜索任务编号" @keyup.enter="doSearch" />
        </div>
        <button v-if="hasFilter" class="btn btn-ghost" @click="resetFilter">
          <RotateCcw :size="14" /> 重置
        </button>
        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 5, 10, 30]"
          :loading="loading"
          :last-update="lastUpdate"
          @refresh="doSearch"
        />
      </div>
    </div>

    <!-- ========== 表格 ========== -->
    <div class="table-wrap" :class="{ 'is-empty': !pagedRows.length }">
      <table class="data-table">
        <thead>
          <tr>
            <th style="width:50px">#</th>
            <th style="width:160px">任务编号</th>
            <th style="width:80px">任务状态</th>
            <th style="width:120px">回调状态</th>
            <th style="width:70px">重试</th>
            <th style="width:165px">下次重试</th>
            <th style="width:260px">最近错误</th>
            <th style="width:165px">创建时间</th>
            <th style="width:80px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(row, idx) in pagedRows"
            :key="row.id"
            :class="{ 'row-fail': row.retryStatus === 'PENDING', 'row-abandoned': row.retryStatus === 'ABANDONED' }"
            @dblclick="openDetail(row)"
          >
            <td class="td-mono">{{ (page - 1) * pageSize + idx + 1 }}</td>
            <td class="td-mono">{{ row.taskNo }}</td>
            <td>
              <span class="tag">{{ row.taskStatus }}</span>
            </td>
            <td>
              <span class="badge" :style="{ background: statusStyle(row.retryStatus).bg, color: statusStyle(row.retryStatus).fg }">
                {{ statusStyle(row.retryStatus).label }}
              </span>
            </td>
            <td class="td-mono">
              <span :class="{ 'retry-over': row.retryCount >= row.maxRetries }">
                {{ row.retryCount }} / {{ row.maxRetries }}
              </span>
            </td>
            <td class="td-mono td-time">{{ formatTime(row.nextRetryTime) || '-' }}</td>
            <td class="td-err" :title="row.lastError || undefined">{{ truncate(row.lastError, 60) }}</td>
            <td class="td-mono td-time">{{ formatTime(row.createTime) }}</td>
            <td>
              <div class="op-cell">
                <button class="btn-icon" title="查看详情" @click="openDetail(row)">
                  <FileText :size="14" />
                </button>
                <button
                  v-if="row.retryStatus === 'ABANDONED' || row.retryStatus === 'PENDING' || row.retryStatus === 'FAILED'"
                  class="btn-icon btn-icon-primary"
                  title="立即重试"
                  @click.stop="doRetry(row)"
                  :disabled="retryingId === row.id"
                >
                  <RotateCw :size="14" :class="{ spinning: retryingId === row.id }" />
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <EmptyState v-if="!pagedRows.length" title="暂无回调记录" />
    </div>

    <!-- ========== 分页 ========== -->
    <Pagination v-model:page="page" v-model:pageSize="pageSize" :total="filteredTotal" :all-value="PAGE_SIZE_ALL" />

    <!-- ========== 详情抽屉 ========== -->
    <Drawer v-model:open="drawerOpen">
      <template #title>回调记录 #{{ detailRow?.id }}</template>
      <div class="meta-grid">
        <div class="meta-item">
          <span class="meta-lbl">任务编号</span>
          <span class="meta-val">{{ detailRow?.taskNo }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">任务状态</span>
          <span class="meta-val">{{ detailRow?.taskStatus }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">回调状态</span>
          <span class="badge" :style="{ background: statusStyle(detailRow?.retryStatus || '').bg, color: statusStyle(detailRow?.retryStatus || '').fg }">
            {{ statusStyle(detailRow?.retryStatus || '').label }}
          </span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">重试次数</span>
          <span class="meta-val">{{ detailRow?.retryCount }} / {{ detailRow?.maxRetries }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">下次重试</span>
          <span class="meta-val">{{ formatTime(detailRow?.nextRetryTime || null) || '—' }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">创建时间</span>
          <span class="meta-val">{{ formatTime(detailRow?.createTime || null) }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">更新时间</span>
          <span class="meta-val">{{ formatTime(detailRow?.updateTime || null) }}</span>
        </div>
      </div>

      <div class="tabs">
        <button :class="{ active: detailTab === 'payload' }" @click="detailTab = 'payload'">请求体</button>
        <button :class="{ active: detailTab === 'error' }" @click="detailTab = 'error'">错误信息</button>
      </div>
      <div class="tab-content">
        <div v-if="detailTab === 'payload'">
          <pre v-if="payloadJson" class="code-block">{{ payloadJson }}</pre>
          <EmptyState v-else size="sm" title="无请求体数据" />
          <button v-if="payloadJson" class="btn btn-sm btn-ghost" @click="copyText(payloadJson)">
            <component :is="copied ? Check : Copy" :size="13" /> {{ copied ? '已复制' : '复制' }}
          </button>
        </div>
        <div v-if="detailTab === 'error'">
          <pre v-if="detailRow?.lastError" class="code-block code-block-err">{{ detailRow?.lastError }}</pre>
          <EmptyState v-else size="sm" title="无错误信息" />
        </div>
      </div>
    </Drawer>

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

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from "vue";
import { RotateCcw, Copy, FileText, RotateCw, Check, Search } from "lucide-vue-next";
import { getCallbacks, resetCallbackRetry } from "@/api/ops";
import type { CallbackItem, CallbackResponse } from "@/types";
import { CALLBACK_STATUS_MAP } from "@/types";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import Pagination from "@/components/Pagination.vue";
import ToastHost from "@/components/ToastHost.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import EmptyState from "@/components/EmptyState.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { useCopy } from "@/composables/useCopy";
import { toast } from "@/composables/useToast";
import { useClientPaging, PAGE_SIZE_ALL } from "@/composables/useClientPaging";

const { copied, copy: copyText } = useCopy();

// ==================== 筛选 ====================
const keyword = ref("");
const statusFilter = ref("");
const startTime = ref(todayStart());
const endTime = ref(todayEnd());
const loading = ref(false);
const lastUpdate = ref("");
/** 自动刷新间隔（秒），0 = 关闭自动刷新 */
const pollInterval = ref(0);
const offline = ref(false);
const errorMsg = ref("");
/** 是否偏离默认筛选：控制“重置”按钮显隐 */
const hasFilter = computed(() => !!keyword.value || !!statusFilter.value);

/** 点击统计卡切换状态筛选（再次点击取消） */
function toggleStatus(s: string) {
  statusFilter.value = statusFilter.value === s ? "" : s;
  page.value = 1;
}

const statusOptions = [
  { key: "", label: "全部" },
  ...Object.entries(CALLBACK_STATUS_MAP).map(([k, v]) => ({ key: k, label: v.label })),
];

// ==================== 数据 ====================
const data = ref<CallbackResponse>({ total: 0, callbacks: [] });

const filteredRows = computed(() => {
  let rows = data.value.callbacks ?? [];
  if (keyword.value) {
    const kw = keyword.value.toLowerCase();
    rows = rows.filter((r: CallbackItem) => r.taskNo?.toLowerCase().includes(kw));
  }
  if (statusFilter.value) {
    rows = rows.filter((r: CallbackItem) => r.retryStatus === statusFilter.value);
  }
  return rows;
});

const { page, pageSize, paged: pagedRows, total: filteredTotal } = useClientPaging(filteredRows, 20);

const statusCounts = computed(() => {
  const list = data.value.callbacks ?? [];
  const map: Record<string, number> = { total: list.length };
  for (const r of list) {
    const s = r.retryStatus ?? "UNKNOWN";
    map[s] = (map[s] || 0) + 1;
  }
  return map;
});

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 重试 ====================
const retryingId = ref<number | null>(null);
async function doRetry(row: CallbackItem) {
  const ok = await confirm({
    title: "重试回调",
    message: `确定立即重试回调 #${row.id}（${row.taskNo}）吗？`,
  });
  if (!ok) return;
  retryingId.value = row.id;
  try {
    await resetCallbackRetry(row.id);
    await fetchData();
  } catch {
    toast("error", "重试失败");
  } finally {
    retryingId.value = null;
  }
}

// ==================== 详情 ====================
const detailRow = ref<CallbackItem | null>(null);

// v-model:open 桥接 detailRow
const drawerOpen = computed({
  get: () => detailRow.value !== null,
  set: (v) => { if (!v) detailRow.value = null; },
});
const detailTab = ref("payload");

const payloadJson = computed(() => {
  if (!detailRow.value?.payloadJson) return "";
  try {
    return JSON.stringify(JSON.parse(detailRow.value.payloadJson), null, 2);
  } catch {
    return detailRow.value.payloadJson;
  }
});

function openDetail(row: CallbackItem) {
  detailRow.value = row;
  detailTab.value = "payload";
  nextTick(() => {
    const handler = (e: KeyboardEvent) => { if (e.key === "Escape") detailRow.value = null; };
    document.addEventListener("keydown", handler, { once: true });
  });
}

// ==================== 工具 ====================
function formatTime(v: any): string {
  if (!v) return "";
  if (typeof v === "string") return v.replace("T", " ").substring(0, 19);
  if (Array.isArray(v)) {
    const [y, m, d, hh, mm, ss] = v;
    const pad = (n: number) => String(n).padStart(2, "0");
    return `${y}-${pad(m)}-${pad(d)} ${pad(hh || 0)}:${pad(mm || 0)}:${pad(ss || 0)}`;
  }
  return String(v);
}

function truncate(s: string | null, max: number): string {
  if (!s) return "-";
  return s.length > max ? s.substring(0, max) + "…" : s;
}

function statusStyle(s: string) {
  const m = CALLBACK_STATUS_MAP[s] || { label: s, color: "#6b7280" };
  // 由 color 推导 bg/fg：bg 是浅色版，fg 直接用 color
  const colorToBg: Record<string, string> = {
    "#f59e0b": "var(--warning-soft)",
    "#ef4444": "var(--danger-soft)",
    "#22c55e": "var(--success-soft)",
    "#6b7280": "var(--surface-3)",
  };
  return { label: m.label, bg: colorToBg[m.color] || "var(--surface-2)", fg: m.color };
}

function pad2(n: number) {
  return String(n).padStart(2, "0");
}
/** 指定日期 + 时分秒，转 datetime-local 需要的本地格式 */
function dayTime(d: Date, h: number, m: number, s: number) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}T${pad2(h)}:${pad2(m)}:${pad2(s)}`;
}
function todayStart() {
  return dayTime(new Date(), 0, 0, 0);
}
function todayEnd() {
  return dayTime(new Date(), 23, 59, 59);
}

function resetFilter() {
  keyword.value = "";
  statusFilter.value = "";
  startTime.value = todayStart();
  endTime.value = todayEnd();
  page.value = 1;
  fetchData();
}

// ==================== 请求 ====================
async function fetchData() {
  loading.value = true;
  try {
    const p: any = { limit: 200 };
    if (keyword.value) p.taskNo = keyword.value;
    if (statusFilter.value) p.status = statusFilter.value;
    if (startTime.value) p.startTime = startTime.value;
    if (endTime.value) p.endTime = endTime.value;
    data.value = await getCallbacks(p);
    lastUpdate.value = new Date().toLocaleTimeString();
    offline.value = false;
    errorMsg.value = "";
  } catch (e: any) {
    // 离线：保留最后一次成功数据供只读查看；仅进入离线态时报一次错，避免轮询刷屏
    if (!offline.value) toast("error", e?.message || "加载回调记录失败");
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

function doSearch() {
  page.value = 1;
  fetchData();
}

// ==================== 轮询 ====================
let timer: number | undefined;

function startTimer() {
  stopTimer();
  if (pollInterval.value <= 0) return;
  timer = window.setInterval(fetchData, pollInterval.value * 1000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
  timer = undefined;
}
watch(pollInterval, startTimer);

onMounted(() => {
  fetchData();
  startTimer();
});
onBeforeUnmount(stopTimer);
</script>

<style scoped>
/* ====== 页面壳 ====== */
.callback-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  color: var(--text);
  height: 100%;
}

/* ====== 筛选栏 ====== */
.inp-date {
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 8px;
  font-size: 13px;
  background: var(--surface);
  color: var(--text);
  width: 200px;
  color-scheme: dark;
}
.inp-sel {
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 8px;
  font-size: 13px;
  background: var(--surface);
  color: var(--text);
  width: 130px;
  cursor: pointer;
}
.sep { color: var(--text-muted); font-size: 12px; }

.btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  border: 1px solid var(--border);
  transition: 0.15s;
}
.btn-primary {
  background: var(--primary);
  color: #fff;
  border-color: var(--primary);
}
.btn-primary:hover { opacity: 0.9; }
.btn-ghost {
  background: var(--surface);
  color: var(--text);
}
.btn-ghost:hover { background: var(--primary-soft); border-color: var(--primary); color: var(--primary); }
.btn-sm { font-size: 12px; padding: 4px 10px; }

/* ====== 顶栏：统计 + 筛选（与任务监控页同一套视觉） ====== */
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
  font-variant-numeric: tabular-nums;
  color: var(--text);
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-sending .num { color: #f59e0b; }
.stat.s-pending .num { color: #ef4444; }
.stat.s-failed .num { color: #ef4444; }
.stat.s-success .num { color: #22c55e; }
.stat.s-abandoned .num { color: #6b7280; }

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
  left: 9px;
  color: var(--text-muted);
  pointer-events: none;
}
.inp-search {
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 8px 5px 30px;
  font-size: 13px;
  background: var(--surface-2);
  color: var(--text);
  width: 180px;
}

/* ====== 表格 ====== */
.table-wrap {
  flex: 1;
  min-height: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: auto;
  background: var(--surface);
}
.table-wrap.is-empty {
  display: flex;
  flex-direction: column;
}
/* 空态占满剩余空间，实现垂直居中 */
.table-wrap.is-empty > .empty-state {
  flex: 1;
}
.data-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.data-table th {
  background: var(--surface-2);
  padding: 9px 12px;
  text-align: center;
  vertical-align: middle;
  font-weight: 600;
  color: var(--text-muted);
  font-size: 12px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
  position: sticky;
  top: 0;
  z-index: 1;
}
.data-table td {
  text-align: center;
  vertical-align: middle;
  padding: 8px 12px;
  border-bottom: 1px solid var(--border);
}

.row-fail { background: var(--danger-soft); }
.row-fail:hover { background: var(--danger-soft); filter: brightness(0.92); }
.row-abandoned { background: var(--surface-2); }
.data-table tbody tr:hover { background: var(--surface-3); }

.td-mono { font-family: monospace; font-size: 12px; }
.td-time { white-space: nowrap; }
.td-err {
  font-size: 12px;
  color: #ef4444;
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 标签基础规格与全局 .badge 一致：半透明底 + 1px 同色描边 */
.tag {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  background: var(--surface-3);
  color: var(--text-2);
}
/* .badge 基础规格统一走全局 style.css */
.retry-over { color: #ef4444; font-weight: 600; }

.op-cell {
  display: flex;
  gap: 4px;
  justify-content: center;
}
.btn-icon {
  border: 1px solid var(--border);
  background: var(--surface);
  border-radius: 6px;
  padding: 4px 6px;
  cursor: pointer;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  transition: 0.15s;
}
.btn-icon:hover { border-color: var(--primary); color: var(--primary); background: var(--primary-soft); }
.btn-icon-primary { color: var(--primary); }
.btn-icon:disabled { opacity: 0.5; cursor: not-allowed; }

.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-bottom: 16px;
}
.meta-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.meta-lbl { font-size: 11px; color: var(--text-muted); }
.meta-val { font-size: 13px; font-weight: 500; }

.tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 10px;
  border-bottom: 1px solid var(--border);
  padding-bottom: 8px;
}
.tabs button {
  padding: 6px 16px;
  border: none;
  background: none;
  cursor: pointer;
  font-size: 13px;
  color: var(--text-muted);
  border-radius: 6px;
  transition: 0.15s;
}
.tabs button.active {
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
}

.code-block {
  background: var(--surface-3);
  color: var(--text);
  padding: 12px;
  border-radius: var(--radius);
  font-size: 12px;
  font-family: monospace;
  overflow: auto;
  max-height: 400px;
  white-space: pre-wrap;
  word-break: break-all;
  border: 1px solid var(--border);
}
.code-block-err { background: #7f1d1d; color: #fca5a5; }

.date-range {
  display: flex;
  align-items: center;
  gap: 6px;
}
/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  .meta-grid {
    grid-template-columns: 1fr !important;
  }
  /* KPI 双列排布：避免 flex:1 六项被压成细条 */
  .kpi-item {
    flex: 1 1 45%;
  }
}
</style>
