<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from "vue";
import { CircleHelp, Minus, Pencil, Plus, RefreshCw, Trash2 } from "lucide-vue-next";
import Modal from "@/components/Modal.vue";
import WcsLogo from "@/components/WcsLogo.vue";
import { getBackendOrigin } from "@/api/http";
import { toast } from "@/composables/useToast";
import { useDesktopUpdater, type UpdateStatus } from "@/composables/useDesktopUpdater";

const props = defineProps<{
  open: boolean;
  currentVersion: string;
  latestVersion: string;
  updateStatus: UpdateStatus;
}>();

const emit = defineEmits<{
  (e: "update:open", v: boolean): void;
}>();

const { manualCheck } = useDesktopUpdater();

const backendUrl = ref("");
const autoStartEnabled = ref(false);
const autoStartBusy = ref(false);
const editingBackend = ref(false);
const backendInput = ref("");
const backendBusy = ref(false);
const backendCustom = computed(() => {
  try {
    return !!localStorage.getItem("wcs-backend");
  } catch {
    return false;
  }
});

// ===== 界面缩放 =====
const ZOOM_MIN = 0.7;
const ZOOM_MAX = 1.5;
const ZOOM_STEP = 0.1;
const zoomFactor = ref(1);
const zoomBusy = ref(false);

async function loadZoom() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.getZoom !== "function") return;
  try {
    const res = await api.getZoom();
    if (res && res.ok) zoomFactor.value = clampZoomLocal(res.factor);
  } catch {
    // 读取失败保持 100%
  }
}

function clampZoomLocal(f: number) {
  const n = Number(f);
  if (!Number.isFinite(n)) return 1;
  return Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(n * 100) / 100));
}

async function setZoom(factor: number) {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.setZoom !== "function" || zoomBusy.value) return;
  zoomBusy.value = true;
  try {
    const res = await api.setZoom(clampZoomLocal(factor));
    if (res && res.ok) zoomFactor.value = clampZoomLocal(res.factor);
  } catch (e: any) {
    toast("error", e?.message || "设置界面缩放失败");
  } finally {
    zoomBusy.value = false;
  }
}

async function resetZoom() {
  await setZoom(1);
}

// ===== 下载缓存 =====
const cacheSize = ref(0);
const cacheCount = ref(0);
const cacheBusy = ref(false);

function formatSize(bytes: number) {
  const n = Number(bytes) || 0;
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  if (n < 1024 * 1024 * 1024) return `${(n / 1024 / 1024).toFixed(1)} MB`;
  return `${(n / 1024 / 1024 / 1024).toFixed(2)} GB`;
}

async function loadCacheInfo() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.getCacheInfo !== "function") return;
  try {
    const res = await api.getCacheInfo();
    if (res && res.ok) {
      cacheSize.value = Number(res.size) || 0;
      cacheCount.value = Number(res.count) || 0;
    }
  } catch {
    // 读取失败保持当前值
  }
}

async function clearCache() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.clearUpdateCache !== "function" || cacheBusy.value) return;
  cacheBusy.value = true;
  try {
    const res = await api.clearUpdateCache();
    if (res && res.ok) {
      const freed = Number(res.freed) || cacheSize.value;
      cacheSize.value = 0;
      cacheCount.value = 0;
      toast("success", freed > 0 ? `已清理下载缓存（${formatSize(freed)}）` : "下载缓存已清空");
    } else {
      toast("error", (res && res.message) || "清理下载缓存失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "清理下载缓存失败");
  } finally {
    cacheBusy.value = false;
  }
}

let offZoomChanged: (() => void) | null = null;
onMounted(() => {
  const api = (window as any).wcsDesktop;
  if (api && typeof api.onZoomChanged === "function") {
    offZoomChanged = api.onZoomChanged((f: number) => {
      zoomFactor.value = clampZoomLocal(f);
    });
  }
});
onUnmounted(() => {
  offZoomChanged?.();
  offZoomChanged = null;
});

function startEditBackend() {
  backendInput.value = getBackendOrigin() || "";
  editingBackend.value = true;
}

const connTesting = ref(false);

async function testBackendConnection() {
  if (connTesting.value) return;
  connTesting.value = true;
  const origin = getBackendOrigin();
  const target = origin ? `${origin}/` : `${location.origin}/api/`;
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), 4000);
  const start = performance.now();
  try {
    await fetch(target, { method: "GET", cache: "no-store", signal: controller.signal });
    const ms = Math.max(1, Math.round(performance.now() - start));
    toast("success", `连接成功 · ${ms} ms`);
  } catch {
    toast("error", "连接失败，请检查后端服务是否启动或地址是否正确");
  } finally {
    window.clearTimeout(timer);
    connTesting.value = false;
  }
}

