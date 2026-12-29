<script setup lang="ts">
import { Search, X } from "lucide-vue-next";

/**
 * 通用搜索输入框（全项目唯一实现，页面禁止再手写 search-box）。
 * 图标 + 输入 + 一键清除；回车触发 `search` 事件。
 */
withDefaults(
  defineProps<{
    modelValue: string;
    placeholder?: string;
    /** 输入框宽度（px） */
    width?: number;
    /** 显示清除按钮 */
    clearable?: boolean;
  }>(),
  { placeholder: "搜索...", width: 200, clearable: true },
);

const emit = defineEmits<{
  (e: "update:modelValue", v: string): void;
  (e: "search"): void;
}>();
</script>

<template>
  <div class="s-input">
    <Search :size="14" class="s-ico" />
    <input
      :value="modelValue"
      :placeholder="placeholder"
      :style="{ width: `${width}px` }"
      @input="emit('update:modelValue', ($event.target as HTMLInputElement).value)"
      @keyup.enter="emit('search')"
    />
    <button
      v-if="clearable && modelValue"
      class="s-clear"
      title="清除"
      @click="emit('update:modelValue', ''); emit('search')"
    >
      <X :size="13" />
    </button>
  </div>
</template>

<style scoped>
.s-input {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 8px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  transition: border-color 0.12s, box-shadow 0.12s;
}
.s-input:hover { border-color: var(--text-muted); }
.s-input:focus-within {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px var(--primary-soft);
}
.s-ico {
  color: var(--text-muted);
  flex-shrink: 0;
  pointer-events: none;
}
.s-input input {
  border: none;
  outline: none;
  background: transparent;
  color: var(--text);
  font-size: 12.5px;
  font-family: inherit;
  height: 100%;
  min-width: 0;
}
.s-input input::placeholder { color: var(--text-muted); }
.s-clear {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.12s, color 0.12s;
}
.s-clear:hover {
  background: var(--surface-3);
  color: var(--text);
}
</style>
