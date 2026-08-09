<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from "vue";
import { provideCrossHighlight } from "./composables/useCrossHighlight";
import ParticleBackground from "@/components/ParticleBackground.vue";
import GridFloorBackground from "@/components/GridFloorBackground.vue";

import {
  LayoutGrid,
  Table2,
  Activity,
  SlidersHorizontal,
  Layers,
  History,
  ScrollText,
  Webhook,
  Boxes,
  ArrowRightLeft,
  Home,
  Sun,
  Moon,
  Settings,
  PanelLeftClose,
  PanelLeft,
  Columns2,
  Maximize,
  Minimize,
  FlaskConical,
  BarChart3,
  Loader2,
  Box,
  Package,
  Gauge,
  Router,
  ListTree,
  Workflow,
  PlugZap,
  BellRing,
  FileClock,
  LayoutDashboard,
  Braces,
  Puzzle,
  Scale,
} from "lucide-vue-next";
import HomePage from "@/views/Home.vue";
import PositionGrid from "@/views/PositionGrid.vue";
import PositionManage from "@/views/PositionManage.vue";
import TaskMonitor from "@/views/TaskMonitor.vue";
import OrderPool from "@/views/OrderPool.vue";
import TaskHistory from "@/views/TaskHistory.vue";
import ApiLog from "@/views/ApiLog.vue";
import ControlPanel from "@/views/ControlPanel.vue";
import CallbackRecord from "@/views/CallbackRecord.vue";
import AisleDockConfig from "@/views/AisleDockConfig.vue";
import ZoneTypeManage from "@/views/ZoneTypeManage.vue";
import SimulationLab from "@/views/SimulationLab.vue";
import StrategyTraceViewer from "@/views/StrategyTraceViewer.vue";
import StrategyPlugin from "@/views/StrategyPlugin.vue";
import DigitalTwin3D from "@/views/DigitalTwin3D.vue";
import SetupWizard from "@/views/SetupWizard.vue";
import PlcOverview from "@/views/plc/PlcOverview.vue";
import DeviceManage from "@/views/plc/DeviceManage.vue";
import VariableManage from "@/views/plc/VariableManage.vue";
import ProductManage from "@/views/plc/ProductManage.vue";
import RuleManage from "@/views/plc/RuleManage.vue";
import IoMonitor from "@/views/plc/IoMonitor.vue";
import AlarmCenter from "@/views/plc/AlarmCenter.vue";
import PlcDashboard from "@/views/plc/PlcDashboard.vue";
import AuditLog from "@/views/plc/AuditLog.vue";
import SceneManage from "@/views/scene/SceneManage.vue";
import CustomStrategy from "@/views/scene/CustomStrategy.vue";
import SceneCompare from "@/views/scene/SceneCompare.vue";
import { getSetupStatus } from "@/api/setup";


const BACKEND_URL = `http://${window.location.hostname}:12000`;

type PageKey =
  | "home"
  | "grid"
  | "table"
  | "monitor"
  | "control"
  | "pool"
  | "history"
  | "apilog"
  | "callback"
  | "aisleDock"
  | "zoneType"
  | "plugin"
  | "lab"
  | "trace"
  | "twin"
  | "plcOverview"
  | "plcDevice"
  | "plcVariable"
  | "plcProduct"
  | "plcRule"
  | "plcIo"
  | "plcAlarm"
  | "plcDashboard"
  | "auditLog"
  | "sceneManage"
  | "customStrategy"
  | "sceneCompare";

