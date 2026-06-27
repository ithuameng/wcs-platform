package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;
import javax.sql.DataSource;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.*;

/**
 * query_db_schema 工具 — 查询 MySQL 数据库表结构
 * <p>
 * 支持：
 * - action=tables: 列出所有表及行数
 * - action=columns: 列出指定表的字段定义
 * - action=indexes: 列出指定表的索引
 * - action=full: 完整导出所有表DDL
 */
@Component
public class QueryDbSchemaTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(QueryDbSchemaTool.class);
    private final DataSource dataSource;
    private final ToolRegistry toolRegistry;

    public QueryDbSchemaTool(DataSource dataSource, ToolRegistry toolRegistry) {
        this.dataSource = dataSource;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_db_schema", this::execute);
        log.info("[QueryDbSchemaTool] 已注册");
    }

    @Override
    public String getName() { return "query_db_schema"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_db_schema");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_db_schema");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String action = args.getStr("action", "tables");
            String tableName = args.getStr("table", "");
            int limit = args.getInt("limit", 30);

            try (Connection conn = dataSource.getConnection()) {
                switch (action) {
                    case "tables":
                        return queryTables(conn, limit);
                    case "columns":
                        if (tableName.isEmpty()) return error("action=columns 需要指定 table 参数");
                        return queryColumns(conn, tableName);
                    case "indexes":
                        if (tableName.isEmpty()) return error("action=indexes 需要指定 table 参数");
                        return queryIndexes(conn, tableName);
                    case "full":
                        return queryFullSchema(conn, tableName);
                    default:
                        return error("未知 action: " + action + "，可选: tables/columns/indexes/full");
                }
            }
        } catch (Exception e) {
            log.error("[query_db_schema] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }

    private String queryTables(Connection conn, int limit) throws SQLException {
        String sql = "SELECT TABLE_NAME, TABLE_COMMENT, TABLE_ROWS, " +
                "ROUND(DATA_LENGTH/1024/1024, 2) AS data_mb, " +
                "ROUND(INDEX_LENGTH/1024/1024, 2) AS index_mb " +
                "FROM information_schema.TABLES " +
                "WHERE TABLE_SCHEMA = DATABASE() " +
                "ORDER BY TABLE_NAME LIMIT ?";

        JSONArray rows = new JSONArray();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    JSONObject row = new JSONObject();
                    row.set("table", rs.getString("TABLE_NAME"));
                    row.set("comment", rs.getString("TABLE_COMMENT"));
                    row.set("rows", rs.getLong("TABLE_ROWS"));
                    row.set("dataMb", rs.getDouble("data_mb"));
                    row.set("indexMb", rs.getDouble("index_mb"));
                    rows.add(row);
                }
            }
        }

        JSONObject result = new JSONObject();
        result.set("action", "tables");
        result.set("totalTables", rows.size());
        result.set("tables", rows);
        return result.toString();
    }

    private String queryColumns(Connection conn, String tableName) throws SQLException {
        String sql = "SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, " +
                "COLUMN_COMMENT, COLUMN_KEY, EXTRA " +
                "FROM information_schema.COLUMNS " +
                "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? " +
                "ORDER BY ORDINAL_POSITION";

        JSONArray cols = new JSONArray();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    JSONObject col = new JSONObject();
                    col.set("name", rs.getString("COLUMN_NAME"));
                    col.set("type", rs.getString("COLUMN_TYPE"));
                    col.set("nullable", "YES".equals(rs.getString("IS_NULLABLE")));
                    col.set("defaultValue", rs.getString("COLUMN_DEFAULT"));
                    col.set("comment", rs.getString("COLUMN_COMMENT"));
                    col.set("key", rs.getString("COLUMN_KEY"));
                    col.set("extra", rs.getString("EXTRA"));
                    cols.add(col);
                }
            }
        }

        JSONObject result = new JSONObject();
        result.set("action", "columns");
        result.set("table", tableName);
        result.set("totalColumns", cols.size());
        result.set("columns", cols);
        return result.toString();
    }

    private String queryIndexes(Connection conn, String tableName) throws SQLException {
        String sql = "SHOW INDEX FROM `" + tableName + "`";

        JSONArray idxs = new JSONArray();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                JSONObject idx = new JSONObject();
                idx.set("name", rs.getString("Key_name"));
                idx.set("column", rs.getString("Column_name"));
                idx.set("unique", rs.getInt("Non_unique") == 0);
                idx.set("type", rs.getString("Index_type"));
                idx.set("seq", rs.getInt("Seq_in_index"));
                idxs.add(idx);
            }
        }

        JSONObject result = new JSONObject();
        result.set("action", "indexes");
        result.set("table", tableName);
        result.set("indexes", idxs);
        return result.toString();
    }

    private String queryFullSchema(Connection conn, String tableFilter) throws SQLException {
        JSONObject result = new JSONObject();
        JSONArray tables = new JSONArray();

        String tableListSql = "SELECT TABLE_NAME FROM information_schema.TABLES " +
                "WHERE TABLE_SCHEMA = DATABASE()" +
                (tableFilter.isEmpty() ? "" : " AND TABLE_NAME LIKE ?") +
                " ORDER BY TABLE_NAME";

        try (PreparedStatement ps = conn.prepareStatement(tableListSql)) {
            if (!tableFilter.isEmpty()) ps.setString(1, "%" + tableFilter + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String tn = rs.getString("TABLE_NAME");
                    // 获取建表语句
                    try (Statement st2 = conn.createStatement();
                         ResultSet rs2 = st2.executeQuery("SHOW CREATE TABLE `" + tn + "`")) {
                        if (rs2.next()) {
                            JSONObject t = new JSONObject();
                            t.set("table", tn);
                            t.set("ddl", rs2.getString("Create Table"));
                            tables.add(t);
                        }
                    }
                }
            }
        }

        result.set("action", "full");
        result.set("tables", tables);
        return result.toString();
    }

    private String error(String msg) {
        return "{\"error\": \"" + msg.replace("\"", "\\\"") + "\"}";
    }
}
