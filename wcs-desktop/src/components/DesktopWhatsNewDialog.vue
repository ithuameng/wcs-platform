<script setup lang="ts">
import { Sparkles, CheckCircle2 } from "lucide-vue-next";
import Modal from "@/components/Modal.vue";

defineProps<{
  open: boolean;
  version: string;
  notes: string;
}>();

const emit = defineEmits<{
  (e: "update:open", v: boolean): void;
}>();
</script>

<template>
  <Modal
    :open="open"
    :width="460"
    @update:open="emit('update:open', $event)"
  >
    <template #title>
      <Sparkles :size="15" />
      <span>更新内容</span>
    </template>

    <div class="wn">
      <div class="wn-hero">
        <div class="wn-icon">
          <CheckCircle2 :size="20" />
        </div>
        <div class="wn-copy">
          <div class="wn-title">已升级到新版本</div>
          <div class="wn-sub">当前版本 <code>v{{ version || "—" }}</code></div>
        </div>
      </div>

      <div class="wn-section">
        <div class="wn-label">本次更新</div>
        <pre class="wn-notes">{{ notes }}</pre>
      </div>
    </div>

    <template #footer>
      <button type="button" class="btn btn-primary" @click="emit('update:open', false)">知道了</button>
    </template>
  </Modal>
</template>

<style scoped>
.wn {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.wn-hero {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border: 1px solid color-mix(in srgb, var(--primary) 35%, var(--border));
  border-radius: var(--radius);
  background: var(--primary-soft);
}
.wn-icon {
  flex-shrink: 0;
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  border-radius: 9px;
  color: var(--primary);
  background: var(--surface);
}
.wn-copy {
  min-width: 0;
}
.wn-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.wn-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-2);
}
.wn-sub code {
  font-family: var(--mono);
  font-size: 12px;
  font-weight: 600;
  color: var(--primary);
}
.wn-section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.wn-label {
  font-size: 11.5px;
  font-weight: 500;
  letter-spacing: 0.02em;
  color: var(--text-muted);
}
.wn-notes {
  margin: 0;
  max-height: 220px;
  overflow: auto;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-2);
  font-family: var(--font);
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--text-2);
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
