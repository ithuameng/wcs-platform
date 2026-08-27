<script setup lang="ts">
import { ref, computed, watch, nextTick, onMounted, onUnmounted } from "vue";
import { provideCrossHighlight } from "./composables/useCrossHighlight";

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
  Cpu,
  ChevronDown,
  ArrowRight,
  Keyboard,
  Sparkles,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import HotkeyDrawer from "@/components/HotkeyDrawer.vue";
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
import IoMonitor from "@/views/plc/IoMonitor.vue";
import AlarmCenter from "@/views/plc/AlarmCenter.vue";
import PlcDashboard from "@/views/plc/PlcDashboard.vue";
import AuditLog from "@/views/plc/AuditLog.vue";
import SceneManage from "@/views/scene/SceneManage.vue";
import CustomStrategy from "@/views/scene/CustomStrategy.vue";
import { getSetupStatus } from "@/api/setup";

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
  | "customStrategy";

interface NavItem {
  key: PageKey;
  label: string;
  desc: string;
  icon: any;
  url?: string;
  section?: string;
}

interface NavGroup {
  title: string;
  icon: any;
  tone: string;
  tone2: string;
  toneSoft: string;
  items: NavItem[];
}

const navGroups: NavGroup[] = [
  {
    title: "总览",
    icon: Home,
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "home", label: "首页", desc: "运营态势与系统总览", icon: LayoutDashboard },
      { key: "twin", label: "3D 数字孪生", desc: "三维仓储数字孪生", icon: Box },
    ],
  },
  {
    title: "库位",
    icon: LayoutGrid,
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "grid", label: "网格视图", desc: "库位三维网格总览", icon: LayoutGrid },
      { key: "table", label: "表格管理", desc: "库位明细与批量维护", icon: Table2 },
    ],
  },
  {
    title: "任务",
    icon: Activity,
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
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "sceneManage", label: "场景配置", desc: "业务场景编排", icon: Braces },
      { key: "customStrategy", label: "自定义策略", desc: "策略脚本编写", icon: Puzzle },
      { key: "plugin", label: "策略插件", desc: "插件化管理与部署", icon: Package },
    ],
  },
  {
    title: "设备",
    icon: Cpu,
    tone: "#2563eb",
    tone2: "#38bdf8",
    toneSoft: "rgba(37, 99, 235, 0.1)",
    items: [
      { key: "plcProduct", label: "产品物模型", desc: "产品与物料模型", icon: Boxes, section: "管理" },
      { key: "plcDevice", label: "设备管理", desc: "PLC 设备台账", icon: Router, section: "管理" },
      { key: "plcVariable", label: "变量点表", desc: "寄存器与点位映射", icon: ListTree, section: "管理" },
      { key: "plcRule", label: "规则引擎", desc: "告警与联动规则", icon: Workflow, section: "管理" },
      { key: "plcIo", label: "IO 监控", desc: "实时点位信号监控", icon: PlugZap, section: "运行监控" },
      { key: "plcDashboard", label: "监控看板", desc: "设备运行监控看板", icon: LayoutDashboard, section: "运行监控" },
      { key: "plcAlarm", label: "告警中心", desc: "告警集中处理", icon: BellRing, section: "运行监控" },
      { key: "auditLog", label: "审计日志", desc: "操作审计留痕", icon: FileClock, section: "运行监控" },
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
  plcIo: IoMonitor,
  plcAlarm: AlarmCenter,
  plcDashboard: PlcDashboard,
  auditLog: AuditLog,
  sceneManage: SceneManage,
  customStrategy: CustomStrategy,
};

const active = ref<PageKey>("home");
const activeLabel = computed(() => {
  for (const g of navGroups)
    for (const it of g.items) if (it.key === active.value) return it.label;
  return "";
});

function navigateTo(key: PageKey) {
  if (splitMode.value) {
    if (activePane.value === "left") leftActive.value = key;
    else rightActive.value = key;
  } else {
    active.value = key;
  }
}

function handleClick(it: NavItem) {
  closeMenu();
  if (it.url) {
    window.open(it.url, "_blank");
    return;
  }
  navigateTo(it.key);
}

const clockDate = ref('');
const clockH = ref('00');
const clockM = ref('00');
const clockS = ref('00');
let timer: ReturnType<typeof setInterval>;

const isDark = ref(false);
const connected = ref(false);
const checkingHealth = ref(true);

// ===== 每日彩蛋语 =====
const EGG_QUOTES = [
  "出库一时爽，蓄单两行泪",
  "叉车技术哪家强，AGV 永不疲劳",
  "今日目标：让每一台 AGV 都有单可跑",
  "仓库最浪漫的事：货位永远精准",
  "空架就位，万事俱备",
  "库位千万个，准确第一个",
  "搬运 AGV：我跑的每一步都算数",
  "策略链通畅，心情也通畅",
  "潜伏 AGV 永远在你看不到的地方努力",
  "0 积压 0 等待 0 告警——不可能，但值得追",
  "货架会折旧，但快乐不会",
  "滴~ 今日份任务已送达",
  "系统稳定运行中，请保持投喂",
  "今夜星光灿烂，任务全部完结",
  "补空架是最暖的待办",
  "AGV 充电两小时，工作一整天",
  "货位编号千千万，我一眼就能找到你",
  "空库位是今天的隐藏彩蛋",
  "调度中心说：路况不佳？绕行，我来安排",
  "别急，你的任务正在排队的路上",
  "忙归忙，别忘了给 AGV 充满电",
  "今天也在为「零差错」而搬砖",
  "你的每一次入库，都是货位的仪式感",
  "系统提示：仓库运转良好，人生可以躺平",
  "移库一时爽，一直移库一直爽",
  "库容预警？那是仓库在提醒你该出货了",
  "补空架补的不是空架，是安全感",
  "叉车不会累，但我会——开个玩笑，AGV 真不会累",
  "数据会说话：今天又是充实的一天",
  "调度算法在线，仓库永不堵车",
  "蓄单池的水位，就是仓库的心情",
  "库位是仓库的呼吸，流通起来才顺畅",
  "别问仓库有多大，问就是：还有一格",
  "少一件损耗，多一分欢喜",
  "愿你货如轮转，心若天晴",
  "深夜的仓库，也有 AGV 为你守候",
  "今日省下的每一秒，都是明日准点的底气",
  "呆滞库存说：我不是没用，我在等一个买家",
  "盘点无忧，账实相符，乃仓库第一幸事",
  "收货顺利，发货丝滑，中间全是好心情",
  "库位利用率创新高？那是我们共同的骄傲",
  "用最稳的调度，装最满的库",
  "一车一库一位，一生一世一单",
  "仓储人最懂：空间是稀缺资源",
  "让我看看，今天是哪台 AGV 又没抢到任务",
  "WCS 的灵魂是调度，调度的心跳是任务",
  "每个货位都有名字，就像每份努力都值得被记住",
  "让货物找到家，让订单不迷路",
  "系统在线，快乐加倍，今日无 bug",
  "策略链一环扣一环，环环都是 KPI",
];
const EGG_KEY = "wcs-egg-quote";
const eggIndex = ref(-1);

/** 本地日期字符串 YYYY-MM-DD（避免 toISOString 的时区偏移） */
function todayStr(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

/** 按日期生成伪随机种子，保证同一天首次展示稳定 */
function eggDaySeed(): number {
  const d = new Date();
  return (d.getFullYear() * 10000 + (d.getMonth() + 1) * 100 + d.getDate()) % EGG_QUOTES.length;
}

const eggQuote = computed(() => {
  if (!connected.value) return "红灯亮起，我假装没看见";
  if (eggIndex.value < 0) return EGG_QUOTES[eggDaySeed()];
  return EGG_QUOTES[eggIndex.value % EGG_QUOTES.length];
});

/** 点击换一句：记住当天进度，跨天自动重置 */
function nextEgg() {
  const base = eggIndex.value < 0 ? eggDaySeed() : eggIndex.value;
  eggIndex.value = base + 1;
  try {
    localStorage.setItem(EGG_KEY, `${todayStr()}|${eggIndex.value}`);
  } catch { /* ignore */ }
}

// 恢复当天已切换过的进度
try {
  const raw = localStorage.getItem(EGG_KEY);
  if (raw) {
    const [day, idx] = raw.split("|");
    if (day === todayStr()) eggIndex.value = Number(idx) || -1;
  }
} catch { /* ignore */ }

// 每 3 分钟自动换一句彩蛋
let eggTimer: ReturnType<typeof setInterval> | null = null;
onMounted(() => {
  eggTimer = setInterval(nextEgg, 3 * 60 * 1000);
});
onUnmounted(() => {
  if (eggTimer) clearInterval(eggTimer);
});

// ===== 快捷键配置 =====
const HOTKEY_STORAGE_KEY = "wcs-hotkey-mapping";
const hotkeyMapping = ref<Record<string, string>>({});
const hotkeyDrawerOpen = ref(false);

const allPageItems = computed(() => {
  const items: { key: string; label: string; desc: string; icon: any }[] = [];
  for (const g of navGroups) {
    for (const it of g.items) {
      items.push({ key: it.key, label: it.label, desc: it.desc, icon: it.icon });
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

// ===== 顶部一级/二级菜单 =====
const openGroup = ref<string | null>(null);
const menuRef = ref<HTMLElement | null>(null);
const panelRef = ref<HTMLElement | null>(null);
const panelLeft = ref(0);
const PANEL_W = 400;
const menuPanel = computed(() => navGroups.find(g => g.title === openGroup.value) ?? null);

const activeGroup = computed(() =>
  navGroups.find(g => g.items.some(it => isNavActive(it.key))) ?? null
);

let hoverTimer: ReturnType<typeof setTimeout> | null = null;
let closeTimer: ReturnType<typeof setTimeout> | null = null;

function clearMenuTimers() {
  if (hoverTimer) { clearTimeout(hoverTimer); hoverTimer = null; }
  if (closeTimer) { clearTimeout(closeTimer); closeTimer = null; }
}

function positionPanel(btn?: HTMLElement) {
  const nav = menuRef.value;
  if (btn && nav) {
    // 宽度已自适应：读面板真实宽度定位，避免固定 400px 导致窄面板位置偏移
    const w = panelRef.value ? panelRef.value.offsetWidth : PANEL_W;
    let left = btn.offsetLeft;
    const maxLeft = nav.clientWidth - w - 8;
    if (left + w > nav.clientWidth - 8) left = Math.max(8, maxLeft);
    panelLeft.value = left;
  }
}

function openMenu(title: string, btn?: HTMLElement) {
  openGroup.value = title;
  // 等面板按新内容渲染完成后再定位，保证 offsetWidth 是自适应后的真实宽度
  nextTick(() => positionPanel(btn));
}

function toggleMenu(title: string, e?: MouseEvent) {
  clearMenuTimers();
  openMenu(title, e?.currentTarget as HTMLElement | undefined);
}

function onTriggerEnter(title: string, e: MouseEvent) {
  clearMenuTimers();
  if (openGroup.value === title) return;
  const btn = e.currentTarget as HTMLElement;
  hoverTimer = setTimeout(() => openMenu(title, btn), 90);
}

function scheduleClose() {
  clearMenuTimers();
  closeTimer = setTimeout(() => { openGroup.value = null; }, 180);
}

function closeMenu() {
  clearMenuTimers();
  openGroup.value = null;
}
function onDocClick(e: MouseEvent) {
  const el = menuRef.value;
  if (el && !el.contains(e.target as Node)) openGroup.value = null;
}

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
  if (hotkeyDrawerOpen.value) return;

  if (e.key === "Escape") {
    if (openGroup.value) openGroup.value = null;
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
  // 点击外部关闭菜单
  document.addEventListener("click", onDocClick);
  // 初始化向导检测
  checkSetup();
  // 加载快捷键配置
  loadHotkeyMapping();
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
  document.removeEventListener("click", onDocClick);
});
</script>

<template>
  <!-- 初始化向导 -->
  <SetupWizard v-if="setupCheckDone && needsSetup" @done="onSetupDone" />
  <!-- 加载中（品牌首屏） -->
  <div v-else-if="!setupCheckDone" class="loading-splash">
    <WcsLogo :size="72" class="splash-logo" />
    <div class="splash-brand">
      <span class="splash-name"><i class="en">ZCNEST</i><i class="cn">众仓</i></span>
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
          <strong><i class="en">ZCNEST</i><i class="cn">众仓</i></strong>
          <span>智能仓储控制系统</span>
        </div>
      </div>

      <nav ref="menuRef" class="topnav-menu" @mouseenter="clearMenuTimers" @mouseleave="scheduleClose">
        <button
          v-for="g in navGroups"
          :key="g.title"
          class="menu-trigger"
          :class="{ active: activeGroup === g, open: openGroup === g.title }"
          :style="activeGroup === g || openGroup === g.title
            ? { '--tg': g.tone, '--tg2': g.tone2, '--tgs': g.toneSoft }
            : {}"
          @click="toggleMenu(g.title, $event)"
          @mouseenter="onTriggerEnter(g.title, $event)"
        >
          <component :is="g.icon" :size="16" />
          <span>{{ g.title }}</span>
          <ChevronDown :size="14" class="chev" />
        </button>

        <transition name="menu-drop">
          <div
            v-if="menuPanel"
            ref="panelRef"
            class="menu-panel"
            :style="{
              left: panelLeft + 'px',
              '--accent': menuPanel.tone,
              '--accent-2': menuPanel.tone2,
              '--accent-soft': menuPanel.toneSoft,
            }"
          >
            <div class="menu-panel-grid" :class="{ 'two-col': menuPanel.items.length > 5 }">
              <template v-for="(it, idx) in menuPanel.items" :key="it.key">
                <div
                  v-if="it.section && (idx === 0 || menuPanel.items[idx - 1].section !== it.section)"
                  class="menu-item-section"
                >
                  {{ it.section }}
                </div>
                <button
                  class="menu-item"
                  :class="{
                    active: isNavActive(it.key),
                    'pane-left': splitMode && activePane === 'left' && leftActive === it.key,
                    'pane-right': splitMode && activePane === 'right' && rightActive === it.key,
                  }"
                  @click="handleClick(it)"
                >
                  <span class="menu-item-icon"><component :is="it.icon" :size="18" /></span>
                  <span class="menu-item-txt">
                    <span class="menu-item-label">
                      {{ it.label }}
                      <span v-if="navPaneDot(it.key)" class="nav-pane-dot">{{ navPaneDot(it.key) }}</span>
                    </span>
                    <span class="menu-item-desc">{{ it.desc }}</span>
                  </span>
                  <ArrowRight :size="14" class="menu-item-arrow" />
                </button>
              </template>
            </div>
          </div>
        </transition>
      </nav>

      <div class="topnav-actions">
        <span class="egg-chip" @click="nextEgg">
          <Sparkles :size="13" />
          <span class="egg-text">{{ eggQuote }}</span>
        </span>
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
        <span class="crumb-root">运营视图</span>
        <span class="crumb-sep">/</span>
        <span class="crumb-group">{{ activeGroup?.title ?? "" }}</span>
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

    <!-- ===== 内容区 ===== -->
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
  gap: 5px;
  font-size: 15px;
  font-weight: 700;
  line-height: 1;
  color: #f97316;
}
.brand-txt strong i {
  font-style: normal;
}
.brand-txt strong .en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 16px;
  font-weight: 900;
  color: #f97316;
}
.brand-txt strong .cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 1px;
}
.brand-txt span {
  font-size: 10.5px;
  color: var(--text-muted);
  letter-spacing: 0.5px;
}

