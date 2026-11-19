<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from "vue";
import CopyCode from "@/components/CopyCode.vue";
import {
  Search,
  RotateCcw,
  Copy,
  AlertCircle,
  CheckCircle2,
  Zap,
} from "lucide-vue-next";
import { getApiLogs } from "@/api/ops";
import Drawer from "@/components/Drawer.vue";
import DataTable, { type TableColumn } from "@/components/DataTable.vue";
import {
  API_DESC_OPTIONS,
  type ApiLogItem,
  type ApiLogResponse,
} from "@/types";

// ==================== 状态 ====================
const loading = ref(false);
const rows = ref<ApiLogItem[]>([]);
const total = ref(0);
const successCount = ref(0);
const failCount = ref(0);
const avgDuration = ref(0);
const lastUpdate = ref("");
const offline = ref(false);
const page = ref(1);
const pageSize = ref<number>(20);

// ==================== 时间默认值(今天) ====================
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

// 筛选
const filter = reactive({
  success: null as number | null,
  apiDesc: "" as string,
  keyword: "" as string,
  startTime: todayStart(), // YYYY-MM-DDTHH:mm:ss
  endTime: todayEnd(),
});

// 详情抽屉
const detailOpen = ref(false);
const detail = ref<ApiLogItem | null>(null);
const detailTab = ref<"request" | "response" | "error">("request");

// ==================== 计算 ====================
const totalPages = computed(() => {
  if (pageSize.value === 0 || total.value === 0) return 1;
  return Math.ceil(total.value / pageSize.value);
});

const pages = computed(() => {
  const cur = page.value;
  const last = totalPages.value;
  if (last <= 7) return Array.from({ length: last }, (_, i) => i + 1);
  const arr: (number | null)[] = [1];
  if (cur > 3) arr.push(null);
  for (let i = Math.max(2, cur - 1); i <= Math.min(last - 1, cur + 1); i++) arr.push(i);
  if (cur < last - 2) arr.push(null);
  arr.push(last);
  return arr;
});

// ==================== 表格列定义 ====================
const logColumns: TableColumn[] = [
  { key: "no", title: "#", width: "50px", align: "center" },
  { key: "createTime", title: "调用时间", width: "150px", align: "center" },
  { key: "apiPath", title: "API 路径", width: "260px", align: "center" },
  { key: "apiDesc", title: "描述", width: "110px", align: "center" },
  { key: "success", title: "结果", width: "90px", align: "center" },
  { key: "durationMs", title: "耗时", width: "70px", align: "center" },
  { key: "requestBody", title: "请求体", width: "160px", align: "center" },
  { key: "errorMessage", title: "错误信息", width: "130px", align: "center" },
  { key: "ops", title: "操作", width: "72px", align: "center" },
];

// ==================== 数据获取 ====================
async function fetchData() {
  loading.value = true;
  try {
    const params: any = { limit: 2000 };
    if (filter.success !== null) params.success = filter.success;
    if (filter.apiDesc) params.apiDesc = filter.apiDesc;
    if (filter.keyword) params.keyword = filter.keyword;
    if (filter.startTime) params.startTime = filter.startTime;
    if (filter.endTime) params.endTime = filter.endTime;

    const res: ApiLogResponse = await getApiLogs(params);
    total.value = res.total ?? 0;
    const all = res.logs ?? [];
    rows.value = all;
    successCount.value = all.filter((r) => r.success === 1).length;
    failCount.value = all.filter((r) => r.success === 0).length;
    const durations = all.map((r) => r.durationMs).filter((d): d is number => d != null);
    avgDuration.value = durations.length ? Math.round(durations.reduce((a, b) => a + b, 0) / durations.length) : 0;
    lastUpdate.value = new Date().toLocaleTimeString();
    offline.value = false;
  } catch {
    if (rows.value.length === 0) {
      rows.value = buildDemo();
      total.value = rows.value.length;
      successCount.value = rows.value.filter((r) => r.success === 1).length;
      failCount.value = rows.value.filter((r) => r.success === 0).length;
      const durs = rows.value.map((r) => r.durationMs).filter((d): d is number => d != null);
      avgDuration.value = durs.length ? Math.round(durs.reduce((a, b) => a + b, 0) / durs.length) : 0;
      lastUpdate.value = "演示数据";
      offline.value = true;
    }
  } finally {
    loading.value = false;
  }
}

