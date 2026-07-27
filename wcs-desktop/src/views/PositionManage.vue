<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted } from "vue";
import {
  getPositions,
  createLocation,
  updateLocation,
  deleteLocation,
  forceUnlockLocation,
  initializeLocations,
  batchGenerateLocations,
} from "@/api/ops";
import {
  Position,
  PositionState,
  POSITION_STATE_TEXT,
  ZONE_OPTIONS,
  LocationForm,
  BatchGenerateForm,
} from "@/types";

// ============ 筛选 ============
const filterZone = ref("");
const filterState = ref("");
const filterAisle = ref("");
const keyword = ref("");

// ============ 数据 ============
const loading = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const positions = ref<Position[]>([]);
const lastUpdate = ref(0);

// ============ 状态统计 ============
const stateOrder: PositionState[] = ["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"];
const STATE_DESC: Record<string, string> = {
  FREE: "空闲",
  HAS_RACK: "有空架无货",
  HAS_RACK_GOODS: "有货",
  LOCKED: "锁定",
};
const stats = computed(() => {
  const m: Record<string, number> = {};
  stateOrder.forEach((s) => (m[s] = 0));
  positions.value.forEach((p) => (m[p.state] = (m[p.state] || 0) + 1));
  return m;
});
const totalCount = computed(() => positions.value.length);

// 前端兜底过滤（后端已按条件过滤，这里再做关键词/巷道模糊匹配）
const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  const aisle = filterAisle.value.trim();
  return positions.value.filter((p) => {
    if (filterZone.value && p.zone !== filterZone.value) return false;
    if (filterState.value && p.state !== filterState.value) return false;
    if (aisle && !String(p.aisle || "").includes(aisle)) return false;
    if (kw && !`${p.code} ${p.trayCode || ""} ${p.aisle || ""}`.toLowerCase().includes(kw))
      return false;
    return true;
  });
});

