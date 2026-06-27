package com.warehouse.simulator.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CommonMapper {

    @Select("SELECT nextval ('seq_auto_num')")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    Integer getSeqAutoNumNext();
}
