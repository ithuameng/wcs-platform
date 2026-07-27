<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted } from "vue";
import { getTaskHistory } from "@/api/ops";
import {
  HistoryItem,
  HistoryStatus,
  HistoryStep,
  HISTORY_STATUS_TEXT,
  HISTORY_STATUS_ORDER,
  TASK_TYPE_TEXT,
  TASK_TYPE_OPTIONS,
} from "@/types";

// ============ 筛选 ============
const filterType = ref("");
const filterStatus = ref("");
const filterTaskNo = ref("");

// ============ 数据 ============
const loading = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const items = ref<HistoryItem[]>([]);
const total = ref(0);
const lastUpdate = ref(0);

// ============ 统计 ============
const stats = computed(() => {
  const m: Record<string, number> = {};
  HISTORY_STATUS_ORDER.forEach((s) => (m[s] = 0));
  items.value.forEach((it) => (m[it.status] = (m[it.status] || 0) + 1));
  return m;
});

// ============ 分页 ============
const pageSize = ref(50);
const page = ref(1);
const pageCount = computed(() => Math.max(1, Math.ceil(items.value.length / pageSize.value)));
const paged = computed(() => {
  const start = (page.value - 1) * pageSize.value;
  return items.value.slice(start, start + pageSize.value);
});
watch(items, () => {
  if (page.value > pageCount.value) page.value = pageCount.value;
});
const pageList = computed(() => {
  const total = pageCount.value;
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

// frontend filter key → DB 中文 taskType（后端用 LIKE 匹配）
const TYPE_DB_MAP: Record<string, string> = {
  INBOUND: "入库",
  OUTBOUND: "出库",
  CROSS_AREA_REPLENISH: "补空架",
  MOVE: "移库",
};

async function refresh() {
  loading.value = true;
  errorMsg.value = "";
  try {
    const res = await getTaskHistory({
      taskType: filterType.value ? (TYPE_DB_MAP[filterType.value] || filterType.value) : undefined,
      status: filterStatus.value || undefined,
      taskNo: filterTaskNo.value.trim() || undefined,
      limit: 500,
    });
    items.value = res.history || [];
    total.value = res.total || 0;
    offline.value = false;
    lastUpdate.value = Date.now();
  } catch (e: any) {
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
    if (items.value.length === 0) items.value = DEMO_HISTORY;
    total.value = items.value.length;
  } finally {
    loading.value = false;
  }
}

function onFilterChange() {
  page.value = 1;
  refresh();
}

// ============ 详情 ============
const detailOpen = ref(false);
const detail = reactive<{ task: HistoryItem | null; steps: HistoryStep[] }>({
  task: null,
  steps: [],
});
function showDetail(it: HistoryItem) {
  detail.task = it;
  detail.steps = it.steps || [];
  detailOpen.value = true;
}

// ============ 时间/耗时工具 ============
function parseTime(v: any): Date | null {
  if (!v) return null;
  if (typeof v === "string") return new Date(v);
  if (Array.isArray(v) && v.length >= 5) {
    return new Date(v[0], v[1] - 1, v[2], v[3], v[4], v[5] || 0);
  }
  return null;
}
function fmtTime(v: any): string {
  const d = parseTime(v);
  if (!d) return "—";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}
function fmtDuration(sec: number | null): string {
  if (sec == null) return "—";
  if (sec < 60) return `${sec}s`;
  if (sec < 3600) {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return s > 0 ? `${m}m${s}s` : `${m}m`;
  }
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  return m > 0 ? `${h}h${m}m` : `${h}h`;
}
function relTime(ts: number): string {
  const s = Math.floor((Date.now() - ts) / 1000);
  if (s < 60) return `${s}秒前`;
  const m = Math.floor(s / 60);
  if (m < 60) return `${m}分钟前`;
  return `${Math.floor(m / 60)}小时前`;
}

// ============ 类型 / 状态 / 来源的颜色 ============
const TYPE_CLASS: Record<string, string> = {
  INBOUND: "c-inbound",
  OUTBOUND: "c-outbound",
  CROSS_AREA_REPLENISH: "c-replenish",
  MOVE: "c-move",
};
const STATUS_CLASS: Record<string, string> = {
  DONE: "s-done",
  FAILED: "s-failed",
  CANCELLED: "s-cancelled",
};
const SOURCE_CLASS: Record<string, string> = {
  WMS: "src-wms",
  SYSTEM: "src-sys",
};

// ============ Toast ============
const toasts = ref<{ id: number; text: string; type: string }[]>([]);
let toastId = 0;
function toast(text: string, type: "ok" | "err" | "info" = "info") {
  const id = ++toastId;
  toasts.value.push({ id, text, type });
  setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }, 3200);
}

