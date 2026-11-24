<template>
  <div class="adc-page">
    <!-- ===== 顶部：统计 + 筛选（与任务监控页同一套视觉） ===== -->
    <div class="head card">
      <div class="stats">
        <button class="stat" :class="{ on: filterType === 'all' }" @click="filterType = 'all'">
          <span class="num">{{ stats.total }}</span>
          <span class="lbl">总巷道数</span>
        </button>
        <button class="stat s-configured" :class="{ on: filterType === 'configured' }" @click="toggleType('configured')">
          <span class="num">{{ stats.configured }}</span>
          <span class="lbl">已配置</span>
        </button>
        <button class="stat s-inbound" :class="{ on: filterType === 'inbound' }" @click="toggleType('inbound')">
          <span class="num">{{ stats.inboundEnabled }}</span>
          <span class="lbl">入库接驳位</span>
        </button>
        <button class="stat s-outbound" :class="{ on: filterType === 'outbound' }" @click="toggleType('outbound')">
          <span class="num">{{ stats.outboundEnabled }}</span>
          <span class="lbl">出库接驳位</span>
        </button>
        <div class="stat plain">
          <span class="num">{{ stats.rowLevel }}</span>
          <span class="lbl">排级配置</span>
        </div>
      </div>

      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input v-model="keyword" class="input" placeholder="搜索巷道编码" />
        </div>
        <select v-model="filterType" class="input">
          <option v-for="o in filterOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
        </select>
        <button
          v-if="keyword || filterType !== 'all'"
          class="btn btn-ghost"
          @click="keyword = ''; filterType = 'all'"
        >
          <RotateCcw :size="14" /> 重置
        </button>
        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 10, 30]"
          :loading="loading"
          :last-update="lastUpdate"
          @refresh="loadData"
        />
        <button class="btn btn-ghost" :disabled="reloading" @click="reloadCache">
          <RotateCcw :size="14" /> {{ reloading ? "刷新中…" : "刷新缓存" }}
        </button>
      </div>
    </div>

    <!-- ===== 卡片网格 ===== -->
    <div class="cards-grid">
      <div
        v-for="row in filteredRows"
        :key="row.aisleCode"
        class="aisle-card"
        :class="{ 'card-configured': row.configured }"
        @click="openDrawer(row)"
      >
        <!-- 卡片头 -->
        <div class="card-header">
          <div class="card-title">
            <span class="aisle-code">{{ row.aisleCode }}</span>
            <span class="dock-count">{{ row.dockCount }} 个接驳位</span>
          </div>
          <span class="config-badge" :class="row.configured ? (row.hasRowLevelConfig ? 'badge-row' : 'badge-done') : 'badge-none'">
            {{ row.hasRowLevelConfig ? '排级配置' : (row.configured ? '已配置' : '未配置') }}
          </span>
        </div>

        <!-- 入库通道 -->
        <div class="channel-row">
          <div class="channel-icon channel-in">
            <ArrowDownToLine :size="14" />
          </div>
          <div class="channel-body">
            <div class="channel-label">入库通道</div>
            <div class="channel-status" :class="row.inboundEnabled ? 'on' : 'off'">
              {{ row.inboundEnabled ? '已启用' : '未启用' }}
            </div>
          </div>
          <div class="channel-docks" v-if="row.inboundDocks">
            <span
              v-for="d in first3(row.inboundDocks)"
              :key="d"
              class="dock-tag"
            >{{ d }}</span>
            <span v-if="row.inboundDocks.length > 3" class="dock-more">
              +{{ row.inboundDocks.length - 3 }}
            </span>
          </div>
          <div v-else class="channel-empty">—</div>
        </div>

        <!-- 出库通道 -->
        <div class="channel-row">
          <div class="channel-icon channel-out">
            <ArrowUpFromLine :size="14" />
          </div>
          <div class="channel-body">
            <div class="channel-label">出库通道</div>
            <div class="channel-status" :class="row.outboundEnabled ? 'on' : 'off'">
              {{ row.outboundEnabled ? '已启用' : '未启用' }}
            </div>
          </div>
          <div class="channel-docks" v-if="row.outboundDocks">
            <span
              v-for="d in first3(row.outboundDocks)"
              :key="d"
              class="dock-tag"
            >{{ d }}</span>
            <span v-if="row.outboundDocks.length > 3" class="dock-more">
              +{{ row.outboundDocks.length - 3 }}
            </span>
          </div>
          <div v-else class="channel-empty">—</div>
        </div>
      </div>
    </div>

    <EmptyState v-if="!filteredRows.length && !loading" title="暂无接驳位数据" />

    <!-- ===== 编辑抽屉 ===== -->
    <Drawer v-model:open="drawerOpen">
      <template #title>接驳位配置 · {{ drawer?.aisleCode }}</template>

        <!-- 模式切换 -->
        <div class="mode-toggle-row">
          <span class="mode-label">配置模式</span>
          <div class="mode-tabs">
            <button
              class="mode-tab"
              :class="{ active: editForm.configMode === 'aisle' }"
              @click="switchMode('aisle')"
            >巷道级</button>
            <button
              class="mode-tab"
              :class="{ active: editForm.configMode === 'row' }"
              @click="switchMode('row')"
            >排级</button>
          </div>
        </div>

        <div class="divider" />

        <!-- ========== 巷道级配置 ========== -->
        <template v-if="editForm.configMode === 'aisle'">
          <!-- 入库配置 -->
          <div class="section">
            <div class="section-head">
              <div class="channel-icon channel-in" style="width:28px;height:28px">
                <ArrowDownToLine :size="16" />
              </div>
              <span class="section-title">入库通道</span>
              <label class="toggle-switch">
                <input
                  type="checkbox"
                  v-model="editForm.inboundEnabled"
                  @change="onToggleInbound"
                />
                <span class="toggle-slider"></span>
              </label>
            </div>

            <div v-if="editForm.inboundEnabled" class="dock-matrix">
              <div class="matrix-row matrix-header">
                <div class="matrix-corner"></div>
                <div v-for="col in dockMatrix.columns" :key="col" class="matrix-th">{{ col }}</div>
              </div>
              <div v-for="(rowNo, ridx) in dockMatrix.rows" :key="rowNo" class="matrix-row">
                <div class="matrix-th matrix-row-head">排{{ rowNo }}</div>
                <div
                  v-for="(cell, _cidx) in dockMatrix.matrix[ridx]"
                  :key="cell.key"
                  class="matrix-cell"
                  :class="{ selected: cell.dock && editForm.inboundDocks.includes(cell.dock.code) }"
                  @click="cell.dock && toggleDock(cell.dock.code, 'inbound')"
                >
                  <div class="matrix-cell-code">{{ cell.dock?.code || '-' }}</div>
                </div>
              </div>
            </div>
            <div v-else class="section-disabled">入库通道已关闭</div>
          </div>

          <div class="divider" />

          <!-- 出库配置 -->
          <div class="section">
            <div class="section-head">
              <div class="channel-icon channel-out" style="width:28px;height:28px">
                <ArrowUpFromLine :size="16" />
              </div>
              <span class="section-title">出库通道</span>
              <label class="toggle-switch">
                <input
                  type="checkbox"
                  v-model="editForm.outboundEnabled"
                  @change="onToggleOutbound"
                />
                <span class="toggle-slider"></span>
              </label>
            </div>

            <div v-if="editForm.outboundEnabled" class="dock-matrix">
              <div class="matrix-row matrix-header">
                <div class="matrix-corner"></div>
                <div v-for="col in dockMatrix.columns" :key="col" class="matrix-th">{{ col }}</div>
              </div>
              <div v-for="(rowNo, ridx) in dockMatrix.rows" :key="rowNo" class="matrix-row">
                <div class="matrix-th matrix-row-head">排{{ rowNo }}</div>
                <div
                  v-for="(cell, _cidx) in dockMatrix.matrix[ridx]"
                  :key="cell.key"
                  class="matrix-cell"
                  :class="{ selected: cell.dock && editForm.outboundDocks.includes(cell.dock.code) }"
                  @click="cell.dock && toggleDock(cell.dock.code, 'outbound')"
                >
                  <div class="matrix-cell-code">{{ cell.dock?.code || '-' }}</div>
                </div>
              </div>
            </div>
            <div v-else class="section-disabled">出库通道已关闭</div>
          </div>
        </template>

        <!-- ========== 排级配置 ========== -->
        <template v-if="editForm.configMode === 'row'">
          <div class="row-sections">
            <div class="section" v-for="rowNo in rowNumbers" :key="'row-'+rowNo">
              <!-- 排标题 -->
              <div class="row-header">
                <span class="row-header-label">排 {{ rowNo }}</span>
                <span class="row-dock-count">{{ (docksByRow[rowNo] || []).length }} 个接驳位</span>
              </div>

              <!-- 该排的入库 -->
              <div class="row-channel">
                <div class="section-head sub-head">
                  <div class="channel-icon channel-in" style="width:22px;height:22px">
                    <ArrowDownToLine :size="13" />
                  </div>
                  <span class="section-title sub-title">入库</span>
                </div>
                <div class="row-dock-grid">
                  <button
                    v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                    :key="'ri-'+d.code"
                    class="dock-chip"
                    :class="{ selected: isDockSelectedInRow(d.code, rowNo, 'inbound') }"
                    @click="toggleDockByRow(d.code, rowNo, 'inbound')"
                  >{{ d.code }}</button>
                  <span v-if="!(docksByRow[rowNo] || []).length" class="section-disabled">该排无接驳位</span>
                </div>
              </div>

              <!-- 该排的出库 -->
              <div class="row-channel">
                <div class="section-head sub-head">
                  <div class="channel-icon channel-out" style="width:22px;height:22px">
                    <ArrowUpFromLine :size="13" />
                  </div>
                  <span class="section-title sub-title">出库</span>
                </div>
                <div class="row-dock-grid">
                  <button
                    v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                    :key="'ro-'+d.code"
                    class="dock-chip"
                    :class="{ selected: isDockSelectedInRow(d.code, rowNo, 'outbound') }"
                    @click="toggleDockByRow(d.code, rowNo, 'outbound')"
                  >{{ d.code }}</button>
                  <span v-if="!(docksByRow[rowNo] || []).length" class="section-disabled">该排无接驳位</span>
                </div>
              </div>

              <div class="divider" v-if="rowNo !== rowNumbers[rowNumbers.length-1]" />
            </div>
          </div>
        </template>

      <template #footer>
        <div class="drawer-footer-row">
          <button class="btn btn-danger" @click="doDelete" :disabled="saving">
            <Trash2 :size="14" /> 删除
          </button>
          <div class="foot-right">
            <button class="btn btn-ghost" @click="closeDrawer">取消</button>
            <button class="btn btn-primary" @click="doSave" :disabled="saving">
              <Save :size="14" /> 保存
            </button>
          </div>
        </div>
      </template>
    </Drawer>
  </div>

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
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onUnmounted, watch } from "vue";
import {
  RotateCcw,
  ArrowDownToLine,
  ArrowUpFromLine,
  Save,
  Search,
  Trash2,
} from "lucide-vue-next";
import {
  getAvailableDocks,
  getDockConfigs,
  saveDockConfig,
  deleteDockConfig,
  reloadDockConfig,
} from "@/api/ops";
import type { DockDTO, AisleDockConfig } from "@/types";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import ToastHost from "@/components/ToastHost.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 状态 ====================
const loading = ref(false);
const reloading = ref(false);
const saving = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const lastUpdate = ref("");
/** 自动刷新间隔（秒），0 = 关闭自动刷新 */
const pollInterval = ref(0);
const keyword = ref("");
const filterType = ref("all");

