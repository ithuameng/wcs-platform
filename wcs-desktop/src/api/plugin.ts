import http from "./http";
import { unwrap } from "./http";

// ===== 策略插件管理 =====

/** 插件 Jar 内的策略信息 */
export interface PluginStrategyInfo {
  name: string;
  displayName?: string;
  description?: string;
  group?: string;
  taskType?: string;
  stepCount?: number;
  needsLatent?: boolean;
  needsCarry?: boolean;
}

/** 已安装的插件 Jar */
export interface PluginJarInfo {
  name: string;
  size: number;
  path: string;
  loaded: boolean;
  strategies: PluginStrategyInfo[];
}

/** 插件列表接口返回 */
export interface PluginListData {
  pluginDir: string;
  jarCount: number;
  jars: PluginJarInfo[];
}

/** 上传结果 */
export interface UploadResult {
  jarName: string;
  strategies: string[];
}

/** 重载结果 */
export interface ReloadResult {
  strategies: string[];
}

/** 查询已安装插件列表 */
export async function getPluginList(): Promise<PluginListData> {
  return http.get("/plugin/list").then(unwrap);
}

/** 上传策略 Jar 并热加载 */
export async function uploadPlugin(file: File): Promise<UploadResult> {
  const fd = new FormData();
  fd.append("file", file);
  return http
    .post("/plugin/upload", fd, { timeout: 120000 })
    .then(unwrap);
}

/** 重新扫描 plugins/ 目录，重载全部插件 */
export async function reloadAllPlugins(): Promise<ReloadResult> {
  return http.post("/plugin/reload").then(unwrap);
}

/** 重载单个插件 Jar */
export async function reloadPluginJar(jarName: string): Promise<ReloadResult> {
  return http
    .post(`/plugin/reload/${encodeURIComponent(jarName)}`)
    .then(unwrap);
}

/** 卸载并删除插件 Jar */
export async function deletePluginJar(jarName: string): Promise<unknown> {
  return http
    .post(`/plugin/delete/${encodeURIComponent(jarName)}`)
    .then(unwrap);
}

/** 下载策略开发模板源码（zip） */
export async function downloadTemplate(): Promise<void> {
  const res = await http.get("/plugin/template", { responseType: "blob" });
  const blob = new Blob([res.data], { type: "application/zip" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "wcs-strategy-template.zip";
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
