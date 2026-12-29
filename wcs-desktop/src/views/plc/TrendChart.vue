<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount } from "vue";
import VChart from "vue-echarts";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart } from "echarts/charts";
import { GridComponent, TooltipComponent, LegendComponent, DataZoomComponent, MarkLineComponent } from "echarts/components";
import { TrendingUp, Download, Plus, Trash2, Activity, Eraser } from "lucide-vue-next";
import type { PlcDevice, PlcVariable } from "@/types/plc";
import { getDevices, getVariables, getVariableHistory, getVariableHistoryAggregate } from "@/api/plc";
import { useChartTheme } from "@/composables/useChartTheme";
import { toast } from "@/composables/useToast";
import ChipGroup from "@/components/ChipGroup.vue";
import SearchInput from "@/components/SearchInput.vue";
import RefreshButton from "@/components/RefreshButton.vue";

use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, LegendComponent, DataZoomComponent, MarkLineComponent]);

const { colors, version: themeVer, cssVar } = useChartTheme();

// ==================== 常量 ====================
const PRESETS = [
  { value: "1h", label: "1小时", seconds: 3600 },
  { value: "6h", label: "6小时", seconds: 21600 },
  { value: "24h", label: "24小时", seconds: 86400 },
  { value: "7d", label: "7天", seconds: 604800 },
  { value: "30d", label: "30天", seconds: 2592000 },
];
const presetOptions = [
  ...PRESETS.map((p) => ({ label: p.label, value: p.value })),
  { label: "自定义", value: "custom" },
];
/** 数值型数据类型（可入图与聚合）；STRING 无法数值化，禁止入图 */
const NUMERIC_TYPES = ["BOOL", "INT", "UINT", "DINT", "UDINT", "REAL", "LREAL", "BYTE", "WORD", "DWORD"];
const MAX_SERIES = 8;
/** 自动降采样目标点数（跨度 > 1 天时启用按桶聚合） */
const AUTO_TARGET_POINTS = 600;
const RAW_LIMIT = 2000;
const PREFS_KEY = "wcs-plc-trend-prefs";
const THRESHOLD_KEY = "wcs-plc-trend-thresholds";

interface SeriesData {
  varName: string;
  deviceCode: string;
  dataType: string;
  aggregated: boolean;
  bucketSeconds: number;
  ts: number[];
  times: string[];
  values: (number | null)[];
  minValues?: number[];
  maxValues?: number[];
  counts?: number[];
}
interface Threshold {
  id: string;
  name: string;
  value: number;
  color: string;
}
interface ReadoutItem {
  varName: string;
  color: string;
  text: string;
  extra: string;
}

// ==================== 状态 ====================
const devices = ref<PlcDevice[]>([]);
const deviceCode = ref("");
const variables = ref<PlcVariable[]>([]);
const varLoading = ref(false);
const keyword = ref("");
const selected = ref<string[]>([]);

const preset = ref("24h");
const customStart = ref("");
const customEnd = ref("");
const granularity = ref<"auto" | "raw" | "manual">("auto");
const manualBucket = ref(60);

const seriesMap = ref<Record<string, SeriesData>>({});
const loading = ref(false);
const lastLoadedAt = ref("");
const autoRefresh = ref(false);

const thresholds = ref<Threshold[]>([]);
const thresholdDraft = ref<Threshold>({ id: "", name: "上限", value: 0, color: "" });
const showThresholdForm = ref(false);

const readout = ref<{ time: string; items: ReadoutItem[] }>({ time: "", items: [] });
let timer: number | null = null;

// ==================== 时间工具 ====================
function pad(n: number) {
  return String(n).padStart(2, "0");
}
function fmtTime(d: Date) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}
function fmtInput(d: Date) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
function parseLocal(s: string): Date | null {
  if (!s) return null;
  const d = new Date(s.includes("T") ? s : s.replace(" ", "T"));
  return Number.isNaN(d.getTime()) ? null : d;
}
function fmtNum(v: number | null | undefined, digits = 2): string {
  if (v === null || v === undefined || !Number.isFinite(v)) return "-";
  const abs = Math.abs(v);
  const d = abs >= 1000 ? 1 : digits;
  return Number(v.toFixed(d)).toString();
}
function fmtBucket(sec: number): string {
  if (sec <= 0) return "原始";
  if (sec < 60) return `${sec}秒`;
  if (sec < 3600) return `${Math.round(sec / 60)}分钟`;
  if (sec < 86400) return `${Number((sec / 3600).toFixed(1))}小时`;
  return `${Number((sec / 86400).toFixed(1))}天`;
}

