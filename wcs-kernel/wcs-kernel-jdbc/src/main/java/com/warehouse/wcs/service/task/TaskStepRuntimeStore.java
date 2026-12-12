package com.warehouse.wcs.service.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.TaskStepRuntimeEntity;
import com.warehouse.wcs.kernel.model.TaskStepRuntimeView;
import com.warehouse.wcs.kernel.port.TaskStepRuntimePort;
import com.warehouse.wcs.mapper.TaskStepRuntimeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 步骤运行态持久化：SIGNAL_WAIT deadline / 补偿步骤标记 / 补偿状态。
 *
 * <p>所有写操作用 upsert（先查后插/更新），读操作失败降级为空——运行态是增强信息，
 * 不能因为扩展表异常影响主流程。</p>
 */
@Service
public class TaskStepRuntimeStore implements TaskStepRuntimePort {

    private static final Logger log = LoggerFactory.getLogger(TaskStepRuntimeStore.class);

    private final TaskStepRuntimeMapper mapper;

    public TaskStepRuntimeStore(TaskStepRuntimeMapper mapper) {
        this.mapper = mapper;
    }

    /** 读取运行态（不存在返回 null，不创建） */
    public TaskStepRuntimeEntity get(String stepId) {
        if (stepId == null || stepId.isEmpty()) return null;
        try {
            return mapper.selectOne(new LambdaQueryWrapper<TaskStepRuntimeEntity>()
                    .eq(TaskStepRuntimeEntity::getStepId, stepId));
        } catch (Exception ex) {
            log.warn("读取步骤运行态失败 stepId={}: {}", stepId, ex.getMessage());
            return null;
        }
    }

    /** 获取或初始化运行态记录 */
    public TaskStepRuntimeEntity getOrCreate(String stepId) {
        if (stepId == null || stepId.isEmpty()) return null;
        TaskStepRuntimeEntity e = get(stepId);
        if (e != null) return e;
        try {
            e = new TaskStepRuntimeEntity();
            e.setStepId(stepId);
            mapper.insert(e);
            return e;
        } catch (Exception ex) {
            // 并发插入撞唯一键时回查已有记录
            e = get(stepId);
            if (e == null) {
                log.warn("初始化步骤运行态失败 stepId={}: {}", stepId, ex.getMessage());
            }
            return e;
        }
    }

    /** 更新指定字段（按 stepId），字段为 null 表示不更新 */
    public void update(String stepId, Long waitDeadline, String compStepId, String compStatus) {
        if (stepId == null || stepId.isEmpty()) return;
        try {
            TaskStepRuntimeEntity e = getOrCreate(stepId);
            if (e == null) return;
            if (waitDeadline != null) e.setWaitDeadline(waitDeadline);
            if (compStepId != null) e.setCompStepId(compStepId);
            if (compStatus != null) e.setCompStatus(compStatus);
            mapper.updateById(e);
        } catch (Exception ex) {
            log.warn("更新步骤运行态失败 stepId={}: {}", stepId, ex.getMessage());
        }
    }

    /** 清除等待 deadline（超时/正常消费后调用，传 0 落库） */
    public void clearWaitDeadline(String stepId) {
        update(stepId, 0L, null, null);
    }

    /** 查询所有处于补偿中的步骤（重启后重建待补偿队列） */
    public List<TaskStepRuntimeView> findCompensating() {
        try {
            return new java.util.ArrayList<>(mapper.selectList(new LambdaQueryWrapper<TaskStepRuntimeEntity>()
                    .eq(TaskStepRuntimeEntity::getCompStatus, "COMPENSATING")));
        } catch (Exception ex) {
            log.warn("查询补偿中步骤失败: {}", ex.getMessage());
            return List.of();
        }
    }
}
