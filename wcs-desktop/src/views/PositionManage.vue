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
  previewGenerateLocations,
  importLocations,
  getZoneTypes,
  getLocationLocks,
  lockLocation,
  releaseLocationLock,
  releaseLocationLocks,
} from "@/api/ops";
import {
  Position,
  PositionState,
  POSITION_STATE_TEXT,
  ZONE_OPTIONS,
  LocationForm,
  BatchGenerateForm,
  type ZoneTypeRecord,
  type LocationLockRecord,
  LOCATION_LOCK_TYPE_OPTIONS,
  LOCK_RELEASE_MODE_OPTIONS,
} from "@/types";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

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

// ============ 库区类型（动态，避免新增后不显示） ============
const zoneTypes = ref<ZoneTypeRecord[]>([]);
async function loadZoneTypes() {
  try {
    const res = await getZoneTypes();
    if (res.success && res.data) zoneTypes.value = res.data;
  } catch {
    // 接口失败时仍保留静态兜底
  }
}
const zoneTypeOptions = computed(() => {
  const arr = zoneTypes.value.length
    ? zoneTypes.value.map((z) => ({ code: z.zoneCode, label: z.zoneName }))
    : ZONE_OPTIONS;
  return arr;
});
function zoneDesc(code: string) {
  return zoneTypeOptions.value.find((z) => z.code === code)?.label || code;
}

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

// ============ 库位表单（新增/编辑） ============
const drawerOpen = ref(false);
const drawerMode = ref<"create" | "edit">("create");
const editingCode = ref("");
const form = reactive<LocationForm>(blankForm());
function normalizeStates(raw: unknown): PositionState[] {
  if (!raw) return [];
  if (typeof raw === "string") return raw.split(",").filter(Boolean) as PositionState[];
  return (raw as PositionState[]).filter(Boolean);
}

