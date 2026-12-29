<script setup lang="ts">
import { ref, reactive, computed, onMounted } from "vue";
import {
  RotateCcw, RotateCw, Plus, Upload, Download, ArrowLeftRight,
} from "lucide-vue-next";
import SearchInput from "@/components/SearchInput.vue";
import Pagination from "@/components/Pagination.vue";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import EmptyState from "@/components/EmptyState.vue";
import RefreshButton from "@/components/RefreshButton.vue";
import { toast } from "@/composables/useToast";
import {
  getLocationMappings,
  saveLocationMapping,
  deleteLocationMapping,
  importLocationMappings,
  reloadLocationMappings,
} from "@/api/ops";
import type { LocationCodeMapping } from "@/types";

const PAGE_SIZE_ALL = 0;

const loading = ref(false);
const rows = ref<LocationCodeMapping[]>([]);
const keyword = ref("");
const filterSystem = ref("");
const filterEnabled = ref("");
const page = ref(1);
const pageSize = ref(20);

const hasFilter = computed(() => !!keyword.value || !!filterSystem.value || !!filterEnabled.value);

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return rows.value.filter((r) => {
    if (filterSystem.value === "OTHER") {
      if (r.systemType === "WMS" || r.systemType === "RCS") return false;
    } else if (filterSystem.value && r.systemType !== filterSystem.value) {
      return false;
    }
    if (filterEnabled.value === "on" && r.enabled === false) return false;
    if (filterEnabled.value === "off" && r.enabled !== false) return false;
    if (!kw) return true;
    return [r.externalCode, r.locationCode, r.remark].some(
      (v) => !!v && String(v).toLowerCase().includes(kw)
    );
  });
});

const paged = computed(() => {
  if (pageSize.value === PAGE_SIZE_ALL) return filtered.value;
  const start = (page.value - 1) * pageSize.value;
  return filtered.value.slice(start, start + pageSize.value);
});

function resetFilters() {
  keyword.value = "";
  filterSystem.value = "";
  filterEnabled.value = "";
  page.value = 1;
}

async function refresh() {
  loading.value = true;
  try {
    rows.value = await getLocationMappings();
  } catch (e: any) {
    toast("error", "加载映射失败: " + (e?.message || "未知错误"));
  } finally {
    loading.value = false;
  }
}

// ==================== 新增 / 编辑 ====================
const drawerOpen = ref(false);
const saving = ref(false);
const editingId = ref<number | null>(null);
const form = reactive({
  systemType: "WMS",
  externalCode: "",
  locationCode: "",
  enabled: true,
  remark: "",
});

function openCreate() {
  editingId.value = null;
  form.systemType = "WMS";
  form.externalCode = "";
  form.locationCode = "";
  form.enabled = true;
  form.remark = "";
  drawerOpen.value = true;
}

function openEdit(row: LocationCodeMapping) {
  editingId.value = row.id ?? null;
  form.systemType = row.systemType;
  form.externalCode = row.externalCode;
  form.locationCode = row.locationCode;
  form.enabled = row.enabled !== false;
  form.remark = row.remark || "";
  drawerOpen.value = true;
}

async function doSave() {
  if (!form.externalCode.trim() || !form.locationCode.trim()) {
    toast("error", "外部编码和内部库位编码都不能为空");
    return;
  }
  saving.value = true;
  try {
    const res = await saveLocationMapping({
      systemType: form.systemType,
      externalCode: form.externalCode.trim(),
      locationCode: form.locationCode.trim(),
      enabled: form.enabled,
      remark: form.remark.trim(),
    });
    if (res.success) {
      toast("success", res.message || "保存成功");
      drawerOpen.value = false;
      await refresh();
    } else {
      toast("error", res.message || "保存失败");
    }
  } catch (e: any) {
    toast("error", "保存失败: " + (e?.message || "未知错误"));
  } finally {
    saving.value = false;
  }
}

// ==================== 删除 ====================
const confirmOpen = ref(false);
const deleting = ref<LocationCodeMapping | null>(null);

function askDelete(row: LocationCodeMapping) {
  deleting.value = row;
  confirmOpen.value = true;
}

async function doDelete() {
  if (!deleting.value?.id) return;
  try {
    const res = await deleteLocationMapping(deleting.value.id);
    if (res.success) {
      toast("success", res.message || "已删除");
      await refresh();
    } else {
      toast("error", res.message || "删除失败");
    }
  } catch (e: any) {
    toast("error", "删除失败: " + (e?.message || "未知错误"));
  } finally {
    confirmOpen.value = false;
    deleting.value = null;
  }
}

// ==================== CSV 导入 ====================
const importOpen = ref(false);
const importBusy = ref(false);
const importDragOver = ref(false);
const importFileName = ref("");
const importResult = ref<{ success: number; skip: number; fail: number; errors: string[] } | null>(null);
const importResultOpen = ref(false);

