<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  Plus,
  Edit,
  Trash2,
  Route,
  Search,
  RotateCcw,
  RefreshCw,
  CheckCircle2,
  XCircle,
} from "lucide-vue-next";
import {
  listDirections,
  saveDirection,
  deleteDirection,
  toggleDirection,
} from "@/api/directions";
import type { Direction } from "@/api/directions";
import { toast } from "@/composables/useToast";
import ConfirmModal from "@/components/ConfirmModal.vue";
import Drawer from "@/components/Drawer.vue";
import EmptyState from "@/components/EmptyState.vue";

const list = ref<Direction[]>([]);
const loading = ref(false);
const search = ref("");

const drawerOpen = ref(false);
const isNew = ref(false);
const form = ref<Partial<Direction>>({});
const saving = ref(false);
const saveError = ref("");

const confirmOpen = ref(false);
const deleting = ref(false);
const deleteTarget = ref<Direction | null>(null);

const builtIn = new Set(["INBOUND", "OUTBOUND", "REPLENISH", "MOVE"]);

const stats = computed(() => ({
  total: list.value.length,
  enabled: list.value.filter((d) => d.enabled !== false).length,
  api: list.value.filter((d) => d.apiCreatable).length,
  manual: list.value.filter((d) => d.userCreatable).length,
}));

const filtered = computed(() => {
  const q = search.value.trim().toLowerCase();
  if (!q) return list.value;
  return list.value.filter((d) =>
    d.code.toLowerCase().includes(q) || (d.displayName || "").toLowerCase().includes(q));
});

const hasFilter = computed(() => !!search.value.trim());