// ============ 演示数据 ============
const DEMO_HISTORY: HistoryItem[] = [
  {
    taskNo: "TASK-20250727-0001",
    taskType: "INBOUND",
    status: "DONE",
    totalSteps: 3,
    doneSteps: 3,
    durationSeconds: 45,
    createTime: [2025, 7, 27, 8, 30, 15],
    updateTime: [2025, 7, 27, 8, 31, 0],
    fromCode: "DOCK-01",
    toCode: "ST-A01-01-1",
    plan: { source: "WMS" },
    steps: [
      { stepId: "S1", taskNo: "TASK-...-0001", stepNo: 1, stepType: "LATENT", fromPosition: "CACHE-01", toPosition: "DOCK-01", status: "DONE" },
      { stepId: "S2", taskNo: "TASK-...-0001", stepNo: 2, stepType: "LATENT", fromPosition: "DOCK-01", toPosition: "INBOUND_BUFFER-01", status: "DONE" },
      { stepId: "S3", taskNo: "TASK-...-0001", stepNo: 3, stepType: "CARRY", fromPosition: "INBOUND_BUFFER-01", toPosition: "ST-A01-01-1", status: "DONE", assignedAgvId: "LATENT-01" },
    ],
  },
  {
    taskNo: "TASK-20250727-0002",
    taskType: "OUTBOUND",
    status: "DONE",
    totalSteps: 3,
    doneSteps: 3,
    durationSeconds: 32,
    createTime: [2025, 7, 27, 9, 15, 0],
    updateTime: [2025, 7, 27, 9, 15, 32],
    fromCode: "ST-A01-05-1",
    toCode: "DOCK-02",
    plan: { source: "WMS" },
    steps: [
      { stepId: "S1", taskNo: "TASK-...-0002", stepNo: 1, stepType: "CARRY", fromPosition: "ST-A01-05-1", toPosition: "OUTBOUND_BUFFER-01", status: "DONE", assignedAgvId: "LATENT-03" },
      { stepId: "S2", taskNo: "TASK-...-0002", stepNo: 2, stepType: "LATENT", fromPosition: "OUTBOUND_BUFFER-01", toPosition: "CACHE-02", status: "DONE" },
      { stepId: "S3", taskNo: "TASK-...-0002", stepNo: 3, stepType: "LATENT", fromPosition: "CACHE-02", toPosition: "DOCK-02", status: "DONE" },
    ],
  },
  {
    taskNo: "TASK-20250727-0003",
    taskType: "CROSS_AREA_REPLENISH",
    status: "FAILED",
    totalSteps: 2,
    doneSteps: 1,
    durationSeconds: 58,
    createTime: [2025, 7, 27, 10, 5, 0],
    updateTime: [2025, 7, 27, 10, 5, 58],
    fromCode: "ST-B02-01-1",
    toCode: "ST-A01-06-1",
    plan: { source: "SYSTEM" },
    steps: [
      { stepId: "S1", taskNo: "TASK-...-0003", stepNo: 1, stepType: "LATENT", fromPosition: "ST-B02-01-1", toPosition: "CACHE-01", status: "DONE" },
      { stepId: "S2", taskNo: "TASK-...-0003", stepNo: 2, stepType: "CARRY", fromPosition: "CACHE-01", toPosition: "ST-A01-06-1", status: "FAILED", failReason: "目标位被锁定", assignedAgvId: "LATENT-02" },
    ],
  },
  {
    taskNo: "TASK-20250727-0004",
    taskType: "MOVE",
    status: "CANCELLED",
    totalSteps: 2,
    doneSteps: 0,
    durationSeconds: null,
    createTime: [2025, 7, 27, 11, 0, 0],
    updateTime: [2025, 7, 27, 11, 0, 0],
    fromCode: "ST-A01-03-1",
    toCode: "ST-A01-07-1",
    plan: { source: "WMS" },
    steps: [],
  },
  {
    taskNo: "TASK-20250727-0005",
    taskType: "INBOUND",
    status: "DONE",
    totalSteps: 4,
    doneSteps: 4,
    durationSeconds: 120,
    createTime: [2025, 7, 27, 7, 45, 0],
    updateTime: [2025, 7, 27, 7, 47, 0],
    fromCode: "DOCK-03",
    toCode: "ST-B02-03-1",
    plan: { source: "WMS" },
    steps: [
      { stepId: "S1", taskNo: "TASK-...-0005", stepNo: 1, stepType: "LATENT", fromPosition: "CACHE-03", toPosition: "DOCK-03", status: "DONE" },
      { stepId: "S2", taskNo: "TASK-...-0005", stepNo: 2, stepType: "LATENT", fromPosition: "DOCK-03", toPosition: "INBOUND_BUFFER-02", status: "DONE", assignedAgvId: "LATENT-01" },
      { stepId: "S3", taskNo: "TASK-...-0005", stepNo: 3, stepType: "CARRY", fromPosition: "INBOUND_BUFFER-02", toPosition: "ST-B02-SC-SCAN", status: "DONE" },
      { stepId: "S4", taskNo: "TASK-...-0005", stepNo: 4, stepType: "CARRY", fromPosition: "ST-B02-SC-SCAN", toPosition: "ST-B02-03-1", status: "DONE", assignedAgvId: "CARRY-01" },
    ],
  },
];

