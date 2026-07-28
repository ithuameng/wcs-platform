import { ref, provide, inject, type Ref } from "vue";

const KEY = Symbol("crossHighlight");

export interface CrossHighlightAPI {
  codes: Ref<Set<string>>;
  taskNo: Ref<string | null>;
  set: (taskNo: string, codes: string[]) => void;
  clear: () => void;
}

export function provideCrossHighlight(): CrossHighlightAPI {
  const codes = ref<Set<string>>(new Set());
  const taskNo = ref<string | null>(null);

  const api: CrossHighlightAPI = {
    codes,
    taskNo,
    set(tn: string, cs: string[]) {
      codes.value = new Set(cs.filter(Boolean));
      taskNo.value = tn;
    },
    clear() {
      codes.value = new Set();
      taskNo.value = null;
    },
  };

  provide(KEY, api);
  return api;
}

export function useCrossHighlight(): CrossHighlightAPI | null {
  return inject(KEY, null);
}
