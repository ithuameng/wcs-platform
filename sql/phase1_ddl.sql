/*
 * Phase 1 扩展 — 新表 DDL
 *
 * 执行前请确保目标库与 wcs-platform 一致：
 *   - 字符集 utf8mb4
 *   - 引擎 InnoDB
 *
 * 执行方式：mysql -u root -p wcs-platform < sql/phase1_ddl.sql
 */

-- ============================================================
-- 1. t_plc_alarm_record — 告警记录表
-- ============================================================
DROP TABLE IF EXISTS `t_plc_alarm_record`;
CREATE TABLE `t_plc_alarm_record` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code`      VARCHAR(64)  DEFAULT NULL              COMMENT '规则编码',
  `device_code`    VARCHAR(64)  DEFAULT NULL              COMMENT '设备编码',
  `var_name`       VARCHAR(128) DEFAULT NULL              COMMENT '变量名',
  `alarm_level`    VARCHAR(20)  DEFAULT 'INFO'            COMMENT '告警级别: CRITICAL/MAJOR/MINOR/INFO',
  `alarm_type`     VARCHAR(20)  DEFAULT 'CUSTOM'          COMMENT '告警类型: OVER_LIMIT/COMM_FAIL/STUCK/CUSTOM',
  `alarm_status`   VARCHAR(20)  DEFAULT 'ACTIVE'          COMMENT '告警状态: ACTIVE/ACK/CLOSED/SHELVED',
  `alarm_message`  VARCHAR(512) DEFAULT NULL              COMMENT '告警消息',
  `snapshot_value` TEXT         DEFAULT NULL              COMMENT '触发瞬间的变量值快照(JSON)',
  `payload`        TEXT         DEFAULT NULL              COMMENT '原始触发载荷(JSON)',
  `ack_by`         VARCHAR(64)  DEFAULT NULL              COMMENT '确认人',
  `ack_time`       DATETIME     DEFAULT NULL              COMMENT '确认时间',
  `ack_remark`     VARCHAR(256) DEFAULT NULL              COMMENT '确认备注',
  `recovered_at`   DATETIME     DEFAULT NULL              COMMENT '恢复时间',
  `create_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  INDEX `idx_device` (`device_code`),
  INDEX `idx_status` (`alarm_status`),
  INDEX `idx_rule_device` (`rule_code`, `device_code`),
  INDEX `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC告警记录表';

-- ============================================================
-- 2. t_audit_log — 操作审计日志表
-- ============================================================
DROP TABLE IF EXISTS `t_audit_log`;
CREATE TABLE `t_audit_log` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `operator`       VARCHAR(64)  DEFAULT 'anonymous'       COMMENT '操作人',
  `operate_type`   VARCHAR(32)  DEFAULT NULL              COMMENT '操作类型: SAVE/DELETE/CONNECT/WRITE_VAR 等',
  `target_type`    VARCHAR(32)  DEFAULT NULL              COMMENT '目标类型: DEVICE/VARIABLE/RULE/PRODUCT',
  `target_key`     VARCHAR(128) DEFAULT NULL              COMMENT '目标标识(设备编码/变量名等)',
  `target_id`      BIGINT       DEFAULT NULL              COMMENT '目标ID',
  `description`    VARCHAR(512) DEFAULT NULL              COMMENT '操作描述',
  `request_params` TEXT         DEFAULT NULL              COMMENT '请求参数(JSON, 最多2000字符)',
  `before_data`    TEXT         DEFAULT NULL              COMMENT '变更前数据(JSON)',
  `after_data`     TEXT         DEFAULT NULL              COMMENT '变更后数据(JSON, 最多1000字符)',
  `client_ip`      VARCHAR(45)  DEFAULT NULL              COMMENT '客户端IP',
  `success`        TINYINT      DEFAULT 1                 COMMENT '是否成功: 0=失败 1=成功',
  `error_message`  VARCHAR(512) DEFAULT NULL              COMMENT '错误信息',
  `duration_ms`    INT          DEFAULT 0                 COMMENT '耗时(毫秒)',
  `create_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  INDEX `idx_operator` (`operator`),
  INDEX `idx_operate_type` (`operate_type`),
  INDEX `idx_target_type` (`target_type`),
  INDEX `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计日志表';

-- ============================================================
-- 3. t_plc_device_stats — 设备运行统计表（心跳与健康）
-- ============================================================
DROP TABLE IF EXISTS `t_plc_device_stats`;
CREATE TABLE `t_plc_device_stats` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code`       VARCHAR(64)  NOT NULL                COMMENT '设备编码',
  `stat_date`         DATE         NOT NULL                COMMENT '统计日期',
  `connect_count`     INT          DEFAULT 0               COMMENT '今日连接次数',
  `disconnect_count`  INT          DEFAULT 0               COMMENT '今日断开次数',
  `read_count`        INT          DEFAULT 0               COMMENT '今日读取次数',
  `read_success`      INT          DEFAULT 0               COMMENT '今日读取成功次数',
  `write_count`       INT          DEFAULT 0               COMMENT '今日写入次数',
  `write_success`     INT          DEFAULT 0               COMMENT '今日写入成功次数',
  `last_online_time`  DATETIME     DEFAULT NULL             COMMENT '最后在线时间',
  `last_offline_time` DATETIME     DEFAULT NULL             COMMENT '最后离线时间',
  `current_status`    VARCHAR(16)  DEFAULT 'OFFLINE'       COMMENT '当前状态: ONLINE/OFFLINE/ERROR',
  `create_time`       DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`       DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE INDEX `uk_device_date` (`device_code`, `stat_date`),
  INDEX `idx_device_code` (`device_code`),
  INDEX `idx_status` (`current_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC设备运行统计表';
