package com.warehouse.wcs.service.impl;

import com.warehouse.wcs.service.SequenceService;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * SQLite 嵌入模式：使用序列表原子递增代替 MySQL nextval() 函数。
 * <p>
 * 先 UPDATE 递增，再 SELECT 读取当前值，全程在同一事务中执行。
 */
@Service
@Profile("embedded")
public class SqliteSequenceServiceImpl implements SequenceService {

    private final JdbcTemplate jdbcTemplate;

    public SqliteSequenceServiceImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public long nextSeqAutoNum() {
        jdbcTemplate.update("UPDATE sequence SET current_value = current_value + 1 WHERE name = 'seq_auto_num'");
        Long value = jdbcTemplate.queryForObject(
                "SELECT current_value FROM sequence WHERE name = 'seq_auto_num'", Long.class);
        if (value == null) {
            throw new IllegalStateException("序列 'seq_auto_num' 未初始化，请检查 schema-sqlite.sql 是否已执行");
        }
        return value;
    }
}
