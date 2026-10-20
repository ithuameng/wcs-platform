<template>
  <div class="callback-page">
    <!-- ========== 筛选栏 ========== -->
    <div class="filter-bar">
      <div class="date-range">
        <label class="lbl">日期范围</label>
        <input type="date" v-model="dateStart" class="inp-date" />
        <span class="sep">—</span>
        <input type="date" v-model="dateEnd" class="inp-date" />
      </div>
      <div class="status-chips">
        <button
          v-for="s in statusOptions"
          :key="s.key"
          class="chip"
          :class="{ active: statusFilter === s.key }"
          @click="statusFilter = statusFilter === s.key ? '' : s.key"
        >
          {{ s.label }}
        </button>
      </div>
      <div class="search-box">
        <Search :size="16" />
        <input
          v-model="keyword"
          placeholder="搜索任务编号..."
          class="inp-search"
          @keyup.enter="fetchData"
        />
        <button v-if="keyword" class="btn-clear" @click="keyword = ''; fetchData()">
          <X :size="14" />
        </button>
      </div>
      <button class="btn btn-primary" @click="fetchData">
        <Search :size="14" /> 查询
      </button>
      <button class="btn btn-ghost" @click="resetFilter">
        <RotateCcw :size="14" /> 重置
      </button>

      <div class="pull-right">
        <span class="meta-tag">活跃筛选 {{ activeFilterCount }}</span>
        <button class="btn btn-ghost" @click="fetchData" :disabled="loading">
          <RefreshCw :size="14" :class="{ spinning: loading }" /> 刷新
        </button>
      </div>
    </div>

    <!-- ========== KPI 摘要 ========== -->
    <div v-if="statusCounts" class="kpi-row">
      <div class="kpi-item">
        <div class="kpi-num">{{ statusCounts.total }}</div>
        <div class="kpi-label">回调总数</div>
      </div>
      <div class="kpi-item kpi-sending">
        <div class="kpi-num">{{ statusCounts.SENDING || 0 }}</div>
        <div class="kpi-label">发送中</div>
        <div class="kpi-bar" :style="{ width: pct(statusCounts.SENDING) + '%' }"></div>
      </div>
      <div class="kpi-item kpi-pending">
        <div class="kpi-num">{{ statusCounts.PENDING || 0 }}</div>
        <div class="kpi-label">待重试</div>
        <div class="kpi-bar kpi-bar-red" :style="{ width: pct(statusCounts.PENDING) + '%' }"></div>
      </div>
      <div class="kpi-item kpi-failed">
        <div class="kpi-num">{{ statusCounts.FAILED || 0 }}</div>
        <div class="kpi-label">业务失败</div>
        <div class="kpi-bar kpi-bar-red" :style="{ width: pct(statusCounts.FAILED) + '%' }"></div>
      </div>
      <div class="kpi-item kpi-success">
        <div class="kpi-num">{{ statusCounts.SUCCESS || 0 }}</div>
        <div class="kpi-label">成功</div>
        <div class="kpi-bar kpi-bar-green" :style="{ width: pct(statusCounts.SUCCESS) + '%' }"></div>
      </div>
      <div class="kpi-item kpi-abandoned">
        <div class="kpi-num">{{ statusCounts.ABANDONED || 0 }}</div>
        <div class="kpi-label">已放弃</div>
        <div class="kpi-bar kpi-bar-gray" :style="{ width: pct(statusCounts.ABANDONED) + '%' }"></div>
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
                <span class="dot" :style="{ background: statusStyle(row.retryStatus).fg }"></span>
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
      <div v-if="!pagedRows.length" class="empty">暂无回调记录</div>
    </div>

    <!-- ========== 分页 ========== -->
    <div class="pager">
      <span class="muted">共 {{ filteredRows.length }} 条</span>
      <select v-model.number="pageSize" class="select xs">
        <option :value="20">20/页</option>
        <option :value="50">50/页</option>
        <option :value="100">100/页</option>
        <option :value="9999">全部</option>
      </select>
      <button class="btn-mini" :disabled="page <= 1" @click="page = Math.max(1, page - 1)">上一页</button>
      <template v-for="(n, i) in pageList" :key="i">
        <span v-if="n === '…'" class="ellipsis">…</span>
        <button v-else class="btn-mini" :class="{ active: n === page }" @click="page = n as number">{{ n }}</button>
      </template>
      <button class="btn-mini" :disabled="page >= totalPages" @click="page = Math.min(totalPages, page + 1)">下一页</button>
    </div>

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
          <div v-else class="empty-sm">无请求体数据</div>
          <button v-if="payloadJson" class="btn btn-sm btn-ghost" @click="copyText(payloadJson)">
            <component :is="copied ? Check : Copy" :size="13" /> {{ copied ? '已复制' : '复制' }}
          </button>
        </div>
        <div v-if="detailTab === 'error'">
          <pre v-if="detailRow?.lastError" class="code-block code-block-err">{{ detailRow?.lastError }}</pre>
          <div v-else class="empty-sm">无错误信息</div>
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
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, nextTick } from "vue";
import { Search, RotateCcw, RefreshCw, Copy, FileText, RotateCw, Check } from "lucide-vue-next";
import { getCallbacks, resetCallbackRetry } from "@/api/ops";
import type { CallbackItem, CallbackResponse } from "@/types";
import { CALLBACK_STATUS_MAP } from "@/types";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { useCopy } from "@/composables/useCopy";

