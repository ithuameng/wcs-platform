import { inject, onMounted, onUnmounted, ref } from 'vue'
import { WS_CLIENT_KEY } from '../plugin'
import { getWsClient } from '../plugin'
import type { WsMessage } from '../types'

/**
 * 主题订阅 composable：组件挂载时自动订阅，销毁时自动取消。
 *
 * @example
 * ```ts
 * const { data, online } = useTopic<PlcData[]>('plc:rfid')
 * ```
 */
export function useTopic<T = any>(topic: string) {
  const client = inject(WS_CLIENT_KEY) || getWsClient()
  const data = ref<T | null>(null)
  const online = ref(false)
  const type = ref<string | null>(null)

  let unsubs: (() => void)[] = []

  onMounted(() => {
    // 订阅主题
    client.subscribe(topic)

    // 监听推送
    const handler = (msg: WsMessage) => {
      if (msg.topic !== topic) return
      type.value = msg.type || null
      data.value = msg.data as T
    }
    const off = client.on('push', handler)
    unsubs.push(off)

    // 监听连接事件（断线重连后自动恢复订阅已在 client 中处理）
    const offConnected = client.onEvent('connected', () => { online.value = true })
    const offDisconnected = client.onEvent('disconnected', () => { online.value = false })
    unsubs.push(offConnected, offDisconnected)
  })

  onUnmounted(() => {
    client.unsubscribe(topic)
    unsubs.forEach((fn) => fn())
    unsubs = []
  })

  return { data, type, online }
}