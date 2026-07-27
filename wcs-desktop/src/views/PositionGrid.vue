<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import {
  RefreshCw,
  Search,
  Layers3,
  Boxes,
  CircleDot,
  LayoutGrid,
} from "lucide-vue-next";
import { getPositions } from "@/api/ops";
import type { Position } from "@/types";
import { POSITION_STATE_TEXT } from "@/types";

defineProps<{ title?: string }>();

const positions = ref<Position[]>([]);
const loading = ref(false);
const usingMock = ref(false);
const search = ref("");
const layer = ref(1);
const autoRefresh = ref(true);
const selected = ref<Position | null>(null);
let timer: number | undefined;

const ZONES = [
  { code: "", label: "全部区域" },
  { code: "INBOUND_BUFFER", label: "入库缓存区" },
  { code: "OUTBOUND_BUFFER", label: "出库缓存区" },
  { code: "OUTBOUND_RACK_BUFFER", label: "出库空架缓存区" },
  { code: "DOCK", label: "接驳区" },
  { code: "STORAGE", label: "存储区" },
];
const selectedZone = ref("");

// 非存储区边框配色（存储区不动）
const ZONE_BORDER: Record<string, string> = {
  INBOUND_BUFFER: "#16a34a",
  OUTBOUND_BUFFER: "#ea580c",
  OUTBOUND_RACK_BUFFER: "#9333ea",
  DOCK: "#0891b2",
};
function zoneBorder(p: Position): string | undefined {
  if (p._empty || !p.zone || p.zone === "STORAGE") return undefined;
  return ZONE_BORDER[p.zone];
}

const stateOrder: Position["state"][] = [
  "FREE",
  "HAS_RACK",
  "HAS_RACK_GOODS",
  "LOCKED",
];

async function load() {
  loading.value = true;
  try {
    const data = await getPositions();
    positions.value = data;
    usingMock.value = false;
  } catch {
    positions.value = genMock();
    usingMock.value = true;
  } finally {
    loading.value = false;
  }
}

// ===== 派生数据 =====
const filteredPositions = computed(() => {
  const kw = search.value.trim().toUpperCase();
  return positions.value.filter((p) => {
    if (selectedZone.value && p.zone !== selectedZone.value) return false;
    // 有层号的按当前层过滤；缓存/接驳区通常没有层号，直接展示
    if (p.level != null && p.level !== layer.value) return false;
    if (
      kw &&
      !p.code.toUpperCase().includes(kw) &&
      !(p.trayCode ?? "").toUpperCase().includes(kw)
    )
      return false;
    return true;
  });
});

const layers = computed(() => {
  const s = new Set(positions.value.map((p) => p.level).filter((v) => v != null) as number[]);
  return [...s].sort((a, b) => a - b);
});

const zoneCounts = computed(() => {
  const map: Record<string, number> = {};
  for (const z of ZONES) map[z.code] = 0;
  for (const p of positions.value) {
    if (map[p.zone] != null) map[p.zone]++;
  }
  map[""] = positions.value.length;
  return map;
});

const stats = computed(() => {
  const c: Record<string, number> = { total: 0 };
  for (const s of stateOrder) c[s] = 0;
  for (const p of filteredPositions.value) {
    c.total++;
    if (c[p.state] != null) c[p.state]++;
  }
  return c;
});

const aisles = computed(() => {
  const s = new Set(
    filteredPositions.value.map((p) => p.aisle).filter(Boolean) as string[]
  );
  return [...s].sort();
});

// 每个巷道的渲染矩阵：有坐标的按排/列；无坐标的按编码顺序平铺
const aisleLayouts = computed(() => {
  const out: Record<
    string,
    {
      hasCoords: boolean;
      maxRow: number;
      maxCol: number;
      cells: Position[];
    }
  > = {};
  for (const a of aisles.value) {
    const list = filteredPositions.value.filter((p) => p.aisle === a);
    const withCoord = list.filter(
      (p) => p.row != null && p.col != null && p.row > 0 && p.col > 0
    );
    if (withCoord.length === 0) {
      out[a] = {
        hasCoords: false,
        maxRow: 1,
        maxCol: list.length,
        cells: [...list].sort((x, y) => x.code.localeCompare(y.code)),
      };
    } else {
      const maxRow = Math.max(1, ...withCoord.map((p) => p.row!));
      const maxCol = Math.max(1, ...withCoord.map((p) => p.col!));
      const map = new Map(withCoord.map((p) => [`${p.row}-${p.col}`, p]));
      const cells: Position[] = [];
      for (let r = 1; r <= maxRow; r++) {
        for (let c = 1; c <= maxCol; c++) {
          cells.push(
            map.get(`${r}-${c}`) ??
              ({ _empty: true, aisle: a, row: r, col: c } as any)
          );
        }
      }
      out[a] = { hasCoords: true, maxRow, maxCol, cells };
    }
  }
  return out;
});

