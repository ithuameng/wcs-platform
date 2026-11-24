<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import { Plus, Edit, Trash2, PackageSearch, Layers, ArrowUpDown, CheckCircle2, XCircle, RotateCcw, Search } from "lucide-vue-next";
import ConfirmModal from "@/components/ConfirmModal.vue";
import Drawer from "@/components/Drawer.vue";
import ToastHost from "@/components/ToastHost.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import EmptyState from "@/components/EmptyState.vue";
import { toast } from "@/composables/useToast";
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
const lastUpdate = ref("");
/** 自动刷新间隔（秒），0 = 关闭自动刷新 */
const pollInterval = ref(0);
const search = ref("");
const categoryFilter = ref("");

/** 是否偏离默认筛选：控制「重置」按钮显隐 */
const hasFilter = computed(() => !!search.value || !!categoryFilter.value);

/** 点击统计卡切换大类筛选（再次点击取消） */
function toggleCategory(cat: string) {
  categoryFilter.value = categoryFilter.value === cat ? "" : cat;
}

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
    let ok = false;
    try {
      const res = await getZoneTypesFromDb();
      if (res.success) { list.value = res.data || []; ok = true; }
    } catch { /* fallback */ }
    if (!ok) {
      try {
        const res = await getZoneTypes();
        if (res.success) list.value = res.data || [];
      } catch (e: any) {
        list.value = [];
        toast("error", e?.message || "加载库区类型失败");
      }
    }
    lastUpdate.value = new Date().toLocaleTimeString();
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

// ==================== 轮询 ====================
let timer: number | undefined;

function startTimer() {
  stopTimer();
  if (pollInterval.value <= 0) return;
  timer = window.setInterval(fetchList, pollInterval.value * 1000);
}
function stopTimer() {
  if (timer) window.clearInterval(timer);
  timer = undefined;
}
watch(pollInterval, startTimer);

onMounted(() => {
  fetchList();
  startTimer();
});
onBeforeUnmount(stopTimer);
</script>

<template>
  <div class="zt-page">
    <div v-if="reloadMsg" class="reload-toast">
      <CheckCircle2 :size="14" />
      {{ reloadMsg }}
    </div>

    <!-- ========== 顶部：统计 + 筛选（与任务监控页同一套视觉） ========== -->
    <div class="head card">
      <div class="stats">
        <button
          class="stat"
          :class="{ on: !categoryFilter }"
          @click="categoryFilter = ''"
        >
          <span class="num">{{ stats.total }}</span>
          <span class="lbl">区域总数</span>
        </button>
        <button
          class="stat s-buffer"
          :class="{ on: categoryFilter === 'BUFFER' }"
          @click="toggleCategory('BUFFER')"
        >
          <span class="num">{{ stats.buf }}</span>
          <span class="lbl">缓存区</span>
        </button>
        <button
          class="stat s-dock"
          :class="{ on: categoryFilter === 'DOCK' }"
          @click="toggleCategory('DOCK')"
        >
          <span class="num">{{ stats.dock }}</span>
          <span class="lbl">接驳位</span>
        </button>
        <button
          class="stat s-storage"
          :class="{ on: categoryFilter === 'STORAGE' }"
          @click="toggleCategory('STORAGE')"
        >
          <span class="num">{{ stats.sto }}</span>
          <span class="lbl">存储区</span>
        </button>
        <div class="stat plain">
          <span class="num">{{ stats.on }}</span>
          <span class="lbl">已启用</span>
        </div>
        <div class="stat plain">
          <span class="num">{{ stats.off }}</span>
          <span class="lbl">已禁用</span>
        </div>
      </div>

      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input v-model="search" class="input" placeholder="搜索区域编码或名称" />
        </div>
        <button v-if="hasFilter" class="btn btn-ghost" @click="search = ''; categoryFilter = ''">
          <RotateCcw :size="14" /> 重置
        </button>
        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 10, 30]"
          :loading="loading"
          :last-update="lastUpdate"
          @refresh="fetchList"
        />
        <button class="btn btn-ghost" :disabled="reloading" @click="handleReload">
          <RotateCcw :size="14" /> {{ reloading ? "刷新中…" : "刷新缓存" }}
        </button>
        <button class="btn btn-primary" @click="openNew">
          <Plus :size="14" /> 新建区域
        </button>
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
      <EmptyState v-else-if="!filtered.length && !search && !categoryFilter" title="暂无区域类型" />

      <!-- 搜索无结果 -->
      <EmptyState v-else-if="!filtered.length" title="未找到匹配的区域类型">
        <button class="btn btn-ghost" @click="search = ''; categoryFilter = ''">清除筛选</button>
      </EmptyState>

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
              <span class="id-text">{{ z.id }}</span>
            </td>
            <td class="col-code">
              <code class="zcode">{{ z.zoneCode }}</code>
            </td>
            <td class="col-name">
              <span class="zone-name">{{ z.zoneName }}</span>
            </td>
            <td class="col-cat">
              <span class="cat-badge" :class="'cat-' + (z.zoneCategory || '').toLowerCase()">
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
              <span class="on-badge" :class="z.enabled !== false ? 'on' : 'off'">
                {{ z.enabled !== false ? "启用" : "禁用" }}
              </span>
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
    <ToastHost />
  </div>
</template>

<style scoped>
/* ==================== 页面容器 ==================== */
/* 外边距统一由 App.vue 的 .content（18px 22px）提供，
   这里只补一点垂直留白，与 AisleDockConfig 保持一致 */
.zt-page {
  padding: 0;
  margin-top: 1px;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: auto;
  gap: 14px;
}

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

