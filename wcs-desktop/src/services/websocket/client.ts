import type { WsMessage, WsConnectionState, MessageHandler, WsEvent, PendingRequest } from './types'

const RECONNECT_DELAYS = [1_000, 2_000, 4_000, 8_000, 16_000, 30_000]
const HEARTBEAT_INTERVAL = 30_000
const HEARTBEAT_TIMEOUT = 3

export class WebSocketClient {
  private ws: WebSocket | null = null
  private url = ''
  private reconnectAttempt = 0
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null
  private heartbeatTimer: ReturnType<typeof setInterval> | null = null
  private heartbeatMissed = 0
  private seq = 0
  private pending = new Map<string, PendingRequest>()
  private handlers = new Map<string, Set<MessageHandler>>()
  private eventHandlers = new Map<WsEvent, Set<() => void>>()
  private subscribedTopics = new Set<string>()
  private _state: WsConnectionState = 'DISCONNECTED'
  private destroyed = false

  get state() { return this._state }

  private setState(s: WsConnectionState) {
    this._state = s
    this.emitEvent(s === 'CONNECTED' ? 'connected'
      : s === 'RECONNECTING' ? 'reconnecting'
      : s === 'DISCONNECTED' ? 'disconnected'
      : 'connected')
  }

  /** 建立连接 */
  connect(url: string) {
    if (this.ws && (this.ws.readyState === WebSocket.OPEN || this.ws.readyState === WebSocket.CONNECTING)) return
    this.url = url
    this.destroyed = false
    this.setState('CONNECTING')

    try {
      this.ws = new WebSocket(url)
    } catch (e) {
      this.scheduleReconnect()
      return
    }

    this.ws.onopen = () => {
      this.reconnectAttempt = 0
      this.heartbeatMissed = 0
      this.setState('CONNECTED')
      this.startHeartbeat()
      this.resubscribe()
    }

    this.ws.onmessage = (event: MessageEvent) => {
      try {
        const msg: WsMessage = JSON.parse(event.data)
        this.handleMessage(msg)
      } catch { /* ignore invalid JSON */ }
    }

    this.ws.onclose = () => {
      this.stopHeartbeat()
      if (!this.destroyed) {
        this.scheduleReconnect()
      } else {
        this.setState('DISCONNECTED')
      }
    }

    this.ws.onerror = () => {
      this.emitEvent('error')
    }
  }

  /** 断开连接 */
  disconnect() {
    this.destroyed = true
    this.cancelReconnect()
    this.stopHeartbeat()
    this.pending.forEach((p) => p.reject(new Error('disconnected')))
    this.pending.clear()
    if (this.ws) {
      this.ws.close()
      this.ws = null
    }
    this.setState('DISCONNECTED')
  }

  /** 发送消息（支持 await 响应） */
  send(action: string, data?: any): Promise<WsMessage> {
    return new Promise((resolve, reject) => {
      if (!this.ws || this.ws.readyState !== WebSocket.OPEN) {
        reject(new Error('not connected'))
        return
      }

      const seq = String(++this.seq)
      const msg: WsMessage = { action, seq, data }

      const timer = setTimeout(() => {
        this.pending.delete(seq)
        reject(new Error(`timeout: ${action}`))
      }, 10_000)

      this.pending.set(seq, { resolve, reject, timer })
      this.ws!.send(JSON.stringify(msg))
    })
  }

  /** 订阅主题 */
  subscribe(topic: string) {
    this.subscribedTopics.add(topic)
    if (this._state === 'CONNECTED') {
      this.send('sub', { topic }).catch(() => {})
    }
  }

  /** 取消订阅 */
  unsubscribe(topic: string) {
    this.subscribedTopics.delete(topic)
    if (this._state === 'CONNECTED') {
      this.send('unsub', { topic }).catch(() => {})
    }
  }

  /** 注册消息处理器 */
  on(action: string, handler: MessageHandler) {
    if (!this.handlers.has(action)) {
      this.handlers.set(action, new Set())
    }
    this.handlers.get(action)!.add(handler)
    return () => this.off(action, handler)
  }

  /** 移除消息处理器 */
  off(action: string, handler: MessageHandler) {
    this.handlers.get(action)?.delete(handler)
  }

  /** 注册连接事件 */
  onEvent(event: WsEvent, handler: () => void) {
    if (!this.eventHandlers.has(event)) {
      this.eventHandlers.set(event, new Set())
    }
    this.eventHandlers.get(event)!.add(handler)
    return () => this.eventHandlers.get(event)?.delete(handler)
  }

  // ==================== 内部 ====================

  private handleMessage(msg: WsMessage) {
    // 请求-响应匹配
    if (msg.seq) {
      const pending = this.pending.get(msg.seq)
      if (pending) {
        clearTimeout(pending.timer)
        this.pending.delete(msg.seq)
        msg.code === 0 || msg.code == null
          ? pending.resolve(msg)
          : pending.reject(new Error(String(msg.data)))
        return
      }
    }

    // 触发注册的 handler
    const handlers = this.handlers.get(msg.action)
    if (handlers) {
      handlers.forEach((h) => h(msg))
    }

    // push 消息也按 topic 触发
    if (msg.action === 'push' && msg.topic) {
      const topicHandlers = this.handlers.get(`topic:${msg.topic}`)
      topicHandlers?.forEach((h) => h(msg))
    }

    this.emitEvent('message')
  }

  private startHeartbeat() {
    this.stopHeartbeat()
    this.heartbeatTimer = setInterval(() => {
      if (++this.heartbeatMissed > HEARTBEAT_TIMEOUT) {
        this.ws?.close()
        return
      }
      this.send('ping').then(() => {
        this.heartbeatMissed = 0
      }).catch(() => {})
    }, HEARTBEAT_INTERVAL)
  }

  private stopHeartbeat() {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer)
      this.heartbeatTimer = null
    }
  }

  private scheduleReconnect() {
    if (this.destroyed) return
    this.setState('RECONNECTING')
    const delay = RECONNECT_DELAYS[Math.min(this.reconnectAttempt, RECONNECT_DELAYS.length - 1)]
    this.reconnectAttempt++
    this.reconnectTimer = setTimeout(() => this.connect(this.url), delay)
  }

  private cancelReconnect() {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = null
    }
  }

  private resubscribe() {
    if (this.subscribedTopics.size > 0) {
      this.subscribedTopics.forEach((topic) => {
        this.send('sub', { topic }).catch(() => {})
      })
    }
  }

  private emitEvent(event: WsEvent) {
    this.eventHandlers.get(event)?.forEach((h) => h())
  }
}