function cellAt(aisle: string, idx: number): Position {
  return aisleLayouts.value[aisle]?.cells[idx] as Position;
}

function toggleAuto() {
  autoRefresh.value = !autoRefresh.value;
  if (autoRefresh.value) startTimer();
  else stopTimer();
}
function startTimer() {
  stopTimer();
  timer = window.setInterval(load, 4000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
}

onMounted(() => {
  load();
  if (autoRefresh.value) startTimer();
});
onBeforeUnmount(stopTimer);

// ===== 演示数据回退 =====
function genMock(): Position[] {
  const out: Position[] = [];

  // 巷道内混合区域（让"全部区域"视图也能看出不同功能区）
  const aisleList = ["A01", "A02", "A03", "A04", "A05", "A06"];
  const pickState = (): Position["state"] => {
    const r = Math.random();
    if (r < 0.52) return "FREE";
    if (r < 0.78) return "HAS_RACK_GOODS";
    if (r < 0.9) return "HAS_RACK";
    return "LOCKED";
  };
  function pickZone(aisle: string, col: number): { zone: Position["zone"]; zoneDesc: string } {
    // A01-A03：右侧两列为接驳区（模拟靠墙接驳位）
    if (["A01", "A02", "A03"].includes(aisle) && col >= 25) {
      return { zone: "DOCK", zoneDesc: "接驳区" };
    }
    // A04：前段入库缓存、中段出库缓存、后段出库空架缓存（模拟缓冲区并排）
    if (aisle === "A04") {
      if (col <= 8) return { zone: "INBOUND_BUFFER", zoneDesc: "入库缓存区" };
      if (col <= 16) return { zone: "OUTBOUND_BUFFER", zoneDesc: "出库缓存区" };
      if (col <= 24) return { zone: "OUTBOUND_RACK_BUFFER", zoneDesc: "出库空架缓存区" };
    }
    return { zone: "STORAGE", zoneDesc: "存储区" };
  }
  for (const a of aisleList) {
    for (let r = 1; r <= 2; r++) {
      const cols = 26 + Math.floor(Math.random() * 6);
      for (let c = 1; c <= cols; c++) {
        for (let l = 1; l <= 4; l++) {
          const st = pickState();
          const z = pickZone(a, c);
          out.push({
            code: `${a}-R${r}-C${String(c).padStart(2, "0")}-L${l}`,
            zone: z.zone,
            zoneDesc: z.zoneDesc,
            aisle: a,
            row: r,
            col: c,
            level: l,
            state: st,
            status: st,
            statusText: POSITION_STATE_TEXT[st],
            locked: st === "LOCKED",
            lockTask:
              st === "LOCKED"
                ? `T${1000 + Math.floor(Math.random() * 8999)}`
                : null,
            trayCode:
              st === "HAS_RACK_GOODS"
                ? `P${5000 + Math.floor(Math.random() * 4999)}`
                : null,
          });
        }
      }
    }
  }

  // 缓存/接驳区（无排/列/层）
  const buffers: { zone: Position["zone"]; zoneDesc: string; prefix: string; count: number }[] = [
    { zone: "INBOUND_BUFFER", zoneDesc: "入库缓存区", prefix: "IB", count: 24 },
    { zone: "OUTBOUND_BUFFER", zoneDesc: "出库缓存区", prefix: "OB", count: 24 },
    { zone: "OUTBOUND_RACK_BUFFER", zoneDesc: "出库空架缓存区", prefix: "ORB", count: 16 },
    { zone: "DOCK", zoneDesc: "接驳区", prefix: "DK", count: 12 },
  ];
  for (const b of buffers) {
    for (let i = 1; i <= b.count; i++) {
      const r = Math.random();
      const st: Position["state"] =
        r < 0.6 ? "FREE" : r < 0.85 ? "HAS_RACK_GOODS" : "LOCKED";
      out.push({
        code: `${b.prefix}-${String(i).padStart(2, "0")}`,
        zone: b.zone,
        zoneDesc: b.zoneDesc,
        aisle: b.prefix,
        state: st,
        status: st,
        statusText: POSITION_STATE_TEXT[st],
        locked: st === "LOCKED",
        lockTask:
          st === "LOCKED"
            ? `T${1000 + Math.floor(Math.random() * 8999)}`
            : null,
        trayCode:
          st === "HAS_RACK_GOODS"
            ? `P${5000 + Math.floor(Math.random() * 4999)}`
            : null,
      });
    }
  }

  return out;
}
</script>

<template>
  <div class="grid-view">
    <!-- 工具栏 -->
    <div class="toolbar">
      <div class="stats">
        <div class="stat">
          <span class="stat-n">{{ stats.total }}</span
          ><span class="stat-l">总库位</span>
        </div>
        <div
          v-for="s in stateOrder"
          :key="s"
          class="stat"
          :class="s"
        >
          <span class="stat-n">{{ stats[s] ?? 0 }}</span>
          <span class="stat-l">{{ POSITION_STATE_TEXT[s] }}</span>
        </div>
      </div>

      <div class="tools">
        <div class="search">
          <Search :size="15" />
          <input
            class="input"
            v-model="search"
            placeholder="搜索库位编码 / 托盘码"
          />
        </div>

        <div class="layer-seg">
          <Layers3 :size="15" class="seg-ico" />
          <button
            v-for="l in layers.length ? layers : [1, 2, 3, 4]"
            :key="l"
            class="seg-btn"
            :class="{ on: layer === l }"
            @click="layer = l"
          >
            {{ l }} 层
          </button>
        </div>

        <button
          class="btn"
          :class="{ 'btn-primary': autoRefresh }"
          @click="toggleAuto"
        >
          <CircleDot :size="15" /> 自动刷新
        </button>
        <button class="btn btn-primary" :disabled="loading" @click="load">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
      </div>
    </div>

    <!-- 区域筛选 -->
    <div class="zone-tabs">
      <button
        v-for="z in ZONES"
        :key="z.code"
        class="tab"
        :class="{ on: selectedZone === z.code }"
        @click="selectedZone = z.code"
      >
        <LayoutGrid :size="14" />
        <span>{{ z.label }}</span>
        <span class="tab-count">{{ zoneCounts[z.code] ?? 0 }}</span>
      </button>
    </div>

    <div v-if="usingMock" class="mock-tip">
      ⚠ 后端未连接，当前展示<strong>演示数据</strong>，仅供界面设计预览。
    </div>

    <!-- 图例 -->
    <div class="legend">
      <span v-for="s in stateOrder" :key="s" class="lg">
        <i class="sw" :class="s" />
        {{ POSITION_STATE_TEXT[s] }}
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample inbound" />
        入库缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample outbound" />
        出库缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample orb" />
        出库空架缓存区
      </span>
      <span class="lg">
        <i class="sw zone-bd-sample dock" />
        接驳区
      </span>
    </div>

    <!-- 网格区 -->
    <div class="aisles">
      <div v-for="a in aisles" :key="a" class="aisle-card">
        <div class="aisle-head">
          <Boxes :size="15" />
          <span class="aisle-code">{{ a }}</span>
          <span class="aisle-sub">巷道</span>
        </div>

        <!-- 有坐标的矩阵 -->
        <div
          v-if="aisleLayouts[a]?.hasCoords"
          class="matrix"
          :style="{
            gridTemplateColumns: `var(--row-header-width) repeat(${aisleLayouts[a].maxCol}, var(--cell-size))`,
          }"
        >
          <div class="corner"></div>
          <div
            v-for="c in aisleLayouts[a].maxCol"
            :key="'h' + c"
            class="col-h"
            :class="{ major: c % 5 === 0 }"
          >
            {{ c % 5 === 0 ? c : "" }}
          </div>

          <template v-for="r in aisleLayouts[a].maxRow" :key="'r' + r">
            <div class="row-h">排{{ r }}</div>
            <div
              v-for="c in aisleLayouts[a].maxCol"
              :key="r + '-' + c"
              class="cell"
              :class="[
                cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))?._empty
                  ? 'blank'
                  : cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1)).state,
                selected &&
                selected.code ===
                  cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))?.code
                  ? 'sel'
                  : '',
                zoneBorder(cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))) ? 'zone-bd' : '',
              ]"
              :style="{
                borderColor: zoneBorder(cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))),
              }"
              :title="
                cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))?._empty
                  ? ''
                  : cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1)).code +
                    ' · ' +
                    (cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1)).zoneDesc || cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1)).zone)
              "
              @click="
                !cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1))?._empty &&
                  (selected = cellAt(a, (r - 1) * aisleLayouts[a].maxCol + (c - 1)))
              "
            ></div>
          </template>
        </div>

        <!-- 无坐标的平铺（缓存/接驳区） -->
        <div v-else class="matrix flat">
          <div
            v-for="(p, idx) in aisleLayouts[a]?.cells"
            :key="idx"
            class="cell chip"
            :class="[p.state, selected?.code === p.code ? 'sel' : '']"
            :style="zoneBorder(p) ? { borderLeftColor: zoneBorder(p), borderLeftWidth: '3px' } : undefined"
            :title="p.code + ' · ' + (p.zoneDesc || p.zone)"
            @click="selected = p"
          >
            <span class="chip-code">{{ p.code }}</span>
            <span class="chip-state">{{ p.statusText }}</span>
          </div>
        </div>
      </div>

      <div v-if="aisles.length === 0" class="empty-state">
        当前筛选条件下暂无库位数据
      </div>
    </div>

    <!-- 详情抽屉 -->
    <transition name="fade">
      <div v-if="selected" class="drawer-mask" @click="selected = null">
        <div class="drawer" @click.stop>
          <div class="drawer-head">
            <span class="drawer-code mono">{{ selected.code }}</span>
            <button class="btn btn-ghost" @click="selected = null">✕</button>
          </div>
          <div class="kv">
            <div>
              <label>状态</label>
              <b :class="selected.state + '-txt'">{{ selected.statusText }}</b>
            </div>
            <div>
              <label>区域</label>
              <b>{{ selected.zoneDesc || "—" }}</b>
            </div>
            <div>
              <label>巷道</label>
              <b>{{ selected.aisle || "—" }}</b>
            </div>
            <div>
              <label>排 / 列 / 层</label>
              <b>
                {{ selected.row != null ? `排${selected.row}` : "—" }}
                {{ selected.col != null ? `· 列${selected.col}` : "" }}
                {{ selected.level != null ? `· ${selected.level}层` : "" }}
              </b>
            </div>
            <div>
              <label>托盘码</label>
              <b class="mono">{{ selected.trayCode ?? "—" }}</b>
            </div>
            <div>
              <label>锁定任务</label>
              <b class="mono">{{ selected.lockTask ?? "—" }}</b>
            </div>
          </div>
        </div>
      </div>
    </transition>
  </div>
