<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart, BarChart } from "echarts/charts";
import {
  TitleComponent,
  TooltipComponent,
  LegendComponent,
  GridComponent,
} from "echarts/components";
import VChart from "vue-echarts";
import {
  Activity,
  CheckCircle2,
  Truck,
  MapPin,
} from "lucide-vue-next";
import {
  getPositions,
  getTasks,
  getTaskHistory,
} from "@/api/ops";
import type {
  Position,
  TasksResponse,
  HistoryItem,
} from "@/types";

use([
  CanvasRenderer,
  LineChart,
  BarChart,
  TitleComponent,
  TooltipComponent,
  LegendComponent,
  GridComponent,
]);

function c(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

const loading = ref(true);
const lastRefresh = ref("--");

// ===== raw data =====
const positions = ref<Position[]>([]);
const tasksRes = ref<TasksResponse | null>(null);
const historyItems = ref<HistoryItem[]>([]);

// ===== KPI computed =====
const kpis = computed(() => {
  const total = positions.value.length;
  const free = positions.value.filter((p) => p.state === "FREE").length;
  const hasGoods = positions.value.filter(
    (p) => p.state === "HAS_RACK_GOODS"
  ).length;
  const locked = positions.value.filter((p) => p.state === "LOCKED").length;
  const occupied = total - free;
  const usageRate = total > 0 ? ((occupied / total) * 100).toFixed(1) : "0";

  const agvList = tasksRes.value?.agv ?? [];
  const busyAgv = agvList.filter((a) => a.busy).length;
  const agvRate =
    agvList.length > 0
      ? ((busyAgv / agvList.length) * 100).toFixed(0)
      : "0";

  const activeTasks = tasksRes.value?.tasks?.length ?? 0;

  const doneTasks = historyItems.value.filter(
    (h) => h.status === "DONE"
  ).length;
  const totalHistory = historyItems.value.length;
  const successRate =
    totalHistory > 0 ? ((doneTasks / totalHistory) * 100).toFixed(1) : "--";

  return {
    activeTasks,
    successRate,
    agvRate,
    agvBusy: busyAgv,
    agvTotal: agvList.length,
    usageRate,
    totalPositions: total,
    freePositions: free,
    hasGoodsPositions: hasGoods,
    lockedPositions: locked,
    occupiedPositions: occupied,
  };
});

function parseTime(raw: any): Date | null {
  if (!raw) return null;
  if (Array.isArray(raw)) {
    const [y, m, d, hh = 0, mm = 0, ss = 0] = raw;
    return new Date(y, m - 1, d, hh, mm, ss);
  }
  const dt = new Date(raw);
  return isNaN(dt.getTime()) ? null : dt;
}

// ===== task trend chart (by day) =====
const taskTrendOption = computed(() => {
  const dayMap: Record<
    string,
    { inbound: number; outbound: number; move: number; replenish: number; other: number }
  > = {};
  const today = new Date();
  for (let i = 6; i >= 0; i--) {
    const d = new Date(today);
    d.setDate(d.getDate() - i);
    const key = `${d.getMonth() + 1}/${d.getDate()}`;
    dayMap[key] = { inbound: 0, outbound: 0, move: 0, replenish: 0, other: 0 };
  }
  const dayKeys = Object.keys(dayMap);
  for (const h of historyItems.value) {
    const dt = parseTime(h.createTime);
    if (!dt) continue;
    const key = `${dt.getMonth() + 1}/${dt.getDate()}`;
    if (!(key in dayMap)) continue;
    const t = h.taskType || "";
    if (t.startsWith("入库") || t.includes("入库") || t.includes("回库")) dayMap[key].inbound++;
    else if (t.startsWith("出库")) dayMap[key].outbound++;
    else if (t === "移库") dayMap[key].move++;
    else if (t.includes("补")) dayMap[key].replenish++;
    else dayMap[key].other++;
  }
  return {
    tooltip: { trigger: "axis" },
    legend: { data: ["入库", "出库", "移库", "补货", "其他"], bottom: 0, textStyle: { fontSize: 11 } },
    grid: { top: 10, right: 12, bottom: 48, left: 42 },
    xAxis: { type: "category", data: dayKeys, axisLabel: { fontSize: 11 } },
    yAxis: { type: "value", minInterval: 1, axisLabel: { fontSize: 11 } },
    series: [
      { name: "入库", type: "line", smooth: true, symbolSize: 4, data: dayKeys.map((k) => dayMap[k].inbound), itemStyle: { color: c("--primary") } },
      { name: "出库", type: "line", smooth: true, symbolSize: 4, data: dayKeys.map((k) => dayMap[k].outbound), itemStyle: { color: c("--warning") } },
      { name: "移库", type: "line", smooth: true, symbolSize: 4, data: dayKeys.map((k) => dayMap[k].move), itemStyle: { color: c("--info") } },
      { name: "补货", type: "line", smooth: true, symbolSize: 4, data: dayKeys.map((k) => dayMap[k].replenish), itemStyle: { color: c("--accent") } },
      { name: "其他", type: "line", smooth: true, symbolSize: 4, data: dayKeys.map((k) => dayMap[k].other), itemStyle: { color: c("--text-muted") } },
    ],
  };
});

// ===== 各区域库位状态分布 =====
const BASE_ZONES = ["OUTBOUND_RACK_BUFFER", "OUTBOUND_BUFFER", "INBOUND_BUFFER"] as const;
const BASE_LABELS: Record<string, string> = {
  INBOUND_BUFFER: "入库缓存区",
  OUTBOUND_BUFFER: "出库缓存区",
  OUTBOUND_RACK_BUFFER: "出库空架缓存区",
};

const zoneAlerts = computed(() => {
  const alerts: { zone: string; message: string }[] = [];
  const map: Record<string, Record<string, number>> = {};
  for (const z of BASE_ZONES) {
    map[z] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  }
  for (const p of positions.value) {
    if (p.zone in map && p.state in map[p.zone]) {
      map[p.zone][p.state]++;
    }
  }
  const total = (z: string) =>
    map[z].FREE + map[z].HAS_RACK + map[z].HAS_RACK_GOODS + map[z].LOCKED;
  if (map.OUTBOUND_BUFFER.FREE === 0 && total("OUTBOUND_BUFFER") > 0) {
    alerts.push({ zone: "OUTBOUND_BUFFER", message: "出库缓存区无空闲位" });
  }
  if (map.OUTBOUND_RACK_BUFFER.HAS_RACK === 0 && total("OUTBOUND_RACK_BUFFER") > 0) {
    alerts.push({ zone: "OUTBOUND_RACK_BUFFER", message: "出库空架缓存区无空架" });
  }
  return alerts;
});

const zoneStackOption = computed(() => {
  const map: Record<string, Record<string, number>> = {};
  // Initialize base (non-DOCK) zone counters
  for (const z of BASE_ZONES) {
    map[z] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  }

  // Collect DOCK positions grouped by aisle
  const dockAisles = new Set<string>();
  const dockMap: Record<string, Record<string, number>> = {};
  const VALID_STATES = new Set(["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"]);

  for (const p of positions.value) {
    if (p.zone in map && p.state in map[p.zone]) {
      map[p.zone][p.state]++;
    } else if (p.zone === "DOCK" && VALID_STATES.has(p.state)) {
      const aisle = p.aisle || "其他";
      if (!dockMap[aisle]) dockMap[aisle] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
      dockMap[aisle][p.state]++;
      dockAisles.add(aisle);
    }
  }

  // Build sorted DOCK zone keys
  const sortedDockAisles = [...dockAisles].sort();
  const dockZoneKeys = sortedDockAisles.map((a) => `DOCK:${a}`);
  const zoneOrder = [...BASE_ZONES, ...dockZoneKeys];

  // Merge dock maps
  for (const aisle of sortedDockAisles) {
    map[`DOCK:${aisle}`] = dockMap[aisle];
  }

  // Build dynamic labels
  const zoneLabels: Record<string, string> = { ...BASE_LABELS };
  for (const aisle of sortedDockAisles) {
    zoneLabels[`DOCK:${aisle}`] = `接驳区-${aisle}`;
  }

  const STATES = ["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"] as const;
  const stateLabels = ["空闲", "空架", "有货", "锁定"];
  const stateColors = ["#94a3b8", "#3b82f6", "#22c55e", "#f59e0b"];
  const alertZones = new Set(zoneAlerts.value.map((a) => a.zone));

  const bg = c("--surface") || "#fff";
  const txt = c("--text") || "#1e293b";
  const txtMuted = c("--text-muted") || "#94a3b8";
  const danger = c("--danger") || "#ef4444";

  const zones = zoneOrder.map((z) => zoneLabels[z] || z);
  const seriesData = STATES.map((s, si) => ({
    name: stateLabels[si],
    type: "bar" as const,
    stack: "total",
    barWidth: 22,
    itemStyle: { color: stateColors[si], borderRadius: si === STATES.length - 1 ? [0, 4, 4, 0] : 0 },
    label: {
      show: true,
      position: "inside" as const,
      fontSize: 11,
      fontWeight: 600,
      color: "#fff",
      formatter: (p: any) => (p.value > 0 ? p.value : ""),
    },
    data: zoneOrder.map((z) => map[z]?.[s] ?? 0),
  }));

  return {
    tooltip: {
      trigger: "axis" as const,
      axisPointer: { type: "shadow" as const },
      backgroundColor: bg,
      borderColor: c("--border") || "#e2e8f0",
      textStyle: { color: txt, fontSize: 13 },
      formatter: (params: any[]) => {
        const zone = params[0]?.axisValue || "";
        let total = 0;
        let html = `<b>${zone}</b><br/>`;
        for (const item of params) {
          const v = item.value || 0;
          total += v;
          html += `${item.marker} ${item.seriesName}：<b>${v}</b><br/>`;
        }
        html += `<span style="color:${txtMuted}">合计：${total}</span>`;
        return html;
      },
    },
    legend: {
      data: stateLabels,
      bottom: 0,
      textStyle: { fontSize: 11, color: txtMuted },
      itemWidth: 12,
      itemHeight: 12,
      itemGap: 16,
    },
    grid: { top: 10, right: 40, bottom: 36, left: 120 },
    xAxis: {
      type: "value" as const,
      show: false,
    },
    yAxis: {
      type: "category" as const,
      data: zones,
      inverse: true,
      axisLabel: {
        fontSize: 12,
        color: txt,
        fontWeight: 500,
        formatter: (v: string) => {
          const zKey = zoneOrder.find((z) => (zoneLabels[z] || z) === v);
          return alertZones.has(zKey!) ? `{alert|⚠ ${v}}` : v;
        },
        rich: { alert: { color: danger, fontWeight: "bold", fontSize: 12 } },
      },
      axisTick: { show: false },
      axisLine: { show: false },
    },
    series: seriesData,
  };
});

// ===== 每小时吞吐率（入库 / 出库 / 移库） =====
const throughputOption = computed(() => {
  const hourBuckets: { start: Date; key: string; inbound: number; outbound: number; move: number; replenish: number }[] = [];
  const now = new Date();
  for (let i = 11; i >= 0; i--) {
    const d = new Date(now);
    d.setHours(d.getHours() - i, 0, 0, 0);
    const key = `${d.getHours().toString().padStart(2, "0")}:00`;
    hourBuckets.push({ start: d, key, inbound: 0, outbound: 0, move: 0, replenish: 0 });
  }
  const hours = hourBuckets.map((b) => b.key);

  for (const h of historyItems.value) {
    const dt = parseTime(h.createTime);
    if (!dt) continue;
    const ts = dt.getTime();
    const bucket = hourBuckets.find((b) => ts >= b.start.getTime() && ts < b.start.getTime() + 3600000);
    if (!bucket) continue;
    const t = h.taskType || "";
    if (t.startsWith("入库") || t.includes("入库") || t.includes("回库")) bucket.inbound++;
    else if (t.startsWith("出库")) bucket.outbound++;
    else if (t.startsWith("移库") || t.includes("移库")) bucket.move++;
    else if (t.includes("补")) bucket.replenish++;
  }
  return {
    tooltip: { trigger: "axis" },
    legend: { data: ["入库", "出库", "移库", "补货"], bottom: 0, textStyle: { fontSize: 11 } },
    grid: { top: 10, right: 12, bottom: 48, left: 42 },
    xAxis: { type: "category", data: hours, axisLabel: { fontSize: 11 } },
    yAxis: { type: "value", minInterval: 1, name: "单/时", nameTextStyle: { fontSize: 11 }, axisLabel: { fontSize: 11 } },
    series: [
      {
        name: "入库",
        type: "bar",
        barWidth: 8,
        barGap: "20%",
        itemStyle: { color: c("--primary"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourBuckets.find((b) => b.key === k)?.inbound ?? 0),
      },
      {
        name: "出库",
        type: "bar",
        barWidth: 8,
        itemStyle: { color: c("--warning"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourBuckets.find((b) => b.key === k)?.outbound ?? 0),
      },
      {
        name: "移库",
        type: "bar",
        barWidth: 8,
        itemStyle: { color: c("--info"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourBuckets.find((b) => b.key === k)?.move ?? 0),
      },
      {
        name: "补货",
        type: "bar",
        barWidth: 8,
        itemStyle: { color: c("--accent"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourBuckets.find((b) => b.key === k)?.replenish ?? 0),
      },
    ],
  };
});

// ===== 巷道任务量分布 =====
const aisleBarOption = computed(() => {
  const map: Record<string, number> = {};
  for (const h of historyItems.value) {
    const codes = [h.fromCode || "", h.toCode || ""];
    let aisle = "其他";
    for (const code of codes) {
      const match = code.match(/ST-(\d+)/);
      if (match) {
        aisle = "A" + match[1].padStart(2, "0");
        break;
      }
    }
    map[aisle] = (map[aisle] || 0) + 1;
  }
  const entries = Object.entries(map).sort((a, b) => a[0].localeCompare(b[0]));
  return {
    tooltip: { trigger: "axis" },
    grid: { top: 10, right: 12, bottom: 24, left: 42 },
    xAxis: {
      type: "category",
      data: entries.map((e) => e[0]),
      axisLabel: { fontSize: 11 },
    },
    yAxis: { type: "value", minInterval: 1, axisLabel: { fontSize: 11 } },
    series: [
      {
        type: "bar",
        barWidth: 28,
        data: entries.map((e, i) => ({
          value: e[1],
          itemStyle: {
            color: [c("--primary"), c("--accent"), c("--info"), c("--warning"), c("--success"), c("--danger"), "#ec4899"][i % 7],
            borderRadius: [4, 4, 0, 0],
          },
        })),
      },
    ],
  };
});

// ===== fetch all =====
async function fetchAll() {
  loading.value = true;
  try {
    const [pos, tasks, hist] = await Promise.allSettled([
      getPositions(),
      getTasks(),
      getTaskHistory({ limit: 500 }),
    ]);
    if (pos.status === "fulfilled") positions.value = pos.value;
    if (tasks.status === "fulfilled") tasksRes.value = tasks.value;
    if (hist.status === "fulfilled") historyItems.value = hist.value.history ?? [];
  } finally {
    loading.value = false;
    lastRefresh.value = new Date().toLocaleTimeString();
  }
}

let pollTimer: ReturnType<typeof setInterval>;
onMounted(() => {
  fetchAll();
  pollTimer = setInterval(fetchAll, 5000);
});
onUnmounted(() => {
  clearInterval(pollTimer);
});
</script>

<template>
  <div class="dashboard">
    <!-- KPI row -->
    <div class="kpi-row">
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--primary-soft); color: var(--primary)">
          <Activity :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ kpis.activeTasks }}</span>
          <span class="kpi-label">活跃任务</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--success-soft); color: var(--success)">
          <CheckCircle2 :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ kpis.successRate }}%</span>
          <span class="kpi-label">任务成功率</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--warning-soft); color: var(--warning)">
          <Truck :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ kpis.agvBusy }}<small>/{{ kpis.agvTotal }}</small></span>
          <span class="kpi-label">AGV 利用率 {{ kpis.agvRate }}%</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--info-soft); color: var(--info)">
          <MapPin :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ kpis.usageRate }}%</span>
          <span class="kpi-label">库位使用率 ({{ kpis.occupiedPositions }}/{{ kpis.totalPositions }})</span>
        </div>
      </div>
    </div>

    <!-- Row 2: trend + task type pie -->
    <div class="chart-row two">
      <div class="chart-card">
        <div class="chart-title">任务趋势（近 7 天）</div>
        <v-chart :option="taskTrendOption" :autoresize="true" style="height: 260px" />
      </div>
      <div class="chart-card" :class="{ 'chart-card-alert': zoneAlerts.length }">
        <div class="chart-title-row">
          <div class="chart-title">各区域库位状态</div>
        </div>
        <div v-if="zoneAlerts.length" class="alert-banner">
          <span v-for="a in zoneAlerts" :key="a.zone" class="alert-text">{{ a.message }}</span>
        </div>
        <v-chart :option="zoneStackOption" :autoresize="true" style="height: 260px" />
      </div>
    </div>

    <!-- Row 3: throughput + aisle task -->
    <div class="chart-row two">
      <div class="chart-card">
        <div class="chart-title">每小时吞吐率（近 12h）</div>
        <v-chart :option="throughputOption" :autoresize="true" style="height: 260px" />
      </div>
      <div class="chart-card">
        <div class="chart-title">各巷道任务量</div>
        <v-chart :option="aisleBarOption" :autoresize="true" style="height: 260px" />
      </div>
    </div>


    <!-- loading overlay -->
    <div v-if="loading && !positions.length" class="loading-overlay">
      <div class="spinner" />
      <span>加载看板数据...</span>
    </div>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* KPI row */
