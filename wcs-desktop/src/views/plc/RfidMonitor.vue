<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import {
  RefreshCw,
  Radio,
  Rss,
  Antenna,
  Tablet,
  Hash,
  Scan,
  Wifi,
  Activity,
  Tags,
  Zap,
  EyeOff,
  Copy,
  Pause,
  Play,
  MoveRight,
} from "lucide-vue-next";
import type { PlcDevice, PlcVariable } from "@/types/plc";
import { getDevices, getVariables, writeVar } from "@/api/plc";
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
    }
  }, ["EPC", "SNAPSHOT", "GATE"]);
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

// ==================== 变量点表 ====================
const variables = ref<PlcVariable[]>([]);

async function loadVariables() {
  if (!selectedCode.value) return;
  try {
    variables.value = await getVariables(selectedCode.value);
  } catch (e: any) {
    // 点表可能未配置，非致命
    variables.value = [];
  }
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

  // 更新标签历史
  const now = new Date().toLocaleTimeString();
  const nowTs = Date.now();
  for (const tag of currentTags.value) {
    const existing = tagHistory.value.get(tag);
    if (existing) {
      existing.lastSeen = now;
      existing.lastSeenTs = nowTs;
      existing.count++;
      existing.rssi = rssi.value;
      existing.antenna = antenna.value;
    } else {
      tagHistory.value.set(tag, {
        epc: tag,
        firstSeen: now,
        lastSeen: now,
        firstSeenTs: nowTs,
        lastSeenTs: nowTs,
        count: 1,
        rssi: rssi.value,
        antenna: antenna.value,
      });
    }
  }
  trimHistory();
}

function selectDevice(code: string) {
  selectedCode.value = code;
  tagHistory.value.clear();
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
}

// ==================== 标签历史 ====================
interface TagHistoryItem {
  epc: string;
  firstSeen: string;
  lastSeen: string;
  firstSeenTs: number;
  lastSeenTs: number;
  count: number;
  rssi: number;
  antenna: number;
}
const tagHistory = ref<Map<string, TagHistoryItem>>(new Map());
// 标签历史容量上限：超出后自动淘汰最近未读取到的旧标签
const MAX_HISTORY = 50;
function trimHistory() {
  if (tagHistory.value.size <= MAX_HISTORY) return;
  // 按 lastSeenTs 升序取最旧的，淘汰超出部分
  const sorted = Array.from(tagHistory.value.entries()).sort((a, b) => a[1].lastSeenTs - b[1].lastSeenTs);
  const overflow = sorted.length - MAX_HISTORY;
  for (let i = 0; i < overflow; i++) tagHistory.value.delete(sorted[i][0]);
}
// 标签历史展示上限：默认仅展示最近 50 条，其余仍在内存中（受 MAX_HISTORY 淘汰）
const DISPLAY_LIMIT = 50;
const tagHistoryList = computed(() => {
  // 默认按时间降序：最近读取到的标签排最前
  return Array.from(tagHistory.value.values())
    .sort((a, b) => b.lastSeenTs - a.lastSeenTs)
    .slice(0, DISPLAY_LIMIT);
});
const totalUniqueTags = computed(() => tagHistory.value.size);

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
    await loadVariables();
    // 数据完全由后端自动盘点 + SSE 推送驱动，前端只被动接收
    connectSse();
  } catch (e: any) {
    toast("error", e?.message || "加载 RFID 设备失败");
  }
}

onMounted(loadDevices);
onBeforeUnmount(closeSse);

// ==================== 标签详情抽屉 ====================
const detailOpen = ref(false);
const detailTag = ref<TagHistoryItem | null>(null);

function showTagDetail(tag: TagHistoryItem) {
  detailTag.value = tag;
  detailOpen.value = true;
}

// ==================== 清空历史 ====================
function clearHistory() {
  tagHistory.value.clear();
  toast("success", "标签历史已清空");
}

// ==================== 变量值复制 ====================
async function copyValue(name: string, value: unknown) {
  const text = String(value ?? "");
  if (!text || text === "-") return;
  try {
    await navigator.clipboard.writeText(text);
    toast("success", `已复制 ${name}`);
  } catch {
    toast("error", "复制失败，请手动选择复制");
  }
}

