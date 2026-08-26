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
  directAisles?: string;
  globalDirect?: boolean;
  dockStrategy?: string;
  noRackMode?: boolean;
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
  isPlugin?: boolean;
  needsLatent?: boolean;
  needsCarry?: boolean;
  needsDock?: boolean;
  steps?: any[];
}

export interface ValidateIssue {
  strategy?: string;
  reason?: string;
  severity: string;
  chain?: string;
}

export interface Template {
  templateType: string;
  icon: string;
  tag: string;
  chips: string[];
  sceneName: string;
  sceneCode: string;
  description: string;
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
  directAisles?: string;
  globalDirect?: boolean;
  dockStrategy?: string;
  noRackMode?: boolean;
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
}

export const listScenes = () => req<SceneConfig[]>(http.get("/scene/list"));
export const getActiveScene = () => req<SceneConfig>(http.get("/scene/active"));
export const listTemplates = () => req<Template[]>(http.get("/scene/templates"));
export const listStrategies = () => req<StrategyMeta[]>(http.get("/scene/strategies"));
export const saveScene = (data: any) => req<SceneConfig>(http.post("/scene/save", data));
export const activateSceneByCode = (sceneCode: string) =>
  req<SceneConfig>(http.post("/scene/activateByCode", { sceneCode }));
export const deleteScene = (id: number) => req<any>(http.post(`/scene/delete/${id}`));
export const validateScene = (data: any) =>
  req<{ issues: ValidateIssue[]; errorCount: number; warningCount: number }>(
    http.post("/scene/validate", data)
  );
export const compareScenes = (codeA: string, codeB: string) =>
  req<any>(http.get("/scene/compare", { params: { codeA, codeB } }));

// ==================== 自定义策略 ====================

export interface CustomStep {
  stepNo: number;
  stepType: string;
  fromZone: string;
  fromExpect: string;
  fromAfter: string;
  toZone: string;
  toExpect: string;
  toAfter: string;
  label?: string;
  usePrevToAsFrom?: boolean;
  dynamicSourceAfter?: boolean;
  excludeCodes?: string;
  designatedCodes?: string;
  primaryScope?: string;
  fallbackSources?: { zone: string; expectState: string; scope: string; excludeCodes?: string; designatedCodes?: string }[];
}

export interface CustomStrategy {
  id?: number;
  strategyName: string;
  displayName: string;
  description?: string;
  taskType?: string;
  enabled?: boolean;
  stepDefinitions?: string;
  steps?: CustomStep[];
  stepCount?: number;
  createTime?: string;
}

export const listCustomStrategies = () => req<CustomStrategy[]>(http.get("/custom-strategy/list"));
export const getCustomStrategy = (id: number) => req<CustomStrategy>(http.get(`/custom-strategy/${id}`));
export const saveCustomStrategy = (data: any) =>
  req<CustomStrategy>(http.post("/custom-strategy/save", data));
export const deleteCustomStrategy = (id: number) =>
  req<any>(http.post(`/custom-strategy/delete/${id}`));
export const getStrategyAtoms = () =>
  req<{ stepTypes: any[]; zoneTypes: any[]; positionStates: any[]; builtinStrategies: string[] }>(
    http.get("/custom-strategy/atoms")
  );