/* 一级菜单 */
.topnav-menu {
  position: relative;
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  align-items: center;
  gap: 4px;
}
.menu-trigger {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 38px;
  padding: 0 14px;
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
.menu-trigger:hover {
  background: var(--surface-3);
  color: var(--text);
}
.menu-trigger.active {
  background: var(--tgs);
  color: var(--tg);
  font-weight: 600;
  box-shadow: inset 0 0 0 1px var(--tgs);
}
.menu-trigger.active svg {
  color: var(--tg);
}
.menu-trigger.open {
  background: var(--surface-3);
  color: var(--tg);
  border-color: var(--tg);
}
.menu-trigger .chev {
  color: var(--text-muted);
  transition: transform 0.2s ease;
}
.menu-trigger.open .chev {
  transform: rotate(180deg);
  color: var(--tg);
}

/* 二级下拉面板 */
.menu-panel {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: auto;
  width: max-content;
  min-width: 220px;
  max-width: 460px;
  z-index: 70;
  padding: 14px 18px 16px;
  background: var(--surface);
  backdrop-filter: blur(18px);
  border: 1px solid var(--border);
  border-radius: 16px;
  box-shadow: var(--shadow-lg);
  cursor: default;
  overflow: hidden;
}
[data-theme="dark"] .menu-panel {
  background: rgba(21, 28, 44, 0.96);
}
.menu-panel::before {
  content: '';
  position: absolute;
  top: 0;
  left: 18px;
  right: 18px;
  height: 3px;
  border-radius: 0 0 3px 3px;
  background: linear-gradient(90deg, var(--accent), var(--accent-2));
  opacity: 0.9;
}

.menu-panel-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 6px;
  padding: 2px;
}
.menu-panel-grid.two-col {
  grid-template-columns: 1fr 1fr;
}
.menu-item-section {
  grid-column: 1 / -1;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.8px;
  color: var(--text-muted);
  text-transform: uppercase;
  padding: 8px 8px 0;
}
.menu-item-section:first-child {
  padding-top: 0;
}