function openImport() {
  importOpen.value = true;
  importBusy.value = false;
  importDragOver.value = false;
  importFileName.value = "";
  importResult.value = null;
}

function downloadTemplate() {
  const headers = ["系统类型", "外部编码", "内部库位编码", "是否启用", "备注"];
  const example = ["WMS", "WM-K01-01-01", "ST-01-01-01-1", "启用", "示例映射"];
  const csv = "\uFEFF" + [headers, example].map((r) => r.join(",")).join("\n");
  downloadBlob(csv, "库位编码映射导入模板.csv");
}

async function uploadCsv(file: File) {
  importBusy.value = true;
  importFileName.value = file.name;
  importResult.value = null;
  try {
    const buffer = await file.arrayBuffer();
    const bytes = new Uint8Array(buffer);
    const text = (bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf)
      ? new TextDecoder("utf-8").decode(buffer)
      : new TextDecoder("gbk").decode(buffer);
    const res = await importLocationMappings(text);
    if (res.success) {
      importResult.value = {
        success: res.successCount ?? 0,
        skip: res.skipCount ?? 0,
        fail: res.errorCount ?? 0,
        errors: res.errors || [],
      };
      toast("success", res.message || "导入完成");
      if ((res.errors?.length ?? 0) > 0) importResultOpen.value = true;
      await refresh();
    } else {
      toast("error", res.message || "导入失败");
    }
  } catch (e: any) {
    toast("error", "导入失败: " + (e?.message || "未知错误"));
  } finally {
    importBusy.value = false;
  }
}

function importPickFile() {
  const input = document.createElement("input");
  input.type = "file";
  input.accept = ".csv";
  input.onchange = (e) => {
    const file = (e.target as HTMLInputElement).files?.[0];
    if (file) uploadCsv(file);
  };
  input.click();
}

function onImportDragOver(e: DragEvent) {
  e.preventDefault();
  importDragOver.value = true;
}
function onImportDragLeave() {
  importDragOver.value = false;
}
function onImportDrop(e: DragEvent) {
  e.preventDefault();
  importDragOver.value = false;
  const file = e.dataTransfer?.files?.[0];
  if (file) uploadCsv(file);
}