async function fetchList() {
  loading.value = true;
  try {
    const res = await listDirections();
    if (res.success) {
      list.value = (res.data || []).map((d) => ({
        ...d,
        aisleSource: d.aisleSource || "NONE",
        resolveOrder: d.resolveOrder ?? 100,
        enabled: d.enabled !== false,
      }));
    } else {
      toast("error", res.message || "加载方向字典失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "加载方向字典失败");
  } finally {
    loading.value = false;
  }
}

function openNew() {
  isNew.value = true;
  saveError.value = "";
  form.value = {
    code: "", displayName: "", description: "",
    userCreatable: true, apiCreatable: true, autoResolvable: false,
    requiresTargetCode: true, supportsAutoTarget: false,
    aisleSource: "TO", supportsDirectAisle: false,
    resolveOrder: 100, enabled: true,
  };
  drawerOpen.value = true;
}

function openEdit(d: Direction) {
  isNew.value = false;
  saveError.value = "";
  form.value = { ...d };
  drawerOpen.value = true;
}

function closeDrawer() {
  drawerOpen.value = false;
}

async function handleSave() {
  saveError.value = "";
  if (!form.value.code || !/^[A-Za-z0-9_]{2,32}$/.test(form.value.code)) {
    saveError.value = "方向编码需为 2~32 位字母/数字/下划线";
    return;
  }
  if (!form.value.displayName?.trim()) {
    saveError.value = "请填写方向名称";
    return;
  }
  saving.value = true;
  try {
    const res = await saveDirection({ ...form.value, code: form.value.code.toUpperCase() });
    if (!res.success) {
      saveError.value = res.message || "保存失败";
      return;
    }
    toast("success", isNew.value ? "方向已新增" : "方向已保存");
    closeDrawer();
    await fetchList();
  } catch (e: any) {
    saveError.value = e?.message || "请求失败";
  } finally {
    saving.value = false;
  }
}

async function handleToggle(d: Direction) {
  const res = await toggleDirection(d.id!, !d.enabled);
  if (!res.success) return toast("error", res.message || "操作失败");
  await fetchList();
}

/** 两个开关语义互斥：自动分配目标位 ⇒ 不再强制提供 toCode */
function onRequireTargetChange() {
  if (form.value.requiresTargetCode) form.value.supportsAutoTarget = false;
}
function onAutoTargetChange() {
  if (form.value.supportsAutoTarget) form.value.requiresTargetCode = false;
}

function confirmDelete(d: Direction) {
  deleteTarget.value = d;
  confirmOpen.value = true;
}

async function handleDelete() {
  if (!deleteTarget.value?.id) return;
  deleting.value = true;
  try {
    const res = await deleteDirection(deleteTarget.value.id);
    if (!res.success) return toast("error", res.message || "删除失败");
    toast("success", "方向已删除");
    confirmOpen.value = false;
    deleteTarget.value = null;
    await fetchList();
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  } finally {
    deleting.value = false;
  }
}

onMounted(fetchList);
</script>

<template>
  <div class="dir-page">
    <div class="head card">
      <div class="stats">
        <div class="stat plain"><span class="num">{{ stats.total }}</span><span class="lbl">方向总数</span></div>
        <div class="stat plain"><span class="num">{{ stats.enabled }}</span><span class="lbl">已启用</span></div>
        <div class="stat plain"><span class="num">{{ stats.api }}</span><span class="lbl">开放 API 建单</span></div>
        <div class="stat plain"><span class="num">{{ stats.manual }}</span><span class="lbl">允许手工建单</span></div>
      </div>
      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input v-model="search" class="input" placeholder="搜索方向编码或名称" />
        </div>
        <button v-if="hasFilter" class="btn btn-ghost" @click="search = ''">
          <RotateCcw :size="14" /> 重置
        </button>
        <button class="btn btn-ghost refresh-btn" :disabled="loading" title="立即刷新" @click="fetchList">
          <RefreshCw :size="14" :class="{ spin: loading }" /> 刷新
        </button>
        <button class="btn btn-primary" @click="openNew"><Plus :size="14" /> 新建方向</button>
      </div>
    </div>

    <div class="tbl-wrap">
      <div v-if="loading" class="center-msg">
        <div class="spinner" />
        <p>加载中...</p>
      </div>
      <EmptyState v-else-if="!filtered.length && !search" title="暂无任务方向" />
      <EmptyState v-else-if="!filtered.length" title="未找到匹配的方向">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>
      <table v-else class="data-tbl">
        <thead>
          <tr>
            <th class="col-id">ID</th>
            <th class="col-code">方向编码</th>
            <th class="col-name">名称</th>
            <th class="col-flags">建单权限</th>
            <th class="col-detect">判定</th>
            <th class="col-aisle">巷道来源</th>
            <th class="col-sort">排序</th>
            <th class="col-on">状态</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in filtered" :key="d.id || d.code" :class="{ off: !d.enabled }">
            <td class="col-id"><span class="id-text">{{ d.id }}</span></td>
            <td class="col-code">
              <code class="dcode">{{ d.code }}</code>
              <span v-if="builtIn.has(d.code)" class="badge badge-primary">内置</span>
            </td>
            <td class="col-name"><span class="dir-name">{{ d.displayName }}</span></td>
            <td class="col-flags">
              <div class="flag-wrap">
                <span class="badge" :class="d.userCreatable ? 'badge-success' : 'badge-muted'">手工 {{ d.userCreatable ? '开' : '关' }}</span>
                <span class="badge" :class="d.apiCreatable ? 'badge-success' : 'badge-muted'">API {{ d.apiCreatable ? '开' : '关' }}</span>
              </div>
            </td>
            <td class="col-detect">
              <span class="badge" :class="d.autoResolvable ? 'badge-info' : 'badge-muted'">
                {{ d.autoResolvable ? '自动判定' : '手动指定' }}
              </span>
            </td>
            <td class="col-aisle"><span class="sort-badge">{{ d.aisleSource }}</span></td>
            <td class="col-sort"><span class="sort-badge">{{ d.resolveOrder }}</span></td>
            <td class="col-on">
              <button class="on-badge" :class="d.enabled ? 'on' : 'off'" title="点击切换启停" @click="handleToggle(d)">
                {{ d.enabled ? '启用' : '禁用' }}
              </button>
            </td>
            <td class="col-act">
              <div class="act-row">
                <button class="ico-btn edit" title="编辑" @click="openEdit(d)"><Edit :size="14" /></button>
                <button v-if="!builtIn.has(d.code)" class="ico-btn del" title="删除" @click="confirmDelete(d)">
                  <Trash2 :size="14" />
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Drawer v-model:open="drawerOpen" width="520">
      <template #title>
        <div class="drawer-title-wrap">
          <Route :size="18" />
          <span>{{ isNew ? '新建任务方向' : `编辑任务方向 · ${form.code}` }}</span>
        </div>
      </template>
      <div class="form">
        <div class="form-section">
          <span class="section-label">基础信息</span>
          <div class="form-row">
            <label class="fld flex-1">
              <span>方向编码 <em>*</em></span>
              <input v-model="form.code" class="inp" :disabled="!isNew" placeholder="如 RETURN" />
            </label>
            <label class="fld flex-1">
              <span>方向名称 <em>*</em></span>
              <input v-model="form.displayName" class="inp" placeholder="如 退货回库" />
            </label>
          </div>
          <label class="fld">
            <span>说明</span>
            <input v-model="form.description" class="inp" placeholder="用于说明该方向的业务语义" />
          </label>
          <div class="form-row">
            <label class="fld flex-1">
              <span>自动判定优先级</span>
              <input v-model.number="form.resolveOrder" class="inp" type="number" placeholder="100" />
            </label>
            <label class="fld fld-row flex-1">
              <span>启用</span>
              <label class="tgl">
                <input v-model="form.enabled" type="checkbox" />
                <span class="tgl-knob" />
              </label>
            </label>
          </div>
        </div>

        <div class="form-section">
          <span class="section-label">建单权限与判定</span>
          <div class="chk-group">
            <label class="chk-card" :class="{ checked: form.userCreatable }">
              <input v-model="form.userCreatable" type="checkbox" />
              <span>允许页面手工建单</span>
            </label>
            <label class="chk-card" :class="{ checked: form.apiCreatable }">
              <input v-model="form.apiCreatable" type="checkbox" />
              <span>允许开放 API 建单</span>
            </label>
            <label class="chk-card" :class="{ checked: form.autoResolvable }">
              <input v-model="form.autoResolvable" type="checkbox" />
              <span>参与流向自动判定</span>
            </label>
          </div>
        </div>

        <div class="form-section">
          <span class="section-label">目标位与编排</span>
          <div class="chk-group">
            <label class="chk-card" :class="{ checked: form.requiresTargetCode }">
              <input v-model="form.requiresTargetCode" type="checkbox" @change="onRequireTargetChange" />
              <span>必须提供目标位</span>
            </label>
            <label class="chk-card" :class="{ checked: form.supportsAutoTarget }">
              <input v-model="form.supportsAutoTarget" type="checkbox" @change="onAutoTargetChange" />
              <span>支持自动分配目标位</span>
            </label>
            <label class="chk-card" :class="{ checked: form.supportsDirectAisle }">
              <input v-model="form.supportsDirectAisle" type="checkbox" />
              <span>支持直运巷道优化</span>
            </label>
          </div>
          <label class="fld">
            <span>蓄单池巷道来源</span>
            <div class="radio-group">
              <label v-for="s in ['TO', 'FROM', 'NONE']" :key="s" class="radio-card" :class="{ selected: form.aisleSource === s }">
                <input v-model="form.aisleSource" type="radio" :value="s" />
                <span>{{ s === 'TO' ? '目标位 TO' : s === 'FROM' ? '起点 FROM' : '不入池 NONE' }}</span>
              </label>
            </div>
          </label>
        </div>

        <div v-if="saveError" class="form-err"><XCircle :size="14" /> {{ saveError }}</div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="closeDrawer">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="handleSave">
          <CheckCircle2 v-if="!saving" :size="15" />
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Drawer>

    <ConfirmModal
      :open="confirmOpen"
      title="删除任务方向"
      :message="`确定要删除「${deleteTarget?.displayName || deleteTarget?.code || ''}」吗？已配置该方向的场景需要手动清理。`"
      danger
      :busy="deleting"
      @confirm="handleDelete"
      @cancel="confirmOpen = false"
    />
  </div>
</template>

<style scoped>
.dir-page { padding: 1px 0 0; height: 100%; display: flex; flex-direction: column; overflow: auto; gap: 14px; }
.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; }
.stat { display: flex; flex-direction: column; gap: 2px; min-width: 108px; padding: 8px 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); }
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); font-variant-numeric: tabular-nums; color: var(--text); line-height: 1.15; }
.stat .lbl { font-size: 12px; color: var(--text-2); white-space: nowrap; }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.search { position: relative; display: flex; align-items: center; }
.search svg { position: absolute; left: 10px; color: var(--text-muted); pointer-events: none; }
.search .input { padding-left: 32px; width: 240px; }
.refresh-btn { display: inline-flex; align-items: center; gap: 6px; height: 34px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--text-2); font-size: 13px; font-weight: 500; cursor: pointer; transition: all .15s; font-family: inherit; }
.refresh-btn:hover:not(:disabled) { color: var(--primary); border-color: var(--primary); background: var(--primary-soft); }
.refresh-btn:disabled { opacity: .5; cursor: not-allowed; }
.spin { animation: dir-spin .8s linear infinite; }
@keyframes dir-spin { to { transform: rotate(360deg); } }
.tbl-wrap { flex: 1; overflow: auto; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); }
.tbl-wrap:has(.center-msg), .tbl-wrap:has(.empty-state) { display: flex; flex-direction: column; }
.tbl-wrap > .empty-state { flex: 1; }
.data-tbl { width: 100%; min-width: 1000px; border-collapse: separate; border-spacing: 0; font-size: 13px; }
.data-tbl thead { position: sticky; top: 0; z-index: 2; }
.data-tbl th { background: var(--surface-2); color: var(--text-muted); font-weight: 600; font-size: 11px; text-transform: uppercase; letter-spacing: 0.5px; text-align: center; padding: 12px 14px; border-bottom: 1px solid var(--border); white-space: nowrap; }
.data-tbl td { padding: 12px 14px; border-bottom: 1px solid var(--border); color: var(--text); text-align: center; vertical-align: middle; transition: background .15s; }
.data-tbl tbody tr:hover { background: var(--surface-2); }
.data-tbl tbody tr.off { opacity: .55; }
.data-tbl tbody tr.off:hover { opacity: .72; }
.col-id { width: 6%; min-width: 60px; }
.col-code { width: 17%; min-width: 140px; }
.col-name { width: 14%; min-width: 110px; }
.col-flags { width: 18%; min-width: 170px; }
.col-detect { width: 11%; min-width: 100px; }
.col-aisle { width: 9%; min-width: 80px; }
.col-sort { width: 7%; min-width: 60px; }
.col-on { width: 9%; min-width: 80px; }
.col-act { width: 9%; min-width: 88px; }
.id-text, .sort-badge { font-family: var(--mono); font-size: 12px; font-variant-numeric: tabular-nums; color: var(--text-2); }
.dcode { display: inline-flex; font-family: var(--mono); font-size: 11.5px; line-height: 1.7; background: var(--primary-soft); padding: 1px 7px; border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent); border-radius: var(--radius-sm); color: var(--primary-600); font-weight: 500; margin-right: 6px; }
.dir-name { font-weight: 500; }
.flag-wrap { display: flex; justify-content: center; gap: 5px; flex-wrap: wrap; }
.on-badge { display: inline-flex; padding: 1px 7px; border: 1px solid transparent; border-radius: var(--radius-sm); font-size: 11.5px; font-weight: 500; line-height: 1.7; cursor: pointer; font-family: inherit; }
.on-badge.on { background: color-mix(in srgb, var(--success) 12%, transparent); border-color: color-mix(in srgb, var(--success) 30%, transparent); color: var(--success); }
.on-badge.off { background: color-mix(in srgb, var(--text-muted) 10%, transparent); border-color: color-mix(in srgb, var(--text-muted) 26%, transparent); color: var(--text-muted); }
.act-row { display: flex; gap: 6px; justify-content: center; }
.ico-btn { width: 30px; height: 30px; display: flex; align-items: center; justify-content: center; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--text-2); cursor: pointer; transition: all .15s; }
.ico-btn.edit:hover { color: var(--primary); border-color: var(--primary); background: var(--primary-soft); }
.ico-btn.del:hover { color: #ef4444; border-color: #ef4444; background: #fef2f2; }
.center-msg { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; padding: 40px 20px; color: var(--text-muted); }
.spinner { width: 28px; height: 28px; border: 3px solid var(--border); border-top-color: var(--primary); border-radius: 50%; animation: spin .6s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
.drawer-title-wrap { display: flex; align-items: center; gap: 8px; color: var(--primary); }
.form { display: flex; flex-direction: column; gap: 14px; }
.form-section { display: flex; flex-direction: column; gap: 10px; padding: 14px; background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius-sm); }
.section-label { font-size: 12px; font-weight: 600; color: var(--text-muted); text-transform: uppercase; letter-spacing: 0.5px; }
.form-row { display: flex; gap: 14px; }
.flex-1 { flex: 1; min-width: 0; }
.fld { display: flex; flex-direction: column; gap: 5px; }
.fld > span { font-size: 13px; font-weight: 600; color: var(--text); }
.fld > span em { color: #ef4444; font-style: normal; margin-left: 2px; }
.fld-row { flex-direction: row; align-items: center; justify-content: space-between; transform: translateY(12px); }
.inp { height: 36px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--text); font-size: 13px; outline: none; transition: border-color .15s, box-shadow .15s; font-family: inherit; }
.inp:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.08); }
.inp::placeholder { color: var(--text-muted); }
.inp:disabled { opacity: .6; cursor: not-allowed; }
.chk-group { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.chk-card { display: flex; align-items: center; justify-content: center; min-height: 36px; padding: 6px 8px; border: 1.5px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); cursor: pointer; transition: all .15s; text-align: center; }
.chk-card input { display: none; }
.chk-card span { font-size: 12.5px; font-weight: 500; color: var(--text-2); transition: color .15s; }
.chk-card:hover { border-color: color-mix(in srgb, var(--primary) 45%, transparent); }
.chk-card.checked { border-color: var(--primary); background: var(--primary-soft); }
.chk-card.checked span { color: var(--primary); }
.radio-group { display: flex; gap: 8px; }
.radio-card { flex: 1; display: flex; align-items: center; justify-content: center; height: 38px; border: 1.5px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--text-2); font-size: 12.5px; font-weight: 500; cursor: pointer; transition: all .15s; }
.radio-card input { display: none; }
.radio-card:hover { border-color: color-mix(in srgb, var(--primary) 45%, transparent); }
.radio-card.selected { border-color: var(--primary); background: var(--primary-soft); color: var(--primary); }
.tgl { position: relative; display: inline-block; width: 44px; height: 24px; cursor: pointer; }
.tgl input { display: none; }
.tgl-knob { position: absolute; inset: 0; border-radius: 14px; background: #d1d5db; transition: background .2s; }
.tgl-knob::after { content: ""; position: absolute; top: 2px; left: 2px; width: 20px; height: 20px; border-radius: 50%; background: #fff; box-shadow: 0 1px 3px rgba(0,0,0,.15); transition: transform .2s; }
.tgl input:checked + .tgl-knob { background: var(--primary); }
.tgl input:checked + .tgl-knob::after { transform: translateX(20px); }
.form-err { display: flex; align-items: center; gap: 6px; padding: 8px 10px; border: 1px solid color-mix(in srgb, #ef4444 25%, transparent); border-radius: var(--radius-sm); background: color-mix(in srgb, #ef4444 8%, transparent); color: #ef4444; font-size: 12px; }
[data-theme="dark"] .ico-btn.del:hover { color: #f87171; border-color: #f87171; background: rgba(248,113,113,0.12); }
[data-theme="dark"] .form-err { color: #f87171; }
[data-theme="dark"] .tgl-knob { background: #374151; }
[data-theme="dark"] .tgl-knob::after { background: #94a3b8; }
[data-theme="dark"] .tgl input:checked + .tgl-knob { background: var(--primary); }
</style>
