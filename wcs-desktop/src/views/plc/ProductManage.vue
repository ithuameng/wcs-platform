<script setup lang="ts">
import { ref, onMounted, watch } from "vue";
import {
  Plus,
  RefreshCw,
  Pencil,
  Trash2,
  Save,
  Diff,
  ArrowDownToLine,
  Boxes,
  Cpu,
  Send,
} from "lucide-vue-next";
import type { PlcProduct, PlcProductVariable, SyncDiff, PlcDevice } from "@/types/plc";
import { PLC_PROTOCOLS, PLC_PROTOCOL_TEXT, PLC_TYPES, PLC_DATA_TYPES, PLC_RW_OPTIONS, PLC_RW_TEXT } from "@/types/plc";
import {
  getProducts,
  saveProduct,
  deleteProduct,
  getProductVariables,
  replaceProductVariables,
  syncDiff,
  syncApply,
  syncToDevices,
  getDevices,
} from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
const products = ref<PlcProduct[]>([]);
const devices = ref<PlcDevice[]>([]);
const selected = ref<PlcProduct | null>(null);
const points = ref<PlcProductVariable[]>([]);
const pointsLoading = ref(false);
const loading = ref(false);
const lastUpdate = ref("--");

async function fetchData() {
  loading.value = true;
  try {
    products.value = await getProducts(protocolFilter.value || undefined);
    devices.value = await getDevices();
    lastUpdate.value = new Date().toLocaleTimeString();
    if (selected.value) {
      const keep = products.value.find((p) => p.productCode === selected.value!.productCode);
      if (keep) selected.value = keep;
    }
  } catch (e: any) {
    toast("error", e?.message || "加载产品失败");
  } finally {
    loading.value = false;
  }
}

const protocolFilter = ref("");
watch(protocolFilter, () => { fetchData(); });

onMounted(fetchData);

function deviceCount(productCode: string) {
  return devices.value.filter((d) => d.productCode === productCode).length;
}

// ==================== 产品 CRUD ====================
const drawerOpen = ref(false);
const saving = ref(false);
const editing = ref<PlcProduct | null>(null);
const form = ref<Record<string, any>>({});

function blankForm() {
  return {
    productCode: "",
    productName: "",
    protocol: "S7",
    plcType: "S7-1200",
    defaultIp: "",
    defaultPort: 102,
    defaultRack: 0,
    defaultSlot: 1,
    defaultUnitId: 1,
    defaultPollInterval: 1000,
    enabled: true,
    remark: "",
  };
}
function openCreate() {
  editing.value = null;
  form.value = blankForm();
  drawerOpen.value = true;
}
function openEdit(p: PlcProduct) {
  editing.value = p;
  form.value = {
    productCode: p.productCode,
    productName: p.productName,
    protocol: p.protocol,
    plcType: p.plcType ?? "S7-1200",
    defaultIp: p.defaultIp ?? "",
    defaultPort: p.defaultPort ?? 102,
    defaultRack: p.defaultRack ?? 0,
    defaultSlot: p.defaultSlot ?? 1,
    defaultUnitId: p.defaultUnitId ?? 1,
    defaultPollInterval: p.defaultPollInterval ?? 1000,
    enabled: p.enabled,
    remark: p.remark ?? "",
  };
  drawerOpen.value = true;
}

