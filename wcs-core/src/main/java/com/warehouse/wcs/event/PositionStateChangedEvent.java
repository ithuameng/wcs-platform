package com.warehouse.wcs.event;

/**
 * 库位状态变更事件
 * <p>
 * 当 PositionService 发生锁/解锁/绑定/回滚等操作时发布，
 * 由 LocationWsBridge 桥接到 WebSocket {@code ops:location} 主题。
 */
public class PositionStateChangedEvent {

    public enum Action {
        LOCK,
        UNLOCK,
        BIND_RACK,
        BIND_PALLET,
        UNBIND_PALLET,
        UNBIND_RACK,
        ROLLBACK,
        FORCE_UNLOCK,
        INITIALIZE
    }

    private final Action action;
    private final String positionCode;
    private final String oldState;
    private final String newState;
    private final String taskNo;

    public PositionStateChangedEvent(Action action, String positionCode,
                                     String oldState, String newState, String taskNo) {
        this.action = action;
        this.positionCode = positionCode;
        this.oldState = oldState;
        this.newState = newState;
        this.taskNo = taskNo;
    }

    public Action getAction() { return action; }
    public String getPositionCode() { return positionCode; }
    public String getOldState() { return oldState; }
    public String getNewState() { return newState; }
    public String getTaskNo() { return taskNo; }
}