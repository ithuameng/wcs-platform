<template>
  <div class="update-page">
    <!-- ===== 页面标题（原弹框头部内容，页面化后移到这里） ===== -->
    <div class="page-head">
      <div class="page-title"><Package :size="16" /> 服务更新</div>
      <div class="page-sub">上传新的 jar 包 → 原子替换旧包 → 自动重启服务，全程无需登录服务器。</div>
    </div>

    <!-- ===== 当前配置 ===== -->
    <div class="card info-card">
      <div class="info-title">
        <Server :size="15" />
        <span>当前更新配置</span>
        <RefreshButton :loading="infoLoading" :disabled="busy" label="" @click="loadInfo" class="info-refresh" />
      </div>
      <div v-if="infoError" class="info-error">
        <AlertCircle :size="14" /> {{ infoError }}
      </div>
      <div v-else-if="info" class="info-grid">
        <div class="info-item">
          <span class="info-label">目标文件</span>
          <span class="info-value mono">{{ info.name || "未配置" }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">功能状态</span>
          <span class="info-value" :class="info.enabled ? 'ok' : 'warn'">
            {{ info.enabled ? "已启用" : "已禁用（upload.enabled=false）" }}
          </span>
        </div>
        <div class="info-item wide">
          <span class="info-label">部署目录</span>
          <span class="info-value mono" :class="{ bad: !info.jarDirExists }">
            {{ info.jarDir || "未配置" }}
            <span v-if="!info.jarDirExists" class="tag-bad">不存在</span>
          </span>
        </div>
        <div class="info-item wide">
          <span class="info-label">重启脚本</span>
          <span class="info-value mono" :class="{ bad: !info.scriptExists }">
            {{ info.scriptPath || "未配置" }}
            <span v-if="!info.scriptExists" class="tag-bad">不存在</span>
          </span>
        </div>
      </div>
      <div v-else class="info-loading">正在读取配置...</div>
    </div>

    <!-- ===== 上传区 ===== -->
    <div class="card upload-card">
      <div
        class="drop-zone"
        :class="{ dragging, disabled: busy || !canUpload }"
        @dragover.prevent="onDragOver"
        @dragleave.prevent="dragging = false"
        @drop.prevent="onDrop"
        @click="openPicker"
      >
        <input
          ref="fileInput"
          type="file"
          accept=".jar"
          class="file-input"
          @change="onFileChoose"
        />
        <template v-if="!file">
          <div class="drop-icon"><Upload :size="30" /></div>
          <div class="drop-title">拖拽 jar 包到此处，或点击选择文件</div>
          <div class="drop-hint">
            文件名必须为 <b class="mono">{{ info?.name || "wcs-app.jar" }}</b>，仅支持 .jar
          </div>
        </template>
        <template v-else>
          <div class="drop-icon file"><FileArchive :size="30" /></div>
          <div class="drop-title mono">{{ file.name }}</div>
          <div class="drop-hint">{{ formatSize(file.size) }}</div>
          <div v-if="!fileNameOk" class="name-warn">
            <AlertCircle :size="13" /> 文件名不匹配，需重命名为 {{ info?.name }}
          </div>
        </template>
      </div>

      <!-- 进度条 -->
      <div v-if="phase === 'uploading'" class="progress-wrap">
        <div class="progress-bar">
          <div class="progress-inner" :style="{ width: progress + '%' }" />
        </div>
        <span class="progress-text">{{ progress }}%</span>
      </div>

      <!-- 操作按钮 -->
      <div class="actions">
        <button
          class="btn btn-primary"
          :disabled="!file || !canUpload || busy || !fileNameOk"
          @click="startUpload"
        >
          <Loader2 v-if="busy" :size="14" class="spinning" />
          <Upload v-else :size="14" />
          {{ busy ? "处理中..." : "开始更新" }}
        </button>
        <button class="btn" :disabled="busy || !file" @click="reset">重置</button>
      </div>
    </div>

    <!-- ===== 执行状态 ===== -->
    <div v-if="phase !== 'idle'" class="card status-card" :class="phase">
      <div class="status-head">
        <Loader2 v-if="phase === 'uploading' || phase === 'waiting'" :size="16" class="spinning" />
        <CheckCircle v-else-if="phase === 'done'" :size="16" />
        <AlertCircle v-else :size="16" />
        <span>
          <template v-if="phase === 'uploading'">正在上传 jar 包...</template>
          <template v-else-if="phase === 'waiting'">
            服务重启中，已等待 {{ waitSeconds }} 秒（最长 {{ WAIT_LIMIT }} 秒）
          </template>
          <template v-else-if="phase === 'done'">更新完成</template>
          <template v-else>更新失败</template>
        </span>
      </div>
      <div v-if="message" class="status-msg">{{ message }}</div>
      <div class="steps">
        <div class="step" :class="stepClass(1)">
          <span class="step-no">1</span>
          <span class="step-label">上传并替换 jar</span>
        </div>
        <div class="step-line" :class="stepClass(2)" />
        <div class="step" :class="stepClass(2)">
          <span class="step-no">2</span>
          <span class="step-label">执行重启脚本</span>
        </div>
        <div class="step-line" :class="stepClass(3)" />
        <div class="step" :class="stepClass(3)">
          <span class="step-no">3</span>
          <span class="step-label">健康检查恢复</span>
        </div>
      </div>
    </div>

    <!-- ===== 注意事项 ===== -->
    <div class="card tips-card">
      <div class="tips-title"><Terminal :size="14" /> 使用说明</div>
      <ul>
        <li>上传成功后服务自动重启，页面会短暂失联，约 10~30 秒后自动恢复，请勿重复上传。</li>
        <li>jar 文件名必须与「目标文件」一致（默认 <b class="mono">wcs-app.jar</b>），否则会被拒绝。</li>
        <li>若长时间停留在「服务重启中」，请到服务器执行 <b class="mono">./start.sh status</b> 并查看 <b class="mono">logs/console.log</b>。</li>
        <li>重启依赖服务器上的 <b class="mono">start.sh</b>（项目 <b class="mono">scripts/start.sh</b> 可拷贝），首次使用前先手动执行 <b class="mono">./start.sh restart</b> 验证。</li>
      </ul>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from "vue";
import {
  Package,
  Upload,
  FileArchive,
  CheckCircle,
  AlertCircle,
  Loader2,
  Server,
  Terminal,
} from "lucide-vue-next";
import RefreshButton from "@/components/RefreshButton.vue";
import http, { unwrap, getBackendOrigin } from "@/api/http";

const emit = defineEmits<{
  (e: "busy", value: boolean): void;
}>();

interface UpdateInfo {
  enabled: boolean;
  name: string;
  jarDir: string;
  scriptPath: string;
  jarDirExists: boolean;
  scriptExists: boolean;
}

type Phase = "idle" | "uploading" | "waiting" | "done" | "error";

const WAIT_LIMIT = 180;

const info = ref<UpdateInfo | null>(null);
const infoError = ref("");
const infoLoading = ref(false);

const file = ref<File | null>(null);
const dragging = ref(false);
const phase = ref<Phase>("idle");
const progress = ref(0);
const message = ref("");
const waitSeconds = ref(0);

const fileInput = ref<HTMLInputElement | null>(null);

const busy = computed(() => phase.value === "uploading" || phase.value === "waiting");
const canUpload = computed(() => info.value?.enabled !== false);
const fileNameOk = computed(
  () => !file.value || !info.value?.name || file.value.name === info.value.name
);

let healthTimer: ReturnType<typeof setInterval> | null = null;

async function loadInfo() {
  infoLoading.value = true;
  try {
    info.value = await unwrap<UpdateInfo>(await http.get("/update/info"));
    infoError.value = "";
  } catch (e: any) {
    infoError.value = e?.message || "无法连接后端服务";
  } finally {
    infoLoading.value = false;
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

function openPicker() {
  if (busy.value || !canUpload.value) return;
  fileInput.value?.click();
}

function onDragOver() {
  if (busy.value || !canUpload.value) return;
  dragging.value = true;
}

function onDrop(e: DragEvent) {
  dragging.value = false;
  if (busy.value || !canUpload.value) return;
  const f = e.dataTransfer?.files?.[0];
  if (f) acceptFile(f);
}

function onFileChoose(e: Event) {
  const f = (e.target as HTMLInputElement).files?.[0];
  if (f) acceptFile(f);
  (e.target as HTMLInputElement).value = "";
}

function acceptFile(f: File) {
  if (!f.name.toLowerCase().endsWith(".jar")) {
    phase.value = "error";
    message.value = "只支持 .jar 文件";
    return;
  }
  file.value = f;
  phase.value = "idle";
  progress.value = 0;
  waitSeconds.value = 0;
  message.value = "";
}

async function startUpload() {
  if (!file.value || busy.value) return;
  if (info.value?.name && file.value.name !== info.value.name) {
    phase.value = "error";
    message.value = `文件名必须为 ${info.value.name}，当前为 ${file.value.name}`;
    return;
  }

  const fd = new FormData();
  fd.append("file", file.value);

  phase.value = "uploading";
  progress.value = 0;
  message.value = "";

  try {
    await unwrap(
      await http.post("/update/upload", fd, {
        timeout: 0, // 大文件上传不设超时
        onUploadProgress: (evt: any) => {
          if (evt.total) {
            progress.value = Math.round((evt.loaded / evt.total) * 100);
          }
        },
      })
    );
    progress.value = 100;
    message.value = "上传成功，等待服务重启...";
    startWaitRestart();
  } catch (e: any) {
    phase.value = "error";
    if (e?.response?.status === 413) {
      // 413 由 Nginx 返回，请求未到达后端，也不会触发重启
      message.value =
        "文件超过了 Nginx 允许的上传大小（413）。请在服务器 Nginx 配置中为该站点添加 client_max_body_size 200m; 后执行 nginx -s reload 重试。";
    } else {
      message.value =
        (e?.message || "上传失败") + "。若服务已开始重启，请稍后刷新页面确认结果。";
    }
  }
}

function startWaitRestart() {
  phase.value = "waiting";
  waitSeconds.value = 0;
  stopHealthTimer();
  healthTimer = setInterval(checkHealth, 2000);
  checkHealth();
}

async function checkHealth() {
  waitSeconds.value += 2;
  try {
    const r = await fetch(`${getBackendOrigin()}/actuator/health`, { cache: "no-store" });
    if (r.ok) {
      const data = await r.json();
      if (data?.status === "UP") {
        stopHealthTimer();
        phase.value = "done";
        message.value = "服务已重启完成，可继续使用。";
        setTimeout(loadInfo, 1000);
        return;
      }
    }
  } catch {
    // 重启过程中连接失败属于正常现象
  }
  if (waitSeconds.value >= WAIT_LIMIT) {
    stopHealthTimer();
    phase.value = "error";
    message.value = `等待超时（${WAIT_LIMIT} 秒），请到服务器执行 ./start.sh status 确认服务状态。`;
  }
}

function stopHealthTimer() {
  if (healthTimer) {
    clearInterval(healthTimer);
    healthTimer = null;
  }
}

function reset() {
  if (busy.value) return;
  file.value = null;
  phase.value = "idle";
  progress.value = 0;
  waitSeconds.value = 0;
  message.value = "";
}

function stepClass(no: number) {
  const p = phase.value;
  if (p === "error") return "step-error";
  if (no === 1) return p === "idle" ? "" : "step-active";
  if (no === 2) return p === "waiting" ? "step-active" : p === "done" ? "step-done" : "";
  return p === "done" ? "step-done" : "";
}

// 上传/重启期间通知父级锁定弹框（禁止关闭，避免中途丢状态）
watch(busy, v => emit("busy", v), { immediate: true });

onMounted(() => {
  loadInfo();
});

onUnmounted(() => {
  stopHealthTimer();
  emit("busy", false);
});
</script>

<style scoped>
.update-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: 100%;
}

/* ===== 页面标题 ===== */
.page-head {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
}
.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
}
.page-title svg { color: var(--primary); }
.page-sub {
  font-size: 12.5px;
  color: var(--text-muted);
  line-height: 1.5;
}

/* ===== 配置信息 ===== */
.info-card {
  padding: 14px 18px;
}
.info-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: 10px;
}
.info-refresh {
  margin-left: auto;
  padding: 3px 7px;
}
.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 24px;
}
.info-item {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
}
/* 长路径独占整行，避免被两列布局挤成省略号 */
.info-item.wide {
  grid-column: 1 / -1;
}
.info-label {
  font-size: 12px;
  color: var(--text-muted);
  flex-shrink: 0;
  width: 62px;
}
.info-value {
  font-size: 12.5px;
  color: var(--text);
  min-width: 0;
  line-height: 1.55;
  overflow-wrap: anywhere;
  word-break: break-all;
}
.info-value.ok {
  color: var(--success);
  font-weight: 600;
}
.info-value.warn {
  color: var(--warning);
  font-weight: 600;
}
.info-value.bad {
  color: var(--danger);
}
.tag-bad {
  display: inline-flex;
  align-items: center;
  padding: 1px 7px;
  border: 1px solid color-mix(in srgb, var(--danger) 30%, transparent);
  border-radius: var(--radius-sm);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  margin-left: 4px;
  white-space: nowrap;
}
.info-error {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--danger);
}
.info-loading {
  font-size: 12.5px;
  color: var(--text-muted);
}
.mono {
  font-family: var(--mono);
}

