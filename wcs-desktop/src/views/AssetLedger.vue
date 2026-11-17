<script setup lang="ts">
import { ref, computed, reactive, onMounted, watch } from "vue";
import {
  Package, Plus, Search, RefreshCw, Edit, Trash2, Link2, Unlink,
  AlertTriangle, CheckCircle2, XCircle, Boxes, Download, MapPin, ClipboardList,
} from "lucide-vue-next";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { toast } from "@/composables/useToast";
import { getPositions } from "@/api/ops";
import type { Position } from "@/types";
import {
  ASSET_STATUS_TEXT, listAssetsPaged, getAssetStats, listAssetTypes, saveAsset, deleteAsset,
  markAssetMissing, markAssetFound, bindAsset, unbindAsset, syncAssetsFromPositions,
  saveAssetType, deleteAssetType,
} from "@/api/asset";
import type { AssetItem, AssetTypeItem, AssetStats } from "@/api/asset";

type ViewKey = "ledger" | "types";
const view = ref<ViewKey>("ledger");

// ==================== 台账数据 ====================
const rows = ref<AssetItem[]>([]);
const stats = ref<AssetStats>({ total: 0, idle: 0, inUse: 0, missing: 0, byZone: [] });
const assetTypes = ref<AssetTypeItem[]>([]);
const loading = ref(false);

const statusFilter = ref("");
const typeFilter = ref("");
const zoneFilter = ref("");
const keyword = ref("");

const typeNameMap = computed<Record<string, string>>(() => {
  const m: Record<string, string> = {};
  for (const t of assetTypes.value) m[t.typeCode] = t.typeName || t.typeCode;
  return m;
});

const zoneOptions = computed(() =>
  stats.value.byZone.map((z) => z.zoneCode).filter((z) => z && z !== "(未绑定)")
);

function typeLabel(code: string | null): string {
  if (!code) return "—";
  return typeNameMap.value[code] || code;
}
function statusText(s: string): string {
  return ASSET_STATUS_TEXT[s] || s || "—";
}
function statusClass(s: string): string {
  if (s === "IN_USE") return "st-inuse";
  if (s === "MISSING") return "st-missing";
  return "st-idle";
}

// ==================== 分页（服务端分页，交互对齐库位表格管理页） ====================
/** “全部”选项的哨兵值：一次取后端上限条数 */
const ALL_PAGE_SIZE = 99999;
/** 后端单次查询上限（AssetService 里 limit 硬上限 1000） */
const FETCH_CAP = 1000;

const pageSize = ref(50);
const page = ref(1);
const total = ref(0);
const hasFilter = computed(() =>
  !!(statusFilter.value || typeFilter.value || zoneFilter.value || keyword.value.trim())
);
const pageCount = computed(() =>
  pageSize.value >= ALL_PAGE_SIZE
    ? 1
    : Math.max(1, Math.ceil(total.value / pageSize.value))
);
const pageList = computed(() => {
  const pages = pageCount.value;
  const cur = page.value;
  const arr: number[] = [];
  const push = (n: number) => {
    if (n >= 1 && n <= pages && !arr.includes(n)) arr.push(n);
  };
  push(1);
  push(cur - 1);
  push(cur);
  push(cur + 1);
  push(pages);
  arr.sort((a, b) => a - b);
  const out: (number | string)[] = [];
  let prev = 0;
  for (const n of arr) {
    if (prev && n - prev > 1) out.push("…");
    out.push(n);
    prev = n;
  }
  return out;
});

async function fetchLedger() {
  loading.value = true;
  try {
    const all = pageSize.value >= ALL_PAGE_SIZE;
    const limit = all ? FETCH_CAP : pageSize.value;
    const offset = all ? 0 : (page.value - 1) * pageSize.value;
    const r = await listAssetsPaged({
      zoneCode: zoneFilter.value || undefined,
      assetType: typeFilter.value || undefined,
      status: statusFilter.value || undefined,
      keyword: keyword.value.trim() || undefined,
      limit,
      offset,
    });
    rows.value = r.rows;
    total.value = r.total;
  } catch (e: any) {
    rows.value = [];
    total.value = 0;
    toast("error", e?.message || "台账加载失败");
  } finally {
    loading.value = false;
    // 删除/筛选后当前页可能已越界，回退到最后一页
    if (page.value > pageCount.value) {
      page.value = pageCount.value;
      await fetchLedger();
    }
  }
}
async function fetchStats() {
  try {
    stats.value = await getAssetStats();
  } catch {
    /* 统计失败不阻塞列表 */
  }
}
async function fetchTypes() {
  try {
    assetTypes.value = await listAssetTypes();
  } catch {
    assetTypes.value = [];
  }
}
async function loadAll() {
  await Promise.all([fetchLedger(), fetchStats()]);
}

