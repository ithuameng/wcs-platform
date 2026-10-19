<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from "vue";
import { provideCrossHighlight } from "./composables/useCrossHighlight";
import { providePlcNav } from "./composables/usePlcNav";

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
  Columns2,
  Maximize,
  Minimize,
  FlaskConical,
  BarChart3,
  Loader2,
  Box,
  Package,
  Router,
  ListTree,
  Workflow,
  BellRing,
  LayoutDashboard,
  Braces,
  Cpu,
  Keyboard,
  Eye,
  PanelLeftClose,
  PanelLeftOpen,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import HotkeyDrawer from "@/components/HotkeyDrawer.vue";
import MenuConfigDrawer from "@/components/MenuConfigDrawer.vue";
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
import DeviceManage from "@/views/plc/DeviceManage.vue";
import VariableManage from "@/views/plc/VariableManage.vue";
import ProductManage from "@/views/plc/ProductManage.vue";
import RuleManage from "@/views/plc/RuleManage.vue";
import AlarmCenter from "@/views/plc/AlarmCenter.vue";
import PlcDashboard from "@/views/plc/PlcDashboard.vue";
import SceneManage from "@/views/scene/SceneManage.vue";
import { getSetupStatus } from "@/api/setup";
import { fetchPrefs, savePrefs } from "@/api/prefs";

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
  | "plcDevice"
  | "plcVariable"
  | "plcProduct"
  | "plcRule"
  | "plcAlarm"
  | "plcDashboard"
  | "sceneManage";

type TopTabKey = "home" | "ops" | "device";

interface NavItem {
  key: PageKey;
  label: string;
  desc: string;
  icon: any;
  url?: string;
}

interface NavGroup {
  title: string;
  icon: any;
  tone: string;
  tone2: string;
  toneSoft: string;
  tab: TopTabKey; // 归属顶部 tab，决定显示在哪个侧边栏
  items: NavItem[];
}

interface TopTab {
  key: TopTabKey;
  label: string;
  icon: any;
}

/** 顶部三个一级 tab */
const topTabs: TopTab[] = [
  { key: "home", label: "首页", icon: Home },
  { key: "ops", label: "运营", icon: Activity },
  { key: "device", label: "设备", icon: Cpu },
];

/** 首页不属于任何侧边栏分组，单独定义供标题/面包屑/快捷键使用 */
const homeItem: NavItem = { key: "home", label: "首页", desc: "系统欢迎页", icon: Home };

const navGroups: NavGroup[] = [
  {
    title: "库位",
    icon: LayoutGrid,
    tab: "ops",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "grid", label: "网格视图", desc: "库位三维网格总览", icon: LayoutGrid },
      { key: "table", label: "表格管理", desc: "库位明细与批量维护", icon: Table2 },
      { key: "twin", label: "3D 数字孪生", desc: "三维仓储数字孪生", icon: Box },
    ],
  },
  {
    title: "任务",
    icon: Activity,
    tab: "ops",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "monitor", label: "任务监控", desc: "实时任务执行追踪", icon: Activity },
      { key: "pool", label: "蓄单池", desc: "订单蓄集与批量编排", icon: Layers },
      { key: "lab", label: "仿真实验室", desc: "策略仿真与推演", icon: FlaskConical },
    ],
  },
  {
    title: "配置",
    icon: SlidersHorizontal,
    tab: "ops",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "control", label: "控制面板", desc: "系统运行参数控制", icon: SlidersHorizontal },
      { key: "aisleDock", label: "接驳位配置", desc: "巷道接驳位绑定", icon: ArrowRightLeft },
      { key: "zoneType", label: "库区类型", desc: "库区分类与状态约束", icon: Boxes },
    ],
  },
  {
    title: "记录",
    icon: History,
    tab: "ops",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "history", label: "任务历史", desc: "历史任务查询统计", icon: History },
      { key: "apilog", label: "接口日志", desc: "外部接口调用留痕", icon: ScrollText },
      { key: "callback", label: "回调记录", desc: "回调投递与重试", icon: Webhook },
      { key: "trace", label: "编排追踪", desc: "策略编排链路追踪", icon: BarChart3 },
    ],
  },
  {
    title: "场景",
    icon: Braces,
    tab: "ops",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "sceneManage", label: "场景配置", desc: "业务场景编排", icon: Braces },
      { key: "plugin", label: "策略插件", desc: "插件化管理与部署", icon: Package },
    ],
  },
  {
    title: "管理",
    icon: Boxes,
    tab: "device",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "plcProduct", label: "产品物模型", desc: "产品与物料模型", icon: Boxes },
      { key: "plcDevice", label: "设备管理", desc: "PLC 设备台账", icon: Router },
      { key: "plcVariable", label: "变量点表", desc: "寄存器与点位映射", icon: ListTree },
      { key: "plcRule", label: "规则引擎", desc: "告警与联动规则", icon: Workflow },
    ],
  },
  {
    title: "运行监控",
    icon: LayoutDashboard,
    tab: "device",
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "plcDashboard", label: "监控看板", desc: "设备运行监控看板", icon: LayoutDashboard },
      { key: "plcAlarm", label: "告警中心", desc: "告警集中处理", icon: BellRing },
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
  plcDevice: DeviceManage,
  plcVariable: VariableManage,
  plcProduct: ProductManage,
  plcRule: RuleManage,
  plcAlarm: AlarmCenter,
  plcDashboard: PlcDashboard,
  sceneManage: SceneManage,
};

