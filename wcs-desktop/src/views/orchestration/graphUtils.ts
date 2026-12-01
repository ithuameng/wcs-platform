import type { PlanGraphDefinition } from "@/types/flow";

let seq = 0;

/** 生成画布节点 id（仅前端唯一，后端落库时沿用） */
function newNodeId(prefix = "n"): string {
  seq += 1;
  return `${prefix}_${Date.now().toString(36)}${seq.toString(36)}`;
}

/** 新建空白策略图：仅含「任务触发」与「编排结束」两个节点，元数据为空 */
export function createEmptyGraph(directionCode = ""): PlanGraphDefinition {
  return {
    graphCode: "",
    strategyName: "",
    displayName: "",
    directionCode,
    description: "",
    graphParams: [],
    nodes: [
      {
        nodeId: newNodeId("start"),
        nodeType: "START",
        label: "任务触发",
        position: { x: 0, y: 0 },
        params: {},
      },
      {
        nodeId: newNodeId("end"),
        nodeType: "END",
        label: "编排结束",
        position: { x: 0, y: 480 },
        params: {},
      },
    ],
    edges: [],
  };
}

/** 深拷贝策略图定义（避免设计器修改污染来源对象） */
export function cloneGraph(graph: PlanGraphDefinition): PlanGraphDefinition {
  return JSON.parse(JSON.stringify(graph)) as PlanGraphDefinition;
}