let keywordTimer: number | undefined;
watch(keyword, () => {
  window.clearTimeout(keywordTimer);
  keywordTimer = window.setTimeout(() => {
    page.value = 1;
    fetchLedger();
  }, 300);
});
// 筛选条件变化一律回到第一页，否则会停在越界页显示空表
watch([statusFilter, typeFilter, zoneFilter], () => {
  page.value = 1;
  fetchLedger();
});
watch(pageSize, () => {
  page.value = 1;
  fetchLedger();
});

/** 分页跳转（“…”占位不响应） */
function goPage(n: number | string) {
  if (typeof n !== "number" || n === page.value) return;
  page.value = Math.min(Math.max(1, n), pageCount.value);
  fetchLedger();
}

/** 统计卡点击 = 快捷筛选 */
function pickStatus(s: string) {
  page.value = 1;
  statusFilter.value = statusFilter.value === s ? "" : s;
}

// ==================== 通用确认框 ====================
const confirm = reactive({
  open: false, title: "", message: "", danger: false, busy: false,
  action: null as null | (() => Promise<void>),
});

function askConfirm(title: string, message: string, action: () => Promise<void>, danger = false) {
  confirm.title = title;
  confirm.message = message;
  confirm.danger = danger;
  confirm.busy = false;
  confirm.action = action;
  confirm.open = true;
}
async function runConfirm() {
  if (!confirm.action) return;
  confirm.busy = true;
  try {
    await confirm.action();
    confirm.open = false;
  } catch (e: any) {
    toast("error", e?.message || "操作失败");
  } finally {
    confirm.busy = false;
  }
}

// ==================== 新增/编辑载具 ====================
const assetDrawer = ref(false);
const assetForm = ref<Partial<AssetItem>>({});
const assetSaving = ref(false);
const assetError = ref("");

function openNewAsset() {
  assetForm.value = {
    assetCode: "",
    assetType: assetTypes.value.find((t) => (t.enabled ?? 1) === 1)?.typeCode ?? "",
    rcsCode: "",
    enabled: 1,
    remark: "",
  };
  assetError.value = "";
  assetDrawer.value = true;
}
function openEditAsset(a: AssetItem) {
  assetForm.value = { ...a };
  assetError.value = "";
  assetDrawer.value = true;
}
async function submitAsset() {
  assetError.value = "";
  if (!(assetForm.value.assetCode || "").trim()) {
    assetError.value = "载具编码不能为空";
    return;
  }
  assetSaving.value = true;
  try {
    const msg = await saveAsset(assetForm.value);
    assetDrawer.value = false;
    toast("success", msg);
    await loadAll();
  } catch (e: any) {
    assetError.value = e?.message || "保存失败";
  } finally {
    assetSaving.value = false;
  }
}

// ==================== 绑定 / 解绑 ====================
const bindDrawer = ref(false);
const bindTarget = ref<AssetItem | null>(null);
const bindPosition = ref("");
const bindBusy = ref(false);
const bindError = ref("");
const freePositions = ref<Position[]>([]);
const freeLoading = ref(false);

async function openBind(a: AssetItem) {
  bindTarget.value = a;
  bindPosition.value = "";
  bindError.value = "";
  bindDrawer.value = true;
  if (!freePositions.value.length) {
    freeLoading.value = true;
    try {
      freePositions.value = (await getPositions({ state: "FREE" })).slice(0, 300);
    } catch {
      freePositions.value = [];
    } finally {
      freeLoading.value = false;
    }
  }
}
async function submitBind() {
  bindError.value = "";
  const code = bindPosition.value.trim();
  if (!code) {
    bindError.value = "请输入库位编码";
    return;
  }
  if (!bindTarget.value) return;
  bindBusy.value = true;
  try {
    const msg = await bindAsset(bindTarget.value.assetCode, code);
    bindDrawer.value = false;
    toast("success", msg);
    await loadAll();
  } catch (e: any) {
    bindError.value = e?.message || "绑定失败";
  } finally {
    bindBusy.value = false;
  }
}
function doUnbind(a: AssetItem) {
  askConfirm("解除库位绑定", `确定把载具「${a.assetCode}」从库位 ${a.positionCode} 解绑吗？库位托盘码将被清空。`, async () => {
    const msg = await unbindAsset(a.assetCode, a.positionCode || undefined);
    toast("success", msg);
    await loadAll();
  });
}

// ==================== 丢失 / 找回 / 删除 / 反补 ====================
function doMissing(a: AssetItem) {
  askConfirm("标记丢失", `确定把载具「${a.assetCode}」标记为丢失吗？最后已知位置会保留以便追查。`, async () => {
    const msg = await markAssetMissing(a.assetCode, "人工标记丢失");
    toast("success", msg);
    await loadAll();
  }, true);
}
function doFound(a: AssetItem) {
  askConfirm("标记找回", `确认载具「${a.assetCode}」已找回？状态将恢复为空闲。`, async () => {
    const msg = await markAssetFound(a.assetCode, "人工确认找回");
    toast("success", msg);
    await loadAll();
  });
}
function doDelete(a: AssetItem) {
  askConfirm("删除载具", `确定删除载具「${a.assetCode}」吗？仅空闲且未绑定库位时允许，操作不可撤销。`, async () => {
    const msg = await deleteAsset(a.assetCode);
    toast("success", msg);
    await loadAll();
  }, true);
}
const syncing = ref(false);
function doSync() {
  askConfirm("从库位反补台账", "将扫描所有库位上的托盘码，把台账里还没有的载具登记进来；已有台账行不会被覆盖。", async () => {
    syncing.value = true;
    try {
      const r = await syncAssetsFromPositions();
      toast("success", r.message);
    } finally {
      syncing.value = false;
    }
    await loadAll();
  });
}