const active = ref<PageKey>("home");

/** 页面 → 所属顶部 tab */
function tabOfPage(key: PageKey): TopTabKey {
  if (key === "home") return "home";
  for (const g of navGroups) {
    if (g.items.some(it => it.key === key)) return g.tab;
  }
  return "ops";
}

/** 页面 → 菜单显示名 */
function labelOfPage(key: PageKey): string {
  if (key === "home") return homeItem.label;
  for (const g of navGroups)
    for (const it of g.items) if (it.key === key) return it.label;
  return "";
}

const activeLabel = computed(() => labelOfPage(active.value));

/** 当前顶部 tab */
const topTab = ref<TopTabKey>("home");
const topTabLabel = computed(() => topTabs.find(t => t.key === topTab.value)?.label ?? "");

/** 各 tab 最后一次访问的页面，切回该 tab 时自动回到原处 */
const tabLastPage = ref<Record<string, PageKey>>({ ops: "monitor", device: "plcDevice" });

function navigateTo(key: PageKey) {
  // 同步顶部 tab：快捷键、跨组件跳转等入口都能自动切到正确的 tab
  const t = tabOfPage(key);
  topTab.value = t;
  if (t !== "home") tabLastPage.value[t] = key;

  if (splitMode.value) {
    if (activePane.value === "left") leftActive.value = key;
    else rightActive.value = key;
  } else {
    active.value = key;
  }
}

function handleClick(it: NavItem) {
  if (it.url) {
    window.open(it.url, "_blank");
    return;
  }
  navigateTo(it.key);
}

/** 切换顶部 tab：回到该 tab 上次访问的页面，没有记录则取首个可见菜单项 */
function switchTopTab(key: TopTabKey) {
  topTab.value = key;
  if (key === "home") {
    navigateTo("home");
    return;
  }
  const remembered = tabLastPage.value[key];
  if (remembered && tabOfPage(remembered) === key) {
    navigateTo(remembered);
    return;
  }
  const first = sidebarGroups.value.find(x => x.g.tab === key)?.items[0];
  if (first) navigateTo(first.key);
}

const clockDate = ref('');
const clockH = ref('00');
const clockM = ref('00');
const clockS = ref('00');
let timer: ReturnType<typeof setInterval>;

const isDark = ref(false);
const connected = ref(false);
const checkingHealth = ref(true);


// ===== 快捷键配置 =====
const HOTKEY_STORAGE_KEY = "wcs-hotkey-mapping";
const hotkeyMapping = ref<Record<string, string>>({});
const hotkeyDrawerOpen = ref(false);

const allPageItems = computed(() => {
  const items: { key: string; label: string; desc: string; icon: any; tab: string }[] = [
    { key: homeItem.key, label: homeItem.label, desc: homeItem.desc, icon: homeItem.icon, tab: "home" },
  ];
  for (const g of navGroups) {
    for (const it of g.items) {
      items.push({ key: it.key, label: it.label, desc: it.desc, icon: it.icon, tab: g.tab });
    }
  }
  return items;
});

