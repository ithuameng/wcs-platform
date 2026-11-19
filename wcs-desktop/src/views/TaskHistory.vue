<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted } from "vue";
import { ChevronDown } from "lucide-vue-next";
import { getTaskHistory } from "@/api/ops";
import Drawer from "@/components/Drawer.vue";
import {
  HistoryItem,
  HistoryStatus,
  HistoryStep,
  HISTORY_STATUS_TEXT,
  HISTORY_STATUS_ORDER,
  STEP_STATUS_TEXT,
  TASK_TYPE_TEXT,
  TASK_TYPE_OPTIONS,
} from "@/types";

/** 步骤状态中文（含 COMPENSATED/CANCELLED/SUSPENDED 等全部状态） */
function stepStatusText(s?: string | null) {
  return (STEP_STATUS_TEXT as Record<string, string>)[s ?? ""] ?? s ?? "—";
}
/** 步骤状态徽章配色 */
function stepStatusClass(s?: string | null) {
  if (s === "DONE") return "s-done";
  if (s === "FAILED") return "s-failed";
  if (s === "CANCELLED") return "s-cancelled";
  if (s === "COMPENSATED") return "s-cancelled"; // 已补偿复用紫色系（终态、非失败）
  return "s-other";
}

// ============ 时间默认值(今天) ============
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

// ============ 筛选 ============
const filterType = ref("");
const filterStatus = ref("");
const filterTaskNo = ref("");
const filterFromCode = ref("");
const filterToCode = ref("");
const filterStartTime = ref(todayStart());
const filterEndTime = ref(todayEnd());

// ============ 数据 ============
const loading = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const items = ref<HistoryItem[]>([]);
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
  RETURN_MATERIAL: "余料回库",
};

async function refresh() {
  loading.value = true;
  errorMsg.value = "";
  try {
    const res = await getTaskHistory({
      taskType: filterType.value ? (TYPE_DB_MAP[filterType.value] || filterType.value) : undefined,
      status: filterStatus.value || undefined,
      taskNo: filterTaskNo.value.trim() || undefined,
      fromCode: filterFromCode.value.trim() || undefined,
      toCode: filterToCode.value.trim() || undefined,
      startTime: filterStartTime.value || undefined,
      endTime: filterEndTime.value || undefined,
      limit: 500,
    });
    items.value = res.history || [];
    offline.value = false;
    lastUpdate.value = Date.now();
  } catch (e: any) {
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
    if (items.value.length === 0) items.value = DEMO_HISTORY;
  } finally {
    loading.value = false;
  }
}

function onFilterChange() {
  page.value = 1;
  refresh();
}

