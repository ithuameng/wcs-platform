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
}>();

const iconCmp = computed(() => props.icon ?? RefreshCw);
const emit = defineEmits<{ (e: "click"): void }>();
</script>

<template>
  <button class="btn btn-ghost" type="button" :disabled="disabled || loading" @click="emit('click')">
    <component :is="iconCmp" :size="14" :class="{ spin: loading }" />
    <span v-if="label">{{ label }}</span>
  </button>
</template>
