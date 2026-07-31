<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import { useCountUp } from "@/composables/useCountUp";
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
  ArrowDownToLine,
  ArrowUpFromLine,
  Layers,
  Plug,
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

// ===== KPI 数字滚动动画 =====
const animActiveTasks = useCountUp(() => kpis.value.activeTasks);
const animSuccessRate = useCountUp(() => {
  const v = kpis.value.successRate;
  return v === "--" ? 0 : Number(v);
});
const animAgvBusy = useCountUp(() => kpis.value.agvBusy);
const animAgvRate = useCountUp(() => kpis.value.agvRate);
const animUsageRate = useCountUp(() => kpis.value.usageRate);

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

const zoneStats = computed(() => {
  const STATES = ["FREE", "HAS_RACK", "HAS_RACK_GOODS", "LOCKED"] as const;
  const VALID_STATES = new Set<string>(STATES);

  // 初始化基础分区
  const map: Record<string, Record<string, number>> = {};
  for (const z of BASE_ZONES) {
    map[z] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  }

  // 接驳位按巷道聚合
  const dockAisles = new Set<string>();
  const dockMap: Record<string, Record<string, number>> = {};
  for (const p of positions.value) {
    if (p.zone in map && VALID_STATES.has(p.state)) {
      map[p.zone][p.state]++;
    } else if (p.zone === "DOCK" && VALID_STATES.has(p.state)) {
      const aisle = p.aisle || "其他";
      if (!dockMap[aisle]) {
        dockMap[aisle] = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
      }
      dockMap[aisle][p.state]++;
      dockAisles.add(aisle);
    }
  }

  const sortedDockAisles = [...dockAisles].sort();
  const dockZoneKeys = sortedDockAisles.map((a) => `DOCK:${a}`);
  const zoneOrder = [...BASE_ZONES, ...dockZoneKeys];

  for (const aisle of sortedDockAisles) {
    map[`DOCK:${aisle}`] = dockMap[aisle];
  }

  // 分区元信息（标签 + 图标 + 类型 + 常态状态）
  // defaultState 表示该分区的正常/默认状态，不计入"占用"
  // 例如：出库空架缓存区的常态就是 HAS_RACK，所以有架不算占用
  const zoneMeta: Record<
    string,
    {
      label: string;
      icon: any;
      type: "inbound" | "outbound" | "rack" | "dock";
      defaultState: "FREE" | "HAS_RACK" | "HAS_RACK_GOODS" | "LOCKED";
    }
  > = {
    INBOUND_BUFFER: { label: "入库缓存区", icon: ArrowDownToLine, type: "inbound", defaultState: "FREE" },
    OUTBOUND_BUFFER: { label: "出库缓存区", icon: ArrowUpFromLine, type: "outbound", defaultState: "FREE" },
    OUTBOUND_RACK_BUFFER: { label: "出库空架缓存区", icon: Layers, type: "rack", defaultState: "HAS_RACK" },
  };
  for (const aisle of sortedDockAisles) {
    zoneMeta[`DOCK:${aisle}`] = { label: `接驳区-${aisle}`, icon: Plug, type: "dock", defaultState: "FREE" };
  }

  const alertZones = new Set(zoneAlerts.value.map((a) => a.zone));

  return zoneOrder.map((z) => {
    const meta = zoneMeta[z];
    const counts = map[z];
    const total = counts.FREE + counts.HAS_RACK + counts.HAS_RACK_GOODS + counts.LOCKED;
    // 占用 = 总位 - 常态状态数（常态分区有架不算占）
    const defaultState = meta?.defaultState || "FREE";
    const occupied = total - (counts[defaultState] || 0);
    const usageRate = total > 0 ? Math.round((occupied / total) * 100) : 0;
    return {
      key: z,
      label: meta?.label || z,
      icon: meta?.icon || Plug,
      type: meta?.type || "dock",
      defaultState,
      counts,
      total,
      occupied,
      usageRate,
      isAlert: alertZones.has(z),
    };
  });
});

// 接驳区聚合后，从列表中移除个体卡片
const displayZones = computed(() => {
  if (!dockSummary.value) return zoneStats.value;
  return zoneStats.value.filter((z) => z.type !== "dock");
});

