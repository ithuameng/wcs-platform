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

/** 注册（成功即登录：后端直接签发 token，这里存 localStorage） */
export async function register(
  username: string,
  displayName: string,
  password: string,
  registerCode: string
): Promise<LoginResult> {
  const r: any = await http
    .post("/auth/register", { username, displayName, password, registerCode })
    .then(unwrap);
  localStorage.setItem(TOKEN_KEY, r.token);
  return r;
}

export interface RegisterCodeItem {
  code: string;
  status: "UNUSED" | "USED" | "EXPIRED";
  expireAt: string | null;
  usedBy: string | null;
  usedAt: string | null;
  createBy: string | null;
  createTime: string | null;
}

/** 生成注册码（仅 admin；ttlMinutes 分钟内有效，一次性） */
export async function createRegisterCode(ttlMinutes: number): Promise<RegisterCodeItem> {
  return http.post("/auth/register-codes", { ttlMinutes }).then(unwrap);
}

/** 最近生成的注册码（仅 admin） */
export async function listRegisterCodes(limit = 20): Promise<RegisterCodeItem[]> {
  return http.get("/auth/register-codes", { params: { limit } }).then(unwrap);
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
