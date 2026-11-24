<script setup lang="ts">
import { CheckCircle2, AlertTriangle, Info } from "lucide-vue-next";
import { useToast } from "@/composables/useToast";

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
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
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
</style>
