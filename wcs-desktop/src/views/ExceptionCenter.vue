<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  Archive,
  CheckCircle2,
  Clock,
  RefreshCw,
  RotateCcw,
  Search,
  Wrench,
} from "lucide-vue-next";
import {
  listExceptions,
  getException,
  getExceptionActions,
  resolveException,
  batchCloseExceptions,
  type ExceptionListResult,
  type ResolveActionItem,
  type TaskExceptionItem,
} from "@/api/exceptions";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import EmptyState from "@/components/EmptyState.vue";
import Pagination from "@/components/Pagination.vue";
import { toast } from "@/composables/useToast";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { useExceptionNav } from "@/composables/useExceptionNav";

// ==================== 常量 ====================
const TYPE_TEXT: Record<string, string> = {
  DISPATCH_FAIL: "下发失败",
  DEVICE_OFFLINE: "设备离线",
  PICK_FAIL: "取货失败",
  DROP_FAIL: "放货失败",
  LOCK_CONFLICT: "锁冲突",
  TIMEOUT: "执行超时",
  COMPENSATION_FAIL: "补偿失败",
  STEP_FAIL: "步骤失败",
  MANUAL: "人工介入",
};

const STATUS_TEXT: Record<string, string> = {
  OPEN: "待处置",
  RESOLVED: "已处置",
  CLOSED: "已关闭",
};