// ===== 接驳区聚合（≥2 个巷道时合并为一张汇总卡） =====
const dockSummary = computed(() => {
  const dockZones = zoneStats.value.filter((z) => z.type === "dock");
  if (dockZones.length < 2) return null; // 1 个或 0 个时不聚合
  const sumCounts = { FREE: 0, HAS_RACK: 0, HAS_RACK_GOODS: 0, LOCKED: 0 };
  let total = 0, occupied = 0, alerts = 0;
  for (const z of dockZones) {
    sumCounts.FREE += z.counts.FREE;
    sumCounts.HAS_RACK += z.counts.HAS_RACK;
    sumCounts.HAS_RACK_GOODS += z.counts.HAS_RACK_GOODS;
    sumCounts.LOCKED += z.counts.LOCKED;
    total += z.total;
    occupied += z.occupied;
    if (z.isAlert) alerts++;
  }
  const usageRate = total > 0 ? Math.round((occupied / total) * 100) : 0;
  return {
    counts: sumCounts,
    total,
    occupied,
    usageRate,
    isAlert: alerts > 0,
    aisles: dockZones.map((z) => ({
      key: z.key,
      label: z.label.replace("接驳区-", ""),
      total: z.total,
      occupied: z.occupied,
      usageRate: z.usageRate,
      isAlert: z.isAlert,
    })),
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
          <span class="kpi-value">{{ animActiveTasks }}</span>
          <span class="kpi-label">活跃任务</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--success-soft); color: var(--success)">
          <CheckCircle2 :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ kpis.successRate === '--' ? '--' : animSuccessRate }}%</span>
          <span class="kpi-label">任务成功率</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--warning-soft); color: var(--warning)">
          <Truck :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ animAgvBusy }}<small>/{{ kpis.agvTotal }}</small></span>
          <span class="kpi-label">AGV 利用率 {{ animAgvRate }}%</span>
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--info-soft); color: var(--info)">
          <MapPin :size="22" />
        </div>
        <div class="kpi-body">
          <span class="kpi-value">{{ animUsageRate }}%</span>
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
          <div class="zone-legend">
            <span class="zone-legend-item"><i style="background: #94a3b8"></i>空闲</span>
            <span class="zone-legend-item"><i style="background: var(--primary)"></i>空架</span>
            <span class="zone-legend-item"><i style="background: var(--success)"></i>有货</span>
            <span class="zone-legend-item"><i style="background: var(--warning)"></i>锁定</span>
          </div>
        </div>
        <div v-if="zoneAlerts.length" class="alert-banner">
          <span v-for="a in zoneAlerts" :key="a.zone" class="alert-text">{{ a.message }}</span>
        </div>
        <div class="zone-grid">
          <div
            v-for="z in displayZones"
            :key="z.key"
            class="zone-card"
            :class="[`zone-card-${z.type}`, { 'zone-card-alert': z.isAlert }]"
          >
            <div class="zone-card-head">
              <component :is="z.icon" :size="14" class="zone-card-icon" />
              <span class="zone-card-name">{{ z.label }}</span>
              <span v-if="z.isAlert" class="zone-card-alert-tag">⚠</span>
              <span
                class="zone-card-usage"
                :class="{ 'zone-card-usage-high': z.usageRate >= 80, 'zone-card-usage-warn': z.usageRate >= 50 && z.usageRate < 80 }"
                v-if="z.total > 0"
              >
                {{ z.usageRate }}%
              </span>
            </div>
            <div class="zone-card-total" v-if="z.total > 0">
              <span class="zone-card-total-value">{{ z.total }}</span>
              <span class="zone-card-total-label">总位 · 占 {{ z.occupied }}</span>
            </div>
            <div class="zone-card-total zone-card-total-empty" v-else>
              <span class="zone-card-total-value zone-card-total-empty-value">—</span>
              <span class="zone-card-total-label">暂无库位</span>
            </div>
            <div class="zone-card-bar" v-if="z.total > 0">
              <div
                v-if="z.counts.FREE > 0"
                class="zone-card-seg zone-card-seg-free"
                :style="{ flex: z.counts.FREE }"
                :title="`空闲 ${z.counts.FREE}`"
              ></div>
              <div
                v-if="z.counts.HAS_RACK > 0"
                class="zone-card-seg zone-card-seg-rack"
                :style="{ flex: z.counts.HAS_RACK }"
                :title="`空架 ${z.counts.HAS_RACK}`"
              ></div>
              <div
                v-if="z.counts.HAS_RACK_GOODS > 0"
                class="zone-card-seg zone-card-seg-goods"
                :style="{ flex: z.counts.HAS_RACK_GOODS }"
                :title="`有货 ${z.counts.HAS_RACK_GOODS}`"
              ></div>
              <div
                v-if="z.counts.LOCKED > 0"
                class="zone-card-seg zone-card-seg-locked"
                :style="{ flex: z.counts.LOCKED }"
                :title="`锁定 ${z.counts.LOCKED}`"
              ></div>
            </div>
            <div class="zone-card-bar zone-card-bar-empty" v-else>
              <div class="zone-card-bar-empty-text">—</div>
            </div>
            <div class="zone-card-chips">
              <span class="zone-chip zone-chip-free" :class="{ 'zone-chip-zero': z.counts.FREE === 0 }">
                空闲 <b>{{ z.counts.FREE }}</b>
              </span>
              <span class="zone-chip zone-chip-rack" :class="{ 'zone-chip-zero': z.counts.HAS_RACK === 0 }">
                空架 <b>{{ z.counts.HAS_RACK }}</b>
              </span>
              <span class="zone-chip zone-chip-goods" :class="{ 'zone-chip-zero': z.counts.HAS_RACK_GOODS === 0 }">
                有货 <b>{{ z.counts.HAS_RACK_GOODS }}</b>
              </span>
              <span class="zone-chip zone-chip-locked" :class="{ 'zone-chip-zero': z.counts.LOCKED === 0 }">
                锁定 <b>{{ z.counts.LOCKED }}</b>
              </span>
            </div>
          </div>

          <!-- 接驳区汇总卡（≥2 个巷道时聚合） -->
          <div
            v-if="dockSummary"
            class="zone-card zone-card-dock zone-card-aggregated"
            :class="{ 'zone-card-alert': dockSummary.isAlert }"
          >
            <div class="zone-card-head">
              <Plug :size="14" class="zone-card-icon" />
              <span class="zone-card-name">接驳区汇总</span>
              <span v-if="dockSummary.isAlert" class="zone-card-alert-tag">⚠</span>
              <span
                class="zone-card-usage"
                :class="{
                  'zone-card-usage-high': dockSummary.usageRate >= 80,
                  'zone-card-usage-warn': dockSummary.usageRate >= 50 && dockSummary.usageRate < 80
                }"
                v-if="dockSummary.total > 0"
              >
                {{ dockSummary.usageRate }}%
              </span>
            </div>
            <div class="zone-card-total" v-if="dockSummary.total > 0">
              <span class="zone-card-total-value">{{ dockSummary.total }}</span>
              <span class="zone-card-total-label">总位 · 占 {{ dockSummary.occupied }} · {{ dockSummary.aisles.length }} 个巷道</span>
            </div>
            <div class="zone-card-total zone-card-total-empty" v-else>
              <span class="zone-card-total-value zone-card-total-empty-value">—</span>
              <span class="zone-card-total-label">暂无库位</span>
            </div>
            <div class="zone-card-bar" v-if="dockSummary.total > 0">
              <div
                v-if="dockSummary.counts.FREE > 0"
                class="zone-card-seg zone-card-seg-free"
                :style="{ flex: dockSummary.counts.FREE }"
                :title="`空闲 ${dockSummary.counts.FREE}`"
              ></div>
              <div
                v-if="dockSummary.counts.HAS_RACK > 0"
                class="zone-card-seg zone-card-seg-rack"
                :style="{ flex: dockSummary.counts.HAS_RACK }"
                :title="`空架 ${dockSummary.counts.HAS_RACK}`"
              ></div>
              <div
                v-if="dockSummary.counts.HAS_RACK_GOODS > 0"
                class="zone-card-seg zone-card-seg-goods"
                :style="{ flex: dockSummary.counts.HAS_RACK_GOODS }"
                :title="`有货 ${dockSummary.counts.HAS_RACK_GOODS}`"
              ></div>
              <div
                v-if="dockSummary.counts.LOCKED > 0"
                class="zone-card-seg zone-card-seg-locked"
                :style="{ flex: dockSummary.counts.LOCKED }"
                :title="`锁定 ${dockSummary.counts.LOCKED}`"
              ></div>
            </div>
            <div class="zone-card-bar zone-card-bar-empty" v-else>
              <div class="zone-card-bar-empty-text">—</div>
            </div>
            <div class="zone-card-chips">
              <span class="zone-chip zone-chip-free" :class="{ 'zone-chip-zero': dockSummary.counts.FREE === 0 }">
                空闲 <b>{{ dockSummary.counts.FREE }}</b>
              </span>
              <span class="zone-chip zone-chip-rack" :class="{ 'zone-chip-zero': dockSummary.counts.HAS_RACK === 0 }">
                空架 <b>{{ dockSummary.counts.HAS_RACK }}</b>
              </span>
              <span class="zone-chip zone-chip-goods" :class="{ 'zone-chip-zero': dockSummary.counts.HAS_RACK_GOODS === 0 }">
                有货 <b>{{ dockSummary.counts.HAS_RACK_GOODS }}</b>
              </span>
              <span class="zone-chip zone-chip-locked" :class="{ 'zone-chip-zero': dockSummary.counts.LOCKED === 0 }">
                锁定 <b>{{ dockSummary.counts.LOCKED }}</b>
              </span>
            </div>
            <!-- 巷道细分 -->
            <div class="dock-aisles">
              <span
                v-for="a in dockSummary.aisles"
                :key="a.key"
                class="dock-aisle-chip"
                :class="{
                  'dock-aisle-chip-alert': a.isAlert,
                  'dock-aisle-chip-warn': a.usageRate >= 50 && a.usageRate < 80 && !a.isAlert,
                  'dock-aisle-chip-high': a.usageRate >= 80 && !a.isAlert,
                }"
                :title="`${a.label} · ${a.total} 总位 · ${a.occupied} 占用 · ${a.usageRate}%`"
              >
                <b>{{ a.label }}</b>
                <span class="dock-aisle-chip-num">{{ a.occupied }}/{{ a.total }}</span>
              </span>
            </div>
          </div>
        </div>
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
  position: relative;
  overflow: hidden;
}
/* 工业面板四角括号 */
.kpi-card::before {
  content: '';
  position: absolute;
  top: 6px; left: 7px;
  width: 10px; height: 10px;
  border-top: 2px solid var(--border-strong);
  border-left: 2px solid var(--border-strong);
  border-radius: 1px 0 0 0;
  opacity: 0.5;
  transition: opacity 0.2s;
}
.kpi-card::after {
  content: '';
  position: absolute;
  bottom: 6px; right: 7px;
  width: 10px; height: 10px;
  border-bottom: 2px solid var(--border-strong);
  border-right: 2px solid var(--border-strong);
  border-radius: 0 0 1px 0;
  opacity: 0.5;
  transition: opacity 0.2s;
}
.kpi-card:hover::before,
.kpi-card:hover::after {
  opacity: 0.9;
}
/* hover 扫描光 */
.kpi-card::before {
  box-shadow: 0 0 0 0 transparent;
  transition: opacity 0.2s, box-shadow 0.2s;
}
.kpi-card:hover {
  border-color: var(--border-strong);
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
  padding-left: 12px;
  border-left: 1px solid var(--border);
  position: relative;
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
  .zone-grid {
    grid-template-columns: 1fr;
  }
}

