import http from "./http";
import { unwrap } from "./http";

/** 系统运行信息（GET /api/system/info） */
export interface SystemInfo {
  /** 应用名（spring.application.name） */
  appName: string;
  /** 当前激活的 profile 列表 */
  profiles: string[];
  /** profile 展示文本，空则为 "default" */
  profileText: string;
  /** 是否处于仿真模式（simulator profile 或 wcs.simulation.enabled=true） */
  simulation: boolean;
  /** 是否启用进程内虚拟 PLC */
  plcSimulation: boolean;
}

/** 拉取系统运行信息（前端顶栏仿真模式提示条用） */
export function getSystemInfo(): Promise<SystemInfo> {
  return http.get("/system/info").then(unwrap);
}
