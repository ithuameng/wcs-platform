/**
 * 通用 SSE 客户端封装（基于浏览器原生 EventSource）。
 *
 * 特性：
 * - 断线自动重连（EventSource 原生，无需手动处理；恢复后服务端会补发 SNAPSHOT 快照）
 * - 会话级稳定 clientId：同标签页刷新复用连接 id，服务端覆盖旧订阅（连接数不再虚增）
 * - 多标签页 id 认领互斥（BroadcastChannel），避免复制出的同 id 互相顶掉订阅
 * - 服务端心跳使用 SSE 注释（:ping），不会触发 onmessage
 * - 事件分发：服务端带事件名推送（如 EPC / SNAPSHOT），回调签名 (type, data)
 *
 * 服务端端点：GET /api/sse/stream?topics=a,b,c&clientId=xxx
 */
import { getToken, getApiBase } from "./http";

export type SseMessageHandler = (type: string, data: any) => void;

/** sessionStorage 中存放会话级 clientId 的 key */
const CLIENT_ID_KEY = "sse-client-id";
/** 认领 id 后等待"已被占用"回应的时长（ms） */
const CLAIM_WAIT_MS = 120;

/** 占住当前 id 的常驻通道：其他标签页认领同 id 时回复 in-use */
let guardChannel: BroadcastChannel | null = null;

function randomClientId(): string {
  return `sse-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
}

/**
 * 占住当前 id：新标签页认领同 id 时回复 in-use（防止它顶掉本标签页的订阅）。
 *
 * sessionStorage 在"新标签页打开链接"时可能被浏览器复制，导致两个标签页拿到同一个
 * clientId —— 服务端 connect 按 id 覆盖订阅，后连的一方会让先连的收不到推送。
 * BroadcastChannel 认领互斥解决该冲突；不可用时跳过（退化为可能互顶，正常使用罕见）。
 */
function guardClientId(id: string): void {
  try {
    guardChannel?.close();
    guardChannel = new BroadcastChannel(`sse-id-claim-${id}`);
    guardChannel.onmessage = (e) => {
      if (e.data === "claim") guardChannel?.postMessage("in-use");
    };
  } catch {
    guardChannel = null;
  }
}

/** 尝试认领 id：等待 CLAIM_WAIT_MS 内无人回应 in-use 则视为空闲 */
function claimClientId(id: string): Promise<boolean> {
  return new Promise((resolve) => {
    try {
      const bc = new BroadcastChannel(`sse-id-claim-${id}`);
      const done = (taken: boolean) => {
        bc.close();
        resolve(taken);
      };
      bc.onmessage = (e) => {
        if (e.data === "in-use") done(true);
      };
      bc.postMessage("claim");
      setTimeout(() => done(false), CLAIM_WAIT_MS);
    } catch {
      resolve(false);
    }
  });
}

/** 取（或生成）本标签页的稳定 clientId，多标签页冲突时换新 id 重试 */
async function resolveClientId(): Promise<string> {
  let id = sessionStorage.getItem(CLIENT_ID_KEY) || "";
  if (!id) {
    id = randomClientId();
    sessionStorage.setItem(CLIENT_ID_KEY, id);
  }
  for (let i = 0; i < 3; i++) {
    if (!(await claimClientId(id))) {
      guardClientId(id);
      return id;
    }
    // 被别的标签页占用：换新 id 再试
    id = randomClientId();
    sessionStorage.setItem(CLIENT_ID_KEY, id);
  }
  guardClientId(id);
  return id;
}

/**
 * 建立 SSE 连接。
 *
 * 注意：服务端用 SseEmitter.event().name(...) 推送的是"命名事件"（如 EPC / SNAPSHOT），
 * 浏览器 onmessage 只触发不带 event: 字段的默认消息，命名事件必须 addEventListener
 * 才能收到，因此额外传入需要监听的事件名列表。
 *
 * @param topics   订阅的 topic 列表（?topics=a,b,c）
 * @param onMessage 统一消息回调 (type, data)，type 为事件名（默认消息为 "message"）
 * @param events   需要额外监听的命名事件名列表
 */
export async function createEventSource(
  topics: string[],
  onMessage: SseMessageHandler,
  events: string[] = []
): Promise<EventSource> {
  const clientId = await resolveClientId();
  // EventSource 无法携带 Authorization 请求头，登录 token 走 query 参数（后端 JwtInterceptor 支持）
  const token = getToken();
  const url =
    `${getApiBase()}/sse/stream?topics=${encodeURIComponent(topics.join(","))}` +
    `&clientId=${encodeURIComponent(clientId)}` +
    (token ? `&token=${encodeURIComponent(token)}` : "");
  const es = new EventSource(url);
  const dispatch = (type: string) => (e: MessageEvent) => {
    try {
      onMessage(type, JSON.parse(e.data));
    } catch {
      // 忽略非 JSON 消息（框架注释、空行等）
    }
  };
  es.onmessage = dispatch("message");
  events.forEach((name) => es.addEventListener(name, dispatch(name)));
  return es;
}
