import type { App, InjectionKey } from 'vue'
import { WebSocketClient } from './client'

export const WS_CLIENT_KEY: InjectionKey<WebSocketClient> = Symbol('ws')

let _client: WebSocketClient | null = null

/** 获取全局 WebSocket 客户端实例 */
export function getWsClient(): WebSocketClient {
  if (!_client) {
    _client = new WebSocketClient()
  }
  return _client
}

/** Vue 插件：在 app 中注入全局 $ws */
export const WebSocketPlugin = {
  install(app: App, options?: { url?: string }) {
    const client = getWsClient()
    app.provide(WS_CLIENT_KEY, client)
    app.config.globalProperties.$ws = client

    const defaultUrl = options?.url || `ws://${location.hostname}:9090/ws`
    client.connect(defaultUrl)
  },
}