// ==================== CSV 导出（与库位管理页同风格，前端生成） ====================
function escapeCsv(val: string | number | null | undefined): string {
  const s = val == null ? "" : String(val);
  if (s.includes(",") || s.includes('"') || s.includes("\n")) {
    return '"' + s.replace(/"/g, '""') + '"';
  }
  return s;
}

function downloadBlob(content: string, filename: string) {
  const blob = new Blob([content], { type: "text/csv;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

function downloadCSV() {
  const headers = ["系统类型", "外部编码", "内部库位编码", "是否启用", "备注"];
  const body = filtered.value.map((r) => [
    r.systemType,
    r.externalCode,
    r.locationCode,
    r.enabled === false ? "停用" : "启用",
    r.remark || "",
  ]);
  const csv = "\uFEFF" + [headers, ...body].map((r) => r.map(escapeCsv).join(",")).join("\n");
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, "0");
  const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}_${pad(
    now.getHours()
  )}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
  downloadBlob(csv, `库位编码映射_${stamp}.csv`);
  toast("success", `已导出 ${body.length} 条记录`);
}

// ==================== 重载缓存 ====================
const reloading = ref(false);
async function doReload() {
  reloading.value = true;
  try {
    const res = await reloadLocationMappings();
    if (res.success) {
      toast("success", res.message || "缓存已重载");
      await refresh();
    } else {
      toast("error", res.message || "重载失败");
    }
  } catch (e: any) {
    toast("error", "重载失败: " + (e?.message || "未知错误"));
  } finally {
    reloading.value = false;
  }
}

onMounted(refresh);
</script>

<template>
  <div class="lm-page">
    <!-- 筛选 + 操作 -->
    <div class="head card">
      <div class="filters">
        <select v-model="filterSystem" class="input">
          <option value="">全部系统</option>
          <option value="WMS">WMS</option>
          <option value="RCS">RCS</option>
          <option value="EXTERNAL">EXTERNAL</option>
          <option value="MES">MES</option>
          <option value="ERP">ERP</option>
          <option value="WES">WES</option>
        </select>
        <select v-model="filterEnabled" class="input">
          <option value="">全部状态</option>
          <option value="on">已启用</option>
          <option value="off">已停用</option>
        </select>
        <SearchInput v-model="keyword" placeholder="搜索 外部编码 / 内部库位 / 备注" :width="230" />
        <button v-if="hasFilter" class="btn btn-ghost" @click="resetFilters">
          <RotateCcw :size="14" /> 重置
        </button>
        <RefreshButton label="刷新" :loading="loading" @click="refresh" />
        <span class="sep" />
        <button class="btn btn-ghost" @click="openCreate()"><Plus :size="14" /> 新增映射</button>
        <button class="btn btn-ghost" @click="openImport()"><Upload :size="14" /> 导入</button>
        <button class="btn btn-ghost" @click="downloadCSV()"><Download :size="14" /> 导出</button>
        <button class="btn btn-ghost" :disabled="reloading" @click="doReload()">
          <RotateCw :size="14" :class="{ spin: reloading }" /> 重载缓存
        </button>
      </div>
    </div>

    <!-- 列表 -->
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>外部系统</th>
            <th>外部编码</th>
            <th>内部库位编码</th>
            <th>状态</th>
            <th>备注</th>
            <th>更新时间</th>
            <th class="op">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in paged" :key="row.id">
            <td>
              <span class="badge" :class="row.systemType === 'WMS' ? 's-wms' : 's-rcs'">
                {{ row.systemType }}
              </span>
            </td>
            <td class="mono">{{ row.externalCode }}</td>
            <td class="mono accent">{{ row.locationCode }}</td>
            <td>
              <span class="badge" :class="row.enabled === false ? 's-off' : 's-on'">
                {{ row.enabled === false ? '停用' : '启用' }}
              </span>
            </td>
            <td class="remark">{{ row.remark || '—' }}</td>
            <td class="small">{{ row.updateTime || '—' }}</td>
            <td class="op">
              <button class="btn-mini" @click="openEdit(row)">编辑</button>
              <button class="btn-mini danger" @click="askDelete(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="paged.length === 0" class="table-empty">
        <EmptyState title="无匹配映射" hint="可新增映射或导入 CSV；未配置时编码原样透传" />
      </div>
    </div>

    <Pagination v-model:page="page" v-model:pageSize="pageSize" :total="filtered.length" :all-value="PAGE_SIZE_ALL" />

    <!-- 新增 / 编辑 -->
    <Drawer v-model:open="drawerOpen" title="库位编码映射" :width="520">
      <div class="form">
        <label class="field">
          <span>外部系统（可输入任意上游系统标识）</span>
          <input v-model="form.systemType" class="input" list="lm-system-options" placeholder="WMS / RCS / EXTERNAL / MES ..." />
          <datalist id="lm-system-options">
            <option value="WMS" />
            <option value="RCS" />
            <option value="EXTERNAL" />
            <option value="MES" />
            <option value="ERP" />
            <option value="WES" />
          </datalist>
        </label>
        <label class="field">
          <span>外部编码 <em>*</em></span>
          <input v-model="form.externalCode" class="input" placeholder="WMS 库位码 / RCS 点位码" />
        </label>
        <div class="arrow-hint"><ArrowLeftRight :size="14" /> 双向映射：入口转成内部码，回调/下发转回外部码</div>
        <label class="field">
          <span>内部库位编码 <em>*</em></span>
          <input v-model="form.locationCode" class="input mono" placeholder="t_location.location_code" />
        </label>
        <label class="field switch-field">
          <span>启用</span>
          <input v-model="form.enabled" type="checkbox" />
        </label>
        <label class="field">
          <span>备注</span>
          <input v-model="form.remark" class="input" placeholder="可选" />
        </label>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="doSave">保存</button>
      </template>
    </Drawer>

    <!-- 删除确认 -->
    <ConfirmModal
      v-model:open="confirmOpen"
      title="删除映射"
      :message="`确认删除 ${deleting?.systemType || ''} 外部编码 ${deleting?.externalCode || ''} 的映射？删除后该编码将原样透传。`"
      danger
      confirm-text="删除"
      @confirm="doDelete"
    />

    <!-- CSV 导入 -->
    <Drawer v-model:open="importOpen" title="批量导入映射 (CSV)" :width="560">
      <div class="import-body">
        <div class="import-tip">
          <span>表头：系统类型,外部编码,内部库位编码,是否启用,备注 ·</span>
          <a class="link" @click="downloadTemplate">下载导入模板</a>
        </div>
        <div
          class="drop-zone"
          :class="{ 'drop-over': importDragOver, 'drop-busy': importBusy }"
          @dragover="onImportDragOver"
          @dragleave="onImportDragLeave"
          @drop="onImportDrop"
          @click="!importBusy && importPickFile()"
        >
          <template v-if="importBusy">
            <div class="drop-icon"><RotateCw :size="26" class="spin" /></div>
            <div class="drop-text">正在导入 "{{ importFileName }}" …</div>
          </template>
          <template v-else-if="importFileName">
            <div class="drop-icon ok">✓</div>
            <div class="drop-text">{{ importFileName }} 已处理</div>
          </template>
          <template v-else>
            <div class="drop-icon"><Upload :size="26" /></div>
            <div class="drop-text">拖拽 CSV 文件到此处，或点击选择文件</div>
            <div class="drop-hint">仅支持 .csv（UTF-8 / GBK 自动识别）</div>
          </template>
        </div>
        <div v-if="importResult" class="import-result">
          成功 {{ importResult.success }} · 跳过 {{ importResult.skip }} · 失败 {{ importResult.fail }}
        </div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="importOpen = false">关闭</button>
        <button class="btn btn-ghost" @click="downloadTemplate">下载模板</button>
      </template>
    </Drawer>

    <!-- 导入错误详情 -->
    <Drawer v-model:open="importResultOpen" title="导入错误明细" :width="560">
      <ul class="error-list">
        <li v-for="(err, idx) in importResult?.errors" :key="idx">{{ err }}</li>
      </ul>
    </Drawer>
  </div>
</template>

<style scoped>
.lm-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  /* 外边距由 App.vue 的 .content 统一提供，这里只补一点垂直留白 */
  padding: 1px 0;
  height: 100%;
  min-height: 0;
}

.head {
  flex-shrink: 0;
  padding: 14px 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.input {
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text);
  font-size: 12.5px;
  font-family: inherit;
  outline: none;
}
.input:focus { border-color: var(--primary); }
.sep { width: 1px; height: 22px; background: var(--border); margin: 0 3px; }

.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 11px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all .15s;
  font-family: inherit;
}
.btn:disabled { opacity: .5; cursor: not-allowed; }
.btn-ghost { border-color: var(--border); background: var(--surface); color: var(--text-2); }
.btn-ghost:hover:not(:disabled) { color: var(--text); border-color: var(--border-strong); background: var(--surface-3); }
.btn-primary { background: var(--primary); border-color: var(--primary); color: #fff; }
.btn-primary:hover:not(:disabled) {
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
}

.table-wrap {
  /* 表格区吃掉剩余高度；空态覆盖整个区域后居中显示 */
  flex: 1;
  min-height: 0;
  position: relative;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  overflow: auto;
}
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th {
  padding: 10px 12px;
  text-align: left;
  white-space: nowrap;
  color: var(--text-2);
  font-weight: 600;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
}
.table td { padding: 10px 12px; border-bottom: 1px solid var(--border); }
.table tr:last-child td { border-bottom: none; }
.table tbody tr:hover { background: var(--surface-2); }
.mono { font-family: var(--mono); font-size: 12px; }
.accent { color: var(--primary); font-weight: 600; }
.small { font-size: 11px; color: var(--text-muted); }
.remark { max-width: 240px; color: var(--text-2); }
.op { text-align: right; white-space: nowrap; }
.table-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  background: var(--surface-3);
  color: var(--text-2);
}
.badge.s-wms { background: var(--primary-soft); color: var(--primary); }
.badge.s-rcs { background: var(--accent-soft); color: var(--accent); }
.badge.s-on { background: var(--success-soft); color: var(--success); }
.badge.s-off { background: var(--danger-soft); color: var(--danger); }
.badge.s-free, .badge.s-has_rack { background: var(--surface-3); }

