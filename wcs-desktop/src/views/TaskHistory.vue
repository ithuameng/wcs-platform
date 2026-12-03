<script setup lang="ts">
import { ref, reactive, computed, onMounted } from "vue";
import { ChevronDown } from "lucide-vue-next";
import { getTaskHistory } from "@/api/ops";
import Drawer from "@/components/Drawer.vue";
import Pagination from "@/components/Pagination.vue";
import FilterBar from "@/components/FilterBar.vue";
import SearchInput from "@/components/SearchInput.vue";
import RefreshButton from "@/components/RefreshButton.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";
import { useClientPaging, PAGE_SIZE_ALL } from "@/composables/useClientPaging";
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
/** 是否有生效筛选（不含时间范围默认值）：控制“重置”按钮显隐 */
const hasFilter = computed(
  () => !!(filterType.value || filterStatus.value || filterTaskNo.value || filterFromCode.value || filterToCode.value),
);

// ============ 数据 ============
const loading = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const items = ref<HistoryItem[]>([]);

// ============ 统计 ============
const stats = computed(() => {
  const m: Record<string, number> = {};
  HISTORY_STATUS_ORDER.forEach((s) => (m[s] = 0));
  items.value.forEach((it) => (m[it.status] = (m[it.status] || 0) + 1));
  return m;
});

