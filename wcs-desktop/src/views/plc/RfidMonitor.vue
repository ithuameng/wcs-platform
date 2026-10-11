<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import {
  RefreshCw,
  Radio,
  Rss,
  Antenna,
  Scan,
  Wifi,
  Tags,
  Zap,
  MoveRight,
} from "lucide-vue-next";
import type { PlcDevice } from "@/types/plc";
import { getDevices, writeVar } from "@/api/plc";
import { createEventSource } from "@/api/sse";
import ToastHost from "@/components/ToastHost.vue";
import { toast } from "@/composables/useToast";

// ==================== 设备选择 ====================
const devices = ref<PlcDevice[]>([]);
const selectedCode = ref("");
const connected = ref(false);
const lastUpdate = ref("--");

const selectedDevice = computed(() => devices.value.find((d) => d.deviceCode === selectedCode.value));

// ==================== 实时推送（SSE） ====================
/** 后端推送的单台设备盘点结果（EPC 事件与 SNAPSHOT 快照共用此结构） */
interface DevicePayload {
  deviceCode: string;
  varName: string;
  value: string;
  prev: string;
  tagCount: number;
  antenna: number;
  rssi: number;
  lastReadTime: string;
  connected: boolean;
  timestamp: number;
}
/** deviceCode → 最近一次推送（切换设备时直接渲染缓存，无需等待下一轮） */
const live = ref<Record<string, DevicePayload>>({});
/** 推送连接状态：connected 已连接 / reconnecting 重连中 / paused 已暂停 */
const pushState = ref<"connected" | "reconnecting" | "paused">("connected");
let es: EventSource | null = null;

function connectSse() {
  closeSse();
  es = createEventSource(["rfid"], (type, data) => {
    if (type === "EPC") {
      applyPayload(data as DevicePayload);
    } else if (type === "SNAPSHOT" && Array.isArray(data?.devices)) {
      data.devices.forEach(applyPayload);
    } else if (type === "GATE") {
      applyGate(data as GatePayload);
    } else if (type === "CHECK") {
      applyCheck(data as CheckPayload);
    }
  }, ["EPC", "SNAPSHOT", "GATE", "CHECK"]);
  es.onopen = () => {
    pushState.value = "connected";
  };
  es.onerror = () => {
    pushState.value = "reconnecting";
  };
}
function closeSse() {
  if (es) {
    es.close();
    es = null;
  }
}
/** 暂停 / 恢复实时推送 */
function toggleLive() {
  if (pushState.value === "paused") {
    connectSse();
  } else {
    closeSse();
    pushState.value = "paused";
  }
}

// ==================== 通道门判向（GATE 事件） ====================
/** 后端判向引擎推送的过门事件（direction=IN 先光电A后光电B / OUT 反之 / null 光电全通复位） */
interface GatePayload {
  deviceCode: string;
  direction: "IN" | "OUT" | null;
  epcList: string[];
  intervalMs: number;
  light: "GREEN" | "RED" | null;
  edgeTime: number;
  timestamp: number;
}
/** 当前设备最近一次判向方向：入 / 出 / 无 */
const gateDirection = ref<"IN" | "OUT" | null>(null);
const gateAt = ref("");
function applyGate(g: GatePayload) {
  if (!g?.deviceCode) return;
  if (g.deviceCode !== selectedCode.value) return;
  if (!g.direction) {
    // 复位事件：两个判向光电均已恢复通光，回到"无状态"
    gateDirection.value = null;
    gateAt.value = "";
    return;
  }
  gateDirection.value = g.direction;
  gateAt.value = new Date(g.timestamp || Date.now()).toLocaleTimeString();
}

