<script setup lang="ts">
/**
 * 通用筛选栏容器（全项目唯一实现，页面禁止再手写 filter-bar/toolbar 布局）。
 *
 * - `card`：带卡片底（surface + border + padding），全项目统一默认
 * - `plain`：纯流式（flex + wrap + gap），无边框（特殊场景显式传）
 * - 提供 `actions` 具名插槽时自动靠右（等价于原 toolbar 的左筛选右操作布局）
 */
withDefaults(defineProps<{ variant?: "plain" | "card" }>(), { variant: "card" });
</script>

<template>
  <div class="fbar" :class="`fbar-${variant}`">
    <div class="fbar-main"><slot /></div>
    <div v-if="$slots.actions" class="fbar-actions"><slot name="actions" /></div>
  </div>
</template>

<style scoped>
.fbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.fbar-main {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  min-width: 0;
}
.fbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
  flex-shrink: 0;
}
.fbar-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 9px 12px;
}
</style>