// ==================== 变量原始值 ====================
/** 变量原始值区：从最近一次推送的 payload 取值 */
function rawValue(name: string): string {
  const p = live.value[selectedCode.value];
  if (!p) return "-";
  switch (name) {
    case "ALL_EPCS":
      return p.value || "-";
    case "TAG_COUNT":
      return p.tagCount != null ? String(p.tagCount) : "-";
    case "ANTENNA":
      return p.antenna != null ? String(p.antenna) : "-";
    case "RSSI":
      return p.rssi != null ? String(p.rssi) : "-";
    case "LAST_READ_TIME":
      return p.lastReadTime || "-";
    default:
      return (p as Record<string, any>)[name] ?? "-";
  }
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
        <div class="stat">
          <span class="stat-ic"><Hash :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ totalUniqueTags }}</span>
            <span class="lbl">累计标签</span>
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
        <button class="btn btn-danger-soft" @click="clearHistory" :disabled="!tagHistory.size">
          <EyeOff :size="15" /> 清空历史
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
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
            @click="showTagDetail(tagHistory.get(tag) ?? { epc: tag, firstSeen: '--', lastSeen: '--', firstSeenTs: 0, lastSeenTs: 0, count: 0, rssi, antenna })"
          >
            <span class="tag-idx">{{ String(i + 1).padStart(2, "0") }}</span>
            <span class="tag-dot" :style="{ background: rssiColor(rssi) }"></span>
            <span class="tag-epc mono">{{ tag }}</span>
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

      <!-- 右：标签历史 -->
      <div class="side card">
        <div class="panel-head">
          <Activity :size="16" /><span>标签历史</span>
          <span class="panel-sub">累计 {{ totalUniqueTags }} 种</span>
        </div>
        <div class="history-list">
          <div
            v-for="item in tagHistoryList"
            :key="item.epc"
            class="history-item"
            :class="{ active: currentTags.includes(item.epc) }"
            @click="showTagDetail(item)"
          >
            <div class="his-top">
              <span class="his-epc mono">{{ item.epc }}</span>
              <span class="his-count">{{ item.count }}x</span>
            </div>
            <div class="his-meta">
              <span class="his-meta-item">首次 {{ item.firstSeen }}</span>
              <span class="his-meta-item">最近 {{ item.lastSeen }}</span>
            </div>
            <div class="his-bar">
              <i class="his-bar-fill" :style="{ width: Math.min(100, item.count * 10) + '%' }"></i>
            </div>
          </div>
          <div v-if="!tagHistoryList.length" class="empty-mini">暂无标签历史记录</div>
        </div>
      </div>
    </div>

    <!-- 变量原始值 -->
    <div class="raw card" v-if="variables.length">
      <div class="panel-head">
        <Tablet :size="16" /><span>变量原始值</span>
        <span class="panel-sub">RFID 变量点表实时数据</span>
      </div>
      <div class="raw-grid">
        <div v-for="v in variables" :key="v.varName" class="raw-item">
          <span class="raw-name">{{ v.varName }}</span>
          <span class="raw-addr mono">{{ v.varAddress }}</span>
          <span class="raw-val mono" :title="rawValue(v.varName)">{{ rawValue(v.varName) }}</span>
          <button class="raw-copy" title="复制值" @click="copyValue(v.varName, rawValue(v.varName))">
            <Copy :size="12" />
          </button>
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
.page { display: flex; flex-direction: column; gap: 14px; }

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

