<script setup lang="ts">
import { computed } from "vue";
import { Sparkles } from "lucide-vue-next";
import Modal from "@/components/Modal.vue";

const props = defineProps<{
  open: boolean;
  version: string;
  notes: string;
}>();

const emit = defineEmits<{
  (e: "update:open", v: boolean): void;
}>();

const lines = computed(() => {
  return (props.notes || "")
    .split(/\r?\n/)
    .map((line) => line.replace(/^\s*(?:\d+[.、)]|[-*•])\s*/, "").trim())
    .filter(Boolean);
});
</script>

<template>
  <Modal :open="open" :width="440" @update:open="emit('update:open', $event)">
    <template #title>
      <Sparkles :size="15" />
      <span>更新内容</span>
    </template>

    <div class="wn">
      <div class="wn-head">
        <div class="wn-icon">
          <Sparkles :size="18" />
        </div>
        <div class="wn-head-copy">
          <div class="wn-title">已升级到新版本</div>
          <div class="wn-sub">
            当前版本 <span class="wn-ver">v{{ version || "—" }}</span>
          </div>
        </div>
      </div>

      <div class="wn-divider" aria-hidden="true"></div>

      <div class="wn-section">
        <div class="wn-label">本次更新内容</div>
        <ul v-if="lines.length" class="wn-list">
          <li v-for="(line, idx) in lines" :key="idx">{{ line }}</li>
        </ul>
        <div v-else class="wn-empty">暂无更新说明</div>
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
.wn-head {
  display: flex;
  align-items: center;
  gap: 12px;
}
.wn-icon {
  flex-shrink: 0;
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  border-radius: 10px;
  color: var(--primary);
  background: var(--primary-soft);
}
.wn-head-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.wn-title {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--text);
}
.wn-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-muted);
}
.wn-ver {
  display: inline-flex;
  align-items: center;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--surface-3);
  color: var(--text-2);
  font-family: var(--mono);
  font-size: 11px;
  font-weight: 600;
}
.wn-divider {
  height: 1px;
  background: var(--border);
}
.wn-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.wn-label {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}
.wn-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 9px;
  max-height: 240px;
  overflow: auto;
}
.wn-list li {
  position: relative;
  padding-left: 16px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-2);
  word-break: break-word;
}
.wn-list li::before {
  content: "";
  position: absolute;
  left: 2px;
  top: 0.62em;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--primary);
}
.wn-empty {
  padding: 14px 0;
  font-size: 12.5px;
  color: var(--text-muted);
}
</style>