/** 点击统计卡切换类型筛选（再次点击取消） */
function toggleType(t: string) {
  filterType.value = filterType.value === t ? "all" : t;
}

/** 类型筛选 chips */
const filterOptions = [
  { label: "全部", value: "all" },
  { label: "已配置", value: "configured" },
  { label: "入库已启用", value: "inbound" },
  { label: "出库已启用", value: "outbound" },
];

const allDocks = ref<Record<string, DockDTO[]>>({});
const configs = ref<AisleDockConfig[]>([]);

// ==================== 计算 ====================
interface AisleRow {
  aisleCode: string;
  dockCount: number;
  configured: boolean;
  hasRowLevelConfig: boolean;
  inboundEnabled: boolean;
  outboundEnabled: boolean;
  inboundDocks: string[];
  outboundDocks: string[];
  inboundDockCodesByRow: Record<string, string[]>;
  outboundDockCodesByRow: Record<string, string[]>;
  config: AisleDockConfig | null;
}

const mergedRows = computed<AisleRow[]>(() => {
  const configMap: Record<string, AisleDockConfig> = {};
  for (const c of configs.value) configMap[c.aisleCode] = c;

  const aisles = new Set([
    ...Object.keys(allDocks.value),
    ...Object.keys(configMap),
  ]);

  return Array.from(aisles)
    .sort()
    .map((code) => {
      const cfg = configMap[code] || null;
      const docks = allDocks.value[code] || [];
      return {
        aisleCode: code,
        dockCount: docks.length,
        configured: cfg != null,
        hasRowLevelConfig: cfg?.hasRowLevelConfig ?? false,
        inboundEnabled: cfg?.inboundEnabled ?? false,
        outboundEnabled: cfg?.outboundEnabled ?? false,
        inboundDocks: cfg?.inboundDockCodes || [],
        outboundDocks: cfg?.outboundDockCodes || [],
        inboundDockCodesByRow: cfg?.inboundDockCodesByRow || {},
        outboundDockCodesByRow: cfg?.outboundDockCodesByRow || {},
        config: cfg,
      };
    });
});

