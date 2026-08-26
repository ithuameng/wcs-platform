/**
 * 初始化向导 API
 */
import http, { unwrap } from "./http";

// ==================== 类型定义 ====================

/** 库位网格生成参数 */
export interface PositionGridParams {
  prefix: string;
  separator: string;
  aislePrefix: string;
  aislePad: number;
  rowPad: number;
  colPad: number;
  layerPad: number;
  aisleMin: number;
  aisleMax: number;
  rowMin: number;
  rowMax: number;
  colMin: number;
  colMax: number;
  layerMin: number;
  layerMax: number;
}

/** 场景模板信息 */
export interface SceneTemplate {
  sceneCode: string;
  sceneName: string;
  description: string;
  chips: string[];
}

/** 初始化请求 */
export interface SetupRequest {
  sceneCode: string;
  positionGrid?: PositionGridParams | null;
  /** 跳过库位生成（true 时不生成任何库位） */
  skipPositions?: boolean;
}

/** 初始化状态 */
export interface SetupStatus {
  initialized: boolean;
  activeScene?: string;
  activeSceneName?: string;
}

/** 初始化结果 */
export interface SetupResult {
  success: boolean;
  message: string;
  steps: string[];
}

// ==================== API 函数 ====================

/** 查询初始化状态 */
export async function getSetupStatus(): Promise<SetupStatus> {
  return http.get("/setup/status").then(unwrap);
}

/** 获取可用场景模板 */
export async function getSceneTemplates(): Promise<SceneTemplate[]> {
  return http.get("/setup/templates").then(unwrap);
}

/** 一键完成初始化 */
export async function completeSetup(req: SetupRequest): Promise<SetupResult> {
  return http.post("/setup/complete", req).then(unwrap);
}