const navGroups: {
  title: string;
  items: { key: PageKey; label: string; icon: any }[];
}[] = [
  {
    title: "总览",
    items: [
      { key: "home", label: "首页", icon: Home },
      { key: "twin", label: "3D 数字孪生", icon: Box },
    ],
  },
  {
    title: "库位",
    items: [
      { key: "grid", label: "网格视图", icon: LayoutGrid },
      { key: "table", label: "表格管理", icon: Table2 },
    ],
  },
  {
    title: "任务",
    items: [
      { key: "monitor", label: "任务监控", icon: Activity },
    ],
  },
  {
    title: "运营",
    items: [
      { key: "control", label: "控制面板", icon: SlidersHorizontal },
      { key: "pool", label: "蓄单池", icon: Layers },
    ],
  },
  {
    title: "仿真",
    items: [
      { key: "lab", label: "仿真实验室", icon: FlaskConical },
    ],
  },
  {
    title: "配置",
    items: [
      { key: "aisleDock", label: "接驳位配置", icon: ArrowRightLeft },
      { key: "zoneType", label: "库区类型", icon: Boxes },
      { key: "plugin", label: "策略插件", icon: Package },
    ],
  },
  {
    title: "记录",
    items: [
      { key: "history", label: "任务历史", icon: History },
      { key: "apilog", label: "接口日志", icon: ScrollText },
      { key: "callback", label: "回调记录", icon: Webhook },
      { key: "trace", label: "编排追踪", icon: BarChart3 },
    ],
  },
  {
    title: "场景",
    items: [
      { key: "sceneManage", label: "场景配置", icon: Braces },
      { key: "customStrategy", label: "自定义策略", icon: Puzzle },
      { key: "sceneCompare", label: "场景对比", icon: Scale },
    ],
  },
  {
    title: "设备",
    items: [
      { key: "plcOverview", label: "设备总览", icon: Gauge },
      { key: "plcDevice", label: "设备管理", icon: Router },
      { key: "plcVariable", label: "变量点表", icon: ListTree },
      { key: "plcProduct", label: "产品物模型", icon: Boxes },
      { key: "plcRule", label: "规则引擎", icon: Workflow },
      { key: "plcIo", label: "IO 监控", icon: PlugZap },
      { key: "plcAlarm", label: "告警中心", icon: BellRing },
      { key: "plcDashboard", label: "监控看板", icon: LayoutDashboard },
      { key: "auditLog", label: "审计日志", icon: FileClock },
    ],
  },
];

const pages: Record<PageKey, any> = {
  home: HomePage,
  grid: PositionGrid,
  table: PositionManage,
  monitor: TaskMonitor,
  control: ControlPanel,
  pool: OrderPool,
  history: TaskHistory,
  apilog: ApiLog,
  callback: CallbackRecord,
  aisleDock: AisleDockConfig,
  zoneType: ZoneTypeManage,
  plugin: StrategyPlugin,
  lab: SimulationLab,
  trace: StrategyTraceViewer,
  twin: DigitalTwin3D,
  plcOverview: PlcOverview,
  plcDevice: DeviceManage,
  plcVariable: VariableManage,
  plcProduct: ProductManage,
  plcRule: RuleManage,
  plcIo: IoMonitor,
  plcAlarm: AlarmCenter,
  plcDashboard: PlcDashboard,
  auditLog: AuditLog,
  sceneManage: SceneManage,
  customStrategy: CustomStrategy,
  sceneCompare: SceneCompare,
};

const active = ref<PageKey>("home");
const activeLabel = computed(() => {
  for (const g of navGroups)
    for (const it of g.items) if (it.key === active.value) return it.label;
  return "";
});

// 导航快捷键
const pageShortcuts: Record<string, PageKey> = {
  "1": "home",
  "2": "grid",
  "3": "table",
  "4": "monitor",
  "5": "control",
  "6": "pool",
  "7": "aisleDock",
  "8": "history",
  "9": "apilog",
  "0": "callback",
  "l": "lab",
  "t": "twin",
  "o": "plcOverview",
  "d": "plcDevice",
  "v": "plcVariable",
  "p": "plcProduct",
  "r": "plcRule",
  "i": "plcIo",
  "a": "plcAlarm",
  "m": "plcDashboard",
  "n": "auditLog",
  "x": "sceneManage",
  "c": "customStrategy",
  "w": "sceneCompare",
};
function navigateTo(key: PageKey) {
  if (splitMode.value) {
    if (activePane.value === "left") leftActive.value = key;
    else rightActive.value = key;
  } else {
    active.value = key;
  }
}

