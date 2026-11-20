<script setup lang="ts">
import { computed } from "vue";
import { ChevronLeft, ChevronRight } from "lucide-vue-next";

/**
 * 通用分页（Linear 风格）：总条数 / 每页条数 / 页码胶囊 / 前后翻页。
 * 全项目唯一分页实现，各页面禁止再手写 pager。
 *
 * - `pageSize` 为 0 或 `allValue` 哨兵值时表示"全部"（由页面脚本自行处理该哨兵值）
 * - 页码 > 7 时自动折叠为 1 … cur-1 cur cur+1 … last
 */
const props = withDefaults(
  defineProps<{
    /** 当前页（v-model:page，1 起始） */
    page: number;
    /** 总条数 */
    total: number;
    /** 每页条数（v-model:pageSize） */
    pageSize: number;
    /** 可选的每页条数（"全部"选项自动追加在末尾） */
    pageSizes?: number[];
    /** 页面自己的"全部"哨兵值（0 / 99999 / 9999 …），null = 不提供"全部"选项 */
    allValue?: number | null;
    /** 显示"共 N 条" */
    showTotal?: boolean;
    /** 显示每页条数切换 */
    showSizeChanger?: boolean;
    /** 只有一页时隐藏整个分页条 */
    hideOnSinglePage?: boolean;
  }>(),
  {
    pageSizes: () => [20, 50, 100],
    allValue: 0,
    showTotal: true,
    showSizeChanger: true,
    hideOnSinglePage: false,
  }
);

const emit = defineEmits<{
  (e: "update:page", v: number): void;
  (e: "update:pageSize", v: number): void;
}>();

const pageCount = computed(() => {
  if (props.pageSize === props.allValue || props.total === 0) return 1;
  return Math.max(1, Math.ceil(props.total / props.pageSize));
});

const sizeOptions = computed(() => {
  const list = props.pageSizes.map((s) => ({ value: s, label: `${s}/页` }));
  if (props.allValue != null) {
    list.push({ value: props.allValue, label: "全部" });
  }
  return list;
});

/** 页码序列：≤7 页全铺开；否则 1 … cur-1 cur cur+1 … last（null 表示省略号） */
const pages = computed<(number | null)[]>(() => {
  const last = pageCount.value;
  const cur = Math.min(props.page, last);
  if (last <= 7) return Array.from({ length: last }, (_, i) => i + 1);
  const arr: (number | null)[] = [1];
  if (cur > 3) arr.push(null);
  for (let i = Math.max(2, cur - 1); i <= Math.min(last - 1, cur + 1); i++) arr.push(i);
  if (cur < last - 2) arr.push(null);
  arr.push(last);
  return arr;
});

function go(n: number) {
  if (n >= 1 && n <= pageCount.value) emit("update:page", n);
}

/** 切换每页条数后回到第 1 页（防止页码超出新的总页数） */
function onSizeChange(e: Event) {
  const v = Number((e.target as HTMLSelectElement).value);
  emit("update:pageSize", v);
  emit("update:page", 1);
}
</script>

<template>
  <div v-if="!hideOnSinglePage || pageCount > 1" class="pagination">
    <span v-if="showTotal" class="pg-total">共 {{ total }} 条</span>

    <select
      v-if="showSizeChanger"
      class="pg-size"
      :value="pageSize"
      @change="onSizeChange"
    >
      <option v-for="s in sizeOptions" :key="s.value" :value="s.value">{{ s.label }}</option>
    </select>

    <div class="pg-nav">
      <button class="pg-btn pg-arrow" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">
        <ChevronLeft :size="14" />
      </button>
      <template v-for="(n, i) in pages" :key="i">
        <span v-if="n === null" class="pg-ellipsis">…</span>
        <button v-else class="pg-btn pg-num" :class="{ on: n === page }" @click="go(n)">{{ n }}</button>
      </template>
      <button
        class="pg-btn pg-arrow"
        :disabled="page >= pageCount"
        aria-label="下一页"
        @click="go(page + 1)"
      >
        <ChevronRight :size="14" />
      </button>
    </div>
  </div>
</template>

<style scoped>
/* Linear 风格：无边框胶囊 + 低饱和灰 + 26px 紧凑节奏，当前页用主色软底 */
.pagination {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  font-size: 12px;
  color: var(--text-muted);
  user-select: none;
}
.pg-total {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.pg-size {
  height: 26px;
  padding: 0 6px 0 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--surface-2);
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  outline: none;
  cursor: pointer;
  transition: border-color 0.12s, box-shadow 0.12s;
}
.pg-size:hover {
  border-color: var(--text-muted);
}
.pg-size:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.pg-nav {
  display: flex;
  align-items: center;
  gap: 2px;
}
.pg-btn {
  height: 26px;
  min-width: 26px;
  padding: 0 5px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  font-family: inherit;
  font-variant-numeric: tabular-nums;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.12s, color 0.12s;
}
.pg-btn:hover:not(:disabled) {
  background: var(--surface-3);
  color: var(--text);
}
.pg-btn:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
.pg-btn.on {
  background: var(--primary-soft);
  color: var(--primary);
  font-weight: 600;
}
.pg-arrow {
  color: var(--text-muted);
}
.pg-ellipsis {
  min-width: 20px;
  text-align: center;
  color: var(--text-muted);
  opacity: 0.7;
}
</style>
