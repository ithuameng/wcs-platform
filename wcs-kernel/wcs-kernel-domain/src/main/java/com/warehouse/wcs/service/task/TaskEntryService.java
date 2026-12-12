package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * 任务统一入口 — 方向自动判定、拒绝策略与 LIFO 倒库链路由。
 *
 * <p>宿主只需提供 {@link com.warehouse.wcs.spi.PositionPort}、可选
 * {@link com.warehouse.wcs.service.config.spi.SceneConfigProvider} 与方向字典，
 * 即可通过 {@link #resolveAndCreate} 接收"无 taskType"的任务；显式方向建单走
 * {@link #createByDirection}。</p>
 *
 * <p>LIFO_* 方向不走通用编排器/蓄单池，直连 {@code TaskCommandService.processLifoChain}，
 * 且沿用既有语义：忽略 maxHeight/priority、不校验 apiCreatable。</p>
 */
@Service
public class TaskEntryService {

    private static final Logger log = LoggerFactory.getLogger(TaskEntryService.class);

    private final TaskCommandService taskCommandService;
    private final TaskCreateService taskCreateService;
    private final TaskDirectionResolver taskDirectionResolver;
    private final DirectionRegistry directionRegistry;

    public TaskEntryService(TaskCommandService taskCommandService,
                            TaskCreateService taskCreateService,
                            TaskDirectionResolver taskDirectionResolver,
                            DirectionRegistry directionRegistry) {
        this.taskCommandService = taskCommandService;
        this.taskCreateService = taskCreateService;
        this.taskDirectionResolver = taskDirectionResolver;
        this.directionRegistry = directionRegistry;
    }

    /**
     * 统一任务入口：根据 fromCode/toCode 所属区域自动判定方向并分发。
     *
     * @throws IllegalArgumentException 流向不允许或位置不存在
     */
    public Map<String, Object> resolveAndCreate(String taskNo, String fromCode, String toCode,
                                                Integer maxHeight, int priority, TaskSource source) {
        TaskDirectionResolver.Resolution resolution = taskDirectionResolver.resolve(fromCode, toCode);
        if (!resolution.isAllowed()) {
            log.warn("[WCS-统一入口] 流向校验拒绝: taskNo={}, reason={}", taskNo, resolution.getReason());
            throw new IllegalArgumentException("流向校验失败: " + resolution.getReason());
        }
        log.info("[WCS-统一入口] 判定为{} taskNo={}, from={}, to={}, maxHeight={}, priority={}",
                displayName(resolution.getDirectionCode()),
                taskNo, fromCode, toCode, maxHeight, priority);
        return createByDirection(resolution.getDirectionCode(), taskNo, fromCode, toCode,
                maxHeight, priority, source, false);
    }

    /**
     * 按方向编码分发建单；WMS 统一入口与运营手工建单共用。
     *
     * @param checkApiCreatable 是否校验 t_direction.api_creatable（旧 WMS 接口不校验）
     */
    public Map<String, Object> createByDirection(String directionCode, String taskNo, String fromCode,
                                                 String toCode, Integer maxHeight, int priority,
                                                 TaskSource source, boolean checkApiCreatable) {
        if (isLifoChainDirection(directionCode)) {
            return taskCommandService.processLifoChain(directionCode, taskNo, fromCode, toCode, source);
        }
        return taskCreateService.create(directionCode, taskNo, fromCode, toCode,
                maxHeight, priority, source, checkApiCreatable);
    }

    /** LIFO 倒库链方向（前缀匹配，保持与既有路由一致） */
    public static boolean isLifoChainDirection(String directionCode) {
        return directionCode != null
                && directionCode.trim().toUpperCase(Locale.ROOT).startsWith("LIFO_");
    }

    private String displayName(String directionCode) {
        TaskDirection direction = directionRegistry.get(directionCode);
        return direction != null ? direction.getDisplayName() : directionCode;
    }
}
