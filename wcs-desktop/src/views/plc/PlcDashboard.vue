<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  Plus,
  Download,
  Upload,
  RotateCcw,
  Pencil,
  Trash2,
  Save,
  Gauge,
  List,
  LayoutDashboard,
  Activity,
  Power,
  TrendingUp,
  BellRing,
  AlertTriangle,
  Wifi,
  WifiOff,
} from "lucide-vue-next";
import { use, graphic } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart } from "echarts/charts";
import { GridComponent, TooltipComponent } from "echarts/components";
import VChart from "vue-echarts";
import type { PlcDevice, PlcVariable, PlcAlarm } from "@/types/plc";
import { getDevices, getVariables, readVarsBatch, writeVar, getActiveAlarms, getActiveAlarmCount } from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import EmptyState from "@/components/EmptyState.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";
import { useChartTheme } from "@/composables/useChartTheme";
import { useSse } from "@/composables/useSse";

use([CanvasRenderer, LineChart, GridComponent, TooltipComponent]);

const { cssVar, version: themeVer } = useChartTheme();

type WidgetType = "card" | "status" | "gauge" | "switch" | "chart" | "alarm";
interface Widget {
  id: string;
  type: WidgetType;
  config: any;
}

const STORAGE_KEY = "wcs_dashboard_widgets";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

const widgets = ref<Widget[]>([]);
const devices = ref<PlcDevice[]>([]);
const filterDevice = ref("");
const varMap = ref<Record<string, PlcVariable[]>>({});
const lastUpdate = ref("--");

const buffers = ref<Record<string, { ts: number; v: any }[]>>({});
const statusMap = ref<Record<string, Record<string, any>>>({});
const alarmMap = ref<Record<string, PlcAlarm[]>>({});
const alarmCount = ref(0);

// ECharts 颜色解析由 useChartTheme 统一提供（内部监听 wcs-theme-changed 自动刷新）

// ==================== 持久化 ====================
function loadStorage() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const arr = JSON.parse(raw);
      if (Array.isArray(arr)) widgets.value = arr.filter((x: any) => x && x.type && x.config);
    }
  } catch {
    widgets.value = [];
  }
}
function saveStorage() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(widgets.value));
  } catch {}
}