function loadHotkeyMapping() {
  try {
    const saved = localStorage.getItem(HOTKEY_STORAGE_KEY);
    if (saved) {
      hotkeyMapping.value = JSON.parse(saved);
    }
  } catch {
    hotkeyMapping.value = {};
  }
}

function applyHotkeyMapping(mapping: Record<string, string>) {
  hotkeyMapping.value = { ...mapping };
}

// ===== 菜单显示配置 =====
const HIDDEN_MENU_STORAGE_KEY = "wcs-hidden-menus";
const hiddenMenus = ref<Set<string>>(new Set());
const menuConfigOpen = ref(false);

function loadHiddenMenus() {
  try {
    const saved = localStorage.getItem(HIDDEN_MENU_STORAGE_KEY);
    hiddenMenus.value = new Set(saved ? (JSON.parse(saved) as string[]) : []);
  } catch {
    hiddenMenus.value = new Set();
  }
}

function applyHiddenMenus(keys: string[]) {
  hiddenMenus.value = new Set(keys);
}

/** 过滤隐藏菜单后的分组（保留原始分组引用，空分组整体隐藏） */
const visibleNavGroups = computed(() =>
  navGroups
    .map(g => ({ g, items: g.items.filter(it => !hiddenMenus.value.has(it.key)) }))
    .filter(x => x.items.length > 0)
);

/** 当前顶部 tab 下的侧边栏分组 */
const sidebarGroups = computed(() =>
  visibleNavGroups.value.filter(x => x.g.tab === topTab.value)
);

/** 当前页面所在的侧边栏分组（面包屑用） */
const activeGroup = computed(() =>
  navGroups.find(g => g.items.some(it => isNavActive(it.key))) ?? null
);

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

// plc-nav: 设备管理 → 变量点表 跳转
providePlcNav(() => navigateTo("plcVariable"));

// ===== 侧边栏折叠 =====
const SIDEBAR_STORAGE_KEY = "wcs-sidebar-collapsed";
const sidebarCollapsed = ref(false);

function loadSidebarState() {
  try {
    const saved = localStorage.getItem(SIDEBAR_STORAGE_KEY);
    sidebarCollapsed.value = saved === "1" || saved === "true";
  } catch { /* ignore corrupt value */ }
}

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value;
  localStorage.setItem(SIDEBAR_STORAGE_KEY, sidebarCollapsed.value ? "1" : "0");
}

// ===== 全屏模式 =====
const isFullscreen = ref(false);

function toggleFullscreen() {
  isFullscreen.value = !isFullscreen.value;
}

function onKeydown(e: KeyboardEvent) {
  if (hotkeyDrawerOpen.value) return;

  if (e.key === "Escape") {
    if (isFullscreen.value) isFullscreen.value = false;
    return;
  }
  if (e.key === "F11") {
    e.preventDefault();
    isFullscreen.value = !isFullscreen.value;
    return;
  }

  const target = e.target as HTMLElement;
  if (target.tagName === "INPUT" || target.tagName === "TEXTAREA" || target.tagName === "SELECT" || target.isContentEditable) {
    return;
  }

  const parts: string[] = [];
  if (e.ctrlKey) parts.push("Ctrl");
  if (e.altKey) parts.push("Alt");
  if (e.shiftKey) parts.push("Shift");
  if (e.metaKey) parts.push("Meta");

  const ignore = ["Control", "Alt", "Shift", "Meta"];
  if (!ignore.includes(e.key)) {
    parts.push(e.key.length === 1 ? e.key.toUpperCase() : e.key);
  }

  if (parts.length === 0) return;
  const combo = parts.join("+");

  const pageKey = hotkeyMapping.value[combo] as PageKey | undefined;
  if (pageKey && pages[pageKey]) {
    e.preventDefault();
    navigateTo(pageKey);
  }
}

