import http from "./http";

async function req<T = any>(p: Promise<any>): Promise<{ success: boolean; message?: string; data: T }> {
  const res = await p;
  const body = res?.data ?? res;
  if (body && typeof body === "object" && "success" in body) {
    return { success: body.success, message: body.message, data: body.data };
  }
  return { success: true, data: body };
}

export interface Direction {
  id?: number;
  code: string;
  displayName: string;
  userCreatable: boolean;
  apiCreatable: boolean;
  autoResolvable: boolean;
  requiresTargetCode: boolean;
  supportsAutoTarget: boolean;
  aisleSource: "FROM" | "TO" | "NONE";
  supportsDirectAisle: boolean;
  resolveOrder: number;
  enabled: boolean;
  description?: string;
}

export const listDirections = () => req<Direction[]>(http.get("/directions"));
export const listActiveDirections = () => req<Direction[]>(http.get("/directions/active"));
export const saveDirection = (data: Partial<Direction>) => req<Direction>(http.post("/directions/save", data));
export const toggleDirection = (id: number, enabled: boolean) =>
  req<void>(http.post(`/directions/toggle/${id}`, null, { params: { enabled } }));
export const deleteDirection = (id: number) => req<void>(http.post(`/directions/delete/${id}`));
