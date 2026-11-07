/*
 Navicat Premium Data Transfer

 Source Server         : localhost
 Source Server Type    : MySQL
 Source Server Version : 50744
 Source Host           : localhost:3306
 Source Schema         : wcs-platform

 Target Server Type    : MySQL
 Target Server Version : 50744
 File Encoding         : 65001

 Date: 07/11/2026 09:12:45
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for sequence
-- ----------------------------
DROP TABLE IF EXISTS `sequence`;
CREATE TABLE `sequence`  (
  `NAME` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `current_value` int(11) NOT NULL,
  `increment` int(11) NOT NULL DEFAULT 1,
  PRIMARY KEY (`NAME`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '生成唯一单号表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of sequence
-- ----------------------------
INSERT INTO `sequence` VALUES ('seq_auto_num', 0, 1);

-- ----------------------------
-- Table structure for t_aisle_dock_config
-- ----------------------------
DROP TABLE IF EXISTS `t_aisle_dock_config`;
CREATE TABLE `t_aisle_dock_config`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `aisle_code` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '巷道编码，如 A01',
  `inbound_enabled` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否启用入库指定接驳位',
  `inbound_dock_codes` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '入库指定接驳位编码列表，逗号分隔，如 DOCK_A01_01,DOCK_A01_02',
  `outbound_enabled` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否启用出库指定接驳位',
  `outbound_dock_codes` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '出库指定接驳位编码列表，逗号分隔',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0),
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0),
  `inbound_dock_codes_by_row` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '入库按排指定接驳位，JSON格式：{\"1\":[\"DOCK_A1_1\"],\"2\":[\"DOCK_A1_3\"]}。不为空时启用排级模式，巷道级入/出字段被忽略',
  `outbound_dock_codes_by_row` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '出库按排指定接驳位，JSON格式。不为空时启用排级模式',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_aisle`(`aisle_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '巷道指定接驳位配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_aisle_dock_config
-- ----------------------------

-- ----------------------------
-- Table structure for t_api_log
-- ----------------------------
DROP TABLE IF EXISTS `t_api_log`;
CREATE TABLE `t_api_log`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `api_path` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '接口路径，如 /api/wms/tasks/inbound',
  `api_desc` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '接口描述，如 \"接收入库任务\"',
  `request_body` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求体JSON',
  `response_body` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '响应体JSON',
  `success` tinyint(1) NULL DEFAULT 0 COMMENT '是否成功：0=失败 1=成功',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '错误信息（失败时填充）',
  `duration_ms` int(11) NULL DEFAULT NULL COMMENT '耗时（毫秒）',
  `create_time` datetime(0) NULL DEFAULT NULL COMMENT '调用时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE,
  INDEX `idx_api_path`(`api_path`) USING BTREE,
  INDEX `idx_success`(`success`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口调用日志（WMS + RCS）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_api_log
-- ----------------------------

-- ----------------------------
-- Table structure for t_location
-- ----------------------------
DROP TABLE IF EXISTS `t_location`;
CREATE TABLE `t_location`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `location_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '库位编码',
  `zone_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域类型: INBOUND_BUFFER/OUTBOUND_BUFFER/OUTBOUND_RACK_BUFFER/DOCK/STORAGE',
  `aisle_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '巷道编号',
  `row_no` tinyint(4) NULL DEFAULT NULL COMMENT '排',
  `column_no` tinyint(4) NULL DEFAULT NULL COMMENT '列',
  `layer_no` tinyint(4) NULL DEFAULT NULL COMMENT '层',
  `state` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FREE' COMMENT '当前状态: FREE/HAS_RACK/HAS_RACK_GOODS/LOCKED',
  `locked_by_task` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '锁定任务编号(NULL=未锁)',
  `locked_at` bigint(20) NULL DEFAULT 0 COMMENT '锁定时间戳(毫秒)',
  `pre_lock_state` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '锁前状态(超时恢复用)',
  `pallet_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '托盘码',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `location_code`(`location_code`) USING BTREE,
  INDEX `idx_zone_type`(`zone_type`) USING BTREE,
  INDEX `idx_aisle_row_layer`(`aisle_code`, `row_no`, `layer_no`) USING BTREE,
  INDEX `idx_state`(`state`) USING BTREE,
  INDEX `idx_locked_by`(`locked_by_task`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 13036 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位表(含巷道/层/侧维度)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_alarm_record
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_alarm_record`;
CREATE TABLE `t_plc_alarm_record`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '规则编码',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '变量名',
  `alarm_level` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'INFO' COMMENT '告警级别: CRITICAL/MAJOR/MINOR/INFO',
  `alarm_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'CUSTOM' COMMENT '告警类型: OVER_LIMIT/COMM_FAIL/STUCK/CUSTOM',
  `alarm_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'ACTIVE' COMMENT '告警状态: ACTIVE/ACK/CLOSED/SHELVED',
  `alarm_message` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '告警消息',
  `snapshot_value` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '触发瞬间的变量值快照(JSON)',
  `payload` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '原始触发载荷(JSON)',
  `ack_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '确认人',
  `ack_time` datetime(0) NULL DEFAULT NULL COMMENT '确认时间',
  `ack_remark` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '确认备注',
  `recovered_at` datetime(0) NULL DEFAULT NULL COMMENT '恢复时间',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_device`(`device_code`) USING BTREE,
  INDEX `idx_status`(`alarm_status`) USING BTREE,
  INDEX `idx_rule_device`(`rule_code`, `device_code`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC告警记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_alarm_record
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_device
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_device`;
CREATE TABLE `t_plc_device`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码(唯一, 业务侧引用)',
  `device_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备名称',
  `ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC IP 地址',
  `port` int(11) NULL DEFAULT 102 COMMENT '端口, 默认 102',
  `rack` int(11) NULL DEFAULT 0 COMMENT '机架号 rack',
  `slot` int(11) NULL DEFAULT 1 COMMENT '槽号 slot',
  `plc_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC型号: S7-1200/S7-1500/S7-300/S7-400/S7-200/S7-200_SMART (产品化后仅S7协议有效)',
  `connect_timeout` int(11) NULL DEFAULT 3000 COMMENT '连接超时(ms)',
  `receive_timeout` int(11) NULL DEFAULT 3000 COMMENT '接收超时(ms)',
  `enabled` tinyint(4) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `protocol` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'S7' COMMENT '协议: S7/MODBUS_TCP',
  `modbus_unit_id` int(11) NULL DEFAULT 1 COMMENT 'Modbus从站地址(unitId), 仅 protocol=MODBUS_TCP 时生效',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '关联产品编码(t_plc_product.product_code)',
  `group_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备分组（如 入库区/出库区/输送线A段）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_code`(`device_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device
-- ----------------------------
INSERT INTO `t_plc_device` VALUES (1, 'SIM-PLC-01', '仿真PLC-信号源', '127.0.0.1', 19000, 0, 1, 'S1200', 3000, 3000, 1, 'S0-S4 验证用虚拟设备（VirtualDeviceBootstrapper 自动起仿真服务器）', '2026-11-07 08:31:56', '2026-11-07 08:31:56', 'S7', 1, NULL, NULL);

-- ----------------------------
-- Table structure for t_plc_device_stats
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_device_stats`;
CREATE TABLE `t_plc_device_stats`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `stat_date` date NOT NULL COMMENT '统计日期',
  `connect_count` int(11) NULL DEFAULT 0 COMMENT '今日连接次数',
  `disconnect_count` int(11) NULL DEFAULT 0 COMMENT '今日断开次数',
  `read_count` int(11) NULL DEFAULT 0 COMMENT '今日读取次数',
  `read_success` int(11) NULL DEFAULT 0 COMMENT '今日读取成功次数',
  `write_count` int(11) NULL DEFAULT 0 COMMENT '今日写入次数',
  `write_success` int(11) NULL DEFAULT 0 COMMENT '今日写入成功次数',
  `last_online_time` datetime(0) NULL DEFAULT NULL COMMENT '最后在线时间',
  `last_offline_time` datetime(0) NULL DEFAULT NULL COMMENT '最后离线时间',
  `current_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'OFFLINE' COMMENT '当前状态: ONLINE/OFFLINE/ERROR',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_date`(`device_code`, `stat_date`) USING BTREE,
  INDEX `idx_device_code`(`device_code`) USING BTREE,
  INDEX `idx_status`(`current_status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备运行统计表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device_stats
-- ----------------------------
INSERT INTO `t_plc_device_stats` VALUES (1, 'SIM-PLC-01', '2026-11-07', 0, 0, 2556, 2556, 2, 2, NULL, NULL, 'ONLINE', '2026-11-07 08:42:51', '2026-11-07 08:42:51');

-- ----------------------------
-- Table structure for t_plc_product
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_product`;
CREATE TABLE `t_plc_product`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '产品编码(唯一)',
  `product_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '产品名称',
  `protocol` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '协议: S7 / MODBUS_TCP',
  `plc_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'S7-1200' COMMENT 'PLC型号(仅S7有效): S7-1200/S7-1500/S7-300/S7-400/S7-200',
  `default_ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '默认设备IP',
  `default_port` int(11) NULL DEFAULT 102 COMMENT '默认端口',
  `default_rack` int(11) NULL DEFAULT 0 COMMENT '默认机架号',
  `default_slot` int(11) NULL DEFAULT 1 COMMENT '默认槽号',
  `default_unit_id` int(11) NULL DEFAULT 1 COMMENT '默认Modbus从站地址(unitId)',
  `default_poll_interval` int(11) NULL DEFAULT 1000 COMMENT '默认轮询间隔(ms)',
  `enabled` tinyint(4) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `version` int(11) NULL DEFAULT 1 COMMENT '物模型版本号，点表变更后自增，用于差量同步追溯',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_product_code`(`product_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品模板表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_product_variable
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_product_variable`;
CREATE TABLE `t_plc_product_variable`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '关联产品编码(t_plc_product.product_code)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名(业务侧引用, 如 agvArrived)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC地址, 如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `rw_direction` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'READ' COMMENT '读写方向: READ/WRITE/READ_WRITE',
  `poll_enable` tinyint(4) NULL DEFAULT 0 COMMENT '是否轮询(1轮询 0不轮询)',
  `poll_interval` int(11) NULL DEFAULT 1000 COMMENT '轮询间隔(ms), 仅在 poll_enable=1 时生效',
  `str_length` int(11) NULL DEFAULT 0 COMMENT 'STRING 类型读取长度(0=按S7字符串协议自动解析)',
  `write_verify` tinyint(4) NULL DEFAULT 0 COMMENT '写后回读校验(1开启: 写入后读回比对, 不一致判失败)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_product_var`(`product_code`, `var_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品物模型点表(设备从这里继承)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product_variable
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_rule
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule`;
CREATE TABLE `t_plc_rule`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '规则编码(唯一, 业务侧引用)',
  `rule_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '规则名称',
  `enabled` tinyint(4) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `trigger_mode` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'EDGE' COMMENT '触发方式: EDGE(跳变触发一次)/LEVEL(持续满足按间隔重发)',
  `debounce_ms` int(11) NULL DEFAULT 0 COMMENT '防抖/最小触发间隔(ms), 仅 LEVEL 模式生效',
  `logic_expr` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '逻辑表达式(引用条件alias, 支持 AND/OR/NOT/括号), 为空=全部AND',
  `hold_ms` int(11) NULL DEFAULT 0 COMMENT '持续满足毫秒数(0=立即触发)',
  `cooldown_ms` int(11) NULL DEFAULT 0 COMMENT '触发后冷却毫秒(0=无)',
  `error_policy` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'FAIL' COMMENT '读失败策略: FAIL(视为不满足)/SKIP(本拍跳过, 保留状态)',
  `action_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'EVENT' COMMENT '动作类型: WEBHOOK/EVENT, 可逗号分隔多动作(如 EVENT,WEBHOOK)',
  `action_config` varchar(2048) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作配置(JSON), 如 {\"url\":\"http://...\",\"method\":\"POST\"}',
  `payload_template` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作载荷模板(JSON), 用 ${别名} 引用捕获到的PLC值',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_rule_code`(`rule_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则头' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_rule_action_log
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_action_log`;
CREATE TABLE `t_plc_rule_action_log`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `history_id` bigint(20) NULL DEFAULT NULL COMMENT '关联触发历史ID',
  `rule_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '规则编码',
  `action_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '动作类型',
  `success` tinyint(1) NULL DEFAULT 0 COMMENT '是否成功',
  `duration_ms` bigint(20) NULL DEFAULT 0 COMMENT '执行耗时(ms)',
  `error_message` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '错误信息',
  `action_summary` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作参数摘要',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_code`(`rule_code`) USING BTREE,
  INDEX `idx_history_id`(`history_id`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '规则动作执行日志' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_action_log
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_rule_condition
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_condition`;
CREATE TABLE `t_plc_rule_condition`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_id` bigint(20) NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '点表变量名(填了则从点表取地址+类型)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定)',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'BOOL' COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `operator` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '运算符: EQ/NE/GT/GE/LT/LE/TRUE/FALSE/BETWEEN',
  `expected_value` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '期望值(按类型解析); BETWEEN 用 \"min,max\"',
  `alias` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '该条件值的输出名, 用于 ${别名} 替换',
  `bit_index` int(11) NULL DEFAULT NULL COMMENT '位提取(整型有效): 取该bit作为BOOL(0/1)再比较',
  `seq` int(11) NULL DEFAULT 0 COMMENT '排序',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_id`(`rule_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则-条件行' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_condition
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_rule_fire_history
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_fire_history`;
CREATE TABLE `t_plc_rule_fire_history`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '规则编码',
  `rule_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '规则名称',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备编码',
  `satisfied` tinyint(1) NULL DEFAULT 0 COMMENT '逻辑是否满足',
  `triggered` tinyint(1) NULL DEFAULT 0 COMMENT '是否实际触发动作',
  `captured` json NULL COMMENT '捕获值快照',
  `detail` json NULL COMMENT '条件明细快照',
  `action_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作类型',
  `payload` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '载荷',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_code`(`rule_code`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '规则触发历史记录' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_fire_history
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_rule_write
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_write`;
CREATE TABLE `t_plc_rule_write`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_id` bigint(20) NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '目标设备编码(写回哪台PLC)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '点表变量名(填了则地址/类型取自点表)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定; Modbus用 0x/1x/3x/4x+偏移, 如 4x100)',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '写入数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `write_value` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '写入值模板(支持 ${别名} 引用捕获值, 如 1 / ${agvId} / true)',
  `seq` int(11) NULL DEFAULT 1 COMMENT '执行顺序',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_id`(`rule_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC规则写回动作表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_write
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_variable
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable`;
CREATE TABLE `t_plc_variable`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '关联设备编码(t_plc_device.device_code)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名(业务侧引用, 如 agvArrived)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC地址, 如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `rw_direction` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'READ' COMMENT '读写方向: READ/WRITE/READ_WRITE',
  `poll_enable` tinyint(4) NULL DEFAULT 0 COMMENT '是否轮询(1轮询 0不轮询)',
  `poll_interval` int(11) NULL DEFAULT 1000 COMMENT '轮询间隔(ms), 仅在 poll_enable=1 时生效',
  `str_length` int(11) NULL DEFAULT 0 COMMENT 'STRING 类型读取长度(0=按S7字符串协议自动解析)',
  `write_verify` tinyint(4) NULL DEFAULT 0 COMMENT '写后回读校验(1开启: 写入后读回比对, 不一致判失败)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `scale` double NULL DEFAULT NULL COMMENT '工程量换算斜率: 读出值=原始值*scale+offset',
  `offset` double NULL DEFAULT NULL COMMENT '工程量换算偏移: 读出值=原始值*scale+offset',
  `byte_order` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '字节序(仅Modbus跨寄存器): ABCD默认/CDAB字交换/BADC字节交换/DCBA反转',
  `deadband` double NULL DEFAULT NULL COMMENT '模拟量死区: |当前-上次上报|<死区时不发布事件不落历史',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_var`(`device_code`, `var_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量点表配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable
-- ----------------------------
INSERT INTO `t_plc_variable` VALUES (1, 'SIM-PLC-01', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ_WRITE', 1, 500, 0, 0, 'S3 信号等待验证源（方波自动翻转）', '2026-11-07 08:31:56', '2026-11-07 08:31:56', NULL, NULL, NULL, NULL);
INSERT INTO `t_plc_variable` VALUES (2, 'SIM-PLC-01', 'ready', 'DB1.DBX0.1', 'BOOL', 'READ', 1, 500, 0, 0, '常 true 就绪信号', '2026-11-07 08:31:56', '2026-11-07 08:31:56', NULL, NULL, NULL, NULL);

-- ----------------------------
-- Table structure for t_plc_variable_record
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record`;
CREATE TABLE `t_plc_variable_record`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL,
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_variable_record_202610
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record_202610`;
CREATE TABLE `t_plc_variable_record_202610`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL,
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record_202610
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_variable_record_202611
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record_202611`;
CREATE TABLE `t_plc_variable_record_202611`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL,
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 15 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record_202611
-- ----------------------------
INSERT INTO `t_plc_variable_record_202611` VALUES (1, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 08:42:51');
INSERT INTO `t_plc_variable_record_202611` VALUES (2, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 08:42:51');
INSERT INTO `t_plc_variable_record_202611` VALUES (3, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 08:50:33');
INSERT INTO `t_plc_variable_record_202611` VALUES (4, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-07 08:50:33');
INSERT INTO `t_plc_variable_record_202611` VALUES (5, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 08:58:07');
INSERT INTO `t_plc_variable_record_202611` VALUES (6, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 08:58:07');
INSERT INTO `t_plc_variable_record_202611` VALUES (7, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 08:59:59');
INSERT INTO `t_plc_variable_record_202611` VALUES (8, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-07 08:59:59');
INSERT INTO `t_plc_variable_record_202611` VALUES (9, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 09:01:50');
INSERT INTO `t_plc_variable_record_202611` VALUES (10, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-07 09:01:51');
INSERT INTO `t_plc_variable_record_202611` VALUES (11, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 09:02:38');
INSERT INTO `t_plc_variable_record_202611` VALUES (12, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-07 09:02:38');
INSERT INTO `t_plc_variable_record_202611` VALUES (13, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 09:04:10');
INSERT INTO `t_plc_variable_record_202611` VALUES (14, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 09:04:10');

-- ----------------------------
-- Table structure for t_pooled_order
-- ----------------------------
DROP TABLE IF EXISTS `t_pooled_order`;
CREATE TABLE `t_pooled_order`  (
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务单号，主键',
  `task_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务类型：INBOUND / OUTBOUND',
  `from_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '源位置编码',
  `to_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标位置编码',
  `storage_aisle_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属通道（巷道）',
  `priority` int(11) NOT NULL DEFAULT 99 COMMENT '优先级',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'POOLING' COMMENT '状态：POOLING / ORCHESTRATING / ORCHESTRATED / FAILED / CANCELLED',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '入池时间',
  `max_height` int(11) NULL DEFAULT NULL COMMENT '入库最大堆高（仅入库单保存，单位按 WMS 约定）',
  PRIMARY KEY (`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE,
  INDEX `idx_aisle`(`storage_aisle_code`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '蓄单池订单（重启恢复用）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_pooled_order
-- ----------------------------

-- ----------------------------
-- Table structure for t_scene_config
-- ----------------------------
DROP TABLE IF EXISTS `t_scene_config`;
CREATE TABLE `t_scene_config`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `scene_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '场景编码，如 STANDARD / GLOBAL_DIRECT / LATENT_ONLY',
  `scene_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '场景名称（前端显示）',
  `description` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '场景描述',
  `active` tinyint(1) NULL DEFAULT 0 COMMENT '是否为当前激活场景（同一时间只有一个）',
  `latent_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用潜伏AGV',
  `carry_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用搬运AGV',
  `inbound_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否允许入库任务',
  `outbound_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否允许出库任务',
  `move_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否允许移库任务',
  `replenish_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否允许补空架任务',
  `inbound_strategy_chain` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '[]' COMMENT '入库策略链 JSON数组',
  `outbound_strategy_chain` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '[]' COMMENT '出库策略链 JSON数组',
  `replenish_strategy_chain` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '[]' COMMENT '补空架策略链 JSON数组',
  `move_strategy_chain` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '[]' COMMENT '移库策略链 JSON数组',
  `direct_aisles` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '直运巷道配置，如 (A04),(A03,1)',
  `global_direct` tinyint(1) NULL DEFAULT 0 COMMENT '是否全域直运（所有巷道均为直运）',
  `dock_strategy` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'NORMAL' COMMENT '接驳位策略: NORMAL/SKIP/NO_DOCK',
  `no_rack_mode` tinyint(1) NULL DEFAULT 0 COMMENT '是否无移动空架（固定支架模式），绑定托盘时无需先绑定空架',
  `replenish_auto_start` tinyint(1) NULL DEFAULT 0 COMMENT '启动时自动补空架',
  `replenish_threshold` int(11) NULL DEFAULT 3 COMMENT '补空架阈值',
  `replenish_interval_sec` int(11) NULL DEFAULT 30 COMMENT '补空架检测间隔(秒)',
  `order_pool_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用蓄单池',
  `accumulation_seconds` int(11) NULL DEFAULT 300 COMMENT '蓄单倒计时(秒)',
  `max_active_channels` int(11) NULL DEFAULT 1 COMMENT '最大活跃通道数',
  `max_wait_minutes` int(11) NULL DEFAULT 30 COMMENT '单巷道最大等待时间(分钟)，超时强制切换',
  `retry_interval_ms` bigint(20) NULL DEFAULT 3000 COMMENT '编排失败重试间隔(毫秒)',
  `timeout_check_interval_ms` bigint(20) NULL DEFAULT 30000 COMMENT '超时检查间隔(毫秒)',
  `aisle_priority_enabled` tinyint(1) NULL DEFAULT 0 COMMENT '是否启用巷道优先调度',
  `aisle_priority_max_wait_ms` bigint(20) NULL DEFAULT 600000 COMMENT '防饥饿最大等待时间(ms)',
  `hot_aisle_enabled` tinyint(1) NULL DEFAULT 0 COMMENT '是否启用热力巷道优先调度',
  `high_priority_aisles` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '热力巷道白名单，如 A01,A02,A03',
  `hot_aisle_boost_factor` int(11) NULL DEFAULT 2 COMMENT '热力巷道排单优先级倍率，默认2',
  `task_flow_rules` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '任务流向规则 JSON，定义各任务类型的源位/目标位区域映射',
  `inbound_task_labels` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '{}' COMMENT '入库任务标签映射 JSON，如 {\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}',
  `order_pool_mode` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'SINGLE_AISLE' COMMENT '蓄单池模式: SINGLE_AISLE(单巷道)/GLOBAL(全局，入池即编排)',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_scene_code`(`scene_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 144 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '仓库场景配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_scene_config
-- ----------------------------

-- ----------------------------
-- Table structure for t_task_plan
-- ----------------------------
DROP TABLE IF EXISTS `t_task_plan`;
CREATE TABLE `t_task_plan`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务单号，唯一',
  `task_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务类型：INBOUND/OUTBOUND/CROSS_AREA_REPLENISH',
  `current_step_index` int(11) NOT NULL DEFAULT -1 COMMENT '当前步骤指针（0-based，-1=未开始）',
  `total_steps` int(11) NOT NULL DEFAULT 0 COMMENT '总步骤数',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'CREATED' COMMENT '整体状态：CREATED/EXECUTING/DONE/FAILED',
  `from_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '原始订单源位编码（编排前暂存）',
  `to_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '原始订单目标位编码（编排前暂存）',
  `source` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '任务来源：WMS/SYSTEM/MANUAL',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_task_no`(`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE,
  INDEX `idx_source`(`source`) USING BTREE,
  INDEX `idx_task_type_status`(`task_type`, `status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 11 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务计划表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_plan
-- ----------------------------
INSERT INTO `t_task_plan` VALUES (10, 'SYS-5AECBF48', '搬运+信号等待', 2, 2, 'DONE', 'B03-01-27-01', 'B03-01-28-01', 'SYSTEM', '2026-11-07 09:04:24', '2026-11-07 09:04:26');

-- ----------------------------
-- Table structure for t_task_step
-- ----------------------------
DROP TABLE IF EXISTS `t_task_step`;
CREATE TABLE `t_task_step`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `step_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '步骤唯一ID，如 STEP_xxx',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属任务单号',
  `step_no` int(11) NOT NULL COMMENT '步骤序号，从1开始',
  `step_kind` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'VEHICLE_MOVE' COMMENT '步骤种类：VEHICLE_MOVE/...',
  `step_config` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '步骤专属参数(JSON，按步骤种类解释)',
  `step_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '车辆品类：LATENT/CARRY/...（非车辆步骤为空）',
  `from_position` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '源位置编码',
  `to_position` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '目标位置编码',
  `expect_from_state` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '期望源位状态（null=不校验/存储区）',
  `expect_to_state` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '期望目标位状态（null=不校验/存储区）',
  `after_from_state` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '完成后源位状态',
  `after_to_state` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '完成后目标位状态',
  `agv_command_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '下发的AGV命令ID',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT '步骤状态：PENDING/EXECUTING/DONE/FAILED',
  `fail_reason` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '失败原因',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `request_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求参数（JSON，编排阶段填写）',
  `response_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '返回参数（JSON，AGV回调时填写）',
  `agv_status` tinyint(4) NULL DEFAULT NULL COMMENT '当前AGV状态：0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常',
  `pallet_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '托盘码',
  `pickup_completed` tinyint(4) NULL DEFAULT 0 COMMENT '取货是否完成：0=未完成 1=已完成',
  `storage_aisle_code` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '仓储位巷道',
  `assigned_agv_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '指派AGV编号',
  `max_height` int(11) NULL DEFAULT NULL COMMENT '入库最大堆高（仅最后一步保存，单位按 WMS 约定）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_step_id`(`step_id`) USING BTREE,
  INDEX `idx_task_no`(`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 18 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_step
-- ----------------------------
INSERT INTO `t_task_step` VALUES (16, 'STEP_2118872158322167808', 'SYS-5AECBF48', 1, 'VEHICLE_MOVE', NULL, 'LATENT', 'B03-01-27-01', 'B03-01-28-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118872158322167808', 'DONE', NULL, '2026-11-07 09:04:24', '2026-11-07 09:04:26', '{\"batchNumber\":\"STEP_2118872158322167808\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-27-01\",\"targetCode\":\"B03-01-28-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` VALUES (17, 'STEP_2118872158414442496', 'SYS-5AECBF48', 2, 'SIGNAL_WAIT', '{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"true\",\"mode\":\"LEVEL\",\"timeout\":\"PT2M\",\"onTimeout\":\"SUSPEND\"}', NULL, 'B03-01-28-01', 'B03-01-28-01', NULL, NULL, NULL, NULL, NULL, 'DONE', NULL, '2026-11-07 09:04:24', '2026-11-07 09:04:26', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);

-- ----------------------------
-- Table structure for t_wms_callback_retry
-- ----------------------------
DROP TABLE IF EXISTS `t_wms_callback_retry`;
CREATE TABLE `t_wms_callback_retry`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务编号',
  `task_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务状态: CREATED/EXECUTING/DONE/FAILED/CANCELLED',
  `payload_json` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '回调请求体JSON（含taskNo/status与附加业务字段）',
  `url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '回调目标URL（为空则用全局配置，支持多端点可靠回调）',
  `retry_count` int(11) NOT NULL DEFAULT 0 COMMENT '已重试次数',
  `max_retries` int(11) NOT NULL DEFAULT 5 COMMENT '最大重试次数',
  `last_error` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '最近一次失败的错误信息',
  `retry_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT '重试状态: SENDING=发送中(占位), PENDING=待重试, SUCCESS=成功, ABANDONED=已放弃',
  `next_retry_time` datetime(0) NOT NULL COMMENT '下次重试时间',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_taskno_status`(`task_no`, `task_status`) USING BTREE,
  INDEX `idx_retry_status_next`(`retry_status`, `next_retry_time`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'WMS回调记录表(唯一键uk_taskno_status保证每个任务每状态只回调一次)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_wms_callback_retry
-- ----------------------------

-- ----------------------------
-- Table structure for t_zone_type
-- ----------------------------
DROP TABLE IF EXISTS `t_zone_type`;
CREATE TABLE `t_zone_type`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `zone_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域编码，如 INBOUND_BUFFER / LINE_SIDE_BUFFER',
  `zone_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域显示名称',
  `zone_category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域大类: BUFFER(缓存区) / DOCK(接驳位) / STORAGE(存储区)',
  `allowed_states` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED' COMMENT '允许的状态列表(逗号分隔)',
  `sort_order` int(11) NULL DEFAULT 0 COMMENT '排序权重',
  `enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0),
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0),
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_zone_code`(`zone_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位区域类型配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_zone_type
-- ----------------------------
INSERT INTO `t_zone_type` VALUES (1, 'INBOUND_BUFFER', '入库缓存区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 1, 1, '2026-06-21 13:23:49', '2026-06-21 13:23:49');
INSERT INTO `t_zone_type` VALUES (2, 'OUTBOUND_BUFFER', '出库缓存区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 2, 1, '2026-06-21 13:23:49', '2026-06-21 13:23:49');
INSERT INTO `t_zone_type` VALUES (3, 'DOCK', '接驳位', 'DOCK', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 4, 1, '2026-06-21 13:23:49', '2026-07-05 12:32:40');
INSERT INTO `t_zone_type` VALUES (4, 'STORAGE', '存储区', 'STORAGE', 'FREE,HAS_RACK_GOODS,LOCKED', 5, 1, '2026-06-21 13:23:49', '2026-07-05 12:32:40');
INSERT INTO `t_zone_type` VALUES (5, 'OUTBOUND_RACK_BUFFER', '出库空架缓存区', 'BUFFER', 'HAS_RACK,HAS_RACK_GOODS,LOCKED', 3, 1, '2026-07-05 12:32:40', '2026-07-05 12:32:40');

-- ----------------------------
-- Function structure for currval
-- ----------------------------
DROP FUNCTION IF EXISTS `currval`;
delimiter ;;
CREATE FUNCTION `currval`(seq_name VARCHAR ( 50 ))
 RETURNS int(11)
  DETERMINISTIC
BEGIN
	DECLARE
		
	VALUE
		INTEGER;
	
	SET 
	VALUE
		= 0;
	SELECT
		current_value INTO 
	VALUE
		
	FROM
		sequence 
	WHERE
		NAME = seq_name;
	RETURN 
	VALUE;
END
;;
delimiter ;

-- ----------------------------
-- Procedure structure for generate_storage_locations
-- ----------------------------
DROP PROCEDURE IF EXISTS `generate_storage_locations`;
delimiter ;;
CREATE PROCEDURE `generate_storage_locations`()
BEGIN
    -- ========== STORAGE 区域配置参数 ==========
    DECLARE v_aisle_min INT DEFAULT 5;     -- 起始巷道
    DECLARE v_aisle_max INT DEFAULT 6;     -- 结束巷道（共5个巷道）
    DECLARE v_row_min INT DEFAULT 1;       -- 起始排
    DECLARE v_row_max INT DEFAULT 2;       -- 结束排（每巷道8排）
    DECLARE v_col_min INT DEFAULT 1;       -- 起始列
    DECLARE v_col_max INT DEFAULT 15;      -- 结束列（每排12列）
    DECLARE v_layer_min INT DEFAULT 1;     -- 起始层
    DECLARE v_layer_max INT DEFAULT 4;     -- 结束层（每列4层）
    -- =========================================
    
    DECLARE v_aisle INT DEFAULT v_aisle_min;
    DECLARE v_row INT DEFAULT v_row_min;
    DECLARE v_col INT DEFAULT v_col_min;
    DECLARE v_layer INT DEFAULT v_layer_min;
    DECLARE v_count INT DEFAULT 0;
    
    -- 外层循环：巷道
    WHILE v_aisle <= v_aisle_max DO
        SET v_row = v_row_min;
        
        -- 第2层循环：排
        WHILE v_row <= v_row_max DO
            SET v_col = v_col_min;
            
            -- 第3层循环：列
            WHILE v_col <= v_col_max DO
                SET v_layer = v_layer_min;
                
                -- 第4层循环：层
                WHILE v_layer <= v_layer_max DO
                    INSERT INTO t_location (
                        location_code,
                        zone_type,
                        aisle_code,
                        row_no,
                        column_no,
                        layer_no,
                        state,
                        locked_by_task,
                        locked_at,
                        pre_lock_state,
                        create_time,
                        update_time
                    ) VALUES (
                        CONCAT('ST-', LPAD(v_aisle, 2, '0'), '-', LPAD(v_row, 2, '0'), '-', LPAD(v_col, 2, '0'), '-', v_layer),
                        'STORAGE',
                        CONCAT('A', LPAD(v_aisle, 2, '0')),
                        v_row,
                        v_col,
                        v_layer,
                        'FREE',
                        NULL,
                        0,
                        NULL,
                        NOW(),
                        NOW()
                    );
                    SET v_count = v_count + 1;
                    SET v_layer = v_layer + 1;
                END WHILE;
                SET v_col = v_col + 1;
            END WHILE;
            SET v_row = v_row + 1;
        END WHILE;
        SET v_aisle = v_aisle + 1;
    END WHILE;
    
    -- 输出生成结果
    SELECT CONCAT('成功生成 ', v_count, ' 条 STORAGE 区域库位数据') AS message;
    SELECT CONCAT('配置参数：', v_aisle_max - v_aisle_min + 1, ' 巷道 × ', 
                  v_row_max - v_row_min + 1, ' 排 × ', 
                  v_col_max - v_col_min + 1, ' 列 × ', 
                  v_layer_max - v_layer_min + 1, ' 层 = ', v_count, ' 条') AS detail;
    
END
;;
delimiter ;

-- ----------------------------
-- Function structure for nextval
-- ----------------------------
DROP FUNCTION IF EXISTS `nextval`;
delimiter ;;
CREATE FUNCTION `nextval`(seq_name VARCHAR ( 50 ))
 RETURNS int(11)
  DETERMINISTIC
BEGIN
	UPDATE sequence 
	SET current_value = current_value + increment 
	WHERE
		NAME = seq_name;
	RETURN currval ( seq_name );

END
;;
delimiter ;

SET FOREIGN_KEY_CHECKS = 1;