// ==================== 状态 ====================
const loading = ref(false);
const lastUpdate = ref("");
/** 自动刷新间隔（秒），0 = 关闭自动刷新 */
const pollInterval = ref(0);
const rows = ref<TaskExceptionItem[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(15);
/** 全局统计（来自后端 countOpen/countResolved/countClosed，不受筛选条件影响） */
const openCount = ref(0);
const resolvedCount = ref(0);
const closedCount = ref(0);

const filter = reactive({
  status: "OPEN" as string,
  type: "" as string,
  taskNo: "" as string,
  positionCode: "" as string,
});
/** 是否偏离默认筛选：控制“重置”按钮显隐 */
const hasFilter = computed(
  () => filter.status !== "OPEN" || !!filter.type || !!filter.taskNo || !!filter.positionCode,
);

// 批量关闭：勾选的 OPEN 异常单
const selected = ref<string[]>([]);
const batchClosing = ref(false);
/** 当前列表中可勾选（OPEN）的行 */
const openRows = computed(() => rows.value.filter((r) => r.status === "OPEN"));
const allSelected = computed(
  () => openRows.value.length > 0 && openRows.value.every((r) => selected.value.includes(r.exceptionNo)),
);

function toggleSelectAll(e: Event) {
  const checked = (e.target as HTMLInputElement).checked;
  selected.value = checked ? openRows.value.map((r) => r.exceptionNo) : [];
}

// Toast：全局统一（ToastHost），showNotice 保留旧签名作适配层
function showNotice(type: "ok" | "err", text: string) {
  toast(type === "ok" ? "success" : "error", text);
}

// 处置抽屉
const resolveOpen = ref(false);
const current = ref<TaskExceptionItem | null>(null);
const actions = ref<ResolveActionItem[]>([]);
const actionsLoading = ref(false);
const resolving = ref<string | null>(null);

// 统一确认弹窗（替代浏览器原生 confirm）
const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
async function fetchData() {
  loading.value = true;
  try {
    const params: Record<string, any> = { page: page.value, size: size.value };
    if (filter.status) params.status = filter.status;
    if (filter.type) params.type = filter.type;
    if (filter.taskNo) params.taskNo = filter.taskNo;
    if (filter.positionCode) params.positionCode = filter.positionCode;
    const result: ExceptionListResult = await listExceptions(params);
    rows.value = result.rows;
    total.value = result.total;
    openCount.value = result.openCount;
    resolvedCount.value = result.resolvedCount;
    closedCount.value = result.closedCount;
    lastUpdate.value = new Date().toLocaleTimeString();
    // 自动刷新时保留仍然存在的勾选项（避免刚勾选就被轮询清空）
    const openNos = new Set(
      result.rows.filter((r) => r.status === "OPEN").map((r) => r.exceptionNo),
    );
    selected.value = selected.value.filter((no) => openNos.has(no));
  } catch (e: any) {
    rows.value = [];
    total.value = 0;
    selected.value = [];
    showNotice("err", e?.message || "查询失败");
  } finally {
    loading.value = false;
  }
}

function doSearch() {
  page.value = 1;
  fetchData();
}

function doReset() {
  filter.status = "OPEN";
  filter.type = "";
  filter.taskNo = "";
  filter.positionCode = "";
  page.value = 1;
  fetchData();
}

/** 统计卡快捷筛选：再次点击同一状态则取消（回到全部） */
function quickStatus(status: string) {
  filter.status = filter.status === status ? "" : status;
  doSearch();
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

// ==================== 处置 ====================
async function openResolve(row: TaskExceptionItem) {
  current.value = row;
  resolveOpen.value = true;
  actions.value = [];
  actionsLoading.value = true;
  try {
    actions.value = await getExceptionActions(row.exceptionNo);
  } catch (e: any) {
    showNotice("err", e?.message || "获取可用处置动作失败");
  } finally {
    actionsLoading.value = false;
  }
}

function closeResolve() {
  resolveOpen.value = false;
  current.value = null;
  actions.value = [];
  resolving.value = null;
}

// 铃铛跳转承接：顶栏通知面板点击异常条目后，导航至此页并自动打开处置抽屉。
// 页面经 <component :is> 切换会重挂载，immediate 保证挂载时仍能取到待打开单号。
const exNav = useExceptionNav();
watch(
  () => exNav?.targetExceptionNo.value,
  async (no) => {
    if (!no) return;
    let row: TaskExceptionItem | null = rows.value.find((x) => x.exceptionNo === no) || null;
    if (!row) {
      try {
        row = await getException(no);
      } catch {
        row = null;
      }
    }
    if (row) await openResolve(row);
    exNav?.clear();
  },
  { immediate: true },
);

async function doResolve(action: ResolveActionItem) {
  if (!current.value) return;
  const isClose = action.action === "close";
  const ok = await confirm({
    title: isClose ? "关闭异常单" : "执行处置动作",
    message: isClose
      ? `确认关闭异常单 ${current.value.exceptionNo}？（不再处置，仅归档）`
      : `确认对 ${current.value.exceptionNo} 执行「${action.actionDesc}」？\n执行后将按所选处置方式收口该异常单。`,
    danger: !isClose,
    confirmText: isClose ? "关闭" : "执行",
  });
  if (!ok) return;

  resolving.value = action.action;
  try {
    await resolveException(current.value.exceptionNo, action.action);
    showNotice("ok", `已执行「${action.actionDesc}」，异常单状态已更新`);
    closeResolve();
    fetchData();
  } catch (e: any) {
    showNotice("err", e?.message || "处置失败");
  } finally {
    resolving.value = null;
  }
}

// ==================== 批量关闭 ====================
async function doBatchClose() {
  const nos = [...selected.value];
  if (nos.length === 0) return;
  const ok = await confirm({
    title: "批量关闭异常单",
    message: `确认关闭选中的 ${nos.length} 张异常单？\n仅归档（CLOSED），不执行任何处置动作。`,
    danger: true,
    confirmText: "关闭",
  });
  if (!ok) return;

  batchClosing.value = true;
  try {
    const result = await batchCloseExceptions(nos);
    if (result.skipped.length > 0) {
      const detail = result.skipped.map((s) => `${s.exceptionNo}（${s.reason}）`).join("、");
      showNotice(result.closedCount > 0 ? "ok" : "err",
        `已关闭 ${result.closedCount} 单，跳过 ${result.skipped.length} 单：${detail}`);
    } else {
      showNotice("ok", `已关闭 ${result.closedCount} 张异常单`);
    }
    selected.value = [];
    fetchData();
  } catch (e: any) {
    showNotice("err", e?.message || "批量关闭失败");
  } finally {
    batchClosing.value = false;
  }
}

// ==================== 工具 ====================
/** 处置动作图标映射（未知动作兜底扳手） */
const ACTION_ICONS: Record<string, any> = {
  close: Archive,
  PLACE_HERE: CheckCircle2,
};
function actionIcon(action: string) {
  return ACTION_ICONS[action] || Wrench;
}

function typeText(t: string) {
  return TYPE_TEXT[t] || t || "-";
}

function typeClass(t: string) {
  if (t === "COMPENSATION_FAIL") return "danger";
  if (t === "MANUAL") return "warn";
  if (t === "TIMEOUT") return "info";
  return "muted";
}

function statusText(s: string) {
  return STATUS_TEXT[s] || s || "-";
}

function formatTime(raw: string | null) {
  if (!raw) return "-";
  const d = new Date(raw);
  if (isNaN(d.getTime())) return raw.replace("T", " ").slice(0, 19);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")} ${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}:${String(d.getSeconds()).padStart(2, "0")}`;
}
</script>

<template>
  <div class="exc-root">
    <!-- 顶部：统计 + 筛选（与任务监控页同一套视觉） -->
    <div class="head card">
      <div class="stats">
        <button
          class="stat s-open"
          :class="{ on: filter.status === 'OPEN' }"
          @click="quickStatus('OPEN')"
        >
          <span class="num">{{ openCount }}</span>
          <span class="lbl">待处置</span>
        </button>
        <button
          class="stat s-ok"
          :class="{ on: filter.status === 'RESOLVED' }"
          @click="quickStatus('RESOLVED')"
        >
          <span class="num">{{ resolvedCount }}</span>
          <span class="lbl">已处置</span>
        </button>
        <button
          class="stat"
          :class="{ on: filter.status === 'CLOSED' }"
          @click="quickStatus('CLOSED')"
        >
          <span class="num">{{ closedCount }}</span>
          <span class="lbl">已关闭</span>
        </button>
        <div class="stat plain">
          <span class="num">{{ total }}</span>
          <span class="lbl">当前列表</span>
        </div>
      </div>

      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input
            v-model="filter.taskNo"
            class="input"
            placeholder="任务号"
            @keyup.enter="doSearch"
          />
        </div>
        <input
          v-model="filter.positionCode"
          class="input w-pos"
          placeholder="库位"
          @keyup.enter="doSearch"
        />
        <select v-model="filter.status" class="input w-status" @change="doSearch">
          <option value="">全部状态</option>
          <option value="OPEN">待处置</option>
          <option value="RESOLVED">已处置</option>
          <option value="CLOSED">已关闭</option>
        </select>
        <select v-model="filter.type" class="input w-type" @change="doSearch">
          <option value="">全部类型</option>
          <option v-for="(text, key) in TYPE_TEXT" :key="key" :value="key">{{ text }}</option>
        </select>
        <button v-if="hasFilter" class="btn" :disabled="loading" @click="doReset">
          <RotateCcw :size="14" /> 重置
        </button>
        <button
          v-if="selected.length > 0"
          class="btn btn-batch-close"
          :disabled="batchClosing"
          @click="doBatchClose"
        >
          <Archive :size="14" /> 批量关闭（{{ selected.length }}）
        </button>
        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 2, 5, 10]"
          :loading="loading"
          :last-update="lastUpdate"
          @refresh="fetchData"
        />
      </div>
    </div>

    <ToastHost />

    <!-- 表格：骨架常驻，刷新时不再叠加表头动画提示，避免左上角一闪 -->
    <div class="table-wrap">
      <table class="exc-table">
        <thead>
          <tr>
            <th class="col-check" style="width: 40px">
              <input
                type="checkbox"
                :checked="allSelected"
                :disabled="openRows.length === 0"
                @change="toggleSelectAll"
              />
            </th>
            <th style="width: 200px">异常单号</th>
            <th style="width: 150px">任务号</th>
            <th style="width: 70px">步骤</th>
            <th style="width: 110px">类型</th>
            <th style="width: 100px">库位</th>
            <th>失败描述</th>
            <th style="width: 90px">状态</th>
            <th style="width: 150px">处置</th>
            <th style="width: 90px">操作</th>
          </tr>
        </thead>
        <tbody v-if="rows.length > 0">
          <tr v-for="row in rows" :key="row.exceptionNo">
            <td class="col-check">
              <input
                v-if="row.status === 'OPEN'"
                v-model="selected"
                type="checkbox"
                :value="row.exceptionNo"
              />
            </td>
            <td class="mono">{{ row.exceptionNo }}</td>
            <td class="mono">{{ row.taskNo || "-" }}</td>
            <td class="num">{{ row.stepNo != null ? "#" + row.stepNo : "-" }}</td>
            <td>
              <span class="type-chip" :class="typeClass(row.type)">{{ typeText(row.type) }}</span>
            </td>
            <td class="mono">{{ row.positionCode || "-" }}</td>
            <td class="desc" :title="row.description || ''">{{ row.description || "-" }}</td>
            <td>
              <span class="status-chip" :class="row.status.toLowerCase()">{{ statusText(row.status) }}</span>
            </td>
            <td>
              <div v-if="row.status === 'OPEN'" class="dim">待人工选择动作</div>
              <div v-else class="dim">
                {{ row.resolveBy || "-" }}
                <span class="mono">{{ formatTime(row.resolveTime) }}</span>
              </div>
            </td>
            <td>
              <button
                v-if="row.status === 'OPEN'"
                class="btn btn-sm btn-primary"
                @click="openResolve(row)"
              >
                <Wrench :size="12" /> 处置
              </button>
              <button v-else class="btn btn-sm" @click="openResolve(row)">详情</button>
            </td>
          </tr>
        </tbody>
      </table>
      <!-- 无数据占位：绝对定位覆盖整块表格区域并居中，切换"加载中/无数据"不改变布局，不引起刷新闪烁 -->
      <div v-if="rows.length === 0" class="empty-overlay">
        <template v-if="loading">
          <div class="empty"><RefreshCw :size="20" class="spin" /><span>加载中…</span></div>
        </template>
        <EmptyState v-else title="当前条件下没有异常单" />
      </div>
    </div>

    <div class="pager">
      <Pagination
        v-model:page="page"
        v-model:pageSize="size"
        :total="total"
        :page-sizes="[15, 30, 50]"
        :all-value="null"
        :show-total="false"
        @update:page="fetchData"
      />
    </div>

    <!-- 处置抽屉 -->
    <Teleport to="body">
      <Transition name="fade">
        <div v-if="resolveOpen" class="drawer-mask" @click.self="closeResolve">
          <div class="drawer">
            <div class="drawer-head">
              <span>异常处置 · {{ current?.exceptionNo }}</span>
              <button class="btn btn-sm" @click="closeResolve">关闭</button>
            </div>
            <div class="drawer-body" v-if="current">
              <div class="meta-grid">
                <div class="meta"><span class="meta-label">类型</span>
                  <span class="type-chip" :class="typeClass(current.type)">{{ typeText(current.type) }}</span>
                </div>
                <div class="meta"><span class="meta-label">状态</span>
                  <span class="status-chip" :class="current.status.toLowerCase()">{{ statusText(current.status) }}</span>
                </div>
                <div class="meta"><span class="meta-label">任务号</span><span class="mono">{{ current.taskNo || "-" }}</span></div>
                <div class="meta"><span class="meta-label">步骤</span><span class="num">{{ current.stepNo != null ? "#" + current.stepNo : "-" }}</span></div>
                <div class="meta"><span class="meta-label">源位置</span><span class="mono">{{ current.fromPosition || "-" }}</span></div>
                <div class="meta"><span class="meta-label">目标位置</span><span class="mono">{{ current.toPosition || "-" }}</span></div>
                <div class="meta"><span class="meta-label">发生时间</span><span class="mono">{{ formatTime(current.createTime) }}</span></div>
                <div class="meta"><span class="meta-label">处置人</span><span>{{ current.resolveBy || "-" }}</span></div>
                <div class="meta"><span class="meta-label">处置动作</span><span>{{ current.resolveAction || "-" }}</span></div>
                <div class="meta"><span class="meta-label">处置时间</span><span class="mono">{{ formatTime(current.resolveTime) }}</span></div>
              </div>

              <div class="desc-block">
                <div class="block-title">失败描述</div>
                <div class="desc-text">{{ current.description || "-" }}</div>
              </div>

              <div class="action-block">
                <div class="block-title">
                  <Clock :size="13" /> 可用处置动作
                </div>
                <div v-if="actionsLoading" class="dim">加载中...</div>
                <div v-else-if="current.status !== 'OPEN'" class="dim">
                  该异常单已处置，不可重复操作
                </div>
                <div v-else class="action-list">
                  <!-- 处置类动作：整行卡片，图标 + 标题 + 动作码 -->
                  <button
                    v-for="a in actions.filter((x) => x.action !== 'close')"
                    :key="a.action"
                    class="action-card is-primary"
                    :disabled="resolving !== null"
                    @click="doResolve(a)"
                  >
                    <span class="ac-icon">
                      <component :is="actionIcon(a.action)" :size="16" />
                    </span>
                    <span class="ac-text">
                      <span class="ac-title">{{ a.actionDesc }}</span>
                      <span class="ac-code mono">{{ a.action }}</span>
                    </span>
                    <span v-if="resolving === a.action" class="ac-executing">执行中…</span>
                  </button>

                  <!-- 归档类动作：独立分栏，弱化展示 -->
                  <div v-if="actions.some((x) => x.action === 'close')" class="ac-divider">
                    <span>归档</span>
                  </div>
                  <button
                    v-for="a in actions.filter((x) => x.action === 'close')"
                    :key="a.action"
                    class="action-card is-close"
                    :disabled="resolving !== null"
                    @click="doResolve(a)"
                  >
                    <span class="ac-icon">
                      <Archive :size="16" />
                    </span>
                    <span class="ac-text">
                      <span class="ac-title">{{ a.actionDesc }}</span>
                      <span class="ac-code mono">{{ a.action }}</span>
                    </span>
                    <span v-if="resolving === a.action" class="ac-executing">执行中…</span>
                  </button>

                  <EmptyState v-if="actions.length === 0" size="sm" title="没有可用的处置动作" />
                </div>
                <div class="hint">
                  处置动作由后端 SPI 注册，新增处置方式无需改本页面。「就地落位」需现场确认货物已在目标位。
                </div>
              </div>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>

    <!-- 统一确认弹窗 -->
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

<style scoped>
.exc-root {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

/* ===== 顶栏：统计 + 筛选（与任务监控页同一套视觉） ===== */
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
  color: var(--text);
  font-variant-numeric: tabular-nums;
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-open .num {
  color: var(--danger);
}
.stat.s-ok .num {
  color: var(--success);
}
.stat.s-open.on {
  border-color: var(--danger);
  background: var(--danger-soft);
}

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
  width: 200px;
}

.w-status { width: 120px; }
.w-type { width: 130px; }
.w-pos { width: 120px; }

/* 批量关闭按钮：危险色软底 */
.btn-batch-close {
  background: var(--danger-soft, rgba(239, 68, 68, 0.12));
  color: var(--danger);
  border-color: transparent;
  font-weight: 500;
}
.btn-batch-close:hover:not(:disabled) {
  background: var(--danger);
  border-color: var(--danger);
  color: #fff;
}
.btn-batch-close:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
/* 勾选列 */
.col-check {
  padding-right: 4px !important;
  padding-left: 4px !important;
}
.col-check input[type="checkbox"] {
  cursor: pointer;
  accent-color: var(--primary);
  vertical-align: middle;
}

.table-wrap {
  position: relative;
  flex: 1;
  min-height: 0;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.pager {
  display: flex;
  align-items: center;
  flex-shrink: 0;
}
.exc-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.exc-table th,
.exc-table td {
  padding: 8px 10px;
  text-align: center;
  vertical-align: middle;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.exc-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
}
.exc-table tbody tr:hover {
  background: var(--surface-3);
}
.mono {
  font-family: Consolas, "Courier New", monospace;
  font-variant-numeric: tabular-nums;
}
/* 行内操作按钮：紧凑软底胶囊。全局 .btn 是 34px 高的大按钮，
   直接放进表格行显得笨重，且全局没有 .btn-sm，这里统一收小重做 */
.exc-table .btn {
  height: 26px;
  padding: 0 10px;
  border-radius: var(--radius-sm);
  font-size: 12px;
  gap: 5px;
}
/* 处置（OPEN 待处置）：主色软底，无描边，悬停实心 */
.exc-table .btn.btn-primary {
  background: var(--primary-soft, rgba(59, 130, 246, 0.12));
  color: var(--primary);
  border-color: transparent;
  font-weight: 500;
}
.exc-table .btn.btn-primary:hover {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
/* 详情（已处置/已关闭）：幽灵描边 */
.exc-table .btn:not(.btn-primary) {
  color: var(--text-muted);
  background: transparent;
}
.exc-table .btn:not(.btn-primary):hover {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft, rgba(59, 130, 246, 0.1));
}
.num {
  font-variant-numeric: tabular-nums;
}
.desc {
  max-width: 340px;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--text);
}
.dim {
  font-size: 11.5px;
  color: var(--text-muted);
}
/* 空态 / 加载态：覆盖在整块表格区域上居中（不顶开表格，也不切换容器布局） */
.empty-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding-bottom: 24px;
  color: var(--text-muted);
  font-size: 13px;
}

