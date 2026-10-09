<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  Plus,
  RefreshCw,
  Search,
  Wifi,
  WifiOff,
  Power,
  Pencil,
  Trash2,
  PlugZap,
  Layers,
  Cpu,
  Link2,
  ListTree,
} from "lucide-vue-next";
import type { PlcDevice, PlcProduct } from "@/types/plc";
import {
  PLC_PROTOCOLS,
  PLC_PROTOCOL_TEXT,
  PLC_TYPES,
} from "@/types/plc";
import {
  getDevices,
  saveDevice,
  deleteDevice,
  connectDevice,
  disconnectDevice,
  reconnectDevice,
  connectAllDevices,
  getDeviceGroups,
  setDeviceGroup,
  batchConnect,
  batchDisconnect,
  getProducts,
} from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";
import { usePlcNav } from "@/composables/usePlcNav";
const plcNav = usePlcNav();

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
const loading = ref(false);
const devices = ref<PlcDevice[]>([]);
const groups = ref<{ groupName: string; count: number }[]>([]);
const lastUpdate = ref("--");

async function fetchData() {
  loading.value = true;
  try {
    devices.value = await getDevices();
    groups.value = await getDeviceGroups();
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch (e: any) {
    toast("error", e?.message || "加载设备列表失败");
  } finally {
    loading.value = false;
  }
}

// 轮询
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
  const enabled = devices.value.filter((d) => d.enabled).length;
  return { total: devices.value.length, online, enabled };
});

// ==================== 筛选 ====================
const keyword = ref("");
const filterProtocol = ref("");
const filterGroup = ref("");
const filterConn = ref("");

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return devices.value
    .filter((d) => {
      if (filterProtocol.value && d.protocol !== filterProtocol.value) return false;
      if (filterGroup.value && (d.groupName ?? "未分组") !== filterGroup.value) return false;
      if (filterConn.value === "on" && !d.connected) return false;
      if (filterConn.value === "off" && d.connected) return false;
      if (kw && !`${d.deviceCode} ${d.deviceName} ${d.ip} ${d.productCode || ""}`.toLowerCase().includes(kw))
        return false;
      return true;
    })
    .sort((a, b) => a.deviceCode.localeCompare(b.deviceCode, undefined, { numeric: true }));
});

// ==================== 选择 ====================
const selected = ref<Set<string>>(new Set());
function toggleSelect(code: string) {
  const s = new Set(selected.value);
  s.has(code) ? s.delete(code) : s.add(code);
  selected.value = s;
}
const allChecked = computed(
  () => filtered.value.length > 0 && filtered.value.every((d) => selected.value.has(d.deviceCode))
);
function toggleAll() {
  if (allChecked.value) selected.value = new Set();
  else selected.value = new Set(filtered.value.map((d) => d.deviceCode));
}

// ==================== 操作 ====================
const busyOps = ref<Set<string>>(new Set());
function opKey(kind: string, id: string) { return `${kind}:${id}`; }
function isBusy(kind: string, id: string) { return busyOps.value.has(opKey(kind, id)); }

async function runOp(kind: string, id: string, fn: () => Promise<any>) {
  const key = opKey(kind, id);
  if (busyOps.value.has(key)) return;
  busyOps.value = new Set(busyOps.value).add(key);
  try {
    const r = await fn();
    if (r && r.success === false) {
      toast("error", r.message || "操作失败");
    } else {
      toast("success", r?.message || "操作成功");
    }
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "请求失败，请检查服务连接");
  } finally {
    const s = new Set(busyOps.value);
    s.delete(key);
    busyOps.value = s;
  }
}

function onConnect(d: PlcDevice) {
  runOp("conn", d.deviceCode, () => connectDevice(d.deviceCode));
}
function onDisconnect(d: PlcDevice) {
  runOp("disc", d.deviceCode, () => disconnectDevice(d.deviceCode));
}
function onReconnect(d: PlcDevice) {
  runOp("recon", d.deviceCode, () => reconnectDevice(d.deviceCode));
}

function onViewVars(d: PlcDevice) {
  plcNav?.navigateToDeviceVars(d.deviceCode);
}

async function onDelete(d: PlcDevice) {
  if (d.enabled) {
    toast("error", `设备 ${d.deviceCode}（${d.deviceName}）仍处于启用状态，请先停用后再删除`);
    return;
  }
  const ok = await confirm({
    title: "删除设备",
    message: `确定删除设备 ${d.deviceCode}（${d.deviceName}）？其关联的变量点表数据将一并删除，且不可恢复。`,
    danger: true,
    confirmText: "确认删除",
  });
  if (!ok) return;
  runOp("del", d.deviceCode, () => deleteDevice(d.deviceCode));
}

