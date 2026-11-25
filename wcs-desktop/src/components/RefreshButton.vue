<script setup lang="ts">
import { computed } from "vue";
import type { Component } from "vue";
import { RefreshCw } from "lucide-vue-next";

/**
 * 通用刷新按钮（全项目唯一实现，页面禁止再手写 RefreshCw + spin 的刷新按钮）。
 * 需要"自动刷新间隔 + 更新时间"完整控件的页面请用 RefreshControl。
 *
 * 注意：icon 默认值不能用 withDefaults 设为组件对象——lucide 图标是函数式组件，
 * Vue 会把函数默认值当工厂函数调用导致解构报错，这里用 computed 兜底。
 */
const props = defineProps<{
  /** 加载中：图标旋转 + 按钮禁用 */
  loading?: boolean;
  /** 按钮文字，传空串只显示图标 */
  label?: string;
  disabled?: boolean;
  /** 图标，默认 RefreshCw（"刷新缓存"场景可传 RotateCcw） */
  icon?: Component;
  /** ghost = 无边框（默认）；outline = 与 RefreshControl 的 .rc-refresh 同款细边框样式 */
  variant?: "ghost" | "outline";
}>();

const iconCmp = computed(() => props.icon ?? RefreshCw);
const emit = defineEmits<{ (e: "click"): void }>();
</script>

<template>
  <button
    class="btn"
    :class="variant === 'outline' ? 'rc-refresh-style' : 'btn-ghost'"
    type="button"
    :disabled="disabled || loading"
    @click="emit('click')"
  >
    <component :is="iconCmp" :size="variant === 'outline' ? 15 : 14" :class="{ spin: loading }" />
    <span v-if="label">{{ label }}</span>
  </button>
</template>

<style scoped>
/* 与 RefreshControl 的 .rc-refresh 完全同款，供不需要自动刷新下拉的页面复用 */
.rc-refresh-style {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: auto;
  padding: 4px 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-weight: 400;
  transition: color 0.15s, border-color 0.15s, background 0.15s;
}
.rc-refresh-style:hover:not(:disabled) {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
</style>
