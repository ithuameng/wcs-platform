<script setup lang="ts">
import { ref, computed, onMounted, watch } from "vue";
import { Keyboard, RotateCcw, Check, X } from "lucide-vue-next";
import Drawer from "./Drawer.vue";

interface Props {
  open: boolean;
  pages: { key: string; label: string; desc: string; icon: any }[];
}
const props = defineProps<Props>();
const emit = defineEmits<{
  (e: "update:open", value: boolean): void;
  (e: "apply", mapping: Record<string, string>): void;
}>();

const STORAGE_KEY = "wcs-hotkey-mapping";

const mapping = ref<Record<string, string>>({});
const editingKey = ref<string | null>(null);
const recording = ref(false);
const toastMsg = ref("");
let toastTimer: ReturnType<typeof setTimeout> | null = null;

function showToast(msg: string) {
  toastMsg.value = msg;
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toastMsg.value = ""; }, 2000);
}

const allHotkeys = computed(() => {
  return props.pages.map((p) => ({
    ...p,
    hotkey: Object.entries(mapping.value).find(([, v]) => v === p.key)?.[0] || "",
  }));
});

function loadMapping() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) {
      mapping.value = JSON.parse(saved);
    } else {
      mapping.value = {};
    }
  } catch {
    mapping.value = {};
  }
}

function saveMapping() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(mapping.value));
  emit("apply", { ...mapping.value });
}

function resetToDefault() {
  mapping.value = {};
  saveMapping();
  showToast("已清除全部快捷键");
}

function onDone() {
  emit("update:open", false);
  setTimeout(() => {
    showToast("快捷键配置已保存");
  }, 300);
}

function startRecord(pageKey: string) {
  editingKey.value = pageKey;
  recording.value = true;
}

function cancelRecord() {
  editingKey.value = null;
  recording.value = false;
}

function clearHotkey(pageKey: string) {
  const existing = Object.entries(mapping.value).find(([, v]) => v === pageKey);
  if (existing) {
    delete mapping.value[existing[0]];
    mapping.value = { ...mapping.value };
    saveMapping();
  }
}

function onKeydown(e: KeyboardEvent) {
  if (!recording.value || !editingKey.value) return;
  e.preventDefault();
  e.stopPropagation();

  if (e.key === "Escape") {
    cancelRecord();
    return;
  }
  if (e.key === "Delete" || e.key === "Backspace") {
    clearHotkey(editingKey.value);
    cancelRecord();
    return;
  }

  const modKeys = ["Control", "Alt", "Shift", "Meta"];
  if (modKeys.includes(e.key)) {
    return;
  }

  const parts: string[] = [];
  if (e.ctrlKey) parts.push("Ctrl");
  if (e.altKey) parts.push("Alt");
  if (e.shiftKey) parts.push("Shift");
  if (e.metaKey) parts.push("Meta");
  parts.push(e.key.length === 1 ? e.key.toUpperCase() : e.key);

  const combo = parts.join("+");

  if (mapping.value[combo] && mapping.value[combo] !== editingKey.value) {
    return;
  }

  const oldKey = Object.entries(mapping.value).find(([, v]) => v === editingKey.value)?.[0];
  if (oldKey) delete mapping.value[oldKey];

  mapping.value[combo] = editingKey.value;
  mapping.value = { ...mapping.value };
  saveMapping();
  editingKey.value = null;
  recording.value = false;
}

function formatHotkey(hotkey: string): string {
  return hotkey
    .replace(/\+/g, " + ")
    .replace("Alt", "⌥")
    .replace("Ctrl", "⌃")
    .replace("Shift", "⇧")
    .replace("Meta", "⌘");
}

watch(() => props.open, (val) => {
  if (val) loadMapping();
  if (val) {
    document.addEventListener("keydown", onKeydown);
  } else {
    document.removeEventListener("keydown", onKeydown);
    recording.value = false;
    editingKey.value = null;
  }
});

onMounted(() => {
  loadMapping();
});
</script>

