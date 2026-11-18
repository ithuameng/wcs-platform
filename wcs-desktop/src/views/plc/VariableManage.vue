<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from "vue";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart } from "echarts/charts";
import { GridComponent, TooltipComponent, DataZoomComponent, MarkLineComponent, GraphicComponent } from "echarts/components";
import VChart from "vue-echarts";
import {
  Plus,
  RefreshCw,
  Search,
  Pencil,
  Trash2,
  Download,
  Upload,
  FileSpreadsheet,
  TerminalSquare,
  Zap,
  Activity,
  Send,
} from "lucide-vue-next";
import type { PlcVariable, PlcDevice, VariableHistoryPoint } from "@/types/plc";
import { PLC_DATA_TYPES, PLC_RW_OPTIONS, PLC_RW_TEXT } from "@/types/plc";
import {
  getVariables,
  getDevices,
  saveVariable,
  togglePoll,
  deleteVariable,
  downloadVariablesExcel,
  downloadAllVariablesExcel,
  downloadVariableTemplate,
  importVariables,
  readVar,
  writeVar,
  readVarsBatch,
  getVariableHistory,
} from "@/api/plc";
use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, DataZoomComponent, MarkLineComponent, GraphicComponent]);
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";
import { usePlcNav } from "@/composables/usePlcNav";
const plcNav = usePlcNav();

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
const devices = ref<PlcDevice[]>([]);
const variables = ref<PlcVariable[]>([]);
const loading = ref(false);
const lastUpdate = ref("--");
const deviceFilter = ref("");

async function loadDevices() {
  try {
    devices.value = await getDevices();
  } catch { /* 忽略 */ }
}

// ==================== 实时值 ====================
/** deviceCode#varName → { ok, value }，点表实时值列 */
const liveValues = ref<Record<string, { ok: boolean; value: any }>>({});
function liveKey(v: { deviceCode: string; varName: string }) {
  return `${v.deviceCode}#${v.varName}`;
}
async function refreshLiveValues() {
  const code = deviceFilter.value;
  const targets = code
    ? variables.value.filter((v) => v.deviceCode === code && v.pollEnable && v.readWrite !== "WRITE")
    : [];
  if (!code || targets.length === 0) {
    liveValues.value = {};
    return;
  }
  try {
    const values = await readVarsBatch(code, targets.map((v) => v.varName));
    const next: Record<string, { ok: boolean; value: any }> = {};
    for (const t of targets) {
      const val = values[t.varName];
      next[liveKey(t)] = val === null || val === undefined ? { ok: false, value: null } : { ok: true, value: val };
    }
    liveValues.value = next;
  } catch {
    // 读取失败保留旧值，避免表格闪烁
  }
}
function formatLive(v: PlcVariable) {
  const entry = liveValues.value[liveKey(v)];
  if (!entry || !entry.ok) return "-";
  if (v.dataType === "BOOL") return entry.value ? "true" : "false";
  return String(entry.value);
}

async function fetchData() {
  loading.value = true;
  try {
    variables.value = await getVariables(deviceFilter.value || undefined);
    lastUpdate.value = new Date().toLocaleTimeString();
    refreshLiveValues();
  } catch (e: any) {
    toast("error", e?.message || "加载点表失败");
  } finally {
    loading.value = false;
  }
}

const polling = ref<number>(0);
let timer: any = null;
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(fetchData, polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}
onMounted(() => { loadDevices(); fetchData(); startPoll(); });
onBeforeUnmount(stopPoll);
watch(polling, () => startPoll());
// 切设备时重置轮询周期，避免 watch 与 interval 连续触发双重刷新
watch(deviceFilter, () => { stopPoll(); fetchData(); startPoll(); });

// 从设备管理跳转过来时自动切换设备筛选
watch(() => plcNav?.targetDeviceCode.value, (code) => {
  if (code) {
    deviceFilter.value = code;
    plcNav?.clear();
  }
}, { immediate: true });

// ==================== 统计 ====================
const stats = computed(() => ({
  total: variables.value.length,
  polling: variables.value.filter((v) => v.pollEnable).length,
  devices: new Set(variables.value.map((v) => v.deviceCode)).size,
}));

// ==================== 筛选 ====================
const keyword = ref("");
const filterType = ref("");
const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return variables.value.filter((v) => {
    if (filterType.value && v.dataType !== filterType.value) return false;
    if (kw && !`${v.varName} ${v.varAddress} ${v.remark || ""}`.toLowerCase().includes(kw)) return false;
    return true;
  });
});

// ==================== 分页 ====================
const pageSize = ref(20);
const page = ref(1);
const pageCount = computed(() =>
  pageSize.value === 0 ? 1 : Math.max(1, Math.ceil(filtered.value.length / pageSize.value))
);
const paged = computed(() => {
  if (pageSize.value === 0) return filtered.value;
  const start = (page.value - 1) * pageSize.value;
  return filtered.value.slice(start, start + pageSize.value);
});
watch([filtered, pageSize], () => {
  if (page.value > pageCount.value) page.value = pageCount.value;
});
function onPage(n: number) {
  page.value = Math.min(Math.max(1, n), pageCount.value);
}

