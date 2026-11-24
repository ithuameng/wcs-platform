<script setup lang="ts">
import { ref, reactive, computed, onMounted } from "vue";
import { RotateCcw, AlertCircle, CheckCircle2, XCircle } from "lucide-vue-next";
import { getAuditLogs, type AuditLogItem } from "@/api/audit";
import Pagination from "@/components/Pagination.vue";
import ToastHost from "@/components/ToastHost.vue";
import FilterBar from "@/components/FilterBar.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";
import { useClientPaging, PAGE_SIZE_ALL } from "@/composables/useClientPaging";

// ==================== 状态 ====================
const loading = ref(false);
const rows = ref<AuditLogItem[]>([]);
const failCount = ref(0);

// 时间默认值（今天）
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

// 详情抽屉
const detailOpen = ref(false);
const detail = ref<AuditLogItem | null>(null);

// ==================== 计算 ====================
const { page, pageSize, paged: pagedRows, total, resetPage } = useClientPaging(rows, 20);

const ACTION_TEXT: Record<string, string> = {
  CREATE: "新增/执行",
  UPDATE: "修改",
  DELETE: "删除",
  EXEC: "执行",
};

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
    failCount.value = all.filter((r) => r.success === 0).length;
  } catch (e: any) {
    rows.value = [];
    failCount.value = 0;
    toast("error", e?.message || "加载审计日志失败");
  } finally {
    loading.value = false;
  }
}

