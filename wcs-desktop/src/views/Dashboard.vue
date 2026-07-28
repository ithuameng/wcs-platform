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
    const dt = h.createTime ? new Date(h.createTime) : null;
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
const ZONE_ORDER = ["OUTBOUND_RACK_BUFFER", "OUTBOUND_BUFFER", "INBOUND_BUFFER", "DOCK"] as const;
const ZONE_LABEL: Record<string, string> = {
  INBOUND_BUFFER: "入库缓存区",
  OUTBOUND_BUFFER: "出库缓存区",
  OUTBOUND_RACK_BUFFER: "出库空架缓存区",
  DOCK: "接驳区",
  STORAGE: "存储区",
};
const STATE_LABEL: Record<string, string> = {
  FREE: "空闲",
  HAS_RACK: "空架",
  HAS_RACK_GOODS: "有货",
  LOCKED: "锁定",
};
const stateColors: Record<string, string> = {
  FREE: "#d1d5db",
  HAS_RACK: "#93c5fd",
  HAS_RACK_GOODS: "#86efac",
  LOCKED: "#fdba74",
};

const zoneAlerts = computed(() => {
  const alerts: { zone: string; message: string }[] = [];
  const map: Record<string, Record<string, number>> = {};
  for (const z of ZONE_ORDER) {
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
  for (const z of ZONE_ORDER) {
    map[z] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  }
  for (const p of positions.value) {
    if (p.zone in map && p.state in map[p.zone]) {
      map[p.zone][p.state]++;
    }
  }
  const alertZones = new Set(zoneAlerts.value.map((a) => a.zone));
  const dangerColor = c("--danger") || "#ef4444";
  return {
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "shadow" },
      formatter: (params: any[]) => {
        const zone = ZONE_LABEL[params[0]?.name] || params[0]?.name;
        let html = `<b>${zone}</b><br/>`;
        let total = 0;
        for (const item of params) {
          total += item.value || 0;
        }
        for (const item of params) {
          html += `${item.marker} ${item.seriesName}: ${item.value}<br/>`;
        }
        html += `<hr style="margin:4px 0;border:none;border-top:1px solid ${c("--border")}"/>合计: ${total}`;
        return html;
      },
    },
    legend: {
      data: ["空闲", "空架", "有货", "锁定"],
      bottom: 0,
      textStyle: { fontSize: 11 },
    },
    grid: { top: 20, right: 12, bottom: 48, left: 42 },
    xAxis: {
      type: "category",
      data: ZONE_ORDER.map((z) => {
        const label = ZONE_LABEL[z];
        return alertZones.has(z) ? `{alert|⚠ ${label}}` : label;
      }),
      axisLabel: {
        fontSize: 10,
        rich: {
          alert: { color: dangerColor, fontWeight: "bold", fontSize: 10 },
        },
      },
    },
    yAxis: {
      type: "value",
      minInterval: 1,
      name: "库位数",
      nameTextStyle: { fontSize: 11 },
      axisLabel: { fontSize: 11 },
    },
    series: [
      {
        name: "空闲",
        type: "bar",
        barWidth: 28,
        stack: "total",
        itemStyle: { color: stateColors.FREE },
        data: ZONE_ORDER.map((z) => ({
          value: map[z].FREE,
          itemStyle: alertZones.has(z) ? { color: dangerColor } : { color: stateColors.FREE },
        })),
        markArea: {
          silent: true,
          itemStyle: { color: "rgba(239, 68, 68, 0.15)" },
          data: zoneAlerts.value.map((a) => [
            { name: a.message, xAxis: ZONE_LABEL[a.zone] },
            { xAxis: ZONE_LABEL[a.zone] },
          ]),
        },
      },
      {
        name: "空架",
        type: "bar",
        stack: "total",
        itemStyle: { color: stateColors.HAS_RACK },
        data: ZONE_ORDER.map((z) => ({
          value: map[z].HAS_RACK,
          itemStyle: alertZones.has(z) ? { color: dangerColor } : { color: stateColors.HAS_RACK },
        })),
      },
      {
        name: "有货",
        type: "bar",
        stack: "total",
        itemStyle: { color: stateColors.HAS_RACK_GOODS },
        data: ZONE_ORDER.map((z) => ({
          value: map[z].HAS_RACK_GOODS,
          itemStyle: alertZones.has(z) ? { color: dangerColor } : { color: stateColors.HAS_RACK_GOODS },
        })),
      },
      {
        name: "锁定",
        type: "bar",
        stack: "total",
        itemStyle: { color: stateColors.LOCKED },
        data: ZONE_ORDER.map((z) => ({
          value: map[z].LOCKED,
          itemStyle: alertZones.has(z) ? { color: dangerColor } : { color: stateColors.LOCKED },
        })),
      },
    ],
  };
});

// ===== 每小时吞吐率（入库 / 出库 / 移库） =====
const throughputOption = computed(() => {
  const hourMap: Record<string, { inbound: number; outbound: number; move: number }> = {};
  const now = new Date();
  // 最近 12 小时
  for (let i = 11; i >= 0; i--) {
    const d = new Date(now);
    d.setHours(d.getHours() - i, 0, 0, 0);
    const key = `${d.getHours().toString().padStart(2, "0")}:00`;
    hourMap[key] = { inbound: 0, outbound: 0, move: 0 };
  }
  const hours = Object.keys(hourMap);
  for (const h of historyItems.value) {
    const dt = h.createTime ? new Date(h.createTime) : null;
    if (!dt) continue;
    const key = `${dt.getHours().toString().padStart(2, "0")}:00`;
    if (!(key in hourMap)) continue;
    const t = h.taskType || "";
    if (t.startsWith("入库") || t.includes("入库") || t.includes("回库")) hourMap[key].inbound++;
    else if (t.startsWith("出库")) hourMap[key].outbound++;
    else if (t.startsWith("移库") || t.includes("移库")) hourMap[key].move++;
  }
  return {
    tooltip: { trigger: "axis" },
    legend: { data: ["入库", "出库", "移库"], bottom: 0, textStyle: { fontSize: 11 } },
    grid: { top: 10, right: 12, bottom: 48, left: 42 },
    xAxis: { type: "category", data: hours, axisLabel: { fontSize: 11 } },
    yAxis: { type: "value", minInterval: 1, name: "单/时", nameTextStyle: { fontSize: 11 }, axisLabel: { fontSize: 11 } },
    series: [
      {
        name: "入库",
        type: "bar",
        barWidth: 10,
        barGap: "20%",
        itemStyle: { color: c("--primary"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourMap[k].inbound),
      },
      {
        name: "出库",
        type: "bar",
        barWidth: 10,
        itemStyle: { color: c("--warning"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourMap[k].outbound),
      },
      {
        name: "移库",
        type: "bar",
        barWidth: 10,
        itemStyle: { color: c("--success"), borderRadius: [3, 3, 0, 0] },
        data: hours.map((k) => hourMap[k].move),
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
  box-shadow: 0 0 14px rgba(239, 68, 68, 0.35), var(--shadow-sm);
  animation: alert-pulse 2s ease-in-out infinite;
}
@keyframes alert-pulse {
  0%, 100% { box-shadow: 0 0 14px rgba(239, 68, 68, 0.35), var(--shadow-sm); }
  50% { box-shadow: 0 0 24px rgba(239, 68, 68, 0.55), var(--shadow-sm); }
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
