package com.warehouse.wcs.service.position;

import com.warehouse.wcs.kernel.port.UnownedLockPort;

import com.warehouse.wcs.model.Position;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 无主锁巡检器 — 定时检测并自愈「状态为 LOCKED 但没有任务持有」的库位。
 *
 * <h3>什么是无主锁</h3>
 * state=LOCKED 且 lockedByTask=null。正常业务下 LOCKED 必然伴随 taskNo
 * （casLock / restoreLock 都会写 token），所以这种组合是数据不自洽的异常态。
 * 典型成因是库位管理把状态直接改成 LOCKED —— replacePosition 只写 state，不写 locked_by_task。
 *
 * <h3>危害</h3>
 * 任何任务的 casLock 都拿不到它（状态不是期望值、token 也不匹配），
 * 任务回滚同样清不掉它（回滚要求 taskNo.equals(lockedByTask)），
 * 会<b>静默卡死编排</b>，直到人工强制解锁才恢复。
 *
 * <h3>两级判定</h3>
 * <ol>
 *   <li><b>结构判定</b>：LOCKED + lockedByTask=null → 一定是异常
 *       （且需连续 confirmCycles 个周期确认，规避 casLock 撕裂读误判）</li>
 *   <li><b>业务判定</b>：近期是否真的阻塞过任务编排 → 决定是否自动恢复</li>
 * </ol>
 * 已确认 + 已阻塞 → 自动恢复 + ERROR；已确认 + 未阻塞 → 只 WARN 不动，
 * 避免与人工锁定库位的意图冲突。
 *
 * <h3>开关</h3>
 * yml 配置项见 {@code wcs.unowned-lock-check}；GUI 通过
 * {@code /api/ops/unowned-lock-check/*} 热切换。
 */
@Component
public class UnownedLockChecker {

    private static final Logger log = LoggerFactory.getLogger(UnownedLockChecker.class);

    private final UnownedLockPort positionService;

    /** 阻塞登记表（可能未装配，降级为「永不阻塞」） */
    private final UnownedLockRegistry registry;

    private volatile int intervalSec;
    private volatile boolean autoRecover;
    private volatile boolean recoverOnlyWhenBlocked;
    private volatile int blockWindowMin;
    private volatile int confirmCycles;

    private ScheduledExecutorService scheduler;
    private final AtomicBoolean enabled = new AtomicBoolean(false);

    /** 待确认的库位 code → 已连续确认的次数 */
    private final Map<String, Integer> pending = new ConcurrentHashMap<>();

    public UnownedLockChecker(UnownedLockPort positionService,
                              @Autowired(required = false) UnownedLockRegistry registry,
                              @Value("${wcs.unowned-lock-check.enabled:true}") boolean enabled,
                              @Value("${wcs.unowned-lock-check.interval-sec:60}") int intervalSec,
                              @Value("${wcs.unowned-lock-check.auto-recover:false}") boolean autoRecover,
                              @Value("${wcs.unowned-lock-check.recover-only-when-blocked:true}") boolean recoverOnlyWhenBlocked,
                              @Value("${wcs.unowned-lock-check.block-window-min:10}") int blockWindowMin,
                              @Value("${wcs.unowned-lock-check.confirm-cycles:2}") int confirmCycles) {
        this.positionService = positionService;
        this.registry = registry;
        this.enabled.set(enabled);
        this.intervalSec = Math.max(5, intervalSec);
        this.autoRecover = autoRecover;
        this.recoverOnlyWhenBlocked = recoverOnlyWhenBlocked;
        this.blockWindowMin = Math.max(1, blockWindowMin);
        this.confirmCycles = Math.max(1, confirmCycles);
    }

    @PostConstruct
    public void init() {
        log.info("无主锁巡检配置: enabled={}, interval={}s, autoRecover={}, "
                        + "recoverOnlyWhenBlocked={}, blockWindow={}min, confirmCycles={}",
                enabled.get(), intervalSec, autoRecover,
                recoverOnlyWhenBlocked, blockWindowMin, confirmCycles);
        if (enabled.get()) {
            start();
        }
    }

    public void setEnabled(boolean enable) {
        boolean was = enabled.getAndSet(enable);
        if (enable && !was) {
            start();
            log.info("无主锁巡检已开启 (间隔={}s)", intervalSec);
        } else if (!enable && was) {
            stop();
            log.info("无主锁巡检已关闭");
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public int getIntervalSec() {
        return intervalSec;
    }

    /** 热更新巡检间隔 */
    public void setIntervalSec(int intervalSec) {
        if (intervalSec <= 0) return;
        int v = Math.max(5, intervalSec);
        int old = this.intervalSec;
        this.intervalSec = v;
        if (old != v && enabled.get()) {
            stop();
            start();
            log.info("无主锁巡检间隔已更新: {}s → {}s", old, v);
        }
    }

    public boolean isAutoRecover() {
        return autoRecover;
    }

    /** 热更新是否自动恢复（false = dry-run 只告警） */
    public void setAutoRecover(boolean autoRecover) {
        boolean old = this.autoRecover;
        this.autoRecover = autoRecover;
        if (old != autoRecover) {
            log.info("无主锁巡检自动恢复: {} → {}", old, autoRecover);
        }
    }

    public boolean isRecoverOnlyWhenBlocked() {
        return recoverOnlyWhenBlocked;
    }

    /** 热更新：是否仅在已阻塞业务时才恢复 */
    public void setRecoverOnlyWhenBlocked(boolean v) {
        boolean old = this.recoverOnlyWhenBlocked;
        this.recoverOnlyWhenBlocked = v;
        if (old != v) {
            log.info("无主锁巡检恢复条件: {} → {}", old ? "仅阻塞时" : "发现即恢复",
                    v ? "仅阻塞时" : "发现即恢复");
        }
    }

    public int getBlockWindowMin() {
        return blockWindowMin;
    }

    public int getConfirmCycles() {
        return confirmCycles;
    }

    /** 待连续确认的库位（code → 已确认次数），供运维端点展示 */
    public Map<String, Integer> getPending() {
        return pending;
    }

    /** 立即执行一次巡检（不受 enabled 开关限制） */
    public void scanNow() {
        log.info("手动触发无主锁巡检");
        scan();
    }

    // ==================== 内部实现 ====================

    private synchronized void start() {
        if (scheduler != null && !scheduler.isShutdown()) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "unowned-lock-check");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::safeScan, intervalSec, intervalSec, TimeUnit.SECONDS);
    }

    private synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        pending.clear();
    }

    @PreDestroy
    public void destroy() {
        stop();
        log.info("UnownedLockChecker 已关闭");
    }

    private void safeScan() {
        try {
            if (!enabled.get()) return;
            scan();
        } catch (Exception e) {
            log.error("无主锁巡检异常", e);
        }
    }

    /** 核心巡检逻辑：每次定时触发执行一次 */
    private synchronized void scan() {
        List<Position> unowned = positionService.findUnownedLocks();

        // 清理已恢复 / 已解锁的库位，避免 pending 无限增长
        Set<String> current = new HashSet<>();
        for (Position p : unowned) {
            current.add(p.getPositionCode());
        }
        pending.keySet().removeIf(code -> !current.contains(code));

        if (unowned.isEmpty()) {
            return;
        }

        long windowMs = blockWindowMin * 60_000L;

        for (Position pos : unowned) {
            String code = pos.getPositionCode();
            int times = pending.merge(code, 1, Integer::sum);

            if (times < confirmCycles) {
                log.warn("疑似无主锁: {} (区域={}, 托盘={}) —— 待确认 {}/{}",
                        code, pos.getZoneCode(), pos.getPalletCode(), times, confirmCycles);
                continue;
            }

            boolean blocked = registry != null && registry.isBlocked(code, windowMs);
            String detail = String.format("库位=%s, 区域=%s, 状态=LOCKED, 持有任务=null, 托盘=%s, 阻塞业务=%s",
                    code, pos.getZoneCode(), pos.getPalletCode(), blocked);

            if (!autoRecover) {
                log.error("检测到无主锁（dry-run 模式未自动恢复）: {}", detail);
                continue;
            }

            if (recoverOnlyWhenBlocked && !blocked) {
                log.warn("检测到无主锁但近期未阻塞业务，暂不自动恢复（避免与人工锁定意图冲突）: {}", detail);
                continue;
            }

            UnownedLockRecoverResult r = positionService.recoverUnownedLock(code);
            if (r.isRecovered()) {
                log.error("无主锁已自动恢复: {} LOCKED → {}（该库位曾阻塞任务编排）",
                        code, r.getTarget().getDesc());
                pending.remove(code);
            } else {
                log.error("无主锁恢复失败: {} —— {}（需人工处理）", code, r.getReason());
            }
        }

        // 顺带清理过期阻塞记录
        if (registry != null) {
            registry.evictExpired(Math.max(windowMs, 60 * 60_000L));
        }
    }
}
