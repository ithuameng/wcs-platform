import { computed, ref, watch, toValue, type MaybeRefOrGetter, type Ref } from "vue";

/**
 * 客户端分页统一 composable（全项目唯一实现）。
 *
 * "全部"哨兵值统一为 PAGE_SIZE_ALL（0）——此前各页面散落 0 / 9999 / 99999 三种哨兵，
 * 现在一律 import 本常量，配合 Pagination 组件的 :all-value 使用。
 */
export const PAGE_SIZE_ALL = 0;

/**
 * @param rows   全量数据源（ref / computed / getter，通常是页面自己的 filtered）
 * @param defaultPageSize 默认每页条数
 * @returns page / pageSize（可直接 v-model 到 Pagination）、paged 当前页切片、total 总条数、resetPage 重置页码
 */
export function useClientPaging<T>(
  rows: MaybeRefOrGetter<T[]>,
  defaultPageSize = 20,
): {
  page: Ref<number>;
  pageSize: Ref<number>;
  paged: Ref<T[]>;
  all: Ref<T[]>;
  total: Ref<number>;
  totalPages: Ref<number>;
  resetPage: () => void;
} {
  const page = ref(1);
  const pageSize = ref(defaultPageSize);
  const all = computed(() => toValue(rows));
  const total = computed(() => all.value.length);

  const totalPages = computed(() =>
    pageSize.value === PAGE_SIZE_ALL || total.value === 0
      ? 1
      : Math.max(1, Math.ceil(total.value / pageSize.value)),
  );

  const paged = computed(() => {
    if (pageSize.value === PAGE_SIZE_ALL) return all.value;
    const start = (page.value - 1) * pageSize.value;
    return all.value.slice(start, start + pageSize.value);
  });

  // 数据收缩后页码越界时回到最后一页
  watch(totalPages, (n) => {
    if (page.value > n) page.value = n;
  });

  function resetPage() {
    page.value = 1;
  }

  return { page, pageSize, paged, all, total, totalPages, resetPage };
}
