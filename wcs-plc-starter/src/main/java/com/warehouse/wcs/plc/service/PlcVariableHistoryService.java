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
        LocalDateTime cursor = start;
        while (!cursor.isAfter(end)) {
            LocalDateTime monthStart = YearMonth.from(cursor).atDay(1).atStartOfDay();
            LocalDateTime monthEnd = monthStart.plusMonths(1).minusNanos(1);
            LocalDateTime qStart = cursor.isBefore(monthStart) ? monthStart : cursor;
            LocalDateTime qEnd = end.isBefore(monthEnd) ? end : monthEnd;

            String table = tableOf(cursor);
            if (mapper.tableExists(table) > 0) {
                int remaining = limit - result.size();
                if (remaining <= 0) break;
                try {
                    List<Map<String, Object>> rows = mapper.selectHistory(table, deviceCode, varName, qStart, qEnd, remaining);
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
            cursor = monthStart.plusMonths(1);
        }
        return result;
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
