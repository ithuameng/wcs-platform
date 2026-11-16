-- ============================================================
-- 升级脚本：步骤失败补偿 + 异常区
-- 日期：2026-11-16
-- 说明：仅需在已有库上执行一次；全量初始化请用 wcs-platform.sql（已同步）
-- 前置：MySQL 5.7+
-- ============================================================

-- 1. 场景配置：失败补偿模式与落点
--    compensation_mode:   NONE(不补偿，默认) / AUTO(自动反向搬运) / MANUAL(人工决策)
--    compensation_target: ORIGIN(退回原货位) / ABNORMAL_AREA(送异常区) / HOLD(原地待人工)
ALTER TABLE `t_scene_config`
  ADD COLUMN `compensation_mode` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci
      NULL DEFAULT 'NONE' COMMENT '失败补偿模式: NONE/AUTO/MANUAL' AFTER `no_rack_mode`,
  ADD COLUMN `compensation_target` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci
      NULL DEFAULT 'ORIGIN' COMMENT '补偿落点: ORIGIN/ABNORMAL_AREA/HOLD' AFTER `compensation_mode`;

-- 老数据兜底（DEFAULT 已覆盖，此处仅防手工改过表的场景）
UPDATE `t_scene_config` SET `compensation_mode` = 'NONE' WHERE `compensation_mode` IS NULL;
UPDATE `t_scene_config` SET `compensation_target` = 'ORIGIN' WHERE `compensation_target` IS NULL;

-- 2. 区域类型：新增异常区
--    不参与任何正常策略分配，只由补偿流程显式投递
INSERT INTO `t_zone_type`
  (`zone_code`, `zone_name`, `zone_category`, `allowed_states`, `sort_order`, `enabled`)
SELECT 'ABNORMAL_AREA', '异常区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 9, 1
  FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM `t_zone_type` WHERE `zone_code` = 'ABNORMAL_AREA');

-- 3. 异常区库位（按现场实际编码/巷道手工创建，示例）
--    zone_type 必须是 ABNORMAL_AREA，否则补偿流程选不到
-- INSERT INTO `t_location`
--   (`location_code`, `zone_type`, `state`, `create_time`, `update_time`)
-- VALUES
--   ('ABNORMAL-01', 'ABNORMAL_AREA', 'FREE', NOW(), NOW()),
--   ('ABNORMAL-02', 'ABNORMAL_AREA', 'FREE', NOW(), NOW());
