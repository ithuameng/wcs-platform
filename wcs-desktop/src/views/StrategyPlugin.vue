<template>
  <div class="sp-page">
    <!-- ===== 统计横幅 ===== -->
    <div class="stats-row">
      <div class="stat-item">
        <div class="stat-num">{{ stats.jarCount }}</div>
        <div class="stat-label">已安装插件</div>
      </div>
      <div class="stat-item stat-loaded">
        <div class="stat-num">{{ stats.loadedCount }}</div>
        <div class="stat-label">已加载</div>
      </div>
      <div class="stat-item stat-strategy">
        <div class="stat-num">{{ stats.strategyCount }}</div>
        <div class="stat-label">策略总数</div>
      </div>
      <div class="stat-item stat-dir">
        <div class="stat-path" :title="pluginDir">{{ pluginDir }}</div>
        <div class="stat-label">插件目录</div>
      </div>
    </div>

    <!-- ===== 工具栏 ===== -->
    <div class="toolbar">
      <span class="toolbar-tip">上传策略 Jar 后立即热加载，无需重启应用</span>
      <div class="toolbar-right">
        <button class="btn btn-primary" @click="downloadCode" :disabled="downloading">
          <Download :size="14" :class="{ spinning: downloading }" /> 下载模板
        </button>
        <button class="btn btn-ghost" @click="loadData" :disabled="loading">
          <RefreshCw :size="14" :class="{ spinning: loading }" /> 刷新
        </button>
        <button class="btn btn-warning" @click="doReloadAll" :disabled="reloading">
          <RotateCcw :size="14" :class="{ spinning: reloading }" /> 重新扫描全部
        </button>
      </div>
    </div>

    <!-- ===== 上传区 ===== -->
    <div
      class="upload-zone"
      :class="{ dragging }"
      @click="fileInput?.click()"
      @dragover.prevent="dragging = true"
      @dragleave.prevent="dragging = false"
      @drop.prevent="onDrop"
    >
      <input
        ref="fileInput"
        type="file"
        accept=".jar"
        class="file-input"
        @change="onFileChange"
      />
      <div class="upload-icon"><PackagePlus :size="26" /></div>
      <div class="upload-title" v-if="!uploading">点击或拖拽上传策略 Jar</div>
      <div class="upload-title" v-else>正在上传并热加载...</div>
      <div class="upload-sub" v-if="!uploading">支持 .jar 文件，最大 50MB，上传后自动扫描并注册策略</div>
      <div class="upload-sub" v-else>{{ uploadingFile }}</div>
    </div>

    <!-- ===== 插件列表 ===== -->
    <div class="section-title">已安装插件</div>

    <div v-if="loading" class="empty-state">
      <Loader2 :size="20" class="spinning" /> 加载中...
    </div>

    <div v-else-if="jars.length === 0" class="empty-state">暂无插件，请上传策略 Jar</div>

    <div v-else class="jar-list">
      <div v-for="jar in jars" :key="jar.name" class="jar-card">
        <!-- 卡片头 -->
        <div class="jar-header">
          <div class="jar-title">
            <div class="jar-icon" :class="{ warn: !jar.loaded }">
              <Boxes :size="16" />
            </div>
            <div class="jar-name">
              <span class="jar-filename">{{ jar.name }}</span>
              <span class="jar-size">{{ formatSize(jar.size) }}</span>
            </div>
          </div>
          <span class="load-badge" :class="jar.loaded ? 'badge-on' : 'badge-off'">
            {{ jar.loaded ? '已加载' : '未加载' }}
          </span>
        </div>

        <!-- 策略列表 -->
        <div class="jar-strategies" v-if="jar.strategies.length">
          <div v-for="s in jar.strategies" :key="s.name" class="strategy-row">
            <div class="strategy-main">
              <span class="strategy-name">{{ s.displayName || s.name }}</span>
              <span class="strategy-code">{{ s.name }}</span>
            </div>
            <div class="strategy-tags">
              <span v-if="s.taskType" class="tag tag-type">{{ s.taskType }}</span>
              <span v-if="s.stepCount" class="tag">{{ s.stepCount }} 步</span>
              <span v-if="s.needsLatent" class="tag tag-latent">潜伏</span>
              <span v-if="s.needsCarry" class="tag tag-carry">搬运</span>
            </div>
          </div>
        </div>
        <div v-else class="jar-no-strategy">Jar 中没有识别到合法策略</div>

        <!-- 操作 -->
        <div class="jar-actions">
          <button class="btn btn-ghost btn-sm" @click="reloadJar(jar.name)" :disabled="busyJar === jar.name">
            <RefreshCw :size="13" :class="{ spinning: busyJar === jar.name }" /> 重载
          </button>
          <button class="btn btn-danger btn-sm" @click="removeJar(jar.name)" :disabled="busyJar === jar.name">
            <Trash2 :size="13" /> 删除
          </button>
        </div>
      </div>
    </div>

    <!-- ===== 提示条 ===== -->
    <transition name="toast">
      <div v-if="toast.show" class="toast" :class="toast.type">
        {{ toast.message }}
      </div>
    </transition>

    <ConfirmModal
      :open="confirmOpen"
      :title="confirmTitle"
      :message="confirmMessage"
      :danger="confirmDanger"
      :confirm-text="confirmOkText"
      :busy="confirmBusy"
      @update:open="confirmOpen = $event"
      @confirm="onOk"
      @cancel="onCancel"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from "vue";