function onReset() {
  filterType.value = "";
  filterStatus.value = "";
  filterTaskNo.value = "";
  filterFromCode.value = "";
  filterToCode.value = "";
  filterStartTime.value = todayStart();
  filterEndTime.value = todayEnd();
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

/**
 * 步骤种类文案（kind 感知）：
 * 非车辆 kind 显示种类名（信号等待等）；存量车辆步骤按 stepType 二值显示，
 * 动态品类（如 CTU）回退显示品类原文。旧历史数据无 kind 字段视为 VEHICLE_MOVE。
 */
function stepKindText(st: HistoryStep) {
  if (st.kind && st.kind !== "VEHICLE_MOVE") {
    if (st.kind === "SIGNAL_WAIT") return "信号等待";
    if (st.kind === "PLC_WRITE") return "PLC写入";
    return st.kind;
  }
  if (st.stepType === "LATENT") return "潜伏";
  if (st.stepType === "CARRY") return "搬运";
  return st.stepType || "其他";
}

// 请求/响应参数展开/收起
const rawOpen = ref(new Set<string>());
function toggleRaw(step: HistoryStep) {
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

// ============ 类型 / 状态 / 来源的颜色 ============
const TYPE_CLASS: Record<string, string> = {
  INBOUND: "c-inbound",
  OUTBOUND: "c-outbound",
  CROSS_AREA_REPLENISH: "c-replenish",
  MOVE: "c-move",
  RETURN_MATERIAL: "c-return",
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
      { stepId: "S1", taskNo: "TASK-...-0001", stepNo: 1, stepType: "LATENT", fromPosition: "CACHE-01", toPosition: "DOCK-01", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_001","agvId":"LATENT-01","fromPos":"CACHE-01","toPos":"DOCK-01","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727001"}' },
      { stepId: "S2", taskNo: "TASK-...-0001", stepNo: 2, stepType: "LATENT", fromPosition: "DOCK-01", toPosition: "INBOUND_BUFFER-01", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_002","agvId":"LATENT-02","fromPos":"DOCK-01","toPos":"INBOUND_BUFFER-01","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727002"}' },
      { stepId: "S3", taskNo: "TASK-...-0001", stepNo: 3, stepType: "CARRY", fromPosition: "INBOUND_BUFFER-01", toPosition: "ST-A01-01-1", status: "DONE", assignedAgvId: "LATENT-01",
        requestData: '{"reqCode":"RCS_DISPATCH_003","agvId":"CARRY-01","fromPos":"INBOUND_BUFFER-01","toPos":"ST-A01-01-1","taskType":"CARRY","shelfHeightUpperLimit":4}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727003"}' },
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
      { stepId: "S1", taskNo: "TASK-...-0002", stepNo: 1, stepType: "CARRY", fromPosition: "ST-A01-05-1", toPosition: "OUTBOUND_BUFFER-01", status: "DONE", assignedAgvId: "LATENT-03",
        requestData: '{"reqCode":"RCS_DISPATCH_004","agvId":"CARRY-02","fromPos":"ST-A01-05-1","toPos":"OUTBOUND_BUFFER-01","taskType":"CARRY"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727004"}' },
      { stepId: "S2", taskNo: "TASK-...-0002", stepNo: 2, stepType: "LATENT", fromPosition: "OUTBOUND_BUFFER-01", toPosition: "CACHE-02", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_005","agvId":"LATENT-01","fromPos":"OUTBOUND_BUFFER-01","toPos":"CACHE-02","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727005"}' },
      { stepId: "S3", taskNo: "TASK-...-0002", stepNo: 3, stepType: "LATENT", fromPosition: "CACHE-02", toPosition: "DOCK-02", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_006","agvId":"LATENT-02","fromPos":"CACHE-02","toPos":"DOCK-02","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727006"}' },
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
      { stepId: "S1", taskNo: "TASK-...-0003", stepNo: 1, stepType: "LATENT", fromPosition: "ST-B02-01-1", toPosition: "CACHE-01", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_007","agvId":"LATENT-01","fromPos":"ST-B02-01-1","toPos":"CACHE-01","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727007"}' },
      { stepId: "S2", taskNo: "TASK-...-0003", stepNo: 2, stepType: "CARRY", fromPosition: "CACHE-01", toPosition: "ST-A01-06-1", status: "FAILED", failReason: "目标位被锁定", assignedAgvId: "LATENT-02",
        requestData: '{"reqCode":"RCS_DISPATCH_008","agvId":"CARRY-01","fromPos":"CACHE-01","toPos":"ST-A01-06-1","taskType":"CARRY"}' },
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
      { stepId: "S1", taskNo: "TASK-...-0005", stepNo: 1, stepType: "LATENT", fromPosition: "CACHE-03", toPosition: "DOCK-03", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_009","agvId":"LATENT-03","fromPos":"CACHE-03","toPos":"DOCK-03","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727009"}' },
      { stepId: "S2", taskNo: "TASK-...-0005", stepNo: 2, stepType: "LATENT", fromPosition: "DOCK-03", toPosition: "INBOUND_BUFFER-02", status: "DONE", assignedAgvId: "LATENT-01",
        requestData: '{"reqCode":"RCS_DISPATCH_010","agvId":"LATENT-01","fromPos":"DOCK-03","toPos":"INBOUND_BUFFER-02","taskType":"MOVE"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727010"}' },
      { stepId: "S3", taskNo: "TASK-...-0005", stepNo: 3, stepType: "CARRY", fromPosition: "INBOUND_BUFFER-02", toPosition: "ST-B02-SC-SCAN", status: "DONE",
        requestData: '{"reqCode":"RCS_DISPATCH_011","agvId":"CARRY-03","fromPos":"INBOUND_BUFFER-02","toPos":"ST-B02-SC-SCAN","taskType":"CARRY"}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727011"}' },
      { stepId: "S4", taskNo: "TASK-...-0005", stepNo: 4, stepType: "CARRY", fromPosition: "ST-B02-SC-SCAN", toPosition: "ST-B02-03-1", status: "DONE", assignedAgvId: "CARRY-01",
        requestData: '{"reqCode":"RCS_DISPATCH_012","agvId":"CARRY-01","fromPos":"ST-B02-SC-SCAN","toPos":"ST-B02-03-1","taskType":"CARRY","shelfHeightUpperLimit":3}',
        responseData: '{"code":"0","message":"success","rcsTaskId":"R20250727012"}' },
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
        <div class="date-range">
          <input
            v-model="filterStartTime"
            type="datetime-local"
            step="1"
            class="inp-date"
            title="开始时间"
            @change="onFilterChange"
          />
          <span class="date-sep">—</span>
          <input
            v-model="filterEndTime"
            type="datetime-local"
            step="1"
            class="inp-date"
            title="结束时间"
            @change="onFilterChange"
          />
        </div>
        <select v-model="filterType" class="inp-sel" @change="onFilterChange">
          <option value="">全部类型</option>
          <option v-for="t in TASK_TYPE_OPTIONS" :key="t" :value="t">
            {{ TASK_TYPE_TEXT[t] || t }}
          </option>
        </select>
        <select v-model="filterStatus" class="inp-sel" @change="onFilterChange">
          <option value="">全部状态</option>
          <option v-for="s in HISTORY_STATUS_ORDER" :key="s" :value="s">
            {{ HISTORY_STATUS_TEXT[s] }}（{{ stats[s] }}）
          </option>
        </select>
        <input
          v-model="filterFromCode"
          class="inp inp-code"
          placeholder="源位置"
          @keyup.enter="onFilterChange"
        />
        <input
          v-model="filterToCode"
          class="inp inp-code"
          placeholder="目标位置"
          @keyup.enter="onFilterChange"
        />
        <input
          v-model="filterTaskNo"
          class="inp"
          placeholder="搜索任务号"
          @keyup.enter="onFilterChange"
        />
        <button class="btn-mini" @click="onFilterChange">搜索</button>
        <button class="btn-mini ghost" @click="onReset">重置</button>
      </div>
    </div>

    <div v-if="offline" class="offline-bar">
      ⚠ 后端不可达（{{ errorMsg }}），展示演示数据；恢复后将自动回正。
    </div>

    <!-- 表格 -->
    <div class="table-wrap">
      <table class="table" :class="{ 'fill-empty': paged.length === 0 }">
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
          <tr v-if="paged.length === 0" class="empty-row">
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
    </div>

    <Drawer v-model:open="detailOpen">
      <template #title>步骤详情 · {{ detail.task?.taskNo }}</template>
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
              <th>请求/响应</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="st in detail.steps" :key="st.stepId">
              <tr>
                <td class="dim">{{ st.stepNo }}</td>
                <td>
                  <span class="badge step-type" :class="st.stepType === 'CARRY' ? 'st-carry' : 'st-latent'">
                    {{ stepKindText(st) }}
                  </span>
                </td>
                <td class="mono dim">{{ st.fromPosition || "—" }}</td>
                <td class="mono dim">{{ st.toPosition || "—" }}</td>
                <td>
                  <span class="badge" :class="stepStatusClass(st.status)">
                    {{ stepStatusText(st.status) }}
                  </span>
                </td>
                <td class="mono dim">{{ st.assignedAgvId || "—" }}</td>
                <td class="fail-cell">{{ st.failReason || "—" }}</td>
                <td>
                  <button
                    v-if="st.requestData || st.responseData"
                    class="raw-toggle-btn"
                    @click="toggleRaw(st)"
                  >
                    <ChevronDown :size="13" :class="{ rotated: rawOpen.has(st.stepId) }" />
                    查看
                  </button>
                  <span v-else class="dim">—</span>
                </td>
              </tr>
              <tr v-if="rawOpen.has(st.stepId) && (st.requestData || st.responseData)" class="raw-row">
                <td colspan="8">
                  <div class="raw-block">
                    <div v-if="st.requestData" class="raw-item">
                      <div class="raw-label">请求参数</div>
                      <pre class="raw-json">{{ fmtJson(st.requestData) }}</pre>
                    </div>
                    <div v-if="st.responseData" class="raw-item">
                      <div class="raw-label">返回参数</div>
                      <pre class="raw-json">{{ fmtJson(st.responseData) }}</pre>
                    </div>
                  </div>
                </td>
              </tr>
            </template>
            <tr v-if="detail.steps.length === 0">
              <td colspan="8" class="empty">无步骤记录</td>
            </tr>
          </tbody>
        </table>
      </div>
    </Drawer>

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
.date-range {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.date-sep {
  font-size: 12px;
  color: var(--text-muted);
}
.inp-date {
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: var(--radius-sm);
  padding: 5px 8px;
  font-size: 13px;
  outline: none;
  color-scheme: dark;
  width: 200px;
}
.inp-date:focus {
  border-color: var(--primary);
}
.inp-sel {
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: var(--radius-sm);
  padding: 5px 8px;
  font-size: 13px;
  outline: none;
  color-scheme: dark;
  width: 140px;
  cursor: pointer;
}
.inp-sel:focus {
  border-color: var(--primary);
}
.inp,
.select {
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: var(--radius-sm);
  padding: 7px 10px;
  font-size: 13px;
  outline: none;
}
.inp {
  width: 160px;
}
.inp-code {
  width: 120px;
}
.select.xs {
  padding: 4px 6px;
  font-size: 12px;
  width: 64px;
}
.poll {
  font-size: 12px;
  color: var(--text-muted);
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
  color: var(--text-2);
  border-radius: var(--radius-sm);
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
  background: var(--primary-soft);
  color: var(--text);
}
/* 类型 / 状态 / 来源色彩统一见下方 .badge 规则（Linear 风格） */

.offline-bar {
  background: var(--warning-soft);
  border: 1px solid color-mix(in srgb, var(--warning) 40%, transparent);
  color: var(--warning);
  padding: 8px 12px;
  border-radius: var(--radius);
  font-size: 13px;
}

.table-wrap {
  flex: 1;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
/* 空数据：撑满面板高度，使"无历史任务"垂直居中（同 DataTable.dt-fill 模式） */
.table.fill-empty {
  height: 100%;
}
.table.fill-empty td.empty {
  vertical-align: middle;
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
  color: var(--text-muted);
  font-weight: 600;
  z-index: 1;
}
.table tbody tr:hover {
  background: var(--surface-3);
}
/* 空状态行不响应鼠标悬浮 */
.table tbody tr.empty-row,
.table tbody tr.empty-row:hover {
  background: transparent;
}
.row-failed {
  background: var(--danger-soft);
}
.row-failed:hover {
  background: var(--danger-soft);
}
.mono {
  font-family: "JetBrains Mono", ui-monospace, monospace;
}
.dim {
  color: var(--text-muted);
}
.empty {
  text-align: center;
  color: var(--text-muted);
  padding: 28px;
}
/* 徽章基础规格（尺寸/字号/描边）统一走全局 style.css 的 .badge，这里只保留语义配色 */
.badge.s-done {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.badge.s-failed {
  background: var(--danger-soft);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
  color: var(--danger);
}
.badge.s-cancelled {
  background: var(--info-soft);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
  color: var(--info);
}
.badge.s-other {
  background: var(--surface-3);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
  color: var(--text-2);
}
.badge.c-inbound {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary-600);
}
.badge.c-outbound {
  background: var(--accent-brand-soft);
  border-color: color-mix(in srgb, var(--accent-brand) 32%, transparent);
  color: var(--accent-brand-600);
}
.badge.c-replenish {
  background: var(--info-soft);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
  color: var(--info);
}
.badge.c-move {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.badge.c-return {
  background: var(--warning-soft);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
  color: var(--warning);
}
.badge.c-other {
  color: var(--text-muted);
}
.badge.source {
  background: color-mix(in srgb, var(--text-muted) 10%, transparent);
  border-color: color-mix(in srgb, var(--text-muted) 22%, transparent);
  color: var(--text-2);
}
.badge.src-wms {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary-600);
}
.badge.src-sys {
  background: var(--surface-3);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
  color: var(--text-2);
}

.step-type.st-latent {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary-600);
}
.step-type.st-carry {
  background: var(--warning-soft);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
  color: var(--warning);
}

.btn-mini {
  background: var(--surface-2);
  border: 1px solid var(--border-strong);
  color: var(--text-2);
  border-radius: var(--radius);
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
.btn-mini.ghost {
  background: transparent;
  border-color: var(--border-strong);
}
.btn-mini.ghost:hover {
  background: var(--surface-2);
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
  color: var(--text-muted);
}
.ellipsis {
  color: var(--text-muted);
  padding: 0 2px;
}

/* 抽屉 */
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
  color: var(--text-muted);
  min-width: 56px;
}
.detail-summary b {
  color: var(--text);
}
.steps-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-muted);
  margin-bottom: 8px;
}
.steps-wrap {
  border: 1px solid var(--border);
  border-radius: var(--radius);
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
  color: var(--text-muted);
  font-weight: 600;
  position: sticky;
  top: 0;
}
.fail-cell {
  color: var(--danger);
}
.raw-toggle-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: transparent;
  border: 1px solid var(--border-strong);
  color: var(--text-muted);
  border-radius: 6px;
  padding: 2px 8px;
  font-size: 12px;
  cursor: pointer;
  transition: 0.15s;
}
.raw-toggle-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
}
.raw-toggle-btn .rotated {
  transform: rotate(90deg);
}
.raw-row td {
  padding: 0 !important;
  border-bottom: 1px solid var(--border);
  text-align: left !important;
}
.raw-block {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 16px;
  background: var(--surface-3);
  text-align: left;
}
.raw-item {
  min-width: 0;
}
.raw-item + .raw-item {
  border-top: 1px solid var(--border);
  padding-top: 12px;
}
.raw-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: 8px;
  text-align: left;
}
.raw-json {
  margin: 0;
  padding: 10px 12px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: 4px;
  font-size: 12px;
  font-family: ui-monospace, "Cascadia Code", "Fira Code", Consolas, monospace;
  line-height: 1.6;
  color: var(--text);
  text-align: left;
  white-space: pre;
  word-break: normal;
  overflow-x: auto;
  max-height: 320px;
  overflow-y: auto;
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
  border-radius: var(--radius);
  font-size: 13px;
  color: #fff;
  min-width: 160px;
}
.toast.ok {
  background: var(--success);
}
.toast.err {
  background: var(--danger);
}
.toast.info {
  background: var(--primary);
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
/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  .detail-summary {
    grid-template-columns: 1fr !important;
  }
  /* 日期区间窄屏允许换行，输入框可收缩 */
  .date-range {
    flex-wrap: wrap;
  }
  .date-range .input {
    max-width: 100%;
  }
}
</style>
