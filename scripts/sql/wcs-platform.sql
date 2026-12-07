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

 Date: 27/11/2026 08:44:23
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
-- Table structure for t_agv_fleet
-- ----------------------------
DROP TABLE IF EXISTS `t_agv_fleet`;
CREATE TABLE `t_agv_fleet`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `agv_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'AGV 唯一编号，如 LATENT-01',
  `vehicle_class` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '车辆品类（大写），如 LATENT / CARRY / CTU',
  `agv_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '显示名称',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用：1启用 0停用',
  `sort_no` int(11) NOT NULL DEFAULT 0 COMMENT '同品类内排序',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_agv_id`(`agv_id`) USING BTREE,
  INDEX `idx_vehicle_class`(`vehicle_class`, `sort_no`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'AGV 车队配置（按品类维护 AGV 清单）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_agv_fleet
-- ----------------------------
INSERT INTO `t_agv_fleet` VALUES (1, '60002', 'LATENT', '潜伏AGV-01', 1, 1, NULL, '2026-11-26 15:34:14', '2026-11-26 15:37:53', NULL, NULL);
INSERT INTO `t_agv_fleet` VALUES (2, '80001', 'CARRY', '搬运AGV-01', 1, 1, NULL, '2026-11-26 15:34:14', '2026-11-26 15:37:53', NULL, NULL);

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口调用日志（WMS + RCS）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_api_log
-- ----------------------------
INSERT INTO `t_api_log` VALUES (1, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"EXT-TEST-01\"}', '{\"error\":\"绑定失败: 仓位 EXT-TEST-01 不存在或状态不是 FREE\"}', 0, '绑定失败: 仓位 EXT-TEST-01 不存在或状态不是 FREE', 6, '2026-11-26 13:48:37');
INSERT INTO `t_api_log` VALUES (2, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B01-02-03-01\"}', '{\"error\":\"绑定失败: 仓位 B01-02-03-01 不存在或状态不是 FREE\"}', 0, '绑定失败: 仓位 B01-02-03-01 不存在或状态不是 FREE', 1, '2026-11-26 13:48:57');
INSERT INTO `t_api_log` VALUES (3, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"EXT-TEST-01\",\"palletCode\":\"TEST-PALLET-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"EXT-TEST-01\",\"palletCode\":\"TEST-PALLET-01\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 10, '2026-11-26 13:49:14');
INSERT INTO `t_api_log` VALUES (4, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"positionCode\":\"EXT-TEST-01\",\"palletCode\":\"TEST-PALLET-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"EXT-TEST-01\",\"currentState\":\"FREE\"}', 1, NULL, 8, '2026-11-26 13:49:22');
INSERT INTO `t_api_log` VALUES (5, 'localhost:18888/external/order/cancel?token=z001', 'RCS取消任务', '{\"batchNumber\":\"STEP_2125835518766878720\"}', NULL, 0, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18888 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 182, '2026-11-26 14:15:20');
INSERT INTO `t_api_log` VALUES (6, 'localhost:18888/external/order/add?token=z001', 'RCS任务下发', '{\"batchNumber\":\"STEP_2125835828944048128\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-14-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', NULL, 0, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18888 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 4, '2026-11-26 14:15:32');
INSERT INTO `t_api_log` VALUES (7, 'localhost:18888/external/order/add?token=z001', 'RCS任务下发', '{\"batchNumber\":\"STEP_2125864578490437632\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B01-02-24-01\",\"robotTags\":\"1\"}', NULL, 0, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18888 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 283, '2026-11-26 16:09:47');

-- ----------------------------
-- Table structure for t_audit_log
-- ----------------------------
DROP TABLE IF EXISTS `t_audit_log`;
CREATE TABLE `t_audit_log`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作人（登录名）',
  `module` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '业务模块（如 库位管理/规则引擎）',
  `action` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作类型：CREATE/UPDATE/DELETE/EXEC',
  `method` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'HTTP 方法',
  `path` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '请求路径',
  `params` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求参数 JSON（截断至 4000）',
  `result` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '结果摘要',
  `success` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否成功：0=失败 1=成功',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '失败原因',
  `ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '客户端 IP',
  `duration_ms` int(11) NULL DEFAULT NULL COMMENT '耗时（毫秒）',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '操作时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE,
  INDEX `idx_username`(`username`) USING BTREE,
  INDEX `idx_module`(`module`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 303 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '操作审计日志（人工写操作留痕）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_audit_log
-- ----------------------------
INSERT INTO `t_audit_log` VALUES (1, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"success\":false,\"message\":\"用户名或密码错误\"}', 0, '用户名或密码错误', '0:0:0:0:0:0:0:1', 16, '2026-11-25 08:45:55');
INSERT INTO `t_audit_log` VALUES (2, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTU3NDc2MywidXNlcm5hbWUiOiJhZG1pbiJ9.cOsbAOui_pe4jBV41VLN8CvVfLQY9BfZr-HMJFoLjOc\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 70, '2026-11-25 08:46:03');
INSERT INTO `t_audit_log` VALUES (3, 'admin', '注册码管理', 'CREATE', 'POST', '/api/auth/register-codes', '[{\"ttlMinutes\":1440}]', '{\"data\":{\"code\":\"QGFWXWW8\",\"status\":\"UNUSED\",\"expireAt\":1795653967120,\"createBy\":\"admin\",\"createTime\":1795567567120},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-25 08:46:07');
INSERT INTO `t_audit_log` VALUES (4, 'admin', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 08:46:10');
INSERT INTO `t_audit_log` VALUES (5, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/register', '[{\"username\":\"xucong\",\"displayName\":\"徐聪\",\"password\":\"******\",\"registerCode\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU3NDc4MSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.7fSgRrpylJ_YKoIpy0eLJJl0x3QLdMO6QcvYJZwNBqg\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 81, '2026-11-25 08:46:22');
INSERT INTO `t_audit_log` VALUES (6, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/device/save', '[{\"deviceCode\":\"SIM-PLC-01\",\"deviceName\":\"仿真PLC-信号源\",\"ip\":\"127.0.0.1\",\"port\":19000,\"rack\":0,\"slot\":1,\"plcType\":\"S7-1200\",\"protocol\":\"S7\",\"modbusUnitId\":1,\"connectTimeout\":3000,\"receiveTimeout\":3000,\"productCode\":\"\",\"enabled\":true,\"remark\":\"S0-S4 验证用虚拟设备（VirtualDeviceBootstrapper 自动起仿真服务器）\"}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"deviceName\":\"仿真PLC-信号源\",\"productCode\":\"\",\"ip\":\"127.0.0.1\",\"port\":19000,\"rack\":0,\"slot\":1,\"plcType\":\"S7-1200\",\"protocol\":\"S7\",\"modbusUnitId\":1,\"connectTimeout\":3000,\"receiveTimeout\":3000,\"enabled\":true,\"connected\":true,\"remark\":\"S0-S4 验证用虚拟设备（VirtualDeviceBootstrapper 自动起仿真服务器）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 9, '2026-11-25 08:46:33');
INSERT INTO `t_audit_log` VALUES (7, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[1,false]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 13, '2026-11-25 08:54:31');
INSERT INTO `t_audit_log` VALUES (8, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[1,true]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 08:54:31');
INSERT INTO `t_audit_log` VALUES (9, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[1,false]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 08:54:33');
INSERT INTO `t_audit_log` VALUES (10, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[3,false]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 08:54:34');
INSERT INTO `t_audit_log` VALUES (11, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[4,false]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-25 08:54:35');
INSERT INTO `t_audit_log` VALUES (12, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[3,true]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 08:54:35');
INSERT INTO `t_audit_log` VALUES (13, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[1,true]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-25 08:54:42');
INSERT INTO `t_audit_log` VALUES (14, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/toggle/{id}', '[4,true]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 08:54:43');
INSERT INTO `t_audit_log` VALUES (15, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:23');
INSERT INTO `t_audit_log` VALUES (16, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:25');
INSERT INTO `t_audit_log` VALUES (17, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:25');
INSERT INTO `t_audit_log` VALUES (18, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:25');
INSERT INTO `t_audit_log` VALUES (19, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:26');
INSERT INTO `t_audit_log` VALUES (20, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:26');
INSERT INTO `t_audit_log` VALUES (21, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:28');
INSERT INTO `t_audit_log` VALUES (22, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:29');
INSERT INTO `t_audit_log` VALUES (23, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:29');
INSERT INTO `t_audit_log` VALUES (24, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:29');
INSERT INTO `t_audit_log` VALUES (25, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:29');
INSERT INTO `t_audit_log` VALUES (26, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:30');
INSERT INTO `t_audit_log` VALUES (27, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:30');
INSERT INTO `t_audit_log` VALUES (28, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 08:57:30');
INSERT INTO `t_audit_log` VALUES (29, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:30');
INSERT INTO `t_audit_log` VALUES (30, 'xucong', '库区类型', 'CREATE', 'POST', '/api/zone-type/reload', NULL, '{\"success\":true,\"message\":\"区域类型配置已重新加载，当前共 6 个区域\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 08:57:30');
INSERT INTO `t_audit_log` VALUES (31, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/reload', NULL, '{\"success\":true,\"message\":\"缓存已刷新\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 09:01:00');
INSERT INTO `t_audit_log` VALUES (32, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B01-02-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"01\",\"rowNo\":2,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B01-02-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 7, '2026-11-25 09:01:13');
INSERT INTO `t_audit_log` VALUES (33, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-01-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"02\",\"rowNo\":1,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-01-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:01:18');
INSERT INTO `t_audit_log` VALUES (34, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-02-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"02\",\"rowNo\":2,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-02-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:01:24');
INSERT INTO `t_audit_log` VALUES (35, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B03-01-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"03\",\"rowNo\":1,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B03-01-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-25 09:01:29');
INSERT INTO `t_audit_log` VALUES (36, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B03-02-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B03-02-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:01:36');
INSERT INTO `t_audit_log` VALUES (37, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B04-01-30-01\",{\"zoneType\":\"DOCK\",\"state\":\"FREE\",\"aisleCode\":\"04\",\"rowNo\":1,\"columnNo\":30,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B04-01-30-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:01:42');
INSERT INTO `t_audit_log` VALUES (38, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B04-01-32-01\",{\"zoneType\":\"ABNORMAL_AREA\",\"state\":\"FREE\",\"aisleCode\":\"04\",\"rowNo\":1,\"columnNo\":32,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B04-01-32-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-25 09:01:47');
INSERT INTO `t_audit_log` VALUES (39, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B04-01-33-01\",{\"zoneType\":\"ABNORMAL_AREA\",\"state\":\"FREE\",\"aisleCode\":\"04\",\"rowNo\":1,\"columnNo\":33,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B04-01-33-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 3, '2026-11-25 09:01:51');
INSERT INTO `t_audit_log` VALUES (40, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992102,\"updateTime\":1795568992102,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 173, '2026-11-25 09:09:52');
INSERT INTO `t_audit_log` VALUES (41, 'xucong', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"DirectCarryNoRackStrategy\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"],\"RETURN\":[]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 09:11:02');
INSERT INTO `t_audit_log` VALUES (42, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 09:11:24');
INSERT INTO `t_audit_log` VALUES (43, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"B03-02-30-01\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN\",\"taskNo\":\"SYS-6192CC79\"}', 0, '退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN', '0:0:0:0:0:0:0:1', 22, '2026-11-25 09:11:32');
INSERT INTO `t_audit_log` VALUES (44, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 3, '2026-11-25 09:12:29');
INSERT INTO `t_audit_log` VALUES (45, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN\",\"taskNo\":\"SYS-ED865383\"}', 0, '退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN', '0:0:0:0:0:0:0:1', 2, '2026-11-25 09:12:36');
INSERT INTO `t_audit_log` VALUES (46, 'xucong', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"DirectCarryNoRackStrategy\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"],\"RETURN\":[\"DirectCarryNoRackStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 09:13:23');
INSERT INTO `t_audit_log` VALUES (47, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"B02-01-30-01\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN\",\"taskNo\":\"SYS-78C57987\"}', 0, '退货回库任务编排失败: 当前场景 \'直接搬运仓库（无移动支架）\' 不允许任务方向 RETURN', '0:0:0:0:0:0:0:1', 5, '2026-11-25 09:13:28');
INSERT INTO `t_audit_log` VALUES (48, 'xucong', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\",\"RETURN\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"DirectCarryNoRackStrategy\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"],\"RETURN\":[\"DirectCarryNoRackStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 09:14:16');
INSERT INTO `t_audit_log` VALUES (49, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"B02-01-30-01\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中\",\"taskNo\":\"SYS-F66EFB19\"}', 0, '退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中', '0:0:0:0:0:0:0:1', 7, '2026-11-25 09:14:22');
INSERT INTO `t_audit_log` VALUES (50, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:14:30');
INSERT INTO `t_audit_log` VALUES (51, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"IN-002\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中\",\"taskNo\":\"SYS-FFD7B268\"}', 0, '退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中', '0:0:0:0:0:0:0:1', 2, '2026-11-25 09:14:35');
INSERT INTO `t_audit_log` VALUES (52, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:14:52');
INSERT INTO `t_audit_log` VALUES (53, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\",\"toCode\":\"B01-02-29-01\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 源位/目标位预锁失败: 源=OUT-003(期望HAS_RACK_GOODS), 目标=B01-02-29-01(期望FREE)\",\"taskNo\":\"SYS-291FCCC6\"}', 0, '退货回库任务编排失败: 源位/目标位预锁失败: 源=OUT-003(期望HAS_RACK_GOODS), 目标=B01-02-29-01(期望FREE)', '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:14:59');
INSERT INTO `t_audit_log` VALUES (54, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:15:10');
INSERT INTO `t_audit_log` VALUES (55, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\",\"toCode\":\"B01-02-26-01\"}]', '{\"success\":true,\"message\":\"退货回库任务已下发: SYS-C0AEBD9C\",\"taskNo\":\"SYS-C0AEBD9C\",\"directionCode\":\"RETURN\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B01-02-26-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 28, '2026-11-25 09:15:14');
INSERT INTO `t_audit_log` VALUES (56, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 09:17:52');
INSERT INTO `t_audit_log` VALUES (57, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-003\",\"toCode\":\"B02-02-24-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-E1BA8537\",\"taskNo\":\"SYS-E1BA8537\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B02-02-24-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 09:17:57');
INSERT INTO `t_audit_log` VALUES (58, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 14, '2026-11-25 09:24:57');
INSERT INTO `t_audit_log` VALUES (59, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\",\"toCode\":\"B03-01-20-01\"}]', '{\"success\":true,\"message\":\"退货回库任务已下发: SYS-E7BBD7F9\",\"taskNo\":\"SYS-E7BBD7F9\",\"directionCode\":\"RETURN\",\"taskType\":\"退货回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B03-01-20-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 59, '2026-11-25 09:25:01');
INSERT INTO `t_audit_log` VALUES (60, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":false,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 10, '2026-11-25 09:55:20');
INSERT INTO `t_audit_log` VALUES (61, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"B02-01-20-01\",\"toCode\":\"B02-01-23-01\"}]', '{\"success\":false,\"message\":\"退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中\",\"taskNo\":\"SYS-7BD9BA10\"}', 0, '退货回库任务编排失败: 源位区域 STORAGE 不在方向 RETURN 的允许列表中', '0:0:0:0:0:0:0:1', 3, '2026-11-25 09:56:03');
INSERT INTO `t_audit_log` VALUES (62, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":false,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}]', '{\"success\":true,\"data\":{\"id\":9,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795568992000,\"updateTime\":1795568992000,\"createBy\":\"xucong\",\"updateBy\":\"xucong\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-25 09:58:20');
INSERT INTO `t_audit_log` VALUES (63, 'xucong', 'Direction', 'CREATE', 'POST', '/api/directions/delete/{id}', '[9]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 14, '2026-11-25 10:11:33');
INSERT INTO `t_audit_log` VALUES (64, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/locations/initialize', NULL, '{\"success\":true,\"message\":\"已初始化 750 个库位\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1317, '2026-11-25 10:12:04');
INSERT INTO `t_audit_log` VALUES (65, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTU4MjAxNywidXNlcm5hbWUiOiJhZG1pbiJ9.He2qwJGhWksoWCkz2cnu1JXh2NrUTpzw-y3JlIVlns8\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 100, '2026-11-25 10:46:57');
INSERT INTO `t_audit_log` VALUES (66, 'admin', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\"}]', '{\"success\":true,\"data\":{\"id\":10,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":false,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795575236255,\"updateTime\":1795575236255,\"createBy\":\"admin\",\"updateBy\":\"admin\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 10:53:56');
INSERT INTO `t_audit_log` VALUES (67, 'admin', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 10:54:26');
INSERT INTO `t_audit_log` VALUES (68, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\",\"toCode\":\"B02-01-13-01\"}]', '{\"success\":true,\"message\":\"退货回库任务已下发: SYS-55A5B8A7\",\"taskNo\":\"SYS-55A5B8A7\",\"directionCode\":\"RETURN\",\"taskType\":\"退货回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B02-01-13-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 41, '2026-11-25 10:54:30');
INSERT INTO `t_audit_log` VALUES (69, 'admin', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 10:54:45');
INSERT INTO `t_audit_log` VALUES (70, 'admin', 'Direction', 'CREATE', 'POST', '/api/directions/save', '[{\"id\":10,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":true,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795575236000,\"updateTime\":1795575236000,\"createBy\":\"admin\",\"updateBy\":\"admin\"}]', '{\"success\":true,\"data\":{\"id\":10,\"code\":\"RETURN\",\"displayName\":\"退货回库\",\"userCreatable\":true,\"apiCreatable\":true,\"autoResolvable\":true,\"wmsResolvable\":true,\"requiresTargetCode\":true,\"supportsAutoTarget\":true,\"aisleSource\":\"TO\",\"supportsDirectAisle\":false,\"resolveOrder\":100,\"enabled\":true,\"description\":\"\",\"createTime\":1795575236000,\"updateTime\":1795575236000,\"createBy\":\"admin\",\"updateBy\":\"admin\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 7, '2026-11-25 10:55:58');
INSERT INTO `t_audit_log` VALUES (71, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务缺少 toCode（目标库位）\"}', 0, '退货回库任务缺少 toCode（目标库位）', '0:0:0:0:0:0:0:1', 0, '2026-11-25 10:56:10');
INSERT INTO `t_audit_log` VALUES (72, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务缺少 toCode（目标库位）\"}', 0, '退货回库任务缺少 toCode（目标库位）', '0:0:0:0:0:0:0:1', 0, '2026-11-25 10:56:13');
INSERT INTO `t_audit_log` VALUES (73, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务缺少 toCode（目标库位）\"}', 0, '退货回库任务缺少 toCode（目标库位）', '0:0:0:0:0:0:0:1', 0, '2026-11-25 10:56:13');
INSERT INTO `t_audit_log` VALUES (74, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务缺少 toCode（目标库位）\"}', 0, '退货回库任务缺少 toCode（目标库位）', '0:0:0:0:0:0:0:1', 0, '2026-11-25 10:56:13');
INSERT INTO `t_audit_log` VALUES (75, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\"}]', '{\"success\":false,\"message\":\"退货回库任务缺少 toCode（目标库位）\"}', 0, '退货回库任务缺少 toCode（目标库位）', '0:0:0:0:0:0:0:1', 0, '2026-11-25 10:57:33');
INSERT INTO `t_audit_log` VALUES (76, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-003\",\"toCode\":\"B01-02-25-01\"}]', '{\"success\":true,\"message\":\"退货回库任务已下发: SYS-EAF792E5\",\"taskNo\":\"SYS-EAF792E5\",\"directionCode\":\"RETURN\",\"taskType\":\"退货回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B01-02-25-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 105, '2026-11-25 11:01:48');
INSERT INTO `t_audit_log` VALUES (77, 'admin', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-004\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"04\",\"rowNo\":1,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-004\"}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-25 11:01:53');
INSERT INTO `t_audit_log` VALUES (78, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"RETURN\",\"fromCode\":\"OUT-004\"}]', '{\"success\":true,\"message\":\"退货回库任务已下发: SYS-0AB25B3B\",\"taskNo\":\"SYS-0AB25B3B\",\"directionCode\":\"RETURN\",\"taskType\":\"退货回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B01-02-03-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 26, '2026-11-25 11:01:57');
INSERT INTO `t_audit_log` VALUES (79, 'admin', 'Direction', 'CREATE', 'POST', '/api/directions/delete/{id}', '[10]', '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 16, '2026-11-25 11:08:07');
INSERT INTO `t_audit_log` VALUES (80, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/locations/initialize', NULL, '{\"success\":true,\"message\":\"已初始化 750 个库位\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1352, '2026-11-25 11:08:31');
INSERT INTO `t_audit_log` VALUES (81, 'admin', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"DirectCarryNoRackStrategy\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]},\"directAisles\":\"\",\"globalDirect\":false,\"dockStrategy\":\"SKIP\",\"noRackMode\":false,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 11:32:31');
INSERT INTO `t_audit_log` VALUES (82, 'admin', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"DirectCarryNoRackStrategy\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 11:32:44');
INSERT INTO `t_audit_log` VALUES (83, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/unowned-lock-check/scan', NULL, '{\"success\":true,\"message\":\"已手动触发一次无主锁巡检，结果详见日志\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 12:21:10');
INSERT INTO `t_audit_log` VALUES (84, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/unowned-lock-check/toggle', '[true]', '{\"success\":true,\"message\":\"无主锁巡检已开启\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 12:21:12');
INSERT INTO `t_audit_log` VALUES (85, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":1,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"agvArrived\",\"varAddress\":\"DB1.DBX0.0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"S3 信号等待验证源（方波自动翻转）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 16, '2026-11-25 12:24:39');
INSERT INTO `t_audit_log` VALUES (86, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":2,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":2,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"ready\",\"varAddress\":\"DB1.DBX0.1\",\"dataType\":\"BOOL\",\"readWrite\":\"READ\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"常 true 就绪信号\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 12:24:40');
INSERT INTO `t_audit_log` VALUES (87, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":2,\"pollEnable\":false}]', '{\"success\":true,\"data\":{\"id\":2,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"ready\",\"varAddress\":\"DB1.DBX0.1\",\"dataType\":\"BOOL\",\"readWrite\":\"READ\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":500,\"strLength\":0,\"remark\":\"常 true 就绪信号\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 7, '2026-11-25 12:24:41');
INSERT INTO `t_audit_log` VALUES (88, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":1,\"pollEnable\":false}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"agvArrived\",\"varAddress\":\"DB1.DBX0.0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":500,\"strLength\":0,\"remark\":\"S3 信号等待验证源（方波自动翻转）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 12:24:41');
INSERT INTO `t_audit_log` VALUES (89, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":1,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"agvArrived\",\"varAddress\":\"DB1.DBX0.0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"S3 信号等待验证源（方波自动翻转）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 9, '2026-11-25 12:24:47');
INSERT INTO `t_audit_log` VALUES (90, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":2,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":2,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"ready\",\"varAddress\":\"DB1.DBX0.1\",\"dataType\":\"BOOL\",\"readWrite\":\"READ\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"常 true 就绪信号\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 12, '2026-11-25 12:24:47');
INSERT INTO `t_audit_log` VALUES (91, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTU4OTg5OCwidXNlcm5hbWUiOiJhZG1pbiJ9.vm5MFJGwhpQnG6FnStPTmmSigwtKFAY8mDTuNT3o2lk\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 118, '2026-11-25 12:58:19');
INSERT INTO `t_audit_log` VALUES (92, 'admin', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 12:58:22');
INSERT INTO `t_audit_log` VALUES (93, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU4OTkwNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.EaiMAidSgIv-miI2n-on-a5y4gCMVjLLTcDyGuzmCtY\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 86, '2026-11-25 12:58:25');
INSERT INTO `t_audit_log` VALUES (94, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":2,\"pollEnable\":false}]', '{\"success\":true,\"data\":{\"id\":2,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"ready\",\"varAddress\":\"DB1.DBX0.1\",\"dataType\":\"BOOL\",\"readWrite\":\"READ\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":500,\"strLength\":0,\"remark\":\"常 true 就绪信号\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-25 13:26:56');
INSERT INTO `t_audit_log` VALUES (95, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":1,\"pollEnable\":false}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"agvArrived\",\"varAddress\":\"DB1.DBX0.0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":500,\"strLength\":0,\"remark\":\"S3 信号等待验证源（方波自动翻转）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 3, '2026-11-25 13:26:57');
INSERT INTO `t_audit_log` VALUES (96, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 13:43:29');
INSERT INTO `t_audit_log` VALUES (97, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5MjYxMywidXNlcm5hbWUiOiJ4dWNvbmcifQ.WAN477zAV210aRp4jrqN00DuL3Yx_ZpkixjfB8pYGwI\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 89, '2026-11-25 13:43:34');
INSERT INTO `t_audit_log` VALUES (98, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 13:43:44');
INSERT INTO `t_audit_log` VALUES (99, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5MjYyNSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.a1O7rWQvd_lQ89Tn7dGZZaSoCQAfvpTDhAvNmgE6J0I\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 78, '2026-11-25 13:43:45');
INSERT INTO `t_audit_log` VALUES (100, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B01-02-28-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"01\",\"rowNo\":2,\"columnNo\":28,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B01-02-28-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-25 13:49:46');
INSERT INTO `t_audit_log` VALUES (101, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/locations/initialize', NULL, '{\"success\":true,\"message\":\"已初始化 750 个库位\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1026, '2026-11-25 13:49:54');
INSERT INTO `t_audit_log` VALUES (102, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 14:48:04');
INSERT INTO `t_audit_log` VALUES (103, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5NjQ4NywidXNlcm5hbWUiOiJ4dWNvbmcifQ._S43rr5rx9FVQWCrsrPm9UcI9sB9Ug10fGEXzDZ6FTI\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 86, '2026-11-25 14:48:08');
INSERT INTO `t_audit_log` VALUES (104, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:01:46');
INSERT INTO `t_audit_log` VALUES (105, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5NzMxMSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.ts6jV6OwOAYtOoDoSUGEub4VZz158fHf86bPCTIBLjA\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 83, '2026-11-25 15:01:52');
INSERT INTO `t_audit_log` VALUES (106, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:18:49');
INSERT INTO `t_audit_log` VALUES (107, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODMzMiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.XLJdKQ59WEKMV-3TVaBOI4j_Md4XvvQMeXR_i6KQpoU\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 89, '2026-11-25 15:18:53');
INSERT INTO `t_audit_log` VALUES (108, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:18:58');
INSERT INTO `t_audit_log` VALUES (109, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODM0NiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.BFOtzp3bVRg4UrFwRyqeRdXh3uAam6NxhJ2yzxpXMV8\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 86, '2026-11-25 15:19:07');
INSERT INTO `t_audit_log` VALUES (110, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 15:19:16');
INSERT INTO `t_audit_log` VALUES (111, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODM1NywidXNlcm5hbWUiOiJ4dWNvbmcifQ._gdP6jiOIa-amr1tLe3YSUr-NQz1MYH2apkb28vaCLk\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 85, '2026-11-25 15:19:17');
INSERT INTO `t_audit_log` VALUES (112, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:19:37');
INSERT INTO `t_audit_log` VALUES (113, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODM4MiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.ji6DgHLEZGKhfxuIJxhEIqE-hW9gMmIUruN-n-6z45A\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 85, '2026-11-25 15:19:42');
INSERT INTO `t_audit_log` VALUES (114, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:24:44');
INSERT INTO `t_audit_log` VALUES (115, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODY4NSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.rHHv8XIo3737NHaqRVcPPl8iEkZz6Z0pS74Bhgg6XTw\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 98, '2026-11-25 15:24:46');
INSERT INTO `t_audit_log` VALUES (116, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-25 15:25:00');
INSERT INTO `t_audit_log` VALUES (117, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODcwMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.dqTgQvgL_NHzNiEXOjaYB_qM3Jt56al0IyQO-IAFtqs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 87, '2026-11-25 15:25:01');
INSERT INTO `t_audit_log` VALUES (118, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:26:07');
INSERT INTO `t_audit_log` VALUES (119, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5ODc2OCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.KU0CAobR5NZ7Qp3h6yWQ8p8_B3FgFzhnW31RxUQ0Uqo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 95, '2026-11-25 15:26:08');
INSERT INTO `t_audit_log` VALUES (120, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:29:23');
INSERT INTO `t_audit_log` VALUES (121, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTM0NSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.k8Yn-Kp5u3HXHZTS8-cMBTnCVJZ7hlHMV_5GCFQkhy8\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 100, '2026-11-25 15:35:45');
INSERT INTO `t_audit_log` VALUES (122, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:36:24');
INSERT INTO `t_audit_log` VALUES (123, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTQxOSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.6-eJMkih_ss7sFUrYcRh2f6GKX1o-d1_hnwEUGymPbs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 87, '2026-11-25 15:36:59');
INSERT INTO `t_audit_log` VALUES (124, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:37:06');
INSERT INTO `t_audit_log` VALUES (125, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTQyOCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.si0p0W5NtW18Xa8ZQhxFYEh3kwo8tOxmaeIzgs4jdJo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 92, '2026-11-25 15:37:08');
INSERT INTO `t_audit_log` VALUES (126, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:38:46');
INSERT INTO `t_audit_log` VALUES (127, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTU0MSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.TaR0e3LUQga2Uxbuc36TjLxSS-m5W5URHJLr8kNSM5o\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 84, '2026-11-25 15:39:01');
INSERT INTO `t_audit_log` VALUES (128, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:39:40');
INSERT INTO `t_audit_log` VALUES (129, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTY0NywidXNlcm5hbWUiOiJ4dWNvbmcifQ.uYWTCrFtkyQjGS1Sd_9WkrIIJM5JrGuX2lZ8FagRWFs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 86, '2026-11-25 15:40:48');
INSERT INTO `t_audit_log` VALUES (130, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:43:35');
INSERT INTO `t_audit_log` VALUES (131, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTU5OTkwNywidXNlcm5hbWUiOiJ4dWNvbmcifQ.XMrbAarZg9NI1-dAym8c49E1vBRJpTQ5mlRTQ7WOHVA\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 93, '2026-11-25 15:45:08');
INSERT INTO `t_audit_log` VALUES (132, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:47:03');
INSERT INTO `t_audit_log` VALUES (133, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDAyNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.WOsJXmkN6IsKHvIwDGo5FqjEKWTBiEE3skmDYGeCMQ4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 84, '2026-11-25 15:47:04');
INSERT INTO `t_audit_log` VALUES (134, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:48:23');
INSERT INTO `t_audit_log` VALUES (135, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDEwMywidXNlcm5hbWUiOiJ4dWNvbmcifQ.ZLqmKugQfDlW5L6tOpi1UdJ7hMIxNroDSS2SxG1At04\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 93, '2026-11-25 15:48:24');
INSERT INTO `t_audit_log` VALUES (136, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:48:28');
INSERT INTO `t_audit_log` VALUES (137, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDExMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.GMA-8u9FvTYFn2mOzwFN7klKVmGHhTp07faBn9OVxAA\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 82, '2026-11-25 15:48:30');
INSERT INTO `t_audit_log` VALUES (138, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:48:44');
INSERT INTO `t_audit_log` VALUES (139, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDEyNywidXNlcm5hbWUiOiJ4dWNvbmcifQ.k0nCjJdaXWJvSv8YR-EOQHJ7k5lp1P_M7bncPtxnom0\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 84, '2026-11-25 15:48:48');
INSERT INTO `t_audit_log` VALUES (140, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:48:51');
INSERT INTO `t_audit_log` VALUES (141, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDEzNiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.wSH_16Vf1i5qwQT7-PX-3opWvMct_xk1bmWVu0lNA9c\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 83, '2026-11-25 15:48:57');
INSERT INTO `t_audit_log` VALUES (142, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:49:08');
INSERT INTO `t_audit_log` VALUES (143, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDE4OSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.nBTOdPIPeYgHRmk62_8mu873cpzaWJI40SdrpHgrZ70\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 105, '2026-11-25 15:49:49');
INSERT INTO `t_audit_log` VALUES (144, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:49:52');
INSERT INTO `t_audit_log` VALUES (145, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDI2OCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.JaO7ox4zfZyaIRZIfW5r9Eq3kDM-vEv6tfltuMikpBo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 91, '2026-11-25 15:51:08');
INSERT INTO `t_audit_log` VALUES (146, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:51:19');
INSERT INTO `t_audit_log` VALUES (147, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDI4MSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.4vgAHeYRIkyr7NzO3RLdY_IcGq8E2ZJquHcQWpa0BQU\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 85, '2026-11-25 15:51:22');
INSERT INTO `t_audit_log` VALUES (148, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-25 15:51:37');
INSERT INTO `t_audit_log` VALUES (149, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDMwMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.InInpHkE9Pm8CYAFfc3ad109NzrPP9EhrojWX6xukro\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 92, '2026-11-25 15:51:41');
INSERT INTO `t_audit_log` VALUES (150, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:51:56');
INSERT INTO `t_audit_log` VALUES (151, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDQyNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.pIKFLQzq6LA4wcJWsIOmA9Bcv15kf5NhM6wagxJyZYg\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 89, '2026-11-25 15:53:44');
INSERT INTO `t_audit_log` VALUES (152, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 15:54:59');
INSERT INTO `t_audit_log` VALUES (153, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDU3MSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.OhTZrYqp2ohe9nFG4KHHf4p7N4hA_XLTI3xREJkPQc0\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 97, '2026-11-25 15:56:11');
INSERT INTO `t_audit_log` VALUES (154, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-25 16:02:48');
INSERT INTO `t_audit_log` VALUES (155, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMDk2OSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.tzbhFnYtHOXLMeWRdszOxouK_v6eIBsHwJ2kYKR7JBM\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 104, '2026-11-25 16:02:49');
INSERT INTO `t_audit_log` VALUES (156, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:02:51');
INSERT INTO `t_audit_log` VALUES (157, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMTAxNiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.yDdkP8UL5XbzbctvTZyxj321ROj2QDbTol29y0JR5vk\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 87, '2026-11-25 16:03:37');
INSERT INTO `t_audit_log` VALUES (158, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:03:44');
INSERT INTO `t_audit_log` VALUES (159, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMTAyNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.axXWfn435M8shKR8Wt8lgqxhbY2OWofdz0C10eo8AM4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 83, '2026-11-25 16:03:45');
INSERT INTO `t_audit_log` VALUES (160, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:03:47');
INSERT INTO `t_audit_log` VALUES (161, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMTE1NywidXNlcm5hbWUiOiJ4dWNvbmcifQ.EA7xrvPB9eW1ypSISbPTZrvyjPiE4uZM6itJouQsRYQ\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 92, '2026-11-25 16:05:58');
INSERT INTO `t_audit_log` VALUES (162, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:14:30');
INSERT INTO `t_audit_log` VALUES (163, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMTY3MSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.34bjQadgNXaK5Z_H9vRg0Hi8S_Med_Arv9gzRg6Lq6g\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 99, '2026-11-25 16:14:32');
INSERT INTO `t_audit_log` VALUES (164, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:29:24');
INSERT INTO `t_audit_log` VALUES (165, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMjYwMiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.mKTR37cyxvpkcd1gs3xr8jWEUdHo5qF2B7dXMAl75nY\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 93, '2026-11-25 16:30:03');
INSERT INTO `t_audit_log` VALUES (166, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/device/connect-all', NULL, '{\"success\":true,\"data\":{\"SIM-PLC-01\":\"connected\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:32:07');
INSERT INTO `t_audit_log` VALUES (167, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-25 16:33:33');
INSERT INTO `t_audit_log` VALUES (168, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTYwMjgxNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.tpMNi3iAwpifIy-5fVXhBTKBr1dNUcIb028ecNRvev4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 90, '2026-11-25 16:33:35');
INSERT INTO `t_audit_log` VALUES (169, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NTcwNiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.jZT5VDfT2MM9q2KSLlz0vcyZH2_f_VNOeah9Z7bklU4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 339, '2026-11-26 10:01:47');
INSERT INTO `t_audit_log` VALUES (170, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":false,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":false,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-26 10:02:39');
INSERT INTO `t_audit_log` VALUES (171, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":true,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":true,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 9, '2026-11-26 10:02:42');
INSERT INTO `t_audit_log` VALUES (172, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":true,\"inboundDockCodes\":[],\"outboundDockCodes\":[\"B01-02-30-01\"],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":true,\"outboundDockCodes\":[\"B01-02-30-01\"],\"outboundActive\":true,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 7, '2026-11-26 10:02:45');
INSERT INTO `t_audit_log` VALUES (173, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":true,\"inboundDockCodes\":[\"B01-02-30-01\"],\"outboundDockCodes\":[\"B01-02-30-01\"],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[\"B01-02-30-01\"],\"inboundActive\":true,\"outboundEnabled\":true,\"outboundDockCodes\":[\"B01-02-30-01\"],\"outboundActive\":true,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-26 10:02:47');
INSERT INTO `t_audit_log` VALUES (174, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"outboundEnabled\":false,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":false,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-26 10:02:52');
INSERT INTO `t_audit_log` VALUES (175, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/delete/{aisleCode}', '[\"01\"]', '{\"success\":true,\"message\":\"删除成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-26 10:12:54');
INSERT INTO `t_audit_log` VALUES (176, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"outboundEnabled\":false,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":false,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-26 10:13:23');
INSERT INTO `t_audit_log` VALUES (177, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"outboundEnabled\":false,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{\"2\":[\"B01-02-30-01\"]},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":false,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":false,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":true,\"inboundRowLevel\":true,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{\"2\":[\"B01-02-30-01\"]},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-26 10:13:27');
INSERT INTO `t_audit_log` VALUES (178, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/delete/{aisleCode}', '[\"01\"]', '{\"success\":true,\"message\":\"删除成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 3, '2026-11-26 10:16:54');
INSERT INTO `t_audit_log` VALUES (179, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 10:17:42');
INSERT INTO `t_audit_log` VALUES (180, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NjY3MCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.HNRxlDcLQXLATIVRYJwFwDddMw5to2chJ4hoorLBdDs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 10:17:50');
INSERT INTO `t_audit_log` VALUES (181, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 10:17:54');
INSERT INTO `t_audit_log` VALUES (182, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NjY3NiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.yXZ0AWo1ydmDNQn6U4JMaP2muRJOLoSjlg2AQ8oJS2o\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 65, '2026-11-26 10:17:56');
INSERT INTO `t_audit_log` VALUES (183, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 10:18:07');
INSERT INTO `t_audit_log` VALUES (184, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NjcwOCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.rX3iF5upbDEw0SkzJyGipk84vqyilcz-ri2akCdqUPo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 61, '2026-11-26 10:18:28');
INSERT INTO `t_audit_log` VALUES (185, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":true,\"inboundDockCodes\":[],\"outboundDockCodes\":[],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[],\"inboundActive\":false,\"outboundEnabled\":true,\"outboundDockCodes\":[],\"outboundActive\":false,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 6, '2026-11-26 10:29:31');
INSERT INTO `t_audit_log` VALUES (186, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/save', '[{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"outboundEnabled\":true,\"inboundDockCodes\":[\"B01-02-30-01\"],\"outboundDockCodes\":[\"B01-02-30-01\"],\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}}]', '{\"success\":true,\"data\":{\"aisleCode\":\"01\",\"inboundEnabled\":true,\"inboundDockCodes\":[\"B01-02-30-01\"],\"inboundActive\":true,\"outboundEnabled\":true,\"outboundDockCodes\":[\"B01-02-30-01\"],\"outboundActive\":true,\"hasRowLevelConfig\":false,\"inboundRowLevel\":false,\"outboundRowLevel\":false,\"inboundDockCodesByRow\":{},\"outboundDockCodesByRow\":{}},\"message\":\"保存成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 3, '2026-11-26 10:29:37');
INSERT INTO `t_audit_log` VALUES (187, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 10:30:06');
INSERT INTO `t_audit_log` VALUES (188, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NzQxMSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.TP3S9p5QXkUvuXkuz8kVyg7nt1azZDsHZ52PNKEhdu4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 10:30:11');
INSERT INTO `t_audit_log` VALUES (189, 'xucong', '接驳位配置', 'CREATE', 'POST', '/api/aisle-dock-config/delete/{aisleCode}', '[\"01\"]', '{\"success\":true,\"message\":\"删除成功\"}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-26 10:30:18');
INSERT INTO `t_audit_log` VALUES (190, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 10:35:04');
INSERT INTO `t_audit_log` VALUES (191, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY2NzcwNiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.83c41WA2Jfmv59XLpkVPPSz-SjwqBL8zicH5hQgNam4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 10:35:06');
INSERT INTO `t_audit_log` VALUES (192, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY3NDk5NCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.vP1iRFd8Y-SX2xS7aQFwCa9oVIIkPh1oUAVbfDEIvAI\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 92, '2026-11-26 12:36:34');
INSERT INTO `t_audit_log` VALUES (193, 'xucong', '库位编码映射', 'CREATE', 'POST', '/api/ops/location-mappings/reload', NULL, '{\"success\":true,\"message\":\"映射缓存已重载\"}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-26 13:52:13');
INSERT INTO `t_audit_log` VALUES (194, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:00:10');
INSERT INTO `t_audit_log` VALUES (195, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MDAxMSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.JrikI8XyBT4cP_I7_MTDbgMnGMc-xq2iKgcAJurJ3Hc\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 74, '2026-11-26 14:00:12');
INSERT INTO `t_audit_log` VALUES (196, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:05:18');
INSERT INTO `t_audit_log` VALUES (197, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MDMxOSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.csMMBnA3f2xYtM_TIlrpzz5ZhlPooBDZwYAvT8Fgnvs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:05:19');
INSERT INTO `t_audit_log` VALUES (198, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-01-12-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"02\",\"rowNo\":1,\"columnNo\":12,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-01-12-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 12, '2026-11-26 14:12:43');
INSERT INTO `t_audit_log` VALUES (199, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B02-01-12-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-593AEEE7\",\"taskNo\":\"SYS-593AEEE7\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"OUT-001\"}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:12:47');
INSERT INTO `t_audit_log` VALUES (200, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-001\",\"toCode\":\"B02-01-10-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-95D30A3C\",\"taskNo\":\"SYS-95D30A3C\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B02-01-10-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 69, '2026-11-26 14:13:38');
INSERT INTO `t_audit_log` VALUES (201, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/complete', '[\"STEP_2125835349908393984\"]', '{\"success\":true,\"message\":\"手动完成已提交: STEP_2125835349908393984\"}', 1, NULL, '0:0:0:0:0:0:0:1', 23, '2026-11-26 14:14:14');
INSERT INTO `t_audit_log` VALUES (202, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B02-01-10-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-9CCE13D6\",\"taskNo\":\"SYS-9CCE13D6\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"OUT-001\"}', 1, NULL, '0:0:0:0:0:0:0:1', 72, '2026-11-26 14:14:18');
INSERT INTO `t_audit_log` VALUES (203, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{taskNo}/cancel', '[\"SYS-9CCE13D6\"]', '{\"success\":false,\"message\":\"RCS拒绝取消任务: SYS-9CCE13D6\",\"taskNo\":\"SYS-9CCE13D6\",\"reason\":\"RCS_REJECTED\"}', 0, 'RCS拒绝取消任务: SYS-9CCE13D6', '0:0:0:0:0:0:0:1', 190, '2026-11-26 14:15:20');
INSERT INTO `t_audit_log` VALUES (204, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-02-14-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"02\",\"rowNo\":2,\"columnNo\":14,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-02-14-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-26 14:15:29');
INSERT INTO `t_audit_log` VALUES (205, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"MOVE\",\"fromCode\":\"B02-02-14-01\",\"toCode\":\"B02-02-26-01\"}]', '{\"success\":true,\"message\":\"移库任务已下发: SYS-3F4236D1\",\"taskNo\":\"SYS-3F4236D1\",\"directionCode\":\"MOVE\",\"taskType\":\"移库\",\"totalSteps\":1,\"toCode\":\"B02-02-26-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 14, '2026-11-26 14:15:32');
INSERT INTO `t_audit_log` VALUES (206, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-02-20-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"02\",\"rowNo\":2,\"columnNo\":20,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-02-20-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 12, '2026-11-26 14:16:53');
INSERT INTO `t_audit_log` VALUES (207, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"MOVE\",\"fromCode\":\"B02-02-20-01\",\"toCode\":\"B02-02-23-01\"}]', '{\"success\":true,\"message\":\"移库任务已下发: SYS-7CC99E0D\",\"taskNo\":\"SYS-7CC99E0D\",\"directionCode\":\"MOVE\",\"taskType\":\"移库\",\"totalSteps\":1,\"toCode\":\"B02-02-23-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 52, '2026-11-26 14:16:57');
INSERT INTO `t_audit_log` VALUES (208, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{taskNo}/cancel', '[\"SYS-9CCE13D6\"]', '{\"success\":false,\"message\":\"RCS拒绝取消任务: SYS-9CCE13D6\",\"taskNo\":\"SYS-9CCE13D6\",\"reason\":\"RCS_REJECTED\"}', 0, 'RCS拒绝取消任务: SYS-9CCE13D6', '0:0:0:0:0:0:0:1', 1, '2026-11-26 14:17:19');
INSERT INTO `t_audit_log` VALUES (209, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{taskNo}/cancel', '[\"SYS-3F4236D1\"]', '{\"success\":true,\"message\":\"任务已取消: SYS-3F4236D1\",\"taskNo\":\"SYS-3F4236D1\",\"rcsResult\":\"no_step\",\"removedSteps\":0,\"rolledBackPositions\":2}', 1, NULL, '0:0:0:0:0:0:0:1', 12, '2026-11-26 14:17:21');
INSERT INTO `t_audit_log` VALUES (210, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{taskNo}/cancel', '[\"SYS-9CCE13D6\"]', '{\"success\":false,\"message\":\"RCS拒绝取消任务: SYS-9CCE13D6\",\"taskNo\":\"SYS-9CCE13D6\",\"reason\":\"RCS_REJECTED\"}', 0, 'RCS拒绝取消任务: SYS-9CCE13D6', '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:17:23');
INSERT INTO `t_audit_log` VALUES (211, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/complete', '[\"STEP_2125835518766878720\"]', '{\"success\":true,\"message\":\"手动完成已提交: STEP_2125835518766878720\"}', 1, NULL, '0:0:0:0:0:0:0:1', 14, '2026-11-26 14:17:26');
INSERT INTO `t_audit_log` VALUES (212, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B02-02-14-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-A597A5B1\",\"taskNo\":\"SYS-A597A5B1\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"OUT-002\"}', 1, NULL, '0:0:0:0:0:0:0:1', 21, '2026-11-26 14:17:32');
INSERT INTO `t_audit_log` VALUES (213, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 2, '2026-11-26 14:21:50');
INSERT INTO `t_audit_log` VALUES (214, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTMxMiwidXNlcm5hbWUiOiJ4dWNvbmcifQ._tTjc3vGg-A4WwlJR7jmoleu3NsTppVKJTUvLAZsjnk\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 82, '2026-11-26 14:21:52');
INSERT INTO `t_audit_log` VALUES (215, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:11');
INSERT INTO `t_audit_log` VALUES (216, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTU4NSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.MIA827oBPNuD_poA9WUUGhBmMXDjD6AsxKqxEW1LGy0\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 14:26:25');
INSERT INTO `t_audit_log` VALUES (217, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:29');
INSERT INTO `t_audit_log` VALUES (218, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTU5MCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.5ZjyXHKEf4ujVx6EP1IxaFNa1aWtP_bKROGgJ1Gk2EI\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 14:26:30');
INSERT INTO `t_audit_log` VALUES (219, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:33');
INSERT INTO `t_audit_log` VALUES (220, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTU5NCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.Ap5SG4S-i9Win3SwP0uM7G3KFAdixirzy5JC2dAK4aI\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 61, '2026-11-26 14:26:34');
INSERT INTO `t_audit_log` VALUES (221, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:38');
INSERT INTO `t_audit_log` VALUES (222, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTU5OCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.QzE_cuod0MWpS_BTzERakYvT-1vK0KQi3QZ-OPNTP7k\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:26:39');
INSERT INTO `t_audit_log` VALUES (223, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:42');
INSERT INTO `t_audit_log` VALUES (224, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYwMiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.OnE7gmdiu1uUM6hdB4ppdY7xc8mXkJ5hPoU6eRKS8yc\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 61, '2026-11-26 14:26:43');
INSERT INTO `t_audit_log` VALUES (225, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:50');
INSERT INTO `t_audit_log` VALUES (226, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYxMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.U_9wjShy9AASEDFGLCPcISSaoXXtAXtxa4oDVqFp2D0\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:26:50');
INSERT INTO `t_audit_log` VALUES (227, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 14:26:54');
INSERT INTO `t_audit_log` VALUES (228, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYxNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.6IMY6gWyY7iRwCTfm4KUNPTDxlG241QlG59ui94IiGw\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 61, '2026-11-26 14:26:55');
INSERT INTO `t_audit_log` VALUES (229, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:26:58');
INSERT INTO `t_audit_log` VALUES (230, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYyMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.enej0NkC1WXSzIPy1ai2izTo38GpbGHzjCAnAaLlm4U\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 14:27:01');
INSERT INTO `t_audit_log` VALUES (231, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:27:04');
INSERT INTO `t_audit_log` VALUES (232, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYyNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.YPlX2JAOnP4j09V9tsnauSKfuIhZrFZKsX1noD0xK3s\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 61, '2026-11-26 14:27:05');
INSERT INTO `t_audit_log` VALUES (233, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:27:08');
INSERT INTO `t_audit_log` VALUES (234, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTYyOSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.5AjKI_ukcSWkFLxfi0MXds8UFCWwuaDY28M9qvvs8IA\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:27:09');
INSERT INTO `t_audit_log` VALUES (235, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:27:36');
INSERT INTO `t_audit_log` VALUES (236, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTY1NywidXNlcm5hbWUiOiJ4dWNvbmcifQ.kH-eSM9FJxHlNBYzbBr6fW0UGK0lvKfWJ7OFMi_XiT4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 14:27:37');
INSERT INTO `t_audit_log` VALUES (237, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:29:59');
INSERT INTO `t_audit_log` VALUES (238, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:03');
INSERT INTO `t_audit_log` VALUES (239, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:04');
INSERT INTO `t_audit_log` VALUES (240, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:04');
INSERT INTO `t_audit_log` VALUES (241, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:04');
INSERT INTO `t_audit_log` VALUES (242, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 14:30:04');
INSERT INTO `t_audit_log` VALUES (243, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:04');
INSERT INTO `t_audit_log` VALUES (244, 'xucong', '编排追踪', 'CREATE', 'POST', '/api/orchestration/trace/clear', NULL, '{\"success\":true,\"message\":\"追踪记录已清空\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:05');
INSERT INTO `t_audit_log` VALUES (245, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:30:51');
INSERT INTO `t_audit_log` VALUES (246, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTg1MiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.EQSTaH-nZ5nax-h8cjoIMVr_jfw5TQtcterisEIn6wc\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 70, '2026-11-26 14:30:52');
INSERT INTO `t_audit_log` VALUES (247, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 14:31:00');
INSERT INTO `t_audit_log` VALUES (248, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTY4MTg5NiwidXNlcm5hbWUiOiJhZG1pbiJ9.Epr2hBD9jIZwKtTY7oxMzz-GCCvq5OPxbcDXuOFGoCw\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 86, '2026-11-26 14:31:37');
INSERT INTO `t_audit_log` VALUES (249, 'admin', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:31:44');
INSERT INTO `t_audit_log` VALUES (250, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTY4MTkxNSwidXNlcm5hbWUiOiJhZG1pbiJ9.x2KAOEjRq_2SOt6r8riGPG3aI3-madlSAQhJ7jlHm2M\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:31:56');
INSERT INTO `t_audit_log` VALUES (251, 'admin', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:32:06');
INSERT INTO `t_audit_log` VALUES (252, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MTk1OSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.J1d8-lnzIzVmObwxeYafMPzSRJeX3Syh_6cDesQDGAo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:32:40');
INSERT INTO `t_audit_log` VALUES (253, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:40:41');
INSERT INTO `t_audit_log` VALUES (254, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4MjUyMSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.n9WzXnZYkDzFHwynTAWG8NymB7av_bZ8oqitgx3FFJs\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 63, '2026-11-26 14:42:01');
INSERT INTO `t_audit_log` VALUES (255, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"P2P\",\"fromCode\":\"B02-02-23-01\",\"toCode\":\"B01-02-20-01\",\"robotId\":\"CARRY-01\"}]', '{\"success\":true,\"message\":\"点对点任务已下发: SYS-FBE79A4F (车辆=CARRY-01)\",\"taskNo\":\"SYS-FBE79A4F\",\"taskType\":\"点对点搬运(带货)\",\"robotId\":\"CARRY-01\",\"totalSteps\":1}', 1, NULL, '0:0:0:0:0:0:0:1', 40, '2026-11-26 14:51:45');
INSERT INTO `t_audit_log` VALUES (256, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 14:55:46');
INSERT INTO `t_audit_log` VALUES (257, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4NDE5OSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.AaK-HHJ7oZA8n2HfrRJIz0gBMD_AKuWJcBcvEvUm56s\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 351, '2026-11-26 15:10:00');
INSERT INTO `t_audit_log` VALUES (258, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:10:05');
INSERT INTO `t_audit_log` VALUES (259, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4NDMzMCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.n-Vpt37tr_Phqrz3_vBe8jnCOTNgmz8CrBJom6hAa8s\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 62, '2026-11-26 15:12:11');
INSERT INTO `t_audit_log` VALUES (260, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:12:31');
INSERT INTO `t_audit_log` VALUES (261, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4NDM1NiwidXNlcm5hbWUiOiJ4dWNvbmcifQ.9LtXgTctSpqX6krcAhSuJk1Q66mSpcUwovo8RxXDYTo\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 79, '2026-11-26 15:12:36');
INSERT INTO `t_audit_log` VALUES (262, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B01-02-20-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-F192A8A3\",\"taskNo\":\"SYS-F192A8A3\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 67, '2026-11-26 15:40:20');
INSERT INTO `t_audit_log` VALUES (263, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/locations/initialize', NULL, '{\"success\":true,\"message\":\"已初始化 750 个库位\"}', 1, NULL, '0:0:0:0:0:0:0:1', 973, '2026-11-26 15:40:34');
INSERT INTO `t_audit_log` VALUES (264, 'xucong', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"SignalLinkedOutbound\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"SignalLinkedOutbound\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"ORIGIN\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 15:40:42');
INSERT INTO `t_audit_log` VALUES (265, 'xucong', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B01-02-09-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"01\",\"rowNo\":2,\"columnNo\":9,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B01-02-09-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 5, '2026-11-26 15:40:47');
INSERT INTO `t_audit_log` VALUES (266, 'xucong', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B01-02-09-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-28CB6177\",\"taskNo\":\"SYS-28CB6177\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)(信号联动)\",\"totalSteps\":3,\"toCode\":\"OUT-001\"}', 1, NULL, '0:0:0:0:0:0:0:1', 14, '2026-11-26 15:40:50');
INSERT INTO `t_audit_log` VALUES (267, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":1,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":1,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"agvArrived\",\"varAddress\":\"DB1.DBX0.0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"S3 信号等待验证源（方波自动翻转）\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-26 15:40:55');
INSERT INTO `t_audit_log` VALUES (268, 'xucong', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/toggle-poll', '[{\"id\":2,\"pollEnable\":true}]', '{\"success\":true,\"data\":{\"id\":2,\"deviceCode\":\"SIM-PLC-01\",\"varName\":\"ready\",\"varAddress\":\"DB1.DBX0.1\",\"dataType\":\"BOOL\",\"readWrite\":\"READ\",\"writeVerify\":false,\"pollEnable\":true,\"pollInterval\":500,\"strLength\":0,\"remark\":\"常 true 就绪信号\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 4, '2026-11-26 15:40:55');
INSERT INTO `t_audit_log` VALUES (269, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:42:34');
INSERT INTO `t_audit_log` VALUES (270, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY4NjIxMSwidXNlcm5hbWUiOiJ4dWNvbmcifQ.w0LcPmE06ul9CuZG6gH-IedzQnqfFCHqV2w9nFR4FP4\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 72, '2026-11-26 15:43:32');
INSERT INTO `t_audit_log` VALUES (271, 'xucong', '系统登录', 'CREATE', 'POST', '/api/auth/logout', NULL, '{\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:48:44');
INSERT INTO `t_audit_log` VALUES (272, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"admin\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"系统管理员\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6Iuezu-e7n-euoeeQhuWRmCIsImV4cCI6MTc5NTY4NjU2MywidXNlcm5hbWUiOiJhZG1pbiJ9.ifhiSuO0BAacvdVtJs-oICKRgWBC52NRQMNHV7POknY\",\"username\":\"admin\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 64, '2026-11-26 15:49:24');
INSERT INTO `t_audit_log` VALUES (273, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125857293756141568\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125857293756141568\"}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-26 15:49:52');
INSERT INTO `t_audit_log` VALUES (274, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/read-batch', '[{\"deviceCode\":\"SIM-PLC-01\",\"varNames\":[\"agvArrived\"]}]', '{\"success\":true,\"data\":{\"agvArrived\":false}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:51:55');
INSERT INTO `t_audit_log` VALUES (275, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/read-batch', '[{\"deviceCode\":\"SIM-PLC-01\",\"varNames\":[\"agvArrived\",\"ready\"]}]', '{\"success\":true,\"data\":{\"agvArrived\":false,\"ready\":true}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:52:07');
INSERT INTO `t_audit_log` VALUES (276, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/read-batch', '[{\"deviceCode\":\"SIM-PLC-01\",\"varNames\":[\"agvArrived\",\"ready\"]}]', '{\"success\":true,\"data\":{\"agvArrived\":false,\"ready\":true}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:52:11');
INSERT INTO `t_audit_log` VALUES (277, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/read-batch', '[{\"deviceCode\":\"SIM-PLC-01\",\"varNames\":[\"agvArrived\",\"ready\"]}]', '{\"success\":true,\"data\":{\"agvArrived\":false,\"ready\":true}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:52:41');
INSERT INTO `t_audit_log` VALUES (278, 'admin', 'PLC 调试', 'CREATE', 'POST', '/api/plc/variable/read-batch', '[{\"deviceCode\":\"SIM-PLC-01\",\"varNames\":[\"agvArrived\",\"ready\"]}]', '{\"success\":true,\"data\":{\"agvArrived\":false,\"ready\":true}}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 15:53:11');
INSERT INTO `t_audit_log` VALUES (279, 'admin', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"SignalLinkedOutbound\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"SignalLinkedOutbound\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"AUTO\",\"compensationTarget\":\"HOLD\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 1, '2026-11-26 15:57:55');
INSERT INTO `t_audit_log` VALUES (280, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125859566116802560\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125859566116802560\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-26 15:57:59');
INSERT INTO `t_audit_log` VALUES (281, 'admin', '场景配置', 'CREATE', 'POST', '/api/scene/validate', '[{\"sceneCode\":\"DIRECT_CARRY_NO_RACK\",\"sceneName\":\"直接搬运仓库（无移动支架）\",\"description\":\"无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态\",\"latentEnabled\":false,\"carryEnabled\":true,\"inboundEnabled\":true,\"outboundEnabled\":true,\"moveEnabled\":true,\"replenishEnabled\":false,\"inboundStrategyChain\":[\"DirectCarryNoRackStrategy\"],\"outboundStrategyChain\":[\"SignalLinkedOutbound\"],\"replenishStrategyChain\":[],\"moveStrategyChain\":[\"NormalMoveStrategy\"],\"enabledDirections\":[\"INBOUND\",\"OUTBOUND\",\"MOVE\"],\"strategyChains\":{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"SignalLinkedOutbound\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]},\"directAisles\":\"\",\"globalDirect\":true,\"dockStrategy\":\"SKIP\",\"noRackMode\":true,\"compensationMode\":\"NONE\",\"compensationTarget\":\"HOLD\",\"replenishAutoStart\":false,\"replenishThreshold\":3,\"replenishIntervalSec\":30,\"orderPoolEnabled\":false,\"accumulationSeconds\":300,\"maxActiveChannels\":4,\"maxWaitMinutes\":30,\"retryIntervalMs\":30000,\"timeoutCheckIntervalMs\":30000,\"aislePriorityEnabled\":false,\"aislePriorityMaxWaitMs\":600000,\"hotAisleEnabled\":false,\"highPriorityAisles\":\"\",\"hotAisleBoostFactor\":2,\"taskFlowRules\":\"{\\\"INBOUND\\\":{\\\"sourceZones\\\":[\\\"INBOUND_BUFFER\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}},\\\"OUTBOUND\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"出库\\\"}},\\\"REPLENISH\\\":{\\\"sourceZones\\\":[\\\"DOCK\\\",\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"INBOUND_BUFFER\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"DOCK\\\":\\\"跨区补空架\\\",\\\"OUTBOUND_BUFFER\\\":\\\"跨区补空架\\\"}},\\\"MOVE\\\":{\\\"sourceZones\\\":[\\\"STORAGE\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"STORAGE\\\":\\\"移库\\\"}},\\\"RETURN\\\":{\\\"sourceZones\\\":[\\\"OUTBOUND_BUFFER\\\"],\\\"targetZones\\\":[\\\"STORAGE\\\"],\\\"sourceExpect\\\":\\\"HAS_RACK_GOODS\\\",\\\"targetExpect\\\":\\\"FREE\\\",\\\"taskLabels\\\":{\\\"OUTBOUND_BUFFER\\\":\\\"退货回库\\\"}}}\",\"inboundTaskLabels\":\"{\\\"INBOUND_BUFFER\\\":\\\"入库\\\",\\\"OUTBOUND_BUFFER\\\":\\\"余料回库\\\"}\"}]', '{\"success\":true,\"issues\":[],\"errorCount\":0,\"warningCount\":0}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 16:00:18');
INSERT INTO `t_audit_log` VALUES (282, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125862240698634240\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125862240698634240\"}', 1, NULL, '0:0:0:0:0:0:0:1', 9, '2026-11-26 16:02:44');
INSERT INTO `t_audit_log` VALUES (283, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125862806279557120\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125862806279557120\"}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-26 16:08:25');
INSERT INTO `t_audit_log` VALUES (284, 'admin', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"B02-01-12-01\",{\"zoneType\":\"STORAGE\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"02\",\"rowNo\":1,\"columnNo\":12,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 B02-01-12-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 15, '2026-11-26 16:09:19');
INSERT INTO `t_audit_log` VALUES (285, 'admin', '监控看板', 'UPDATE', 'PUT', '/api/ops/locations/{code}', '[\"OUT-003\",{\"zoneType\":\"OUTBOUND_BUFFER\",\"state\":\"HAS_RACK_GOODS\",\"aisleCode\":\"03\",\"rowNo\":2,\"columnNo\":35,\"layerNo\":1,\"palletCode\":\"\"}]', '{\"success\":true,\"message\":\"已更新库位 OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 15, '2026-11-26 16:09:38');
INSERT INTO `t_audit_log` VALUES (286, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-003\",\"toCode\":\"B01-02-24-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-2D061E30\",\"taskNo\":\"SYS-2D061E30\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B01-02-24-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 40, '2026-11-26 16:09:47');
INSERT INTO `t_audit_log` VALUES (287, 'admin', '仿真实验室', 'CREATE', 'POST', '/api/simulation/fault-inject', '[{\"type\":\"AGV_OFFLINE\"}]', '{\"success\":true,\"faultType\":\"AGV_OFFLINE\",\"targetId\":\"random\",\"message\":\"已激活AGV异常故障注入（概率80%：60%可恢复离线自动恢复 / 20%明确失败触发补偿）\"}', 1, NULL, '0:0:0:0:0:0:0:1', 0, '2026-11-26 16:10:31');
INSERT INTO `t_audit_log` VALUES (288, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125864578490437632\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125864578490437632\"}', 1, NULL, '0:0:0:0:0:0:0:1', 15, '2026-11-26 16:10:34');
INSERT INTO `t_audit_log` VALUES (289, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B02-01-12-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-BBE1D737\",\"taskNo\":\"SYS-BBE1D737\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)(信号联动)\",\"totalSteps\":3,\"toCode\":\"OUT-002\"}', 1, NULL, '0:0:0:0:0:0:0:1', 42, '2026-11-26 16:11:02');
INSERT INTO `t_audit_log` VALUES (290, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"OUTBOUND\",\"fromCode\":\"B01-02-24-01\"}]', '{\"success\":true,\"message\":\"出库任务已下发: SYS-5FB20D54\",\"taskNo\":\"SYS-5FB20D54\",\"directionCode\":\"OUTBOUND\",\"taskType\":\"出库(直接搬运)(信号联动)\",\"totalSteps\":3,\"toCode\":\"OUT-003\"}', 1, NULL, '0:0:0:0:0:0:0:1', 19, '2026-11-26 16:11:03');
INSERT INTO `t_audit_log` VALUES (291, 'admin', '异常中心', 'CREATE', 'POST', '/api/exceptions/batch-close', '[{\"exceptionNos\":[\"EXC20261126161123849001\",\"EXC20261126161111727000\"]}]', '{\"success\":true,\"message\":\"已关闭 2 单\",\"data\":{\"closedCount\":2,\"skipped\":[]}}', 1, NULL, '0:0:0:0:0:0:0:1', 10, '2026-11-26 16:16:25');
INSERT INTO `t_audit_log` VALUES (292, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/retry', '[\"STEP_2125864892060798976\"]', '{\"success\":true,\"message\":\"重试已提交: STEP_2125864892060798976\"}', 1, NULL, '0:0:0:0:0:0:0:1', 10, '2026-11-26 16:16:30');
INSERT INTO `t_audit_log` VALUES (293, 'admin', '异常中心', 'CREATE', 'POST', '/api/exceptions/{exceptionNo}/resolve', '[\"EXC20261126161639509002\",\"localize\"]', '{\"success\":true,\"message\":\"处置已执行: localize\",\"data\":{\"id\":8,\"exceptionNo\":\"EXC20261126161639509002\",\"taskNo\":\"SYS-BBE1D737\",\"stepNo\":1,\"stepId\":\"STEP_2125866268530708480\",\"type\":\"STEP_FAIL\",\"positionCode\":\"OUT-002\",\"fromPosition\":\"B02-01-12-01\",\"toPosition\":\"OUT-002\",\"description\":\"RCS回调已取消: status=5\",\"status\":\"RESOLVED\",\"resolveAction\":\"localize\",\"resolveBy\":\"admin\",\"resolveTime\":1795681368737,\"createTime\":1795681000000,\"updateTime\":1795681000000,\"createBy\":\"system\",\"updateBy\":\"system\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 17, '2026-11-26 16:22:49');
INSERT INTO `t_audit_log` VALUES (294, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-001\",\"toCode\":\"B01-02-06-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-A8D3EC6D\",\"taskNo\":\"SYS-A8D3EC6D\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B01-02-06-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-26 16:28:14');
INSERT INTO `t_audit_log` VALUES (295, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-002\",\"toCode\":\"B03-02-15-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-DF09D544\",\"taskNo\":\"SYS-DF09D544\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B03-02-15-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 10, '2026-11-26 16:28:18');
INSERT INTO `t_audit_log` VALUES (296, 'admin', '任务操作', 'CREATE', 'POST', '/api/ops/task/create', '[{\"taskType\":\"INBOUND\",\"fromCode\":\"OUT-003\",\"toCode\":\"B02-01-27-01\"}]', '{\"success\":true,\"message\":\"入库任务已下发: SYS-20115935\",\"taskNo\":\"SYS-20115935\",\"directionCode\":\"INBOUND\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B02-01-27-01\"}', 1, NULL, '0:0:0:0:0:0:0:1', 9, '2026-11-26 16:28:21');
INSERT INTO `t_audit_log` VALUES (297, 'admin', '异常中心', 'CREATE', 'POST', '/api/exceptions/{exceptionNo}/resolve', '[\"EXC20261126162830683004\",\"localize\"]', '{\"success\":true,\"message\":\"处置已执行: localize\",\"data\":{\"id\":10,\"exceptionNo\":\"EXC20261126162830683004\",\"taskNo\":\"SYS-20115935\",\"stepNo\":1,\"stepId\":\"STEP_2125869249657442304\",\"type\":\"STEP_FAIL\",\"positionCode\":\"B02-01-27-01\",\"fromPosition\":\"OUT-003\",\"toPosition\":\"B02-01-27-01\",\"description\":\"RCS回调已取消: status=5\",\"status\":\"RESOLVED\",\"resolveAction\":\"localize\",\"resolveBy\":\"admin\",\"resolveTime\":1795681719902,\"createTime\":1795681711000,\"updateTime\":1795681711000,\"createBy\":\"system\",\"updateBy\":\"system\"}}', 1, NULL, '0:0:0:0:0:0:0:1', 11, '2026-11-26 16:28:40');
INSERT INTO `t_audit_log` VALUES (298, 'admin', '监控看板', 'CREATE', 'POST', '/api/ops/tasks/{stepId}/complete', '[\"STEP_2125869224260931584\"]', '{\"success\":true,\"message\":\"异常步骤已强制完成: STEP_2125869224260931584\"}', 1, NULL, '0:0:0:0:0:0:0:1', 8, '2026-11-26 16:28:43');
INSERT INTO `t_audit_log` VALUES (299, 'admin', '异常中心', 'CREATE', 'POST', '/api/exceptions/batch-close', '[{\"exceptionNos\":[\"EXC20261126162841927005\",\"EXC20261126162830402003\"]}]', '{\"success\":true,\"message\":\"已关闭 2 单\",\"data\":{\"closedCount\":2,\"skipped\":[]}}', 1, NULL, '0:0:0:0:0:0:0:1', 7, '2026-11-26 16:28:49');
INSERT INTO `t_audit_log` VALUES (300, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTY5MTIzNCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.BVkUyNQopS9NCVQv2FYMraE7_YvWC6l1YK3b-wIirJM\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 73, '2026-11-26 17:07:14');
INSERT INTO `t_audit_log` VALUES (301, 'xucong', '监控看板', 'CREATE', 'POST', '/api/ops/locations/initialize', NULL, '{\"success\":true,\"message\":\"已初始化 750 个库位\"}', 1, NULL, '0:0:0:0:0:0:0:1', 1060, '2026-11-26 17:07:20');
INSERT INTO `t_audit_log` VALUES (302, 'system', '系统登录', 'CREATE', 'POST', '/api/auth/login', '[{\"username\":\"xucong\",\"password\":\"******\"}]', '{\"data\":{\"displayName\":\"徐聪\",\"token\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJkaXNwbGF5TmFtZSI6IuW-kOiBqiIsImV4cCI6MTc5NTc0NzM5NCwidXNlcm5hbWUiOiJ4dWNvbmcifQ.kOgLBUXpxbNM_-8OLjDVUQ73mEHqdP2igWOf89xJVGA\",\"username\":\"xucong\"},\"success\":true}', 1, NULL, '0:0:0:0:0:0:0:1', 78, '2026-11-27 08:43:15');

-- ----------------------------
-- Table structure for t_direction
-- ----------------------------
DROP TABLE IF EXISTS `t_direction`;
CREATE TABLE `t_direction`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '方向编码（全大写，如 INBOUND）',
  `display_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '展示名',
  `user_creatable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否允许页面手工建单',
  `api_creatable` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否允许开放接口按方向码建单',
  `auto_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否参与按区域自动判定方向',
  `wms_resolvable` tinyint(1) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：与 auto_resolvable 同步',
  `requires_target_code` tinyint(1) NOT NULL DEFAULT 0 COMMENT '建单是否必须提供 toCode',
  `supports_auto_target` tinyint(1) NOT NULL DEFAULT 0 COMMENT 'toCode 为空时是否自动分配目标位',
  `aisle_source` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'NONE' COMMENT '蓄单池巷道推断来源：FROM/TO/NONE',
  `supports_direct_aisle` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否允许直运巷道优化',
  `resolve_order` int(11) NOT NULL DEFAULT 100 COMMENT '自动判定优先级（小者优先）',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '说明',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_code`(`code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务方向字典' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_direction
-- ----------------------------
INSERT INTO `t_direction` VALUES (1, 'INBOUND', '入库', 1, 1, 1, 1, 1, 0, 'TO', 0, 10, 1, '入库：缓存区→存储位', '2026-11-25 08:37:19', '2026-11-25 08:37:19', NULL, 'xucong');
INSERT INTO `t_direction` VALUES (2, 'OUTBOUND', '出库', 1, 1, 1, 1, 0, 1, 'FROM', 1, 20, 1, '出库：存储位→缓存区/接驳位', '2026-11-25 08:37:19', '2026-11-25 08:37:19', NULL, NULL);
INSERT INTO `t_direction` VALUES (3, 'REPLENISH', '补空架', 0, 0, 0, 0, 0, 0, 'NONE', 0, 30, 1, '补空架：WCS 内部任务', '2026-11-25 08:37:19', '2026-11-25 08:37:19', NULL, 'xucong');
INSERT INTO `t_direction` VALUES (4, 'MOVE', '移库', 1, 1, 1, 1, 1, 0, 'TO', 0, 40, 1, '移库：存储位→存储位', '2026-11-25 08:37:19', '2026-11-25 08:37:19', NULL, 'xucong');
INSERT INTO `t_direction` VALUES (5, 'LIFO_OUTBOUND', '地堆出库', 1, 1, 0, 0, 0, 0, 'NONE', 0, 50, 1, '地堆出库：遮挡链拆解', '2026-12-06 10:00:00', '2026-12-06 10:00:00', NULL, 'xucong');
INSERT INTO `t_direction` VALUES (6, 'LIFO_MOVE', '地堆移库', 1, 1, 0, 0, 1, 0, 'NONE', 0, 60, 1, '地堆移库：遮挡链拆解', '2026-12-06 10:00:00', '2026-12-06 10:00:00', NULL, 'xucong');
INSERT INTO `t_direction` VALUES (7, 'LIFO_INBOUND', '地堆入库', 1, 1, 0, 0, 1, 0, 'NONE', 0, 70, 1, '地堆入库：遮挡链拆解', '2026-12-06 10:00:00', '2026-12-06 10:00:00', NULL, 'xucong');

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
INSERT INTO `t_location` VALUES (12207, 'B01-02-03-01', 'STORAGE', '01', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12208, 'B01-02-03-02', 'STORAGE', '01', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12209, 'B01-02-03-03', 'STORAGE', '01', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12210, 'B01-02-03-04', 'STORAGE', '01', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12211, 'B01-02-04-01', 'STORAGE', '01', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12212, 'B01-02-04-02', 'STORAGE', '01', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12213, 'B01-02-04-03', 'STORAGE', '01', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12214, 'B01-02-04-04', 'STORAGE', '01', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12215, 'B01-02-05-01', 'STORAGE', '01', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12216, 'B01-02-05-02', 'STORAGE', '01', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12217, 'B01-02-05-03', 'STORAGE', '01', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12218, 'B01-02-05-04', 'STORAGE', '01', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12219, 'B01-02-06-01', 'STORAGE', '01', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12220, 'B01-02-06-02', 'STORAGE', '01', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12221, 'B01-02-06-03', 'STORAGE', '01', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12222, 'B01-02-06-04', 'STORAGE', '01', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12223, 'B01-02-07-01', 'STORAGE', '01', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12224, 'B01-02-07-02', 'STORAGE', '01', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12225, 'B01-02-07-03', 'STORAGE', '01', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12226, 'B01-02-07-04', 'STORAGE', '01', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12227, 'B01-02-08-01', 'STORAGE', '01', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12228, 'B01-02-08-02', 'STORAGE', '01', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12229, 'B01-02-08-03', 'STORAGE', '01', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12230, 'B01-02-08-04', 'STORAGE', '01', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12231, 'B01-02-09-01', 'STORAGE', '01', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12232, 'B01-02-09-02', 'STORAGE', '01', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12233, 'B01-02-09-03', 'STORAGE', '01', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12234, 'B01-02-09-04', 'STORAGE', '01', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12235, 'B01-02-10-01', 'STORAGE', '01', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12236, 'B01-02-10-02', 'STORAGE', '01', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12237, 'B01-02-10-03', 'STORAGE', '01', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12238, 'B01-02-10-04', 'STORAGE', '01', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12239, 'B01-02-11-01', 'STORAGE', '01', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12240, 'B01-02-11-02', 'STORAGE', '01', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12241, 'B01-02-11-03', 'STORAGE', '01', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12242, 'B01-02-11-04', 'STORAGE', '01', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12243, 'B01-02-12-01', 'STORAGE', '01', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12244, 'B01-02-12-02', 'STORAGE', '01', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12245, 'B01-02-12-03', 'STORAGE', '01', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12246, 'B01-02-12-04', 'STORAGE', '01', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12247, 'B01-02-13-01', 'STORAGE', '01', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12248, 'B01-02-13-02', 'STORAGE', '01', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12249, 'B01-02-13-03', 'STORAGE', '01', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12250, 'B01-02-13-04', 'STORAGE', '01', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12251, 'B01-02-14-01', 'STORAGE', '01', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12252, 'B01-02-14-02', 'STORAGE', '01', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12253, 'B01-02-14-03', 'STORAGE', '01', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12254, 'B01-02-14-04', 'STORAGE', '01', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12255, 'B01-02-15-01', 'STORAGE', '01', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12256, 'B01-02-15-02', 'STORAGE', '01', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12257, 'B01-02-15-03', 'STORAGE', '01', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12258, 'B01-02-15-04', 'STORAGE', '01', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12259, 'B01-02-16-01', 'STORAGE', '01', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12260, 'B01-02-16-02', 'STORAGE', '01', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12261, 'B01-02-16-03', 'STORAGE', '01', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12262, 'B01-02-16-04', 'STORAGE', '01', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12263, 'B01-02-17-01', 'STORAGE', '01', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12264, 'B01-02-17-02', 'STORAGE', '01', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12265, 'B01-02-17-03', 'STORAGE', '01', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12266, 'B01-02-17-04', 'STORAGE', '01', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12267, 'B01-02-18-01', 'STORAGE', '01', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12268, 'B01-02-18-02', 'STORAGE', '01', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12269, 'B01-02-18-03', 'STORAGE', '01', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12270, 'B01-02-18-04', 'STORAGE', '01', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12271, 'B01-02-19-01', 'STORAGE', '01', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12272, 'B01-02-19-02', 'STORAGE', '01', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12273, 'B01-02-19-03', 'STORAGE', '01', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12274, 'B01-02-19-04', 'STORAGE', '01', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12275, 'B01-02-20-01', 'STORAGE', '01', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12276, 'B01-02-20-02', 'STORAGE', '01', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12277, 'B01-02-20-03', 'STORAGE', '01', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12278, 'B01-02-20-04', 'STORAGE', '01', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12279, 'B01-02-21-01', 'STORAGE', '01', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12280, 'B01-02-21-02', 'STORAGE', '01', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12281, 'B01-02-21-03', 'STORAGE', '01', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12282, 'B01-02-21-04', 'STORAGE', '01', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12283, 'B01-02-22-01', 'STORAGE', '01', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12284, 'B01-02-22-02', 'STORAGE', '01', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12285, 'B01-02-22-03', 'STORAGE', '01', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12286, 'B01-02-22-04', 'STORAGE', '01', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12287, 'B01-02-23-01', 'STORAGE', '01', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12288, 'B01-02-23-02', 'STORAGE', '01', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12289, 'B01-02-23-03', 'STORAGE', '01', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12290, 'B01-02-23-04', 'STORAGE', '01', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12291, 'B01-02-24-01', 'STORAGE', '01', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12292, 'B01-02-24-02', 'STORAGE', '01', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12293, 'B01-02-24-03', 'STORAGE', '01', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12294, 'B01-02-24-04', 'STORAGE', '01', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12295, 'B01-02-25-01', 'STORAGE', '01', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12296, 'B01-02-25-02', 'STORAGE', '01', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12297, 'B01-02-25-03', 'STORAGE', '01', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12298, 'B01-02-25-04', 'STORAGE', '01', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12299, 'B01-02-26-01', 'STORAGE', '01', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12300, 'B01-02-26-02', 'STORAGE', '01', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12301, 'B01-02-26-03', 'STORAGE', '01', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12302, 'B01-02-26-04', 'STORAGE', '01', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12303, 'B01-02-27-01', 'STORAGE', '01', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12304, 'B01-02-27-02', 'STORAGE', '01', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12305, 'B01-02-27-03', 'STORAGE', '01', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12306, 'B01-02-27-04', 'STORAGE', '01', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12307, 'B01-02-28-01', 'STORAGE', '01', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12308, 'B01-02-28-02', 'STORAGE', '01', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12309, 'B01-02-28-03', 'STORAGE', '01', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12310, 'B01-02-28-04', 'STORAGE', '01', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12311, 'B01-02-29-01', 'STORAGE', '01', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12312, 'B01-02-29-02', 'STORAGE', '01', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12313, 'B01-02-29-03', 'STORAGE', '01', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12314, 'B01-02-29-04', 'STORAGE', '01', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12315, 'B01-02-30-01', 'DOCK', '01', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12316, 'B01-02-30-02', 'STORAGE', '01', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12317, 'B01-02-30-03', 'STORAGE', '01', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12318, 'B01-02-30-04', 'STORAGE', '01', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12319, 'B01-02-31-01', 'STORAGE', '01', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12320, 'B01-02-31-02', 'STORAGE', '01', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12321, 'B01-02-31-03', 'STORAGE', '01', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12322, 'B01-02-31-04', 'STORAGE', '01', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12323, 'B01-02-32-01', 'STORAGE', '01', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12324, 'B01-02-32-02', 'STORAGE', '01', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12325, 'B01-02-32-03', 'STORAGE', '01', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12326, 'B01-02-32-04', 'STORAGE', '01', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12327, 'B01-02-33-01', 'STORAGE', '01', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12328, 'B01-02-33-02', 'STORAGE', '01', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12329, 'B01-02-33-03', 'STORAGE', '01', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12330, 'B01-02-33-04', 'STORAGE', '01', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12339, 'IN-001', 'INBOUND_BUFFER', '02', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12347, 'B02-01-03-01', 'STORAGE', '02', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12348, 'B02-01-03-02', 'STORAGE', '02', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12349, 'B02-01-03-03', 'STORAGE', '02', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12350, 'B02-01-03-04', 'STORAGE', '02', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12351, 'B02-01-04-01', 'STORAGE', '02', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12352, 'B02-01-04-02', 'STORAGE', '02', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12353, 'B02-01-04-03', 'STORAGE', '02', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12354, 'B02-01-04-04', 'STORAGE', '02', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12355, 'B02-01-05-01', 'STORAGE', '02', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12356, 'B02-01-05-02', 'STORAGE', '02', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12357, 'B02-01-05-03', 'STORAGE', '02', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12358, 'B02-01-05-04', 'STORAGE', '02', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12359, 'B02-01-06-01', 'STORAGE', '02', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12360, 'B02-01-06-02', 'STORAGE', '02', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12361, 'B02-01-06-03', 'STORAGE', '02', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12362, 'B02-01-06-04', 'STORAGE', '02', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12363, 'B02-01-07-01', 'STORAGE', '02', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12364, 'B02-01-07-02', 'STORAGE', '02', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12365, 'B02-01-07-03', 'STORAGE', '02', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12366, 'B02-01-07-04', 'STORAGE', '02', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12367, 'B02-01-08-01', 'STORAGE', '02', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12368, 'B02-01-08-02', 'STORAGE', '02', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12369, 'B02-01-08-03', 'STORAGE', '02', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12370, 'B02-01-08-04', 'STORAGE', '02', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12371, 'B02-01-09-01', 'STORAGE', '02', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12372, 'B02-01-09-02', 'STORAGE', '02', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12373, 'B02-01-09-03', 'STORAGE', '02', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12374, 'B02-01-09-04', 'STORAGE', '02', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12375, 'B02-01-10-01', 'STORAGE', '02', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12376, 'B02-01-10-02', 'STORAGE', '02', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12377, 'B02-01-10-03', 'STORAGE', '02', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12378, 'B02-01-10-04', 'STORAGE', '02', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12379, 'B02-01-11-01', 'STORAGE', '02', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12380, 'B02-01-11-02', 'STORAGE', '02', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12381, 'B02-01-11-03', 'STORAGE', '02', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12382, 'B02-01-11-04', 'STORAGE', '02', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12383, 'B02-01-12-01', 'STORAGE', '02', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12384, 'B02-01-12-02', 'STORAGE', '02', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12385, 'B02-01-12-03', 'STORAGE', '02', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12386, 'B02-01-12-04', 'STORAGE', '02', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12387, 'B02-01-13-01', 'STORAGE', '02', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12388, 'B02-01-13-02', 'STORAGE', '02', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12389, 'B02-01-13-03', 'STORAGE', '02', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12390, 'B02-01-13-04', 'STORAGE', '02', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12391, 'B02-01-14-01', 'STORAGE', '02', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12392, 'B02-01-14-02', 'STORAGE', '02', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12393, 'B02-01-14-03', 'STORAGE', '02', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12394, 'B02-01-14-04', 'STORAGE', '02', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12395, 'B02-01-15-01', 'STORAGE', '02', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12396, 'B02-01-15-02', 'STORAGE', '02', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12397, 'B02-01-15-03', 'STORAGE', '02', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12398, 'B02-01-15-04', 'STORAGE', '02', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12399, 'B02-01-16-01', 'STORAGE', '02', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12400, 'B02-01-16-02', 'STORAGE', '02', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12401, 'B02-01-16-03', 'STORAGE', '02', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12402, 'B02-01-16-04', 'STORAGE', '02', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12403, 'B02-01-17-01', 'STORAGE', '02', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12404, 'B02-01-17-02', 'STORAGE', '02', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12405, 'B02-01-17-03', 'STORAGE', '02', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12406, 'B02-01-17-04', 'STORAGE', '02', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12407, 'B02-01-18-01', 'STORAGE', '02', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12408, 'B02-01-18-02', 'STORAGE', '02', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12409, 'B02-01-18-03', 'STORAGE', '02', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12410, 'B02-01-18-04', 'STORAGE', '02', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12411, 'B02-01-19-01', 'STORAGE', '02', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12412, 'B02-01-19-02', 'STORAGE', '02', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12413, 'B02-01-19-03', 'STORAGE', '02', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12414, 'B02-01-19-04', 'STORAGE', '02', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12415, 'B02-01-20-01', 'STORAGE', '02', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12416, 'B02-01-20-02', 'STORAGE', '02', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12417, 'B02-01-20-03', 'STORAGE', '02', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12418, 'B02-01-20-04', 'STORAGE', '02', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12419, 'B02-01-21-01', 'STORAGE', '02', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12420, 'B02-01-21-02', 'STORAGE', '02', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12421, 'B02-01-21-03', 'STORAGE', '02', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12422, 'B02-01-21-04', 'STORAGE', '02', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12423, 'B02-01-22-01', 'STORAGE', '02', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12424, 'B02-01-22-02', 'STORAGE', '02', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12425, 'B02-01-22-03', 'STORAGE', '02', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12426, 'B02-01-22-04', 'STORAGE', '02', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12427, 'B02-01-23-01', 'STORAGE', '02', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12428, 'B02-01-23-02', 'STORAGE', '02', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12429, 'B02-01-23-03', 'STORAGE', '02', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12430, 'B02-01-23-04', 'STORAGE', '02', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12431, 'B02-01-24-01', 'STORAGE', '02', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12432, 'B02-01-24-02', 'STORAGE', '02', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12433, 'B02-01-24-03', 'STORAGE', '02', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12434, 'B02-01-24-04', 'STORAGE', '02', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12435, 'B02-01-25-01', 'STORAGE', '02', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12436, 'B02-01-25-02', 'STORAGE', '02', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12437, 'B02-01-25-03', 'STORAGE', '02', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12438, 'B02-01-25-04', 'STORAGE', '02', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12439, 'B02-01-26-01', 'STORAGE', '02', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12440, 'B02-01-26-02', 'STORAGE', '02', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12441, 'B02-01-26-03', 'STORAGE', '02', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12442, 'B02-01-26-04', 'STORAGE', '02', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12443, 'B02-01-27-01', 'STORAGE', '02', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12444, 'B02-01-27-02', 'STORAGE', '02', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12445, 'B02-01-27-03', 'STORAGE', '02', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12446, 'B02-01-27-04', 'STORAGE', '02', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12447, 'B02-01-28-01', 'STORAGE', '02', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12448, 'B02-01-28-02', 'STORAGE', '02', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12449, 'B02-01-28-03', 'STORAGE', '02', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12450, 'B02-01-28-04', 'STORAGE', '02', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12451, 'B02-01-29-01', 'STORAGE', '02', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12452, 'B02-01-29-02', 'STORAGE', '02', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12453, 'B02-01-29-03', 'STORAGE', '02', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12454, 'B02-01-29-04', 'STORAGE', '02', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12455, 'B02-01-30-01', 'DOCK', '02', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12456, 'B02-01-30-02', 'STORAGE', '02', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12457, 'B02-01-30-03', 'STORAGE', '02', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12458, 'B02-01-30-04', 'STORAGE', '02', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12459, 'B02-01-31-01', 'STORAGE', '02', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12460, 'B02-01-31-02', 'STORAGE', '02', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12461, 'B02-01-31-03', 'STORAGE', '02', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12462, 'B02-01-31-04', 'STORAGE', '02', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12463, 'B02-01-32-01', 'STORAGE', '02', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12464, 'B02-01-32-02', 'STORAGE', '02', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12465, 'B02-01-32-03', 'STORAGE', '02', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12466, 'B02-01-32-04', 'STORAGE', '02', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12467, 'B02-01-33-01', 'STORAGE', '02', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12468, 'B02-01-33-02', 'STORAGE', '02', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12469, 'B02-01-33-03', 'STORAGE', '02', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12470, 'B02-01-33-04', 'STORAGE', '02', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12475, 'IN-002', 'INBOUND_BUFFER', '02', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12487, 'B02-02-03-01', 'STORAGE', '02', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12488, 'B02-02-03-02', 'STORAGE', '02', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12489, 'B02-02-03-03', 'STORAGE', '02', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12490, 'B02-02-03-04', 'STORAGE', '02', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12491, 'B02-02-04-01', 'STORAGE', '02', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12492, 'B02-02-04-02', 'STORAGE', '02', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12493, 'B02-02-04-03', 'STORAGE', '02', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12494, 'B02-02-04-04', 'STORAGE', '02', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12495, 'B02-02-05-01', 'STORAGE', '02', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12496, 'B02-02-05-02', 'STORAGE', '02', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12497, 'B02-02-05-03', 'STORAGE', '02', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12498, 'B02-02-05-04', 'STORAGE', '02', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12499, 'B02-02-06-01', 'STORAGE', '02', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12500, 'B02-02-06-02', 'STORAGE', '02', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12501, 'B02-02-06-03', 'STORAGE', '02', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12502, 'B02-02-06-04', 'STORAGE', '02', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12503, 'B02-02-07-01', 'STORAGE', '02', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12504, 'B02-02-07-02', 'STORAGE', '02', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12505, 'B02-02-07-03', 'STORAGE', '02', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12506, 'B02-02-07-04', 'STORAGE', '02', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12507, 'B02-02-08-01', 'STORAGE', '02', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12508, 'B02-02-08-02', 'STORAGE', '02', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12509, 'B02-02-08-03', 'STORAGE', '02', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12510, 'B02-02-08-04', 'STORAGE', '02', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12511, 'B02-02-09-01', 'STORAGE', '02', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12512, 'B02-02-09-02', 'STORAGE', '02', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12513, 'B02-02-09-03', 'STORAGE', '02', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12514, 'B02-02-09-04', 'STORAGE', '02', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12515, 'B02-02-10-01', 'STORAGE', '02', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12516, 'B02-02-10-02', 'STORAGE', '02', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12517, 'B02-02-10-03', 'STORAGE', '02', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12518, 'B02-02-10-04', 'STORAGE', '02', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12519, 'B02-02-11-01', 'STORAGE', '02', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12520, 'B02-02-11-02', 'STORAGE', '02', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12521, 'B02-02-11-03', 'STORAGE', '02', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12522, 'B02-02-11-04', 'STORAGE', '02', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12523, 'B02-02-12-01', 'STORAGE', '02', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12524, 'B02-02-12-02', 'STORAGE', '02', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12525, 'B02-02-12-03', 'STORAGE', '02', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12526, 'B02-02-12-04', 'STORAGE', '02', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12527, 'B02-02-13-01', 'STORAGE', '02', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12528, 'B02-02-13-02', 'STORAGE', '02', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12529, 'B02-02-13-03', 'STORAGE', '02', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12530, 'B02-02-13-04', 'STORAGE', '02', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12531, 'B02-02-14-01', 'STORAGE', '02', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12532, 'B02-02-14-02', 'STORAGE', '02', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12533, 'B02-02-14-03', 'STORAGE', '02', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12534, 'B02-02-14-04', 'STORAGE', '02', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12535, 'B02-02-15-01', 'STORAGE', '02', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12536, 'B02-02-15-02', 'STORAGE', '02', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12537, 'B02-02-15-03', 'STORAGE', '02', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12538, 'B02-02-15-04', 'STORAGE', '02', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12539, 'B02-02-16-01', 'STORAGE', '02', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12540, 'B02-02-16-02', 'STORAGE', '02', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12541, 'B02-02-16-03', 'STORAGE', '02', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12542, 'B02-02-16-04', 'STORAGE', '02', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12543, 'B02-02-17-01', 'STORAGE', '02', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12544, 'B02-02-17-02', 'STORAGE', '02', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12545, 'B02-02-17-03', 'STORAGE', '02', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12546, 'B02-02-17-04', 'STORAGE', '02', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12547, 'B02-02-18-01', 'STORAGE', '02', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12548, 'B02-02-18-02', 'STORAGE', '02', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12549, 'B02-02-18-03', 'STORAGE', '02', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12550, 'B02-02-18-04', 'STORAGE', '02', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12551, 'B02-02-19-01', 'STORAGE', '02', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12552, 'B02-02-19-02', 'STORAGE', '02', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12553, 'B02-02-19-03', 'STORAGE', '02', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12554, 'B02-02-19-04', 'STORAGE', '02', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12555, 'B02-02-20-01', 'STORAGE', '02', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12556, 'B02-02-20-02', 'STORAGE', '02', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12557, 'B02-02-20-03', 'STORAGE', '02', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12558, 'B02-02-20-04', 'STORAGE', '02', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12559, 'B02-02-21-01', 'STORAGE', '02', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12560, 'B02-02-21-02', 'STORAGE', '02', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12561, 'B02-02-21-03', 'STORAGE', '02', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12562, 'B02-02-21-04', 'STORAGE', '02', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12563, 'B02-02-22-01', 'STORAGE', '02', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12564, 'B02-02-22-02', 'STORAGE', '02', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12565, 'B02-02-22-03', 'STORAGE', '02', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12566, 'B02-02-22-04', 'STORAGE', '02', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12567, 'B02-02-23-01', 'STORAGE', '02', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12568, 'B02-02-23-02', 'STORAGE', '02', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12569, 'B02-02-23-03', 'STORAGE', '02', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12570, 'B02-02-23-04', 'STORAGE', '02', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12571, 'B02-02-24-01', 'STORAGE', '02', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12572, 'B02-02-24-02', 'STORAGE', '02', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12573, 'B02-02-24-03', 'STORAGE', '02', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12574, 'B02-02-24-04', 'STORAGE', '02', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12575, 'B02-02-25-01', 'STORAGE', '02', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12576, 'B02-02-25-02', 'STORAGE', '02', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12577, 'B02-02-25-03', 'STORAGE', '02', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12578, 'B02-02-25-04', 'STORAGE', '02', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12579, 'B02-02-26-01', 'STORAGE', '02', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12580, 'B02-02-26-02', 'STORAGE', '02', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12581, 'B02-02-26-03', 'STORAGE', '02', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12582, 'B02-02-26-04', 'STORAGE', '02', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12583, 'B02-02-27-01', 'STORAGE', '02', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12584, 'B02-02-27-02', 'STORAGE', '02', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12585, 'B02-02-27-03', 'STORAGE', '02', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12586, 'B02-02-27-04', 'STORAGE', '02', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12587, 'B02-02-28-01', 'STORAGE', '02', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12588, 'B02-02-28-02', 'STORAGE', '02', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12589, 'B02-02-28-03', 'STORAGE', '02', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12590, 'B02-02-28-04', 'STORAGE', '02', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12591, 'B02-02-29-01', 'STORAGE', '02', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12592, 'B02-02-29-02', 'STORAGE', '02', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12593, 'B02-02-29-03', 'STORAGE', '02', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12594, 'B02-02-29-04', 'STORAGE', '02', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12595, 'B02-02-30-01', 'DOCK', '02', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12596, 'B02-02-30-02', 'STORAGE', '02', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12597, 'B02-02-30-03', 'STORAGE', '02', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12598, 'B02-02-30-04', 'STORAGE', '02', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12599, 'B02-02-31-01', 'STORAGE', '02', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12600, 'B02-02-31-02', 'STORAGE', '02', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12601, 'B02-02-31-03', 'STORAGE', '02', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12602, 'B02-02-31-04', 'STORAGE', '02', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12603, 'B02-02-32-01', 'STORAGE', '02', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12604, 'B02-02-32-02', 'STORAGE', '02', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12605, 'B02-02-32-03', 'STORAGE', '02', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12606, 'B02-02-32-04', 'STORAGE', '02', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12607, 'B02-02-33-01', 'STORAGE', '02', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12608, 'B02-02-33-02', 'STORAGE', '02', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12609, 'B02-02-33-03', 'STORAGE', '02', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12610, 'B02-02-33-04', 'STORAGE', '02', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12627, 'B03-01-03-01', 'STORAGE', '03', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12628, 'B03-01-03-02', 'STORAGE', '03', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12629, 'B03-01-03-03', 'STORAGE', '03', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12630, 'B03-01-03-04', 'STORAGE', '03', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12631, 'B03-01-04-01', 'STORAGE', '03', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12632, 'B03-01-04-02', 'STORAGE', '03', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12633, 'B03-01-04-03', 'STORAGE', '03', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12634, 'B03-01-04-04', 'STORAGE', '03', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12635, 'B03-01-05-01', 'STORAGE', '03', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12636, 'B03-01-05-02', 'STORAGE', '03', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12637, 'B03-01-05-03', 'STORAGE', '03', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12638, 'B03-01-05-04', 'STORAGE', '03', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12639, 'B03-01-06-01', 'STORAGE', '03', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12640, 'B03-01-06-02', 'STORAGE', '03', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12641, 'B03-01-06-03', 'STORAGE', '03', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12642, 'B03-01-06-04', 'STORAGE', '03', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12643, 'B03-01-07-01', 'STORAGE', '03', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12644, 'B03-01-07-02', 'STORAGE', '03', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12645, 'B03-01-07-03', 'STORAGE', '03', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12646, 'B03-01-07-04', 'STORAGE', '03', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12647, 'B03-01-08-01', 'STORAGE', '03', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12648, 'B03-01-08-02', 'STORAGE', '03', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12649, 'B03-01-08-03', 'STORAGE', '03', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12650, 'B03-01-08-04', 'STORAGE', '03', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12651, 'B03-01-09-01', 'STORAGE', '03', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12652, 'B03-01-09-02', 'STORAGE', '03', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12653, 'B03-01-09-03', 'STORAGE', '03', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12654, 'B03-01-09-04', 'STORAGE', '03', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12655, 'B03-01-10-01', 'STORAGE', '03', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12656, 'B03-01-10-02', 'STORAGE', '03', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12657, 'B03-01-10-03', 'STORAGE', '03', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12658, 'B03-01-10-04', 'STORAGE', '03', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12659, 'B03-01-11-01', 'STORAGE', '03', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12660, 'B03-01-11-02', 'STORAGE', '03', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12661, 'B03-01-11-03', 'STORAGE', '03', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12662, 'B03-01-11-04', 'STORAGE', '03', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12663, 'B03-01-12-01', 'STORAGE', '03', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12664, 'B03-01-12-02', 'STORAGE', '03', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12665, 'B03-01-12-03', 'STORAGE', '03', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12666, 'B03-01-12-04', 'STORAGE', '03', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12667, 'B03-01-13-01', 'STORAGE', '03', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12668, 'B03-01-13-02', 'STORAGE', '03', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12669, 'B03-01-13-03', 'STORAGE', '03', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12670, 'B03-01-13-04', 'STORAGE', '03', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12671, 'B03-01-14-01', 'STORAGE', '03', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12672, 'B03-01-14-02', 'STORAGE', '03', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12673, 'B03-01-14-03', 'STORAGE', '03', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12674, 'B03-01-14-04', 'STORAGE', '03', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12675, 'B03-01-15-01', 'STORAGE', '03', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12676, 'B03-01-15-02', 'STORAGE', '03', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12677, 'B03-01-15-03', 'STORAGE', '03', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12678, 'B03-01-15-04', 'STORAGE', '03', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12679, 'B03-01-16-01', 'STORAGE', '03', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12680, 'B03-01-16-02', 'STORAGE', '03', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12681, 'B03-01-16-03', 'STORAGE', '03', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12682, 'B03-01-16-04', 'STORAGE', '03', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12683, 'B03-01-17-01', 'STORAGE', '03', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12684, 'B03-01-17-02', 'STORAGE', '03', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12685, 'B03-01-17-03', 'STORAGE', '03', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12686, 'B03-01-17-04', 'STORAGE', '03', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12687, 'B03-01-18-01', 'STORAGE', '03', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12688, 'B03-01-18-02', 'STORAGE', '03', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12689, 'B03-01-18-03', 'STORAGE', '03', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12690, 'B03-01-18-04', 'STORAGE', '03', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12691, 'B03-01-19-01', 'STORAGE', '03', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12692, 'B03-01-19-02', 'STORAGE', '03', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12693, 'B03-01-19-03', 'STORAGE', '03', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12694, 'B03-01-19-04', 'STORAGE', '03', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12695, 'B03-01-20-01', 'STORAGE', '03', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12696, 'B03-01-20-02', 'STORAGE', '03', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12697, 'B03-01-20-03', 'STORAGE', '03', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12698, 'B03-01-20-04', 'STORAGE', '03', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12699, 'B03-01-21-01', 'STORAGE', '03', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12700, 'B03-01-21-02', 'STORAGE', '03', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12701, 'B03-01-21-03', 'STORAGE', '03', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12702, 'B03-01-21-04', 'STORAGE', '03', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12703, 'B03-01-22-01', 'STORAGE', '03', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12704, 'B03-01-22-02', 'STORAGE', '03', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12705, 'B03-01-22-03', 'STORAGE', '03', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12706, 'B03-01-22-04', 'STORAGE', '03', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12707, 'B03-01-23-01', 'STORAGE', '03', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12708, 'B03-01-23-02', 'STORAGE', '03', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12709, 'B03-01-23-03', 'STORAGE', '03', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12710, 'B03-01-23-04', 'STORAGE', '03', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12711, 'B03-01-24-01', 'STORAGE', '03', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12712, 'B03-01-24-02', 'STORAGE', '03', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12713, 'B03-01-24-03', 'STORAGE', '03', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12714, 'B03-01-24-04', 'STORAGE', '03', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12715, 'B03-01-25-01', 'STORAGE', '03', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12716, 'B03-01-25-02', 'STORAGE', '03', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12717, 'B03-01-25-03', 'STORAGE', '03', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12718, 'B03-01-25-04', 'STORAGE', '03', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12719, 'B03-01-26-01', 'STORAGE', '03', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12720, 'B03-01-26-02', 'STORAGE', '03', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12721, 'B03-01-26-03', 'STORAGE', '03', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12722, 'B03-01-26-04', 'STORAGE', '03', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12723, 'B03-01-27-01', 'STORAGE', '03', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12724, 'B03-01-27-02', 'STORAGE', '03', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12725, 'B03-01-27-03', 'STORAGE', '03', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12726, 'B03-01-27-04', 'STORAGE', '03', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12727, 'B03-01-28-01', 'STORAGE', '03', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12728, 'B03-01-28-02', 'STORAGE', '03', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12729, 'B03-01-28-03', 'STORAGE', '03', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12730, 'B03-01-28-04', 'STORAGE', '03', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12731, 'B03-01-29-01', 'STORAGE', '03', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12732, 'B03-01-29-02', 'STORAGE', '03', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12733, 'B03-01-29-03', 'STORAGE', '03', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12734, 'B03-01-29-04', 'STORAGE', '03', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12735, 'B03-01-30-01', 'DOCK', '03', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12736, 'B03-01-30-02', 'STORAGE', '03', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12737, 'B03-01-30-03', 'STORAGE', '03', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12738, 'B03-01-30-04', 'STORAGE', '03', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12739, 'B03-01-31-01', 'STORAGE', '03', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12740, 'B03-01-31-02', 'STORAGE', '03', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12741, 'B03-01-31-03', 'STORAGE', '03', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12742, 'B03-01-31-04', 'STORAGE', '03', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12743, 'B03-01-32-01', 'STORAGE', '03', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12744, 'B03-01-32-02', 'STORAGE', '03', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12745, 'B03-01-32-03', 'STORAGE', '03', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12746, 'B03-01-32-04', 'STORAGE', '03', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12747, 'B03-01-33-01', 'STORAGE', '03', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12748, 'B03-01-33-02', 'STORAGE', '03', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12749, 'B03-01-33-03', 'STORAGE', '03', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12750, 'B03-01-33-04', 'STORAGE', '03', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12759, 'OUT-001', 'OUTBOUND_BUFFER', '03', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12767, 'B03-02-03-01', 'STORAGE', '03', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12768, 'B03-02-03-02', 'STORAGE', '03', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12769, 'B03-02-03-03', 'STORAGE', '03', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12770, 'B03-02-03-04', 'STORAGE', '03', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12771, 'B03-02-04-01', 'STORAGE', '03', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12772, 'B03-02-04-02', 'STORAGE', '03', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12773, 'B03-02-04-03', 'STORAGE', '03', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12774, 'B03-02-04-04', 'STORAGE', '03', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12775, 'B03-02-05-01', 'STORAGE', '03', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12776, 'B03-02-05-02', 'STORAGE', '03', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12777, 'B03-02-05-03', 'STORAGE', '03', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12778, 'B03-02-05-04', 'STORAGE', '03', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12779, 'B03-02-06-01', 'STORAGE', '03', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12780, 'B03-02-06-02', 'STORAGE', '03', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12781, 'B03-02-06-03', 'STORAGE', '03', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12782, 'B03-02-06-04', 'STORAGE', '03', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12783, 'B03-02-07-01', 'STORAGE', '03', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12784, 'B03-02-07-02', 'STORAGE', '03', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12785, 'B03-02-07-03', 'STORAGE', '03', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12786, 'B03-02-07-04', 'STORAGE', '03', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12787, 'B03-02-08-01', 'STORAGE', '03', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12788, 'B03-02-08-02', 'STORAGE', '03', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12789, 'B03-02-08-03', 'STORAGE', '03', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12790, 'B03-02-08-04', 'STORAGE', '03', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12791, 'B03-02-09-01', 'STORAGE', '03', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:19', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12792, 'B03-02-09-02', 'STORAGE', '03', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12793, 'B03-02-09-03', 'STORAGE', '03', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12794, 'B03-02-09-04', 'STORAGE', '03', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12795, 'B03-02-10-01', 'STORAGE', '03', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12796, 'B03-02-10-02', 'STORAGE', '03', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12797, 'B03-02-10-03', 'STORAGE', '03', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12798, 'B03-02-10-04', 'STORAGE', '03', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12799, 'B03-02-11-01', 'STORAGE', '03', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12800, 'B03-02-11-02', 'STORAGE', '03', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12801, 'B03-02-11-03', 'STORAGE', '03', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12802, 'B03-02-11-04', 'STORAGE', '03', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12803, 'B03-02-12-01', 'STORAGE', '03', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12804, 'B03-02-12-02', 'STORAGE', '03', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12805, 'B03-02-12-03', 'STORAGE', '03', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12806, 'B03-02-12-04', 'STORAGE', '03', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12807, 'B03-02-13-01', 'STORAGE', '03', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12808, 'B03-02-13-02', 'STORAGE', '03', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12809, 'B03-02-13-03', 'STORAGE', '03', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12810, 'B03-02-13-04', 'STORAGE', '03', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12811, 'B03-02-14-01', 'STORAGE', '03', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12812, 'B03-02-14-02', 'STORAGE', '03', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12813, 'B03-02-14-03', 'STORAGE', '03', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12814, 'B03-02-14-04', 'STORAGE', '03', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12815, 'B03-02-15-01', 'STORAGE', '03', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12816, 'B03-02-15-02', 'STORAGE', '03', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12817, 'B03-02-15-03', 'STORAGE', '03', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12818, 'B03-02-15-04', 'STORAGE', '03', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12819, 'B03-02-16-01', 'STORAGE', '03', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12820, 'B03-02-16-02', 'STORAGE', '03', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12821, 'B03-02-16-03', 'STORAGE', '03', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12822, 'B03-02-16-04', 'STORAGE', '03', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12823, 'B03-02-17-01', 'STORAGE', '03', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12824, 'B03-02-17-02', 'STORAGE', '03', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12825, 'B03-02-17-03', 'STORAGE', '03', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12826, 'B03-02-17-04', 'STORAGE', '03', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12827, 'B03-02-18-01', 'STORAGE', '03', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12828, 'B03-02-18-02', 'STORAGE', '03', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12829, 'B03-02-18-03', 'STORAGE', '03', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12830, 'B03-02-18-04', 'STORAGE', '03', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12831, 'B03-02-19-01', 'STORAGE', '03', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12832, 'B03-02-19-02', 'STORAGE', '03', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12833, 'B03-02-19-03', 'STORAGE', '03', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12834, 'B03-02-19-04', 'STORAGE', '03', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12835, 'B03-02-20-01', 'STORAGE', '03', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12836, 'B03-02-20-02', 'STORAGE', '03', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12837, 'B03-02-20-03', 'STORAGE', '03', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12838, 'B03-02-20-04', 'STORAGE', '03', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12839, 'B03-02-21-01', 'STORAGE', '03', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12840, 'B03-02-21-02', 'STORAGE', '03', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12841, 'B03-02-21-03', 'STORAGE', '03', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12842, 'B03-02-21-04', 'STORAGE', '03', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12843, 'B03-02-22-01', 'STORAGE', '03', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12844, 'B03-02-22-02', 'STORAGE', '03', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12845, 'B03-02-22-03', 'STORAGE', '03', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12846, 'B03-02-22-04', 'STORAGE', '03', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12847, 'B03-02-23-01', 'STORAGE', '03', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12848, 'B03-02-23-02', 'STORAGE', '03', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12849, 'B03-02-23-03', 'STORAGE', '03', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12850, 'B03-02-23-04', 'STORAGE', '03', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12851, 'B03-02-24-01', 'STORAGE', '03', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12852, 'B03-02-24-02', 'STORAGE', '03', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12853, 'B03-02-24-03', 'STORAGE', '03', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12854, 'B03-02-24-04', 'STORAGE', '03', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12855, 'B03-02-25-01', 'STORAGE', '03', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12856, 'B03-02-25-02', 'STORAGE', '03', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12857, 'B03-02-25-03', 'STORAGE', '03', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12858, 'B03-02-25-04', 'STORAGE', '03', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12859, 'B03-02-26-01', 'STORAGE', '03', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12860, 'B03-02-26-02', 'STORAGE', '03', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12861, 'B03-02-26-03', 'STORAGE', '03', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12862, 'B03-02-26-04', 'STORAGE', '03', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12863, 'B03-02-27-01', 'STORAGE', '03', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12864, 'B03-02-27-02', 'STORAGE', '03', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12865, 'B03-02-27-03', 'STORAGE', '03', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12866, 'B03-02-27-04', 'STORAGE', '03', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12867, 'B03-02-28-01', 'STORAGE', '03', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12868, 'B03-02-28-02', 'STORAGE', '03', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12869, 'B03-02-28-03', 'STORAGE', '03', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12870, 'B03-02-28-04', 'STORAGE', '03', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12871, 'B03-02-29-01', 'STORAGE', '03', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12872, 'B03-02-29-02', 'STORAGE', '03', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12873, 'B03-02-29-03', 'STORAGE', '03', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12874, 'B03-02-29-04', 'STORAGE', '03', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12875, 'B03-02-30-01', 'DOCK', '03', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12876, 'B03-02-30-02', 'STORAGE', '03', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12877, 'B03-02-30-03', 'STORAGE', '03', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12878, 'B03-02-30-04', 'STORAGE', '03', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12879, 'B03-02-31-01', 'STORAGE', '03', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12880, 'B03-02-31-02', 'STORAGE', '03', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12881, 'B03-02-31-03', 'STORAGE', '03', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12882, 'B03-02-31-04', 'STORAGE', '03', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12883, 'B03-02-32-01', 'STORAGE', '03', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12884, 'B03-02-32-02', 'STORAGE', '03', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12885, 'B03-02-32-03', 'STORAGE', '03', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12886, 'B03-02-32-04', 'STORAGE', '03', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12887, 'B03-02-33-01', 'STORAGE', '03', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12888, 'B03-02-33-02', 'STORAGE', '03', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12889, 'B03-02-33-03', 'STORAGE', '03', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12890, 'B03-02-33-04', 'STORAGE', '03', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12895, 'OUT-003', 'OUTBOUND_BUFFER', '03', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12899, 'OUT-002', 'OUTBOUND_BUFFER', '04', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12907, 'B04-01-03-01', 'STORAGE', '04', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12908, 'B04-01-03-02', 'STORAGE', '04', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12909, 'B04-01-03-03', 'STORAGE', '04', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12910, 'B04-01-03-04', 'STORAGE', '04', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12911, 'B04-01-04-01', 'STORAGE', '04', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12912, 'B04-01-04-02', 'STORAGE', '04', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12913, 'B04-01-04-03', 'STORAGE', '04', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12914, 'B04-01-04-04', 'STORAGE', '04', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12915, 'B04-01-05-01', 'STORAGE', '04', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12916, 'B04-01-05-02', 'STORAGE', '04', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12917, 'B04-01-05-03', 'STORAGE', '04', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12918, 'B04-01-05-04', 'STORAGE', '04', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12919, 'B04-01-06-01', 'STORAGE', '04', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12920, 'B04-01-06-02', 'STORAGE', '04', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12921, 'B04-01-06-03', 'STORAGE', '04', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12922, 'B04-01-06-04', 'STORAGE', '04', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12923, 'B04-01-07-01', 'STORAGE', '04', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12924, 'B04-01-07-02', 'STORAGE', '04', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12925, 'B04-01-07-03', 'STORAGE', '04', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12926, 'B04-01-07-04', 'STORAGE', '04', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12927, 'B04-01-08-01', 'STORAGE', '04', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12928, 'B04-01-08-02', 'STORAGE', '04', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12929, 'B04-01-08-03', 'STORAGE', '04', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12930, 'B04-01-08-04', 'STORAGE', '04', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12931, 'B04-01-09-01', 'STORAGE', '04', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12932, 'B04-01-09-02', 'STORAGE', '04', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12933, 'B04-01-09-03', 'STORAGE', '04', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12934, 'B04-01-09-04', 'STORAGE', '04', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12935, 'B04-01-10-01', 'STORAGE', '04', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12936, 'B04-01-10-02', 'STORAGE', '04', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12937, 'B04-01-10-03', 'STORAGE', '04', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12938, 'B04-01-10-04', 'STORAGE', '04', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12939, 'B04-01-11-01', 'STORAGE', '04', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12940, 'B04-01-11-02', 'STORAGE', '04', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12941, 'B04-01-11-03', 'STORAGE', '04', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12942, 'B04-01-11-04', 'STORAGE', '04', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12943, 'B04-01-12-01', 'STORAGE', '04', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12944, 'B04-01-12-02', 'STORAGE', '04', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12945, 'B04-01-12-03', 'STORAGE', '04', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12946, 'B04-01-12-04', 'STORAGE', '04', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12947, 'B04-01-13-01', 'STORAGE', '04', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12948, 'B04-01-13-02', 'STORAGE', '04', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12949, 'B04-01-13-03', 'STORAGE', '04', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12950, 'B04-01-13-04', 'STORAGE', '04', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12951, 'B04-01-14-01', 'STORAGE', '04', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12952, 'B04-01-14-02', 'STORAGE', '04', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12953, 'B04-01-14-03', 'STORAGE', '04', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12954, 'B04-01-14-04', 'STORAGE', '04', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12955, 'B04-01-15-01', 'STORAGE', '04', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12956, 'B04-01-15-02', 'STORAGE', '04', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12957, 'B04-01-15-03', 'STORAGE', '04', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12958, 'B04-01-15-04', 'STORAGE', '04', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12959, 'B04-01-16-01', 'STORAGE', '04', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12960, 'B04-01-16-02', 'STORAGE', '04', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12961, 'B04-01-16-03', 'STORAGE', '04', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12962, 'B04-01-16-04', 'STORAGE', '04', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12963, 'B04-01-17-01', 'STORAGE', '04', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12964, 'B04-01-17-02', 'STORAGE', '04', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12965, 'B04-01-17-03', 'STORAGE', '04', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12966, 'B04-01-17-04', 'STORAGE', '04', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12967, 'B04-01-18-01', 'STORAGE', '04', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12968, 'B04-01-18-02', 'STORAGE', '04', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12969, 'B04-01-18-03', 'STORAGE', '04', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12970, 'B04-01-18-04', 'STORAGE', '04', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12971, 'B04-01-19-01', 'STORAGE', '04', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12972, 'B04-01-19-02', 'STORAGE', '04', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12973, 'B04-01-19-03', 'STORAGE', '04', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12974, 'B04-01-19-04', 'STORAGE', '04', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12975, 'B04-01-20-01', 'STORAGE', '04', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12976, 'B04-01-20-02', 'STORAGE', '04', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12977, 'B04-01-20-03', 'STORAGE', '04', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12978, 'B04-01-20-04', 'STORAGE', '04', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12979, 'B04-01-21-01', 'STORAGE', '04', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12980, 'B04-01-21-02', 'STORAGE', '04', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12981, 'B04-01-21-03', 'STORAGE', '04', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12982, 'B04-01-21-04', 'STORAGE', '04', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12983, 'B04-01-22-01', 'STORAGE', '04', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12984, 'B04-01-22-02', 'STORAGE', '04', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12985, 'B04-01-22-03', 'STORAGE', '04', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12986, 'B04-01-22-04', 'STORAGE', '04', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12987, 'B04-01-23-01', 'STORAGE', '04', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12988, 'B04-01-23-02', 'STORAGE', '04', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12989, 'B04-01-23-03', 'STORAGE', '04', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12990, 'B04-01-23-04', 'STORAGE', '04', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12991, 'B04-01-24-01', 'STORAGE', '04', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12992, 'B04-01-24-02', 'STORAGE', '04', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12993, 'B04-01-24-03', 'STORAGE', '04', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12994, 'B04-01-24-04', 'STORAGE', '04', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12995, 'B04-01-25-01', 'STORAGE', '04', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12996, 'B04-01-25-02', 'STORAGE', '04', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12997, 'B04-01-25-03', 'STORAGE', '04', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12998, 'B04-01-25-04', 'STORAGE', '04', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (12999, 'B04-01-26-01', 'STORAGE', '04', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13000, 'B04-01-26-02', 'STORAGE', '04', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13001, 'B04-01-26-03', 'STORAGE', '04', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13002, 'B04-01-26-04', 'STORAGE', '04', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13003, 'B04-01-27-01', 'STORAGE', '04', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13004, 'B04-01-27-02', 'STORAGE', '04', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13005, 'B04-01-27-03', 'STORAGE', '04', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13006, 'B04-01-27-04', 'STORAGE', '04', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13007, 'B04-01-28-01', 'STORAGE', '04', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13008, 'B04-01-28-02', 'STORAGE', '04', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13009, 'B04-01-28-03', 'STORAGE', '04', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13010, 'B04-01-28-04', 'STORAGE', '04', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13011, 'B04-01-29-01', 'STORAGE', '04', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13012, 'B04-01-29-02', 'STORAGE', '04', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13013, 'B04-01-29-03', 'STORAGE', '04', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13014, 'B04-01-29-04', 'STORAGE', '04', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13015, 'B04-01-30-01', 'DOCK', '04', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13016, 'B04-01-30-02', 'STORAGE', '04', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13017, 'B04-01-30-03', 'STORAGE', '04', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13018, 'B04-01-30-04', 'STORAGE', '04', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13019, 'B04-01-31-01', 'STORAGE', '04', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13020, 'B04-01-31-02', 'STORAGE', '04', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13021, 'B04-01-31-03', 'STORAGE', '04', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13022, 'B04-01-31-04', 'STORAGE', '04', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13023, 'B04-01-32-01', 'ABNORMAL_AREA', '04', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13024, 'B04-01-32-02', 'STORAGE', '04', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13025, 'B04-01-32-03', 'STORAGE', '04', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13026, 'B04-01-32-04', 'STORAGE', '04', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13027, 'B04-01-33-01', 'ABNORMAL_AREA', '04', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13028, 'B04-01-33-02', 'STORAGE', '04', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13029, 'B04-01-33-03', 'STORAGE', '04', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13030, 'B04-01-33-04', 'STORAGE', '04', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:19', NULL, 'xucong');
INSERT INTO `t_location` VALUES (13035, 'OUT-004', 'OUTBOUND_BUFFER', '04', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-10-28 20:40:20', '2026-11-26 17:07:20', NULL, 'xucong');

-- ----------------------------
-- Table structure for t_location_code_mapping
-- ----------------------------
DROP TABLE IF EXISTS `t_location_code_mapping`;
CREATE TABLE `t_location_code_mapping`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `system_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '外部系统类型: WMS / RCS',
  `external_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '外部系统库位编码 / 点位编码',
  `location_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'WCS 内部库位编码(t_location.location_code)',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用: 1启用 0停用',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_system_external`(`system_type`, `external_code`) USING BTREE,
  INDEX `idx_system_location`(`system_type`, `location_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位编码映射表(外部WMS/RCS ↔ 内部库位)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location_code_mapping
-- ----------------------------

-- ----------------------------
-- Table structure for t_location_lock
-- ----------------------------
DROP TABLE IF EXISTS `t_location_lock`;
CREATE TABLE `t_location_lock`  (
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
  UNIQUE INDEX `uk_location_type_ref`(`location_code`, `lock_type`, `lock_ref`) USING BTREE,
  INDEX `idx_location_code`(`location_code`) USING BTREE,
  INDEX `idx_release`(`release_mode`, `release_at`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位业务锁' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location_lock
-- ----------------------------

-- ----------------------------
-- Table structure for t_orchestration_graph
-- ----------------------------
DROP TABLE IF EXISTS `t_orchestration_graph`;
CREATE TABLE `t_orchestration_graph`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `graph_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '图编码（全局唯一，前端 graphCode）',
  `strategy_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '策略标识（场景策略链引用名，全局唯一）',
  `display_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '策略显示名称',
  `direction_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '方向编码：INBOUND/OUTBOUND/REPLENISH/MOVE 等',
  `description` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '策略说明',
  `enabled` tinyint(4) NOT NULL DEFAULT 1 COMMENT '是否启用：1 启用 / 0 停用',
  `payload` longtext CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '图定义 JSON（PlanGraphDefinition 原样序列化）',
  `version` int(11) NOT NULL DEFAULT 1 COMMENT '编排版本号（每次保存自增，编排期锁定并写入追踪）',
  `create_time` datetime(0) NULL DEFAULT NULL COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT NULL COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_graph_code`(`graph_code`) USING BTREE,
  UNIQUE INDEX `uk_strategy_name`(`strategy_name`) USING BTREE,
  INDEX `idx_direction_code`(`direction_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '编排策略图定义' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_orchestration_graph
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_device`(`device_code`) USING BTREE,
  INDEX `idx_status`(`alarm_status`) USING BTREE,
  INDEX `idx_rule_device`(`rule_code`, `device_code`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC告警记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_alarm_record
-- ----------------------------
INSERT INTO `t_plc_alarm_record` VALUES (1, 'DEVICE_OFFLINE', 'SIM-PLC-01', NULL, 'CRITICAL', 'DEVICE_OFFLINE', 'CLOSED', '【设备离线】SIM-PLC-01 连续 10 次读取失败，已停止采集：心跳读取 ready 失败: S7读取失败: PLC 连接失败: SIM-PLC-01 -> java.net.ConnectException: Connection refused: getsockopt', '{}', '{}', NULL, NULL, NULL, '2026-11-26 13:47:35', '2026-11-26 13:44:43', '2026-11-26 13:44:43', 'system', 'system');
INSERT INTO `t_plc_alarm_record` VALUES (2, 'DEVICE_OFFLINE', 'SIM-PLC-01', NULL, 'CRITICAL', 'DEVICE_OFFLINE', 'CLOSED', '【设备离线】SIM-PLC-01 连续 10 次读取失败，已停止采集：心跳读取 ready 失败: S7读取失败: PLC 连接失败: SIM-PLC-01 -> java.net.ConnectException: Connection refused: getsockopt', '{}', '{}', NULL, NULL, NULL, '2026-11-26 13:50:52', '2026-11-26 13:49:19', '2026-11-26 13:49:19', 'system', 'system');
INSERT INTO `t_plc_alarm_record` VALUES (3, 'DEVICE_OFFLINE', 'SIM-PLC-01', NULL, 'CRITICAL', 'DEVICE_OFFLINE', 'CLOSED', '【设备离线】SIM-PLC-01 连续 10 次读取失败，已停止采集：心跳读取 ready 失败: S7读取失败: PLC 连接失败: SIM-PLC-01 -> java.net.ConnectException: Connection refused: getsockopt', '{}', '{}', NULL, NULL, NULL, '2026-11-26 14:16:38', '2026-11-26 14:15:08', '2026-11-26 14:15:08', 'system', 'system');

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
INSERT INTO `t_plc_device` VALUES (1, 'SIM-PLC-01', '仿真PLC-信号源', '127.0.0.1', 19000, 0, 1, 'S7-1200', 3000, 3000, 1, 'S0-S4 验证用虚拟设备（VirtualDeviceBootstrapper 自动起仿真服务器）', '2026-11-07 08:31:56', '2026-11-25 08:46:33', NULL, 'xucong', 'S7', 1, '', NULL);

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_date`(`device_code`, `stat_date`) USING BTREE,
  INDEX `idx_device_code`(`device_code`) USING BTREE,
  INDEX `idx_status`(`current_status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备运行统计表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device_stats
-- ----------------------------
INSERT INTO `t_plc_device_stats` VALUES (1, 'SIM-PLC-01', '2026-11-07', 0, 0, 6394, 6394, 2, 2, NULL, NULL, 'ONLINE', '2026-11-07 08:42:51', '2026-11-07 08:42:51', NULL, NULL);
INSERT INTO `t_plc_device_stats` VALUES (2, 'SIM-PLC-01', '2026-11-25', 0, 0, 7278, 7278, 0, 0, NULL, NULL, 'ONLINE', '2026-11-25 12:24:39', '2026-11-25 12:24:39', 'system', 'system');
INSERT INTO `t_plc_device_stats` VALUES (3, 'SIM-PLC-01', '2026-11-26', 0, 0, 13474, 13474, 0, 0, NULL, NULL, 'ONLINE', '2026-11-26 15:40:55', '2026-11-26 18:11:19', 'system', 'system');
INSERT INTO `t_plc_device_stats` VALUES (4, 'SIM-PLC-01', '2026-11-27', 0, 0, 210, 210, 0, 0, NULL, NULL, 'ONLINE', '2026-11-27 08:42:38', '2026-11-27 08:44:25', 'system', 'system');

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
INSERT INTO `t_plc_variable` VALUES (1, 'SIM-PLC-01', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ_WRITE', 1, 500, 0, 0, 'S3 信号等待验证源（方波自动翻转）', '2026-11-07 08:31:56', '2026-11-07 08:31:56', NULL, 'admin', NULL, NULL, NULL, NULL);
INSERT INTO `t_plc_variable` VALUES (2, 'SIM-PLC-01', 'ready', 'DB1.DBX0.1', 'BOOL', 'READ', 1, 500, 0, 0, '常 true 就绪信号', '2026-11-07 08:31:56', '2026-11-07 08:31:56', NULL, 'admin', NULL, NULL, NULL, NULL);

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
) ENGINE = InnoDB AUTO_INCREMENT = 39 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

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
INSERT INTO `t_plc_variable_record_202611` VALUES (15, 'SIM-PLC-01', 'ready', 'true', '2026-11-07 09:17:11');
INSERT INTO `t_plc_variable_record_202611` VALUES (16, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-07 09:17:11');
INSERT INTO `t_plc_variable_record_202611` VALUES (17, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-25 12:24:39');
INSERT INTO `t_plc_variable_record_202611` VALUES (18, 'SIM-PLC-01', 'ready', 'true', '2026-11-25 12:24:40');
INSERT INTO `t_plc_variable_record_202611` VALUES (19, 'SIM-PLC-01', 'ready', 'true', '2026-11-25 12:25:03');
INSERT INTO `t_plc_variable_record_202611` VALUES (20, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-25 12:25:03');
INSERT INTO `t_plc_variable_record_202611` VALUES (21, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-26 15:40:55');
INSERT INTO `t_plc_variable_record_202611` VALUES (22, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 15:40:56');
INSERT INTO `t_plc_variable_record_202611` VALUES (23, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 16:10:24');
INSERT INTO `t_plc_variable_record_202611` VALUES (24, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-26 16:10:24');
INSERT INTO `t_plc_variable_record_202611` VALUES (25, 'SIM-PLC-01', 'ready', 'false', '2026-11-26 16:16:51');
INSERT INTO `t_plc_variable_record_202611` VALUES (26, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 16:16:52');
INSERT INTO `t_plc_variable_record_202611` VALUES (27, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 17:06:40');
INSERT INTO `t_plc_variable_record_202611` VALUES (28, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-26 17:06:40');
INSERT INTO `t_plc_variable_record_202611` VALUES (29, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 17:14:53');
INSERT INTO `t_plc_variable_record_202611` VALUES (30, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-26 17:14:53');
INSERT INTO `t_plc_variable_record_202611` VALUES (31, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 17:32:20');
INSERT INTO `t_plc_variable_record_202611` VALUES (32, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-26 17:32:20');
INSERT INTO `t_plc_variable_record_202611` VALUES (33, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 17:56:45');
INSERT INTO `t_plc_variable_record_202611` VALUES (34, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-26 17:56:45');
INSERT INTO `t_plc_variable_record_202611` VALUES (35, 'SIM-PLC-01', 'ready', 'true', '2026-11-26 18:07:47');
INSERT INTO `t_plc_variable_record_202611` VALUES (36, 'SIM-PLC-01', 'agvArrived', 'true', '2026-11-26 18:07:47');
INSERT INTO `t_plc_variable_record_202611` VALUES (37, 'SIM-PLC-01', 'ready', 'true', '2026-11-27 08:42:38');
INSERT INTO `t_plc_variable_record_202611` VALUES (38, 'SIM-PLC-01', 'agvArrived', 'false', '2026-11-27 08:42:38');

-- ----------------------------
-- Table structure for t_pooled_order
-- ----------------------------
DROP TABLE IF EXISTS `t_pooled_order`;
CREATE TABLE `t_pooled_order`  (
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务单号，主键',
  `task_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务类型：INBOUND / OUTBOUND',
  `source` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'WMS' COMMENT '任务来源',
  `from_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '源位置编码',
  `to_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标位置编码',
  `storage_aisle_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属通道（巷道）',
  `priority` int(11) NOT NULL DEFAULT 99 COMMENT '优先级',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'POOLING' COMMENT '状态：POOLING / ORCHESTRATING / ORCHESTRATED / FAILED / CANCELLED',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '入池时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `max_height` int(11) NULL DEFAULT NULL COMMENT '入库最大堆高（仅入库单保存，单位按 WMS 约定）',
  PRIMARY KEY (`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE,
  INDEX `idx_aisle`(`storage_aisle_code`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '蓄单池订单（重启恢复用）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_pooled_order
-- ----------------------------

-- ----------------------------
-- Table structure for t_rcs_instance
-- ----------------------------
DROP TABLE IF EXISTS `t_rcs_instance`;
CREATE TABLE `t_rcs_instance`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `instance_key` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '实例唯一键（路由 key，对应原 rcs.instances.<key>）',
  `instance_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '实例显示名',
  `adapter` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'legacy' COMMENT '适配器类型：legacy=内置 HTTP 老协议',
  `ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'RCS 地址主机',
  `port` int(11) NULL DEFAULT NULL COMMENT 'RCS 地址端口',
  `add_order_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '下单接口路径（含 token 查询串）',
  `cancel_order_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '取消接口路径（含 token 查询串）',
  `timeout_ms` int(11) NULL DEFAULT 3000 COMMENT 'HTTP 超时（ms）',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '实例软开关：0=跳过真实 HTTP 下发',
  `rcs_assign` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否由 RCS 自主选车：1=不注入 robotId',
  `callback_path` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '该实例回调路径（空=按实例自动生成 /rcs/callback/{instanceKey}）',
  `permission_path` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '该实例取卸货权限申请路径（空=按实例自动生成 /rcs/permission/{instanceKey}）',
  `callback_token` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '回调校验令牌（空=不校验来源，兼容存量；非空=入站回调必须携带）',
  `resume_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '恢复接收任务接口路径（出站，含 token 查询串；空=无需接收控制）',
  `pause_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '暂停接收任务接口路径（出站，含 token 查询串；空=无需接收控制）',
  `extra_headers` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '出站自定义请求头（每行 key: value；空=仅默认头）',
  `content_type` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '出站 Content-Type（空=application/json;charset=UTF-8）',
  `callback_ip_whitelist` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '入站回调来源 IP 白名单（逗号分隔，支持前缀通配；空=不限制）',
  `callback_response_body` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '入站回调响应体定制（空=默认 {\"code\":0,\"msg\":\"success\"}）',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `sort_no` int(11) NOT NULL DEFAULT 0 COMMENT '排序权重',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_instance_key`(`instance_key`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'RCS 实例配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_rcs_instance
-- ----------------------------
INSERT INTO `t_rcs_instance` (`id`, `instance_key`, `instance_name`, `adapter`, `ip`, `port`, `add_order_url`, `cancel_order_url`, `timeout_ms`, `enabled`, `rcs_assign`, `callback_path`, `permission_path`, `callback_token`, `resume_url`, `pause_url`, `extra_headers`, `content_type`, `callback_ip_whitelist`, `callback_response_body`, `remark`, `sort_no`, `create_by`, `update_by`, `create_time`, `update_time`) VALUES (1, 'default', '默认实例', 'legacy', 'localhost', 18888, '/external/order/add?token=z001', '/external/order/cancel?token=z001', 3000, 1, 1, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '原 yml rcs.* 顶层配置迁移', 0, NULL, 'xucong', '2026-11-26 11:12:50', '2026-11-26 18:06:19');

-- ----------------------------
-- Table structure for t_rcs_vehicle_class
-- ----------------------------
DROP TABLE IF EXISTS `t_rcs_vehicle_class`;
CREATE TABLE `t_rcs_vehicle_class`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `class_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '品类编码（统一大写）',
  `class_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '品类显示名',
  `robot_tag` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'RCS 机器人标签',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用：0=该品类步骤拒绝派发',
  `area_limit` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '区域限制（预留，如巷道前缀）',
  `rcs_instance` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '所属 RCS 实例 key；空=default',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `sort_no` int(11) NOT NULL DEFAULT 0 COMMENT '排序权重',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_class_code`(`class_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '车辆品类配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_rcs_vehicle_class
-- ----------------------------
INSERT INTO `t_rcs_vehicle_class` VALUES (1, 'LATENT', '潜伏车', '2', 1, NULL, NULL, '原 yml rcs.vehicle-classes.LATENT 迁移', 0, NULL, NULL, '2026-11-26 11:12:50', '2026-11-26 11:12:50');
INSERT INTO `t_rcs_vehicle_class` VALUES (2, 'CARRY', '搬运车', '1', 1, NULL, NULL, '原 yml rcs.vehicle-classes.CARRY 迁移', 1, NULL, NULL, '2026-11-26 11:12:50', '2026-11-26 11:12:50');

-- ----------------------------
-- Table structure for t_register_code
-- ----------------------------
DROP TABLE IF EXISTS `t_register_code`;
CREATE TABLE `t_register_code`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '注册码（唯一）',
  `expire_at` datetime(0) NOT NULL COMMENT '过期时间',
  `used_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '使用者用户名（NULL=未使用）',
  `used_at` datetime(0) NULL DEFAULT NULL COMMENT '使用时间（NULL=未使用）',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_code`(`code`) USING BTREE,
  INDEX `idx_expire_at`(`expire_at`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '注册码表（一次性、限时，仅 admin 生成）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_register_code
-- ----------------------------
INSERT INTO `t_register_code` VALUES (1, 'QGFWXWW8', '2026-11-26 08:46:07', 'xucong', '2026-11-25 08:46:22', '2026-11-25 08:46:07', '2026-11-25 08:46:21', 'admin', 'admin');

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
  `enabled_directions` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '启用的任务方向编码 JSON数组',
  `strategy_chains` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '方向->策略链 JSON Map',
  `direct_aisles` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '直运巷道配置，如 (A04),(A03,1)',
  `global_direct` tinyint(1) NULL DEFAULT 0 COMMENT '是否全域直运（所有巷道均为直运）',
  `dock_strategy` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'NORMAL' COMMENT '接驳位策略: NORMAL/SKIP/NO_DOCK',
  `no_rack_mode` tinyint(1) NULL DEFAULT 0 COMMENT '是否无移动空架（固定支架模式），绑定托盘时无需先绑定空架',
  `compensation_mode` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'NONE' COMMENT '失败补偿模式: NONE(不补偿)/AUTO(自动反向搬运)/MANUAL(人工决策)',
  `compensation_target` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'ORIGIN' COMMENT '补偿落点: ORIGIN(退回原货位)/ABNORMAL_AREA(送异常区)/HOLD(原地待人工)',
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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_scene_code`(`scene_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 144 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '仓库场景配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_scene_config
-- ----------------------------
INSERT INTO `t_scene_config` VALUES (143, 'DIRECT_CARRY_NO_RACK', '直接搬运仓库（无移动支架）', '无移动支架：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态', 1, 0, 1, 1, 1, 1, 0, '[\"DirectCarryNoRackStrategy\"]', '[\"SignalLinkedOutbound\"]', '[]', '[\"NormalMoveStrategy\"]', '[\"INBOUND\",\"OUTBOUND\",\"MOVE\"]', '{\"INBOUND\":[\"DirectCarryNoRackStrategy\"],\"OUTBOUND\":[\"SignalLinkedOutbound\"],\"REPLENISH\":[],\"MOVE\":[\"NormalMoveStrategy\"]}', '', 1, 'SKIP', 1, 'NONE', 'HOLD', 0, 3, 30, 0, 300, 4, 30, 30000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}},\"RETURN\":{\"sourceZones\":[\"OUTBOUND_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"OUTBOUND_BUFFER\":\"退货回库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}', 'SINGLE_AISLE', '2026-10-30 09:44:48', '2026-11-26 16:00:18', NULL, 'admin');

-- ----------------------------
-- Table structure for t_sys_config
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_config`;
CREATE TABLE `t_sys_config`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '配置键（唯一，如 rcs.global.enabled）',
  `config_value` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '配置值',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_config_key`(`config_key`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '系统运行时配置（热切换全局开关）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_sys_config
-- ----------------------------

-- ----------------------------
-- Table structure for t_sys_user
-- ----------------------------
DROP TABLE IF EXISTS `t_sys_user`;
CREATE TABLE `t_sys_user`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '登录名',
  `password` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '密码（BCrypt 哈希）',
  `display_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '显示名',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用：0=禁用 1=启用',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_username`(`username`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '系统用户表（仅登录认证，无权限体系）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_sys_user
-- ----------------------------
INSERT INTO `t_sys_user` VALUES (1, 'admin', '$2a$10$IETF0Q.GOMJ1dS330wlF/u8WnGeigOTSZ12KboNmatfhMDHHHN5oC', '系统管理员', 1, '2026-11-10 09:24:16', '2026-11-10 09:24:16', 'system', NULL);
INSERT INTO `t_sys_user` VALUES (2, 'xucong', '$2a$10$G/gfCYoUVAMeEpQehpwvcO48hV8AzCWt3MMbIZOMBLXar1cv98qJO', '徐聪', 1, '2026-11-25 08:46:22', '2026-11-25 08:46:22', 'system', 'system');

-- ----------------------------
-- Table structure for t_task_exception
-- ----------------------------
DROP TABLE IF EXISTS `t_task_exception`;
CREATE TABLE `t_task_exception`  (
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
) ENGINE = InnoDB AUTO_INCREMENT = 12 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务异常单' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_exception
-- ----------------------------
INSERT INTO `t_task_exception` VALUES (1, 'EXC20261126154200409000', 'SYS-28CB6177', 2, 'STEP_2125857293756141568', 'TIMEOUT', 'OUT-001', 'OUT-001', 'OUT-001', '信号等待超时(PT1M): SIM-PLC-01/agvArrived expect=1[未满足]，已挂起待人工处理', 'CLOSED', 'close', 'admin', '2026-11-26 15:49:30', '2026-11-26 15:42:00', '2026-11-26 15:42:00', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (2, 'EXC20261126155052297001', 'SYS-28CB6177', 2, 'STEP_2125859566116802560', 'TIMEOUT', 'OUT-001', 'OUT-001', 'OUT-001', '信号等待超时(PT1M): SIM-PLC-01/agvArrived expect=1[未满足]，已挂起待人工处理', 'CLOSED', 'close', 'admin', '2026-11-26 15:58:05', '2026-11-26 15:50:52', '2026-11-26 15:50:52', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (3, 'EXC20261126155925992002', 'SYS-28CB6177', 2, 'STEP_2125861609250361344', 'TIMEOUT', 'OUT-001', 'OUT-001', 'OUT-001', '信号等待超时(PT1M): SIM-PLC-01/agvArrived expect=1[未满足]，已挂起待人工处理', 'RESOLVED', 'resume', 'admin', '2026-11-26 16:00:29', '2026-11-26 15:59:26', '2026-11-26 15:59:26', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (4, 'EXC20261126160155601003', 'SYS-28CB6177', 2, 'STEP_2125862240698634240', 'TIMEOUT', 'OUT-001', 'OUT-001', 'OUT-001', '信号等待超时(PT1M): SIM-PLC-01/agvArrived expect=1[未满足]，已挂起待人工处理', 'CLOSED', 'close', 'admin', '2026-11-26 16:03:04', '2026-11-26 16:01:56', '2026-11-26 16:01:56', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (5, 'EXC20261126160426271004', 'SYS-28CB6177', 2, 'STEP_2125862806279557120', 'TIMEOUT', 'OUT-001', 'OUT-001', 'OUT-001', '信号等待超时(PT1M): SIM-PLC-01/agvArrived expect=1[未满足]，已挂起待人工处理', 'CLOSED', 'close', 'admin', '2026-11-26 16:08:13', '2026-11-26 16:04:26', '2026-11-26 16:04:26', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (6, 'EXC20261126161111727000', 'SYS-BBE1D737', 1, 'STEP_2125864892060798976', 'STEP_FAIL', 'OUT-002', 'B02-01-12-01', 'OUT-002', 'RCS回调已取消: status=5', 'CLOSED', 'batch_close', 'admin', '2026-11-26 16:16:25', '2026-11-26 16:11:12', '2026-11-26 16:11:12', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (7, 'EXC20261126161123849001', 'SYS-5FB20D54', 1, 'STEP_2125864899405025280', 'STEP_FAIL', 'OUT-003', 'B01-02-24-01', 'OUT-003', 'RCS回调异常: status=6', 'CLOSED', 'batch_close', 'admin', '2026-11-26 16:16:25', '2026-11-26 16:11:24', '2026-11-26 16:11:24', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (8, 'EXC20261126161639509002', 'SYS-BBE1D737', 1, 'STEP_2125866268530708480', 'STEP_FAIL', 'OUT-002', 'B02-01-12-01', 'OUT-002', 'RCS回调已取消: status=5', 'RESOLVED', 'localize', 'admin', '2026-11-26 16:22:49', '2026-11-26 16:16:40', '2026-11-26 16:16:40', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (9, 'EXC20261126162830402003', 'SYS-DF09D544', 1, 'STEP_2125869239364620288', 'STEP_FAIL', 'B03-02-15-01', 'OUT-002', 'B03-02-15-01', 'RCS回调异常: status=6', 'CLOSED', 'batch_close', 'admin', '2026-11-26 16:28:49', '2026-11-26 16:28:30', '2026-11-26 16:28:30', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (10, 'EXC20261126162830683004', 'SYS-20115935', 1, 'STEP_2125869249657442304', 'STEP_FAIL', 'B02-01-27-01', 'OUT-003', 'B02-01-27-01', 'RCS回调已取消: status=5', 'RESOLVED', 'localize', 'admin', '2026-11-26 16:28:40', '2026-11-26 16:28:31', '2026-11-26 16:28:31', 'system', 'system');
INSERT INTO `t_task_exception` VALUES (11, 'EXC20261126162841927005', 'SYS-A8D3EC6D', 1, 'STEP_2125869224260931584', 'STEP_FAIL', 'B01-02-06-01', 'OUT-001', 'B01-02-06-01', 'RCS回调异常: status=6', 'CLOSED', 'batch_close', 'admin', '2026-11-26 16:28:49', '2026-11-26 16:28:42', '2026-11-26 16:28:42', 'system', 'system');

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_task_no`(`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE,
  INDEX `idx_source`(`source`) USING BTREE,
  INDEX `idx_task_type_status`(`task_type`, `status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 52 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务计划表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_plan
-- ----------------------------
INSERT INTO `t_task_plan` VALUES (10, 'SYS-5AECBF48', '搬运+信号等待', 2, 2, 'DONE', 'B03-01-27-01', 'B03-01-28-01', 'SYSTEM', '2026-11-07 09:04:24', '2026-11-07 09:04:26', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (11, 'SYS-630FBB82', '多点搬运', 6, 6, 'DONE', 'B02-01-12-01', 'B02-01-28-01', 'SYSTEM', '2026-11-07 09:18:34', '2026-11-07 09:18:49', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (12, 'SYS-4BE75599', '多点搬运', 4, 4, 'DONE', 'B02-01-28-01', 'B02-01-11-01', 'SYSTEM', '2026-11-07 09:20:02', '2026-11-07 09:20:13', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (13, 'SYS-44F60CBD', '多点搬运', 1, 1, 'DONE', 'B02-01-11-01', 'B01-02-17-01', 'SYSTEM', '2026-11-07 09:21:22', '2026-11-07 09:21:24', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (14, 'SYS-2D9F07C1', '多点搬运', 3, 3, 'DONE', 'B01-02-17-01', 'B01-02-28-01', 'SYSTEM', '2026-11-07 09:26:57', '2026-11-07 09:27:04', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (15, 'SYS-617255BB', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-02-28-01', 'B01-02-25-01', 'SYSTEM', '2026-11-07 09:28:13', '2026-11-07 09:28:15', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (16, 'SYS-FE5CEE42', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-02-25-01', 'B02-02-22-01', 'SYSTEM', '2026-11-07 09:28:24', '2026-11-07 09:28:26', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (17, 'SYS-74D27172', '多点搬运', 2, 2, 'DONE', 'B02-02-22-01', 'B02-01-14-01', 'SYSTEM', '2026-11-07 09:33:42', '2026-11-07 09:33:47', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (18, 'SYS-04E81174', '多点搬运', 2, 2, 'DONE', 'B02-01-14-01', 'B03-02-20-01', 'SYSTEM', '2026-11-07 09:33:58', '2026-11-07 09:34:03', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (19, 'SYS-674D8706', '出库(直接搬运)', 1, 1, 'DONE', 'B03-02-20-01', 'OUT-001', 'SYSTEM', '2026-11-07 09:49:23', '2026-11-07 09:49:33', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (20, 'SYS-E4B0C906', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-001', 'B02-01-28-01', 'SYSTEM', '2026-11-07 09:50:11', '2026-11-07 09:50:21', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (21, 'SYS-6A414999', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-28-01', 'OUT-001', 'SYSTEM', '2026-11-07 09:50:47', '2026-11-07 09:50:57', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (22, 'SYS-27713978', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-001', 'B02-01-20-01', 'SYSTEM', '2026-11-07 10:01:18', '2026-11-07 10:01:27', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (23, 'SYS-40BAA06F', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-27-01', 'OUT-001', 'SYSTEM', '2026-11-07 10:01:43', '2026-11-07 10:01:53', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (24, 'SYS-0E042561', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-18-01', 'OUT-002', 'SYSTEM', '2026-11-07 14:45:28', '2026-11-07 14:45:39', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (25, 'SYS-47470D97', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-16-01', 'OUT-003', 'SYSTEM', '2026-11-07 14:45:45', '2026-11-07 14:45:55', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (26, 'SYS-3431344A', '移库', 1, 1, 'DONE', 'B01-02-15-01', 'B02-01-24-01', 'SYSTEM', '2026-11-07 16:03:06', '2026-11-07 16:03:09', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (27, 'SYS-E4DB65D1', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-24-01', 'OUT-001', 'SYSTEM', '2026-11-07 16:05:37', '2026-11-07 16:05:47', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (28, 'SYS-ECF9D1F7', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-001', 'B01-02-32-01', 'SYSTEM', '2026-11-07 16:05:51', '2026-11-07 16:06:01', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (29, 'SYS-0CC1CEA0', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-02-32-01', 'B03-01-21-01', 'SYSTEM', '2026-11-07 16:06:09', '2026-11-07 16:06:12', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (30, 'SYS-AE2BB5A3', '多点搬运', 6, 6, 'DONE', 'B03-01-21-01', 'B02-01-20-01', 'SYSTEM', '2026-11-07 16:07:12', '2026-11-07 16:07:27', NULL, NULL);
INSERT INTO `t_task_plan` VALUES (31, 'SYS-C0AEBD9C', '出库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B01-02-26-01', 'SYSTEM', '2026-11-25 09:15:13', '2026-11-25 09:15:23', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (32, 'SYS-E1BA8537', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B02-02-24-01', 'SYSTEM', '2026-11-25 09:17:57', '2026-11-25 09:18:07', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (33, 'SYS-E7BBD7F9', '退货回库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B03-01-20-01', 'SYSTEM', '2026-11-25 09:25:01', '2026-11-25 09:25:11', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (34, 'SYS-55A5B8A7', '退货回库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B02-01-13-01', 'SYSTEM', '2026-11-25 10:54:30', '2026-11-25 10:54:40', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (35, 'SYS-EAF792E5', '退货回库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B01-02-25-01', 'SYSTEM', '2026-11-25 11:01:48', '2026-11-25 11:01:58', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (36, 'SYS-0AB25B3B', '退货回库(直接搬运)', 1, 1, 'DONE', 'OUT-004', 'B01-02-03-01', 'SYSTEM', '2026-11-25 11:01:57', '2026-11-25 11:02:07', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (37, 'SYS-593AEEE7', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-12-01', 'OUT-001', 'SYSTEM', '2026-11-26 14:12:47', '2026-11-26 14:12:57', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (38, 'SYS-95D30A3C', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-001', 'B02-01-10-01', 'SYSTEM', '2026-11-26 14:13:38', '2026-11-26 14:14:14', 'xucong', 'xucong');
INSERT INTO `t_task_plan` VALUES (39, 'SYS-9CCE13D6', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-10-01', 'OUT-001', 'SYSTEM', '2026-11-26 14:14:18', '2026-11-26 14:17:26', 'xucong', 'xucong');
INSERT INTO `t_task_plan` VALUES (40, 'SYS-3F4236D1', '移库', 0, 1, 'CANCELLED', 'B02-02-14-01', 'B02-02-26-01', 'SYSTEM', '2026-11-26 14:15:32', '2026-11-26 14:17:21', 'xucong', 'xucong');
INSERT INTO `t_task_plan` VALUES (41, 'SYS-7CC99E0D', '移库', 1, 1, 'DONE', 'B02-02-20-01', 'B02-02-23-01', 'SYSTEM', '2026-11-26 14:16:57', '2026-11-26 14:17:00', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (42, 'SYS-A597A5B1', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-14-01', 'OUT-002', 'SYSTEM', '2026-11-26 14:17:32', '2026-11-26 14:17:42', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (43, 'SYS-FBE79A4F', '点对点搬运(带货)', 1, 1, 'DONE', 'B02-02-23-01', 'B01-02-20-01', 'SYSTEM', '2026-11-26 14:51:45', '2026-11-26 14:51:47', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (44, 'SYS-F192A8A3', '出库(直接搬运)', 1, 1, 'DONE', 'B01-02-20-01', 'OUT-003', 'SYSTEM', '2026-11-26 15:40:20', '2026-11-26 15:40:30', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (45, 'SYS-28CB6177', '出库(直接搬运)(信号联动)', 3, 3, 'DONE', 'B01-02-09-01', 'OUT-001', 'SYSTEM', '2026-11-26 15:40:50', '2026-11-26 16:10:22', 'xucong', 'system');
INSERT INTO `t_task_plan` VALUES (46, 'SYS-2D061E30', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-003', 'B01-02-24-01', 'SYSTEM', '2026-11-26 16:09:47', '2026-11-26 16:10:53', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (47, 'SYS-BBE1D737', '出库(直接搬运)(信号联动)', 0, 3, 'FAILED', 'B02-01-12-01', 'OUT-002', 'SYSTEM', '2026-11-26 16:11:02', '2026-11-26 16:16:40', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (48, 'SYS-5FB20D54', '出库(直接搬运)(信号联动)', 3, 3, 'DONE', 'B01-02-24-01', 'OUT-003', 'SYSTEM', '2026-11-26 16:11:03', '2026-11-26 16:16:51', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (49, 'SYS-A8D3EC6D', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-001', 'B01-02-06-01', 'SYSTEM', '2026-11-26 16:28:14', '2026-11-26 16:28:53', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (50, 'SYS-DF09D544', '余料回库(直接搬运)', 1, 1, 'DONE', 'OUT-002', 'B03-02-15-01', 'SYSTEM', '2026-11-26 16:28:18', '2026-11-26 16:28:39', 'admin', 'system');
INSERT INTO `t_task_plan` VALUES (51, 'SYS-20115935', '余料回库(直接搬运)', 0, 1, 'FAILED', 'OUT-003', 'B02-01-27-01', 'SYSTEM', '2026-11-26 16:28:21', '2026-11-26 16:28:31', 'admin', 'system');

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  `request_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求参数（JSON，编排阶段填写）',
  `response_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '返回参数（JSON，AGV回调时填写）',
  `agv_status` tinyint(4) NULL DEFAULT NULL COMMENT '当前AGV状态：0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常',
  `pallet_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '托盘码',
  `pickup_completed` tinyint(4) NULL DEFAULT 0 COMMENT '取货是否完成：0=未完成 1=已完成',
  `storage_aisle_code` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '仓储位巷道',
  `assigned_agv_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '指派AGV编号',
  `max_height` int(11) NULL DEFAULT NULL COMMENT '入库最大堆高（仅最后一步保存，单位按 WMS 约定）',
  `parallel_group` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '并行组ID（并行汇聚算子）；null=串行步骤',
  `branch_no` int(11) NULL DEFAULT 0 COMMENT '分支序号（0起），仅并行组内有效',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_step_id`(`step_id`) USING BTREE,
  INDEX `idx_task_no`(`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 89 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for t_task_step_runtime
-- ----------------------------
DROP TABLE IF EXISTS `t_task_step_runtime`;
CREATE TABLE `t_task_step_runtime`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `step_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '步骤唯一ID（关联 t_task_step.step_id）',
  `wait_deadline` bigint(20) NULL DEFAULT NULL COMMENT 'SIGNAL_WAIT 绝对超时时间戳(ms)，重启恢复沿用',
  `comp_step_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '补偿步骤ID（标记该步骤已创建补偿）',
  `comp_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '补偿状态：COMPENSATING/DONE/FAILED/CANCELLED',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_step_id`(`step_id`) USING BTREE,
  INDEX `idx_comp_status`(`comp_status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤运行态扩展（deadline/补偿持久化）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_step
-- ----------------------------
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (16, 'STEP_2118872158322167808', 'SYS-5AECBF48', 1, 'VEHICLE_MOVE', NULL, 'LATENT', 'B03-01-27-01', 'B03-01-28-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118872158322167808', 'DONE', NULL, '2026-11-07 09:04:24', '2026-11-07 09:04:26', NULL, NULL, '{\"batchNumber\":\"STEP_2118872158322167808\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-27-01\",\"targetCode\":\"B03-01-28-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (17, 'STEP_2118872158414442496', 'SYS-5AECBF48', 2, 'SIGNAL_WAIT', '{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"true\",\"mode\":\"LEVEL\",\"timeout\":\"PT2M\",\"onTimeout\":\"SUSPEND\"}', NULL, 'B03-01-28-01', 'B03-01-28-01', NULL, NULL, NULL, NULL, NULL, 'DONE', NULL, '2026-11-07 09:04:24', '2026-11-07 09:04:26', NULL, NULL, NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (18, 'STEP_2118875723862249472', 'SYS-630FBB82', 1, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-12-01', 'B02-01-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723862249472', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:37', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723862249472\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-12-01\",\"targetCode\":\"B02-01-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (19, 'STEP_2118875723967107072', 'SYS-630FBB82', 2, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-19-01', 'B02-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723967107072', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:39', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723967107072\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"targetCode\":\"B02-01-22-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (20, 'STEP_2118875723971301376', 'SYS-630FBB82', 3, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-22-01', 'B02-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723971301376', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:42', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723971301376\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-22-01\",\"targetCode\":\"B02-01-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (21, 'STEP_2118875723971301377', 'SYS-630FBB82', 4, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-24-01', 'B02-01-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723971301377', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:44', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723971301377\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-24-01\",\"targetCode\":\"B02-01-25-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (22, 'STEP_2118875723971301378', 'SYS-630FBB82', 5, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-25-01', 'B02-01-27-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723971301378', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:47', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723971301378\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-25-01\",\"targetCode\":\"B02-01-27-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (23, 'STEP_2118875723971301379', 'SYS-630FBB82', 6, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-27-01', 'B02-01-28-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118875723971301379', 'DONE', NULL, '2026-11-07 09:18:34', '2026-11-07 09:18:49', NULL, NULL, '{\"batchNumber\":\"STEP_2118875723971301379\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-27-01\",\"targetCode\":\"B02-01-28-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (24, 'STEP_2118876094307373056', 'SYS-4BE75599', 1, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B02-01-28-01', 'B02-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118876094307373056', 'DONE', NULL, '2026-11-07 09:20:02', '2026-11-07 09:20:05', NULL, NULL, '{\"batchNumber\":\"STEP_2118876094307373056\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-28-01\",\"targetCode\":\"B02-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (25, 'STEP_2118876094315761664', 'SYS-4BE75599', 2, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B02-01-20-01', 'B03-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118876094315761664', 'DONE', NULL, '2026-11-07 09:20:02', '2026-11-07 09:20:08', NULL, NULL, '{\"batchNumber\":\"STEP_2118876094315761664\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-20-01\",\"targetCode\":\"B03-02-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (26, 'STEP_2118876094319955968', 'SYS-4BE75599', 3, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B03-02-20-01', 'B03-01-13-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118876094319955968', 'DONE', NULL, '2026-11-07 09:20:02', '2026-11-07 09:20:10', NULL, NULL, '{\"batchNumber\":\"STEP_2118876094319955968\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-20-01\",\"targetCode\":\"B03-01-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (27, 'STEP_2118876094319955969', 'SYS-4BE75599', 4, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B03-01-13-01', 'B02-01-11-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118876094319955969', 'DONE', NULL, '2026-11-07 09:20:02', '2026-11-07 09:20:13', NULL, NULL, '{\"batchNumber\":\"STEP_2118876094319955969\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-13-01\",\"targetCode\":\"B02-01-11-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (28, 'STEP_2118876427024732160', 'SYS-44F60CBD', 1, 'VEHICLE_MOVE', NULL, '潜伏AGV', 'B02-01-11-01', 'B01-02-17-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118876427024732160', 'DONE', NULL, '2026-11-07 09:21:22', '2026-11-07 09:21:24', NULL, NULL, '{\"batchNumber\":\"STEP_2118876427024732160\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-11-01\",\"targetCode\":\"B01-02-17-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (29, 'STEP_2118877831827165184', 'SYS-2D9F07C1', 1, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B01-02-17-01', 'B01-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118877831827165184', 'DONE', NULL, '2026-11-07 09:26:57', '2026-11-07 09:26:59', NULL, NULL, '{\"batchNumber\":\"STEP_2118877831827165184\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-17-01\",\"targetCode\":\"B01-02-21-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (30, 'STEP_2118877831835553792', 'SYS-2D9F07C1', 2, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B01-02-21-01', 'B01-02-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118877831835553792', 'DONE', NULL, '2026-11-07 09:26:57', '2026-11-07 09:27:02', NULL, NULL, '{\"batchNumber\":\"STEP_2118877831835553792\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-21-01\",\"targetCode\":\"B01-02-25-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (31, 'STEP_2118877831835553793', 'SYS-2D9F07C1', 3, 'VEHICLE_MOVE', NULL, '搬运AGV', 'B01-02-25-01', 'B01-02-28-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118877831835553793', 'DONE', NULL, '2026-11-07 09:26:57', '2026-11-07 09:27:04', NULL, NULL, '{\"batchNumber\":\"STEP_2118877831835553793\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-25-01\",\"targetCode\":\"B01-02-28-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (32, 'STEP_2118878151860948992', 'SYS-617255BB', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-28-01', 'B01-02-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118878151860948992', 'DONE', NULL, '2026-11-07 09:28:13', '2026-11-07 09:28:15', NULL, NULL, '{\"batchNumber\":\"STEP_2118878151860948992\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-28-01\",\"targetCode\":\"B01-02-25-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (33, 'STEP_2118878196995854336', 'SYS-FE5CEE42', 1, 'VEHICLE_MOVE', NULL, 'LATENT', 'B01-02-25-01', 'B02-02-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118878196995854336', 'DONE', NULL, '2026-11-07 09:28:24', '2026-11-07 09:28:26', NULL, NULL, '{\"batchNumber\":\"STEP_2118878196995854336\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-25-01\",\"targetCode\":\"B02-02-22-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (34, 'STEP_2118879530809692160', 'SYS-74D27172', 1, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-02-22-01', 'B01-02-17-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118879530809692160', 'DONE', NULL, '2026-11-07 09:33:42', '2026-11-07 09:33:44', NULL, NULL, '{\"batchNumber\":\"STEP_2118879530809692160\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-22-01\",\"targetCode\":\"B01-02-17-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (35, 'STEP_2118879530813886464', 'SYS-74D27172', 2, 'VEHICLE_MOVE', NULL, 'LATENT', 'B01-02-17-01', 'B02-01-14-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118879530813886464', 'DONE', NULL, '2026-11-07 09:33:42', '2026-11-07 09:33:47', NULL, NULL, '{\"batchNumber\":\"STEP_2118879530813886464\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-17-01\",\"targetCode\":\"B02-01-14-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (36, 'STEP_2118879598967132160', 'SYS-04E81174', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-14-01', 'B02-02-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118879598967132160', 'DONE', NULL, '2026-11-07 09:33:58', '2026-11-07 09:34:01', NULL, NULL, '{\"batchNumber\":\"STEP_2118879598967132160\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-14-01\",\"targetCode\":\"B02-02-24-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (37, 'STEP_2118879598967132161', 'SYS-04E81174', 2, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-24-01', 'B03-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118879598967132161', 'DONE', NULL, '2026-11-07 09:33:58', '2026-11-07 09:34:03', NULL, NULL, '{\"batchNumber\":\"STEP_2118879598967132161\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-24-01\",\"targetCode\":\"B03-02-20-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (38, 'STEP_2118883480761929728', 'SYS-674D8706', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B03-02-20-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118883480761929728', 'DONE', NULL, '2026-11-07 09:49:23', '2026-11-07 09:49:33', NULL, NULL, '{\"batchNumber\":\"STEP_2118883480761929728\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-20-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (39, 'STEP_2118883678284288000', 'SYS-E4B0C906', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-001', 'B02-01-28-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118883678284288000', 'DONE', NULL, '2026-11-07 09:50:11', '2026-11-07 09:50:21', NULL, NULL, '{\"batchNumber\":\"STEP_2118883678284288000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-001\",\"targetCode\":\"B02-01-28-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (40, 'STEP_2118883830415888384', 'SYS-6A414999', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-28-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118883830415888384', 'DONE', NULL, '2026-11-07 09:50:47', '2026-11-07 09:50:57', NULL, NULL, '{\"batchNumber\":\"STEP_2118883830415888384\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-28-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (41, 'STEP_2118886476413538304', 'SYS-27713978', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-001', 'B02-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118886476413538304', 'DONE', NULL, '2026-11-07 10:01:18', '2026-11-07 10:01:27', NULL, NULL, '{\"batchNumber\":\"STEP_2118886476413538304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-001\",\"targetCode\":\"B02-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (42, 'STEP_2118886583309570048', 'SYS-40BAA06F', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-27-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118886583309570048', 'DONE', NULL, '2026-11-07 10:01:43', '2026-11-07 10:01:53', NULL, NULL, '{\"batchNumber\":\"STEP_2118886583309570048\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-27-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (43, 'STEP_2118957992161447936', 'SYS-0E042561', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-18-01', 'OUT-002', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118957992161447936', 'DONE', NULL, '2026-11-07 14:45:28', '2026-11-07 14:45:39', NULL, NULL, '{\"batchNumber\":\"STEP_2118957992161447936\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-18-01\",\"targetCode\":\"OUT-002\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (44, 'STEP_2118958063984709632', 'SYS-47470D97', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-16-01', 'OUT-003', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118958063984709632', 'DONE', NULL, '2026-11-07 14:45:45', '2026-11-07 14:45:55', NULL, NULL, '{\"batchNumber\":\"STEP_2118958063984709632\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-16-01\",\"targetCode\":\"OUT-003\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (45, 'STEP_2118977527555952640', 'SYS-3431344A', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-15-01', 'B02-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118977527555952640', 'DONE', NULL, '2026-11-07 16:03:06', '2026-11-07 16:03:09', NULL, NULL, '{\"batchNumber\":\"STEP_2118977527555952640\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-15-01\",\"targetCode\":\"B02-01-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (46, 'STEP_2118978162183507968', 'SYS-E4DB65D1', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-24-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978162183507968', 'DONE', NULL, '2026-11-07 16:05:37', '2026-11-07 16:05:47', NULL, NULL, '{\"batchNumber\":\"STEP_2118978162183507968\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-24-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (47, 'STEP_2118978221293834240', 'SYS-ECF9D1F7', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-001', 'B01-02-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978221293834240', 'DONE', NULL, '2026-11-07 16:05:51', '2026-11-07 16:06:01', NULL, NULL, '{\"batchNumber\":\"STEP_2118978221293834240\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-001\",\"targetCode\":\"B01-02-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (48, 'STEP_2118978296782917632', 'SYS-0CC1CEA0', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-32-01', 'B03-01-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978296782917632', 'DONE', NULL, '2026-11-07 16:06:09', '2026-11-07 16:06:12', NULL, NULL, '{\"batchNumber\":\"STEP_2118978296782917632\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-32-01\",\"targetCode\":\"B03-01-21-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (49, 'STEP_2118978561221201920', 'SYS-AE2BB5A3', 1, 'VEHICLE_MOVE', NULL, 'LATENT', 'B03-01-21-01', 'B02-02-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201920', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:15', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201920\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-21-01\",\"targetCode\":\"B02-02-24-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (50, 'STEP_2118978561221201921', 'SYS-AE2BB5A3', 2, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-02-24-01', 'B02-01-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201921', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:17', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201921\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-24-01\",\"targetCode\":\"B02-01-21-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (51, 'STEP_2118978561221201922', 'SYS-AE2BB5A3', 3, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-01-21-01', 'B02-01-12-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201922', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:20', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201922\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-21-01\",\"targetCode\":\"B02-01-12-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (52, 'STEP_2118978561221201923', 'SYS-AE2BB5A3', 4, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-01-12-01', 'B02-01-17-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201923', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:22', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201923\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-12-01\",\"targetCode\":\"B02-01-17-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (53, 'STEP_2118978561221201924', 'SYS-AE2BB5A3', 5, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-01-17-01', 'B02-01-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201924', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:25', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201924\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-17-01\",\"targetCode\":\"B02-01-19-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (54, 'STEP_2118978561221201925', 'SYS-AE2BB5A3', 6, 'VEHICLE_MOVE', NULL, 'LATENT', 'B02-01-19-01', 'B02-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2118978561221201925', 'DONE', NULL, '2026-11-07 16:07:12', '2026-11-07 16:07:27', NULL, NULL, '{\"batchNumber\":\"STEP_2118978561221201925\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"targetCode\":\"B02-01-20-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (55, 'STEP_2125397864258605056', 'SYS-C0AEBD9C', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B01-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125397864258605056', 'DONE', NULL, '2026-11-25 09:15:13', '2026-11-25 09:15:23', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125397864258605056\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B01-02-26-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (56, 'STEP_2125398551310766080', 'SYS-E1BA8537', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B02-02-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125398551310766080', 'DONE', NULL, '2026-11-25 09:17:57', '2026-11-25 09:18:07', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125398551310766080\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B02-02-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (57, 'STEP_2125400329955708928', 'SYS-E7BBD7F9', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B03-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125400329955708928', 'DONE', NULL, '2026-11-25 09:25:01', '2026-11-25 09:25:11', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125400329955708928\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B03-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (58, 'STEP_2125422846560833536', 'SYS-55A5B8A7', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B02-01-13-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125422846560833536', 'DONE', NULL, '2026-11-25 10:54:30', '2026-11-25 10:54:40', 'admin', 'system', '{\"batchNumber\":\"STEP_2125422846560833536\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B02-01-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (59, 'STEP_2125424684228022272', 'SYS-EAF792E5', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B01-02-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125424684228022272', 'DONE', NULL, '2026-11-25 11:01:48', '2026-11-25 11:01:58', 'admin', 'system', '{\"batchNumber\":\"STEP_2125424684228022272\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B01-02-25-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (60, 'STEP_2125424723377655808', 'SYS-0AB25B3B', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-004', 'B01-02-03-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125424723377655808', 'DONE', NULL, '2026-11-25 11:01:57', '2026-11-25 11:02:07', 'admin', 'system', '{\"batchNumber\":\"STEP_2125424723377655808\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-004\",\"targetCode\":\"B01-02-03-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (61, 'STEP_2125835133243232256', 'SYS-593AEEE7', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-12-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125835133243232256', 'DONE', NULL, '2026-11-26 14:12:47', '2026-11-26 14:12:57', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125835133243232256\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-12-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (62, 'STEP_2125835349908393984', 'SYS-95D30A3C', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-001', 'B02-01-10-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125835349908393984', 'DONE', NULL, '2026-11-26 14:13:38', '2026-11-26 14:14:14', 'xucong', 'xucong', '{\"batchNumber\":\"STEP_2125835349908393984\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-001\",\"targetCode\":\"B02-01-10-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (63, 'STEP_2125835518766878720', 'SYS-9CCE13D6', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-10-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125835518766878720', 'DONE', NULL, '2026-11-26 14:14:18', '2026-11-26 14:17:26', 'xucong', 'xucong', '{\"batchNumber\":\"STEP_2125835518766878720\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-10-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', NULL, 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (64, 'STEP_2125835828944048128', 'SYS-3F4236D1', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-14-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125835828944048128', 'CANCELLED', '任务已取消', '2026-11-26 14:15:32', '2026-11-26 14:17:21', 'xucong', 'xucong', '{\"batchNumber\":\"STEP_2125835828944048128\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-14-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', NULL, 0, NULL, 0, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (65, 'STEP_2125836184306454528', 'SYS-7CC99E0D', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-20-01', 'B02-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125836184306454528', 'DONE', NULL, '2026-11-26 14:16:57', '2026-11-26 14:17:00', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125836184306454528\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-20-01\",\"targetCode\":\"B02-02-23-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (66, 'STEP_2125836329551007744', 'SYS-A597A5B1', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-14-01', 'OUT-002', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125836329551007744', 'DONE', NULL, '2026-11-26 14:17:32', '2026-11-26 14:17:42', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125836329551007744\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-14-01\",\"targetCode\":\"OUT-002\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (67, 'STEP_2125844939651813376', 'SYS-FBE79A4F', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-02-23-01', 'B01-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125844939651813376', 'DONE', NULL, '2026-11-26 14:51:45', '2026-11-26 14:51:47', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125844939651813376\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-23-01\",\"targetCode\":\"B01-02-20-01\",\"robotId\":\"CARRY-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (68, 'STEP_2125857169680240640', 'SYS-F192A8A3', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-20-01', 'OUT-003', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125857169680240640', 'DONE', NULL, '2026-11-26 15:40:20', '2026-11-26 15:40:30', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125857169680240640\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-20-01\",\"targetCode\":\"OUT-003\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (69, 'STEP_2125857293751947264', 'SYS-28CB6177', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-09-01', 'OUT-001', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125857293751947264', 'DONE', NULL, '2026-11-26 15:40:50', '2026-11-26 15:41:00', 'xucong', 'system', '{\"batchNumber\":\"STEP_2125857293751947264\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-09-01\",\"targetCode\":\"OUT-001\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (71, 'STEP_2125857293756141569', 'SYS-28CB6177', 3, 'SIGNAL_WRITE', '{\"device\":\"SIM-PLC-01\",\"tag\":\"ready\",\"value\":\"1\",\"pulseMs\":500,\"verify\":true}', NULL, 'OUT-001', 'OUT-001', NULL, NULL, NULL, NULL, NULL, 'DONE', NULL, '2026-11-26 15:40:50', '2026-11-26 16:10:22', 'xucong', 'system', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (76, 'STEP_2125864233546682368', 'SYS-28CB6177', 2, 'SIGNAL_WAIT', '{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"1\",\"mode\":\"LEVEL\",\"fanout\":false,\"timeout\":\"PT1M\",\"onTimeout\":\"SUSPEND\"}', NULL, 'OUT-001', 'OUT-001', NULL, NULL, NULL, NULL, NULL, 'DONE', NULL, '2026-11-26 16:08:25', '2026-11-26 16:10:22', 'admin', 'system', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (78, 'STEP_2125864777778597888', 'SYS-2D061E30', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B01-02-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125864777778597888', 'DONE', NULL, '2026-11-26 16:10:34', '2026-11-26 16:10:53', 'admin', 'system', '{\"batchNumber\":\"STEP_2125864777778597888\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B01-02-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (80, 'STEP_2125864892073381888', 'SYS-BBE1D737', 2, 'SIGNAL_WAIT', '{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"1\",\"mode\":\"LEVEL\",\"fanout\":false,\"timeout\":\"PT1M\",\"onTimeout\":\"SUSPEND\"}', NULL, 'OUT-002', 'OUT-002', NULL, NULL, NULL, NULL, NULL, 'CANCELLED', '前置步骤 #1 已补偿，本步骤自动取消', '2026-11-26 16:11:02', '2026-11-26 16:22:49', 'admin', 'admin', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (81, 'STEP_2125864892073381889', 'SYS-BBE1D737', 3, 'SIGNAL_WRITE', '{\"device\":\"SIM-PLC-01\",\"tag\":\"ready\",\"value\":\"1\",\"pulseMs\":500,\"verify\":true}', NULL, 'OUT-002', 'OUT-002', NULL, NULL, NULL, NULL, NULL, 'CANCELLED', '前置步骤 #1 已补偿，本步骤自动取消', '2026-11-26 16:11:02', '2026-11-26 16:22:49', 'admin', 'admin', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (82, 'STEP_2125864899405025280', 'SYS-5FB20D54', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B01-02-24-01', 'OUT-003', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125864899405025280', 'DONE', 'RCS回调异常: status=6', '2026-11-26 16:11:03', '2026-11-26 16:11:33', 'admin', 'system', '{\"batchNumber\":\"STEP_2125864899405025280\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-24-01\",\"targetCode\":\"OUT-003\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (83, 'STEP_2125864899405025281', 'SYS-5FB20D54', 2, 'SIGNAL_WAIT', '{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"1\",\"mode\":\"LEVEL\",\"fanout\":false,\"timeout\":\"PT1M\",\"onTimeout\":\"SUSPEND\"}', NULL, 'OUT-003', 'OUT-003', NULL, NULL, NULL, NULL, NULL, 'DONE', '门禁拒绝: 源位存在未关闭异常单: OUT-003', '2026-11-26 16:11:03', '2026-11-26 16:16:51', 'admin', 'system', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (84, 'STEP_2125864899405025282', 'SYS-5FB20D54', 3, 'SIGNAL_WRITE', '{\"device\":\"SIM-PLC-01\",\"tag\":\"ready\",\"value\":\"1\",\"pulseMs\":500,\"verify\":true}', NULL, 'OUT-003', 'OUT-003', NULL, NULL, NULL, NULL, NULL, 'DONE', NULL, '2026-11-26 16:11:03', '2026-11-26 16:16:51', 'admin', 'system', NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (85, 'STEP_2125866268530708480', 'SYS-BBE1D737', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'B02-01-12-01', 'OUT-002', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125866268530708480', 'COMPENSATED', 'RCS回调已取消: status=5', '2026-11-26 16:16:30', '2026-11-26 16:22:49', 'admin', 'admin', '{\"batchNumber\":\"STEP_2125866268530708480\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-12-01\",\"targetCode\":\"OUT-002\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 5, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (86, 'STEP_2125869224260931584', 'SYS-A8D3EC6D', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-001', 'B01-02-06-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125869224260931584', 'DONE', 'RCS回调异常: status=6', '2026-11-26 16:28:14', '2026-11-26 16:28:53', 'admin', 'system', '{\"batchNumber\":\"STEP_2125869224260931584\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-001\",\"targetCode\":\"B01-02-06-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (87, 'STEP_2125869239364620288', 'SYS-DF09D544', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-002', 'B03-02-15-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125869239364620288', 'DONE', 'RCS回调异常: status=6', '2026-11-26 16:28:18', '2026-11-26 16:28:39', 'admin', 'system', '{\"batchNumber\":\"STEP_2125869239364620288\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-002\",\"targetCode\":\"B03-02-15-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` (`id`, `step_id`, `task_no`, `step_no`, `step_kind`, `step_config`, `step_type`, `from_position`, `to_position`, `expect_from_state`, `expect_to_state`, `after_from_state`, `after_to_state`, `agv_command_id`, `status`, `fail_reason`, `create_time`, `update_time`, `create_by`, `update_by`, `request_data`, `response_data`, `agv_status`, `pallet_code`, `pickup_completed`, `storage_aisle_code`, `assigned_agv_id`, `max_height`) VALUES (88, 'STEP_2125869249657442304', 'SYS-20115935', 1, 'VEHICLE_MOVE', NULL, 'CARRY', 'OUT-003', 'B02-01-27-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2125869249657442304', 'COMPENSATED', 'RCS回调已取消: status=5', '2026-11-26 16:28:21', '2026-11-26 16:28:40', 'admin', 'admin', '{\"batchNumber\":\"STEP_2125869249657442304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"OUT-003\",\"targetCode\":\"B02-01-27-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 5, NULL, 1, '02', NULL, NULL);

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
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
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
  `zone_category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域大类: BUFFER(缓存区) / DOCK(接驳位) / CONVEYOR(输送线) / STORAGE(存储区)',
  `allowed_states` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED' COMMENT '允许的状态列表(逗号分隔)',
  `sort_order` int(11) NULL DEFAULT 0 COMMENT '排序权重',
  `enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0),
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0),
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_zone_code`(`zone_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位区域类型配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_zone_type
-- ----------------------------
INSERT INTO `t_zone_type` VALUES (1, 'INBOUND_BUFFER', '入库缓存区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 1, 1, '2026-06-21 13:23:49', '2026-06-21 13:23:49', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (2, 'OUTBOUND_BUFFER', '出库缓存区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 2, 1, '2026-06-21 13:23:49', '2026-06-21 13:23:49', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (3, 'DOCK', '接驳位', 'DOCK', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 4, 1, '2026-06-21 13:23:49', '2026-07-05 12:32:40', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (4, 'STORAGE', '存储区', 'STORAGE', 'FREE,HAS_RACK_GOODS,LOCKED', 5, 1, '2026-06-21 13:23:49', '2026-07-05 12:32:40', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (5, 'OUTBOUND_RACK_BUFFER', '出库空架缓存区', 'BUFFER', 'HAS_RACK,HAS_RACK_GOODS,LOCKED', 3, 1, '2026-07-05 12:32:40', '2026-07-05 12:32:40', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (6, 'ABNORMAL_AREA', '异常区', 'BUFFER', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 9, 1, '2026-11-16 10:00:00', '2026-11-16 10:00:00', NULL, NULL);
INSERT INTO `t_zone_type` VALUES (7, 'CONVEYOR', '输送线区', 'CONVEYOR', 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED', 6, 1, '2026-12-03 10:00:00', '2026-12-03 10:00:00', NULL, NULL);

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

-- ----------------------------
-- 地堆 LIFO 倒库链字段扩展（建库后统一追加，避免破坏上方历史 INSERT）
-- ----------------------------
ALTER TABLE `t_location`
  ADD COLUMN `lane_code` varchar(32) NULL DEFAULT NULL COMMENT '物理通道/列号（地堆 LIFO）',
  ADD COLUMN `stack_code` varchar(32) NULL DEFAULT NULL COMMENT 'LIFO栈编码',
  ADD COLUMN `depth_index` int(11) NULL DEFAULT NULL COMMENT '栈内深度：1=最里，数字越大越外',
  ADD UNIQUE INDEX `uk_lifo_stack_depth_layer` (`stack_code`, `depth_index`, `layer_no`),
  ADD INDEX `idx_lane_stack` (`lane_code`, `stack_code`);

ALTER TABLE `t_task_plan`
  ADD COLUMN `chain_no` varchar(64) NULL DEFAULT NULL COMMENT '任务链编号：LIFO 倒库链使用',
  ADD INDEX `idx_chain_no` (`chain_no`);

ALTER TABLE `t_task_step`
  ADD COLUMN `chain_no` varchar(64) NULL DEFAULT NULL COMMENT '任务链编号：LIFO 倒库链使用',
  ADD COLUMN `seq_no` int(11) NULL DEFAULT NULL COMMENT '链内步骤序号',
  ADD COLUMN `step_role` varchar(32) NULL DEFAULT NULL COMMENT '步骤角色：REHANDLE_OUT/TARGET_MOVE/REHANDLE_BACK/INBOUND/MOVE',
  ADD INDEX `idx_chain_seq` (`chain_no`, `seq_no`);

-- ----------------------------
-- 库位版本管控（建库后追加，与 scripts/sql/upgrade-location-version.sql 同源）
-- ----------------------------
DROP TABLE IF EXISTS `t_location_version`;
CREATE TABLE `t_location_version`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `warehouse_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '仓库编码（版本身份，唯一）；__PRE_SWITCH__ 为内部切换前现场快照，不出现在版本列表',
  `warehouse_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '仓库名称',
  `description` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '备注；内部快照保存原仓库编码，供回退恢复 active',
  `snapshot_json` longtext CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '库位布局快照 JSON（只含布局字段，不含锁/托盘码）',
  `location_count` int(11) NOT NULL DEFAULT 0 COMMENT '快照内库位数量',
  `active` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否当前生效版本（同一时间只有一个）',
  `pending` tinyint(1) NOT NULL DEFAULT 0 COMMENT '当前生效版本是否有新上传待生效',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `create_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '创建人',
  `update_by` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '更新人',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_warehouse_code`(`warehouse_code`) USING BTREE,
  INDEX `idx_active`(`active`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位版本（仓库布局快照）' ROW_FORMAT = Dynamic;

SET FOREIGN_KEY_CHECKS = 1;