const availableStates = computed(() => {
  const zt = zoneTypes.value.find((z) => z.zoneCode === form.zone);
  // P4-3：LOCKED 只能由任务 casLock 产生，人工改/建一律不给选项（后端同样拒绝）。
  // 要冻结库位请用「业务锁」，它自带释放条件，不会造出解不掉的无主锁。
  const withoutLocked = stateOrder.filter((s) => s !== "LOCKED");
  if (zt && zt.allowedStates) {
    const allowed = normalizeStates(zt.allowedStates);
    return withoutLocked.filter((s) => allowed.includes(s));
  }
  // 兼容旧硬编码兜底
  let states = withoutLocked;
  if (form.zone === "STORAGE") states = states.filter((s) => s !== "HAS_RACK");
  else if (form.zone === "OUTBOUND_RACK_BUFFER") states = states.filter((s) => s !== "FREE");
  return states;
});
watch(
  () => form.zone,
  () => {
    if (!(availableStates.value as PositionState[]).includes(form.state as PositionState)) {
      form.state = availableStates.value[0];
    }
  },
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
const genPreview = ref("");
const genCount = ref(0);
const genForm = reactive<BatchGenerateForm>(blankGen());

function blankGen(): BatchGenerateForm {
  return {
    globalPrefix: "",
    separator: "",
    globalSuffix: "",
    aisleCode: "",
    segments: {
      aisle: { enabled: true, prefix: "", pad: 2 },
      row: { enabled: true, prefix: "", pad: 2 },
      col: { enabled: true, prefix: "", pad: 2 },
      layer: { enabled: true, prefix: "", pad: 2 },
    },
    range: {
      aisleMin: 1, aisleMax: 2,
      rowMin: 1, rowMax: 10,
      colMin: 1, colMax: 2,
      layerMin: 1, layerMax: 3,
    },
  };
}

function openGen() {
  Object.assign(genForm, blankGen());
  genPreview.value = "";
  genCount.value = 0;
  genOpen.value = true;
}

async function refreshPreview() {
  const res = await previewGenerateLocations({ ...genForm });
  if (res.success) {
    genPreview.value = res.preview || "";
    genCount.value = res.count || 0;
  }
}

async function submitGen() {
  const res = await batchGenerateLocations({ ...genForm });
  if (res.success) {
    toast(res.message || "生成成功", "ok");
    genOpen.value = false;
    refresh();
  } else toast(res.message || "生成失败", "err");
}

// ============ 库位业务锁（P4-3） ============
const lockOpen = ref(false);
const lockTarget = ref("");
const lockItems = ref<LocationLockRecord[]>([]);
const lockBusy = ref(false);
const lockSubmitting = ref(false);
const lockForm = reactive({
  lockType: "QC" as string,
  lockReason: "",
  releaseMode: "MANUAL" as string,
  releaseMinutes: 1440,
});

function fmtTs(ms: number | null): string {
  return ms ? new Date(ms).toLocaleString() : "—";
}

async function openLockDialog(p: Position) {
  lockTarget.value = p.code;
  lockItems.value = [];
  Object.assign(lockForm, { lockType: "QC", lockReason: "", releaseMode: "MANUAL", releaseMinutes: 1440 });
  lockOpen.value = true;
  await loadLocks();
}

async function loadLocks() {
  if (!lockTarget.value) return;
  lockBusy.value = true;
  try {
    lockItems.value = await getLocationLocks(lockTarget.value);
  } catch (e: any) {
    toast(e?.message || "查询业务锁失败", "err");
  } finally {
    lockBusy.value = false;
  }
}

async function submitLock() {
  if (lockSubmitting.value) return;
  const payload: {
    lockType: string;
    lockReason?: string;
    releaseMode: string;
    releaseMinutes?: number;
  } = {
    lockType: lockForm.lockType,
    releaseMode: lockForm.releaseMode,
    lockReason: lockForm.lockReason.trim() || undefined,
  };
  if (lockForm.releaseMode === "TIME") {
    if (!lockForm.releaseMinutes || lockForm.releaseMinutes <= 0) {
      toast("请填写有效的释放时长（分钟）", "err");
      return;
    }
    payload.releaseMinutes = lockForm.releaseMinutes;
  }
  lockSubmitting.value = true;
  try {
    const res = await lockLocation(lockTarget.value, payload);
    if (res.success) {
      toast(res.message || "已加业务锁", "ok");
      await loadLocks();
      refresh();
    } else {
      toast(res.message || "加锁失败", "err");
    }
  } catch (e: any) {
    toast(e?.message || "加锁失败", "err");
  } finally {
    lockSubmitting.value = false;
  }
}

async function releaseOne(lock: LocationLockRecord) {
  const yes = await confirm({
    title: "解除业务锁",
    message: `确认解除库位 ${lock.locationCode} 的「${lock.lockTypeDesc}」锁？解除后该库位会立刻恢复可派单。`,
    danger: true,
    confirmText: "解除",
  });
  if (!yes) return;
  try {
    const res = await releaseLocationLock(lock.lockId);
    if (res.success) {
      toast(res.message || "已解除", "ok");
      await loadLocks();
      refresh();
    } else {
      toast(res.message || "解除失败", "err");
    }
  } catch (e: any) {
    toast(e?.message || "解除失败", "err");
  }
}

async function releaseAllLocks() {
  const yes = await confirm({
    title: "解除全部业务锁",
    message: `确认解除库位 ${lockTarget.value} 的全部业务锁？解除后该库位会立刻恢复可派单。`,
    danger: true,
    confirmText: "全部解除",
  });
  if (!yes) return;
  try {
    const res = await releaseLocationLocks(lockTarget.value);
    if (res.success) {
      toast(res.message || "已解除", "ok");
      await loadLocks();
      refresh();
    } else {
      toast(res.message || "解除失败", "err");
    }
  } catch (e: any) {
    toast(e?.message || "解除失败", "err");
  }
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

// ============ CSV 导入（上传弹窗 + 拖拽 + 模板下载） ============
const importOpen = ref(false);
const importBusy = ref(false);
const importDragOver = ref(false);
const importFileName = ref("");
const importResult = ref<{ success: number; skip: number; fail: number; errors?: string[] } | null>(null);
const importResultDrawer = ref(false);

/** 打开导入弹窗 */
function openImport() {
  importOpen.value = true;
  importBusy.value = false;
  importDragOver.value = false;
  importFileName.value = "";
  importResult.value = null;
}

/** 下载导入模板（仅表头 + 一行示例，格式与导出一致） */
function downloadTemplate() {
  const headers = ["库位编码", "区域", "巷道", "排", "列", "层", "状态", "锁定任务", "锁前状态", "托盘码"];
  const example = ["B01-01-01-01", "存储区", "01", "1", "1", "1", "空闲", "", "", ""];
  const csv = "\uFEFF" + [headers, example].map((r) => r.join(",")).join("\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "库位导入模板.csv";
  a.click();
  URL.revokeObjectURL(url);
}

/** 读取 CSV 文件内容并执行上传 */
async function uploadCsv(file: File) {
  importBusy.value = true;
  importResult.value = null;
  importFileName.value = file.name;
  try {
    const buffer = await file.arrayBuffer();
    const bytes = new Uint8Array(buffer);
    // 检测 UTF-8 BOM → 按 UTF-8 解码；否则 Excel 另存为 CSV 默认 GBK
    const text = (bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf)
      ? new TextDecoder("utf-8").decode(buffer)
      : new TextDecoder("gbk").decode(buffer);
    const res = await importLocations(text);
    if (res.success) {
      const hasErrors = (res.errors?.length ?? 0) > 0;
      importResult.value = {
        success: res.successCount ?? 0,
        skip: res.skipLockedCount ?? 0,
        fail: res.errorCount ?? 0,
        errors: res.errors,
      };
      if (hasErrors) importResultDrawer.value = true;
      toast(res.message || "导入完成", "ok");
      refresh();
    } else {
      toast(res.message || "导入失败", "err");
    }
  } catch (e: any) {
    toast("导入失败: " + (e?.message || "未知错误"), "err");
  } finally {
    importBusy.value = false;
  }
}

/** 点击选择文件 */
function importPickFile() {
  const input = document.createElement("input");
  input.type = "file";
  input.accept = ".csv";
  input.onchange = (e) => {
    const file = (e.target as HTMLInputElement).files?.[0];
    if (file) uploadCsv(file);
  };
  input.click();
}

/** 拖拽进入 */
function onImportDragOver(e: DragEvent) {
  e.preventDefault();
  importDragOver.value = true;
}
function onImportDragLeave() {
  importDragOver.value = false;
}
function onImportDrop(e: DragEvent) {
  e.preventDefault();
  importDragOver.value = false;
  const file = e.dataTransfer?.files?.[0];
  if (file) uploadCsv(file);
}

// ============ CSV 导出 ============
function escapeCsv(val: string | number | null | undefined): string {
  const s = val == null ? "" : String(val);
  if (s.includes(",") || s.includes('"') || s.includes("\n")) {
    return '"' + s.replace(/"/g, '""') + '"';
  }
  return s;
}

function downloadCSV() {
  const headers = ["库位编码", "区域", "巷道", "排", "列", "层", "状态", "锁定任务", "锁前状态", "托盘码"];
  const rows = filtered.value.map((p) => [
    p.code,
    p.zoneDesc || "",
    p.aisle || "",
    p.row ?? "",
    p.col ?? "",
    p.level ?? "",
    p.statusText || "",
    p.lockTask || "",
    p.preLockState ? (POSITION_STATE_TEXT[p.preLockState as PositionState] ?? p.preLockState) : "",
    p.trayCode || "",
  ]);

  const BOM = "\uFEFF";
  const csv = BOM + [headers, ...rows].map((r) => r.map(escapeCsv).join(",")).join("\n");

  const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, "0");
  const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}_${pad(
    now.getHours()
  )}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
  a.download = `库位管理_${stamp}.csv`;
  a.click();
  URL.revokeObjectURL(url);
  toast(`已导出 ${rows.length} 条记录`, "ok");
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
      zoneDesc: zoneDesc(zone),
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
    preLockState: null,
    businessLock: null,
  };
}

onMounted(() => {
  loadZoneTypes();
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
          <option v-for="z in zoneTypeOptions" :key="z.code" :value="z.code">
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
        <button class="btn-mini" @click="openImport()">导入</button>
        <button class="btn-mini" @click="downloadCSV()">导出</button>
        <button class="btn-mini" @click="refresh()">刷新</button>
      </div>
    </div>

    <div v-if="offline" class="offline-bar">
      ⚠ 后端不可达（{{ errorMsg }}），当前展示离线演示数据；恢复后将自动回正。
    </div>

    <!-- 状态 chips -->
    <div class="kpis">
      <button
        v-for="s in stateOrder"
        :key="s"
        class="chip"
        :class="['c-' + s.toLowerCase(), { on: filterState === s }]"
        @click="toggleStateChip(s)"
      >
        {{ STATE_DESC[s] }}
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
            <th>锁前状态</th>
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
              <span v-if="p.businessLock" class="badge biz" :title="'业务锁：' + p.businessLock">
                {{ p.businessLock }}
              </span>
            </td>
            <td class="mono small">{{ p.lockTask || "—" }}</td>
            <td class="mono small">{{ p.preLockState ? (POSITION_STATE_TEXT[p.preLockState as PositionState] ?? p.preLockState) : "—" }}</td>
            <td class="mono small">{{ p.trayCode || "—" }}</td>
            <td class="op">
              <button class="btn-mini" @click="openEdit(p)">编辑</button>
              <button class="btn-mini" :class="{ 'biz-on': !!p.businessLock }" @click="openLockDialog(p)">业务锁</button>
              <button class="btn-mini danger" @click="askUnlock(p)">解锁</button>
              <button class="btn-mini danger" @click="askDelete(p)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="paged.length === 0" class="table-empty">无匹配库位</div>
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
    </div>

    <!-- 库位业务锁 -->
    <Drawer v-model:open="lockOpen" :title="'业务锁 · ' + lockTarget">
      <div class="form">
        <div class="lock-hint">
          业务锁与任务锁相互独立：被业务锁的库位不再接受任何新任务派单，在途任务照常跑完。
          质检扣留 / 人工挂起的库位状态可能仍显示为空闲或有货 —— 看状态位是看不出来的。
        </div>

        <div class="lock-form">
          <div class="row2">
            <label class="fld">
              <span>锁类型</span>
              <select v-model="lockForm.lockType" class="select">
                <option v-for="t in LOCATION_LOCK_TYPE_OPTIONS" :key="t.code" :value="t.code" :title="t.hint">
                  {{ t.label }}
                </option>
              </select>
            </label>
            <label class="fld">
              <span>释放方式</span>
              <select v-model="lockForm.releaseMode" class="select">
                <option v-for="m in LOCK_RELEASE_MODE_OPTIONS" :key="m.code" :value="m.code">
                  {{ m.label }}
                </option>
              </select>
            </label>
          </div>
          <div class="row2">
            <label class="fld">
              <span>锁原因</span>
              <input v-model="lockForm.lockReason" class="inp" placeholder="如 质检待判定 / 客户退货待处理" />
            </label>
            <label v-if="lockForm.releaseMode === 'TIME'" class="fld">
              <span>释放时长（分钟）</span>
              <input v-model.number="lockForm.releaseMinutes" class="inp" type="number" min="1" />
            </label>
          </div>
          <div class="lock-actions">
            <button class="btn-mini primary" :disabled="lockSubmitting" @click="submitLock()">加锁</button>
          </div>
        </div>

        <div class="lock-list">
          <div class="lock-list-head">
            <span>当前业务锁（{{ lockItems.length }}）</span>
            <button v-if="lockItems.length" class="btn-mini ghost" @click="releaseAllLocks()">全部解除</button>
          </div>
          <div v-if="lockBusy" class="muted">加载中…</div>
          <div v-else-if="lockItems.length === 0" class="muted">该库位当前没有业务锁</div>
          <div v-for="l in lockItems" :key="l.lockId" class="lock-item">
            <div class="lock-item-main">
              <span class="badge biz">{{ l.lockTypeDesc }}</span>
              <span class="lock-reason">{{ l.lockReason || "—" }}</span>
              <button class="btn-mini danger" @click="releaseOne(l)">解除</button>
            </div>
            <div class="lock-item-sub">
              <span>{{ l.releaseDesc }}</span>
              <span>·</span>
              <span>{{ l.lockedBy || "系统" }}</span>
              <span>·</span>
              <span>{{ fmtTs(l.createdAt) }}</span>
            </div>
          </div>
        </div>
      </div>
      <template #footer>
        <button class="btn-mini ghost" @click="lockOpen = false">关闭</button>
      </template>
    </Drawer>

    <!-- 新增/编辑抽屉 -->
    <Drawer v-model:open="drawerOpen">
      <template #title>{{ drawerMode === "create" ? "新增库位" : "编辑库位 · " + editingCode }}</template>
      <div class="form">
        <label class="fld">
          <span>库位编码</span>
          <input v-model="form.code" class="inp" :disabled="drawerMode === 'edit'" placeholder="如 ST-A01-01-1" />
        </label>
        <label class="fld">
          <span>区域</span>
          <select v-model="form.zone" class="select">
            <option v-for="z in zoneTypeOptions" :key="z.code" :value="z.code">{{ z.label }}</option>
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
      <template #footer>
        <button class="btn-mini ghost" @click="drawerOpen = false">取消</button>
        <button class="btn-mini primary" @click="submitForm()">
          {{ drawerMode === "create" ? "创建" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 批量生成抽屉 -->
    <Drawer v-model:open="genOpen" title="批量生成库位">
      <div class="form">
        <!-- 全局设置 -->
        <div class="row3">
          <label class="fld"><span>编码前缀</span><input v-model="genForm.globalPrefix" class="inp" placeholder="如 ST" @blur="refreshPreview" /></label>
          <label class="fld"><span>分隔符</span><input v-model="genForm.separator" class="inp" placeholder="留空则无分隔" @blur="refreshPreview" /></label>
          <label class="fld"><span>编码后缀</span><input v-model="genForm.globalSuffix" class="inp" placeholder="可选" @blur="refreshPreview" /></label>
        </div>

        <!-- 分段设置 -->
        <div class="seg-group">
          <div class="seg-head"><span>分段开关</span><span>前缀</span><span>补零</span></div>
          <template v-for="s in [
            ['巷道', 'aisle'], ['排', 'row'], ['列', 'col'], ['层', 'layer'],
          ]" :key="s[1]">
            <!-- 巷道未勾选时：显示独立的巷道编码输入 -->
            <div v-if="s[1] === 'aisle' && !genForm.segments.aisle.enabled" class="seg-row">
              <label class="seg-check">
                <input type="checkbox" v-model="genForm.segments.aisle.enabled" @change="refreshPreview" />
                <span>巷道</span>
              </label>
              <input v-model="genForm.aisleCode" class="inp" placeholder="巷道编码（如 A01）" @blur="refreshPreview" />
            </div>
            <!-- 正常分段行（巷道已勾选 或 非巷道） -->
            <div v-else class="seg-row">
              <label class="seg-check">
                <input type="checkbox" v-model="genForm.segments[s[1]].enabled" @change="refreshPreview" />
                <span>{{ s[0] }}</span>
              </label>
              <input v-model="genForm.segments[s[1]].prefix" class="inp" placeholder="前缀" :disabled="!genForm.segments[s[1]].enabled" @blur="refreshPreview" />
              <input v-model.number="genForm.segments[s[1]].pad" class="inp xs" type="number" min="0" :disabled="!genForm.segments[s[1]].enabled" @change="refreshPreview" />
            </div>
          </template>
        </div>

        <!-- 范围 -->
        <div class="ranges">
          <div class="rng" v-for="r in [
            ['巷道', 'aisle'], ['排', 'row'], ['列', 'col'], ['层', 'layer'],
          ]" :key="r[1]">
            <span class="rng-title">{{ r[0] }}</span>
            <div class="rng-inputs">
              <input v-model.number="genForm.range[r[1] + 'Min']" class="inp xs" type="number" @change="refreshPreview" />
              <span>~</span>
              <input v-model.number="genForm.range[r[1] + 'Max']" class="inp xs" type="number" @change="refreshPreview" />
            </div>
          </div>
        </div>

        <!-- 实时预览 -->
        <div class="preview-box" v-if="genPreview">
          <div class="preview-label">实时预览</div>
          <code class="preview-code">{{ genPreview }}</code>
          <div class="preview-meta">预计生成 {{ genCount }} 条</div>
        </div>
        <div class="preview-box" v-else>
          <div class="preview-hint">点击「刷新预览」查看首条编码</div>
        </div>
      </div>
      <template #footer>
        <button class="btn-mini ghost" @click="genOpen = false">取消</button>
        <button class="btn-mini ghost" @click="refreshPreview">刷新预览</button>
        <button class="btn-mini primary" @click="submitGen()">生成</button>
      </template>
    </Drawer>

    <!-- 导入弹窗（拖拽上传 + 模板下载） -->
    <Drawer v-model:open="importOpen" title="批量导入库位 (CSV)">
      <div class="import-body">
        <!-- 模板下载 -->
        <div class="import-tip">
          <span>📋 请准备 CSV 文件，格式与</span>
          <a class="link" @click="downloadTemplate">下载导入模板</a>
          <span>一致</span>
        </div>

        <!-- 拖拽区 -->
        <div
          class="drop-zone"
          :class="{ 'drop-over': importDragOver, 'drop-busy': importBusy }"
          @dragover="onImportDragOver"
          @dragleave="onImportDragLeave"
          @drop="onImportDrop"
          @click="!importBusy && importPickFile()"
        >
          <template v-if="importBusy">
            <div class="drop-icon">⏳</div>
            <div class="drop-text">正在导入 "{{ importFileName }}" …</div>
          </template>
          <template v-else-if="importFileName">
            <div class="drop-icon">✅</div>
            <div class="drop-text" style="color:var(--accent)">{{ importFileName }} 已上传</div>
          </template>
          <template v-else>
            <div class="drop-icon">📂</div>
            <div class="drop-text">拖拽 CSV 文件到此处，或点击选择文件</div>
            <div class="drop-hint">仅支持 .csv 格式（UTF-8 / GBK 自动识别）</div>
          </template>
        </div>
      </div>
      <template #footer>
        <button class="btn-mini ghost" @click="importOpen = false">取消</button>
        <button class="btn-mini primary" @click="downloadTemplate">下载模板</button>
      </template>
    </Drawer>

    <!-- 导入结果详情 -->
    <Drawer v-model:open="importResultDrawer" title="导入结果详情">
      <div v-if="importResult" class="import-summary">
        <div class="import-stat ok">✓ 成功 {{ importResult.success }} 条</div>
        <div v-if="importResult.skip" class="import-stat skip">⏭ 跳过（锁定）{{ importResult.skip }} 条</div>
        <div v-if="importResult.fail" class="import-stat err">✗ 失败 {{ importResult.fail }} 条</div>
        <div v-if="importResult.errors?.length" class="import-errors">
          <div v-for="(err, i) in importResult.errors" :key="i" class="import-err-row">{{ err }}</div>
        </div>
      </div>
      <template #footer>
        <button class="btn-mini primary" @click="importResult = null; importResultDrawer = false">关闭</button>
      </template>
    </Drawer>

    <!-- Confirm 模态 -->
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
  height: 30px;
  background: var(--surface-2);
  border: 1px solid var(--border-strong);
  color: var(--text);
  border-radius: var(--radius);
  padding: 0 10px;
  font-size: 12.5px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.12s, box-shadow 0.12s;
}
.inp:hover,
.select:hover {
  border-color: var(--text-muted);
}
.inp:focus,
.select:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px var(--primary-soft);
}
.inp.grow {
  min-width: 220px;
}
.select.xs,
.inp.xs {
  height: 26px;
  padding: 0 6px;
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
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 4px;
}
.btn-mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  height: 30px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  color: var(--text-2);
  border-radius: var(--radius);
  padding: 0 11px;
  font-size: 12.5px;
  font-family: inherit;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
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
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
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
  background: var(--warning-soft);
  border: 1px solid var(--warning);
  color: var(--warning);
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  font-size: 13px;
}
.kpis {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}
.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--text-muted);
  border-radius: var(--radius);
  padding: 0 10px;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}