// ==================== 基础数据 ====================
async function loadDevices() {
  try {
    devices.value = await getDevices();
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch (e: any) {
    toast("error", e?.message || "加载设备失败");
  }
}
async function loadVars(deviceCode: string) {
  if (!deviceCode) return;
  if (varMap.value[deviceCode]) return;
  try {
    const vars = await getVariables(deviceCode);
    varMap.value = { ...varMap.value, [deviceCode]: vars };
  } catch {
    varMap.value = { ...varMap.value, [deviceCode]: [] };
  }
}
function normVal(v: any): any {
  if (v && typeof v === "object" && "value" in v) return v.value;
  return v;
}
function toNum(v: any): number | null {
  if (typeof v === "number") return Number.isFinite(v) ? v : null;
  if (typeof v === "string") {
    const t = v.trim();
    if (t === "") return null;
    const n = Number(t);
    return Number.isFinite(n) ? n : null;
  }
  if (typeof v === "boolean") return v ? 1 : 0;
  return null;
}
function fmtVal(v: any, decimals?: number): string {
  const n = normVal(v);
  if (typeof n === "number") return n.toFixed(decimals ?? 2);
  if (n != null) return String(n);
  return "--";
}
function lastVal(id: string): any {
  const b = buffers.value[id];
  return b && b.length ? b[b.length - 1].v : undefined;
}
function boolVal(v: any): boolean {
  const n = normVal(v);
  if (typeof n === "boolean") return n;
  if (typeof n === "number") return n !== 0;
  if (typeof n === "string") return n === "true" || n === "1" || n === "TRUE" || n === "ON";
  return false;
}

const visibleWidgets = computed(() =>
  filterDevice.value ? widgets.value.filter((w) => w.config?.deviceCode === filterDevice.value) : widgets.value
);

const onlineDevices = computed(() => devices.value.filter((d) => d.connected).length);
const numWidgets = computed(() => widgets.value.filter((w) => ["card", "gauge", "switch", "chart"].includes(w.type)).length);

// ==================== 实时数据（SSE 为主 + 低频校准兜底） ====================
const NUMERIC_TYPES: WidgetType[] = ["card", "gauge", "switch", "chart"];
let calibrateTimer: any = null;

// SSE：plc-var（SNAPSHOT 快照 + VAR_UPDATE 增量）驱动卡片/状态组件实时刷新；
// alarm topic 的 ALARM_* 事件驱动告警计数与列表。断线重连由 EventSource 原生处理。
useSse(
  ["plc-var", "alarm"],
  ["SNAPSHOT", "VAR_UPDATE", "ALARM_RAISED", "ALARM_ACKED", "ALARM_SHELVED", "ALARM_CLOSED"],
  handleSseEvent,
);

function applyVarUpdate(code: string, values: Record<string, any>, ts?: number) {
  let changed = false;
  // 数值类组件：命中变量追加缓冲点（sparkline / 图表仍由缓冲渲染）
  for (const w of visibleWidgets.value) {
    if (!NUMERIC_TYPES.includes(w.type)) continue;
    if (w.config?.deviceCode !== code || !w.config?.varName || !(w.config.varName in values)) continue;
    const buf = buffers.value[w.id] || [];
    buf.push({ ts: ts || Date.now(), v: normVal(values[w.config.varName]) });
    const max = w.config.sparklineCount || (w.type === "chart" ? 120 : 60);
    while (buf.length > max) buf.shift();
    buffers.value = { ...buffers.value, [w.id]: buf };
    changed = true;
  }
  // 状态组件：合并该设备的状态映射（只增不删，缺失项保持旧值）
  for (const w of visibleWidgets.value) {
    if (w.type !== "status" || w.config?.deviceCode !== code) continue;
    const next: Record<string, any> = { ...(statusMap.value[w.id] || {}) };
    for (const [name, val] of Object.entries(values)) {
      next[name] = val === null || val === undefined ? "ERR" : normVal(val);
    }
    statusMap.value = { ...statusMap.value, [w.id]: next };
    changed = true;
  }
  if (changed) lastUpdate.value = new Date().toLocaleTimeString();
}

async function refreshAlarmList() {
  const ws = visibleWidgets.value.filter((w) => w.type === "alarm");
  if (!ws.length) return;
  try {
    const list = await getActiveAlarms();
    const next = { ...alarmMap.value };
    for (const w of ws) next[w.id] = list;
    alarmMap.value = next;
  } catch {
    // 保留旧值
  }
}

function handleSseEvent(type: string, data: any) {
  if (type === "VAR_UPDATE") {
    applyVarUpdate(data?.deviceCode, data?.values || {}, data?.ts);
    return;
  }
  if (type === "SNAPSHOT") {
    // shape: { devices: { deviceCode: { varName: value } } } —— 首连/重连时全量填充
    const devices: Record<string, Record<string, any>> = data?.devices || {};
    for (const [code, vals] of Object.entries(devices)) {
      applyVarUpdate(code, vals);
    }
    return;
  }
  // ALARM_*：payload 携带服务端最新计数，前端直接赋值；列表按事件刷新一次
  if (typeof data?.count === "number") alarmCount.value = data.count;
  lastUpdate.value = new Date().toLocaleTimeString();
  refreshAlarmList();
}

async function pollCards() {
  const ws = visibleWidgets.value.filter((w) => NUMERIC_TYPES.includes(w.type));
  if (!ws.length) return;
  // 按设备分组，每设备一次批量读取，替代逐变量请求
  const byDevice = new Map<string, Widget[]>();
  for (const w of ws) {
    const code = w.config?.deviceCode;
    if (!code) continue;
    const list = byDevice.get(code) || [];
    list.push(w);
    byDevice.set(code, list);
  }
  let updated = false;
  for (const [code, list] of byDevice) {
    const names = [...new Set(list.map((w) => w.config?.varName).filter(Boolean))] as string[];
    if (!names.length) continue;
    try {
      const values = await readVarsBatch(code, names);
      for (const w of list) {
        const val = values[w.config?.varName];
        const buf = buffers.value[w.id] || [];
        buf.push({ ts: Date.now(), v: normVal(val) });
        const max = w.config.sparklineCount || (w.type === "chart" ? 120 : 60);
        while (buf.length > max) buf.shift();
        buffers.value = { ...buffers.value, [w.id]: buf };
      }
      updated = true;
    } catch {
      // 该设备整组读取失败，保留旧值避免闪烁
    }
  }
  if (updated) lastUpdate.value = new Date().toLocaleTimeString();
}

async function pollStatuses() {
  const ws = visibleWidgets.value.filter((w) => w.type === "status");
  for (const w of ws) {
    const cfg = w.config;
    const vars = varMap.value[cfg.deviceCode] || [];
    if (!vars.length) {
      await loadVars(cfg.deviceCode);
      continue;
    }
    const toRead = vars.slice(0, 20);
    try {
      const values = await readVarsBatch(
        cfg.deviceCode,
        toRead.map((v) => v.varName)
      );
      const map: Record<string, any> = {};
      for (const v of toRead) {
        const val = values[v.varName];
        map[v.varName] = val === null || val === undefined ? "ERR" : normVal(val);
      }
      statusMap.value = { ...statusMap.value, [w.id]: map };
      lastUpdate.value = new Date().toLocaleTimeString();
    } catch {
      // 整组失败保持旧值
    }
  }
}

async function pollAlarms() {
  try {
    alarmCount.value = await getActiveAlarmCount();
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch {
    // 忽略
  }
  const ws = visibleWidgets.value.filter((w) => w.type === "alarm");
  if (!ws.length) return;
  try {
    const list = await getActiveAlarms();
    const next = { ...alarmMap.value };
    for (const w of ws) next[w.id] = list;
    alarmMap.value = next;
  } catch {
    // 保留旧值
  }
}

function startPolling() {
  if (calibrateTimer) clearInterval(calibrateTimer);
  // SSE 实时推送为主；保留 30s 全量校准兜底（未采集变量、漏事件、计数漂移时校正）
  calibrateTimer = setInterval(() => {
    pollCards();
    pollStatuses();
    pollAlarms();
  }, 30000);
  pollCards();
  pollStatuses();
  pollAlarms();
}

onMounted(async () => {
  loadStorage();
  await loadDevices();
  startPolling();
});
onBeforeUnmount(() => {
  if (calibrateTimer) clearInterval(calibrateTimer);
});
watch(filterDevice, async () => {
  if (filterDevice.value) await loadVars(filterDevice.value);
});

// ==================== 卡片阈值 ====================
function cardStatus(w: Widget, v: any): { cls: string; label: string } {
  const cfg = w.config;
  if (cfg.warnThreshold == null && cfg.alertThreshold == null) return { cls: "", label: "" };
  const n = parseFloat(normVal(v));
  if (isNaN(n)) return { cls: "", label: "" };
  const dir = cfg.thresholdDir || "above";
  const over = (t: number) => (dir === "above" ? n > t : n < t);
  if (cfg.alertThreshold != null && over(cfg.alertThreshold)) return { cls: "alert", label: "告警" };
  if (cfg.warnThreshold != null && over(cfg.warnThreshold)) return { cls: "warn", label: "警告" };
  return { cls: "ok", label: "正常" };
}

// ==================== 迷你趋势线 ====================
function sparkPoly(w: Widget): string {
  const buf = buffers.value[w.id] || [];
  const vals = buf.map((p) => toNum(p.v)).filter((v): v is number => v != null);
  if (vals.length < 2) return "";
  const min = Math.min(...vals);
  const max = Math.max(...vals);
  const range = max - min || 1;
  const W = 200, H = 36, pad = 4;
  return vals
    .map((v, i) => {
      const x = (i / (vals.length - 1)) * W;
      const y = H - pad - ((v - min) / range) * (H - pad * 2);
      return x.toFixed(1) + "," + y.toFixed(1);
    })
    .join(" ");
}
function sparkColor(w: Widget): string {
  const st = cardStatus(w, lastVal(w.id));
  if (st.cls === "alert") return cssVar("--danger", "#f87171");
  if (st.cls === "warn") return cssVar("--warning", "#fbbf24");
  return cssVar("--accent", "#22d3ee");
}

// ==================== 仪表盘（SVG 自绘） ====================
function polar(cx: number, cy: number, r: number, deg: number): [number, number] {
  const rad = ((deg - 90) * Math.PI) / 180;
  return [cx + r * Math.cos(rad), cy + r * Math.sin(rad)];
}
function arcPath(cx: number, cy: number, r: number, a0: number, a1: number): string {
  const [sx, sy] = polar(cx, cy, r, a0);
  const [ex, ey] = polar(cx, cy, r, a1);
  return `M ${sx.toFixed(2)} ${sy.toFixed(2)} A ${r} ${r} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${ex.toFixed(2)} ${ey.toFixed(2)}`;
}
function gaugeArc(w: Widget): string {
  const n = toNum(lastVal(w.id));
  if (n == null) return "";
  const cfg = w.config;
  const min = parseFloat(cfg.min ?? 0) || 0;
  const max = parseFloat(cfg.max ?? 100) || 100;
  const t = Math.max(0, Math.min(1, (n - min) / (max - min || 1)));
  return arcPath(100, 100, 78, -90, -90 + t * 180);
}
function gaugeColor(w: Widget): string {
  const st = cardStatus(w, lastVal(w.id));
  if (st.cls === "alert") return cssVar("--danger", "#f87171");
  if (st.cls === "warn") return cssVar("--warning", "#fbbf24");
  return cssVar("--accent", "#22d3ee");
}
function gaugePct(w: Widget): number {
  const n = toNum(lastVal(w.id));
  if (n == null) return 0;
  const min = parseFloat(w.config.min ?? 0) || 0;
  const max = parseFloat(w.config.max ?? 100) || 100;
  return Math.max(0, Math.min(100, ((n - min) / (max - min || 1)) * 100));
}
function gaugeRange(w: Widget): [number, number] {
  const min = parseFloat(w.config.min ?? 0) || 0;
  const max = parseFloat(w.config.max ?? 100) || 100;
  return [min, max];
}

// ==================== 趋势图（ECharts） ====================
function chartOption(w: Widget): any {
  void themeVer.value;
  const buf = buffers.value[w.id] || [];
  const accent = cssVar("--accent", "#22d3ee");
  const st = cardStatus(w, lastVal(w.id));
  const lineColor = st.cls === "alert" ? cssVar("--danger", "#f87171") : st.cls === "warn" ? cssVar("--warning", "#fbbf24") : accent;
  return {
    animation: false,
    grid: { left: 6, right: 6, top: 10, bottom: 4 },
    xAxis: { type: "category", show: false, boundaryGap: false, data: buf.map((p) => p.ts) },
    yAxis: { type: "value", show: false, min: "dataMin", max: "dataMax", scale: true },
    series: [
      {
        type: "line",
        data: buf.map((p) => toNum(p.v)),
        showSymbol: false,
        smooth: true,
        lineStyle: { width: 2, color: lineColor },
        areaStyle: {
          color: new graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: lineColor + "33" },
            { offset: 1, color: lineColor + "00" },
          ]),
        },
      },
    ],
    tooltip: { show: true, trigger: "axis", backgroundColor: "rgba(15,23,42,.9)", borderWidth: 0, textStyle: { color: "#e2e8f0", fontSize: 11 }, formatter: (ps: any) => { const p = Array.isArray(ps) ? ps[0] : ps; return `${w.config?.label || w.config?.varName}<br/>${fmtVal(p?.value, w.config?.decimalPlaces)}${w.config?.unit || ""}`; } },
  };
}