.btn-mini {
  height: 26px;
  padding: 0 9px;
  margin-left: 5px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  cursor: pointer;
}
.btn-mini:hover { background: var(--surface-3); border-color: var(--border-strong); color: var(--text); }
.btn-mini.danger { color: var(--danger); border-color: var(--danger); }
.btn-mini.danger:hover { background: var(--danger); border-color: var(--danger); color: #fff; }

.form { display: flex; flex-direction: column; gap: 14px; }
.field { display: flex; flex-direction: column; gap: 6px; font-size: 12px; color: var(--text-2); }
.field em { color: var(--danger); font-style: normal; }
.switch-field { flex-direction: row; align-items: center; gap: 12px; }
.arrow-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background: var(--primary-soft);
  color: var(--primary);
  font-size: 11px;
}

.import-body { display: flex; flex-direction: column; gap: 12px; }
.import-tip { font-size: 12px; color: var(--text-2); }
.link { color: var(--primary); cursor: pointer; text-decoration: underline; }
.drop-zone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 170px;
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
  cursor: pointer;
  transition: all .15s;
}
.drop-zone:hover, .drop-zone.drop-over { border-color: var(--primary); background: var(--primary-soft); }
.drop-zone.drop-busy { cursor: progress; }
.drop-icon { color: var(--text-muted); }
.drop-icon.ok { color: var(--success); font-size: 26px; }
.drop-text { font-size: 13px; color: var(--text); }
.drop-hint { font-size: 11px; color: var(--text-muted); }
.import-result { font-size: 12px; color: var(--text-2); }
.error-list { margin: 0; padding-left: 18px; font-size: 12px; color: var(--danger); line-height: 1.8; }
.spin { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
