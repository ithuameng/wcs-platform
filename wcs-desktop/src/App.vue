<script setup lang="ts">
import { ref, reactive, computed, watch, nextTick, onMounted, onUnmounted } from "vue";
import { provideCrossHighlight } from "./composables/useCrossHighlight";
import { providePlcNav } from "./composables/usePlcNav";
import { provideExceptionNav } from "./composables/useExceptionNav";
import { provideSplitNav } from "./composables/useSplitNav";
import { useNotificationCenter } from "./composables/useNotificationCenter";
import { ALARM_LEVEL_META } from "./types/plc";

import {
  LayoutGrid,
  Table2,
  Activity,
  AlertTriangle,
  SlidersHorizontal,
  Layers,
  History,
  ScrollText,
  Download,
  Webhook,
  Boxes,
  ArrowRightLeft,
  Home,
  Sun,
  Moon,
  Columns2,
  FlaskConical,
  BarChart3,
  Router,
  ListTree,
  Workflow,
  BellRing,
  Bell,
  ArrowRight,
  CheckCircle2,
  LayoutDashboard,
  Braces,
  Cpu,
  Keyboard,
  Eye,
  Menu,
  X,
  PanelLeftClose,
  PanelLeftOpen,
  Upload,
  FileSearch,
  KeyRound,
  LogOut,
  Ticket,
  Loader2,
  Wrench,
  ChevronDown,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import { getToken } from "@/api/http";
import { me, changePassword as apiChangePassword, logout as apiLogout } from "@/api/auth";
import HotkeyDrawer from "@/components/HotkeyDrawer.vue";
import RegisterCodeDialog from "@/components/RegisterCodeDialog.vue";
import MenuConfigDrawer from "@/components/MenuConfigDrawer.vue";
import Modal from "@/components/Modal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { toast } from "@/composables/useToast";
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
import AuditLog from "@/views/AuditLog.vue";
import Login from "@/views/Login.vue";
import DeviceManage from "@/views/plc/DeviceManage.vue";
import VariableManage from "@/views/plc/VariableManage.vue";
import ProductManage from "@/views/plc/ProductManage.vue";
import RuleManage from "@/views/plc/RuleManage.vue";
import AlarmCenter from "@/views/plc/AlarmCenter.vue";
import PlcDashboard from "@/views/plc/PlcDashboard.vue";
import SceneManage from "@/views/scene/SceneManage.vue";
import SystemUpdate from "@/views/SystemUpdate.vue";
import LogViewer from "@/views/LogViewer.vue";
import ExceptionCenter from "@/views/ExceptionCenter.vue";
import { fetchPrefs, savePrefs } from "@/api/prefs";

type PageKey =
  | "home"
  | "grid"
  | "table"
  | "monitor"
  | "exception"
  | "control"
  | "pool"
  | "history"
  | "apilog"
  | "callback"
  | "aisleDock"
  | "zoneType"
  | "trace"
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
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
    items: [
      { key: "grid", label: "网格视图", desc: "库位三维网格总览", icon: LayoutGrid },
      { key: "table", label: "表格管理", desc: "库位明细与批量维护", icon: Table2 },
    ],
  },
  {
    title: "任务",
    icon: Activity,
    tab: "ops",
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
    items: [
      { key: "monitor", label: "任务监控", desc: "实时任务执行追踪", icon: Activity },
      { key: "exception", label: "异常中心", desc: "任务异常单查询与处置", icon: AlertTriangle },
      { key: "pool", label: "蓄单池", desc: "订单蓄集与批量编排", icon: Layers },
    ],
  },
  {
    title: "配置",
    icon: SlidersHorizontal,
    tab: "ops",
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
    items: [
      { key: "aisleDock", label: "接驳位配置", desc: "巷道接驳位绑定", icon: ArrowRightLeft },
      { key: "zoneType", label: "库区类型", desc: "库区分类与状态约束", icon: Boxes },
    ],
  },
  {
    title: "记录",
    icon: History,
    tab: "ops",
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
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
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
    items: [
      { key: "sceneManage", label: "场景配置", desc: "业务场景编排", icon: Braces },
    ],
  },
  {
    title: "管理",
    icon: Boxes,
    tab: "device",
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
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
    tone: "var(--primary)",
    tone2: "var(--accent)",
    toneSoft: "var(--primary-soft)",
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
  exception: ExceptionCenter,
  control: ControlPanel,
  pool: OrderPool,
  history: TaskHistory,
  apilog: ApiLog,
  callback: CallbackRecord,
  aisleDock: AisleDockConfig,
  zoneType: ZoneTypeManage,
  trace: StrategyTraceViewer,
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

/** 各顶部 tab 的固定默认页面：点击 tab 时始终落到该页面 */
const tabDefaultPage: Record<string, PageKey> = { ops: "grid", device: "plcProduct" };

function navigateTo(key: PageKey) {
  // 同步顶部 tab：快捷键、跨组件跳转等入口都能自动切到正确的 tab
  const t = tabOfPage(key);
  topTab.value = t;

  if (splitMode.value) {
    if (activePane.value === "left") leftActive.value = key;
    else rightActive.value = key;
  } else {
    active.value = key;
  }
}

/** 首页功能地图跳转：复用菜单导航逻辑（自动同步顶部 tab / 分屏当前窗格） */
function navigateFromHome(key: string) {
  if (pages[key as PageKey]) navigateTo(key as PageKey);
}

function handleClick(it: NavItem) {
  if (it.url) {
    window.open(it.url, "_blank");
    return;
  }
  navigateTo(it.key);
  if (isMobile.value) mobileSidebarOpen.value = false;
}

/** 切换顶部 tab：落到该 tab 的固定默认页面，默认页被隐藏时兜底到首个可见菜单项 */
function switchTopTab(key: TopTabKey) {
  topTab.value = key;
  if (key === "home") {
    navigateTo("home");
    return;
  }
  const def = tabDefaultPage[key];
  if (def && !hiddenMenus.value.has(def)) {
    navigateTo(def);
    return;
  }
  const first = sidebarGroups.value.find(x => x.g.tab === key)?.items[0];
  if (first) navigateTo(first.key);
}

const isDark = ref(false);

// ===== 登录门控 =====
const loggedIn = ref(!!getToken());

// ===== 当前用户信息 + 顶栏用户菜单 =====
const currentUser = ref<{ username: string; displayName: string } | null>(null);
const userMenuOpen = ref(false);
/** 顶栏「工具」下拉菜单 */
const toolsMenuOpen = ref(false);

/** 头像字符：取姓名/用户名首字符 */
const avatarChar = computed(() => {
  const n = currentUser.value?.displayName || currentUser.value?.username || "";
  return n.trim().charAt(0).toUpperCase() || "U";
});

/** 点击用户区/工具菜单以外任意位置时收起 */
function onDocClick(e: MouseEvent) {
  const el = e.target as HTMLElement | null;
  if (userMenuOpen.value && (!el || !el.closest(".user-chip-wrap"))) userMenuOpen.value = false;
  if (toolsMenuOpen.value && (!el || !el.closest(".tools-wrap"))) toolsMenuOpen.value = false;
  if (bellOpen.value && (!el || !el.closest(".bell-wrap"))) closeBellNow();
}

async function loadCurrentUser() {
  try {
    currentUser.value = await me();
  } catch {
    currentUser.value = null; // 401 由 http.ts 统一跳登录
  }
}

watch(loggedIn, (v) => {
  userMenuOpen.value = false;
  pwdDialogOpen.value = false;
  regCodeDialogOpen.value = false;
  if (v) loadCurrentUser();
  else currentUser.value = null;
});

// 刷新页面时 token 仍在（loggedIn 初始即 true，watch 不触发），需单独恢复用户信息
onMounted(() => {
  if (loggedIn.value) loadCurrentUser();
});

function handleLogout() {
  userMenuOpen.value = false;
  apiLogout().catch(() => { /* 无状态登出，前端丢弃 token 即可 */ });
  loggedIn.value = false;
}

// ===== 注册码弹窗（仅 admin 可见，后端二次校验） =====
const regCodeDialogOpen = ref(false);
const isAdmin = computed(() => (currentUser.value?.username || "").toLowerCase() === "admin");

function openRegCodeDialog() {
  userMenuOpen.value = false;
  regCodeDialogOpen.value = true;
}

// ===== 修改密码弹窗 =====
const pwdDialogOpen = ref(false);
const pwdOld = ref("");
const pwdNew = ref("");
const pwdConfirm = ref("");
const pwdLoading = ref(false);

function openPwdDialog() {
  userMenuOpen.value = false;
  pwdOld.value = "";
  pwdNew.value = "";
  pwdConfirm.value = "";
  pwdDialogOpen.value = true;
}

async function submitChangePassword() {
  if (pwdLoading.value) return;
  if (!pwdOld.value || !pwdNew.value || !pwdConfirm.value) {
    toast("error", "请填写完整");
    return;
  }
  if (pwdNew.value.length < 6 || pwdNew.value.length > 32) {
    toast("error", "新密码长度需为 6~32 位");
    return;
  }
  if (pwdNew.value !== pwdConfirm.value) {
    toast("error", "两次输入的新密码不一致");
    return;
  }
  if (pwdNew.value === pwdOld.value) {
    toast("error", "新密码不能与旧密码相同");
    return;
  }
  pwdLoading.value = true;
  try {
    await apiChangePassword(pwdOld.value, pwdNew.value); // 成功后新 token 已在 api 内替换
    toast("success", "密码已修改");
    pwdDialogOpen.value = false;
  } catch (e: any) {
    toast("error", e?.response?.data?.message || e?.message || "修改失败，请稍后重试");
  } finally {
    pwdLoading.value = false;
  }
}

function onAuthExpired() {
  loggedIn.value = false;
}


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

// ===== 服务更新弹框 =====
const systemUpdateOpen = ref(false);
/** 上传/重启期间锁定弹框，禁止关闭 */
const systemUpdateBusy = ref(false);

// ===== 日志查看弹框 =====
const logViewerOpen = ref(false);
const controlOpen = ref(false);

// ===== 仿真实验室弹框 =====
const simulationLabOpen = ref(false);

// ===== 操作审计弹框 =====
const auditLogOpen = ref(false);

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

// split-nav: 任务监控「定位关联库位」请求固定分屏（左任务监控 / 右网格视图）
provideSplitNav(
  (left, right) => {
    if (isMobile.value) return; // 手机端不支持分屏，仅保留高亮
    if (!pages[left as PageKey] || !pages[right as PageKey]) return;
    active.value = left as PageKey;
    leftActive.value = left as PageKey;
    rightActive.value = right as PageKey;
    activePane.value = "left";
    splitMode.value = true;
    topTab.value = tabOfPage(left as PageKey);
    // 分屏优先给网格让出宽度，侧边栏收起（与手动折叠共用同一持久化 key）
    sidebarCollapsed.value = true;
    localStorage.setItem(SIDEBAR_STORAGE_KEY, "1");
  },
  () => {
    if (isMobile.value) return;
    splitMode.value = false;
    sidebarCollapsed.value = false;
    localStorage.setItem(SIDEBAR_STORAGE_KEY, "0");
    topTab.value = tabOfPage(active.value);
  },
);

// ===== 顶栏异常/告警提醒铃铛 =====
// exception-nav: 铃铛异常条目 → 异常中心并打开对应处置抽屉
const exceptionNavAPI = provideExceptionNav(() => navigateTo("exception"));

// 通知中心：15s 轮询两类数量（登录后启用），面板展开时拉取预览明细
const notify = useNotificationCenter(computed(() => loggedIn.value));
// 顶层解构：模板中嵌套对象的 Ref 不自动解包
const { exceptionCount, alarmCount, totalCount, exceptions, alarms, exceptionTypeText } = notify;
const bellOpen = ref(false);
let bellCloseTimer: any = null;
/** 鼠标移入铃铛：立即展开（并取消待关闭计时） */
function openBell() {
  if (bellCloseTimer) { clearTimeout(bellCloseTimer); bellCloseTimer = null; }
  bellOpen.value = true;
}
/** 鼠标移出铃铛区域：延迟收起，留出移入面板的时间 */
function closeBellDelayed() {
  if (bellCloseTimer) clearTimeout(bellCloseTimer);
  bellCloseTimer = setTimeout(() => {
    bellOpen.value = false;
    bellCloseTimer = null;
  }, 150);
}
/** 立即收起（点击跳转/点击面板外） */
function closeBellNow() {
  if (bellCloseTimer) { clearTimeout(bellCloseTimer); bellCloseTimer = null; }
  bellOpen.value = false;
}
watch(bellOpen, (v) => {
  if (v) void notify.refreshItems();
});

/** 点击异常条目：跳异常中心并自动打开处置抽屉 */
function openExceptionItem(no: string) {
  closeBellNow();
  exceptionNavAPI.navigateToException(no);
}

/** 告警级别元信息（未知级别兜底灰色） */
function alarmLevel(lv: string) {
  return ALARM_LEVEL_META[lv] || { label: lv || "—", color: "var(--text-muted)", soft: "var(--surface-3)" };
}

/** 异常类型色签（与异常中心 typeClass 口径一致） */
function exceptionTypeClass(t: string) {
  if (t === "COMPENSATION_FAIL") return "is-danger";
  if (t === "MANUAL") return "is-warn";
  if (t === "TIMEOUT") return "is-info";
  return "is-muted";
}

/** 面板时间摘要：MM-dd HH:mm */
function fmtTime(raw: any) {
  if (!raw) return "";
  const d = new Date(raw);
  if (isNaN(d.getTime())) return String(raw).replace("T", " ").slice(0, 16);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}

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

// ===== 移动端适配（≤900px）：顶栏收纳 + 侧边栏抽屉 =====
const MQ_MOBILE = "(max-width: 900px)";
const isMobile = ref(false);
/** 移动端侧边栏抽屉（overlay，与桌面折叠状态互不干扰） */
const mobileSidebarOpen = ref(false);
/** 移动端顶栏功能抽屉（主题/审计/更新/仿真/菜单/快捷键） */
const mobileToolsOpen = ref(false);
/** 移动端功能菜单「工具」二级展开状态 */
const toolsSubOpen = ref(false);
let mqMobile: MediaQueryList | null = null;

function onMqMobile(e: MediaQueryList | MediaQueryListEvent) {
  isMobile.value = e.matches;
  if (!e.matches) {
    mobileSidebarOpen.value = false;
    mobileToolsOpen.value = false;
  } else if (splitMode.value) {
    // 手机不支持分屏，强制回落单屏
    splitMode.value = false;
    topTab.value = tabOfPage(active.value);
  }
}

function onSidebarToggle() {
  if (isMobile.value) mobileSidebarOpen.value = !mobileSidebarOpen.value;
  else toggleSidebar();
}

function onKeydown(e: KeyboardEvent) {
  if (hotkeyDrawerOpen.value || systemUpdateOpen.value || simulationLabOpen.value || auditLogOpen.value || logViewerOpen.value || controlOpen.value) return;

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

// ===== 菜单滑动高亮块（顶栏 + 侧边栏） =====
// active 项的底色交给浮动的 glider 元素：切换菜单时高亮块从旧位置
// 滑到新位置（宽高跟随目标项 + back-out 微回弹），底色不再瞬切。
const topMenuEl = ref<HTMLElement | null>(null);
const sidebarEl = ref<HTMLElement | null>(null);
const topGliderEl = ref<HTMLElement | null>(null);
const sideGliderEl = ref<HTMLElement | null>(null);

interface GliderState { x: number; y: number; w: number; h: number; on: boolean; }
const topGlider = reactive<GliderState>({ x: 0, y: 0, w: 0, h: 0, on: false });
const sideGlider = reactive<GliderState>({ x: 0, y: 0, w: 0, h: 0, on: false });

const topGliderStyle = computed(() => gliderStyle(topGlider));
const sideGliderStyle = computed(() => gliderStyle(sideGlider));

function gliderStyle(g: GliderState) {
  return {
    transform: `translate(${g.x}px, ${g.y}px)`,
    width: `${g.w}px`,
    height: `${g.h}px`,
    opacity: g.on ? "1" : "0",
  };
}

/** 分屏时高亮块跟随当前操作窗格的 active 项，另一窗格项用静态弱底色（pane-dim） */
const activePaneKey = computed<PageKey>(() =>
  activePane.value === "left" ? leftActive.value : rightActive.value,
);

/** 把高亮块定位到容器内的 .active 项；imm=true 跳过滑动（首次定位/容器重排时用） */
function measureGlider(
  container: HTMLElement | null,
  gliderEl: HTMLElement | null,
  g: GliderState,
  imm: boolean,
  pick?: (items: HTMLElement[]) => HTMLElement | null,
) {
  if (!container || !gliderEl) {
    g.on = false;
    return;
  }
  const items = Array.from(container.querySelectorAll<HTMLElement>(".active"));
  const item = (pick ? pick(items) : items[0]) ?? null;
  if (!item) {
    g.on = false;
    return;
  }
  const cr = container.getBoundingClientRect();
  const ir = item.getBoundingClientRect();
  if (!ir.width || !ir.height) {
    g.on = false;
    return;
  }
  // 内容坐标（补偿滚动偏移）：侧边栏滚动/移动端抽屉平移时天然吸附在项上
  g.x = ir.left - cr.left + container.scrollLeft;
  g.y = ir.top - cr.top + container.scrollTop;
  g.w = ir.width;
  g.h = ir.height;
  g.on = true;
  if (imm) {
    // 当帧禁用过渡直接落位，两帧后恢复
    gliderEl.style.transition = "none";
    requestAnimationFrame(() =>
      requestAnimationFrame(() => {
        gliderEl.style.transition = "";
      }),
    );
  }
}

function measureTopGlider(imm = false) {
  measureGlider(topMenuEl.value, topGliderEl.value, topGlider, imm);
}
function measureSideGlider(imm = false) {
  measureGlider(sidebarEl.value, sideGliderEl.value, sideGlider, imm, (items) =>
    items.find((i) => i.dataset.key === activePaneKey.value) ?? items[0] ?? null,
  );
}

watch(topTab, () => nextTick(() => {
  // 顶栏常驻不重建 → 照常滑动；侧边栏随 tab 重建（home 无侧边栏）→ 无动画重定位
  measureTopGlider();
  measureSideGlider(true);
}));
watch(
  [active, leftActive, rightActive, splitMode, visibleNavGroups],
  () => nextTick(() => {
    measureTopGlider();
    measureSideGlider();
  }),
);

// 容器尺寸变化（窗口缩放/折叠/字体加载）时无动画重排。
// 按触发目标分流：只重排对应容器的高亮块——否则侧边栏卸载（切回首页）时
// Chrome 补发的通知会把顶栏正在进行的滑动动画掐断成瞬切。
const gliderRo = new ResizeObserver((entries) => {
  for (const e of entries) {
    if (!e.target.isConnected) continue; // 元素已卸载，忽略补发通知
    if (e.target === topMenuEl.value) measureTopGlider(true);
    else if (e.target === sidebarEl.value) measureSideGlider(true);
  }
});
watch(
  [topMenuEl, sidebarEl],
  ([t, s], [t0, s0]) => {
    if (t && t !== t0) gliderRo.observe(t);
    if (s && s !== s0) gliderRo.observe(s);
  },
  { flush: "post" },
);

onMounted(() => {
  measureTopGlider(true);
  measureSideGlider(true);
  document.fonts?.ready.then(() => {
    measureTopGlider(true);
    measureSideGlider(true);
  });
});
onUnmounted(() => gliderRo.disconnect());

function toggleSplit() {
  if (isMobile.value) return;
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

function toggleTheme() {
  isDark.value = !isDark.value;
  document.documentElement.setAttribute("data-theme", isDark.value ? "dark" : "light");
  localStorage.setItem("wcs-theme", isDark.value ? "dark" : "light");
  window.dispatchEvent(new CustomEvent("wcs-theme-changed"));
}

onMounted(() => {
  // 用户菜单：点击外部收起
  document.addEventListener("click", onDocClick);
  // 主题
  applyThemeFromStorage();
  // 页面记忆：恢复上次的页面和分屏状态
  applyPageStateFromStorage();
  // 键盘事件
  document.addEventListener("keydown", onKeydown);
  // 加载快捷键配置
  loadHotkeyMapping();
  // 加载菜单显示配置
  loadHiddenMenus();
  // 加载侧边栏折叠状态
  loadSidebarState();
  // 从后端恢复偏好（清缓存/换机器后自动恢复）——仅在已登录时调用，避免登录页 401
  if (loggedIn.value) restorePrefs();
  // 移动端断点监听（进入窄屏时自动回落单屏）
  mqMobile = window.matchMedia(MQ_MOBILE);
  mqMobile.addEventListener("change", onMqMobile);
  onMqMobile(mqMobile);
  // 登录过期：http.ts 拦截器在 401 时派发 → 切回登录页
  window.addEventListener("wcs-auth-expired", onAuthExpired);
});

// ===== 前端偏好云端同步（清缓存自动恢复） =====
const SYNC_PREF_KEYS = ["wcs-hotkey-mapping", "wcs-hidden-menus", "wcs-theme", "wcs-page-state", "wcs-sidebar-collapsed"];
let prefsSyncTimer: ReturnType<typeof setTimeout> | null = null;
let lastPrefsPayload = "";

/** 防抖：把 localStorage 中的偏好全量同步到后端（内容未变化时跳过，避免切页等操作反复发请求） */
function schedulePrefsSync() {
  // 未登录（含登录页）时不同步：登录页初始化主题/侧边栏也会触发本函数，避免 401
  if (!loggedIn.value) return;
  if (prefsSyncTimer) clearTimeout(prefsSyncTimer);
  prefsSyncTimer = setTimeout(() => {
    const prefs: Record<string, string> = {};
    for (const k of SYNC_PREF_KEYS) {
      const v = localStorage.getItem(k);
      if (v != null) prefs[k] = v;
    }
    const payload = JSON.stringify(prefs);
    if (payload === lastPrefsPayload) return;
    lastPrefsPayload = payload;
    savePrefs(prefs).catch(() => { lastPrefsPayload = ""; /* 后端不可用时静默，下次重试 */ });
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

/** 启动时从后端拉取偏好并应用到本地（清缓存/换机器后自动恢复）
 *  skipPageState: 登录成功路径传 true——登录后固定进首页，不恢复上次的页面/分屏状态 */
async function restorePrefs(opts?: { skipPageState?: boolean }) {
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
    if (!opts?.skipPageState) applyPageStateFromStorage();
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

// 登录成功后固定回到首页；再次点击顶部 tab 时按固定默认页落位
watch(loggedIn, (v) => {
  if (!v) return;
  splitMode.value = false;
  active.value = "home";
  topTab.value = "home";
  // 登录成功后再从后端恢复偏好（未登录时不调用，避免 401）；
  // 跳过页面状态恢复，保证登录后固定停留在首页
  restorePrefs({ skipPageState: true });
});

// 偏好自动同步：界面配置变化（快捷键/隐藏菜单/主题/页面布局）防抖同步到后端
watch(
  [hotkeyMapping, hiddenMenus, isDark, active, splitMode, leftActive, rightActive, activePane, splitRatio, sidebarCollapsed],
  () => schedulePrefsSync(),
  { deep: true }
);

onUnmounted(() => {
  mqMobile?.removeEventListener("change", onMqMobile);
  document.removeEventListener("keydown", onKeydown);
  document.removeEventListener("click", onDocClick);
  window.removeEventListener("wcs-auth-expired", onAuthExpired);
});
</script>

<template>
  <!-- 登录页（未登录/登录过期） -->
  <Login v-if="!loggedIn" @done="loggedIn = true" />
  <!-- 正常布局 -->
  <div v-else class="layout">

    <!-- 背景网格肌理（与登录页同款） -->
    <div class="grid-lines" aria-hidden="true"></div>

    <!-- ===== 顶部导航（一级菜单 + 二级下拉） ===== -->
    <header class="topnav">
      <div class="brand" role="button" title="回到首页" @click="navigateTo('home')">
        <div class="logo"><WcsLogo :size="28" /></div>
        <span class="brand-sep" aria-hidden="true"></span>
        <div class="brand-txt">
          <strong>智能仓储控制系统</strong>
        </div>
      </div>

      <nav class="topnav-menu" ref="topMenuEl">
        <span ref="topGliderEl" class="nav-glider" :style="topGliderStyle" aria-hidden="true"></span>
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
        <button class="hamburger" title="功能菜单" @click="mobileToolsOpen = true; toolsSubOpen = false">
          <Menu :size="18" />
        </button>
        <button class="act-btn" @click="toggleTheme" :title="isDark ? '切换亮色' : '切换暗色'">
          <Sun v-if="isDark" :size="16" />
          <Moon v-else :size="16" />
        </button>
        <button class="act-btn" :class="{ active: splitMode }" @click="toggleSplit" :title="splitMode ? '退出分屏' : '分屏模式'">
          <Columns2 :size="16" />
        </button>
        <!-- 工具下拉菜单：系统设置等 7 项收拢于此 -->
        <div class="tools-wrap">
          <button
            class="act-btn"
            :class="{ active: toolsMenuOpen }"
            title="工具"
            @click="toolsMenuOpen = !toolsMenuOpen"
          >
            <Wrench :size="16" />
          </button>
          <div v-if="toolsMenuOpen" class="tools-menu">
            <button class="tools-menu-item" @click="controlOpen = true; toolsMenuOpen = false">
              <SlidersHorizontal :size="14" /><span>系统设置</span>
            </button>
            <button class="tools-menu-item" @click="auditLogOpen = true; toolsMenuOpen = false">
              <FileSearch :size="14" /><span>操作审计</span>
            </button>
            <button class="tools-menu-item" @click="logViewerOpen = true; toolsMenuOpen = false">
              <Download :size="14" /><span>日志下载</span>
            </button>
            <button class="tools-menu-item" @click="systemUpdateOpen = true; toolsMenuOpen = false">
              <Upload :size="14" /><span>服务更新</span>
            </button>
            <button class="tools-menu-item" @click="simulationLabOpen = true; toolsMenuOpen = false">
              <FlaskConical :size="14" /><span>仿真实验室</span>
            </button>
            <button class="tools-menu-item" @click="menuConfigOpen = true; toolsMenuOpen = false">
              <Eye :size="14" /><span>菜单配置</span>
            </button>
            <button class="tools-menu-item" @click="hotkeyDrawerOpen = true; toolsMenuOpen = false">
              <Keyboard :size="14" /><span>快捷键配置</span>
            </button>
          </div>
        </div>

        <!-- 异常/告警提醒铃铛 -->
        <div v-if="loggedIn" class="bell-wrap" @mouseenter="openBell" @mouseleave="closeBellDelayed">
          <button
            class="bell-btn"
            :class="{ open: bellOpen }"
            title="异常与告警提醒"
            @click="bellOpen = !bellOpen"
          >
            <Bell :size="17" />
            <span v-if="totalCount > 0" class="bell-badge">
              {{ totalCount > 99 ? "99+" : totalCount }}
            </span>
          </button>
          <Transition name="bell-pop">
            <div v-if="bellOpen" class="bell-panel">
              <!-- 待处置异常 -->
              <section class="bell-section">
                <header class="bell-sec-head">
                  <span class="bell-sec-title">待处置异常</span>
                  <span class="bell-sec-count">{{ exceptionCount }}</span>
                </header>
                <div v-if="exceptions.length" class="bell-list">
                  <button
                    v-for="ex in exceptions"
                    :key="ex.exceptionNo"
                    class="bell-item"
                    @click="openExceptionItem(ex.exceptionNo)"
                  >
                    <span class="bell-dot is-danger" aria-hidden="true"></span>
                    <span class="bell-item-body">
                      <span class="bell-item-top">
                        <span class="bell-chip" :class="exceptionTypeClass(ex.type)">{{ exceptionTypeText(ex.type) }}</span>
                        <span class="bell-item-main">{{ ex.description || ex.positionCode || "—" }}</span>
                      </span>
                      <span class="bell-item-no">{{ ex.taskNo }}</span>
                    </span>
                    <span class="bell-item-time">{{ fmtTime(ex.createTime) }}</span>
                  </button>
                </div>
                <div v-else class="bell-empty">
                  <CheckCircle2 :size="15" />
                  <span>暂无待处置异常</span>
                </div>
              </section>
              <!-- 活动告警 -->
              <section class="bell-section">
                <header class="bell-sec-head">
                  <span class="bell-sec-title">活动告警</span>
                  <span class="bell-sec-count count-alarm">{{ alarmCount }}</span>
                </header>
                <div v-if="alarms.length" class="bell-list">
                  <button
                    v-for="al in alarms"
                    :key="al.id"
                    class="bell-item"
                    @click="closeBellNow(); navigateTo('plcAlarm')"
                  >
                    <span
                      class="bell-dot"
                      :style="{ background: alarmLevel(al.alarmLevel).color }"
                      aria-hidden="true"
                    ></span>
                    <span class="bell-item-body">
                      <span class="bell-item-top">
                        <span
                          class="bell-chip"
                          :style="{ color: alarmLevel(al.alarmLevel).color, background: alarmLevel(al.alarmLevel).soft }"
                        >{{ alarmLevel(al.alarmLevel).label }}</span>
                        <span class="bell-item-main">{{ al.alarmMessage || al.varName || al.ruleCode || "—" }}</span>
                      </span>
                      <span class="bell-item-no">{{ al.deviceCode }}</span>
                    </span>
                    <span class="bell-item-time">{{ fmtTime(al.createTime) }}</span>
                  </button>
                </div>
                <div v-else class="bell-empty">
                  <BellRing :size="15" />
                  <span>暂无活动告警</span>
                </div>
              </section>
              <!-- 底部入口 -->
              <footer class="bell-foot">
                <button class="bell-foot-link" @click="closeBellNow(); navigateTo('exception')">
                  异常中心 <ArrowRight :size="12" />
                </button>
                <span class="bell-foot-sep" aria-hidden="true"></span>
                <button class="bell-foot-link" @click="closeBellNow(); navigateTo('plcAlarm')">
                  告警中心 <ArrowRight :size="12" />
                </button>
              </footer>
            </div>
          </Transition>
        </div>

        <!-- 用户菜单 -->
        <div class="user-chip-wrap">
          <button
            class="user-btn"
            :class="{ open: userMenuOpen }"
            :title="currentUser ? `当前用户：${currentUser.displayName}` : ''"
            @click="userMenuOpen = !userMenuOpen"
          >
            <span class="user-avatar">{{ avatarChar }}</span>
          </button>
          <div v-if="userMenuOpen" class="user-menu">
            <div class="user-menu-head">
              <span class="user-avatar lg">{{ avatarChar }}</span>
              <div class="user-menu-id">
                <strong>{{ currentUser?.displayName || "—" }}</strong>
                <span>{{ currentUser?.username || "" }}</span>
              </div>
            </div>
            <button v-if="isAdmin" class="user-menu-item" @click="openRegCodeDialog">
              <Ticket :size="14" />
              <span>注册码</span>
            </button>
            <button class="user-menu-item" @click="openPwdDialog">
              <KeyRound :size="14" />
              <span>修改密码</span>
            </button>
            <button class="user-menu-item danger" @click="handleLogout">
              <LogOut :size="14" />
              <span>退出登录</span>
            </button>
          </div>
        </div>
      </div>
    </header>

    <!-- ===== 移动端：功能抽屉 + 遮罩（≤900px 才显示） ===== -->
    <div v-if="mobileToolsOpen" class="drawer-mask" @click="mobileToolsOpen = false" />
    <div class="tools-drawer" :class="{ open: mobileToolsOpen }">
      <div class="tools-head">
        <span>功能菜单</span>
        <button class="tools-x" @click="mobileToolsOpen = false"><X :size="16" /></button>
      </div>
      <div class="tools-list">
        <button class="tools-item" @click="toggleTheme(); mobileToolsOpen = false">
          <Sun v-if="isDark" :size="15" /><Moon v-else :size="15" />
          <span>{{ isDark ? "切换亮色" : "切换暗色" }}</span>
        </button>
        <button class="tools-item" :class="{ open: toolsSubOpen }" @click="toolsSubOpen = !toolsSubOpen">
          <Wrench :size="15" />
          <span>工具</span>
          <ChevronDown :size="15" class="tools-chev" :class="{ up: toolsSubOpen }" />
        </button>
        <template v-if="toolsSubOpen">
          <button class="tools-item sub" @click="controlOpen = true; mobileToolsOpen = false">
            <SlidersHorizontal :size="15" /><span>系统设置</span>
          </button>
          <button class="tools-item sub" @click="auditLogOpen = true; mobileToolsOpen = false">
            <FileSearch :size="15" /><span>操作审计</span>
          </button>
          <button class="tools-item sub" @click="logViewerOpen = true; mobileToolsOpen = false">
            <Download :size="15" /><span>日志下载</span>
          </button>
          <button class="tools-item sub" @click="systemUpdateOpen = true; mobileToolsOpen = false">
            <Upload :size="15" /><span>服务更新</span>
          </button>
          <button class="tools-item sub" @click="simulationLabOpen = true; mobileToolsOpen = false">
            <FlaskConical :size="15" /><span>仿真实验室</span>
          </button>
          <button class="tools-item sub" @click="menuConfigOpen = true; mobileToolsOpen = false">
            <Eye :size="15" /><span>菜单配置</span>
          </button>
          <button class="tools-item sub" @click="hotkeyDrawerOpen = true; mobileToolsOpen = false">
            <Keyboard :size="15" /><span>快捷键配置</span>
          </button>
        </template>
      </div>
    </div>

    <!-- ===== 面包屑 ===== -->
    <div class="crumbbar">
      <!-- 侧边栏折叠按钮 -->
      <button
        v-if="topTab !== 'home'"
        class="sidebar-toggle"
        :class="{ collapsed: sidebarCollapsed }"
        :title="isMobile ? '侧边菜单' : (sidebarCollapsed ? '展开侧边菜单' : '收起侧边菜单')"
        @click="onSidebarToggle"
      >
        <PanelLeftClose v-if="!sidebarCollapsed" :size="14" />
        <PanelLeftOpen v-else :size="14" />
      </button>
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
      <!-- 移动端侧边抽屉遮罩 -->
      <div v-if="mobileSidebarOpen" class="drawer-mask" @click="mobileSidebarOpen = false" />
      <!-- 侧边二级菜单（首页不显示） -->
      <aside
        v-if="topTab !== 'home'"
        ref="sidebarEl"
        class="sidebar"
        :class="{ collapsed: sidebarCollapsed, 'mobile-open': mobileSidebarOpen }"
      >
        <span ref="sideGliderEl" class="nav-glider" :style="sideGliderStyle" aria-hidden="true"></span>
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
              // 分屏下非当前窗格的 active 项：滑块不覆盖，用静态弱底色
              'pane-dim': splitMode && isNavActive(it.key) && activePaneKey !== it.key,
            }"
            :data-key="it.key"
            :title="it.desc"
            @click="handleClick(it)"
          >
            <component :is="it.icon" :size="15" class="sidebar-item-icon" />
            <span class="sidebar-item-label">{{ it.label }}</span>
            <span v-if="navPaneDot(it.key)" class="sidebar-pane-dot">{{ navPaneDot(it.key) }}</span>
          </button>
        </div>
      </aside>

      <!-- 内容区 -->
      <div v-if="!splitMode" class="content">
        <Transition name="page-slide" mode="out-in">
          <div :key="active" class="page-shell">
            <component :is="pages[active]" :title="activeLabel" @navigate="navigateFromHome" />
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
              <component :is="pages[leftActive]" :title="leftLabel" @navigate="navigateFromHome" />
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
              <component :is="pages[rightActive]" :title="rightLabel" @navigate="navigateFromHome" />
            </div>
          </Transition>
        </div>
      </div>
    </div>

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

    <!-- 服务更新弹框 -->
    <Modal
      v-model:open="systemUpdateOpen"
      :busy="systemUpdateBusy"
      :width="880"
    >
      <template #title>
        <Upload :size="15" />
        <span>服务更新</span>
      </template>
      <SystemUpdate @busy="systemUpdateBusy = $event" />
    </Modal>

    <!-- 日志下载弹框 -->
    <Modal v-model:open="logViewerOpen" :width="980">
      <template #title>
        <Download :size="15" />
        <span>日志下载</span>
      </template>
      <LogViewer />
    </Modal>

    <!-- 系统设置弹框（原控制面板页：运行参数开关） -->
    <Modal v-model:open="controlOpen" :width="690">
      <template #title>
        <SlidersHorizontal :size="15" />
        <span>系统设置</span>
      </template>
      <ControlPanel />
    </Modal>

    <!-- 仿真实验室弹框 -->
    <Modal v-model:open="simulationLabOpen" :width="920">
      <template #title>
        <FlaskConical :size="15" />
        <span>仿真实验室</span>
      </template>
      <SimulationLab />
    </Modal>

    <!-- 操作审计弹框 -->
    <Modal v-model:open="auditLogOpen" :width="1180">
      <template #title>
        <FileSearch :size="15" />
        <span>操作审计</span>
      </template>
      <div class="audit-modal-body">
        <AuditLog />
      </div>
    </Modal>

    <!-- 注册码弹框（仅 admin） -->
    <RegisterCodeDialog v-model:open="regCodeDialogOpen" />

    <!-- 修改密码弹框 -->
    <Modal v-model:open="pwdDialogOpen" :width="380">
      <template #title>
        <KeyRound :size="15" />
        <span>修改密码</span>
      </template>
      <div class="pwd-form">
        <label class="pwd-field">
          <span>旧密码</span>
          <input v-model="pwdOld" type="password" autocomplete="current-password" placeholder="请输入旧密码" />
        </label>
        <label class="pwd-field">
          <span>新密码</span>
          <input v-model="pwdNew" type="password" autocomplete="new-password" placeholder="6~32 位" />
        </label>
        <label class="pwd-field">
          <span>确认新密码</span>
          <input v-model="pwdConfirm" type="password" autocomplete="new-password" placeholder="再次输入新密码" />
        </label>
        <div class="pwd-actions">
          <button type="button" class="pwd-btn ghost" @click="pwdDialogOpen = false">取消</button>
          <button type="button" class="pwd-btn primary" :disabled="pwdLoading" @click="submitChangePassword">
            <Loader2 v-if="pwdLoading" :size="14" class="spin" />
            <template v-else>确认修改</template>
          </button>
        </div>
      </div>
    </Modal>

  </div>

  <!-- 全局 Toast：挂在模板根部（登录页 v-if 与主界面 v-else 之外），两个阶段都能收到反馈 -->
  <ToastHost />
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

/* 背景网格肌理（与登录页同款）：铺满布局、不响应事件，衬在内容之下 */
.grid-lines {
  position: absolute;
  inset: 0;
  z-index: -1;
  pointer-events: none;
  background-image:
    linear-gradient(to right, rgba(148, 163, 184, 0.075) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(148, 163, 184, 0.075) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(90% 80% at 50% 42%, #000 0%, transparent 85%);
  mask-image: radial-gradient(90% 80% at 50% 42%, #000 0%, transparent 85%);
}

/* ===== 顶部导航 ===== */
.topnav {
  position: relative;
  z-index: 60;
  flex-shrink: 0;
  height: 52px;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 0 18px;
  background: var(--surface);
  opacity: 0.96;
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-right: 0;
  height: 32px;
  flex-shrink: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: opacity 0.15s;
}
.brand:hover {
  opacity: 0.85;
}
.logo {
  width: 28px;
  height: 28px;
  border-radius: var(--radius-sm);
  display: grid;
  place-items: center;
  background: transparent;
}
/* logo 与系统名之间的分隔线：让两者成为一组规范标识，而不是并排两块 */
.brand-sep {
  width: 1px;
  height: 16px;
  flex-shrink: 0;
  background: var(--border);
}
.brand-txt {
  display: flex;
  flex-direction: column;
  justify-content: center;
  line-height: 1.2;
}
/* 系统名从"标题"降为"说明"：字号、字重、颜色都退一档，字距拉开 */
.brand-txt strong {
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.2px;
  color: var(--text-2);
  white-space: nowrap;
  transition: color 0.15s;
}
.brand:hover .brand-txt strong {
  color: var(--text);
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
  position: relative;
  z-index: 1;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.16s ease;
  white-space: nowrap;
}
.top-tab:hover:not(.active) {
  background: var(--surface-3);
  color: var(--text);
}
/* active 底色由 .nav-glider 滑动高亮块承担，按钮自身只变文字/图标 */
.top-tab.active {
  color: var(--primary);
  font-weight: 600;
}
.top-tab.active svg {
  color: var(--primary);
}

/* ===== 菜单滑动高亮块（顶栏 + 侧边栏共用） =====
   绝对定位浮层，transform+width+height 同步过渡；back-out 曲线约 8% 过冲 → 切换时滑到新
   位置并轻微回弹，宽高跟随目标项。active 项自身不再画底色，避免瞬切破坏滑动观感。 */
.nav-glider {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 0;
  border-radius: var(--radius-sm);
  background: var(--primary-soft);
  pointer-events: none;
  transition:
    transform 0.32s cubic-bezier(0.34, 1.45, 0.64, 1),
    width 0.32s cubic-bezier(0.34, 1.45, 0.64, 1),
    height 0.26s cubic-bezier(0.34, 1.45, 0.64, 1),
    opacity 0.12s ease;
  will-change: transform, width, height;
}
@media (prefers-reduced-motion: reduce) {
  .nav-glider {
    transition: none;
  }
}

/* 右侧操作区 */
.topnav-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.act-btn {
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
  padding: 0;
  transition: all 0.15s;
}
.act-btn:hover {
  color: var(--primary);
  border-color: var(--border);
  background: var(--surface-3);
}
.act-btn.active {
  color: #fff;
  background: var(--primary);
  border-color: var(--primary);
}

/* ===== 顶栏「工具」下拉菜单 ===== */
.tools-wrap { position: relative; }
.tools-menu {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 59;
  width: 150px;
  padding: 5px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  box-shadow: var(--shadow-md);
  display: flex;
  flex-direction: column;
}
.tools-menu-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.12s, color 0.12s;
}
.tools-menu-item:hover { background: var(--surface-3); color: var(--text); }

/* ===== 顶栏异常/告警提醒铃铛 ===== */
.bell-wrap {
  position: relative;
  display: flex;
  align-items: center;
  margin-right: 6px;
}
.bell-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: none;
  border-radius: var(--radius);
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
  transition: color 0.15s, background 0.15s;
}
.bell-btn:hover,
.bell-btn.open {
  color: var(--text);
  background: var(--surface-2);
}
.bell-badge {
  position: absolute;
  top: -2px;
  right: -3px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 8px;
  background: var(--danger);
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  line-height: 16px;
  text-align: center;
  box-sizing: border-box;
}
.bell-panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 59;
  width: 372px;
  max-height: 70vh;
  overflow: auto;
  transform-origin: top right;
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  background: var(--surface);
  box-shadow: var(--shadow-lg);
}
.bell-section {
  padding: 10px 12px 8px;
}
.bell-section + .bell-section {
  border-top: 1px solid var(--border);
}
.bell-sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.bell-sec-title {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.05em;
  color: var(--text-muted);
}
.bell-sec-count {
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 8px;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 11px;
  font-weight: 700;
  line-height: 16px;
  text-align: center;
}
.bell-sec-count.count-alarm {
  background: var(--warning-soft);
  color: var(--warning);
}
.bell-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.bell-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 7px 8px;
  border: none;
  border-radius: var(--radius);
  background: transparent;
  text-align: left;
  cursor: pointer;
  font-family: inherit;
  transition: background 0.12s ease;
}
.bell-item:hover {
  background: var(--surface-2);
}
.bell-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  margin-top: 6px;
  flex-shrink: 0;
}
.bell-dot.is-danger {
  background: var(--danger);
}
.bell-item-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.bell-item-top {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.bell-item-main {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.bell-item-no {
  font-family: var(--mono);
  font-size: 11px;
  color: var(--text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.bell-item-time {
  flex-shrink: 0;
  margin-top: 1px;
  font-size: 11px;
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}
.bell-chip {
  flex-shrink: 0;
  height: 16px;
  padding: 0 6px;
  border-radius: var(--radius-sm);
  font-size: 10.5px;
  font-weight: 600;
  line-height: 16px;
}
.bell-chip.is-danger {
  color: var(--danger);
  background: var(--danger-soft);
}
.bell-chip.is-warn {
  color: var(--warning);
  background: var(--warning-soft);
}
.bell-chip.is-info {
  color: var(--info);
  background: var(--info-soft);
}
.bell-chip.is-muted {
  color: var(--text-2);
  background: var(--surface-3);
}
.bell-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 14px 8px;
  font-size: 12px;
  color: var(--text-muted);
}
.bell-foot {
  display: flex;
  align-items: center;
  border-top: 1px solid var(--border);
  background: var(--surface-2);
}
.bell-foot-link {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 8px 0;
  border: none;
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: color 0.12s ease, background 0.12s ease;
}
.bell-foot-link:hover {
  color: var(--primary-600);
  background: var(--primary-soft);
}
.bell-foot-sep {
  width: 1px;
  height: 14px;
  background: var(--border);
}

/* 面板弹出/收起动效（ease-out-quart） */
.bell-pop-enter-active {
  transition: opacity 0.18s cubic-bezier(0.25, 1, 0.5, 1), transform 0.18s cubic-bezier(0.25, 1, 0.5, 1);
}
.bell-pop-leave-active {
  transition: opacity 0.12s ease, transform 0.12s ease;
}
.bell-pop-enter-from,
.bell-pop-leave-to {
  opacity: 0;
  transform: translateY(-6px) scale(0.97);
}

/* ===== 顶栏用户菜单 ===== */
.user-chip-wrap {
  position: relative;
  display: flex;
  align-items: center;
}
.user-btn {
  display: inline-flex;
  align-items: center;
  height: 36px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: var(--text-2);
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
  transition: color 0.15s, background 0.15s;
}
.user-btn:hover,
.user-btn.open {
  color: var(--text);
  background: var(--surface-2);
}
.user-avatar {
  width: 26px;
  height: 26px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--primary), var(--accent));
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  flex-shrink: 0;
  border: 1px solid var(--surface);
  box-shadow: none;
}
.user-avatar.lg {
  width: 40px;
  height: 40px;
  font-size: 17px;
}
.user-menu {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 59;
  width: 170px;
  padding: 5px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  box-shadow: var(--shadow-md);
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.user-menu-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px 10px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 4px;
  color: var(--primary);
}
.user-menu-id {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.user-menu-id strong {
  font-size: 13px;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.user-menu-id span {
  font-size: 11px;
  color: var(--text-muted);
}
.user-menu-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.12s, color 0.12s;
}
.user-menu-item:hover {
  background: var(--surface-3);
  color: var(--text);
}
.user-menu-item.danger:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

/* ===== 修改密码弹框 ===== */
.pwd-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 4px 2px 2px;
}
.pwd-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.pwd-field > span {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
}
.pwd-field input {
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text);
  font-size: 12.5px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.pwd-field input:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px var(--primary-soft);
}

.pwd-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 2px;
}
.pwd-btn {
  height: 32px;
  padding: 0 16px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: filter 0.15s, background 0.15s;
}
.pwd-btn.ghost {
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
}
.pwd-btn.ghost:hover {
  color: var(--text);
  border-color: var(--border-strong);
}
.pwd-btn.primary {
  border: none;
  background: var(--primary);
  color: #fff;
}
.pwd-btn.primary:hover:not(:disabled) {
  filter: brightness(1.08);
}
.pwd-btn:disabled {
  opacity: 0.75;
  cursor: not-allowed;
}
.spin {
  animation: pwd-spin 1s linear infinite;
}
@keyframes pwd-spin {
  to { transform: rotate(360deg); }
}

/* ===== 面包屑 ===== */
.crumbbar {
  height: 30px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 18px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
  font-size: 12px;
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
  padding: 1px 7px;
  border-radius: var(--radius-sm);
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
  font-weight: 600;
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
  position: relative;
  width: 190px;
  flex-shrink: 0;
  overflow-y: auto;
  overflow-x: hidden;
  /* 浮动面板：四边留 16px 外边距 + 圆角 20 + 低透明度柔和投影 */
  margin: 16px;
  padding: 12px 10px 16px;
  border: 1px solid var(--border);
  border-radius: 20px;
  background: var(--surface);
  box-shadow: var(--shadow-md);
}
.sidebar-group {
  margin-bottom: 12px;
}
.sidebar-group:last-child {
  margin-bottom: 0;
}
.sidebar-group-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px 6px;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.8px;
  color: var(--text-muted);
}
.sidebar-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 6px 9px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-family: inherit;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
  transition: all 0.15s ease;
}
.sidebar-item:hover:not(.active) {
  background: var(--surface-3);
  color: var(--text);
}
/* active 底色由 .nav-glider 滑动高亮块承担；pane-dim 为分屏下另一窗格项的静态弱底色 */
.sidebar-item.active {
  color: var(--primary);
  font-weight: 600;
}
.sidebar-item.pane-dim {
  background: var(--surface-3);
  color: var(--text-2);
  border-color: var(--border);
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
  font-weight: 600;
  padding: 1px 5px;
  border-radius: var(--radius-sm);
  background: var(--primary);
  color: #fff;
}

/* 侧边栏收起：宽度与外边距一并收缩为 0，空间让给内容区 */
.sidebar.collapsed {
  width: 0;
  margin: 0;
  padding: 0;
  border: none;
  border-radius: 0;
  box-shadow: none;
  overflow: hidden;
}

/* 侧边栏折叠按钮（置于面包屑栏左侧的圆角图标钮，位置固定不随侧边栏移动） */
.sidebar-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text-2);
  cursor: pointer;
  padding: 0;
  transition: color 0.15s, border-color 0.15s, background 0.15s, box-shadow 0.15s;
}
.sidebar-toggle svg {
  transition: transform 0.18s ease;
}
.sidebar-toggle:hover {
  color: #fff;
  border-color: var(--primary);
  background: linear-gradient(135deg, var(--primary), var(--accent));
  box-shadow: var(--shadow-sm);
}
.sidebar-toggle:hover svg {
  transform: scale(1.12);
}
.sidebar-toggle:active {
  transform: scale(0.92);
}
/* 收起态：主色描边提示当前侧边栏已收起 */
.sidebar-toggle.collapsed {
  border-color: var(--primary-soft);
  color: var(--primary);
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
  padding: 14px 18px;
  /* 内容超宽/超高时出现滚动条可拖动查看（如库位网格视图在窄视口下会超出内容区） */
  overflow: auto;
}