async function saveForm() {
  if (!form.value.productCode?.trim()) return toast("error", "产品编码不能为空");
  if (!form.value.productName?.trim()) return toast("error", "产品名称不能为空");
  saving.value = true;
  try {
    await saveProduct(form.value);
    toast("success", editing.value ? "产品已更新" : "产品已创建");
    drawerOpen.value = false;
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

async function onDeleteProduct(p: PlcProduct) {
  const used = deviceCount(p.productCode);
  const ok = await confirm({
    title: "删除产品",
    message: `确定删除产品 ${p.productCode}？${used > 0 ? `该产品下有 ${used} 台设备仍会引用。` : ""}`,
    danger: true,
    confirmText: "确认删除",
  });
  if (!ok) return;
  try {
    const r = await deleteProduct(p.productCode);
    if (r?.success === false) toast("error", r.message || "删除失败");
    else {
      toast("success", "产品已删除");
      if (selected.value?.productCode === p.productCode) {
        selected.value = null;
        points.value = [];
      }
      await fetchData();
    }
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  }
}

// ==================== 物模型点表 ====================
async function selectProduct(p: PlcProduct) {
  if (selected.value?.productCode === p.productCode && points.value.length) {
    selected.value = p;
    return;
  }
  selected.value = p;
  await loadPoints(p.productCode);
}

async function loadPoints(productCode: string) {
  pointsLoading.value = true;
  try {
    points.value = await getProductVariables(productCode);
  } catch (e: any) {
    toast("error", e?.message || "加载物模型点表失败");
  } finally {
    pointsLoading.value = false;
  }
}

function addPoint() {
  points.value.push({
    varName: "",
    varAddress: "",
    dataType: "BOOL",
    readWrite: "READ_WRITE",
    writeVerify: false,
    pollEnable: true,
    pollInterval: 1000,
    strLength: 0,
    remark: "",
  });
}
function removePoint(idx: number) {
  points.value.splice(idx, 1);
}

async function savePoints() {
  if (!selected.value) return;
  const invalid = points.value.find((p) => !p.varName?.trim() || !p.varAddress?.trim());
  if (invalid) return toast("error", `存在未填写的点（${invalid.varName || "(空变量名)"}），请完善后再保存`);
  saving.value = true;
  try {
    const r = await replaceProductVariables(selected.value.productCode, points.value);
    if (r?.success === false) toast("error", r.message || "保存失败");
    else {
      toast("success", `物模型点表已保存（${points.value.length} 个点）`);
      await fetchData();
    }
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

// ==================== 差量同步 ====================
const diffOpen = ref(false);
const diff = ref<SyncDiff | null>(null);
const diffLoading = ref(false);

async function previewDiff() {
  if (!selected.value) return;
  diffLoading.value = true;
  try {
    diff.value = await syncDiff(selected.value.productCode);
    diffOpen.value = true;
  } catch (e: any) {
    toast("error", e?.message || "预览差异失败");
  } finally {
    diffLoading.value = false;
  }
}

async function applyDiff() {
  if (!selected.value) return;
  const ok = await confirm({
    title: "下发物模型",
    message: `将产品最新物模型差量同步到 ${diff.value?.devices.length ?? 0} 台设备（新增 + 覆盖同名点，设备私有点保留）。`,
    danger: true,
    confirmText: "确认下发",
  });
  if (!ok) return;
  try {
    const r = await syncApply(selected.value.productCode);
    toast("success", `同步完成：${r.devices.length} 台设备，变更 ${r.changed} 个点`);
    diffOpen.value = false;
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "同步失败");
  }
}

async function legacySync() {
  if (!selected.value) return;
  const ok = await confirm({
    title: "全量同步到设备",
    message: `将产品物模型点表整份同步到所有继承设备（同名点覆盖）。已废弃但设备侧私有点不受影响。`,
    danger: true,
    confirmText: "确认同步",
  });
  if (!ok) return;
  try {
    const r = await syncToDevices(selected.value.productCode);
    if (r?.success === false) toast("error", r.message || "同步失败");
    else toast("success", r?.message || "同步完成");
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "同步失败");
  }
}

function totalDiffCount(): number {
  if (!diff.value) return 0;
  return diff.value.devices.reduce(
    (sum, d) => sum + d.added.length + d.modified.length + d.deprecated.length,
    0
  );
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ products.length }}</span><span class="lbl">产品模板</span></div>
        <div class="stat s-dev"><span class="num">{{ devices.length }}</span><span class="lbl">设备总数</span></div>
        <div class="stat"><span class="num">{{ selected ? points.length : 0 }}</span><span class="lbl">当前物模型点</span></div>
      </div>
      <div class="filters">
        <select v-model="protocolFilter" class="input">
          <option value="">全部协议</option>
          <option v-for="p in PLC_PROTOCOLS" :key="p" :value="p">{{ PLC_PROTOCOL_TEXT[p] }}</option>
        </select>
        <button class="btn" :disabled="loading" @click="fetchData">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
        <button class="btn btn-primary" @click="openCreate"><Plus :size="15" /> 新增产品</button>
      </div>
    </div>

    <div class="body">
      <!-- 左：产品列表 -->
      <div class="side card">
        <div class="panel-head"><Boxes :size="16" /><span>产品模板</span></div>
        <div class="prod-list">
          <div
            v-for="p in products"
            :key="p.productCode"
            class="prod"
            :class="{ active: selected?.productCode === p.productCode }"
            @click="selectProduct(p)"
          >
            <div class="prod-ic"><Cpu :size="16" /></div>
            <div class="prod-main">
              <div class="prod-code mono">{{ p.productCode }}</div>
              <div class="prod-name">{{ p.productName }}</div>
            </div>
            <div class="prod-side">
              <span class="badge" :class="p.protocol === 'S7' ? 'badge-primary' : 'badge-warning'">
                {{ PLC_PROTOCOL_TEXT[p.protocol] || p.protocol }}
              </span>
              <span class="prod-count">{{ deviceCount(p.productCode) }} 台</span>
            </div>
            <div class="prod-ops">
              <button class="op" @click.stop="openEdit(p)"><Pencil :size="13" /></button>
              <button class="op op-danger" @click.stop="onDeleteProduct(p)"><Trash2 :size="13" /></button>
            </div>
          </div>
          <div v-if="!products.length" class="empty-mini">
            {{ protocolFilter ? "该协议下暂无产品" : "暂无产品模板" }}
          </div>
        </div>
      </div>

      <!-- 右：物模型点表 -->
      <div class="main card">
        <div class="panel-head">
          <Diff :size="16" />
          <span>{{ selected ? `${selected.productCode} · 物模型点表` : "物模型点表" }}</span>
          <span class="panel-sub" v-if="selected">协议 {{ PLC_PROTOCOL_TEXT[selected.protocol] || selected.protocol }}</span>
        </div>

        <template v-if="selected">
          <div class="pt-bar">
            <span class="pt-count">{{ points.length }} 个点</span>
            <div class="pt-actions">
              <button class="btn btn-sm" @click="previewDiff" :disabled="diffLoading">
                <Diff :size="14" /> 差异预览
              </button>
              <button class="btn btn-sm" @click="legacySync"><Send :size="14" /> 全量同步</button>
              <button class="btn btn-sm" @click="addPoint"><Plus :size="14" /> 添加点</button>
              <button class="btn btn-sm btn-primary" @click="savePoints" :disabled="saving || pointsLoading">
                <Save :size="14" /> {{ saving ? "保存中…" : "保存点表" }}
              </button>
            </div>
          </div>

          <div class="pt-table-wrap">
            <table v-if="points.length || pointsLoading" class="pt-tbl">
              <thead>
                <tr>
                  <th>变量名</th>
                  <th>PLC 地址</th>
                  <th>类型</th>
                  <th>方向</th>
                  <th>轮询</th>
                  <th>间隔</th>
                  <th>校验</th>
                  <th>备注</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(pt, idx) in points" :key="idx">
                  <td><input v-model="pt.varName" class="input cell" placeholder="变量名" /></td>
                  <td><input v-model="pt.varAddress" class="input cell mono" placeholder="地址" /></td>
                  <td>
                    <select v-model="pt.dataType" class="input cell">
                      <option v-for="t in PLC_DATA_TYPES" :key="t" :value="t">{{ t }}</option>
                    </select>
                  </td>
                  <td>
                    <select v-model="pt.readWrite" class="input cell">
                      <option v-for="r in PLC_RW_OPTIONS" :key="r" :value="r">{{ PLC_RW_TEXT[r] }}</option>
                    </select>
                  </td>
                  <td><input v-model="pt.pollEnable" type="checkbox" class="cell-check" /></td>
                  <td><input v-model.number="pt.pollInterval" type="number" class="input cell cell-num" /></td>
                  <td><input v-model="pt.writeVerify" type="checkbox" class="cell-check" /></td>
                  <td><input v-model="pt.remark" class="input cell" /></td>
                  <td>
                    <button class="op op-danger" @click="removePoint(idx)"><Trash2 :size="13" /></button>
                  </td>
                </tr>
              </tbody>
            </table>
            <div v-else class="empty-mini pad">
              <Diff :size="34" />
              <p>暂无物模型点，点击「添加点」开始配置</p>
            </div>
          </div>
        </template>
        <div v-else class="empty-mini pad">
          <Boxes :size="34" />
          <p>请选择左侧产品模板，编辑其物模型点表</p>
        </div>
      </div>
    </div>

    <!-- 产品编辑抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editing ? '编辑产品' : '新增产品'" :width="560">
      <div class="form-grid">
        <label class="field">
          <span class="field-lbl">产品编码 *</span>
          <input v-model="form.productCode" class="input" placeholder="如 S7-CONVEYOR-01" :disabled="!!editing" />
        </label>
        <label class="field">
          <span class="field-lbl">产品名称 *</span>
          <input v-model="form.productName" class="input" placeholder="如 输送线 PLC 产品" />
        </label>
        <label class="field">
          <span class="field-lbl">协议</span>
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
          <span class="field-lbl">默认 IP</span>
          <input v-model="form.defaultIp" class="input" placeholder="新设备默认 IP" />
        </label>
        <label class="field">
          <span class="field-lbl">默认端口</span>
          <input v-model.number="form.defaultPort" type="number" class="input" />
        </label>
        <template v-if="form.protocol === 'S7'">
          <label class="field">
            <span class="field-lbl">默认机架 Rack</span>
            <input v-model.number="form.defaultRack" type="number" class="input" />
          </label>
          <label class="field">
            <span class="field-lbl">默认槽号 Slot</span>
            <input v-model.number="form.defaultSlot" type="number" class="input" />
          </label>
        </template>
        <label class="field" v-else>
          <span class="field-lbl">默认从站地址</span>
          <input v-model.number="form.defaultUnitId" type="number" class="input" />
        </label>
        <label class="field">
          <span class="field-lbl">默认轮询间隔 (ms)</span>
          <input v-model.number="form.defaultPollInterval" type="number" class="input" />
        </label>
        <label class="switch-row full">
          <input v-model="form.enabled" type="checkbox" />
          <span>启用该产品</span>
        </label>
        <label class="field full">
          <span class="field-lbl">备注</span>
          <input v-model="form.remark" class="input" />
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveForm">
          <Save :size="15" /> {{ saving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 差异预览抽屉 -->
    <Drawer v-model:open="diffOpen" title="物模型差量预览" :width="640">
      <template v-if="diff">
        <div class="diff-sum">
          <span class="badge badge-primary">版本 {{ diff.version ?? "-" }}</span>
          <span class="badge badge-muted">{{ diff.devices.length }} 台设备</span>
          <span class="badge" :class="totalDiffCount() ? 'badge-warning' : 'badge-success'">
            {{ totalDiffCount() ? `${totalDiffCount()} 处差异` : "完全一致" }}
          </span>
        </div>

        <div v-for="d in diff.devices" :key="d.deviceCode" class="diff-dev">
          <div class="diff-dev-head">
            <span class="mono code">{{ d.deviceCode }}</span>
            <span class="diff-cnt">
              新增 {{ d.added.length }} · 变更 {{ d.modified.length }} · 废弃 {{ d.deprecated.length }}
            </span>
          </div>
          <div v-if="d.added.length" class="diff-row">
            <span class="diff-tag add">新增</span>
            <div class="diff-chips">
              <span v-for="n in d.added" :key="n" class="chip chip-add mono">{{ n }}</span>
            </div>
          </div>
          <div v-if="d.modified.length" class="diff-row">
            <span class="diff-tag mod">变更</span>
            <div class="diff-chips">
              <span v-for="m in d.modified" :key="m.varName" class="chip chip-mod mono">
                {{ m.varName }} <i>({{ m.fields }})</i>
              </span>
            </div>
          </div>
          <div v-if="d.deprecated.length" class="diff-row">
            <span class="diff-tag del">废弃</span>
            <div class="diff-chips">
              <span v-for="n in d.deprecated" :key="n" class="chip chip-del mono">{{ n }}</span>
            </div>
          </div>
          <div v-if="!d.added.length && !d.modified.length && !d.deprecated.length" class="diff-ok">
            已是最新，无需同步
          </div>
        </div>

        <div v-if="!diff.devices.length" class="empty-mini pad">
          <ArrowDownToLine :size="30" />
          <p>暂无继承该产品的设备</p>
        </div>
      </template>
      <template #footer>
        <button class="btn" @click="diffOpen = false">关闭</button>
        <button class="btn btn-primary" @click="applyDiff" :disabled="!totalDiffCount()">
          <ArrowDownToLine :size="15" /> 下发到设备
        </button>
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
.page { display: flex; flex-direction: column; gap: 14px; height: 100%; }

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); color: var(--text); font-variant-numeric: tabular-nums; }
.stat.s-dev .num { color: var(--info); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.body {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 14px;
  align-items: stretch;
  flex: 1;
  min-height: 0;
}
@media (max-width: 1100px) {
  /* 单列后改自然文档流：避免两行分摊固定高度挤压物模型表格 */
  .page { height: auto; min-height: 100%; }
  .body { grid-template-columns: 1fr; flex: none; }
  .main { overflow: visible; }
  /* 物模型表格自给上限内部滚动，保证可见 */
  .pt-table-wrap { flex: none; max-height: 58vh; min-height: 200px; }
}

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

/* 产品列表 */
.side { display: flex; flex-direction: column; overflow: hidden; align-self: start; }
.prod-list { max-height: 640px; overflow-y: auto; display: flex; flex-direction: column; }
.prod {
  display: flex; align-items: center; gap: 10px;
  padding: 10px 12px; border-bottom: 1px solid var(--border);
  cursor: pointer; transition: background 0.12s; position: relative;
}
.prod:hover { background: var(--surface-2); }
.prod.active { background: var(--primary-soft); }
.prod-ic {
  width: 34px; height: 34px; border-radius: var(--radius-sm); flex-shrink: 0;
  display: grid; place-items: center; background: var(--surface-3); color: var(--primary-600);
}
.prod.active .prod-ic { background: var(--primary); color: #fff; }
.prod-main { flex: 1; min-width: 0; }
.prod-code {
  font-size: 13px; font-weight: 600; color: var(--text);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.prod-name { font-size: 12px; color: var(--text-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.prod-side { display: flex; flex-direction: column; align-items: flex-end; gap: 3px; flex-shrink: 0; }
.prod-count { font-size: 11px; color: var(--text-muted); }
.prod-ops {
  position: absolute; right: 8px; top: 8px;
  display: flex; gap: 3px; opacity: 0; transition: opacity 0.15s;
}
.prod:hover .prod-ops { opacity: 1; }
.op {
  width: 24px; height: 24px; display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: 6px;
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
}
.op:hover { border-color: var(--primary); color: var(--primary); }
.op-danger:hover { border-color: var(--danger); color: var(--danger); }

.empty-mini {
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
  color: var(--text-muted); font-size: 13px; padding: 24px 0; text-align: center;
}
.empty-mini p { margin: 0; }
/* 面板空状态：占满面板高度并居中 */
.empty-mini.pad { flex: 1; min-height: 320px; padding: 24px 16px; }

/* 物模型 */
.main { display: flex; flex-direction: column; overflow: hidden; }
.pt-bar {
  display: flex; align-items: center; gap: 10px;
  padding: 10px 14px; border-bottom: 1px solid var(--border);
}
.pt-count { font-size: 12.5px; color: var(--text-muted); }
.pt-actions { display: flex; gap: 8px; margin-left: auto; flex-wrap: wrap; }
.btn-sm { padding: 4px 10px; font-size: 12.5px; }

.pt-table-wrap { flex: 1; min-height: 0; overflow: auto; display: flex; flex-direction: column; }
.pt-tbl { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.pt-tbl th {
  text-align: left; padding: 8px 10px; background: var(--surface-2);
  border-bottom: 1px solid var(--border); color: var(--text-2);
  font-size: 12px; font-weight: 600; white-space: nowrap;
}
.pt-tbl td { padding: 6px 8px; border-bottom: 1px solid var(--border); }
.cell {
  width: 100%; min-width: 90px; padding: 5px 8px;
  border: 1px solid transparent; background: transparent; border-radius: 6px;
  font-size: 12.5px;
}
.cell:hover { border-color: var(--border); background: var(--surface); }
.cell:focus { border-color: var(--primary); background: var(--surface); }
.cell-num { width: 70px; }
.cell-check { accent-color: var(--primary); cursor: pointer; }

/* 差异预览 */
.diff-sum { display: flex; gap: 8px; margin-bottom: 14px; flex-wrap: wrap; }
.diff-dev {
  border: 1px solid var(--border); border-radius: var(--radius-sm);
  margin-bottom: 10px; overflow: hidden;
}
.diff-dev-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 8px 12px; background: var(--surface-2); font-size: 13px;
}
.code { font-weight: 600; }
.diff-cnt { font-size: 12px; color: var(--text-muted); }
.diff-row { display: flex; gap: 8px; padding: 8px 12px; border-top: 1px solid var(--border); align-items: flex-start; }
/* 差异/变量标签：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.diff-tag {
  display: inline-flex; align-items: center;
  font-size: 11.5px; font-weight: 500; line-height: 1.7;
  padding: 1px 7px; border: 1px solid transparent;
  border-radius: var(--radius-sm); flex-shrink: 0; margin-top: 2px;
}
.diff-tag.add { background: var(--success-soft); color: var(--success); border-color: color-mix(in srgb, var(--success) 30%, transparent); }
.diff-tag.mod { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.diff-tag.del { background: var(--surface-3); color: var(--text-2); border-color: color-mix(in srgb, var(--text-muted) 24%, transparent); }
.diff-chips { display: flex; flex-wrap: wrap; gap: 6px; }
.chip {
  display: inline-flex; align-items: center;
  font-size: 11.5px; font-weight: 500; line-height: 1.7;
  padding: 1px 7px; border-radius: var(--radius-sm);
  background: var(--surface-3); border: 1px solid color-mix(in srgb, var(--text-muted) 24%, transparent);
  color: var(--text-2);
}
.chip i { font-style: normal; color: var(--text-muted); font-size: 11px; }
.chip-add { border-color: color-mix(in srgb, var(--success) 30%, transparent); background: var(--success-soft); color: var(--success); }
.chip-mod { border-color: color-mix(in srgb, var(--warning) 30%, transparent); background: var(--warning-soft); color: var(--warning); }
.chip-del { border-color: color-mix(in srgb, var(--text-muted) 24%, transparent); background: var(--surface-3); color: var(--text-2); text-decoration: line-through; }
.diff-ok { padding: 10px 12px; color: var(--success); font-size: 13px; border-top: 1px solid var(--border); }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
.switch-row { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--text-2); }
.switch-row.full { grid-column: 1 / -1; }
.switch-row input { accent-color: var(--primary); }
</style>