onMounted(refresh);
</script>

<template>
  <div class="th">
    <!-- 工具栏 -->
    <div class="toolbar">
      <div class="filters">
        <button
          v-for="t in TASK_TYPE_OPTIONS"
          :key="t"
          class="chip"
          :class="[TYPE_CLASS[t] || '', { on: filterType === t }]"
          @click="filterType = filterType === t ? '' : t; onFilterChange()"
        >{{ TASK_TYPE_TEXT[t] || t }}</button>
        <button
          v-for="s in HISTORY_STATUS_ORDER"
          :key="s"
          class="chip"
          :class="[STATUS_CLASS[s] || '', { on: filterStatus === s }]"
          @click="filterStatus = filterStatus === s ? '' : s; onFilterChange()"
        >
          {{ HISTORY_STATUS_TEXT[s] }} <b>{{ stats[s] }}</b>
        </button>
        <input
          v-model="filterTaskNo"
          class="inp"
          placeholder="搜索任务号"
          @keyup.enter="onFilterChange"
        />
        <button class="btn-mini" @click="onFilterChange">搜索</button>
        <button class="btn-mini ghost" @click="filterType = ''; filterStatus = ''; filterTaskNo = ''; refresh()">重置</button>
      </div>
      <div class="actions">
        <button class="btn-mini" @click="refresh()">刷新</button>
      </div>
    </div>

    <div v-if="offline" class="offline-bar">
      ⚠ 后端不可达（{{ errorMsg }}），展示演示数据；恢复后将自动回正。
    </div>

    <!-- KPI -->
    <div class="kpis">
      <div class="kpi">
        <div class="kpi-num">{{ total }}</div>
        <div class="kpi-label">历史任务</div>
      </div>
      <div class="kpi k-done">
        <div class="kpi-num">{{ stats.DONE }}</div>
        <div class="kpi-label">已完成</div>
      </div>
      <div class="kpi k-failed">
        <div class="kpi-num">{{ stats.FAILED }}</div>
        <div class="kpi-label">失败</div>
      </div>
      <div class="kpi k-cancelled">
        <div class="kpi-num">{{ stats.CANCELLED }}</div>
        <div class="kpi-label">已取消</div>
      </div>
    </div>

    <!-- 表格 -->
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>#</th>
            <th>任务号</th>
            <th>类型</th>
            <th>状态</th>
            <th>进度</th>
            <th>开始时间</th>
            <th>耗时</th>
            <th>源位置</th>
            <th>目标位置</th>
            <th>来源</th>
            <th>详情</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(it, idx) in paged"
            :key="it.taskNo"
            :class="{ 'row-failed': it.status === 'FAILED' }"
          >
            <td class="dim">{{ (page - 1) * pageSize + idx + 1 }}</td>
            <td class="mono">{{ it.taskNo }}</td>
            <td>
              <span class="badge" :class="TYPE_CLASS[it.taskType] || 'c-other'">
                {{ TASK_TYPE_TEXT[it.taskType] || it.taskType }}
              </span>
            </td>
            <td>
              <span class="badge" :class="STATUS_CLASS[it.status] || 's-other'">
                {{ HISTORY_STATUS_TEXT[it.status as HistoryStatus] || it.status }}
              </span>
            </td>
            <td>{{ it.doneSteps }}/{{ it.totalSteps }}</td>
            <td class="mono dim">{{ fmtTime(it.createTime) }}</td>
            <td>{{ fmtDuration(it.durationSeconds) }}</td>
            <td class="mono dim">{{ it.fromCode || "—" }}</td>
            <td class="mono dim">{{ it.toCode || "—" }}</td>
            <td>
              <span
                v-if="it.plan?.source"
                class="badge source"
                :class="SOURCE_CLASS[it.plan.source] || ''"
              >{{ it.plan.source }}</span>
              <span v-else class="dim">—</span>
            </td>
            <td>
              <button class="btn-mini" @click="showDetail(it)">详情</button>
            </td>
          </tr>
          <tr v-if="paged.length === 0">
            <td colspan="11" class="empty">无历史任务</td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 分页 -->
    <div class="pager">
      <span class="muted">共 {{ items.length }} 条</span>
      <select v-model.number="pageSize" class="select xs">
        <option :value="20">20/页</option>
        <option :value="50">50/页</option>
        <option :value="100">100/页</option>
        <option :value="99999">全部</option>
      </select>
      <button class="btn-mini" :disabled="page <= 1" @click="page = Math.max(1, page - 1)">上一页</button>
      <template v-for="(n, i) in pageList" :key="i">
        <span v-if="n === '…'" class="ellipsis">…</span>
        <button v-else class="btn-mini" :class="{ active: n === page }" @click="page = n as number">{{ n }}</button>
      </template>
      <button class="btn-mini" :disabled="page >= pageCount" @click="page = Math.min(pageCount, page + 1)">下一页</button>
      <span class="muted">最后更新：{{ relTime(lastUpdate) }}</span>
    </div>

    <!-- 步骤详情抽屉 -->
    <transition name="slide">
      <div v-if="detailOpen" class="drawer-mask" @click.self="detailOpen = false">
        <div class="drawer">
          <div class="drawer-head">
            <h3>步骤详情 · {{ detail.task?.taskNo }}</h3>
            <button class="x" @click="detailOpen = false">&times;</button>
          </div>
          <div class="detail-body">
            <div class="detail-summary">
              <div><span>类型</span> <b>{{ TASK_TYPE_TEXT[detail.task?.taskType || ""] || detail.task?.taskType }}</b></div>
              <div>
                <span>状态</span>
                <span class="badge" :class="STATUS_CLASS[detail.task?.status || ''] || ''">
                  {{ HISTORY_STATUS_TEXT[detail.task?.status as HistoryStatus] || detail.task?.status }}
                </span>
              </div>
              <div><span>进度</span> <b>{{ detail.task?.doneSteps }}/{{ detail.task?.totalSteps }}</b></div>
              <div><span>耗时</span> <b>{{ fmtDuration(detail.task?.durationSeconds ?? null) }}</b></div>
              <div><span>源位置</span> <b class="mono">{{ detail.task?.fromCode || "—" }}</b></div>
              <div><span>目标位置</span> <b class="mono">{{ detail.task?.toCode || "—" }}</b></div>
            </div>
            <div class="steps-title">步骤列表 ({{ detail.steps.length }})</div>
            <div class="steps-wrap">
              <table class="steps-table">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>步骤类型</th>
                    <th>源位</th>
                    <th>目标位</th>
                    <th>状态</th>
                    <th>AGV</th>
                    <th>失败原因</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="st in detail.steps" :key="st.stepId">
                    <td class="dim">{{ st.stepNo }}</td>
                    <td>
                      <span class="badge step-type" :class="st.stepType === 'CARRY' ? 'st-carry' : 'st-latent'">
                        {{ st.stepType === "CARRY" ? "搬运" : "潜伏" }}
                      </span>
                    </td>
                    <td class="mono dim">{{ st.fromPosition || "—" }}</td>
                    <td class="mono dim">{{ st.toPosition || "—" }}</td>
                    <td>
                      <span class="badge" :class="st.status === 'DONE' ? 's-done' : st.status === 'FAILED' ? 's-failed' : 's-other'">
                        {{ st.status === "DONE" ? "完成" : st.status === "FAILED" ? "失败" : st.status || "—" }}
                      </span>
                    </td>
                    <td class="mono dim">{{ st.assignedAgvId || "—" }}</td>
                    <td class="fail-cell">{{ st.failReason || "—" }}</td>
                  </tr>
                  <tr v-if="detail.steps.length === 0">
                    <td colspan="7" class="empty">无步骤记录</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </transition>

    <!-- Toast -->
    <div class="toasts">
      <transition-group name="toast">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">{{ t.text }}</div>
      </transition-group>
    </div>
  </div>
