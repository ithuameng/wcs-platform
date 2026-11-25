-- 升级脚本：任务方向完全可配置化（2026-11-25）
-- 目标库：wcs-platform（MySQL 5.7+）
-- 说明：仅需在已有库执行一次；全量初始化请用 wcs-platform.sql（已同步）。
-- 幂等：通过 information_schema 探测列，兼容 2026-11-24 还原后可能残留的物理表结构。

SET @schema_name = DATABASE();

-- 1. t_scene_config 新增 enabled_directions
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = @schema_name AND TABLE_NAME = 't_scene_config'
                 AND COLUMN_NAME = 'enabled_directions') = 0,
    'ALTER TABLE `t_scene_config` ADD COLUMN `enabled_directions` TEXT NULL COMMENT ''启用的任务方向编码 JSON数组'' AFTER `move_strategy_chain`',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. t_scene_config 新增 strategy_chains
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = @schema_name AND TABLE_NAME = 't_scene_config'
                 AND COLUMN_NAME = 'strategy_chains') = 0,
    'ALTER TABLE `t_scene_config` ADD COLUMN `strategy_chains` TEXT NULL COMMENT ''方向->策略链 JSON Map'' AFTER `enabled_directions`',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2.1 t_pooled_order 增加 source（外部上游任务重启恢复后不再误判为 WMS）
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = @schema_name AND TABLE_NAME = 't_pooled_order'
                 AND COLUMN_NAME = 'source') = 0,
    'ALTER TABLE `t_pooled_order` ADD COLUMN `source` varchar(16) NOT NULL DEFAULT ''WMS'' COMMENT ''任务来源'' AFTER `task_type`',
    'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. t_direction 表（兼容旧结构：wms_resolvable 保留为 auto_resolvable 的镜像列）
