<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { toast } from "@/composables/useToast";
import {
  getLocationVersions,
  importLocationVersion,
  createEmptyLocationVersion,
  switchLocationVersion,
  rollbackLocationVersion,
  deleteLocationVersion,
} from "@/api/ops";
import type { LocationVersionListResponse, LocationVersionRecord } from "@/types";

const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{
  (e: "update:open", value: boolean): void;
  (e: "switched", info?: LocationVersionListResponse): void;
}>();

const loading = ref(false);
const busy = ref(false);
const data = ref<LocationVersionListResponse | null>(null);
const showUpload = ref(false);
const showCreate = ref(false);
const warehouseCode = ref("");
const warehouseName = ref("");
const newCode = ref("");
const newName = ref("");
const csvText = ref("");
const fileName = ref("");
const importResult = ref<{ successCount?: number; skippedCount?: number; errors?: string[] } | null>(null);
const confirmTarget = ref<LocationVersionRecord | null>(null);
const showRollbackConfirm = ref(false);

const CSV_HEADER = "库位编码,区域,巷道,排,列,层,通道,栈,深度,状态";
const CSV_SAMPLE = "WH-A-01-01-01,存储区,A01,1,1,1,,,,\nWH-A-01-01-02,存储区,A01,1,1,2,,,,有货";

const activeVersion = computed(() =>
  data.value?.versions.find((v) => v.active) ?? null,
);

watch(
  () => props.open,
  (open) => {
    if (!open) return;
    showUpload.value = false;
    showCreate.value = false;
    importResult.value = null;
    confirmTarget.value = null;
    showRollbackConfirm.value = false;
    void load();
  },
);

async function load() {
  loading.value = true;
  try {
    const res = await getLocationVersions();
    if (res.success) data.value = res;
    else toast("error", res.message || "加载版本列表失败");
  } catch (e: any) {
    toast("error", e?.message || "加载版本列表失败");
  } finally {
    loading.value = false;
  }
}

function close() {
  emit("update:open", false);
}

function onMask(e: MouseEvent) {
  if (e.target === e.currentTarget) close();
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") close();
}

/** 读取 CSV：BOM 自动识别 UTF-8 / GBK，纯文本粘贴直接使用 */
async function pickFile(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  fileName.value = file.name;
  if (!warehouseName.value) warehouseName.value = file.name.replace(/\.csv$/i, "");
  const bytes = new Uint8Array(await file.arrayBuffer());
  let text: string;
  if (bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf) {
    text = new TextDecoder("utf-8").decode(bytes.subarray(3));
  } else {
    try {
      text = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
    } catch {
      text = new TextDecoder("gbk").decode(bytes);
    }
  }
  csvText.value = text;
  importResult.value = null;
  input.value = "";
}

function downloadTemplate() {
  const csv = "\uFEFF" + CSV_HEADER + "\n" + CSV_SAMPLE + "\n";
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const a = document.createElement("a");
  a.href = url;
  a.download = "库位版本导入模板.csv";
  a.click();
  URL.revokeObjectURL(url);
}

