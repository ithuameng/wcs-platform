package com.warehouse.wcs.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.*;
import java.util.*;
import java.util.Date;

/**
 * 数据迁移工具 — MySQL 与 SQLite 之间互导数据。
 * <p>
 * 嵌入模式下提供以下能力：
 * <ul>
 *   <li>从 MySQL 导出全部核心表数据到 SQLite</li>
 *   <li>从 SQLite 导出数据到 MySQL（JSON 格式中转）</li>
 *   <li>查看当前 SQLite 数据库状态</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/data-migration")
@Profile("embedded")
public class DataMigrationController {

    private static final Logger log = LoggerFactory.getLogger(DataMigrationController.class);

    private final String sqliteUrl;

    /** 排除的系统表（不参与迁移） */
    private static final Set<String> EXCLUDE_TABLES = new HashSet<>(Arrays.asList(
            "flyway_schema_history"
    ));

    public DataMigrationController(@org.springframework.beans.factory.annotation.Value("${spring.datasource.url}") String sqliteUrl) {
        this.sqliteUrl = sqliteUrl;
    }

    /**
     * 从 MySQL 导入数据到 SQLite。
     * 需配置 MySQL 连接参数：mysqlUrl, mysqlUser, mysqlPassword。
     */
    @PostMapping("/import-from-mysql")
    public ResponseEntity<Map<String, Object>> importFromMysql(
            @RequestParam String mysqlUrl,
            @RequestParam String mysqlUser,
            @RequestParam(required = false, defaultValue = "") String mysqlPassword) {

        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Integer> tableCounts = new LinkedHashMap<>();
        long startTime = System.currentTimeMillis();

        try (Connection mysqlConn = DriverManager.getConnection(mysqlUrl, mysqlUser, mysqlPassword);
             Connection sqliteConn = DriverManager.getConnection(sqliteUrl)) {

            sqliteConn.setAutoCommit(false);

            // 动态发现 MySQL 中全部用户表
            List<String> tables = getTableNames(mysqlConn);
            log.info("[数据迁移] 发现 {} 张表待迁移", tables.size());

            for (String table : tables) {
                try {
                    // 自动在 SQLite 中建表（如果尚不存在）
                    ensureSqliteTable(mysqlConn, sqliteConn, table);
                    int count = copyTable(mysqlConn, sqliteConn, table);
                    tableCounts.put(table, count);
                    log.info("[数据迁移] {} → {} 条记录", table, count);
                } catch (Exception e) {
                    log.warn("[数据迁移] 表 {} 迁移失败: {}", table, e.getMessage());
                    tableCounts.put(table, -1);
                }
            }

            sqliteConn.commit();
            result.put("success", true);
            result.put("message", "导入完成");

        } catch (Exception e) {
            log.error("[数据迁移] 导入失败", e);
            result.put("success", false);
            result.put("message", "导入失败: " + e.getMessage());
        }

        result.put("elapsedMs", System.currentTimeMillis() - startTime);
        result.put("tables", tableCounts);
        return ResponseEntity.ok(result);
    }

    /**
     * 从当前 SQLite 导出全量数据为 JSON。
     */
    @GetMapping("/export-to-json")
    public ResponseEntity<Map<String, Object>> exportToJson() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, List<Map<String, Object>>> allData = new LinkedHashMap<>();

        try (Connection conn = DriverManager.getConnection(sqliteUrl)) {
            List<String> tables = getTableNames(conn);
            for (String table : tables) {
                try {
                    List<Map<String, Object>> rows = queryAll(conn, table);
                    allData.put(table, rows);
                } catch (Exception e) {
                    log.debug("[数据导出] 表 {} 导出跳过: {}", table, e.getMessage());
                }
            }
            result.put("success", true);
            result.put("data", allData);
            result.put("exportTime", new Date().toString());
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "导出失败: " + e.getMessage());
        }

        return ResponseEntity.ok(result);
    }

    /**
     * 获取当前 SQLite 数据库统计信息。
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        Map<String, Object> stats = new LinkedHashMap<>();

        try (Connection conn = DriverManager.getConnection(sqliteUrl)) {
            List<String> tables = getTableNames(conn);
            for (String table : tables) {
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    if (rs.next()) {
                        stats.put(table, rs.getInt(1));
                    }
                } catch (Exception ignored) {
                    // 表不存在则跳过
                }
            }

            // 数据库文件大小
            String dbPath = sqliteUrl.replace("jdbc:sqlite:", "");
            File dbFile = new File(dbPath);
            if (dbFile.exists()) {
                stats.put("_dbSizeKB", dbFile.length() / 1024);
                stats.put("_dbPath", dbPath);
            }
        } catch (Exception e) {
            stats.put("_error", e.getMessage());
        }

        return ResponseEntity.ok(stats);
    }

    // ---------- 内部方法 ----------

    /** 从源表复制全部数据到目标表 */
    private int copyTable(Connection src, Connection dest, String table) throws SQLException {
        // 1. 读取源表结构
        List<String> columns = new ArrayList<>();
        DatabaseMetaData meta = src.getMetaData();
        String catalog = src.getCatalog();
        try (ResultSet rs = meta.getColumns(catalog, null, table, null)) {
            while (rs.next()) {
                columns.add(rs.getString("COLUMN_NAME"));
            }
        }
        if (columns.isEmpty()) {
            return 0;
        }

        String colList = String.join(", ", columns);
        String placeholders = String.join(", ", Collections.nCopies(columns.size(), "?"));

        // 2. 清理目标表已有数据
        try (Statement stmt = dest.createStatement()) {
            stmt.execute("DELETE FROM " + table);
        }

        // 3. 批量插入
        String insertSql = "INSERT INTO " + table + " (" + colList + ") VALUES (" + placeholders + ")";
        int count = 0;

        try (Statement stmt = src.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT " + colList + " FROM " + table);
             PreparedStatement ps = dest.prepareStatement(insertSql)) {

            while (rs.next()) {
                for (int i = 0; i < columns.size(); i++) {
                    // SQLite 的 TEXT 类型需要处理 timestamp / datetime 转换
                    Object val = rs.getObject(i + 1);
                    if (val instanceof Timestamp) {
                        ps.setString(i + 1, val.toString());
                    } else if (val instanceof java.sql.Date) {
                        ps.setString(i + 1, val.toString());
                    } else if (val instanceof java.time.LocalDateTime) {
                        ps.setString(i + 1, val.toString());
                    } else {
                        ps.setObject(i + 1, val);
                    }
                }
                ps.addBatch();
                count++;

                if (count % 1000 == 0) {
                    ps.executeBatch();
                    log.debug("  已导入 {} 条", count);
                }
            }
            ps.executeBatch();
        }

        return count;
    }

    /** 查询表中全部数据 */
    private List<Map<String, Object>> queryAll(Connection conn, String table) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM " + table)) {
            ResultSetMetaData meta = rs.getMetaData();
            int colCount = meta.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= colCount; i++) {
                    row.put(meta.getColumnName(i), rs.getObject(i));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    /** 动态获取数据库中全部用户表名（排除系统表） */
    private List<String> getTableNames(Connection conn) throws SQLException {
        List<String> names = new ArrayList<>();
        DatabaseMetaData meta = conn.getMetaData();
        String catalog = conn.getCatalog();
        String schema = conn.getSchema();
        try (ResultSet rs = meta.getTables(catalog, schema, null, new String[]{"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                if (!name.startsWith("sqlite_") && !EXCLUDE_TABLES.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** 检查 SQLite 中表是否存在 */
    private boolean sqliteTableExists(Connection conn, String table) throws SQLException {
        try (ResultSet rs = conn.getMetaData().getTables(null, null, table, null)) {
            return rs.next();
        }
    }

    /** 在 SQLite 中自动建表（根据 MySQL 源表结构） */
    private void ensureSqliteTable(Connection mysqlConn, Connection sqliteConn, String table) throws SQLException {
        if (sqliteTableExists(sqliteConn, table)) {
            return;
        }

        List<String> colDefs = new ArrayList<>();
        DatabaseMetaData meta = mysqlConn.getMetaData();
        String catalog = mysqlConn.getCatalog();
        try (ResultSet rs = meta.getColumns(catalog, null, table, null)) {
            while (rs.next()) {
                String colName = rs.getString("COLUMN_NAME");
                String mysqlType = rs.getString("TYPE_NAME").toUpperCase();
                String sqliteType = mapMysqlTypeToSqlite(mysqlType);
                colDefs.add(colName + " " + sqliteType);
            }
        }
        if (colDefs.isEmpty()) {
            throw new SQLException("无法读取表 " + table + " 的结构");
        }

        String ddl = "CREATE TABLE " + table + " (" + String.join(", ", colDefs) + ")";
        try (Statement stmt = sqliteConn.createStatement()) {
            stmt.execute(ddl);
        }
        log.info("[数据迁移] SQLite 自动建表: {}", table);
    }

    /** MySQL 类型 → SQLite 类型映射 */
    private String mapMysqlTypeToSqlite(String mysqlType) {
        if (mysqlType.contains("INT") || mysqlType.contains("BIT") || mysqlType.equals("BOOLEAN")) {
            return "INTEGER";
        }
        if (mysqlType.contains("FLOAT") || mysqlType.contains("DOUBLE") || mysqlType.contains("DECIMAL") || mysqlType.contains("NUMERIC")) {
            return "REAL";
        }
        if (mysqlType.contains("BLOB") || mysqlType.contains("BINARY")) {
            return "BLOB";
        }
        // VARCHAR, CHAR, TEXT, DATETIME, TIMESTAMP, DATE, ENUM, JSON 等 → TEXT
        return "TEXT";
    }
}
