package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 出库缓存区腾位编排（Spring Bean）。
 *
 * <p>当出库缓存区无 FREE 位置时，生成独立的 MOVE 腾位任务；
 * WMS 下次重试出库时，OUTBOUND_BUFFER 已有 FREE 可使用。</p>
 */
@Component
public class VacatePlanner {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(VacatePlanner.class);

    private final PositionPort positionService;

    @Autowired
    public VacatePlanner(PositionPort positionService) {
        this.positionService = positionService;
    }

    /**
     * 当出库缓存区无 FREE 时，生成腾位任务：
     * 选 OUTBOUND_BUFFER 的 HAS_RACK，搬去目标位置。
     * <p>
     * 目标位置优先级：
     * 1. INBOUND_BUFFER FREE（入库缓存区空闲位置）
     * 2. DOCK FREE（接驳位空闲位置，按距离出库缓存区巷道由近到远排序）
     * <p>
     * 此方法不直接编排出库任务，而是生成一个独立的 MOVE 腾位任务；
     * WMS 下次重试出库时，OUTBOUND_BUFFER 已有 FREE 可使用。
     *
     * @param taskNo 腾位任务号（调用方生成，如 VACATE-yyMMdd-xxxxxx）
     * @return MOVE 类型的 TaskPlan，失败返回 null
     */
    public TaskPlan tryVacateOutboundBuffer(String taskNo) {
        // 1. 找出库缓存区的 HAS_RACK（任意一个，编码升序）
        Position source = positionService.findAndLockByCodeAscending(
                ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, taskNo, null);
        if (source == null) {
            log.warn("[腾位] 出库缓存区无 HAS_RACK 空架可搬，腾位失败");
            return null;
        }

        String sourceAisle = source.getAisleCode();

        // 2. 找目标位置：优先 INBOUND_BUFFER FREE，然后 DOCK FREE（按距离排序）
        Position target = findTargetForVacate(taskNo, sourceAisle);
        if (target == null) {
            positionService.unlockPosition(source.getPositionCode(), PositionState.HAS_RACK, taskNo);
            log.warn("[腾位] 所有位置均无 FREE，腾位失败；已回滚源位锁: {}",
                    source.getPositionCode());
            return null;
        }

        String sourceCode = source.getPositionCode();
        String targetCode = target.getPositionCode();

        log.info("[腾位] 来源={}(OUTBOUND_BUFFER HAS_RACK), 目标={}(目标区域 FREE), taskNo={}",
                sourceCode, targetCode, taskNo);

        // 3. 预锁保留到执行阶段（不再主动解锁）：
        //    - Position.casLock 可重入 + ValidateHandler 可重入感知 + lockToken 与编排预锁 token 一致
        //      （均为 taskNo），执行阶段由同一任务继续持有（LockHandler 无需改动）；
        //    - 与 OrderPoolOrchestrator 蓄单池"Keep 目标位锁"语义一致，消除"创建→执行"窗口内
        //      其他并发腾位/任务选中同一目标位的 TOCTOU 竞争（现场 VACATE-1793042573657 与
        //      TSK261014000201 同抢 B03-01-29-01 案例）；
        //    - 释放时机：成功 → AGV 送达后 onAgvCompleted 解锁；选位失败 → 上方已回滚 source；
        //      提交失败 → WmsTaskService.rollbackPositionsByTaskNo 兜底。

        // 4. 直接构造单步 LATENT 任务（不受 buildMovePlan/buildReplenishPlan 的区域限制）
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("出库缓存区腾位");
        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(positionService, stepId, taskNo, 1, StepType.LATENT,
                sourceCode, targetCode,
                PositionState.HAS_RACK, PositionState.FREE,   // expect
                PositionState.FREE, PositionState.HAS_RACK,   // after
                stepBuilder.buildRequestData(stepId, StepType.LATENT, sourceCode, targetCode),
                null));

        return plan;
    }

    /**
     * 寻找腾位任务的目标位置。
     * 优先级：
     * 1. INBOUND_BUFFER FREE（入库缓存区空闲位置）
     * 2. DOCK FREE（接驳位空闲位置，按距离出库缓存区巷道由近到远排序）
     */
    private Position findTargetForVacate(String taskNo, String sourceAisle) {
        // 1. 优先找 INBOUND_BUFFER FREE
        Position target = positionService.findAndLockByCodeAscending(
                ZoneType.INBOUND_BUFFER, PositionState.FREE, taskNo, null);
        if (target != null) {
            log.info("[腾位] 选中入库缓存区: {}", target.getPositionCode());
            return target;
        }

        // 2. INBOUND_BUFFER 没有，找 DOCK FREE（按距离排序）
        return findDockFreeForVacate(taskNo, sourceAisle);
    }

    /**
     * 寻找腾位任务的目标接驳位。
     * 策略：按距离出库缓存区巷道由近到远排序，依次尝试每个巷道。
     */
    private Position findDockFreeForVacate(String taskNo, String sourceAisle) {
        // 获取所有有接驳位的巷道
        List<String> allAisles = positionService.getAllAisleCodes();
        List<String> dockAisles = new ArrayList<>();

        // 过滤出有接驳位的巷道
        for (String aisle : allAisles) {
            Position dock = positionService.findAndLockExcluding(
                    ZoneType.DOCK, PositionState.FREE, taskNo, null, aisle);
            if (dock != null) {
                // 找到了，解锁（只是为了检查是否有接驳位）
                positionService.unlockPosition(dock.getPositionCode(), PositionState.FREE, taskNo);
                dockAisles.add(aisle);
            }
        }

        if (dockAisles.isEmpty()) {
            return null;
        }

        // 按距离排序
        int sourceNum = extractAisleNumber(sourceAisle);
        dockAisles.sort((a, b) -> {
            int distA = Math.abs(extractAisleNumber(a) - sourceNum);
            int distB = Math.abs(extractAisleNumber(b) - sourceNum);
            return Integer.compare(distA, distB);
        });

        // 按距离依次尝试每个巷道
        for (String aisle : dockAisles) {
            Position target = positionService.findAndLockExcluding(
                    ZoneType.DOCK, PositionState.FREE, taskNo, null, aisle);
            if (target != null) {
                log.info("[腾位] 选中接驳位巷道={}, 距离出库缓存区巷道{}={}个巷道",
                        aisle, sourceAisle, Math.abs(extractAisleNumber(aisle) - sourceNum));
                return target;
            }
        }

        return null;
    }

    /**
     * 提取巷道编码中的数字部分。
     * 如 "04" -> 4, "A01" -> 1, "B12" -> 12
     */
    private int extractAisleNumber(String aisle) {
        if (aisle == null) return 0;
        StringBuilder num = new StringBuilder();
        for (char c : aisle.toCharArray()) {
            if (Character.isDigit(c)) {
                num.append(c);
            }
        }
        return num.length() > 0 ? Integer.parseInt(num.toString()) : 0;
    }
}
