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
  if (data && typeof data === "object" && "data" in data && "success" in data) {
    return data.data as T;
  }
  return data as T;
}

export default http;
