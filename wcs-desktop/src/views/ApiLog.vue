<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from "vue";
import {
  Search,
  RotateCcw,
  RefreshCw,
  X,
  Copy,
  AlertCircle,
  CheckCircle2,
  Clock,
  Zap,
} from "lucide-vue-next";
import { getApiLogs } from "@/api/ops";
import {
  API_DESC_OPTIONS,
  type ApiLogItem,
  type ApiLogResponse,
} from "@/types";

// ==================== 常量 ====================
const PAGE_SIZES = [20, 50, 100, 0] as const;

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

// 筛选
const filter = reactive({
  success: null as number | null,
  apiDesc: "" as string,
  keyword: "" as string,
  startDate: "" as string, // YYYY-MM-DD
  endDate: "" as string,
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

const activeFilters = computed(() => {
  let n = 0;
  if (filter.success !== null) n++;
  if (filter.apiDesc) n++;
  if (filter.keyword) n++;
  if (filter.startDate || filter.endDate) n++;
  return n;
});

// ==================== 数据获取 ====================
async function fetchData() {
  loading.value = true;
  try {
    const params: any = { limit: 2000 };
    if (filter.success !== null) params.success = filter.success;
    if (filter.apiDesc) params.apiDesc = filter.apiDesc;
    if (filter.keyword) params.keyword = filter.keyword;
    if (filter.startDate) params.startTime = filter.startDate + "T00:00:00";
    if (filter.endDate) params.endTime = filter.endDate + "T23:59:59";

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
    { path: "/rcsPickPlacePermission", desc: "取卸货权限申请" },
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
  filter.startDate = "";
  filter.endDate = "";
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
function onKey(e: KeyboardEvent) {
  if (e.key === "Escape" && detailOpen.value) {
    closeDetail();
  }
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
        <span class="kpi-val">{{ total }}</span>
      </div>
      <div class="kpi kpi-ok">
        <span class="kpi-label">成功</span>
        <span class="kpi-val">{{ successCount }}</span>
      </div>
      <div class="kpi kpi-fail">
        <span class="kpi-label">失败</span>
        <span class="kpi-val">{{ failCount }}</span>
      </div>
      <div class="kpi">
        <span class="kpi-label">平均耗时</span>
        <span class="kpi-val">{{ avgDuration }}<small>ms</small></span>
      </div>
    </div>

    <!-- ====== 离线提示 ====== -->
    <div v-if="offline" class="offline-banner">
      <AlertCircle :size="15" /> 后端不可用，当前显示演示数据
    </div>

    <!-- ====== 筛选栏 ====== -->
    <div class="filter-bar">
      <!-- 日期范围 -->
      <div class="date-range">
        <input v-model="filter.startDate" type="date" class="input date-inp" />
        <span class="date-sep">—</span>
        <input v-model="filter.endDate" type="date" class="input date-inp" />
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
        <RotateCcw :size="14" />
      </button>
      <span v-if="activeFilters" class="filter-badge">{{ activeFilters }}</span>
    </div>

    <!-- ====== 顶部操作栏 ====== -->
    <div class="toolbar">
      <div class="tool-left">
        <select v-model="pageSize" class="select sel-sm">
          <option v-for="s in PAGE_SIZES" :key="s" :value="s">{{ s === 0 ? "全部" : s + " 条/页" }}</option>
        </select>
        <span v-if="lastUpdate" class="update-time">
          <Clock :size="12" /> {{ lastUpdate }}
        </span>
      </div>
      <div class="tool-right">
        <button class="btn-icon" title="手动刷新" @click="fetchData">
          <RefreshCw :size="15" :class="{ spinning: loading }" />
        </button>
      </div>
    </div>

    <!-- ====== 表格 ====== -->
    <div class="table-wrap">
      <table class="table" :class="{ dim: loading }">
        <thead>
          <tr>
            <th class="w-num">#</th>
            <th class="w-time">调用时间</th>
            <th class="w-path">API 路径</th>
            <th class="w-desc">描述</th>
            <th class="w-res">结果</th>
            <th class="w-dur">耗时</th>
            <th class="w-req">请求体</th>
            <th class="w-err">错误信息</th>
            <th class="w-op">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(row, idx) in pagedRows"
            :key="row.id ?? idx"
            :class="{ 'row-fail': row.success === 0 }"
            @dblclick="openDetail(row)"
          >
            <td class="w-num mono">{{ (page - 1) * (pageSize || total) + idx + 1 }}</td>
            <td class="w-time mono">{{ formatTime(row.createTime) }}</td>
            <td class="w-path mono" :title="row.apiPath">{{ row.apiPath }}</td>
            <td class="w-desc">{{ row.apiDesc }}</td>
            <td class="w-res">
              <span v-if="row.success === 1" class="badge badge-ok"><CheckCircle2 :size="12" /> 成功</span>
              <span v-else class="badge badge-fail"><AlertCircle :size="12" /> 失败</span>
            </td>
            <td class="w-dur mono">
              <span :class="'dur ' + durationClass(row.durationMs)">{{ row.durationMs }}ms</span>
            </td>
            <td class="w-req mono" :title="row.requestBody ?? ''">{{ truncate(row.requestBody, 55) }}</td>
            <td class="w-err" :title="row.errorMessage ?? ''">
              <span v-if="row.errorMessage" class="err-text">{{ truncate(row.errorMessage, 35) }}</span>
              <span v-else>-</span>
            </td>
            <td class="w-op">
              <button class="btn-sm" @click="openDetail(row)">
                <Zap :size="12" /> 详情
              </button>
            </td>
          </tr>
          <tr v-if="pagedRows.length === 0 && !loading">
            <td colspan="9" class="empty-cell">暂无数据</td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- ====== 分页 ====== -->
    <div v-if="pageSize > 0" class="pager">
      <button class="pg-btn" :disabled="page <= 1" @click="goPage(page - 1)">&laquo;</button>
      <template v-for="(p, i) in pages" :key="i">
        <span v-if="p === null" class="pg-dots">…</span>
        <button v-else class="pg-btn" :class="{ 'pg-on': p === page }" @click="goPage(p)">{{ p }}</button>
      </template>
      <button class="pg-btn" :disabled="page >= totalPages" @click="goPage(page + 1)">&raquo;</button>
      <span class="pg-total">共 {{ total }} 条</span>
    </div>

    <!-- ====== 详情抽屉 ====== -->
    <Transition name="slide">
      <div v-if="detailOpen && detail" class="drawer-overlay" @click.self="closeDetail">
        <div class="drawer">
          <div class="drawer-head">
            <h3>
              <span class="mono" style="font-size:13px;">{{ detail.apiPath }}</span>
              <span v-if="detail.success === 1" class="badge badge-ok ml-8"><CheckCircle2 :size="12" /> 成功</span>
              <span v-else class="badge badge-fail ml-8"><AlertCircle :size="12" /> 失败</span>
            </h3>
            <button class="btn-icon" @click="closeDetail"><X :size="18" /></button>
          </div>

          <!-- 元信息 -->
          <div class="drawer-meta">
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

          <!-- 分段切换 -->
          <div class="tabs">
            <button
              v-if="detail.requestBody"
              class="tab"
              :class="{ 'tab-on': detailTab === 'request' }"
              @click="detailTab = 'request'"
            >请求体</button>
            <button
              v-if="detail.responseBody"
              class="tab"
              :class="{ 'tab-on': detailTab === 'response' }"
              @click="detailTab = 'response'"
            >响应体</button>
            <button
              v-if="detail.errorMessage"
              class="tab tab-err"
              :class="{ 'tab-on': detailTab === 'error' }"
              @click="detailTab = 'error'"
            >错误信息</button>
          </div>

          <!-- 内容 -->
          <div class="drawer-body">
            <pre v-if="detailTab === 'request'" class="code">{{ formatJson(detail.requestBody!) }}</pre>
            <pre v-else-if="detailTab === 'response'" class="code">{{ formatJson(detail.responseBody!) }}</pre>
            <pre v-else class="code code-err">{{ detail.errorMessage }}</pre>
          </div>

          <div class="drawer-foot">
            <button class="btn btn-primary" @click="copyDetail"><Copy :size="14" /> 复制全部</button>
            <button class="btn btn-ghost" @click="closeDetail">关闭</button>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.api-log-root {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* ====== Toast ====== */
.toast {
  position: fixed;
  top: 72px;
  right: 28px;
  z-index: 9999;
  background: var(--text, #0f172a);
  color: #fff;
  padding: 8px 18px;
  border-radius: 8px;
  font-size: 13px;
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
  border-radius: 10px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-left: 3px solid var(--border);
}
.kpi-ok { border-left-color: var(--success, #22c55e); }
.kpi-fail { border-left-color: var(--danger, #ef4444); }
.kpi-label { font-size: 12px; color: var(--text-muted); }
.kpi-val { font-size: 22px; font-weight: 700; color: var(--text); }
.kpi-val small { font-size: 13px; font-weight: 500; color: var(--text-muted); margin-left: 2px; }

/* ====== 离线提示 ====== */
.offline-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--warning-soft);
  color: var(--warning);
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
}

/* ====== 筛选栏 ====== */
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 10px 14px;
}
.date-range {
  display: flex;
  align-items: center;
  gap: 6px;
}
.date-inp {
  width: 136px;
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
  padding: 6px 12px;
  border-radius: 8px;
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
.filter-badge {
  background: var(--primary);
  color: #fff;
  font-size: 11px;
  min-width: 18px;
  height: 18px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 5px;
  font-weight: 600;
}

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

/* ====== 工具栏 ====== */
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.tool-left, .tool-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.update-time {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-muted);
}
.btn-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: 0.15s;
}
.btn-icon:hover { border-color: var(--primary); color: var(--primary); }
.spinning { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ====== 表格 ====== */
.table-wrap {
  overflow-x: auto;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface);
}
.table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.table.dim { opacity: 0.6; pointer-events: none; }
.table th {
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
.table td {
  text-align: center;
  vertical-align: middle;
  padding: 8px 10px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.table tbody tr:hover { background: var(--surface-3); }
.table tbody tr.row-fail { background: rgba(239, 68, 68, 0.04); }
.table tbody tr.row-fail:hover { background: rgba(239, 68, 68, 0.08); }
.empty-cell { padding: 40px !important; color: var(--text-muted); }

.w-num { width: 42px; color: var(--text-muted); }
.w-time { width: 120px; }
.w-path { width: auto; text-align: left !important; }
.w-desc { width: 110px; }
.w-res { width: 90px; }
.w-dur { width: 70px; }
.w-req { width: 160px; text-align: left !important; }
.w-err { width: 130px; text-align: left !important; }
.w-op { width: 72px; }

.mono { font-family: "SF Mono", "Cascadia Code", "Consolas", monospace; font-size: 12.5px; }

/* ====== Badge ====== */
.badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border-radius: 5px;
  font-size: 12px;
  font-weight: 600;
}
.badge-ok { background: rgba(34, 197, 94, 0.12); color: #16a34a; }
.badge-fail { background: rgba(239, 68, 68, 0.12); color: #dc2626; }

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
  gap: 4px;
  justify-content: center;
  margin-top: 4px;
}
.pg-btn {
  min-width: 32px;
  height: 32px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  cursor: pointer;
  transition: 0.15s;
  display: flex;
  align-items: center;
  justify-content: center;
}
.pg-btn:hover:not(:disabled) { border-color: var(--primary); }
.pg-btn:disabled { opacity: 0.4; cursor: not-allowed; }
.pg-on {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
  font-weight: 600;
}
.pg-dots { color: var(--text-muted); padding: 0 2px; }
.pg-total { font-size: 12px; color: var(--text-muted); margin-left: 8px; }

/* ====== 抽屉 ====== */
.drawer-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.35);
  z-index: 1000;
  display: flex;
  justify-content: flex-end;
}
.drawer {
  width: 560px;
  max-width: 90vw;
  background: var(--surface);
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: -4px 0 24px rgba(0, 0, 0, 0.15);
}
.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
}
.drawer-head h3 {
  font-size: 14px;
  font-weight: 600;
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  overflow: hidden;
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
.drawer-body {
  flex: 1;
  overflow: auto;
  padding: 16px 20px;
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
  border-radius: 8px;
  background: var(--surface-2);
  border: 1px solid var(--border);
}
.code-err { color: #dc2626; }

/* ====== 抽屉底部 ====== */
.drawer-foot {
  display: flex;
  gap: 10px;
  padding: 14px 20px;
  border-top: 1px solid var(--border);
  justify-content: flex-end;
}

/* ====== 过渡动画 ====== */
.fade-enter-active, .fade-leave-active { transition: opacity 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; }

.slide-enter-active, .slide-leave-active { transition: transform 0.25s ease; }
.slide-enter-from, .slide-leave-to { transform: translateX(100%); }
</style>
