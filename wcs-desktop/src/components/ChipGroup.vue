<script setup lang="ts">
/**
 * 通用筛选 chip 组（全项目唯一实现，页面禁止再手写 filter-chips）。
 * 单选 + 默认可反选清除（点击已选中的 chip 回到 `clearValue`）。
 */
export interface ChipOption {
  label: string;
  value: string | number | null;
  /** 可选计数（加粗显示在标签后） */
  count?: number;
  /** 语义色调（激活时体现） */
  tone?: "primary" | "success" | "warning" | "danger" | "info" | "muted";
}

const props = withDefaults(
  defineProps<{
    modelValue: string | number | null;
    options: ChipOption[];
    /** 点击已选中 chip 时是否清除（发 clearValue） */
    clearable?: boolean;
    /** 清除后的值 */
    clearValue?: string | number | null;
  }>(),
  { clearable: true, clearValue: null },
);

const emit = defineEmits<{ (e: "update:modelValue", v: string | number | null): void }>();

function toggle(v: string | number | null) {
  if (props.clearable && props.modelValue === v) emit("update:modelValue", props.clearValue);
  else emit("update:modelValue", v);
}
</script>

<template>
  <div class="chip-group">
    <button
      v-for="o in options"
      :key="String(o.value)"
      class="chip"
      :class="[o.tone ? `tone-${o.tone}` : '', { on: modelValue === o.value }]"
      type="button"
      @click="toggle(o.value)"
    >
      {{ o.label }}<b v-if="o.count !== undefined" class="chip-count">{{ o.count }}</b>
    </button>
  </div>
</template>

<style scoped>
.chip-group {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}
.chip {
  height: 28px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  white-space: nowrap;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}
.chip:hover {
  color: var(--text);
  background: var(--surface-3);
}
.chip.on {
  background: var(--primary-soft);
  border-color: color-mix(in srgb, var(--primary) 35%, transparent);
  color: var(--primary);
}
.chip-count {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  opacity: 0.85;
}

/* 语义色调（激活时） */
.chip.tone-success.on {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 35%, transparent);
  color: var(--success);
}
.chip.tone-warning.on {
  background: var(--warning-soft);
  border-color: color-mix(in srgb, var(--warning) 35%, transparent);
  color: var(--warning);
}
.chip.tone-danger.on {
  background: var(--danger-soft);
  border-color: color-mix(in srgb, var(--danger) 35%, transparent);
  color: var(--danger);
}
.chip.tone-info.on {
  background: var(--info-soft);
  border-color: color-mix(in srgb, var(--info) 35%, transparent);
  color: var(--info);
}
.chip.tone-muted.on {
  background: var(--surface-3);
  border-color: var(--border-strong);
  color: var(--text);
}
</style>
