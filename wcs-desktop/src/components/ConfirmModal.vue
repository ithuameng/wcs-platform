<script setup lang="ts">
import { X, AlertTriangle } from "lucide-vue-next";

interface Props {
  open: boolean;
  title: string;
  message: string;
  danger?: boolean;
  confirmText?: string;
  cancelText?: string;
  busy?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  danger: false,
  confirmText: "确认",
  cancelText: "取消",
  busy: false,
});

const emit = defineEmits<{
  (e: "update:open", v: boolean): void;
  (e: "confirm"): void;
  (e: "cancel"): void;
}>();

function close() {
  if (props.busy) return;
  emit("update:open", false);
  emit("cancel");
}

function ok() {
  if (props.busy) return;
  emit("confirm");
}
</script>

<template>
  <Teleport to="body">
    <Transition name="fade">
      <div v-if="open" class="confirm-mask" @click.self="close">
        <div class="confirm-dialog" :class="{ danger }">
          <div class="confirm-head">
            <AlertTriangle v-if="danger" :size="18" class="confirm-icon" />
            <span class="confirm-title">{{ title }}</span>
            <button class="confirm-x" :disabled="busy" @click="close">
              <X :size="15" />
            </button>
          </div>
          <div class="confirm-body">{{ message }}</div>
          <div class="confirm-foot">
            <button class="btn-mini" :disabled="busy" @click="close">
              {{ cancelText }}
            </button>
            <button class="btn-mini" :class="danger ? 'danger' : 'primary'" :disabled="busy" @click="ok">
              {{ busy ? "处理中…" : confirmText }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.confirm-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.6);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 3000;
}
.confirm-dialog {
  width: 440px;
  max-width: 90vw;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-md);
  padding: 14px 16px;
}
.confirm-dialog.danger {
  border-top: 2px solid var(--danger);
}
.confirm-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 14px;
  color: var(--text);
  margin-bottom: 10px;
}
.confirm-icon {
  color: var(--danger);
}
.confirm-title {
  flex: 1;
}
.confirm-x {
  margin-left: auto;
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 2px;
  border-radius: 4px;
  transition: all 0.15s;
}
.confirm-x:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-2);
}
.confirm-x:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.confirm-body {
  font-size: 12.5px;
  color: var(--text-2);
  line-height: 1.7;
  margin-bottom: 14px;
  white-space: pre-line;
}
.confirm-foot {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
.btn-mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 5px 14px;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.15s;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-2);
}
.btn-mini:hover:not(:disabled) {
  border-color: var(--text-2);
  color: var(--text);
}
.btn-mini:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.btn-mini.primary {
  background: var(--primary);
  color: #fff;
  border-color: var(--primary);
}
.btn-mini.primary:hover:not(:disabled) {
  background: var(--primary-600);
}
.btn-mini.danger {
  background: var(--danger);
  color: #fff;
  border-color: var(--danger);
}
.btn-mini.danger:hover:not(:disabled) {
  background: var(--danger-600);
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.14s;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
