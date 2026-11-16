package com.warehouse.wcs.model;

/**
 * 库位业务锁类型（P4-3）。
 *
 * <p>与 {@link PositionState#LOCKED} 的区别：LOCKED 是"某个任务正在用这个库位"，
 * 生命周期由任务驱动（加锁→步骤完成→自动解锁），只持续几分钟。
 * 业务锁是"业务上不允许动这个库位"，可能持续数小时甚至数天，由业务规则或人工释放。</p>
 *
 * <p>两者可以同时存在：库位被任务锁住时也能被打上 QC 锁 —— 在途任务照常跑完，
 * 但之后任何新任务都不得再占用它。这正是"并存互不干扰"的含义。</p>
 */
public enum LocationLockType {

    /** 任务占位（跨天预约/外部预占；内存中的普通任务锁仍由 LOCKED 表达，不走本类型） */
    TASK("任务占位"),

    /** 质检扣留：待检、待判定，禁止出入库 */
    QC("质检扣留"),

    /** 人工挂起：现场人为冻结，通常配合手动释放 */
    HOLD("人工挂起"),

    /** 隔离待处理：异常货/待处理货，禁止自动派单 */
    ISOLATION("隔离待处理");

    private final String desc;

    LocationLockType(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 宽松解析（大小写不敏感，容忍空白）。
     *
     * @return 解析失败返回 null，由调用方给出「未知锁类型」提示
     */
    public static LocationLockType tryParse(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.isEmpty()) {
            return null;
        }
        for (LocationLockType t : values()) {
            if (t.name().equalsIgnoreCase(s)) {
                return t;
            }
        }
        return null;
    }
}