// ==================== 过门校验结果（CHECK 事件：WCS→WMS 校验后回推） ====================
/** WCS RfidWmsForwarder 转发 WMS 校验后推送的过门校验结果 */
interface CheckPayload {
  deviceCode: string;
  direction: "IN" | "OUT";
  eventId: string;
  pass: boolean;
  passEpcs: string[];
  failEpcs: { epc: string; reason: string }[];
  matchedDocNumber?: string;
  message?: string;
  timestamp: number;
}
/** 最近一次过门校验结果（PASS 绿 3s / FAIL 红 3s，展示失败原因） */
const checkResult = ref<CheckPayload | null>(null);
function applyCheck(c: CheckPayload) {
  if (!c?.deviceCode) return;
  if (c.deviceCode !== selectedCode.value) return;
  checkResult.value = c;
}

// ==================== 数据渲染 ====================
// 当前可见标签列表（从 ALL_EPCS 解析）
const currentTags = ref<string[]>([]);
const tagCount = ref(0);
const antenna = ref(0);
const rssi = ref(0);
const lastReadTime = ref("--");

/** 记录一条推送（无论是否选中该设备都缓存），选中设备则同时渲染 */
function applyPayload(p: DevicePayload) {
  if (!p?.deviceCode) return;
  live.value[p.deviceCode] = p;
  if (p.deviceCode === selectedCode.value) renderPayload(p);
}

/** 将一条设备推送渲染到当前 UI */
function renderPayload(p: DevicePayload) {
  connected.value = p.connected;
  lastUpdate.value = new Date().toLocaleTimeString();
  const allEpcs = p.value ?? "";
  currentTags.value = allEpcs ? String(allEpcs).split(",").filter(Boolean) : [];
  tagCount.value = p.tagCount ?? currentTags.value.length;
  antenna.value = p.antenna ?? 0;
  rssi.value = p.rssi ?? 0;
  lastReadTime.value = p.lastReadTime || "--";
}

function selectDevice(code: string) {
  selectedCode.value = code;
  // 立即用缓存的最新推送渲染，无需等待下一轮数据
  const p = live.value[code];
  if (p) {
    renderPayload(p);
  } else {
    resetUi();
  }
}
function resetUi() {
  connected.value = false;
  currentTags.value = [];
  tagCount.value = 0;
  antenna.value = 0;
  rssi.value = 0;
  lastReadTime.value = "--";
  gateDirection.value = null;
  gateAt.value = "";
  checkResult.value = null;
}

// ==================== 盘点操作 ====================
const inventorying = ref(false);

async function triggerInventory() {
  if (!selectedCode.value) return;
  inventorying.value = true;
  try {
    await writeVar(selectedCode.value, "INVENTORY", true);
    toast("success", "盘点指令已发送");
    // 盘点结果由后端自动推送（EPC 变化时）；立即用缓存渲染一次最新数据
    const p = live.value[selectedCode.value];
    if (p) renderPayload(p);
  } catch (e: any) {
    toast("error", e?.message || "盘点指令发送失败");
  } finally {
    inventorying.value = false;
  }
}

// ==================== 设备加载 ====================
async function loadDevices() {
  try {
    const all = await getDevices();
    devices.value = all.filter((d) => d.protocol === "RFID_MODBUS");
    if (!selectedCode.value && devices.value.length) {
      selectedCode.value = devices.value[0].deviceCode;
    }
    // 数据完全由后端自动盘点 + SSE 推送驱动，前端只被动接收
    connectSse();
  } catch (e: any) {
    toast("error", e?.message || "加载 RFID 设备失败");
  }
}

onMounted(loadDevices);
onBeforeUnmount(closeSse);

// ==================== 标签详情抽屉 ====================
interface TagDetail {
  epc: string;
  firstSeen: string;
  lastSeen: string;
  count: number;
  rssi: number;
  antenna: number;
}
const detailOpen = ref(false);
const detailTag = ref<TagDetail | null>(null);

function showTagDetail(epc: string) {
  const p = live.value[selectedCode.value];
  detailTag.value = {
    epc,
    firstSeen: p?.lastReadTime || "--",
    lastSeen: p?.lastReadTime || "--",
    count: tagCount.value,
    rssi: p?.rssi ?? 0,
    antenna: p?.antenna ?? 0,
  };
  detailOpen.value = true;
}