// ==================== 时间窗口 / 采样粒度 ====================
const windowRange = computed<{ start: Date; end: Date } | null>(() => {
  if (preset.value === "custom") {
    const s = parseLocal(customStart.value);
    const e = parseLocal(customEnd.value);
    if (!s || !e || e.getTime() <= s.getTime()) return null;
    return { start: s, end: e };
  }
  const p = PRESETS.find((x) => x.value === preset.value) || PRESETS[2];
  const end = new Date();
  return { start: new Date(end.getTime() - p.seconds * 1000), end };
});
const spanSeconds = computed(() => {
  const r = windowRange.value;
  return r ? Math.max(1, (r.end.getTime() - r.start.getTime()) / 1000) : 0;
});
function niceBucket(sec: number): number {
  const steps = [1, 2, 5, 10, 15, 20, 30, 60, 120, 300, 600, 900, 1800, 3600, 7200, 10800, 21600, 43200, 86400];
  for (const s of steps) if (s >= sec) return s;
  return Math.ceil(sec / 86400) * 86400;
}
/**
 * 生效桶大小（秒），0 = 取原始变化点。
 * 自动模式：跨度 ≤ 1 天取原始点（变化落库，点数本就稀疏，聚合反丢细节）；
 * 跨度 > 1 天按桶聚合，点数 ≈ 600，且保留每桶 MIN/MAX 不丢峰值。
 */
const effectiveBucket = computed(() => {
  if (!windowRange.value || granularity.value === "raw") return 0;
  if (granularity.value === "manual") return Math.max(1, Math.round(manualBucket.value));
  if (spanSeconds.value <= 86400) return 0;
  return niceBucket(spanSeconds.value / AUTO_TARGET_POINTS);
});

// ==================== 变量列表 ====================
function isNumeric(dt: string) {
  return NUMERIC_TYPES.includes((dt || "").toUpperCase());
}
const filteredVars = computed(() => {
  const k = keyword.value.trim().toLowerCase();
  const list = variables.value.map((v) => ({ v, numeric: isNumeric(v.dataType) }));
  if (!k) return list;
  return list.filter(({ v }) => v.varName.toLowerCase().includes(k) || (v.remark || "").toLowerCase().includes(k));
});
const totalPoints = computed(() => Object.values(seriesMap.value).reduce((n, s) => n + s.values.length, 0));
// ==================== 本地偏好 ====================
function readPrefs(): any {
  try {
    return JSON.parse(localStorage.getItem(PREFS_KEY) || "null");
  } catch {
    return null;
  }
}
function savePrefs() {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify({ deviceCode: deviceCode.value, preset: preset.value, selected: selected.value }));
  } catch {
    /* 忽略 */
  }
}
function saveThresholds() {
  try {
    localStorage.setItem(THRESHOLD_KEY, JSON.stringify(thresholds.value));
  } catch {
    /* 忽略 */
  }
}
function loadThresholds() {
  try {
    const arr = JSON.parse(localStorage.getItem(THRESHOLD_KEY) || "[]");
    if (Array.isArray(arr)) {
      thresholds.value = arr
        .filter((t: any) => t && typeof t.value === "number")
        .map((t: any) => ({ id: String(t.id || `t${Math.random()}`), name: String(t.name || "阈值"), value: t.value, color: String(t.color || "") }));
    }
  } catch {
    /* 忽略 */
  }
}

// ==================== 加载 ====================
async function loadDevices() {
  try {
    devices.value = await getDevices();
  } catch {
    /* 忽略 */
  }
}

async function loadVariables() {
  variables.value = [];
  seriesMap.value = {};
  selected.value = [];
  readout.value = { time: "", items: [] };
  if (!deviceCode.value) return;
  varLoading.value = true;
  try {
    variables.value = (await getVariables(deviceCode.value)) || [];
    const prefs = readPrefs();
    if (prefs && prefs.deviceCode === deviceCode.value && Array.isArray(prefs.selected)) {
      selected.value = prefs.selected.filter((n: string) => variables.value.some((v) => v.varName === n && isNumeric(v.dataType)));
    }
    if (selected.value.length) await loadAll();
  } catch (e: any) {
    toast("error", e?.message || "加载变量点表失败");
  } finally {
    varLoading.value = false;
  }
}

function buildRawSeries(v: PlcVariable, points: { time: string; value: string }[]): SeriesData {
  const ts: number[] = [];
  const times: string[] = [];
  const values: (number | null)[] = [];
  const isBool = (v.dataType || "").toUpperCase() === "BOOL";
  for (const p of points) {
    const d = parseLocal(p.time);
    if (!d) continue;
    let num: number | null;
    if (isBool) num = String(p.value).toLowerCase() === "true" ? 1 : 0;
    else {
      const n = Number(p.value);
      num = Number.isFinite(n) ? n : null;
    }
    ts.push(d.getTime());
    times.push(fmtTime(d));
    values.push(num);
  }
  return { varName: v.varName, deviceCode: v.deviceCode, dataType: v.dataType, aggregated: false, bucketSeconds: 0, ts, times, values };
}