const leftLabel = computed(() => labelOfPage(leftActive.value));
const rightLabel = computed(() => labelOfPage(rightActive.value));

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
    // 右栏默认打开当前 tab 下的另一个页面；首页无侧边栏时兜底用运营页
    const pool = sidebarGroups.value.length
      ? sidebarGroups.value
      : visibleNavGroups.value.filter(x => x.g.tab === "ops");
    const flat = pool.flatMap(x => x.items);
    const idx = flat.findIndex(it => it.key === active.value);
    const next = flat.length ? flat[(idx + 1) % flat.length] : null;
    rightActive.value = next ? next.key : active.value;
    activePane.value = "left";
  } else {
    crossHL.clear();
    topTab.value = tabOfPage(active.value);
  }
}

function switchPane(pane: "left" | "right") {
  activePane.value = pane;
  // 侧边栏跟随激活 pane 所属的顶部 tab
  topTab.value = tabOfPage(pane === "left" ? leftActive.value : rightActive.value);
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

function toggleTheme() {
  isDark.value = !isDark.value;
  document.documentElement.setAttribute("data-theme", isDark.value ? "dark" : "light");
  localStorage.setItem("wcs-theme", isDark.value ? "dark" : "light");
  window.dispatchEvent(new CustomEvent("wcs-theme-changed"));
}

onMounted(() => {
  // 主题
  applyThemeFromStorage();
  // 页面记忆：恢复上次的页面和分屏状态
  applyPageStateFromStorage();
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
  // 加载快捷键配置
  loadHotkeyMapping();
  // 加载菜单显示配置
  loadHiddenMenus();
  // 加载侧边栏折叠状态
  loadSidebarState();
  // 从后端恢复偏好（清缓存/换机器后自动恢复）
  restorePrefs();
});

// ===== 前端偏好云端同步（清缓存自动恢复） =====
const SYNC_PREF_KEYS = ["wcs-hotkey-mapping", "wcs-hidden-menus", "wcs-theme", "wcs-page-state", "wcs-sidebar-collapsed"];
let prefsSyncTimer: ReturnType<typeof setTimeout> | null = null;

/** 防抖：把 localStorage 中的偏好全量同步到后端 */
function schedulePrefsSync() {
  if (prefsSyncTimer) clearTimeout(prefsSyncTimer);
  prefsSyncTimer = setTimeout(() => {
    const prefs: Record<string, string> = {};
    for (const k of SYNC_PREF_KEYS) {
      const v = localStorage.getItem(k);
      if (v != null) prefs[k] = v;
    }
    savePrefs(prefs).catch(() => { /* 后端不可用时静默，本地照常工作 */ });
  }, 800);
}

/** 从 localStorage 应用主题到页面 */
function applyThemeFromStorage() {
  const saved = localStorage.getItem("wcs-theme");
  const dark = saved === "dark";
  if (dark !== isDark.value) {
    isDark.value = dark;
    document.documentElement.setAttribute("data-theme", dark ? "dark" : "light");
    window.dispatchEvent(new CustomEvent("wcs-theme-changed"));
  }
}

/** 从 localStorage 恢复上次的页面和分屏状态 */
function applyPageStateFromStorage() {
  const pageState = localStorage.getItem(PAGE_STORAGE_KEY);
  if (!pageState) return;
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
    // 顶部 tab 由页面反推，保证与恢复出来的页面一致
    topTab.value = splitMode.value
      ? tabOfPage(activePane.value === "left" ? leftActive.value : rightActive.value)
      : tabOfPage(active.value);
  } catch { /* ignore corrupt state */ }
}

/** 启动时从后端拉取偏好并应用到本地（清缓存/换机器后自动恢复） */
async function restorePrefs() {
  try {
    const remote = await fetchPrefs();
    if (Object.keys(remote).length === 0) {
      // 后端还没有任何偏好 → 上传本地已有配置
      schedulePrefsSync();
      return;
    }
    let changed = false;
    for (const [k, v] of Object.entries(remote)) {
      if (localStorage.getItem(k) !== v) {
        localStorage.setItem(k, v);
        changed = true;
      }
    }
    if (!changed) return;
    // 远端配置覆盖本地后，重新应用到响应式状态
    applyThemeFromStorage();
    loadHotkeyMapping();
    loadHiddenMenus();
    loadSidebarState();
    applyPageStateFromStorage();
  } catch { /* 后端不可用：维持本地 */ }
}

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

