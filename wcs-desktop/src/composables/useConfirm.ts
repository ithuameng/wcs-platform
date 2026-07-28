import { ref } from "vue";

export interface ConfirmOptions {
  title: string;
  message: string;
  danger?: boolean;
  confirmText?: string;
  cancelText?: string;
}

const open = ref(false);
const title = ref("");
const message = ref("");
const danger = ref(false);
const confirmText = ref("确认");
const cancelText = ref("取消");
const busy = ref(false);
let resolver: ((v: boolean) => void) | null = null;

export function confirm(opts: ConfirmOptions): Promise<boolean> {
  title.value = opts.title;
  message.value = opts.message;
  danger.value = !!opts.danger;
  confirmText.value = opts.confirmText || "确认";
  cancelText.value = opts.cancelText || "取消";
  busy.value = false;
  open.value = true;
  return new Promise((resolve) => {
    resolver = resolve;
  });
}

export function useConfirm() {
  function resolve(v: boolean) {
    open.value = false;
    resolver?.(v);
    resolver = null;
  }

  return {
    open,
    title,
    message,
    danger,
    confirmText,
    cancelText,
    busy,
    confirm,
    onOk() {
      resolve(true);
    },
    onCancel() {
      resolve(false);
    },
  };
}