function deviceName(code: string) {
  return devices.value.find((d) => d.deviceCode === code)?.deviceName || code;
}

// ==================== 启停轮询 ====================
const toggling = ref<Set<number>>(new Set());
async function onTogglePoll(v: PlcVariable) {
  if (toggling.value.has(v.id)) return;
  toggling.value = new Set(toggling.value).add(v.id);
  try {
    const updated = await togglePoll(v.id, !v.pollEnable);
    // 局部更新，避免全量刷新导致表格闪烁
    const idx = variables.value.findIndex((x) => x.id === v.id);
    if (idx >= 0) variables.value[idx].pollEnable = updated.pollEnable;
    if (updated.pollEnable) refreshLiveValues();
  } catch (e: any) {
    toast("error", e?.message || "操作失败");
  } finally {
    const s = new Set(toggling.value);
    s.delete(v.id);
    toggling.value = s;
  }
}

// ==================== 增删改 ====================
const drawerOpen = ref(false);
const saving = ref(false);
const editing = ref<PlcVariable | null>(null);
const form = ref<Record<string, any>>({});

function blankForm() {
  return {
    deviceCode: deviceFilter.value || devices.value[0]?.deviceCode || "",
    varName: "",
    varAddress: "",
    dataType: "BOOL",
    readWrite: "READ_WRITE",
    writeVerify: false,
    pollEnable: true,
    pollInterval: 1000,
    strLength: 0,
    remark: "",
  };
}
function openCreate() {
  editing.value = null;
  form.value = blankForm();
  drawerOpen.value = true;
}
function openEdit(v: PlcVariable) {
  editing.value = v;
  form.value = {
    id: v.id,
    deviceCode: v.deviceCode,
    varName: v.varName,
    varAddress: v.varAddress,
    dataType: v.dataType,
    readWrite: v.readWrite,
    writeVerify: v.writeVerify ?? false,
    pollEnable: v.pollEnable ?? true,
    pollInterval: v.pollInterval ?? 1000,
    strLength: v.strLength ?? 0,
    remark: v.remark ?? "",
  };
  drawerOpen.value = true;
}

