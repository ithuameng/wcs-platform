<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from "vue";
import {
  getPositions,
  createLocation,
  updateLocation,
  deleteLocation,
  batchDeleteLocations,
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
import Pagination from "@/components/Pagination.vue";
import EmptyState from "@/components/EmptyState.vue";
import FilterBar from "@/components/FilterBar.vue";
import SearchInput from "@/components/SearchInput.vue";
import { ChevronDown } from "lucide-vue-next";
import LifoGenerateDrawer from "@/components/LifoGenerateDrawer.vue";
import LocationVersionDrawer from "@/components/LocationVersionDrawer.vue";
import { getLocationVersions, switchLocationVersion } from "@/api/ops";
import type { LocationVersionListResponse } from "@/types";
import { toast as toastGlobal } from "@/composables/useToast";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { useClientPaging, PAGE_SIZE_ALL } from "@/composables/useClientPaging";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ============ 筛选 ============
const filterZone = ref("");
const filterState = ref("");
const filterAisle = ref("");
const keyword = ref("");
const filterRow = ref("");
const filterCol = ref("");
const filterLayer = ref("");
const filterLane = ref("");
const filterStack = ref("");
const filterDepth = ref("");

// ============ 数据 ============
const loading = ref(false);
const offline = ref(false);
const errorMsg = ref("");
const positions = ref<Position[]>([]);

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

// ============ 状态统计 ============
const stateOrder: PositionState[] = ["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"];
const STATE_DESC: Record<string, string> = {
  FREE: "空闲",
  HAS_RACK: "有空架无货",
  HAS_RACK_GOODS: "有货",
  LOCKED: "锁定",
};

// 前端兜底过滤（后端已按条件过滤，这里再做关键词/巷道模糊匹配）
const filtered = computed(() => {
  // type="number" 的 v-model 返回 number，统一 String() 后再 trim，避免 .trim 抛错
  const kw = String(keyword.value ?? "").trim().toLowerCase();
  const aisle = String(filterAisle.value ?? "").trim();
  const row = String(filterRow.value ?? "").trim();
  const col = String(filterCol.value ?? "").trim();
  const layer = String(filterLayer.value ?? "").trim();
  const lane = String(filterLane.value ?? "").trim().toLowerCase();
  const stack = String(filterStack.value ?? "").trim().toLowerCase();
  const depth = String(filterDepth.value ?? "").trim();
  return positions.value.filter((p) => {
    if (filterZone.value && p.zone !== filterZone.value) return false;
    if (filterState.value && p.state !== filterState.value) return false;
    if (aisle && !String(p.aisle || "").includes(aisle)) return false;
    if (row && String(p.row ?? "") !== row) return false;
    if (col && String(p.col ?? "") !== col) return false;
    if (layer && String(p.level ?? "") !== layer) return false;
    if (lane && !(p.laneCode || "").toLowerCase().includes(lane)) return false;
    if (stack && !(p.stackCode || "").toLowerCase().includes(stack)) return false;
    if (depth && String(p.depthIndex ?? "") !== depth) return false;
    if (kw && !`${p.code} ${p.trayCode || ""} ${p.aisle || ""}`.toLowerCase().includes(kw))
      return false;
    return true;
  });
});

// ============ 分页 ============
const { page, pageSize, paged, resetPage } = useClientPaging(filtered, 50);

// ============ 多选删除 ============
const selected = ref<string[]>([]);
const pageCodes = computed(() => paged.value.map((p) => p.code));
const allSelected = computed(
  () => pageCodes.value.length > 0 && pageCodes.value.every((c) => selected.value.includes(c)),
);
const someSelected = computed(
  () => pageCodes.value.some((c) => selected.value.includes(c)) && !allSelected.value,
);

function toggleSelectAll(e: Event) {
  const checked = (e.target as HTMLInputElement).checked;
  if (checked) {
    selected.value = Array.from(new Set([...selected.value, ...pageCodes.value]));
  } else {
    selected.value = selected.value.filter((c) => !pageCodes.value.includes(c));
  }
}

// ============ 刷新 ============
async function refresh() {
  // 数据重载后列表内容可能变化，清空勾选避免误删不可见的库位
  selected.value = [];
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
  } catch (e: any) {
    // 离线：保留最后一次成功数据供只读查看；仅进入离线态时报一次错，避免轮询刷屏
    if (!offline.value) toast(e?.message || "加载库位失败", "err");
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
// 状态 chips 行已移除，filterState 仅保留给重置逻辑（始终为空）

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
    laneCode: "",
    stackCode: "",
    depthIndex: null,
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
  form.laneCode = p.laneCode || "";
  form.stackCode = p.stackCode || "";
  form.depthIndex = p.depthIndex ?? null;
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

// ============ 批量生成入口（下拉菜单） ============
const genMenuRef = ref<HTMLElement | null>(null);
const genMenuOpen = ref(false);

function toggleGenMenu() {
  genMenuOpen.value = !genMenuOpen.value;
}

function closeGenMenu(e: MouseEvent) {
  if (genMenuRef.value && !genMenuRef.value.contains(e.target as Node)) {
    genMenuOpen.value = false;
  }
}

// ============ 库位版本切换 ============
const versionDrawerOpen = ref(false);
const versionMenuRef = ref<HTMLElement | null>(null);
const versionMenuOpen = ref(false);
const versionInfo = ref<LocationVersionListResponse | null>(null);
const switchingVersion = ref(false);

async function loadVersionInfo() {
  try {
    const res = await getLocationVersions();
    if (res.success) versionInfo.value = res;
  } catch {
    // 版本信息加载失败不影响库位表格主功能
  }
}

function closeVersionMenu(e: MouseEvent) {
  if (versionMenuRef.value && !versionMenuRef.value.contains(e.target as Node)) {
    versionMenuOpen.value = false;
  }
}

async function quickSwitch(code: string) {
  if (switchingVersion.value || code === versionInfo.value?.activeWarehouseCode) return;
  switchingVersion.value = true;
  versionMenuOpen.value = false;
  try {
    const res = await switchLocationVersion(code);
    if (res.success) {
      toast(res.message || "切换成功", "ok");
      await Promise.all([refresh(), loadVersionInfo()]);
    } else {
      toast(res.message || "切换失败", "err");
    }
  } catch (e: any) {
    toast(e?.message || "切换失败", "err");
  } finally {
    switchingVersion.value = false;
  }
}

function onVersionSwitched() {
  void Promise.all([refresh(), loadVersionInfo()]);
}

// ============ LIFO 批量生成 ============
const lifoGenOpen = ref(false);
function onLifoGenerated(res: { message?: string; generated?: number }) {
  toast(res.message || `生成成功 ${res.generated ?? 0} 条`, "ok");
  refresh();
}

// ============ 批量生成 ============
const genOpen = ref(false);
const genPreview = ref("");
const genCount = ref(0);
const genAisleEnabled = ref(true);
const genAisle = ref<string | null>(null);

/** 预览里的巷道说明：按序号生成 / 固定巷道 / 无巷道（地堆区） */
const genAisleInfo = computed(() => {
  if (genAisleEnabled.value) return "巷道按序号自动生成";
  return genAisle.value ? `巷道 ${genAisle.value}` : "无巷道（地堆区）";
});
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
    genAisleEnabled.value = res.aisleEnabled !== false;
    genAisle.value = res.aisle ?? null;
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

async function askBatchDelete() {
  const codes = [...selected.value];
  if (codes.length === 0) return;
  const ok = await confirm({
    title: "批量删除库位",
    message: `确认删除选中的 ${codes.length} 个库位？被任务锁定或存在业务锁的库位会跳过，此操作不可恢复。`,
    danger: true,
    confirmText: "删除",
  });
  if (!ok) return;
  const res = await batchDeleteLocations(codes);
  toast(res.message || (res.success ? "删除完成" : "删除失败"), res.success ? "ok" : "err");
  selected.value = [];
  refresh();
}

/** 重置全部筛选条件 */
function resetFilters() {
  filterZone.value = "";
  filterAisle.value = "";
  keyword.value = "";
  filterState.value = "";
  filterRow.value = "";
  filterCol.value = "";
  filterLayer.value = "";
  filterLane.value = "";
  filterStack.value = "";
  filterDepth.value = "";
  resetPage();
  refresh();
}

// ============ Toast：全局统一（App.vue 根层），保留旧签名作适配层 ============
function toast(text: string, type: "ok" | "err" | "info" = "info") {
  toastGlobal(type === "ok" ? "success" : type === "err" ? "error" : "info", text);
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
  const headers = ["库位编码", "区域", "巷道", "排", "列", "层", "通道", "栈", "深度", "状态", "锁定任务", "锁前状态", "托盘码"];
  const example = ["B01-01-01-01", "存储区", "01", "1", "1", "1", "", "", "", "空闲", "", "", ""];
  // 示例 2：巷道列留空 = 无巷道（地堆区），后 3 列用于 LIFO
  const exampleNoAisle = ["DH-L01-D01", "存储区", "", "", "", "", "L01", "L01", "1", "空闲", "", "", ""];
  const csv = "\uFEFF" + [headers, example, exampleNoAisle].map((r) => r.join(",")).join("\n");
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
  const headers = ["库位编码", "区域", "巷道", "排", "列", "层", "通道", "栈", "深度", "状态", "锁定任务", "锁前状态", "托盘码"];
  const rows = filtered.value.map((p) => [
    p.code,
    p.zoneDesc || "",
    p.aisle || "",
    p.row ?? "",
    p.col ?? "",
    p.level ?? "",
    p.laneCode || "",
    p.stackCode || "",
    p.depthIndex ?? "",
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

onMounted(() => {
  loadZoneTypes();
  refresh();
  loadVersionInfo();
  document.addEventListener("click", closeGenMenu);
  document.addEventListener("click", closeVersionMenu);
});
onBeforeUnmount(() => {
  document.removeEventListener("click", closeGenMenu);
  document.removeEventListener("click", closeVersionMenu);
});
</script>

<template>
  <div class="pm">
    <!-- 工具栏 -->
    <FilterBar class="pm-filter">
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
      <input v-model="filterRow" class="inp filt-num" type="number" placeholder="排" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <input v-model="filterCol" class="inp filt-num" type="number" placeholder="列" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <input v-model="filterLayer" class="inp filt-num" type="number" placeholder="层" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <input v-model="filterLane" class="inp filt-code" placeholder="通道" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <input v-model="filterStack" class="inp filt-code" placeholder="栈" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <input v-model="filterDepth" class="inp filt-num" type="number" placeholder="深度" @keyup.enter="onFilterChange" @blur="onFilterChange" />
      <SearchInput
        v-model="keyword"
        placeholder="搜索 编码 / 托盘码 / 巷道"
        :width="220"
        @search="onFilterChange"
      />
      <button class="btn-mini" @click="onFilterChange">搜索</button>
      <button class="btn-mini ghost" @click="resetFilters()">重置</button>
      <template #actions>
        <button class="btn-mini primary" @click="openCreate()">+ 新增库位</button>
        <div ref="genMenuRef" class="gen-menu-wrap">
          <button class="btn-mini" @click="toggleGenMenu()">
            批量生成
            <ChevronDown :size="14" class="caret" :class="{ open: genMenuOpen }" />
          </button>
          <div v-if="genMenuOpen" class="gen-menu">
            <button class="menu-item" @click="openGen()">普通批量生成</button>
            <button class="menu-item" @click="lifoGenOpen = true">LIFO 批量生成</button>
          </div>
        </div>
        <button class="btn-mini danger" @click="askInit()">初始化</button>
        <button v-if="selected.length" class="btn-mini danger" @click="askBatchDelete()">
          删除选中（{{ selected.length }}）
        </button>
        <span class="sep" />
        <button class="btn-mini" @click="openImport()">导入</button>
        <button class="btn-mini" @click="downloadCSV()">导出</button>
        <span class="sep" />
        <div ref="versionMenuRef" class="gen-menu-wrap version-wrap">
          <button class="btn-mini version-btn" @click="versionMenuOpen = !versionMenuOpen">
            {{ versionInfo?.activeWarehouseName || "未选仓库" }}
            <ChevronDown :size="14" class="caret" :class="{ open: versionMenuOpen }" />
          </button>
          <div v-if="versionMenuOpen" class="gen-menu version-menu">
            <div class="version-menu-head">切换仓库</div>
            <button
              v-for="v in versionInfo?.versions || []"
              :key="v.warehouseCode"
              class="menu-item version-menu-item"
              :class="{ active: v.active }"
              :disabled="switchingVersion"
              @click="quickSwitch(v.warehouseCode)"
            >
              <span>{{ v.warehouseName }}</span>
              <span class="version-menu-meta">{{ v.locationCount }} 位</span>
            </button>
            <div v-if="!versionInfo?.versions?.length" class="version-menu-empty">暂无仓库版本</div>
            <div class="version-menu-divider" />
            <button class="menu-item version-manage" @click="versionMenuOpen = false; versionDrawerOpen = true">
              管理版本 / 上传 CSV…
            </button>
          </div>
        </div>
      </template>
    </FilterBar>


    <!-- 表格 -->
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th class="chk">
              <input
                type="checkbox"
                :checked="allSelected"
                :indeterminate="someSelected"
                :disabled="pageCodes.length === 0"
                title="全选当前页"
                @change="toggleSelectAll"
              />
            </th>
            <th>库位编码</th>
            <th>区域</th>
            <th>巷道</th>
            <th class="num">排</th>
            <th class="num">列</th>
            <th class="num">层</th>
            <th>通道</th>
            <th>栈</th>
            <th class="num">深度</th>
            <th>状态</th>
            <th>锁定任务</th>
            <th>锁前状态</th>
            <th>托盘码</th>
            <th class="op">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in paged" :key="p.code" :class="{ 'row-locked': p.locked }">
            <td class="chk">
              <input v-model="selected" type="checkbox" :value="p.code" />
            </td>
            <td class="mono">{{ p.code }}</td>
            <td>{{ p.zoneDesc }}</td>
            <td>{{ p.aisle || "无巷道" }}</td>
            <td class="num">{{ p.row ?? "—" }}</td>
            <td class="num">{{ p.col ?? "—" }}</td>
            <td class="num">{{ p.level ?? "—" }}</td>
            <td class="mono small">{{ p.laneCode || "—" }}</td>
            <td class="mono small">{{ p.stackCode || "—" }}</td>
            <td class="num">{{ p.depthIndex ?? "—" }}</td>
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
      <div v-if="paged.length === 0" class="table-empty">
        <EmptyState title="无匹配库位" />
      </div>
    </div>

    <!-- 分页 -->
    <Pagination v-model:page="page" v-model:pageSize="pageSize" :total="filtered.length" :all-value="PAGE_SIZE_ALL" />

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
            <input v-model="form.aisle" class="inp" placeholder="如 A（留空 = 无巷道/地堆区）" />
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
        <div class="row3">
          <label class="fld"><span>通道</span><input v-model="form.laneCode" class="inp" placeholder="如 L01" /></label>
          <label class="fld"><span>栈</span><input v-model="form.stackCode" class="inp" placeholder="如 L01-A" /></label>
          <label class="fld"><span>深度</span><input v-model.number="form.depthIndex" class="inp" type="number" min="1" /></label>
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
              <input v-model="genForm.aisleCode" class="inp" placeholder="巷道编码（留空 = 无巷道/地堆区）" @blur="refreshPreview" />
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
          <div class="preview-meta">预计生成 {{ genCount }} 条 · {{ genAisleInfo }}</div>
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

    <!-- LIFO 批量生成 -->
    <LifoGenerateDrawer
      v-model:open="lifoGenOpen"
      :zone-options="zoneTypeOptions"
      @generated="onLifoGenerated"
    />

    <LocationVersionDrawer
      v-model:open="versionDrawerOpen"
      @switched="onVersionSwitched"
    />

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

  </div>
</template>

<style scoped>
.pm {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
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
.inp.filt-num {
  width: 68px;
}
.inp.filt-code {
  width: 86px;
}
.inp.grow {
  min-width: 220px;
}
/* 重置按钮右侧的操作按钮整体换到第二行 */
.pm-filter :deep(.fbar-actions) {
  flex-basis: 100%;
  margin-left: 0;
  flex-wrap: wrap;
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
.gen-menu-wrap {
  position: relative;
  display: inline-flex;
}
.caret {
  display: block;
  transition: transform 0.15s ease;
}
.caret.open {
  transform: rotate(180deg);
}
.gen-menu {
  position: absolute;
  top: 36px;
  right: 0;
  z-index: 30;
  min-width: 150px;
  padding: 5px;
  display: flex;
  flex-direction: column;
  gap: 3px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.18);
}
.menu-item {
  height: 30px;
  padding: 0 10px;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  font-size: 12.5px;
  font-family: inherit;
  color: var(--text-2);
  background: transparent;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  text-align: left;
}
.menu-item:hover {
  background: var(--surface-3);
  color: var(--text);
}
/* 库位版本切换入口（Linear 风格） */
.version-btn {
  gap: 7px;
  max-width: 190px;
}
.version-menu {
  min-width: 230px;
  padding: 6px;
  box-shadow: var(--shadow-md);
}
.version-menu-head {
  padding: 6px 8px 7px;
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--text-muted);
  text-transform: uppercase;
}
.version-menu-item {
  justify-content: space-between;
  gap: 12px;
}
.version-menu-item.active {
  color: var(--primary);
  background: var(--primary-soft);
}
.version-menu-meta {
  font-size: 11px;
  color: var(--text-muted);
  font-family: var(--mono);
}
.version-menu-empty {
  padding: 14px 8px;
  text-align: center;
  font-size: 11.5px;
  color: var(--text-muted);
}
.version-menu-divider {
  height: 1px;
  background: var(--border);
  margin: 4px 2px;
}
.version-manage {
  color: var(--primary);
}
.offline-bar {
  background: var(--warning-soft);
  border: 1px solid var(--warning);
  color: var(--warning);
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  font-size: 13px;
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
.table th.chk,
.table td.chk {
  width: 34px;
  padding-left: 10px;
  padding-right: 4px;
}
.table .chk input[type="checkbox"] {
  width: 14px;
  height: 14px;
  cursor: pointer;
  accent-color: var(--primary);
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
.muted {
  color: var(--text-muted);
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