</template>

<style scoped>
.th {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}
.filters {
  display: flex;
  gap: 6px;
  align-items: center;
  flex-wrap: wrap;
}
.actions {
  display: flex;
  gap: 6px;
  align-items: center;
  flex-wrap: wrap;
}
.inp,
.select {
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: 8px;
  padding: 7px 10px;
  font-size: 13px;
  outline: none;
}
.inp {
  width: 160px;
}
.select.xs {
  padding: 4px 6px;
  font-size: 12px;
  width: 64px;
}
.poll {
  font-size: 12px;
  color: var(--text-dim);
  display: flex;
  align-items: center;
  gap: 4px;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text-2, #475569);
  border-radius: 999px;
  padding: 5px 11px;
  font-size: 12px;
  cursor: pointer;
  transition: 0.15s;
}
.chip b {
  color: var(--text);
}
.chip:hover {
  border-color: var(--primary);
}
.chip.on {
  border-color: var(--primary);
  background: rgba(59, 130, 246, 0.1);
  color: var(--text);
}
/* 类型色彩 */
.c-inbound {
  color: #2563eb;
}
.c-outbound {
  color: #ea580c;
}
.c-replenish {
  color: #9333ea;
}
.c-move {
  color: #0d9488;
}
/* 状态色彩 */
.s-done {
  color: #16a34a;
}
.s-failed {
  color: #dc2626;
}
.s-cancelled {
  color: #a855f7;
}
.s-other {
  color: #64748b;
}
/* 来源色彩 */
.src-wms {
  color: #2563eb;
}
.src-sys {
  color: #64748b;
}

