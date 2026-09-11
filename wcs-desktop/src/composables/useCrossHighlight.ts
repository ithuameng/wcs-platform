import { ref, provide, inject, type Ref } from "vue";

const KEY = Symbol("crossHighlight");

export interface CrossHighlightAPI {
  codes: Ref<Set<string>>;
  taskNo: Ref<string | null>;
  /** 起点库位编码 */
  fromCode: Ref<string | null>;
  /** 终点库位编码 */
  toCode: Ref<string | null>;
  set: (taskNo: string, codes: string[], fromCode?: string | null, toCode?: string | null) => void;
  clear: () => void;
}

export function provideCrossHighlight(): CrossHighlightAPI {
  const codes = ref<Set<string>>(new Set());
  const taskNo = ref<string | null>(null);
  const fromCode = ref<string | null>(null);
  const toCode = ref<string | null>(null);

  const api: CrossHighlightAPI = {
    codes,
    taskNo,
    fromCode,
    toCode,
    set(tn: string, cs: string[], fc?: string | null, tc?: string | null) {
      codes.value = new Set(cs.filter(Boolean));
      taskNo.value = tn;
      fromCode.value = fc ?? null;
      toCode.value = tc ?? null;
    },
    clear() {
      codes.value = new Set();
      taskNo.value = null;
      fromCode.value = null;
      toCode.value = null;
    },
  };

  provide(KEY, api);
  return api;
}

export function useCrossHighlight(): CrossHighlightAPI | null {
  return inject(KEY, null);
}