.chip:hover {
  background: var(--surface-3);
  color: var(--text-2);
}
.chip b {
  color: var(--text);
  font-weight: 600;
}
.chip.on {
  border-color: var(--primary);
  color: var(--text);
  background: var(--primary-soft);
}
.c-free {
  color: var(--text-muted);
}
.c-has_rack {
  color: var(--primary-600);
}
.c-has_rack_goods {
  color: var(--success);
}
.c-locked {
  color: var(--warning);
}
.table-wrap {
  flex: 1;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  position: relative;
}
.table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.table th,
.table td {
  padding: 8px 12px;
  text-align: center;
  vertical-align: middle;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.table th {
  position: sticky;
  top: 0;
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  z-index: 1;
}
.table th.num,
.table td.num {
  text-align: center;
}
.table tbody tr:hover {
  background: var(--surface-2);
}
.row-locked {
  background: var(--danger-soft);
}
.row-locked:hover {
  background: var(--danger-soft);
}
.mono {
  font-family: "JetBrains Mono", ui-monospace, monospace;
}
.small {
  font-size: 12px;
  color: var(--text-muted);
}
.op {
  text-align: center;
  white-space: nowrap;
}
.op .btn-mini {
  margin-left: 4px;
  height: 26px;
  padding: 0 9px;
  font-size: 12px;
}
.table-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-muted);
  font-size: 13px;
  pointer-events: none;
}
/* 库位状态徽章：基础规格统一走全局 .badge，此处只保留状态配色 */
.badge.s-free {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.badge.s-has_rack {
  background: var(--primary-soft);
  color: var(--primary-600);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
}
.badge.s-has_rack_goods {
  background: var(--success-soft);
  color: var(--success);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}
.badge.s-locked {
  background: var(--warning-soft);
  color: var(--warning);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
}
/* 业务锁徽章：与状态徽章用不同色系，避免被误读成"另一个状态" */
.badge.biz {
  margin-left: 6px;
  background: var(--info-soft);
  color: var(--info);
  border-color: color-mix(in srgb, var(--info) 30%, transparent);
}
.btn-mini.biz-on {
  border-color: var(--info);
  color: var(--info);
}
.lock-hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-muted);
  background: var(--info-soft);
  border-left: 3px solid var(--info);
  padding: 8px 10px;
  border-radius: 6px;
}
.lock-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
}
.lock-actions {
  display: flex;
  justify-content: flex-end;
}
.lock-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.lock-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-muted);
}
.lock-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.lock-item-main {
  display: flex;
  align-items: center;
  gap: 8px;
}
.lock-reason {
  flex: 1;
  font-size: 13px;
}
.lock-item-sub {
  display: flex;
  gap: 6px;
  font-size: 12px;
  color: var(--text-muted);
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
.form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.fld {
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 12px;
  color: var(--text-muted);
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
  border-radius: var(--radius-sm);
  padding: 8px 10px;
}
.rng-title {
  font-size: 12px;
  color: var(--text-muted);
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
/* 分段设置 */
.seg-group {
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.seg-head {
  display: grid;
  grid-template-columns: 1fr 80px 60px;
  gap: 8px;
  font-size: 11px;
  color: var(--text-muted);
  padding: 0 4px;
}
.seg-row {
  display: grid;
  grid-template-columns: 1fr 80px 60px;
  gap: 8px;
  align-items: center;
}
.seg-check {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text);
  cursor: pointer;
}
.seg-check input[type="checkbox"] {
  width: 16px;
  height: 16px;
  accent-color: var(--primary);
}
.seg-row .inp {
  font-size: 13px;
  color: var(--text);
}
.seg-row .inp:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
/* 预览 */
.preview-box {
  background: var(--primary-soft);
  border: 1px dashed var(--primary);
  border-radius: var(--radius-sm);
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.preview-label {
  font-size: 11px;
  color: var(--primary);
  font-weight: 600;
}
.preview-code {
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
  word-break: break-all;
}
.preview-meta {
  font-size: 11px;
  color: var(--text-muted);
}
.preview-hint {
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
}
/* 导入弹窗 */
.import-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 8px 0;
}
.import-tip {
  font-size: 13px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}
.import-tip .link {
  color: var(--accent);
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 2px;
}
.drop-zone {
  border: 2px dashed var(--border);
  border-radius: var(--radius);
  padding: 48px 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  cursor: pointer;
  transition: all 0.2s;
  background: rgba(255,255,255,0.02);
}
.drop-zone:hover {
  border-color: var(--accent);
  background: var(--primary-soft);
}
.drop-zone.drop-over {
  border-color: var(--accent);
  background: var(--primary-soft);
}
.drop-zone.drop-busy {
  cursor: not-allowed;
  opacity: 0.7;
}
.drop-icon {
  font-size: 40px;
  line-height: 1;
}
.drop-text {
  font-size: 15px;
  font-weight: 500;
  color: var(--text);
}
.drop-hint {
  font-size: 12px;
  color: var(--text-muted);
}
/* 导入结果 */
.import-summary {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.import-stat {
  font-size: 15px;
  font-weight: 600;
  padding: 10px 14px;
  border-radius: var(--radius-sm);
}
.import-stat.ok {
  background: rgba(22, 163, 74, 0.12);
  color: var(--success);
}
.import-stat.skip {
  background: rgba(251, 191, 36, 0.12);
  color: var(--warning);
}
.import-stat.err {
  background: rgba(220, 38, 38, 0.12);
  color: var(--danger);
}
.import-errors {
  max-height: 280px;
  overflow-y: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.import-err-row {
  font-size: 12px;
  color: var(--danger);
  font-family: ui-monospace, monospace;
  padding: 4px 0;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
}
.import-err-row:last-child {
  border-bottom: none;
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
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  color: #fff;
  box-shadow: var(--shadow-md);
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
  .row2,
  .row3,
  .ranges {
    grid-template-columns: 1fr !important;
  }
  .seg-head,
  .seg-row {
    grid-template-columns: minmax(0, 1fr) 70px 56px !important;
  }
}
</style>