.offline-bar {
  background: rgba(245, 158, 11, 0.12);
  border: 1px solid rgba(245, 158, 11, 0.4);
  color: #fbbf24;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 13px;
}

.kpis {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.kpi {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 10px 16px;
  min-width: 80px;
}
.k-done {
  border-left: 3px solid #22c55e;
}
.k-failed {
  border-left: 3px solid #ef4444;
}
.k-cancelled {
  border-left: 3px solid #a855f7;
}
.kpi-num {
  font-size: 22px;
  font-weight: 700;
  color: var(--text);
}
.kpi-label {
  font-size: 12px;
  color: var(--text-dim);
  margin-top: 2px;
}

.table-wrap {
  flex: 1;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: 12px;
  background: var(--surface);
}
.table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.table th,
.table td {
  padding: 9px 10px;
  text-align: center;
  vertical-align: middle;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.table th {
  position: sticky;
  top: 0;
  background: var(--surface);
  color: var(--text-dim);
  font-weight: 600;
  z-index: 1;
}
.table tbody tr:hover {
  background: rgba(255, 255, 255, 0.03);
}
.row-failed {
  background: rgba(239, 68, 68, 0.05);
}
.row-failed:hover {
  background: rgba(239, 68, 68, 0.09);
}
.mono {
  font-family: "JetBrains Mono", ui-monospace, monospace;
}
.dim {
  color: var(--text-dim);
}
.empty {
  text-align: center;
  color: var(--text-dim);
  padding: 28px;
}
.badge {
  display: inline-block;
  padding: 2px 9px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
}
.badge.s-done {
  background: rgba(34, 197, 94, 0.15);
}
.badge.s-failed {
  background: rgba(239, 68, 68, 0.15);
}
.badge.s-cancelled {
  background: rgba(168, 85, 247, 0.15);
}
.badge.s-other {
  background: rgba(100, 116, 139, 0.12);
}
.badge.c-inbound {
  background: rgba(37, 99, 235, 0.12);
}
.badge.c-outbound {
  background: rgba(234, 88, 12, 0.12);
}
.badge.c-replenish {
  background: rgba(147, 51, 234, 0.12);
}
.badge.c-move {
  background: rgba(13, 148, 136, 0.12);
}
.badge.c-other {
  background: rgba(100, 116, 139, 0.12);
  color: #64748b;
}
.badge.source {
  background: rgba(100, 116, 139, 0.1);
}

.step-type.st-latent {
  background: rgba(59, 130, 246, 0.12);
  color: #60a5fa;
}
.step-type.st-carry {
  background: rgba(245, 158, 11, 0.12);
  color: #fbbf24;
}

.btn-mini {
  background: #f1f5f9;
  border: 1px solid #cbd5e1;
  color: #334155;
  border-radius: 8px;
  padding: 7px 12px;
  font-size: 13px;
  cursor: pointer;
  transition: 0.15s;
}
.btn-mini:hover {
  background: #e2e8f0;
  border-color: #94a3b8;
  color: #0f172a;
}
.btn-mini.active {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.btn-mini.ghost {
  background: transparent;
  border-color: #cbd5e1;
}
.btn-mini.ghost:hover {
  background: #f1f5f9;
}
.btn-mini:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.pager {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 13px;
}
.muted {
  color: var(--text-dim);
}
.ellipsis {
  color: var(--text-dim);
  padding: 0 2px;
}

/* 抽屉 */
.drawer-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  justify-content: flex-end;
  z-index: 50;
}
.drawer {
  width: 520px;
  max-width: 92vw;
  height: 100%;
  background: var(--surface);
  border-left: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  box-shadow: -8px 0 30px rgba(0, 0, 0, 0.4);
}
.drawer-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 18px;
  border-bottom: 1px solid var(--border);
}
.drawer-head h3 {
  margin: 0;
  font-size: 16px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.x {
  background: transparent;
  border: none;
  color: var(--text-dim);
  font-size: 22px;
  cursor: pointer;
  line-height: 1;
}
.detail-body {
  padding: 16px 18px;
  overflow: auto;
  flex: 1;
}
.detail-summary {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 20px;
  margin-bottom: 16px;
  font-size: 13px;
}
.detail-summary div {
  display: flex;
  gap: 8px;
  align-items: center;
}
.detail-summary span {
  color: var(--text-dim);
  min-width: 56px;
}
.detail-summary b {
  color: var(--text);
}
.steps-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-dim);
  margin-bottom: 8px;
}
.steps-wrap {
  border: 1px solid var(--border);
  border-radius: 8px;
  overflow: auto;
}
.steps-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.steps-table th,
.steps-table td {
  padding: 7px 10px;
  text-align: center;
  vertical-align: middle;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.steps-table th {
  background: var(--surface);
  color: var(--text-dim);
  font-weight: 600;
  position: sticky;
  top: 0;
}
.fail-cell {
  color: #f87171;
}
/* Toast */
.toasts {
  position: fixed;
  top: 18px;
  right: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  z-index: 80;
}
.toast {
  padding: 10px 16px;
  border-radius: 10px;
  font-size: 13px;
  color: #fff;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
  min-width: 160px;
}
.toast.ok {
  background: #16a34a;
}
.toast.err {
  background: #dc2626;
}
.toast.info {
  background: #2563eb;
}
.slide-enter-active,
.slide-leave-active {
  transition: 0.25s;
}
.slide-enter-from .drawer,
.slide-leave-to .drawer {
  transform: translateX(100%);
}
.toast-enter-active,
.toast-leave-active {
  transition: 0.25s;
}
.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translateX(20px);
}
</style>
