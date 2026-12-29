<script setup lang="ts">
import { watch, onUnmounted } from "vue";
import { X } from "lucide-vue-next";

interface Props {
  open: boolean;
  title?: string;
  width?: string | number;
  /** true 时禁止关闭（遮罩 / Esc / × 全部失效），用于上传、重启等不可中断流程 */
  busy?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  open: false,
  title: "",
  width: 880,
  busy: false,
});

const emit = defineEmits<{
  (e: "update:open", value: boolean): void;
  (e: "close"): void;
}>();

function close() {
  if (props.busy) return;
  emit("update:open", false);
  emit("close");
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") close();
}

watch(
  () => props.open,
  (v) => {
    if (v) document.addEventListener("keydown", onKeydown);
    else document.removeEventListener("keydown", onKeydown);
  },
  { immediate: true }
);

onUnmounted(() => document.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="modal">
      <div v-if="open" class="modal-mask" @click.self="close">
        <div
          class="modal-dialog"
          :style="{ width: typeof width === 'number' ? width + 'px' : width }"
        >
          <div class="modal-head">
            <h3 class="modal-title">
              <slot name="title">{{ title }}</slot>
            </h3>
            <span v-if="busy" class="modal-lock">处理中，请勿关闭</span>
            <button class="modal-x" :disabled="busy" title="关闭" @click="close">
              <X :size="16" />
            </button>
          </div>
          <div class="modal-body">
            <slot />
          </div>
          <div v-if="$slots.footer" class="modal-foot">
            <slot name="footer" />
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.modal-mask {
  position: fixed;
  inset: 0;
  padding: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: color-mix(in srgb, #000 48%, transparent);
  backdrop-filter: blur(3px);
  z-index: 2000;
}
.modal-dialog {
  display: flex;
  flex-direction: column;
  width: 880px;
  max-width: 94vw;
  max-height: calc(100vh - 56px);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  overflow: hidden;
}
.modal-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  padding: 13px 16px;
  border-bottom: 1px solid var(--border);
}
.modal-title {
  flex: 1;
  min-width: 0;
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--text);
}
.modal-lock {
  flex-shrink: 0;
  font-size: 11.5px;
  font-weight: 500;
  padding: 1px 7px;
  border-radius: var(--radius-sm);
  color: var(--warning);
  background: var(--warning-soft);
}
.modal-x {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  transition: all 0.15s;
}
.modal-x:hover:not(:disabled) {
  color: var(--text);
  background: var(--surface-3);
  border-color: var(--border);
}
.modal-x:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
.modal-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 16px;
}
.modal-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  flex-shrink: 0;
  padding: 12px 16px;
  border-top: 1px solid var(--border);
  background: var(--surface-2);
}

/* 过渡：遮罩淡入 + 面板轻微上浮 */
.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.16s ease;
}
.modal-enter-active .modal-dialog,
.modal-leave-active .modal-dialog {
  transition: transform 0.16s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}
.modal-enter-from .modal-dialog,
.modal-leave-to .modal-dialog {
  transform: translateY(8px) scale(0.985);
}
@media (prefers-reduced-motion: reduce) {
  .modal-enter-active,
  .modal-leave-active,
  .modal-enter-active .modal-dialog,
  .modal-leave-active .modal-dialog {
    transition: none;
  }
}

/* ===== 移动端：窄屏弹框近全屏化（width 内联样式需 !important 覆盖） ===== */
@media (max-width: 640px) {
  .modal-mask { padding: 10px; }
  .modal-dialog {
    width: 100% !important;
    max-height: calc(100dvh - 20px);
    border-radius: var(--radius-sm);
  }
  .modal-head { padding: 12px 14px; }
  .modal-title { font-size: 14px; }
  .modal-body { padding: 14px; }
  .modal-foot { padding: 10px 14px; }
}
</style>
