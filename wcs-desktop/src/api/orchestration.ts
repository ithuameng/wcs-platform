import http, { unwrap } from "./http";
import type { PlanGraphDefinition } from "@/types/flow";

/**
 * 流程设计器 REST 层。
 *
 * 后端 /api/orchestration/graph/* 已落地（t_orchestration_graph 持久化）：
 * 策略图以数据库为唯一事实源，localStorage 仅作离线镜像，便于后端不可用时仍可查看。
 */

export interface NodeTypeDTO {
  kind: string;
  displayName?: string;
  requiresVehicle?: boolean;
  availableOps?: string[];
}

/** 策略图列表项：图定义主体 + 后端补充的运行元信息 */
export interface GraphSummary extends PlanGraphDefinition {
  /** 是否启用（仅启用中的图会被编排链路解析执行） */
  enabled?: boolean;
  nodeCount?: number;
  stepCount?: number;
  createTime?: string;
  updateTime?: string;
}

/** 后端编译校验结果（不落库） */
export interface GraphValidation {
  ok: boolean;
  stepCount: number;
  diagnostics: Array<{ level: "error" | "warning"; message: string }>;
  steps: Array<Record<string, any>>;
}

const LS_KEY = "wcs-flow-graphs";

/** 未保存草稿：独立于已保存图的离线镜像，编辑中自动暂存、保存成功后清除 */
const DRAFT_KEY = "wcs-flow-draft";

export interface GraphDraft {
  savedAt: number;
  graph: PlanGraphDefinition;
}

export function readDraft(): GraphDraft | null {
  try {
    const raw = localStorage.getItem(DRAFT_KEY);
    if (!raw) return null;
    const obj = JSON.parse(raw);
    return obj && typeof obj.savedAt === "number" && obj.graph ? (obj as GraphDraft) : null;
  } catch {
    return null;
  }
}

export function writeDraft(graph: PlanGraphDefinition): void {
  try {
    localStorage.setItem(DRAFT_KEY, JSON.stringify({ savedAt: Date.now(), graph } satisfies GraphDraft));
  } catch {
    /* 忽略 localStorage 配额异常 */
  }
}

export function clearDraft(): void {
  try {
    localStorage.removeItem(DRAFT_KEY);
  } catch {
    /* 忽略 localStorage 异常 */
  }
}

export function readLocalGraphs(): PlanGraphDefinition[] {
  try {
    const raw = localStorage.getItem(LS_KEY);
    if (!raw) return [];
    const arr = JSON.parse(raw);
    return Array.isArray(arr) ? (arr as PlanGraphDefinition[]) : [];
  } catch {
    return [];
  }
}

function writeLocal(graphs: PlanGraphDefinition[]): void {
  try {
    localStorage.setItem(LS_KEY, JSON.stringify(graphs));
  } catch {
    /* 忽略 localStorage 配额异常 */
  }
}

/** 列出策略图：数据库为准，后端不可用时回落本地镜像 */
export async function listGraphs(): Promise<GraphSummary[]> {
  try {
    const data = unwrap<GraphSummary[]>(await http.get("/orchestration/graph/list"));
    if (Array.isArray(data)) {
      writeLocal(data);
      return data;
    }
  } catch {
    /* 后端未上线，回落本地镜像 */
  }
  return readLocalGraphs();
}

/** 策略图详情 */
export async function getGraph(graphCode: string): Promise<PlanGraphDefinition | null> {
  try {
    return unwrap<PlanGraphDefinition>(await http.get(`/orchestration/graph/detail/${encodeURIComponent(graphCode)}`));
  } catch {
    return null;
  }
}

/** 保存策略图：先写本地镜像防丢，再落库；落库失败向上抛出由调用方提示 */
export async function saveGraph(graph: PlanGraphDefinition): Promise<void> {
  const all = readLocalGraphs();
  const idx = all.findIndex((g) => g.graphCode === graph.graphCode);
  if (idx >= 0) all[idx] = graph;
  else all.push(graph);
  writeLocal(all);

  await unwrap(await http.post("/orchestration/graph/save", graph));
}

/** 删除策略图 */
export async function deleteGraph(graphCode: string): Promise<void> {
  writeLocal(readLocalGraphs().filter((g) => g.graphCode !== graphCode));
  await unwrap(await http.delete(`/orchestration/graph/${encodeURIComponent(graphCode)}`));
}

/** 启用 / 停用策略图 */
export async function setGraphEnabled(graphCode: string, enabled: boolean): Promise<void> {
  await unwrap(
    await http.post(`/orchestration/graph/${encodeURIComponent(graphCode)}/enabled`, undefined, {
      params: { enabled },
    })
  );
}

/** 后端编译校验（把图定义编译为步骤链，返回诊断与步骤预览，不落库） */
export async function validateGraph(graph: PlanGraphDefinition): Promise<GraphValidation> {
  return unwrap<GraphValidation>(await http.post("/orchestration/graph/validate", graph));
}

/** 拉取后端已注册的步骤种类（StepKindDescriptor），用于覆盖前端内置目录 */
export async function fetchNodeTypes(): Promise<NodeTypeDTO[] | null> {
  try {
    const data = unwrap<NodeTypeDTO[]>(await http.get("/orchestration/graph/node-types"));
    if (Array.isArray(data) && data.length > 0) return data;
  } catch {
    /* 静默：使用内置目录 */
  }
  return null;
}

/** EL 文本 -> 策略图 JSON（文本视图「应用到画布」） */
export async function parseElGraph(text: string): Promise<PlanGraphDefinition> {
  return unwrap<PlanGraphDefinition>(await http.post("/orchestration/graph/el/parse", { text }));
}

/** 策略图 JSON -> EL 文本（文本视图「从当前图生成」） */
export async function renderElText(graph: PlanGraphDefinition): Promise<string> {
  const data = unwrap<{ text: string }>(await http.post("/orchestration/graph/el/render", { graph }));
  return data && typeof data.text === "string" ? data.text : "";
}

/** EL 语法示例文本（文本视图占位/上手参考） */
export async function fetchElSample(): Promise<string> {
  try {
    const data = unwrap<{ text: string }>(await http.get("/orchestration/graph/el/sample"));
    return data && typeof data.text === "string" ? data.text : "";
  } catch {
    return "";
  }
}
