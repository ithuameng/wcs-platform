package com.warehouse.wcs.service;

/**
 * 序列号生成服务接口。
 * <p>
 * MySQL 模式：使用数据库函数 nextval('seq_auto_num')。
 * SQLite 嵌入模式：使用 table-based 原子递增。
 */
public interface SequenceService {

    /**
     * 获取下一个自增序列号。
     *
     * @return 下一个序列值
     */
    long nextSeqAutoNum();
}
