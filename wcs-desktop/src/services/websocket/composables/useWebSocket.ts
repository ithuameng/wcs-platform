import { inject, onMounted, onUnmounted, ref } from 'vue'
import { WS_CLIENT_KEY } from '../plugin'
import type { WsConnectionState, MessageHandler } from '../types'
import { getWsClient } from '../plugin'

/** 基础 WebSocket composable：提供连接状态和收发能力 */
export function useWebSocket() {
  const client = inject(WS_CLIENT_KEY) || getWsClient()
  const state = ref<WsConnectionState>(client.state)
  const online = ref(false)

  let unsubs: (() => void)[] = []

  onMounted(() => {
    unsubs.push(
      client.onEvent('connected', () => { state.value = 'CONNECTED'; online.value = true }),
      client.onEvent('disconnected', () => { state.value = 'DISCONNECTED'; online.value = false }),
      client.onEvent('reconnecting', () => { state.value = 'RECONNECTING'; online.value = false }),
    )
    state.value = client.state
  })

  onUnmounted(() => {
    unsubs.forEach((fn) => fn())
    unsubs = []
  })

  /** 发送消息 */
  function send(action: string, data?: any) {
    return client.send(action, data)
  }

  /** 注册消息监听（组件销毁自动清理） */
  function onMessage(action: string, handler: MessageHandler) {
    const unsub = client.on(action, handler)
    unsubs.push(unsub)
    return unsub
  }

  return { client, state, online, send, onMessage }
}