// ============ 分页 ============
const pageSize = ref(50);
const page = ref(1);
const pageCount = computed(() =>
  Math.max(1, Math.ceil(filtered.value.length / pageSize.value))
);
const paged = computed(() => {
  const start = (page.value - 1) * pageSize.value;
  return filtered.value.slice(start, start + pageSize.value);
});
watch(filtered, () => {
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

// ============ 刷新 ============
async function refresh() {
  loading.value = true;
  errorMsg.value = "";
  try {
    const data = await getPositions({
      zone: filterZone.value || undefined,
      state: filterState.value || undefined,
      aisle: filterAisle.value || undefined,
      keyword: keyword.value || undefined,
    });
    positions.value = data;
    offline.value = false;
    lastUpdate.value = Date.now();
  } catch (e: any) {
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
    if (positions.value.length === 0) positions.value = DEMO_POSITIONS;
  } finally {
    loading.value = false;
  }
}

function onFilterChange() {
  page.value = 1;
  refresh();
}
function toggleStateChip(s: string) {
  filterState.value = filterState.value === s ? "" : s;
  onFilterChange();
}
function relTime(ts: number): string {
  if (!ts) return "—";
  const s = Math.floor((Date.now() - ts) / 1000);
  if (s < 60) return `${s}秒前`;
  const m = Math.floor(s / 60);
  if (m < 60) return `${m}分钟前`;
  const h = Math.floor(m / 60);
  return `${h}小时前`;
}

// ============ 库位表单（新增/编辑） ============
const drawerOpen = ref(false);
const drawerMode = ref<"create" | "edit">("create");
const editingCode = ref("");
const form = reactive<LocationForm>(blankForm());
const availableStates = computed(() => {
  if (form.zone === "STORAGE") return stateOrder.filter((s) => s !== "HAS_RACK");
  return stateOrder;
});
watch(
  () => form.zone,
  (zone) => {
    // 存储区不允许设为"有空架无货"
    if (zone === "STORAGE" && form.state === "HAS_RACK") {
      form.state = "FREE";
    }
  }
);
function blankForm(): LocationForm {
  return {
    code: "",
    zone: "STORAGE",
    aisle: "",
    row: null,
    col: null,
    layer: null,
    state: "FREE",
    pallet: "",
  };
}
function resetForm() {
  Object.assign(form, blankForm());
}
function openCreate() {
  drawerMode.value = "create";
  resetForm();
  drawerOpen.value = true;
}
function openEdit(p: Position) {
  drawerMode.value = "edit";
  editingCode.value = p.code;
  form.code = p.code;
  form.zone = p.zone;
  form.aisle = p.aisle;
  form.row = p.row ?? null;
  form.col = p.col ?? null;
  form.layer = p.level ?? null;
  form.state = p.state;
  form.pallet = p.trayCode || "";
  drawerOpen.value = true;
}
async function submitForm() {
  if (!form.code.trim() && drawerMode.value === "create") {
    toast("请填写库位编码", "err");
    return;
  }
  if (!form.zone) {
    toast("请选择区域", "err");
    return;
  }
  const payload: LocationForm = { ...form };
  let res;
  if (drawerMode.value === "create") res = await createLocation(payload);
  else res = await updateLocation(editingCode.value, payload);
  if (res.success) {
    toast(res.message || "保存成功", "ok");
    drawerOpen.value = false;
    refresh();
  } else toast(res.message || "保存失败", "err");
}

// ============ 批量生成 ============
const genOpen = ref(false);
const genForm = reactive<BatchGenerateForm>(blankGen());
function blankGen(): BatchGenerateForm {
  return {
    prefix: "",
    separator: "-",
    aislePrefix: "A",
    aislePad: 2,
    rowPad: 2,
    colPad: 2,
    layerPad: 1,
    aisleMin: 1,
    aisleMax: 2,
    rowMin: 1,
    rowMax: 10,
    colMin: 1,
    colMax: 2,
    layerMin: 1,
    layerMax: 3,
  };
}
function openGen() {
  Object.assign(genForm, blankGen());
  genOpen.value = true;
}
async function submitGen() {
  const res = await batchGenerateLocations({ ...genForm });
  if (res.success) {
    toast(res.message || "生成成功", "ok");
    genOpen.value = false;
    refresh();
  } else toast(res.message || "生成失败", "err");
}

// ============ 危险操作二次确认 ============
async function askDelete(p: Position) {
  const ok = await confirm({
    title: "删除库位",
    message: `确认删除库位 ${p.code}？此操作不可恢复。`,
    danger: true,
    confirmText: "删除",
  });
  if (!ok) return;
  const res = await deleteLocation(p.code);
  if (res.success) {
    toast(res.message || "删除成功", "ok");
    refresh();
  } else toast(res.message || "删除失败", "err");
}
async function askUnlock(p: Position) {
  const ok = await confirm({
    title: "强制解锁",
    message: `确认强制解锁库位 ${p.code}？（${p.lockTask ? "锁定任务：" + p.lockTask : "当前未锁定"}）`,
    danger: true,
    confirmText: "解锁",
  });
  if (!ok) return;
  const res = await forceUnlockLocation(p.code);
  if (res.success) {
    toast(res.message || "解锁成功", "ok");
    refresh();
  } else toast(res.message || "解锁失败", "err");
}
async function askInit() {
  const ok = await confirm({
    title: "初始化全部库位",
    message: "将按规则重新生成全部库位，现有库位数据会被覆盖！请谨慎操作。",
    danger: true,
    confirmText: "初始化",
  });
  if (!ok) return;
  const res = await initializeLocations();
  if (res.success) {
    toast(res.message || "初始化成功", "ok");
    refresh();
  } else toast(res.message || "初始化失败", "err");
}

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

// ============ Confirm 模态 ============
const confirmState = reactive({
  open: false,
  title: "",
  message: "",
  danger: false,
  confirmText: "确定",
  cancelText: "取消",
});
let confirmResolver: ((v: boolean) => void) | null = null;
function confirm(opts: {
  title: string;
  message: string;
  danger?: boolean;
  confirmText?: string;
  cancelText?: string;
}): Promise<boolean> {
  confirmState.title = opts.title;
  confirmState.message = opts.message;
  confirmState.danger = !!opts.danger;
  confirmState.confirmText = opts.confirmText || "确定";
  confirmState.cancelText = opts.cancelText || "取消";
  confirmState.open = true;
  return new Promise((res) => (confirmResolver = res));
}
function confirmOk() {
  confirmState.open = false;
  confirmResolver?.(true);
  confirmResolver = null;
}
function confirmCancel() {
  confirmState.open = false;
  confirmResolver?.(false);
  confirmResolver = null;
}

// ============ 演示数据（离线降级） ============
const DEMO_POSITIONS: Position[] = [
  mk("IN-A01-01-1", "INBOUND_BUFFER", "A", 1, 1, 1, "FREE"),
  mk("IN-A01-02-1", "INBOUND_BUFFER", "A", 1, 2, 1, "HAS_RACK"),
  mk("OUT-A01-01-1", "OUTBOUND_BUFFER", "A", 1, 1, 1, "HAS_RACK_GOODS", "T-1001"),
  mk("OUT-A01-02-1", "OUTBOUND_BUFFER", "A", 1, 2, 1, "LOCKED", "T-1002", "TASK-7781"),
  mk("ST-A01-01-1", "STORAGE", "A", 1, 1, 1, "HAS_RACK_GOODS", "T-2001"),
  mk("ST-A01-01-2", "STORAGE", "A", 1, 1, 2, "FREE"),
  mk("ST-A01-02-1", "STORAGE", "A", 1, 2, 1, "LOCKED", "T-2002", "TASK-7782"),
  mk("ST-B02-01-1", "STORAGE", "B", 2, 1, 1, "HAS_RACK"),
  mk("ST-B02-03-1", "STORAGE", "B", 2, 3, 1, "HAS_RACK_GOODS", "T-3001"),
  mk("DOCK-D1-01-1", "DOCK", "D1", 1, 1, 1, "FREE"),
  mk("ORB-A01-01-1", "OUTBOUND_RACK_BUFFER", "A", 1, 1, 1, "HAS_RACK"),
  mk("ORB-A01-02-1", "OUTBOUND_RACK_BUFFER", "A", 1, 2, 1, "LOCKED", "T-4001", "TASK-7783"),
];
function mk(
  code: string,
  zone: string,
  aisle: string,
  row: number,
  col: number,
  level: number,
  state: PositionState,
  tray?: string,
  lock?: string
): Position {
  return {
    code,
    zone,
    zoneDesc:
      ZONE_OPTIONS.find((z) => z.code === zone)?.label || zone,
    aisle,
    row,
    col,
    level,
    state,
    status: state,
    statusText: POSITION_STATE_TEXT[state] || state,
    locked: state === "LOCKED",
    lockTask: lock || null,
    trayCode: tray || null,
  };
}

onMounted(() => {
  refresh();
});
</script>

<template>
  <div class="pm">
    <!-- 工具栏 -->
    <div class="toolbar">
      <div class="filters">
        <select v-model="filterZone" class="select" @change="onFilterChange">
          <option value="">全部区域</option>
          <option v-for="z in ZONE_OPTIONS" :key="z.code" :value="z.code">
            {{ z.label }}
          </option>
        </select>
        <input
          v-model="filterAisle"
          class="inp"
          placeholder="巷道筛选"
          @keyup.enter="onFilterChange"
          @blur="onFilterChange"
        />
        <input
          v-model="keyword"
          class="inp grow"
          placeholder="搜索 编码 / 托盘码 / 巷道"
          @keyup.enter="onFilterChange"
        />
        <button class="btn-mini" @click="onFilterChange">搜索</button>
        <button class="btn-mini ghost" @click="
          filterZone = ''; filterAisle = ''; keyword = ''; filterState=''; page=1; refresh();
        ">重置</button>
      </div>
      <div class="actions">
        <button class="btn-mini primary" @click="openCreate()">+ 新增库位</button>
        <button class="btn-mini" @click="openGen()">批量生成</button>
        <button class="btn-mini danger" @click="askInit()">初始化</button>
        <span class="sep" />
        <button class="btn-mini" @click="refresh()">刷新</button>
      </div>
    </div>

    <div v-if="offline" class="offline-bar">
      ⚠ 后端不可达（{{ errorMsg }}），当前展示离线演示数据；恢复后将自动回正。
    </div>

    <!-- KPI + 状态 chips -->
    <div class="kpis">
      <div class="kpi">
        <div class="kpi-num">{{ totalCount }}</div>
        <div class="kpi-label">库位总数</div>
      </div>
      <button
        v-for="s in stateOrder"
        :key="s"
        class="chip"
        :class="['c-' + s.toLowerCase(), { on: filterState === s }]"
        @click="toggleStateChip(s)"
      >
        <span class="dot" />{{ STATE_DESC[s] }}
        <b>{{ stats[s] }}</b>
      </button>
    </div>

    <!-- 表格 -->
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>库位编码</th>
            <th>区域</th>
            <th>巷道</th>
            <th class="num">排</th>
            <th class="num">列</th>
            <th class="num">层</th>
            <th>状态</th>
            <th>锁定任务</th>
            <th>托盘码</th>
            <th class="op">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in paged" :key="p.code" :class="{ 'row-locked': p.locked }">
            <td class="mono">{{ p.code }}</td>
            <td>{{ p.zoneDesc }}</td>
            <td>{{ p.aisle || "—" }}</td>
            <td class="num">{{ p.row ?? "—" }}</td>
            <td class="num">{{ p.col ?? "—" }}</td>
            <td class="num">{{ p.level ?? "—" }}</td>
            <td>
              <span class="badge" :class="'s-' + p.state.toLowerCase()">{{ p.statusText }}</span>
            </td>
            <td class="mono small">{{ p.lockTask || "—" }}</td>
            <td class="mono small">{{ p.trayCode || "—" }}</td>
            <td class="op">
              <button class="btn-mini" @click="openEdit(p)">编辑</button>
              <button class="btn-mini danger" @click="askUnlock(p)">解锁</button>
              <button class="btn-mini danger" @click="askDelete(p)">删除</button>
            </td>
          </tr>
          <tr v-if="paged.length === 0">
            <td colspan="10" class="empty">无匹配库位</td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 分页 -->
    <div class="pager">
      <span class="muted">共 {{ filtered.length }} 条</span>
      <select v-model.number="pageSize" class="select xs">
        <option :value="20">20/页</option>
        <option :value="50">50/页</option>
        <option :value="100">100/页</option>
        <option :value="99999">全部</option>
      </select>
      <button class="btn-mini" :disabled="page <= 1" @click="page = Math.max(1, page - 1)">上一页</button>
      <template v-for="(n, i) in pageList" :key="i">
        <span v-if="n === '…'" class="ellipsis">…</span>
        <button v-else class="btn-mini" :class="{ active: n === page }" @click="page = n as number">
          {{ n }}
        </button>
      </template>
      <button class="btn-mini" :disabled="page >= pageCount" @click="page = Math.min(pageCount, page + 1)">
        下一页
      </button>
      <span class="muted">最后更新：{{ relTime(lastUpdate) }}</span>
    </div>

    <!-- 新增/编辑抽屉 -->
    <transition name="slide">
      <div v-if="drawerOpen" class="drawer-mask" @click.self="drawerOpen = false">
        <div class="drawer">
          <div class="drawer-head">
            <h3>{{ drawerMode === "create" ? "新增库位" : "编辑库位 · " + editingCode }}</h3>
            <button class="x" @click="drawerOpen = false">×</button>
          </div>
          <div class="form">
            <label class="fld">
              <span>库位编码</span>
              <input v-model="form.code" class="inp" :disabled="drawerMode === 'edit'" placeholder="如 ST-A01-01-1" />
            </label>
            <label class="fld">
              <span>区域</span>
              <select v-model="form.zone" class="select">
                <option v-for="z in ZONE_OPTIONS" :key="z.code" :value="z.code">{{ z.label }}</option>
              </select>
            </label>
            <div class="row2">
              <label class="fld">
                <span>巷道编码</span>
                <input v-model="form.aisle" class="inp" placeholder="如 A" />
              </label>
              <label class="fld">
                <span>状态</span>
                <select v-model="form.state" class="select">
                  <option v-for="s in availableStates" :key="s" :value="s">{{ STATE_DESC[s] }}</option>
                </select>
              </label>
            </div>
            <div class="row3">
              <label class="fld"><span>排</span><input v-model.number="form.row" class="inp" type="number" /></label>
              <label class="fld"><span>列</span><input v-model.number="form.col" class="inp" type="number" /></label>
              <label class="fld"><span>层</span><input v-model.number="form.layer" class="inp" type="number" /></label>
            </div>
            <label class="fld">
              <span>托盘码（可空）</span>
              <input v-model="form.pallet" class="inp" placeholder="如 T-1001" />
            </label>
          </div>
          <div class="drawer-foot">
            <button class="btn-mini ghost" @click="drawerOpen = false">取消</button>
            <button class="btn-mini primary" @click="submitForm()">
              {{ drawerMode === "create" ? "创建" : "保存" }}
            </button>
          </div>
        </div>
      </div>
    </transition>

    <!-- 批量生成抽屉 -->
    <transition name="slide">
      <div v-if="genOpen" class="drawer-mask" @click.self="genOpen = false">
        <div class="drawer">
          <div class="drawer-head">
            <h3>批量生成库位</h3>
            <button class="x" @click="genOpen = false">×</button>
          </div>
          <div class="form">
            <div class="row2">
              <label class="fld"><span>编码前缀</span><input v-model="genForm.prefix" class="inp" placeholder="如 ST" /></label>
              <label class="fld"><span>分隔符</span><input v-model="genForm.separator" class="inp" placeholder="-" /></label>
            </div>
            <div class="row2">
              <label class="fld"><span>巷道前缀</span><input v-model="genForm.aislePrefix" class="inp" placeholder="A" /></label>
              <label class="fld"><span>巷道补零</span><input v-model.number="genForm.aislePad" class="inp" type="number" /></label>
            </div>
            <div class="row2">
              <label class="fld"><span>排 补零</span><input v-model.number="genForm.rowPad" class="inp" type="number" /></label>
              <label class="fld"><span>列 补零</span><input v-model.number="genForm.colPad" class="inp" type="number" /></label>
            </div>
            <label class="fld"><span>层 补零</span><input v-model.number="genForm.layerPad" class="inp" type="number" /></label>
            <div class="ranges">
              <div class="rng" v-for="r in ([
                ['巷道', 'aisle'], ['排', 'row'], ['列', 'col'], ['层', 'layer'],
              ] as [string, string][])" :key="r[1]">
                <span class="rng-title">{{ r[0] }}</span>
                <div class="rng-inputs">
                  <input v-model.number="genForm[(r[1] + 'Min') as keyof BatchGenerateForm]" class="inp xs" type="number" />
                  <span>~</span>
                  <input v-model.number="genForm[(r[1] + 'Max') as keyof BatchGenerateForm]" class="inp xs" type="number" />
                </div>
              </div>
            </div>
          </div>
          <div class="drawer-foot">
            <button class="btn-mini ghost" @click="genOpen = false">取消</button>
            <button class="btn-mini primary" @click="submitGen()">生成</button>
          </div>
        </div>
      </div>
    </transition>

    <!-- Confirm 模态 -->
    <div v-if="confirmState.open" class="modal-mask" @click.self="confirmCancel">
      <div class="modal" :class="{ danger: confirmState.danger }">
        <h3>{{ confirmState.title }}</h3>
        <p>{{ confirmState.message }}</p>
        <div class="modal-foot">
          <button class="btn-mini ghost" @click="confirmCancel">{{ confirmState.cancelText }}</button>
          <button class="btn-mini" :class="confirmState.danger ? 'danger' : 'primary'" @click="confirmOk">
            {{ confirmState.confirmText }}
          </button>
        </div>
      </div>
    </div>

    <!-- Toast -->
    <div class="toasts">
      <transition-group name="toast">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">{{ t.text }}</div>
      </transition-group>
    </div>
  </div>