const filteredRows = computed(() => {
  let rows = mergedRows.value;
  if (keyword.value) {
    const kw = keyword.value.toLowerCase();
    rows = rows.filter((r) => r.aisleCode.toLowerCase().includes(kw));
  }
  switch (filterType.value) {
    case "configured":
      return rows.filter((r) => r.configured);
    case "inbound":
      return rows.filter((r) => r.inboundEnabled);
    case "outbound":
      return rows.filter((r) => r.outboundEnabled);
    default:
      return rows;
  }
});

const stats = computed(() => ({
  total: mergedRows.value.length,
  configured: mergedRows.value.filter((r) => r.configured).length,
  inboundEnabled: mergedRows.value.filter((r) => r.inboundEnabled).length,
  outboundEnabled: mergedRows.value.filter((r) => r.outboundEnabled).length,
  rowLevel: mergedRows.value.filter((r) => r.hasRowLevelConfig).length,
}));

// ==================== 抽屉 ====================
const drawer = ref<AisleRow | null>(null);

// v-model:open 桥接
const drawerOpen = computed({
  get: () => drawer.value !== null,
  set: (v) => { if (!v) { drawer.value = null; } },
});

interface EditForm {
  /** 配置模式: aisle=巷道级, row=排级 */
  configMode: 'aisle' | 'row';
  // 巷道级字段
  inboundEnabled: boolean;
  outboundEnabled: boolean;
  inboundDocks: string[];
  outboundDocks: string[];
  // 排级字段
  inboundDockCodesByRow: Record<string, string[]>;
  outboundDockCodesByRow: Record<string, string[]>;
}
const editForm = reactive<EditForm>({
  configMode: 'aisle',
  inboundEnabled: false,
  outboundEnabled: false,
  inboundDocks: [],
  outboundDocks: [],
  inboundDockCodesByRow: {},
  outboundDockCodesByRow: {},
});