async function saveBackend() {
  if (backendBusy.value) return;
  const raw = backendInput.value.trim().replace(/\/+$/, "");
  if (raw && !/^https?:\/\/[^\s/]+/i.test(raw)) {
    toast("error", "地址格式不正确，请输入如 http://192.168.1.10:8888");
    return;
  }
  backendBusy.value = true;
  try {
    if (raw) localStorage.setItem("wcs-backend", raw);
    else localStorage.removeItem("wcs-backend");
    const api = (window as any).wcsDesktop;
    if (api && typeof api.setBackendUrl === "function") {
      try {
        await api.setBackendUrl(raw);
      } catch {
        // 写主进程配置失败不影响运行期 localStorage 生效
      }
    }
    editingBackend.value = false;
    toast("success", raw ? "后端地址已保存，正在重新加载…" : "已恢复默认后端地址，正在重新加载…");
    setTimeout(() => window.location.reload(), 350);
  } finally {
    backendBusy.value = false;
  }
}

type CloseAction = "ask" | "tray" | "quit";
const closeAction = ref<CloseAction>("ask");
const closeActionBusy = ref(false);
const CLOSE_ACTION_OPTIONS: { value: CloseAction; label: string; hint: string }[] = [
  { value: "ask", label: "每次询问", hint: "点击窗口关闭按钮时弹出选择" },
  { value: "tray", label: "最小化到托盘", hint: "关闭后隐藏到系统托盘继续运行" },
  { value: "quit", label: "直接退出", hint: "关闭窗口时直接结束程序进程" },
];

function loadBackendUrl() {
  const origin = getBackendOrigin();
  backendUrl.value = origin || ((window as any).WCS_BACKEND_URL as string) || "未配置";
}

async function loadAutoStart() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.getAutoStart !== "function") return;
  try {
    const res = await api.getAutoStart();
    if (res && res.ok) autoStartEnabled.value = !!res.enabled;
  } catch {
    // 读取失败保持默认关闭
  }
}

async function loadCloseAction() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.getCloseAction !== "function") return;
  try {
    const res = await api.getCloseAction();
    if (res && res.ok && ["ask", "tray", "quit"].includes(res.action)) {
      closeAction.value = res.action;
    }
  } catch {
    // 读取失败保持默认“每次询问”
  }
}

