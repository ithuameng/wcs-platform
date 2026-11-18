<script setup lang="ts">
import { ref, watch, onUnmounted } from "vue";
import { AlertCircle, Check, Copy, Loader2, RefreshCw, Ticket } from "lucide-vue-next";
import Modal from "@/components/Modal.vue";
import {
  createRegisterCode,
  listRegisterCodes,
  type RegisterCodeItem,
} from "@/api/auth";

const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ (e: "update:open", value: boolean): void }>();

const TTL_OPTIONS = [
  { label: "30 分钟", value: 30 },
  { label: "2 小时", value: 120 },
  { label: "24 小时", value: 1440 },
  { label: "7 天", value: 10080 },
];

const ttl = ref(1440);
const creating = ref(false);
const loading = ref(false);
const error = ref("");
const latest = ref<RegisterCodeItem | null>(null);
const list = ref<RegisterCodeItem[]>([]);
const copied = ref(false);
let copyTimer: ReturnType<typeof setTimeout> | undefined;

watch(
  () => props.open,
  (v) => {
    if (!v) return;
    latest.value = null;
    copied.value = false;
    error.value = "";
    load();
  }
);

onUnmounted(() => {
  if (copyTimer) clearTimeout(copyTimer);
});

async function load() {
  loading.value = true;
  try {
    list.value = await listRegisterCodes(20);
  } catch (e: any) {
    error.value = e?.message || "加载注册码失败";
  } finally {
    loading.value = false;
  }
}

async function generate() {
  if (creating.value) return;
  creating.value = true;
  error.value = "";
  try {
    latest.value = await createRegisterCode(ttl.value);
    copied.value = false;
    await load();
  } catch (e: any) {
    error.value = e?.message || "生成失败，请重试";
  } finally {
    creating.value = false;
  }
}

async function copyCode() {
  if (!latest.value) return;
  const code = latest.value.code;
  try {
    await navigator.clipboard.writeText(code);
  } catch {
    // 非安全上下文降级：临时 textarea + execCommand
    const ta = document.createElement("textarea");
    ta.value = code;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    document.body.removeChild(ta);
  }
  copied.value = true;
  if (copyTimer) clearTimeout(copyTimer);
  copyTimer = setTimeout(() => (copied.value = false), 2000);
}

function fmtTime(s?: string | null) {
  if (!s) return "—";
  // 后端 LocalDateTime 序列化为 2026-11-11T17:15:23
  return s.replace("T", " ").slice(0, 16);
}

function statusText(s: RegisterCodeItem["status"]) {
  return s === "USED" ? "已使用" : s === "EXPIRED" ? "已过期" : "未使用";
}
</script>

<template>
  <Modal :open="open" :width="560" @update:open="emit('update:open', $event)">
    <template #title>
      <Ticket :size="15" />
      <span>注册码</span>
    </template>

    <div class="rc">
      <!-- 生成 -->
      <section class="rc-gen">
        <div class="rc-gen-head">
          <span class="rc-label">有效期</span>
          <div class="rc-ttl">
            <button
              v-for="opt in TTL_OPTIONS"
              :key="opt.value"
              type="button"
              class="rc-ttl-btn"
              :class="{ on: ttl === opt.value }"
              @click="ttl = opt.value"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>
        <button type="button" class="rc-create" :disabled="creating" @click="generate">
          <Loader2 v-if="creating" :size="15" class="spin" />
          <Ticket v-else :size="15" />
          <span>{{ creating ? "生成中…" : "生成注册码" }}</span>
        </button>
        <p class="rc-hint">注册码一次性使用，注册成功后立即作废；超过有效期未使用也自动失效。</p>
      </section>

      <!-- 刚生成的码 -->
      <section v-if="latest" class="rc-latest">
        <div class="rc-latest-top">
          <span class="rc-latest-tag">新注册码</span>
          <span class="rc-latest-exp">有效期至 {{ fmtTime(latest.expireAt) }}</span>
        </div>
        <div class="rc-code-row">
          <code class="rc-code">{{ latest.code }}</code>
          <button type="button" class="rc-copy" :class="{ ok: copied }" @click="copyCode">
            <Check v-if="copied" :size="14" />
            <Copy v-else :size="14" />
            <span>{{ copied ? "已复制" : "复制" }}</span>
          </button>
        </div>
      </section>

      <div v-if="error" class="rc-error">
        <AlertCircle :size="14" />
        <span>{{ error }}</span>
      </div>

      <!-- 列表 -->
      <section class="rc-list">
        <div class="rc-list-head">
          <span class="rc-label">最近生成</span>
          <button type="button" class="rc-refresh" :disabled="loading" @click="load">
            <RefreshCw :size="13" :class="{ spin: loading }" />
            <span>刷新</span>
          </button>
        </div>

        <div v-if="list.length === 0" class="rc-empty">
          {{ loading ? "加载中…" : "暂无注册码" }}
        </div>
        <ul v-else class="rc-rows">
          <li v-for="item in list" :key="item.code" class="rc-row">
            <code class="rc-row-code">{{ item.code }}</code>
            <span class="rc-badge" :class="item.status.toLowerCase()">{{ statusText(item.status) }}</span>
            <span class="rc-row-exp">{{ fmtTime(item.expireAt) }}</span>
            <span class="rc-row-user">{{ item.usedBy || "—" }}</span>
          </li>
        </ul>
      </section>
    </div>
  </Modal>