/* ===== 各区域库位状态（卡片网格） ===== */
.zone-legend {
  display: flex;
  gap: 12px;
  font-size: 11px;
  color: var(--text-muted);
}
.zone-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.zone-legend-item i {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  display: inline-block;
}

.zone-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.zone-card {
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition: all 0.18s ease;
  position: relative;
  /* 交错入场：每次数据刷新不重播，仅在首次挂载时动画 */
  animation: zone-card-in 0.45s cubic-bezier(0.22, 0.61, 0.36, 1) both;
}
.zone-card:nth-child(1) { animation-delay: 0.05s; }
.zone-card:nth-child(2) { animation-delay: 0.12s; }
.zone-card:nth-child(3) { animation-delay: 0.19s; }
.zone-card:nth-child(4) { animation-delay: 0.26s; }
.zone-card:nth-child(5) { animation-delay: 0.33s; }
.zone-card:nth-child(6) { animation-delay: 0.40s; }
.zone-card:nth-child(7) { animation-delay: 0.47s; }
.zone-card:nth-child(8) { animation-delay: 0.54s; }
@keyframes zone-card-in {
  from {
    opacity: 0;
    transform: translateY(14px) scale(0.97);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}
.zone-card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-sm);
  transform: translateY(-1px);
}
.zone-card-inbound { border-left: 3px solid var(--success); }
.zone-card-outbound { border-left: 3px solid var(--warning); }
.zone-card-rack { border-left: 3px solid var(--accent); }
.zone-card-dock { border-left: 3px solid var(--primary); }
.zone-card-alert {
  border-color: var(--danger) !important;
  background: rgba(239, 68, 68, 0.05);
}