</template>

<style scoped>
.pm {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  align-items: center;
}
.filters {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}
.actions {
  display: flex;
  gap: 8px;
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
.inp:focus,
.select:focus {
  border-color: var(--primary);
}
.inp.grow {
  min-width: 220px;
}
.select.xs,
.inp.xs {
  padding: 4px 6px;
  font-size: 12px;
  width: 64px;
}
.sep {
  width: 1px;
  height: 22px;
  background: var(--border);
}
.poll {
  font-size: 12px;
  color: var(--text-dim);
  display: flex;
  align-items: center;
  gap: 4px;
}
.btn-mini {
  background: var(--surface-2);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: 8px;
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
.btn-mini.primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.btn-mini.primary:hover {
  filter: brightness(1.1);
}
.btn-mini.ghost {
  background: transparent;
  border-color: var(--border);
}
.btn-mini.ghost:hover {
  background: var(--surface-2);
}
.btn-mini.danger {
  background: var(--surface);
  border-color: var(--danger);
  color: var(--danger);
}
.btn-mini.danger:hover {
  background: var(--danger-soft);
  border-color: var(--danger);
  color: var(--danger);
}
.btn-mini:disabled {
  opacity: 0.5;
  background: var(--surface-2);
  border-color: var(--border);
  color: var(--text-muted);
  cursor: not-allowed;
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
  align-items: center;
  flex-wrap: wrap;
}
.kpi {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 10px 16px;
  min-width: 96px;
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
.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text-dim);
  border-radius: 999px;
  padding: 6px 12px;
  font-size: 12px;
  cursor: pointer;
  transition: 0.15s;
}
.chip .dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: currentColor;
}
.chip b {
  color: var(--text);
}
.chip.on {
  border-color: var(--primary);
  color: var(--text);
  background: rgba(59, 130, 246, 0.12);
}
.c-free {
  color: #9ca3af;
}
.c-has_rack {
  color: #60a5fa;
}
.c-has_rack_goods {
  color: #4ade80;
}
.c-locked {
  color: #fbbf24;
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
  padding: 9px 12px;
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
.table th.num,
.table td.num {
  text-align: center;
}
.table tbody tr:hover {
  background: rgba(255, 255, 255, 0.03);
}
.row-locked {
  background: rgba(239, 68, 68, 0.06);
}
.row-locked:hover {
  background: rgba(239, 68, 68, 0.1);
}
.mono {
  font-family: "JetBrains Mono", ui-monospace, monospace;
}
.small {
  font-size: 12px;
  color: var(--text-dim);
}
.op {
  text-align: center;
  white-space: nowrap;
}
.op .btn-mini {
  margin-left: 4px;
  padding: 5px 9px;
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
.badge.s-free {
  background: rgba(156, 163, 175, 0.15);
  color: #9ca3af;
}
.badge.s-has_rack {
  background: rgba(59, 130, 246, 0.15);
  color: #60a5fa;
}
.badge.s-has_rack_goods {
  background: rgba(34, 197, 94, 0.15);
  color: #4ade80;
}
.badge.s-locked {
  background: rgba(245, 158, 11, 0.15);
  color: #fbbf24;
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
  width: 420px;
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
}
.x {
  background: transparent;
  border: none;
  color: var(--text-dim);
  font-size: 22px;
  cursor: pointer;
  line-height: 1;
}
.form {
  padding: 16px 18px;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
  flex: 1;
}
.fld {
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 12px;
  color: var(--text-dim);
}
.fld .inp,
.fld .select {
  font-size: 13px;
  color: var(--text);
}
.row2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.row3 {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 10px;
}
.ranges {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.rng {
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 8px 10px;
}
.rng-title {
  font-size: 12px;
  color: var(--text-dim);
  display: block;
  margin-bottom: 6px;
}
.rng-inputs {
  display: flex;
  align-items: center;
  gap: 6px;
}
.rng-inputs .inp.xs {
  width: 100%;
}
.drawer-foot {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 18px;
  border-top: 1px solid var(--border);
}
/* 确认弹窗 */
.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 60;
}
.modal {
  width: 380px;
  max-width: 92vw;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.5);
}
.modal.danger {
  border-color: rgba(239, 68, 68, 0.5);
}
.modal h3 {
  margin: 0 0 8px;
  font-size: 16px;
}
.modal p {
  margin: 0 0 18px;
  color: var(--text-dim);
  font-size: 13px;
  line-height: 1.5;
}
.modal-foot {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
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
