<script setup lang="ts">
import type { Component } from "vue";

/**
 * 通用空状态（全项目唯一实现，页面禁止再手写 empty/center-msg/table-empty 等）。
 * 依赖全局 style.css 的 .empty-state / .empty-title / .empty-hint。
 * 挂载方式由父级决定：普通块、absolute 覆盖层、td 内均可。
 */
defineProps<{
  title?: string;
  hint?: string;
  /** 可选图标（lucide 组件） */
  icon?: Component | null;
}>();
</script>

<template>
  <div class="empty-state">
    <component :is="icon" v-if="icon" :size="30" class="empty-ico" />
    <p v-if="title" class="empty-title">{{ title }}</p>
    <p v-if="hint" class="empty-hint">{{ hint }}</p>
    <slot />
  </div>
</template>

<style scoped>
.empty-ico {
  color: var(--text-muted);
  opacity: 0.65;
  margin-bottom: 2px;
}
</style>