// ==================== 信号强度等级 ====================
function rssiLevel(val: number): string {
  if (val >= -50) return "强";
  if (val >= -70) return "中";
  return "弱";
}
function rssiColor(val: number): string {
  if (val >= -50) return "var(--success)";
  if (val >= -70) return "var(--warning)";
  return "var(--danger)";
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat" :class="connected ? 's-on' : 's-off'">
          <span class="stat-ic"><Wifi :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ connected ? "在线" : "离线" }}</span>
            <span class="lbl">{{ selectedDevice ? `${selectedDevice.ip}:${selectedDevice.port}` : "-" }}</span>
          </div>
        </div>
        <div class="stat">
          <span class="stat-ic"><Tags :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ tagCount }}</span>
            <span class="lbl">当前标签</span>
          </div>
        </div>
        <div class="stat" :style="{ '--accent': rssiColor(rssi) }">
          <span class="stat-ic" style="background: color-mix(in srgb, var(--accent) 20%, transparent); color: var(--accent);">
            <Rss :size="15" />
          </span>
          <div class="stat-tx">
            <span class="num" :style="{ color: rssiColor(rssi) }">{{ rssi }}<span class="num-sub">dBm</span></span>
            <span class="lbl">信号强度 · {{ rssiLevel(rssi) }}</span>
          </div>
        </div>
        <div class="stat">
          <span class="stat-ic"><Antenna :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ antenna }}</span>
            <span class="lbl">天线端口</span>
          </div>
        </div>
        <div class="stat" :class="gateDirection === 'IN' ? 's-in' : gateDirection === 'OUT' ? 's-out' : 's-none'">
          <span class="stat-ic"><MoveRight :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ gateDirection === "IN" ? "入" : gateDirection === "OUT" ? "出" : "无" }}</span>
            <span class="lbl">{{ gateAt ? `判向 ${gateAt}` : "通道门方向" }}</span>
          </div>
        </div>
      </div>

      <div class="filters">
        <select :value="selectedCode" class="input sel-dev" @change="selectDevice(($event.target as HTMLSelectElement).value)">
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">
            {{ d.deviceCode }}（{{ d.deviceName }}）
          </option>
          <option v-if="!devices.length" value="" disabled>暂无 RFID 设备</option>
        </select>
        <span class="push-state" :class="'ps-' + pushState">
          <i class="ps-dot"></i>
          <span>{{ pushState === "connected" ? "实时推送中" : pushState === "reconnecting" ? "推送重连中" : "推送已暂停" }}</span>
        </span>
        <button class="btn" @click="toggleLive">
          <Pause :size="15" v-if="pushState !== 'paused'" />
          <Play :size="15" v-else />
          {{ pushState === "paused" ? "恢复推送" : "暂停" }}
        </button>
        <button class="btn" :disabled="pushState === 'paused'" @click="connectSse">
          <RefreshCw :size="15" /> 重新连接
        </button>
        <button class="btn btn-primary" :disabled="!selectedCode || inventorying" @click="triggerInventory">
          <Zap :size="15" :class="{ spin: inventorying }" /> {{ inventorying ? "盘点中…" : "触发盘点" }}
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>

      <!-- 过门校验结果（WCS→WMS 校验后回推） -->
      <div v-if="checkResult" class="check-banner" :class="checkResult.pass ? 'cb-pass' : 'cb-fail'">
        <span class="cb-badge">{{ checkResult.pass ? "PASS" : "FAIL" }}</span>
        <span class="cb-meta mono">#{{ checkResult.eventId }}</span>
        <span v-if="checkResult.pass" class="cb-tx">
          通过 {{ checkResult.passEpcs.length }} 个标签
          <template v-if="checkResult.matchedDocNumber"> · 匹配单据 <b>{{ checkResult.matchedDocNumber }}</b></template>
        </span>
        <span v-else class="cb-tx">
          <template v-if="checkResult.failEpcs.length">
            <span v-for="f in checkResult.failEpcs" :key="f.epc" class="cb-fail-item mono">{{ f.epc }}：{{ f.reason }}</span>
          </template>
          <template v-else>{{ checkResult.message || "校验未通过" }}</template>
        </span>
      </div>
    </div>

    <div class="body">
      <!-- 左：当前标签列表 -->
      <div class="main card">
        <div class="panel-head">
          <Radio :size="16" /><span>当前可见标签</span>
          <span class="panel-sub">{{ selectedCode || "未选择设备" }} · {{ tagCount }} 个标签</span>
        </div>

        <div v-if="currentTags.length" class="tag-head">
          <span class="tag-head-item">天线 <b>CH{{ antenna }}</b></span>
          <span class="tag-head-item" :style="{ color: rssiColor(rssi) }">信号 <b>{{ rssi }}dBm</b></span>
          <span class="tag-head-item">最近读取 <b>{{ lastReadTime }}</b></span>
        </div>
        <div v-if="currentTags.length" class="tag-list">
          <div
            v-for="(tag, i) in currentTags"
            :key="tag"
            class="tag-card"
            :title="tag"
            @click="showTagDetail(tag)"
          >
            <span class="tag-idx">{{ String(i + 1).padStart(2, "0") }}</span>
            <span class="tag-dot" :style="{ background: rssiColor(rssi) }"></span>
            <span class="tag-epc mono">{{ tag }}</span>
            <span class="tag-meta mono" :style="{ color: rssiColor(rssi) }">{{ rssi }}dBm · {{ rssiLevel(rssi) }}</span>
          </div>
        </div>
        <div v-else class="empty">
          <Radio :size="36" class="empty-ic" />
          <div class="empty-tx">
            <strong>暂无标签</strong>
            <span>RFID 读写器未检测到标签，或设备未连接</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 标签详情抽屉 -->
    <div class="drawer-overlay" v-if="detailOpen" @click="detailOpen = false">
      <div class="drawer-panel" @click.stop>
        <div class="drawer-head">
          <Scan :size="18" />
          <span>标签详情</span>
          <button class="drawer-close" @click="detailOpen = false">✕</button>
        </div>
        <div v-if="detailTag" class="drawer-body">
          <div class="detail-row">
            <span class="dl">EPC</span>
            <span class="dv mono">{{ detailTag.epc }}</span>
          </div>
          <div class="detail-row">
            <span class="dl">首次发现</span>
            <span class="dv">{{ detailTag.firstSeen }}</span>
          </div>
          <div class="detail-row">
            <span class="dl">最近读取</span>
            <span class="dv">{{ detailTag.lastSeen }}</span>
          </div>
          <div class="detail-row">
            <span class="dl">读取次数</span>
            <span class="dv">{{ detailTag.count }}</span>
          </div>
          <div class="detail-row">
            <span class="dl">信号强度</span>
            <span class="dv" :style="{ color: rssiColor(detailTag.rssi) }">
              {{ detailTag.rssi }} dBm
              <span class="rssi-dot" :style="{ background: rssiColor(detailTag.rssi) }"></span>
            </span>
          </div>
          <div class="detail-row">
            <span class="dl">天线端口</span>
            <span class="dv">CH{{ detailTag.antenna }}</span>
          </div>
        </div>
      </div>
    </div>

    <ToastHost />
  </div>
