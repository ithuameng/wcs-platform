<script setup lang="ts">
import { ref, computed } from "vue";
import type { Component } from "vue";
import EmptyState from "./EmptyState.vue";

/**
 * 通用数据表格：统一样式与交互（表头/斑马纹/选择/加载/空状态）。
 * 单元格内容用具名插槽 `#cell-<key>` 定制，表头可用 `#th-<key>` 覆盖。
 */
export interface TableColumn {
  key: string;
  title?: string;
  width?: string;
  align?: "left" | "center" | "right";
  thClass?: string;
  tdClass?: string;
}

const props = withDefaults(
  defineProps<{
    columns: TableColumn[];
    rows: any[];
    rowKey?: (row: any, idx: number) => string | number;
    loading?: boolean;
    /** 是否显示行选择 checkbox */
    selectable?: boolean;
    /** 受控选中集合（v-model:selected） */
    selected?: Set<string | number>;
    rowClass?: (row: any) => string;
    /** 表头吸顶（容器滚动时） */
    stickyHeader?: boolean;
    emptyIcon?: Component;
    emptyTitle?: string;
    emptyHint?: string;
  }>(),
  {
    loading: false,
    selectable: false,
    stickyHeader: false,
    emptyTitle: "暂无数据",
    rowKey: (row: any, idx: number) => row?.id ?? row?.key ?? idx,
  }
);

const emit = defineEmits<{
  (e: "update:selected", v: Set<string | number>): void;
  (e: "row-click", row: any): void;
  (e: "row-dblclick", row: any): void;
}>();

const innerSelected = ref<Set<string | number>>(new Set());
const selectedSet = computed(() => props.selected ?? innerSelected.value);

function rowKeyOf(row: any, idx: number): string | number {
  return props.rowKey(row, idx);
}
function isSelected(row: any, idx: number): boolean {
  return selectedSet.value.has(rowKeyOf(row, idx));
}
function toggleRow(row: any, idx: number) {
  const k = rowKeyOf(row, idx);
  const s = new Set(selectedSet.value);
  s.has(k) ? s.delete(k) : s.add(k);
  emit("update:selected", s);
}
const allChecked = computed(() => {
  return props.rows.length > 0 && props.rows.every((r, i) => selectedSet.value.has(rowKeyOf(r, i)));
});
function toggleAll() {
  const s = new Set<string | number>();
  if (!allChecked.value) props.rows.forEach((r, i) => s.add(rowKeyOf(r, i)));
  emit("update:selected", s);
}

const colspan = computed(() => (props.selectable ? 1 : 0) + props.columns.length);
</script>

<template>
  <div class="dt" :class="{ 'dt-dim': loading }">
    <table class="dt-tbl" :class="{ 'dt-sticky': stickyHeader, 'dt-fill': rows.length === 0 }">
      <thead>
        <tr>
          <th v-if="selectable" class="dt-chk">
            <input type="checkbox" :checked="allChecked" @change="toggleAll" />
          </th>
          <th
            v-for="c in columns"
            :key="c.key"
            :class="[c.thClass, c.align ? 'dt-' + c.align : '']"
            :style="c.width ? { width: c.width } : {}"
          >
            <slot :name="'th-' + c.key">{{ c.title }}</slot>
          </th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="(row, idx) in rows"
          :key="rowKeyOf(row, idx)"
          :class="[
            rowClass ? rowClass(row) : '',
            isSelected(row, idx) ? 'dt-selected' : '',
          ]"
          @click="emit('row-click', row)"
          @dblclick="emit('row-dblclick', row)"
        >
          <td v-if="selectable" class="dt-chk">
            <input type="checkbox" :checked="isSelected(row, idx)" @change="toggleRow(row, idx)" @click.stop />
          </td>
          <td
            v-for="c in columns"
            :key="c.key"
            :class="[c.tdClass, c.align ? 'dt-' + c.align : '']"
          >
            <slot :name="'cell-' + c.key" :row="row" :idx="idx">
              {{ row[c.key] }}
            </slot>
          </td>
        </tr>
        <tr v-if="loading && rows.length === 0" class="dt-loading">
          <td :colspan="colspan" class="dt-empty-cell">
            <div class="dt-loading-tip">加载中…</div>
          </td>
        </tr>
        <tr v-if="!loading && rows.length === 0" class="dt-empty">
          <td :colspan="colspan" class="dt-empty-cell">
            <slot name="empty">
              <EmptyState :icon="emptyIcon" :title="emptyTitle" :hint="emptyHint" />
            </slot>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.dt {
  width: 100%;
  overflow: auto;
  /* 父容器为定高 flex 时撑满，使空状态可在面板内垂直居中 */
  flex: 1;
  min-height: 0;
}
.dt.dt-dim {
  opacity: 0.55;
  pointer-events: none;
  transition: opacity 0.15s;
}
.dt-tbl {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
/* 无数据：撑满面板高度，使空状态垂直居中 */
.dt-tbl.dt-fill {
  height: 100%;
}
.dt-tbl th {
  text-align: left;
  padding: 10px 12px;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.dt-tbl td {
  padding: 9px 12px;
  border-bottom: 1px solid var(--border);
  white-space: nowrap;
}
.dt-tbl tbody tr:hover {
  background: var(--surface-2);
}
.dt-tbl tbody tr.dt-selected {
  background: var(--primary-soft);
}
.dt-chk {
  width: 36px;
}
.dt-chk input {
  accent-color: var(--primary);
  cursor: pointer;
}
.dt-tbl th.dt-center,
.dt-tbl td.dt-center {
  text-align: center;
}
.dt-tbl th.dt-right,
.dt-tbl td.dt-right {
  text-align: right;
}
.dt-tbl.dt-sticky th {
  position: sticky;
  top: 0;
  z-index: 1;
}
.dt-empty-cell {
  padding: 0 !important;
  white-space: normal;
  vertical-align: middle;
}
.dt-loading-tip {
  padding: 28px 0;
  text-align: center;
  color: var(--text-muted);
  font-size: 13px;
}
</style>
