<script setup lang="ts">
import { ref } from "vue";
import { Copy, Check } from "lucide-vue-next";
import { useCopy } from "@/composables/useCopy";

const props = withDefaults(
  defineProps<{
    text: string;
    /** 复制成功后显示的提示文本，默认 "已复制" */
    hint?: string;
    /** 仅 hover 时显示图标，默认 true */
    hoverOnly?: boolean;
  }>(),
  { hint: "已复制", hoverOnly: true }
);

const { copied, copy } = useCopy();
const hovering = ref(false);

function doCopy(e: MouseEvent) {
  e.stopPropagation();
  copy(props.text);
}
</script>

<template>
  <span
    class="copy-code"
    :class="{ 'copy-hovering': hovering, 'copy-done': copied }"
    @mouseenter="hovering = true"
    @mouseleave="hovering = false"
  >
    <span class="copy-code-text" @click="doCopy" :title="copied ? hint : `点击复制: ${text}`">
      <slot>{{ text }}</slot>
    </span>
    <span class="copy-icon" @click="doCopy" :class="{ 'copy-icon-hidden': hoverOnly && !hovering }">
      <Check v-if="copied" :size="12" class="copy-check" />
      <Copy v-else :size="12" class="copy-copy" />
      <span v-if="copied" class="copy-bubble">{{ hint }}</span>
    </span>
  </span>
</template>

<style scoped>
.copy-code {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  position: relative;
  cursor: default;
}
.copy-code-text {
  cursor: pointer;
  transition: opacity 0.15s;
}
.copy-code-text:hover {
  opacity: 0.8;
}
.copy-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 3px;
  cursor: pointer;
  opacity: 0.35;
  transition: opacity 0.2s, background 0.2s;
  position: relative;
}
.copy-icon-hidden {
  opacity: 0;
  pointer-events: none;
}
.copy-hovering .copy-icon {
  opacity: 0.6;
}
.copy-icon:hover {
  opacity: 1 !important;
  background: rgba(148, 163, 184, 0.12);
}
.copy-done .copy-icon {
  opacity: 1;
}
.copy-check {
  color: var(--success);
}
.copy-copy {
  color: var(--text-muted);
}

/* 浮动气泡 */
.copy-bubble {
  position: absolute;
  bottom: calc(100% + 6px);
  left: 50%;
  transform: translateX(-50%);
  padding: 3px 8px;
  border-radius: 4px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  color: var(--text);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
  pointer-events: none;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
  z-index: 50;
}
.copy-bubble::after {
  content: "";
  position: absolute;
  top: 100%;
  left: 50%;
  transform: translateX(-50%);
  width: 0;
  height: 0;
  border-left: 4px solid transparent;
  border-right: 4px solid transparent;
  border-top: 4px solid var(--border);
}
</style>