</template>

<style scoped>
.page {
  display: flex; flex-direction: column; gap: 14px;
  height: 100%;
  overflow: hidden;
}

/* ===== 顶部统计 ===== */
.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; }
.stat {
  position: relative; overflow: hidden;
  display: flex; align-items: center; gap: 10px; min-width: 118px; flex: 1 1 140px;
  padding: 10px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: linear-gradient(180deg, var(--surface), var(--surface-2));
}
.stat::before {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 3px;
  background: var(--border-strong); opacity: .7;
}
.stat-ic {
  width: 32px; height: 32px; border-radius: 9px; flex-shrink: 0;
  display: grid; place-items: center;
  background: var(--surface-3); color: var(--text-2);
  transition: all .2s;
}
.stat-tx { display: flex; flex-direction: column; line-height: 1.15; min-width: 0; }
.stat .num { font-size: 21px; font-weight: 800; color: var(--text); font-family: var(--mono); letter-spacing: .5px; }
.stat .num-sub { font-size: 12px; font-weight: 600; color: var(--text-muted); }
.stat .lbl { font-size: 12px; color: var(--text-2); }

.stat.s-on::before { background: var(--success); box-shadow: 0 0 8px var(--success); }
.stat.s-on .stat-ic { background: var(--success-soft); color: var(--success); }
.stat.s-on .num { color: var(--success); text-shadow: 0 0 14px var(--success-soft); }
.stat.s-off::before { background: var(--danger); box-shadow: 0 0 8px var(--danger); }
.stat.s-off .stat-ic { background: var(--danger-soft); color: var(--danger); }
.stat.s-off .num { color: var(--danger); text-shadow: 0 0 14px var(--danger-soft); }