function buildAggSeries(v: PlcVariable, res: any): SeriesData {
  const ts: number[] = [];
  const times: string[] = [];
  const values: (number | null)[] = [];
  const minValues: number[] = [];
  const maxValues: number[] = [];
  const counts: number[] = [];
  for (const p of res?.points || []) {
    const d = parseLocal(p.time);
    if (!d) continue;
    ts.push(d.getTime());
    times.push(fmtTime(d));
    values.push(Number.isFinite(Number(p.avgValue)) ? Number(p.avgValue) : null);
    minValues.push(Number(p.minValue));
    maxValues.push(Number(p.maxValue));
    counts.push(Number(p.count) || 0);
  }
  return {
    varName: v.varName,
    deviceCode: v.deviceCode,
    dataType: v.dataType,
    aggregated: true,
    bucketSeconds: Number(res?.bucketSeconds) || 0,
    ts,
    times,
    values,
    minValues,
    maxValues,
    counts,
  };
}

async function loadAll() {
  const r = windowRange.value;
  if (!selected.value.length) {
    seriesMap.value = {};
    readout.value = { time: "", items: [] };
    // 全部取消选中也要落盘，否则刷新后会用旧偏好把最后一个变量自动选回来
    savePrefs();
    return;
  }
  if (!r) {
    toast("error", "请填写合法的起止时间");
    return;
  }
  const startStr = fmtTime(r.start);
  const endStr = fmtTime(r.end);
  const bucket = effectiveBucket.value;
  loading.value = true;
  try {
    const results = await Promise.all(
      selected.value.map(async (vn) => {
        const v = variables.value.find((x) => x.varName === vn);
        if (!v) return null;
        if (bucket > 0) {
          const res = await getVariableHistoryAggregate({ deviceCode: deviceCode.value, varName: vn, start: startStr, end: endStr, bucketSeconds: bucket });
          return buildAggSeries(v, res);
        }
        const res = await getVariableHistory({ deviceCode: deviceCode.value, varName: vn, start: startStr, end: endStr, limit: RAW_LIMIT });
        return buildRawSeries(v, res?.points || []);
      })
    );
    const m: Record<string, SeriesData> = {};
    for (const s of results) if (s) m[s.varName] = s;
    seriesMap.value = m;
    readout.value = { time: "", items: [] };
    lastLoadedAt.value = fmtTime(new Date());
    savePrefs();
  } catch (e: any) {
    toast("error", e?.message || "加载趋势数据失败");
  } finally {
    loading.value = false;
  }
}

// ==================== 交互 ====================
function toggleVar(v: PlcVariable) {
  if (!isNumeric(v.dataType)) {
    toast("info", `字符串变量 ${v.varName} 无法绘制数值趋势`);
    return;
  }
  const idx = selected.value.indexOf(v.varName);
  if (idx >= 0) selected.value.splice(idx, 1);
  else {
    if (selected.value.length >= MAX_SERIES) {
      toast("info", `最多同时叠加 ${MAX_SERIES} 条曲线`);
      return;
    }
    selected.value.push(v.varName);
  }
  // 选中变化立即落盘，避免查询失败或全部取消时偏好残留旧值
  savePrefs();
  loadAll();
}
function selectPreset(v: string) {
  preset.value = v;
  if (v === "custom") {
    if (!customStart.value || !customEnd.value) {
      const end = new Date();
      customStart.value = fmtInput(new Date(end.getTime() - 24 * 3600 * 1000));
      customEnd.value = fmtInput(end);
    }
    return;
  }
  loadAll();
}
function clearSeries() {
  selected.value = [];
  seriesMap.value = {};
  readout.value = { time: "", items: [] };
  savePrefs();
}

// ==================== 阈值线 ====================
function addThreshold() {
  const d = thresholdDraft.value;
  if (!Number.isFinite(Number(d.value))) {
    toast("error", "请填写阈值数值");
    return;
  }
  thresholds.value.push({ id: `t${Date.now()}`, name: (d.name || "阈值").trim(), value: Number(d.value), color: d.color || cssVar("--danger") });
  thresholdDraft.value = { id: "", name: "上限", value: 0, color: "" };
  showThresholdForm.value = false;
  saveThresholds();
}
function removeThreshold(id: string) {
  thresholds.value = thresholds.value.filter((t) => t.id !== id);
  saveThresholds();
}
// ==================== 图表 ====================
const palette = computed(() => [
  colors.chart1,
  colors.chart2,
  colors.chart3,
  colors.chart4,
  colors.chart5,
  colors.chart6,
  colors.chart7,
  colors.chart8,
]);
const colorOf = computed<Record<string, string>>(() => {
  const m: Record<string, string> = {};
  selected.value.forEach((vn, i) => {
    m[vn] = palette.value[i % palette.value.length];
  });
  return m;
});
const allBool = computed(() => !!selected.value.length && selected.value.every((vn) => (variables.value.find((v) => v.varName === vn)?.dataType || "").toUpperCase() === "BOOL"));
const showSymbol = computed(() => totalPoints.value <= 80);

