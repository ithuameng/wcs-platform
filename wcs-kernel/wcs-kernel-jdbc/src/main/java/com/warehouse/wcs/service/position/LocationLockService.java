package com.warehouse.wcs.service.position;

import com.warehouse.wcs.spi.PositionPort;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.warehouse.wcs.entity.LocationLockEntity;
import com.warehouse.wcs.mapper.LocationLockMapper;
import com.warehouse.wcs.model.LockReleaseMode;
import com.warehouse.wcs.model.LocationLock;
import com.warehouse.wcs.model.LocationLockType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.kernel.port.LocationLockProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 库位业务锁服务（P4-3）。
 *
 * <p><b>为什么需要它：</b>此前「库位无业务锁」这条门禁证是空的 ——
 * 平台上唯一能阻止库位被使用的机制是 {@code state=LOCKED}，而它既被任务锁复用，
 * 又能被人工在库位管理里随手改。结果是：质检扣留一个库位只能靠"人工把它改成 LOCKED"，
 * 任务跑完解锁时会把 LOCKED 清掉，扣留随之失效；人工改的状态也没有任何释放条件，
 * 现场只能靠记忆去解。业务锁把这两件事分开：任务锁归任务，业务锁归业务。</p>
 *
 * <p><b>数据流向：</b>MySQL 为真相源，启动时全量加载，加锁/解锁后同步刷新内存索引，
 * 并把该库位的锁列表整体推给 {@link Position}（{@link Position#casLock} 据此拒绝新任务）。
 * 单表增删无需事务；多实例并发由唯一索引 uk_lock_id / uk_location_type_ref 兜底。</p>
 */
@Service
public class LocationLockService implements InitializingBean, LocationLockProvider {

    private static final Logger log = LoggerFactory.getLogger(LocationLockService.class);

    private final LocationLockMapper lockMapper;
    private final PositionPort positionService;

    /** lockId → 锁（全量，真相镜像） */
    private final Map<String, LocationLock> lockById = new ConcurrentHashMap<>();

    /** locationCode → 该库位的锁列表（不可变，供 O(1) 判定） */
    private final Map<String, List<LocationLock>> locksByLocation = new ConcurrentHashMap<>();

    public LocationLockService(LocationLockMapper lockMapper, PositionPort positionService) {
        this.lockMapper = lockMapper;
        this.positionService = positionService;
    }

    // ==================== 生命周期 ====================

    /**
     * 启动时全量加载业务锁并回填到内存库位。
     *
     * <p>加载失败不阻断启动：业务锁缺失只会让门禁少拦一道，比整个 WCS 起不来轻得多。
     * 但必须打 error 并保留可查状态，否则现场会以为"锁还在"。</p>
     */
    @Override
    public void afterPropertiesSet() {
        initLocks();
    }

    /** 加载全部业务锁（启动时由 {@link #afterPropertiesSet()} 调用，测试也可直接调） */
    public void initLocks() {
        try {
            List<LocationLockEntity> rows = lockMapper.selectList(null);
            if (rows == null || rows.isEmpty()) {
                log.info("库位业务锁加载完成: 无锁记录");
                return;
            }
            int orphan = 0;
            for (LocationLockEntity row : rows) {
                LocationLock lock = toModel(row);
                if (lock == null) {
                    continue;
                }
                lockById.put(lock.getLockId(), lock);
                if (positionService.getPosition(lock.getLocationCode()) == null) {
                    orphan++;
                }
            }
            rebuildAll();
            log.info("库位业务锁加载完成: {} 条, 覆盖 {} 个库位, 其中 {} 条锁的库位已不存在（孤儿锁，需人工清理）",
                    lockById.size(), locksByLocation.size(), orphan);
        } catch (Exception e) {
            log.error("库位业务锁加载失败，本次启动将无法拦截业务锁库位，请检查 t_location_lock 表", e);
        }
    }

    // ==================== 加锁 / 解锁 ====================

    /**
     * 加业务锁。
     *
     * @param locationCode 库位编码
     * @param type         锁类型
     * @param reason       锁原因（现场可读）
     * @param mode         释放方式
     * @param releaseAt    到期时间（epoch millis），mode=TIME 时必填
     * @param lockRef      关联业务单号（可为空；非空时参与幂等去重）
     * @param operator     操作人
     * @return 新建的锁；若同库位/同类型/同单号已存在则直接返回已有锁（幂等）
     * @throws IllegalArgumentException 参数非法或库位不存在
     */
    public synchronized LocationLock lock(String locationCode, LocationLockType type, String reason,
                                          LockReleaseMode mode, Long releaseAt, String lockRef, String operator) {
        if (locationCode == null || locationCode.trim().isEmpty()) {
            throw new IllegalArgumentException("库位编码不能为空");
        }
        String code = locationCode.trim();
        if (positionService.getPosition(code) == null) {
            throw new IllegalArgumentException("库位不存在: " + code);
        }
        if (type == null) {
            throw new IllegalArgumentException("锁类型不能为空（TASK/QC/HOLD/ISOLATION）");
        }
        LockReleaseMode releaseMode = mode == null ? LockReleaseMode.MANUAL : mode;
        if (releaseMode == LockReleaseMode.TIME) {
            if (releaseAt == null) {
                throw new IllegalArgumentException("释放方式为「到期自动释放」时必须指定释放时间");
            }
            if (releaseAt <= System.currentTimeMillis()) {
                throw new IllegalArgumentException("释放时间必须晚于当前时间，否则加锁后会被立即回收");
            }
        } else {
            // MANUAL/EVENT 即使传了时间也不自动释放，记录但降级为提醒
            releaseAt = null;
        }
        String ref = isEmpty(lockRef) ? null : lockRef.trim();

        LocationLock existing = findByRef(code, type, ref);
        if (existing != null) {
            log.info("业务锁已存在，幂等返回: 库位={} 类型={} 单号={} lockId={}",
                    code, type, ref, existing.getLockId());
            return existing;
        }

        long now = System.currentTimeMillis();
        LocationLockEntity entity = new LocationLockEntity();
        entity.setLockId(UUID.randomUUID().toString().replace("-", ""));
        entity.setLocationCode(code);
        entity.setLockType(type.name());
        entity.setLockReason(trimToNull(reason));
        entity.setReleaseMode(releaseMode.name());
        entity.setReleaseAt(releaseAt);
        entity.setLockRef(ref);
        entity.setLockedBy(isEmpty(operator) ? "system" : operator);
        lockMapper.insert(entity);

        LocationLock lock = toModel(entity);
        if (lock == null) {
            throw new IllegalStateException("业务锁写入后解析失败: " + entity);
        }
        lockById.put(lock.getLockId(), lock);
        rebuildLocation(code);

        log.info("业务锁已加: 库位={} 类型={}({}) 原因={} 释放={} 单号={} 操作人={}",
                code, type.getDesc(), type, lock.getLockReason(), lock.releaseDesc(), ref, lock.getLockedBy());
        return lock;
    }

    /**
     * 按 lockId 释放。
     *
     * @return true=确实删掉了一条；false=锁不存在或已被释放（幂等）
     */
    public synchronized boolean release(String lockId, String operator) {
        if (isEmpty(lockId)) {
            return false;
        }
        LocationLock lock = lockById.get(lockId);
        String locationCode = lock != null ? lock.getLocationCode() : null;

        int rows = lockMapper.delete(new QueryWrapper<LocationLockEntity>().eq("lock_id", lockId));
        if (rows == 0) {
            // 内存与库不一致（多实例/手工删库）：把内存也清掉，避免"幽灵锁"永久阻塞
            if (lock != null) {
                lockById.remove(lockId);
                rebuildLocation(locationCode);
                log.warn("业务锁在数据库中已不存在，内存记录已清理: lockId={} 库位={}", lockId, locationCode);
            }
            return false;
        }

        if (lock == null) {
            // 内存里没有但库里删掉了：按库里剩余数据重建该库位索引
            LocationLockEntity row = new LocationLockEntity();
            row.setLockId(lockId);
            log.warn("业务锁释放时内存缺失，已按数据库删除: lockId={} 操作人={}", lockId, operator);
            return true;
        }

        lockById.remove(lockId);
        rebuildLocation(locationCode);
        log.info("业务锁已释放: lockId={} 库位={} 类型={} 操作人={}",
                lockId, locationCode, lock.getLockType(), isEmpty(operator) ? "system" : operator);
        return true;
    }

    /**
     * 按库位 + 类型批量释放（外部事件释放常用：质检结果回传后一次性解掉 QC 锁）。
     *
     * @return 实际释放条数
     */
    public synchronized int releaseByLocation(String locationCode, LocationLockType type, String operator) {
        if (isEmpty(locationCode)) {
            return 0;
        }
        List<LocationLock> targets = listByLocation(locationCode).stream()
                .filter(l -> type == null || l.getLockType() == type)
                .collect(Collectors.toList());
        int released = 0;
        for (LocationLock lock : targets) {
            if (release(lock.getLockId(), operator)) {
                released++;
            }
        }
        return released;
    }

    /**
     * 外部事件释放：按业务单号推进，用于上游回调（如质检单判定完成）。
     *
     * @return 实际释放条数
     */
    public synchronized int releaseByRef(String lockRef, String operator) {
        if (isEmpty(lockRef)) {
            return 0;
        }
        List<LocationLock> targets = lockById.values().stream()
                .filter(l -> lockRef.equals(l.getLockRef()))
                .collect(Collectors.toList());
        int released = 0;
        for (LocationLock lock : targets) {
            if (release(lock.getLockId(), operator)) {
                released++;
            }
        }
        log.info("按业务单号释放业务锁: 单号={} 释放={} 条 操作人={}", lockRef, released, operator);
        return released;
    }

    // ==================== 重新绑定 ====================

    /**
     * 重新绑定单个库位的业务锁。
     *
     * <p><b>必须在库位对象被整体替换后调用</b>（编辑库位 / 场景切换 / 从库重建）：
     * 业务锁挂在 {@link Position} 实例上，换了个新对象锁就丢了 ——
     * 数据库里还在，内存里没了，门禁会直接放行一个本该被扣留的库位。</p>
     */
    public synchronized void rebindLocation(String locationCode) {
        rebuildLocation(locationCode);
    }

    /** 全量重新绑定（库位表整体重建 / 批量导入后调用） */
    public synchronized void rebindAll() {
        rebuildAll();
    }

    // ==================== 查询 ====================

    /** 库位是否有任何业务锁 */
    public boolean hasLock(String locationCode) {
        List<LocationLock> locks = locationCode == null ? null : locksByLocation.get(locationCode);
        return locks != null && !locks.isEmpty();
    }

    /** 库位的业务锁列表（不可变，按加锁时间升序） */
    public List<LocationLock> listByLocation(String locationCode) {
        if (locationCode == null) {
            return Collections.emptyList();
        }
        List<LocationLock> locks = locksByLocation.get(locationCode);
        return locks == null ? Collections.emptyList() : locks;
    }

    /** 全部业务锁（按加锁时间倒序，前端锁管理列表用） */
    public List<LocationLock> listAll() {
        return lockById.values().stream()
                // 最新锁在前；lockId 为 UUID，作次级排序仅保证同毫秒场景的结果确定性
                .sorted(Comparator.comparingLong(LocationLock::getCreatedAt).reversed()
                        .thenComparing(LocationLock::getLockId))
                .collect(Collectors.toList());
    }

    /**
     * 库位业务锁摘要，如 "质检扣留+人工挂起"；无锁返回 null。
     *
     * <p>直接读内存索引而不是 {@link Position}，这样即使库位已被删除（孤儿锁）也能展示出来。</p>
     */
    public String summary(String locationCode) {
        List<LocationLock> locks = listByLocation(locationCode);
        if (locks.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (LocationLock lock : locks) {
            if (sb.length() > 0) {
                sb.append('+');
            }
            sb.append(lock.getLockType() != null ? lock.getLockType().getDesc() : "未知锁");
        }
        return sb.toString();
    }

    // ==================== 到期自动释放 ====================

    /**
     * 到期自动释放巡检。
     *
     * <p>只处理 releaseMode=TIME 的锁；MANUAL/EVENT 即使过了 releaseAt 也不会被这里碰。
     * 单条失败不影响其余锁，避免一条脏数据把整个巡检打断。</p>
     */
    @Scheduled(initialDelayString = "${wcs.location-lock.scan-initial-delay-ms:20000}",
               fixedDelayString = "${wcs.location-lock.scan-interval-ms:30000}")
    public void releaseExpired() {
        long now = System.currentTimeMillis();
        List<LocationLock> expired = lockById.values().stream()
                .filter(l -> l.isExpired(now))
                .collect(Collectors.toList());
        if (expired.isEmpty()) {
            return;
        }
        int released = 0;
        for (LocationLock lock : expired) {
            try {
                if (release(lock.getLockId(), "system")) {
                    released++;
                    log.info("业务锁到期自动释放: 库位={} 类型={} 释放时间={}",
                            lock.getLocationCode(), lock.getLockType(), lock.getReleaseAt());
                }
            } catch (Exception e) {
                log.error("业务锁到期释放失败: lockId={} 库位={}", lock.getLockId(), lock.getLocationCode(), e);
            }
        }
        if (released > 0) {
            log.info("业务锁到期巡检: 释放 {} / {}", released, expired.size());
        }
    }

    // ==================== 视图 / 内部工具 ====================

    /** 转前端视图（保持字段名与 REST 输出稳定，不直接暴露内存对象） */
    public Map<String, Object> toView(LocationLock lock) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lockId", lock.getLockId());
        m.put("locationCode", lock.getLocationCode());
        m.put("lockType", lock.getLockType() != null ? lock.getLockType().name() : null);
        m.put("lockTypeDesc", lock.getLockType() != null ? lock.getLockType().getDesc() : null);
        m.put("lockReason", lock.getLockReason());
        m.put("releaseMode", lock.getReleaseMode() != null ? lock.getReleaseMode().name() : null);
        m.put("releaseModeDesc", lock.getReleaseMode() != null ? lock.getReleaseMode().getDesc() : null);
        m.put("releaseAt", lock.getReleaseAt());
        m.put("releaseDesc", lock.releaseDesc());
        m.put("lockRef", lock.getLockRef());
        m.put("lockedBy", lock.getLockedBy());
        m.put("createdAt", lock.getCreatedAt());
        m.put("expired", lock.isExpired(System.currentTimeMillis()));
        return m;
    }

    // ---------------- 内部 ----------------

    private LocationLock findByRef(String locationCode, LocationLockType type, String lockRef) {
        List<LocationLock> locks = locksByLocation.get(locationCode);
        if (locks == null) {
            return null;
        }
        for (LocationLock lock : locks) {
            if (lock.getLockType() != type) {
                continue;
            }
            String ref = lock.getLockRef();
            if (lockRef == null ? ref == null : lockRef.equals(ref)) {
                return lock;
            }
        }
        return null;
    }

    /** 重建单个库位的索引，并把结果推给 Position */
    private void rebuildLocation(String locationCode) {
        if (locationCode == null) {
            return;
        }
        List<LocationLock> locks = lockById.values().stream()
                .filter(l -> locationCode.equals(l.getLocationCode()))
                .sorted(Comparator.comparingLong(LocationLock::getCreatedAt))
                .collect(Collectors.toList());
        if (locks.isEmpty()) {
            locksByLocation.remove(locationCode);
        } else {
            locksByLocation.put(locationCode, Collections.unmodifiableList(locks));
        }
        Position position = positionService.getPosition(locationCode);
        if (position != null) {
            position.setBusinessLocks(locks);
        }
    }

    /** 启动时重建全部索引 */
    private void rebuildAll() {
        locksByLocation.clear();
        Map<String, List<LocationLock>> grouped = new LinkedHashMap<>();
        for (LocationLock lock : lockById.values()) {
            grouped.computeIfAbsent(lock.getLocationCode(), k -> new ArrayList<>()).add(lock);
        }
        for (Map.Entry<String, List<LocationLock>> entry : grouped.entrySet()) {
            List<LocationLock> list = entry.getValue().stream()
                    .sorted(Comparator.comparingLong(LocationLock::getCreatedAt))
                    .collect(Collectors.toList());
            locksByLocation.put(entry.getKey(), Collections.unmodifiableList(list));
            Position position = positionService.getPosition(entry.getKey());
            if (position != null) {
                position.setBusinessLocks(list);
            }
        }
    }

    private LocationLock toModel(LocationLockEntity entity) {
        if (entity == null || isEmpty(entity.getLockId())) {
            return null;
        }
        return new LocationLock(
                entity.getLockId(),
                entity.getLocationCode(),
                LocationLockType.tryParse(entity.getLockType()),
                entity.getLockReason(),
                LockReleaseMode.tryParse(entity.getReleaseMode()),
                entity.getReleaseAt(),
                entity.getLockRef(),
                entity.getLockedBy(),
                entity.getCreateTime() != null
                        ? entity.getCreateTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        : System.currentTimeMillis());
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String trimToNull(String s) {
        return isEmpty(s) ? null : s.trim();
    }
}
