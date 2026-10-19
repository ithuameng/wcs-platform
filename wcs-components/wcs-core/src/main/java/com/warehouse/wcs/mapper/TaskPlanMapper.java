package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.TaskPlanEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务计划表 Mapper
 */
@Mapper
public interface TaskPlanMapper extends BaseMapper<TaskPlanEntity> {
}
