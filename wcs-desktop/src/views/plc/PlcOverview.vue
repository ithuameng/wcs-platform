<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  RefreshCw,
  Cpu,
  Wifi,
  AlertTriangle,
  HeartPulse,
  Bell,
  PlugZap,
  Activity,
  ShieldAlert,
  CircleDashed,
} from "lucide-vue-next";
import type { PlcDevice, PlcHealth, PlcAlarm } from "@/types/plc";
import { PLC_PROTOCOL_TEXT, ALARM_LEVEL_META, ALARM_STATUS_META } from "@/types/plc";
import {
  getDevices,
  getAllDeviceHealth,
  connectAllDevices,
  getActiveAlarms,
  getActiveAlarmCount,
  getAlarmTodayStats,
} from "@/api/plc";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
const devices = ref<PlcDevice[]>([]);
const healthMap = ref<Record<string, PlcHealth>>({});
const alarms = ref<PlcAlarm[]>([]);
const alarmCount = ref(0);
const todayStats = ref({ total: 0, active: 0 });
const loading = ref(false);
const lastUpdate = ref("--");
const backendDown = ref(false);

async function fetchData() {
  loading.value = true;
  try {
    devices.value = await getDevices();
    healthMap.value = await getAllDeviceHealth();
    try {
      alarms.value = await getActiveAlarms();
      alarmCount.value = await getActiveAlarmCount();
      todayStats.value = await getAlarmTodayStats();
    } catch { /* 告警模块异常不影响主视图 */ }
    lastUpdate.value = new Date().toLocaleTimeString();
    backendDown.value = false;
  } catch (e: any) {
    backendDown.value = true;
    toast("error", e?.message || "加载概览失败");
  } finally {
    loading.value = false;
  }
}

const polling = ref<number>(5);
let timer: any = null;
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(fetchData, polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}
onMounted(() => { fetchData(); startPoll(); });
onBeforeUnmount(stopPoll);
watch(polling, () => startPoll());

// ==================== 统计 ====================
const stats = computed(() => {
  const online = devices.value.filter((d) => d.connected).length;
  const scores = Object.values(healthMap.value).map((h) => h.healthScore ?? 0);
  const avg = scores.length ? Math.round(scores.reduce((a, b) => a + b, 0) / scores.length) : 0;
  return { total: devices.value.length, online, avg };
});

function healthOf(code: string): PlcHealth | null {
  return healthMap.value[code] ?? null;
}

function scoreColor(score: number) {
  if (score >= 90) return "var(--success)";
  if (score >= 50) return "var(--warning)";
  return "var(--danger)";
}

// 设备卡片排序：在线优先，再按健康分
const sortedDevices = computed(() =>
  [...devices.value].sort((a, b) => {
    if (a.connected !== b.connected) return a.connected ? -1 : 1;
    const ha = healthOf(a.deviceCode)?.healthScore ?? 0;
    const hb = healthOf(b.deviceCode)?.healthScore ?? 0;
    return hb - ha;
  })
);

// ==================== 操作 ====================
const connecting = ref(false);
async function onConnectAll() {
  const ok = await confirm({
    title: "一键连接",
    message: "将尝试连接所有已启用设备，未启用设备会被跳过。",
    confirmText: "开始连接",
  });
  if (!ok) return;
  connecting.value = true;
  try {
    const r = await connectAllDevices();
    const n = Object.values(r).filter(Boolean).length;
    toast("success", `连接完成：${n}/${Object.keys(r).length} 台在线`);
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "连接失败");
  } finally {
    connecting.value = false;
  }
}

function levelColor(level: string) {
  return ALARM_LEVEL_META[level]?.color ?? "var(--text-muted)";
}
function statusLabel(s: string) {
  return ALARM_STATUS_META[s]?.label ?? s;
}
function fmtTime(t: any) {
  if (!t) return "--";
  const d = new Date(t);
  return isNaN(d.getTime()) ? String(t) : d.toLocaleString();
}
</script>