function buildDemo(): ApiLogItem[] {
  const now = new Date();
  const paths = [
    { path: "/api/wms/tasks/inbound", desc: "接收入库任务" },
    { path: "/api/wms/tasks/outbound", desc: "接收出库任务" },
    { path: "/api/wms/tasks/move", desc: "接收移库任务" },
    { path: "/api/wms/tasks/cancel", desc: "取消任务" },
    { path: "/api/wms/positions/bind-rack", desc: "空架绑定仓位" },
    { path: "/api/wms/positions/bind-pallet", desc: "托盘绑定仓位" },
    { path: "/api/wms/positions/unbind-rack", desc: "空架解绑仓位" },
    { path: "/api/wms/positions/unbind-pallet", desc: "托盘解绑仓位" },
    { path: "/rcsTaskResultBack", desc: "RCS指令任务回传" },
    { path: "/rcsLoadUnLoadPermission", desc: "取卸货权限申请" },
  ];
  const results: ApiLogItem[] = [];
  for (let i = 0; i < 25; i++) {
    const p = paths[i % paths.length];
    const ok = i % 5 !== 3;
    results.push({
      apiPath: p.path,
      apiDesc: p.desc,
      requestBody: `{"taskNo":"TASK-${String(i + 100).padStart(4, "0")}","from":"A01-01-01","to":"A02-03-02"}`,
      responseBody: ok ? `{"success":true,"message":"操作成功","taskNo":"TASK-${String(i + 100).padStart(4, "0")}"}` : null,
      success: ok ? 1 : 0,
      errorMessage: ok ? null : "目标库位已锁定，无法执行操作",
      durationMs: ok ? Math.round(30 + Math.random() * 400) : 1200 + Math.round(Math.random() * 800),
      createTime: new Date(now.getTime() - (25 - i) * 180000).toISOString(),
    });
  }
  return results;
}

// ==================== 分页 ====================
const pagedRows = computed(() => {
  if (pageSize.value === 0) return rows.value;
  const start = (page.value - 1) * pageSize.value;
  return rows.value.slice(start, start + pageSize.value);
});

function goPage(p: number) {
  if (p >= 1 && p <= totalPages.value) page.value = p;
}

watch(
  () => pageSize.value,
  () => { page.value = 1; }
);

// ==================== 生命周期 ====================
onMounted(fetchData);

// ==================== 筛选操作 ====================
function doSearch() {
  page.value = 1;
  fetchData();
}
function doReset() {
  filter.success = null;
  filter.apiDesc = "";
  filter.keyword = "";
  filter.startTime = todayStart();
  filter.endTime = todayEnd();
  page.value = 1;
  fetchData();
}

// ==================== 详情 ====================
function openDetail(row: ApiLogItem) {
  detail.value = row;
  detailOpen.value = true;
  if (row.requestBody) detailTab.value = "request";
  else if (row.responseBody) detailTab.value = "response";
  else if (row.errorMessage) detailTab.value = "error";
  else detailTab.value = "request";
}
function closeDetail() {
  detailOpen.value = false;
  detail.value = null;
}
async function copyDetail() {
  if (!detail.value) return;
  const parts: string[] = [];
  parts.push("=== API 路径 ===");
  parts.push(detail.value.apiPath);
  parts.push("");
  parts.push("=== 描述 ===");
  parts.push(detail.value.apiDesc);
  if (detail.value.requestBody) {
    parts.push("");
    parts.push("=== 请求体 ===");
    parts.push(formatJson(detail.value.requestBody));
  }
  if (detail.value.responseBody) {
    parts.push("");
    parts.push("=== 响应体 ===");
    parts.push(formatJson(detail.value.responseBody));
  }
  if (detail.value.errorMessage) {
    parts.push("");
    parts.push("=== 错误信息 ===");
    parts.push(detail.value.errorMessage);
  }
  try {
    await navigator.clipboard.writeText(parts.join("\n"));
    toast("已复制");
  } catch {
    toast("复制失败");
  }
}

