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
  background: color-mix(in srgb, #000 48%, transparent);
  backdrop-filter: blur(3px);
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
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  padding: 16px 18px;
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
  letter-spacing: -0.01em;
  color: var(--text);
  margin-bottom: 12px;
}
.confirm-icon {
  color: var(--danger);
}
.confirm-title {
  flex: 1;
}
.confirm-x {
  margin-left: auto;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border-radius: 6px;
  transition: all 0.15s;
}
.confirm-x:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-3);
  border-color: var(--border);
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
  height: 30px;
  padding: 0 12px;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
}
.btn-mini:hover:not(:disabled) {
  border-color: var(--border-strong);
  color: var(--text);
  background: var(--surface-3);
}
.btn-mini:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.btn-mini.primary {
  background: var(--primary);
  color: #fff;
  border-color: var(--primary);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
}
.btn-mini.primary:hover:not(:disabled) {
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
}
.btn-mini.danger {
  background: var(--danger);
  color: #fff;
  border-color: var(--danger);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
}
.btn-mini.danger:hover:not(:disabled) {
  background: color-mix(in srgb, var(--danger) 88%, #000);
  border-color: color-mix(in srgb, var(--danger) 88%, #000);
  color: #fff;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.16s ease;
}
.fade-enter-active .confirm-dialog,
.fade-leave-active .confirm-dialog {
  transition: transform 0.16s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
.fade-enter-from .confirm-dialog,
.fade-leave-to .confirm-dialog {
  transform: translateY(8px) scale(0.985);
}
</style>