/* 类型 / 状态标签：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.type-chip,
.status-chip {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.type-chip.danger {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}
.type-chip.warn {
  background: var(--warning-soft);
  color: var(--warning);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
}
.type-chip.info {
  background: var(--primary-soft);
  color: var(--primary);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
}
.type-chip.muted {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}

.status-chip.open {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}
.status-chip.resolved {
  background: var(--success-soft);
  color: var(--success);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}
.status-chip.closed {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}

/* 抽屉 */
.drawer-mask {
  position: fixed;
  inset: 0;
  z-index: 60;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  justify-content: flex-end;
}
.drawer {
  width: 560px;
  max-width: 92vw;
  height: 100%;
  background: var(--surface);
  border-left: 1px solid var(--border);
  box-shadow: var(--shadow-lg);
  display: flex;
  flex-direction: column;
}
.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border-bottom: 1px solid var(--border);
  font-size: 13.5px;
  font-weight: 600;
}
.drawer-body {
  flex: 1;
  overflow: auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 16px;
}
.meta {
  display: flex;
  flex-direction: column;
  gap: 3px;
  font-size: 12.5px;
}
.meta-label {
  font-size: 11px;
  color: var(--text-muted);
}
.block-title {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  margin-bottom: 8px;
}
.desc-block,
.action-block {
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 12px;
}
.desc-text {
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--text);
  white-space: pre-wrap;
  word-break: break-all;
}
/* 处置动作卡片：纵向排列，图标 + 标题 + 动作码 */
.action-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.action-card {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 9px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.12s ease, background 0.12s ease;
}
.action-card:hover:not(:disabled) {
  border-color: var(--border-strong);
  background: var(--surface-2);
}
.action-card:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.ac-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex-shrink: 0;
  border-radius: var(--radius-sm);
  background: var(--primary-soft, rgba(59, 130, 246, 0.12));
  color: var(--primary);
}
.ac-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
}
.ac-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.ac-code {
  font-size: 11px;
  color: var(--text-muted);
  letter-spacing: 0.3px;
}
.ac-executing {
  font-size: 12px;
  color: var(--primary);
  flex-shrink: 0;
}
/* 归档分栏标题 */
.ac-divider {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-muted);
}
.ac-divider::before,
.ac-divider::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--border);
}
/* 归档动作：弱化样式 */
.action-card.is-close:hover:not(:disabled) {
  border-color: var(--text-muted);
  background: var(--surface-2);
  transform: none;
}
.action-card.is-close .ac-icon {
  background: var(--surface-3);
  color: var(--text-muted);
}
.hint {
  margin-top: 10px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--text-muted);
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.18s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