async function onConnectAll() {
  const ok = await confirm({
    title: "全部连接",
    message: "将尝试连接所有已启用设备，未启用设备将被跳过。",
    confirmText: "开始连接",
  });
  if (!ok) return;
  try {
    const r = await connectAllDevices();
    const entries = Object.entries(r);
    const online = entries.filter(([, v]) => v === "connected").length;
    const failed = entries.filter(([, v]) => v !== "connected");
    if (failed.length) {
      // 失败值形如 "failed: ..."，展示具体失败原因，避免误报在线
      const reasons = failed.map(([code, v]) => `${code}: ${v}`).join("; ");
      toast("error", `连接完成：${online}/${entries.length} 台在线，失败 ${failed.length} 台（${reasons}）`);
    } else {
      toast("success", `连接完成：${online}/${entries.length} 台在线`);
    }
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "连接失败");
  }
}

async function onBatchConnect() {
  if (!selected.value.size) return toast("info", "请先勾选设备");
  runOp("batch", "conn", async () => {
    const r = await batchConnect([...selected.value]);
    selected.value = new Set();
    if (r.failed?.length) {
      toast("info", `成功 ${r.success?.length ?? 0}，失败 ${r.failed.length}：${r.failed.join("; ")}`);
    } else {
      toast("success", `已连接 ${r.success?.length ?? 0} 台设备`);
    }
    return { success: true };
  });
}

async function onBatchDisconnect() {
  if (!selected.value.size) return toast("info", "请先勾选设备");
  runOp("batch", "disc", async () => {
    const r = await batchDisconnect([...selected.value]);
    selected.value = new Set();
    toast("success", `已断开 ${r.success?.length ?? 0} 台设备`);
    return { success: true };
  });
}

// ==================== 新增/编辑 ====================
const drawerOpen = ref(false);
const saving = ref(false);
const editing = ref<PlcDevice | null>(null);
const form = ref<Record<string, any>>({});
const products = ref<PlcProduct[]>([]);

/** 按设备协议过滤可关联的产品；编辑时强制保留当前值，避免产品协议变更后下拉丢选项 */
const productOptions = computed(() => {
  const list = products.value;
  const current = form.value.productCode;
  const filtered = list.filter(
    (p) => !form.value.protocol || p.protocol === form.value.protocol
  );
  if (current && !filtered.some((p) => p.productCode === current)) {
    const keep = list.find((p) => p.productCode === current);
    if (keep) filtered.push(keep);
  }
  return filtered;
});

function loadProducts() {
  getProducts()
    .then((list) => {
      products.value = list;
    })
    .catch(() => {
      products.value = [];
    });
}

function blankForm(): Record<string, any> {
  return {
    deviceCode: "",
    deviceName: "",
    protocol: "S7",
    plcType: "S7-1200",
    ip: "",
    port: 102,
    rack: 0,
    slot: 1,
    modbusUnitId: 1,
    productCode: "",
    connectTimeout: 3000,
    receiveTimeout: 3000,
    enabled: true,
    remark: "",
  };
}

function openCreate() {
  editing.value = null;
  form.value = blankForm();
  loadProducts();
  drawerOpen.value = true;
}
function openEdit(d: PlcDevice) {
  editing.value = d;
  loadProducts();
  form.value = {
    deviceCode: d.deviceCode,
    deviceName: d.deviceName,
    protocol: d.protocol,
    plcType: d.plcType ?? "S7-1200",
    ip: d.ip,
    port: d.port,
    rack: d.rack ?? 0,
    slot: d.slot ?? 1,
    modbusUnitId: d.modbusUnitId ?? 1,
    productCode: d.productCode ?? "",
    connectTimeout: d.connectTimeout ?? 3000,
    receiveTimeout: d.receiveTimeout ?? 3000,
    enabled: d.enabled,
    remark: d.remark ?? "",
  };
  drawerOpen.value = true;
}

watch(() => form.value.protocol, (p) => {
  if (p === "S7" && form.value.port == null) form.value.port = 102;
  if (p !== "S7" && form.value.port == null) form.value.port = 502;
  // 新增模式下切换协议时，清空不匹配协议的产品编码（编辑模式保留原值）
  if (!editing.value && form.value.productCode) {
    const matched = products.value.find(
      (pr) => pr.productCode === form.value.productCode && pr.protocol === p
    );
    if (!matched) form.value.productCode = "";
  }
});

