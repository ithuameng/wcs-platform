package com.warehouse.wcs.service.position;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无主锁「业务阻塞」登记表。
 *
 * <p>用于回答一个问题：<b>这个无主锁是不是真的挡住了任务编排？</b>
 *
 * <p>背景：state=LOCKED 且 lockedByTask=null（无主锁）本身是数据不自洽的异常态，
 * 但它未必立刻造成业务影响——例如人工把某个冷门库位设成了锁定，
 * 而近期没有任何任务需要用到它，此时自动恢复反而会与人工意图冲突。
 *
 * <p>因此在 {@link PositionService#lockPosition} 预锁失败处埋点：
 * 当任务确实因为该无主锁而拿不到库位时登记一次，
 * 巡检据此区分「已证实阻塞」与「暂时无人使用」两种情形：
 * <ul>
 *   <li>已阻塞 → 自动恢复 + ERROR 告警</li>
 *   <li>未阻塞 → 仅 WARN 记录，不动它</li>
 * </ul>
 *
 * <p><b>刻意不依赖任何 Spring Bean</b>，避免引入循环依赖；
 * 未装配时 PositionService 静默降级为「永不阻塞」。
 */
@Component
public class UnownedLockRegistry {

    /** 库位编码 → 最近一次被预锁失败（阻塞）的时间戳 */
    private final Map<String, Long> blockedAt = new ConcurrentHashMap<>();

    /**
     * 登记一次阻塞事件：某任务因该库位是无主锁而预锁失败。
     *
     * @param code 库位编码
     */
    public void record(String code) {
        if (code == null) return;
        blockedAt.put(code, System.currentTimeMillis());
    }

    /**
     * 判断该库位在最近时间窗口内是否阻塞过任务编排。
     *
     * @param code      库位编码
     * @param windowMs  时间窗口（毫秒）
     * @return true=窗口内阻塞过业务
     */
    public boolean isBlocked(String code, long windowMs) {
        if (code == null) return false;
        Long t = blockedAt.get(code);
        if (t == null) return false;
        return System.currentTimeMillis() - t <= windowMs;
    }

    /**
     * 清除该库位的阻塞记录（恢复成功后调用）。
     *
     * @param code 库位编码
     */
    public void clear(String code) {
        if (code == null) return;
        blockedAt.remove(code);
    }

    /**
     * 清理过期的阻塞记录，避免长时间运行后 Map 无限增长。
     *
     * @param maxAgeMs 超过该时长的记录视为过期
     * @return 清理掉的记录数
     */
    public int evictExpired(long maxAgeMs) {
        long now = System.currentTimeMillis();
        int n = 0;
        for (Map.Entry<String, Long> e : blockedAt.entrySet()) {
            Long t = e.getValue();
            if (t == null || now - t > maxAgeMs) {
                blockedAt.remove(e.getKey());
                n++;
            }
        }
        return n;
    }

    /** 当前登记在册的库位数量（监控用） */
    public int size() {
        return blockedAt.size();
    }
}
