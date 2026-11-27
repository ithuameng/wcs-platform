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
          <span class="num">{{ stats.inboundOn }}</span>
          <span class="lbl">入库已启用</span>
        </button>
        <button class="stat s-outbound" :class="{ on: filterType === 'outbound' }" @click="toggleType('outbound')">
          <span class="num">{{ stats.outboundOn }}</span>
          <span class="lbl">出库已启用</span>
        </button>
        <div class="stat plain">
          <span class="num">{{ stats.inboundRowLevel }}</span>
          <span class="lbl">入库排级</span>
        </div>
        <div class="stat plain">
          <span class="num">{{ stats.outboundRowLevel }}</span>
          <span class="lbl">出库排级</span>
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
        <RefreshButton label="刷新" :loading="loading" @click="loadData" />
      </div>
    </div>

    <!-- ===== 卡片网格 ===== -->
    <div v-if="filteredRows.length" class="cards-grid">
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
            <div class="channel-status" :class="row.inboundOn ? 'on' : (row.inboundPending ? 'warn' : 'off')">
              {{ row.inboundOn ? (row.inboundRowLevel ? '已启用 · 排级' : '已启用 · 巷道级') : (row.inboundPending ? '已开启 · 未指定接驳位' : '未启用') }}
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
            <div class="channel-status" :class="row.outboundOn ? 'on' : (row.outboundPending ? 'warn' : 'off')">
              {{ row.outboundOn ? (row.outboundRowLevel ? '已启用 · 排级' : '已启用 · 巷道级') : (row.outboundPending ? '已开启 · 未指定接驳位' : '未启用') }}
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

        <!-- ========== 入库通道（级别与出库互相独立） ========== -->
        <div class="section">
          <div class="section-head">
            <div class="channel-icon channel-in" style="width:28px;height:28px">
              <ArrowDownToLine :size="16" />
            </div>
            <span class="section-title">入库通道</span>
            <div class="mode-tabs">
              <button
                class="mode-tab"
                :class="{ active: editForm.inboundMode === 'aisle' }"
                @click="switchMode('inbound', 'aisle')"
              >巷道级</button>
              <button
                class="mode-tab"
                :class="{ active: editForm.inboundMode === 'row' }"
                @click="switchMode('inbound', 'row')"
              >排级</button>
            </div>
            <div class="switch-slot">
              <label v-if="editForm.inboundMode === 'aisle'" class="toggle-switch">
                <input
                  type="checkbox"
                  v-model="editForm.inboundEnabled"
                  @change="onToggleInbound"
                />
                <span class="toggle-slider"></span>
              </label>
              <span v-else class="switch-hint">按排启用</span>
            </div>
          </div>

          <div v-if="inboundWarn" class="warn-tip">
            <AlertTriangle :size="13" /> {{ inboundWarn }}
          </div>

          <div v-if="!rowNumbers.length" class="section-disabled">该巷道暂无接驳位</div>

          <template v-else>
            <!-- 入库 · 巷道级：整个巷道共用一个接驳位集合 -->
            <div v-if="editForm.inboundMode === 'aisle'">
              <div v-if="editForm.inboundEnabled" class="dock-groups">
                <div class="dock-group" v-for="rowNo in rowNumbers" :key="'ia-'+rowNo">
                  <div class="dock-group-head">
                    <span class="dock-group-label">排 {{ rowNo }}</span>
                    <span class="dock-group-count">{{ (docksByRow[rowNo] || []).length }} 个接驳位</span>
                  </div>
                  <div class="dock-grid">
                    <button
                      v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                      :key="'ia-'+d.code"
                      class="dock-cell"
                      :class="{ selected: editForm.inboundDocks.includes(d.code) }"
                      @click="toggleDock(d.code, 'inbound')"
                    >{{ d.code }}</button>
                  </div>
                </div>
              </div>
              <div v-else class="section-disabled">入库通道已关闭</div>
            </div>

            <!-- 入库 · 排级：按排分别指定 -->
            <div v-else class="dock-groups">
              <div class="dock-group" v-for="rowNo in rowNumbers" :key="'ir-'+rowNo">
                <div class="dock-group-head">
                  <span class="dock-group-label">排 {{ rowNo }}</span>
                  <span class="dock-group-count">{{ (docksByRow[rowNo] || []).length }} 个接驳位</span>
                </div>
                <div class="dock-grid">
                  <button
                    v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                    :key="'ir-'+d.code"
                    class="dock-cell"
                    :class="{ selected: isDockSelectedInRow(d.code, rowNo, 'inbound') }"
                    @click="toggleDockByRow(d.code, rowNo, 'inbound')"
                  >{{ d.code }}</button>
                </div>
              </div>
            </div>
          </template>
        </div>

        <div class="divider" />

        <!-- ========== 出库通道（级别与入库互相独立） ========== -->
        <div class="section">
          <div class="section-head">
            <div class="channel-icon channel-out" style="width:28px;height:28px">
              <ArrowUpFromLine :size="16" />
            </div>
            <span class="section-title">出库通道</span>
            <div class="mode-tabs">
              <button
                class="mode-tab"
                :class="{ active: editForm.outboundMode === 'aisle' }"
                @click="switchMode('outbound', 'aisle')"
              >巷道级</button>
              <button
                class="mode-tab"
                :class="{ active: editForm.outboundMode === 'row' }"
                @click="switchMode('outbound', 'row')"
              >排级</button>
            </div>
            <div class="switch-slot">
              <label v-if="editForm.outboundMode === 'aisle'" class="toggle-switch">
                <input
                  type="checkbox"
                  v-model="editForm.outboundEnabled"
                  @change="onToggleOutbound"
                />
                <span class="toggle-slider"></span>
              </label>
              <span v-else class="switch-hint">按排启用</span>
            </div>
          </div>

          <div v-if="outboundWarn" class="warn-tip">
            <AlertTriangle :size="13" /> {{ outboundWarn }}
          </div>

          <div v-if="!rowNumbers.length" class="section-disabled">该巷道暂无接驳位</div>

          <template v-else>
            <!-- 出库 · 巷道级：整个巷道共用一个接驳位集合 -->
            <div v-if="editForm.outboundMode === 'aisle'">
              <div v-if="editForm.outboundEnabled" class="dock-groups">
                <div class="dock-group" v-for="rowNo in rowNumbers" :key="'oa-'+rowNo">
                  <div class="dock-group-head">
                    <span class="dock-group-label">排 {{ rowNo }}</span>
                    <span class="dock-group-count">{{ (docksByRow[rowNo] || []).length }} 个接驳位</span>
                  </div>
                  <div class="dock-grid">
                    <button
                      v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                      :key="'oa-'+d.code"
                      class="dock-cell"
                      :class="{ selected: editForm.outboundDocks.includes(d.code) }"
                      @click="toggleDock(d.code, 'outbound')"
                    >{{ d.code }}</button>
                  </div>
                </div>
              </div>
              <div v-else class="section-disabled">出库通道已关闭</div>
            </div>

            <!-- 出库 · 排级：按排分别指定 -->
            <div v-else class="dock-groups">
              <div class="dock-group" v-for="rowNo in rowNumbers" :key="'or-'+rowNo">
                <div class="dock-group-head">
                  <span class="dock-group-label">排 {{ rowNo }}</span>
                  <span class="dock-group-count">{{ (docksByRow[rowNo] || []).length }} 个接驳位</span>
                </div>
                <div class="dock-grid">
                  <button
                    v-for="d in sortedDocks(docksByRow[rowNo] || [])"
                    :key="'or-'+d.code"
                    class="dock-cell"
                    :class="{ selected: isDockSelectedInRow(d.code, rowNo, 'outbound') }"
                    @click="toggleDockByRow(d.code, rowNo, 'outbound')"
                  >{{ d.code }}</button>
                </div>
              </div>
            </div>
          </template>
        </div>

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
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onUnmounted } from "vue";
import {
  RotateCcw,
  ArrowDownToLine,
  ArrowUpFromLine,
  AlertTriangle,
  Save,
  Search,
  Trash2,
} from "lucide-vue-next";
import {
  getAvailableDocks,
  getDockConfigs,
  saveDockConfig,
  deleteDockConfig,
} from "@/api/ops";
import type { DockDTO, AisleDockConfig } from "@/types";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import RefreshButton from "@/components/RefreshButton.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 状态 ====================
const loading = ref(false);
const saving = ref(false);
const offline = ref(false);
const errorMsg = ref("");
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
  /** 任一方向走排级（仅用于总览徽章） */
  hasRowLevelConfig: boolean;
  /** 入库走排级（与巷道级入库互斥） */
  inboundRowLevel: boolean;
  /** 出库走排级（与巷道级出库互斥） */
  outboundRowLevel: boolean;
  /** 入库方向是否生效（已启用/已配排级 且 确实勾选了接驳位，与后端 isInboundActive() 同口径） */
  inboundOn: boolean;
  /** 出库方向是否生效（已启用/已配排级 且 确实勾选了接驳位，与后端 isOutboundActive() 同口径） */
  outboundOn: boolean;
  /** 入库已开启但未勾选任何接驳位（待配置，不会生效） */
  inboundPending: boolean;
  /** 出库已开启但未勾选任何接驳位（待配置，不会生效） */
  outboundPending: boolean;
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
      const inboundRowLevel = cfg?.inboundRowLevel ?? false;
      const outboundRowLevel = cfg?.outboundRowLevel ?? false;
      const inboundEnabled = cfg?.inboundEnabled ?? false;
      const outboundEnabled = cfg?.outboundEnabled ?? false;
      const inboundDockCodesByRow = cfg?.inboundDockCodesByRow || {};
      const outboundDockCodesByRow = cfg?.outboundDockCodesByRow || {};
      // 排级模式下巷道级列表为空，卡片上展示该方向所有排接驳位的并集
      const unionRowDocks = (m: Record<string, string[]>) => {
        const set = new Set<string>();
        Object.values(m).forEach((arr) => (arr || []).forEach((c) => set.add(c)));
        return Array.from(set);
      };
      const inboundDocks = inboundRowLevel
        ? unionRowDocks(inboundDockCodesByRow)
        : cfg?.inboundDockCodes || [];
      const outboundDocks = outboundRowLevel
        ? unionRowDocks(outboundDockCodesByRow)
        : cfg?.outboundDockCodes || [];
      // 生效判定与后端 AisleDockConfig.isInboundActive()/isOutboundActive() 对齐：
      // 必须"已启用（或已配排级）"且确实勾选了接驳位，只开开关不勾位不算生效
      const inboundOn = inboundDocks.length > 0 && (inboundEnabled || inboundRowLevel);
      const outboundOn = outboundDocks.length > 0 && (outboundEnabled || outboundRowLevel);
      // 已开启/已切排级但一个接驳位都没勾 → 待配置
      const inboundPending = !inboundOn && (inboundEnabled || inboundRowLevel);
      const outboundPending = !outboundOn && (outboundEnabled || outboundRowLevel);
      return {
        aisleCode: code,
        dockCount: docks.length,
        configured: cfg != null,
        hasRowLevelConfig: cfg?.hasRowLevelConfig ?? false,
        inboundRowLevel,
        outboundRowLevel,
        inboundOn,
        outboundOn,
        inboundPending,
        outboundPending,
        inboundEnabled,
        outboundEnabled,
        inboundDocks,
        outboundDocks,
        inboundDockCodesByRow,
        outboundDockCodesByRow,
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
      // 巷道级启用 或 入库排级，都算"入库已启用"
      return rows.filter((r) => r.inboundOn);
    case "outbound":
      return rows.filter((r) => r.outboundOn);
    default:
      return rows;
  }
});

