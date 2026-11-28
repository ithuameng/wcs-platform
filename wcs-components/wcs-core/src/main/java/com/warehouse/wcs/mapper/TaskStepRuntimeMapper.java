package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.TaskStepRuntimeEntity;
import org.apache.ibatis.annotations.Mapper;

/** 任务步骤运行态扩展 Mapper */
@Mapper
public interface TaskStepRuntimeMapper extends BaseMapper<TaskStepRuntimeEntity> {
}
