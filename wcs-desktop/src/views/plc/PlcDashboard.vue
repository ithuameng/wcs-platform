<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  Plus,
  Download,
  Upload,
  RotateCcw,
  Pencil,
  Trash2,
  Save,
  Gauge,
  List,
  LayoutDashboard,
} from "lucide-vue-next";
import type { PlcDevice, PlcVariable } from "@/types/plc";
import { getDevices, getVariables, readVarsBatch } from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";

type WidgetType = "card" | "status";
interface Widget {
  id: string;
  type: WidgetType;
  config: any;
}

const STORAGE_KEY = "wcs_dashboard_widgets";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

const widgets = ref<Widget[]>([]);
const devices = ref<PlcDevice[]>([]);
const filterDevice = ref("");
const varMap = ref<Record<string, PlcVariable[]>>({});
const lastUpdate = ref("--");

const buffers = ref<Record<string, { ts: number; v: any }[]>>({});
const statusMap = ref<Record<string, Record<string, any>>>({});

// ==================== 持久化 ====================
function loadStorage() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const arr = JSON.parse(raw);
      if (Array.isArray(arr)) widgets.value = arr.filter((x: any) => x && x.type !== "chart");
    }
  } catch {
    widgets.value = [];
  }
}
function saveStorage() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(widgets.value));
  } catch {}
}

// ==================== 基础数据 ====================
async function loadDevices() {
  try {
    devices.value = await getDevices();
  } catch (e: any) {
    toast("error", e?.message || "加载设备失败");
  }
}
async function loadVars(deviceCode: string) {
  if (!deviceCode) return;
  if (varMap.value[deviceCode]) return;
  try {
    const vars = await getVariables(deviceCode);
    varMap.value = { ...varMap.value, [deviceCode]: vars };
  } catch {
    varMap.value = { ...varMap.value, [deviceCode]: [] };
  }
}
function normVal(v: any): any {
  if (v && typeof v === "object" && "value" in v) return v.value;
  return v;
}
function toNum(v: any): number | null {
  if (typeof v === "number") return Number.isFinite(v) ? v : null;
  if (typeof v === "string") {
    const t = v.trim();
    if (t === "") return null;
    const n = Number(t);
    return Number.isFinite(n) ? n : null;
  }
  if (typeof v === "boolean") return v ? 1 : 0;
  return null;
}
function fmtVal(v: any, decimals?: number): string {
  const n = normVal(v);
  if (typeof n === "number") return n.toFixed(decimals ?? 2);
  if (n != null) return String(n);
  return "--";
}

const visibleWidgets = computed(() =>
  filterDevice.value ? widgets.value.filter((w) => w.config?.deviceCode === filterDevice.value) : widgets.value
);

// ==================== 轮询 ====================
let cardTimer: any = null;
let statusTimer: any = null;

function clearTimers() {
  [cardTimer, statusTimer].forEach((t) => t && clearInterval(t));
  cardTimer = statusTimer = null;
}

async function pollCards() {
  const ws = visibleWidgets.value.filter((w) => w.type === "card");
  if (!ws.length) return;
  // 按设备分组，每设备一次批量读取，替代逐变量请求
  const byDevice = new Map<string, Widget[]>();
  for (const w of ws) {
    const code = w.config?.deviceCode;
    if (!code) continue;
    const list = byDevice.get(code) || [];
    list.push(w);
    byDevice.set(code, list);
  }
  let updated = false;
  for (const [code, list] of byDevice) {
    const names = [...new Set(list.map((w) => w.config?.varName).filter(Boolean))] as string[];
    if (!names.length) continue;
    try {
      const values = await readVarsBatch(code, names);
      for (const w of list) {
        const val = values[w.config?.varName];
        const buf = buffers.value[w.id] || [];
        buf.push({ ts: Date.now(), v: normVal(val) });
        const max = w.config.sparklineCount || 60;
        while (buf.length > max) buf.shift();
        buffers.value = { ...buffers.value, [w.id]: buf };
      }
      updated = true;
    } catch {
      // 该设备整组读取失败，保留旧值避免闪烁
    }
  }
  if (updated) lastUpdate.value = new Date().toLocaleTimeString();
}