.kpi-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.kpi-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
}
.kpi-icon {
  width: 46px;
  height: 46px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}
.kpi-body {
  display: flex;
  flex-direction: column;
}
.kpi-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--text);
}
.kpi-value small {
  font-size: 15px;
  font-weight: 400;
  color: var(--text-muted);
}
.kpi-label {
  font-size: 12px;
  color: var(--text-muted);
  margin-top: 2px;
}

/* chart rows */
.chart-row {
  display: grid;
  gap: 14px;
}
.chart-row.two {
  grid-template-columns: 1fr 1fr;
}
.chart-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
  padding: 18px;
  position: relative;
}
.chart-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text);
  margin-bottom: 12px;
}
.chart-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.chart-card-alert {
  border-color: var(--danger, #ef4444) !important;
  background: rgba(239, 68, 68, 0.04);
  box-shadow: 0 0 14px rgba(239, 68, 68, 0.35), var(--shadow-sm);
  animation: alert-pulse 1.4s ease-in-out infinite;
}
@keyframes alert-pulse {
  0%, 100% {
    box-shadow: 0 0 14px rgba(239, 68, 68, 0.35), var(--shadow-sm);
    background: rgba(239, 68, 68, 0.03);
  }
  50% {
    box-shadow: 0 0 28px rgba(239, 68, 68, 0.65), var(--shadow-sm);
    background: rgba(239, 68, 68, 0.08);
  }
}
.alert-banner {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
  padding: 8px 12px;
  background: rgba(239, 68, 68, 0.12);
  border-left: 3px solid var(--danger, #ef4444);
  border-radius: 6px;
}
.alert-text {
  font-size: 12px;
  font-weight: 600;
  color: var(--danger, #ef4444);
}

/* loading */
.loading-overlay {
  position: absolute;
  inset: 0;
  background: var(--surface);
  opacity: 0.9;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  font-size: 14px;
  color: var(--text-muted);
  z-index: 10;
  border-radius: var(--radius);
}
.spinner {
  width: 28px;
  height: 28px;
  border: 3px solid var(--border);
  border-top-color: var(--primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 960px) {
  .kpi-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .chart-row.two {
    grid-template-columns: 1fr;
  }
}
</style>
