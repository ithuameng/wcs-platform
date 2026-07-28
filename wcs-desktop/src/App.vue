<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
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
  LayoutDashboard,
  Sun,
  Moon,
  Settings,
} from "lucide-vue-next";
import Dashboard from "@/views/Dashboard.vue";
import PositionGrid from "@/views/PositionGrid.vue";
import PositionManage from "@/views/PositionManage.vue";
import TaskMonitor from "@/views/TaskMonitor.vue";
import OrderPool from "@/views/OrderPool.vue";
import TaskHistory from "@/views/TaskHistory.vue";
import ApiLog from "@/views/ApiLog.vue";
import ControlPanel from "@/views/ControlPanel.vue";
import CallbackRecord from "@/views/CallbackRecord.vue";
import AisleDockConfig from "@/views/AisleDockConfig.vue";

const BACKEND_URL = `http://${window.location.hostname}:12000`;

type PageKey =
  | "dashboard"
  | "grid"
  | "table"
  | "monitor"
  | "control"
  | "pool"
  | "history"
  | "apilog"
  | "callback"
  | "aisleDock";

const navGroups: {
  title: string;
  items: { key: PageKey; label: string; icon: any }[];
}[] = [
  {
    title: "总览",
    items: [
      { key: "dashboard", label: "数据看板", icon: LayoutDashboard },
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
    title: "配置",
    items: [
      { key: "aisleDock", label: "接驳位配置", icon: ArrowRightLeft },
    ],
  },
  {
    title: "记录",
    items: [
      { key: "history", label: "任务历史", icon: History },
      { key: "apilog", label: "接口日志", icon: ScrollText },
      { key: "callback", label: "回调记录", icon: Webhook },
    ],
  },
];

const pages: Record<PageKey, any> = {
  dashboard: Dashboard,
  grid: PositionGrid,
  table: PositionManage,
  monitor: TaskMonitor,
  control: ControlPanel,
  pool: OrderPool,
  history: TaskHistory,
  apilog: ApiLog,
  callback: CallbackRecord,
  aisleDock: AisleDockConfig,
};

const active = ref<PageKey>("dashboard");
const activeLabel = computed(() => {
  for (const g of navGroups)
    for (const it of g.items) if (it.key === active.value) return it.label;
  return "";
});

function handleClick(it: { key: string; label: string; icon: any; url?: string }) {
  if (it.url) {
    window.open(it.url, "_blank");
    return;
  }
  active.value = it.key as PageKey;
}

const clock = ref(new Date().toLocaleTimeString());
let timer: ReturnType<typeof setInterval>;

const isDark = ref(false);

function openBackend() {
  window.open(BACKEND_URL, "_blank");
}

function toggleTheme() {
  isDark.value = !isDark.value;
  document.documentElement.setAttribute("data-theme", isDark.value ? "dark" : "light");
  localStorage.setItem("wcs-theme", isDark.value ? "dark" : "light");
}

onMounted(() => {
  const saved = localStorage.getItem("wcs-theme");
  if (saved === "dark") {
    isDark.value = true;
    document.documentElement.setAttribute("data-theme", "dark");
  }
  timer = setInterval(() => {
    clock.value = new Date().toLocaleTimeString();
  }, 1000);
});

onUnmounted(() => {
  clearInterval(timer);
});
</script>

<template>
  <div class="layout">
    <aside class="sidebar">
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
            :class="{ active: active === it.key }"
            @click="handleClick(it)"
          >
            <component :is="it.icon" :size="17" />
            <span>{{ it.label }}</span>
          </button>
        </div>
      </nav>

      <div class="sidebar-foot">
        <span class="dot" />
        <span class="status-text">服务连接正常</span>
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
      <header class="topbar">
        <div class="crumb">
          <span class="crumb-root">运营视图</span>
          <span class="crumb-sep">/</span>
          <span class="crumb-cur">{{ activeLabel }}</span>
        </div>
        <div class="top-actions">
          <span class="clock mono">{{ clock }}</span>
        </div>
      </header>

      <div class="content">
        <component :is="pages[active]" :title="activeLabel" />
      </div>
    </section>
  </div>
</template>

<style scoped>
.layout {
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
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px 16px;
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
  background: var(--success);
  box-shadow: 0 0 0 3px var(--success-soft);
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
.clock {
  font-size: 13px;
  color: var(--text-2);
  background: var(--surface-3);
  padding: 4px 10px;
  border-radius: var(--radius-sm);
}
.content {
  flex: 1;
  min-height: 0;
  padding: 18px 22px;
  overflow: auto;
}
</style>