import { RefreshCw, RotateCcw, Trash2, Boxes, PackagePlus, Loader2, Download } from "lucide-vue-next";
import {
  getPluginList,
  uploadPlugin,
  reloadAllPlugins,
  reloadPluginJar,
  deletePluginJar,
  downloadTemplate,
} from "@/api/plugin";
import type { PluginJarInfo } from "@/api/plugin";
import ConfirmModal from "@/components/ConfirmModal.vue";
import { useConfirm } from "@/composables/useConfirm";

// ==================== 状态 ====================
const loading = ref(false);
const reloading = ref(false);
const uploading = ref(false);
const downloading = ref(false);
const uploadingFile = ref("");
const dragging = ref(false);
const fileInput = ref<HTMLInputElement | null>(null);
const busyJar = ref("");
const pluginDir = ref("");
const jars = ref<PluginJarInfo[]>([]);

// ==================== 统计 ====================
const stats = computed(() => ({
  jarCount: jars.value.length,
  loadedCount: jars.value.filter((j) => j.loaded).length,
  strategyCount: jars.value.reduce((acc, j) => acc + j.strategies.length, 0),
}));

// ==================== 提示 ====================
const toast = reactive({ show: false, message: "", type: "ok" as "ok" | "err" });
let toastTimer: ReturnType<typeof setTimeout> | null = null;

function notify(message: string, type: "ok" | "err" = "ok") {
  toast.message = message;
  toast.type = type;
  toast.show = true;
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toast.show = false; }, 3500);
}

// ==================== 确认框 ====================
const confirm = useConfirm();
const {
  open: confirmOpen,
  title: confirmTitle,
  message: confirmMessage,
  danger: confirmDanger,
  confirmText: confirmOkText,
  busy: confirmBusy,
  onOk,
  onCancel,
} = confirm;

