<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  RefreshCw,
  Radio,
  Save,
  CircleDot,
  PlugZap,
  Pencil,
  Waypoints,
} from "lucide-vue-next";
import type { IoDeviceInfo, IoEngineStatus } from "@/types/plc";
import { ioDevices, ioPing, ioReadRaw, ioStations, ioSaveStations, ioEngineStatus } from "@/api/plc";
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

// 机架通道：由 engine.stations 提供（value/occupied/index）
const rack = computed(() => {
  const arr: { idx: number; value: boolean | null; occupied: boolean; station?: string }[] = [];
  const st = engine.value?.stations ?? {};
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

const polling = ref<number>(0);
let timer: any = null;
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(() => loadAll(), polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}
onMounted(() => { loadDevices(); startPoll(); });
onBeforeUnmount(stopPoll);
watch(polling, () => startPoll());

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
          <span class="num">{{ connected ? "在线" : "离线" }}</span>
          <span class="lbl">{{ selectedDevice ? selectedDevice.ip : "-" }}</span>
        </div>
        <div class="stat"><span class="num">{{ totalChannels }}</span><span class="lbl">通道总数</span></div>
        <div class="stat s-occ"><span class="num">{{ occupiedChannels }}</span><span class="lbl">已占用</span></div>
        <div class="stat s-idle"><span class="num">{{ idleChannels }}</span><span class="lbl">空闲</span></div>
      </div>
      <div class="filters">
        <select v-model="selectedCode" class="input sel-dev" @change="selectCode(selectedCode)">
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
        </select>
        <select v-model.number="polling" class="input sel-sm">
          <option :value="0">不自动刷新</option>
          <option :value="1">1s 刷新</option>
          <option :value="3">3s 刷新</option>
        </select>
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
          <span class="panel-sub">{{ selectedCode || "未选择设备" }} · {{ rackCols }} 通道/行</span>
        </div>
        <div class="rack" :style="{ gridTemplateColumns: `repeat(${rackCols}, 1fr)` }">
          <div
            v-for="ch in rack"
            :key="ch.idx"
            class="chan"
            :class="{ occupied: ch.occupied, active: ch.value === true }"
            :title="ch.station ? `工位 ${ch.station}` : `通道 ${ch.idx}（空闲）`"
            @dblclick="openEdit(ch.idx)"
          >
            <div class="chan-top">
              <span class="chan-idx">CH{{ ch.idx }}</span>
              <span v-if="ch.occupied" class="dot"></span>
            </div>
            <div class="chan-val">
              <template v-if="ch.value === true">ON</template>
              <template v-else-if="ch.value === false">OFF</template>
              <template v-else>-</template>
            </div>
            <div class="chan-station">{{ ch.station || "空闲" }}</div>
            <button v-if="ch.occupied" class="chan-edit" @click.stop="openEdit(ch.idx)"><Pencil :size="11" /></button>
          </div>
        </div>
      </div>

      <!-- 右：寄存器原始值 + 工位映射 -->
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
        <span class="panel-sub">双击机架通道也可编辑 · {{ stationList.filter((s) => s.trim()).length }} / {{ totalChannels }} 已配置</span>
        <button class="btn btn-sm btn-primary map-save" :disabled="saving || !stationDirty" @click="saveStations">
          <Save :size="14" /> {{ saving ? "保存中…" : "保存映射" }}
        </button>
      </div>
      <div class="map-grid">
        <div v-for="(_, i) in stationList" :key="i" class="map-item">
          <span class="map-idx mono">CH{{ i }}</span>
          <input
            v-model="stationList[i]"
            class="input"
            placeholder="空闲"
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
          <div class="read-only mono">CH{{ editIdx }}</div>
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

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 20px; font-weight: 700; font-family: var(--mono); color: var(--text); }
.stat.s-on .num { color: var(--success); }
.stat.s-off .num { color: var(--danger); }
.stat.s-occ .num { color: var(--text-muted); }
.stat.s-idle .num { color: var(--text-muted); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-dev { min-width: 220px; }
.sel-sm { width: 110px; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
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
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.main, .side { display: flex; flex-direction: column; overflow: hidden; }

/* 机架 */
.rack {
  display: grid; gap: 8px; padding: 14px;
}
.chan {
  position: relative; aspect-ratio: 1 / 0.62; border-radius: 10px;
  border: 1px solid var(--border); background: var(--surface-2);
  padding: 7px 8px; cursor: pointer; transition: all 0.15s; overflow: hidden;
  display: flex; flex-direction: column; gap: 2px;
}
.chan:hover { border-color: var(--primary); background: var(--surface-3); }
.chan.occupied { border-color: var(--border-strong); background: var(--surface-3); }
.chan.active { border-color: var(--success); background: var(--success-soft); }
.chan-top { display: flex; align-items: center; justify-content: space-between; }
.chan-idx { font-size: 11px; color: var(--text-muted); font-family: var(--mono); }
.dot { width: 7px; height: 7px; border-radius: 50%; background: var(--text-muted); }
.chan.active .dot { background: var(--success); }
.chan-val {
  font-size: 15px; font-weight: 800; font-family: var(--mono); color: var(--text-muted);
}
.chan.active .chan-val { color: var(--success); }
.chan-station {
  font-size: 11px; color: var(--text-2);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.chan-edit {
  position: absolute; top: 6px; right: 6px;
  width: 20px; height: 20px; display: grid; place-items: center;
  border: none; border-radius: 5px; background: var(--surface); color: var(--text-2);
  cursor: pointer; opacity: 0; transition: opacity 0.15s;
}
.chan:hover .chan-edit { opacity: 1; }
.chan-edit:hover { color: var(--primary); }

/* 寄存器 */
.bits {
  display: grid; grid-template-columns: repeat(4, 1fr); gap: 7px; padding: 14px;
}
.bit {
  display: flex; flex-direction: column; gap: 2px;
  border: 1px solid var(--border); border-radius: 8px;
  background: var(--surface-2); padding: 6px 8px; text-align: center;
}
.bit.on { border-color: var(--success); background: var(--success-soft); }
.bit-i { font-size: 10px; color: var(--text-muted); }
.bit-v { font-size: 14px; font-weight: 700; color: var(--text-2); }
.bit.on .bit-v { color: var(--success); }

/* 映射 */
.map { display: flex; flex-direction: column; overflow: hidden; }
.map-save { margin-left: 12px; }
.map-grid {
  display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 8px; padding: 14px;
}
.map-item {
  display: flex; align-items: center; gap: 8px;
  border: 1px solid var(--border); border-radius: 8px; background: var(--surface-2);
  padding: 6px 8px;
}
.map-idx { font-size: 11px; color: var(--text-muted); flex-shrink: 0; }
.map-item .input { flex: 1; }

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
}
</style>