// 偏好自动同步：界面配置变化（快捷键/隐藏菜单/主题/页面布局）防抖同步到后端
watch(
  [hotkeyMapping, hiddenMenus, isDark, active, splitMode, leftActive, rightActive, activePane, splitRatio, sidebarCollapsed],
  () => schedulePrefsSync(),
  { deep: true }
);

onUnmounted(() => {
  clearInterval(timer);
  if (healthTimer) clearInterval(healthTimer);
  document.removeEventListener("keydown", onKeydown);
});
</script>

<template>
  <!-- 初始化向导 -->
  <SetupWizard v-if="setupCheckDone && needsSetup" @done="onSetupDone" />
  <!-- 加载中（品牌首屏） -->
  <div v-else-if="!setupCheckDone" class="loading-splash">
    <WcsLogo :size="72" class="splash-logo" />
    <div class="splash-brand">
      <span class="splash-name"><i class="en">Z</i><i class="accent">C</i><i class="en">NEST</i><i class="cn">众仓</i></span>
      <span class="splash-sub">智能仓储控制系统</span>
    </div>
    <div class="splash-status">
      <Loader2 :size="15" class="spin" />
      <span>正在连接系统...</span>
    </div>
    <div class="splash-meta mono">v3.0 · Engine Ready</div>
  </div>
  <!-- 正常布局 -->
  <div v-else class="layout" :class="{ fullscreen: isFullscreen }">

    <!-- ===== 顶部导航（一级菜单 + 二级下拉） ===== -->
    <header class="topnav" :class="{ 'fullscreen-hide': isFullscreen }">
      <div class="brand" role="button" title="回到首页" @click="navigateTo('home')">
        <div class="logo"><WcsLogo :size="36" /></div>
        <div class="brand-txt">
          <strong><i class="en">Z</i><i class="accent">C</i><i class="en">NEST</i><i class="cn">众仓</i></strong>
          <span>智能仓储控制系统</span>
        </div>
      </div>

      <nav class="topnav-menu">
        <button
          v-for="t in topTabs"
          :key="t.key"
          class="top-tab"
          :class="{ active: topTab === t.key }"
          @click="switchTopTab(t.key)"
        >
          <component :is="t.icon" :size="15" />
          <span>{{ t.label }}</span>
        </button>
      </nav>

      <div class="topnav-actions">
        <span class="status-chip">
          <span class="dot" :class="{ on: connected, off: !connected && !checkingHealth, checking: checkingHealth }" />
          <span>
            <template v-if="checkingHealth">正在检测...</template>
            <template v-else-if="connected">服务连接正常</template>
            <template v-else>服务连接异常</template>
          </span>
        </span>
        <button class="act-btn" @click="toggleTheme" :title="isDark ? '切换亮色' : '切换暗色'">
          <Sun v-if="isDark" :size="16" />
          <Moon v-else :size="16" />
        </button>
        <button class="act-btn" :class="{ active: splitMode }" @click="toggleSplit" :title="splitMode ? '退出分屏' : '分屏模式'">
          <Columns2 :size="16" />
        </button>
        <button class="act-btn" @click="toggleFullscreen" :title="isFullscreen ? '退出全屏 (F11)' : '全屏模式 (F11)'">
          <Minimize v-if="isFullscreen" :size="16" />
          <Maximize v-else :size="16" />
        </button>
        <button class="act-btn" @click="menuConfigOpen = true" title="菜单配置">
          <Eye :size="16" />
        </button>
        <button class="act-btn" @click="hotkeyDrawerOpen = true" title="快捷键配置">
          <Keyboard :size="16" />
        </button>
        <span class="clock mono">
          <span class="clock-date">{{ clockDate }}</span>
          <span class="clock-time">
            <span class="clock-seg">{{ clockH }}</span><span class="clock-colon">:</span><span class="clock-seg">{{ clockM }}</span><span class="clock-colon">:</span><span class="clock-seg">{{ clockS }}</span>
          </span>
        </span>
      </div>
    </header>

    <!-- ===== 面包屑 ===== -->
    <div class="crumbbar" :class="{ 'fullscreen-hide': isFullscreen }">
      <template v-if="!splitMode">
        <span class="crumb-root">{{ topTabLabel }}</span>
        <template v-if="activeGroup">
          <span class="crumb-sep">/</span>
          <span class="crumb-group">{{ activeGroup.title }}</span>
        </template>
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

    <!-- ===== 主体：侧边栏 + 内容区 ===== -->
    <div class="main-body">
      <!-- 侧边二级菜单（首页不显示） -->
      <aside
        v-if="topTab !== 'home'"
        class="sidebar"
        :class="{ collapsed: sidebarCollapsed, 'fullscreen-hide': isFullscreen }"
      >
        <div v-for="x in sidebarGroups" :key="x.g.title" class="sidebar-group">
          <div class="sidebar-group-head">
            <component :is="x.g.icon" :size="13" />
            <span>{{ x.g.title }}</span>
          </div>
          <button
            v-for="it in x.items"
            :key="it.key"
            class="sidebar-item"
            :class="{
              active: isNavActive(it.key),
              'pane-left': splitMode && activePane === 'left' && leftActive === it.key,
              'pane-right': splitMode && activePane === 'right' && rightActive === it.key,
            }"
            :title="it.desc"
            @click="handleClick(it)"
          >
            <component :is="it.icon" :size="15" class="sidebar-item-icon" />
            <span class="sidebar-item-label">{{ it.label }}</span>
            <span v-if="navPaneDot(it.key)" class="sidebar-pane-dot">{{ navPaneDot(it.key) }}</span>
          </button>
        </div>
      </aside>

      <!-- 侧边栏折叠按钮 -->
      <button
        v-if="topTab !== 'home' && !isFullscreen"
        class="sidebar-toggle"
        :class="{ collapsed: sidebarCollapsed }"
        :title="sidebarCollapsed ? '展开侧边菜单' : '收起侧边菜单'"
        @click="toggleSidebar"
      >
        <PanelLeftClose v-if="!sidebarCollapsed" :size="15" />
        <PanelLeftOpen v-else :size="15" />
      </button>

      <!-- 内容区 -->
      <div v-if="!splitMode" class="content">
        <Transition name="page-slide" mode="out-in">
          <div :key="active" class="page-shell">
            <component :is="pages[active]" :title="activeLabel" />
          </div>
        </Transition>
      </div>
      <div v-else class="content-split">
        <div
          class="split-pane"
          :class="{ focused: activePane === 'left' }"
          :style="{ width: splitRatio + '%' }"
          @click="switchPane('left')"
        >
          <Transition name="page-slide" mode="out-in">
            <div :key="leftActive" class="page-shell">
              <component :is="pages[leftActive]" :title="leftLabel" />
            </div>
          </Transition>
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
          <Transition name="page-slide" mode="out-in">
            <div :key="rightActive" class="page-shell">
              <component :is="pages[rightActive]" :title="rightLabel" />
            </div>
          </Transition>
        </div>
      </div>
    </div>

    <!-- 全屏浮动退出按钮 -->
    <button v-if="isFullscreen" class="fullscreen-exit" @click="isFullscreen = false" title="退出全屏 (Esc)">
      <Minimize :size="18" />
      <span>退出全屏</span>
    </button>

    <!-- 快捷键配置抽屉 -->
    <HotkeyDrawer
      v-model:open="hotkeyDrawerOpen"
      :pages="allPageItems"
      @apply="applyHotkeyMapping"
    />

    <!-- 菜单显示配置抽屉 -->
    <MenuConfigDrawer
      v-model:open="menuConfigOpen"
      :groups="navGroups"
      @apply="applyHiddenMenus"
    />

  </div>
