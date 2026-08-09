import { ref } from "vue";

export interface ToastItem {
  id: number;
  kind: "success" | "error" | "info";
  text: string;
}

const toasts = ref<ToastItem[]>([]);
let seq = 0;

/** 全局 Toast：任意页面调用后，在模板中引入 <ToastHost /> 即可展示 */
export function toast(kind: ToastItem["kind"], text: string) {
  const id = ++seq;
  toasts.value.push({ id, kind, text });
  window.setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id);
  }, 3200);
}

export function useToast() {
  return { toasts, toast };
}