.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-dev { min-width: 220px; }
.sel-sm { width: 110px; }
/* ===== SSE 推送状态 ===== */
.push-state {
  display: inline-flex; align-items: center; gap: 6px;
  font-size: 12px; color: var(--text-2); white-space: nowrap;
}
.ps-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--success); flex-shrink: 0; }
.ps-reconnecting .ps-dot { background: var(--warning); animation: updBlink 1.2s ease-in-out infinite; }
.ps-paused .ps-dot { background: var(--text-muted); }
.ps-paused { color: var(--text-muted); }
.upd {
  margin-left: auto; display: inline-flex; align-items: center; gap: 6px;
  font-size: 12px; color: var(--text-muted);
}
.upd::before {
  content: '';
  width: 7px; height: 7px; border-radius: 50%; background: var(--success);
  animation: updBlink 2.4s ease-in-out infinite;
}
@keyframes updBlink {
  0%, 100% { opacity: 1; box-shadow: 0 0 0 0 var(--success); }
  50% { opacity: .45; box-shadow: 0 0 6px 2px transparent; }
}
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ===== 过门校验结果横幅 ===== */
.check-banner {
  display: flex; align-items: center; gap: 12px; flex-wrap: wrap;
  padding: 10px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); font-size: 13px;
  animation: cbIn .25s ease-out;
}
@keyframes cbIn { from { opacity: 0; transform: translateY(-4px); } to { opacity: 1; transform: none; } }
.cb-pass { background: linear-gradient(180deg, var(--success-soft), var(--surface)); border-color: color-mix(in srgb, var(--success) 35%, var(--border)); }
.cb-fail { background: linear-gradient(180deg, var(--danger-soft), var(--surface)); border-color: color-mix(in srgb, var(--danger) 35%, var(--border)); }
.cb-badge {
  flex-shrink: 0; padding: 3px 10px; border-radius: 999px;
  font-size: 12px; font-weight: 800; letter-spacing: 1px;
  color: #fff; background: var(--success); box-shadow: 0 0 10px var(--success-soft);
}
.cb-fail .cb-badge { background: var(--danger); box-shadow: 0 0 10px var(--danger-soft); }
.cb-meta { font-size: 11.5px; color: var(--text-muted); }
.cb-tx { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; color: var(--text-2); font-weight: 600; }
.cb-tx b { color: var(--text); font-family: var(--mono); }
.cb-fail-item {
  padding: 2px 8px; border-radius: 6px; font-size: 12px; font-weight: 600;
  color: var(--danger); background: var(--danger-soft);
}