onMounted(fetchData);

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
}
function closeDetail() {
  detailOpen.value = false;
  detail.value = null;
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
</script>

<template>
  <div class="audit-root">
    <!-- KPI -->
    <div class="kpi-row">
      <div class="kpi">
        <span class="kpi-label">操作总数</span>
        <span class="kpi-val num">{{ total }}</span>
      </div>
      <div class="kpi kpi-ok">
        <span class="kpi-label">成功</span>
        <span class="kpi-val num">{{ total - failCount }}</span>
      </div>
      <div class="kpi kpi-fail">
        <span class="kpi-label">失败</span>
        <span class="kpi-val num">{{ failCount }}</span>
      </div>
    </div>

    <!-- 筛选栏 -->
    <FilterBar>
      <div class="date-range">
        <input v-model="filter.startTime" type="datetime-local" step="1" class="input date-inp" title="开始时间" @change="doSearch" />
        <span class="date-sep">—</span>
        <input v-model="filter.endTime" type="datetime-local" step="1" class="input date-inp" title="结束时间" @change="doSearch" />
      </div>
      <input v-model="filter.username" class="input w-user" placeholder="操作人" @keyup.enter="doSearch" />
      <input v-model="filter.module" class="input w-module" placeholder="模块（如 规则引擎）" @keyup.enter="doSearch" />
      <select v-model="filter.success" class="input w-result" @change="doSearch">
        <option :value="null">全部结果</option>
        <option :value="1">成功</option>
        <option :value="0">失败</option>
      </select>
      <input v-model="filter.keyword" class="input w-keyword" placeholder="路径/参数/结果关键字" @keyup.enter="doSearch" />
      <button v-if="hasFilter" class="btn" :disabled="loading" @click="doReset">
        <RotateCcw :size="14" /> 重置
      </button>
    </FilterBar>

    <!-- 表格 -->
    <div class="table-wrap">
      <table class="audit-table">
        <thead>
          <tr>
            <th style="width: 44px">#</th>
            <th style="width: 130px">操作时间</th>
            <th style="width: 90px">操作人</th>
            <th style="width: 110px">模块</th>
            <th style="width: 90px">操作</th>
            <th style="width: 220px">路径</th>
            <th style="width: 80px">结果</th>
            <th style="width: 70px">耗时</th>
            <th style="width: 70px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, idx) in pagedRows" :key="row.id ?? idx">
            <td class="num">{{ (page - 1) * pageSize + idx + 1 }}</td>
            <td class="mono">{{ formatTime(row.createTime) }}</td>
            <td>{{ row.username || "-" }}</td>
            <td>{{ row.module || "-" }}</td>
            <td>{{ ACTION_TEXT[row.action] || row.action || "-" }}</td>
            <td class="mono path" :title="row.path">{{ truncate(row.path, 34) }}</td>
            <td>
              <span class="result-chip" :class="row.success === 1 ? 'ok' : 'fail'">
                <CheckCircle2 v-if="row.success === 1" :size="12" />
                <XCircle v-else :size="12" />
                {{ row.success === 1 ? "成功" : "失败" }}
              </span>
            </td>
            <td class="num">{{ row.durationMs != null ? row.durationMs + "ms" : "-" }}</td>
            <td>
              <button class="btn btn-sm" @click="openDetail(row)">详情</button>
            </td>
          </tr>
          <tr v-if="pagedRows.length === 0 && !loading">
            <td colspan="9" class="empty-cell">
              <div class="empty-inner">
                <EmptyState title="当前条件下没有审计记录" />
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="loading" class="loading-mask">加载中...</div>
    </div>

    <!-- 分页 -->
    <Pagination
      v-model:page="page"
      v-model:pageSize="pageSize"
      :total="total"
      :all-value="PAGE_SIZE_ALL"
      :page-sizes="[20, 50, 100]"
      hide-on-single-page
    />

    <!-- 详情抽屉 -->
    <Teleport to="body">
      <Transition name="fade">
        <div v-if="detailOpen" class="drawer-mask" @click.self="closeDetail">
          <div class="drawer">
            <div class="drawer-head">
              <span>操作详情</span>
              <button class="btn btn-sm" @click="closeDetail">关闭</button>
            </div>
            <div class="drawer-body" v-if="detail">
              <div class="meta-grid">
                <div class="meta"><span class="meta-label">操作人</span><span>{{ detail.username || "-" }}</span></div>
                <div class="meta"><span class="meta-label">模块</span><span>{{ detail.module || "-" }}</span></div>
                <div class="meta"><span class="meta-label">操作</span><span>{{ ACTION_TEXT[detail.action] || detail.action || "-" }}</span></div>
                <div class="meta"><span class="meta-label">时间</span><span class="mono">{{ formatTime(detail.createTime) }}</span></div>
                <div class="meta"><span class="meta-label">路径</span><span class="mono">{{ detail.method }} {{ detail.path }}</span></div>
                <div class="meta"><span class="meta-label">IP</span><span class="mono">{{ detail.ip || "-" }}</span></div>
                <div class="meta"><span class="meta-label">结果</span>
                  <span class="result-chip" :class="detail.success === 1 ? 'ok' : 'fail'">
                    <CheckCircle2 v-if="detail.success === 1" :size="12" />
                    <AlertCircle v-else :size="12" />
                    {{ detail.success === 1 ? "成功" : "失败" }}
                  </span>
                </div>
                <div class="meta"><span class="meta-label">耗时</span><span class="num">{{ detail.durationMs != null ? detail.durationMs + "ms" : "-" }}</span></div>
              </div>
              <div v-if="detail.errorMessage" class="err-block">{{ detail.errorMessage }}</div>
              <div v-if="detail.params" class="json-block">
                <div class="json-title">请求参数</div>
                <pre>{{ formatJson(detail.params) }}</pre>
              </div>
              <div v-if="detail.result" class="json-block">
                <div class="json-title">返回结果</div>
                <pre>{{ formatJson(detail.result) }}</pre>
              </div>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
    <ToastHost />
  </div>
</template>

<style scoped>
.audit-root {
  display: flex;
  flex-direction: column;
  gap: 12px;
  /* 弹框内容区是横向 flex：显式占满宽度，否则右侧留白 */
  flex: 1;
  min-width: 0;
  height: auto;
}

.kpi-row {
  display: flex;
  gap: 12px;
}
.kpi {
  flex: 1;
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 9px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.kpi-label {
  font-size: 12px;
  color: var(--text-muted);
}
.kpi-val {
  font-size: 18px;
  font-weight: 600;
  color: var(--text);
  font-variant-numeric: tabular-nums;
}
.kpi-ok .kpi-val { color: var(--success); }
.kpi-fail .kpi-val { color: var(--danger); }

.date-range {
  display: flex;
  align-items: center;
  gap: 6px;
}
.date-sep {
  color: var(--text-muted);
}
.w-user { width: 110px; }
.w-module { width: 160px; }
.w-result { width: 110px; }
.w-keyword { width: 200px; }

.table-wrap {
  position: relative;
  /* 行数少时按内容收高；超过上限后内部滚动，避免弹框被撑爆 */
  flex: 0 1 auto;
  min-height: 0;
  max-height: min(460px, 52vh);
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.audit-table {
  width: 100%;
  min-width: 900px;
  table-layout: fixed;
  border-collapse: collapse;
  font-size: 12.5px;
}
.audit-table th,
.audit-table td {
  padding: 8px 10px;
  text-align: left;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.audit-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--surface-2);
  color: var(--text-muted);
  font-size: 11.5px;
  font-weight: 600;
}
.audit-table tbody tr:hover {
  background: var(--surface-3);
}
.mono {
  font-family: Consolas, "Courier New", monospace;
  font-variant-numeric: tabular-nums;
}
.num {
  font-variant-numeric: tabular-nums;
}
.path {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
}
/* 结果标签：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.result-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.result-chip.ok {
  background: var(--success-soft);
  color: var(--success);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}
.result-chip.fail {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}
/* 空态：必须是正常 table-cell，否则 colspan 失效导致只占左侧一小块 */
.empty-cell {
  height: 220px;
  padding: 24px 10px !important;
  text-align: center;
  vertical-align: middle;
}
.empty-inner {
  display: flex;
  align-items: center;
  justify-content: center;
}
.loading-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: color-mix(in srgb, var(--surface) 60%, transparent);
  color: var(--text-2);
  font-size: 13px;
}

/* 详情抽屉（z-index 高于 Modal 2000：抽屉可能从弹窗内打开，需盖住弹窗遮罩） */
.drawer-mask {
  position: fixed;
  inset: 0;
  z-index: 2100;
  display: flex;
  justify-content: flex-end;
  background: rgba(0, 0, 0, 0.35);
}
.drawer {
  width: 560px;
  max-width: 92vw;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border-left: 1px solid var(--border);
  box-shadow: -12px 0 40px rgba(0, 0, 0, 0.15);
}
.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border);
  font-weight: 600;
  font-size: 13px;
}
.drawer-body {
  flex: 1;
  overflow: auto;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 18px;
}
.meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12.5px;
  color: var(--text);
}
.meta-label {
  font-size: 11px;
  color: var(--text-muted);
}
.err-block {
  padding: 9px 11px;
  border: 1px solid var(--danger-soft);
  border-radius: var(--radius);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12.5px;
  white-space: pre-wrap;
  word-break: break-all;
}
.json-block {
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  overflow: hidden;
}
.json-title {
  padding: 6px 12px;
  background: var(--surface-2);
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-muted);
  border-bottom: 1px solid var(--border);
}
.json-block pre {
  margin: 0;
  padding: 10px 12px;
  max-height: 300px;
  overflow: auto;
  font-size: 12px;
  font-family: Consolas, "Courier New", monospace;
  color: var(--text);
  white-space: pre-wrap;
  word-break: break-all;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.18s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  .meta-grid {
    grid-template-columns: 1fr !important;
  }
}
</style>