.body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 14px;
  align-items: start;
}
@media (max-width: 1100px) { .body { grid-template-columns: 1fr; } }

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text);
  background: linear-gradient(180deg, var(--surface-2), var(--surface));
}
.panel-head > svg { color: var(--primary); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.main, .side { display: flex; flex-direction: column; overflow: hidden; max-height: 480px; }

/* ===== 当前标签列表 ===== */
.tag-head {
  display: flex; align-items: center; gap: 16px;
  padding: 8px 14px 0; font-size: 12px; color: var(--text-2);
}
.tag-head-item { display: inline-flex; align-items: center; gap: 4px; white-space: nowrap; }
.tag-head-item b { color: var(--text); font-family: var(--mono); font-weight: 600; }
.tag-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 8px; padding: 12px 14px; overflow-y: auto; flex: 1; align-content: start; }
.tag-card {
  display: flex; align-items: center; gap: 8px; min-width: 0;
  padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px;
  background: linear-gradient(180deg, var(--surface), var(--surface-2));
  cursor: pointer; transition: all .15s; overflow: hidden;
}
.tag-card:hover { border-color: var(--primary); box-shadow: var(--shadow-sm); transform: translateY(-1px); }
.tag-idx { font-size: 10px; font-weight: 700; color: var(--text-muted); font-family: var(--mono); flex-shrink: 0; }
.tag-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.tag-epc {
  font-size: 12.5px; font-weight: 600; color: var(--text);
  font-family: var(--mono);
  flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}

/* ===== 标签历史 ===== */
.history-list { display: flex; flex-direction: column; gap: 6px; padding: 12px; overflow-y: auto; flex: 1; }
.history-item {
  padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface); cursor: pointer; transition: all .15s;
  display: flex; flex-direction: column; gap: 4px;
}
.history-item:hover { border-color: var(--primary); background: var(--primary-soft); }
.history-item.active { border-color: color-mix(in srgb, var(--success) 40%, var(--border)); background: var(--success-soft); }
.his-top { display: flex; align-items: center; gap: 8px; }
.his-epc { font-size: 12px; font-weight: 600; color: var(--text); flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; }
.his-count { font-size: 11px; font-weight: 700; color: var(--primary); font-family: var(--mono); }
.his-meta { display: flex; gap: 10px; font-size: 10.5px; color: var(--text-muted); }
.his-bar { height: 3px; background: var(--surface-3); border-radius: 2px; overflow: hidden; }
.his-bar-fill { display: block; height: 100%; background: var(--primary); border-radius: 2px; transition: width .3s; }

/* ===== 通道门方向卡片 ===== */
.stat.s-in::before { background: var(--success); box-shadow: 0 0 8px var(--success); }
.stat.s-in .stat-ic { background: var(--success-soft); color: var(--success); }
.stat.s-in .num { color: var(--success); text-shadow: 0 0 14px var(--success-soft); }
.stat.s-out::before { background: var(--primary); box-shadow: 0 0 8px var(--primary); }
.stat.s-out .stat-ic { background: var(--primary-soft); color: var(--primary); }
.stat.s-out .num { color: var(--primary); text-shadow: 0 0 14px var(--primary-soft); }
.stat.s-none .num { color: var(--text-muted); }
.stat.s-none::before { background: var(--border-strong); opacity: .7; }

/* ===== 变量原始值 ===== */
.raw { display: flex; flex-direction: column; overflow: hidden; }
.raw-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 8px; padding: 14px; }
.raw-item {
  display: flex; flex-direction: column; gap: 3px;
  padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface-2); position: relative; min-width: 0;
}
.raw-name { font-size: 12px; font-weight: 600; color: var(--text); }
.raw-addr { font-size: 10px; color: var(--text-muted); }
.raw-val {
  font-size: 15px; font-weight: 700; color: var(--primary); margin-top: 2px;
  overflow: hidden; white-space: nowrap; text-overflow: ellipsis;
}
.raw-copy {
  position: absolute; top: 8px; right: 8px;
  width: 20px; height: 20px;
  display: grid; place-items: center;
  border: none; background: transparent; padding: 0;
  color: var(--text-2); cursor: pointer; transition: color .15s;
}
.raw-copy:hover { color: var(--primary); }

/* ===== 空状态 ===== */
.empty {
  display: flex; flex-direction: column; align-items: center; gap: 10px;
  padding: 40px 20px; text-align: center;
}
.empty-ic { color: var(--text-muted); opacity: .5; }
.empty-tx { display: flex; flex-direction: column; gap: 4px; }
.empty-tx strong { font-size: 15px; color: var(--text); }
.empty-tx span { font-size: 13px; color: var(--text-muted); }
.empty-mini {
  display: flex; align-items: center; justify-content: center;
  color: var(--text-muted); font-size: 13px; padding: 20px 0; text-align: center;
}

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