async function saveForm() {
  if (!form.value.deviceCode) return toast("error", "请选择设备");
  if (!form.value.varName?.trim()) return toast("error", "变量名不能为空");
  if (!form.value.varAddress?.trim()) return toast("error", "PLC 地址不能为空");
  saving.value = true;
  try {
    await saveVariable(form.value);
    toast("success", editing.value ? "变量已更新" : "变量已创建");
    drawerOpen.value = false;
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

async function onDelete(v: PlcVariable) {
  const ok = await confirm({
    title: "删除变量",
    message: `确定删除变量 ${v.varName}（${v.varAddress}）？`,
    danger: true,
    confirmText: "确认删除",
  });
  if (!ok) return;
  try {
    const r = await deleteVariable(v.id);
    if (r?.success === false) toast("error", r.message || "删除失败");
    else { toast("success", "已删除"); await fetchData(); }
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  }
}

// ==================== Excel 导入导出 ====================
const importing = ref(false);
const importResultOpen = ref(false);
const importSummary = ref("");
const importErrors = ref<{ row: number; message: string }[]>([]);
async function onExport() {
  try {
    if (deviceFilter.value) {
      await downloadVariablesExcel(deviceFilter.value);
      toast("success", "已开始下载点表 Excel");
    } else {
      await downloadAllVariablesExcel();
      toast("success", "已开始下载全部设备点表");
    }
  } catch (e: any) {
    toast("error", e?.message || "导出失败");
  }
}
async function onTemplate() {
  try {
    await downloadVariableTemplate();
    toast("success", "已下载导入模板");
  } catch (e: any) {
    toast("error", e?.message || "下载模板失败");
  }
}
function onPickFile(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = "";
  if (!file) return;
  if (!deviceFilter.value) return toast("info", "请先选择导入目标设备");
  importing.value = true;
  importVariables(deviceFilter.value, file)
    .then((r) => {
      fetchData();
      if (r.failCount > 0 && r.errors?.length) {
        importSummary.value = `成功 ${r.successCount}，失败 ${r.failCount}`;
        importErrors.value = r.errors;
        importResultOpen.value = true;
      } else if (r.failCount > 0) {
        toast("info", `导入完成：成功 ${r.successCount}，失败 ${r.failCount}`);
      } else {
        toast("success", `导入成功：${r.successCount} 个点`);
      }
    })
    .catch((e: any) => toast("error", e?.message || "导入失败"))
    .finally(() => (importing.value = false));
}

// ==================== 手动读写 ====================
const rwOpen = ref(false);
const rwDevice = ref("");
const rwVarName = ref("");
const rwValue = ref("");
const rwResult = ref<any>(null);
const rwBusy = ref(false);

const rwVarOptions = computed(() =>
  variables.value.filter((v) => !rwDevice.value || v.deviceCode === rwDevice.value)
);
const rwSelectedVar = computed(() =>
  rwVarOptions.value.find((x) => x.varName === rwVarName.value) || null
);

function openRw() {
  rwDevice.value = deviceFilter.value || devices.value[0]?.deviceCode || "";
  rwVarName.value = "";
  rwValue.value = "";
  rwResult.value = null;
  rwOpen.value = true;
}

async function doRead() {
  if (!rwDevice.value) return toast("error", "请选择设备");
  if (!rwVarName.value) return toast("error", "请选择变量");
  rwBusy.value = true;
  try {
    const val = await readVar(rwDevice.value, rwVarName.value);
    rwResult.value = { ok: true, value: val, at: new Date().toLocaleTimeString() };
  } catch (e: any) {
    rwResult.value = { ok: false, value: e?.message || "读取失败", at: new Date().toLocaleTimeString() };
  } finally {
    rwBusy.value = false;
  }
}

/** 共用写值：确认 → 按类型解析 → 调接口 → 刷新实时值。返回解析后的值，取消或失败返回 null */
async function writeValueTo(v: PlcVariable, raw: string): Promise<any | null> {
  // 只读方向禁止写入（后端同样校验，双保险）
  if (v.readWrite === "READ") {
    toast("error", "该变量为只读(READ)，禁止写入");
    return null;
  }
  const ok = await confirm({
    title: "确认写入",
    message: `确定向 ${v.varName}（${v.varAddress}）写入值「${raw || "(空)"}」？此操作会直接作用于现场 PLC。`,
    danger: true,
    confirmText: "确认写入",
  });
  if (!ok) return null;
  let parsed: any = raw;
  if (v.dataType === "BOOL") {
    parsed = ["true", "1", "yes", "on"].includes(String(raw).toLowerCase());
  } else if (v.dataType && v.dataType !== "STRING") {
    const n = Number(raw);
    if (raw.trim() !== "" && Number.isFinite(n)) parsed = n;
  }
  try {
    const r = await writeVar(v.deviceCode, v.varName, parsed);
    if (r?.success === false) {
      toast("error", r.message || "写入失败");
      return null;
    }
    toast("success", "写入成功");
    refreshLiveValues();
    return parsed;
  } catch (e: any) {
    toast("error", e?.message || "写入失败");
    return null;
  }
}

async function doWrite() {
  if (!rwDevice.value) return toast("error", "请选择设备");
  const v = rwSelectedVar.value;
  if (!v) return toast("error", "请选择变量");
  rwBusy.value = true;
  try {
    const parsed = await writeValueTo(v, rwValue.value);
    rwResult.value =
      parsed !== null && parsed !== undefined
        ? { ok: true, value: `已写入 ${JSON.stringify(parsed)}`, at: new Date().toLocaleTimeString() }
        : { ok: false, value: "未写入（取消或失败）", at: new Date().toLocaleTimeString() };
  } finally {
    rwBusy.value = false;
  }
}

// ==================== 行内快捷写值 ====================
const inlineWriteVar = ref<PlcVariable | null>(null);
const inlineWriteVal = ref("");
const inlineWriteBusy = ref(false);
const inlineInput = ref<HTMLInputElement | null>(null);

function inlinePlaceholder(v: PlcVariable) {
  if (v.dataType === "BOOL") return "true / false / 1 / 0";
  if (v.dataType === "STRING") return "输入字符串";
  return "输入数值";
}

function openInlineWrite(v: PlcVariable) {
  inlineWriteVar.value = v;
  inlineWriteVal.value = "";
  nextTick(() => inlineInput.value?.focus());
}

function closeInlineWrite() {
  inlineWriteVar.value = null;
  inlineWriteVal.value = "";
}

async function confirmInlineWrite() {
  const v = inlineWriteVar.value;
  if (!v) return;
  inlineWriteBusy.value = true;
  try {
    const parsed = await writeValueTo(v, inlineWriteVal.value);
    if (parsed !== null && parsed !== undefined) closeInlineWrite();
  } finally {
    inlineWriteBusy.value = false;
  }
}

// ==================== 历史曲线 ====================
/**
 * 解析 CSS 变量为真实颜色值。
 * ECharts 的 Canvas 绘制（尤其 LinearGradient.colorStops）不接受 var() 语法，
 * addColorStop 会直接抛异常，因此所有传给 ECharts 的颜色都必须先解析。
 */
const cssVar = (name: string, fallback = "#6366f1") => {
  try {
    const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
    return v || fallback;
  } catch {
    return fallback;
  }
};
const HISTORY_RANGES = [
  { value: "1h", label: "1小时" },
  { value: "6h", label: "6小时" },
  { value: "24h", label: "24小时" },
  { value: "7d", label: "7天" },
];
const historyOpen = ref(false);
const historyVar = ref<PlcVariable | null>(null);
const historyLoading = ref(false);
const historyRange = ref("24h");
const historyPoints = ref<VariableHistoryPoint[]>([]);
const historyTotal = ref(0);

function pad(n: number) {
  return String(n).padStart(2, "0");
}
function fmtTime(d: Date) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

async function openHistory(v: PlcVariable) {
  historyVar.value = v;
  historyPoints.value = [];
  historyTotal.value = 0;
  historyOpen.value = true;
  await loadHistory();
}

async function loadHistory() {
  const v = historyVar.value;
  if (!v) return;
  historyLoading.value = true;
  try {
    const now = new Date();
    const hours = historyRange.value === "1h" ? 1 : historyRange.value === "6h" ? 6 : historyRange.value === "7d" ? 168 : 24;
    const start = new Date(now.getTime() - hours * 3600 * 1000);
    const res = await getVariableHistory({
      deviceCode: v.deviceCode,
      varName: v.varName,
      start: fmtTime(start),
      end: fmtTime(now),
    });
    historyPoints.value = res?.points ?? [];
    historyTotal.value = res?.total ?? 0;
  } catch (e: any) {
    toast("error", e?.message || "加载历史数据失败");
  } finally {
    historyLoading.value = false;
  }
}

const historyOption = computed(() => {
  const v = historyVar.value;
  const isBool = v?.dataType === "BOOL";
  const isStr = v?.dataType === "STRING";
  const stepLike = isBool || isStr;
  const times = historyPoints.value.map((p) => p.time.slice(11));
  // STRING 值无法转数值，按首次出现顺序映射为索引，y 轴以分类方式展示
  const strMap = new Map<string, number>();
  const strList: string[] = [];
  const values = historyPoints.value.map((p) => {
    if (isBool) return p.value === "true" ? 1 : 0;
    if (isStr) {
      let idx = strMap.get(p.value);
      if (idx === undefined) {
        idx = strList.length;
        strMap.set(p.value, idx);
        strList.push(p.value);
      }
      return idx;
    }
    const n = Number(p.value);
    return Number.isFinite(n) ? n : null;
  });
  const primary = cssVar("--primary");
  const success = cssVar("--success");
  const muted = cssVar("--text-muted");
  const border = cssVar("--border");
  const borderStrong = cssVar("--border-strong");
  const text = cssVar("--text");
  const primarySoft = cssVar("--primary-soft");
  const palette = [
    primary,
    success,
    cssVar("--warning"),
    cssVar("--danger"),
    cssVar("--info"),
    "#a78bfa",
  ];
  const showSymbol = historyPoints.value.length <= 40;

  return {
    backgroundColor: "transparent",
    tooltip: {
      trigger: "axis",
      backgroundColor: "rgba(15, 23, 42, 0.92)",
      borderColor: border,
      textStyle: { color: text },
      padding: [10, 14],
      formatter: (params: any) => {
        if (!Array.isArray(params) || !params.length) return "";
        const p = params[0];
        const raw = historyPoints.value[p.dataIndex]?.value ?? "-";
        const fullTime = historyPoints.value[p.dataIndex]?.time ?? p.axisValue;
        const show = isBool ? (raw === "true" ? "true" : "false") : raw;
        const color = isBool
          ? p.value === 1
            ? success
            : muted
          : isStr
            ? palette[(p.value ?? 0) % palette.length]
            : primary;
        return `<div style="font-size:12px;color:${muted};margin-bottom:4px;">${fullTime}</div>` +
               `<div style="font-size:13px;">${v?.varName ?? ""}: <b style="color:${color};">${show}</b></div>`;
      },
    },
    grid: { left: isStr ? 108 : isBool ? 62 : 56, right: 20, top: 28, bottom: 64 },
    xAxis: {
      type: "category",
      data: times,
      boundaryGap: false,
      axisLabel: { color: muted, fontSize: 11 },
      axisLine: { lineStyle: { color: borderStrong } },
      splitLine: { show: false },
    },
    yAxis: isBool
      ? {
          type: "value",
          min: -0.15,
          max: 1.15,
          interval: 1,
          splitLine: { lineStyle: { color: border, type: "dashed" } },
          axisLabel: {
            color: muted,
            fontSize: 12,
            fontWeight: 600,
            formatter: (val: number) => (val === 1 ? "true" : val === 0 ? "false" : ""),
          },
        }
      : isStr
        ? {
            type: "category",
            data: strList,
            splitLine: { lineStyle: { color: border, type: "dashed" } },
            axisLabel: {
              color: muted,
              fontSize: 11,
              formatter: (val: string) => (val.length > 10 ? `${val.slice(0, 9)}…` : val),
            },
          }
        : {
            type: "value",
            scale: true,
            splitLine: { lineStyle: { color: border, type: "dashed" } },
            axisLabel: { color: muted, fontSize: 11 },
          },
    dataZoom: [
      { type: "inside" },
      {
        type: "slider",
        height: 16,
        bottom: 10,
        borderColor: border,
        fillerColor: primarySoft,
        handleStyle: { color: primary, borderColor: primary },
        textStyle: { color: muted, fontSize: 10 },
      },
    ],
    series: [
      {
        name: v?.varName ?? "",
        type: "line",
        data: values,
        step: stepLike ? "end" : undefined,
        smooth: stepLike ? false : 0.35,
        connectNulls: true,
        showSymbol,
        symbol: stepLike ? "circle" : "emptyCircle",
        symbolSize: stepLike ? 8 : 6,
        lineStyle: {
          width: stepLike ? 3 : 2.5,
          color: primary,
          shadowColor: stepLike ? "transparent" : "rgba(0,0,0,0.25)",
          shadowBlur: stepLike ? 0 : 8,
          shadowOffsetY: stepLike ? 0 : 3,
        },
        itemStyle: {
          color: isBool
            ? ((params: any) => (params.value === 1 ? success : muted)) as any
            : isStr
              ? ((params: any) => palette[(params.value ?? 0) % palette.length]) as any
              : primary,
          borderWidth: stepLike ? 2 : 1,
          borderColor: "#fff",
        },
        areaStyle: stepLike
          ? { opacity: 0.12, color: primary }
          : {
              opacity: 0.2,
              color: {
                type: "linear",
                x: 0, y: 0, x2: 0, y2: 1,
                colorStops: [
                  { offset: 0, color: primary },
                  { offset: 1, color: "rgba(0,0,0,0)" },
                ],
              },
            },
        markLine: isBool
          ? {
              silent: true,
              symbol: "none",
              data: [
                {
                  yAxis: 0.5,
                  lineStyle: { type: "dashed", color: borderStrong, width: 1 },
                  label: { show: false },
                },
              ],
            }
          : undefined,
      },
    ],
  };
});
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ stats.total }}</span><span class="lbl">变量总数</span></div>
        <div class="stat s-poll"><span class="num">{{ stats.polling }}</span><span class="lbl">轮询中</span></div>
        <div class="stat"><span class="num">{{ stats.devices }}</span><span class="lbl">涉及设备</span></div>
      </div>

      <div class="filters">
        <select v-model="deviceFilter" class="input dev-sel">
          <option value="">全部设备</option>
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }} · {{ d.deviceName }}</option>
        </select>
        <div class="search">
          <Search :size="15" />
          <input v-model="keyword" class="input" placeholder="变量名 / 地址 / 备注" />
        </div>
        <select v-model="filterType" class="input">
          <option value="">全部类型</option>
          <option v-for="t in PLC_DATA_TYPES" :key="t" :value="t">{{ t }}</option>
        </select>
        <select v-model.number="polling" class="input sel-sm">
          <option :value="0">不自动刷新</option>
          <option :value="3">3s 刷新</option>
          <option :value="5">5s 刷新</option>
        </select>
        <button class="btn" :disabled="loading" @click="fetchData">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>

      <div class="actions">
        <button class="btn" @click="openRw"><TerminalSquare :size="15" /> 手动读写</button>
        <button class="btn" @click="onTemplate" title="下载 Excel 导入模板"><FileSpreadsheet :size="15" /> 模板</button>
        <label class="btn file-btn" :class="{ busy: importing }">
          <Upload :size="15" /> {{ importing ? "导入中…" : "导入 Excel" }}
          <input type="file" accept=".xlsx,.xls" hidden @change="onPickFile" />
        </label>
        <button class="btn" @click="onExport"><Download :size="15" /> 导出点表</button>
        <button class="btn btn-primary" @click="openCreate"><Plus :size="15" /> 新增变量</button>
      </div>
    </div>

    <!-- 表格 -->
    <div class="card table-wrap">
      <div class="tbl-scroll">
        <table class="tbl" :class="{ 'tbl-empty': !filtered.length }">
          <thead>
            <tr>
              <th>变量名</th>
              <th>设备</th>
              <th>PLC 地址</th>
              <th>类型</th>
              <th>方向</th>
              <th>实时值</th>
              <th>回读校验</th>
              <th>轮询</th>
              <th>间隔(ms)</th>
              <th>备注</th>
              <th class="th-ops">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="v in paged" :key="v.id">
              <td class="mono code">{{ v.varName }}</td>
              <td class="muted">{{ deviceName(v.deviceCode) }}</td>
              <td class="mono">{{ v.varAddress }}</td>
              <td><span class="badge badge-muted">{{ v.dataType }}</span></td>
              <td>
                <span class="rw" :class="v.readWrite">
                  <span class="dot" />{{ PLC_RW_TEXT[v.readWrite] || v.readWrite }}
                </span>
              </td>
              <td>
                <template v-if="v.readWrite === 'WRITE'">
                  <span class="muted">-</span>
                </template>
                <template v-else>
                  <span v-if="liveValues[liveKey(v)]?.ok" class="mono live-val" :class="{ 'live-bool': v.dataType === 'BOOL' }">
                    {{ formatLive(v) }}
                  </span>
                  <span v-else-if="liveValues[liveKey(v)]" class="live-err" title="读取失败">读失败</span>
                  <span v-else class="muted">-</span>
                </template>
              </td>
              <td>
                <span v-if="v.writeVerify" class="badge badge-success">校验</span>
                <span v-else class="muted">-</span>
              </td>
              <td>
                <button
                  class="switch"
                  :class="{ on: v.pollEnable }"
                  :disabled="toggling.has(v.id)"
                  @click="onTogglePoll(v)"
                >
                  <span class="knob" />
                </button>
              </td>
              <td class="mono">{{ v.pollInterval ?? "-" }}</td>
              <td class="muted ellipsis" :title="v.remark || ''">{{ v.remark || "-" }}</td>
              <td class="th-ops">
                <div v-if="inlineWriteVar === v" class="inline-write">
                  <input
                    ref="inlineInput"
                    v-model="inlineWriteVal"
                    class="input mono inline-input"
                    :placeholder="inlinePlaceholder(v)"
                    @keyup.enter="confirmInlineWrite"
                    @keyup.esc="closeInlineWrite"
                  />
                  <button class="btn btn-mini btn-primary" :disabled="inlineWriteBusy" @click="confirmInlineWrite">写</button>
                  <button class="btn btn-mini" :disabled="inlineWriteBusy" @click="closeInlineWrite">取消</button>
                </div>
                <div v-else class="row-ops">
                  <button class="op" title="历史曲线" @click="openHistory(v)"><Activity :size="14" /></button>
                  <button class="op" title="写值" :disabled="v.readWrite === 'READ'" @click="openInlineWrite(v)"><Send :size="14" /></button>
                  <button class="op" title="编辑" @click="openEdit(v)"><Pencil :size="14" /></button>
                  <button class="op op-danger" title="删除" @click="onDelete(v)"><Trash2 :size="14" /></button>
                </div>
              </td>
            </tr>
            <tr v-if="!filtered.length">
              <td colspan="11" class="empty-cell">
                <div class="empty">
                  <Zap :size="30" />
                  {{ variables.length ? "没有符合筛选条件的变量" : "暂无变量点表，可导入 Excel 或手动新增" }}
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 分页 -->
      <div class="pager">
        <span class="muted">共 {{ filtered.length }} 条</span>
        <button class="page-btn" :disabled="page <= 1" @click="onPage(page - 1)">上一页</button>
        <span class="page-info mono">{{ page }} / {{ pageCount }}</span>
        <button class="page-btn" :disabled="page >= pageCount" @click="onPage(page + 1)">下一页</button>
        <select v-model.number="pageSize" class="input sel-sm">
          <option :value="20">20/页</option>
          <option :value="50">50/页</option>
          <option :value="100">100/页</option>
          <option :value="0">全部</option>
        </select>
      </div>
    </div>

    <!-- 新增/编辑抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editing ? '编辑变量' : '新增变量'" :width="540">
      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">所属设备 *</span>
          <select v-model="form.deviceCode" class="input" :disabled="!!editing">
            <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }} · {{ d.deviceName }}</option>
          </select>
          <span v-if="editing" class="hint">变量归属设备创建后不可修改</span>
        </label>
        <label class="field">
          <span class="field-lbl">变量名 *</span>
          <input v-model="form.varName" class="input" placeholder="如 agvArrived" />
        </label>
        <label class="field">
          <span class="field-lbl">PLC 地址 *</span>
          <input v-model="form.varAddress" class="input" placeholder="如 DB1.DBX0.0 / 4x100" />
        </label>
        <label class="field">
          <span class="field-lbl">数据类型</span>
          <select v-model="form.dataType" class="input">
            <option v-for="t in PLC_DATA_TYPES" :key="t" :value="t">{{ t }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">读写方向</span>
          <select v-model="form.readWrite" class="input">
            <option v-for="r in PLC_RW_OPTIONS" :key="r" :value="r">{{ PLC_RW_TEXT[r] }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">轮询间隔 (ms)</span>
          <input v-model.number="form.pollInterval" type="number" class="input" />
        </label>
        <label class="field" v-if="form.dataType === 'STRING'">
          <span class="field-lbl">字符串长度</span>
          <input v-model.number="form.strLength" type="number" class="input" placeholder="0=自动解析" />
        </label>
        <label class="switch-row full">
          <input v-model="form.pollEnable" type="checkbox" />
          <span>启用轮询</span>
        </label>
        <label class="switch-row full">
          <input v-model="form.writeVerify" type="checkbox" />
          <span>写后回读校验</span>
        </label>
        <label class="field full">
          <span class="field-lbl">备注</span>
          <input v-model="form.remark" class="input" />
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveForm">
          {{ saving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 手动读写抽屉 -->
    <Drawer v-model:open="rwOpen" title="手动读写（调试）" :width="480">
      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">设备</span>
          <select v-model="rwDevice" class="input">
            <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }} · {{ d.deviceName }}</option>
          </select>
        </label>
        <label class="field full">
          <span class="field-lbl">变量</span>
          <select v-model="rwVarName" class="input">
            <option value="">请选择变量</option>
            <option v-for="v in rwVarOptions" :key="v.id" :value="v.varName">
              {{ v.varName }} ({{ v.varAddress }} · {{ v.dataType }})
            </option>
          </select>
        </label>
        <label class="field full">
          <span class="field-lbl">写入值</span>
          <input v-model="rwValue" class="input mono" placeholder="如 true / 1 / 3.14" />
        </label>
      </div>

      <div class="rw-actions">
        <button class="btn" :disabled="rwBusy" @click="doRead"><RefreshCw :size="15" /> 读取</button>
        <button class="btn btn-primary" :disabled="rwBusy || !rwSelectedVar || rwSelectedVar.readWrite === 'READ'" @click="doWrite">
          <Zap :size="15" /> 写入
        </button>
      </div>
      <p v-if="rwSelectedVar && rwSelectedVar.readWrite === 'READ'" class="hint warn-hint">
        该变量为只读(READ)，禁止写入
      </p>

      <div v-if="rwResult" class="rw-result" :class="{ ok: rwResult.ok, err: !rwResult.ok }">
        <div class="rw-result-head">
          <span>{{ rwResult.ok ? "读取/操作结果" : "失败" }}</span>
          <span class="mono muted">{{ rwResult.at }}</span>
        </div>
        <div class="rw-result-val mono">{{ rwResult.value }}</div>
      </div>
      <p class="hint">
        提示：BOOL 写入时 1/true 视为 true；数值类型自动转数字。
      </p>
      <template #footer>
        <button class="btn" @click="rwOpen = false">关闭</button>
      </template>
    </Drawer>

    <!-- 导入结果弹窗 -->
    <Drawer v-model:open="importResultOpen" title="导入结果" :width="520">
      <p class="hint" style="margin-bottom: 10px;">{{ importSummary }}</p>
      <div v-if="importErrors.length" class="imp-err">
        <div v-for="(e, i) in importErrors" :key="i" class="imp-err-row">
          <span class="mono imp-err-rowno">第 {{ e.row }} 行</span>
          <span class="imp-err-msg">{{ e.message }}</span>
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="importResultOpen = false">关闭</button>
      </template>
    </Drawer>

    <!-- 历史曲线弹窗 -->
    <Drawer v-model:open="historyOpen" :title="historyVar ? `历史曲线 · ${historyVar.varName}` : '历史曲线'" :width="760">
      <div class="hist-head">
        <div class="hist-info">
          <span class="mono code">{{ historyVar?.varName }}</span>
          <span class="muted mono">{{ historyVar?.deviceCode }} · {{ historyVar?.varAddress }} · {{ historyVar?.dataType }}</span>
        </div>
        <div class="hist-ranges">
          <button
            v-for="r in HISTORY_RANGES"
            :key="r.value"
            class="page-btn"
            :class="{ active: historyRange === r.value }"
            @click="historyRange = r.value; loadHistory()"
          >{{ r.label }}</button>
          <button class="btn" :disabled="historyLoading" @click="loadHistory"><RefreshCw :size="14" /> 刷新</button>
        </div>
      </div>

      <div class="hist-chart">
        <v-chart v-if="historyPoints.length" class="chart" :option="historyOption" autoresize />
        <div v-else class="hist-empty">
          <Activity :size="30" />
          <p>{{ historyLoading ? "加载中…" : "该时间段内没有变化记录" }}</p>
          <p class="hint">采用变化落库：变量值发生变化时才记录，无变化则没有数据点</p>
        </div>
      </div>
      <p class="hint" style="margin-top: 6px;">共 {{ historyTotal }} 个数据点 · 仅记录值变化时刻</p>
      <template #footer>
        <button class="btn" @click="historyOpen = false">关闭</button>
      </template>
    </Drawer>

    <!-- 确认弹窗 -->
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
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}
.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stats { display: flex; gap: 10px; }
.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 92px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
}
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); color: var(--text); font-variant-numeric: tabular-nums; }
.stat.s-poll .num { color: var(--primary); }
.stat .lbl { font-size: 12px; color: var(--text-2); }

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.search { position: relative; display: flex; align-items: center; }
.search svg { position: absolute; left: 10px; color: var(--text-muted); pointer-events: none; }
.search .input { padding-left: 32px; width: 200px; }
.dev-sel { min-width: 220px; }
.sel-sm { width: 120px; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
}
.file-btn { position: relative; cursor: pointer; }
.file-btn.busy { opacity: 0.6; cursor: wait; }