function handleClick(it: { key: string; label: string; icon: any; url?: string }) {
  if (it.url) {
    window.open(it.url, "_blank");
    return;
  }
  navigateTo(it.key as PageKey);
}

const clockDate = ref('');
const clockH = ref('00');
const clockM = ref('00');
const clockS = ref('00');
let timer: ReturnType<typeof setInterval>;

const isDark = ref(false);
const sidebarCollapsed = ref(false);
const connected = ref(false);
const checkingHealth = ref(true);

// ===== 初始化向导 =====
const setupCheckDone = ref(false);
const needsSetup = ref(false);

// ===== 分屏模式 =====
const splitMode = ref(false);
const leftActive = ref<PageKey>("grid");
const rightActive = ref<PageKey>("monitor");
const activePane = ref<"left" | "right">("left");
const splitRatio = ref(50);
const PAGE_STORAGE_KEY = "wcs-page-state";
const isDragging = ref(false);

// cross-highlight: 跨页面联动（TaskMonitor → PositionGrid）
const crossHL = provideCrossHighlight();



// ===== 全屏模式 =====
const isFullscreen = ref(false);

function toggleFullscreen() {
  isFullscreen.value = !isFullscreen.value;
}

function onKeydown(e: KeyboardEvent) {
  const target = (document.activeElement?.tagName || "").toLowerCase();
  const isInput = target === "input" || target === "textarea" || target === "select";
  if (e.key === "Escape") {
    if (isFullscreen.value) isFullscreen.value = false;
    return;
  }
  if (e.key === "F11") {
    e.preventDefault();
    isFullscreen.value = !isFullscreen.value;
    return;
  }
  if (e.ctrlKey || e.metaKey || e.altKey) return;
  if (e.key in pageShortcuts && !isInput) {
    navigateTo(pageShortcuts[e.key]);
  }
}

const leftLabel = computed(() => {
  for (const g of navGroups)
    for (const it of g.items) if (it.key === leftActive.value) return it.label;
  return "";
});
const rightLabel = computed(() => {
  for (const g of navGroups)
    for (const it of g.items) if (it.key === rightActive.value) return it.label;
  return "";
});

function isNavActive(key: PageKey): boolean {
  if (splitMode.value) return leftActive.value === key || rightActive.value === key;
  return active.value === key;
}
function navPaneDot(key: PageKey): "" | "L" | "R" | "LR" {
  if (!splitMode.value) return "";
  const l = leftActive.value === key;
  const r = rightActive.value === key;
  if (l && r) return "LR";
  if (l) return "L";
  if (r) return "R";
  return "";
}

function toggleSplit() {
  splitMode.value = !splitMode.value;
  if (splitMode.value) {
    leftActive.value = active.value;
    const keys = Object.keys(pages) as PageKey[];
    const idx = keys.indexOf(active.value);
    rightActive.value = keys[(idx + 1) % keys.length];
  } else {
    crossHL.clear();
  }
}

function switchPane(pane: "left" | "right") {
  activePane.value = pane;
}

// 拖拽分隔线
function onSplitterMouseDown(e: MouseEvent) {
  isDragging.value = true;
  document.body.style.cursor = "col-resize";
  document.body.style.userSelect = "none";
  e.preventDefault();
  document.addEventListener("mousemove", onDragMove);
  document.addEventListener("mouseup", onDragEnd);
}
function onDragMove(e: MouseEvent) {
  if (!isDragging.value) return;
  const container = document.querySelector(".content-split") as HTMLElement | null;
  if (!container) return;
  const rect = container.getBoundingClientRect();
  const pct = ((e.clientX - rect.left) / rect.width) * 100;
  splitRatio.value = Math.max(25, Math.min(75, pct));
}
function onDragEnd() {
  isDragging.value = false;
  document.body.style.cursor = "";
  document.body.style.userSelect = "";
  document.removeEventListener("mousemove", onDragMove);
  document.removeEventListener("mouseup", onDragEnd);
}

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value;
}

