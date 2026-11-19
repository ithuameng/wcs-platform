<template>
  <div class="log-page">
    <!-- ===== 工具栏 ===== -->
    <div class="toolbar">
      <div class="tb-row">
        <span class="dir-label" :title="dir">{{ dir || "日志目录未配置" }}</span>
        <span class="tb-gap" />
        <button class="btn" :disabled="loadingFiles" title="重新加载" @click="loadFiles">
          <RefreshCw :size="13" :class="{ spinning: loadingFiles }" />
        </button>
      </div>
      <div v-if="errorMsg" class="error-line"><AlertCircle :size="13" /> {{ errorMsg }}</div>
    </div>

    <!-- ===== 文件列表 ===== -->
    <div class="file-list">
      <div v-if="!files.length && !loadingFiles" class="file-empty">日志目录为空或不可读</div>
      <div v-for="f in files" :key="f.name" class="file-row">
        <div class="file-info">
          <span class="file-name">{{ f.name }}</span>
          <span class="file-meta">{{ formatSize(f.size) }} · {{ formatTime(f.lastModified) }}{{ f.gz ? " · 归档" : "" }}</span>
        </div>
        <button class="btn" :disabled="downloading === f.name" @click="download(f)">
          <Download :size="13" />
          <span>{{ downloading === f.name ? "下载中..." : "下载" }}</span>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from "vue";
import { RefreshCw, Download, AlertCircle } from "lucide-vue-next";
import { getLogFiles, downloadLogFile, type LogFileMeta } from "@/api/ops";

const files = ref<LogFileMeta[]>([]);
const dir = ref("");
const loadingFiles = ref(false);
const errorMsg = ref("");
const downloading = ref("");

async function loadFiles() {
  loadingFiles.value = true;
  errorMsg.value = "";
  try {
    const res = await getLogFiles();
    files.value = res.files || [];
    dir.value = res.dir || "";
  } catch (e: any) {
    errorMsg.value = errText(e, "无法读取日志目录");
  } finally {
    loadingFiles.value = false;
  }
}

async function download(f: LogFileMeta) {
  if (downloading.value) return;
  downloading.value = f.name;
  try {
    const blob = await downloadLogFile(f.name);
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = f.name;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 3000);
  } catch (e: any) {
    errorMsg.value = errText(e, "下载失败");
  } finally {
    downloading.value = "";
  }
}

function formatSize(bytes: number) {
  if (!bytes) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let i = 0;
  let v = bytes;
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024;
    i++;
  }
  return `${v.toFixed(i === 0 ? 0 : 1)} ${units[i]}`;
}

function formatTime(ms: number) {
  if (!ms) return "";
  const d = new Date(ms);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}

function errText(e: any, fallback: string): string {
  return e?.response?.data?.message || e?.message || fallback;
}

onMounted(loadFiles);
</script>

<style scoped>
.log-page {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

/* ===== 工具栏 ===== */
.toolbar {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.tb-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.tb-gap {
  flex: 1;
}
.dir-label {
  font-size: 12px;
  color: var(--text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.error-line {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--danger);
}

/* ===== 文件列表 ===== */
.file-list {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
  max-height: 52vh;
  overflow-y: auto;
}
.file-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--border);
  background: var(--surface-2);
}
.file-row:last-child {
  border-bottom: none;
}
.file-row:hover {
  background: var(--surface-3);
}
.file-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.file-name {
  font-family: var(--mono);
  font-size: 12.5px;
  color: var(--text);
  word-break: break-all;
}
.file-meta {
  font-size: 11.5px;
  color: var(--text-muted);
}
.file-empty {
  padding: 24px;
  text-align: center;
  font-size: 12.5px;
  color: var(--text-muted);
}

.spinning {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
