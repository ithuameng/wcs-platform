/**
 * 前端偏好持久化 API — 将 localStorage 中的界面配置同步到后端，
 * 浏览器清缓存/换机器后启动时自动恢复。
 */
import http, { unwrap } from "./http";

/** 拉取后端保存的前端偏好 { key: JSON串 } */
export async function fetchPrefs(): Promise<Record<string, string>> {
  const data = await http.get("/ops/prefs").then(unwrap);
  return (data?.prefs as Record<string, string>) ?? {};
}

/** 全量覆盖保存前端偏好 */
export async function savePrefs(prefs: Record<string, string>): Promise<void> {
  await http.put("/ops/prefs", { prefs });
}