.body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text);
  background: linear-gradient(180deg, var(--surface-2), var(--surface));
}
.panel-head > svg { color: var(--primary); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.main {
  flex: 1; min-height: 0;
  display: flex; flex-direction: column; overflow: hidden;
}

/* ===== 当前标签列表 ===== */
.tag-head {
  display: flex; align-items: center; gap: 16px;
  padding: 8px 14px 0; font-size: 12px; color: var(--text-2);
}
.tag-head-item { display: inline-flex; align-items: center; gap: 4px; white-space: nowrap; }
.tag-head-item b { color: var(--text); font-family: var(--mono); font-weight: 600; }
.tag-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: 10px; padding: 14px 16px; overflow-y: auto; flex: 1; align-content: start; }
.tag-card {
  position: relative;
  display: flex; align-items: center; gap: 10px; min-width: 0;
  padding: 13px 14px; border: 1px solid var(--border); border-radius: 10px;
  background: linear-gradient(180deg, var(--surface), var(--surface-2));
  cursor: pointer; transition: all .18s; overflow: hidden;
}
.tag-card::before {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 3px;
  background: var(--primary); opacity: 0;
  transition: opacity .18s;
}
.tag-card:hover { border-color: var(--primary); box-shadow: var(--shadow-sm); transform: translateY(-1px); }
.tag-card:hover::before { opacity: 1; }
.tag-idx {
  display: grid; place-items: center;
  min-width: 26px; height: 26px; padding: 0 5px;
  font-size: 12px; font-weight: 800; color: var(--text-2);
  font-family: var(--mono); background: var(--surface-3);
  border-radius: 7px; flex-shrink: 0;
}
.tag-dot { width: 10px; height: 10px; border-radius: 50%; flex-shrink: 0; box-shadow: 0 0 6px currentColor; }
.tag-epc {
  font-size: 16px; font-weight: 700; color: var(--text);
  font-family: var(--mono); letter-spacing: .3px;
  flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.tag-meta {
  flex-shrink: 0;
  font-size: 11.5px; font-weight: 600;
  font-family: var(--mono); white-space: nowrap;
  opacity: .85;
}

/* ===== 通道门方向卡片 ===== */
.stat.s-in::before { background: var(--success); box-shadow: 0 0 8px var(--success); }
.stat.s-in .stat-ic { background: var(--success-soft); color: var(--success); }
.stat.s-in .num { color: var(--success); text-shadow: 0 0 14px var(--success-soft); }
.stat.s-out::before { background: var(--primary); box-shadow: 0 0 8px var(--primary); }
.stat.s-out .stat-ic { background: var(--primary-soft); color: var(--primary); }
.stat.s-out .num { color: var(--primary); text-shadow: 0 0 14px var(--primary-soft); }
.stat.s-none .num { color: var(--text-muted); }
.stat.s-none::before { background: var(--border-strong); opacity: .7; }

/* ===== 空状态 ===== */
.empty {
  flex: 1;
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px;
  padding: 40px 20px; text-align: center;
}
.empty-ic { color: var(--text-muted); opacity: .5; }
.empty-tx { display: flex; flex-direction: column; gap: 4px; }
.empty-tx strong { font-size: 15px; color: var(--text); }
.empty-tx span { font-size: 13px; color: var(--text-muted); }

/* ===== 标签详情抽屉 ===== */
.drawer-overlay {
  position: fixed; inset: 0; z-index: 200;
  background: rgba(0,0,0,0.3);
  display: flex; justify-content: flex-end;
}
.drawer-panel {
  width: 380px; max-width: 90vw; height: 100%;
  background: var(--surface); display: flex; flex-direction: column;
  box-shadow: -4px 0 20px rgba(0,0,0,0.1);
}
.drawer-head {
  display: flex; align-items: center; gap: 10px;
  padding: 16px 18px; border-bottom: 1px solid var(--border);
  font-size: 15px; font-weight: 700; color: var(--text);
}
.drawer-head > svg { color: var(--primary); }
.drawer-close {
  margin-left: auto; width: 28px; height: 28px;
  display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: 7px;
  background: var(--surface-2); color: var(--text-2); cursor: pointer;
  font-size: 14px; transition: all .15s;
}
.drawer-close:hover { color: var(--danger); border-color: var(--danger); }
.drawer-body { padding: 18px; display: flex; flex-direction: column; gap: 14px; }
.detail-row { display: flex; flex-direction: column; gap: 4px; }
.dl { font-size: 11px; font-weight: 600; color: var(--text-muted); text-transform: uppercase; letter-spacing: .5px; }
.dv { font-size: 14px; font-weight: 600; color: var(--text); display: flex; align-items: center; gap: 8px; }
.rssi-dot { width: 8px; height: 8px; border-radius: 50%; display: inline-block; }
</style>