</template>

<style scoped>
.grid-view {
  --cell-size: 18px;
  --row-header-width: 26px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

/* 工具栏 */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}
.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 80px;
  padding: 8px 10px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-sm);
}
.stat-n {
  font-size: 19px;
  font-weight: 700;
  color: var(--text);
  line-height: 1.1;
}
.stat-l {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
  text-align: center;
  white-space: nowrap;
}
.stat.FREE .stat-n {
  color: var(--text-2);
}
.stat.HAS_RACK .stat-n {
  color: var(--primary);
}
.stat.HAS_RACK_GOODS .stat-n {
  color: var(--success);
}
.stat.LOCKED .stat-n {
  color: var(--warning);
}

.tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.search {
  display: flex;
  align-items: center;
  gap: 6px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  padding: 0 10px;
  color: var(--text-muted);
}
.search .input {
  border: none !important;
  box-shadow: none !important;
  width: 180px;
}

.layer-seg {
  display: flex;
  align-items: center;
  gap: 2px;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  padding: 3px;
}
.seg-ico {
  color: var(--text-muted);
  margin: 0 4px 0 2px;
}
.seg-btn {
  border: none;
  background: transparent;
  padding: 5px 11px;
  border-radius: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.14s;
}
.seg-btn:hover {
  color: var(--text);
}
.seg-btn.on {
  background: var(--surface);
  color: var(--primary-600);
  box-shadow: var(--shadow-sm);
}

