<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import {
  RefreshCw,
  Radio,
  Save,
  CircleDot,
  PlugZap,
  Pencil,
  Pause,
  Play,
  Waypoints,
  Activity,
} from "lucide-vue-next";
import type { IoDeviceInfo, IoEngineStatus } from "@/types/plc";
import { ioDevices, ioPing, ioReadRaw, ioStations, ioSaveStations, ioEngineStatus } from "@/api/plc";
import { createEventSource } from "@/api/sse";
import Drawer from "@/components/Drawer.vue";
import ToastHost from "@/components/ToastHost.vue";
import { toast } from "@/composables/useToast";

const devices = ref<IoDeviceInfo[]>([]);
const selectedCode = ref("");
const engine = ref<IoEngineStatus | null>(null);
const rawBits = ref<number[]>([]);
const rawHex = ref("");
const connected = ref(false);
const loading = ref(false);
const lastUpdate = ref("--");
const saving = ref(false);

const stationList = ref<string[]>([]);
const stationDirty = ref(false);

const selectedDevice = computed(() => devices.value.find((d) => d.deviceCode === selectedCode.value));

const totalChannels = computed(() => engine.value?.totalChannels ?? 8);
// ON=占用，OFF=空闲（设备实际语义与后端 occupied 字段相反，直接按 value 统计）
const occupiedChannels = computed(() => (engine.value?.stations ?? []).filter((s) => s.value === true).length);
const idleChannels = computed(() => (engine.value?.stations ?? []).filter((s) => s.value === false).length);
const usagePct = computed(() =>
  totalChannels.value ? Math.round((occupiedChannels.value / totalChannels.value) * 100) : 0
);

// 机架通道：由 engine.stations 提供（value/occupied/index）
const rack = computed(() => {
  const arr: { idx: number; value: boolean | null; occupied: boolean; station?: string }[] = [];
  const st = engine.value?.stations ?? {} as Record<number, any>;
  const n = totalChannels.value;
  for (let i = 0; i < n; i++) {
    const s = st[i];
    if (s) arr.push({ idx: s.index, value: s.value, occupied: s.occupied, station: stationList.value[i] });
    else arr.push({ idx: i, value: null, occupied: false });
  }
  return arr;
});

const rackCols = computed(() => (totalChannels.value > 16 ? 16 : 8));

async function loadDevices() {
  try {
    devices.value = await ioDevices();
    if (!selectedCode.value && devices.value.length) {
      selectedCode.value = devices.value[0].deviceCode;
    }
    if (selectedCode.value) await loadAll();
    // 通道状态由后端轮询引擎 + SSE 推送驱动，前端被动接收；手动「刷新」按钮兜底拉全量
    connectSse();
  } catch (e: any) {
    toast("error", e?.message || "加载 IO 设备失败");
  }
}

