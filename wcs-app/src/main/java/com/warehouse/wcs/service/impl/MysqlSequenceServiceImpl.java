package com.warehouse.wcs.service.impl;

import com.warehouse.wcs.mapper.CommonMapper;
import com.warehouse.wcs.service.SequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * MySQL 模式：使用数据库函数 nextval('seq_auto_num') 生成序列号。
 */
@Service
@Profile("!embedded")
@RequiredArgsConstructor
public class MysqlSequenceServiceImpl implements SequenceService {

    private final CommonMapper commonMapper;

    @Override
    public long nextSeqAutoNum() {
        return commonMapper.getSeqAutoNumNext();
    }
}