async function checkHealth() {
  try {
    const res = await fetch("/actuator/health");
    connected.value = res.ok;
  } catch {
    connected.value = false;
  }
  checkingHealth.value = false;
}

/** 检测系统是否已完成初始化，若未完成则展示 SetupWizard */
async function checkSetup() {
  try {
    const status = await getSetupStatus();
    needsSetup.value = !status.initialized;
  } catch {
    // 后端未启动时不做判断，正常展示主界面
    needsSetup.value = false;
  }
  setupCheckDone.value = true;
}

function onSetupDone() {
  needsSetup.value = false;
}

let healthTimer: ReturnType<typeof setInterval> | null = null;

function openBackend() {
  window.open(BACKEND_URL, "_blank");
}

function toggleTheme() {
  isDark.value = !isDark.value;
  document.documentElement.setAttribute("data-theme", isDark.value ? "dark" : "light");
  localStorage.setItem("wcs-theme", isDark.value ? "dark" : "light");
}

onMounted(() => {
  // 主题
  const saved = localStorage.getItem("wcs-theme");
  if (saved === "dark") {
    isDark.value = true;
    document.documentElement.setAttribute("data-theme", "dark");
  }
  // 页面记忆：恢复上次的页面和分屏状态
  const pageState = localStorage.getItem(PAGE_STORAGE_KEY);
  if (pageState) {
    try {
      const s = JSON.parse(pageState);
      if (s.active && pages[s.active as PageKey]) active.value = s.active;
      if (s.splitMode) {
        splitMode.value = true;
        if (s.leftActive && pages[s.leftActive as PageKey]) leftActive.value = s.leftActive;
        if (s.rightActive && pages[s.rightActive as PageKey]) rightActive.value = s.rightActive;
        if (s.activePane === "left" || s.activePane === "right") activePane.value = s.activePane;
        if (typeof s.splitRatio === "number") splitRatio.value = s.splitRatio;
      }
    } catch { /* ignore corrupt state */ }
  }
  // 时钟
  timer = setInterval(() => {
    const d = new Date();
    const pad = (n: number) => String(n).padStart(2, '0');
    clockDate.value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    clockH.value = pad(d.getHours());
    clockM.value = pad(d.getMinutes());
    clockS.value = pad(d.getSeconds());
  }, 1000);
  // 健康检查
  checkHealth();
  healthTimer = setInterval(checkHealth, 10000);
  // 键盘事件
  document.addEventListener("keydown", onKeydown);
  // 初始化向导检测
  checkSetup();
});

// 页面记忆：保存变化
watch(
  [active, splitMode, leftActive, rightActive, activePane, splitRatio],
  () => {
    localStorage.setItem(PAGE_STORAGE_KEY, JSON.stringify({
      active: active.value,
      splitMode: splitMode.value,
      leftActive: leftActive.value,
      rightActive: rightActive.value,
      activePane: activePane.value,
      splitRatio: splitRatio.value,
    }));
  },
  { deep: true }
);

onUnmounted(() => {
  clearInterval(timer);
  if (healthTimer) clearInterval(healthTimer);
  document.removeEventListener("keydown", onKeydown);
});
</script>

