import { ref, provide, inject, type Ref } from "vue";

const KEY = Symbol("exceptionNav");

export interface ExceptionNavAPI {
  /** 待打开的异常单号（ExceptionCenter 消费后 clear） */
  targetExceptionNo: Ref<string | null>;
  navigateToException: (no: string) => void;
  clear: () => void;
}

/**
 * 由 App.vue 调用，注入到所有子组件。
 * onNavigate 回调负责切换页面到 exception（异常中心）。
 * ExceptionCenter 监听 targetExceptionNo 自动打开对应处置抽屉。
 */
export function provideExceptionNav(onNavigate: () => void): ExceptionNavAPI {
  const targetExceptionNo = ref<string | null>(null);

  const api: ExceptionNavAPI = {
    targetExceptionNo,
    navigateToException(no: string) {
      targetExceptionNo.value = no;
      onNavigate();
    },
    clear() {
      targetExceptionNo.value = null;
    },
  };

  provide(KEY, api);
  return api;
}

export function useExceptionNav(): ExceptionNavAPI | null {
  return inject(KEY, null);
}
