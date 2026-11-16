-- ============================================================
-- 升级脚本：任务异常单（P2-1 / P2-2）
-- 日期：2026-11-16
-- 说明：仅需在已有库上执行一次；全量初始化请用 wcs-platform.sql（已同步）
-- 前置：MySQL 5.7+，需先执行 upgrade-compensation.sql（补偿链路依赖）
-- ============================================================

-- 1. 任务异常单
--    失败不再只是 t_task_plan.steps 上的一个 FAILED 状态，而是可查询/可跟踪/可处置的单据。
CREATE TABLE IF NOT EXISTS `t_task_exception`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `exception_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '异常单号，唯一',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务单号',
  `step_no` int(11) NULL DEFAULT NULL COMMENT '步骤序号',
  `step_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '步骤唯一ID',
  `type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '异常类型: DISPATCH_FAIL/DEVICE_OFFLINE/PICK_FAIL/DROP_FAIL/LOCK_CONFLICT/TIMEOUT/COMPENSATION_FAIL/STEP_FAIL/MANUAL',
  `position_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '受影响库位',
  `from_position` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '失败步骤源位置',
  `to_position` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '失败步骤目标位置',
  `description` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '失败描述（原始 failReason）',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'OPEN' COMMENT '状态: OPEN/RESOLVED/CLOSED',
  `resolve_action` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '处置动作: resume/restore/localize/close',
  `resolve_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '处置人',
  `resolve_time` datetime(0) NULL DEFAULT NULL COMMENT '处置时间',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_exception_no`(`exception_no`) USING BTREE,
  INDEX `idx_exc_task_no`(`task_no`) USING BTREE,
  INDEX `idx_exc_step_id`(`step_id`) USING BTREE,
  INDEX `idx_exc_status`(`status`) USING BTREE,
  INDEX `idx_exc_type`(`type`) USING BTREE,
  INDEX `idx_exc_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务异常单' ROW_FORMAT = Dynamic;