<template>
  <!-- 粒子背景 -->
  <ParticleBackground />
  <!-- 网格地板 -->
  <GridFloorBackground />
  <!-- 初始化向导 -->
  <SetupWizard v-if="setupCheckDone && needsSetup" @done="onSetupDone" />
  <!-- 加载中 -->
  <div v-else-if="!setupCheckDone" class="loading-splash">
    <Loader2 :size="32" class="spin" />
    <span>正在连接系统...</span>
  </div>
  <!-- 正常布局 -->
  <div v-else class="layout" :class="{ fullscreen: isFullscreen }">
    <aside class="sidebar" :class="{ collapsed: sidebarCollapsed, 'fullscreen-hide': isFullscreen }">

      <div class="brand">
        <div class="logo"><Boxes :size="20" /></div>
        <div class="brand-txt">
          <strong>WCS 控制中心</strong>
          <span>Warehouse Control</span>
        </div>
      </div>

      <nav class="nav">
        <div v-for="g in navGroups" :key="g.title" class="nav-group">
          <div class="nav-group-title">{{ g.title }}</div>
          <button
            v-for="it in g.items"
            :key="it.key"
            class="nav-item"
            :class="{
              active: isNavActive(it.key),
              'pane-left': splitMode && activePane === 'left' && leftActive === it.key,
              'pane-right': splitMode && activePane === 'right' && rightActive === it.key,
            }"
            @click="handleClick(it)"
          >
            <component :is="it.icon" :size="17" />
            <span>{{ it.label }}</span>
            <span v-if="navPaneDot(it.key)" class="nav-pane-dot">{{ navPaneDot(it.key) }}</span>
          </button>
        </div>
      </nav>

      <div class="sidebar-foot">
        <span class="dot" :class="{ on: connected, off: !connected && !checkingHealth, checking: checkingHealth }" />
        <span class="status-text">
          <template v-if="checkingHealth">正在检测...</template>
          <template v-else-if="connected">服务连接正常</template>
          <template v-else>服务连接异常</template>
        </span>
        <div class="foot-actions">
          <button class="footer-btn" @click="openBackend" title="系统配置">
            <Settings :size="15" />
          </button>
          <button class="theme-toggle" @click="toggleTheme" :title="isDark ? '切换亮色' : '切换暗色'">
          <Sun v-if="isDark" :size="15" />
          <Moon v-else :size="15" />
        </button>
        </div>
      </div>
    </aside>

    <section class="main">
      <header class="topbar" :class="{ 'fullscreen-hide': isFullscreen }">
        <div class="crumb">
          <button class="collapse-btn" @click="toggleSidebar" :title="sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'">
            <PanelLeftClose v-if="!sidebarCollapsed" :size="17" />
            <PanelLeft v-else :size="17" />
          </button>
          <template v-if="!splitMode">
            <span class="crumb-root">运营视图</span>
            <span class="crumb-sep">/</span>
            <span class="crumb-cur">{{ activeLabel }}</span>
          </template>
          <template v-else>
            <span class="crumb-root">分屏模式</span>
            <span class="crumb-sep">|</span>
            <span class="crumb-cur pane-label" :class="{ 'pane-active': activePane === 'left' }" @click="switchPane('left')">L: {{ leftLabel }}</span>
            <span class="crumb-sep">·</span>
            <span class="crumb-cur pane-label" :class="{ 'pane-active': activePane === 'right' }" @click="switchPane('right')">R: {{ rightLabel }}</span>
          </template>
        </div>
        <div class="top-actions">
          <button class="split-toggle" :class="{ active: splitMode }" @click="toggleSplit" :title="splitMode ? '退出分屏' : '分屏模式'">
            <Columns2 :size="17" />
          </button>
          <button class="fullscreen-toggle" @click="toggleFullscreen" :title="isFullscreen ? '退出全屏 (F11)' : '全屏模式 (F11)'">
            <Minimize v-if="isFullscreen" :size="17" />
            <Maximize v-else :size="17" />
          </button>
          <span class="clock mono">
            <span class="clock-date">{{ clockDate }}</span>
            <span class="clock-time">
              <span class="clock-seg">{{ clockH }}</span><span class="clock-colon">:</span><span class="clock-seg">{{ clockM }}</span><span class="clock-colon">:</span><span class="clock-seg">{{ clockS }}</span>
            </span>
          </span>
        </div>
      </header>

      <div v-if="!splitMode" class="content">
        <component :is="pages[active]" :title="activeLabel" />
      </div>
      <div v-else class="content-split">
        <div
          class="split-pane"
          :class="{ focused: activePane === 'left' }"
          :style="{ width: splitRatio + '%' }"
          @click="switchPane('left')"
        >
          <component :is="pages[leftActive]" :title="leftLabel" />
        </div>
        <div class="split-divider" @mousedown="onSplitterMouseDown">
          <div class="divider-handle" />
        </div>
        <div
          class="split-pane"
          :class="{ focused: activePane === 'right' }"
          style="flex: 1"
          @click="switchPane('right')"
        >
          <component :is="pages[rightActive]" :title="rightLabel" />
        </div>
      </div>
    </section>

    <!-- 全屏浮动退出按钮 -->
    <button v-if="isFullscreen" class="fullscreen-exit" @click="isFullscreen = false" title="退出全屏 (Esc)">
      <Minimize :size="18" />
      <span>退出全屏</span>
    </button>

  </div>