/* ===== 上传区 ===== */
.upload-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 16px 18px;
}
.drop-zone {
  position: relative;
  flex: 1;
  min-height: 180px;
  border: 1.5px dashed var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
  padding: 28px 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition: all 0.18s ease;
}
.drop-zone:hover {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.drop-zone.dragging {
  border-color: var(--primary);
  background: var(--primary-soft);
  transform: scale(1.005);
}
.drop-zone.disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
.file-input {
  display: none;
}
.drop-icon {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  color: var(--primary);
  background: var(--primary-soft);
  margin-bottom: 2px;
}
.drop-icon.file {
  color: var(--accent);
  background: var(--accent-soft);
}
.drop-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text);
  word-break: break-all;
  text-align: center;
}
.drop-hint {
  font-size: 12px;
  color: var(--text-muted);
}
.name-warn {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--danger);
  font-weight: 600;
}

.progress-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
}
.progress-bar {
  flex: 1;
  height: 5px;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  overflow: hidden;
}
.progress-inner {
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--primary), var(--accent));
  transition: width 0.2s ease;
}
.progress-text {
  font-size: 12px;
  font-family: var(--mono);
  color: var(--text-2);
  width: 40px;
  text-align: right;
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: auto;
  padding-top: 14px;
}

/* ===== 状态卡 ===== */
.status-card {
  padding: 14px 18px;
  border-left: 3px solid var(--border-strong);
}
.status-card.uploading,
.status-card.waiting {
  border-left-color: var(--primary);
}
.status-card.done {
  border-left-color: var(--success);
}
.status-card.error {
  border-left-color: var(--danger);
}
.status-head {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.status-card.uploading .status-head,
.status-card.waiting .status-head {
  color: var(--primary);
}
.status-card.done .status-head {
  color: var(--success);
}
.status-card.error .status-head {
  color: var(--danger);
}
.status-msg {
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--text-2);
  line-height: 1.55;
}
.steps {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
}
.step {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12px;
  color: var(--text-muted);
}
.step-no {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 11px;
  font-weight: 600;
  background: var(--surface-3);
  color: var(--text-muted);
  transition: all 0.2s;
}
.step.step-active {
  color: var(--primary);
  font-weight: 600;
}
.step.step-active .step-no {
  background: var(--primary);
  color: #fff;
}
.step.step-done {
  color: var(--success);
  font-weight: 600;
}
.step.step-done .step-no {
  background: var(--success);
  color: #fff;
}
.step.step-error {
  color: var(--danger);
}
.step-line {
  flex: 1;
  height: 1.5px;
  background: var(--border);
  border-radius: 2px;
}
.step-line.step-done {
  background: var(--success);
}
.step-line.step-active {
  background: var(--primary);
}

/* ===== 说明 ===== */
.tips-card {
  padding: 14px 18px;
}
.tips-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-2);
  margin-bottom: 8px;
}
.tips-card ul {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.tips-card li {
  font-size: 12.5px;
  color: var(--text-2);
  line-height: 1.55;
}
.tips-card b.mono {
  color: var(--text);
}

/* ===== 移动端适配 ===== */
@media (max-width: 640px) {
  .info-grid {
    grid-template-columns: 1fr !important;
  }
}
</style>
