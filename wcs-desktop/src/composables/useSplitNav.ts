import { provide, inject } from "vue";

const KEY = Symbol("splitNav");

export interface SplitNavAPI {
  /** 以指定页面进入分屏：left=左栏，right=右栏 */
  openSplit: (left: string, right: string) => void;
  /** 退出分屏并恢复侧边栏展开 */
  closeSplit: () => void;
}

/**
 * 由 App.vue 提供，供业务页面请求特定的分屏布局。
 * App 负责校验页面 key、移动端回落、侧边栏与顶部 tab 同步。
 */
export function provideSplitNav(
  openSplit: (left: string, right: string) => void,
  closeSplit: () => void
): SplitNavAPI {
  const api: SplitNavAPI = { openSplit, closeSplit };
  provide(KEY, api);
  return api;
}

export function useSplitNav(): SplitNavAPI | null {
  return inject(KEY, null);
}