// ==================== 开关控制 ====================
const switchBusy = ref<Record<string, boolean>>({});
async function toggleSwitch(w: Widget) {
  if (switchBusy.value[w.id]) return;
  switchBusy.value = { ...switchBusy.value, [w.id]: true };
  const next = !boolVal(lastVal(w.id));
  try {
    await writeVar(w.config.deviceCode, w.config.varName, next);
    toast("success", `${w.config?.label || w.config?.varName} → ${next ? "ON" : "OFF"}`);
  } catch (e: any) {
    toast("error", "写入失败: " + (e?.message || ""));
  } finally {
    switchBusy.value = { ...switchBusy.value, [w.id]: false };
  }
}

// ==================== 拖拽排序 ====================
const draggedId = ref<string | null>(null);
function onDragStart(w: Widget, e: DragEvent) {
  draggedId.value = w.id;
  e.dataTransfer?.setData("text/plain", w.id);
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "move";
}
function onDrop(targetId: string) {
  const srcId = draggedId.value;
  if (!srcId || srcId === targetId) return;
  const idxA = widgets.value.findIndex((w) => w.id === srcId);
  const idxB = widgets.value.findIndex((w) => w.id === targetId);
  if (idxA < 0 || idxB < 0) return;
  [widgets.value[idxA], widgets.value[idxB]] = [widgets.value[idxB], widgets.value[idxA]];
  saveStorage();
  draggedId.value = null;
}

// ==================== 增删改 ====================
const drawerOpen = ref(false);
const editingId = ref<string | null>(null);
const wtype = ref<WidgetType>("card");
const form = ref<Record<string, any>>({});

const WIDGET_META: Record<WidgetType, { label: string; icon: any; desc: string }> = {
  card: { label: "实时数值", icon: Activity, desc: "大数字 + 阈值 + 迷你趋势" },
  gauge: { label: "仪表盘", icon: Gauge, desc: "半圆仪表，适合温度/压力" },
  switch: { label: "开关控制", icon: Power, desc: "BOOL 变量一键写入" },
  chart: { label: "趋势图", icon: TrendingUp, desc: "ECharts 实时折线图" },
  status: { label: "设备状态", icon: List, desc: "整机点表状态总览" },
  alarm: { label: "实时告警", icon: BellRing, desc: "当前活动告警列表" },
};

const formVars = computed(() =>
  form.value.deviceCode && varMap.value[form.value.deviceCode] ? varMap.value[form.value.deviceCode] : []
);

