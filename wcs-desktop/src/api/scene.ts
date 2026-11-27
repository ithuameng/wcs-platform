import http from "./http";

async function req<T = any>(p: Promise<any>): Promise<{ success: boolean; message?: string; data: T }> {
  const res = await p;
  const body = res?.data ?? res;
  if (body && typeof body === "object" && "success" in body) {
    return { success: body.success, message: body.message, data: body.data };
  }
  return { success: true, data: body };
}

// ==================== 场景管理 ====================

export interface FlowRule {
  sourceZones?: string[];
  targetZones?: string[];
  sourceExpect?: string;
  targetExpect?: string;
  taskLabels?: Record<string, string>;
}

export interface SceneConfig {
  id?: number;
  sceneCode: string;
  sceneName: string;
  description?: string;
  active?: boolean;
  latentEnabled: boolean;
  carryEnabled: boolean;
  inboundEnabled: boolean;
  outboundEnabled: boolean;
  moveEnabled: boolean;
  replenishEnabled: boolean;
  inboundStrategyChain: string[];
  outboundStrategyChain: string[];
  replenishStrategyChain: string[];
  moveStrategyChain: string[];
  enabledDirections?: string[];
  strategyChains?: Record<string, string[]>;
  directAisles?: string;
  globalDirect?: boolean;
  dockStrategy?: string;
  noRackMode?: boolean;
  /** 失败补偿模式：NONE / AUTO / MANUAL */
  compensationMode?: string;
  /** 补偿落点：ORIGIN / ABNORMAL_AREA / HOLD */
  compensationTarget?: string;
  replenishAutoStart?: boolean;
  replenishThreshold?: number;
  replenishIntervalSec?: number;
  orderPoolEnabled?: boolean;
  accumulationSeconds?: number;
  maxActiveChannels?: number;
  maxWaitMinutes?: number;
  retryIntervalMs?: number;
  timeoutCheckIntervalMs?: number;
  aislePriorityEnabled?: boolean;
  aislePriorityMaxWaitMs?: number;
  hotAisleEnabled?: boolean;
  highPriorityAisles?: string;
  hotAisleBoostFactor?: number;
  taskFlowRules?: string;
  inboundTaskLabels?: string;
  steps?: any[];
}

export interface StrategyMeta {
  name: string;
  displayName?: string;
  description?: string;
  group?: string;
  taskType?: string;
  stepCount?: number;
  agvTypes?: string;
  isBuiltin?: boolean;
  needsLatent?: boolean;
  needsCarry?: boolean;
  needsDock?: boolean;
  priority?: number;
  requiredClasses?: string[];
  steps?: any[];
  /** 实现类全限定名（/scene/strategies 返回，供前端展示注册来源） */
  className?: string;
  /** 实现类简单类名 */
  simpleClassName?: string;
  /** 是否自声明能力（StrategyCapability） */
  hasCapability?: boolean;
}

export interface ValidateIssue {
  strategy?: string;
  reason?: string;
  severity: string;
  chain?: string;
}

export const listScenes = () => req<SceneConfig[]>(http.get("/scene/list"));
export const getActiveScene = () => req<SceneConfig>(http.get("/scene/active"));
export const listStrategies = () => req<StrategyMeta[]>(http.get("/scene/strategies"));
export const saveScene = (data: any) => req<SceneConfig>(http.post("/scene/save", data));
export const activateSceneByCode = (sceneCode: string) =>
  req<SceneConfig>(http.post("/scene/activateByCode", { sceneCode }));
export const deleteScene = (id: number) => req<any>(http.post(`/scene/delete/${id}`));
export const validateScene = (data: any) =>
  req<{ issues: ValidateIssue[]; errorCount: number; warningCount: number }>(
    http.post("/scene/validate", data)
  );