.menu-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: 11px;
  background: transparent;
  color: var(--text-2);
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: all 0.16s ease;
}
.menu-item:hover {
  background: var(--surface-3);
  border-color: var(--border);
  color: var(--text);
}
.menu-item:hover .menu-item-icon {
  background: var(--accent-soft);
  color: var(--accent);
  transform: scale(1.06);
}
.menu-item.active {
  background: var(--accent-soft);
  border-color: var(--accent);
}
.menu-item.active::before {
  content: '';
  position: absolute;
  left: -2px;
  top: 50%;
  transform: translateY(-50%);
  width: 3px;
  height: 22px;
  border-radius: 2px;
  background: var(--accent);
}
.menu-item-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  background: var(--surface-3);
  color: var(--text-muted);
  transition: all 0.18s ease;
}
.menu-item.active .menu-item-icon {
  background: var(--accent-soft);
  color: var(--accent);
}
.menu-item-txt {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.menu-item-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text);
}
.menu-item.active .menu-item-label {
  color: var(--accent);
}
.menu-item-desc {
  font-size: 11.5px;
  color: var(--text-muted);
}
.menu-item-arrow {
  margin-left: auto;
  opacity: 0;
  transform: translateX(-4px);
  transition: all 0.16s ease;
  color: var(--text-muted);
  flex-shrink: 0;
}
.menu-item:hover .menu-item-arrow {
  opacity: 1;
  transform: translateX(0);
  color: var(--accent);
}

/* 下拉动画 */
.menu-drop-enter-active,
.menu-drop-leave-active {
  transition: opacity 0.16s ease, transform 0.16s ease;
}
.menu-drop-enter-from,
.menu-drop-leave-to {
  opacity: 0;
  transform: translateY(-8px);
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
.egg-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  max-width: 320px;
  padding: 0 12px;
  border: 1px dashed var(--border);
  border-radius: 999px;
  background: linear-gradient(135deg, rgba(249, 115, 22, 0.08), rgba(168, 85, 247, 0.08));
  font-size: 12px;
  color: var(--text-2);
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.15s;
}
.egg-chip:hover {
  border-color: var(--primary);
  border-style: solid;
  color: var(--text);
  transform: translateY(-1px);
}
.egg-chip svg {
  color: #f97316;
  flex-shrink: 0;
}
.egg-text {
  overflow: hidden;
  text-overflow: ellipsis;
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

/* ===== 内容区 ===== */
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
  gap: 8px;
  font-size: 21px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: #f97316;
}
.splash-name i {
  font-style: normal;
}
.splash-name .en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 23px;
  font-weight: 900;
  color: #f97316;
}
.splash-name .cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 2px;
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
