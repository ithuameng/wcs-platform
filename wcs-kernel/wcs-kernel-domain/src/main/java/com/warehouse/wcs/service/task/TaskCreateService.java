package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 通用建单门面 — 顶层 /api/tasks/{directionCode} 与旧 WMS 接口共用。
 */
@Service
public class TaskCreateService {

    private final TaskCommandService taskCommandService;
    private final DirectionRegistry directionRegistry;

    public TaskCreateService(TaskCommandService taskCommandService, DirectionRegistry directionRegistry) {
        this.taskCommandService = taskCommandService;
        this.directionRegistry = directionRegistry;
    }

    /**
     * 通过开放接口建单。
     *
     * @param checkApiCreatable 是否校验 t_direction.api_creatable（WMS 旧接口走内部调用，不校验）
     */
    public Map<String, Object> create(String directionCode, String taskNo, String fromCode, String toCode,
                                      Integer maxHeight, int priority, TaskSource source,
                                      boolean checkApiCreatable) {
        TaskDirection direction = directionRegistry.require(directionCode);
        if (checkApiCreatable && !direction.isApiCreatable()) {
            throw new IllegalArgumentException("任务方向 " + direction.getCode() + " 不允许通过开放接口建单");
        }
        return taskCommandService.processByDirection(direction.getCode(), taskNo, fromCode, toCode,
                maxHeight, priority, source);
    }

    public static TaskSource parseSource(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return TaskSource.EXTERNAL;
        }
        try {
            return TaskSource.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("source 必须为 WMS/SYSTEM/EXTERNAL 之一: " + raw);
        }
    }
}
