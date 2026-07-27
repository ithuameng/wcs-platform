<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  RefreshCw,
  Clock,
  Power,
  Wifi,
  WifiOff,
  AlertTriangle,
  Circle,
  ArrowDownUp,
  Settings2,
} from "lucide-vue-next";
import { getControlStatus, toggleReplenish } from "@/api/ops";
import type { ControlStatus } from "@/types";

// ==================== 常量 ====================
const POLL_INTERVALS = [1, 3, 5, 10, 0] as const;
const POLL_LABELS: Record<number, string> = { 1: "1s", 3: "3s", 5: "5s", 10: "10s", 0: "停" };

// ==================== 状态 ====================
const loading = ref(false);
const data = ref<ControlStatus | null>(null);
const lastUpdate = ref("");
const offline = ref(false);
const polling = ref<number>(3);
const toggling = ref(false);
let timer: any = null;

// ==================== 计算 ====================
const replenish = computed(() => data.value?.replenish ?? { enabled: false, threshold: 0, intervalSec: 0 });
const dbSyncFail = computed(() => data.value?.dbSyncFailCount ?? 0);

// ==================== 数据获取 ====================
async function fetchData() {
  loading.value = true;
  try {
    data.value = await getControlStatus();
    lastUpdate.value = new Date().toLocaleTimeString();
    offline.value = false;
  } catch {
    if (!data.value) {
      data.value = demoData();
      offline.value = true;
    }
    lastUpdate.value = "离线";
  } finally {
    loading.value = false;
  }
}

function demoData(): ControlStatus {
  return {
    replenish: { enabled: true, threshold: 3, intervalSec: 30 },
    agv: [],
    dbSyncFailCount: 0,
  };
}

// ==================== 操作 ====================
async function doToggleReplenish() {
  const target = !replenish.value.enabled;
  toggling.value = true;
  try {
    await toggleReplenish(target);
    fetchData();
  } catch {
    // 切换失败，静默
  } finally {
    toggling.value = false;
  }
}

// ==================== 轮询 ====================
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(fetchData, polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}

onMounted(() => { fetchData(); startPoll(); });
onBeforeUnmount(() => stopPoll());
watch(polling, () => startPoll());

// ==================== 工具 ====================
</script>

<template>
  <div class="ctrl-root">
    <!-- ====== 顶部状态栏 ====== -->
    <div class="status-bar">
      <!-- 系统状态灯 -->
      <div class="sys-status">
        <span class="pulse-dot" :class="{ off: offline }" />
        <span v-if="offline" class="sys-text off-text">
          <WifiOff :size="13" /> 离线 · 演示数据
        </span>
        <span v-else class="sys-text on-text">
          <Wifi :size="13" /> 系统运行中
        </span>
      </div>

      <div class="status-right">
        <span v-if="lastUpdate" class="update-time">
          <Clock :size="12" /> {{ lastUpdate }}
        </span>
        <button class="btn-icon" title="手动刷新" @click="fetchData">
          <RefreshCw :size="15" :class="{ spinning: loading }" />
        </button>
        <select v-model="polling" class="select sel-sm">
          <option v-for="s in POLL_INTERVALS" :key="s" :value="s">{{ POLL_LABELS[s] }}</option>
        </select>
      </div>
    </div>

    <!-- ====== 卡片区 ====== -->
    <div class="card-grid">

      <!-- 自动补空架 -->
      <div class="card card-replenish">
        <div class="card-head">
          <Settings2 :size="18" />
          <span>自动补空架</span>
        </div>
        <div class="card-body">
          <div class="toggle-row">
            <button
              class="toggle"
              :class="{ on: replenish.enabled, busy: toggling }"
              :disabled="toggling"
              @click="doToggleReplenish"
            >
              <span class="toggle-knob">
                <Power v-if="replenish.enabled" :size="13" />
                <Circle v-else :size="13" />
              </span>
              <span class="toggle-label">{{ replenish.enabled ? '已开启' : '已关闭' }}</span>
            </button>
          </div>
          <div class="replenish-meta">
            <div class="meta-row">
              <span class="meta-lbl">检测阈值</span>
              <span class="meta-val">{{ replenish.threshold }} 个空架</span>
            </div>
            <div class="meta-row">
              <span class="meta-lbl">检测间隔</span>
              <span class="meta-val">{{ replenish.intervalSec }} 秒</span>
            </div>
            <div class="meta-hint">
              <ArrowDownUp :size="12" />
              入库缓存区空闲架数 &lt; 阈值时自动生成补空架任务
            </div>
          </div>
        </div>
      </div>

      <!-- DB 双写监控 -->
      <div class="card card-db" :class="{ warn: dbSyncFail > 0 }">
        <div class="card-head">
          <AlertTriangle :size="18" />
          <span>DB 双写监控</span>
        </div>
        <div class="card-body">
          <div class="db-count" :class="{ fail: dbSyncFail > 0 }">
            {{ dbSyncFail }}
            <span class="db-unit">次失败</span>
          </div>
          <div class="db-hint">
            <template v-if="dbSyncFail === 0">
              <Circle :size="10" class="c-green" /> 库位状态内存 ↔ 数据库同步正常
            </template>
            <template v-else>
              <AlertTriangle :size="10" class="c-red" /> 存在 {{ dbSyncFail }} 次双写失败，建议排查
            </template>
          </div>
        </div>
      </div>

    </div>
  </div>