function readoutText(s: SeriesData, idx: number): string {
  const v = s.values[idx];
  if ((s.dataType || "").toUpperCase() === "BOOL" && !s.aggregated) return v === 1 ? "true" : "false";
  return fmtNum(v, 3);
}

const chartOption = computed(() => {
  void themeVer.value;
  const border = cssVar("--border", "rgba(148,163,184,0.15)");
  const borderStrong = cssVar("--border-strong", border);
  const muted = cssVar("--text-muted", "#94979e");
  const text = cssVar("--text", "#1f2024");
  const surface = cssVar("--surface", "#ffffff");
  const primarySoft = cssVar("--primary-soft", "rgba(94,106,210,0.1)");
  const primary = cssVar("--primary", "#5e6ad2");

  const series = selected.value.map((vn, i) => {
    const s = seriesMap.value[vn];
    const color = colorOf.value[vn] || palette.value[i % palette.value.length];
    const isBool = (s?.dataType || "").toUpperCase() === "BOOL";
    const data = s ? s.ts.map((t, k) => [t, s.values[k]]) : [];
    const markLine =
      i === 0 && thresholds.value.length
        ? {
            silent: true,
            symbol: "none",
            animation: false,
            data: thresholds.value.map((t) => ({
              yAxis: t.value,
              name: t.name,
              lineStyle: { color: t.color, type: "dashed", width: 1 },
              label: { formatter: `${t.name} ${t.value}`, position: "insideEndTop", color: t.color, fontSize: 10 },
            })),
          }
        : undefined;
    return {
      name: vn,
      type: "line" as const,
      data,
      smooth: isBool ? false : 0.25,
      step: isBool && !s?.aggregated ? ("end" as const) : undefined,
      connectNulls: true,
      showSymbol: showSymbol.value,
      symbolSize: 6,
      lineStyle: { width: 2, color },
      itemStyle: { color, borderColor: surface, borderWidth: 1 },
      emphasis: { focus: "series" as const },
      markLine,
    };
  });

  const tooltipFormatter = (params: any) => {
    if (!Array.isArray(params) || !params.length) return "";
    const items: ReadoutItem[] = [];
    let time = "";
    for (const p of params) {
      const s = seriesMap.value[p.seriesName as string];
      if (!s) continue;
      if (!time) time = s.times[p.dataIndex] || "";
      const extra = s.aggregated
        ? `min ${fmtNum(s.minValues?.[p.dataIndex])} · max ${fmtNum(s.maxValues?.[p.dataIndex])} · n=${s.counts?.[p.dataIndex] || 0}`
        : "";
      items.push({ varName: p.seriesName, color: String(p.color || colorOf.value[p.seriesName] || primary), text: readoutText(s, p.dataIndex), extra });
    }
    readout.value = { time, items };
    let html = `<div style="font-size:12px;color:${muted};margin-bottom:5px;">${time}</div>`;
    for (const it of items) {
      html +=
        `<div style="display:flex;align-items:center;gap:6px;font-size:12.5px;line-height:1.7;">` +
        `<span style="width:8px;height:8px;border-radius:2px;background:${it.color};flex:0 0 auto;"></span>` +
        `<span style="color:${text};">${it.varName}</span>` +
        `<b style="margin-left:auto;color:${it.color};">${it.text}</b></div>`;
      if (it.extra) html += `<div style="font-size:11px;color:${muted};padding-left:14px;">${it.extra}</div>`;
    }
    return html;
  };

  return {
    backgroundColor: "transparent",
    animation: false,
    grid: { left: 58, right: 26, top: selected.value.length > 1 ? 34 : 18, bottom: 58 },
    legend: {
      show: selected.value.length > 1,
      top: 0,
      left: "center",
      icon: "roundRect",
      itemWidth: 12,
      itemHeight: 3,
      itemGap: 14,
      textStyle: { color: muted, fontSize: 11 },
    },
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "cross", lineStyle: { color: borderStrong, type: "dashed" } },
      backgroundColor: surface,
      borderColor: border,
      borderWidth: 1,
      padding: [9, 12],
      textStyle: { color: text, fontSize: 12 },
      extraCssText: "border-radius: 8px; box-shadow: var(--shadow-md);",
      formatter: tooltipFormatter,
    },
    xAxis: {
      type: "time",
      boundaryGap: false,
      axisLabel: { color: muted, fontSize: 11, hideOverlap: true },
      axisLine: { lineStyle: { color: borderStrong } },
      axisTick: { show: false },
      splitLine: { show: false },
    },
    yAxis: allBool.value
      ? {
          type: "value",
          min: -0.15,
          max: 1.15,
          interval: 1,
          splitLine: { lineStyle: { color: border, type: "dashed" } },
          axisLabel: { color: muted, fontSize: 11, formatter: (val: number) => (val === 1 ? "true" : val === 0 ? "false" : "") },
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
        bottom: 12,
        borderColor: border,
        fillerColor: primarySoft,
        handleStyle: { color: primary, borderColor: primary },
        textStyle: { color: muted, fontSize: 10 },
      },
    ],
    series,
  } as any;
});
// ==================== 区间统计 ====================
interface StatRow {
  varName: string;
  color: string;
  min: number | null;
  max: number | null;
  avg: number | null;
  count: number;
  latest: number | null;
  change: number | null;
  aggregated: boolean;
}