const drawerDocks = computed(() => {
  if (!drawer.value) return [];
  return allDocks.value[drawer.value.aisleCode] || [];
});

interface MatrixCell {
  key: string;
  dock: DockDTO | null;
}

const dockMatrix = computed(() => {
  const docks = sortedDocks(drawerDocks.value);
  const columns = Array.from(new Set(docks.map((d) => d.columnNo).filter((c): c is number => c != null))).sort((a, b) => a - b);
  const rows = Array.from(new Set(docks.map((d) => d.rowNo).filter((r): r is number => r != null))).sort((a, b) => a - b);
  const matrix = rows.map((rowNo) => {
    return columns.map((colNo) => {
      const dock = docks.find((d) => d.rowNo === rowNo && d.columnNo === colNo) || null;
      return { key: dock?.code || `${rowNo}-${colNo}`, dock } as MatrixCell;
    });
  });
  return { columns, rows, matrix };
});
function sortedDocks(docks: DockDTO[]): DockDTO[] {
  return [...docks].sort((a, b) => {
    const ra = a.rowNo ?? 9999, rb = b.rowNo ?? 9999;
    const ca = a.columnNo ?? 9999, cb = b.columnNo ?? 9999;
    if (ra !== rb) return ra - rb;
    return ca - cb;
  });
}