</template>

<style scoped>
.rc {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ===== 生成区 ===== */
.rc-gen {
  padding: 14px 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.rc-gen-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.rc-label {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.4px;
  color: var(--text-muted);
}
.rc-ttl {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.rc-ttl-btn {
  padding: 5px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s;
}
.rc-ttl-btn:hover {
  border-color: var(--primary);
  color: var(--primary);
}
.rc-ttl-btn.on {
  border-color: var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
}
.rc-create {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  height: 40px;
  border: none;
  border-radius: var(--radius);
  background: var(--primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: filter 0.15s;
}
.rc-create:hover:not(:disabled) {
  filter: brightness(1.07);
}
.rc-create:disabled {
  opacity: 0.7;
  cursor: not-allowed;
}
.rc-hint {
  margin: 0;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--text-muted);
}

/* ===== 新码展示 ===== */
.rc-latest {
  padding: 14px 16px;
  border: 1px solid color-mix(in srgb, var(--primary) 40%, var(--border));
  border-radius: var(--radius);
  background: var(--primary-soft);
  animation: rc-in 0.28s cubic-bezier(0.22, 0.61, 0.36, 1);
}
@keyframes rc-in {
  from { opacity: 0; transform: translateY(-6px); }
  to { opacity: 1; transform: none; }
}
.rc-latest-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}
.rc-latest-tag {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 1px;
  color: var(--primary);
}
.rc-latest-exp {
  font-size: 11.5px;
  color: var(--text-muted);
}
.rc-code-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.rc-code {
  flex: 1;
  min-width: 0;
  padding: 10px 14px;
  border-radius: var(--radius-sm);
  background: var(--surface);
  border: 1px dashed color-mix(in srgb, var(--primary) 45%, var(--border));
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 22px;
  font-weight: 600;
  letter-spacing: 4px;
  color: var(--text);
  user-select: all;
}
.rc-copy {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  flex-shrink: 0;
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s;
}
.rc-copy:hover {
  border-color: var(--primary);
  color: var(--primary);
}
.rc-copy.ok {
  border-color: var(--success, #16a34a);
  color: var(--success, #16a34a);
}

/* ===== 错误 ===== */
.rc-error {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border: 1px solid var(--danger-soft);
  border-radius: var(--radius);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12.5px;
}

/* ===== 列表 ===== */
.rc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.rc-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.rc-refresh {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  font-size: 11.5px;
  font-family: inherit;
  cursor: pointer;
}
.rc-refresh:hover:not(:disabled) {
  background: var(--surface-3);
  color: var(--text);
}
.rc-refresh:disabled {
  opacity: 0.6;
  cursor: default;
}
.rc-empty {
  padding: 18px;
  border: 1px dashed var(--border);
  border-radius: var(--radius);
  text-align: center;
  font-size: 12.5px;
  color: var(--text-muted);
}
.rc-rows {
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 260px;
  overflow-y: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius);
}
.rc-row {
  display: grid;
  grid-template-columns: 1fr auto 118px 76px;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  font-size: 12px;
  border-bottom: 1px solid var(--border);
}
.rc-row:last-child {
  border-bottom: none;
}
.rc-row-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 1.5px;
  color: var(--text);
}
/* 状态徽章：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.rc-badge {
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
.rc-badge.unused {
  color: var(--success);
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}
.rc-badge.used {
  color: var(--text-2);
  background: var(--surface-3);
  border-color: color-mix(in srgb, var(--text-muted) 24%, transparent);
}
.rc-badge.expired {
  color: var(--warning);
  background: var(--warning-soft);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
}
.rc-row-exp {
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}
.rc-row-user {
  color: var(--text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.spin {
  animation: rc-spin 0.9s linear infinite;
}
@keyframes rc-spin {
  to { transform: rotate(360deg); }
}
@media (prefers-reduced-motion: reduce) {
  .rc-latest,
  .spin {
    animation: none;
  }
}
</style>
