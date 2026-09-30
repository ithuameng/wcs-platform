package com.warehouse.wcs.sse;

/**
 * 连接快照提供者 —— 业务方按 topic 注册，客户端建立连接时由框架
 * 立即补发一次该 topic 的当前状态快照（以 {@code SNAPSHOT} 事件发送）。
 *
 * <p>用途：SSE 推送通常"仅变化时发送"，新连接如果不补快照就拿不到现状
 * （例如 RFID 的 EPC 长时间不变时）。注册后连接即得全量现状。
 *
 * <p>返回值约定：业务数据对象（框架序列化为 JSON）；返回 {@code null}
 * 表示无快照可发（跳过，不推送）。
 */
@FunctionalInterface
public interface SseSnapshotProvider {

    /**
     * 返回指定 topic 的当前快照数据。
     *
     * @param topic 订阅主题
     * @return 快照数据对象，或 null 表示无快照
     */
    Object snapshotFor(String topic);
}