.spin {
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* 区域筛选 */
.zone-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.14s;
}
.tab:hover {
  border-color: var(--border-strong);
  color: var(--text);
}
.tab.on {
  background: var(--primary-soft);
  border-color: var(--primary);
  color: var(--primary-600);
}
.tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  padding: 0 5px;
  height: 18px;
  border-radius: 9px;
  background: var(--surface-3);
  font-size: 11px;
  color: var(--text-2);
}
.tab.on .tab-count {
  background: var(--primary);
  color: #fff;
}

.mock-tip {
  background: var(--warning-soft);
  color: var(--warning);
  border: 1px solid #fde68a;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  font-size: 13px;
}

/* 图例 */
.legend {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
}
.lg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--text-2);
}
.sw {
  width: 13px;
  height: 13px;
  border-radius: 4px;
  border: 1px solid;
}
.sw.FREE {
  background: var(--surface-3);
  border-color: var(--border-strong);
}
.sw.HAS_RACK {
  background: var(--primary-soft);
  border-color: var(--primary);
}
.sw.HAS_RACK_GOODS {
  background: var(--success-soft);
  border-color: var(--success);
}
.sw.LOCKED {
  background: var(--warning-soft);
  border-color: var(--warning);
}

/* 网格 */
.aisles {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 8px;
}
.aisle-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 12px 14px 14px;
  box-shadow: var(--shadow-sm);
  width: fit-content;
}
.matrix {
  width: fit-content;
}
.aisle-head {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 10px;
  color: var(--text-2);
}
.aisle-code {
  font-weight: 700;
  font-size: 15px;
  color: var(--text);
  letter-spacing: 0.5px;
}
.aisle-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.matrix {
  display: grid;
  gap: 3px;
  min-width: max-content;
}
.matrix.flat {
  grid-template-columns: repeat(auto-fill, minmax(78px, 1fr));
}
.corner {
  background: transparent;
}
.col-h {
  font-size: 10px;
  color: var(--text-muted);
  text-align: center;
  line-height: 16px;
  height: 16px;
}
.col-h.major {
  color: var(--text-2);
  font-weight: 600;
}
.row-h {
  font-size: 11px;
  color: var(--text-2);
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}
.cell {
  box-sizing: border-box;
  width: var(--cell-size);
  height: var(--cell-size);
  border-radius: 4px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: transform 0.1s, box-shadow 0.1s;
}
.cell.FREE {
  background: var(--surface-3);
  border-color: var(--border-strong);
}
.cell.HAS_RACK {
  background: #93c5fd;
  border-color: #60a5fa;
}
.cell.HAS_RACK_GOODS {
  background: #86efac;
  border-color: #4ade80;
}
.cell.LOCKED {
  background: #fde68a;
  border-color: #facc15;
}
.cell.blank {
  background: transparent;
  border-color: transparent;
  cursor: default;
}
.cell.chip {
  box-sizing: border-box;
  width: auto;
  height: auto;
  min-height: 44px;
  padding: 6px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
}
.chip-code {
  font-size: 11px;
  font-weight: 700;
  color: var(--text);
  font-family: var(--mono);
}
.chip-state {
  font-size: 10px;
  color: var(--text-2);
}
.cell:not(.blank):hover {
  transform: scale(1.06);
  box-shadow: var(--shadow-md);
  position: relative;
  z-index: 2;
}
.cell.sel {
  outline: 2px solid var(--primary);
  outline-offset: 1px;
  z-index: 3;
}