/* 表格面板：固定高度、内部滚动，空状态垂直居中 */
.table-wrap {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.tbl-scroll { flex: 1; min-height: 0; overflow: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl.tbl-empty { height: 100%; }
.tbl th {
  text-align: left; padding: 10px 12px; background: var(--surface-2);
  border-bottom: 1px solid var(--border); color: var(--text-2);
  font-size: 12px; font-weight: 600; white-space: nowrap;
}
.tbl td { padding: 9px 12px; border-bottom: 1px solid var(--border); white-space: nowrap; }
.tbl tbody tr:hover { background: var(--surface-2); }
.code { font-weight: 600; }
.muted { color: var(--text-muted); }
.ellipsis { max-width: 160px; overflow: hidden; text-overflow: ellipsis; }
/* 操作列与其他列一致左对齐 */
.row-ops { display: flex; justify-content: flex-start; gap: 4px; }
.op {
  width: 28px; height: 28px; display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
}
.op:hover { border-color: var(--primary); color: var(--primary); background: var(--primary-soft); }
.op-danger:hover { border-color: var(--danger); color: var(--danger); background: var(--danger-soft); }
.op:disabled { opacity: 0.35; cursor: not-allowed; }
.op:disabled:hover { border-color: var(--border); color: var(--text-2); background: var(--surface); }
.btn-mini { height: 28px; padding: 0 10px; font-size: 12.5px; }
.inline-write { display: flex; align-items: center; justify-content: flex-end; gap: 6px; }
.inline-input { width: 160px; height: 28px; padding: 0 8px; font-size: 12.5px; }

.rw { display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; font-weight: 600; }
.rw .dot { width: 7px; height: 7px; border-radius: 50%; }
.rw.READ { color: var(--info); }
.rw.READ .dot { background: var(--info); }
.rw.WRITE { color: var(--warning); }
.rw.WRITE .dot { background: var(--warning); }
.rw.READ_WRITE { color: var(--success); }
.rw.READ_WRITE .dot { background: var(--success); }

.switch {
  width: 34px; height: 18px; border-radius: var(--radius-sm); border: 1px solid var(--border-strong);
  background: var(--surface-3); position: relative; cursor: pointer; transition: all 0.2s; padding: 0;
}
.switch .knob {
  position: absolute; top: 2px; left: 2px; width: 12px; height: 12px; border-radius: 50%;
  background: var(--text-muted); transition: all 0.2s;
}
.switch.on { background: var(--success); border-color: var(--success); }
.switch.on .knob { left: 18px; background: #fff; }
.switch:disabled { opacity: 0.5; cursor: wait; }

td.empty-cell { padding: 0; }
/* 空状态：铺满面板并居中 */
.empty {
  position: absolute;
  inset: 0;
  text-align: center; padding: 24px 16px; color: var(--text-muted);
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
}

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
.hint { font-size: 12px; color: var(--text-muted); line-height: 1.6; }
.switch-row { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--text-2); }
.switch-row.full { grid-column: 1 / -1; }
.switch-row input { accent-color: var(--primary); }

.pager {
  display: flex; align-items: center; gap: 10px;
  padding: 10px 14px; border-top: 1px solid var(--border);
  flex-wrap: wrap;
}
.page-btn {
  padding: 4px 12px; font-size: 12.5px;
  border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
}
.page-btn:hover:not(:disabled) { border-color: var(--primary); color: var(--primary); }
.page-btn:disabled { opacity: 0.4; cursor: not-allowed; }
.page-info { font-size: 12.5px; color: var(--text-2); min-width: 56px; text-align: center; }

.live-val { font-weight: 600; color: var(--text); }
.live-val.live-bool { color: var(--success); }
.live-err { color: var(--danger); font-size: 12px; }
.warn-hint { color: var(--warning); }

.imp-err {
  display: flex; flex-direction: column; gap: 6px;
  max-height: 320px; overflow: auto;
}
.imp-err-row {
  display: flex; gap: 10px; align-items: baseline;
  padding: 6px 10px; background: var(--danger-soft);
  border-radius: 6px; font-size: 12.5px;
}
.imp-err-rowno { color: var(--danger); font-weight: 600; white-space: nowrap; }
.imp-err-msg { color: var(--text-2); word-break: break-all; }

.rw-actions { display: flex; gap: 10px; margin: 14px 0; }
.rw-result {
  padding: 10px 12px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
  display: flex; flex-direction: column; gap: 6px;
}
.rw-result.ok { border-color: var(--success-soft); background: var(--success-soft); }
.rw-result.err { border-color: var(--danger-soft); background: var(--danger-soft); }
.rw-result-head { display: flex; justify-content: space-between; font-size: 12px; color: var(--text-2); }
.rw-result.ok .rw-result-head { color: var(--success); }
.rw-result.err .rw-result-head { color: var(--danger); }
.rw-result-val {
  font-size: 15px; font-weight: 600; word-break: break-all;
  padding: 6px 8px; background: var(--surface); border-radius: 6px;
}
.rw-result.err .rw-result-val { color: var(--danger); }

/* ==================== 历史曲线 ==================== */
.hist-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.hist-info { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hist-ranges { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.page-btn.active {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
}
.hist-chart {
  height: 380px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  overflow: hidden;
}
.hist-chart .chart { width: 100%; height: 100%; }
.hist-empty {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--text-muted);
}
</style>
