<script setup lang="ts">
import { ref, computed, reactive, onMounted, onUnmounted } from "vue";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart, PieChart, BarChart } from "echarts/charts";
import { GridComponent, TooltipComponent, LegendComponent, GraphicComponent } from "echarts/components";
import VChart from "vue-echarts";
import { Activity, BellRing, TrendingUp, Waves } from "lucide-vue-next";
import { getTasks, getTaskHistory, getOrderPool } from "@/api/ops";
import { getAlarmList } from "@/api/plc";
import { getWsClient } from "@/services/websocket";
import { ALARM_LEVEL_META, ALARM_STATUS_META } from "@/types/plc";
import type { PlcAlarm } from "@/types/plc";
import type { OrderPoolSnapshot } from "@/types";

use([CanvasRenderer, LineChart, PieChart, BarChart, GridComponent, TooltipComponent, LegendComponent, GraphicComponent]);

// ===== 常量 =====
const STEP_STATUS_TEXT: Record<string, string> = {
  PENDING: "待执行",
  EXECUTING: "执行中",
  DONE: "已完成",
  FAILED: "失败",
  CANCELLED: "已取消",
};
const TASK_TYPE_TEXT: Record<string, string> = {
  INBOUND: "入库",
  OUTBOUND: "出库",
  MOVE: "移库",
  REPLENISH: "补空架",
};
// 实时状态饼图只统计在途步骤（已完成不计入）
const STATUS_ORDER = ["PENDING", "EXECUTING", "FAILED", "CANCELLED"];
const TYPE_ORDER = ["INBOUND", "OUTBOUND", "MOVE", "REPLENISH"];

/**
 * 任务类型归一化。
 * 后端 taskType 存的是中文标签（"入库"、"余料回库(纯潜伏)"、"入库(含腾位)"、"出库(含补空架)"…），
 * 统一归入 入库/出库/移库/补空架 四类，余料回库按入库统计。
 */
function normalizeType(raw: any): string {
  const t = String(raw ?? "");
  if (t.includes("余料回库") || t.includes("入库")) return TASK_TYPE_TEXT.INBOUND;
  if (t.includes("出库")) return TASK_TYPE_TEXT.OUTBOUND;
  if (t.includes("移库")) return TASK_TYPE_TEXT.MOVE;
  if (t.includes("补空架")) return TASK_TYPE_TEXT.REPLENISH;
  return t || "其他";
}

// ===== 主题色解析（echarts canvas 渲染不支持 CSS 变量，需解析为实际色值） =====
const colors = reactive<Record<string, string>>({
  primary: "#2563eb",
  accent: "#06b6d4",
  danger: "#ef4444",
  warning: "#f59e0b",
  success: "#10b981",
  info: "#3b82f6",
  text: "#0f172a",
  text2: "#64748b",
  muted: "#94a3b8",
  border: "rgba(148,163,184,0.15)",
  surface: "#ffffff",
});
function cssVar(name: string, fallback = ""): string {
  try {
    const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
    return v || fallback;
  } catch {
    return fallback;
  }
}
function resolveColors() {
  const map: Record<string, string> = {
    primary: "--primary",
    accent: "--accent",
    danger: "--danger",
    warning: "--warning",
    success: "--success",
    info: "--info",
    text: "--text",
    text2: "--text-2",
    muted: "--text-muted",
    border: "--border",
    surface: "--surface",
  };
  for (const k in map) {
    const v = cssVar(map[k]);
    if (v) colors[k] = v;
  }
}
function levelColor(lvl: string): string {
  const meta = ALARM_LEVEL_META[lvl] ?? ALARM_LEVEL_META.INFO;
  // meta.color 形如 "var(--danger)"，需提取变量名再解析为实际色值（canvas 渲染不支持 CSS 变量）
  const m = /var\(\s*(--[^)]+)\s*\)/.exec(meta.color);
  return m ? cssVar(m[1], "#94a3b8") : meta.color;
}

