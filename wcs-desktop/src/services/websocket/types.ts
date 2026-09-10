/** WebSocket 消息协议 */
export interface WsMessage {
  action: string
  seq?: string | null
  code?: number | null
  data?: any
  topic?: string | null
  type?: string | null
}

/** 连接状态 */
export type WsConnectionState = 'DISCONNECTED' | 'CONNECTING' | 'CONNECTED' | 'RECONNECTING'

/** 消息处理器 */
export type MessageHandler = (msg: WsMessage) => void

/** WebSocket 事件 */
export type WsEvent =
  | 'connected'
  | 'disconnected'
  | 'reconnecting'
  | 'message'
  | 'error'

/** 待响应的请求 */
export interface PendingRequest {
  resolve: (value: WsMessage) => void
  reject: (reason: any) => void
  timer: ReturnType<typeof setTimeout>
}