async function loadAll() {
  if (!selectedCode.value) return;
  loading.value = true;
  try {
    engine.value = await ioEngineStatus(selectedCode.value);
    connected.value = engine.value?.connected ?? false;
    await loadRaw();
    const st = await ioStations(selectedCode.value);
    stationList.value = st.stations ?? [];
    stationDirty.value = false;
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch (e: any) {
    toast("error", e?.message || "加载 IO 状态失败");
  } finally {
    loading.value = false;
  }
}

async function loadRaw() {
  if (!selectedCode.value) return;
  const d = selectedDevice.value;
  if (!d || !d.ip) {
    rawBits.value = [];
    rawHex.value = "";
    return;
  }
  try {
    const r = await ioReadRaw(d.ip, d.port ?? 10001, d.modbusUnitId ?? 1);
    rawBits.value = r.bits ?? [];
    rawHex.value = r.hex ?? "";
    if (r.connected !== undefined) connected.value = r.connected;
  } catch (e: any) {
    rawBits.value = [];
    rawHex.value = "";
  }
}

async function ping() {
  const d = selectedDevice.value;
  if (!d) return toast("error", "请选择 IO 设备");
  try {
    const r = await ioPing(d.ip, d.port, d.modbusUnitId ?? 1);
    toast(r.reachable ? "success" : "error", r.reachable ? `PING ${d.ip} 可达` : `PING ${d.ip} 不可达`);
  } catch (e: any) {
    toast("error", e?.message || "PING 失败");
  }
}

function selectCode(code: string) {
  selectedCode.value = code;
  loadAll();
}

// ==================== 实时推送（SSE） ====================
/** 推送连接状态：connected 已连接 / reconnecting 重连中 / paused 已暂停 */
const pushState = ref<"connected" | "reconnecting" | "paused">("connected");
let es: EventSource | null = null;

/** SSE payload 结构与 IoEngineStatus 对齐，直接灌入 engine 渲染 */
function applyPush(data: any) {
  if (!data || data.deviceCode !== selectedCode.value) return;
  engine.value = data;
  connected.value = !!data.connected;
  lastUpdate.value = new Date().toLocaleTimeString();
}

function connectSse() {
  closeSse();
  es = createEventSource(["io"], (type, data) => {
    if (type === "IO_STATE") {
      applyPush(data);
    } else if (type === "SNAPSHOT" && Array.isArray(data?.devices)) {
      data.devices.forEach(applyPush);
    }
  }, ["IO_STATE", "SNAPSHOT"]);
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

onMounted(loadDevices);
onBeforeUnmount(closeSse);

// ==================== 通道编辑 ====================
const editOpen = ref(false);
const editIdx = ref(-1);
const editName = ref("");

function openEdit(idx: number) {
  editIdx.value = idx;
  editName.value = stationList.value[idx] ?? "";
  editOpen.value = true;
}

async function saveStationName() {
  if (editIdx.value < 0) return;
  const arr = [...stationList.value];
  arr[editIdx.value] = editName.value.trim();
  stationList.value = arr;
  stationDirty.value = true;
  editOpen.value = false;
  await saveStations();
}

async function saveStations() {
  if (!selectedCode.value) return;
  saving.value = true;
  try {
    const r = await ioSaveStations(selectedCode.value, stationList.value);
    if (r?.success === false) toast("error", r.message || "保存失败");
    else {
      toast("success", "工位映射已保存");
      stationDirty.value = false;
    }
    await loadAll();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat" :class="connected ? 's-on' : 's-off'">
          <span class="stat-ic"><PlugZap :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ connected ? "在线" : "离线" }}</span>
            <span class="lbl">{{ selectedDevice ? selectedDevice.ip : "-" }}</span>
          </div>
        </div>
        <div class="stat">
          <span class="stat-ic"><CircleDot :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ totalChannels }}</span>
            <span class="lbl">通道总数</span>
          </div>
        </div>
        <div class="stat s-occ">
          <span class="stat-ic"><Activity :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ occupiedChannels }}</span>
            <span class="lbl">已占用</span>
          </div>
        </div>
        <div class="stat s-idle">
          <span class="stat-ic"><Radio :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ idleChannels }}</span>
            <span class="lbl">空闲</span>
          </div>
        </div>
        <div class="stat s-usage">
          <span class="stat-ic"><Activity :size="15" /></span>
          <div class="stat-tx">
            <span class="num">{{ usagePct }}<span class="num-sub">%</span></span>
            <span class="lbl">占用率</span>
            <div class="usage-bar"><i :style="{ width: usagePct + '%' }"></i></div>
          </div>
        </div>
      </div>
      <div class="filters">
        <select v-model="selectedCode" class="input sel-dev" @change="selectCode(selectedCode)">
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
        </select>
        <span class="push-state" :class="pushState === 'paused' ? 'ps-paused' : pushState === 'reconnecting' ? 'ps-reconnecting' : ''">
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
        <button class="btn" :disabled="loading" @click="loadAll">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <button class="btn btn-sm" @click="ping"><Radio :size="14" /> PING</button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>
    </div>

    <div class="body">
      <!-- 左：通道机架 -->
      <div class="main card">
        <div class="panel-head">
          <PlugZap :size="16" /><span>通道机架</span>
          <span class="panel-sub">{{ selectedCode || "未选择设备" }} · {{ rackCols }} 通道/行 · 双击编辑工位</span>
        </div>
        <div class="rack" :style="{ gridTemplateColumns: `repeat(${rackCols}, 1fr)` }">
          <div
            v-for="ch in rack"
            :key="ch.idx"
            class="chan"
            :class="{ active: ch.value === true, off: ch.value === false }"
            :title="ch.station ? `CH${ch.idx} · 工位 ${ch.station}` : `CH${ch.idx}`"
            @dblclick="openEdit(ch.idx)"
          >
            <div class="chan-top">
              <span class="chan-idx mono">CH{{ String(ch.idx).padStart(2, "0") }}</span>
              <span v-if="ch.value !== null" class="led" :class="ch.value ? 'led-on' : 'led-off'"></span>
            </div>
            <div class="chan-val">
              <template v-if="ch.value === true">ON</template>
              <template v-else-if="ch.value === false">OFF</template>
              <template v-else>-</template>
            </div>
            <div class="chan-station">{{ ch.station || "空闲" }}</div>
            <button class="chan-edit" @click.stop="openEdit(ch.idx)"><Pencil :size="11" /></button>
          </div>
        </div>
      </div>

      <!-- 右：寄存器原始值 -->
      <div class="side card">
        <div class="panel-head">
          <CircleDot :size="16" /><span>原始寄存器</span>
          <span class="panel-sub mono">{{ rawHex || "-" }}</span>
        </div>
        <div class="bits">
          <div v-for="(b, i) in rawBits" :key="i" class="bit" :class="{ on: b === 1 }">
            <span class="bit-i mono">B{{ i }}</span>
            <span class="bit-v mono">{{ b ?? "?" }}</span>
          </div>
          <div v-if="!rawBits.length" class="empty-mini">暂无寄存器数据</div>
        </div>
      </div>
    </div>

    <!-- 工位映射 -->
    <div class="map card">
      <div class="panel-head">
        <Waypoints :size="16" /><span>工位映射</span>
        <span class="panel-sub">状态随实时刷新 · 已配置 {{ stationList.filter((s) => s.trim()).length }} / {{ totalChannels }} 通道</span>
        <button class="btn btn-sm btn-primary map-save" :disabled="saving || !stationDirty" @click="saveStations">
          <Save :size="14" /> {{ saving ? "保存中…" : "保存映射" }}
        </button>
      </div>
      <div class="map-list">
        <div v-for="(_, i) in stationList" :key="i" class="map-row">
          <span class="map-idx mono">CH{{ String(i).padStart(2, "0") }}</span>
          <input
            v-model="stationList[i]"
            class="input"
            @input="stationDirty = true"
          />
        </div>
        <div v-if="!stationList.length" class="empty-mini">暂无工位配置</div>
      </div>
    </div>

    <!-- 通道编辑抽屉 -->
    <Drawer v-model:open="editOpen" title="编辑工位" :width="420">
      <div class="form-grid">
        <label class="field">
          <span class="field-lbl">通道</span>
          <div class="read-only mono">CH{{ String(editIdx).padStart(2, "0") }}</div>
        </label>
        <label class="field">
          <span class="field-lbl">工位名称</span>
          <input v-model="editName" class="input" placeholder="如 分拣出口 1" @keyup.enter="saveStationName" />
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="editOpen = false">取消</button>
        <button class="btn btn-primary" @click="saveStationName"><Save :size="15" /> 保存</button>
      </template>
    </Drawer>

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
  display: flex; align-items: center; gap: 10px; min-width: 118px; flex: 1 1 150px;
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
.stat.s-occ::before { background: var(--success); box-shadow: 0 0 8px var(--success); }
.stat.s-occ .stat-ic { background: var(--success-soft); color: var(--success); }
.stat.s-occ .num { color: var(--success); }
.stat.s-idle .stat-ic { background: var(--surface-3); color: var(--text-muted); }
.stat.s-idle .num { color: var(--text-muted); }
.stat.s-usage { min-width: 160px; }
.stat.s-usage::before { background: var(--primary); box-shadow: 0 0 8px var(--primary); }
.stat.s-usage .stat-ic { background: var(--primary-soft); color: var(--primary); }
.stat.s-usage .num { color: var(--primary); }
.usage-bar {
  width: 100%; height: 4px; margin-top: 5px;
  background: var(--surface-3); border-radius: 2px; overflow: hidden;
}
.usage-bar i {
  display: block; height: 100%; border-radius: 2px;
  background: linear-gradient(90deg, var(--success), var(--primary));
  transition: width .3s ease; box-shadow: 0 0 6px var(--success);
}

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
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 14px;
  align-items: start;
}
@media (max-width: 1000px) { .body { grid-template-columns: 1fr; } }

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text);
  background: linear-gradient(180deg, var(--surface-2), var(--surface));
}
.panel-head > svg { color: var(--primary); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.main, .side { display: flex; flex-direction: column; overflow: hidden; }

/* ===== 机架 ===== */
.rack { display: grid; gap: 10px; padding: 14px; }
.chan {
  position: relative; aspect-ratio: 1 / 0.62; border-radius: 10px;
  border: 1px solid var(--border);
  background: linear-gradient(180deg, var(--surface), var(--surface-2));
  padding: 8px 9px; cursor: pointer; transition: all .15s; overflow: hidden;
  display: flex; flex-direction: column; gap: 3px;
}
.chan::before {
  content: '';
  position: absolute; top: 0; left: 0; right: 0; height: 3px;
  background: var(--border-strong); transition: all .15s;
}
.chan:hover { border-color: var(--primary); box-shadow: var(--shadow-sm); transform: translateY(-1px); }
.chan.off::before { background: var(--text-muted); opacity: .55; }
.chan.off { background: linear-gradient(180deg, var(--surface-3), var(--surface-2)); }
.chan.active {
  border-color: color-mix(in srgb, var(--success) 40%, var(--border));
  background: linear-gradient(180deg, var(--success-soft), var(--surface));
  box-shadow: 0 0 14px var(--success-soft);
}
.chan.active::before { background: var(--success); box-shadow: 0 0 8px var(--success); opacity: 1; }
.chan-top { display: flex; align-items: center; justify-content: space-between; }
.chan-idx { font-size: 11px; color: var(--text-muted); font-family: var(--mono); letter-spacing: .5px; }
/* 通道状态灯：ON 青亮呼吸 / OFF 灰 */
.led { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.led-off { background: var(--border-strong); }
.led-on {
  background: var(--success); box-shadow: 0 0 8px var(--success);
  animation: ledPulse 1.4s ease-in-out infinite;
}
@keyframes ledPulse {
  0%, 100% { opacity: 1; }
  50% { opacity: .4; }
}
.chan-val {
  font-size: 16px; font-weight: 800; font-family: var(--mono); color: var(--text-muted);
  letter-spacing: .5px; margin-top: 1px;
}
.chan.active .chan-val { color: var(--success); text-shadow: 0 0 12px var(--success-soft); }
.chan-station {
  font-size: 11px; color: var(--text-2);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.chan-edit {
  position: absolute; top: 6px; right: 6px;
  width: 20px; height: 20px; display: grid; place-items: center;
  border: none; border-radius: 5px; background: var(--surface); color: var(--text-2);
  cursor: pointer; opacity: 0; transition: opacity .15s;
}
.chan:hover .chan-edit { opacity: 1; }
.chan-edit:hover { color: var(--primary); }

/* ===== 寄存器 ===== */
.bits { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; padding: 14px; }
.bit {
  display: flex; flex-direction: column; gap: 3px;
  border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface-2); padding: 7px 8px; text-align: center;
  transition: all .15s;
}
.bit:hover { border-color: var(--border-strong); }
.bit.on {
  border-color: color-mix(in srgb, var(--success) 45%, var(--border));
  background: var(--success-soft); box-shadow: 0 0 10px var(--success-soft);
}
.bit-i { font-size: 10px; color: var(--text-muted); font-family: var(--mono); }
.bit-v { font-size: 14px; font-weight: 700; color: var(--text-2); font-family: var(--mono); }
.bit.on .bit-v { color: var(--success); }

/* ===== 工位映射 ===== */
.map { display: flex; flex-direction: column; overflow: hidden; }
.map-save { margin-left: 12px; }
.map-list {
  display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 8px; padding: 14px;
}
.map-row {
  position: relative; overflow: hidden;
  display: flex; align-items: center; gap: 10px;
  border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface); padding: 7px 10px;
  transition: border-color .15s, box-shadow .15s, background .15s;
}
.map-row::before {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 3px;
  background: var(--border-strong);
}
.map-row:focus-within { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary-soft); }
.map-idx { font-size: 11px; color: var(--text-muted); font-family: var(--mono); flex-shrink: 0; width: 40px; }
.map-row .input { flex: 1; min-width: 0; }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
.read-only {
  padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface-2); color: var(--text); font-size: 13px;
}

.empty-mini {
  display: flex; align-items: center; justify-content: center;
  color: var(--text-muted); font-size: 13px; padding: 20px 0; text-align: center;
  grid-column: 1 / -1; min-height: 64px;
}
</style>