async function pollStatuses() {
  const ws = visibleWidgets.value.filter((w) => w.type === "status");
  for (const w of ws) {
    const cfg = w.config;
    const vars = varMap.value[cfg.deviceCode] || [];
    if (!vars.length) {
      await loadVars(cfg.deviceCode);
      continue;
    }
    const toRead = vars.slice(0, 20);
    try {
      const values = await readVarsBatch(
        cfg.deviceCode,
        toRead.map((v) => v.varName)
      );
      const map: Record<string, any> = {};
      for (const v of toRead) {
        const val = values[v.varName];
        map[v.varName] = val === null || val === undefined ? "ERR" : normVal(val);
      }
      statusMap.value = { ...statusMap.value, [w.id]: map };
    } catch {
      // 整组失败保持旧值
    }
  }
}

function startPolling() {
  clearTimers();
  cardTimer = setInterval(pollCards, 1500);
  statusTimer = setInterval(pollStatuses, 3000);
  pollCards();
  pollStatuses();
}

onMounted(async () => {
  loadStorage();
  await loadDevices();
  startPolling();
});
onBeforeUnmount(clearTimers);
watch(filterDevice, async () => {
  if (filterDevice.value) await loadVars(filterDevice.value);
});

// ==================== 卡片阈值 ====================
function cardStatus(w: Widget, v: any): { cls: string; label: string } {
  const cfg = w.config;
  if (cfg.warnThreshold == null && cfg.alertThreshold == null) return { cls: "", label: "" };
  const n = parseFloat(normVal(v));
  if (isNaN(n)) return { cls: "", label: "" };
  const dir = cfg.thresholdDir || "above";
  const over = (t: number) => (dir === "above" ? n > t : n < t);
  if (cfg.alertThreshold != null && over(cfg.alertThreshold)) return { cls: "alert", label: "告警" };
  if (cfg.warnThreshold != null && over(cfg.warnThreshold)) return { cls: "warn", label: "警告" };
  return { cls: "ok", label: "正常" };
}

// ==================== 迷你趋势线 ====================
function sparkPoly(w: Widget): string {
  const buf = buffers.value[w.id] || [];
  const vals = buf.map((p) => toNum(p.v)).filter((v): v is number => v != null);
  if (vals.length < 2) return "";
  const min = Math.min(...vals);
  const max = Math.max(...vals);
  const range = max - min || 1;
  const W = 200, H = 36, pad = 4;
  return vals
    .map((v, i) => {
      const x = (i / (vals.length - 1)) * W;
      const y = H - pad - ((v - min) / range) * (H - pad * 2);
      return x.toFixed(1) + "," + y.toFixed(1);
    })
    .join(" ");
}
function sparkColor(w: Widget): string {
  const buf = buffers.value[w.id] || [];
  const last = buf[buf.length - 1]?.v;
  const st = cardStatus(w, last);
  if (st.cls === "alert") return "var(--danger)";
  if (st.cls === "warn") return "var(--warning)";
  return "var(--accent)";
}

// ==================== 拖拽排序 ====================
const draggedId = ref<string | null>(null);
function onDragStart(w: Widget, e: DragEvent) {
  draggedId.value = w.id;
  e.dataTransfer?.setData("text/plain", w.id);
  if (e.dataTransfer) e.dataTransfer.effectAllowed = "move";
}
function onDrop(targetId: string) {
  const srcId = draggedId.value;
  if (!srcId || srcId === targetId) return;
  const idxA = widgets.value.findIndex((w) => w.id === srcId);
  const idxB = widgets.value.findIndex((w) => w.id === targetId);
  if (idxA < 0 || idxB < 0) return;
  [widgets.value[idxA], widgets.value[idxB]] = [widgets.value[idxB], widgets.value[idxA]];
  saveStorage();
  draggedId.value = null;
}

// ==================== 增删改 ====================
const drawerOpen = ref(false);
const editingId = ref<string | null>(null);
const wtype = ref<WidgetType>("card");
const form = ref<Record<string, any>>({});

const formVars = computed(() =>
  form.value.deviceCode && varMap.value[form.value.deviceCode] ? varMap.value[form.value.deviceCode] : []
);

