import { isRef, onBeforeUnmount, ref, watch, type Ref } from "vue";
import { createEventSource } from "@/api/sse";
import type { SseMessageHandler } from "@/api/sse";

/**
 * SSE 连接生命周期 composable：
 * - enabled 为 true（或 ref 变 true）时建立连接，false / 组件卸载时断开；
 * - 各消费方独立一条连接（同标签页 2~3 条开销可忽略），避免共享连接的
 *   topic 聚合与动态重订阅复杂度；
 * - 断线由 EventSource 原生自动重连，重连成功后服务端补发 SNAPSHOT 快照校正。
 *
 * @param topics    订阅的 topic 列表
 * @param events    需要监听的命名事件名（服务端 SseEmitter.event().name() 推送）
 * @param onMessage 统一消息回调 (type, data)，type 为事件名
 * @param enabled   连接开关；传 Ref 时自动跟随其变化，默认常开
 */
export function useSse(
  topics: string[],
  events: string[],
  onMessage: SseMessageHandler,
  enabled: Ref<boolean> | boolean = true,
) {
  const enabledRef = isRef(enabled) ? enabled : ref(enabled);
  let es: EventSource | null = null;
  /** 连接代次：createEventSource 异步认领 clientId 期间可能被 stop/重启，迟到连接丢弃 */
  let gen = 0;

  function start() {
    stop();
    if (!enabledRef.value) return;
    const myGen = ++gen;
    createEventSource(topics, onMessage, events).then((source) => {
      // 认领 id 期间可能已 stop/重启：迟到连接直接关闭丢弃
      if (myGen !== gen) {
        source.close();
        return;
      }
      es = source;
    });
  }

  function stop() {
    gen++;
    if (es) {
      es.close();
      es = null;
    }
  }

  watch(
    enabledRef,
    (v) => {
      if (v) start();
      else stop();
    },
    { immediate: true },
  );
  onBeforeUnmount(stop);

  return { start, stop };
}
