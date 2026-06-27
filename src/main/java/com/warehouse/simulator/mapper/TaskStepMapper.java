package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.TaskStepEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务步骤表 Mapper
 */
@Mapper
public interface TaskStepMapper extends BaseMapper<TaskStepEntity> {
}