</template>

<style scoped>
.ctrl-root {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* ====== 状态栏 ====== */
.status-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.sys-status {
  display: flex;
  align-items: center;
  gap: 10px;
}
.pulse-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: var(--success, #22c55e);
  box-shadow: 0 0 0 4px var(--success-soft, rgba(34, 197, 94, 0.2));
  animation: pulse 1.6s ease-in-out infinite;
}
.pulse-dot.off {
  background: var(--warning);
  box-shadow: 0 0 0 4px var(--warning-soft);
  animation: none;
}
@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.5; }
}
.sys-text {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 14px;
  font-weight: 600;
}
.on-text { color: var(--text); }
.off-text { color: var(--warning); }

.status-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.update-time {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-muted);
}

/* ====== 输入/选择 ====== */
.select {
  padding: 5px 8px;
  border-radius: 7px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 12.5px;
  outline: none;
}
.select:focus { border-color: var(--primary); }
.sel-sm { font-size: 12px; }

.btn-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: 0.15s;
}
.btn-icon:hover { border-color: var(--primary); color: var(--primary); }
.spinning { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ====== 卡片网格 ====== */
.card-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
@media (max-width: 900px) {
  .card-grid { grid-template-columns: 1fr; }
}

.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  overflow: hidden;
}
.card.warn { border-color: var(--warning); }
.card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--border);
  font-weight: 600;
  font-size: 14px;
  color: var(--text);
  background: var(--surface-2);
}
.card-body {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* ====== 补空架开关 ====== */
.toggle-row {
  display: flex;
  align-items: center;
}
.toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 16px;
  border-radius: 10px;
  border: 2px solid var(--border);
  background: var(--surface-2);
  color: var(--text-muted);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: 0.2s;
}
.toggle:hover { border-color: var(--border-strong); }
.toggle.on {
  background: var(--success-soft);
  border-color: var(--success);
  color: var(--success);
}
.toggle.busy { opacity: 0.6; cursor: wait; }
.toggle-knob { display: flex; }
.toggle-label { white-space: nowrap; }

.replenish-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
  background: var(--surface-3);
  border-radius: 8px;
  padding: 12px 14px;
}
.meta-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}
.meta-lbl { color: var(--text-muted); }
.meta-val { color: var(--text); font-weight: 600; }
.meta-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  font-size: 11.5px;
  color: var(--text-muted);
  line-height: 1.5;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
}

/* ====== DB ====== */
.db-count {
  font-size: 40px;
  font-weight: 800;
  color: var(--success);
  line-height: 1;
  display: flex;
  align-items: baseline;
  gap: 6px;
}
.db-count.fail { color: var(--danger); }
.db-unit { font-size: 14px; font-weight: 500; color: var(--text-muted); }
.db-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--text-2);
}
.c-green { color: var(--success); }
.c-red { color: var(--danger); }

</style>