function blankFor(type: WidgetType, prevDevice = ""): any {
  const dev = prevDevice || devices.value[0]?.deviceCode || "";
  if (type === "gauge") return { deviceCode: dev, varName: "", label: "", unit: "", decimalPlaces: 1, min: 0, max: 100, warnThreshold: null, alertThreshold: null, thresholdDir: "above" };
  if (type === "switch") return { deviceCode: dev, varName: "", label: "" };
  if (type === "chart") return { deviceCode: dev, varName: "", label: "", unit: "", decimalPlaces: 2, sparklineCount: 120, warnThreshold: null, alertThreshold: null, thresholdDir: "above" };
  if (type === "status") return { deviceCode: dev, label: "" };
  if (type === "alarm") return { label: "" };
  return { deviceCode: dev, varName: "", label: "", unit: "", decimalPlaces: 2, sparklineCount: 60, warnThreshold: null, alertThreshold: null, thresholdDir: "above" };
}
function openAdd() {
  editingId.value = null;
  wtype.value = "card";
  form.value = blankFor("card");
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
  drawerOpen.value = true;
}
function openEdit(w: Widget) {
  editingId.value = w.id;
  wtype.value = w.type;
  const c = w.config;
  form.value = {
    deviceCode: c.deviceCode || "",
    varName: c.varName || "",
    label: c.label || "",
    unit: c.unit || "",
    decimalPlaces: c.decimalPlaces ?? 2,
    sparklineCount: c.sparklineCount || 120,
    min: c.min ?? 0,
    max: c.max ?? 100,
    warnThreshold: c.warnThreshold ?? null,
    alertThreshold: c.alertThreshold ?? null,
    thresholdDir: c.thresholdDir || "above",
  };
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
  drawerOpen.value = true;
}

async function onFormDeviceChange() {
  form.value.varName = "";
  if (form.value.deviceCode) await loadVars(form.value.deviceCode);
}

function selectType(t: WidgetType) {
  wtype.value = t;
  const prevDevice = form.value.deviceCode;
  form.value = blankFor(t, prevDevice);
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
}

function saveWidget() {
  const type = wtype.value;
  const needVar = ["card", "gauge", "switch", "chart"].includes(type);
  if ((needVar || type === "status") && !form.value.deviceCode) return toast("error", "请选择设备");
  if (needVar && !form.value.varName) return toast("error", "请选择变量");

  let cfg: any = {};
  if (type === "card") {
    cfg = {
      deviceCode: form.value.deviceCode,
      varName: form.value.varName,
      label: form.value.label.trim(),
      unit: form.value.unit.trim(),
      decimalPlaces: form.value.decimalPlaces || 2,
      sparklineCount: form.value.sparklineCount || 60,
      warnThreshold: form.value.warnThreshold !== "" && form.value.warnThreshold != null ? parseFloat(form.value.warnThreshold) : null,
      alertThreshold: form.value.alertThreshold !== "" && form.value.alertThreshold != null ? parseFloat(form.value.alertThreshold) : null,
      thresholdDir: form.value.thresholdDir || "above",
    };
  } else if (type === "gauge") {
    cfg = {
      deviceCode: form.value.deviceCode,
      varName: form.value.varName,
      label: form.value.label.trim(),
      unit: form.value.unit.trim(),
      decimalPlaces: form.value.decimalPlaces ?? 1,
      min: form.value.min === "" || form.value.min == null ? 0 : parseFloat(form.value.min),
      max: form.value.max === "" || form.value.max == null ? 100 : parseFloat(form.value.max),
      warnThreshold: form.value.warnThreshold !== "" && form.value.warnThreshold != null ? parseFloat(form.value.warnThreshold) : null,
      alertThreshold: form.value.alertThreshold !== "" && form.value.alertThreshold != null ? parseFloat(form.value.alertThreshold) : null,
      thresholdDir: form.value.thresholdDir || "above",
    };
  } else if (type === "switch") {
    cfg = { deviceCode: form.value.deviceCode, varName: form.value.varName, label: form.value.label.trim() };
  } else if (type === "chart") {
    cfg = {
      deviceCode: form.value.deviceCode,
      varName: form.value.varName,
      label: form.value.label.trim(),
      unit: form.value.unit.trim(),
      decimalPlaces: form.value.decimalPlaces || 2,
      sparklineCount: form.value.sparklineCount || 120,
      warnThreshold: form.value.warnThreshold !== "" && form.value.warnThreshold != null ? parseFloat(form.value.warnThreshold) : null,
      alertThreshold: form.value.alertThreshold !== "" && form.value.alertThreshold != null ? parseFloat(form.value.alertThreshold) : null,
      thresholdDir: form.value.thresholdDir || "above",
    };
  } else if (type === "status") {
    cfg = { deviceCode: form.value.deviceCode, label: form.value.label.trim() };
  } else {
    cfg = { label: form.value.label.trim() };
  }

  if (editingId.value) {
    const w = widgets.value.find((x) => x.id === editingId.value);
    if (w) {
      w.type = type;
      w.config = cfg;
    }
  } else {
    const id = "w" + Date.now() + "_" + Math.random().toString(36).substr(2, 5);
    widgets.value.push({ id, type, config: cfg });
  }
  saveStorage();
  drawerOpen.value = false;
  toast("success", editingId.value ? "卡片已更新" : "卡片已添加");
}

async function onDeleteWidget(w: Widget) {
  const ok = await confirm({ title: "删除卡片", message: `删除卡片「${w.config?.label || w.config?.varName || w.id}」？`, danger: true, confirmText: "确认删除" });
  if (!ok) return;
  widgets.value = widgets.value.filter((x) => x.id !== w.id);
  saveStorage();
  toast("success", "卡片已删除");
}

