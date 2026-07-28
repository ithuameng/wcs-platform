<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart, PieChart, BarChart, GaugeChart } from "echarts/charts";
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
  getOrderPool,
} from "@/api/ops";
import type {
  Position,
  TasksResponse,
  HistoryItem,
  OrderPoolSnapshot,
} from "@/types";

use([
  CanvasRenderer,
  LineChart,
  PieChart,
  BarChart,
  GaugeChart,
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
const poolSnapshot = ref<OrderPoolSnapshot | null>(null);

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

// ===== task type pie =====
const taskTypePieOption = computed(() => {
  const map: Record<string, number> = {};
  for (const h of historyItems.value) {
    const t = h.taskType || "未知";
    map[t] = (map[t] || 0) + 1;
  }
  const colorMap: Record<string, string> = {
    "入库": c("--primary"),
    "出库": c("--warning"),
    "移库": c("--info"),
    "跨区补空架": c("--accent"),
    "入库(含腾位)": c("--primary"),
    "出库(含补空架)": c("--warning"),
    "入库(直运)": c("--primary"),
    "出库(直运)": c("--warning"),
    "余料回库": c("--success"),
    "余料回库(直运)": c("--success"),
  };
  const data = Object.entries(map)
    .map(([name, value]) => ({
      name,
      value,
      itemStyle: { color: colorMap[name] || c("--text-muted") },
    }))
    .sort((a, b) => b.value - a.value);
  return {
    tooltip: { trigger: "item", formatter: "{b}: {c} ({d}%)" },
    legend: { orient: "vertical", right: 10, top: "center", textStyle: { fontSize: 11 } },
    series: [
      {
        type: "pie",
        radius: ["42%", "68%"],
        center: ["38%", "50%"],
        avoidLabelOverlap: false,
        label: { show: false },
        emphasis: { label: { show: true, fontSize: 13, fontWeight: "bold" } },
        data,
      },
    ],
  };
});

// ===== 蓄单池状态 =====
const poolGaugeOption = computed(() => {
  const pool = poolSnapshot.value;
  const size = pool?.currentSize ?? 0;
  const max = (pool?.accumulationSeconds ?? 30);
  const remaining = pool?.remainingSeconds ?? 0;
  const counting = pool?.counting ?? false;
  const activeCount = pool?.activeChannels?.length ?? 0;
  const pct = max > 0 ? +(((max - remaining) / max) * 100).toFixed(0) : 0;
  const timerColor = counting ? (pct >= 80 ? c("--danger") : pct >= 50 ? c("--warning") : c("--primary")) : c("--text-muted");
  return {
    series: [
      {
        type: "gauge",
        startAngle: 200,
        endAngle: -20,
        min: 0,
        max: 100,
        pointer: { show: false },
        progress: {
          show: true,
          width: 16,
          roundCap: true,
          itemStyle: { color: timerColor },
        },
        axisLine: { lineStyle: { width: 16, color: [[1, c("--border")]] } },
        axisTick: { show: false },
        splitLine: { show: false },
        axisLabel: { show: false },
        detail: {
          offsetCenter: [0, "-8%"],
          fontSize: 26,
          fontWeight: "bold",
          formatter: counting ? `{value|${remaining}s}` : "{value|待命中}",
          rich: { value: { fontSize: 26, fontWeight: "bold", color: timerColor } },
        },
        title: {
          show: true,
          offsetCenter: [0, "28%"],
          fontSize: 12,
          color: c("--text-muted"),
        },
        data: [{ value: size, name: `积压 ${size} 单 · ${activeCount} 通道` }],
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
    const [pos, tasks, hist, pool] = await Promise.allSettled([
      getPositions(),
      getTasks(),
      getTaskHistory({ limit: 500 }),
      getOrderPool(),
    ]);
    if (pos.status === "fulfilled") positions.value = pos.value;
    if (tasks.status === "fulfilled") tasksRes.value = tasks.value;
    if (hist.status === "fulfilled") historyItems.value = hist.value.history ?? [];
    if (pool.status === "fulfilled") poolSnapshot.value = pool.value;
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
      <div class="chart-card">
        <div class="chart-title">任务类型分布</div>
        <v-chart :option="taskTypePieOption" :autoresize="true" style="height: 260px" />
      </div>
    </div>

    <!-- Row 3: API gauge + aisle task -->
    <div class="chart-row two">
      <div class="chart-card">
        <div class="chart-title">蓄单池实时状态</div>
        <v-chart :option="poolGaugeOption" :autoresize="true" style="height: 260px" />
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