</template>

<style scoped>
.layout {
  position: relative;
  z-index: 1;
  display: flex;
  height: 100%;
  overflow: hidden;
}

/* ===== 侧边栏 ===== */
.sidebar {
  width: 232px;
  flex-shrink: 0;
  background: var(--surface);
  border-right: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  padding: 16px 12px;
  transition: width 0.2s ease;
  overflow: hidden;
}
.sidebar.collapsed {
  width: 60px;
  padding: 16px 10px;
}
.sidebar.collapsed .brand-txt,
.sidebar.collapsed .nav-group-title,
.sidebar.collapsed .nav-item span,
.sidebar.collapsed .nav-pane-dot,
.sidebar.collapsed .status-text,
.sidebar.collapsed .foot-actions {
  display: none;
}
.sidebar.collapsed .brand {
  justify-content: center;
  padding: 6px 0 16px;
}
.sidebar.collapsed .logo {
  width: 36px; height: 36px;
}
.sidebar.collapsed .nav-item {
  justify-content: center;
  padding: 10px 0;
  border-radius: 8px;
}
.sidebar.collapsed .sidebar-foot {
  flex-direction: column;
  gap: 6px;
  justify-content: center;
  align-items: center;
  padding: 10px 4px;
}
.sidebar.collapsed .dot {
  margin: auto;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px 16px;
}
.collapse-btn {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: 7px;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  padding: 0;
  transition: all 0.15s;
  flex-shrink: 0;
}
.collapse-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--surface-2);
}
.logo {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  color: #fff;
  background: linear-gradient(135deg, var(--primary), var(--accent));
  box-shadow: 0 4px 12px var(--primary-soft);
}
.brand-txt {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}
.brand-txt strong {
  font-size: 15px;
  color: var(--text);
}
.brand-txt span {
  font-size: 11px;
  color: var(--text-muted);
  letter-spacing: 0.4px;
}

.nav {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 4px;
}
.nav-group-title {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1px;
  color: var(--text-muted);
  text-transform: uppercase;
  padding: 0 10px 6px;
}
.nav-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.14s ease;
  text-align: left;
}
.nav-item:hover {
  background: var(--surface-3);
  color: var(--text);
}
.nav-item.active {
  background: var(--primary-soft);
  color: var(--primary-600);
  font-weight: 600;
}
.nav-item.active :deep(svg) {
  color: var(--primary);
}

.sidebar-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  font-size: 12px;
  color: var(--text-2);
  border-top: 1px solid var(--border);
  margin-top: 8px;
  line-height: 1;
}
.status-text {
  display: inline-flex;
  align-items: center;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--text-muted);
  box-shadow: 0 0 0 3px transparent;
  flex-shrink: 0;
  transition: all 0.3s;
}
.dot.on {
  background: var(--success);
  box-shadow: 0 0 0 3px var(--success-soft);
}
.dot.off {
  background: var(--danger);
  box-shadow: 0 0 0 3px var(--danger-soft);
}
.dot.checking {
  background: var(--warning);
  box-shadow: 0 0 0 3px var(--warning-soft);
  animation: pulse-dot 1s infinite;
}
@keyframes pulse-dot {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.4; }
}
.foot-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
}
.footer-btn {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.15s;
}
.footer-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.theme-toggle {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.15s;
}
.theme-toggle:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}