// ===== 状态 =====
const executingTaskCount = ref(0);
const taskDist = ref<Record<string, number>>({ PENDING: 0, EXECUTING: 0, DONE: 0, FAILED: 0, CANCELLED: 0 });
const trendBuckets = ref<{ time: string; values: Record<string, number> }[]>([]);
const alarms = ref<PlcAlarm[]>([]);
const pool = ref<OrderPoolSnapshot | null>(null);

// ===== 工具函数 =====
const pad = (n: number) => String(n).padStart(2, "0");
function parseDate(v: any): Date | null {
  if (v == null) return null;
  if (Array.isArray(v)) {
    if (v.length < 3) return null;
    const d = new Date(v[0], (v[1] ?? 1) - 1, v[2] ?? 1, v[3] ?? 0, v[4] ?? 0, v[5] ?? 0);
    return Number.isNaN(d.getTime()) ? null : d;
  }
  const d = new Date(String(v).replace(" ", "T"));
  return Number.isNaN(d.getTime()) ? null : d;
}

// ===== 数据加载 =====
async function loadTasks() {
  try {
    const r = await getTasks();
    const tasks = r?.tasks ?? [];
    // 执行中任务数 = 至少有一个 EXECUTING 步骤的任务（与任务监控页 hasExecuting 口径一致）
    const cnt: Record<string, number> = { PENDING: 0, EXECUTING: 0, FAILED: 0, CANCELLED: 0 };
    let executing = 0;
    for (const t of tasks) {
      let hasExecuting = false;
      for (const s of t?.steps ?? []) {
        const st = String(s?.status ?? "").toUpperCase();
        if (st === "EXECUTING") hasExecuting = true;
        if (st === "DONE") continue; // 已完成步骤不计入实时状态
        if (st in cnt) cnt[st] += 1;
      }
      if (hasExecuting) executing += 1;
    }
    executingTaskCount.value = executing;
    taskDist.value = cnt;
  } catch {
    /* 忽略 */
  }
}

async function loadTrend() {
  try {
    const r = await getTaskHistory({ limit: 2000, includeRunning: true });
    const hist = r?.history ?? [];
    // 固定最近 24 个整点小时窗口（0 值也占位）。
    // 不用"最近 24 个有数据的桶"，否则任务稀疏时窗口会漂到昨天甚至更早。
    const now = new Date();
    const buckets = new Map<string, Record<string, number>>();
    for (let i = 23; i >= 0; i--) {
      const d = new Date(now.getFullYear(), now.getMonth(), now.getDate(), now.getHours() - i, 0, 0, 0);
      const key = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:00`;
      buckets.set(key, {});
    }
    for (const item of hist) {
      const d = parseDate(item?.createTime);
      if (!d) continue;
      const key = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:00`;
      const bucket = buckets.get(key);
      if (!bucket) continue; // 窗口外的历史数据不展示
      const type = normalizeType(item.taskType);
      bucket[type] = (bucket[type] ?? 0) + 1;
    }
    trendBuckets.value = [...buckets.entries()].map(([time, values]) => ({ time, values }));
  } catch {
    /* 忽略 */
  }
}

async function loadAlarms() {
  try {
    const r = await getAlarmList({ size: 50, alarmStatus: "ACTIVE" });
    alarms.value = r?.records ?? [];
  } catch {
    /* 忽略 */
  }
}

async function loadPool() {
  try {
    pool.value = await getOrderPool();
  } catch {
    /* 忽略 */
  }
}

async function refreshAll() {
  loadTasks();
  loadTrend();
  loadAlarms();
  loadPool();
}

// ===== WebSocket + 降级轮询 =====
let wsUnsub: (() => void) | null = null;
let alarmTimer: number | null = null;
let trendTimer: number | null = null;

/** WS 事件驱动：任务/蓄单池有变化时立即刷新 */
const wsClient = getWsClient();
function handleWsPush(msg: any) {
  if (!msg.topic || !msg.data) return;
  if (msg.topic === "ops:tasks") loadTasks();
  else if (msg.topic === "ops:pool") loadPool();
}