function openDrawer(row: AisleRow) {
  drawer.value = row;
  if (row.hasRowLevelConfig) {
    // 排级模式
    editForm.configMode = 'row';
    editForm.inboundEnabled = false;
    editForm.outboundEnabled = false;
    editForm.inboundDocks = [];
    editForm.outboundDocks = [];
    editForm.inboundDockCodesByRow = row.inboundDockCodesByRow
      ? JSON.parse(JSON.stringify(row.inboundDockCodesByRow))
      : {};
    editForm.outboundDockCodesByRow = row.outboundDockCodesByRow
      ? JSON.parse(JSON.stringify(row.outboundDockCodesByRow))
      : {};
  } else {
    // 巷道级模式
    editForm.configMode = 'aisle';
    editForm.inboundEnabled = row.inboundEnabled;
    editForm.outboundEnabled = row.outboundEnabled;
    editForm.inboundDocks = [...row.inboundDocks];
    editForm.outboundDocks = [...row.outboundDocks];
    editForm.inboundDockCodesByRow = {};
    editForm.outboundDockCodesByRow = {};
  }

  // ESC 关闭
  const onEsc = (e: KeyboardEvent) => {
    if (e.key === "Escape") closeDrawer();
  };
  document.addEventListener("keydown", onEsc, { once: true });
}

function closeDrawer() {
  drawer.value = null;
}

function toggleDock(code: string, channel: "inbound" | "outbound") {
  const list = channel === "inbound" ? editForm.inboundDocks : editForm.outboundDocks;
  const idx = list.indexOf(code);
  if (idx >= 0) list.splice(idx, 1);
  else list.push(code);
}

function onToggleInbound() {
  if (!editForm.inboundEnabled) editForm.inboundDocks = [];
}
function onToggleOutbound() {
  if (!editForm.outboundEnabled) editForm.outboundDocks = [];
}

/** 切换配置模式 */
function switchMode(mode: 'aisle' | 'row') {
  editForm.configMode = mode;
  // 清空另一模式的数据
  if (mode === 'aisle') {
    editForm.inboundDockCodesByRow = {};
    editForm.outboundDockCodesByRow = {};
  } else {
    editForm.inboundEnabled = false;
    editForm.outboundEnabled = false;
    editForm.inboundDocks = [];
    editForm.outboundDocks = [];
  }
}