async function submitCreate() {
  if (busy.value) return;
  if (!newCode.value.trim()) {
    toast("error", "请填写仓库编码");
    return;
  }
  busy.value = true;
  try {
    const res = await createEmptyLocationVersion(
      newCode.value.trim(),
      newName.value.trim() || newCode.value.trim(),
    );
    if (res.success) {
      toast("success", res.message || "已新建空仓库并切换过去");
      showCreate.value = false;
      newCode.value = "";
      newName.value = "";
      await load();
      emit("switched", data.value ?? undefined);
    } else {
      toast("error", res.message || "新建失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "新建失败");
  } finally {
    busy.value = false;
  }
}

async function submitUpload() {
  if (busy.value) return;
  if (!warehouseCode.value.trim()) {
    toast("error", "请填写仓库编码");
    return;
  }
  if (!csvText.value.trim()) {
    toast("error", "请选择 CSV 文件或粘贴内容");
    return;
  }
  busy.value = true;
  try {
    const res = await importLocationVersion(
      warehouseCode.value.trim(),
      warehouseName.value.trim() || warehouseCode.value.trim(),
      csvText.value,
    );
    importResult.value = res;
    if (res.success) {
      toast("success", res.message || "版本已保存（未生效）");
      await load();
      emit("switched", data.value ?? undefined);
    } else {
      toast("error", res.message || "导入失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "导入失败");
  } finally {
    busy.value = false;
  }
}

async function doSwitch() {
  const target = confirmTarget.value;
  if (!target || busy.value) return;
  busy.value = true;
  try {
    const res = await switchLocationVersion(target.warehouseCode);
    if (res.success) {
      toast("success", res.message || "切换成功");
      confirmTarget.value = null;
      await load();
      emit("switched", data.value ?? undefined);
    } else {
      toast("error", res.message || "切换失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "切换失败");
  } finally {
    busy.value = false;
  }
}

async function doRollback() {
  if (busy.value) return;
  busy.value = true;
  try {
    const res = await rollbackLocationVersion();
    if (res.success) {
      toast("success", res.message || "已回退");
      showRollbackConfirm.value = false;
      await load();
      emit("switched", data.value ?? undefined);
    } else {
      toast("error", res.message || "回退失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "回退失败");
  } finally {
    busy.value = false;
  }
}

async function doDelete(v: LocationVersionRecord) {
  if (busy.value || v.active) return;
  if (!window.confirm(`确定删除仓库版本「${v.warehouseName}」？该操作不可撤销。`)) return;
  busy.value = true;
  try {
    const res = await deleteLocationVersion(v.warehouseCode);
    if (res.success) {
      toast("success", res.message || "已删除");
      await load();
    } else {
      toast("error", res.message || "删除失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <Teleport to="body">
    <Transition name="lv-fade">
      <div v-if="open" class="lv-mask" @click="onMask" @keydown="onKeydown">
        <aside class="lv-panel" role="dialog" aria-label="库位版本管理">
          <header class="lv-head">
            <div>
              <div class="lv-eyebrow">WAREHOUSE VERSIONS</div>
              <h2>库位版本管理</h2>
            </div>
            <button class="lv-icon-btn" title="关闭" @click="close">×</button>
          </header>

          <div class="lv-body">
            <section class="lv-section">
              <div class="lv-section-title">
                <span>当前现场</span>
                <span class="lv-count">{{ data?.currentLocationCount ?? "—" }} 个库位</span>
              </div>
              <div class="lv-current">
                <div class="lv-current-name">
                  {{ data?.activeWarehouseName || "未纳入版本管理" }}
                </div>
                <div class="lv-current-code">{{ data?.activeWarehouseCode || "上传并切换仓库版本后显示" }}</div>
                <div v-if="activeVersion?.pending" class="lv-pending">
                  当前仓库有新上传待生效，切换到该版本以应用最新布局
                </div>
              </div>
              <button
                v-if="data?.hasPreSwitch"
                class="lv-btn lv-btn-quiet lv-rollback"
                :disabled="busy"
                @click="showRollbackConfirm = true"
              >
                回退到切换前现场
              </button>
            </section>

            <section class="lv-section">
              <div class="lv-section-title">
                <span>版本列表</span>
                <span class="lv-title-actions">
                  <button class="lv-btn lv-btn-small" @click="showCreate = !showCreate; showUpload = false">
                    {{ showCreate ? "收起" : "+ 新建空仓库" }}
                  </button>
                  <button class="lv-btn lv-btn-small" @click="showUpload = !showUpload; showCreate = false">
                    {{ showUpload ? "收起" : "+ 上传仓库 CSV" }}
                  </button>
                </span>
              </div>

              <div v-if="showCreate" class="lv-upload">
                <div class="lv-field-row">
                  <label class="lv-field">
                    <span>仓库编码</span>
                    <input v-model="newCode" class="lv-input" placeholder="如 WH-C" />
                  </label>
                  <label class="lv-field">
                    <span>仓库名称</span>
                    <input v-model="newName" class="lv-input" placeholder="如 C 仓库" />
                  </label>
                </div>
                <div class="lv-hint">创建后会自动切换到该空仓库并清空当前库位；随后可在表格中逐个新增库位。当前现场会自动保存，可随时回退。</div>
                <div class="lv-upload-foot">
                  <span />
                  <button class="lv-btn lv-btn-primary" :disabled="busy" @click="submitCreate">新建并切换</button>
                </div>
              </div>

              <div v-if="showUpload" class="lv-upload">
                <div class="lv-field-row">
                  <label class="lv-field">
                    <span>仓库编码</span>
                    <input v-model="warehouseCode" class="lv-input" placeholder="如 WH-A" />
                  </label>
                  <label class="lv-field">
                    <span>仓库名称</span>
                    <input v-model="warehouseName" class="lv-input" placeholder="如 A 仓库" />
                  </label>
                </div>
                <label class="lv-drop">
                  <input type="file" accept=".csv,text/csv" class="lv-file" @change="pickFile" />
                  <span class="lv-drop-title">{{ fileName || "选择 CSV 文件，或直接粘贴内容" }}</span>
                  <span class="lv-drop-sub">UTF-8 / GBK 自动识别 · 同名仓库覆盖快照</span>
                </label>
                <textarea
                  v-model="csvText"
                  class="lv-textarea"
                  rows="4"
                  placeholder="库位编码,区域,巷道,排,列,层,通道,栈,深度,状态"
                />
                <div class="lv-upload-foot">
                  <button class="lv-link" @click="downloadTemplate">下载模板</button>
                  <button class="lv-btn lv-btn-primary" :disabled="busy" @click="submitUpload">
                    保存版本（不生效）
                  </button>
                </div>
                <div v-if="importResult" class="lv-result">
                  <div class="lv-result-line">
                    成功 {{ importResult.successCount ?? 0 }} 条 · 跳过 {{ importResult.skippedCount ?? 0 }} 条
                  </div>
                  <ul v-if="importResult.errors?.length" class="lv-errors">
                    <li v-for="(err, i) in importResult.errors" :key="i">{{ err }}</li>
                  </ul>
                </div>
              </div>

              <div v-if="loading" class="lv-empty">加载中…</div>
              <div v-else-if="!data?.versions.length" class="lv-empty">
                还没有仓库版本。上传 CSV 后显式切换即可启用。
              </div>
              <div v-else class="lv-list">
                <div v-for="v in data!.versions" :key="v.warehouseCode" class="lv-version">
                  <div class="lv-version-main">
                    <div class="lv-version-name">
                      {{ v.warehouseName }}
                      <span v-if="v.active" class="lv-badge lv-badge-active">生效中</span>
                      <span v-else-if="v.pending" class="lv-badge lv-badge-pending">待生效</span>
                    </div>
                    <div class="lv-version-meta">
                      <code>{{ v.warehouseCode }}</code>
                      <span>{{ v.locationCount }} 库位</span>
                      <span v-if="v.updateTime">{{ v.updateTime.replace('T', ' ').slice(0, 19) }}</span>
                    </div>
                  </div>
                  <div class="lv-version-actions">
                    <button
                      v-if="!v.active"
                      class="lv-btn lv-btn-small"
                      :disabled="busy"
                      @click="confirmTarget = v"
                    >
                      切换
                    </button>
                    <button
                      v-if="!v.active"
                      class="lv-icon-btn lv-icon-btn-danger"
                      title="删除版本"
                      :disabled="busy"
                      @click="doDelete(v)"
                    >
                      ×
                    </button>
                  </div>
                </div>
              </div>
            </section>
          </div>

          <footer class="lv-foot">
            <span>切换前自动保存现场 · 有在途任务/蓄单订单/活锁时禁止切换</span>
            <button class="lv-btn" @click="close">关闭</button>
          </footer>

          <div v-if="confirmTarget" class="lv-confirm-mask" @click.self="confirmTarget = null">
            <div class="lv-confirm">
              <h3>切换到「{{ confirmTarget.warehouseName }}」</h3>
              <p>
                将清空当前 {{ data?.currentLocationCount ?? 0 }} 个库位与业务锁，并重建
                {{ confirmTarget.locationCount }} 个库位。当前现场会自动保存，可随时回退。
              </p>
              <div v-if="activeVersion?.pending" class="lv-warning">
                当前生效仓库有新上传待生效，切换会将其一并应用。
              </div>
              <div class="lv-confirm-actions">
                <button class="lv-btn" :disabled="busy" @click="confirmTarget = null">取消</button>
                <button class="lv-btn lv-btn-primary" :disabled="busy" @click="doSwitch">确认切换</button>
              </div>
            </div>
          </div>

          <div v-if="showRollbackConfirm" class="lv-confirm-mask" @click.self="showRollbackConfirm = false">
            <div class="lv-confirm">
              <h3>回退到切换前现场</h3>
              <p>将用切换前的库位布局重建当前现场，并把当前现场保存为新的回退点（可反复来回）。</p>
              <div class="lv-confirm-actions">
                <button class="lv-btn" :disabled="busy" @click="showRollbackConfirm = false">取消</button>
                <button class="lv-btn lv-btn-primary" :disabled="busy" @click="doRollback">确认回退</button>
              </div>
            </div>
          </div>
        </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.lv-mask {
  position: fixed;
  inset: 0;
  z-index: 60;
  background: color-mix(in srgb, var(--bg) 72%, transparent);
  backdrop-filter: blur(6px);
  display: flex;
  justify-content: flex-end;
}
.lv-panel {
  width: 620px;
  max-width: 94vw;
  height: 100%;
  background: var(--surface);
  border-left: 1px solid var(--border);
  box-shadow: -12px 0 40px rgba(20, 20, 30, 0.09);
  display: flex;
  flex-direction: column;
}
.lv-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  padding: 22px 24px 16px;
  border-bottom: 1px solid var(--border);
}
.lv-eyebrow {
  font-size: 10px;
  letter-spacing: 0.12em;
  color: var(--text-muted);
  font-weight: 600;
  margin-bottom: 5px;
}
.lv-head h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--text);
}
.lv-icon-btn {
  width: 26px;
  height: 26px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: transparent;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: var(--text-muted);
  font-size: 18px;
  cursor: pointer;
  transition: background 0.12s, color 0.12s;
}
.lv-icon-btn:hover { background: var(--surface-3); color: var(--text); }
.lv-icon-btn-danger:hover { background: var(--danger-soft); color: var(--danger); }
.lv-body { flex: 1; overflow: auto; padding: 4px 24px 24px; }
.lv-section { padding: 18px 0; border-bottom: 1px solid var(--border); }
.lv-section:last-child { border-bottom: none; }
.lv-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: 12px;
}
.lv-count { font-weight: 400; color: var(--text-muted); font-size: 11.5px; }
.lv-title-actions { display: inline-flex; gap: 6px; }
.lv-hint { margin-top: 10px; font-size: 11.5px; line-height: 1.6; color: var(--text-2); }
.lv-current {
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  padding: 13px 14px;
  margin-bottom: 10px;
}
.lv-current-name { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 600; color: var(--text); }
.lv-current-code { font-family: var(--mono); font-size: 11px; color: var(--text-muted); margin-top: 5px; }
.lv-pending {
  margin-top: 9px;
  font-size: 11.5px;
  color: var(--warning);
  background: var(--warning-soft);
  padding: 6px 9px;
  border-radius: var(--radius-sm);
}
.lv-rollback { width: 100%; }
.lv-btn {
  height: 30px;
  padding: 0 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface);
  color: var(--text-2);
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}
.lv-btn:hover { background: var(--surface-3); color: var(--text); }
.lv-btn:disabled { opacity: 0.5; cursor: default; }
.lv-btn-small { height: 26px; padding: 0 9px; font-size: 11.5px; }
.lv-btn-primary { background: var(--primary); border-color: var(--primary); color: #fff; }
.lv-btn-primary:hover { background: var(--primary-600); border-color: var(--primary-600); color: #fff; }
.lv-btn-quiet { background: var(--surface-2); border-color: var(--border); }
.lv-upload {
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px;
  margin-bottom: 14px;
  background: var(--surface-2);
}
.lv-field-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-bottom: 10px; }
.lv-field { display: flex; flex-direction: column; gap: 5px; }
.lv-field span { font-size: 11px; color: var(--text-muted); }
.lv-input, .lv-textarea {
  width: 100%;
  box-sizing: border-box;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  color: var(--text);
  font-family: inherit;
  font-size: 12px;
  padding: 7px 9px;
  outline: none;
  transition: border-color 0.12s, box-shadow 0.12s;
}
.lv-input:focus, .lv-textarea:focus { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary-soft); }
.lv-textarea { margin-top: 10px; resize: vertical; font-family: var(--mono); font-size: 11px; }
.lv-drop {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 14px;
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface);
  cursor: pointer;
  transition: border-color 0.12s, background 0.12s;
}
.lv-drop:hover { border-color: var(--primary); background: var(--primary-soft); }
.lv-file { position: absolute; inset: 0; opacity: 0; cursor: pointer; }
.lv-drop-title { font-size: 12px; color: var(--text); font-weight: 500; }
.lv-drop-sub { font-size: 11px; color: var(--text-muted); }
.lv-upload-foot { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; }
.lv-link { background: none; border: none; color: var(--primary); font-family: inherit; font-size: 11.5px; cursor: pointer; padding: 0; }
.lv-link:hover { text-decoration: underline; }
.lv-result { margin-top: 10px; padding: 9px 11px; border-radius: var(--radius-sm); background: var(--surface-3); font-size: 11.5px; color: var(--text-2); }
.lv-errors { margin: 6px 0 0; padding-left: 16px; max-height: 110px; overflow: auto; color: var(--danger); }
.lv-empty { padding: 26px 8px; text-align: center; color: var(--text-muted); font-size: 12px; }
.lv-list { display: flex; flex-direction: column; gap: 6px; }
.lv-version {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  transition: border-color 0.12s, background 0.12s;
}
.lv-version:hover { border-color: var(--border-strong); background: var(--surface-2); }
.lv-version-name { display: flex; align-items: center; gap: 7px; font-size: 13px; font-weight: 500; color: var(--text); }
.lv-version-meta { display: flex; gap: 10px; margin-top: 5px; font-size: 11px; color: var(--text-muted); }
.lv-version-meta code { font-family: var(--mono); }
.lv-version-actions { display: flex; align-items: center; gap: 4px; flex-shrink: 0; }
.lv-badge { font-size: 10px; padding: 2px 6px; border-radius: 3px; font-weight: 500; }
.lv-badge-active { background: var(--success-soft); color: var(--success); }
.lv-badge-pending { background: var(--warning-soft); color: var(--warning); }
.lv-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 24px;
  border-top: 1px solid var(--border);
  font-size: 11px;
  color: var(--text-muted);
}
.lv-confirm-mask {
  position: absolute;
  inset: 0;
  z-index: 2;
  background: color-mix(in srgb, var(--bg) 60%, transparent);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}
.lv-confirm {
  width: 100%;
  max-width: 390px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  padding: 20px;
}
.lv-confirm h3 { margin: 0 0 8px; font-size: 15px; font-weight: 600; }
.lv-confirm p { margin: 0; font-size: 12.5px; line-height: 1.6; color: var(--text-2); }
.lv-warning { margin-top: 10px; padding: 7px 9px; font-size: 11.5px; color: var(--warning); background: var(--warning-soft); border-radius: var(--radius-sm); }
.lv-confirm-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 18px; }
.lv-fade-enter-active, .lv-fade-leave-active { transition: opacity 0.16s ease-out; }
.lv-fade-enter-active .lv-panel, .lv-fade-leave-active .lv-panel { transition: transform 0.2s cubic-bezier(0.22, 0.61, 0.36, 1); }
.lv-fade-enter-from, .lv-fade-leave-to { opacity: 0; }
.lv-fade-enter-from .lv-panel, .lv-fade-leave-to .lv-panel { transform: translateX(24px); }
</style>