function startWs() {
  wsClient.subscribe("ops:tasks");
  wsClient.subscribe("ops:pool");
  wsUnsub = wsClient.on("push", handleWsPush);
}

function stopWs() {
  wsClient.unsubscribe("ops:tasks");
  wsClient.unsubscribe("ops:pool");
  wsUnsub?.();
  wsUnsub = null;
}

// 告警/趋势仍用低频轮询（无对应 WS 事件源）
function startFallbackPolling() {
  alarmTimer = window.setInterval(loadAlarms, 15000);
  trendTimer = window.setInterval(loadTrend, 15000);
}
function stopFallbackPolling() {
  if (alarmTimer) { window.clearInterval(alarmTimer); alarmTimer = null; }
  if (trendTimer) { window.clearInterval(trendTimer); trendTimer = null; }
}
function onVisibility() {
  if (document.hidden) { stopFallbackPolling(); }
  else { refreshAll(); startFallbackPolling(); }
}

function onThemeChange() {
  resolveColors();
}

onMounted(() => {
  resolveColors();
  refreshAll();
  startWs();
  startFallbackPolling();
  document.addEventListener("visibilitychange", onVisibility);
  window.addEventListener("wcs-theme-changed", onThemeChange);
});
onUnmounted(() => {
  stopWs();
  stopFallbackPolling();
  document.removeEventListener("visibilitychange", onVisibility);
  window.removeEventListener("wcs-theme-changed", onThemeChange);
});

// ===== 图表配置 =====
const trendOption = computed(() => {
  const types = TYPE_ORDER.map((t) => TASK_TYPE_TEXT[t]);
  const times = trendBuckets.value.map((b) => b.time.slice(11));
  return {
    tooltip: {
      trigger: "axis",
      backgroundColor: colors.surface,
      borderColor: colors.border,
      textStyle: { color: colors.text, fontSize: 12 },
    },
    legend: {
      bottom: 0,
      icon: "roundRect",
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: colors.text2 },
    },
    grid: { left: 40, right: 16, top: 29, bottom: 45 },
    xAxis: {
      type: "category",
      data: times,
      boundaryGap: false,
      axisLine: { lineStyle: { color: colors.border } },
      axisLabel: { color: colors.muted, fontSize: 11 },
    },
    yAxis: {
      type: "value",
      minInterval: 1,
      splitLine: { lineStyle: { color: colors.border } },
      axisLabel: { color: colors.muted, fontSize: 11 },
    },
    color: [colors.primary, colors.warning, colors.success, colors.accent],
    series: types.map((name, idx) => {
      const lineColor = [colors.primary, colors.warning, colors.success, colors.accent][idx];
      return {
        name,
        type: "line",
        smooth: 0.4,
        symbol: "circle",
        symbolSize: 6,
        lineStyle: { width: 3 },
        itemStyle: { borderWidth: 2, borderColor: colors.surface },
        emphasis: { focus: "series", scale: true, itemStyle: { borderWidth: 3 } },
        areaStyle: {
          opacity: 0.22,
          color: {
            type: "linear",
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: lineColor },
              { offset: 1, color: "rgba(255,255,255,0)" },
            ],
          },
        },
        data: trendBuckets.value.map((b) => b.values[name] ?? 0),
      };
    }),
  };
});