/** 排级模式：切换某排的入库接驳位 */
function toggleDockByRow(code: string, rowNo: number | string, channel: 'inbound' | 'outbound') {
  const key = String(rowNo);
  const target = channel === 'inbound' ? editForm.inboundDockCodesByRow : editForm.outboundDockCodesByRow;
  if (!target[key]) target[key] = [];
  const idx = target[key].indexOf(code);
  if (idx >= 0) target[key].splice(idx, 1);
  else target[key].push(code);
}

/** 排级模式：判断某接驳位是否已选 */
function isDockSelectedInRow(code: string, rowNo: number | string, channel: 'inbound' | 'outbound'): boolean {
  const key = String(rowNo);
  const target = channel === 'inbound' ? editForm.inboundDockCodesByRow : editForm.outboundDockCodesByRow;
  return !!(target[key] && target[key].includes(code));
}

/** 按排号分组接口位 */
const docksByRow = computed(() => {
  const map: Record<number, DockDTO[]> = {};
  for (const dock of drawerDocks.value) {
    const r = dock.rowNo ?? 0;
    if (!map[r]) map[r] = [];
    map[r].push(dock);
  }
  return map;
});

/** 排级模式下的所有排号列表 */
const rowNumbers = computed(() => {
  return Object.keys(docksByRow.value)
    .map(Number)
    .sort((a, b) => a - b);
});

// ==================== 操作 ====================
async function doSave() {
  if (!drawer.value) return;
  saving.value = true;
  try {
    const payload: any = {
      aisleCode: drawer.value.aisleCode,
      inboundEnabled: false,
      outboundEnabled: false,
      inboundDockCodes: [],
      outboundDockCodes: [],
    };
    if (editForm.configMode === 'row') {
      // 排级模式：发送排级配置，清理巷道级字段
      payload.inboundDockCodesByRow = editForm.inboundDockCodesByRow || {};
      payload.outboundDockCodesByRow = editForm.outboundDockCodesByRow || {};
    } else {
      // 巷道级模式
      payload.inboundEnabled = editForm.inboundEnabled;
      payload.outboundEnabled = editForm.outboundEnabled;
      payload.inboundDockCodes = editForm.inboundDocks;
      payload.outboundDockCodes = editForm.outboundDocks;
      payload.inboundDockCodesByRow = {};
      payload.outboundDockCodesByRow = {};
    }
    await saveDockConfig(payload);
    closeDrawer();
    await loadConfigs();
  } catch {
    toast("error", "保存失败");
  } finally {
    saving.value = false;
  }
}

async function doDelete() {
  if (!drawer.value) return;
  const ok = await confirm({
    title: "删除配置",
    message: `确定删除巷道 ${drawer.value.aisleCode} 的接驳位配置吗？`,
    danger: true,
    confirmText: "删除",
  });
  if (!ok) return;
  saving.value = true;
  try {
    await deleteDockConfig(drawer.value.aisleCode);
    closeDrawer();
    await loadConfigs();
  } catch {
    toast("error", "删除失败");
  } finally {
    saving.value = false;
  }
}

async function reloadCache() {
  reloading.value = true;
  try {
    await reloadDockConfig();
    await loadData();
  } catch {
    toast("error", "刷新缓存失败");
  } finally {
    reloading.value = false;
  }
}

// ==================== 数据加载 ====================
async function loadDocks() {
  const res = await getAvailableDocks();
  allDocks.value = res || {};
}

async function loadConfigs() {
  const res = await getDockConfigs();
  configs.value = res || [];
}

async function loadData() {
  loading.value = true;
  try {
    await Promise.all([loadDocks(), loadConfigs()]);
    lastUpdate.value = new Date().toLocaleTimeString();
    offline.value = false;
    errorMsg.value = "";
  } catch (e: any) {
    // 离线：保留最后一次成功数据；仅进入离线态时报一次错
    if (!offline.value) toast("error", e?.message || "加载巷道接驳配置失败");
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
  } finally {
    loading.value = false;
  }
}



