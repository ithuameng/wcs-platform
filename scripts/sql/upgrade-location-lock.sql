-- ============================================================
-- 升级脚本：库位业务锁（P4-3）
-- 日期：2026-11-16
-- 说明：仅需在已有库上执行一次；全量初始化请用 wcs-platform.sql（已同步）
-- 前置：MySQL 5.7+
-- ============================================================

-- 库位业务锁
-- 与 t_location.state=LOCKED 的区别：LOCKED 由任务驱动、分钟级自动释放；
-- 业务锁由业务规则或人工驱动，可挂在任何状态的库位上，可同时存在多条。
CREATE TABLE IF NOT EXISTS `t_location_lock` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `lock_id` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '锁业务主键（唯一）',
  `location_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '库位编码',
  `lock_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '锁类型: TASK/QC/HOLD/ISOLATION',
  `lock_reason` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '锁原因（现场可读）',
  `release_mode` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'MANUAL' COMMENT '释放方式: TIME/MANUAL/EVENT',
  `release_at` bigint(20) NULL DEFAULT NULL COMMENT '到期时间（epoch millis，仅 TIME 模式自动释放）',
  `lock_ref` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '关联业务单号（外部事件释放 / 幂等去重）',
  `locked_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '加锁人',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_lock_id`(`lock_id`) USING BTREE,
  INDEX `idx_location_code`(`location_code`) USING BTREE,
  INDEX `idx_release`(`release_mode`, `release_at`) USING BTREE,
  UNIQUE INDEX `uk_location_type_ref`(`location_code`, `lock_type`, `lock_ref`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位业务锁' ROW_FORMAT = Dynamic;