CREATE TABLE IF NOT EXISTS `t_direction` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` varchar(32) NOT NULL COMMENT '方向编码（全大写，如 INBOUND）',
  `display_name` varchar(64) NOT NULL COMMENT '展示名',
  `user_creatable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否允许页面手工建单',
  `api_creatable` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否允许开放接口按方向码建单',
  `auto_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否参与按区域自动判定方向',
  `wms_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：与 auto_resolvable 同步',
  `requires_target_code` tinyint(1) NOT NULL DEFAULT 0 COMMENT '建单是否必须提供 toCode',
  `supports_auto_target` tinyint(1) NOT NULL DEFAULT 0 COMMENT 'toCode 为空时是否自动分配目标位',
  `aisle_source` varchar(8) NOT NULL DEFAULT 'NONE' COMMENT '蓄单池巷道推断来源：FROM/TO/NONE',
  `supports_direct_aisle` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否允许直运巷道优化',
  `resolve_order` int(11) NOT NULL DEFAULT 100 COMMENT '自动判定优先级（小者优先）',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  `description` varchar(255) NULL DEFAULT '' COMMENT '说明',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_code`(`code`)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务方向字典' ROW_FORMAT = Dynamic;

-- 4. 旧结构 t_direction 补列（沿用昨日残留表也能升级）
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='api_creatable')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `api_creatable` tinyint(1) NOT NULL DEFAULT 1 COMMENT ''允许开放接口建单''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='auto_resolvable')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `auto_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT ''参与区域自动判定''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='wms_resolvable')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `wms_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT ''兼容旧字段''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='aisle_source')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `aisle_source` varchar(8) NOT NULL DEFAULT ''NONE'' COMMENT ''蓄单池巷道推断来源''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='supports_direct_aisle')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `supports_direct_aisle` tinyint(1) NOT NULL DEFAULT 0 COMMENT ''允许直运巷道优化''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@schema_name AND TABLE_NAME='t_direction' AND COLUMN_NAME='description')=0,
    'ALTER TABLE `t_direction` ADD COLUMN `description` varchar(255) NULL DEFAULT '''' COMMENT ''说明''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5. 用旧 wms_resolvable 初始化 auto_resolvable（首次升级）
UPDATE `t_direction` SET `auto_resolvable` = `wms_resolvable`
WHERE `auto_resolvable` = 0 AND `wms_resolvable` = 1;

-- 6. 内置方向种子（INSERT IGNORE 保留用户自定义修改）
INSERT IGNORE INTO `t_direction`
(`code`,`display_name`,`user_creatable`,`api_creatable`,`auto_resolvable`,`wms_resolvable`,`requires_target_code`,`supports_auto_target`,`aisle_source`,`supports_direct_aisle`,`resolve_order`,`enabled`,`description`)
VALUES
('INBOUND','入库',1,1,1,1,1,0,'TO',0,10,1,'入库：缓存区→存储位'),
('OUTBOUND','出库',1,1,1,1,0,1,'FROM',1,20,1,'出库：存储位→缓存区/接驳位'),
('REPLENISH','补空架',0,0,0,0,0,0,'NONE',0,30,1,'补空架：WCS 内部任务'),
('MOVE','移库',1,1,1,1,1,0,'TO',0,40,1,'移库：存储位→存储位');

-- 7. 修正内置方向属性（已存在旧行时同步最新语义）
UPDATE `t_direction` SET `user_creatable`=1,`api_creatable`=1,`auto_resolvable`=1,`wms_resolvable`=1,
  `requires_target_code`=1,`supports_auto_target`=0,`aisle_source`='TO',`supports_direct_aisle`=0,`resolve_order`=10,`enabled`=1
WHERE `code`='INBOUND';
UPDATE `t_direction` SET `user_creatable`=1,`api_creatable`=1,`auto_resolvable`=1,`wms_resolvable`=1,
  `requires_target_code`=0,`supports_auto_target`=1,`aisle_source`='FROM',`supports_direct_aisle`=1,`resolve_order`=20,`enabled`=1
WHERE `code`='OUTBOUND';
UPDATE `t_direction` SET `user_creatable`=0,`api_creatable`=0,`auto_resolvable`=0,`wms_resolvable`=0,
  `requires_target_code`=0,`supports_auto_target`=0,`aisle_source`='NONE',`supports_direct_aisle`=0,`resolve_order`=30,`enabled`=1
WHERE `code`='REPLENISH';
UPDATE `t_direction` SET `user_creatable`=1,`api_creatable`=1,`auto_resolvable`=1,`wms_resolvable`=1,
  `requires_target_code`=1,`supports_auto_target`=0,`aisle_source`='TO',`supports_direct_aisle`=0,`resolve_order`=40,`enabled`=1
WHERE `code`='MOVE';

-- 8. 旧场景列回填新 JSON 列（null 元素由应用侧过滤）
UPDATE `t_scene_config`
SET `enabled_directions` = JSON_ARRAY(
      IF(COALESCE(`inbound_enabled`,1)=1,'INBOUND',NULL),
      IF(COALESCE(`outbound_enabled`,1)=1,'OUTBOUND',NULL),
      IF(COALESCE(`replenish_enabled`,1)=1,'REPLENISH',NULL),
      IF(COALESCE(`move_enabled`,1)=1,'MOVE',NULL))
WHERE `enabled_directions` IS NULL OR `enabled_directions` = '';

UPDATE `t_scene_config`
SET `strategy_chains` = JSON_OBJECT(
      'INBOUND', CAST(IF(JSON_VALID(`inbound_strategy_chain`),`inbound_strategy_chain`,'[]') AS JSON),
      'OUTBOUND', CAST(IF(JSON_VALID(`outbound_strategy_chain`),`outbound_strategy_chain`,'[]') AS JSON),
      'REPLENISH', CAST(IF(JSON_VALID(`replenish_strategy_chain`),`replenish_strategy_chain`,'[]') AS JSON),
      'MOVE', CAST(IF(JSON_VALID(`move_strategy_chain`),`move_strategy_chain`,'[]') AS JSON))
WHERE `strategy_chains` IS NULL OR `strategy_chains` = '';
