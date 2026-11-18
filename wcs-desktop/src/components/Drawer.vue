<script setup lang="ts">
interface Props {
  open: boolean;
  title?: string;
  width?: string | number;
}
withDefaults(defineProps<Props>(), {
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
</script>

<template>
  <Teleport to="body">
    <Transition name="drawer-slide">
      <div
        v-if="open"
        class="drawer-mask"
        @click.self="onMask"
        @keyup="onEsc"
      >
        <div class="drawer-panel" :style="{ width: typeof width === 'number' ? width + 'px' : width }">
          <div class="drawer-head">
            <h3><slot name="title">{{ title }}</slot></h3>
            <button class="drawer-close" @click="close">&times;</button>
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
  background: rgba(0, 0, 0, 0.6);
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
  padding: 13px 16px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.drawer-head h3 {
  margin: 0;
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.drawer-close {
  background: transparent;
  border: none;
  color: var(--text-muted);
  font-size: 22px;
  cursor: pointer;
  line-height: 1;
  padding: 0 4px;
}
.drawer-close:hover {
  color: var(--text);
}
.drawer-body {
  padding: 14px 16px;
  overflow: auto;
  flex: 1;
}
.drawer-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  padding: 10px 16px;
  border-top: 1px solid var(--border);
  flex-shrink: 0;
}

/* transition */
.drawer-slide-enter-active,
.drawer-slide-leave-active {
  transition: opacity 0.18s;
}
.drawer-slide-enter-active .drawer-panel,
.drawer-slide-leave-active .drawer-panel {
  transition: transform 0.18s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.drawer-slide-enter-from,
.drawer-slide-leave-to {
  opacity: 0;
}
.drawer-slide-enter-from .drawer-panel,
.drawer-slide-leave-to .drawer-panel {
  transform: translateX(100%);
}
</style>
