package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.TaskStepEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务步骤表 Mapper
 */
@Mapper
public interface TaskStepMapper extends BaseMapper<TaskStepEntity> {
}