.zone-card-head {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text);
}
.zone-card-icon {
  color: var(--text-muted);
  flex-shrink: 0;
}
.zone-card-name {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.zone-card-alert-tag {
  color: var(--danger);
  font-size: 13px;
  font-weight: 700;
  animation: alert-blink 1.2s ease-in-out infinite;
}
@keyframes alert-blink {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.4; }
}

.zone-card-usage {
  margin-left: auto;
  font-size: 11px;
  font-weight: 700;
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--surface-3);
  color: var(--text-2);
  line-height: 1.3;
}
.zone-card-usage-warn {
  background: rgba(217, 119, 6, 0.12);
  color: var(--warning);
}
.zone-card-usage-high {
  background: rgba(220, 38, 38, 0.14);
  color: var(--danger);
}

.zone-card-total {
  display: flex;
  align-items: baseline;
  gap: 6px;
}
.zone-card-total-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--text);
  line-height: 1;
}
.zone-card-total-label {
  font-size: 11px;
  color: var(--text-muted);
}
.zone-card-total-empty-value {
  font-size: 20px;
  color: var(--text-muted);
}

.zone-card-bar {
  display: flex;
  height: 8px;
  border-radius: 4px;
  overflow: hidden;
  background: var(--surface-3);
  gap: 2px;
}
.zone-card-bar-empty {
  background: var(--surface-3);
  justify-content: center;
  align-items: center;
}
.zone-card-bar-empty-text {
  font-size: 11px;
  color: var(--text-muted);
}
.zone-card-seg {
  height: 100%;
  border-radius: 2px;
  transition: flex 0.35s ease;
  min-width: 0;
}
.zone-card-seg-free { background: #94a3b8; }
.zone-card-seg-rack { background: var(--primary); }
.zone-card-seg-goods { background: var(--success); }
.zone-card-seg-locked { background: var(--warning); }

.zone-card-chips {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
}
.zone-chip {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 3px 0;
  font-size: 10px;
  color: var(--text-2);
  border-radius: 4px;
  background: var(--surface-3);
  border: 1px solid transparent;
  line-height: 1.2;
}
.zone-chip b {
  color: var(--text);
  font-weight: 700;
}
.zone-chip-free { border-color: rgba(148, 163, 184, 0.3); }
.zone-chip-rack { border-color: rgba(37, 99, 235, 0.3); }
.zone-chip-goods { border-color: rgba(34, 197, 94, 0.3); }
.zone-chip-locked { border-color: rgba(245, 158, 11, 0.3); }
.zone-chip-zero {
  opacity: 0.35;
}
.zone-chip-zero b {
  color: var(--text-muted);
}

/* ===== 接驳区汇总卡（聚合） ===== */
.zone-card-aggregated {
  /* 与其他卡同占 1 列宽，与入库缓存区并列 */
  padding: 10px 12px;
  gap: 6px;
}
.dock-aisles {
  display: flex;
  flex-wrap: wrap;
  gap: 3px;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
  margin-top: 0;
}
.dock-aisle-chip {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  font-size: 9.5px;
  border-radius: 999px;
  background: var(--surface-3);
  border: 1px solid var(--border);
  color: var(--text-2);
  line-height: 1.4;
  transition: all 0.15s ease;
}
.dock-aisle-chip b {
  color: var(--text);
  font-weight: 700;
}
.dock-aisle-chip-num {
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}
.dock-aisle-chip:hover {
  border-color: var(--border-strong);
  background: var(--surface);
}
.dock-aisle-chip-warn {
  border-color: rgba(217, 119, 6, 0.5);
  background: rgba(217, 119, 6, 0.08);
}
.dock-aisle-chip-high {
  border-color: rgba(220, 38, 38, 0.55);
  background: rgba(220, 38, 38, 0.1);
}
.dock-aisle-chip-alert {
  border-color: var(--danger);
  background: rgba(239, 68, 68, 0.15);
  animation: dock-aisle-pulse 1.4s ease-in-out infinite;
}
@keyframes dock-aisle-pulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(239, 68, 68, 0.4); }
  50% { box-shadow: 0 0 0 3px rgba(239, 68, 68, 0); }
}
</style>