function openAdd() {
  editingId.value = null;
  wtype.value = "card";
  form.value = { deviceCode: devices.value[0]?.deviceCode || "", varName: "", label: "", unit: "", decimalPlaces: 2, sparklineCount: 60, warnThreshold: null, alertThreshold: null, thresholdDir: "above" };
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
  drawerOpen.value = true;
}
function openEdit(w: Widget) {
  editingId.value = w.id;
  wtype.value = w.type;
  form.value = {
    deviceCode: w.config.deviceCode || "",
    varName: w.config.varName || "",
    label: w.config.label || "",
    unit: w.config.unit || "",
    decimalPlaces: w.config.decimalPlaces ?? 2,
    sparklineCount: w.config.sparklineCount || 60,
    warnThreshold: w.config.warnThreshold ?? null,
    alertThreshold: w.config.alertThreshold ?? null,
    thresholdDir: w.config.thresholdDir || "above",
  };
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
  drawerOpen.value = true;
}

async function onFormDeviceChange() {
  form.value.varName = "";
  if (form.value.deviceCode) await loadVars(form.value.deviceCode);
}

function blankFor(type: WidgetType): any {
  if (type === "card") return { deviceCode: devices.value[0]?.deviceCode || "", varName: "", label: "", unit: "", decimalPlaces: 2, sparklineCount: 60, warnThreshold: null, alertThreshold: null, thresholdDir: "above" };
  return { deviceCode: devices.value[0]?.deviceCode || "", label: "" };
}
function selectType(t: WidgetType) {
  wtype.value = t;
  const blank = blankFor(t);
  const prevDevice = form.value.deviceCode;
  form.value = { ...blank, deviceCode: prevDevice || blank.deviceCode };
  if (form.value.deviceCode) loadVars(form.value.deviceCode);
}

function saveWidget() {
  const type = wtype.value;
  let cfg: any = {};
  if (type === "card") {
    if (!form.value.deviceCode || !form.value.varName) return toast("error", "请选择设备和变量");
  }
  if (type === "status") {
    if (!form.value.deviceCode) return toast("error", "请选择设备");
  }
  if (type === "card") {
    cfg = {
      deviceCode: form.value.deviceCode,
      varName: form.value.varName,
      label: form.value.label.trim(),
      unit: form.value.unit.trim(),
      decimalPlaces: form.value.decimalPlaces || 2,
      sparklineCount: form.value.sparklineCount || 60,
      warnThreshold: form.value.warnThreshold !== "" && form.value.warnThreshold != null ? parseFloat(form.value.warnThreshold) : null,
      alertThreshold: form.value.alertThreshold !== "" && form.value.alertThreshold != null ? parseFloat(form.value.alertThreshold) : null,
      thresholdDir: form.value.thresholdDir || "above",
    };
  } else {
    cfg = { deviceCode: form.value.deviceCode, label: form.value.label.trim() };
  }

  if (editingId.value) {
    const w = widgets.value.find((x) => x.id === editingId.value);
    if (w) {
      w.type = type;
      w.config = cfg;
    }
  } else {
    const id = "w" + Date.now() + "_" + Math.random().toString(36).substr(2, 5);
    widgets.value.push({ id, type, config: cfg });
  }
  saveStorage();
  drawerOpen.value = false;
  toast("success", editingId.value ? "卡片已更新" : "卡片已添加");
}

async function onDeleteWidget(w: Widget) {
  const ok = await confirm({ title: "删除卡片", message: `删除卡片「${w.config?.label || w.config?.varName || w.id}」？`, danger: true, confirmText: "确认删除" });
  if (!ok) return;
  widgets.value = widgets.value.filter((x) => x.id !== w.id);
  saveStorage();
  toast("success", "卡片已删除");
}