/* ==================== 顶栏：统计 + 筛选（与任务监控页同一套视觉） ==================== */
.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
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
  color: inherit;
  cursor: pointer;
  font-family: inherit;
  transition: background 0.12s, border-color 0.12s;
}
.stat.plain {
  cursor: default;
}
.stat:not(.plain):hover {
  border-color: var(--border-strong);
  background: var(--surface-3);
}
.stat.on:not(.plain) {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.stat .num {
  font-size: 19px;
  font-weight: 600;
  font-family: var(--mono);
  font-variant-numeric: tabular-nums;
  color: var(--text);
  line-height: 1.15;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-buffer .num { color: var(--warning); }
.stat.s-dock .num { color: #6366f1; }
.stat.s-storage .num { color: #8b5cf6; }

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
.search .input {
  padding-left: 32px;
  width: 240px;
}

/* ==================== 表格容器 ==================== */
.tbl-wrap {
  flex: 1;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
/* 仅在显示空态/加载提示时启用 flex 居中，避免影响表格布局 */
.tbl-wrap:has(.center-msg),
.tbl-wrap:has(.empty-state) {
  display: flex;
  flex-direction: column;
}
/* 空态占满剩余空间，实现垂直居中 */
.tbl-wrap > .empty-state {
  flex: 1;
}

/* ==================== 表格 ==================== */
.data-tbl {
  width: 100%;
  /* 容器过窄时横向滚动，避免列被挤压变形 */
  min-width: 1000px;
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
.data-tbl tbody tr.off { opacity: .55; }
.data-tbl tbody tr.off:hover { opacity: .7; }

/* 列宽 — 按百分比自适应容器宽度，短列用 min-width 兜底防止过窄 */
.col-id     { width: 7%;  min-width: 64px; }
.col-code   { width: 17%; min-width: 140px; }
.col-name   { width: 21%; min-width: 140px; }
.col-cat    { width: 10%; min-width: 88px; }
.col-states { width: 21%; min-width: 180px; }
.col-sort   { width: 7%;  min-width: 64px; }
.col-on     { width: 8%;  min-width: 76px; }
.col-act    { width: 9%;  min-width: 88px; }
.col-code, .col-name { white-space: nowrap; }

.id-text {
  font-family: var(--mono);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--text-2);
}
.zcode {
  display: inline-flex;
  align-items: center;
  font-family: var(--mono);
  font-size: 11.5px;
  line-height: 1.7;
  background: var(--primary-soft);
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
  border-radius: var(--radius-sm);
  color: var(--primary-600);
  font-weight: 500;
}
.zone-name {
  font-weight: 500;
  color: var(--text);
}

/* 大类徽章 — Linear 风格：半透明语义底 + 1px 同色描边 */
.cat-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.cat-buffer {
  background: color-mix(in srgb, var(--accent-brand) 12%, transparent);
  border-color: color-mix(in srgb, var(--accent-brand) 30%, transparent);
  color: var(--accent-brand-600);
}
.cat-dock {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 30%, transparent);
  color: var(--primary-600);
}
.cat-storage {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}

/* 允许状态标签 — 同一套 Linear 语义色，随主题自动变化 */
.st-wrap { display: flex; flex-wrap: wrap; justify-content: center; gap: 4px; }
.st-tag {
  --c: var(--text-muted);
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--c) 30%, transparent);
  border-radius: var(--radius-sm);
  background: color-mix(in srgb, var(--c) 10%, transparent);
  color: var(--c);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.st-free  { --c: var(--text-2); }
.st-rack  { --c: var(--primary); }
.st-goods { --c: var(--success); }
.st-locked{ --c: var(--warning); }

.sort-badge {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-muted);
}

/* 启用状态徽章 — 与页面内 cat-badge / st-tag 同一套 Linear 语义色 */
.on-badge {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  white-space: nowrap;
}
.on-badge.on {
  background: color-mix(in srgb, var(--success) 12%, transparent);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}
.on-badge.off {
  background: color-mix(in srgb, var(--text-muted) 10%, transparent);
  border-color: color-mix(in srgb, var(--text-muted) 26%, transparent);
  color: var(--text-muted);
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

/* 空状态（加载中提示；空态本身由公共 EmptyState 渲染） */
.center-msg {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 40px 20px;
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
.fld-row {
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  /* 「启用」与其开关相对整行下移 10px，避免比左侧输入框偏上 */
  transform: translateY(12px);
}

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
.chk-card.st-free.checked       { border-color: color-mix(in srgb, var(--text-2) 50%, transparent); background: color-mix(in srgb, var(--text-2) 12%, transparent); }
.chk-card.st-free.checked .chk-card-label       { color: var(--text-2); }
.chk-card.st-rack.checked       { border-color: color-mix(in srgb, var(--primary) 55%, transparent); background: var(--primary-soft); }
.chk-card.st-rack.checked .chk-card-label       { color: var(--primary); }
.chk-card.st-goods.checked      { border-color: color-mix(in srgb, var(--success) 55%, transparent); background: var(--success-soft); }
.chk-card.st-goods.checked .chk-card-label      { color: var(--success); }
.chk-card.st-locked.checked     { border-color: color-mix(in srgb, var(--warning) 55%, transparent); background: var(--warning-soft); }
.chk-card.st-locked.checked .chk-card-label     { color: var(--warning); }

/* 暗色主题覆盖 */
/* 统计数字颜色走语义变量 / 固定语义色，深浅主题均可读 */

/* 大类徽章 / 状态标签已改用语义变量，深浅主题自动适配，无需覆盖 */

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

/* 允许状态勾选卡同样走语义变量，深浅主题自动适配 */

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
@media (max-width: 768px) {
  .zt-page { padding: 0; margin-top: -3px; }
  .form-row { flex-direction: column; }
}
</style>