// ==================== 数据加载 ====================
async function loadData() {
  loading.value = true;
  try {
    const data = await getPluginList();
    pluginDir.value = data.pluginDir;
    jars.value = data.jars;
  } catch (e: any) {
    notify("加载插件列表失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    loading.value = false;
  }
}

// ==================== 上传 ====================
function onDrop(e: DragEvent) {
  dragging.value = false;
  const file = e.dataTransfer?.files?.[0];
  if (file) doUpload(file);
}

function onFileChange(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input.files?.[0];
  if (file) doUpload(file);
  input.value = "";
}

async function doUpload(file: File) {
  if (!file.name.toLowerCase().endsWith(".jar")) {
    notify("仅支持上传 .jar 文件", "err");
    return;
  }
  if (file.size > 50 * 1024 * 1024) {
    notify("文件大小超过限制（50MB）", "err");
    return;
  }
  uploading.value = true;
  uploadingFile.value = file.name;
  try {
    const res = await uploadPlugin(file);
    notify(`上传成功，已加载 ${res.strategies.length} 个策略`);
    await loadData();
  } catch (e: any) {
    notify("上传失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    uploading.value = false;
  }
}

// ==================== 操作 ====================
async function downloadCode() {
  downloading.value = true;
  try {
    await downloadTemplate();
    notify("已开始下载策略开发模板");
  } catch (e: any) {
    notify("下载模板失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    downloading.value = false;
  }
}

async function doReloadAll() {
  reloading.value = true;
  try {
    const res = await reloadAllPlugins();
    notify(`已重新扫描插件目录，加载 ${res.strategies.length} 个策略`);
    await loadData();
  } catch (e: any) {
    notify("重载失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    reloading.value = false;
  }
}

async function reloadJar(name: string) {
  busyJar.value = name;
  try {
    const res = await reloadPluginJar(name);
    notify(`插件 ${name} 已重载，加载 ${res.strategies.length} 个策略`);
    await loadData();
  } catch (e: any) {
    notify("重载失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    busyJar.value = "";
  }
}

async function removeJar(name: string) {
  const ok = await confirm.confirm({
    title: "删除插件",
    message: `确定卸载并删除插件 ${name} 吗？\n删除后其中包含的策略将不可用。`,
    danger: true,
    confirmText: "删除",
  });
  if (!ok) return;
  busyJar.value = name;
  try {
    await deletePluginJar(name);
    notify(`插件 ${name} 已删除`);
    await loadData();
  } catch (e: any) {
    notify("删除失败: " + (e?.message || "请检查后端服务"), "err");
  } finally {
    busyJar.value = "";
  }
}

// ==================== 工具 ====================
function formatSize(bytes: number): string {
  if (bytes < 1024) return bytes + " B";
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB";
  return (bytes / (1024 * 1024)).toFixed(2) + " MB";
}

// ==================== 生命周期 ====================
onMounted(loadData);
</script>

<style scoped>
/* ===== 页面 ===== */
.sp-page {
  padding: 16px 0;
  height: 100%;
  overflow: auto;
}

/* ===== 统计 ===== */
.stats-row {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}
.stat-item {
  flex: 1;
  padding: 14px 18px;
  border-radius: 10px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  min-width: 0;
}
.stat-num {
  font-size: 28px;
  font-weight: 700;
  color: var(--text);
}
.stat-label {
  font-size: 12px;
  color: var(--text-muted);
  margin-top: 2px;
}
.stat-loaded .stat-num { color: var(--success); }
.stat-strategy .stat-num { color: var(--primary); }
.stat-dir .stat-path {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.stat-dir .stat-label { margin-top: 4px; }

/* ===== 工具栏 ===== */
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.toolbar-tip {
  font-size: 12px;
  color: var(--text-muted);
}
.toolbar-right {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

/* ===== 按钮 ===== */
.btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  border: 1px solid var(--border);
  transition: 0.15s;
  white-space: nowrap;
}
.btn:disabled { opacity: 0.6; cursor: not-allowed; }
.btn-sm { padding: 4px 10px; font-size: 12px; }
.btn-primary { background: var(--primary); color: #fff; border-color: var(--primary); }
.btn-primary:hover { opacity: 0.9; }
.btn-ghost { background: var(--surface); color: var(--text); }
.btn-ghost:hover { background: var(--primary-soft); color: var(--primary); }
.btn-warning { background: var(--warning-soft); color: var(--warning); border-color: var(--warning); }
.btn-warning:hover { background: var(--warning-soft); filter: brightness(0.92); }
.btn-danger { background: var(--danger-soft); color: var(--danger); border-color: var(--danger); }
.btn-danger:hover { background: var(--danger-soft); filter: brightness(0.92); }

.spinning { animation: spin 1s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ===== 上传区 ===== */
.upload-zone {
  border: 2px dashed var(--border-strong);
  border-radius: 12px;
  padding: 28px 16px;
  margin-bottom: 22px;
  text-align: center;
  cursor: pointer;
  transition: 0.15s;
  background: var(--surface);
}
.upload-zone:hover, .upload-zone.dragging {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.file-input { display: none; }
.upload-icon {
  color: var(--primary);
  margin-bottom: 8px;
  display: flex;
  justify-content: center;
}
.upload-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
}
.upload-sub {
  font-size: 12px;
  color: var(--text-muted);
  margin-top: 4px;
}

/* ===== 插件列表 ===== */
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text);
  margin-bottom: 10px;
}
.jar-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.jar-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 14px 16px;
  transition: 0.15s;
}
.jar-card:hover { border-color: var(--border-strong); }

.jar-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.jar-title {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.jar-icon {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  background: var(--primary-soft);
  color: var(--primary);
}
.jar-icon.warn {
  background: var(--warning-soft);
  color: var(--warning);
}
.jar-name {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}
.jar-filename {
  font-size: 14px;
  font-weight: 700;
  color: var(--text);
  font-family: monospace;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.jar-size {
  font-size: 12px;
  color: var(--text-muted);
  flex-shrink: 0;
}
.load-badge {
  padding: 3px 10px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 500;
  flex-shrink: 0;
}
.badge-on { background: var(--success-soft); color: var(--success); }
.badge-off { background: var(--surface-2); color: var(--text-muted); }

.jar-strategies {
  border-top: 1px solid var(--border);
  padding-top: 6px;
}
.strategy-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 7px 0;
}
.strategy-row + .strategy-row { border-top: 1px dashed var(--border); }
.strategy-main {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}
.strategy-name { font-size: 13px; font-weight: 600; color: var(--text); }
.strategy-code { font-size: 12px; color: var(--text-muted); font-family: monospace; }
.strategy-tags { display: flex; gap: 4px; flex-wrap: wrap; }
.tag {
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  background: var(--surface-3);
  color: var(--text-2);
  white-space: nowrap;
}
.tag-type { background: var(--primary-soft); color: var(--primary); }
.tag-latent { background: color-mix(in srgb, var(--accent) 12%, transparent); color: var(--accent); }
.tag-carry { background: var(--warning-soft); color: var(--warning); }

.jar-no-strategy {
  padding: 10px 0;
  font-size: 12px;
  color: var(--text-muted);
  border-top: 1px solid var(--border);
}

.jar-actions {
  display: flex;
  gap: 8px;
  margin-top: 10px;
  justify-content: flex-end;
}

.empty-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 60px 0;
  color: var(--text-muted);
  font-size: 14px;
}

/* ===== 提示条 ===== */
.toast {
  position: fixed;
  top: 64px;
  right: 24px;
  z-index: 1000;
  padding: 10px 16px;
  border-radius: 8px;
  font-size: 13px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
  background: var(--surface);
  border: 1px solid var(--border-strong);
  color: var(--text);
  max-width: 420px;
}
.toast.ok { border-left: 3px solid var(--success); }
.toast.err { border-left: 3px solid var(--danger); }
.toast-enter-active, .toast-leave-active { transition: all 0.25s ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translateX(16px); }
</style>
