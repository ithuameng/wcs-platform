<script setup lang="ts">
/**
 * 表格首屏加载骨架（全局复用，避免表格页各自写 spinner）。
 * 放在表格容器内使用，列数按页面实际列数传入。
 */
withDefaults(
  defineProps<{
    rows?: number;
    cols?: number;
  }>(),
  { rows: 8, cols: 6 },
);
</script>

<template>
  <div class="tbl-skel" aria-hidden="true">
    <div
      v-for="r in rows"
      :key="r"
      class="tbl-skel-row"
      :style="{ gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }"
    >
      <span
        v-for="c in cols"
        :key="c"
        class="skeleton"
        :style="{
          height: '12px',
          width: c === 1 ? '64%' : c === cols ? '46%' : r % 3 === 0 && c % 2 === 0 ? '72%' : '100%',
        }"
      />
    </div>
  </div>
</template>

<style scoped>
.tbl-skel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px 16px;
}
.tbl-skel-row {
  display: grid;
  gap: 16px;
  align-items: center;
}
.tbl-skel-row .skeleton {
  border-radius: var(--radius-sm);
  opacity: 0.85;
}
@media (prefers-reduced-motion: reduce) {
  .tbl-skel-row .skeleton::after {
    animation: none;
  }
}
</style>
