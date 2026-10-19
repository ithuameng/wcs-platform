<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import { Plus, RefreshCw, Edit, Trash2, PackageSearch, Search, Layers, ArrowUpDown, CheckCircle2, XCircle } from "lucide-vue-next";
import ConfirmModal from "@/components/ConfirmModal.vue";
import Drawer from "@/components/Drawer.vue";
import {
  getZoneTypes,
  getZoneTypesFromDb,
  saveZoneType,
  deleteZoneType,
  reloadZoneTypes,
} from "@/api/ops";
import {
  POSITION_STATE_OPTIONS,
  ZONE_CATEGORY_OPTIONS,
  POSITION_STATE_TEXT,
} from "@/types";
import type { ZoneTypeRecord } from "@/types";

const list = ref<ZoneTypeRecord[]>([]);
const loading = ref(false);
const search = ref("");
const categoryFilter = ref("");

// 统计
const stats = computed(() => {
  const total = list.value.length;
  const buf = list.value.filter((z) => z.zoneCategory === "BUFFER").length;
  const dock = list.value.filter((z) => z.zoneCategory === "DOCK").length;
  const sto = list.value.filter((z) => z.zoneCategory === "STORAGE").length;
  const on = list.value.filter((z) => z.enabled !== false).length;
  const off = total - on;
  return { total, buf, dock, sto, on, off };
});

const categoryIcon = (cat: string) => ({
  BUFFER: Layers,
  DOCK: ArrowUpDown,
  STORAGE: PackageSearch,
}[cat] || Layers);

// 过滤
const filtered = computed(() => {
  let arr = list.value;
  const s = search.value.toLowerCase();
  if (s) arr = arr.filter((z) => z.zoneCode.toLowerCase().includes(s) || z.zoneName.toLowerCase().includes(s));
  if (categoryFilter.value) arr = arr.filter((z) => z.zoneCategory === categoryFilter.value);
  return arr;
});

async function fetchList() {
  loading.value = true;
  try {
    try {
      const res = await getZoneTypesFromDb();
      if (res.success) { list.value = res.data || []; return; }
    } catch { /* fallback */ }
    try {
      const res = await getZoneTypes();
      if (res.success) list.value = res.data || [];
    } catch { list.value = []; }
  } finally {
    loading.value = false;
  }
}

// ===== 编辑 Drawer =====
const drawerOpen = ref(false);
const edit = ref<Partial<ZoneTypeRecord>>({});
const isNew = ref(false);
const saving = ref(false);
const saveError = ref("");

function openNew() {
  isNew.value = true;
  edit.value = { zoneCode: "", zoneName: "", zoneCategory: "BUFFER", allowedStates: "FREE,HAS_RACK_GOODS,LOCKED", sortOrder: 0, enabled: true };
  saveError.value = "";
  drawerOpen.value = true;
}

function openEdit(z: ZoneTypeRecord) {
  isNew.value = false;
  edit.value = { ...z };
  saveError.value = "";
  drawerOpen.value = true;
}

function closeDrawer() {
  drawerOpen.value = false;
}

function toggleState(st: string, checked: boolean) {
  let arr = (edit.value.allowedStates || "").split(",").filter(Boolean);
  if (checked) arr.push(st);
  else arr = arr.filter((s) => s !== st);
  edit.value.allowedStates = arr.join(",");
}

async function handleSave() {
  saveError.value = "";
  if (!edit.value.zoneCode?.trim()) { saveError.value = "区域编码不能为空"; return; }
  if (!edit.value.zoneName?.trim()) { saveError.value = "区域名称不能为空"; return; }
  if (!edit.value.zoneCategory?.trim()) { saveError.value = "区域大类不能为空"; return; }
  saving.value = true;
  try {
    const res = await saveZoneType(edit.value as ZoneTypeRecord);
    if (res.success) { closeDrawer(); await fetchList(); }
    else { saveError.value = res.message || "保存失败"; }
  } catch (e: any) { saveError.value = e?.message || "请求失败"; }
  finally { saving.value = false; }
}

// ===== 删除 =====
const delTarget = ref<ZoneTypeRecord | null>(null);
const confirmOpen = ref(false);
const deleting = ref(false);