const { copied, copy: copyText } = useCopy();

// ==================== 筛选 ====================
const keyword = ref("");
const statusFilter = ref("");
const dateStart = ref(today());
const dateEnd = ref("");
const page = ref(1);
const pageSize = ref(20);
const loading = ref(false);
const lastUpdate = ref("");

const statusOptions = [
  { key: "", label: "全部" },
  ...Object.entries(CALLBACK_STATUS_MAP).map(([k, v]) => ({ key: k, label: v.label })),
];

const activeFilterCount = computed(() => {
  let n = 0;
  if (keyword.value) n++;
  if (statusFilter.value) n++;
  if (dateStart.value) n++;
  if (dateEnd.value) n++;
  return n;
});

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

const totalPages = computed(() => Math.max(1, Math.ceil(filteredRows.value.length / pageSize.value)));
const pagedRows = computed(() => {
  if (pageSize.value === 9999) return filteredRows.value;
  const start = (page.value - 1) * pageSize.value;
  return filteredRows.value.slice(start, start + pageSize.value);
});
const pageList = computed(() => {
  const total = totalPages.value;
  const cur = page.value;
  const arr: number[] = [];
  const push = (n: number) => {
    if (n >= 1 && n <= total && !arr.includes(n)) arr.push(n);
  };
  push(1);
  push(cur - 1);
  push(cur);
  push(cur + 1);
  push(total);
  arr.sort((a, b) => a - b);
  const out: (number | string)[] = [];
  let prev = 0;
  for (const n of arr) {
    if (prev && n - prev > 1) out.push("…");
    out.push(n);
    prev = n;
  }
  return out;
});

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
    alert("重试失败");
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

function pct(count: number): number {
  const total = statusCounts.value?.total || 1;
  return Math.round((count / total) * 100);
}

function today(): string {
  return new Date().toISOString().substring(0, 10);
}

function resetFilter() {
  keyword.value = "";
  statusFilter.value = "";
  dateStart.value = today();
  dateEnd.value = "";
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
    if (dateStart.value) p.startTime = dateStart.value + "T00:00:00";
    if (dateEnd.value) p.endTime = dateEnd.value + "T23:59:59";
    data.value = await getCallbacks(p);
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch {
    // 离线降级
    data.value = demoData();
    lastUpdate.value = new Date().toLocaleTimeString();
  } finally {
    loading.value = false;
    page.value = 1;
  }
}

onMounted(fetchData);

// ==================== 演示数据 ====================
function demoData(): CallbackResponse {
  const statuses = ["SUCCESS", "PENDING", "SENDING", "FAILED", "ABANDONED"];
  const tasks = [
    "TASK-20260727-0001",
    "TASK-20260727-0002",
    "TASK-20260726-0015",
    "TASK-20260726-0018",
    "TASK-20260725-0030",
    "TASK-20260725-0042",
  ];
  const callbacks: CallbackItem[] = tasks.map((taskNo, i) => ({
    id: 100 + i,
    taskNo,
    taskStatus: i < 2 ? "DONE" : i < 4 ? "EXECUTING" : "CREATED",
    payloadJson: JSON.stringify({ taskNo, status: i < 2 ? "DONE" : "CREATED" }),
    retryCount: i === 3 ? 3 : i === 5 ? 5 : Math.min(i, 2),
    maxRetries: 5,
    lastError: i === 1 ? null : i === 3 ? "不支持的status: CANCELLED" : i === 5 ? "HTTP 500" : null,
    retryStatus: statuses[i % statuses.length],
    nextRetryTime: i % 2 === 0 ? new Date(Date.now() + (i + 1) * 60000).toISOString() : null,
    createTime: new Date(Date.now() - i * 3600000).toISOString(),
    updateTime: new Date(Date.now() - i * 1800000).toISOString(),
  }));
  return { total: callbacks.length, callbacks };
}
</script>

