package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.plc.entity.PlcDeviceStatsEntity;
import com.warehouse.wcs.plc.mapper.PlcDeviceStatsMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PLC 设备运行统计服务
 *
 * <p>写入路径（轮询线程 / HTTP 线程）只改内存累加器、不碰数据库，
 * 由 {@link #flush()} 定时（默认 5s）批量落库。收益：
 * <ul>
 *   <li>轮询主循环零 DB 依赖，DB 抖动不再拉长轮询周期；</li>
 *   <li>消除原"selectOne + 读改写 + updateById 全字段覆盖"造成的丢失更新
 *       （轮询线程 recordRead 与 HTTP 线程 recordWrite 并发时，两边各自
 *       写了对方读到的旧值，计数互相抹掉）；</li>
 *   <li>原来每设备每轮 2 条 SQL（1 冗余 SELECT + 1 UPDATE），现在每设备每 flush 周期 1 条 UPDATE。</li>
 * </ul>
 *
 * <p>代价：DB 中的计数最多延迟 flush-interval-ms；进程崩溃丢最后一个周期的增量。
 * 对"运行统计"语义可接受；健康查询读内存，因此仍是实时的。
 *
 * <p>前提：宿主须开启 {@code @EnableScheduling}（与 {@code PlcPollEngine} 的依赖相同），
 * 否则 {@link #flush()} 不会触发，统计将只停留在内存中。
 */
@Service
public class PlcDeviceStatsService {

    private static final Logger log = LoggerFactory.getLogger(PlcDeviceStatsService.class);

    private final PlcDeviceStatsMapper statsMapper;

    /** deviceCode → 当日内存累加器（跨天自动重建） */
    private final ConcurrentHashMap<String, Acc> cache = new ConcurrentHashMap<>();

    public PlcDeviceStatsService(PlcDeviceStatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    // ==================== 写入路径（只改内存） ====================

    /**
     * 记录连接事件
     */
    public void recordConnect(String deviceCode) {
        Acc acc = acc(deviceCode);
        acc.connectCount.incrementAndGet();
        acc.lastOnlineTime = LocalDateTime.now();
        acc.currentStatus = "ONLINE";
        acc.dirty = true;
    }

    /**
     * 记录断开事件
     */
    public void recordDisconnect(String deviceCode) {
        Acc acc = acc(deviceCode);
        acc.disconnectCount.incrementAndGet();
        acc.lastOfflineTime = LocalDateTime.now();
        acc.currentStatus = "OFFLINE";
        acc.dirty = true;
    }

    /**
     * 记录读取结果
     */
    public void recordRead(String deviceCode, boolean success) {
        Acc acc = acc(deviceCode);
        acc.readCount.incrementAndGet();
        if (success) {
            acc.readSuccess.incrementAndGet();
            acc.currentStatus = "ONLINE";
        }
        acc.dirty = true;
    }

    /**
     * 记录写入结果
     */
    public void recordWrite(String deviceCode, boolean success) {
        Acc acc = acc(deviceCode);
        acc.writeCount.incrementAndGet();
        if (success) {
            acc.writeSuccess.incrementAndGet();
        }
        acc.dirty = true;
    }

    // ==================== 查询路径（读内存） ====================

    /**
     * 获取今日统计快照（基于内存累加器，只读用途；修改它不会影响统计）
     */
    public PlcDeviceStatsEntity getOrCreateToday(String deviceCode) {
        return toEntity(deviceCode, acc(deviceCode));
    }

    /**
     * 获取设备健康状态（含通信成功率）
     */
    public Map<String, Object> getDeviceHealth(String deviceCode) {
        return buildHealth(deviceCode, acc(deviceCode));
    }

    /**
     * 获取所有设备健康状态列表
     *
     * <p>只取当日统计行（历史日期行不参与），内存累加器优先于 DB（更实时）。
     * 原实现 selectList(null) 会把所有历史日期行一并取回、按 deviceCode 覆盖，
     * 导致结果依赖返回顺序、可能显示成昨天的数据。
     */
    public Map<String, Object> getAllDeviceHealthList() {
        LocalDate today = LocalDate.now();
        Set<String> codes = new LinkedHashSet<>();

        Map<String, PlcDeviceStatsEntity> rows = new HashMap<>();
        List<PlcDeviceStatsEntity> list = statsMapper.selectList(
                new LambdaQueryWrapper<PlcDeviceStatsEntity>()
                        .eq(PlcDeviceStatsEntity::getStatDate, today));
        for (PlcDeviceStatsEntity row : list) {
            rows.put(row.getDeviceCode(), row);
            codes.add(row.getDeviceCode());
        }
        for (Map.Entry<String, Acc> e : cache.entrySet()) {
            if (today.equals(e.getValue().statDate)) {
                codes.add(e.getKey());
            }
        }

        Map<String, Object> resultMap = new HashMap<>();
        for (String code : codes) {
            Acc acc = cache.get(code);
            Map<String, Object> health = (acc != null && today.equals(acc.statDate))
                    ? buildHealth(code, acc)
                    : buildHealth(code, rows.get(code));
            health.put("healthScore", score(health));
            resultMap.put(code, health);
        }
        return resultMap;
    }

    // ==================== 批量落库 ====================

    /**
     * 把内存净值批量写回 DB。单设备失败只告警、保留 dirty 下轮重试，不影响其它设备。
     */
    @Scheduled(fixedDelayString = "${wcs.plc.stats.flush-interval-ms:5000}",
               initialDelayString = "${wcs.plc.stats.flush-interval-ms:5000}")
    public void flush() {
        for (Map.Entry<String, Acc> e : cache.entrySet()) {
            flushOne(e.getKey(), e.getValue());
        }
    }

    /** 停机前补刷一次，避免丢最后一个周期的增量 */
    @PreDestroy
    public void flushOnShutdown() {
        flush();
    }

    /** 先清 dirty 再写、写失败回置：写库期间产生的新增量不会被误标为已持久化 */
    private void flushOne(String deviceCode, Acc acc) {
        if (!acc.dirty || acc.id == null) {
            return;
        }
        acc.dirty = false;
        try {
            LambdaUpdateWrapper<PlcDeviceStatsEntity> w = new LambdaUpdateWrapper<>();
            w.eq(PlcDeviceStatsEntity::getId, acc.id)
             .set(PlcDeviceStatsEntity::getConnectCount, acc.connectCount.get())
             .set(PlcDeviceStatsEntity::getDisconnectCount, acc.disconnectCount.get())
             .set(PlcDeviceStatsEntity::getReadCount, acc.readCount.get())
             .set(PlcDeviceStatsEntity::getReadSuccess, acc.readSuccess.get())
             .set(PlcDeviceStatsEntity::getWriteCount, acc.writeCount.get())
             .set(PlcDeviceStatsEntity::getWriteSuccess, acc.writeSuccess.get())
             .set(PlcDeviceStatsEntity::getCurrentStatus, acc.currentStatus)
             .set(PlcDeviceStatsEntity::getLastOnlineTime, acc.lastOnlineTime)
             .set(PlcDeviceStatsEntity::getLastOfflineTime, acc.lastOfflineTime);
            statsMapper.update(null, w);
            log.debug("PLC 统计落库 device={} connect={} disconnect={} read={}/{} write={}/{}",
                    deviceCode, acc.connectCount.get(), acc.disconnectCount.get(),
                    acc.readSuccess.get(), acc.readCount.get(),
                    acc.writeSuccess.get(), acc.writeCount.get());
        } catch (Exception ex) {
            acc.dirty = true;
            log.warn("PLC 统计落库失败 device={} : {}", deviceCode, ex.getMessage());
        }
    }

    // ==================== 累加器装载 ====================

    /** 取当日累加器；跨天/首次访问时装载（miss 才查库，一天一次） */
    private Acc acc(String deviceCode) {
        LocalDate today = LocalDate.now();
        Acc current = cache.get(deviceCode);
        if (current != null && today.equals(current.statDate)) {
            return current;
        }
        // compute 对同一 deviceCode 串行，天然避免并发首插
        return cache.compute(deviceCode, (code, cur) -> {
            if (cur != null && today.equals(cur.statDate)) {
                return cur;
            }
            if (cur != null) {
                flushOne(code, cur);   // 跨天：把昨天残留增量补刷一次再换新
            }
            return loadFromDb(code, today);
        });
    }

    private Acc loadFromDb(String deviceCode, LocalDate today) {
        Acc acc = new Acc(today);
        PlcDeviceStatsEntity row = selectToday(deviceCode, today);
        if (row == null) {
            row = newEmptyRow(deviceCode, today);
            try {
                statsMapper.insert(row);
            } catch (DuplicateKeyException dup) {
                // 并发首插撞 uk_device_date：唯一索引挡住了重复行，回查即可
                row = selectToday(deviceCode, today);
            }
        }
        if (row == null) {
            return acc;
        }
        acc.id = row.getId();
        acc.connectCount.set(nz(row.getConnectCount()));
        acc.disconnectCount.set(nz(row.getDisconnectCount()));
        acc.readCount.set(nz(row.getReadCount()));
        acc.readSuccess.set(nz(row.getReadSuccess()));
        acc.writeCount.set(nz(row.getWriteCount()));
        acc.writeSuccess.set(nz(row.getWriteSuccess()));
        acc.lastOnlineTime = row.getLastOnlineTime();
        acc.lastOfflineTime = row.getLastOfflineTime();
        if (row.getCurrentStatus() != null) {
            acc.currentStatus = row.getCurrentStatus();
        }
        return acc;
    }

    private PlcDeviceStatsEntity selectToday(String deviceCode, LocalDate today) {
        LambdaQueryWrapper<PlcDeviceStatsEntity> w = new LambdaQueryWrapper<>();
        w.eq(PlcDeviceStatsEntity::getDeviceCode, deviceCode)
         .eq(PlcDeviceStatsEntity::getStatDate, today);
        return statsMapper.selectOne(w);
    }

    // ==================== 组装 ====================

    private Map<String, Object> buildHealth(String deviceCode, Acc acc) {
        int totalRead = acc.readCount.get();
        int successRead = acc.readSuccess.get();
        int totalWrite = acc.writeCount.get();
        int successWrite = acc.writeSuccess.get();

        Map<String, Object> result = new HashMap<>();
        result.put("deviceCode", deviceCode);
        result.put("currentStatus", acc.currentStatus);
        result.put("lastOnlineTime", acc.lastOnlineTime);
        result.put("lastOfflineTime", acc.lastOfflineTime);
        result.put("connectCount", acc.connectCount.get());
        result.put("disconnectCount", acc.disconnectCount.get());
        result.put("readSuccessCount", successRead);
        result.put("readTotalCount", totalRead);
        result.put("readSuccessRate", rate(successRead, totalRead));
        result.put("writeSuccessCount", successWrite);
        result.put("writeTotalCount", totalWrite);
        result.put("writeSuccessRate", rate(successWrite, totalWrite));
        return result;
    }

    private Map<String, Object> buildHealth(String deviceCode, PlcDeviceStatsEntity row) {
        Map<String, Object> result = new HashMap<>();
        if (row == null) {
            return result;
        }
        int totalRead = nz(row.getReadCount());
        int successRead = nz(row.getReadSuccess());
        int totalWrite = nz(row.getWriteCount());
        int successWrite = nz(row.getWriteSuccess());

        result.put("deviceCode", row.getDeviceCode());
        result.put("currentStatus", row.getCurrentStatus());
        result.put("lastOnlineTime", row.getLastOnlineTime());
        result.put("lastOfflineTime", row.getLastOfflineTime());
        result.put("connectCount", row.getConnectCount());
        result.put("disconnectCount", row.getDisconnectCount());
        result.put("readSuccessCount", successRead);
        result.put("readTotalCount", totalRead);
        result.put("readSuccessRate", rate(successRead, totalRead));
        result.put("writeSuccessCount", successWrite);
        result.put("writeTotalCount", totalWrite);
        result.put("writeSuccessRate", rate(successWrite, totalWrite));
        return result;
    }

    /** 健康评分: 在线=100, 未连接=0, 掉线过=50 */
    private static int score(Map<String, Object> health) {
        if ("ONLINE".equals(health.get("currentStatus"))) {
            return 100;
        }
        return health.get("lastOnlineTime") != null ? 50 : 0;
    }

    private PlcDeviceStatsEntity toEntity(String deviceCode, Acc acc) {
        PlcDeviceStatsEntity e = new PlcDeviceStatsEntity();
        e.setId(acc.id);
        e.setDeviceCode(deviceCode);
        e.setStatDate(acc.statDate);
        e.setConnectCount(acc.connectCount.get());
        e.setDisconnectCount(acc.disconnectCount.get());
        e.setReadCount(acc.readCount.get());
        e.setReadSuccess(acc.readSuccess.get());
        e.setWriteCount(acc.writeCount.get());
        e.setWriteSuccess(acc.writeSuccess.get());
        e.setLastOnlineTime(acc.lastOnlineTime);
        e.setLastOfflineTime(acc.lastOfflineTime);
        e.setCurrentStatus(acc.currentStatus);
        return e;
    }

    private static PlcDeviceStatsEntity newEmptyRow(String deviceCode, LocalDate today) {
        PlcDeviceStatsEntity row = new PlcDeviceStatsEntity();
        row.setDeviceCode(deviceCode);
        row.setStatDate(today);
        row.setConnectCount(0);
        row.setDisconnectCount(0);
        row.setReadCount(0);
        row.setReadSuccess(0);
        row.setWriteCount(0);
        row.setWriteSuccess(0);
        row.setCurrentStatus("OFFLINE");
        return row;
    }

    /** 成功率（百分数，保留两位） */
    private static double rate(int success, int total) {
        return total > 0 ? Math.round((double) success / total * 10000.0) / 100.0 : 0.0;
    }

    private static int nz(Integer v) {
        return v == null ? 0 : v;
    }

    /** 单设备单日的内存累加器：写入只改这里，flush 时整体落库 */
    private static final class Acc {

        private final LocalDate statDate;
        /** 统计行 id，insert 成功后回填 */
        private volatile Long id;

        private final AtomicInteger connectCount = new AtomicInteger();
        private final AtomicInteger disconnectCount = new AtomicInteger();
        private final AtomicInteger readCount = new AtomicInteger();
        private final AtomicInteger readSuccess = new AtomicInteger();
        private final AtomicInteger writeCount = new AtomicInteger();
        private final AtomicInteger writeSuccess = new AtomicInteger();

        private volatile LocalDateTime lastOnlineTime;
        private volatile LocalDateTime lastOfflineTime;
        private volatile String currentStatus = "OFFLINE";

        /** 是否有待落库的变更 */
        private volatile boolean dirty;

        private Acc(LocalDate statDate) {
            this.statDate = statDate;
        }
    }
}
