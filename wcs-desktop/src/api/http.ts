import axios from "axios";

const http = axios.create({
  baseURL: "/api",
  timeout: 15000,
});

http.interceptors.response.use(
  (res) => res,
  (err) => Promise.reject(err)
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
