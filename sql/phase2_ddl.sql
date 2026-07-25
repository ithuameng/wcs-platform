/*
 * Phase 2 扩展 — 已有表新增列 DDL
 *
 * 在 Phase 1 基础上，为设备表增加「分组」字段、为产品表增加「版本」字段。
 *
 * 执行方式：mysql -u root -p wcs-platform < sql/phase2_ddl.sql
 */

-- ============================================================
-- 1. t_plc_device 增加分组字段
-- ============================================================
SET @exist := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_plc_device' AND COLUMN_NAME = 'group_name');
SET @sql := IF(@exist = 0,
    'ALTER TABLE t_plc_device ADD COLUMN group_name VARCHAR(64) DEFAULT NULL COMMENT ''设备分组（如 入库区/出库区/输送线A段）''',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================
-- 2. t_plc_product 增加物模型版本字段
-- ============================================================
SET @exist := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_plc_product' AND COLUMN_NAME = 'version');
SET @sql := IF(@exist = 0,
    'ALTER TABLE t_plc_product ADD COLUMN version INT DEFAULT 1 COMMENT ''物模型版本号，点表变更后自增，用于差量同步追溯''',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