// ==================== 工具 ====================
function formatTime(raw: any): string {
  if (!raw) return "-";
  try {
    if (Array.isArray(raw)) {
      const [, m, d, hh = 0, mm = 0, ss = 0] = raw;
      return `${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")} ${String(hh).padStart(2, "0")}:${String(mm).padStart(2, "0")}:${String(ss).padStart(2, "0")}`;
    }
    const d = new Date(raw);
    if (isNaN(d.getTime())) return String(raw);
    const mm = d.getMonth() + 1, dd = d.getDate(), h = d.getHours(), mi = d.getMinutes(), s = d.getSeconds();
    return `${String(mm).padStart(2, "0")}-${String(dd).padStart(2, "0")} ${String(h).padStart(2, "0")}:${String(mi).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  } catch {
    return String(raw);
  }
}

function formatJson(raw: string | null): string {
  if (!raw) return "";
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

function truncate(raw: string | null, max: number): string {
  if (!raw) return "-";
  if (raw.length <= max) return raw;
  return raw.slice(0, max) + "…";
}

function durationClass(ms: number): string {
  if (ms < 100) return "dur-fast";
  if (ms < 500) return "dur-mid";
  return "dur-slow";
}

let _toastTimer: any = null;
const _toastMsg = ref("");
function toast(msg: string) {
  _toastMsg.value = msg;
  if (_toastTimer) clearTimeout(_toastTimer);
  _toastTimer = setTimeout(() => { _toastMsg.value = ""; }, 1500);
}

// ==================== 键盘 ====================
function onKey(_e: KeyboardEvent) {
}
if (typeof window !== "undefined") {
  window.addEventListener("keydown", onKey);
}
</script>

<template>
  <div class="api-log-root">
    <!-- Toast -->
    <Transition name="fade">
      <div v-if="_toastMsg" class="toast">{{ _toastMsg }}</div>
    </Transition>

    <!-- ====== KPI ====== -->
    <div class="kpi-row">
      <div class="kpi">
        <span class="kpi-label">总调用</span>
        <span class="kpi-val num">{{ total }}</span>
      </div>
      <div class="kpi kpi-ok">
        <span class="kpi-label">成功</span>
        <span class="kpi-val num">{{ successCount }}</span>
      </div>
      <div class="kpi kpi-fail">
        <span class="kpi-label">失败</span>
        <span class="kpi-val num">{{ failCount }}</span>
      </div>
      <div class="kpi">
        <span class="kpi-label">平均耗时</span>
        <span class="kpi-val num">{{ avgDuration }}<small>ms</small></span>
      </div>
    </div>

    <!-- ====== 离线提示 ====== -->
    <div v-if="offline" class="offline-banner">
      <AlertCircle :size="15" /> 后端不可用，当前显示演示数据
    </div>

    <!-- ====== 筛选栏 ====== -->
    <div class="filter-bar">
      <!-- 时间范围 -->
      <div class="date-range">
        <input
          v-model="filter.startTime"
          type="datetime-local"
          step="1"
          class="input date-inp"
          title="开始时间"
          @change="doSearch"
        />
        <span class="date-sep">—</span>
        <input
          v-model="filter.endTime"
          type="datetime-local"
          step="1"
          class="input date-inp"
          title="结束时间"
          @change="doSearch"
        />
      </div>

      <!-- 结果 -->
      <div class="chip-group">
        <button class="chip" :class="{ active: filter.success === null }" @click="filter.success = null">全部</button>
        <button class="chip chip-ok" :class="{ active: filter.success === 1 }" @click="filter.success = filter.success === 1 ? null : 1">
          <CheckCircle2 :size="13" /> 成功
        </button>
        <button class="chip chip-fail" :class="{ active: filter.success === 0 }" @click="filter.success = filter.success === 0 ? null : 0">
          <AlertCircle :size="13" /> 失败
        </button>
      </div>

      <!-- 接口 -->
      <select v-model="filter.apiDesc" class="select sel-desc">
        <option value="">全部接口</option>
        <option v-for="o in API_DESC_OPTIONS" :key="o.key" :value="o.label">{{ o.label }}</option>
      </select>

      <!-- 关键字 -->
      <div class="kw-wrap">
        <Search :size="14" class="kw-ico" />
        <input v-model="filter.keyword" class="input kw-inp" placeholder="路径 / 描述 / 请求体" @keyup.enter="doSearch" />
      </div>

      <button class="btn btn-primary" @click="doSearch">
        <Search :size="14" /> 查询
      </button>
      <button class="btn btn-ghost" @click="doReset">
        <RotateCcw :size="14" /> 重置
      </button>
    </div>

    <!-- ====== 表格 ====== -->
    <div class="table-wrap">
      <DataTable
        :columns="logColumns"
        :rows="pagedRows"
        :row-key="(r: any, idx: number) => r.id ?? idx"
        :loading="loading"
        sticky-header
        :row-class="(r: any) => (r.success === 0 ? 'row-fail' : '')"
        empty-title="没有匹配的日志"
        empty-hint="试试调整筛选条件或日期范围"
        @row-dblclick="openDetail"
      >
        <template #cell-no="{ idx }">
          <span class="mono">{{ (page - 1) * (pageSize || total) + idx + 1 }}</span>
        </template>
        <template #cell-createTime="{ row }">
          <span class="mono">{{ formatTime(row.createTime) }}</span>
        </template>
        <template #cell-apiPath="{ row }">
          <span class="mono" :title="row.apiPath">{{ row.apiPath }}</span>
        </template>
        <template #cell-success="{ row }">
          <span v-if="row.success === 1" class="badge badge-ok">成功</span>
          <span v-else class="badge badge-fail">失败</span>
        </template>
        <template #cell-durationMs="{ row }">
          <span class="mono dur" :class="durationClass(row.durationMs)">{{ row.durationMs }}ms</span>
        </template>
        <template #cell-requestBody="{ row }">
          <span class="mono" :title="row.requestBody ?? ''">{{ truncate(row.requestBody, 55) }}</span>
        </template>
        <template #cell-errorMessage="{ row }">
          <span v-if="row.errorMessage" class="err-text">{{ truncate(row.errorMessage, 35) }}</span>
          <span v-else>-</span>
        </template>
        <template #cell-ops="{ row }">
          <button class="btn-sm" @click="openDetail(row)">
            <Zap :size="12" /> 详情
          </button>
        </template>
      </DataTable>
    </div>

    <!-- ====== 分页 ====== -->
    <div class="pager">
      <span class="muted">共 {{ total }} 条</span>
      <select v-model.number="pageSize" class="select xs">
        <option :value="20">20/页</option>
        <option :value="50">50/页</option>
        <option :value="100">100/页</option>
        <option :value="0">全部</option>
      </select>
      <button class="btn-mini" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
      <template v-for="(p, i) in pages" :key="i">
        <span v-if="p === null" class="ellipsis">…</span>
        <button v-else class="btn-mini" :class="{ active: p === page }" @click="goPage(p)">{{ p }}</button>
      </template>
      <button class="btn-mini" :disabled="page >= totalPages" @click="goPage(page + 1)">下一页</button>
    </div>

    <!-- ====== 详情抽屉 ====== -->
    <Drawer v-model:open="detailOpen">
      <template #title>
        <span class="mono" style="font-size:13px;">{{ detail?.apiPath }}</span>
        <span v-if="detail?.success === 1" class="badge badge-ok ml-8"><CheckCircle2 :size="12" /> 成功</span>
        <span v-else class="badge badge-fail ml-8"><AlertCircle :size="12" /> 失败</span>
      </template>

      <div v-if="detail" class="drawer-meta">
        <div class="meta-item">
          <span class="meta-lbl">描述</span><span class="meta-val">{{ detail.apiDesc }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">调用时间</span><span class="meta-val">{{ formatTime(detail.createTime) }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">耗时</span>
          <span class="meta-val" :class="durationClass(detail.durationMs)">{{ detail.durationMs }}ms</span>
        </div>
      </div>

      <div class="tabs">
        <button
          v-if="detail?.requestBody"
          class="tab"
          :class="{ 'tab-on': detailTab === 'request' }"
          @click="detailTab = 'request'"
        >请求体</button>
        <button
          v-if="detail?.responseBody"
          class="tab"
          :class="{ 'tab-on': detailTab === 'response' }"
          @click="detailTab = 'response'"
        >响应体</button>
        <button
          v-if="detail?.errorMessage"
          class="tab tab-err"
          :class="{ 'tab-on': detailTab === 'error' }"
          @click="detailTab = 'error'"
        >错误信息</button>
      </div>

      <div v-if="detailTab === 'request' || detailTab === 'response'" class="code-header">
        <CopyCode
          :text="detailTab === 'request' ? (detail!.requestBody!) : (detail!.responseBody!)"
          :hoverOnly="false"
        >
          <span class="copy-btn-text">复制全部</span>
        </CopyCode>
      </div>
      <pre v-if="detailTab === 'request'" class="code">{{ formatJson(detail!.requestBody!) }}</pre>
      <pre v-else-if="detailTab === 'response'" class="code">{{ formatJson(detail!.responseBody!) }}</pre>
      <pre v-else class="code code-err">{{ detail?.errorMessage }}</pre>

      <template #footer>
        <button class="btn btn-ghost" @click="closeDetail">关闭</button>
        <button class="btn btn-primary" @click="copyDetail"><Copy :size="14" /> 复制全部</button>
      </template>
    </Drawer>
  </div>
</template>

<style scoped>
.api-log-root {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
}

/* ====== Toast ====== */
.toast {
  position: fixed;
  top: 72px;
  right: 28px;
  z-index: 9999;
  background: var(--text, #0f172a);
  color: #fff;
  padding: 7px 14px;
  border-radius: var(--radius);
  font-size: 12.5px;
  pointer-events: none;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.25);
}

/* ====== KPI ====== */
.kpi-row {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.kpi {
  flex: 1;
  min-width: 120px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 11px 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-left: 3px solid var(--border);
}
.kpi-ok { border-left-color: var(--success, #22c55e); }
.kpi-fail { border-left-color: var(--danger, #ef4444); }
.kpi-label { font-size: 12px; color: var(--text-muted); }
.kpi-val { font-size: 20px; font-weight: 600; color: var(--text); font-variant-numeric: tabular-nums; }
.kpi-val small { font-size: 13px; font-weight: 500; color: var(--text-muted); margin-left: 2px; }

/* ====== 离线提示 ====== */
.offline-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--warning-soft);
  color: var(--warning);
  padding: 7px 12px;
  border-radius: var(--radius);
  font-size: 12.5px;
}

/* ====== 筛选栏 ====== */
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 9px 12px;
}
.date-range {
  display: flex;
  align-items: center;
  gap: 6px;
}
.date-inp {
  width: 200px;
  color-scheme: dark;
}
.date-sep {
  color: var(--text-muted);
  font-size: 13px;
}
.chip-group {
  display: flex;
  gap: 4px;
}
.chip {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12.5px;
  cursor: pointer;
  transition: 0.15s;
}
.chip:hover { border-color: var(--border-strong); }
.chip.active {
  background: var(--primary-soft, #dbeafe);
  border-color: var(--primary);
  color: var(--primary);
  font-weight: 600;
}
.chip-ok.active { background: var(--success-soft); border-color: var(--success); color: var(--success); }
.chip-fail.active { background: var(--danger-soft); border-color: var(--danger); color: var(--danger); }
.sel-desc { width: 150px; }
.kw-wrap { position: relative; }
.kw-ico {
  position: absolute;
  left: 10px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--text-muted);
  pointer-events: none;
}
.kw-inp { padding-left: 30px; width: 190px; }
.btn {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 5px 10px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  font-size: 13px;
  cursor: pointer;
  transition: 0.15s;
}
.btn-primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.btn-primary:hover { filter: brightness(1.1); }
.btn-ghost {
  background: var(--surface-2);
  color: var(--text-2);
}
.btn-ghost:hover { background: var(--surface-3); border-color: var(--border-strong); }

/* ====== 输入/选择 ====== */
.input, .select {
  padding: 6px 10px;
  border-radius: 7px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: 0.15s;
}
.input:focus, .select:focus { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary-soft); }
.sel-sm { font-size: 12.5px; padding: 4px 8px; }

/* ====== 表格 ====== */
.table-wrap {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
/* 失败行高亮（DataTable 组件内行） */
:deep(.dt-tbl tbody tr.row-fail) { background: rgba(239, 68, 68, 0.04); }
:deep(.dt-tbl tbody tr.row-fail:hover) { background: rgba(239, 68, 68, 0.08); }
/* 空数据行不做鼠标悬浮高亮 */
:deep(.dt-tbl tbody tr.dt-empty:hover) { background: transparent; }

.mono { font-family: "SF Mono", "Cascadia Code", "Consolas", monospace; font-size: 12.5px; }

/* ====== Badge：基础规格统一走全局 .badge，此处只保留语义配色 ====== */
.badge-ok {
  background: var(--success-soft);
  color: var(--success);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}
.badge-fail {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}

/* ====== 耗时 ====== */
.dur { font-weight: 600; }
.dur-fast { color: #16a34a; }
.dur-mid { color: #d97706; }
.dur-slow { color: #dc2626; }

/* ====== 错误文本 ====== */
.err-text { color: #dc2626; }

/* ====== 操作按钮 ====== */
.btn-sm {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  cursor: pointer;
  transition: 0.15s;
}
.btn-sm:hover { border-color: var(--primary); color: var(--primary); }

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
  border-radius: var(--radius-sm);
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

.drawer-meta {
  display: flex;
  gap: 16px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--border);
  flex-wrap: wrap;
}
.meta-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.meta-lbl { font-size: 11px; color: var(--text-muted); }
.meta-val { font-size: 13px; font-weight: 500; color: var(--text); }
.ml-8 { margin-left: 8px; }

/* ====== 分段切换 ====== */
.tabs {
  display: flex;
  border-bottom: 1px solid var(--border);
  padding: 0 20px;
  gap: 2px;
}
.tab {
  padding: 10px 16px;
  border: none;
  border-bottom: 2px solid transparent;
  background: transparent;
  color: var(--text-2);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: 0.15s;
}
.tab:hover { color: var(--text); }
.tab-on {
  color: var(--primary);
  border-bottom-color: var(--primary);
}
.tab-err.tab-on {
  color: var(--danger);
  border-bottom-color: var(--danger);
}

/* ====== 代码块 ====== */
.code-header {
  display: flex;
  justify-content: flex-end;
  padding: 6px 12px 0;
}
.copy-btn-text {
  font-size: 11px;
  color: var(--text-muted);
  user-select: none;
}
.code {
  margin: 0;
  font-family: "SF Mono", "Cascadia Code", "Consolas", monospace;
  font-size: 13px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-all;
  color: var(--text);
  padding: 14px;
  border-radius: var(--radius);
  background: var(--surface-2);
  border: 1px solid var(--border);
}
.code-err { color: #dc2626; }

/* ====== 过渡动画 ====== */
.fade-enter-active, .fade-leave-active { transition: opacity 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  /* KPI 双列排布：避免 flex:1 六项被压成细条 */
  .kpi {
    flex: 1 1 45%;
  }
}
</style>