const statRows = computed<StatRow[]>(() =>
  selected.value.map((vn) => {
    const s = seriesMap.value[vn];
    const color = colorOf.value[vn] || palette.value[0];
    if (!s) return { varName: vn, color, min: null, max: null, avg: null, count: 0, latest: null, change: null, aggregated: false };

    let min = Infinity;
    let max = -Infinity;
    let weighted = 0;
    let weight = 0;
    let count = 0;
    if (s.aggregated && s.minValues && s.maxValues && s.counts) {
      s.minValues.forEach((m) => { if (Number.isFinite(m)) min = Math.min(min, m); });
      s.maxValues.forEach((m) => { if (Number.isFinite(m)) max = Math.max(max, m); });
      s.values.forEach((v, i) => {
        const c = s.counts![i] || 0;
        count += c;
        if (v !== null && Number.isFinite(v)) {
          weighted += v * c;
          weight += c;
        }
      });
    } else {
      s.values.forEach((v) => {
        if (v === null || !Number.isFinite(v)) return;
        min = Math.min(min, v);
        max = Math.max(max, v);
        weighted += v;
        weight += 1;
        count += 1;
      });
    }
    const nums = s.values.filter((v): v is number => v !== null && Number.isFinite(v));
    return {
      varName: vn,
      color,
      min: Number.isFinite(min) ? min : null,
      max: Number.isFinite(max) ? max : null,
      avg: weight > 0 ? weighted / weight : null,
      count,
      latest: nums.length ? nums[nums.length - 1] : null,
      change: nums.length > 1 ? nums[nums.length - 1] - nums[0] : null,
      aggregated: s.aggregated,
    };
  })
);

// ==================== 导出 CSV ====================
function csvCell(v: any) {
  const s = v === null || v === undefined ? "" : String(v);
  return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}
function exportCsv() {
  const rows = selected.value.filter((vn) => seriesMap.value[vn]);
  if (!rows.length) {
    toast("info", "当前没有可导出的数据");
    return;
  }
  const anyAgg = rows.some((vn) => seriesMap.value[vn].aggregated);
  const header = anyAgg ? ["时间", "设备", "变量", "最小值", "最大值", "平均值", "样本数"] : ["时间", "设备", "变量", "数值"];
  const lines: string[] = [header.join(",")];
  for (const vn of rows) {
    const s = seriesMap.value[vn];
    const isBool = (s.dataType || "").toUpperCase() === "BOOL";
    s.times.forEach((t, i) => {
      if (s.aggregated) {
        lines.push([t, s.deviceCode, vn, s.minValues?.[i], s.maxValues?.[i], s.values[i], s.counts?.[i]].map(csvCell).join(","));
      } else {
        lines.push([t, s.deviceCode, vn, isBool ? (s.values[i] === 1 ? "true" : "false") : s.values[i]].map(csvCell).join(","));
      }
    });
  }
  const stamp = fmtTime(new Date()).replace(/[-: ]/g, "");
  download(`趋势_${deviceCode.value}_${stamp}.csv`, lines.join("\r\n"));
}