/* ===== 主区 ===== */
.main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.topbar {
  height: 56px;
  flex-shrink: 0;
  background: var(--surface);
  opacity: 0.85;
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 22px;
}
.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}
.crumb-root {
  color: var(--text-muted);
}
.crumb-sep {
  color: var(--text-muted);
}
.crumb-cur {
  color: var(--text);
  font-weight: 600;
}
.top-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.clock {
  font-size: 13px;
  color: var(--text-2);
  background: var(--surface-3);
  padding: 4px 10px;
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  gap: 8px;
}
.clock-date {
  color: var(--text-muted);
  font-size: 12px;
}
.clock-time {
  display: flex;
  align-items: center;
  gap: 0;
}
.clock-seg {
  display: inline-block;
  min-width: 1.3em;
  text-align: center;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.5px;
  color: var(--text);
}
.clock-colon {
  color: var(--text-muted);
  animation: colon-blink 2s step-end infinite;
}
@keyframes colon-blink {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.2; }
}
.content {
  flex: 1;
  min-height: 0;
  padding: 18px 22px;
  overflow: auto;
}

/* ===== 分屏模式 ===== */
.content-split {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}
.split-pane {
  min-width: 0;
  overflow: auto;
  padding: 18px;
  transition: border-color 0.15s;
  border: 2px solid transparent;
  border-radius: 6px;
}
.split-pane.focused {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.split-divider {
  width: 12px;
  flex-shrink: 0;
  cursor: col-resize;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--border);
  transition: background 0.15s;
  z-index: 10;
}
.split-divider:hover {
  background: var(--primary);
}
.divider-handle {
  width: 3px;
  height: 40px;
  border-radius: 2px;
  background: var(--text-muted);
  transition: background 0.15s;
}
.split-divider:hover .divider-handle {
  background: #fff;
}

/* 顶栏分屏按钮 */
.split-toggle {
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  padding: 0;
  transition: all 0.15s;
  margin-right: 8px;
}
.split-toggle:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--surface-3);
}
.split-toggle.active {
  color: #fff;
  background: var(--primary);
  border-color: var(--primary);
}

/* 面包屑里的分屏窗格标签 */
.pane-label {
  cursor: pointer;
  padding: 2px 8px;
  border-radius: 4px;
  transition: all 0.15s;
  border: 1px solid transparent;
}
.pane-label:hover {
  background: var(--surface-3);
}
.pane-label.pane-active {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
}

/* 导航项上的 L/R 指示器 */
.nav-pane-dot {
  margin-left: auto;
  font-size: 10px;
  font-weight: 700;
  width: 20px;
  height: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 4px;
  background: var(--surface-3);
  color: var(--text-muted);
  line-height: 1;
}
.nav-item.pane-left .nav-pane-dot {
  background: var(--primary-soft);
  color: var(--primary);
}
.nav-item.pane-right .nav-pane-dot {
  background: var(--accent-soft, #ecfdf5);
  color: var(--accent, #059669);
}

/* ===== 全屏模式 ===== */
.layout.fullscreen {
  position: fixed;
  inset: 0;
  z-index: 999;
  background: var(--bg);
}
.layout.fullscreen .main {
  padding: 0;
}
.layout.fullscreen .content,
.layout.fullscreen .content-split {
  padding: 0;
}
.fullscreen-hide {
  display: none !important;
}

/* 全屏按钮 */
.fullscreen-toggle {
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  padding: 0;
  transition: all 0.15s;
}
.fullscreen-toggle:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--surface-3);
}

/* 浮动退出按钮 */
.fullscreen-exit {
  position: fixed;
  top: 16px;
  right: 16px;
  z-index: 1001;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 13px;
  cursor: pointer;
  opacity: 0.3;
  transition: opacity 0.2s;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}
.fullscreen-exit:hover {
  opacity: 1;
  color: var(--primary);
  border-color: var(--primary);
}

/* ===== 初始化加载屏 ===== */
.loading-splash {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  background: var(--background);
  color: var(--text-muted);
  font-size: 15px;
}
.spin {
  animation: spin 1s linear infinite;
  color: var(--primary);
}
@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