// ==================== 类型字典 ====================
const typeDrawer = ref(false);
const typeForm = ref<AssetTypeItem>(emptyType());
const typeSaving = ref(false);
const typeError = ref("");
const isNewType = ref(true);

function emptyType(): AssetTypeItem {
  return { id: null, typeCode: "", typeName: "", heightMm: null, enabled: 1, sortNo: 0, remark: "" };
}
const typeStats = computed(() => {
  const total = assetTypes.value.length;
  const on = assetTypes.value.filter((t) => (t.enabled ?? 1) === 1).length;
  return { total, on, off: total - on };
});
function openNewType() {
  typeForm.value = emptyType();
  isNewType.value = true;
  typeError.value = "";
  typeDrawer.value = true;
}
function openEditType(t: AssetTypeItem) {
  typeForm.value = { ...t };
  isNewType.value = false;
  typeError.value = "";
  typeDrawer.value = true;
}
async function submitType() {
  typeError.value = "";
  if (!typeForm.value.typeCode.trim()) {
    typeError.value = "类型编码不能为空";
    return;
  }
  typeSaving.value = true;
  try {
    const msg = await saveAssetType(typeForm.value);
    typeDrawer.value = false;
    toast("success", msg);
    await Promise.all([fetchTypes(), fetchLedger()]);
  } catch (e: any) {
    typeError.value = e?.message || "保存失败";
  } finally {
    typeSaving.value = false;
  }
}
function doDeleteType(t: AssetTypeItem) {
  if (t.id == null) return;
  askConfirm("删除载具类型", `确定删除类型「${t.typeCode}」吗？仍被台账引用时会被拒绝。`, async () => {
    const msg = await deleteAssetType(t.id as number);
    toast("success", msg);
    await fetchTypes();
  }, true);
}

