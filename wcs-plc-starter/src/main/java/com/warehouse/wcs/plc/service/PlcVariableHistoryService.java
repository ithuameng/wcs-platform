package com.warehouse.wcs.plc.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.plc.mapper.PlcVariableRecordMapper;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 变量值历史存储服务
 *
 * 职责：
 *   1. 启动时自动建表（基础模板表 + 当月月度表）
 *   2. 变化落库：{@code VariableHistoryListener} 收到 PlcDataEvent 后调用 {@link #save} 写入当月表
 *   3. 跨月查询：按 start/end 路由到涉及的所有月度表，合并结果
 *   4. 保留策略：每天凌晨清理超过 retention-months 的月度表
 *
 * 分表规则：t_plc_variable_record_yyyyMM（如 t_plc_variable_record_202608）
 */
@Service
public class PlcVariableHistoryService {

    private static final Logger log = LoggerFactory.getLogger(PlcVariableHistoryService.class);

    private static final String BASE_TABLE = "t_plc_variable_record";
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyyMM");
    /** 单次查询返回点数上限，防止一次性拉全量拖垮浏览器 */
    private static final int DEFAULT_MAX_POINTS = 2000;
    private static final int HARD_MAX_POINTS = 5000;

    private final PlcVariableRecordMapper mapper;
    private final int retentionMonths;

    /** 已确认存在的月度表（避免每次写入都查 information_schema） */
    private final Set<String> ensuredTables = ConcurrentHashMap.newKeySet();

    public PlcVariableHistoryService(PlcVariableRecordMapper mapper,
                                     @Value("${wcs.plc.history.retention-months:6}") int retentionMonths) {
        this.mapper = mapper;
        this.retentionMonths = retentionMonths <= 0 ? 6 : retentionMonths;
    }

    @PostConstruct
    public void init() {
        try {
            mapper.createBaseTableIfNotExists();
            ensureTable(LocalDateTime.now());
            log.info("PLC 变量历史表就绪，保留 {} 个月，当前表 {}", retentionMonths, tableOf(LocalDateTime.now()));
        } catch (Exception e) {
            log.error("PLC 变量历史表初始化失败（不影响主流程）: {}", e.getMessage());
        }
    }

    // ==================== 写入 ====================

    /**
     * 保存一条历史记录。值统一文本化存储；失败仅记日志，不阻断轮询主流程。
     */
    public void save(String deviceCode, String varName, Object value, LocalDateTime recordTime) {
        if (deviceCode == null || varName == null || value == null) {
            return;
        }
        if (recordTime == null) {
            recordTime = LocalDateTime.now();
        }
        String table = tableOf(recordTime);
        try {
            ensureTable(recordTime);
            mapper.insertRecord(table, deviceCode, varName, String.valueOf(value), recordTime);
        } catch (Exception e) {
            log.warn("PLC 历史落库失败 {}/{} (table={}): {}", deviceCode, varName, table, e.getMessage());
        }
    }

    // ==================== 查询 ====================

    /**
     * 查询某变量在 [start, end] 时间段内的历史值（升序）。
     * 自动按月份路由到涉及的月度表并合并；单次查询点数受 limit 限制。
     *
     * 注意：为保证「大跨度时不丢最新数据」，从 end 所属月份倒序逐月取点（每月内取最新 N 条），
     * 最终整体反转回升序，而不是从最早月份正序取到 limit 就停。
     */
    public List<Map<String, Object>> queryHistory(String deviceCode, String varName,
                                                  LocalDateTime start, LocalDateTime end,
                                                  int limit) {
        if (deviceCode == null || varName == null) {
            throw new IllegalArgumentException("deviceCode / varName 不能为空");
        }
        LocalDateTime now = LocalDateTime.now();
        if (start == null) start = now.minusHours(24);
        if (end == null) end = now;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end 必须不早于 start");
        }
        if (limit <= 0) limit = DEFAULT_MAX_POINTS;
        if (limit > HARD_MAX_POINTS) limit = HARD_MAX_POINTS;

        List<Map<String, Object>> result = new ArrayList<>();
        LocalDateTime cursor = end;
        while (!cursor.isBefore(start)) {
            LocalDateTime monthStart = YearMonth.from(cursor).atDay(1).atStartOfDay();
            LocalDateTime monthEnd = monthStart.plusMonths(1).minusNanos(1);
            LocalDateTime qStart = start.isAfter(monthStart) ? start : monthStart;
            LocalDateTime qEnd = end.isBefore(monthEnd) ? end : monthEnd;

            String table = tableOf(cursor);
            if (mapper.tableExists(table) > 0) {
                int remaining = limit - result.size();
                if (remaining <= 0) break;
                try {
                    // 该月窗口内取最新 remaining 条（降序），整体收集后统一反转
                    List<Map<String, Object>> rows = mapper.selectLatestHistory(table, deviceCode, varName, qStart, qEnd, remaining);
                    for (Map<String, Object> row : rows) {
                        Map<String, Object> point = new LinkedHashMap<>();
                        point.put("time", String.valueOf(row.get("time")));
                        point.put("value", row.get("value"));
                        result.add(point);
                    }
                } catch (Exception e) {
                    log.warn("PLC 历史查询失败 table={}: {}", table, e.getMessage());
                }
            }
            if (qStart.equals(start)) break;
            cursor = monthStart.minusNanos(1);
        }
        // 结果为「新→旧」，反转为升序
        Collections.reverse(result);
        return result;
    }

    /**
     * 按时间桶聚合查询某变量在 [start, end] 内的 MIN/MAX/AVG（降采样），用于大跨度趋势曲线。
     *
     * 自动按月份路由月度表；桶以 Unix 时间戳对齐，跨月表的桶可对齐合并：
     *   min = min(各月 min)，max = max(各月 max)，count = sum(各月 count)，
     *   avg = sum(各月 avg * count) / sum(各月 count)（加权平均，精确还原整体均值）。
     *
     * @param bucketSeconds 桶大小（秒），&lt;=0 时按 60 兜底
     * @return [{time, minValue, maxValue, avgValue, count}]，按时间升序
     */
    public List<Map<String, Object>> queryAggregate(String deviceCode, String varName,
                                                    LocalDateTime start, LocalDateTime end,
                                                    long bucketSeconds) {
        if (deviceCode == null || varName == null) {
            throw new IllegalArgumentException("deviceCode / varName 不能为空");
        }
        LocalDateTime now = LocalDateTime.now();
        if (start == null) start = now.minusHours(24);
        if (end == null) end = now;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end 必须不早于 start");
        }
        if (bucketSeconds <= 0) bucketSeconds = 60;

        // 按桶时间聚合，保留插入顺序（桶时间升序），跨月重复桶做合并
        Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
        LocalDateTime cursor = start;
        while (!cursor.isAfter(end)) {
            LocalDateTime monthStart = YearMonth.from(cursor).atDay(1).atStartOfDay();
            LocalDateTime monthEnd = monthStart.plusMonths(1).minusNanos(1);
            LocalDateTime qStart = cursor.isBefore(monthStart) ? monthStart : cursor;
            LocalDateTime qEnd = end.isBefore(monthEnd) ? end : monthEnd;

            String table = tableOf(cursor);
            if (mapper.tableExists(table) > 0) {
                try {
                    List<Map<String, Object>> rows = mapper.selectAggregate(table, deviceCode, varName, qStart, qEnd, bucketSeconds);
                    for (Map<String, Object> row : rows) {
                        mergeBucket(merged, row);
                    }
                } catch (Exception e) {
                    log.warn("PLC 历史聚合查询失败 table={}: {}", table, e.getMessage());
                }
            }
            cursor = monthStart.plusMonths(1);
        }
        return new ArrayList<>(merged.values());
    }

    /** 将单表聚合行合并进按桶时间的累计表（min/max 取极值，avg 按 count 加权） */
    private void mergeBucket(Map<String, Map<String, Object>> merged, Map<String, Object> row) {
        String time = String.valueOf(row.get("time"));
        double minV = toDouble(row.get("minValue"));
        double maxV = toDouble(row.get("maxValue"));
        double avgV = toDouble(row.get("avgValue"));
        long cnt = toLong(row.get("count"));

        Map<String, Object> acc = merged.get(time);
        if (acc == null) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("time", time);
            b.put("minValue", minV);
            b.put("maxValue", maxV);
            b.put("avgValue", avgV);
            b.put("count", cnt);
            merged.put(time, b);
            return;
        }
        double prevMin = toDouble(acc.get("minValue"));
        double prevMax = toDouble(acc.get("maxValue"));
        double prevAvg = toDouble(acc.get("avgValue"));
        long prevCnt = toLong(acc.get("count"));
        long totalCnt = prevCnt + cnt;
        acc.put("minValue", Math.min(prevMin, minV));
        acc.put("maxValue", Math.max(prevMax, maxV));
        acc.put("count", totalCnt);
        acc.put("avgValue", totalCnt == 0 ? 0d : (prevAvg * prevCnt + avgV * cnt) / totalCnt);
    }

    private static double toDouble(Object o) {
        if (o == null) return 0d;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0d;
        }
    }

    private static long toLong(Object o) {
        if (o == null) return 0L;
        if (o instanceof Number) return ((Number) o).longValue();
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (Exception e) {
            return 0L;
        }
    }

    // ==================== 保留清理 ====================

    /** 每天凌晨 3:30 清理超过保留期的月度表 */
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanupExpiredTables() {
        try {
            List<String> tables = mapper.listTables(BASE_TABLE + "_%");
            LocalDateTime cutoff = LocalDateTime.now().minusMonths(retentionMonths);
            for (String table : tables) {
                String suffix = table.substring(BASE_TABLE.length() + 1);
                try {
                    YearMonth ym = YearMonth.parse(suffix, MONTH_FMT);
                    if (ym.isBefore(YearMonth.from(cutoff))) {
                        mapper.dropTable(table);
                        ensuredTables.remove(table);
                        log.info("PLC 变量历史表已清理: {} (早于 {})", table, YearMonth.from(cutoff));
                    }
                } catch (Exception ignore) {
                    // 非 yyyyMM 后缀的同名表，跳过
                }
            }
        } catch (Exception e) {
            log.warn("PLC 变量历史表清理失败: {}", e.getMessage());
        }
    }

    // ==================== 内部工具 ====================

    private String tableOf(LocalDateTime time) {
        return BASE_TABLE + "_" + time.format(MONTH_FMT);
    }

    /** 确保指定时间对应的月度表已存在（内存缓存 + information_schema 兜底） */
    private void ensureTable(LocalDateTime time) {
        String table = tableOf(time);
        if (ensuredTables.contains(table)) {
            return;
        }
        synchronized (this) {
            if (ensuredTables.contains(table)) {
                return;
            }
            if (mapper.tableExists(table) == 0) {
                mapper.createMonthlyTableIfNotExists(table);
                log.info("PLC 变量历史表已创建: {}", table);
            }
            ensuredTables.add(table);
        }
    }
}
