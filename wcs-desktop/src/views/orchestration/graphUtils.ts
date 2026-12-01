import type { PlanGraphDefinition } from "@/types/flow";

/**
 * 新建完全空白策略图：画布上无任何节点/连线，由用户从左侧自行拖入任务触发与编排结束。
 * 元数据为空；编译校验会提示缺少 START / END 节点。
 */
export function createEmptyGraph(directionCode = ""): PlanGraphDefinition {
  return {
    graphCode: "",
    strategyName: "",
    displayName: "",
    directionCode,
    description: "",
    graphParams: [],
    nodes: [],
    edges: [],
  };
}

/** 深拷贝策略图定义（避免设计器修改污染来源对象） */
export function cloneGraph(graph: PlanGraphDefinition): PlanGraphDefinition {
  return JSON.parse(JSON.stringify(graph)) as PlanGraphDefinition;
}
