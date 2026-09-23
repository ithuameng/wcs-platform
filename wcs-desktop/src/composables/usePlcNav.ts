import { ref, provide, inject, type Ref } from "vue";

const KEY = Symbol("plcNav");

export interface PlcNavAPI {
  targetDeviceCode: Ref<string | null>;
  navigateToDeviceVars: (code: string) => void;
  clear: () => void;
}

/**
 * 由 App.vue 调用，注入到所有子组件。
 * onNavigateDeviceVars 回调负责切换页面到 plcVariable。
 */
export function providePlcNav(onNavigateDeviceVars: () => void): PlcNavAPI {
  const targetDeviceCode = ref<string | null>(null);

  const api: PlcNavAPI = {
    targetDeviceCode,
    navigateToDeviceVars(code: string) {
      targetDeviceCode.value = code;
      onNavigateDeviceVars();
    },
    clear() {
      targetDeviceCode.value = null;
    },
  };

  provide(KEY, api);
  return api;
}

export function usePlcNav(): PlcNavAPI | null {
  return inject(KEY, null);
}