function download(filename: string, content: string) {
  const blob = new Blob(["\ufeff" + content], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
  toast("success", "已导出 CSV");
}

// ==================== 自动刷新 / 生命周期 ====================
function setupTimer() {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
  if (autoRefresh.value && preset.value !== "custom") {
    timer = window.setInterval(() => {
      if (!loading.value) loadAll();
    }, 30000);
  }
}

async function onDeviceChange() {
  await loadVariables();
  savePrefs();
}

onMounted(async () => {
  loadThresholds();
  await loadDevices();
  const prefs = readPrefs();
  if (prefs?.preset) preset.value = prefs.preset;
  if (devices.value.length) deviceCode.value = prefs?.deviceCode && devices.value.some((d) => d.deviceCode === prefs.deviceCode) ? prefs.deviceCode : devices.value[0].deviceCode;
  if (preset.value === "custom" && !customStart.value) selectPreset("custom");
  await loadVariables();
  setupTimer();
});

onBeforeUnmount(() => {
  if (timer) clearInterval(timer);
});

// 自动刷新开关 / 时间档变化时重建定时器
watch([autoRefresh, preset], () => setupTimer());
</script>

<template>
  <div class="page">
    <div class="head card">
      <div class="stats">
        <div class="stat">
          <span class="num mono">{{ selected.length }}<span class="num-sub">/{{ MAX_SERIES }}</span></span>
          <span class="lbl">已选变量</span>
        </div>
        <div class="stat">
          <span class="num mono">{{ totalPoints }}</span>
          <span class="lbl">数据点</span>
        </div>
        <div class="stat">
          <span class="num mono">{{ fmtBucket(effectiveBucket) }}</span>
          <span class="lbl">采样粒度</span>
        </div>
        <div class="stat">
          <span class="num mono">{{ lastLoadedAt ? lastLoadedAt.slice(11) : "—" }}</span>
          <span class="lbl">最近刷新</span>
        </div>
      </div>

      <div class="filters">
        <select class="input sel-dev" v-model="deviceCode" @change="onDeviceChange" title="设备">
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceName || d.deviceCode }}</option>
        </select>
        <ChipGroup
          :model-value="preset"
          :options="presetOptions"
          :clearable="false"
          @update:model-value="(v) => selectPreset(String(v))"
        />
        <select class="input sel-sm" v-model="granularity" @change="loadAll" title="采样方式">
          <option value="auto">自动降采样</option>
          <option value="raw">原始点</option>
          <option value="manual">手动桶</option>
        </select>
        <input
          v-if="granularity === 'manual'"
          class="input num-in"
          type="number"
          min="1"
          v-model.number="manualBucket"
          placeholder="桶（秒）"
          title="桶大小（秒）"
          @change="loadAll"
        />
        <label class="switch">
          <input type="checkbox" v-model="autoRefresh" />
          <span>自动刷新</span>
        </label>
        <RefreshButton variant="outline" label="刷新" :loading="loading" @click="loadAll" />
        <button class="btn" :disabled="!totalPoints" @click="exportCsv">
          <Download :size="15" /> 导出 CSV
        </button>
      </div>

      <div class="filters custom" v-if="preset === 'custom'">
        <div class="field">
          <span class="field-lbl">起始</span>
          <input class="input" type="datetime-local" v-model="customStart" />
        </div>
        <div class="field">
          <span class="field-lbl">截止</span>
          <input class="input" type="datetime-local" v-model="customEnd" />
        </div>
        <button class="btn btn-primary" @click="loadAll">查询</button>
        <span class="hint" v-if="!windowRange">起止时间不合法（截止需晚于起始）</span>
      </div>
    </div>

    <div class="body">
      <aside class="card side">
        <div class="panel-head">
          <Activity :size="16" class="ic-var" />
          <span>变量</span>
          <span class="panel-sub">{{ deviceCode || "未选择设备" }} · {{ selected.length }}/{{ MAX_SERIES }}</span>
          <button class="icon-btn" title="清空已选" @click="clearSeries"><Eraser :size="14" /></button>
        </div>

        <div class="side-body">
          <SearchInput v-model="keyword" class="var-search" placeholder="搜索变量名 / 备注" :width="172" />

          <div class="var-list">
            <div v-if="varLoading" class="list-empty">加载中…</div>
            <div v-else-if="!filteredVars.length" class="list-empty">暂无变量</div>
            <button
              v-for="row in filteredVars"
              :key="row.v.varName"
              class="var-row"
              :class="{ on: selected.includes(row.v.varName), off: !row.numeric }"
              @click="toggleVar(row.v)"
            >
              <span class="dot" :style="{ background: selected.includes(row.v.varName) ? colorOf[row.v.varName] : 'transparent' }"></span>
              <span class="name">{{ row.v.varName }}</span>
              <span class="badge badge-muted">{{ row.v.dataType }}</span>
            </button>
          </div>

          <div class="th-head">
            <TrendingUp :size="15" class="ic-th" />
            <span class="th-title">阈值线</span>
            <span class="th-sub">虚线标定上下限</span>
            <button class="icon-btn" title="添加阈值线" @click="showThresholdForm = !showThresholdForm"><Plus :size="14" /></button>
          </div>

          <div class="th-form" v-if="showThresholdForm">
            <input class="input" v-model="thresholdDraft.name" placeholder="名称" />
            <input class="input" type="number" v-model.number="thresholdDraft.value" placeholder="数值" />
            <button class="btn btn-primary" @click="addThreshold">添加</button>
          </div>

          <div class="th-list">
            <div v-if="!thresholds.length" class="list-empty">未设置阈值线</div>
            <div v-for="t in thresholds" :key="t.id" class="th-row">
              <span class="sw" :style="{ background: t.color }"></span>
              <span class="name">{{ t.name }}</span>
              <span class="val">{{ t.value }}</span>
              <button class="icon-btn danger" title="删除" @click="removeThreshold(t.id)"><Trash2 :size="13" /></button>
            </div>
          </div>
        </div>
      </aside>

      <section class="card main-card">
        <div class="panel-head">
          <TrendingUp :size="16" class="ic-trend" />
          <span>趋势曲线</span>
          <span class="panel-sub">
            <template v-if="windowRange">{{ fmtTime(windowRange.start) }} ~ {{ fmtTime(windowRange.end) }} · 粒度 {{ fmtBucket(effectiveBucket) }}</template>
            <template v-else>未选择时间范围</template>
            <template v-if="loading"> · 加载中…</template>
          </span>
        </div>

        <div class="main-body">
          <div class="chart-wrap">
            <VChart v-if="selected.length && totalPoints" class="chart" :option="chartOption" autoresize />
            <div v-else class="chart-empty">
              <Activity :size="26" />
              <p>{{ selected.length ? "所选区间内没有数据" : "从左侧勾选变量以生成趋势曲线" }}</p>
              <span>支持多变量同图叠加、游标读数、区间统计与 CSV 导出</span>
            </div>
          </div>

          <div class="foot">
            <div class="readout">
              <div class="readout-head">
                <span class="t">游标读数</span>
                <span class="time">{{ readout.time || "悬停图表以读取数值" }}</span>
              </div>
              <div class="readout-body">
                <div v-if="!readout.items.length" class="list-empty">—</div>
                <div v-for="it in readout.items" :key="it.varName" class="ro-item">
                  <span class="dot" :style="{ background: it.color }"></span>
                  <span class="name">{{ it.varName }}</span>
                  <span class="val" :style="{ color: it.color }">{{ it.text }}</span>
                  <span class="ex" v-if="it.extra">{{ it.extra }}</span>
                </div>
              </div>
            </div>

            <div class="stats-tbl" v-if="statRows.length">
              <table>
                <thead>
                  <tr>
                    <th>变量</th>
                    <th>最小</th>
                    <th>最大</th>
                    <th>平均</th>
                    <th>最新</th>
                    <th>变化</th>
                    <th>样本</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="r in statRows" :key="r.varName">
                    <td class="vname"><span class="dot" :style="{ background: r.color }"></span>{{ r.varName }}</td>
                    <td>{{ fmtNum(r.min, 3) }}</td>
                    <td>{{ fmtNum(r.max, 3) }}</td>
                    <td>{{ fmtNum(r.avg, 3) }}</td>
                    <td>{{ fmtNum(r.latest, 3) }}</td>
                    <td :class="r.change === null ? '' : r.change > 0 ? 'up' : r.change < 0 ? 'down' : ''">{{ fmtNum(r.change, 3) }}</td>
                    <td>{{ r.count }}{{ r.aggregated ? " *" : "" }}</td>
                  </tr>
                </tbody>
              </table>
              <p class="tbl-tip">区间统计基于当前加载数据；带 * 表示为按桶聚合后的样本（MIN/MAX 取桶极值，AVG 为加权均值）</p>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
  min-height: 0;
}