function confirmDelete(z: ZoneTypeRecord) { delTarget.value = z; confirmOpen.value = true; }

async function handleDelete() {
  if (!delTarget.value?.id) return;
  deleting.value = true;
  try { await deleteZoneType(delTarget.value.id); confirmOpen.value = false; delTarget.value = null; await fetchList(); }
  catch { /* ignore */ }
  finally { deleting.value = false; }
}

// 重载
const reloading = ref(false);
const reloadMsg = ref("");
async function handleReload() {
  reloading.value = true; reloadMsg.value = "";
  try {
    const res = await reloadZoneTypes();
    reloadMsg.value = res.message || "已重新加载";
    setTimeout(() => (reloadMsg.value = ""), 3000);
    await fetchList();
  } catch (e: any) { reloadMsg.value = e?.message || "加载失败"; }
  finally { reloading.value = false; }
}

function tagStates(states?: string): string[] { return states ? states.split(",").filter(Boolean) : []; }
function stTagClass(st: string) {
  return { FREE: "st-free", HAS_RACK: "st-rack", HAS_RACK_GOODS: "st-goods", LOCKED: "st-locked" }[st] || "";
}
function catLabel(c: string) {
  return { BUFFER: "缓存区", DOCK: "接驳位", STORAGE: "存储区" }[c] || c;
}

onMounted(fetchList);
</script>

