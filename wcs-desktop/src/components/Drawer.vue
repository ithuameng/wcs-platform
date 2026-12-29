<script setup lang="ts">
import { watch, onUnmounted } from "vue";
import { X } from "lucide-vue-next";

interface Props {
  open: boolean;
  title?: string;
  width?: string | number;
}
const props = withDefaults(defineProps<Props>(), {
  open: false,
  title: '',
  width: 700,
});
const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
}>();

function close() {
  emit('update:open', false);
}
function onMask() {
  close();
}
function onEsc(e: KeyboardEvent) {
  if (e.key === 'Escape') close();
}

watch(
  () => props.open,
  (v) => {
    if (v) window.addEventListener('keydown', onEsc);
    else window.removeEventListener('keydown', onEsc);
  },
  { immediate: true },
);
onUnmounted(() => window.removeEventListener('keydown', onEsc));
</script>

<template>
  <Teleport to="body">
    <Transition name="drawer-slide">
      <div
        v-if="open"
        class="drawer-mask"
        @click.self="onMask"
      >
        <div class="drawer-panel" :style="{ width: typeof width === 'number' ? width + 'px' : width }">
          <div class="drawer-head">
            <h3><slot name="title">{{ title }}</slot></h3>
            <button class="drawer-close" title="关闭" @click="close">
              <X :size="15" />
            </button>
          </div>
          <div class="drawer-body">
            <slot />
          </div>
          <div v-if="$slots.footer" class="drawer-foot">
            <slot name="footer" />
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.drawer-mask {
  position: fixed;
  inset: 0;
  background: color-mix(in srgb, #000 48%, transparent);
  backdrop-filter: blur(3px);
  display: flex;
  justify-content: flex-end;
  z-index: 50;
}
.drawer-panel {
  width: 520px;
  max-width: 92vw;
  height: 100%;
  background: var(--surface);
  border-left: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  box-shadow: var(--shadow-lg);
}
.drawer-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 13px 16px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.drawer-head h3 {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.drawer-close {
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
.drawer-close:hover {
  color: var(--text);
  background: var(--surface-3);
  border-color: var(--border);
}
.drawer-body {
  padding: 16px;
  overflow: auto;
  flex: 1;
  min-height: 0;
}
.drawer-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  padding: 12px 16px;
  border-top: 1px solid var(--border);
  background: var(--surface-2);
  flex-shrink: 0;
}

/* transition */
.drawer-slide-enter-active,
.drawer-slide-leave-active {
  transition: opacity 0.18s ease;
}
.drawer-slide-enter-active .drawer-panel,
.drawer-slide-leave-active .drawer-panel {
  transition: transform 0.2s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.drawer-slide-enter-from,
.drawer-slide-leave-to {
  opacity: 0;
}
.drawer-slide-enter-from .drawer-panel,
.drawer-slide-leave-to .drawer-panel {
  transform: translateX(100%);
}
@media (prefers-reduced-motion: reduce) {
  .drawer-slide-enter-active,
  .drawer-slide-leave-active,
  .drawer-slide-enter-active .drawer-panel,
  .drawer-slide-leave-active .drawer-panel {
    transition: none;
  }
}
</style>
