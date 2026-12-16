import { ref } from "vue";

export interface ToastItem {
  id: number;
  kind: "success" | "error" | "info";
  text: string;
}

const toasts = ref<ToastItem[]>([]);
let seq = 0;

/** Toast 停留时长：底部倒计时条与这里保持一致 */
export const TOAST_DURATION_MS = 3200;

/** 全局 Toast：任意页面调用 toast() 即可，展示由 App.vue 根层的 <ToastHost /> 统一负责 */
export function toast(kind: ToastItem["kind"], text: string) {
  const id = ++seq;
  toasts.value.push({ id, kind, text });
  window.setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }, TOAST_DURATION_MS);
}

export function useToast() {
  return { toasts, toast };
}