// ============ 分页 ============
const { page, pageSize, paged, resetPage } = useClientPaging(items, 50);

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
  } catch (e: any) {
    // 离线：保留最后一次成功数据供只读查看；仅进入离线态时报一次错，避免轮询刷屏
    if (!offline.value) toast("error", e?.message || "加载任务历史失败");
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

function onFilterChange() {
  resetPage();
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
  resetPage();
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

/** 步骤 kind（兼容监控接口的 kind 与历史接口实体序列化的 stepKind 字段名） */
function stepKind(st: HistoryStep): string | null {
  return st.kind || st.stepKind || null;
}

/** 步骤类型（存量二值视图：LATENT/CARRY；无值显示空） */
function stepTypeText(st: HistoryStep) {
  if (st.stepType === "LATENT") return "潜伏";
  if (st.stepType === "CARRY") return "搬运";
  return "";
}

/**
 * 有效步骤种类：存量车辆步骤的 step_kind 列可能为空（旧历史数据），
 * 此时凭 stepType(LATENT/CARRY) 兜底识别为 VEHICLE_MOVE，保证种类列不留白。
 */
function effectiveStepKind(st: HistoryStep): string | null {
  return stepKind(st) || (st.stepType ? "VEHICLE_MOVE" : null);
}

/** 步骤种类文案：五种 kind 均显示中文（对齐后端 StepKind.desc）；完全无信息时才为空 */
function stepKindText(st: HistoryStep) {
  const kind = effectiveStepKind(st);
  if (kind === "VEHICLE_MOVE") return "车辆搬运";
  if (kind === "SIGNAL_WAIT") return "信号等待";
  if (kind === "SIGNAL_WRITE") return "信号写入";
  if (kind === "CONVEYOR_MOVE") return "输送线搬运";
  if (kind === "DEVICE_MOVE") return "设备搬运";
  if (kind === "RUNTIME_GUARD") return "运行期分支";
  return kind || "";
}

/** 步骤种类徽章配色 */
function stepKindClass(st: HistoryStep) {
  const kind = effectiveStepKind(st);
  if (kind === "VEHICLE_MOVE") return "st-vehicle";
  if (kind === "SIGNAL_WAIT") return "st-signal";
  if (kind === "SIGNAL_WRITE") return "st-plc";
  if (kind === "CONVEYOR_MOVE") return "st-conveyor";
  if (kind === "DEVICE_MOVE") return "st-device";
  if (kind === "RUNTIME_GUARD") return "st-device";
  return "";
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

// ============ Toast（全局 toast，App.vue 根层统一挂载） ============

onMounted(refresh);
</script>

<template>
  <div class="th">
    <!-- 工具栏 -->
    <FilterBar>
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
      <SearchInput v-model="filterTaskNo" placeholder="搜索任务号" :width="140" @search="onFilterChange" />
      <button v-if="hasFilter" class="btn-mini ghost" @click="onReset">重置</button>
      <RefreshButton variant="outline" label="刷新" :loading="loading" @click="refresh" />
    </FilterBar>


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
            <td colspan="11" class="empty">
              <EmptyState title="无历史任务" />
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 分页 -->
    <Pagination v-model:page="page" v-model:pageSize="pageSize" :total="items.length" :all-value="PAGE_SIZE_ALL" />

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
              <th>步骤种类</th>
              <th>步骤类型</th>
              <th>源位</th>
              <th>目标位</th>
              <th>状态</th>
              <th>AGV</th>
              <th class="fail-col">失败原因</th>
              <th>请求/响应</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="st in detail.steps" :key="st.stepId">
              <tr>
                <td class="dim">{{ st.stepNo }}</td>
                <td>
                  <span v-if="stepKindText(st)" class="badge step-type" :class="stepKindClass(st)">
                    {{ stepKindText(st) }}
                  </span>
                  <span v-else class="dim">—</span>
                </td>
                <td>
                  <span v-if="st.stepType" class="badge step-type" :class="st.stepType === 'CARRY' ? 'st-carry' : 'st-latent'">
                    {{ stepTypeText(st) }}
                  </span>
                  <span v-else class="dim">—</span>
                </td>
                <td class="mono dim">{{ st.fromPosition || "—" }}</td>
                <td class="mono dim">{{ st.toPosition || "—" }}</td>
                <td>
                  <span class="badge" :class="stepStatusClass(st.status)">
                    {{ stepStatusText(st.status) }}
                  </span>
                </td>
                <td class="mono dim">{{ st.assignedAgvId || "—" }}</td>
                <td class="fail-cell fail-col" :title="st.failReason || undefined">{{ st.failReason || "—" }}</td>
                <td>
                  <button
                    v-if="st.requestData || st.responseData || st.stepConfig"
                    class="raw-toggle-btn"
                    @click="toggleRaw(st)"
                  >
                    <ChevronDown :size="13" :class="{ rotated: rawOpen.has(st.stepId) }" />
                    查看
                  </button>
                  <span v-else class="dim">—</span>
                </td>
              </tr>
              <tr
                v-if="rawOpen.has(st.stepId) && (st.requestData || st.responseData || st.stepConfig)"
                class="raw-row"
              >
                <td colspan="9">
                  <div class="raw-block">
                    <div v-if="st.stepConfig" class="raw-item">
                      <div class="raw-label">步骤配置</div>
                      <pre class="raw-json">{{ fmtJson(st.stepConfig) }}</pre>
                    </div>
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
              <td colspan="9" class="empty"><EmptyState size="sm" title="无步骤记录" /></td>
            </tr>
          </tbody>
        </table>
      </div>
    </Drawer>

  </div>
</template>

<style scoped>
.th {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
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
.poll {
  font-size: 12px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 4px;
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

.step-type.st-vehicle {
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
.step-type.st-signal {
  background: var(--info-soft);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
  color: var(--info);
}
.step-type.st-plc {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.step-type.st-conveyor {
  background: color-mix(in srgb, var(--primary) 14%, transparent);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary);
}
.step-type.st-device {
  background: color-mix(in srgb, var(--info) 14%, transparent);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
  color: var(--info);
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
.muted {
  color: var(--text-muted);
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
/* 失败原因列固定宽度，超出部分省略号显示，悬停 title 查看全文 */
.steps-table th.fail-col,
.steps-table td.fail-col {
  width: 180px;
  min-width: 180px;
  max-width: 180px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  text-align: left;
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
