package com.warehouse.wcs.config;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * SQLite LocalDateTime ↔ TEXT 类型转换器。
 * <p>
 * SQLite 不原生支持 DATETIME 类型，所有时间字段以 TEXT（ISO-8601格式）存储。
 * 此 Handler 自动完成 String 与 LocalDateTime 的双向转换。
 * <p>
 * 仅在 embedded profile 下启用，MySQL 模式使用 MyBatis-Plus 内置的 JSR310 TypeHandler。
 */
public class SqliteLocalDateTimeTypeHandler extends BaseTypeHandler<LocalDateTime> {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, LocalDateTime parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, parameter.format(FORMATTER));
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, String columnName) throws SQLException {
        String value = rs.getString(columnName);
        return parse(value);
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        String value = rs.getString(columnIndex);
        return parse(value);
    }

    @Override
    public LocalDateTime getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        String value = cs.getString(columnIndex);
        return parse(value);
    }

    private LocalDateTime parse(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            // 兼容多种格式
            if (value.contains("T")) {
                // ISO-8601 格式: 2026-07-30T10:30:00
                return LocalDateTime.parse(value.substring(0, 19), FORMATTER);
            }
            // 标准日期时间格式: 2026-07-30 10:30:00
            value = value.replace(" ", "T");
            if (value.length() >= 19) {
                return LocalDateTime.parse(value.substring(0, 19), FORMATTER);
            }
            return LocalDateTime.parse(value, FORMATTER);
        } catch (Exception e) {
            return null;
        }
    }
}
