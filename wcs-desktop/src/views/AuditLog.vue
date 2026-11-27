<script setup lang="ts">
import { ref, reactive, computed, onMounted } from "vue";
import {
  RotateCcw, Copy, AlertCircle, CheckCircle2, Search, Zap,
} from "lucide-vue-next";
import { getAuditLogs, type AuditLogItem } from "@/api/audit";
import CopyCode from "@/components/CopyCode.vue";
import DataTable, { type TableColumn } from "@/components/DataTable.vue";
import Drawer from "@/components/Drawer.vue";
import Pagination from "@/components/Pagination.vue";
import RefreshButton from "@/components/RefreshButton.vue";
import { toast } from "@/composables/useToast";
import { useClientPaging, PAGE_SIZE_ALL } from "@/composables/useClientPaging";

// ==================== 状态 ====================
const loading = ref(false);
const rows = ref<AuditLogItem[]>([]);
const successCount = ref(0);
const failCount = ref(0);

// ==================== 时间默认值（今天） ====================
function pad2(n: number) {
  return String(n).padStart(2, "0");
}
function dayTime(d: Date, h: number, m: number, s: number) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}T${pad2(h)}:${pad2(m)}:${pad2(s)}`;
}
function todayStart() {
  return dayTime(new Date(), 0, 0, 0);
}
function todayEnd() {
  return dayTime(new Date(), 23, 59, 59);
}

const filter = reactive({
  username: "" as string,
  module: "" as string,
  success: null as number | null,
  keyword: "" as string,
  startTime: todayStart(),
  endTime: todayEnd(),
});
/** 是否偏离默认筛选：控制“重置”按钮显隐 */
const hasFilter = computed(
  () => !!filter.username || !!filter.module || filter.success !== null || !!filter.keyword,
);

/** 点击统计卡切换结果筛选（再次点击取消） */
function toggleResult(v: number) {
  filter.success = filter.success === v ? null : v;
  doSearch();
}

// 详情抽屉
const detailOpen = ref(false);
const detail = ref<AuditLogItem | null>(null);
const detailTab = ref<"params" | "result" | "error">("params");

// ==================== 计算 ====================
const { page, pageSize, paged: pagedRows, total, resetPage } = useClientPaging(rows, 20);

const ACTION_TEXT: Record<string, string> = {
  CREATE: "新增/执行",
  UPDATE: "修改",
  DELETE: "删除",
  EXEC: "执行",
};

// ==================== 表格列定义 ====================
const auditColumns: TableColumn[] = [
  { key: "no", title: "#", width: "50px", align: "center" },
  { key: "createTime", title: "操作时间", width: "140px", align: "center" },
  { key: "username", title: "操作人", width: "90px", align: "center" },
  { key: "module", title: "模块", width: "110px", align: "center" },
  { key: "action", title: "动作", width: "90px", align: "center" },
  { key: "path", title: "路径", width: "220px", align: "center" },
  { key: "success", title: "结果", width: "90px", align: "center" },
  { key: "durationMs", title: "耗时", width: "70px", align: "center" },
  { key: "ops", title: "操作", width: "72px", align: "center" },
];

// ==================== 数据获取 ====================
async function fetchData() {
  loading.value = true;
  try {
    const params: any = { limit: 2000 };
    if (filter.username) params.username = filter.username;
    if (filter.module) params.module = filter.module;
    if (filter.success !== null) params.success = filter.success;
    if (filter.keyword) params.keyword = filter.keyword;
    if (filter.startTime) params.startTime = filter.startTime;
    if (filter.endTime) params.endTime = filter.endTime;

    const all = await getAuditLogs(params);
    rows.value = all;
    successCount.value = all.filter((r) => r.success === 1).length;
    failCount.value = all.filter((r) => r.success === 0).length;
  } catch (e: any) {
    rows.value = [];
    successCount.value = 0;
    failCount.value = 0;
    toast("error", e?.message || "加载审计日志失败");
  } finally {
    loading.value = false;
  }
}

onMounted(fetchData);

// ==================== 筛选操作 ====================
function doSearch() {
  resetPage();
  fetchData();
}
function doReset() {
  filter.username = "";
  filter.module = "";
  filter.success = null;
  filter.keyword = "";
  filter.startTime = todayStart();
  filter.endTime = todayEnd();
  resetPage();
  fetchData();
}

// ==================== 详情 ====================
function openDetail(row: AuditLogItem) {
  detail.value = row;
  detailOpen.value = true;
  if (row.params) detailTab.value = "params";
  else if (row.result) detailTab.value = "result";
  else if (row.errorMessage) detailTab.value = "error";
  else detailTab.value = "params";
}
function closeDetail() {
  detailOpen.value = false;
  detail.value = null;
}
async function copyDetail() {
  if (!detail.value) return;
  const d = detail.value;
  const parts: string[] = [];
  parts.push("=== 操作人 ===", d.username || "-");
  parts.push("=== 模块 ===", d.module || "-");
  parts.push("=== 操作 ===", ACTION_TEXT[d.action] || d.action || "-");
  parts.push("=== 时间 ===", formatTime(d.createTime));
  parts.push("=== 路径 ===", `${d.method} ${d.path}`);
  parts.push("=== IP ===", d.ip || "-");
  parts.push("=== 结果 ===", d.success === 1 ? "成功" : "失败");
  if (d.params) parts.push("", "=== 请求参数 ===", formatJson(d.params));
  if (d.result) parts.push("", "=== 返回结果 ===", formatJson(d.result));
  if (d.errorMessage) parts.push("", "=== 错误信息 ===", d.errorMessage);
  try {
    await navigator.clipboard.writeText(parts.join("\n"));
    toast("success", "已复制");
  } catch {
    toast("error", "复制失败");
  }
}

// ==================== 工具 ====================
function formatTime(raw: any): string {
  if (!raw) return "-";
  try {
    if (Array.isArray(raw)) {
      const [, m, d, hh = 0, mm = 0, ss = 0] = raw;
      return `${pad2(m)}-${pad2(d)} ${pad2(hh)}:${pad2(mm)}:${pad2(ss)}`;
    }
    const d = new Date(raw);
    if (isNaN(d.getTime())) return String(raw);
    return `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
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
function durationClass(ms: number | null): string {
  if (ms == null) return "";
  if (ms < 100) return "dur-fast";
  if (ms < 500) return "dur-mid";
  return "dur-slow";
}
</script>