</template>

<style scoped>
.layout {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
}

/* ===== 顶部导航 ===== */
.topnav {
  position: relative;
  z-index: 60;
  flex-shrink: 0;
  height: 62px;
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 0 22px;
  background: var(--surface);
  opacity: 0.94;
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border);
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding-right: 0;
  height: 36px;
  flex-shrink: 0;
  border-radius: 10px;
  cursor: pointer;
  transition: opacity 0.15s;
}
.brand:hover {
  opacity: 0.85;
}
.logo {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: transparent;
}
.brand-txt {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}
.brand-txt strong {
  display: inline-flex;
  align-items: baseline;
  gap: 0;
  font-size: 15px;
  font-weight: 700;
  line-height: 1;
  color: var(--text);
}
.brand-txt strong i {
  font-style: normal;
}
.brand-txt strong .en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 16px;
  font-weight: 900;
  color: var(--text);
}
.brand-txt strong .accent {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 16px;
  font-weight: 900;
  color: #f97316;
}
.brand-txt strong .cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 1px;
  color: #f97316;
  margin-left: 5px;
}
.brand-txt span {
  font-size: 10.5px;
  color: var(--text-muted);
  letter-spacing: 0.5px;
}

/* 顶部一级 tab */
.topnav-menu {
  position: relative;
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  align-items: center;
  gap: 4px;
}
.top-tab {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 38px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  color: var(--text-2);
  font-size: 13.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.16s ease;
  white-space: nowrap;
}
.top-tab:hover {
  background: var(--surface-3);
  color: var(--text);
}
.top-tab.active {
  background: rgba(37, 99, 235, 0.1);
  color: var(--primary);
  font-weight: 600;
  border-color: rgba(37, 99, 235, 0.35);
}
.top-tab.active svg {
  color: var(--primary);
}