<template>
  <Drawer :open="open" @update:open="emit('update:open', $event)" :width="520">
    <template #title>
      <div style="display: flex; align-items: center; gap: 8px;">
        <Keyboard :size="18" />
        快捷键配置
      </div>
    </template>

    <div class="hotkey-hint">
      点击「录制」后按下任意键或组合键，按 Delete 清除，按 Esc 取消
    </div>

    <div class="hotkey-list">
      <div
        v-for="item in allHotkeys"
        :key="item.key"
        class="hotkey-row"
        :class="{ recording: editingKey === item.key }"
      >
        <div class="hotkey-page">
          <component :is="item.icon" :size="16" />
          <span class="hotkey-label">{{ item.label }}</span>
        </div>
        <div class="hotkey-actions">
          <button
            v-if="editingKey === item.key"
            class="hotkey-record-btn recording"
            @click="cancelRecord"
          >
            <span class="record-dot" />
            录制中...
          </button>
          <button
            v-else-if="item.hotkey"
            class="hotkey-key-btn"
            @click="startRecord(item.key)"
          >
            {{ formatHotkey(item.hotkey) }}
          </button>
          <button
            v-else
            class="hotkey-empty-btn"
            @click="startRecord(item.key)"
          >
            未设置
          </button>
          <button
            v-if="item.hotkey && editingKey !== item.key"
            class="hotkey-clear-btn"
            title="清除快捷键"
            @click="clearHotkey(item.key)"
          >
            <X :size="14" />
          </button>
        </div>
      </div>
    </div>

    <template #footer>
      <button class="btn-mini ghost" @click="resetToDefault">
        <RotateCcw :size="14" /> 清除全部
      </button>
      <button class="btn-mini primary" @click="onDone">
        <Check :size="14" /> 完成
      </button>
    </template>
  </Drawer>

  <!-- Toast -->
  <Teleport to="body">
    <Transition name="toast-fade">
      <div v-if="toastMsg" class="hotkey-toast">
        <Check :size="14" />
        {{ toastMsg }}
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.hotkey-hint {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 12px;
  padding: 8px 12px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
}

.hotkey-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.hotkey-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  border-radius: var(--radius-sm);
  transition: background 0.15s;
}

.hotkey-row:hover {
  background: var(--surface-2);
}

.hotkey-row.recording {
  background: var(--primary-soft);
}

.hotkey-page {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text);
  font-size: 13px;
}

.hotkey-label {
  font-weight: 500;
}

.hotkey-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.hotkey-key-btn {
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 12px;
  font-family: var(--mono);
  cursor: pointer;
  transition: all 0.15s;
  min-width: 60px;
  text-align: center;
}

.hotkey-key-btn:hover {
  border-color: var(--primary);
  color: var(--primary);
}

.hotkey-empty-btn {
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px dashed var(--border);
  background: transparent;
  color: var(--text-muted);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s;
  min-width: 60px;
  text-align: center;
}

.hotkey-empty-btn:hover {
  border-color: var(--primary);
  color: var(--primary);
  border-style: solid;
}

.hotkey-record-btn {
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px solid var(--primary);
  background: var(--primary-soft);
  color: var(--primary);
  font-size: 12px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 80px;
  justify-content: center;
}

.record-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--primary);
  animation: pulse-dot 1s infinite;
}

@keyframes pulse-dot {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.3; }
}

.hotkey-clear-btn {
  width: 24px;
  height: 24px;
  border-radius: 4px;
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s;
}

.hotkey-clear-btn:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

.btn-mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 30px;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  color: var(--text-2);
  border-radius: var(--radius);
  padding: 0 11px;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}

.btn-mini:hover {
  background: var(--surface-3);
  border-color: var(--border-strong);
}

.btn-mini.primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}

.btn-mini.primary:hover {
  filter: brightness(1.1);
}

.btn-mini.ghost {
  background: transparent;
  border-color: var(--border);
}

.btn-mini.ghost:hover {
  background: var(--surface-2);
}

/* Toast */
.hotkey-toast {
  position: fixed;
  top: 80px;
  right: 24px;
  z-index: 9999;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  background: var(--success);
  color: #fff;
  border-radius: var(--radius);
  font-size: 13px;
  font-weight: 500;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.2);
}

.toast-fade-enter-active,
.toast-fade-leave-active {
  transition: all 0.3s ease;
}

.toast-fade-enter-from,
.toast-fade-leave-to {
  opacity: 0;
  transform: translateX(20px);
}
</style>