<template>
  <div class="audit-root">

    <!-- ====== 顶部：统计 + 筛选（与接口日志页同一套视觉） ====== -->
    <div class="head card">
      <div class="stats">
        <div class="stat plain">
          <span class="num">{{ total }}</span>
          <span class="lbl">操作总数</span>
        </div>
        <button class="stat s-ok" :class="{ on: filter.success === 1 }" @click="toggleResult(1)">
          <span class="num">{{ successCount }}</span>
          <span class="lbl">成功</span>
        </button>
        <button class="stat s-fail" :class="{ on: filter.success === 0 }" @click="toggleResult(0)">
          <span class="num">{{ failCount }}</span>
          <span class="lbl">失败</span>
        </button>
      </div>

      <div class="filters">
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

        <!-- 操作人 / 模块 -->
        <input v-model="filter.username" class="input w-user" placeholder="操作人" @keyup.enter="doSearch" />
        <input v-model="filter.module" class="input w-module" placeholder="模块（如 规则引擎）" @keyup.enter="doSearch" />

        <!-- 结果 -->
        <select v-model="filter.success" class="input w-result" @change="doSearch">
          <option :value="null">全部结果</option>
          <option :value="1">成功</option>
          <option :value="0">失败</option>
        </select>

        <!-- 关键字 -->
        <div class="search">
          <Search :size="15" />
          <input
            v-model="filter.keyword"
            class="input"
            placeholder="路径 / 参数 / 结果"
            @keyup.enter="doSearch"
          />
        </div>

        <button v-if="hasFilter" class="btn btn-ghost" @click="doReset">
          <RotateCcw :size="14" /> 重置
        </button>

        <RefreshButton label="刷新" :loading="loading" @click="doSearch" />
      </div>
    </div>

    <!-- ====== 表格 ====== -->
    <div class="table-wrap">
      <DataTable
        :columns="auditColumns"
        :rows="pagedRows"
        :row-key="(r: any, idx: number) => r.id ?? idx"
        :loading="loading"
        sticky-header
        :row-class="(r: any) => (r.success === 0 ? 'row-fail' : '')"
        empty-title="没有匹配的审计记录"
        empty-hint="试试调整筛选条件或日期范围"
        @row-dblclick="openDetail"
      >
        <template #cell-no="{ idx }">
          <span class="mono">{{ (page - 1) * pageSize + idx + 1 }}</span>
        </template>
        <template #cell-createTime="{ row }">
          <span class="mono">{{ formatTime(row.createTime) }}</span>
        </template>
        <template #cell-module="{ row }">
          <span>{{ row.module || '-' }}</span>
        </template>
        <template #cell-action="{ row }">
          <span>{{ ACTION_TEXT[row.action] || row.action || '-' }}</span>
        </template>
        <template #cell-path="{ row }">
          <span class="mono" :title="row.method + ' ' + row.path">{{ truncate(row.path, 30) }}</span>
        </template>
        <template #cell-success="{ row }">
          <span v-if="row.success === 1" class="badge badge-ok"><CheckCircle2 :size="12" /> 成功</span>
          <span v-else class="badge badge-fail"><AlertCircle :size="12" /> 失败</span>
        </template>
        <template #cell-durationMs="{ row }">
          <span class="mono dur" :class="durationClass(row.durationMs)">
            {{ row.durationMs != null ? row.durationMs + 'ms' : '-' }}
          </span>
        </template>
        <template #cell-ops="{ row }">
          <button class="btn-sm" @click="openDetail(row)">
            <Zap :size="12" /> 详情
          </button>
        </template>
      </DataTable>
    </div>

    <!-- ====== 分页 ====== -->
    <Pagination
      v-model:page="page"
      v-model:pageSize="pageSize"
      :total="total"
      :all-value="PAGE_SIZE_ALL"
      :page-sizes="[20, 50, 100]"
      hide-on-single-page
    />

    <!-- ====== 详情抽屉 ====== -->
    <Drawer v-model:open="detailOpen">
      <template #title>
        <span class="mono" style="font-size:13px;">{{ detail?.method }} {{ detail?.path }}</span>
        <span v-if="detail?.success === 1" class="badge badge-ok ml-8"><CheckCircle2 :size="12" /> 成功</span>
        <span v-else class="badge badge-fail ml-8"><AlertCircle :size="12" /> 失败</span>
      </template>

      <div v-if="detail" class="drawer-meta">
        <div class="meta-item">
          <span class="meta-lbl">操作人</span><span class="meta-val">{{ detail.username || '-' }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">模块</span><span class="meta-val">{{ detail.module || '-' }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">操作</span>
          <span class="meta-val">{{ ACTION_TEXT[detail.action] || detail.action || '-' }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">时间</span><span class="meta-val mono">{{ formatTime(detail.createTime) }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">IP</span><span class="meta-val mono">{{ detail.ip || '-' }}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">耗时</span>
          <span class="meta-val mono" :class="durationClass(detail.durationMs)">
            {{ detail.durationMs != null ? detail.durationMs + 'ms' : '-' }}
          </span>
        </div>
      </div>

      <div class="tabs">
        <button
          v-if="detail?.params"
          class="tab"
          :class="{ 'tab-on': detailTab === 'params' }"
          @click="detailTab = 'params'"
        >请求参数</button>
        <button
          v-if="detail?.result"
          class="tab"
          :class="{ 'tab-on': detailTab === 'result' }"
          @click="detailTab = 'result'"
        >返回结果</button>
        <button
          v-if="detail?.errorMessage"
          class="tab tab-err"
          :class="{ 'tab-on': detailTab === 'error' }"
          @click="detailTab = 'error'"
        >错误信息</button>
      </div>

      <template v-if="detail && detailTab !== 'error'">
        <div class="code-header">
          <CopyCode
            :text="detailTab === 'params' ? (detail.params ?? '') : (detail.result ?? '')"
            :hoverOnly="false"
          >
            <span class="copy-btn-text">复制全部</span>
          </CopyCode>
        </div>
        <pre v-if="detailTab === 'params'" class="code">{{ formatJson(detail.params) }}</pre>
        <pre v-else class="code">{{ formatJson(detail.result) }}</pre>
      </template>
      <pre v-else-if="detail" class="code code-err">{{ detail?.errorMessage }}</pre>

      <template #footer>
        <button class="btn btn-ghost" @click="closeDetail">关闭</button>
        <button class="btn btn-primary" @click="copyDetail"><Copy :size="14" /> 复制全部</button>
      </template>
    </Drawer>
  </div>
</template>

<style scoped>
.audit-root {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

/* ====== 顶栏：统计 + 筛选（与接口日志页同一套视觉） ====== */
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
.stat.plain {
  cursor: default;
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
.stat.s-ok .num { color: var(--success); }
.stat.s-fail .num { color: var(--danger); }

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
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
.search .input {
  padding-left: 32px;
  width: 190px;
}

/* ====== 筛选栏 ====== */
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
.w-user { width: 110px; }
.w-module { width: 160px; }
.w-result { width: 120px; }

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
</style>
