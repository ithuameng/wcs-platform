import axios from "axios";

/** 登录 token 的 localStorage key（登录页/HTTP 层/SSE 共用） */
export const TOKEN_KEY = "wcs-token";

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

/** 清除登录态并通知 App 切回登录页（401 时调用） */
export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY);
  window.dispatchEvent(new CustomEvent("wcs-auth-expired"));
}

/**
 * 后端 API 基地址（动态读取，每个请求生效）：
 * - 浏览器部署：默认空（同源 /api，由 dev proxy 或反代转发）
 * - 桌面端（Electron）：preload 注入 window.WCS_BACKEND_URL（如 http://192.168.1.10:12000）
 * - 可被 localStorage "wcs-backend" 覆盖（桌面端无需改代码即可切换后端）
 */
export function getApiBase(): string {
  if (typeof window === "undefined") return "/api";
  const injected = (window as any).WCS_BACKEND_URL as string | undefined;
  const stored = localStorage.getItem("wcs-backend");
  const origin = (stored || injected || "").replace(/\/+$/, "");
  return origin ? `${origin}/api` : "/api";
}

/** 后端 origin（不含 /api），用于 /actuator 等非 /api 路径 */
export function getBackendOrigin(): string {
  const base = getApiBase();
  return base === "/api" ? "" : base.slice(0, -4);
}

const http = axios.create({
  baseURL: "/api",
  timeout: 15000,
});

// 请求拦截：携带 JWT + 应用后端基地址（桌面端指向独立后端地址）
http.interceptors.request.use((cfg) => {
  cfg.baseURL = getApiBase();
  const t = getToken();
  if (t) {
    cfg.headers.Authorization = `Bearer ${t}`;
  }
  return cfg;
});

http.interceptors.response.use(
  (res) => res,
  (err) => {
    // 401 = 未登录/token 过期 → 切回登录页（登录接口本身除外，避免错误提示被吞）
    if (err?.response?.status === 401 && !err?.config?.url?.includes("/auth/login")) {
      clearAuth();
    }
    return Promise.reject(err);
  }
);

/** 兼容 Spring 返回 { success, data } 或直接 data 的包装 */
export function unwrap<T = any>(r: any): T {
  const data = r?.data ?? r;
  if (data && typeof data === "object" && "success" in data) {
    // 后端用 { success:false, message } 表达业务失败，且 HTTP 状态码仍是 200，
    // 必须在这里抛出，否则调用方会把失败当成功（例如保存规则后列表里没有该规则）。
    if (data.success === false) {
      throw new Error(data.message || data.detail || "操作失败");
    }
    if ("data" in data) {
      return data.data as T;
    }
  }
  return data as T;
}

export default http;
