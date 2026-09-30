package com.warehouse.wcs.sse;

/**
 * SSE 发布门面 —— 业务方唯一需要注入的类。
 *
 * <p>用法：
 * <pre>
 * &#64;Component
 * public class XxxSseBridge {
 *     private final SsePushService ssePush;
 *
 *     public XxxSseBridge(SsePushService ssePush) {
 *         this.ssePush = ssePush;
 *         // 可选：注册连接快照提供者（连接建立时立即补发当前现状）
 *         ssePush.registerSnapshotProvider("order", topic -> Map.of("orders", latestOrders));
 *     }
 *
 *     // 数据变化时推送
 *     public void onOrderChanged(Order o) {
 *         ssePush.publish("order", "ORDER_CHANGED", o);
 *     }
 * }
 * </pre>
 */
public class SsePushService {

    private final SseHub hub;

    public SsePushService(SseHub hub) {
        this.hub = hub;
    }

    /**
     * 向订阅了指定 topic 的所有客户端广播一条事件。
     *
     * @param topic     订阅主题（客户端连接时通过 {@code ?topics=...} 声明）
     * @param eventName SSE 事件名（前端 {@code event.type}）
     * @param data      业务数据（序列化为 JSON，作为 {@code event.data}）
     */
    public void publish(String topic, String eventName, Object data) {
        hub.publish(topic, eventName, data);
    }

    /**
     * 注册指定 topic 的连接快照提供者：客户端建立连接时立即补发一次当前现状。
     *
     * @param topic    订阅主题
     * @param provider 快照提供者（返回 null 表示无快照）
     */
    public void registerSnapshotProvider(String topic, SseSnapshotProvider provider) {
        hub.registerSnapshotProvider(topic, provider);
    }

    /** 当前在线客户端数 */
    public int activeClients() {
        return hub.activeClients();
    }
}