<template>
  <div class="page">
    <!-- 顶部状态条 -->
    <div class="status-bar">
      <div class="sys-status">
        <span class="pulse-dot" :class="{ off: backendDown }" />
        <span class="sys-text" :class="backendDown ? 'off-text' : 'on-text'">
          <template v-if="backendDown">后端服务不可用，展示缓存数据</template>
          <template v-else>PLC 连接层运行中</template>
        </span>
      </div>
      <div class="status-right">
        <span v-if="lastUpdate" class="update-time"><Activity :size="12" /> 更新于 {{ lastUpdate }}</span>
        <button class="btn-icon" title="手动刷新" @click="fetchData">
          <RefreshCw :size="15" :class="{ spinning: loading }" />
        </button>
        <select v-model.number="polling" class="select sel-sm">
          <option :value="3">3s</option>
          <option :value="5">5s</option>
          <option :value="10">10s</option>
          <option :value="0">停</option>
        </select>
        <button class="btn btn-primary connect-all" :disabled="connecting" @click="onConnectAll">
          <PlugZap :size="15" /> {{ connecting ? "连接中…" : "一键连接" }}
        </button>
      </div>
    </div>

    <!-- KPI 卡 -->
    <div class="kpi-grid">
      <div class="kpi card">
        <div class="kpi-ic"><Cpu :size="20" /></div>
        <div class="kpi-main">
          <span class="kpi-num mono">{{ stats.total }}</span>
          <span class="kpi-lbl">设备总数</span>
        </div>
      </div>
      <div class="kpi card">
        <div class="kpi-ic ok"><Wifi :size="20" /></div>
        <div class="kpi-main">
          <span class="kpi-num mono">{{ stats.online }}</span>
          <span class="kpi-lbl">在线设备</span>
        </div>
        <span class="kpi-sub">{{ stats.online }}/{{ stats.total }}</span>
      </div>
      <div class="kpi card" :class="{ warn: alarmCount > 0 }">
        <div class="kpi-ic warn"><Bell :size="20" /></div>
        <div class="kpi-main">
          <span class="kpi-num mono">{{ alarmCount }}</span>
          <span class="kpi-lbl">活动告警</span>
        </div>
        <span class="kpi-sub">今日共 {{ todayStats.total }}</span>
      </div>
      <div class="kpi card">
        <div class="kpi-ic health"><HeartPulse :size="20" /></div>
        <div class="kpi-main">
          <span class="kpi-num mono">{{ stats.avg }}</span>
          <span class="kpi-lbl">平均健康分</span>
        </div>
      </div>
    </div>

    <!-- 主区域 -->
    <div class="main-row">
      <!-- 设备健康网格 -->
      <div class="dev-grid card">
        <div class="panel-head">
          <HeartPulse :size="16" />
          <span>设备健康状态</span>
          <span class="panel-sub">{{ sortedDevices.length }} 台设备</span>
        </div>
        <div class="dev-list">
          <div v-for="d in sortedDevices" :key="d.deviceCode" class="dev-card" :class="{ offline: !d.connected }">
            <div
              class="ring"
              :style="{
                background: `conic-gradient(${scoreColor(healthOf(d.deviceCode)?.healthScore ?? 0)} ${(healthOf(d.deviceCode)?.healthScore ?? 0)}%, var(--surface-3) 0)`,
              }"
            >
              <div class="ring-inner">
                <span class="ring-num mono">{{ healthOf(d.deviceCode)?.healthScore ?? "--" }}</span>
              </div>
            </div>
            <div class="dev-info">
              <div class="dev-name mono">{{ d.deviceCode }}</div>
              <div class="dev-sub">{{ d.deviceName }}</div>
              <div class="dev-meta">
                <span class="badge" :class="d.connected ? 'badge-success' : 'badge-muted'">
                  {{ d.connected ? "在线" : "离线" }}
                </span>
                <span class="badge badge-muted">{{ PLC_PROTOCOL_TEXT[d.protocol] || d.protocol }}</span>
              </div>
              <div class="dev-stats">
                <span title="读成功率">读 {{ healthOf(d.deviceCode)?.readSuccessRate ?? 0 }}%</span>
                <span title="连接次数">连 {{ healthOf(d.deviceCode)?.connectCount ?? 0 }}</span>
              </div>
            </div>
          </div>
          <div v-if="!sortedDevices.length" class="dev-empty">
            <CircleDashed :size="32" />
            <p>暂无设备，请到「设备管理」创建</p>
          </div>
        </div>
      </div>

      <!-- 告警面板 -->
      <div class="alarm-panel">
        <div class="card today-card">
          <div class="panel-head">
            <ShieldAlert :size="16" />
            <span>今日告警</span>
          </div>
          <div class="today-body">
            <div class="today-item">
              <span class="today-num mono">{{ todayStats.total }}</span>
              <span class="today-lbl">总告警</span>
            </div>
            <div class="today-item active">
              <span class="today-num mono">{{ todayStats.active }}</span>
              <span class="today-lbl">待处理</span>
            </div>
          </div>
        </div>

        <div class="card alarm-list-card">
          <div class="panel-head">
            <Bell :size="16" />
            <span>活动告警</span>
            <span class="panel-sub">{{ alarms.length }} 条</span>
          </div>
          <div class="alarm-list">
            <div v-for="a in alarms.slice(0, 8)" :key="a.id" class="alarm-row">
              <span class="alarm-bar" :style="{ background: levelColor(a.alarmLevel) }" />
              <div class="alarm-main">
                <div class="alarm-title">
                  <span class="alarm-msg">{{ a.alarmMessage || a.ruleCode }}</span>
                  <span class="badge" :class="a.alarmStatus === 'ACTIVE' ? 'badge-danger' : 'badge-warning'">
                    {{ statusLabel(a.alarmStatus) }}
                  </span>
                </div>
                <div class="alarm-meta mono">
                  <span v-if="a.deviceCode">{{ a.deviceCode }}</span>
                  <span v-if="a.varName">{{ a.varName }}</span>
                  <span>{{ fmtTime(a.createTime) }}</span>
                </div>
              </div>
              <span class="alarm-level" :style="{ color: levelColor(a.alarmLevel) }">
                {{ ALARM_LEVEL_META[a.alarmLevel]?.label || a.alarmLevel }}
              </span>
            </div>
            <div v-if="!alarms.length" class="dev-empty">
              <AlertTriangle :size="28" />
              <p>当前无活动告警</p>
            </div>
            <div v-else-if="alarms.length > 8" class="more-hint">仅显示最近 8 条，更多请到「告警中心」</div>
          </div>
        </div>
      </div>
    </div>

    <ConfirmModal
      :open="confirmOpen"
      :title="confirmTitle"
      :message="confirmMessage"
      :danger="confirmDanger"
      :confirm-text="confirmOkText"
      :cancel-text="confirmCancelText"
      :busy="confirmBusy"
      @update:open="confirmOpen = $event"
      @confirm="onOk"
      @cancel="onCancel"
    />
    <ToastHost />
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.status-bar { display: flex; align-items: center; justify-content: space-between; }
.sys-status { display: flex; align-items: center; gap: 10px; }
.pulse-dot {
  width: 12px; height: 12px; border-radius: 50%;
  background: var(--success);
  box-shadow: 0 0 0 4px var(--success-soft);
  animation: pulse 1.6s ease-in-out infinite;
}
.pulse-dot.off { background: var(--warning); box-shadow: 0 0 0 4px var(--warning-soft); animation: none; }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.5; } }
.sys-text { display: flex; align-items: center; gap: 5px; font-size: 14px; font-weight: 600; }
.on-text { color: var(--text); }
.off-text { color: var(--warning); }
.status-right { display: flex; align-items: center; gap: 10px; }
.update-time { display: flex; align-items: center; gap: 4px; font-size: 12px; color: var(--text-muted); }
.btn-icon {
  width: 34px; height: 34px; display: grid; place-items: center;
  border-radius: 8px; border: 1px solid var(--border);
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: 0.15s;
}
.btn-icon:hover { border-color: var(--primary); color: var(--primary); }
.spinning { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
.select { padding: 5px 8px; border-radius: 7px; border: 1px solid var(--border); background: var(--surface); color: var(--text); font-size: 12px; outline: none; }
.connect-all { white-space: nowrap; }

/* ===== KPI ===== */
.kpi-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; }
@media (max-width: 1100px) { .kpi-grid { grid-template-columns: repeat(2, 1fr); } }
.kpi {
  display: flex; align-items: center; gap: 14px;
  padding: 16px 18px;
}
.kpi.warn { border-color: var(--danger-soft); }
.kpi-ic {
  width: 44px; height: 44px; border-radius: 12px; flex-shrink: 0;
  display: grid; place-items: center;
  background: var(--primary-soft); color: var(--primary);
}
.kpi-ic.ok { background: var(--success-soft); color: var(--success); }
.kpi-ic.warn { background: var(--danger-soft); color: var(--danger); }
.kpi-ic.health { background: var(--info-soft); color: var(--info); }
.kpi-main { display: flex; flex-direction: column; gap: 2px; }
.kpi-num { font-size: 28px; font-weight: 800; line-height: 1; color: var(--text); }
.kpi-lbl { font-size: 12.5px; color: var(--text-2); }
.kpi-sub { margin-left: auto; font-size: 12px; color: var(--text-muted); align-self: flex-start; }

