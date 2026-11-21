/**
 * 通用 SSE 客户端封装（基于浏览器原生 EventSource）。
 *
 * 特性：
 * - 断线自动重连（EventSource 原生，无需手动处理；恢复后服务端会补发 SNAPSHOT 快照）
 * - 服务端心跳使用 SSE 注释（:ping），不会触发 onmessage
 * - 事件分发：服务端带事件名推送（如 EPC / SNAPSHOT），回调签名 (type, data)
 *
 * 服务端端点：GET /api/sse/stream?topics=a,b,c
 */
import { getToken, getApiBase } from "./http";

export type SseMessageHandler = (type: string, data: any) => void;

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
export function createEventSource(
  topics: string[],
  onMessage: SseMessageHandler,
  events: string[] = []
): EventSource {
  // EventSource 无法携带 Authorization 请求头，登录 token 走 query 参数（后端 JwtInterceptor 支持）
  const token = getToken();
  const url =
    `${getApiBase()}/sse/stream?topics=${encodeURIComponent(topics.join(","))}` +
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