const taskDistOption = computed(() => {
  const items: any[] = STATUS_ORDER.map((k) => ({
    name: STEP_STATUS_TEXT[k],
    value: taskDist.value[k] ?? 0,
  })).filter((i) => i.value > 0);
  if (!items.length) {
    items.push({
      name: "暂无数据",
      value: 1,
      itemStyle: { color: "rgba(148,163,184,0.12)" },
      tooltip: { show: false },
    });
  }
  return {
    tooltip: {
      trigger: "item",
      backgroundColor: colors.surface,
      borderColor: colors.border,
      textStyle: { color: colors.text, fontSize: 12 },
    },
    legend: {
      bottom: 0,
      icon: "circle",
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: colors.text2 },
    },
    series: [
      {
        type: "pie",
        radius: ["50%", "72%"],
        center: ["50%", "42%"],
        itemStyle: { borderRadius: 6, borderColor: colors.surface, borderWidth: 2 },
        label: { show: false },
        data: items,
      },
    ],
    color: [colors.warning, colors.primary, colors.danger, colors.muted],
    graphic: [
      {
        type: "text",
        left: "center",
        top: "32%",
        style: { text: String(executingTaskCount.value), textAlign: "center", fill: colors.text, fontSize: 26, fontWeight: 700 },
      },
      {
        type: "text",
        left: "center",
        top: "47%",
        style: { text: "执行中任务", textAlign: "center", fill: colors.muted, fontSize: 12 },
      },
    ],
  };
});

const alarmLevelOption = computed(() => {
  const levels = ["CRITICAL", "MAJOR", "MINOR", "INFO"];
  const rows = levels.map((l) => ({
    label: ALARM_LEVEL_META[l].label,
    count: alarms.value.filter((a) => String(a.alarmLevel ?? "").toUpperCase() === l).length,
    color: levelColor(l),
  }));
  return {
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "shadow" },
      backgroundColor: colors.surface,
      borderColor: colors.border,
      textStyle: { color: colors.text, fontSize: 12 },
    },
    grid: { left: 8, right: 28, top: 8, bottom: 8, containLabel: true },
    xAxis: {
      type: "value",
      minInterval: 1,
      splitLine: { lineStyle: { color: colors.border } },
      axisLabel: { color: colors.muted, fontSize: 11 },
    },
    yAxis: {
      type: "category",
      data: rows.map((r) => r.label),
      inverse: true,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: colors.text2, fontSize: 12 },
    },
    series: [
      {
        type: "bar",
        barWidth: 14,
        data: rows.map((r) => ({ value: r.count, itemStyle: { color: r.color, borderRadius: 4 } })),
        label: { show: true, position: "right", color: colors.text2, fontSize: 12 },
      },
    ],
  };
});

const poolOption = computed(() => {
  const aisles = (pool.value?.aisles ?? [])
    .slice()
    .sort((a, b) => b.count - a.count)
    .slice(0, 12);
  return {
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "shadow" },
      backgroundColor: colors.surface,
      borderColor: colors.border,
      textStyle: { color: colors.text, fontSize: 12 },
    },
    grid: { left: 8, right: 32, top: 8, bottom: 8, containLabel: true },
    xAxis: {
      type: "value",
      minInterval: 1,
      splitLine: { lineStyle: { color: colors.border } },
      axisLabel: { color: colors.muted, fontSize: 11 },
    },
    yAxis: {
      type: "category",
      data: aisles.map((a) => a.aisle).reverse(),
      inverse: true,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: colors.text2, fontSize: 12 },
    },
    series: [
      {
        type: "bar",
        barWidth: 12,
        data: aisles.map((a) => a.count).reverse(),
        itemStyle: {
          color: {
            type: "linear",
            x: 0,
            y: 0,
            x2: 1,
            y2: 0,
            colorStops: [
              { offset: 0, color: colors.primary },
              { offset: 1, color: colors.accent },
            ],
          },
          borderRadius: [0, 4, 4, 0],
        },
        label: { show: true, position: "right", color: colors.text2, fontSize: 12 },
      },
    ],
  };
});

