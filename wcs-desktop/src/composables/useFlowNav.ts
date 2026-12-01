import { ref, provide, inject, type Ref } from "vue";

const KEY = Symbol("flowNav");

export interface FlowNavAPI {
  /** 待在设计器中打开的图编码（一次性消费） */
  targetGraphCode: Ref<string | null>;
  /** 请求打开某张策略图：记忆编码并跳转到流程设计器 */
  openGraph: (graphCode: string) => void;
  /** 消费待打开编码（设计器挂载后调用） */
  consume: () => string | null;
}

/**
 * 由 App.vue 调用并注入：策略图总览 → 流程设计器 的页面跳转与载荷传递。
 */
export function provideFlowNav(onNavigateFlowDesigner: () => void): FlowNavAPI {
  const targetGraphCode = ref<string | null>(null);

  const api: FlowNavAPI = {
    targetGraphCode,
    openGraph(graphCode: string) {
      targetGraphCode.value = graphCode;
      onNavigateFlowDesigner();
    },
    consume() {
      const code = targetGraphCode.value;
      targetGraphCode.value = null;
      return code;
    },
  };

  provide(KEY, api);
  return api;
}

export function useFlowNav(): FlowNavAPI | null {
  return inject(KEY, null);
}
