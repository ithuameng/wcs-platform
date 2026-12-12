import http from "./http";
import { unwrap, TOKEN_KEY } from "./http";

export interface LoginResult {
  token: string;
  username: string;
  displayName: string;
}

/** 登录（成功后 token 存 localStorage，由 http.ts 统一带给后端） */
export async function login(username: string, password: string): Promise<LoginResult> {
  const r: any = await http.post("/auth/login", { username, password }).then(unwrap);
  localStorage.setItem(TOKEN_KEY, r.token);
  return r;
}

/** 创建账号（仅 admin；初始密码由后端固定为 123123） */
export interface CreatedUser {
  username: string;
  displayName: string;
  defaultPassword: string;
}

export async function createUser(username: string, displayName: string): Promise<CreatedUser> {
  return http.post("/auth/users", { username, displayName }).then(unwrap);
}

/** 当前登录用户（token 失效时后端返回 401，http.ts 统一跳登录） */
export async function me(): Promise<{ username: string; displayName: string }> {
  return http.get("/auth/me").then(unwrap);
}

/** 修改密码：成功后后端签发新 token，这里静默替换本地 token */
export async function changePassword(oldPassword: string, newPassword: string): Promise<void> {
  const r: any = await http.put("/auth/password", { oldPassword, newPassword }).then(unwrap);
  if (r?.token) localStorage.setItem(TOKEN_KEY, r.token);
}

/** 登出（无状态，前端丢弃 token） */
export async function logout(): Promise<void> {
  try {
    await http.post("/auth/logout");
  } finally {
    localStorage.removeItem(TOKEN_KEY);
  }
}