/* 非存储区边框 */
.cell.zone-bd {
  border-width: 2px;
}
/* 图例采样块 */
.zone-bd-sample {
  background: var(--surface-3);
  border-width: 3px;
}
.zone-bd-sample.inbound { border-color: #16a34a; }
.zone-bd-sample.outbound { border-color: #ea580c; }
.zone-bd-sample.orb { border-color: #9333ea; }
.zone-bd-sample.dock { border-color: #0891b2; }
.empty-state {
  width: 100%;
  padding: 40px;
  text-align: center;
  color: var(--text-muted);
  background: var(--surface);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius);
}

/* 状态文字色 */
.FREE-txt {
  color: var(--text-2);
}
.HAS_RACK-txt {
  color: var(--primary);
}
.HAS_RACK_GOODS-txt {
  color: var(--success);
}
.LOCKED-txt {
  color: var(--warning);
}

/* 抽屉 */
.drawer-mask {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.28);
  display: flex;
  justify-content: flex-end;
  z-index: 50;
}
.drawer {
  width: 320px;
  background: var(--surface);
  height: 100%;
  box-shadow: var(--shadow-lg);
  padding: 18px;
  animation: slidein 0.2s ease;
}
@keyframes slidein {
  from {
    transform: translateX(40px);
    opacity: 0.4;
  }
}
.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.drawer-code {
  font-size: 16px;
  font-weight: 700;
  color: var(--text);
}
.kv {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.kv > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}
.kv label {
  font-size: 12px;
  color: var(--text-muted);
}
.kv b {
  font-size: 14px;
  color: var(--text);
  font-weight: 600;
}
</style>