/* ==================== 顶部状态栏 ==================== */
.head.card {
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
}
.stat .num {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--text);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.stat .num-sub {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
}

/* ==================== 筛选栏 ==================== */
.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.filters.custom {
  align-items: flex-end;
  border-top: 1px solid var(--border);
  padding-top: 12px;
}
.sel-dev {
  min-width: 180px;
}
.sel-sm {
  width: 124px;
}
.num-in {
  width: 96px;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.field-lbl {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-2);
}
.hint {
  font-size: 12px;
  color: var(--danger);
}
.switch {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  font-size: 12.5px;
  color: var(--text-2);
  cursor: pointer;
  user-select: none;
}
.switch input {
  accent-color: var(--primary);
  cursor: pointer;
}

/* ==================== 主体 ==================== */
.body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 14px;
}
.side {
  flex: 0 0 272px;
  width: 272px;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.side-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
}

/* 卡片头部：与监控看板/告警中心统一 */
.panel-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--border);
  font-weight: 600;
  font-size: 14px;
  color: var(--text);
  background: var(--surface-2);
  flex-shrink: 0;
}
.panel-head .ic-var {
  color: var(--accent);
}
.panel-head .ic-trend {
  color: var(--primary);
}
.panel-sub {
  margin-left: auto;
  min-width: 0;
  font-size: 12px;
  font-weight: 500;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.var-search {
  display: flex;
  width: 100%;
}
.var-search :deep(input) {
  flex: 1;
  width: auto !important;
  min-width: 0;
}

.icon-btn {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.15s;
}
.icon-btn:hover {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
}
.icon-btn.danger:hover {
  border-color: var(--danger);
  color: var(--danger);
  background: var(--danger-soft);
}

.var-list {
  flex: 1;
  min-height: 90px;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 4px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}
.var-row {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 6px 8px;
  border: 1px solid transparent;
  background: transparent;
  border-radius: var(--radius-sm);
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s;
}
.var-row:hover {
  background: var(--surface-3);
}
.var-row.on {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 35%, transparent);
}
.var-row.off {
  opacity: 0.42;
  cursor: not-allowed;
}
.var-row .name {
  flex: 1;
  min-width: 0;
  font-family: var(--mono);
  font-size: 12px;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.var-row .badge {
  flex-shrink: 0;
  font-family: var(--mono);
  font-size: 10px;
}

.dot {
  flex: 0 0 auto;
  width: 8px;
  height: 8px;
  border-radius: 2px;
  border: 1px solid var(--border-strong);
}
.sw {
  flex: 0 0 auto;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.th-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-top: 10px;
  border-top: 1px solid var(--border);
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text);
}
.th-head .ic-th {
  color: var(--text-2);
}
.th-head .th-sub {
  font-size: 11px;
  font-weight: 400;
  color: var(--text-muted);
}
.th-head .icon-btn {
  margin-left: auto;
}