/* ===== 页面切换过渡：新页从左滑入，旧页继续向右淡出（整体左→右） ===== */
.page-shell {
  height: 100%;
}
.page-slide-enter-active {
  transition:
    opacity 0.16s cubic-bezier(0.22, 0.61, 0.36, 1),
    transform 0.16s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.page-slide-leave-active {
  transition: opacity 0.12s ease-in, transform 0.12s ease-in;
}
.page-slide-enter-from {
  opacity: 0;
  transform: translateX(-12px);
}
.page-slide-leave-to {
  opacity: 0;
  transform: translateX(8px);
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
  padding: 14px;
  transition: border-color 0.15s;
  border: 1px solid transparent;
  border-radius: var(--radius);
}
.split-pane.focused {
  border-color: var(--primary-soft);
  background: var(--primary-soft);
}
.split-divider {
  width: 8px;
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
  width: 2px;
  height: 32px;
  border-radius: 2px;
  background: var(--text-muted);
  transition: background 0.15s;
}
.split-divider:hover .divider-handle {
  background: #fff;
}

/* ===== 操作审计弹框内容区（固定高度，表格区域内滚动） ===== */
.audit-modal-body {
  height: min(640px, 72vh);
  display: flex;
}

/* 审计加载图标的颜色（旋转动画走全局 .spin） */
.audit-modal-body .spin {
  color: var(--primary);
}

/* ===== 移动端适配（≤900px，与全局断点一致） ===== */
.hamburger,
.drawer-mask,
.tools-drawer {
  display: none;
}

@media (max-width: 900px) {
  /* ---- 顶栏收纳：只留 logo + 3 个一级 tab + 头像 + 汉堡 ---- */
  .topnav {
    height: 48px;
    gap: 8px;
    padding: 0 12px;
  }
  .brand-sep,
  .brand-txt {
    display: none;
  }
  .topnav-menu {
    overflow-x: auto;
    scrollbar-width: none;
  }
  .topnav-menu::-webkit-scrollbar { display: none; }
  .top-tab {
    padding: 0 10px;
    gap: 5px;
    font-size: 12.5px;
  }
  .topnav-actions { gap: 6px; }
  .topnav-actions .act-btn { display: none; }

  .hamburger {
    display: grid;
    place-items: center;
    width: 34px;
    height: 34px;
    padding: 0;
    border: 1px solid var(--border);
    border-radius: var(--radius-sm);
    background: var(--surface-2);
    color: var(--text-2);
    cursor: pointer;
  }
  .hamburger:active { transform: scale(0.92); }

  /* ---- 面包屑：可横向滑动，不撑破布局 ---- */
  .crumbbar {
    padding: 0 12px;
    overflow-x: auto;
    scrollbar-width: none;
    white-space: nowrap;
  }
  .crumbbar::-webkit-scrollbar { display: none; }

  /* ---- 内容区 ---- */
  .content { padding: 12px; }
  .split-pane { padding: 12px; }
  .content-split { flex-direction: column; }
  .split-divider { width: 8px; cursor: default; }

  /* ---- 侧边栏 → 左侧抽屉 ---- */
  .sidebar {
    position: fixed;
    left: 0;
    top: 0;
    bottom: 0;
    z-index: 96;
    width: 236px !important;
    max-width: 82vw;
    /* 抽屉贴边展开，仅保留右侧圆角与柔和投影 */
    margin: 0 !important;
    padding: 14px 10px 20px !important;
    border-right: 1px solid var(--border) !important;
    border-radius: 0 20px 20px 0 !important;
    background: var(--surface);
    box-shadow: var(--shadow-md) !important;
    transform: translateX(-104%);
    transition: transform 0.22s ease;
  }
  .sidebar.mobile-open { transform: translateX(0); }
  /* 桌面折叠态在移动端不生效（抽屉有独立开合逻辑） */
  .sidebar.collapsed {
    width: 236px !important;
    margin: 0 !important;
    padding: 14px 10px 20px !important;
    border-right: 1px solid var(--border) !important;
    border-radius: 0 20px 20px 0 !important;
    box-shadow: var(--shadow-md) !important;
  }

  /* 抽屉/遮罩仅在移动端启用 */
  .drawer-mask { display: block; }
  .tools-drawer { display: flex; }
}

/* ---- 抽屉通用样式（结构样式与断点无关，默认隐藏） ---- */
.drawer-mask {
  position: fixed;
  inset: 0;
  z-index: 95;
  background: rgba(2, 8, 23, 0.45);
  backdrop-filter: blur(2px);
}
.tools-drawer {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 97;
  width: 288px;
  max-width: 86vw;
  padding: 14px;
  gap: 12px;
  flex-direction: column;
  background: var(--surface);
  border-left: 1px solid var(--border);
  box-shadow: var(--shadow-lg);
  transform: translateX(104%);
  transition: transform 0.22s ease;
  overflow-y: auto;
}
.tools-drawer.open { transform: translateX(0); }
.tools-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text);
}
.tools-x {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
}
.tools-x:hover { background: var(--surface-3); color: var(--text); }
.tools-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 2px;
}
.tools-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 12.5px;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: background 0.12s, color 0.12s;
}
.tools-item:hover { background: var(--surface-3); color: var(--text); }
.tools-item:active { transform: scale(0.985); }

/* 工具二级菜单 */
.tools-item .tools-chev {
  margin-left: auto;
  color: var(--text-muted);
  transition: transform 0.15s;
}
.tools-item .tools-chev.up { transform: rotate(180deg); }
.tools-item.sub {
  padding-left: 22px;
  color: var(--text-muted);
  font-size: 12px;
}
.tools-item.sub:hover { color: var(--text); }
</style>