/* 右侧操作区 */
.topnav-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.status-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 30px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--surface-2);
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.act-btn {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text-2);
  cursor: pointer;
  padding: 0;
  transition: all 0.15s;
}
.act-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--surface-3);
}
.act-btn.active {
  color: #fff;
  background: var(--primary);
  border-color: var(--primary);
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

.clock {
  font-size: 13px;
  color: var(--text-2);
  background: var(--surface-2);
  border: 1px solid var(--border);
  padding: 3px 10px;
  border-radius: 999px;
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

/* ===== 面包屑 ===== */
.crumbbar {
  height: 34px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 22px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
  font-size: 12.5px;
}
.crumb-root {
  color: var(--text-muted);
}
.crumb-sep {
  color: var(--border-strong);
}
.crumb-group {
  color: var(--text-2);
}
.crumb-cur {
  color: var(--primary);
  font-weight: 600;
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

/* 二级菜单项上的 L/R 指示器 */
.nav-pane-dot {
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
.menu-item.pane-left .nav-pane-dot {
  background: var(--primary-soft);
  color: var(--primary);
}
.menu-item.pane-right .nav-pane-dot {
  background: var(--accent-soft, #ecfdf5);
  color: var(--accent, #059669);
}

/* ===== 主体（侧边栏 + 内容） ===== */
.main-body {
  position: relative;
  flex: 1;
  min-height: 0;
  display: flex;
}

/* ===== 侧边二级菜单 ===== */
.sidebar {
  width: 196px;
  flex-shrink: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 14px 10px 20px;
  border-right: 1px solid var(--border);
  background: var(--surface-2);
}
.sidebar-group {
  margin-bottom: 16px;
}
.sidebar-group:last-child {
  margin-bottom: 0;
}
.sidebar-group-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px 7px;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.8px;
  color: var(--text-muted);
}
.sidebar-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  color: var(--text-2);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: all 0.15s ease;
}
.sidebar-item:hover {
  background: var(--surface-3);
  color: var(--text);
}
.sidebar-item.active {
  background: rgba(37, 99, 235, 0.1);
  border-color: rgba(37, 99, 235, 0.3);
  color: var(--primary);
  font-weight: 600;
}
.sidebar-item-icon {
  flex-shrink: 0;
}
.sidebar-item.active .sidebar-item-icon {
  color: var(--primary);
}
.sidebar-item-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sidebar-pane-dot {
  flex-shrink: 0;
  font-size: 9.5px;
  font-weight: 700;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--primary);
  color: #fff;
}

/* 侧边栏收起：宽度收缩为 0，空间让给内容区 */
.sidebar.collapsed {
  width: 0;
  padding: 0;
  border-right: none;
  overflow: hidden;
}

/* 侧边栏折叠按钮（半挂于侧边栏右缘，收起后贴左缘） */
.sidebar-toggle {
  position: absolute;
  z-index: 40;
  left: 196px;
  top: 50%;
  transform: translateY(-50%);
  width: 22px;
  height: 46px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-left: none;
  border-radius: 0 10px 10px 0;
  background: linear-gradient(180deg, var(--surface-2), var(--surface-3));
  color: var(--text-2);
  cursor: pointer;
  padding: 0;
  transition: left 0.18s ease, color 0.15s, border-color 0.15s, background 0.15s, box-shadow 0.15s;
}
.sidebar-toggle svg {
  transition: transform 0.18s ease;
}
.sidebar-toggle:hover {
  color: #fff;
  border-color: var(--primary);
  background: linear-gradient(135deg, #2563eb, #38bdf8);
  box-shadow: 0 3px 12px var(--primary-soft);
}
.sidebar-toggle:hover svg {
  transform: scale(1.12);
}
/* 收起后贴左缘，把手朝外，圆角反向 */
.sidebar-toggle.collapsed {
  left: 0;
  border: 1px solid var(--border);
  border-right: none;
  border-radius: 10px 0 0 10px;
}
.sidebar-toggle.collapsed:hover {
  border-right-color: var(--primary);
}
/* 尊重系统减弱动效设置 */
@media (prefers-reduced-motion: reduce) {
  .sidebar-toggle,
  .sidebar-toggle svg {
    transition: none;
  }
}

/* ===== 内容区 ===== */
.content {
  flex: 1;
  min-width: 0;
  min-height: 0;
  padding: 18px 22px;
  /* 内容超宽/超高时出现滚动条可拖动查看（如库位网格视图在窄视口下会超出内容区） */
  overflow: auto;
}

/* ===== 页面切换过渡：新页从左滑入，旧页继续向右淡出（整体左→右） ===== */
.page-shell {
  height: 100%;
}
.page-slide-enter-active {
  transition:
    opacity 0.24s cubic-bezier(0.22, 0.61, 0.36, 1),
    transform 0.24s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.page-slide-leave-active {
  transition: opacity 0.14s ease-in, transform 0.14s ease-in;
}
.page-slide-enter-from {
  opacity: 0;
  transform: translateX(-24px);
}
.page-slide-leave-to {
  opacity: 0;
  transform: translateX(12px);
}
@media (prefers-reduced-motion: reduce) {
  .page-slide-enter-active,
  .page-slide-leave-active {
    transition: opacity 0.15s linear;
  }
  .page-slide-enter-from,
  .page-slide-leave-to {
    transform: none;
  }
}

/* ===== 分屏模式 ===== */
.content-split {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  overflow: hidden;
}
.split-pane {
  min-width: 0;
  /* 分屏后栏宽减半，库位网格等宽内容会超出栏宽，需允许横向滚动查看全貌 */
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

/* ===== 全屏模式 ===== */
.layout.fullscreen {
  position: fixed;
  inset: 0;
  z-index: 999;
  background: var(--bg);
}
.layout.fullscreen .content,
.layout.fullscreen .content-split {
  padding: 0;
}
.fullscreen-hide {
  display: none !important;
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

/* ===== 初始化加载屏（品牌首屏） ===== */
.loading-splash {
  position: relative;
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
.splash-logo {
  animation: breath 2.4s ease-in-out infinite;
  filter: drop-shadow(0 8px 20px var(--primary-soft));
}
@keyframes breath {
  0%, 100% { transform: scale(1); opacity: 1; }
  50% { transform: scale(1.05); opacity: 0.92; }
}
.splash-brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
}
.splash-name {
  display: inline-flex;
  align-items: baseline;
  gap: 0;
  font-size: 21px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: var(--text);
}
.splash-name i {
  font-style: normal;
}
.splash-name .en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 23px;
  font-weight: 900;
  color: var(--text);
}
.splash-name .accent {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 23px;
  font-weight: 900;
  color: #f97316;
}
.splash-name .cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 2px;
  margin-left: 8px;
  color: #f97316;
}
.splash-sub {
  font-size: 12px;
  letter-spacing: 3px;
  color: var(--text-muted);
  text-transform: uppercase;
}
.splash-status {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
  font-size: 13px;
  color: var(--text-2);
}
.splash-meta {
  position: absolute;
  bottom: 28px;
  left: 0;
  right: 0;
  text-align: center;
  font-size: 11px;
  letter-spacing: 1.5px;
  color: var(--text-muted);
  opacity: 0.85;
}
.spin {
  animation: spin 1s linear infinite;
  color: var(--primary);
}
@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