onMounted(async () => {
  await fetchTypes();
  await loadAll();
});
</script>
<template>
  <div class="asset-page">
    <!-- ========== 视图切换 ========== -->
    <div class="view-switch">
      <button class="vs-btn" :class="{ on: view === 'ledger' }" @click="view = 'ledger'">
        <ClipboardList :size="15" /> 载具台账
      </button>
      <button class="vs-btn" :class="{ on: view === 'types' }" @click="view = 'types'">
        <Boxes :size="15" /> 类型字典
      </button>
    </div>

    <!-- ==================== 台账视图 ==================== -->
    <template v-if="view === 'ledger'">
      <div class="stats-row">
        <div class="stat-card" :class="{ active: !statusFilter }" @click="pickStatus('')">
          <div class="stat-icon-wrap total"><Package :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ stats.total }}</span><span class="stat-label">载具总量</span></div>
        </div>
        <div class="stat-card" :class="{ active: statusFilter === 'IDLE' }" @click="pickStatus('IDLE')">
          <div class="stat-icon-wrap idle"><CheckCircle2 :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ stats.idle }}</span><span class="stat-label">空闲</span></div>
        </div>
        <div class="stat-card" :class="{ active: statusFilter === 'IN_USE' }" @click="pickStatus('IN_USE')">
          <div class="stat-icon-wrap inuse"><RefreshCw :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ stats.inUse }}</span><span class="stat-label">任务占用</span></div>
        </div>
        <div class="stat-card" :class="{ active: statusFilter === 'MISSING' }" @click="pickStatus('MISSING')">
          <div class="stat-icon-wrap missing"><AlertTriangle :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ stats.missing }}</span><span class="stat-label">丢失</span></div>
        </div>
      </div>

      <div class="toolbar">
        <div class="search-box">
          <Search :size="15" class="search-icon" />
          <input v-model="keyword" class="search-inp" placeholder="搜索载具码 / 库位 / 任务号..." />
        </div>
        <select v-model="typeFilter" class="sel">
          <option value="">全部类型</option>
          <option v-for="t in assetTypes" :key="t.typeCode" :value="t.typeCode">{{ t.typeName || t.typeCode }}</option>
        </select>
        <select v-model="zoneFilter" class="sel">
          <option value="">全部区域</option>
          <option v-for="z in zoneOptions" :key="z" :value="z">{{ z }}</option>
        </select>
        <div class="toolbar-actions">
          <button class="btn btn-ghost" :disabled="syncing" @click="doSync">
            <Download :size="14" /><span>从库位反补</span>
          </button>
          <button class="btn btn-ghost" :disabled="loading" @click="loadAll">
            <RefreshCw :size="14" :class="{ spin: loading }" /><span>刷新</span>
          </button>
          <button class="btn btn-primary" @click="openNewAsset">
            <Plus :size="16" /><span>登记载具</span>
          </button>
        </div>
      </div>

      <div class="tbl-wrap">
        <div v-if="loading" class="center-msg">
          <div class="spinner" />
          <p>加载中...</p>
        </div>
        <div v-else-if="!rows.length" class="center-msg empty-state">
          <div class="empty-icon-wrap"><Package :size="44" /></div>
          <template v-if="hasFilter">
            <h3>没有匹配的载具</h3>
            <p>当前筛选条件下没有台账记录，换个条件或清空筛选再试</p>
          </template>
          <template v-else>
            <h3>台账暂无数据</h3>
            <p>库位绑定载具时系统会自动登记；也可点上方「从库位反补」导入现有托盘码</p>
          </template>
        </div>
        <table v-else class="data-tbl">
          <thead>
            <tr>
              <th>载具编码</th><th>类型</th><th>状态</th><th>当前库位</th>
              <th>区域</th><th>占用任务</th><th>备注</th><th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="a in rows" :key="a.assetCode" :class="{ off: a.enabled === 0, 'row-missing': a.status === 'MISSING' }">
              <td><code class="acode">{{ a.assetCode }}</code></td>
              <td><span class="type-badge">{{ typeLabel(a.assetType) }}</span></td>
              <td>
                <span class="status-badge" :class="statusClass(a.status)">
                  <span class="dot" />{{ statusText(a.status) }}
                </span>
              </td>
              <td>
                <span v-if="a.positionCode" class="pos-code"><MapPin :size="12" />{{ a.positionCode }}</span>
                <span v-else-if="a.status === 'IN_USE'" class="dim">在途/任务中</span>
                <span v-else class="dim">未绑定</span>
              </td>
              <td><span class="zone-tag">{{ a.zoneCode || "—" }}</span></td>
              <td>
                <code v-if="a.bindTaskNo" class="task-code">{{ a.bindTaskNo }}</code>
                <span v-else class="dim">—</span>
              </td>
              <td class="col-remark"><span :title="a.remark || ''">{{ a.remark || "—" }}</span></td>
              <td>
                <div class="act-row">
                  <button class="ico-btn edit" title="编辑" @click="openEditAsset(a)"><Edit :size="14" /></button>
                  <button v-if="a.positionCode" class="ico-btn" title="解绑库位" @click="doUnbind(a)"><Unlink :size="14" /></button>
                  <button v-else class="ico-btn" title="绑定库位" @click="openBind(a)"><Link2 :size="14" /></button>
                  <button v-if="a.status !== 'MISSING'" class="ico-btn warn" title="标记丢失" @click="doMissing(a)">
                    <AlertTriangle :size="14" />
                  </button>
                  <button v-else class="ico-btn ok" title="标记找回" @click="doFound(a)"><CheckCircle2 :size="14" /></button>
                  <button class="ico-btn del" title="删除" @click="doDelete(a)"><Trash2 :size="14" /></button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 分页（对齐库位表格管理页的交互） -->
      <div class="pager">
        <span class="pager-info">
          共 {{ total }} 条，第 {{ page }} / {{ pageCount }} 页
        </span>
        <select v-model.number="pageSize" class="sel page-size">
          <option :value="20">20/页</option>
          <option :value="50">50/页</option>
          <option :value="100">100/页</option>
          <option :value="ALL_PAGE_SIZE">全部</option>
        </select>
        <button class="pager-btn" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
        <template v-for="(n, i) in pageList" :key="i">
          <span v-if="n === '…'" class="pager-ellipsis">…</span>
          <button v-else class="pager-btn" :class="{ on: n === page }" @click="goPage(n)">{{ n }}</button>
        </template>
        <button class="pager-btn" :disabled="page >= pageCount" @click="goPage(page + 1)">下一页</button>
        <span v-if="pageSize >= ALL_PAGE_SIZE && total > FETCH_CAP" class="warn-text">
          （单次最多加载 {{ FETCH_CAP }} 条，请用筛选缩小范围）
        </span>
      </div>
    </template>
    <!-- ==================== 类型字典视图 ==================== -->
    <template v-else>
      <div class="stats-row type-stats">
        <div class="stat-card">
          <div class="stat-icon-wrap total"><Boxes :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ typeStats.total }}</span><span class="stat-label">类型总数</span></div>
        </div>
        <div class="stat-card">
          <div class="stat-icon-wrap idle"><CheckCircle2 :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ typeStats.on }}</span><span class="stat-label">已启用</span></div>
        </div>
        <div class="stat-card">
          <div class="stat-icon-wrap missing"><XCircle :size="18" /></div>
          <div class="stat-body"><span class="stat-num">{{ typeStats.off }}</span><span class="stat-label">已停用</span></div>
        </div>
      </div>

      <div class="toolbar">
        <div class="hint-text">类型编码被台账引用后不可删除；编辑时编码不可修改，避免脏引用。</div>
        <div class="toolbar-actions">
          <button class="btn btn-ghost" @click="fetchTypes"><RefreshCw :size="14" /><span>刷新</span></button>
          <button class="btn btn-primary" @click="openNewType"><Plus :size="16" /><span>新建类型</span></button>
        </div>
      </div>

      <div class="tbl-wrap">
        <div v-if="!assetTypes.length" class="center-msg empty-state">
          <div class="empty-icon-wrap"><Boxes :size="44" /></div>
          <h3>暂无载具类型</h3>
          <p>先定义托盘 / 货架 / 笼车等类型，台账即可按类型归类统计</p>
          <button class="btn btn-primary" @click="openNewType"><Plus :size="16" /> 新建第一个类型</button>
        </div>
        <table v-else class="data-tbl">
          <thead>
            <tr>
              <th class="col-id">ID</th><th>类型编码</th><th>类型名称</th>
              <th>标准高度(mm)</th><th>排序</th><th>启用</th><th>备注</th><th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="t in assetTypes" :key="t.typeCode" :class="{ off: (t.enabled ?? 1) === 0 }">
              <td class="col-id"><span class="id-badge">{{ t.id }}</span></td>
              <td><code class="acode">{{ t.typeCode }}</code></td>
              <td>{{ t.typeName || "—" }}</td>
              <td>{{ t.heightMm ?? "—" }}</td>
              <td><span class="sort-badge">{{ t.sortNo ?? 0 }}</span></td>
              <td><span class="toggle-dot" :class="(t.enabled ?? 1) === 1 ? 'on' : 'off'" /></td>
              <td class="col-remark"><span :title="t.remark || ''">{{ t.remark || "—" }}</span></td>
              <td>
                <div class="act-row">
                  <button class="ico-btn edit" title="编辑" @click="openEditType(t)"><Edit :size="14" /></button>
                  <button class="ico-btn del" title="删除" @click="doDeleteType(t)"><Trash2 :size="14" /></button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <!-- ========== 载具编辑抽屉 ========== -->
    <Drawer v-model:open="assetDrawer" width="460">
      <template #title>
        <div class="drawer-title-wrap">
          <Package :size="20" />
          <span>{{ assetForm.id ? "编辑载具" : "登记载具" }}</span>
        </div>
      </template>
      <div class="form">
        <label class="fld">
          <span>载具编码 <em>*</em></span>
          <input v-model="assetForm.assetCode" class="inp" :disabled="!!assetForm.id" placeholder="托盘/货架码，如 PLT-0001" />
          <small v-if="assetForm.id" class="fld-hint">编码是台账主键语义，创建后不可修改</small>
        </label>
        <label class="fld">
          <span>载具类型</span>
          <select v-model="assetForm.assetType" class="inp">
            <option value="">未分类</option>
            <option v-for="t in assetTypes" :key="t.typeCode" :value="t.typeCode">{{ t.typeName || t.typeCode }}</option>
          </select>
        </label>
        <label class="fld">
          <span>RCS 侧载具号</span>
          <input v-model="assetForm.rcsCode" class="inp" placeholder="可选，AGV 识别到的容器号" />
        </label>
        <label class="fld fld-row">
          <span>启用</span>
          <label class="tgl">
            <input
              type="checkbox"
              :checked="(assetForm.enabled ?? 1) === 1"
              @change="assetForm.enabled = ($event.target as HTMLInputElement).checked ? 1 : 0"
            />
            <span class="tgl-knob" />
          </label>
        </label>
        <label class="fld">
          <span>备注</span>
          <textarea v-model="assetForm.remark" class="inp ta" rows="3" placeholder="可选" />
        </label>
        <div v-if="!assetForm.id" class="form-tip">
          库位绑定关系不在此处设置：新增后请用列表里的「绑定库位」按钮，或由任务自动登记。
        </div>
        <div v-if="assetError" class="form-err"><XCircle :size="14" />{{ assetError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="assetDrawer = false">取消</button>
          <button class="btn btn-primary" :disabled="assetSaving" @click="submitAsset">
            <CheckCircle2 v-if="!assetSaving" :size="16" />
            {{ assetSaving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- ========== 绑定库位抽屉 ========== -->
    <Drawer v-model:open="bindDrawer" width="440">
      <template #title>
        <div class="drawer-title-wrap"><Link2 :size="20" /><span>绑定库位</span></div>
      </template>
      <div class="form">
        <div class="bind-info">
          <span class="bind-label">载具</span>
          <code class="acode">{{ bindTarget?.assetCode }}</code>
          <span class="bind-label">当前</span>
          <span class="dim">{{ bindTarget?.positionCode || "未绑定" }}</span>
        </div>
        <label class="fld">
          <span>目标库位 <em>*</em></span>
          <input v-model="bindPosition" class="inp" list="free-position-list" placeholder="输入或从空闲库位中选择" />
          <datalist id="free-position-list">
            <option v-for="p in freePositions" :key="p.code" :value="p.code">{{ p.zoneDesc || p.zone }}</option>
          </datalist>
          <small class="fld-hint">
            {{ freeLoading ? "正在加载空闲库位..." : `已加载 ${freePositions.length} 个空闲库位可选` }}
          </small>
        </label>
        <div class="form-tip">绑定真相源在库位侧：写入后库位托盘码同步更新，台账自动跟随刷新。</div>
        <div v-if="bindError" class="form-err"><XCircle :size="14" />{{ bindError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="bindDrawer = false">取消</button>
          <button class="btn btn-primary" :disabled="bindBusy" @click="submitBind">
            <CheckCircle2 v-if="!bindBusy" :size="16" />
            {{ bindBusy ? "绑定中..." : "确认绑定" }}
          </button>
        </div>
      </div>
    </Drawer>
    <!-- ========== 类型编辑抽屉 ========== -->
    <Drawer v-model:open="typeDrawer" width="460">
      <template #title>
        <div class="drawer-title-wrap">
          <Boxes :size="20" />
          <span>{{ isNewType ? "新建载具类型" : "编辑载具类型" }}</span>
        </div>
      </template>
      <div class="form">
        <div class="form-row">
          <label class="fld flex-1">
            <span>类型编码 <em>*</em></span>
            <input v-model="typeForm.typeCode" class="inp" :disabled="!isNewType" placeholder="如 PALLET" />
          </label>
          <label class="fld flex-1">
            <span>类型名称</span>
            <input v-model="typeForm.typeName" class="inp" placeholder="如 托盘" />
          </label>
        </div>
        <div class="form-row">
          <label class="fld flex-1">
            <span>标准高度(mm)</span>
            <input v-model.number="typeForm.heightMm" class="inp" type="number" placeholder="可选" />
          </label>
          <label class="fld flex-1">
            <span>排序号</span>
            <input v-model.number="typeForm.sortNo" class="inp" type="number" placeholder="0" />
          </label>
        </div>
        <label class="fld fld-row">
          <span>启用</span>
          <label class="tgl">
            <input
              type="checkbox"
              :checked="(typeForm.enabled ?? 1) === 1"
              @change="typeForm.enabled = ($event.target as HTMLInputElement).checked ? 1 : 0"
            />
            <span class="tgl-knob" />
          </label>
        </label>
        <label class="fld">
          <span>备注</span>
          <textarea v-model="typeForm.remark" class="inp ta" rows="3" placeholder="可选" />
        </label>
        <div v-if="typeError" class="form-err"><XCircle :size="14" />{{ typeError }}</div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="typeDrawer = false">取消</button>
          <button class="btn btn-primary" :disabled="typeSaving" @click="submitType">
            <CheckCircle2 v-if="!typeSaving" :size="16" />
            {{ typeSaving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- ========== 通用确认框 ========== -->
    <ConfirmModal
      :open="confirm.open"
      :title="confirm.title"
      :message="confirm.message"
      :danger="confirm.danger"
      :busy="confirm.busy"
      @confirm="runConfirm"
      @cancel="confirm.open = false"
    />

    <ToastHost />
  </div>
</template>

<style scoped>
.asset-page {
  padding: 0;
  /* 不能留 margin-top：height:100% 再叠 1px 外边距，会比可用高度多 1px，
     父级 .content 是 overflow:auto，多出 1px 就整个页面出现竖向滚动条 */
  height: 100%;
  display: flex;
  flex-direction: column;
  /* 正常情况不滚（滚动只发生在表格区），极窄/极矮视口下才整体滚动兜底 */
  overflow: auto;
  gap: 16px;
}

/* ===== 视图切换 ===== */
.view-switch {
  display: inline-flex;
  gap: 4px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
  padding: 3px;
  align-self: flex-start;
}
.vs-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 16px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all .15s;
}
.vs-btn:hover { color: var(--text); }
.vs-btn.on {
  background: var(--surface);
  color: var(--primary);
  box-shadow: 0 1px 3px rgba(0, 0, 0, .06);
}

/* ===== 统计卡片 ===== */
.stats-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}
.stats-row.type-stats { grid-template-columns: repeat(3, 1fr); }
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px 16px;
  cursor: pointer;
  transition: all .2s;
}
.stat-card:hover {
  border-color: var(--primary);
  box-shadow: 0 2px 12px rgba(37, 99, 235, .08);
  transform: translateY(-1px);
}
.stat-card.active { border-color: var(--primary); background: var(--primary-soft, rgba(37, 99, 235, .04)); }
.stat-icon-wrap {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.stat-icon-wrap.total   { background: #e0ebff; color: #2563eb; }
.stat-icon-wrap.idle    { background: #dcfce7; color: #16a34a; }
/* 占用改用紫色，与总量(蓝)区分，避免两个图标撞色 */
.stat-icon-wrap.inuse   { background: #ede9fe; color: #7c3aed; }
.stat-icon-wrap.missing { background: #fee2e2; color: #dc2626; }
.stat-body { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.stat-num { font-size: 22px; font-weight: 700; color: var(--text); line-height: 1.2; }
.stat-label { font-size: 12px; color: var(--text-muted); white-space: nowrap; }

/* ===== 工具栏 ===== */
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.search-box { position: relative; display: flex; align-items: center; }
.search-icon { position: absolute; left: 10px; color: var(--text-muted); pointer-events: none; }
.search-inp {
  width: 240px;
  height: 34px;
  padding: 0 12px 0 32px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: border-color .15s, box-shadow .15s;
}
.search-inp:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(37, 99, 235, .08); }
.search-inp::placeholder { color: var(--text-muted); }
.sel {
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  cursor: pointer;
  max-width: 180px;
}
.sel:focus { border-color: var(--primary); }
.toolbar-actions { display: flex; align-items: center; gap: 8px; margin-left: auto; flex-shrink: 0; }
.hint-text { font-size: 12px; color: var(--text-muted); }

/* ===== 表格 ===== */
.tbl-wrap {
  flex: 1;
  /* flex 子项默认 min-height:auto，表格行多时会把整列顶高、把外层撑出滚动条 */
  min-height: 0;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.data-tbl { width: 100%; border-collapse: separate; border-spacing: 0; font-size: 13px; }
.data-tbl thead { position: sticky; top: 0; z-index: 2; }
.data-tbl th {
  background: var(--surface-2);
  color: var(--text-muted);
  font-weight: 600;
  font-size: 11px;
  text-transform: uppercase;
  letter-spacing: .5px;
  text-align: center;
  padding: 12px 14px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.data-tbl td {
  padding: 12px 14px;
  border-bottom: 1px solid var(--border);
  color: var(--text);
  text-align: center;
  vertical-align: middle;
  transition: background .15s;
}
.data-tbl tbody tr:hover { background: var(--surface-2); }
.data-tbl tbody tr.off { opacity: .55; }
.data-tbl tbody tr.row-missing { background: rgba(220, 38, 38, .04); }
.col-id { width: 56px; }
.col-remark { max-width: 200px; }
.col-remark span { display: inline-block; max-width: 190px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.acode {
  font-family: "JetBrains Mono", Consolas, monospace;
  font-size: 12px;
  background: var(--surface-2);
  padding: 2px 7px;
  border-radius: 5px;
  color: var(--text);
}
.type-badge {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 5px;
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 11px;
  font-weight: 500;
}
.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 22px;
  padding: 0 9px;
  border-radius: 11px;
  font-size: 11px;
  font-weight: 600;
}
.status-badge .dot { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.status-badge.st-idle { background: #dcfce7; color: #15803d; }
.status-badge.st-inuse { background: #ede9fe; color: #6d28d9; }
.status-badge.st-missing { background: #fee2e2; color: #b91c1c; }
.pos-code {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-family: "JetBrains Mono", Consolas, monospace;
  font-size: 12px;
  color: var(--text-2);
}
.zone-tag { font-size: 12px; color: var(--text-2); }
.task-code {
  font-family: "JetBrains Mono", Consolas, monospace;
  font-size: 11px;
  padding: 2px 6px;
  background: var(--surface-2);
  border-radius: 4px;
  color: var(--primary);
}
.dim { color: var(--text-muted); font-size: 12px; }
.id-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 24px;
  height: 20px;
  padding: 0 6px;
  border-radius: 5px;
  background: var(--surface-2);
  color: var(--text-muted);
  font-size: 11px;
}
.sort-badge { font-size: 12px; color: var(--text-2); }
.toggle-dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; }
.toggle-dot.on { background: #16a34a; box-shadow: 0 0 0 3px rgba(22, 163, 74, .12); }
.toggle-dot.off { background: #9ca3af; }

.act-row { display: flex; align-items: center; justify-content: center; gap: 4px; }
.ico-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  transition: all .15s;
}
.ico-btn:hover { background: var(--surface-2); color: var(--text); border-color: var(--border); }
.ico-btn.edit:hover { color: var(--primary); }
.ico-btn.del:hover { color: #dc2626; }
.ico-btn.warn:hover { color: #d97706; }
.ico-btn.ok:hover { color: #16a34a; }

/* ===== 分页 ===== */
.pager {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 13px;
  padding-bottom: 4px;
  /* 高度紧张时优先压缩表格，不要把分页器按钮压扁 */
  flex-shrink: 0;
}
.pager-info { font-size: 12px; color: var(--text-muted); margin-right: 2px; }
.pager .page-size { height: 30px; max-width: 100px; padding: 0 8px; font-size: 12px; }
.pager-btn {
  min-width: 32px;
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface);
  color: var(--text-2);
  font-size: 12.5px;
  cursor: pointer;
  transition: all .15s;
}
.pager-btn:hover:not(:disabled) { border-color: var(--primary); color: var(--primary); }
.pager-btn:disabled { opacity: .45; cursor: not-allowed; }
.pager-btn.on {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
  font-weight: 600;
}
.pager-ellipsis { color: var(--text-muted); padding: 0 2px; }
.warn-text { color: #d97706; }

/* ===== 状态提示 ===== */
.center-msg {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 100%;
  gap: 10px;
  padding: 32px 20px;
  color: var(--text-muted);
  font-size: 13px;
}
.empty-state h3 { margin: 4px 0 0; font-size: 15px; color: var(--text); font-weight: 600; }
.empty-state p { margin: 0 0 8px; font-size: 12.5px; }
.empty-icon-wrap {
  width: 76px;
  height: 76px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--surface-2);
  color: var(--text-muted);
}
.spinner {
  width: 22px;
  height: 22px;
  border: 2px solid var(--border);
  border-top-color: var(--primary);
  border-radius: 50%;
  animation: spin .7s linear infinite;
}
.spin { animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ===== 抽屉表单 ===== */
.drawer-title-wrap { display: flex; align-items: center; gap: 8px; font-size: 15px; font-weight: 600; }
.form { display: flex; flex-direction: column; gap: 16px; padding: 4px 2px 8px; }
.form-row { display: flex; gap: 12px; }
.flex-1 { flex: 1; min-width: 0; }
.fld { display: flex; flex-direction: column; gap: 6px; }
.fld > span { font-size: 12px; font-weight: 500; color: var(--text-2); }
.fld > span em { color: #dc2626; font-style: normal; }
.fld-row { flex-direction: row; align-items: center; justify-content: space-between; }
.fld-hint { font-size: 11.5px; color: var(--text-muted); }
.inp {
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: border-color .15s, box-shadow .15s;
  width: 100%;
  box-sizing: border-box;
}
.inp:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(37, 99, 235, .08); }
.inp:disabled { background: var(--surface-2); color: var(--text-muted); cursor: not-allowed; }
.ta { height: auto; padding: 8px 10px; resize: vertical; font-family: inherit; line-height: 1.5; }
.tgl { position: relative; display: inline-flex; width: 38px; height: 21px; flex-shrink: 0; }
.tgl input { opacity: 0; width: 0; height: 0; }
.tgl-knob {
  position: absolute;
  inset: 0;
  background: #d1d5db;
  border-radius: 21px;
  cursor: pointer;
  transition: background .2s;
}
.tgl-knob::before {
  content: "";
  position: absolute;
  width: 15px;
  height: 15px;
  left: 3px;
  top: 3px;
  background: #fff;
  border-radius: 50%;
  transition: transform .2s;
}
.tgl input:checked + .tgl-knob { background: var(--primary); }
.tgl input:checked + .tgl-knob::before { transform: translateX(17px); }
.form-tip {
  padding: 9px 12px;
  background: var(--surface-2);
  border-left: 3px solid var(--primary);
  border-radius: 6px;
  font-size: 12px;
  color: var(--text-2);
  line-height: 1.55;
}
.form-err {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  background: #fef2f2;
  color: #b91c1c;
  border-radius: 6px;
  font-size: 12px;
}
.form-acts { display: flex; justify-content: flex-end; gap: 8px; margin-top: 4px; }
.bind-info {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--surface-2);
  border-radius: 8px;
  font-size: 12px;
  flex-wrap: wrap;
}
.bind-label { color: var(--text-muted); }

/* ===== 暗色主题覆盖：对齐库区类型页（ZoneTypeManage）的配色风格 ===== */
[data-theme="dark"] .stat-icon-wrap.total   { background: #1e293b; color: #60a5fa; }
[data-theme="dark"] .stat-icon-wrap.idle    { background: #052e16; color: #4ade80; }
[data-theme="dark"] .stat-icon-wrap.inuse   { background: #2e1065; color: #a78bfa; }
[data-theme="dark"] .stat-icon-wrap.missing { background: #450a0a; color: #f87171; }

[data-theme="dark"] .status-badge.st-idle    { background: rgba(74, 222, 128, .16); color: #6ee7b7; }
[data-theme="dark"] .status-badge.st-inuse   { background: rgba(167, 139, 250, .16); color: #c4b5fd; }
[data-theme="dark"] .status-badge.st-missing { background: rgba(248, 113, 113, .16); color: #fca5a5; }

[data-theme="dark"] .data-tbl tbody tr.row-missing { background: rgba(248, 113, 113, .07); }
[data-theme="dark"] .toggle-dot.on  { box-shadow: 0 0 0 3px rgba(74, 222, 128, .18); }
[data-theme="dark"] .toggle-dot.off { background: #475569; }

[data-theme="dark"] .ico-btn.del:hover  { color: #f87171; }
[data-theme="dark"] .ico-btn.warn:hover { color: #fbbf24; }
[data-theme="dark"] .ico-btn.ok:hover   { color: #4ade80; }
[data-theme="dark"] .warn-text { color: #fbbf24; }
[data-theme="dark"] .fld > span em { color: #f87171; }

[data-theme="dark"] .form-err {
  background: rgba(248, 113, 113, .10);
  color: #f87171;
}
[data-theme="dark"] .tgl-knob { background: #374151; }
</style>