// ==================== 导入导出 / 重置 ====================
function exportConfig() {
  const data = JSON.stringify(widgets.value, null, 2);
  const blob = new Blob([data], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = "wcs-dashboard-" + new Date().toISOString().slice(0, 10) + ".json";
  a.click();
  URL.revokeObjectURL(a.href);
}
function importConfig(evt: Event) {
  const input = evt.target as HTMLInputElement | null;
  if (!input) return;
  const file = input.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = async (e) => {
    try {
      const arr = JSON.parse(String(e.target?.result));
      if (!Array.isArray(arr)) throw new Error("格式错误：需为数组");
      const ok = await confirm({ title: "导入配置", message: `将覆盖当前看板配置，导入 ${arr.length} 个卡片？`, danger: true, confirmText: "确认导入" });
      if (!ok) return;
      widgets.value = arr.filter((x: any) => x && x.type && x.config);
      saveStorage();
      toast("success", `已导入 ${widgets.value.length} 个卡片`);
    } catch (err: any) {
      toast("error", "导入失败: " + err.message);
    } finally {
      input.value = "";
    }
  };
  reader.readAsText(file);
}
async function resetAll() {
  const ok = await confirm({ title: "重置看板", message: "将清除所有卡片，确定？", danger: true, confirmText: "确认重置" });
  if (!ok) return;
  widgets.value = [];
  buffers.value = {};
  statusMap.value = {};
  alarmMap.value = {};
  saveStorage();
  toast("success", "看板已重置");
}

// ==================== 展示辅助 ====================
function statusEntries(w: Widget): [string, any][] {
  const m = statusMap.value[w.id] || {};
  return Object.entries(m).slice(0, 30);
}
function alarmEntries(w: Widget): PlcAlarm[] {
  return alarmMap.value[w.id] || [];
}
function alarmLevelCls(lvl: string): string {
  const map: Record<string, string> = { CRITICAL: "badge-danger", MAJOR: "badge-warning", MINOR: "badge-info", INFO: "badge-muted" };
  return map[lvl] || "badge-muted";
}
function alarmLevelText(lvl: string): string {
  const map: Record<string, string> = { CRITICAL: "致命", MAJOR: "严重", MINOR: "一般", INFO: "提示" };
  return map[lvl] || lvl;
}
function fmtTime(v: any): string {
  if (!v) return "";
  if (Array.isArray(v)) return `${String(v[0]).slice(5)}-${String(v[1]).padStart(2, "0")}-${String(v[2]).padStart(2, "0")} ${String(v[3]).padStart(2, "0")}:${String(v[4]).padStart(2, "0")}`;
  return String(v).replace("T", " ").slice(5, 16);
}
</script>

<template>
  <div class="page">
    <!-- 顶部状态栏 -->
    <div class="head card">
      <div class="stats">
        <div class="stat" :class="{ 'stat-ok': onlineDevices > 0 }">
          <span class="stat-icon"><Wifi v-if="onlineDevices > 0" :size="16" /><WifiOff v-else :size="16" /></span>
          <div class="stat-main">
            <span class="num mono">{{ onlineDevices }}<span class="num-sub">/{{ devices.length }}</span></span>
            <span class="lbl">在线设备</span>
          </div>
        </div>
        <div class="stat" :class="{ 'stat-alert': alarmCount > 0 }">
          <span class="stat-icon"><AlertTriangle :size="16" /></span>
          <div class="stat-main">
            <span class="num mono">{{ alarmCount }}</span>
            <span class="lbl">活动告警</span>
          </div>
        </div>
        <div class="stat">
          <span class="stat-icon"><LayoutDashboard :size="16" /></span>
          <div class="stat-main">
            <span class="num mono">{{ widgets.length }}</span>
            <span class="lbl">卡片总数</span>
          </div>
        </div>
        <div class="stat">
          <span class="stat-icon"><Activity :size="16" /></span>
          <div class="stat-main">
            <span class="num mono">{{ numWidgets }}</span>
            <span class="lbl">实时变量</span>
          </div>
        </div>
      </div>
      <div class="filters">
        <select v-model="filterDevice" class="input sel-dev">
          <option value="">全部设备</option>
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}</option>
        </select>
        <span class="upd mono">{{ lastUpdate }}</span>
        <button class="btn" @click="openAdd"><Plus :size="15" /> 添加卡片</button>
        <button class="btn" @click="exportConfig"><Download :size="15" /> 导出配置</button>
        <label class="btn btn-file">
          <Upload :size="15" /> 导入配置
          <input type="file" accept=".json" class="hidden-file" @change="importConfig" />
        </label>
        <button class="btn btn-danger" @click="resetAll"><RotateCcw :size="15" /> 重置</button>
      </div>
    </div>

    <!-- 看板 -->
    <div class="card dash-card">
      <div class="panel-head">
        <LayoutDashboard :size="16" class="ic-dash" /><span>监控看板</span>
        <span class="panel-sub">拖拽卡片可排序 · 配置自动保存在本地</span>
      </div>

      <EmptyState
        v-if="!visibleWidgets.length"
        title="点击「添加卡片」创建监控卡片"
        hint="支持实时数值 · 仪表盘 · 开关控制 · 趋势图 · 设备状态 · 实时告警"
      />

      <div v-else class="dash-grid">
        <div
          v-for="w in visibleWidgets"
          :key="w.id"
          class="widget"
          :class="{ dragging: draggedId === w.id, [`wt-${w.type}`]: true }"
          draggable="true"
          @dragstart="onDragStart(w, $event)"
          @dragover.prevent
          @drop.prevent="onDrop(w.id)"
        >
          <div class="widget-head">
            <div class="widget-head-left">
              <span class="w-led" :class="cardStatus(w, lastVal(w.id)).cls || 'accent'" />
              <div class="w-meta">
                <span class="wtitle">{{ w.config?.label || w.config?.varName || "-" }}</span>
                <span class="wsub">{{ WIDGET_META[w.type]?.label }} · {{ w.config?.deviceCode || "全局" }}</span>
              </div>
            </div>
            <div class="widget-head-right">
              <button class="wh-btn" title="编辑" @click="openEdit(w)"><Pencil :size="13" /></button>
              <button class="wh-btn wh-del" title="删除" @click="onDeleteWidget(w)"><Trash2 :size="13" /></button>
            </div>
          </div>

          <!-- 实时数值 -->
          <div v-if="w.type === 'card'" class="widget-body">
            <div class="rt-val" :class="{ alert: cardStatus(w, lastVal(w.id)).cls === 'alert', warn: cardStatus(w, lastVal(w.id)).cls === 'warn' }">
              <span class="rt-num" :key="fmtVal(lastVal(w.id), w.config?.decimalPlaces)">{{ fmtVal(lastVal(w.id), w.config?.decimalPlaces) }}</span>
              <span class="rt-unit">{{ w.config?.unit || "" }}</span>
            </div>
            <div class="rt-sub">
              <span class="rt-var">{{ w.config?.varName }} · {{ w.config?.deviceCode }}</span>
              <span v-if="cardStatus(w, lastVal(w.id)).cls" class="rt-status" :class="cardStatus(w, lastVal(w.id)).cls">
                {{ cardStatus(w, lastVal(w.id)).label }}
              </span>
            </div>
            <svg v-if="sparkPoly(w)" class="spark" viewBox="0 0 200 36" preserveAspectRatio="none">
              <polyline :points="sparkPoly(w)" fill="none" :stroke="sparkColor(w)" stroke-width="2" stroke-linejoin="round" />
            </svg>
            <div v-else class="spark-empty">等待数据...</div>
          </div>

          <!-- 仪表盘 -->
          <div v-else-if="w.type === 'gauge'" class="widget-body gauge-body">
            <svg class="gauge" viewBox="0 0 200 118" :style="{ '--gauge-glow': gaugeColor(w) }">
              <path :d="arcPath(100, 100, 78, -90, 90)" fill="none" :stroke="cssVar('--surface-3', '#1e2740')" stroke-width="13" stroke-linecap="round" />
              <path v-if="gaugeArc(w)" :d="gaugeArc(w)" fill="none" :stroke="gaugeColor(w)" stroke-width="13" stroke-linecap="round" class="gauge-active" />
              <text x="100" y="52" class="gauge-val" text-anchor="middle">{{ fmtVal(lastVal(w.id), w.config?.decimalPlaces) }}</text>
              <text x="100" y="66" class="gauge-unit" text-anchor="middle">{{ w.config?.unit || "" }}</text>
              <text x="14" y="110" class="gauge-scale" text-anchor="middle">{{ gaugeRange(w)[0] }}</text>
              <text x="186" y="110" class="gauge-scale" text-anchor="middle">{{ gaugeRange(w)[1] }}</text>
              <text x="100" y="110" class="gauge-pct" text-anchor="middle">{{ Math.round(gaugePct(w)) }}%</text>
            </svg>
            <div class="rt-sub">
              <span class="rt-var">{{ w.config?.varName }} · {{ w.config?.deviceCode }}</span>
              <span v-if="cardStatus(w, lastVal(w.id)).cls" class="rt-status" :class="cardStatus(w, lastVal(w.id)).cls">
                {{ cardStatus(w, lastVal(w.id)).label }}
              </span>
            </div>
          </div>

          <!-- 开关控制 -->
          <div v-else-if="w.type === 'switch'" class="widget-body switch-body">
            <div class="sw-row">
              <span class="rt-var">{{ w.config?.varName }} · {{ w.config?.deviceCode }}</span>
              <span class="sw-state" :class="{ on: boolVal(lastVal(w.id)) }">{{ boolVal(lastVal(w.id)) ? "ON" : "OFF" }}</span>
            </div>
            <button class="sw-toggle" :class="{ on: boolVal(lastVal(w.id)) }" :disabled="switchBusy[w.id]" @click="toggleSwitch(w)">
              <span class="sw-knob" />
              <span class="sw-label">{{ boolVal(lastVal(w.id)) ? "点击关闭" : "点击开启" }}</span>
            </button>
            <div v-if="switchBusy[w.id]" class="sw-busy">写入中...</div>
          </div>

          <!-- 趋势图 -->
          <div v-else-if="w.type === 'chart'" class="widget-body chart-body">
            <div class="rt-sub">
              <span class="rt-var">{{ w.config?.varName }} · {{ w.config?.deviceCode }}</span>
              <span v-if="cardStatus(w, lastVal(w.id)).cls" class="rt-status" :class="cardStatus(w, lastVal(w.id)).cls">
                {{ cardStatus(w, lastVal(w.id)).label }}
              </span>
            </div>
            <VChart v-if="buffers[w.id]?.length" class="chart-box" :option="chartOption(w)" autoresize />
            <div v-else class="spark-empty">等待数据...</div>
          </div>

          <!-- 设备状态 -->
          <div v-else-if="w.type === 'status'" class="widget-body status-body">
            <div v-if="statusEntries(w).length" class="status-grid">
              <div v-for="([name, val]) in statusEntries(w)" :key="name" class="sg-item">
                <span class="sg-name mono">{{ name }}</span>
                <span class="sg-val mono">
                  <span class="sg-dot" :class="{ err: val === 'ERR' }" />
                  {{ val === 'ERR' ? 'ERR' : fmtVal(val, 2) }}
                </span>
              </div>
            </div>
            <div v-else class="status-empty">无数据</div>
          </div>

          <!-- 实时告警 -->
          <div v-else-if="w.type === 'alarm'" class="widget-body alarm-body">
            <div v-if="alarmEntries(w).length" class="alarm-list">
              <div v-for="a in alarmEntries(w).slice(0, 12)" :key="a.id" class="alarm-item">
                <span class="badge" :class="alarmLevelCls(a.alarmLevel)">{{ alarmLevelText(a.alarmLevel) }}</span>
                <span class="alarm-msg">{{ a.alarmMessage || a.varName || "-" }}</span>
                <span class="alarm-dev">{{ a.deviceCode || "" }}</span>
                <span class="alarm-time mono">{{ fmtTime(a.createTime) }}</span>
              </div>
            </div>
            <div v-else class="status-empty"><span class="ok-text">当前无活动告警</span></div>
          </div>
        </div>
      </div>
    </div>

    <!-- 添加/编辑抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editingId ? '编辑卡片' : '添加卡片'" :width="560">
      <div class="type-row">
        <button v-for="t in (Object.keys(WIDGET_META) as WidgetType[])" :key="t" class="wtype" :class="{ active: wtype === t }" @click="selectType(t)">
          <component :is="WIDGET_META[t].icon" :size="17" />
          <span>{{ WIDGET_META[t].label }}</span>
        </button>
      </div>
      <p class="type-desc">{{ WIDGET_META[wtype]?.desc }}</p>

      <div class="form-grid">
        <template v-if="wtype !== 'alarm'">
          <label class="field full">
            <span class="field-lbl">设备{{ wtype === 'status' ? '' : ' *' }}</span>
            <select v-model="form.deviceCode" class="input" @change="onFormDeviceChange">
              <option value="">请选择</option>
              <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
            </select>
          </label>
        </template>
        <label v-if="['card', 'gauge', 'switch', 'chart'].includes(wtype)" class="field full">
          <span class="field-lbl">变量 *</span>
          <select v-model="form.varName" class="input">
            <option value="">请选择</option>
            <option v-for="v in formVars" :key="v.varName" :value="v.varName">{{ v.varName }}{{ v.dataType ? " (" + v.dataType + ")" : "" }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">显示标题</span>
          <input v-model="form.label" class="input" placeholder="留空则用变量名" />
        </label>
        <template v-if="['card', 'gauge', 'chart'].includes(wtype)">
          <label class="field">
            <span class="field-lbl">单位</span>
            <input v-model="form.unit" class="input" placeholder="如 mm / ℃ / rpm" />
          </label>
          <label class="field">
            <span class="field-lbl">小数位</span>
            <input v-model.number="form.decimalPlaces" type="number" class="input" min="0" max="6" />
          </label>
        </template>
        <template v-if="wtype === 'gauge'">
          <label class="field">
            <span class="field-lbl">量程下限</span>
            <input v-model.number="form.min" type="number" class="input" />
          </label>
          <label class="field">
            <span class="field-lbl">量程上限</span>
            <input v-model.number="form.max" type="number" class="input" />
          </label>
        </template>
        <template v-if="['card', 'chart'].includes(wtype)">
          <label class="field">
            <span class="field-lbl">趋势点数</span>
            <input v-model.number="form.sparklineCount" type="number" class="input" min="5" max="300" />
          </label>
        </template>
        <template v-if="['card', 'gauge', 'chart'].includes(wtype)">
          <label class="field">
            <span class="field-lbl">警告阈值</span>
            <input v-model="form.warnThreshold" type="number" class="input" placeholder="空则不启用" />
          </label>
          <label class="field">
            <span class="field-lbl">告警阈值</span>
            <input v-model="form.alertThreshold" type="number" class="input" placeholder="空则不启用" />
          </label>
          <label class="field full">
            <span class="field-lbl">阈值方向</span>
            <select v-model="form.thresholdDir" class="input">
              <option value="above">超过阈值时触发</option>
              <option value="below">低于阈值时触发</option>
            </select>
          </label>
        </template>
      </div>

      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" @click="saveWidget"><Save :size="15" /> 保存</button>
      </template>
    </Drawer>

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
/* 看板面板：固定高度、内部滚动，空状态垂直居中 */
.dash-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}
.dash-card :deep(.empty-state) { flex: 1; justify-content: center; }