/* ===== 主区域 ===== */
.main-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 14px;
  align-items: start;
}
@media (max-width: 1200px) { .main-row { grid-template-columns: 1fr; } }

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 13px 16px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text);
  background: var(--surface-2);
}
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

/* 设备网格 */
.dev-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
  padding: 14px;
}
.dev-card {
  display: flex; gap: 12px; align-items: center;
  padding: 12px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
  transition: border-color 0.15s;
}
.dev-card:hover { border-color: var(--primary); }
.dev-card.offline { opacity: 0.72; }

.ring {
  width: 56px; height: 56px; border-radius: 50%; flex-shrink: 0;
  display: grid; place-items: center;
}
.ring-inner {
  width: 44px; height: 44px; border-radius: 50%;
  background: var(--surface-2); display: grid; place-items: center;
}
.ring-num { font-size: 14px; font-weight: 800; }

.dev-info { min-width: 0; }
.dev-name { font-size: 13px; font-weight: 700; color: var(--text); }
.dev-sub { font-size: 12px; color: var(--text-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.dev-meta { display: flex; gap: 6px; margin-top: 6px; flex-wrap: wrap; }
.dev-stats {
  display: flex; gap: 10px; margin-top: 6px;
  font-size: 11.5px; color: var(--text-muted);
}
.dev-empty {
  grid-column: 1 / -1;
  display: flex; flex-direction: column; align-items: center; gap: 8px;
  color: var(--text-muted); padding: 36px 0;
}
.dev-empty p { margin: 0; font-size: 13px; }

/* 告警面板 */
.alarm-panel { display: flex; flex-direction: column; gap: 14px; }
.today-body { display: flex; gap: 10px; padding: 14px; }
.today-item {
  flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px;
  padding: 12px 8px; border-radius: var(--radius-sm);
  background: var(--surface-2); border: 1px solid var(--border);
}
.today-item.active { border-color: var(--danger-soft); background: var(--danger-soft); }
.today-num { font-size: 24px; font-weight: 800; }
.today-item.active .today-num { color: var(--danger); }
.today-lbl { font-size: 12px; color: var(--text-muted); }

.alarm-list-card { display: flex; flex-direction: column; }
.alarm-list { display: flex; flex-direction: column; }
.alarm-row {
  display: flex; gap: 10px; align-items: flex-start;
  padding: 10px 14px; border-bottom: 1px solid var(--border);
}
.alarm-row:last-child { border-bottom: none; }
.alarm-bar { width: 3px; align-self: stretch; border-radius: 2px; flex-shrink: 0; }
.alarm-main { flex: 1; min-width: 0; }
.alarm-title { display: flex; align-items: center; gap: 8px; }
.alarm-msg {
  font-size: 13px; font-weight: 600; color: var(--text);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.alarm-meta {
  display: flex; gap: 10px; margin-top: 3px;
  font-size: 11.5px; color: var(--text-muted);
  flex-wrap: wrap;
}
.alarm-level { font-size: 12px; font-weight: 700; flex-shrink: 0; }
.more-hint { text-align: center; font-size: 12px; color: var(--text-muted); padding: 8px; }
</style>
