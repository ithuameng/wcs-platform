package com.warehouse.wcs.model;

/**
 * 业务锁释放方式（P4-3）。
 *
 * <p>为什么要显式区分：只给出"截止时间"无法表达"质检没判完就一直扣着"这类语义 ——
 * 那种锁必须有人明确解，不能因为时间到了就自动放行。反过来，
 * "未满 24 小时不许动"这类锁又必须能自动释放，否则现场会忘记解锁。
 * 二者混为一谈，要么丢锁、要么永久卡死。</p>
 */
public enum LockReleaseMode {

    /** 到期自动释放（必须给 releaseAt） */
    TIME("到期自动释放"),

    /** 仅人工释放（releaseAt 可空，填了也不自动释放） */
    MANUAL("人工释放"),

    /** 外部事件释放（由上游回调/接口显式解除，如质检结果回传） */
    EVENT("外部事件释放");

    private final String desc;

    LockReleaseMode(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    public static LockReleaseMode tryParse(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.isEmpty()) {
            return null;
        }
        for (LockReleaseMode m : values()) {
            if (m.name().equalsIgnoreCase(s)) {
                return m;
            }
        }
        return null;
    }
}