.th-form {
  display: flex;
  align-items: center;
  gap: 6px;
}
.th-form .input {
  flex: 1;
  min-width: 0;
}
.th-form .btn {
  flex-shrink: 0;
  padding: 0 10px;
}
.th-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: 132px;
  overflow: auto;
  padding: 4px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}
.th-row {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 4px 6px;
  border-radius: var(--radius-sm);
  font-size: 12px;
  color: var(--text);
}
.th-row:hover {
  background: var(--surface-3);
}
.th-row .name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.th-row .val {
  font-family: var(--mono);
  color: var(--text-2);
}

.list-empty {
  padding: 10px 6px;
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
}

/* ==================== 图表 ==================== */
.main-card {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.main-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
}
.chart-wrap {
  position: relative;
  flex: 1;
  min-height: 320px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  overflow: hidden;
}
.chart {
  width: 100%;
  height: 100%;
}
.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 20px;
  text-align: center;
  color: var(--text-muted);
}
.chart-empty p {
  margin: 0;
  font-size: 13px;
  color: var(--text-2);
}
.chart-empty span {
  font-size: 12px;
}

.foot {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}
.readout {
  flex: 0 0 288px;
  width: 288px;
  max-height: 208px;
  overflow: auto;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}
.readout-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 5px;
}
.readout-head .t {
  font-size: 12px;
  font-weight: 600;
  color: var(--text);
}
.readout-head .time {
  font-family: var(--mono);
  font-size: 11px;
  color: var(--text-muted);
}
.ro-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
  padding: 2px 0;
  font-size: 12px;
}
.ro-item .name {
  flex: 1;
  min-width: 0;
  font-family: var(--mono);
  color: var(--text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ro-item .val {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.ro-item .ex {
  flex: 1 0 100%;
  padding-left: 15px;
  font-size: 11px;
  color: var(--text-muted);
}

.stats-tbl {
  flex: 1;
  min-width: 0;
  max-height: 208px;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}
.stats-tbl table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.stats-tbl th {
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 8px 10px;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
  text-align: right;
  white-space: nowrap;
}
.stats-tbl td {
  padding: 7px 10px;
  border-bottom: 1px solid var(--border);
  text-align: right;
  color: var(--text);
  font-variant-numeric: tabular-nums;
}
.stats-tbl th:first-child,
.stats-tbl td:first-child {
  text-align: left;
}
.stats-tbl tbody tr:last-child td {
  border-bottom: 0;
}
.stats-tbl tbody tr:hover td {
  background: var(--surface-3);
}
.stats-tbl .vname {
  font-family: var(--mono);
  white-space: nowrap;
}
.stats-tbl .vname .dot {
  display: inline-block;
  margin-right: 7px;
  vertical-align: middle;
}
.stats-tbl .up {
  color: var(--danger);
}
.stats-tbl .down {
  color: var(--success);
}
.tbl-tip {
  margin: 6px 10px 8px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--text-muted);
  text-align: left;
}

@media (max-width: 1180px) {
  .body {
    flex-direction: column;
  }
  .side {
    flex: 0 0 auto;
    width: auto;
    max-height: 320px;
  }
  .foot {
    flex-direction: column;
  }
  .readout {
    flex: 1 1 auto;
    width: auto;
    max-height: 160px;
  }
}
</style>