// ==================== 导入导出 / 重置 ====================
function exportConfig() {
  const data = JSON.stringify(widgets.value, null, 2);
  const blob = new Blob([data], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = "wcs-dashboard-" + new Date().toISOString().slice(0, 10) + ".json";
  a.click();
  URL.revokeObjectURL(a.href);
}
function importConfig(evt: Event) {
  const input = evt.target as HTMLInputElement | null;
  if (!input) return;
  const file = input.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = async (e) => {
    try {
      const arr = JSON.parse(String(e.target?.result));
      if (!Array.isArray(arr)) throw new Error("格式错误：需为数组");
      const ok = await confirm({ title: "导入配置", message: `将覆盖当前看板配置，导入 ${arr.length} 个卡片？`, danger: true, confirmText: "确认导入" });
      if (!ok) return;
      widgets.value = arr.filter((x: any) => x && x.type && x.config);
      saveStorage();
      toast("success", `已导入 ${widgets.value.length} 个卡片`);
    } catch (err: any) {
      toast("error", "导入失败: " + err.message);
    } finally {
      input.value = "";
    }
  };
  reader.readAsText(file);
}
async function resetAll() {
  const ok = await confirm({ title: "重置看板", message: "将清除所有卡片，确定？", danger: true, confirmText: "确认重置" });
  if (!ok) return;
  widgets.value = [];
  buffers.value = {};
  statusMap.value = {};
  saveStorage();
  toast("success", "看板已重置");
}

// ==================== 展示辅助 ====================
function statusEntries(w: Widget): [string, any][] {
  const m = statusMap.value[w.id] || {};
  return Object.entries(m).slice(0, 30);
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ widgets.length }}</span><span class="lbl">卡片总数</span></div>
        <div class="stat"><span class="num">{{ widgets.filter((w) => w.type === 'card').length }}</span><span class="lbl">实时变量</span></div>
        <div class="stat"><span class="num">{{ widgets.filter((w) => w.type === 'status').length }}</span><span class="lbl">设备状态</span></div>
      </div>
      <div class="filters">
        <select v-model="filterDevice" class="input sel-dev">
          <option value="">全部设备</option>
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}</option>
        </select>
        <span class="upd mono">{{ lastUpdate }}</span>
        <button class="btn" @click="openAdd"><Plus :size="15" /> 添加卡片</button>
        <button class="btn" @click="exportConfig"><Download :size="15" /> 导出配置</button>
        <label class="btn btn-file">
          <Upload :size="15" /> 导入配置
          <input type="file" accept=".json" class="hidden-file" @change="importConfig" />
        </label>
        <button class="btn btn-danger" @click="resetAll"><RotateCcw :size="15" /> 重置</button>
      </div>
    </div>

    <!-- 看板 -->
    <div class="card">
      <div class="panel-head">
        <LayoutDashboard :size="16" class="ic-dash" /><span>监控看板</span>
        <span class="panel-sub">拖拽卡片可排序 · 配置自动保存在本地</span>
      </div>

      <div v-if="!visibleWidgets.length" class="empty-box">
        <LayoutDashboard :size="40" />
        <p>点击「添加卡片」创建监控卡片</p>
        <p class="hint">支持实时变量和设备状态两种类型</p>
      </div>

      <div v-else class="dash-grid">
        <div
          v-for="w in visibleWidgets"
          :key="w.id"
          class="widget"
          :class="{ dragging: draggedId === w.id }"
          draggable="true"
          @dragstart="onDragStart(w, $event)"
          @dragover.prevent
          @drop.prevent="onDrop(w.id)"
        >
          <div class="widget-head">
            <div class="widget-head-left">
              <span class="wtitle">{{ w.config?.label || w.config?.varName || "-" }}</span>
              <span class="wsub">{{ w.config?.deviceCode }} / {{ w.config?.varName }}</span>
            </div>
            <div class="widget-head-right">
              <button class="wh-btn" title="编辑" @click="openEdit(w)"><Pencil :size="13" /></button>
              <button class="wh-btn wh-del" title="删除" @click="onDeleteWidget(w)"><Trash2 :size="13" /></button>
            </div>
          </div>

          <!-- 实时变量 -->
          <div v-if="w.type === 'card'" class="widget-body">
            <div class="rt-val" :class="{ alert: cardStatus(w, buffers[w.id]?.[buffers[w.id]!.length - 1]?.v).cls === 'alert', warn: cardStatus(w, buffers[w.id]?.[buffers[w.id]!.length - 1]?.v).cls === 'warn' }">
              {{ fmtVal(buffers[w.id]?.[buffers[w.id]!.length - 1]?.v, w.config?.decimalPlaces) }}
              <span class="rt-unit">{{ w.config?.unit || "" }}</span>
            </div>
            <div class="rt-sub">
              <span class="rt-var">{{ w.config?.varName }} · {{ w.config?.deviceCode }}</span>
              <span v-if="cardStatus(w, buffers[w.id]?.[buffers[w.id]!.length - 1]?.v).cls" class="rt-status" :class="cardStatus(w, buffers[w.id]?.[buffers[w.id]!.length - 1]?.v).cls">
                <span class="dot" />
                {{ cardStatus(w, buffers[w.id]?.[buffers[w.id]!.length - 1]?.v).label }}
              </span>
            </div>
            <svg v-if="sparkPoly(w)" class="spark" viewBox="0 0 200 36" preserveAspectRatio="none">
              <polyline :points="sparkPoly(w)" fill="none" :stroke="sparkColor(w)" stroke-width="2" stroke-linejoin="round" />
            </svg>
            <div v-else class="spark-empty">等待数据...</div>
          </div>

          <!-- 设备状态 -->
          <div v-else class="widget-body status-body">
            <div v-if="statusEntries(w).length" class="status-grid">
              <div v-for="([name, val]) in statusEntries(w)" :key="name" class="sg-item">
                <span class="sg-name mono">{{ name }}</span>
                <span class="sg-val mono">
                  <span class="sg-dot" :class="{ err: val === 'ERR' }" />
                  {{ val === 'ERR' ? 'ERR' : fmtVal(val, 2) }}
                </span>
              </div>
            </div>
            <div v-else class="status-empty">无数据</div>
          </div>
        </div>
      </div>
    </div>

    <!-- 添加/编辑抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editingId ? '编辑卡片' : '添加卡片'" :width="560">
      <div class="type-row">
        <button v-for="t in (['card', 'status'] as WidgetType[])" :key="t" class="wtype" :class="{ active: wtype === t }" @click="selectType(t)">
          <Gauge v-if="t === 'card'" :size="17" />
          <List v-else :size="17" />
          <span>{{ t === 'card' ? '实时变量' : '设备状态' }}</span>
        </button>
      </div>

      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">设备 *</span>
          <select v-model="form.deviceCode" class="input" @change="onFormDeviceChange">
            <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
          </select>
        </label>
        <label v-if="wtype !== 'status'" class="field full">
          <span class="field-lbl">变量 *</span>
          <select v-model="form.varName" class="input">
            <option value="">请选择</option>
            <option v-for="v in formVars" :key="v.varName" :value="v.varName">{{ v.varName }}{{ v.dataType ? " (" + v.dataType + ")" : "" }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">显示标题</span>
          <input v-model="form.label" class="input" placeholder="留空则用变量名" />
        </label>
        <template v-if="wtype === 'card'">
          <label class="field">
            <span class="field-lbl">单位</span>
            <input v-model="form.unit" class="input" placeholder="如 mm / ℃ / rpm" />
          </label>
          <label class="field">
            <span class="field-lbl">小数位</span>
            <input v-model.number="form.decimalPlaces" type="number" class="input" min="0" max="6" />
          </label>
          <label class="field">
            <span class="field-lbl">趋势点数</span>
            <input v-model.number="form.sparklineCount" type="number" class="input" min="5" max="300" />
          </label>
          <label class="field">
            <span class="field-lbl">警告阈值</span>
            <input v-model="form.warnThreshold" type="number" class="input" placeholder="空则不启用" />
          </label>
          <label class="field">
            <span class="field-lbl">告警阈值</span>
            <input v-model="form.alertThreshold" type="number" class="input" placeholder="空则不启用" />
          </label>
          <label class="field full">
            <span class="field-lbl">阈值方向</span>
            <select v-model="form.thresholdDir" class="input">
              <option value="above">超过阈值时触发</option>
              <option value="below">低于阈值时触发</option>
            </select>
          </label>
        </template>
      </div>

      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" @click="saveWidget"><Save :size="15" /> 保存</button>
      </template>
    </Drawer>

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
.page { display: flex; flex-direction: column; gap: 14px; }

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 20px; font-weight: 700; font-family: var(--mono); color: var(--text); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-dev { min-width: 180px; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.hidden-file { display: none; }
.btn-danger { color: var(--danger); border-color: var(--danger-soft); }
.btn-danger:hover { background: var(--danger); border-color: var(--danger); color: #fff; }

.card { display: flex; flex-direction: column; overflow: hidden; }
.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.ic-dash { color: var(--primary); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.empty-box {
  min-height: 260px;
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
  color: var(--text-muted); font-size: 14px; text-align: center;
}
.empty-box p { margin: 0; }
.empty-box .hint { font-size: 12px; color: var(--text-muted); }

.dash-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px; padding: 16px;
}
.widget {
  border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface-2); overflow: hidden;
  cursor: grab; transition: box-shadow 0.15s, border-color 0.15s, opacity 0.15s;
  display: flex; flex-direction: column;
}
.widget:hover { border-color: var(--primary); box-shadow: var(--shadow-md); }
.widget.dragging { opacity: 0.5; cursor: grabbing; }
.widget-head {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  padding: 9px 12px; border-bottom: 1px solid var(--border); background: var(--surface);
}
.widget-head-left { display: flex; flex-direction: column; min-width: 0; }
.wtitle { font-size: 13.5px; font-weight: 600; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.wsub { font-size: 11px; color: var(--text-muted); }
.widget-head-right { display: flex; gap: 4px; flex-shrink: 0; }
.wh-btn {
  width: 24px; height: 24px; display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: 6px;
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
}
.wh-btn:hover { border-color: var(--primary); color: var(--primary); }
.wh-del:hover { border-color: var(--danger); color: var(--danger); }

.widget-body { padding: 14px; position: relative; min-height: 86px; display: flex; flex-direction: column; }
.rt-val {
  font-size: 30px; font-weight: 800; font-family: var(--mono); color: var(--text);
  line-height: 1.1; transition: color 0.2s;
}
.rt-val.warn { color: var(--warning); }
.rt-val.alert { color: var(--danger); }
.rt-unit { font-size: 14px; font-weight: 600; color: var(--text-muted); margin-left: 6px; }
.rt-sub { display: flex; align-items: center; justify-content: space-between; margin-top: 4px; }
.rt-var { font-size: 11.5px; color: var(--text-muted); }
.rt-status { display: inline-flex; align-items: center; gap: 5px; font-size: 11.5px; font-weight: 600; padding: 1px 8px; border-radius: 999px; }
.rt-status .dot { width: 7px; height: 7px; border-radius: 50%; }
.rt-status.ok { color: var(--success); background: var(--success-soft); }
.rt-status.ok .dot { background: var(--success); }
.rt-status.warn { color: var(--warning); background: var(--warning-soft); }
.rt-status.warn .dot { background: var(--warning); }
.rt-status.alert { color: var(--danger); background: var(--danger-soft); }
.rt-status.alert .dot { background: var(--danger); }
.spark { width: 100%; height: 36px; margin-top: 8px; }
.spark-empty { font-size: 12px; color: var(--text-muted); margin-top: 8px; }

.status-body { padding: 10px; }
.status-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 6px; max-height: 320px; overflow-y: auto; }
.sg-item {
  display: flex; flex-direction: column; gap: 2px;
  border: 1px solid var(--border); border-radius: 8px; background: var(--surface);
  padding: 7px 9px;
}
.sg-name { font-size: 11.5px; color: var(--text-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sg-val { display: inline-flex; align-items: center; gap: 6px; font-size: 14px; font-weight: 700; color: var(--text); }
.sg-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--accent); }
.sg-dot.err { background: var(--danger); }
.status-empty { color: var(--text-muted); font-size: 13px; padding: 24px; text-align: center; }

.type-row { display: flex; gap: 10px; margin-bottom: 14px; }
.wtype {
  flex: 1; display: flex; flex-direction: column; align-items: center; gap: 6px;
  padding: 12px 8px; border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface-2); color: var(--text-2); cursor: pointer; transition: all 0.15s;
  font-size: 12.5px; font-weight: 600;
}
.wtype:hover { border-color: var(--primary); color: var(--primary); }
.wtype.active { border-color: var(--primary); background: var(--primary-soft); color: var(--primary-600); }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
</style>