async function saveForm() {
  if (!form.value.deviceCode?.trim()) return toast("error", "设备编码不能为空");
  if (!form.value.deviceName?.trim()) return toast("error", "设备名称不能为空");
  if (!form.value.ip?.trim()) return toast("error", "IP 地址不能为空");
  saving.value = true;
  try {
    await saveDevice(form.value);
    toast("success", editing.value ? "设备已更新" : "设备已创建");
    drawerOpen.value = false;
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

// ==================== 分组管理 ====================
const groupDrawerOpen = ref(false);
const groupNameInput = ref("");
const groupSubmitting = ref(false);

async function applyGroup() {
  const name = groupNameInput.value.trim();
  if (!selected.value.size) return toast("info", "请先勾选设备");
  if (!name) return toast("error", "请输入分组名称");
  groupSubmitting.value = true;
  try {
    const r = await setDeviceGroup([...selected.value], name);
    if (r?.success === false) toast("error", r.message || "设置失败");
    else {
      toast("success", `已将 ${selected.value.size} 台设备归入「${name}」`);
      selected.value = new Set();
      groupDrawerOpen.value = false;
      groupNameInput.value = "";
      await fetchData();
    }
  } catch (e: any) {
    toast("error", e?.message || "设置分组失败");
  } finally {
    groupSubmitting.value = false;
  }
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ stats.total }}</span><span class="lbl">设备总数</span></div>
        <div class="stat s-on"><span class="num">{{ stats.online }}</span><span class="lbl">在线</span></div>
        <div class="stat"><span class="num">{{ stats.enabled }}</span><span class="lbl">启用</span></div>
      </div>

      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input v-model="keyword" class="input" placeholder="编码 / 名称 / IP / 产品" />
        </div>
        <select v-model="filterProtocol" class="input">
          <option value="">全部协议</option>
          <option v-for="p in PLC_PROTOCOLS" :key="p" :value="p">{{ PLC_PROTOCOL_TEXT[p] }}</option>
        </select>
        <select v-model="filterGroup" class="input">
          <option value="">全部分组</option>
          <option v-for="g in groups" :key="g.groupName" :value="g.groupName">{{ g.groupName }} ({{ g.count }})</option>
        </select>
        <select v-model="filterConn" class="input">
          <option value="">连接状态</option>
          <option value="on">已连接</option>
          <option value="off">未连接</option>
        </select>
        <select v-model.number="polling" class="input sel-sm">
          <option :value="3">3s 刷新</option>
          <option :value="5">5s 刷新</option>
          <option :value="10">10s 刷新</option>
          <option :value="0">停止</option>
        </select>
        <button class="btn" :disabled="loading" @click="fetchData">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>

      <div class="actions">
        <button class="btn" @click="onConnectAll"><PlugZap :size="15" /> 全部连接</button>
        <button class="btn" @click="groupDrawerOpen = true" :disabled="!selected.size">
          <Layers :size="15" /> 设置分组{{ selected.size ? ` (${selected.size})` : "" }}
        </button>
        <button class="btn btn-primary" @click="openCreate"><Plus :size="15" /> 新增设备</button>
      </div>
    </div>

    <!-- 批量操作条 -->
    <div v-if="selected.size" class="batch-bar">
      <span class="batch-info">已选 {{ selected.size }} 台</span>
      <button class="btn btn-sm" @click="onBatchConnect"><Wifi :size="14" /> 批量连接</button>
      <button class="btn btn-sm" @click="onBatchDisconnect"><WifiOff :size="14" /> 批量断开</button>
      <button class="btn btn-sm btn-clear" @click="selected = new Set()">取消选择</button>
    </div>

    <!-- 表格 -->
    <div class="card table-wrap">
      <table class="tbl">
        <thead>
          <tr>
            <th class="chk"><input type="checkbox" :checked="allChecked" @change="toggleAll" /></th>
            <th>设备编码</th>
            <th>名称</th>
            <th>协议</th>
            <th>型号</th>
            <th>地址</th>
            <th>产品</th>
            <th>分组</th>
            <th>状态</th>
            <th class="th-ops">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in filtered" :key="d.deviceCode" :class="{ selected: selected.has(d.deviceCode) }">
            <td class="chk"><input type="checkbox" :checked="selected.has(d.deviceCode)" @change="toggleSelect(d.deviceCode)" /></td>
            <td class="mono code">{{ d.deviceCode }}</td>
            <td>{{ d.deviceName }}</td>
            <td>
              <span class="badge" :class="d.protocol === 'S7' ? 'badge-primary' : d.protocol === 'MODBUS_IO' ? 'badge-info' : d.protocol === 'RFID_MODBUS' ? 'badge-success' : 'badge-warning'">
                {{ PLC_PROTOCOL_TEXT[d.protocol] || d.protocol }}
              </span>
            </td>
            <td class="muted">{{ d.plcType || "-" }}</td>
            <td class="mono">{{ d.ip }}:{{ d.port }}</td>
            <td class="muted">{{ d.productCode || "-" }}</td>
            <td>
              <span v-if="d.groupName" class="badge badge-muted">{{ d.groupName }}</span>
              <span v-else class="muted">未分组</span>
            </td>
            <td>
              <span class="conn" :class="d.connected ? 'on' : 'off'">
                <span class="dot" />
                {{ d.connected ? "在线" : "离线" }}
              </span>
              <span v-if="!d.enabled" class="badge badge-muted">停用</span>
            </td>
            <td class="th-ops">
              <div class="row-ops">
                <template v-if="d.connected">
                  <button class="op" title="断开" :disabled="isBusy('disc', d.deviceCode)" @click="onDisconnect(d)">
                    <WifiOff :size="14" />
                  </button>
                  <button class="op" title="重连" :disabled="isBusy('recon', d.deviceCode)" @click="onReconnect(d)">
                    <RefreshCw :size="14" />
                  </button>
                </template>
                <button v-else class="op op-conn" title="连接" :disabled="isBusy('conn', d.deviceCode)" @click="onConnect(d)">
                  <Wifi :size="14" />
                </button>
                <button class="op" title="查看点表" @click="onViewVars(d)"><ListTree :size="14" /></button>
                <button class="op" title="编辑" @click="openEdit(d)"><Pencil :size="14" /></button>
                <button class="op op-danger" title="删除" @click="onDelete(d)"><Trash2 :size="14" /></button>
              </div>
            </td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="10" class="empty-cell">
              <div class="empty">
                <Cpu :size="30" />
                {{ devices.length ? "没有符合筛选条件的设备" : "暂无设备，点击「新增设备」创建" }}
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 分组快捷面板 -->
    <div v-if="groups.length" class="group-strip card">
      <span class="group-strip-title"><Link2 :size="14" /> 分组</span>
      <button
        v-for="g in groups"
        :key="g.groupName"
        class="chip"
        :class="{ active: filterGroup === g.groupName }"
        @click="filterGroup = filterGroup === g.groupName ? '' : g.groupName"
      >
        {{ g.groupName }} <b>{{ g.count }}</b>
      </button>
    </div>

    <!-- 新增/编辑抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editing ? '编辑设备' : '新增设备'" :width="560">
      <div class="form-grid">
        <label class="field">
          <span class="field-lbl">设备编码 *</span>
          <input v-model="form.deviceCode" class="input" placeholder="如 PLC-001" :disabled="!!editing" />
        </label>
        <label class="field">
          <span class="field-lbl">设备名称 *</span>
          <input v-model="form.deviceName" class="input" placeholder="如 1号输送线PLC" />
        </label>
        <label class="field">
          <span class="field-lbl">通信协议</span>
          <select v-model="form.protocol" class="input">
            <option v-for="p in PLC_PROTOCOLS" :key="p" :value="p">{{ PLC_PROTOCOL_TEXT[p] }}</option>
          </select>
        </label>
        <label class="field" v-if="form.protocol === 'S7'">
          <span class="field-lbl">PLC 型号</span>
          <select v-model="form.plcType" class="input">
            <option v-for="t in PLC_TYPES" :key="t" :value="t">{{ t }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">IP 地址 *</span>
          <input v-model="form.ip" class="input" placeholder="如 192.168.1.10" />
        </label>
        <label class="field">
          <span class="field-lbl">端口</span>
          <input v-model.number="form.port" type="number" class="input" />
        </label>
        <template v-if="form.protocol === 'S7'">
          <label class="field">
            <span class="field-lbl">机架号 Rack</span>
            <input v-model.number="form.rack" type="number" class="input" />
          </label>
          <label class="field">
            <span class="field-lbl">槽号 Slot</span>
            <input v-model.number="form.slot" type="number" class="input" />
          </label>
        </template>
        <template v-else>
          <label class="field">
            <span class="field-lbl">Modbus 从站地址</span>
            <input v-model.number="form.modbusUnitId" type="number" class="input" />
          </label>
        </template>
        <label class="field">
          <span class="field-lbl">产品模板</span>
          <select v-model="form.productCode" class="input">
            <option value="">不关联产品模板</option>
            <option
              v-for="p in productOptions"
              :key="p.productCode"
              :value="p.productCode"
              :title="p.productName || p.productCode"
            >
              {{ p.productCode }}
            </option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">连接超时 (ms)</span>
          <input v-model.number="form.connectTimeout" type="number" class="input" />
        </label>
        <label class="field">
          <span class="field-lbl">接收超时 (ms)</span>
          <input v-model.number="form.receiveTimeout" type="number" class="input" />
        </label>
        <label class="field full">
          <span class="field-lbl">备注</span>
          <input v-model="form.remark" class="input" />
        </label>
        <label class="switch-row full">
          <input v-model="form.enabled" type="checkbox" />
          <span>启用该设备（参与连接与轮询）</span>
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveForm">
          <Power :size="15" /> {{ saving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 分组设置抽屉 -->
    <Drawer v-model:open="groupDrawerOpen" title="设置设备分组" :width="420">
      <p class="hint">
        已选择 <b>{{ selected.size }}</b> 台设备。输入分组名称后批量归类；已有分组：{{ groups.length ? groups.map((g) => g.groupName).join("、") : "无" }}。
      </p>
      <label class="field">
        <span class="field-lbl">分组名称</span>
        <input v-model="groupNameInput" class="input" placeholder="如 入库区 / 出库区 / 输送线A段" @keyup.enter="applyGroup" />
      </label>
      <template #footer>
        <button class="btn" @click="groupDrawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="groupSubmitting" @click="applyGroup">
          {{ groupSubmitting ? "设置中…" : "确定" }}
        </button>
      </template>
    </Drawer>

    <!-- 确认弹窗 -->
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

.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stats {
  display: flex;
  gap: 10px;
}
.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 92px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
}
.stat .num {
  font-size: 20px;
  font-weight: 700;
  font-family: var(--mono);
  color: var(--text);
}
.stat.s-on .num { color: var(--success); }
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.search {
  position: relative;
  display: flex;
  align-items: center;
}
.search svg {
  position: absolute;
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
.search .input { padding-left: 32px; width: 220px; }
.upd {
  margin-left: auto;
  font-size: 12px;
  color: var(--text-muted);
}
.sel-sm { width: 110px; }
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
}

.batch-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  background: var(--primary-soft);
  border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
  font-size: 13px;
  color: var(--primary-600);
}
.batch-info { font-weight: 600; margin-right: auto; }
.btn-sm { padding: 4px 10px; font-size: 12.5px; }
.btn-clear { color: var(--text-2); }

.table-wrap { overflow: auto; }
.tbl {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.tbl th {
  text-align: left;
  padding: 10px 12px;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.tbl td {
  padding: 9px 12px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.tbl tbody tr:hover { background: var(--surface-2); }
.tbl tbody tr.selected { background: var(--primary-soft); }
.chk { width: 36px; }
.code { font-weight: 600; color: var(--text); }
.muted { color: var(--text-muted); }
/* 操作列与其他列一致左对齐 */
.row-ops {
  display: flex;
  justify-content: flex-start;
  gap: 4px;
}
.op {
  width: 28px;
  height: 28px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: all 0.15s;
}
.op:hover:not(:disabled) { border-color: var(--primary); color: var(--primary); background: var(--primary-soft); }
.op-conn:hover:not(:disabled) { border-color: var(--success); color: var(--success); background: var(--success-soft); }
.op-danger:hover:not(:disabled) { border-color: var(--danger); color: var(--danger); background: var(--danger-soft); }
.op:disabled { opacity: 0.45; cursor: not-allowed; }

.conn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 600;
}
.conn .dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.conn.on { color: var(--success); }
.conn.on .dot { background: var(--success); box-shadow: 0 0 0 3px var(--success-soft); animation: pulse 1.6s ease-in-out infinite; }
.conn.off { color: var(--text-muted); }
.conn.off .dot { background: var(--text-muted); }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.45; } }

td.empty-cell { padding: 0; }
.empty {
  text-align: center;
  padding: 24px 0;
  color: var(--text-muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 120px;
  white-space: normal;
}

.group-strip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  flex-wrap: wrap;
}
.group-strip-title {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-2);
}
.chip {
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12.5px;
  padding: 4px 10px;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.15s;
}
.chip b { margin-left: 4px; color: var(--text-muted); }
.chip:hover { border-color: var(--primary); }
.chip.active { background: var(--primary); border-color: var(--primary); color: #fff; }
.chip.active b { color: #fff; }

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.field .input { width: 100%; }
.field.full { grid-column: 1 / -1; }
.field-lbl {
  font-size: 12px;
  color: var(--text-2);
  font-weight: 500;
}
.hint {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.6;
}
.hint b { color: var(--primary-600); }
.switch-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-2);
}
.switch-row input { accent-color: var(--primary); }
</style>