<style scoped>
/* ====== 页面壳 ====== */
.callback-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  color: var(--text);
  height: 100%;
}

/* ====== 筛选栏 ====== */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.lbl { font-size: 12px; color: var(--text-muted); }
.inp-date {
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 8px;
  font-size: 13px;
  background: var(--surface);
  color: var(--text);
}
.sep { color: var(--text-muted); font-size: 12px; }

.status-chips {
  display: flex;
  gap: 4px;
}
.chip {
  padding: 5px 12px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  font-size: 12px;
  cursor: pointer;
  color: var(--text);
  transition: 0.15s;
}
.chip.active {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary);
  font-weight: 600;
}

.search-box {
  display: flex;
  align-items: center;
  gap: 6px;
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 5px 10px;
  background: var(--surface);
  color: var(--text-muted);
}
.inp-search {
  border: none;
  outline: none;
  font-size: 13px;
  width: 140px;
  background: transparent;
  color: var(--text);
}
.btn-clear {
  border: none;
  background: none;
  cursor: pointer;
  color: var(--text-muted);
  padding: 0;
}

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

.pull-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}
.meta-tag {
  font-size: 11px;
  color: var(--text-muted);
  background: var(--surface-2);
  padding: 2px 8px;
  border-radius: 10px;
}
.spinning { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ====== KPI ====== */
.kpi-row {
  display: flex;
  gap: 10px;
}
.kpi-item {
  flex: 1;
  padding: 12px;
  border-radius: 10px;
  background: var(--surface);
  border: 1px solid var(--border);
  position: relative;
  overflow: hidden;
}
.kpi-num { font-size: 24px; font-weight: 700; }
.kpi-label { font-size: 12px; color: var(--text-muted); margin-top: 2px; }
.kpi-bar {
  position: absolute;
  bottom: 0;
  left: 0;
  height: 3px;
  background: var(--primary);
  transition: width 0.3s;
}
.kpi-bar-red { background: #ef4444; }
.kpi-bar-green { background: #22c55e; }
.kpi-bar-gray { background: #6b7280; }
.kpi-sending .kpi-num { color: #f59e0b; }
.kpi-pending .kpi-num { color: #ef4444; }
.kpi-success .kpi-num { color: #22c55e; }
.kpi-abandoned .kpi-num { color: #6b7280; }

/* ====== 表格 ====== */
.table-wrap {
  flex: 1;
  min-height: 0;
  border: 1px solid var(--border);
  border-radius: 10px;
  overflow: auto;
  background: var(--surface);
}
.table-wrap.is-empty {
  display: flex;
  flex-direction: column;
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

.tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  background: var(--surface-2);
  color: var(--text);
}
.badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}
.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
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

.empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-muted);
  font-size: 14px;
}

/* ====== 分页 ====== */
.pager {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 13px;
}
.btn-mini {
  background: var(--surface-2);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: 8px;
  padding: 7px 12px;
  font-size: 13px;
  cursor: pointer;
  transition: 0.15s;
}
.btn-mini:hover {
  background: var(--surface-3);
  border-color: var(--border-strong);
  color: var(--text);
}
.btn-mini.active {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.btn-mini:disabled {
  opacity: 0.5;
  background: var(--surface-2);
  border-color: var(--border);
  color: var(--text-muted);
  cursor: not-allowed;
}
.select.xs,
.inp.xs {
  padding: 4px 6px;
  font-size: 12px;
  width: 64px;
}
.muted {
  color: var(--text-muted);
}
.ellipsis {
  color: var(--text-muted);
  padding: 0 2px;
}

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
  padding: 14px;
  border-radius: 8px;
  font-size: 12px;
  font-family: monospace;
  overflow: auto;
  max-height: 400px;
  white-space: pre-wrap;
  word-break: break-all;
  border: 1px solid var(--border);
}
.code-block-err { background: #7f1d1d; color: #fca5a5; }
.empty-sm { padding: 30px 0; text-align: center; color: var(--text-muted); font-size: 13px; }

.date-range {
  display: flex;
  align-items: center;
  gap: 6px;
}
</style>