<template>
  <div class="zt-page">
    <!-- ========== 页面标题 ========== -->
    <div class="page-header">
      <div class="header-left">
        <h2 class="page-title">
          <Layers :size="22" class="title-icon" />
          库区类型管理
        </h2>
        <span class="page-subtitle">管理库位的区域分类与状态约束</span>
      </div>
      <div class="header-right">
        <button class="btn btn-ghost" @click="handleReload" :disabled="reloading">
          <RefreshCw :size="14" :class="{ spin: reloading }" />
          <span>刷新缓存</span>
        </button>
        <button class="btn btn-primary" @click="openNew">
          <Plus :size="16" />
          <span>新建区域</span>
        </button>
      </div>
    </div>

    <div v-if="reloadMsg" class="reload-toast">
      <CheckCircle2 :size="14" />
      {{ reloadMsg }}
    </div>

    <!-- ========== 统计卡片 ========== -->
    <div class="stats-row">
      <div class="stat-card">
        <div class="stat-icon-wrap total">
          <Layers :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.total }}</span>
          <span class="stat-label">区域总数</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon-wrap buffer">
          <Layers :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.buf }}</span>
          <span class="stat-label">缓存区</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon-wrap dock">
          <ArrowUpDown :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.dock }}</span>
          <span class="stat-label">接驳位</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon-wrap storage">
          <PackageSearch :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.sto }}</span>
          <span class="stat-label">存储区</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon-wrap enabled">
          <CheckCircle2 :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.on }}</span>
          <span class="stat-label">已启用</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon-wrap disabled">
          <XCircle :size="18" />
        </div>
        <div class="stat-body">
          <span class="stat-num">{{ stats.off }}</span>
          <span class="stat-label">已禁用</span>
        </div>
      </div>
    </div>

    <!-- ========== 工具栏 ========== -->
    <div class="toolbar">
      <div class="search-box">
        <Search :size="15" class="search-icon" />
        <input v-model="search" class="search-inp" placeholder="搜索区域编码或名称..." />
      </div>
      <div class="filter-chips">
        <button class="chip" :class="{ on: !categoryFilter }" @click="categoryFilter = ''">全部</button>
        <button class="chip chip-buf" :class="{ on: categoryFilter === 'BUFFER' }" @click="categoryFilter = categoryFilter === 'BUFFER' ? '' : 'BUFFER'">缓存区</button>
        <button class="chip chip-dock" :class="{ on: categoryFilter === 'DOCK' }" @click="categoryFilter = categoryFilter === 'DOCK' ? '' : 'DOCK'">接驳位</button>
        <button class="chip chip-sto" :class="{ on: categoryFilter === 'STORAGE' }" @click="categoryFilter = categoryFilter === 'STORAGE' ? '' : 'STORAGE'">存储区</button>
      </div>
    </div>

    <!-- ========== 表格 ========== -->
    <div class="tbl-wrap">
      <!-- 加载状态 -->
      <div v-if="loading" class="center-msg">
        <div class="spinner" />
        <p>加载中...</p>
      </div>

      <!-- 空状态 -->
      <div v-else-if="!filtered.length && !search && !categoryFilter" class="center-msg empty-state">
        <div class="empty-icon-wrap">
          <Layers :size="48" />
        </div>
        <h3>暂无区域类型</h3>
        <p>创建第一个库区类型，定义区域编码与允许的库位状态</p>
        <button class="btn btn-primary" @click="openNew">
          <Plus :size="16" /> 新建第一个区域
        </button>
      </div>

      <!-- 搜索无结果 -->
      <div v-else-if="!filtered.length" class="center-msg">
        <Search :size="40" />
        <p>未找到匹配的区域类型</p>
        <button class="btn btn-ghost" @click="search = ''; categoryFilter = ''">清除筛选</button>
      </div>

      <!-- 数据表格 -->
      <table v-else class="data-tbl">
        <thead>
          <tr>
            <th class="col-id">ID</th>
            <th class="col-code">区域编码</th>
            <th class="col-name">名称</th>
            <th class="col-cat">大类</th>
            <th class="col-states">允许状态</th>
            <th class="col-sort">排序</th>
            <th class="col-on">启用</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="z in filtered" :key="z.id" :class="{ off: z.enabled === false }">
            <td class="col-id">
              <span class="id-badge">{{ z.id }}</span>
            </td>
            <td class="col-code">
              <code class="zcode">{{ z.zoneCode }}</code>
            </td>
            <td class="col-name">
              <span class="zone-name">{{ z.zoneName }}</span>
            </td>
            <td class="col-cat">
              <span class="cat-badge" :class="'cat-' + (z.zoneCategory || '').toLowerCase()">
                <component :is="categoryIcon(z.zoneCategory)" :size="12" />
                {{ catLabel(z.zoneCategory) }}
              </span>
            </td>
            <td class="col-states">
              <div class="st-wrap">
                <span v-for="st in tagStates(z.allowedStates)" :key="st" class="st-tag" :class="stTagClass(st)">
                  {{ POSITION_STATE_TEXT[st as keyof typeof POSITION_STATE_TEXT] || st }}
                </span>
                <span v-if="!tagStates(z.allowedStates).length" class="dim">—</span>
              </div>
            </td>
            <td class="col-sort">
              <span class="sort-badge">{{ z.sortOrder ?? 0 }}</span>
            </td>
            <td class="col-on">
              <span class="toggle-dot" :class="z.enabled !== false ? 'on' : 'off'" />
            </td>
            <td class="col-act">
              <div class="act-row">
                <button class="ico-btn edit" title="编辑" @click="openEdit(z)">
                  <Edit :size="14" />
                </button>
                <button class="ico-btn del" title="删除" @click="confirmDelete(z)">
                  <Trash2 :size="14" />
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- ========== 编辑抽屉 ========== -->
    <Drawer v-model:open="drawerOpen" width="480">
      <template #title>
        <div class="drawer-title-wrap">
          <Layers :size="20" />
          <span>{{ isNew ? "新建区域类型" : "编辑区域类型" }}</span>
        </div>
      </template>
      <div class="form">
        <!-- 编码 & 名称 -->
        <div class="form-row">
          <label class="fld flex-1">
            <span>区域编码 <em>*</em></span>
            <input v-model="edit.zoneCode" class="inp" placeholder="如 LINE_SIDE_BUFFER" />
          </label>
          <label class="fld flex-1">
            <span>区域名称 <em>*</em></span>
            <input v-model="edit.zoneName" class="inp" placeholder="如 线边缓存区" />
          </label>
        </div>

        <!-- 大类 -->
        <label class="fld">
          <span>区域大类 <em>*</em></span>
          <div class="radio-group">
            <label v-for="c in ZONE_CATEGORY_OPTIONS" :key="c" class="radio-card" :class="{ selected: edit.zoneCategory === c }">
              <input type="radio" :value="c" v-model="edit.zoneCategory" />
              <component :is="categoryIcon(c)" :size="16" />
              <span>{{ catLabel(c) }}</span>
            </label>
          </div>
        </label>

        <!-- 允许状态 -->
        <div class="form-section">
          <span class="section-label">允许状态</span>
          <div class="chk-group">
            <label v-for="st in POSITION_STATE_OPTIONS" :key="st" class="chk-card" :class="{ checked: (edit.allowedStates || '').split(',').includes(st), [stTagClass(st)]: (edit.allowedStates || '').split(',').includes(st) }">
              <input type="checkbox" :value="st" :checked="(edit.allowedStates || '').split(',').includes(st)" @change="(e: Event) => toggleState(st, (e.target as HTMLInputElement).checked)" />
              <span class="chk-card-label">{{ POSITION_STATE_TEXT[st] }}</span>
            </label>
          </div>
        </div>

        <!-- 排序 & 启用 -->
        <div class="form-row">
          <label class="fld flex-1">
            <span>排序权重</span>
            <input v-model.number="edit.sortOrder" class="inp" type="number" placeholder="0" />
          </label>
          <label class="fld fld-row flex-1">
            <span>启用</span>
            <label class="tgl">
              <input type="checkbox" v-model="edit.enabled" />
              <span class="tgl-knob" />
            </label>
          </label>
        </div>

        <!-- 错误 & 操作 -->
        <div v-if="saveError" class="form-err">
          <XCircle :size="14" />
          {{ saveError }}
        </div>
        <div class="form-acts">
          <button class="btn btn-ghost" @click="closeDrawer">取消</button>
          <button class="btn btn-primary" @click="handleSave" :disabled="saving">
            <CheckCircle2 v-if="!saving" :size="16" />
            {{ saving ? "保存中..." : "保存" }}
          </button>
        </div>
      </div>
    </Drawer>

    <!-- 删除确认 -->
    <ConfirmModal
      :open="confirmOpen"
      title="确认删除"
      :message="`确定要删除「${delTarget?.zoneName ?? ''}」吗？此操作不可撤销。`"
      danger
      :busy="deleting"
      @confirm="handleDelete"
      @cancel="confirmOpen = false"
    />
  </div>