/* ==================== 顶部状态栏 ==================== */
.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; }
.stat {
  display: flex; align-items: center; gap: 10px; min-width: 120px;
  padding: 10px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
  position: relative; overflow: hidden;
}
.stat::before {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 3px;
  background: var(--text-muted); opacity: .6;
}
.stat-icon {
  width: 26px; height: 26px; border-radius: var(--radius-sm); flex-shrink: 0;
  display: grid; place-items: center;
  background: var(--surface-3); color: var(--text-2);
}
.stat-main { display: flex; flex-direction: column; line-height: 1.15; }
.stat .num { font-size: 19px; font-weight: 600; color: var(--text); letter-spacing: 0; font-variant-numeric: tabular-nums; }
.stat .num-sub { font-size: 12px; font-weight: 600; color: var(--text-muted); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.stat-ok::before { background: var(--success); box-shadow: 0 0 8px var(--success); }
.stat-ok .stat-icon { background: var(--success-soft); color: var(--success); }
.stat-alert::before { background: var(--danger); box-shadow: 0 0 8px var(--danger); }
.stat-alert .stat-icon { background: var(--danger-soft); color: var(--danger); }
.stat-alert .num { color: var(--danger); }

.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-dev { min-width: 180px; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.hidden-file { display: none; }
.btn-danger { color: var(--danger); border-color: var(--danger-soft); }
.btn-danger:hover { background: var(--danger); border-color: var(--danger); color: #fff; }

.card { display: flex; flex-direction: column; overflow: hidden; }
.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.ic-dash { color: var(--primary); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

/* ==================== 卡片网格 ==================== */
.dash-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 14px; padding: 16px;
}
.widget {
  border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface-2); overflow: hidden;
  cursor: grab; transition: transform .15s, box-shadow .15s, border-color .15s, opacity .15s;
  display: flex; flex-direction: column;
  position: relative;
}
.widget::before {
  content: '';
  position: absolute; top: 0; left: 0; right: 0; height: 2px;
  background: linear-gradient(90deg, transparent, var(--primary), transparent);
  opacity: 0; transition: opacity .2s;
}
.widget:hover {
  border-color: var(--primary); box-shadow: var(--shadow-md), 0 0 0 1px var(--primary-soft);
  transform: translateY(-1px);
}
.widget:hover::before { opacity: 1; }
.widget.dragging { opacity: .5; cursor: grabbing; }
.widget-head {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  padding: 9px 12px; border-bottom: 1px solid var(--border); background: var(--surface);
}
.widget-head-left { display: flex; align-items: center; gap: 8px; min-width: 0; }
.w-meta { display: flex; flex-direction: column; min-width: 0; }
.wtitle { font-size: 13.5px; font-weight: 600; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.wsub { font-size: 11px; color: var(--text-muted); }
.widget-head-right { display: flex; gap: 4px; flex-shrink: 0; }
.wh-btn {
  width: 24px; height: 24px; display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: 6px;
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all .15s;
}
.wh-btn:hover { border-color: var(--primary); color: var(--primary); }
.wh-del:hover { border-color: var(--danger); color: var(--danger); }

/* 状态呼吸灯 */
.w-led {
  width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0;
  background: var(--accent); box-shadow: 0 0 6px var(--accent);
}
.w-led.ok { background: var(--success); box-shadow: 0 0 6px var(--success); }
.w-led.warn { background: var(--warning); box-shadow: 0 0 6px var(--warning); animation: ledPulse 1.2s ease-in-out infinite; }
.w-led.alert { background: var(--danger); box-shadow: 0 0 6px var(--danger); animation: ledPulse .8s ease-in-out infinite; }
@keyframes ledPulse {
  0%, 100% { opacity: 1; }
  50% { opacity: .35; }
}

/* ==================== 数值卡 ==================== */
.widget-body { padding: 14px; position: relative; min-height: 86px; display: flex; flex-direction: column; }
.rt-val {
  font-size: 26px; font-weight: 600; font-family: var(--mono); color: var(--text);
  line-height: 1.1; transition: color .2s; display: flex; align-items: baseline;
  font-variant-numeric: tabular-nums;
}
.rt-num { display: inline-block; animation: numPop .35s ease; }
.rt-val.warn { color: var(--warning); text-shadow: 0 0 18px var(--warning-soft); }
.rt-val.alert { color: var(--danger); text-shadow: 0 0 18px var(--danger-soft); }
@keyframes numPop {
  from { transform: translateY(4px); opacity: .3; }
  to { transform: translateY(0); opacity: 1; }
}
.rt-unit { font-size: 14px; font-weight: 600; color: var(--text-muted); margin-left: 6px; }
.rt-sub { display: flex; align-items: center; justify-content: space-between; margin-top: 4px; }
.rt-var { font-size: 11.5px; color: var(--text-muted); }
.rt-status { display: inline-flex; align-items: center; gap: 5px; font-size: 11.5px; font-weight: 500; padding: 1px 7px; border-radius: var(--radius-sm); }
.rt-status.ok { color: var(--success); background: var(--success-soft); }
.rt-status.warn { color: var(--warning); background: var(--warning-soft); }
.rt-status.alert { color: var(--danger); background: var(--danger-soft); }
.spark { width: 100%; height: 36px; margin-top: 8px; }
.spark-empty { font-size: 12px; color: var(--text-muted); margin-top: 8px; }

/* ==================== 仪表盘 ==================== */
.gauge-body { min-height: 168px; }
.gauge { width: 100%; height: 130px; }
.gauge-active { filter: drop-shadow(0 0 5px var(--gauge-glow, rgba(34, 211, 238, .4))); }
.gauge-val { font-size: 20px; font-weight: 600; font-family: var(--mono); fill: var(--text); }
.gauge-unit { font-size: 10px; fill: var(--text-muted); }
.gauge-scale { font-size: 9px; fill: var(--text-muted); font-family: var(--mono); }
.gauge-pct { font-size: 9px; fill: var(--text-2); font-family: var(--mono); }

/* ==================== 开关控制 ==================== */
.switch-body { min-height: 86px; gap: 10px; }
.sw-row { display: flex; align-items: center; justify-content: space-between; }
.sw-state {
  font-size: 11.5px; font-weight: 600; font-family: var(--mono);
  padding: 1px 7px; border-radius: var(--radius-sm);
  color: var(--text-muted); background: var(--surface-3);
}
.sw-state.on { color: var(--success); background: var(--success-soft); box-shadow: 0 0 10px var(--success-soft); }
.sw-toggle {
  position: relative; display: flex; align-items: center; justify-content: center; gap: 10px;
  height: 32px; border-radius: var(--radius); border: 1px solid var(--border-strong);
  background: var(--surface-3); color: var(--text-2);
  cursor: pointer; transition: background .15s, border-color .15s, color .15s; font-size: 12.5px; font-weight: 500;
}
.sw-toggle:hover { border-color: var(--text-muted); }
.sw-toggle.on {
  background: var(--success-soft); border-color: var(--success); color: var(--success);
  box-shadow: 0 0 14px var(--success-soft);
}
.sw-toggle:disabled { opacity: .6; cursor: not-allowed; }
.sw-knob {
  width: 14px; height: 14px; border-radius: 50%; flex-shrink: 0;
  background: var(--text-muted); transition: all .2s;
}
.sw-toggle.on .sw-knob { background: var(--success); box-shadow: 0 0 8px var(--success); }
.sw-busy { position: absolute; inset: 0; display: grid; place-items: center; background: color-mix(in srgb, var(--surface) 60%, transparent); font-size: 12px; color: var(--text-2); }

/* ==================== 趋势图 ==================== */
.chart-body { min-height: 120px; }
.chart-box { flex: 1; height: 120px; margin-top: 6px; }

/* ==================== 状态列表 ==================== */
.status-body { padding: 10px; }
.status-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 6px; max-height: 320px; overflow-y: auto; }
.sg-item {
  display: flex; flex-direction: column; gap: 2px;
  border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface);
  padding: 6px 8px;
}
.sg-name { font-size: 11.5px; color: var(--text-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sg-val { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; color: var(--text); font-family: var(--mono); }
.sg-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--accent); }
.sg-dot.err { background: var(--danger); }
.status-empty { color: var(--text-muted); font-size: 13px; padding: 24px; text-align: center; }
.ok-text { color: var(--success); }

/* ==================== 实时告警 ==================== */
.alarm-body { padding: 8px 10px; }
.alarm-list { display: flex; flex-direction: column; gap: 6px; max-height: 320px; overflow-y: auto; }
.alarm-item {
  display: flex; align-items: center; gap: 8px;
  padding: 5px 8px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface);
  font-size: 12px;
}
.alarm-msg { flex: 1; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.alarm-dev { color: var(--text-muted); font-size: 11px; flex-shrink: 0; }
.alarm-time { color: var(--text-muted); font-size: 11px; flex-shrink: 0; }

/* ==================== 表单 ==================== */
.type-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; margin-bottom: 8px; }
.wtype {
  display: flex; flex-direction: column; align-items: center; gap: 6px;
  padding: 12px 8px; border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface-2); color: var(--text-2); cursor: pointer; transition: all .15s;
  font-size: 12.5px; font-weight: 600;
}
.wtype:hover { border-color: var(--primary); color: var(--primary); }
.wtype.active { border-color: var(--primary); background: var(--primary-soft); color: var(--primary-600); box-shadow: 0 0 0 1px var(--primary); }
.type-desc { margin: 0 0 14px; font-size: 12px; color: var(--text-muted); }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
</style>
