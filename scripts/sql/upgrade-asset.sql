-- ============================================================
-- 升级脚本：载具台账（P4-4）
-- 日期：2026-11-16
-- 说明：仅需在已有库上执行一次；全量初始化请用 wcs-platform.sql（已同步）
-- 前置：MySQL 5.7+
-- ============================================================

-- 载具台账
-- 真相源：库位↔载具绑定关系以 t_location.pallet_code 为准，本表由 AssetLedgerHook 被动同步，
-- 用于"载具在哪 / 是否在途 / 是否丢失 / 各区域空闲数"的可查询视图与状态机。
CREATE TABLE IF NOT EXISTS `t_asset` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `asset_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '载具编码（唯一，与库位 pallet_code 一致）',
  `asset_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '载具类型编码（关联 t_asset_type.type_code）',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'IDLE' COMMENT '状态: IDLE/IN_USE/MISSING',
  `position_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '当前所在库位（在途或未绑定为空）',
  `zone_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '所在区域编码（从库位带出，便于按区域统计）',
  `bind_task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '占用中的任务号',
  `rcs_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'RCS/外部系统侧载具号',
  `enabled` tinyint(4) NOT NULL DEFAULT 1 COMMENT '是否启用: 0 停用 / 1 启用',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_asset_code`(`asset_code`) USING BTREE,
  INDEX `idx_position_code`(`position_code`) USING BTREE,
  INDEX `idx_bind_task_no`(`bind_task_no`) USING BTREE,
  INDEX `idx_zone_status`(`zone_code`, `status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '载具台账' ROW_FORMAT = Dynamic;

-- 载具类型字典（可配，不写死）
CREATE TABLE IF NOT EXISTS `t_asset_type` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `type_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '类型编码（唯一）',
  `type_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '类型名称',
  `height_mm` int(11) NULL DEFAULT NULL COMMENT '标准高度(mm)，供限高校验参考',
  `enabled` tinyint(4) NOT NULL DEFAULT 1 COMMENT '是否启用: 0 停用 / 1 启用',
  `sort_no` int(11) NOT NULL DEFAULT 0 COMMENT '排序号（小的在前）',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_type_code`(`type_code`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '载具类型字典' ROW_FORMAT = Dynamic;

-- 内置类型（幂等：重复执行不报错）
INSERT IGNORE INTO `t_asset_type` (`type_code`, `type_name`, `height_mm`, `enabled`, `sort_no`, `remark`) VALUES
('PALLET', '托盘', NULL, 1, 10, '标准托盘'),
('RACK', '货架', NULL, 1, 20, '移动空架'),
('CAGE', '笼车', NULL, 1, 30, '笼车/周转箱');