const stats = computed(() => ({
  total: mergedRows.value.length,
  configured: mergedRows.value.filter((r) => r.configured).length,
  inboundOn: mergedRows.value.filter((r) => r.inboundOn).length,
  outboundOn: mergedRows.value.filter((r) => r.outboundOn).length,
  inboundRowLevel: mergedRows.value.filter((r) => r.inboundRowLevel).length,
  outboundRowLevel: mergedRows.value.filter((r) => r.outboundRowLevel).length,
}));

// ==================== 抽屉 ====================
const drawer = ref<AisleRow | null>(null);

// v-model:open 桥接
const drawerOpen = computed({
  get: () => drawer.value !== null,
  set: (v) => { if (!v) { drawer.value = null; } },
});

interface EditForm {
  /** 入库配置级别: aisle=巷道级, row=排级（与出库互相独立） */
  inboundMode: 'aisle' | 'row';
  /** 出库配置级别: aisle=巷道级, row=排级（与入库互相独立） */
  outboundMode: 'aisle' | 'row';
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
  inboundMode: 'aisle',
  outboundMode: 'aisle',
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

  // 入库方向：是否已有排级配置决定初始页签（与出库互相独立）
  if (row.inboundRowLevel) {
    editForm.inboundMode = 'row';
    editForm.inboundEnabled = false;
    editForm.inboundDocks = [];
  } else {
    editForm.inboundMode = 'aisle';
    editForm.inboundEnabled = row.inboundEnabled;
    editForm.inboundDocks = [...row.inboundDocks];
  }
  editForm.inboundDockCodesByRow = row.inboundDockCodesByRow
    ? JSON.parse(JSON.stringify(row.inboundDockCodesByRow))
    : {};