</template>

<style scoped>
/* ==================== 页面容器 ==================== */
/* 外边距统一由 App.vue 的 .content（18px 22px）提供，
   这里只补一点垂直留白，与 AisleDockConfig / StrategyPlugin 保持一致 */
.zt-page {
  padding: 16px 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: auto;
  gap: 16px;
}

/* ==================== 页面标题 ==================== */
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 4px;
}
.header-left { display: flex; flex-direction: column; gap: 4px; }
.page-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text);
  margin: 0;
  letter-spacing: -0.3px;
}
.title-icon { color: var(--primary); }
.page-subtitle { font-size: 13px; color: var(--text-muted); }
.header-right { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }

.reload-toast {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  background: var(--success-soft);
  color: var(--success);
  border-radius: var(--radius-sm);
  font-size: 12px;
  font-weight: 500;
  align-self: flex-start;
  animation: toastIn .3s ease;
}
@keyframes toastIn { from { opacity: 0; transform: translateY(-6px); } to { opacity: 1; transform: translateY(0); } }

/* ==================== 统计卡片 ==================== */
.stats-row {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 12px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px 16px;
  transition: all .2s;
  cursor: default;
}
.stat-card:hover {
  border-color: var(--primary);
  box-shadow: 0 2px 12px rgba(37, 99, 235, 0.08);
  transform: translateY(-1px);
}
.stat-icon-wrap {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.stat-icon-wrap.total    { background: #e0ebff; color: #2563eb; }
.stat-icon-wrap.buffer   { background: #fef3c7; color: #d97706; }
.stat-icon-wrap.dock     { background: #dbeafe; color: #1d4ed8; }
.stat-icon-wrap.storage  { background: #d1fae5; color: #15803d; }
.stat-icon-wrap.enabled  { background: #dcfce7; color: #16a34a; }
.stat-icon-wrap.disabled { background: #f3f4f6; color: #9ca3af; }
.stat-body { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.stat-num { font-size: 22px; font-weight: 700; color: var(--text); line-height: 1.2; }
.stat-label { font-size: 12px; color: var(--text-muted); white-space: nowrap; }

/* ==================== 工具栏 ==================== */
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.search-box {
  position: relative;
  display: flex;
  align-items: center;
}
.search-icon {
  position: absolute;
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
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
.search-inp:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.08);
}
.search-inp::placeholder { color: var(--text-muted); }

.filter-chips {
  display: flex;
  gap: 4px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
  padding: 3px;
}
.chip {
  height: 28px;
  padding: 0 14px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all .15s;
}
.chip:hover { color: var(--text); background: var(--surface); }
.chip.on {
  background: var(--surface);
  color: var(--primary);
  box-shadow: 0 1px 3px rgba(0,0,0,.06);
}

/* ==================== 表格容器 ==================== */
.tbl-wrap {
  flex: 1;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}

/* ==================== 表格 ==================== */
.data-tbl {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 13px;
  table-layout: auto;
}
.data-tbl thead { position: sticky; top: 0; z-index: 2; }
.data-tbl th {
  background: var(--surface-2);
  color: var(--text-muted);
  font-weight: 600;
  font-size: 11px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  text-align: center;
  vertical-align: middle;
  padding: 12px 14px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.data-tbl td {
  padding: 14px;
  border-bottom: 1px solid var(--border);
  color: var(--text);
  text-align: center;
  vertical-align: middle;
  transition: background .15s;
}
.data-tbl tbody tr {
  transition: background .15s;
}
.data-tbl tbody tr:hover { background: var(--surface-2); }
.data-tbl tbody tr.off { opacity: .38; }
.data-tbl tbody tr.off:hover { opacity: .55; }

/* 列宽 — 自适应，仅约束极窄列 */
.col-id    { width: 52px; }
.col-sort  { width: 52px; }
.col-on    { width: 52px; }
.col-act   { width: 80px; }
.col-code, .col-name { white-space: nowrap; }

.id-badge {
  display: inline-block;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-muted);
  background: var(--surface-2);
  padding: 2px 8px;
  border-radius: 4px;
}
.zcode {
  font-family: var(--font-mono);
  font-size: 12px;
  background: var(--primary-soft);
  padding: 3px 8px;
  border-radius: 4px;
  color: var(--primary-600);
  font-weight: 600;
}
.zone-name {
  font-weight: 500;
  color: var(--text);
}

/* 大类徽章 */
.cat-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.cat-buffer  { background: #fef3c7; color: #92400e; }
.cat-dock    { background: #dbeafe; color: #1e40af; }
.cat-storage { background: #d1fae5; color: #065f46; }

/* 状态标签 */
.st-wrap { display: flex; flex-wrap: wrap; justify-content: center; gap: 4px; }
.st-tag {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 5px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.2px;
}
.st-free  { background: rgba(107, 114, 128, 0.12); color: #4b5563; }
.st-rack  { background: rgba(37, 99, 235, 0.12); color: #1d4ed8; }
.st-goods { background: rgba(22, 163, 74, 0.12); color: #15803d; }
.st-locked{ background: rgba(234, 88, 12, 0.12); color: #c2410c; }

.sort-badge {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-muted);
}

/* 启用/禁用指示点 */
.toggle-dot {
  display: inline-block;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  position: relative;
  transition: all .2s;
}
.toggle-dot.on {
  background: #dcfce7;
  box-shadow: 0 0 0 2px #dcfce7;
}
.toggle-dot.on::after {
  content: "";
  position: absolute;
  inset: 5px;
  border-radius: 50%;
  background: #22c55e;
}
.toggle-dot.off {
  background: #f3f4f6;
  box-shadow: 0 0 0 2px #f3f4f6;
}
.toggle-dot.off::after {
  content: "";
  position: absolute;
  inset: 5px;
  border-radius: 50%;
  background: #d1d5db;
}

/* 操作按钮 */
.act-row { display: flex; gap: 6px; justify-content: center; }
.ico-btn {
  width: 30px;
  height: 30px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: all .15s;
}
.ico-btn.edit:hover {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.ico-btn.del:hover {
  color: #ef4444;
  border-color: #ef4444;
  background: #fef2f2;
}

/* 空状态 */
.center-msg {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 80px 20px;
  color: var(--text-muted);
}
.empty-state { gap: 16px; }
.empty-state h3 { margin: 0; font-size: 16px; color: var(--text); }
.empty-state p { margin: 0; font-size: 13px; color: var(--text-muted); max-width: 320px; text-align: center; }
.empty-icon-wrap {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: var(--surface-2);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-muted);
}

.dim { color: var(--text-muted); }

.spinner {
  width: 28px;
  height: 28px;
  border: 3px solid var(--border);
  border-top-color: var(--primary);
  border-radius: 50%;
  animation: spin .6s linear infinite;
}

/* ==================== 按钮 ==================== */
.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: all .15s;
  font-family: inherit;
}
.btn:hover { background: var(--surface-3); }
.btn:disabled { opacity: .5; cursor: not-allowed; }
.btn-primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
  box-shadow: 0 1px 2px rgba(37, 99, 235, 0.2);
}
.btn-primary:hover { opacity: .92; box-shadow: 0 2px 8px rgba(37, 99, 235, 0.25); }
.btn-ghost { border-color: transparent; color: var(--text-2); }
.btn-ghost:hover { background: var(--surface-2); color: var(--text); border-color: var(--border); }
.spin { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ==================== 抽屉标题 ==================== */
.drawer-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--primary);
}

/* ==================== 表单 ==================== */
.form {
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.form-row {
  display: flex;
  gap: 14px;
}
.form-row .flex-1 { flex: 1; min-width: 0; }

.form-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
}
.section-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.fld { display: flex; flex-direction: column; gap: 5px; }
.fld > span { font-size: 13px; font-weight: 600; color: var(--text); }
.fld > span em { color: #ef4444; font-style: normal; margin-left: 2px; }
.fld-row { flex-direction: row; align-items: center; justify-content: space-between; }

.inp {
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: border-color .15s, box-shadow .15s;
  font-family: inherit;
}
.inp:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.08);
}
.inp::placeholder { color: var(--text-muted); }

/* 大类单选卡片组 */
.radio-group {
  display: flex;
  gap: 8px;
}
.radio-card {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 38px;
  border: 1.5px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all .15s;
}
.radio-card input { display: none; }
.radio-card:hover { border-color: #a5b4fc; }
.radio-card.selected {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
}

/* 允许状态复选框卡片 */
.chk-group {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.chk-card {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 36px;
  border: 1.5px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  cursor: pointer;
  transition: all .15s;
}
.chk-card input { display: none; }
.chk-card-label { font-size: 13px; font-weight: 500; color: var(--text-2); transition: color .15s; }
.chk-card:hover { border-color: #a5b4fc; }
.chk-card.checked { border-color: var(--primary); }
.chk-card.checked .chk-card-label { color: var(--primary); }
.chk-card.st-free.checked       { border-color: #6b7280; background: rgba(107,114,128,0.15); }
.chk-card.st-free.checked .chk-card-label       { color: #4b5563; }
.chk-card.st-rack.checked       { border-color: #2563eb; background: rgba(37,99,235,0.15); }
.chk-card.st-rack.checked .chk-card-label       { color: #1d4ed8; }
.chk-card.st-goods.checked      { border-color: #16a34a; background: rgba(22,163,74,0.15); }
.chk-card.st-goods.checked .chk-card-label      { color: #15803d; }
.chk-card.st-locked.checked     { border-color: #ea580c; background: rgba(234,88,12,0.15); }
.chk-card.st-locked.checked .chk-card-label     { color: #c2410c; }

/* 暗色主题覆盖 */
[data-theme="dark"] .stat-icon-wrap.total    { background: #1e293b; color: #60a5fa; }
[data-theme="dark"] .stat-icon-wrap.buffer   { background: #422006; color: #fbbf24; }
[data-theme="dark"] .stat-icon-wrap.dock     { background: #172554; color: #818cf8; }
[data-theme="dark"] .stat-icon-wrap.storage  { background: #052e16; color: #34d399; }
[data-theme="dark"] .stat-icon-wrap.enabled  { background: #052e16; color: #4ade80; }
[data-theme="dark"] .stat-icon-wrap.disabled { background: #27272a; color: #71717a; }

[data-theme="dark"] .cat-buffer  { background: #422006; color: #fbbf24; }
[data-theme="dark"] .cat-dock    { background: #172554; color: #93c5fd; }
[data-theme="dark"] .cat-storage { background: #052e16; color: #6ee7b7; }

[data-theme="dark"] .st-free  { background: rgba(148,163,184,0.18); color: #94a3b8 !important; }
[data-theme="dark"] .st-rack  { background: rgba(96,165,250,0.18); color: #93c5fd !important; }
[data-theme="dark"] .st-goods { background: rgba(74,222,128,0.18); color: #6ee7b7 !important; }
[data-theme="dark"] .st-locked{ background: rgba(251,146,60,0.18); color: #fb923c !important; }

[data-theme="dark"] .toggle-dot.on {
  background: rgba(74,222,128,0.20);
  box-shadow: 0 0 0 2px rgba(74,222,128,0.20);
}
[data-theme="dark"] .toggle-dot.on::after { background: #4ade80; }
[data-theme="dark"] .toggle-dot.off {
  background: rgba(100,116,139,0.15);
  box-shadow: 0 0 0 2px rgba(100,116,139,0.15);
}
[data-theme="dark"] .toggle-dot.off::after { background: #475569; }

[data-theme="dark"] .ico-btn.del:hover {
  color: #f87171;
  border-color: #f87171;
  background: rgba(248,113,113,0.12);
}

[data-theme="dark"] .form-err {
  background: rgba(248,113,113,0.10);
  color: #f87171;
  border-color: rgba(248,113,113,0.25);
}

[data-theme="dark"] .tgl-knob { background: #374151; }
[data-theme="dark"] .tgl-knob::after { background: #94a3b8; }
[data-theme="dark"] .tgl input:checked + .tgl-knob { background: var(--primary); }

[data-theme="dark"] .chk-card.st-free.checked       { background: rgba(148,163,184,0.20); border-color: #94a3b8; }
[data-theme="dark"] .chk-card.st-free.checked .chk-card-label       { color: #94a3b8; }
[data-theme="dark"] .chk-card.st-rack.checked       { background: rgba(96,165,250,0.20); border-color: #60a5fa; }
[data-theme="dark"] .chk-card.st-rack.checked .chk-card-label       { color: #60a5fa; }
[data-theme="dark"] .chk-card.st-goods.checked      { background: rgba(74,222,128,0.20); border-color: #4ade80; }
[data-theme="dark"] .chk-card.st-goods.checked .chk-card-label      { color: #4ade80; }
[data-theme="dark"] .chk-card.st-locked.checked     { background: rgba(251,146,60,0.20); border-color: #fb923c; }
[data-theme="dark"] .chk-card.st-locked.checked .chk-card-label     { color: #fb923c; }

/* 开关 */
.tgl { position: relative; display: inline-block; width: 44px; height: 24px; cursor: pointer; }
.tgl input { display: none; }
.tgl-knob {
  position: absolute; inset: 0;
  border-radius: 14px;
  background: #d1d5db;
  transition: background .2s;
}
.tgl-knob::after {
  content: "";
  position: absolute;
  top: 2px; left: 2px;
  width: 20px; height: 20px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(0,0,0,.15);
  transition: transform .2s;
}
.tgl input:checked + .tgl-knob { background: var(--primary); }
.tgl input:checked + .tgl-knob::after { transform: translateX(20px); }

/* 错误提示 */
.form-err {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  background: #fef2f2;
  color: #b91c1c;
  border-radius: var(--radius-sm);
  font-size: 13px;
  border: 1px solid #fecaca;
}

/* 表单操作按钮 */
.form-acts {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}

/* ==================== 响应式 ==================== */
@media (max-width: 1200px) {
  .stats-row { grid-template-columns: repeat(3, 1fr); }
}
@media (max-width: 768px) {
  .zt-page { padding: 12px 0; }
  .stats-row { grid-template-columns: repeat(2, 1fr); }
  .page-header { flex-direction: column; }
  .header-right { align-self: stretch; justify-content: flex-end; }
  .toolbar { flex-direction: column; align-items: stretch; }
  .search-inp { width: 100%; }
  .filter-chips { overflow-x: auto; }
  .form-row { flex-direction: column; }
}
</style>