async function setCloseAction(action: CloseAction) {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.setCloseAction !== "function" || closeActionBusy.value) return;
  if (closeAction.value === action) return;
  closeActionBusy.value = true;
  try {
    const res = await api.setCloseAction(action);
    if (res && res.ok) {
      closeAction.value = res.action;
      const opt = CLOSE_ACTION_OPTIONS.find((o) => o.value === res.action);
      toast("success", `关闭窗口行为已设为「${opt?.label ?? action}」`);
    } else {
      toast("error", (res && res.message) || "设置关闭行为失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "设置关闭行为失败");
  } finally {
    closeActionBusy.value = false;
  }
}

async function toggleAutoStart() {
  const api = (window as any).wcsDesktop;
  if (!api || typeof api.setAutoStart !== "function" || autoStartBusy.value) return;
  autoStartBusy.value = true;
  try {
    const res = await api.setAutoStart(!autoStartEnabled.value);
    if (res && res.ok) {
      autoStartEnabled.value = !!res.enabled;
      toast("success", autoStartEnabled.value ? "已开启开机自启" : "已关闭开机自启");
    } else {
      toast("error", (res && res.message) || "设置开机自启失败");
    }
  } catch (e: any) {
    toast("error", e?.message || "设置开机自启失败");
  } finally {
    autoStartBusy.value = false;
  }
}

async function handleCheckUpdate() {
  if (props.updateStatus === "checking") return;
  await manualCheck();
}

watch(
  () => props.open,
  (v) => {
    if (!v) return;
    loadBackendUrl();
    void loadAutoStart();
    void loadCloseAction();
    void loadZoom();
    void loadCacheInfo();
  }
);
</script>

<template>
  <Modal :open="open" :width="440" @update:open="emit('update:open', $event)">
    <template #title>
      <CircleHelp :size="15" />
      <span>帮助</span>
    </template>

    <div class="ab">
      <div class="ab-head">
        <div class="ab-logo"><WcsLogo :size="34" /></div>
        <div class="ab-head-copy">
          <div class="ab-name">智能仓储控制系统</div>
          <div class="ab-sub">
            WCS-Desktop
            <span class="ab-ver">v{{ currentVersion || "—" }}</span>
          </div>
        </div>
      </div>

      <div class="ab-list">
        <div v-if="!editingBackend" class="ab-row">
          <div class="ab-row-main">
            <span class="ab-label">
              后端地址
              <span v-if="backendCustom" class="ab-tag">自定义</span>
            </span>
            <span class="ab-value mono">{{ backendUrl }}</span>
          </div>
          <div class="ab-backend-ops">
            <button
              type="button"
              class="ab-action"
              :disabled="connTesting"
              @click="testBackendConnection"
            >
              <RefreshCw :size="13" :class="{ spinning: connTesting }" />
              <span>{{ connTesting ? "测试中…" : "测试连接" }}</span>
            </button>
            <button type="button" class="ab-action" @click="startEditBackend">
              <Pencil :size="13" />
              <span>修改</span>
            </button>
          </div>
        </div>
        <div v-else class="ab-row ab-row-edit">
          <span class="ab-label">后端地址</span>
          <input
            v-model="backendInput"
            class="ab-input mono"
            placeholder="http://192.168.1.10:8888"
            spellcheck="false"
            @keyup.enter="saveBackend"
            @keyup.esc="editingBackend = false"
          />
          <div class="ab-edit-acts">
            <button type="button" class="ab-action" :disabled="backendBusy" @click="editingBackend = false">
              取消
            </button>
            <button type="button" class="ab-action primary" :disabled="backendBusy" @click="saveBackend">
              {{ backendBusy ? "保存中…" : "保存" }}
            </button>
          </div>
          <span class="ab-desc ab-edit-hint">保存后应用会自动重新加载并连接新地址；清空则恢复默认地址。</span>
        </div>

        <div class="ab-row">
          <div class="ab-row-main">
            <span class="ab-label">界面缩放</span>
            <span class="ab-desc">快捷键 Ctrl + / - / 0，也可点击右侧按钮调整</span>
          </div>
          <div class="ab-zoom">
            <button
              type="button"
              class="ab-zoom-btn"
              title="缩小"
              :disabled="zoomBusy || zoomFactor <= ZOOM_MIN"
              @click="setZoom(zoomFactor - ZOOM_STEP)"
            >
              <Minus :size="13" />
            </button>
            <span class="ab-zoom-val mono">{{ Math.round(zoomFactor * 100) }}%</span>
            <button
              type="button"
              class="ab-zoom-btn"
              title="放大"
              :disabled="zoomBusy || zoomFactor >= ZOOM_MAX"
              @click="setZoom(zoomFactor + ZOOM_STEP)"
            >
              <Plus :size="13" />
            </button>
            <button
              type="button"
              class="ab-zoom-reset"
              :disabled="zoomBusy || zoomFactor === 1"
              @click="resetZoom"
            >
              重置
            </button>
          </div>
        </div>

        <div class="ab-row">
          <div class="ab-row-main">
            <span class="ab-label">开机自启</span>
            <span class="ab-desc">登录 Windows 后自动启动本程序</span>
          </div>
          <button
            type="button"
            class="ab-switch"
            :class="{ on: autoStartEnabled, busy: autoStartBusy }"
            :disabled="autoStartBusy"
            :aria-pressed="autoStartEnabled"
            @click="toggleAutoStart"
          >
            <i />
          </button>
        </div>

        <div class="ab-row ab-row-close">
          <div class="ab-row-main">
            <span class="ab-label">点击关闭按钮时</span>
            <span class="ab-desc">
              {{ CLOSE_ACTION_OPTIONS.find((o) => o.value === closeAction)?.hint }}
            </span>
          </div>
          <div class="ab-seg" role="radiogroup" aria-label="点击关闭按钮时的行为">
            <button
              v-for="opt in CLOSE_ACTION_OPTIONS"
              :key="opt.value"
              type="button"
              class="ab-seg-btn"
              :class="{ on: closeAction === opt.value }"
              role="radio"
              :aria-checked="closeAction === opt.value"
              :disabled="closeActionBusy"
              @click="setCloseAction(opt.value)"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>

        <div class="ab-row">
          <div class="ab-row-main">
            <span class="ab-label">版本更新</span>
            <span class="ab-desc">
              <template v-if="updateStatus === 'available'">发现新版本 v{{ latestVersion }}</template>
              <template v-else-if="updateStatus === 'downloading'">正在下载更新…</template>
              <template v-else-if="updateStatus === 'downloaded'">更新已就绪，可重启安装</template>
              <template v-else-if="updateStatus === 'checking'">正在检查更新…</template>
              <template v-else>当前已是最新版本</template>
            </span>
          </div>
          <button
            type="button"
            class="ab-action"
            :disabled="updateStatus === 'checking'"
            @click="handleCheckUpdate"
          >
            <RefreshCw :size="13" :class="{ spinning: updateStatus === 'checking' }" />
            <span>检查更新</span>
          </button>
        </div>

        <div class="ab-row">
          <div class="ab-row-main">
            <span class="ab-label">下载缓存</span>
            <span class="ab-desc">
              {{
                cacheCount > 0
                  ? `已缓存 ${cacheCount} 个更新包文件，共 ${formatSize(cacheSize)}`
                  : "暂无更新缓存"
              }}
            </span>
          </div>
          <button
            type="button"
            class="ab-action"
            :disabled="cacheBusy || cacheCount === 0"
            @click="clearCache"
          >
            <Trash2 :size="13" />
            <span>{{ cacheBusy ? "清理中…" : "清理缓存" }}</span>
          </button>
        </div>
      </div>
    </div>

    <template #footer>
      <button type="button" class="btn btn-primary" @click="emit('update:open', false)">关闭</button>
    </template>
  </Modal>
</template>

<style scoped>
.ab {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.ab-head {
  display: flex;
  align-items: center;
  gap: 12px;
}
.ab-logo {
  flex-shrink: 0;
  width: 42px;
  height: 42px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface-2);
}
.ab-head-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.ab-name {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--text);
}
.ab-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-muted);
}
.ab-ver {
  display: inline-flex;
  align-items: center;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--surface-3);
  color: var(--text-2);
  font-family: var(--mono);
  font-size: 11px;
  font-weight: 600;
}
.ab-list {
  display: flex;
  flex-direction: column;
  border-top: 1px solid var(--border);
}
.ab-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 11px 0;
  border-bottom: 1px solid var(--border);
}
.ab-row-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.ab-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text);
}
.ab-tag {
  display: inline-flex;
  align-items: center;
  height: 16px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--primary-soft);
  color: var(--primary);
  font-size: 10.5px;
  font-weight: 500;
}
.ab-row-edit {
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  row-gap: 6px;
}
.ab-edit-hint {
  flex-basis: 100%;
}
.ab-row-edit .ab-label {
  flex-shrink: 0;
  white-space: nowrap;
}
.ab-input {
  flex: 1;
  min-width: 0;
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text);
  font-size: 12px;
  outline: none;
  transition: border-color 0.12s, box-shadow 0.12s, background 0.12s;
}
.ab-input:hover {
  border-color: var(--text-muted);
}
.ab-input:focus {
  border-color: var(--primary);
  background: var(--surface);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.ab-input::placeholder {
  color: var(--text-muted);
}
.ab-edit-acts {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  flex-shrink: 0;
}
.ab-backend-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  flex-shrink: 0;
  flex-wrap: nowrap;
}
.ab-backend-ops .ab-action {
  padding: 0 8px;
  white-space: nowrap;
}
.ab-zoom {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}
.ab-zoom-btn {
  width: 26px;
  height: 26px;
  padding: 0;
  display: grid;
  place-items: center;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  cursor: pointer;
  transition: color 0.12s, background 0.12s, border-color 0.12s;
}
.ab-zoom-btn:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-3);
}
.ab-zoom-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.ab-zoom-val {
  min-width: 42px;
  text-align: center;
  font-size: 12px;
  color: var(--text-2);
  font-variant-numeric: tabular-nums;
}
.ab-zoom-reset {
  height: 26px;
  padding: 0 8px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: color 0.12s, background 0.12s, border-color 0.12s;
}
.ab-zoom-reset:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-3);
}
.ab-zoom-reset:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.ab-row-edit .ab-action {
  padding: 0 8px;
}
.ab-desc {
  font-size: 11.5px;
  line-height: 1.45;
  color: var(--text-muted);
}
.ab-value {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-2);
  word-break: break-all;
  user-select: text;
}
.mono {
  font-family: var(--mono);
}
.ab-switch {
  position: relative;
  flex-shrink: 0;
  width: 32px;
  height: 18px;
  padding: 0;
  border: none;
  border-radius: 999px;
  background: var(--border-strong);
  cursor: pointer;
  transition: background 0.15s;
}
.ab-switch i {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--surface);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.2);
  transition: transform 0.15s;
}
.ab-switch.on {
  background: var(--primary);
}
.ab-switch.on i {
  transform: translateX(14px);
}
.ab-switch.busy {
  opacity: 0.6;
  cursor: wait;
}
.ab-action {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: color 0.12s, background 0.12s, border-color 0.12s;
}
.ab-action:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-3);
}
.ab-action.primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}
.ab-action.primary:hover:not(:disabled) {
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
}
.ab-action:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
.ab-row-close {
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
}
.ab-seg {
  display: inline-flex;
  align-items: center;
  padding: 2px;
  gap: 2px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
}
.ab-seg-btn {
  flex: 1;
  height: 26px;
  padding: 0 8px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
  font-family: inherit;
  white-space: nowrap;
  cursor: pointer;
  transition: background 0.12s ease, color 0.12s ease, box-shadow 0.12s ease;
}
.ab-seg-btn:hover:not(:disabled):not(.on) {
  color: var(--text);
  background: var(--surface-3);
}
.ab-seg-btn.on {
  background: var(--surface);
  color: var(--text);
  box-shadow: 0 1px 2px rgba(17, 17, 26, 0.08);
}
.ab-seg-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
.spinning {
  animation: ab-spin 0.8s linear infinite;
}
@keyframes ab-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