function first3(arr: string[]): string[] {
  return arr.slice(0, 3);
}

// ==================== 轮询 ====================
let timer: number | undefined;

function startTimer() {
  stopTimer();
  if (pollInterval.value <= 0) return;
  timer = window.setInterval(loadData, pollInterval.value * 1000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
  timer = undefined;
}
watch(pollInterval, startTimer);

// ==================== 生命周期 ====================
onMounted(() => {
  loadData();
  startTimer();
});
onUnmounted(stopTimer);

// Ctrl+S 保存
function onKeydown(e: KeyboardEvent) {
  if (e.ctrlKey && e.key === "s" && drawer.value) {
    e.preventDefault();
    doSave();
  }
}
onMounted(() => document.addEventListener("keydown", onKeydown));
onUnmounted(() => document.removeEventListener("keydown", onKeydown));
</script>

<style scoped>
/* ===== 页面 ===== */
.adc-page {
  padding: 1px 0;
  height: 100%;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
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
  font-variant-numeric: tabular-nums;
  color: var(--text);
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-configured .num { color: #6366f1; }
.stat.s-inbound .num { color: #f59e0b; }
.stat.s-outbound .num { color: #8b5cf6; }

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

/* ===== 按钮 ===== */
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
  white-space: nowrap;
}
.btn:disabled { opacity: 0.6; cursor: not-allowed; }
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
.btn-ghost:hover { background: var(--primary-soft); color: var(--primary); }
.btn-danger {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: var(--danger);
}
.btn-danger:hover { background: var(--danger-soft); filter: brightness(0.92); }

/* ===== 卡片网格 ===== */
.cards-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 14px;
}
.aisle-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px;
  cursor: pointer;
  transition: 0.15s;
}
.aisle-card:hover {
  border-color: var(--primary);
  box-shadow: 0 2px 12px rgba(0,0,0,.06);
}
.card-configured {
  border-left: 3px solid var(--primary);
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.aisle-code {
  font-size: 14px;
  font-weight: 600;
  color: var(--text);
}
.dock-count {
  font-size: 12px;
  color: var(--text-muted);
  margin-left: 8px;
}
/* 配置徽章：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.config-badge {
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
.badge-done {
  background: var(--primary-soft);
  color: var(--primary);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
}
.badge-row {
  background: color-mix(in srgb, var(--accent) 15%, transparent);
  color: var(--accent);
  border-color: color-mix(in srgb, var(--accent) 30%, transparent);
}
.badge-none {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}

/* ===== 通道行 ===== */
.channel-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-top: 1px solid var(--border);
}
.channel-icon {
  width: 28px;
  height: 28px;
  border-radius: var(--radius-sm);
  display: grid;
  place-items: center;
  flex-shrink: 0;
}
.channel-in {
  background: color-mix(in srgb, var(--primary) 12%, transparent);
  color: var(--primary);
}
.channel-out {
  background: color-mix(in srgb, var(--accent) 12%, transparent);
  color: var(--accent);
}
.channel-body {
  flex: 1;
  min-width: 0;
}
.channel-label {
  font-size: 12px;
  color: var(--text-muted);
}
.channel-status {
  font-size: 12px;
  font-weight: 500;
}
.channel-status.on { color: #22c55e; }
.channel-status.off { color: var(--text-muted); }

.channel-docks {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
  max-width: 160px;
  justify-content: flex-end;
}
.dock-tag {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  font-family: monospace;
  background: var(--surface-3);
  color: var(--text-2);
}
.dock-more {
  font-size: 11px;
  color: var(--text-muted);
  padding: 2px 4px;
}
.channel-empty {
  font-size: 12px;
  color: var(--text-muted);
}

/* 空态由公共 EmptyState 渲染，这里只让它撑满剩余空间以居中 */
.empty-state {
  flex: 1;
}

.drawer-footer-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
.foot-right {
  display: flex;
  gap: 8px;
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
}
.btn-icon:hover { border-color: var(--primary); color: var(--primary); }

/* ===== 配置区 ===== */
.section { margin-bottom: 4px; }
.section-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  flex: 1;
}
.section-disabled {
  padding: 20px 0;
  text-align: center;
  font-size: 13px;
  color: var(--text-muted);
}
.divider {
  height: 1px;
  background: var(--border);
  margin: 18px 0;
}

/* 拨动开关 */
.toggle-switch {
  position: relative;
  width: 44px;
  height: 24px;
  display: inline-block;
}
.toggle-switch input {
  opacity: 0;
  width: 0;
  height: 0;
}
.toggle-slider {
  position: absolute;
  inset: 0;
  background: var(--surface-3);
  border-radius: 24px;
  cursor: pointer;
  transition: 0.2s;
}
.toggle-slider::before {
  content: "";
  position: absolute;
  width: 20px;
  height: 20px;
  left: 2px;
  top: 2px;
  background: #fff;
  border-radius: 50%;
  transition: 0.2s;
  box-shadow: 0 1px 3px rgba(0,0,0,.15);
}
.toggle-switch input:checked + .toggle-slider {
  background: var(--primary);
}
.toggle-switch input:checked + .toggle-slider::before {
  transform: translateX(20px);
}

/* 仓位网格 */
.dock-matrix {
  display: table;
  width: 100%;
  border-collapse: separate;
  border-spacing: 6px;
}
.matrix-row {
  display: table-row;
}
.matrix-header .matrix-th,
.matrix-corner {
  display: table-cell;
  text-align: center;
  font-weight: 600;
  color: var(--text-muted);
  font-size: 12px;
  padding: 8px 4px;
}
.matrix-row-head {
  display: table-cell;
  text-align: center;
  font-weight: 500;
  color: var(--text);
  font-size: 12px;
  padding: 12px 4px;
  white-space: nowrap;
}
.matrix-cell {
  display: table-cell;
  text-align: center;
  vertical-align: middle;
  padding: 8px 4px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
  cursor: pointer;
  transition: 0.12s;
  min-width: 80px;
}
.matrix-cell:hover {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.matrix-cell.selected {
  background: var(--primary-soft);
  border-color: var(--primary);
  box-shadow: 0 0 0 1px var(--primary);
}
.matrix-cell-code {
  font-family: monospace;
  font-size: 12px;
  color: var(--text);
  font-weight: 500;
  word-break: break-all;
}
.matrix-cell.selected .matrix-cell-code {
  color: var(--primary);
}

/* ===== 模式切换 ===== */
.mode-toggle-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 4px;
}
.mode-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
}
.mode-tabs {
  display: flex;
  border: 1px solid var(--border);
  border-radius: 6px;
  overflow: hidden;
}
.mode-tab {
  padding: 5px 16px;
  border: none;
  background: var(--surface);
  font-size: 12px;
  cursor: pointer;
  color: var(--text-muted);
  transition: 0.15s;
}
.mode-tab + .mode-tab {
  border-left: 1px solid var(--border);
}
.mode-tab.active {
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
}

/* ===== 排级配置 ===== */
.row-sections {
  display: flex;
  flex-direction: column;
}
.row-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 0 8px;
}
.row-header-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.row-dock-count {
  font-size: 12px;
  color: var(--text-muted);
}
.row-channel {
  padding: 4px 0;
}
.sub-head {
  margin-bottom: 6px !important;
}
.sub-title {
  font-size: 13px !important;
}
.row-dock-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding-bottom: 8px;
}
.dock-chip {
  padding: 4px 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text);
  font-size: 12px;
  font-family: monospace;
  cursor: pointer;
  transition: 0.12s;
}
.dock-chip:hover {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.dock-chip.selected {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary);
  font-weight: 600;
}

</style>
