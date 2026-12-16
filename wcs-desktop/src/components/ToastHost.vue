<script setup lang="ts">
import { CheckCircle2, AlertTriangle, Info } from "lucide-vue-next";
import { useToast, TOAST_DURATION_MS } from "@/composables/useToast";

const { toasts } = useToast();
const ICONS = { success: CheckCircle2, error: AlertTriangle, info: Info } as const;
</script>

<template>
  <Teleport to="body">
    <div class="toasts">
      <TransitionGroup name="fade">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="t.kind">
          <component :is="ICONS[t.kind]" :size="15" />
          {{ t.text }}
          <span class="toast-progress" :style="{ animationDuration: `${TOAST_DURATION_MS}ms` }" />
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<style scoped>
.toasts {
  position: fixed;
  top: 68px;
  right: 22px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  /* 高于 Modal(2000) 与 ConfirmModal(3000)，保证弹框/抽屉内的操作反馈可见 */
  z-index: 3500;
}
.toast {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px 12px;
  border-radius: var(--radius-sm);
  font-size: 13px;
  font-weight: 500;
  box-shadow: var(--shadow-md);
  background: var(--surface);
  border: 1px solid var(--border);
  max-width: 420px;
}
.toast.success {
  color: var(--success);
  border-color: var(--success-soft);
}
.toast.error {
  color: var(--danger);
  border-color: var(--danger-soft);
}
.toast.info {
  color: var(--info);
  border-color: var(--info-soft);
}
.toast-progress {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 2px;
  background: currentColor;
  opacity: 0.55;
  transform-origin: left center;
  animation: toast-countdown linear forwards;
}
@keyframes toast-countdown {
  from {
    transform: scaleX(1);
  }
  to {
    transform: scaleX(0);
  }
}
@media (prefers-reduced-motion: reduce) {
  .toast-progress {
    animation: none;
  }
}
</style>