  // 出库方向：独立判定
  if (row.outboundRowLevel) {
    editForm.outboundMode = 'row';
    editForm.outboundEnabled = false;
    editForm.outboundDocks = [];
  } else {
    editForm.outboundMode = 'aisle';
    editForm.outboundEnabled = row.outboundEnabled;
    editForm.outboundDocks = [...row.outboundDocks];
  }
  editForm.outboundDockCodesByRow = row.outboundDockCodesByRow
    ? JSON.parse(JSON.stringify(row.outboundDockCodesByRow))
    : {};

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

/** 切换某方向的配置级别（入库/出库各自独立） */
function switchMode(channel: 'inbound' | 'outbound', mode: 'aisle' | 'row') {
  if (channel === 'inbound') {
    editForm.inboundMode = mode;
    if (mode === 'aisle') {
      editForm.inboundDockCodesByRow = {};
    } else {
      editForm.inboundEnabled = false;
      editForm.inboundDocks = [];
    }
  } else {
    editForm.outboundMode = mode;
    if (mode === 'aisle') {
      editForm.outboundDockCodesByRow = {};
    } else {
      editForm.outboundEnabled = false;
      editForm.outboundDocks = [];
    }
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

/**
 * 抽屉红字提示：当前编辑状态会导致"不生效"的情况
 * （与后端 isInboundActive()/isOutboundActive() 对齐：只开开关不勾位 = 不生效）
 */
function configWarn(
  mode: 'aisle' | 'row',
  enabled: boolean,
  selected: string[],
  byRow: Record<string, string[]>,
  scope: string,
): string {
  if (mode === 'row') {
    const rows = rowNumbers.value;
    if (!rows.length) return '';
    const emptyRows = rows.filter((r) => !(byRow[String(r)] || []).length);
    if (!emptyRows.length) return '';
    if (emptyRows.length === rows.length) {
      return `尚未为任何排勾选接驳位，保存后${scope}不会生效`;
    }
    return `排 ${emptyRows.join('、')} 尚未勾选接驳位，这些排不会生效`;
  }
  if (enabled && !selected.length) {
    return `已开启但未勾选任何接驳位，保存后${scope}不会生效`;
  }
  return '';
}

const inboundWarn = computed(() =>
  configWarn(
    editForm.inboundMode,
    editForm.inboundEnabled,
    editForm.inboundDocks,
    editForm.inboundDockCodesByRow,
    '入库通道',
  ),
);
const outboundWarn = computed(() =>
  configWarn(
    editForm.outboundMode,
    editForm.outboundEnabled,
    editForm.outboundDocks,
    editForm.outboundDockCodesByRow,
    '出库通道',
  ),
);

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
      inboundDockCodesByRow: {},
      outboundDockCodesByRow: {},
    };
    // 入库方向：按级别分别下发（与出库互相独立）
    if (editForm.inboundMode === 'row') {
      payload.inboundDockCodesByRow = editForm.inboundDockCodesByRow || {};
    } else {
      payload.inboundEnabled = editForm.inboundEnabled;
      payload.inboundDockCodes = editForm.inboundDocks;
    }
    // 出库方向：按级别分别下发（与入库互相独立）
    if (editForm.outboundMode === 'row') {
      payload.outboundDockCodesByRow = editForm.outboundDockCodesByRow || {};
    } else {
      payload.outboundEnabled = editForm.outboundEnabled;
      payload.outboundDockCodes = editForm.outboundDocks;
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

// ==================== 生命周期 ====================
onMounted(() => {
  loadData();
});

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
.channel-status.warn { color: var(--danger); }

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

/* 空态由公共 EmptyState 渲染：撑满剩余空间 + 与场景配置页同款虚线底板 */
.empty-state {
  flex: 1;
  min-height: 260px;
  border: 2px dashed var(--border);
  border-radius: var(--radius-lg);
  background: var(--surface);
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
/* 抽屉内红字提示：只开开关不勾位 / 部分排未配 */
.warn-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
  padding: 7px 10px;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  background: var(--danger-soft);
  color: var(--danger);
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.5;
}
.divider {
  height: 1px;
  background: var(--border);
  margin: 18px 0;
}

/* 头部右侧操作槽位：宽度固定，切换级别时页签位置不跳动 */
.switch-slot {
  flex: 0 0 auto;
  width: 88px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
}
.switch-hint {
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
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

/* ===== 库位格（巷道级 / 排级共用一套视觉） ===== */
.dock-groups {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.dock-group-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 7px;
}
.dock-group-label {
  padding: 1px 9px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--surface-3);
  color: var(--text);
  font-size: 12px;
  font-weight: 600;
}
.dock-group-count {
  font-size: 12px;
  color: var(--text-muted);
}
.dock-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.dock-cell {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 96px;
  height: 38px;
  padding: 0 12px;
  white-space: nowrap;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface-2);
  color: var(--text);
  font-family: var(--mono, monospace);
  font-size: 12.5px;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  transition: border-color 0.12s, background 0.12s, color 0.12s, box-shadow 0.12s;
}
.dock-cell:hover {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
}
.dock-cell.selected {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--primary) 45%, transparent);
}
.dock-cell.selected::after {
  content: "\2713";
  position: absolute;
  top: -7px;
  right: -7px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--primary);
  color: #fff;
  font-size: 10px;
  line-height: 16px;
  text-align: center;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.18);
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

</style>