// ===== 展示辅助 =====
function fmtTime(v: any): string {
  const d = parseDate(v);
  if (!d) return "";
  return `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
</script>

<template>
  <div class="home-page">
    <!-- 主图表区 -->
    <section class="charts-main">
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title"><TrendingUp :size="15" class="ic" /> 任务吞吐趋势</span>
          <span class="panel-sub">近 24 小时 · 按任务创建量</span>
        </div>
        <div class="panel-body">
          <v-chart class="chart" :option="trendOption" autoresize />
        </div>
      </div>
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title"><Activity :size="15" class="ic" /> 任务实时状态</span>
          <span class="panel-sub">在途任务步骤分布</span>
        </div>
        <div class="panel-body">
          <v-chart class="chart" :option="taskDistOption" autoresize />
        </div>
      </div>
    </section>

    <!-- 辅助区 -->
    <section class="charts-sub">
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title"><BellRing :size="15" class="ic" /> 设备告警分布</span>
          <span class="panel-sub">活动告警 {{ alarms.length }} 条</span>
        </div>
        <div class="panel-body split">
          <v-chart class="chart chart-half" :option="alarmLevelOption" autoresize />
          <div class="alarm-list">
            <div v-for="a in alarms.slice(0, 5)" :key="a.id" class="alarm-item">
              <i class="alarm-dot" :style="{ background: levelColor(a.alarmLevel) }" />
              <div class="alarm-main">
                <span class="alarm-msg">{{ a.alarmMessage || ALARM_STATUS_META[a.alarmStatus]?.label || "告警" }}</span>
                <span class="alarm-sub">{{ a.deviceCode || "—" }} · {{ fmtTime(a.createTime) }}</span>
              </div>
            </div>
            <div v-if="!alarms.length" class="alarm-empty">暂无活动告警</div>
          </div>
        </div>
      </div>
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title"><Waves :size="15" class="ic" /> 蓄单池水位</span>
          <span class="panel-sub">池内 {{ pool?.currentSize ?? 0 }} 单</span>
        </div>
        <div class="panel-body pool-body">
          <v-chart class="chart" :option="poolOption" autoresize />
          <div v-if="!pool || !pool.aisles?.length" class="pool-empty">
            <div class="pool-empty-ic"><Waves :size="32" :stroke-width="1.4" /></div>
            <p class="pool-empty-t">池内暂无订单</p>
            <p class="pool-empty-s">订单入池后将按巷道统计水位</p>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.home-page {
  height: 100%;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* ===== 图表面板 ===== */
.charts-main,
.charts-sub {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  flex: 1 1 0;
  min-height: 0;
}
.panel {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 14px;
  box-shadow: var(--shadow-sm);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 14px 18px;
  border-bottom: 1px solid rgba(148, 163, 184, 0.1);
}
.panel-title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-weight: 700;
  font-size: 14px;
  color: var(--text);
}
.panel-title .ic {
  color: var(--primary);
}
.panel-sub {
  font-size: 11.5px;
  color: var(--text-muted);
}
.panel-body {
  padding: 10px 12px 8px;
  flex: 1;
  min-height: 0;
}
.panel-body.split {
  display: grid;
  grid-template-columns: 1fr 1.2fr;
  gap: 8px;
  min-height: 0;
}
.chart {
  width: 100%;
  height: 100%;
}
.chart-half {
  min-width: 0;
}

/* ===== 活动告警列表 ===== */
.alarm-list {
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 4px 6px;
}
.alarm-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--surface-2);
}
.alarm-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-top: 4px;
  flex-shrink: 0;
}
.alarm-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.alarm-msg {
  font-size: 12.5px;
  color: var(--text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.alarm-sub {
  font-size: 11px;
  color: var(--text-muted);
  font-family: var(--mono);
}
.alarm-empty {
  font-size: 12.5px;
  color: var(--text-muted);
  text-align: center;
  padding: 24px 0;
}
.pool-body {
  position: relative;
}
.pool-empty {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  pointer-events: none;
}
.pool-empty-ic {
  color: var(--border);
  margin-bottom: 2px;
}
.pool-empty-t {
  font-size: 13px;
  color: var(--text-muted);
  margin: 0;
}
.pool-empty-s {
  font-size: 11px;
  color: var(--text-muted);
  opacity: 0.72;
  margin: 0;
}

/* ===== 响应式 ===== */
@media (max-width: 1000px) {
  .charts-main,
  .charts-sub {
    grid-template-columns: 1fr;
  }
  .panel-body.split {
    grid-template-columns: 1fr;
  }
}
</style>
