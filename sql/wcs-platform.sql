/*
 Navicat Premium Data Transfer

 Source Server         : 8.130.23.105
 Source Server Type    : MySQL
 Source Server Version : 80045
 Source Host           : 8.130.23.105:3306
 Source Schema         : wcs-platform

 Target Server Type    : MySQL
 Target Server Version : 80045
 File Encoding         : 65001

 Date: 25/08/2026 17:59:39
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for sequence
-- ----------------------------
DROP TABLE IF EXISTS `sequence`;
CREATE TABLE `sequence`  (
  `NAME` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `current_value` int(0) NOT NULL,
  `increment` int(0) NOT NULL DEFAULT 1,
  PRIMARY KEY (`NAME`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '生成唯一单号表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of sequence
-- ----------------------------
INSERT INTO `sequence` VALUES ('seq_auto_num', 3, 1);

-- ----------------------------
-- Table structure for t_aisle_dock_config
-- ----------------------------
DROP TABLE IF EXISTS `t_aisle_dock_config`;
CREATE TABLE `t_aisle_dock_config`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT,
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
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `api_path` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '接口路径，如 /api/wms/tasks/inbound',
  `api_desc` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '接口描述，如 \"接收入库任务\"',
  `request_body` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求体JSON',
  `response_body` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '响应体JSON',
  `success` tinyint(1) NULL DEFAULT 0 COMMENT '是否成功：0=失败 1=成功',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '错误信息（失败时填充）',
  `duration_ms` int(0) NULL DEFAULT NULL COMMENT '耗时（毫秒）',
  `create_time` datetime(0) NULL DEFAULT NULL COMMENT '调用时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE,
  INDEX `idx_api_path`(`api_path`) USING BTREE,
  INDEX `idx_success`(`success`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 140 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口调用日志（WMS + RCS）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_api_log
-- ----------------------------
INSERT INTO `t_api_log` VALUES (60, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"S0000001\",\"palletCode\":\"250207000378\"}', '{\"error\":\"绑定失败: 仓位 S0000001 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 S0000001 不存在或状态不是 HAS_RACK', 5, '2026-08-24 13:09:53');
INSERT INTO `t_api_log` VALUES (61, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-13-01\",\"palletCode\":\"250207000378\"}', '{\"error\":\"绑定失败: 仓位 B04-02-13-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-13-01 不存在或状态不是 HAS_RACK', 12, '2026-08-24 13:58:30');
INSERT INTO `t_api_log` VALUES (62, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-13-01\",\"palletCode\":\"250207000378\"}', '{\"error\":\"绑定失败: 仓位 B04-02-13-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-13-01 不存在或状态不是 HAS_RACK', 1, '2026-08-24 13:58:55');
INSERT INTO `t_api_log` VALUES (63, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 115, '2026-08-24 13:59:38');
INSERT INTO `t_api_log` VALUES (64, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000166\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 107, '2026-08-25 10:27:36');
INSERT INTO `t_api_log` VALUES (65, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000166\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 80, '2026-08-25 10:27:42');
INSERT INTO `t_api_log` VALUES (66, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000166\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 90, '2026-08-25 10:27:48');
INSERT INTO `t_api_log` VALUES (67, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"TEST00001\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 2, '2026-08-25 10:30:21');
INSERT INTO `t_api_log` VALUES (68, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000166\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000166\",\"taskNo\":\"INS260825000166\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 707, '2026-08-25 10:33:26');
INSERT INTO `t_api_log` VALUES (69, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 84, '2026-08-25 10:35:37');
INSERT INTO `t_api_log` VALUES (70, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 75, '2026-08-25 10:35:47');
INSERT INTO `t_api_log` VALUES (71, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 73, '2026-08-25 10:36:05');
INSERT INTO `t_api_log` VALUES (72, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"TEST00001\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-25 10:38:29');
INSERT INTO `t_api_log` VALUES (73, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"TEST00001\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-25 10:38:34');
INSERT INTO `t_api_log` VALUES (74, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"demoData\"}', '{\"error\":\"绑定失败: 仓位 demoData 不存在或状态不是 FREE\"}', 0, '绑定失败: 仓位 demoData 不存在或状态不是 FREE', 0, '2026-08-25 11:01:52');
INSERT INTO `t_api_log` VALUES (75, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 96, '2026-08-25 11:03:26');
INSERT INTO `t_api_log` VALUES (76, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 133, '2026-08-25 11:08:01');
INSERT INTO `t_api_log` VALUES (77, '/api/wms/positions/unbind-rack', '空架解绑仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 133, '2026-08-25 11:08:10');
INSERT INTO `t_api_log` VALUES (78, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-25 11:16:49');
INSERT INTO `t_api_log` VALUES (79, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-25 11:16:58');
INSERT INTO `t_api_log` VALUES (80, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-25 11:17:02');
INSERT INTO `t_api_log` VALUES (81, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 321, '2026-08-25 11:17:13');
INSERT INTO `t_api_log` VALUES (82, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 108, '2026-08-25 11:17:38');
INSERT INTO `t_api_log` VALUES (83, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 117, '2026-08-25 11:17:45');
INSERT INTO `t_api_log` VALUES (84, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 136, '2026-08-25 11:17:55');
INSERT INTO `t_api_log` VALUES (85, '/api/wms/positions/unbind-rack', '空架解绑仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 125, '2026-08-25 11:17:59');
INSERT INTO `t_api_log` VALUES (86, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 2, '2026-08-25 11:20:01');
INSERT INTO `t_api_log` VALUES (87, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 113, '2026-08-25 11:20:24');
INSERT INTO `t_api_log` VALUES (88, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 72, '2026-08-25 11:23:30');
INSERT INTO `t_api_log` VALUES (89, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 133, '2026-08-25 11:24:19');
INSERT INTO `t_api_log` VALUES (90, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 68, '2026-08-25 11:24:31');
INSERT INTO `t_api_log` VALUES (91, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 158, '2026-08-25 11:24:36');
INSERT INTO `t_api_log` VALUES (92, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000167\",\"taskNo\":\"INS260825000167\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 1391, '2026-08-25 11:24:45');
INSERT INTO `t_api_log` VALUES (93, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000167\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000167', 0, '2026-08-25 11:25:58');
INSERT INTO `t_api_log` VALUES (94, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000167\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000167\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000167', 0, '2026-08-25 11:26:16');
INSERT INTO `t_api_log` VALUES (95, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000168\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 68, '2026-08-25 11:27:03');
INSERT INTO `t_api_log` VALUES (96, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 157, '2026-08-25 11:27:17');
INSERT INTO `t_api_log` VALUES (97, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000168\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000168\",\"taskNo\":\"INS260825000168\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 489, '2026-08-25 11:27:27');
INSERT INTO `t_api_log` VALUES (98, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 114, '2026-08-25 11:28:54');
INSERT INTO `t_api_log` VALUES (99, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 103, '2026-08-25 11:29:01');
INSERT INTO `t_api_log` VALUES (100, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000169\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 86, '2026-08-25 13:06:44');
INSERT INTO `t_api_log` VALUES (101, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 432, '2026-08-25 13:07:03');
INSERT INTO `t_api_log` VALUES (102, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000169\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000169\",\"taskNo\":\"INS260825000169\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 1749, '2026-08-25 13:07:17');
INSERT INTO `t_api_log` VALUES (103, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 114, '2026-08-25 13:19:45');
INSERT INTO `t_api_log` VALUES (104, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000170\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000170\",\"taskNo\":\"INS260825000170\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 590, '2026-08-25 13:20:40');
INSERT INTO `t_api_log` VALUES (105, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000171\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000171\",\"taskNo\":\"INS260825000171\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 545, '2026-08-25 13:23:52');
INSERT INTO `t_api_log` VALUES (106, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000171\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000171\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000171', 67, '2026-08-25 13:26:48');
INSERT INTO `t_api_log` VALUES (107, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000171\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000171\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000171', 92, '2026-08-25 13:27:26');
INSERT INTO `t_api_log` VALUES (108, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000172\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000172\",\"taskNo\":\"INS260825000172\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 576, '2026-08-25 13:27:36');
INSERT INTO `t_api_log` VALUES (109, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000173\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000173\",\"taskNo\":\"INS260825000173\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 560, '2026-08-25 13:33:09');
INSERT INTO `t_api_log` VALUES (110, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000174\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000174\",\"taskNo\":\"INS260825000174\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 611, '2026-08-25 13:35:05');
INSERT INTO `t_api_log` VALUES (111, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000175\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000175\",\"taskNo\":\"INS260825000175\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 958, '2026-08-25 13:36:18');
INSERT INTO `t_api_log` VALUES (112, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000175\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000175\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000175', 83, '2026-08-25 13:39:37');
INSERT INTO `t_api_log` VALUES (113, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000175\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000175\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000175', 119, '2026-08-25 13:50:11');
INSERT INTO `t_api_log` VALUES (114, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000175\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260825000175\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260825000175', 111, '2026-08-25 13:50:34');
INSERT INTO `t_api_log` VALUES (115, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000176\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000176\",\"taskNo\":\"INS260825000176\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 648, '2026-08-25 13:51:40');
INSERT INTO `t_api_log` VALUES (116, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 8, '2026-08-25 14:41:03');
INSERT INTO `t_api_log` VALUES (117, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 111, '2026-08-25 14:41:18');
INSERT INTO `t_api_log` VALUES (118, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000177\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000177\",\"taskNo\":\"INS260825000177\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 735, '2026-08-25 14:41:31');
INSERT INTO `t_api_log` VALUES (119, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260825000177\"}', '{\"success\":true,\"message\":\"任务已取消: INS260825000177\",\"taskNo\":\"INS260825000177\",\"rcsResult\":\"accepted\",\"removedSteps\":0,\"rolledBackPositions\":2}', 1, NULL, 570, '2026-08-25 14:49:45');
INSERT INTO `t_api_log` VALUES (120, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000178\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000178\",\"taskNo\":\"INS260825000178\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 633, '2026-08-25 14:50:31');
INSERT INTO `t_api_log` VALUES (121, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260825000178\"}', '{\"success\":true,\"message\":\"任务已取消: INS260825000178\",\"taskNo\":\"INS260825000178\",\"rcsResult\":\"accepted\",\"removedSteps\":0,\"rolledBackPositions\":2}', 1, NULL, 546, '2026-08-25 14:50:50');
INSERT INTO `t_api_log` VALUES (122, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000179\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000179\",\"taskNo\":\"INS260825000179\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 588, '2026-08-25 14:59:51');
INSERT INTO `t_api_log` VALUES (123, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260825000179\"}', '{\"success\":false,\"message\":\"不允许取消: 步骤1已完成取货且任务已下发，无法取消\",\"taskNo\":\"INS260825000179\",\"reason\":\"NOT_CANCELABLE\"}', 1, NULL, 1, '2026-08-25 15:00:44');
INSERT INTO `t_api_log` VALUES (124, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-25 15:34:02');
INSERT INTO `t_api_log` VALUES (125, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 119, '2026-08-25 15:34:15');
INSERT INTO `t_api_log` VALUES (126, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000180\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000180\",\"taskNo\":\"INS260825000180\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 563, '2026-08-25 15:34:31');
INSERT INTO `t_api_log` VALUES (127, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 6, '2026-08-25 15:39:54');
INSERT INTO `t_api_log` VALUES (128, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 117, '2026-08-25 15:40:02');
INSERT INTO `t_api_log` VALUES (129, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 135, '2026-08-25 15:40:11');
INSERT INTO `t_api_log` VALUES (130, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000181\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-23-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 234, '2026-08-25 15:40:20');
INSERT INTO `t_api_log` VALUES (131, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000181\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000181\",\"taskNo\":\"INS260825000181\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 730, '2026-08-25 15:41:51');
INSERT INTO `t_api_log` VALUES (132, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-24-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 141, '2026-08-25 15:42:28');
INSERT INTO `t_api_log` VALUES (133, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 1, '2026-08-25 15:42:36');
INSERT INTO `t_api_log` VALUES (134, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 0, '2026-08-25 15:43:44');
INSERT INTO `t_api_log` VALUES (135, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 152, '2026-08-25 15:43:54');
INSERT INTO `t_api_log` VALUES (136, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260825000182\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000182\",\"taskNo\":\"INS260825000182\",\"taskType\":\"入库(含腾位)\",\"totalSteps\":3}', 1, NULL, 870, '2026-08-25 15:44:31');
INSERT INTO `t_api_log` VALUES (137, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 131, '2026-08-25 17:16:14');
INSERT INTO `t_api_log` VALUES (138, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000183\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260825000183\",\"taskNo\":\"INS260825000183\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 761, '2026-08-25 17:16:21');
INSERT INTO `t_api_log` VALUES (139, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260825000185\",\"fromCode\":\"S0301011\"}', '{\"error\":\"入库任务编排失败: 区间校验失败: S0301011→B01-01-01-01 与任务类型 入库 不匹配\"}', 0, '入库任务编排失败: 区间校验失败: S0301011→B01-01-01-01 与任务类型 入库 不匹配', 102, '2026-08-25 17:35:00');

-- ----------------------------
-- Table structure for t_audit_log
-- ----------------------------
DROP TABLE IF EXISTS `t_audit_log`;
CREATE TABLE `t_audit_log`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `operator` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'anonymous' COMMENT '操作人',
  `operate_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作类型: SAVE/DELETE/CONNECT/WRITE_VAR 等',
  `target_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标类型: DEVICE/VARIABLE/RULE/PRODUCT',
  `target_key` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标标识(设备编码/变量名等)',
  `target_id` bigint(0) NULL DEFAULT NULL COMMENT '目标ID',
  `description` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作描述',
  `request_params` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求参数(JSON, 最多2000字符)',
  `before_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '变更前数据(JSON)',
  `after_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '变更后数据(JSON, 最多1000字符)',
  `client_ip` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '客户端IP',
  `success` tinyint(0) NULL DEFAULT 1 COMMENT '是否成功: 0=失败 1=成功',
  `error_message` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '错误信息',
  `duration_ms` int(0) NULL DEFAULT 0 COMMENT '耗时(毫秒)',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_operator`(`operator`) USING BTREE,
  INDEX `idx_operate_type`(`operate_type`) USING BTREE,
  INDEX `idx_target_type`(`target_type`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 43 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '操作审计日志表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_audit_log
-- ----------------------------
INSERT INTO `t_audit_log` VALUES (1, 'anonymous', 'SAVE', 'DEVICE', NULL, NULL, '保存设备', '{\"entity\":{\"id\":null,\"deviceCode\":\"test\",\"deviceName\":\"test\",\"ip\":\"localhost\",\"port\":102,\"rack\":0,\"slot\":1,\"plcType\":\"S7-1200\",\"protocol\":\"S7\",\"modbusUnitId\":1,\"connectTimeout\":3000,\"receiveTimeout\":3000,\"productCode\":\"\",\"groupName\":null,\"enabled\":true,\"remark\":\"\",\"createTime\":null,\"updateTime\":null}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 25, '2026-08-09 14:46:42');
INSERT INTO `t_audit_log` VALUES (2, 'anonymous', 'DELETE', 'DEVICE', NULL, NULL, '删除设备', '{\"deviceCode\":\"test\"}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-09 18:01:19');
INSERT INTO `t_audit_log` VALUES (3, 'anonymous', 'SAVE', 'DEVICE', NULL, NULL, '保存设备', '{\"entity\":{\"id\":null,\"deviceCode\":\"test001\",\"deviceName\":\"test001\",\"ip\":\"localhost\",\"port\":102,\"rack\":0,\"slot\":1,\"plcType\":\"S7-1200\",\"protocol\":\"S7\",\"modbusUnitId\":1,\"connectTimeout\":3000,\"receiveTimeout\":3000,\"productCode\":\"test01\",\"groupName\":null,\"enabled\":true,\"remark\":\"\",\"createTime\":null,\"updateTime\":null}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 12, '2026-08-09 18:01:48');
INSERT INTO `t_audit_log` VALUES (4, 'anonymous', 'WRITE', 'DEVICE', NULL, NULL, '手动写入PLC地址', '{\"body\":{\"deviceCode\":\"test001\",\"type\":\"BOOL\",\"value\":false,\"address\":\"DB20.DBX0.1\"}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 11, '2026-08-09 19:01:15');
INSERT INTO `t_audit_log` VALUES (5, 'anonymous', 'SAVE', 'DEVICE', NULL, NULL, '保存设备', '{\"entity\":{\"id\":null,\"deviceCode\":\"test002\",\"deviceName\":\"test002\",\"ip\":\"localhost\",\"port\":102,\"rack\":0,\"slot\":1,\"plcType\":\"S7-1200\",\"protocol\":\"MODBUS_IO\",\"modbusUnitId\":1,\"connectTimeout\":3000,\"receiveTimeout\":3000,\"productCode\":\"\",\"groupName\":null,\"enabled\":true,\"remark\":\"\",\"createTime\":null,\"updateTime\":null}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 7, '2026-08-09 19:40:19');
INSERT INTO `t_audit_log` VALUES (6, 'anonymous', 'DELETE', 'DEVICE', NULL, NULL, '删除设备', '{\"deviceCode\":\"test002\"}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2833, '2026-08-09 19:43:37');
INSERT INTO `t_audit_log` VALUES (7, 'anonymous', 'DELETE', 'DEVICE', NULL, NULL, '删除设备', '{\"deviceCode\":\"test001\"}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2, '2026-08-09 19:44:49');
INSERT INTO `t_audit_log` VALUES (8, 'anonymous', 'DELETE', 'VARIABLE', NULL, NULL, '删除变量', '{\"id\":1}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-08-09 19:44:52');
INSERT INTO `t_audit_log` VALUES (9, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 14, '2026-08-13 15:59:06');
INSERT INTO `t_audit_log` VALUES (10, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-13 15:59:14');
INSERT INTO `t_audit_log` VALUES (11, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 15:59:15');
INSERT INTO `t_audit_log` VALUES (12, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 16, '2026-08-13 16:00:08');
INSERT INTO `t_audit_log` VALUES (13, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:05:12');
INSERT INTO `t_audit_log` VALUES (14, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-13 16:05:37');
INSERT INTO `t_audit_log` VALUES (15, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:07:07');
INSERT INTO `t_audit_log` VALUES (16, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:21:53');
INSERT INTO `t_audit_log` VALUES (17, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-13 16:21:59');
INSERT INTO `t_audit_log` VALUES (18, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:22:18');
INSERT INTO `t_audit_log` VALUES (19, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-13 16:22:22');
INSERT INTO `t_audit_log` VALUES (20, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-13 16:24:54');
INSERT INTO `t_audit_log` VALUES (21, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:25:01');
INSERT INTO `t_audit_log` VALUES (22, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 8, '2026-08-13 16:26:01');
INSERT INTO `t_audit_log` VALUES (23, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-13 16:26:05');
INSERT INTO `t_audit_log` VALUES (24, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:26:08');
INSERT INTO `t_audit_log` VALUES (25, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:26:11');
INSERT INTO `t_audit_log` VALUES (26, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-13 16:26:15');
INSERT INTO `t_audit_log` VALUES (27, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 36, '2026-08-14 08:17:56');
INSERT INTO `t_audit_log` VALUES (28, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 15, '2026-08-14 09:14:23');
INSERT INTO `t_audit_log` VALUES (29, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-14 09:14:28');
INSERT INTO `t_audit_log` VALUES (30, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 7, '2026-08-14 09:14:39');
INSERT INTO `t_audit_log` VALUES (31, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 17, '2026-08-14 16:21:00');
INSERT INTO `t_audit_log` VALUES (32, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-14 16:21:14');
INSERT INTO `t_audit_log` VALUES (33, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-14 16:21:45');
INSERT INTO `t_audit_log` VALUES (34, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":250}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-14 16:24:16');
INSERT INTO `t_audit_log` VALUES (35, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":999}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-14 16:24:25');
INSERT INTO `t_audit_log` VALUES (36, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":20000}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-08-14 16:24:33');
INSERT INTO `t_audit_log` VALUES (37, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":5}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-08-14 16:24:39');
INSERT INTO `t_audit_log` VALUES (38, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":600}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 7, '2026-08-14 16:24:45');
INSERT INTO `t_audit_log` VALUES (39, 'anonymous', 'DELETE', 'VARIABLE', NULL, NULL, '删除变量', '{\"id\":25}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-18 16:32:17');
INSERT INTO `t_audit_log` VALUES (40, 'anonymous', 'DELETE', 'VARIABLE', NULL, NULL, '删除变量', '{\"id\":24}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-18 16:32:19');
INSERT INTO `t_audit_log` VALUES (41, 'anonymous', 'DELETE', 'VARIABLE', NULL, NULL, '删除变量', '{\"id\":23}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-08-18 16:32:21');
INSERT INTO `t_audit_log` VALUES (42, 'anonymous', 'DELETE', 'VARIABLE', NULL, NULL, '删除变量', '{\"id\":22}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-18 16:32:23');

-- ----------------------------
-- Table structure for t_custom_strategy
-- ----------------------------
DROP TABLE IF EXISTS `t_custom_strategy`;
CREATE TABLE `t_custom_strategy`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT,
  `strategy_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '策略唯一名称',
  `display_name` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '策略显示名称',
  `description` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '策略描述',
  `task_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '适用任务类型: INBOUND/OUTBOUND/REPLENISH/MOVE',
  `step_definitions` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT 'Step定义列表(JSON数组)',
  `enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0),
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0),
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_strategy_name`(`strategy_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '自定义策略表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_custom_strategy
-- ----------------------------

-- ----------------------------
-- Table structure for t_location
-- ----------------------------
DROP TABLE IF EXISTS `t_location`;
CREATE TABLE `t_location`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `location_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '库位编码',
  `zone_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域类型: INBOUND_BUFFER/OUTBOUND_BUFFER/OUTBOUND_RACK_BUFFER/DOCK/STORAGE',
  `aisle_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '巷道编号',
  `row_no` tinyint(0) NULL DEFAULT NULL COMMENT '排',
  `column_no` tinyint(0) NULL DEFAULT NULL COMMENT '列',
  `layer_no` tinyint(0) NULL DEFAULT NULL COMMENT '层',
  `state` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FREE' COMMENT '当前状态: FREE/HAS_RACK/HAS_RACK_GOODS/LOCKED',
  `locked_by_task` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '锁定任务编号(NULL=未锁)',
  `locked_at` bigint(0) NULL DEFAULT 0 COMMENT '锁定时间戳(毫秒)',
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
) ENGINE = InnoDB AUTO_INCREMENT = 8699 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位表(含巷道/层/侧维度)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location
-- ----------------------------
INSERT INTO `t_location` VALUES (7405, 'B01-01-01-01', 'STORAGE', '01', 1, 1, 1, 'HAS_RACK_GOODS', NULL, 0, NULL, '250207000378', '2026-08-07 10:34:50', '2026-08-25 17:16:25');
INSERT INTO `t_location` VALUES (7406, 'B01-01-01-02', 'STORAGE', '01', 1, 1, 2, 'FREE', NULL, 0, NULL, '250207000379', '2026-08-07 10:34:50', '2026-08-25 16:43:57');
INSERT INTO `t_location` VALUES (7407, 'B01-01-01-03', 'STORAGE', '01', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7408, 'B01-01-02-01', 'STORAGE', '01', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7409, 'B01-01-02-02', 'STORAGE', '01', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7410, 'B01-01-02-03', 'STORAGE', '01', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7411, 'B01-01-03-01', 'STORAGE', '01', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7412, 'B01-01-03-02', 'STORAGE', '01', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7413, 'B01-01-03-03', 'STORAGE', '01', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7414, 'B01-01-04-01', 'STORAGE', '01', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7415, 'B01-01-04-02', 'STORAGE', '01', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7416, 'B01-01-04-03', 'STORAGE', '01', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7417, 'B01-01-05-01', 'STORAGE', '01', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7418, 'B01-01-05-02', 'STORAGE', '01', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7419, 'B01-01-05-03', 'STORAGE', '01', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7420, 'B01-01-06-01', 'STORAGE', '01', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7421, 'B01-01-06-02', 'STORAGE', '01', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7422, 'B01-01-06-03', 'STORAGE', '01', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7423, 'B01-01-07-01', 'STORAGE', '01', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7424, 'B01-01-07-02', 'STORAGE', '01', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7425, 'B01-01-07-03', 'STORAGE', '01', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7426, 'B01-01-08-01', 'STORAGE', '01', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7427, 'B01-01-08-02', 'STORAGE', '01', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7428, 'B01-01-08-03', 'STORAGE', '01', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7429, 'B01-01-09-01', 'STORAGE', '01', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7430, 'B01-01-09-02', 'STORAGE', '01', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7431, 'B01-01-09-03', 'STORAGE', '01', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7432, 'B01-01-10-01', 'STORAGE', '01', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7433, 'B01-01-10-02', 'STORAGE', '01', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7434, 'B01-01-10-03', 'STORAGE', '01', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7435, 'B01-01-11-01', 'STORAGE', '01', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (7436, 'B01-01-11-02', 'STORAGE', '01', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (7437, 'B01-01-11-03', 'STORAGE', '01', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (7438, 'B01-01-12-01', 'STORAGE', '01', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7439, 'B01-01-12-02', 'STORAGE', '01', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7440, 'B01-01-12-03', 'STORAGE', '01', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7441, 'B01-01-13-01', 'STORAGE', '01', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7442, 'B01-01-13-02', 'STORAGE', '01', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7443, 'B01-01-13-03', 'STORAGE', '01', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7444, 'B01-01-14-01', 'STORAGE', '01', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7445, 'B01-01-14-02', 'STORAGE', '01', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7446, 'B01-01-14-03', 'STORAGE', '01', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7447, 'B01-01-15-01', 'STORAGE', '01', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-25 17:36:38');
INSERT INTO `t_location` VALUES (7448, 'B01-01-15-02', 'STORAGE', '01', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7449, 'B01-01-15-03', 'STORAGE', '01', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7450, 'B01-01-16-01', 'STORAGE', '01', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7451, 'B01-01-16-02', 'STORAGE', '01', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7452, 'B01-01-16-03', 'STORAGE', '01', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7453, 'B01-01-17-01', 'STORAGE', '01', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7454, 'B01-01-17-02', 'STORAGE', '01', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7455, 'B01-01-17-03', 'STORAGE', '01', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7456, 'B01-01-18-01', 'STORAGE', '01', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (7457, 'B01-01-18-02', 'STORAGE', '01', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (7458, 'B01-01-18-03', 'STORAGE', '01', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (7459, 'B01-01-19-01', 'STORAGE', '01', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7460, 'B01-01-19-02', 'STORAGE', '01', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7461, 'B01-01-19-03', 'STORAGE', '01', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7462, 'B01-01-20-01', 'STORAGE', '01', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 09:22:39');
INSERT INTO `t_location` VALUES (7463, 'B01-01-20-02', 'STORAGE', '01', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7464, 'B01-01-20-03', 'STORAGE', '01', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7465, 'B01-01-21-01', 'STORAGE', '01', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7466, 'B01-01-21-02', 'STORAGE', '01', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7467, 'B01-01-21-03', 'STORAGE', '01', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7468, 'B01-01-22-01', 'STORAGE', '01', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:18:08');
INSERT INTO `t_location` VALUES (7469, 'B01-01-22-02', 'STORAGE', '01', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7470, 'B01-01-22-03', 'STORAGE', '01', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7471, 'B01-01-23-01', 'STORAGE', '01', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (7472, 'B01-01-23-02', 'STORAGE', '01', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (7473, 'B01-01-23-03', 'STORAGE', '01', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (7474, 'B01-01-24-01', 'STORAGE', '01', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7475, 'B01-01-24-02', 'STORAGE', '01', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7476, 'B01-01-24-03', 'STORAGE', '01', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7477, 'B01-01-25-01', 'STORAGE', '01', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7478, 'B01-01-25-02', 'STORAGE', '01', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7479, 'B01-01-25-03', 'STORAGE', '01', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7480, 'B01-01-26-01', 'STORAGE', '01', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7481, 'B01-01-26-02', 'STORAGE', '01', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7482, 'B01-01-26-03', 'STORAGE', '01', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7483, 'B01-01-27-01', 'STORAGE', '01', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7484, 'B01-01-27-02', 'STORAGE', '01', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7485, 'B01-01-27-03', 'STORAGE', '01', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7486, 'B01-01-28-01', 'STORAGE', '01', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7487, 'B01-01-28-02', 'STORAGE', '01', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7488, 'B01-01-28-03', 'STORAGE', '01', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7489, 'B01-01-29-01', 'STORAGE', '01', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:44');
INSERT INTO `t_location` VALUES (7490, 'B01-01-29-02', 'STORAGE', '01', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7491, 'B01-01-29-03', 'STORAGE', '01', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7492, 'B01-01-30-01', 'STORAGE', '01', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7493, 'B01-01-30-02', 'STORAGE', '01', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7494, 'B01-01-30-03', 'STORAGE', '01', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7495, 'B01-01-31-01', 'STORAGE', '01', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7496, 'B01-01-31-02', 'STORAGE', '01', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7497, 'B01-01-31-03', 'STORAGE', '01', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7498, 'B01-01-32-01', 'DOCK', '01', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-25 16:43:50');
INSERT INTO `t_location` VALUES (7499, 'B01-01-32-02', 'STORAGE', '01', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7500, 'B01-01-32-03', 'STORAGE', '01', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7501, 'B01-01-33-01', 'STORAGE', '01', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7502, 'B01-01-33-02', 'STORAGE', '01', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7503, 'B01-01-33-03', 'STORAGE', '01', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7504, 'B01-01-34-01', 'STORAGE', '01', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7505, 'B01-01-34-02', 'STORAGE', '01', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7506, 'B01-01-34-03', 'STORAGE', '01', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7507, 'B01-01-35-01', 'STORAGE', '01', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7508, 'B01-01-35-02', 'STORAGE', '01', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7509, 'B01-01-35-03', 'STORAGE', '01', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7510, 'B01-01-36-01', 'STORAGE', '01', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7511, 'B01-01-36-02', 'STORAGE', '01', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7512, 'B01-01-36-03', 'STORAGE', '01', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7513, 'B01-01-37-01', 'STORAGE', '01', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7514, 'B01-01-37-02', 'STORAGE', '01', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7515, 'B01-01-37-03', 'STORAGE', '01', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7516, 'B01-01-38-01', 'STORAGE', '01', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7517, 'B01-01-38-02', 'STORAGE', '01', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7518, 'B01-01-38-03', 'STORAGE', '01', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (7519, 'B01-01-39-01', 'STORAGE', '01', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7520, 'B01-01-39-02', 'STORAGE', '01', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7521, 'B01-01-39-03', 'STORAGE', '01', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7522, 'B01-01-40-01', 'STORAGE', '01', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7523, 'B01-01-40-02', 'STORAGE', '01', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7524, 'B01-01-40-03', 'STORAGE', '01', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7526, 'B01-02-01-01', 'STORAGE', '01', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7527, 'B01-02-01-02', 'STORAGE', '01', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7528, 'B01-02-01-03', 'STORAGE', '01', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7529, 'B01-02-02-01', 'STORAGE', '01', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7530, 'B01-02-02-02', 'STORAGE', '01', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7531, 'B01-02-02-03', 'STORAGE', '01', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7532, 'B01-02-03-01', 'STORAGE', '01', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7533, 'B01-02-03-02', 'STORAGE', '01', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7534, 'B01-02-03-03', 'STORAGE', '01', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7535, 'B01-02-04-01', 'STORAGE', '01', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7536, 'B01-02-04-02', 'STORAGE', '01', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7537, 'B01-02-04-03', 'STORAGE', '01', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7538, 'B01-02-05-01', 'STORAGE', '01', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7539, 'B01-02-05-02', 'STORAGE', '01', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7540, 'B01-02-05-03', 'STORAGE', '01', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7541, 'B01-02-06-01', 'STORAGE', '01', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7542, 'B01-02-06-02', 'STORAGE', '01', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7543, 'B01-02-06-03', 'STORAGE', '01', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7544, 'B01-02-07-01', 'STORAGE', '01', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7545, 'B01-02-07-02', 'STORAGE', '01', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7546, 'B01-02-07-03', 'STORAGE', '01', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7547, 'B01-02-08-01', 'STORAGE', '01', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7548, 'B01-02-08-02', 'STORAGE', '01', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7549, 'B01-02-08-03', 'STORAGE', '01', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7550, 'B01-02-09-01', 'STORAGE', '01', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7551, 'B01-02-09-02', 'STORAGE', '01', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7552, 'B01-02-09-03', 'STORAGE', '01', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7553, 'B01-02-10-01', 'STORAGE', '01', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7554, 'B01-02-10-02', 'STORAGE', '01', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7555, 'B01-02-10-03', 'STORAGE', '01', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7556, 'B01-02-11-01', 'STORAGE', '01', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7557, 'B01-02-11-02', 'STORAGE', '01', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7558, 'B01-02-11-03', 'STORAGE', '01', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7559, 'B01-02-12-01', 'STORAGE', '01', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7560, 'B01-02-12-02', 'STORAGE', '01', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7561, 'B01-02-12-03', 'STORAGE', '01', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7562, 'B01-02-13-01', 'STORAGE', '01', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (7563, 'B01-02-13-02', 'STORAGE', '01', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (7564, 'B01-02-13-03', 'STORAGE', '01', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (7565, 'B01-02-14-01', 'STORAGE', '01', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7566, 'B01-02-14-02', 'STORAGE', '01', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7567, 'B01-02-14-03', 'STORAGE', '01', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7568, 'B01-02-15-01', 'STORAGE', '01', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-25 17:47:41');
INSERT INTO `t_location` VALUES (7569, 'B01-02-15-02', 'STORAGE', '01', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:12');
INSERT INTO `t_location` VALUES (7570, 'B01-02-15-03', 'STORAGE', '01', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:12');
INSERT INTO `t_location` VALUES (7571, 'B01-02-16-01', 'STORAGE', '01', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7572, 'B01-02-16-02', 'STORAGE', '01', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7573, 'B01-02-16-03', 'STORAGE', '01', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7574, 'B01-02-17-01', 'STORAGE', '01', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 14:44:17');
INSERT INTO `t_location` VALUES (7575, 'B01-02-17-02', 'STORAGE', '01', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7576, 'B01-02-17-03', 'STORAGE', '01', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7577, 'B01-02-18-01', 'STORAGE', '01', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7578, 'B01-02-18-02', 'STORAGE', '01', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7579, 'B01-02-18-03', 'STORAGE', '01', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7580, 'B01-02-19-01', 'STORAGE', '01', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-24 14:49:39');
INSERT INTO `t_location` VALUES (7581, 'B01-02-19-02', 'STORAGE', '01', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7582, 'B01-02-19-03', 'STORAGE', '01', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7583, 'B01-02-20-01', 'STORAGE', '01', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7584, 'B01-02-20-02', 'STORAGE', '01', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7585, 'B01-02-20-03', 'STORAGE', '01', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7586, 'B01-02-21-01', 'STORAGE', '01', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7587, 'B01-02-21-02', 'STORAGE', '01', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7588, 'B01-02-21-03', 'STORAGE', '01', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7589, 'B01-02-22-01', 'STORAGE', '01', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7590, 'B01-02-22-02', 'STORAGE', '01', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7591, 'B01-02-22-03', 'STORAGE', '01', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7592, 'B01-02-23-01', 'STORAGE', '01', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7593, 'B01-02-23-02', 'STORAGE', '01', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7594, 'B01-02-23-03', 'STORAGE', '01', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7595, 'B01-02-24-01', 'STORAGE', '01', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7596, 'B01-02-24-02', 'STORAGE', '01', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7597, 'B01-02-24-03', 'STORAGE', '01', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7598, 'B01-02-25-01', 'STORAGE', '01', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7599, 'B01-02-25-02', 'STORAGE', '01', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7600, 'B01-02-25-03', 'STORAGE', '01', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7601, 'B01-02-26-01', 'STORAGE', '01', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7602, 'B01-02-26-02', 'STORAGE', '01', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7603, 'B01-02-26-03', 'STORAGE', '01', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7604, 'B01-02-27-01', 'STORAGE', '01', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7605, 'B01-02-27-02', 'STORAGE', '01', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7606, 'B01-02-27-03', 'STORAGE', '01', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7607, 'B01-02-28-01', 'STORAGE', '01', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7608, 'B01-02-28-02', 'STORAGE', '01', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7609, 'B01-02-28-03', 'STORAGE', '01', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (7610, 'B01-02-29-01', 'STORAGE', '01', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7611, 'B01-02-29-02', 'STORAGE', '01', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7612, 'B01-02-29-03', 'STORAGE', '01', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7613, 'B01-02-30-01', 'STORAGE', '01', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7614, 'B01-02-30-02', 'STORAGE', '01', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7615, 'B01-02-30-03', 'STORAGE', '01', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7616, 'B01-02-31-01', 'STORAGE', '01', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:42');
INSERT INTO `t_location` VALUES (7617, 'B01-02-31-02', 'STORAGE', '01', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:14:05');
INSERT INTO `t_location` VALUES (7618, 'B01-02-31-03', 'STORAGE', '01', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:14:05');
INSERT INTO `t_location` VALUES (7619, 'B01-02-32-01', 'STORAGE', '01', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7620, 'B01-02-32-02', 'STORAGE', '01', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7621, 'B01-02-32-03', 'STORAGE', '01', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7622, 'B01-02-33-01', 'STORAGE', '01', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (7623, 'B01-02-33-02', 'STORAGE', '01', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (7624, 'B01-02-33-03', 'STORAGE', '01', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (7625, 'B01-02-34-01', 'STORAGE', '01', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7626, 'B01-02-34-02', 'STORAGE', '01', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7627, 'B01-02-34-03', 'STORAGE', '01', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7628, 'B01-02-35-01', 'STORAGE', '01', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7629, 'B01-02-35-02', 'STORAGE', '01', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7630, 'B01-02-35-03', 'STORAGE', '01', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7631, 'B01-02-36-01', 'DOCK', '01', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 16:24:15');
INSERT INTO `t_location` VALUES (7632, 'B01-02-36-02', 'STORAGE', '01', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7633, 'B01-02-36-03', 'STORAGE', '01', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7634, 'B01-02-37-01', 'STORAGE', '01', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7635, 'B01-02-37-02', 'STORAGE', '01', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7636, 'B01-02-37-03', 'STORAGE', '01', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (7637, 'B01-02-38-01', 'STORAGE', '01', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (7638, 'B01-02-38-02', 'STORAGE', '01', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (7639, 'B01-02-38-03', 'STORAGE', '01', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (7640, 'B01-02-39-01', 'STORAGE', '01', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7641, 'B01-02-39-02', 'STORAGE', '01', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7642, 'B01-02-39-03', 'STORAGE', '01', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7643, 'B01-02-40-01', 'STORAGE', '01', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7644, 'B01-02-40-02', 'STORAGE', '01', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7645, 'B01-02-40-03', 'STORAGE', '01', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7646, 'B01-02-41-01', 'STORAGE', '01', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7647, 'B01-02-41-02', 'STORAGE', '01', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7648, 'B01-02-41-03', 'STORAGE', '01', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7649, 'B01-02-42-01', 'STORAGE', '01', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7650, 'B01-02-42-02', 'STORAGE', '01', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7651, 'B01-02-42-03', 'STORAGE', '01', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7652, 'B01-02-43-01', 'STORAGE', '01', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7653, 'B01-02-43-02', 'STORAGE', '01', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7654, 'B01-02-43-03', 'STORAGE', '01', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7655, 'B01-02-44-01', 'STORAGE', '01', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7656, 'B01-02-44-02', 'STORAGE', '01', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7657, 'B01-02-44-03', 'STORAGE', '01', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7658, 'B01-02-45-01', 'STORAGE', '01', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (7659, 'B01-02-45-02', 'STORAGE', '01', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (7660, 'B01-02-45-03', 'STORAGE', '01', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (7661, 'B02-01-01-01', 'STORAGE', '02', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:14:05');
INSERT INTO `t_location` VALUES (7662, 'B02-01-01-02', 'STORAGE', '02', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7663, 'B02-01-01-03', 'STORAGE', '02', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:42');
INSERT INTO `t_location` VALUES (7664, 'B02-01-02-01', 'STORAGE', '02', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7665, 'B02-01-02-02', 'STORAGE', '02', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7666, 'B02-01-02-03', 'STORAGE', '02', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7667, 'B02-01-03-01', 'STORAGE', '02', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (7668, 'B02-01-03-02', 'STORAGE', '02', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (7669, 'B02-01-03-03', 'STORAGE', '02', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (7670, 'B02-01-04-01', 'STORAGE', '02', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7671, 'B02-01-04-02', 'STORAGE', '02', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7672, 'B02-01-04-03', 'STORAGE', '02', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7673, 'B02-01-05-01', 'STORAGE', '02', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7674, 'B02-01-05-02', 'STORAGE', '02', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7675, 'B02-01-05-03', 'STORAGE', '02', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7676, 'B02-01-06-01', 'STORAGE', '02', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7677, 'B02-01-06-02', 'STORAGE', '02', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7678, 'B02-01-06-03', 'STORAGE', '02', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7679, 'B02-01-07-01', 'STORAGE', '02', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (7680, 'B02-01-07-02', 'STORAGE', '02', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (7681, 'B02-01-07-03', 'STORAGE', '02', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (7682, 'B02-01-08-01', 'STORAGE', '02', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7683, 'B02-01-08-02', 'STORAGE', '02', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7684, 'B02-01-08-03', 'STORAGE', '02', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7685, 'B02-01-09-01', 'STORAGE', '02', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7686, 'B02-01-09-02', 'STORAGE', '02', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7687, 'B02-01-09-03', 'STORAGE', '02', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7688, 'B02-01-10-01', 'STORAGE', '02', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7689, 'B02-01-10-02', 'STORAGE', '02', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7690, 'B02-01-10-03', 'STORAGE', '02', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7691, 'B02-01-11-01', 'STORAGE', '02', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7692, 'B02-01-11-02', 'STORAGE', '02', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7693, 'B02-01-11-03', 'STORAGE', '02', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7694, 'B02-01-12-01', 'STORAGE', '02', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7695, 'B02-01-12-02', 'STORAGE', '02', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7696, 'B02-01-12-03', 'STORAGE', '02', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7697, 'B02-01-13-01', 'STORAGE', '02', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7698, 'B02-01-13-02', 'STORAGE', '02', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7699, 'B02-01-13-03', 'STORAGE', '02', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7700, 'B02-01-14-01', 'STORAGE', '02', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7701, 'B02-01-14-02', 'STORAGE', '02', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7702, 'B02-01-14-03', 'STORAGE', '02', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7703, 'B02-01-15-01', 'STORAGE', '02', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (7704, 'B02-01-15-02', 'STORAGE', '02', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (7705, 'B02-01-15-03', 'STORAGE', '02', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (7706, 'B02-01-16-01', 'STORAGE', '02', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7707, 'B02-01-16-02', 'STORAGE', '02', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7708, 'B02-01-16-03', 'STORAGE', '02', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7709, 'B02-01-17-01', 'STORAGE', '02', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7710, 'B02-01-17-02', 'STORAGE', '02', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7711, 'B02-01-17-03', 'STORAGE', '02', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7712, 'B02-01-18-01', 'STORAGE', '02', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7713, 'B02-01-18-02', 'STORAGE', '02', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7714, 'B02-01-18-03', 'STORAGE', '02', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7715, 'B02-01-19-01', 'STORAGE', '02', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (7716, 'B02-01-19-02', 'STORAGE', '02', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (7717, 'B02-01-19-03', 'STORAGE', '02', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (7718, 'B02-01-20-01', 'STORAGE', '02', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7719, 'B02-01-20-02', 'STORAGE', '02', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7720, 'B02-01-20-03', 'STORAGE', '02', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7721, 'B02-01-21-01', 'STORAGE', '02', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7722, 'B02-01-21-02', 'STORAGE', '02', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7723, 'B02-01-21-03', 'STORAGE', '02', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7724, 'B02-01-22-01', 'STORAGE', '02', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7725, 'B02-01-22-02', 'STORAGE', '02', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (7726, 'B02-01-22-03', 'STORAGE', '02', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (7727, 'B02-01-23-01', 'STORAGE', '02', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7728, 'B02-01-23-02', 'STORAGE', '02', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7729, 'B02-01-23-03', 'STORAGE', '02', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7730, 'B02-01-24-01', 'STORAGE', '02', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-24 09:58:40');
INSERT INTO `t_location` VALUES (7731, 'B02-01-24-02', 'STORAGE', '02', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7732, 'B02-01-24-03', 'STORAGE', '02', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7733, 'B02-01-25-01', 'STORAGE', '02', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7734, 'B02-01-25-02', 'STORAGE', '02', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7735, 'B02-01-25-03', 'STORAGE', '02', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (7736, 'B02-01-26-01', 'STORAGE', '02', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7737, 'B02-01-26-02', 'STORAGE', '02', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7738, 'B02-01-26-03', 'STORAGE', '02', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7739, 'B02-01-27-01', 'STORAGE', '02', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7740, 'B02-01-27-02', 'STORAGE', '02', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7741, 'B02-01-27-03', 'STORAGE', '02', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7742, 'B02-01-28-01', 'STORAGE', '02', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7743, 'B02-01-28-02', 'STORAGE', '02', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7744, 'B02-01-28-03', 'STORAGE', '02', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7745, 'B02-01-29-01', 'STORAGE', '02', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7746, 'B02-01-29-02', 'STORAGE', '02', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7747, 'B02-01-29-03', 'STORAGE', '02', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7748, 'B02-01-30-01', 'STORAGE', '02', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7749, 'B02-01-30-02', 'STORAGE', '02', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7750, 'B02-01-30-03', 'STORAGE', '02', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7751, 'B02-01-31-01', 'STORAGE', '02', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7752, 'B02-01-31-02', 'STORAGE', '02', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7753, 'B02-01-31-03', 'STORAGE', '02', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7754, 'B02-01-32-01', 'STORAGE', '02', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7755, 'B02-01-32-02', 'STORAGE', '02', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7756, 'B02-01-32-03', 'STORAGE', '02', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7757, 'B02-01-33-01', 'STORAGE', '02', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7758, 'B02-01-33-02', 'STORAGE', '02', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7759, 'B02-01-33-03', 'STORAGE', '02', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7760, 'B02-01-34-01', 'STORAGE', '02', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7761, 'B02-01-34-02', 'STORAGE', '02', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7762, 'B02-01-34-03', 'STORAGE', '02', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7763, 'B02-01-35-01', 'STORAGE', '02', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7764, 'B02-01-35-02', 'STORAGE', '02', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (7765, 'B02-01-35-03', 'STORAGE', '02', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7766, 'B02-01-36-01', 'DOCK', '02', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-24 09:58:42');
INSERT INTO `t_location` VALUES (7767, 'B02-01-36-02', 'STORAGE', '02', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7768, 'B02-01-36-03', 'STORAGE', '02', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7769, 'B02-01-37-01', 'STORAGE', '02', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (7770, 'B02-01-37-02', 'STORAGE', '02', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7771, 'B02-01-37-03', 'STORAGE', '02', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7772, 'B02-01-38-01', 'STORAGE', '02', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7773, 'B02-01-38-02', 'STORAGE', '02', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7774, 'B02-01-38-03', 'STORAGE', '02', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7775, 'B02-01-39-01', 'STORAGE', '02', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7776, 'B02-01-39-02', 'STORAGE', '02', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7777, 'B02-01-39-03', 'STORAGE', '02', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7778, 'B02-01-40-01', 'STORAGE', '02', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7779, 'B02-01-40-02', 'STORAGE', '02', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (7780, 'B02-01-40-03', 'STORAGE', '02', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7781, 'B02-01-41-01', 'STORAGE', '02', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7782, 'B02-01-41-02', 'STORAGE', '02', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7783, 'B02-01-41-03', 'STORAGE', '02', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7784, 'B02-01-42-01', 'STORAGE', '02', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7785, 'B02-01-42-02', 'STORAGE', '02', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7786, 'B02-01-42-03', 'STORAGE', '02', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (7787, 'B02-01-43-01', 'STORAGE', '02', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7788, 'B02-01-43-02', 'STORAGE', '02', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7789, 'B02-01-43-03', 'STORAGE', '02', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7790, 'B02-01-44-01', 'STORAGE', '02', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7791, 'B02-01-44-02', 'STORAGE', '02', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7792, 'B02-01-44-03', 'STORAGE', '02', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7793, 'B02-01-45-01', 'STORAGE', '02', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7794, 'B02-01-45-02', 'STORAGE', '02', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7795, 'B02-01-45-03', 'STORAGE', '02', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7796, 'B02-02-01-01', 'STORAGE', '02', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7797, 'B02-02-01-02', 'STORAGE', '02', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (7798, 'B02-02-01-03', 'STORAGE', '02', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (7799, 'B02-02-02-01', 'STORAGE', '02', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7800, 'B02-02-02-02', 'STORAGE', '02', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7801, 'B02-02-02-03', 'STORAGE', '02', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7802, 'B02-02-03-01', 'STORAGE', '02', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7803, 'B02-02-03-02', 'STORAGE', '02', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7804, 'B02-02-03-03', 'STORAGE', '02', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7805, 'B02-02-04-01', 'STORAGE', '02', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7806, 'B02-02-04-02', 'STORAGE', '02', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7807, 'B02-02-04-03', 'STORAGE', '02', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7808, 'B02-02-05-01', 'STORAGE', '02', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7809, 'B02-02-05-02', 'STORAGE', '02', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7810, 'B02-02-05-03', 'STORAGE', '02', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (7811, 'B02-02-06-01', 'STORAGE', '02', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7812, 'B02-02-06-02', 'STORAGE', '02', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7813, 'B02-02-06-03', 'STORAGE', '02', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7814, 'B02-02-07-01', 'STORAGE', '02', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7815, 'B02-02-07-02', 'STORAGE', '02', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (7816, 'B02-02-07-03', 'STORAGE', '02', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7817, 'B02-02-08-01', 'STORAGE', '02', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7818, 'B02-02-08-02', 'STORAGE', '02', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7819, 'B02-02-08-03', 'STORAGE', '02', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7820, 'B02-02-09-01', 'STORAGE', '02', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (7821, 'B02-02-09-02', 'STORAGE', '02', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (7822, 'B02-02-09-03', 'STORAGE', '02', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (7823, 'B02-02-10-01', 'STORAGE', '02', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7824, 'B02-02-10-02', 'STORAGE', '02', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7825, 'B02-02-10-03', 'STORAGE', '02', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7826, 'B02-02-11-01', 'STORAGE', '02', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7827, 'B02-02-11-02', 'STORAGE', '02', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7828, 'B02-02-11-03', 'STORAGE', '02', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7829, 'B02-02-12-01', 'STORAGE', '02', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 11:44:28');
INSERT INTO `t_location` VALUES (7830, 'B02-02-12-02', 'STORAGE', '02', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7831, 'B02-02-12-03', 'STORAGE', '02', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7832, 'B02-02-13-01', 'STORAGE', '02', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7833, 'B02-02-13-02', 'STORAGE', '02', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7834, 'B02-02-13-03', 'STORAGE', '02', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7835, 'B02-02-14-01', 'STORAGE', '02', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7836, 'B02-02-14-02', 'STORAGE', '02', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7837, 'B02-02-14-03', 'STORAGE', '02', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7838, 'B02-02-15-01', 'STORAGE', '02', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 09:58:45');
INSERT INTO `t_location` VALUES (7839, 'B02-02-15-02', 'STORAGE', '02', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7840, 'B02-02-15-03', 'STORAGE', '02', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7841, 'B02-02-16-01', 'STORAGE', '02', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-25 17:15:17');
INSERT INTO `t_location` VALUES (7842, 'B02-02-16-02', 'STORAGE', '02', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7843, 'B02-02-16-03', 'STORAGE', '02', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7844, 'B02-02-17-01', 'STORAGE', '02', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:42');
INSERT INTO `t_location` VALUES (7845, 'B02-02-17-02', 'STORAGE', '02', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:42');
INSERT INTO `t_location` VALUES (7846, 'B02-02-17-03', 'STORAGE', '02', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7847, 'B02-02-18-01', 'STORAGE', '02', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 10:19:14');
INSERT INTO `t_location` VALUES (7848, 'B02-02-18-02', 'STORAGE', '02', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7849, 'B02-02-18-03', 'STORAGE', '02', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7850, 'B02-02-19-01', 'STORAGE', '02', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 10:19:26');
INSERT INTO `t_location` VALUES (7851, 'B02-02-19-02', 'STORAGE', '02', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7852, 'B02-02-19-03', 'STORAGE', '02', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (7853, 'B02-02-20-01', 'STORAGE', '02', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7854, 'B02-02-20-02', 'STORAGE', '02', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7855, 'B02-02-20-03', 'STORAGE', '02', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7856, 'B02-02-21-01', 'STORAGE', '02', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 13:07:30');
INSERT INTO `t_location` VALUES (7857, 'B02-02-21-02', 'STORAGE', '02', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7858, 'B02-02-21-03', 'STORAGE', '02', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7859, 'B02-02-22-01', 'STORAGE', '02', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7860, 'B02-02-22-02', 'STORAGE', '02', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7861, 'B02-02-22-03', 'STORAGE', '02', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (7862, 'B02-02-23-01', 'STORAGE', '02', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7863, 'B02-02-23-02', 'STORAGE', '02', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7864, 'B02-02-23-03', 'STORAGE', '02', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7865, 'B02-02-24-01', 'STORAGE', '02', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7866, 'B02-02-24-02', 'STORAGE', '02', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7867, 'B02-02-24-03', 'STORAGE', '02', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (7868, 'B02-02-25-01', 'STORAGE', '02', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-22 21:22:44');
INSERT INTO `t_location` VALUES (7869, 'B02-02-25-02', 'STORAGE', '02', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (7870, 'B02-02-25-03', 'STORAGE', '02', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (7871, 'B02-02-26-01', 'STORAGE', '02', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-24 13:07:31');
INSERT INTO `t_location` VALUES (7872, 'B02-02-26-02', 'STORAGE', '02', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7873, 'B02-02-26-03', 'STORAGE', '02', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7874, 'B02-02-27-01', 'STORAGE', '02', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:14:09');
INSERT INTO `t_location` VALUES (7875, 'B02-02-27-02', 'STORAGE', '02', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7876, 'B02-02-27-03', 'STORAGE', '02', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (7877, 'B02-02-28-01', 'STORAGE', '02', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7878, 'B02-02-28-02', 'STORAGE', '02', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7879, 'B02-02-28-03', 'STORAGE', '02', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7880, 'B02-02-29-01', 'DOCK', '02', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-25 17:15:19');
INSERT INTO `t_location` VALUES (7881, 'B02-02-29-02', 'STORAGE', '02', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7882, 'B02-02-29-03', 'STORAGE', '02', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7883, 'B02-02-30-01', 'STORAGE', '02', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (7884, 'B02-02-30-02', 'STORAGE', '02', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7885, 'B02-02-30-03', 'STORAGE', '02', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (7886, 'B02-02-31-01', 'STORAGE', '02', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7887, 'B02-02-31-02', 'STORAGE', '02', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7888, 'B02-02-31-03', 'STORAGE', '02', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7889, 'B02-02-32-01', 'STORAGE', '02', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (7890, 'B02-02-32-02', 'STORAGE', '02', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (7891, 'B02-02-32-03', 'STORAGE', '02', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (7892, 'B02-02-33-01', 'STORAGE', '02', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7893, 'B02-02-33-02', 'STORAGE', '02', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7894, 'B02-02-33-03', 'STORAGE', '02', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7895, 'B02-02-34-01', 'STORAGE', '02', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (7896, 'B02-02-34-02', 'STORAGE', '02', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (7897, 'B02-02-34-03', 'STORAGE', '02', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (7898, 'B02-02-35-01', 'STORAGE', '02', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7899, 'B02-02-35-02', 'STORAGE', '02', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (7900, 'B02-02-35-03', 'STORAGE', '02', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (7901, 'B02-02-36-01', 'STORAGE', '02', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7902, 'B02-02-36-02', 'STORAGE', '02', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7903, 'B02-02-36-03', 'STORAGE', '02', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7904, 'B02-02-37-01', 'STORAGE', '02', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (7905, 'B02-02-37-02', 'STORAGE', '02', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7906, 'B02-02-37-03', 'STORAGE', '02', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7907, 'B03-01-01-01', 'STORAGE', '03', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7908, 'B03-01-01-02', 'STORAGE', '03', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7909, 'B03-01-01-03', 'STORAGE', '03', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7910, 'B03-01-02-01', 'STORAGE', '03', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7911, 'B03-01-02-02', 'STORAGE', '03', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7912, 'B03-01-02-03', 'STORAGE', '03', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (7913, 'B03-01-03-01', 'STORAGE', '03', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7914, 'B03-01-03-02', 'STORAGE', '03', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7915, 'B03-01-03-03', 'STORAGE', '03', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7916, 'B03-01-04-01', 'STORAGE', '03', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7917, 'B03-01-04-02', 'STORAGE', '03', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (7918, 'B03-01-04-03', 'STORAGE', '03', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (7919, 'B03-01-05-01', 'STORAGE', '03', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7920, 'B03-01-05-02', 'STORAGE', '03', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7921, 'B03-01-05-03', 'STORAGE', '03', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (7922, 'B03-01-06-01', 'STORAGE', '03', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7923, 'B03-01-06-02', 'STORAGE', '03', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7924, 'B03-01-06-03', 'STORAGE', '03', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (7925, 'B03-01-07-01', 'STORAGE', '03', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (7926, 'B03-01-07-02', 'STORAGE', '03', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7927, 'B03-01-07-03', 'STORAGE', '03', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (7928, 'B03-01-08-01', 'STORAGE', '03', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7929, 'B03-01-08-02', 'STORAGE', '03', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7930, 'B03-01-08-03', 'STORAGE', '03', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7931, 'B03-01-09-01', 'STORAGE', '03', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7932, 'B03-01-09-02', 'STORAGE', '03', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7933, 'B03-01-09-03', 'STORAGE', '03', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7934, 'B03-01-10-01', 'STORAGE', '03', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7935, 'B03-01-10-02', 'STORAGE', '03', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (7936, 'B03-01-10-03', 'STORAGE', '03', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7937, 'B03-01-11-01', 'STORAGE', '03', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7938, 'B03-01-11-02', 'STORAGE', '03', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7939, 'B03-01-11-03', 'STORAGE', '03', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7940, 'B03-01-12-01', 'STORAGE', '03', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7941, 'B03-01-12-02', 'STORAGE', '03', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7942, 'B03-01-12-03', 'STORAGE', '03', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (7943, 'B03-01-13-01', 'STORAGE', '03', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7944, 'B03-01-13-02', 'STORAGE', '03', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7945, 'B03-01-13-03', 'STORAGE', '03', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7946, 'B03-01-14-01', 'STORAGE', '03', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7947, 'B03-01-14-02', 'STORAGE', '03', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7948, 'B03-01-14-03', 'STORAGE', '03', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7949, 'B03-01-15-01', 'STORAGE', '03', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7950, 'B03-01-15-02', 'STORAGE', '03', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7951, 'B03-01-15-03', 'STORAGE', '03', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7952, 'B03-01-16-01', 'STORAGE', '03', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (7953, 'B03-01-16-02', 'STORAGE', '03', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (7954, 'B03-01-16-03', 'STORAGE', '03', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (7955, 'B03-01-17-01', 'STORAGE', '03', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (7956, 'B03-01-17-02', 'STORAGE', '03', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (7957, 'B03-01-17-03', 'STORAGE', '03', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (7958, 'B03-01-18-01', 'STORAGE', '03', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (7959, 'B03-01-18-02', 'STORAGE', '03', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (7960, 'B03-01-18-03', 'STORAGE', '03', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (7961, 'B03-01-19-01', 'STORAGE', '03', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (7962, 'B03-01-19-02', 'STORAGE', '03', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (7963, 'B03-01-19-03', 'STORAGE', '03', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (7964, 'B03-01-20-01', 'STORAGE', '03', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-24 12:30:06');
INSERT INTO `t_location` VALUES (7965, 'B03-01-20-02', 'STORAGE', '03', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:46');
INSERT INTO `t_location` VALUES (7966, 'B03-01-20-03', 'STORAGE', '03', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (7967, 'B03-01-21-01', 'STORAGE', '03', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-18 09:58:38');
INSERT INTO `t_location` VALUES (7968, 'B03-01-21-02', 'STORAGE', '03', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7969, 'B03-01-21-03', 'STORAGE', '03', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7970, 'B03-01-22-01', 'STORAGE', '03', 1, 22, 1, 'FREE', NULL, 0, NULL, '250207000378', '2026-08-07 11:00:49', '2026-08-24 14:39:34');
INSERT INTO `t_location` VALUES (7971, 'B03-01-22-02', 'STORAGE', '03', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (7972, 'B03-01-22-03', 'STORAGE', '03', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (7973, 'B03-01-23-01', 'STORAGE', '03', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7974, 'B03-01-23-02', 'STORAGE', '03', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7975, 'B03-01-23-03', 'STORAGE', '03', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7976, 'B03-01-24-01', 'STORAGE', '03', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-24 14:44:29');
INSERT INTO `t_location` VALUES (7977, 'B03-01-24-02', 'STORAGE', '03', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7978, 'B03-01-24-03', 'STORAGE', '03', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (7979, 'B03-01-25-01', 'STORAGE', '03', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-23 16:20:57');
INSERT INTO `t_location` VALUES (7980, 'B03-01-25-02', 'STORAGE', '03', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7981, 'B03-01-25-03', 'STORAGE', '03', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7982, 'B03-01-26-01', 'STORAGE', '03', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7983, 'B03-01-26-02', 'STORAGE', '03', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (7984, 'B03-01-26-03', 'STORAGE', '03', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (7985, 'B03-01-27-01', 'STORAGE', '03', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7986, 'B03-01-27-02', 'STORAGE', '03', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7987, 'B03-01-27-03', 'STORAGE', '03', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7988, 'B03-01-28-01', 'STORAGE', '03', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7989, 'B03-01-28-02', 'STORAGE', '03', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7990, 'B03-01-28-03', 'STORAGE', '03', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (7991, 'B03-01-29-01', 'DOCK', '03', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-24 12:30:09');
INSERT INTO `t_location` VALUES (7992, 'B03-01-29-02', 'STORAGE', '03', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (7993, 'B03-01-29-03', 'STORAGE', '03', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (7994, 'B03-01-30-01', 'STORAGE', '03', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7995, 'B03-01-30-02', 'STORAGE', '03', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7996, 'B03-01-30-03', 'STORAGE', '03', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7997, 'B03-01-31-01', 'STORAGE', '03', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-18 13:30:21');
INSERT INTO `t_location` VALUES (7998, 'B03-01-31-02', 'STORAGE', '03', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (7999, 'B03-01-31-03', 'STORAGE', '03', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8000, 'B03-01-32-01', 'STORAGE', '03', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8001, 'B03-01-32-02', 'STORAGE', '03', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8002, 'B03-01-32-03', 'STORAGE', '03', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8003, 'B03-01-33-01', 'STORAGE', '03', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8004, 'B03-01-33-02', 'STORAGE', '03', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8005, 'B03-01-33-03', 'STORAGE', '03', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8006, 'B03-01-34-01', 'STORAGE', '03', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8007, 'B03-01-34-02', 'STORAGE', '03', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8008, 'B03-01-34-03', 'STORAGE', '03', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8009, 'B03-01-35-01', 'STORAGE', '03', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8010, 'B03-01-35-02', 'STORAGE', '03', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8011, 'B03-01-35-03', 'STORAGE', '03', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8012, 'B03-01-36-01', 'STORAGE', '03', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:05');
INSERT INTO `t_location` VALUES (8013, 'B03-01-36-02', 'STORAGE', '03', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8014, 'B03-01-36-03', 'STORAGE', '03', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8015, 'B03-01-37-01', 'STORAGE', '03', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8016, 'B03-01-37-02', 'STORAGE', '03', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8017, 'B03-01-37-03', 'STORAGE', '03', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8153, 'B04-01-01-01', 'STORAGE', '04', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8154, 'B04-01-01-02', 'STORAGE', '04', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8155, 'B04-01-01-03', 'STORAGE', '04', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8156, 'B04-01-02-01', 'STORAGE', '04', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8157, 'B04-01-02-02', 'STORAGE', '04', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8158, 'B04-01-02-03', 'STORAGE', '04', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8159, 'B04-01-03-01', 'STORAGE', '04', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8160, 'B04-01-03-02', 'STORAGE', '04', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8161, 'B04-01-03-03', 'STORAGE', '04', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (8162, 'B04-01-04-01', 'STORAGE', '04', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8163, 'B04-01-04-02', 'STORAGE', '04', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8164, 'B04-01-04-03', 'STORAGE', '04', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8165, 'B04-01-05-01', 'STORAGE', '04', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8166, 'B04-01-05-02', 'STORAGE', '04', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8167, 'B04-01-05-03', 'STORAGE', '04', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8168, 'B04-01-06-01', 'STORAGE', '04', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8169, 'B04-01-06-02', 'STORAGE', '04', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8170, 'B04-01-06-03', 'STORAGE', '04', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8171, 'B04-01-07-01', 'STORAGE', '04', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8172, 'B04-01-07-02', 'STORAGE', '04', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8173, 'B04-01-07-03', 'STORAGE', '04', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8174, 'B04-01-08-01', 'STORAGE', '04', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (8175, 'B04-01-08-02', 'STORAGE', '04', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8176, 'B04-01-08-03', 'STORAGE', '04', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8177, 'B04-01-09-01', 'STORAGE', '04', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8178, 'B04-01-09-02', 'STORAGE', '04', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8179, 'B04-01-09-03', 'STORAGE', '04', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8180, 'B04-01-10-01', 'STORAGE', '04', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8181, 'B04-01-10-02', 'STORAGE', '04', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8182, 'B04-01-10-03', 'STORAGE', '04', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8183, 'B04-01-11-01', 'STORAGE', '04', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8184, 'B04-01-11-02', 'STORAGE', '04', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8185, 'B04-01-11-03', 'STORAGE', '04', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8186, 'B04-01-12-01', 'STORAGE', '04', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8187, 'B04-01-12-02', 'STORAGE', '04', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8188, 'B04-01-12-03', 'STORAGE', '04', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8189, 'B04-01-13-01', 'STORAGE', '04', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (8190, 'B04-01-13-02', 'STORAGE', '04', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (8191, 'B04-01-13-03', 'STORAGE', '04', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (8192, 'B04-01-14-01', 'STORAGE', '04', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-24 10:19:11');
INSERT INTO `t_location` VALUES (8193, 'B04-01-14-02', 'STORAGE', '04', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (8194, 'B04-01-14-03', 'STORAGE', '04', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (8195, 'B04-01-15-01', 'STORAGE', '04', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8196, 'B04-01-15-02', 'STORAGE', '04', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8197, 'B04-01-15-03', 'STORAGE', '04', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (8198, 'B04-01-16-01', 'STORAGE', '04', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-24 10:00:49');
INSERT INTO `t_location` VALUES (8199, 'B04-01-16-02', 'STORAGE', '04', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (8200, 'B04-01-16-03', 'STORAGE', '04', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (8201, 'B04-01-17-01', 'STORAGE', '04', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-24 10:12:32');
INSERT INTO `t_location` VALUES (8202, 'B04-01-17-02', 'STORAGE', '04', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8203, 'B04-01-17-03', 'STORAGE', '04', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8204, 'B04-01-18-01', 'STORAGE', '04', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-25 17:15:16');
INSERT INTO `t_location` VALUES (8205, 'B04-01-18-02', 'STORAGE', '04', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8206, 'B04-01-18-03', 'STORAGE', '04', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8207, 'B04-01-19-01', 'STORAGE', '04', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-24 10:01:11');
INSERT INTO `t_location` VALUES (8208, 'B04-01-19-02', 'STORAGE', '04', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8209, 'B04-01-19-03', 'STORAGE', '04', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8210, 'B04-01-20-01', 'STORAGE', '04', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-24 10:19:15');
INSERT INTO `t_location` VALUES (8211, 'B04-01-20-02', 'STORAGE', '04', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8212, 'B04-01-20-03', 'STORAGE', '04', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8213, 'B04-01-21-01', 'STORAGE', '04', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8214, 'B04-01-21-02', 'STORAGE', '04', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8215, 'B04-01-21-03', 'STORAGE', '04', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (8216, 'B04-01-22-01', 'STORAGE', '04', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8217, 'B04-01-22-02', 'STORAGE', '04', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8218, 'B04-01-22-03', 'STORAGE', '04', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8219, 'B04-01-23-01', 'STORAGE', '04', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (8220, 'B04-01-23-02', 'STORAGE', '04', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (8221, 'B04-01-23-03', 'STORAGE', '04', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (8222, 'B04-01-24-01', 'STORAGE', '04', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8223, 'B04-01-24-02', 'STORAGE', '04', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8224, 'B04-01-24-03', 'STORAGE', '04', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8225, 'B04-01-25-01', 'STORAGE', '04', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8226, 'B04-01-25-02', 'STORAGE', '04', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8227, 'B04-01-25-03', 'STORAGE', '04', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8228, 'B04-01-26-01', 'STORAGE', '04', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (8229, 'B04-01-26-02', 'STORAGE', '04', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (8230, 'B04-01-26-03', 'STORAGE', '04', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (8231, 'B04-01-27-01', 'STORAGE', '04', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (8232, 'B04-01-27-02', 'STORAGE', '04', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8233, 'B04-01-27-03', 'STORAGE', '04', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (8234, 'B04-01-28-01', 'STORAGE', '04', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8235, 'B04-01-28-02', 'STORAGE', '04', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8236, 'B04-01-28-03', 'STORAGE', '04', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8237, 'B04-01-29-01', 'STORAGE', '04', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8238, 'B04-01-29-02', 'STORAGE', '04', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8239, 'B04-01-29-03', 'STORAGE', '04', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8240, 'B04-01-30-01', 'STORAGE', '04', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8241, 'B04-01-30-02', 'STORAGE', '04', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8242, 'B04-01-30-03', 'STORAGE', '04', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8243, 'B04-01-31-01', 'STORAGE', '04', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:42');
INSERT INTO `t_location` VALUES (8244, 'B04-01-31-02', 'STORAGE', '04', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:05');
INSERT INTO `t_location` VALUES (8245, 'B04-01-31-03', 'STORAGE', '04', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8246, 'B04-01-32-01', 'STORAGE', '04', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8247, 'B04-01-32-02', 'STORAGE', '04', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8248, 'B04-01-32-03', 'STORAGE', '04', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8249, 'B04-01-33-01', 'STORAGE', '04', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8250, 'B04-01-33-02', 'STORAGE', '04', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8251, 'B04-01-33-03', 'STORAGE', '04', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8252, 'B04-01-34-01', 'STORAGE', '04', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8253, 'B04-01-34-02', 'STORAGE', '04', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8254, 'B04-01-34-03', 'STORAGE', '04', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8255, 'B04-01-35-01', 'STORAGE', '04', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8256, 'B04-01-35-02', 'STORAGE', '04', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8257, 'B04-01-35-03', 'STORAGE', '04', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (8258, 'B04-01-36-01', 'STORAGE', '04', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8259, 'B04-01-36-02', 'STORAGE', '04', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8260, 'B04-01-36-03', 'STORAGE', '04', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8261, 'B04-01-37-01', 'STORAGE', '04', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8262, 'B04-01-37-02', 'STORAGE', '04', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8263, 'B04-01-37-03', 'STORAGE', '04', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8264, 'B04-01-38-01', 'STORAGE', '04', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8265, 'B04-01-38-02', 'STORAGE', '04', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8266, 'B04-01-38-03', 'STORAGE', '04', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8267, 'B04-01-39-01', 'STORAGE', '04', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8268, 'B04-01-39-02', 'STORAGE', '04', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8269, 'B04-01-39-03', 'STORAGE', '04', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8270, 'B04-01-40-01', 'STORAGE', '04', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8271, 'B04-01-40-02', 'STORAGE', '04', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8272, 'B04-01-40-03', 'STORAGE', '04', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8273, 'B04-01-41-01', 'STORAGE', '04', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:09');
INSERT INTO `t_location` VALUES (8274, 'B04-01-41-02', 'STORAGE', '04', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:09');
INSERT INTO `t_location` VALUES (8275, 'B04-01-41-03', 'STORAGE', '04', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8276, 'B04-01-42-01', 'STORAGE', '04', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8277, 'B04-01-42-02', 'STORAGE', '04', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8278, 'B04-01-42-03', 'STORAGE', '04', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8279, 'B04-01-43-01', 'STORAGE', '04', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8280, 'B04-01-43-02', 'STORAGE', '04', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8281, 'B04-01-43-03', 'STORAGE', '04', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8282, 'B04-01-44-01', 'STORAGE', '04', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8283, 'B04-01-44-02', 'STORAGE', '04', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8284, 'B04-01-44-03', 'STORAGE', '04', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8285, 'B04-01-45-01', 'STORAGE', '04', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8286, 'B04-01-45-02', 'STORAGE', '04', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8287, 'B04-01-45-03', 'STORAGE', '04', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8288, 'B04-02-01-01', 'STORAGE', '04', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8289, 'B04-02-01-02', 'STORAGE', '04', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8290, 'B04-02-01-03', 'STORAGE', '04', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8291, 'B04-02-02-01', 'STORAGE', '04', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (8292, 'B04-02-02-02', 'STORAGE', '04', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (8293, 'B04-02-02-03', 'STORAGE', '04', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:36');
INSERT INTO `t_location` VALUES (8294, 'B04-02-03-01', 'STORAGE', '04', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8295, 'B04-02-03-02', 'STORAGE', '04', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8296, 'B04-02-03-03', 'STORAGE', '04', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8297, 'B04-02-04-01', 'STORAGE', '04', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8298, 'B04-02-04-02', 'STORAGE', '04', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8299, 'B04-02-04-03', 'STORAGE', '04', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8300, 'B04-02-05-01', 'STORAGE', '04', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8301, 'B04-02-05-02', 'STORAGE', '04', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8302, 'B04-02-05-03', 'STORAGE', '04', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8303, 'B04-02-06-01', 'STORAGE', '04', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8304, 'B04-02-06-02', 'STORAGE', '04', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8305, 'B04-02-06-03', 'STORAGE', '04', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8306, 'B04-02-07-01', 'STORAGE', '04', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8307, 'B04-02-07-02', 'STORAGE', '04', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8308, 'B04-02-07-03', 'STORAGE', '04', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8309, 'B04-02-08-01', 'STORAGE', '04', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8310, 'B04-02-08-02', 'STORAGE', '04', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8311, 'B04-02-08-03', 'STORAGE', '04', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8312, 'B04-02-09-01', 'STORAGE', '04', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8313, 'B04-02-09-02', 'STORAGE', '04', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8314, 'B04-02-09-03', 'STORAGE', '04', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8315, 'B04-02-10-01', 'STORAGE', '04', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8316, 'B04-02-10-02', 'STORAGE', '04', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8317, 'B04-02-10-03', 'STORAGE', '04', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8318, 'B04-02-11-01', 'STORAGE', '04', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8319, 'B04-02-11-02', 'STORAGE', '04', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8320, 'B04-02-11-03', 'STORAGE', '04', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8321, 'B04-02-12-01', 'STORAGE', '04', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8322, 'B04-02-12-02', 'STORAGE', '04', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8323, 'B04-02-12-03', 'STORAGE', '04', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8324, 'B04-02-13-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 13, 1, 'HAS_RACK_GOODS', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-25 17:47:41');
INSERT INTO `t_location` VALUES (8325, 'B04-02-13-02', 'STORAGE', '04', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8326, 'B04-02-13-03', 'STORAGE', '04', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8327, 'B04-02-14-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 14, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-24 09:58:49');
INSERT INTO `t_location` VALUES (8328, 'B04-02-14-02', 'STORAGE', '04', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (8329, 'B04-02-14-03', 'STORAGE', '04', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (8330, 'B04-02-15-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 15, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-23 16:20:41');
INSERT INTO `t_location` VALUES (8331, 'B04-02-15-02', 'STORAGE', '04', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8332, 'B04-02-15-03', 'STORAGE', '04', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8333, 'B04-02-16-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 16, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-23 16:20:40');
INSERT INTO `t_location` VALUES (8334, 'B04-02-16-02', 'STORAGE', '04', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8335, 'B04-02-16-03', 'STORAGE', '04', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8336, 'B04-02-17-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 17, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-24 10:02:49');
INSERT INTO `t_location` VALUES (8337, 'B04-02-17-02', 'STORAGE', '04', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8338, 'B04-02-17-03', 'STORAGE', '04', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8339, 'B04-02-18-01', 'OUTBOUND_BUFFER', '04', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-25 17:15:14');
INSERT INTO `t_location` VALUES (8340, 'B04-02-18-02', 'STORAGE', '04', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (8341, 'B04-02-18-03', 'STORAGE', '04', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (8342, 'B04-02-19-01', 'OUTBOUND_BUFFER', '04', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-24 12:30:46');
INSERT INTO `t_location` VALUES (8343, 'B04-02-19-02', 'STORAGE', '04', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:12');
INSERT INTO `t_location` VALUES (8344, 'B04-02-19-03', 'STORAGE', '04', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:12');
INSERT INTO `t_location` VALUES (8345, 'B04-02-20-01', 'OUTBOUND_BUFFER', '04', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8346, 'B04-02-20-02', 'STORAGE', '04', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8347, 'B04-02-20-03', 'STORAGE', '04', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8348, 'B04-02-21-01', 'OUTBOUND_BUFFER', '04', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:21:14');
INSERT INTO `t_location` VALUES (8349, 'B04-02-21-02', 'STORAGE', '04', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8350, 'B04-02-21-03', 'STORAGE', '04', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8351, 'B04-02-22-01', 'OUTBOUND_BUFFER', '04', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-24 09:58:51');
INSERT INTO `t_location` VALUES (8352, 'B04-02-22-02', 'STORAGE', '04', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8353, 'B04-02-22-03', 'STORAGE', '04', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8354, 'B04-02-23-01', 'INBOUND_BUFFER', '04', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-25 17:16:23');
INSERT INTO `t_location` VALUES (8357, 'B04-02-24-01', 'INBOUND_BUFFER', '04', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-25 15:44:37');
INSERT INTO `t_location` VALUES (8360, 'B04-02-25-01', 'INBOUND_BUFFER', '04', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-25 15:34:13');
INSERT INTO `t_location` VALUES (8363, 'B04-02-26-01', 'INBOUND_BUFFER', '04', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-24 14:44:44');
INSERT INTO `t_location` VALUES (8366, 'B04-02-27-01', 'INBOUND_BUFFER', '04', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:21:18');
INSERT INTO `t_location` VALUES (8369, 'B04-02-28-01', 'INBOUND_BUFFER', '04', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:21:19');
INSERT INTO `t_location` VALUES (8372, 'B04-02-29-01', 'INBOUND_BUFFER', '04', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:21:20');
INSERT INTO `t_location` VALUES (8375, 'B04-02-30-01', 'INBOUND_BUFFER', '04', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8378, 'B04-02-31-01', 'INBOUND_BUFFER', '04', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:21:22');
INSERT INTO `t_location` VALUES (8381, 'B04-02-32-01', 'INBOUND_BUFFER', '04', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (8384, 'B05-01-01-01', 'STORAGE', '05', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8385, 'B05-01-01-02', 'STORAGE', '05', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8386, 'B05-01-01-03', 'STORAGE', '05', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8387, 'B05-01-02-01', 'STORAGE', '05', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8388, 'B05-01-02-02', 'STORAGE', '05', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8389, 'B05-01-02-03', 'STORAGE', '05', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8390, 'B05-01-03-01', 'STORAGE', '05', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8391, 'B05-01-03-02', 'STORAGE', '05', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8392, 'B05-01-03-03', 'STORAGE', '05', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8393, 'B05-01-04-01', 'STORAGE', '05', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8394, 'B05-01-04-02', 'STORAGE', '05', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8395, 'B05-01-04-03', 'STORAGE', '05', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8396, 'B05-01-05-01', 'STORAGE', '05', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:14:08');
INSERT INTO `t_location` VALUES (8397, 'B05-01-05-02', 'STORAGE', '05', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:14:09');
INSERT INTO `t_location` VALUES (8398, 'B05-01-05-03', 'STORAGE', '05', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:14:09');
INSERT INTO `t_location` VALUES (8399, 'B05-01-06-01', 'STORAGE', '05', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8400, 'B05-01-06-02', 'STORAGE', '05', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8401, 'B05-01-06-03', 'STORAGE', '05', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8402, 'B05-01-07-01', 'STORAGE', '05', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8403, 'B05-01-07-02', 'STORAGE', '05', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8404, 'B05-01-07-03', 'STORAGE', '05', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8405, 'B05-01-08-01', 'STORAGE', '05', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8406, 'B05-01-08-02', 'STORAGE', '05', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8407, 'B05-01-08-03', 'STORAGE', '05', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8408, 'B05-01-09-01', 'STORAGE', '05', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8409, 'B05-01-09-02', 'STORAGE', '05', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8410, 'B05-01-09-03', 'STORAGE', '05', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8411, 'B05-01-10-01', 'STORAGE', '05', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (8412, 'B05-01-10-02', 'STORAGE', '05', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (8413, 'B05-01-10-03', 'STORAGE', '05', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:25');
INSERT INTO `t_location` VALUES (8414, 'B05-01-11-01', 'STORAGE', '05', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-24 14:38:49');
INSERT INTO `t_location` VALUES (8415, 'B05-01-11-02', 'STORAGE', '05', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8416, 'B05-01-11-03', 'STORAGE', '05', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8417, 'B05-01-12-01', 'STORAGE', '05', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-24 14:38:55');
INSERT INTO `t_location` VALUES (8418, 'B05-01-12-02', 'STORAGE', '05', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8419, 'B05-01-12-03', 'STORAGE', '05', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8420, 'B05-01-13-01', 'STORAGE', '05', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-24 14:39:04');
INSERT INTO `t_location` VALUES (8421, 'B05-01-13-02', 'STORAGE', '05', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8422, 'B05-01-13-03', 'STORAGE', '05', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8423, 'B05-01-14-01', 'STORAGE', '05', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-24 14:39:07');
INSERT INTO `t_location` VALUES (8424, 'B05-01-14-02', 'STORAGE', '05', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8425, 'B05-01-14-03', 'STORAGE', '05', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8426, 'B05-01-15-01', 'STORAGE', '05', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-24 14:39:12');
INSERT INTO `t_location` VALUES (8427, 'B05-01-15-02', 'STORAGE', '05', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8428, 'B05-01-15-03', 'STORAGE', '05', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8429, 'B05-02-01-01', 'STORAGE', '05', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (8430, 'B05-02-01-02', 'STORAGE', '05', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (8431, 'B05-02-01-03', 'STORAGE', '05', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:47');
INSERT INTO `t_location` VALUES (8432, 'B05-02-02-01', 'STORAGE', '05', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8433, 'B05-02-02-02', 'STORAGE', '05', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8434, 'B05-02-02-03', 'STORAGE', '05', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8435, 'B05-02-03-01', 'STORAGE', '05', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8436, 'B05-02-03-02', 'STORAGE', '05', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8437, 'B05-02-03-03', 'STORAGE', '05', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8438, 'B05-02-04-01', 'STORAGE', '05', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8439, 'B05-02-04-02', 'STORAGE', '05', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8440, 'B05-02-04-03', 'STORAGE', '05', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8441, 'B05-02-05-01', 'STORAGE', '05', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (8442, 'B05-02-05-02', 'STORAGE', '05', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (8443, 'B05-02-05-03', 'STORAGE', '05', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (8444, 'B05-02-06-01', 'STORAGE', '05', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (8445, 'B05-02-06-02', 'STORAGE', '05', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (8446, 'B05-02-06-03', 'STORAGE', '05', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:15');
INSERT INTO `t_location` VALUES (8447, 'B05-02-07-01', 'STORAGE', '05', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8448, 'B05-02-07-02', 'STORAGE', '05', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8449, 'B05-02-07-03', 'STORAGE', '05', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8450, 'B05-02-08-01', 'STORAGE', '05', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8451, 'B05-02-08-02', 'STORAGE', '05', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8452, 'B05-02-08-03', 'STORAGE', '05', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8453, 'B05-02-09-01', 'STORAGE', '05', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8454, 'B05-02-09-02', 'STORAGE', '05', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8455, 'B05-02-09-03', 'STORAGE', '05', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8456, 'B05-02-10-01', 'STORAGE', '05', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8457, 'B05-02-10-02', 'STORAGE', '05', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8458, 'B05-02-10-03', 'STORAGE', '05', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8459, 'B05-02-11-01', 'STORAGE', '05', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8460, 'B05-02-11-02', 'STORAGE', '05', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8461, 'B05-02-11-03', 'STORAGE', '05', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8462, 'B05-02-12-01', 'STORAGE', '05', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8463, 'B05-02-12-02', 'STORAGE', '05', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8464, 'B05-02-12-03', 'STORAGE', '05', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8465, 'B05-02-13-01', 'STORAGE', '05', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8466, 'B05-02-13-02', 'STORAGE', '05', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8467, 'B05-02-13-03', 'STORAGE', '05', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8468, 'B05-02-14-01', 'STORAGE', '05', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8469, 'B05-02-14-02', 'STORAGE', '05', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8470, 'B05-02-14-03', 'STORAGE', '05', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8471, 'B05-02-15-01', 'STORAGE', '05', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8472, 'B05-02-15-02', 'STORAGE', '05', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8473, 'B05-02-15-03', 'STORAGE', '05', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8474, 'B06-01-01-01', 'STORAGE', '06', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8475, 'B06-01-01-02', 'STORAGE', '06', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8476, 'B06-01-01-03', 'STORAGE', '06', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8477, 'B06-01-02-01', 'STORAGE', '06', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8478, 'B06-01-02-02', 'STORAGE', '06', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8479, 'B06-01-02-03', 'STORAGE', '06', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8480, 'B06-01-03-01', 'STORAGE', '06', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8481, 'B06-01-03-02', 'STORAGE', '06', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8482, 'B06-01-03-03', 'STORAGE', '06', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:30');
INSERT INTO `t_location` VALUES (8483, 'B06-01-04-01', 'STORAGE', '06', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8484, 'B06-01-04-02', 'STORAGE', '06', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8485, 'B06-01-04-03', 'STORAGE', '06', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8486, 'B06-01-05-01', 'STORAGE', '06', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (8487, 'B06-01-05-02', 'STORAGE', '06', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8488, 'B06-01-05-03', 'STORAGE', '06', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (8489, 'B06-01-06-01', 'STORAGE', '06', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8490, 'B06-01-06-02', 'STORAGE', '06', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8491, 'B06-01-06-03', 'STORAGE', '06', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8492, 'B06-01-07-01', 'STORAGE', '06', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8493, 'B06-01-07-02', 'STORAGE', '06', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8494, 'B06-01-07-03', 'STORAGE', '06', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:01');
INSERT INTO `t_location` VALUES (8495, 'B06-01-08-01', 'STORAGE', '06', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8496, 'B06-01-08-02', 'STORAGE', '06', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8497, 'B06-01-08-03', 'STORAGE', '06', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8498, 'B06-01-09-01', 'STORAGE', '06', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8499, 'B06-01-09-02', 'STORAGE', '06', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8500, 'B06-01-09-03', 'STORAGE', '06', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8501, 'B06-01-10-01', 'STORAGE', '06', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (8502, 'B06-01-10-02', 'STORAGE', '06', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:54');
INSERT INTO `t_location` VALUES (8503, 'B06-01-10-03', 'STORAGE', '06', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:07:55');
INSERT INTO `t_location` VALUES (8504, 'B06-01-11-01', 'STORAGE', '06', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8505, 'B06-01-11-02', 'STORAGE', '06', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8506, 'B06-01-11-03', 'STORAGE', '06', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:17');
INSERT INTO `t_location` VALUES (8507, 'B06-01-12-01', 'STORAGE', '06', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8508, 'B06-01-12-02', 'STORAGE', '06', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8509, 'B06-01-12-03', 'STORAGE', '06', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8510, 'B06-01-13-01', 'STORAGE', '06', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8511, 'B06-01-13-02', 'STORAGE', '06', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8512, 'B06-01-13-03', 'STORAGE', '06', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:26');
INSERT INTO `t_location` VALUES (8513, 'B06-01-14-01', 'STORAGE', '06', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8514, 'B06-01-14-02', 'STORAGE', '06', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8515, 'B06-01-14-03', 'STORAGE', '06', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8516, 'B06-01-15-01', 'STORAGE', '06', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:34');
INSERT INTO `t_location` VALUES (8517, 'B06-01-15-02', 'STORAGE', '06', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (8518, 'B06-01-15-03', 'STORAGE', '06', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-08-21 14:17:35');
INSERT INTO `t_location` VALUES (8519, 'B06-02-01-01', 'STORAGE', '06', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (8520, 'B06-02-01-02', 'STORAGE', '06', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8521, 'B06-02-01-03', 'STORAGE', '06', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (8522, 'B06-02-02-01', 'STORAGE', '06', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8523, 'B06-02-02-02', 'STORAGE', '06', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8524, 'B06-02-02-03', 'STORAGE', '06', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:58');
INSERT INTO `t_location` VALUES (8525, 'B06-02-03-01', 'STORAGE', '06', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8526, 'B06-02-03-02', 'STORAGE', '06', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8527, 'B06-02-03-03', 'STORAGE', '06', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8528, 'B06-02-04-01', 'STORAGE', '06', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8529, 'B06-02-04-02', 'STORAGE', '06', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8530, 'B06-02-04-03', 'STORAGE', '06', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8531, 'B06-02-05-01', 'STORAGE', '06', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8532, 'B06-02-05-02', 'STORAGE', '06', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8533, 'B06-02-05-03', 'STORAGE', '06', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8534, 'B06-02-06-01', 'STORAGE', '06', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8535, 'B06-02-06-02', 'STORAGE', '06', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8536, 'B06-02-06-03', 'STORAGE', '06', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8537, 'B06-02-07-01', 'STORAGE', '06', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8538, 'B06-02-07-02', 'STORAGE', '06', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8539, 'B06-02-07-03', 'STORAGE', '06', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8540, 'B06-02-08-01', 'STORAGE', '06', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8541, 'B06-02-08-02', 'STORAGE', '06', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8542, 'B06-02-08-03', 'STORAGE', '06', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8543, 'B06-02-09-01', 'STORAGE', '06', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8544, 'B06-02-09-02', 'STORAGE', '06', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8545, 'B06-02-09-03', 'STORAGE', '06', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:51');
INSERT INTO `t_location` VALUES (8546, 'B06-02-10-01', 'STORAGE', '06', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (8547, 'B06-02-10-02', 'STORAGE', '06', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (8548, 'B06-02-10-03', 'STORAGE', '06', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:50');
INSERT INTO `t_location` VALUES (8549, 'B06-02-11-01', 'STORAGE', '06', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8550, 'B06-02-11-02', 'STORAGE', '06', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8551, 'B06-02-11-03', 'STORAGE', '06', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8552, 'B06-02-12-01', 'STORAGE', '06', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8553, 'B06-02-12-02', 'STORAGE', '06', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8554, 'B06-02-12-03', 'STORAGE', '06', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8555, 'B06-02-13-01', 'STORAGE', '06', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8556, 'B06-02-13-02', 'STORAGE', '06', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:18');
INSERT INTO `t_location` VALUES (8557, 'B06-02-13-03', 'STORAGE', '06', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:19');
INSERT INTO `t_location` VALUES (8558, 'B06-02-14-01', 'STORAGE', '06', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (8559, 'B06-02-14-02', 'STORAGE', '06', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (8560, 'B06-02-14-03', 'STORAGE', '06', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-20 18:07:56');
INSERT INTO `t_location` VALUES (8561, 'B06-02-15-01', 'STORAGE', '06', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (8562, 'B06-02-15-02', 'STORAGE', '06', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (8563, 'B06-02-15-03', 'STORAGE', '06', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (8564, 'B03-02-01-01', 'STORAGE', '03', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (8565, 'B03-02-01-02', 'STORAGE', '03', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:21');
INSERT INTO `t_location` VALUES (8566, 'B03-02-01-03', 'STORAGE', '03', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8567, 'B03-02-02-01', 'STORAGE', '03', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8568, 'B03-02-02-02', 'STORAGE', '03', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8569, 'B03-02-02-03', 'STORAGE', '03', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8570, 'B03-02-03-01', 'STORAGE', '03', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8571, 'B03-02-03-02', 'STORAGE', '03', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8572, 'B03-02-03-03', 'STORAGE', '03', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:29');
INSERT INTO `t_location` VALUES (8573, 'B03-02-04-01', 'STORAGE', '03', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8574, 'B03-02-04-02', 'STORAGE', '03', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8575, 'B03-02-04-03', 'STORAGE', '03', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8576, 'B03-02-05-01', 'STORAGE', '03', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (8577, 'B03-02-05-02', 'STORAGE', '03', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:39');
INSERT INTO `t_location` VALUES (8578, 'B03-02-05-03', 'STORAGE', '03', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (8579, 'B03-02-06-01', 'STORAGE', '03', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8580, 'B03-02-06-02', 'STORAGE', '03', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8581, 'B03-02-06-03', 'STORAGE', '03', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8582, 'B03-02-07-01', 'STORAGE', '03', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8583, 'B03-02-07-02', 'STORAGE', '03', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:00');
INSERT INTO `t_location` VALUES (8584, 'B03-02-07-03', 'STORAGE', '03', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:59');
INSERT INTO `t_location` VALUES (8585, 'B03-02-08-01', 'STORAGE', '03', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8586, 'B03-02-08-02', 'STORAGE', '03', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8587, 'B03-02-08-03', 'STORAGE', '03', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8588, 'B03-02-09-01', 'STORAGE', '03', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8589, 'B03-02-09-02', 'STORAGE', '03', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8590, 'B03-02-09-03', 'STORAGE', '03', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:52');
INSERT INTO `t_location` VALUES (8591, 'B03-02-10-01', 'STORAGE', '03', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8592, 'B03-02-10-02', 'STORAGE', '03', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8593, 'B03-02-10-03', 'STORAGE', '03', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8594, 'B03-02-11-01', 'STORAGE', '03', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (8595, 'B03-02-11-02', 'STORAGE', '03', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (8596, 'B03-02-11-03', 'STORAGE', '03', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:16');
INSERT INTO `t_location` VALUES (8597, 'B03-02-12-01', 'STORAGE', '03', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8598, 'B03-02-12-02', 'STORAGE', '03', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8599, 'B03-02-12-03', 'STORAGE', '03', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8600, 'B03-02-13-01', 'STORAGE', '03', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (8601, 'B03-02-13-02', 'STORAGE', '03', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (8602, 'B03-02-13-03', 'STORAGE', '03', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:24');
INSERT INTO `t_location` VALUES (8603, 'B03-02-14-01', 'STORAGE', '03', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8604, 'B03-02-14-02', 'STORAGE', '03', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8605, 'B03-02-14-03', 'STORAGE', '03', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8606, 'B03-02-15-01', 'STORAGE', '03', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:33');
INSERT INTO `t_location` VALUES (8607, 'B03-02-15-02', 'STORAGE', '03', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8608, 'B03-02-15-03', 'STORAGE', '03', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8609, 'B03-02-16-01', 'STORAGE', '03', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8610, 'B03-02-16-02', 'STORAGE', '03', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8611, 'B03-02-16-03', 'STORAGE', '03', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8612, 'B03-02-17-01', 'STORAGE', '03', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8613, 'B03-02-17-02', 'STORAGE', '03', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8614, 'B03-02-17-03', 'STORAGE', '03', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8615, 'B03-02-18-01', 'STORAGE', '03', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8616, 'B03-02-18-02', 'STORAGE', '03', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8617, 'B03-02-18-03', 'STORAGE', '03', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8618, 'B03-02-19-01', 'STORAGE', '03', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8619, 'B03-02-19-02', 'STORAGE', '03', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8620, 'B03-02-19-03', 'STORAGE', '03', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8621, 'B03-02-20-01', 'STORAGE', '03', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8622, 'B03-02-20-02', 'STORAGE', '03', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8623, 'B03-02-20-03', 'STORAGE', '03', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8624, 'B03-02-21-01', 'STORAGE', '03', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8625, 'B03-02-21-02', 'STORAGE', '03', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8626, 'B03-02-21-03', 'STORAGE', '03', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8627, 'B03-02-22-01', 'STORAGE', '03', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8628, 'B03-02-22-02', 'STORAGE', '03', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8629, 'B03-02-22-03', 'STORAGE', '03', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:53');
INSERT INTO `t_location` VALUES (8630, 'B03-02-23-01', 'STORAGE', '03', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8631, 'B03-02-23-02', 'STORAGE', '03', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8632, 'B03-02-23-03', 'STORAGE', '03', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:20');
INSERT INTO `t_location` VALUES (8633, 'B03-02-24-01', 'STORAGE', '03', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:03');
INSERT INTO `t_location` VALUES (8634, 'B03-02-24-02', 'STORAGE', '03', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8635, 'B03-02-24-03', 'STORAGE', '03', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:02');
INSERT INTO `t_location` VALUES (8636, 'B03-02-25-01', 'STORAGE', '03', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8637, 'B03-02-25-02', 'STORAGE', '03', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:28');
INSERT INTO `t_location` VALUES (8638, 'B03-02-25-03', 'STORAGE', '03', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:27');
INSERT INTO `t_location` VALUES (8639, 'B03-02-26-01', 'STORAGE', '03', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8640, 'B03-02-26-02', 'STORAGE', '03', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8641, 'B03-02-26-03', 'STORAGE', '03', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8642, 'B03-02-27-01', 'STORAGE', '03', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:59:15');
INSERT INTO `t_location` VALUES (8643, 'B03-02-27-02', 'STORAGE', '03', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8644, 'B03-02-27-03', 'STORAGE', '03', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8645, 'B03-02-28-01', 'STORAGE', '03', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8646, 'B03-02-28-02', 'STORAGE', '03', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8647, 'B03-02-28-03', 'STORAGE', '03', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8648, 'B03-02-29-01', 'STORAGE', '03', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (8649, 'B03-02-29-02', 'STORAGE', '03', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (8650, 'B03-02-29-03', 'STORAGE', '03', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (8651, 'B03-02-30-01', 'STORAGE', '03', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (8652, 'B03-02-30-02', 'STORAGE', '03', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:07');
INSERT INTO `t_location` VALUES (8653, 'B03-02-30-03', 'STORAGE', '03', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:14:06');
INSERT INTO `t_location` VALUES (8654, 'B03-02-31-01', 'STORAGE', '03', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 10:14:40');
INSERT INTO `t_location` VALUES (8655, 'B03-02-31-02', 'STORAGE', '03', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8656, 'B03-02-31-03', 'STORAGE', '03', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8657, 'B03-02-32-01', 'STORAGE', '03', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8658, 'B03-02-32-02', 'STORAGE', '03', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8659, 'B03-02-32-03', 'STORAGE', '03', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:48');
INSERT INTO `t_location` VALUES (8660, 'B03-02-33-01', 'STORAGE', '03', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (8661, 'B03-02-33-02', 'STORAGE', '03', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (8662, 'B03-02-33-03', 'STORAGE', '03', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:14');
INSERT INTO `t_location` VALUES (8663, 'B03-02-34-01', 'STORAGE', '03', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8664, 'B03-02-34-02', 'STORAGE', '03', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8665, 'B03-02-34-03', 'STORAGE', '03', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:57');
INSERT INTO `t_location` VALUES (8666, 'B03-02-35-01', 'STORAGE', '03', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8667, 'B03-02-35-02', 'STORAGE', '03', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:22');
INSERT INTO `t_location` VALUES (8668, 'B03-02-35-03', 'STORAGE', '03', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:23');
INSERT INTO `t_location` VALUES (8669, 'B03-02-36-01', 'DOCK', '03', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-24 12:30:02');
INSERT INTO `t_location` VALUES (8670, 'B03-02-36-02', 'STORAGE', '03', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8671, 'B03-02-36-03', 'STORAGE', '03', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8672, 'B03-02-37-01', 'STORAGE', '03', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:32');
INSERT INTO `t_location` VALUES (8673, 'B03-02-37-02', 'STORAGE', '03', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8674, 'B03-02-37-03', 'STORAGE', '03', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:31');
INSERT INTO `t_location` VALUES (8675, 'B03-02-38-01', 'STORAGE', '03', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8676, 'B03-02-38-02', 'STORAGE', '03', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8677, 'B03-02-38-03', 'STORAGE', '03', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8678, 'B03-02-39-01', 'STORAGE', '03', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:41');
INSERT INTO `t_location` VALUES (8679, 'B03-02-39-02', 'STORAGE', '03', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8680, 'B03-02-39-03', 'STORAGE', '03', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:40');
INSERT INTO `t_location` VALUES (8681, 'B03-02-40-01', 'STORAGE', '03', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:37');
INSERT INTO `t_location` VALUES (8682, 'B03-02-40-02', 'STORAGE', '03', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (8683, 'B03-02-40-03', 'STORAGE', '03', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:38');
INSERT INTO `t_location` VALUES (8684, 'B03-02-41-01', 'STORAGE', '03', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8685, 'B03-02-41-02', 'STORAGE', '03', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8686, 'B03-02-41-03', 'STORAGE', '03', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8687, 'B03-02-42-01', 'STORAGE', '03', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8688, 'B03-02-42-02', 'STORAGE', '03', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8689, 'B03-02-42-03', 'STORAGE', '03', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:08:04');
INSERT INTO `t_location` VALUES (8690, 'B03-02-43-01', 'STORAGE', '03', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8691, 'B03-02-43-02', 'STORAGE', '03', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8692, 'B03-02-43-03', 'STORAGE', '03', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-17 11:44:59');
INSERT INTO `t_location` VALUES (8693, 'B03-02-44-01', 'STORAGE', '03', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (8694, 'B03-02-44-02', 'STORAGE', '03', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (8695, 'B03-02-44-03', 'STORAGE', '03', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-20 18:07:49');
INSERT INTO `t_location` VALUES (8696, 'B03-02-45-01', 'STORAGE', '03', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8697, 'B03-02-45-02', 'STORAGE', '03', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:13');
INSERT INTO `t_location` VALUES (8698, 'B03-02-45-03', 'STORAGE', '03', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-08-21 14:17:13');

-- ----------------------------
-- Table structure for t_plc_alarm_record
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_alarm_record`;
CREATE TABLE `t_plc_alarm_record`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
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
) ENGINE = InnoDB AUTO_INCREMENT = 7 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC告警记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_alarm_record
-- ----------------------------
INSERT INTO `t_plc_alarm_record` VALUES (1, 'RULE-PRESSURE-LOW', 'DEV-MB-02', 'airPressure', 'CRITICAL', 'OVER_LIMIT', 'ACTIVE', '设备 DEV-MB-02 气压过低: 4.2MPa', '{\"airPressure\":4.2}', '{\"deviceCode\":\"DEV-MB-02\",\"press\":4.2}', NULL, NULL, NULL, NULL, '2026-08-09 09:30:12', '2026-08-09 09:30:12');
INSERT INTO `t_plc_alarm_record` VALUES (2, 'RULE-TEMP-HIGH', 'DEV-S7-03', 'motorTemp', 'CRITICAL', 'OVER_LIMIT', 'ACTIVE', '设备 DEV-S7-03 电机温度过高: 98.0℃', '{\"motorTemp\":98.0}', '{\"deviceCode\":\"DEV-S7-03\",\"temp\":98.0}', NULL, NULL, NULL, NULL, '2026-08-09 10:05:00', '2026-08-09 10:05:00');
INSERT INTO `t_plc_alarm_record` VALUES (3, 'RULE-PRESSURE-LOW', 'DEV-MB-02', 'airPressure', 'MAJOR', 'OVER_LIMIT', 'ACK', '设备 DEV-MB-02 气压偏低: 5.6MPa', '{\"airPressure\":5.6}', '{\"deviceCode\":\"DEV-MB-02\",\"press\":5.6}', 'admin', '2026-08-09 08:45:00', '已通知动力车间检修', NULL, '2026-08-09 08:30:11', '2026-08-09 08:45:00');
INSERT INTO `t_plc_alarm_record` VALUES (4, 'RULE-STACK-LEVEL', 'DEV-S7-02', 'stackHeight', 'MINOR', 'OVER_LIMIT', 'CLOSED', '设备 DEV-S7-02 堆高接近上限: 12层', '{\"stackHeight\":12}', '{\"deviceCode\":\"DEV-S7-02\",\"height\":12}', 'admin', '2026-08-09 07:20:00', '人工确认后恢复', '2026-08-09 07:25:30', '2026-08-09 07:18:02', '2026-08-09 07:25:30');
INSERT INTO `t_plc_alarm_record` VALUES (5, 'RULE-DOCK-OCCUPIED', 'DEV-IO-02', 'dock01', 'INFO', 'CUSTOM', 'SHELVED', '出库口1长时间占用: 30分钟', '{\"dock01\":true}', '{\"deviceCode\":\"DEV-IO-02\",\"occupied\":true}', 'admin', '2026-08-09 06:00:00', '该工位规划中，静默', NULL, '2026-08-09 05:30:00', '2026-08-09 06:00:00');
INSERT INTO `t_plc_alarm_record` VALUES (6, 'RULE-TEMP-HIGH', 'DEV-S7-03', 'motorTemp', 'MINOR', 'OVER_LIMIT', 'CLOSED', '设备 DEV-S7-03 电机温度偏高: 86.5℃', '{\"motorTemp\":86.5}', '{\"deviceCode\":\"DEV-S7-03\",\"temp\":86.5}', 'admin', '2026-08-08 16:00:00', '温度回落正常', '2026-08-08 16:10:22', '2026-08-08 15:30:00', '2026-08-08 16:10:22');

-- ----------------------------
-- Table structure for t_plc_device
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_device`;
CREATE TABLE `t_plc_device`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码(唯一, 业务侧引用)',
  `device_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备名称',
  `ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC IP 地址',
  `port` int(0) NULL DEFAULT 102 COMMENT '端口, 默认 102',
  `rack` int(0) NULL DEFAULT 0 COMMENT '机架号 rack',
  `slot` int(0) NULL DEFAULT 1 COMMENT '槽号 slot',
  `plc_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC型号: S7-1200/S7-1500/S7-300/S7-400/S7-200/S7-200_SMART (产品化后仅S7协议有效)',
  `connect_timeout` int(0) NULL DEFAULT 3000 COMMENT '连接超时(ms)',
  `receive_timeout` int(0) NULL DEFAULT 3000 COMMENT '接收超时(ms)',
  `enabled` tinyint(0) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `protocol` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'S7' COMMENT '协议: S7/MODBUS_TCP',
  `modbus_unit_id` int(0) NULL DEFAULT 1 COMMENT 'Modbus从站地址(unitId), 仅 protocol=MODBUS_TCP 时生效',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '关联产品编码(t_plc_product.product_code)',
  `group_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '设备分组（如 入库区/出库区/输送线A段）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_code`(`device_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device
-- ----------------------------
INSERT INTO `t_plc_device` VALUES (4, 'DEV-S7-02', '2号输送线PLC(S7-1500)', '127.0.0.1', 102, 0, 1, 'S7-1500', 3000, 3000, 1, '输送线B段主控', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'S7', 1, 'S7-1500-STD', '输送线B段');
INSERT INTO `t_plc_device` VALUES (5, 'DEV-S7-03', '3号堆垛机PLC(S7-1200)', '127.0.0.1', 103, 0, 1, 'S7-1200', 3000, 3000, 1, '堆垛机控制（当前停用）', '2026-08-09 09:00:00', '2026-08-09 20:24:32', 'S7', 1, 'S7-1200-STD', '堆垛机区');
INSERT INTO `t_plc_device` VALUES (6, 'DEV-MB-02', '空压机Modbus采集', '127.0.0.1', 502, 0, 1, NULL, 3000, 3000, 1, '动力区空压机', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'MODBUS_TCP', 1, 'MODBUS-TCP-COMPRESSOR', '动力区');
INSERT INTO `t_plc_device` VALUES (7, 'DEV-IO-02', '出库口IO模块', '127.0.0.1', 10002, 0, 1, NULL, 3000, 3000, 1, '出库口4路光电', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'MODBUS_IO', 1, 'IO-MODULE-4CH', '出库区');

-- ----------------------------
-- Table structure for t_plc_device_stats
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_device_stats`;
CREATE TABLE `t_plc_device_stats`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `stat_date` date NOT NULL COMMENT '统计日期',
  `connect_count` int(0) NULL DEFAULT 0 COMMENT '今日连接次数',
  `disconnect_count` int(0) NULL DEFAULT 0 COMMENT '今日断开次数',
  `read_count` int(0) NULL DEFAULT 0 COMMENT '今日读取次数',
  `read_success` int(0) NULL DEFAULT 0 COMMENT '今日读取成功次数',
  `write_count` int(0) NULL DEFAULT 0 COMMENT '今日写入次数',
  `write_success` int(0) NULL DEFAULT 0 COMMENT '今日写入成功次数',
  `last_online_time` datetime(0) NULL DEFAULT NULL COMMENT '最后在线时间',
  `last_offline_time` datetime(0) NULL DEFAULT NULL COMMENT '最后离线时间',
  `current_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'OFFLINE' COMMENT '当前状态: ONLINE/OFFLINE/ERROR',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_date`(`device_code`, `stat_date`) USING BTREE,
  INDEX `idx_device_code`(`device_code`) USING BTREE,
  INDEX `idx_status`(`current_status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 22 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备运行统计表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device_stats
-- ----------------------------
INSERT INTO `t_plc_device_stats` VALUES (1, 'test001', '2026-08-09', 1, 4, 1590, 1587, 1, 1, '2026-08-09 19:43:57', '2026-08-09 19:33:21', 'ONLINE', '2026-08-09 18:01:52', '2026-08-09 18:01:52');
INSERT INTO `t_plc_device_stats` VALUES (2, 'test002', '2026-08-09', 1, 0, 0, 0, 0, 0, '2026-08-09 19:40:31', NULL, 'ONLINE', '2026-08-09 19:40:31', '2026-08-09 19:40:31');
INSERT INTO `t_plc_device_stats` VALUES (3, 'DEV-S7-02', '2026-08-09', 1, 0, 765, 763, 12, 12, '2026-08-09 11:00:00', NULL, 'ONLINE', '2026-08-09 09:00:00', '2026-08-09 11:00:00');
INSERT INTO `t_plc_device_stats` VALUES (4, 'DEV-S7-03', '2026-08-09', 1, 2, 446, 446, 0, 0, '2026-08-09 20:16:24', '2026-08-09 20:16:23', 'ONLINE', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_device_stats` VALUES (5, 'DEV-MB-02', '2026-08-09', 1, 1, 708, 703, 4, 4, '2026-08-09 10:30:00', '2026-08-09 08:00:00', 'ONLINE', '2026-08-09 09:00:00', '2026-08-09 10:30:00');
INSERT INTO `t_plc_device_stats` VALUES (6, 'DEV-IO-02', '2026-08-09', 8, 0, 480, 480, 0, 0, '2026-08-09 20:11:34', NULL, 'ONLINE', '2026-08-09 09:00:00', '2026-08-09 10:45:00');
INSERT INTO `t_plc_device_stats` VALUES (7, 'DEV-S7-01', '2026-08-08', 1, 0, 128, 126, 6, 6, '2026-08-08 15:00:00', NULL, 'ONLINE', '2026-08-08 09:00:00', '2026-08-08 15:00:00');
INSERT INTO `t_plc_device_stats` VALUES (8, 'DEV-S7-01', '2026-08-07', 2, 1, 118, 110, 8, 7, '2026-08-07 14:00:00', '2026-08-07 09:10:00', 'ONLINE', '2026-08-07 09:00:00', '2026-08-07 14:00:00');
INSERT INTO `t_plc_device_stats` VALUES (9, 'DEV-MB-01', '2026-08-08', 1, 0, 90, 90, 2, 2, '2026-08-08 15:00:00', NULL, 'ONLINE', '2026-08-08 09:00:00', '2026-08-08 15:00:00');
INSERT INTO `t_plc_device_stats` VALUES (10, 'DEV-IO-01', '2026-08-08', 1, 1, 200, 198, 0, 0, '2026-08-08 15:00:00', '2026-08-08 12:30:00', 'ONLINE', '2026-08-08 09:00:00', '2026-08-08 15:00:00');
INSERT INTO `t_plc_device_stats` VALUES (11, 'DEV-MB-02', '2026-08-12', 0, 0, 12, 12, 0, 0, NULL, NULL, 'ONLINE', '2026-08-12 09:05:44', '2026-08-12 09:05:44');
INSERT INTO `t_plc_device_stats` VALUES (12, 'DEV-S7-03', '2026-08-12', 0, 0, 11, 11, 0, 0, NULL, NULL, 'ONLINE', '2026-08-12 09:05:44', '2026-08-12 09:05:44');
INSERT INTO `t_plc_device_stats` VALUES (13, 'DEV-S7-02', '2026-08-12', 0, 0, 12, 12, 0, 0, NULL, NULL, 'ONLINE', '2026-08-12 09:05:44', '2026-08-12 09:05:44');
INSERT INTO `t_plc_device_stats` VALUES (14, 'DEV-MB-02', '2026-08-13', 0, 0, 6, 6, 0, 0, NULL, NULL, 'ONLINE', '2026-08-13 15:46:50', '2026-08-13 15:46:50');
INSERT INTO `t_plc_device_stats` VALUES (15, 'DEV-S7-02', '2026-08-13', 0, 0, 0, 0, 18, 18, NULL, NULL, 'OFFLINE', '2026-08-13 15:59:06', '2026-08-13 15:59:06');
INSERT INTO `t_plc_device_stats` VALUES (16, 'DEV-S7-02', '2026-08-14', 0, 0, 0, 0, 12, 12, NULL, NULL, 'OFFLINE', '2026-08-14 08:17:56', '2026-08-14 08:17:56');
INSERT INTO `t_plc_device_stats` VALUES (17, 'DEV-MB-02', '2026-08-14', 1, 1, 0, 0, 0, 0, '2026-08-14 09:05:16', '2026-08-14 09:05:38', 'OFFLINE', '2026-08-14 09:05:16', '2026-08-14 09:05:16');
INSERT INTO `t_plc_device_stats` VALUES (18, 'DEV-S7-03', '2026-08-14', 1, 1, 0, 0, 0, 0, '2026-08-14 09:05:17', '2026-08-14 09:05:38', 'OFFLINE', '2026-08-14 09:05:17', '2026-08-14 09:05:17');
INSERT INTO `t_plc_device_stats` VALUES (19, 'DEV-IO-02', '2026-08-18', 0, 2, 0, 0, 0, 0, NULL, '2026-08-18 13:50:22', 'OFFLINE', '2026-08-18 08:14:58', '2026-08-18 08:14:58');
INSERT INTO `t_plc_device_stats` VALUES (20, 'DEV-S7-02', '2026-08-18', 0, 0, 21, 21, 0, 0, NULL, NULL, 'ONLINE', '2026-08-18 16:53:57', '2026-08-18 16:53:57');
INSERT INTO `t_plc_device_stats` VALUES (21, 'DEV-MB-02', '2026-08-18', 0, 0, 15, 15, 0, 0, NULL, NULL, 'ONLINE', '2026-08-18 16:54:10', '2026-08-18 16:54:10');

-- ----------------------------
-- Table structure for t_plc_product
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_product`;
CREATE TABLE `t_plc_product`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '产品编码(唯一)',
  `product_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '产品名称',
  `protocol` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '协议: S7 / MODBUS_TCP / MODBUS_IO',
  `plc_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'S7-1200' COMMENT 'PLC型号(仅S7有效): S7-1200/S7-1500/S7-300/S7-400/S7-200',
  `default_ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '默认设备IP',
  `default_port` int(0) NULL DEFAULT 102 COMMENT '默认端口',
  `default_rack` int(0) NULL DEFAULT 0 COMMENT '默认机架号',
  `default_slot` int(0) NULL DEFAULT 1 COMMENT '默认槽号',
  `default_unit_id` int(0) NULL DEFAULT 1 COMMENT '默认Modbus从站地址(unitId)',
  `default_poll_interval` int(0) NULL DEFAULT 1000 COMMENT '默认轮询间隔(ms)',
  `enabled` tinyint(0) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  `version` int(0) NULL DEFAULT 1 COMMENT '物模型版本号，点表变更后自增，用于差量同步追溯',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_product_code`(`product_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品模板表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product
-- ----------------------------
INSERT INTO `t_plc_product` VALUES (2, 'S7-1500-STD', '西门子S7-1500标准版', 'S7', 'S7-1500', NULL, 102, 0, 1, 1, 1000, 1, '适用于所有S7-1500系列PLC（输送线/堆垛机）', '2026-08-09 09:00:00', '2026-08-09 09:00:00', 8);
INSERT INTO `t_plc_product` VALUES (3, 'MODBUS-TCP-COMPRESSOR', '空压机Modbus标准版', 'MODBUS_TCP', NULL, NULL, 502, 0, 1, 1, 1000, 1, '适用于空压机/动力设备Modbus TCP采集', '2026-08-09 09:00:00', '2026-08-09 09:00:00', 1);
INSERT INTO `t_plc_product` VALUES (4, 'IO-MODULE-4CH', 'IO无线模块-4路出库口光电', 'MODBUS_IO', NULL, NULL, 10002, 0, 1, 1, 500, 1, '4路离散输入光电传感器，功能码02，用于出库口', '2026-08-09 09:00:00', '2026-08-09 09:00:00', 1);

-- ----------------------------
-- Table structure for t_plc_product_variable
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_product_variable`;
CREATE TABLE `t_plc_product_variable`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '关联产品编码(t_plc_product.product_code)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名(业务侧引用, 如 agvArrived)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC地址, 如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `rw_direction` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'READ' COMMENT '读写方向: READ/WRITE/READ_WRITE',
  `poll_enable` tinyint(0) NULL DEFAULT 0 COMMENT '是否轮询(1轮询 0不轮询)',
  `poll_interval` int(0) NULL DEFAULT 1000 COMMENT '轮询间隔(ms), 仅在 poll_enable=1 时生效',
  `str_length` int(0) NULL DEFAULT 0 COMMENT 'STRING 类型读取长度(0=按S7字符串协议自动解析)',
  `write_verify` tinyint(0) NULL DEFAULT 0 COMMENT '写后回读校验(1开启: 写入后读回比对, 不一致判失败)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_product_var`(`product_code`, `var_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 66 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品物模型点表(设备从这里继承)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product_variable
-- ----------------------------
INSERT INTO `t_plc_product_variable` VALUES (1, 'test01', 'DB20.0.1', 'DB20.0.1', 'BOOL', 'READ_WRITE', 1, 1000, 0, 0, '', '2026-08-09 18:01:11', '2026-08-09 18:01:11');
INSERT INTO `t_plc_product_variable` VALUES (9, 'MODBUS-TCP-COMPRESSOR', 'airPressure', '4x100', 'REAL', 'READ', 1, 1000, 0, 0, '空气压力 MPa', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (10, 'MODBUS-TCP-COMPRESSOR', 'runHours', '4x102', 'REAL', 'READ', 1, 1000, 0, 0, '累计运行小时', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (11, 'MODBUS-TCP-COMPRESSOR', 'motorFreq', '4x104', 'REAL', 'READ', 1, 1000, 0, 0, '运行频率 Hz', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (12, 'MODBUS-TCP-COMPRESSOR', 'startStopCmd', '0x0', 'BOOL', 'WRITE', 0, 1000, 0, 0, '启停命令(0停1启)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (13, 'IO-MODULE-4CH', 'dock01', '1x0', 'BOOL', 'READ', 1, 500, 0, 0, '出库口1光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (14, 'IO-MODULE-4CH', 'dock02', '1x1', 'BOOL', 'READ', 1, 500, 0, 0, '出库口2光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (15, 'IO-MODULE-4CH', 'dock03', '1x2', 'BOOL', 'READ', 1, 500, 0, 0, '出库口3光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (16, 'IO-MODULE-4CH', 'dock04', '1x3', 'BOOL', 'READ', 1, 500, 0, 0, '出库口4光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (59, 'S7-1500-STD', 'palletAtDock', 'DB1.DBX0.0', 'BOOL', 'READ', 1, 1000, 0, 0, '托盘到位信号', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (60, 'S7-1500-STD', 'liftUpDone', 'DB1.DBX0.1', 'BOOL', 'READ', 1, 1000, 0, 0, '顶升到位', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (61, 'S7-1500-STD', 'liftDownDone', 'DB1.DBX0.2', 'BOOL', 'READ', 1, 1000, 0, 0, '下降到位', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (62, 'S7-1500-STD', 'conveyorFwd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送正转命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (63, 'S7-1500-STD', 'conveyorRev', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送反转命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (64, 'S7-1500-STD', 'stackHeight', 'DB1.DBW4', 'INT', 'READ', 1, 1000, 0, 0, '当前堆高(层)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_product_variable` VALUES (65, 'S7-1500-STD', 'flowRate', 'DB1.DBD8', 'REAL', 'READ', 1, 1000, 0, 0, '物料流量 t/h', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

-- ----------------------------
-- Table structure for t_plc_rule
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule`;
CREATE TABLE `t_plc_rule`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '规则编码(唯一, 业务侧引用)',
  `rule_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '规则名称',
  `enabled` tinyint(0) NULL DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  `trigger_mode` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'EDGE' COMMENT '触发方式: EDGE(跳变触发一次)/LEVEL(持续满足按间隔重发)',
  `debounce_ms` int(0) NULL DEFAULT 0 COMMENT '防抖/最小触发间隔(ms), 仅 LEVEL 模式生效',
  `logic_expr` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '逻辑表达式(引用条件alias, 支持 AND/OR/NOT/括号), 为空=全部AND',
  `hold_ms` int(0) NULL DEFAULT 0 COMMENT '持续满足毫秒数(0=立即触发)',
  `cooldown_ms` int(0) NULL DEFAULT 0 COMMENT '触发后冷却毫秒(0=无)',
  `error_policy` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'FAIL' COMMENT '读失败策略: FAIL(视为不满足)/SKIP(本拍跳过, 保留状态)',
  `action_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'EVENT' COMMENT '动作类型: WEBHOOK/EVENT, 可逗号分隔多动作(如 EVENT,WEBHOOK)',
  `action_config` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作配置(JSON), 如 {\"url\":\"http://...\",\"method\":\"POST\"}',
  `payload_template` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '动作载荷模板(JSON), 用 ${别名} 引用捕获到的PLC值',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_rule_code`(`rule_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则头' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule
-- ----------------------------
INSERT INTO `t_plc_rule` VALUES (1, 'RULE-PRESSURE-LOW', '空压机气压过低告警', 0, 'EDGE', 0, NULL, 0, 10000, 'FAIL', 'ALARM_NATIVE', '{\"alarmLevel\":\"CRITICAL\",\"alarmType\":\"OVER_LIMIT\",\"message\":\"设备 {deviceCode} 气压过低: ${press}MPa\"}', '{\"deviceCode\":\"${deviceCode}\",\"press\":${press}}', '空压机压力 < 6.0 MPa 触发本地告警', '2026-08-09 09:00:00', '2026-08-13 17:25:59');
INSERT INTO `t_plc_rule` VALUES (2, 'RULE-STACK-LEVEL', '堆高超限停输送', 0, 'EDGE', 0, NULL, 0, 5000, 'FAIL', 'WRITE,EVENT', '{\"url\":\"http://localhost:8080/api/wcs/stack/callback\",\"method\":\"POST\"}', '{\"deviceCode\":\"${deviceCode}\",\"height\":${height}}', '堆高 > 12 层 → 写停止输送 + 通知业务', '2026-08-09 09:00:00', '2026-08-12 09:07:17');
INSERT INTO `t_plc_rule` VALUES (3, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 0, 'LEVEL', 1000, NULL, 2000, 0, 'SKIP', 'WEBHOOK', '{\"url\":\"http://localhost:8080/api/wcs/dock/occupied\",\"method\":\"POST\"}', '{\"deviceCode\":\"${deviceCode}\",\"occupied\":${occupied}}', '出库口1光电遮挡持续2秒 → 上报占用', '2026-08-09 09:00:00', '2026-08-13 17:26:52');

-- ----------------------------
-- Table structure for t_plc_rule_condition
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_condition`;
CREATE TABLE `t_plc_rule_condition`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_id` bigint(0) NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '点表变量名(填了则从点表取地址+类型)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定)',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'BOOL' COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `operator` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '运算符: EQ/NE/GT/GE/LT/LE/TRUE/FALSE/BETWEEN',
  `expected_value` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '期望值(按类型解析); BETWEEN 用 \"min,max\"',
  `alias` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '该条件值的输出名, 用于 ${别名} 替换',
  `bit_index` int(0) NULL DEFAULT NULL COMMENT '位提取(整型有效): 取该bit作为BOOL(0/1)再比较',
  `seq` int(0) NULL DEFAULT 0 COMMENT '排序',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_id`(`rule_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则-条件行' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_condition
-- ----------------------------
INSERT INTO `t_plc_rule_condition` VALUES (1, 3, 'DEV-MB-02', 'airPressure', '4x100', 'REAL', 'LT', '6.0', 'press', NULL, 1, '气压低于6.0MPa', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_rule_condition` VALUES (2, 4, 'DEV-S7-02', 'stackHeight', 'DB1.DBW4', 'INT', 'GT', '12', 'height', NULL, 1, '堆高超过12层', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_rule_condition` VALUES (3, 5, 'DEV-IO-02', 'dock01', '1x0', 'BOOL', 'TRUE', NULL, 'occupied', NULL, 1, '出库口1光电遮挡', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

-- ----------------------------
-- Table structure for t_plc_rule_write
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_rule_write`;
CREATE TABLE `t_plc_rule_write`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_id` bigint(0) NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '目标设备编码(写回哪台PLC)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '点表变量名(填了则地址/类型取自点表)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定; Modbus用 0x/1x/3x/4x+偏移, 如 4x100)',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '写入数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `write_value` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '写入值模板(支持 ${别名} 引用捕获值, 如 1 / ${agvId} / true)',
  `seq` int(0) NULL DEFAULT 1 COMMENT '执行顺序',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_rule_id`(`rule_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC规则写回动作表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_write
-- ----------------------------
INSERT INTO `t_plc_rule_write` VALUES (1, 4, 'DEV-S7-02', 'conveyorFwd', 'DB1.DBX1.0', 'BOOL', '0', 1, '堆高超限停输送', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

-- ----------------------------
-- Table structure for t_plc_variable
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable`;
CREATE TABLE `t_plc_variable`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '关联设备编码(t_plc_device.device_code)',
  `var_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名(业务侧引用, 如 agvArrived)',
  `var_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'PLC地址, 如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0',
  `data_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  `rw_direction` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'READ' COMMENT '读写方向: READ/WRITE/READ_WRITE',
  `poll_enable` tinyint(0) NULL DEFAULT 0 COMMENT '是否轮询(1轮询 0不轮询)',
  `poll_interval` int(0) NULL DEFAULT 1000 COMMENT '轮询间隔(ms), 仅在 poll_enable=1 时生效',
  `str_length` int(0) NULL DEFAULT 0 COMMENT 'STRING 类型读取长度(0=按S7字符串协议自动解析)',
  `write_verify` tinyint(0) NULL DEFAULT 0 COMMENT '写后回读校验(1开启: 写入后读回比对, 不一致判失败)',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_var`(`device_code`, `var_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 26 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量点表配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable
-- ----------------------------
INSERT INTO `t_plc_variable` VALUES (2, 'DEV-S7-02', 'palletAtDock', 'DB1.DBX0.0', 'BOOL', 'READ', 0, 1000, 0, 0, '托盘到位信号', '2026-08-09 09:00:00', '2026-08-18 16:53:56');
INSERT INTO `t_plc_variable` VALUES (3, 'DEV-S7-02', 'liftUpDone', 'DB1.DBX0.1', 'BOOL', 'READ', 0, 1000, 0, 0, '顶升到位', '2026-08-09 09:00:00', '2026-08-18 16:53:56');
INSERT INTO `t_plc_variable` VALUES (4, 'DEV-S7-02', 'liftDownDone', 'DB1.DBX0.2', 'BOOL', 'READ', 0, 1000, 0, 0, '下降到位', '2026-08-09 09:00:00', '2026-08-18 16:53:56');
INSERT INTO `t_plc_variable` VALUES (5, 'DEV-S7-02', 'conveyorFwd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送正转命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (6, 'DEV-S7-02', 'conveyorRev', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送反转命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (7, 'DEV-S7-02', 'stackHeight', 'DB1.DBW4', 'INT', 'READ', 0, 1000, 0, 0, '当前堆高(层)', '2026-08-09 09:00:00', '2026-08-18 16:53:56');
INSERT INTO `t_plc_variable` VALUES (8, 'DEV-S7-02', 'flowRate', 'DB1.DBD8', 'REAL', 'READ', 0, 1000, 0, 0, '物料流量 t/h', '2026-08-09 09:00:00', '2026-08-18 16:53:56');
INSERT INTO `t_plc_variable` VALUES (9, 'DEV-S7-03', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ', 0, 1000, 0, 0, 'AGV到位信号', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (10, 'DEV-S7-03', 'convRun', 'DB1.DBX0.1', 'BOOL', 'READ', 0, 1000, 0, 0, '输送线运行状态', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (11, 'DEV-S7-03', 'faultCode', 'DB1.DBW2', 'INT', 'READ', 0, 1000, 0, 0, '故障码 0=正常', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (12, 'DEV-S7-03', 'motorTemp', 'DB1.DBD4', 'REAL', 'READ', 0, 1000, 0, 0, '电机温度 ℃', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (13, 'DEV-S7-03', 'motorSpeed', 'DB1.DBD8', 'REAL', 'READ', 0, 1000, 0, 0, '电机转速 rpm', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (14, 'DEV-S7-03', 'sysReady', 'M0.0', 'BOOL', 'READ', 0, 1000, 0, 0, '系统就绪', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (15, 'DEV-S7-03', 'startCmd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '启动命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (16, 'DEV-S7-03', 'stopCmd', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '停止命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (17, 'DEV-S7-03', 'speedSet', 'DB1.DBD12', 'REAL', 'WRITE', 0, 1000, 0, 0, '速度设定', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (18, 'DEV-MB-02', 'airPressure', '4x100', 'REAL', 'READ', 0, 1000, 0, 0, '空气压力 MPa', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (19, 'DEV-MB-02', 'runHours', '4x102', 'REAL', 'READ', 0, 1000, 0, 0, '累计运行小时', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (20, 'DEV-MB-02', 'motorFreq', '4x104', 'REAL', 'READ', 0, 1000, 0, 0, '运行频率 Hz', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (21, 'DEV-MB-02', 'startStopCmd', '0x0', 'BOOL', 'WRITE', 0, 1000, 0, 0, '启停命令(0停1启)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (22, 'DEV-IO-02', 'dock01', '1x0', 'BOOL', 'READ', 0, 500, 0, 0, '出库口1光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (23, 'DEV-IO-02', 'dock02', '1x1', 'BOOL', 'READ', 0, 500, 0, 0, '出库口2光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (24, 'DEV-IO-02', 'dock03', '1x2', 'BOOL', 'READ', 0, 500, 0, 0, '出库口3光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (25, 'DEV-IO-02', 'dock04', '1x3', 'BOOL', 'READ', 0, 500, 0, 0, '出库口4光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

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
  `priority` int(0) NOT NULL DEFAULT 99 COMMENT '优先级',
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'POOLING' COMMENT '状态：POOLING / ORCHESTRATING / ORCHESTRATED / FAILED / CANCELLED',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '入池时间',
  `max_height` int(0) NULL DEFAULT NULL COMMENT '入库最大堆高（仅入库单保存，单位按 WMS 约定）',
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
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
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
  `replenish_threshold` int(0) NULL DEFAULT 3 COMMENT '补空架阈值',
  `replenish_interval_sec` int(0) NULL DEFAULT 30 COMMENT '补空架检测间隔(秒)',
  `order_pool_enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用蓄单池',
  `accumulation_seconds` int(0) NULL DEFAULT 300 COMMENT '蓄单倒计时(秒)',
  `max_active_channels` int(0) NULL DEFAULT 1 COMMENT '最大活跃通道数',
  `max_wait_minutes` int(0) NULL DEFAULT 30 COMMENT '单巷道最大等待时间(分钟)，超时强制切换',
  `retry_interval_ms` bigint(0) NULL DEFAULT 3000 COMMENT '编排失败重试间隔(毫秒)',
  `timeout_check_interval_ms` bigint(0) NULL DEFAULT 30000 COMMENT '超时检查间隔(毫秒)',
  `aisle_priority_enabled` tinyint(1) NULL DEFAULT 0 COMMENT '是否启用巷道优先调度',
  `aisle_priority_max_wait_ms` bigint(0) NULL DEFAULT 600000 COMMENT '防饥饿最大等待时间(ms)',
  `hot_aisle_enabled` tinyint(1) NULL DEFAULT 0 COMMENT '是否启用热力巷道优先调度',
  `high_priority_aisles` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '热力巷道白名单，如 A01,A02,A03',
  `hot_aisle_boost_factor` int(0) NULL DEFAULT 2 COMMENT '热力巷道排单优先级倍率，默认2',
  `task_flow_rules` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '任务流向规则 JSON，定义各任务类型的源位/目标位区域映射',
  `inbound_task_labels` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '{}' COMMENT '入库任务标签映射 JSON，如 {\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_scene_code`(`scene_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 103 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '仓库场景配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_scene_config
-- ----------------------------
INSERT INTO `t_scene_config` VALUES (103, 'STANDARD', '移动支架仓库', '移动支架仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度', 1, 1, 1, 1, 1, 1, 1, '[\"NormalInboundStrategy\",\"InboundWithClearStrategy\"]', '[\"NormalOutboundStrategy\",\"OutboundWithReplenishStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[\"NormalMoveStrategy\"]', '(A04)', 0, 'NORMAL', 0, 0, 3, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:12', '2026-08-25 17:58:34');
INSERT INTO `t_scene_config` VALUES (104, 'LATENT_ONLY', '纯潜伏仓库', '仅使用潜伏AGV顶升搬运，无搬运AGV，适合小型仓库', 0, 1, 0, 1, 1, 0, 1, '[\"LatentOnlyInboundStrategy\"]', '[\"LatentOnlyOutboundStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[]', '', 0, 'NORMAL', 0, 0, 3, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:12', '2026-08-25 17:58:12');
INSERT INTO `t_scene_config` VALUES (105, 'INBOUND_ONLY', '纯入库仓库', '仅支持入库操作，出库和移库被禁用，适合进货旺季', 0, 1, 1, 1, 0, 0, 1, '[\"NormalInboundStrategy\",\"InboundWithClearStrategy\"]', '[]', '[\"CrossAreaReplenishStrategy\"]', '[]', '(A04)', 0, 'NORMAL', 0, 1, 5, 15, 0, 120, 2, 30, 3000, 30000, 0, 300000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:12', '2026-08-25 17:58:12');
INSERT INTO `t_scene_config` VALUES (106, 'DIRECT_CARRY_NO_RACK', '直接搬运仓库（无空架）', '无空架仓库：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态', 0, 0, 1, 1, 1, 1, 0, '[\"DirectCarryNoRackStrategy\"]', '[\"DirectCarryNoRackStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 1, 'NO_DOCK', 0, 0, 0, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:12', '2026-08-25 17:58:12');
INSERT INTO `t_scene_config` VALUES (107, 'GLOBAL_DIRECT', '全域直运仓库', '所有巷道均为直运模式，搬运AGV直达，无需潜伏AGV和接驳位', 0, 0, 1, 1, 1, 1, 0, '[\"DirectCarryStrategy\"]', '[\"DirectCarryStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 1, 'SKIP', 0, 0, 0, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:13', '2026-08-25 17:58:13');
INSERT INTO `t_scene_config` VALUES (108, 'OUTBOUND_ONLY', '纯出库仓库', '仅支持出库操作，入库和移库被禁用，适合发货旺季、退货仓', 0, 1, 1, 0, 1, 0, 1, '[]', '[\"NormalOutboundStrategy\",\"OutboundWithReplenishStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[]', '(A04)', 0, 'NORMAL', 0, 1, 5, 15, 0, 120, 2, 30, 3000, 30000, 0, 300000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-25 17:58:13', '2026-08-25 17:58:13');
INSERT INTO `t_scene_config` VALUES (109, 'FIXED_DOCK', '固定支架仓库', '接驳区固定支架常驻：潜伏AGV放货/取货于固定支架，搬运AGV转运存储位，支架不移动', 0, 1, 1, 1, 1, 1, 0, '[\"FixedDockInboundStrategy\"]', '[\"FixedDockOutboundStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 0, 'NORMAL', 1, 0, 0, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}', '2026-08-26 00:00:00', '2026-08-26 00:00:00');

-- ----------------------------
-- Table structure for t_task_plan
-- ----------------------------
DROP TABLE IF EXISTS `t_task_plan`;
CREATE TABLE `t_task_plan`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务单号，唯一',
  `task_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务类型：INBOUND/OUTBOUND/CROSS_AREA_REPLENISH',
  `current_step_index` int(0) NOT NULL DEFAULT -1 COMMENT '当前步骤指针（0-based，-1=未开始）',
  `total_steps` int(0) NOT NULL DEFAULT 0 COMMENT '总步骤数',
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
) ENGINE = InnoDB AUTO_INCREMENT = 437 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务计划表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_plan
-- ----------------------------
INSERT INTO `t_task_plan` VALUES (276, 'SYS-30F75D03', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-01-01-10-1', 'SYSTEM', '2026-07-29 14:10:01', '2026-07-29 14:27:42');
INSERT INTO `t_task_plan` VALUES (277, 'SYS-350DAB58', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-02-01-34-1', 'SYSTEM', '2026-07-29 14:28:01', '2026-07-29 14:36:45');
INSERT INTO `t_task_plan` VALUES (278, 'SYS-753E64A4', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-28-1', 'ST-02-01-45-1', 'SYSTEM', '2026-07-29 14:37:09', '2026-07-29 14:43:29');
INSERT INTO `t_task_plan` VALUES (279, 'SYS-D6C4F191', '入库', 2, 2, 'DONE', 'ST-04-02-28-1', 'ST-01-01-04-4', 'SYSTEM', '2026-07-29 14:44:07', '2026-07-29 16:33:02');
INSERT INTO `t_task_plan` VALUES (280, 'AUTO-260729000001', '跨区补空架', 1, 1, 'DONE', 'ST-02-02-26-1', 'ST-04-02-25-1', 'SYSTEM', '2026-07-29 16:24:34', '2026-07-29 16:32:55');
INSERT INTO `t_task_plan` VALUES (281, 'AUTO-260729000002', '跨区补空架', 1, 1, 'DONE', 'ST-02-02-25-1', 'ST-04-02-26-1', 'SYSTEM', '2026-07-29 16:25:04', '2026-07-29 16:33:08');
INSERT INTO `t_task_plan` VALUES (282, 'AUTO-260729000003', '跨区补空架', 1, 1, 'DONE', 'ST-02-01-26-1', 'ST-04-02-24-1', 'SYSTEM', '2026-07-29 16:26:34', '2026-07-29 16:33:15');
INSERT INTO `t_task_plan` VALUES (283, 'SYS-A3DCE47F', '移库', 1, 1, 'DONE', 'ST-02-01-45-1', 'ST-03-01-39-1', 'SYSTEM', '2026-07-29 17:09:17', '2026-07-29 17:09:20');
INSERT INTO `t_task_plan` VALUES (284, 'SYS-1EE0B695', '余料回库', 2, 2, 'DONE', 'ST-04-02-20-1', 'ST-02-02-13-1', 'SYSTEM', '2026-07-29 17:58:26', '2026-07-30 17:03:16');
INSERT INTO `t_task_plan` VALUES (285, 'SYS-0698DD9F', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-02-18-1', 'SYSTEM', '2026-07-30 17:03:59', '2026-07-30 17:04:04');
INSERT INTO `t_task_plan` VALUES (286, 'SYS-CDB0989A', '出库', 2, 2, 'DONE', 'ST-02-02-18-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-30 17:04:46', '2026-07-30 17:05:35');
INSERT INTO `t_task_plan` VALUES (287, 'SYS-90F2D689', '余料回库', 2, 2, 'DONE', 'ST-04-02-20-1', 'ST-02-02-15-1', 'SYSTEM', '2026-07-30 17:31:30', '2026-07-30 17:31:35');
INSERT INTO `t_task_plan` VALUES (288, 'SYS-9F26689F', '出库', 0, 2, 'CANCELLED', 'ST-02-02-15-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-30 18:45:28', '2026-07-30 18:46:25');
INSERT INTO `t_task_plan` VALUES (289, 'SYS-3A04170F', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-15-1', 'ST-04-02-20-1', 'WMS', '2026-07-30 18:57:02', '2026-07-30 19:12:11');
INSERT INTO `t_task_plan` VALUES (290, 'SYS-07E56878', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-15-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-30 19:17:43', '2026-07-30 19:18:26');
INSERT INTO `t_task_plan` VALUES (291, 'SYS-741C088C', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-15-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-30 19:19:07', '2026-07-30 19:52:15');
INSERT INTO `t_task_plan` VALUES (292, 'SYS-8F9EC16C', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-15-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-30 19:52:31', '2026-07-31 09:07:40');
INSERT INTO `t_task_plan` VALUES (293, 'SYS-A930151B', '出库', 2, 2, 'DONE', 'ST-02-02-30-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-31 21:27:15', '2026-07-31 21:27:31');
INSERT INTO `t_task_plan` VALUES (294, 'SYS-33046205', '余料回库', 0, 2, 'CANCELLED', 'ST-04-02-20-1', 'ST-02-02-20-1', 'SYSTEM', '2026-08-01 00:04:38', '2026-08-01 23:50:54');
INSERT INTO `t_task_plan` VALUES (295, 'SYS-834D009D', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-09-1', 'ST-04-02-21-1', 'SYSTEM', '2026-08-02 16:11:05', '2026-08-02 16:11:16');
INSERT INTO `t_task_plan` VALUES (296, 'SYS-257EC514', '移库', 0, 1, 'CANCELLED', 'ST-01-02-09-1', 'ST-01-02-14-1', 'SYSTEM', '2026-08-02 16:11:23', '2026-08-02 16:11:27');
INSERT INTO `t_task_plan` VALUES (297, 'SYS-6FB880D6', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-09-1', 'ST-04-02-21-1', 'SYSTEM', '2026-08-02 16:18:11', '2026-08-02 16:18:18');
INSERT INTO `t_task_plan` VALUES (298, 'SYS-F2CF6C9E', '移库', 1, 1, 'DONE', 'ST-01-02-09-1', 'ST-01-02-10-1', 'SYSTEM', '2026-08-02 16:18:22', '2026-08-02 16:18:28');
INSERT INTO `t_task_plan` VALUES (299, 'SYS-28EE97AE', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-02-02-18-1', 'SYSTEM', '2026-08-02 16:21:27', '2026-08-02 16:25:00');
INSERT INTO `t_task_plan` VALUES (300, 'SYS-54C37CCE', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-01-17-1', 'SYSTEM', '2026-08-02 16:29:33', '2026-08-02 16:29:40');
INSERT INTO `t_task_plan` VALUES (301, 'SYS-3D2B9E29', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-10-1', 'ST-04-02-21-1', 'SYSTEM', '2026-08-02 16:48:33', '2026-08-02 21:04:22');
INSERT INTO `t_task_plan` VALUES (302, 'SYS-BD0ED879', '移库', 0, 1, 'CANCELLED', 'ST-03-01-17-1', 'ST-02-02-04-1', 'SYSTEM', '2026-08-02 16:55:56', '2026-08-02 20:53:01');
INSERT INTO `t_task_plan` VALUES (303, 'SYS-3DC5087E', '出库', 0, 2, 'CANCELLED', 'ST-03-01-17-1', 'ST-04-02-22-1', 'SYSTEM', '2026-08-02 21:04:30', '2026-08-03 21:24:43');
INSERT INTO `t_task_plan` VALUES (304, 'SYS-FA2158BA', '移库', 1, 1, 'DONE', 'ST-02-02-12-1', 'ST-02-02-17-1', 'SYSTEM', '2026-08-03 22:43:13', '2026-08-03 22:43:21');
INSERT INTO `t_task_plan` VALUES (305, 'SYS-39660637', '移库', 0, 1, 'CANCELLED', 'ST-02-02-09-1', 'ST-02-02-14-1', 'SYSTEM', '2026-08-03 23:30:44', '2026-08-04 22:05:34');
INSERT INTO `t_task_plan` VALUES (306, 'SYS-70A328E3', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-09-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-04 22:05:46', '2026-08-05 13:38:33');
INSERT INTO `t_task_plan` VALUES (307, 'SYS-81400F1E', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-09-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-05 14:41:08', '2026-08-05 14:41:16');
INSERT INTO `t_task_plan` VALUES (308, 'SYS-A359AC00', '余料回库', 2, 2, 'DONE', 'ST-04-02-20-1', 'ST-02-01-16-1', 'SYSTEM', '2026-08-05 14:53:14', '2026-08-05 14:59:03');
INSERT INTO `t_task_plan` VALUES (309, 'SYS-C379C1C1', '出库', 2, 2, 'DONE', 'ST-02-01-16-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-05 14:59:10', '2026-08-05 15:30:42');
INSERT INTO `t_task_plan` VALUES (310, 'SYS-8B427848', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-12-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-05 21:26:13', '2026-08-05 23:16:15');
INSERT INTO `t_task_plan` VALUES (311, 'SYS-BFA7188E', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-12-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-05 23:21:35', '2026-08-06 13:57:25');
INSERT INTO `t_task_plan` VALUES (312, 'SYS-77988E2D', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-16-1', 'ST-04-02-20-1', 'SYSTEM', '2026-08-06 13:57:36', '2026-08-06 14:01:13');
INSERT INTO `t_task_plan` VALUES (313, 'SYS-08D1D209', '入库', 0, 2, 'CANCELLED', 'B04-02-24-01', 'B01-01-25-01', 'SYSTEM', '2026-08-07 19:38:56', '2026-08-07 20:32:44');
INSERT INTO `t_task_plan` VALUES (314, 'SYS-415DB710', '入库', 0, 2, 'CANCELLED', 'B04-02-23-01', 'B03-01-20-01', 'SYSTEM', '2026-08-07 19:38:56', '2026-08-07 20:32:45');
INSERT INTO `t_task_plan` VALUES (315, 'SYS-CB2478F6', '入库', 0, 2, 'CANCELLED', 'B04-02-23-01', 'B03-02-22-01', 'SYSTEM', '2026-08-08 00:35:39', '2026-08-08 00:38:44');
INSERT INTO `t_task_plan` VALUES (316, 'SYS-3A4F59AD', '入库', 2, 2, 'DONE', 'B04-02-24-01', 'B03-02-26-01', 'SYSTEM', '2026-08-08 00:35:39', '2026-08-08 00:52:04');
INSERT INTO `t_task_plan` VALUES (317, 'SYS-B0B261F0', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-02-21-01', 'SYSTEM', '2026-08-08 00:38:56', '2026-08-08 00:52:07');
INSERT INTO `t_task_plan` VALUES (318, 'SYS-3D9374EA', '入库(含腾位)', 3, 3, 'DONE', 'B04-02-25-01', 'B03-02-24-01', 'WMS', '2026-08-08 00:53:22', '2026-08-08 00:54:11');
INSERT INTO `t_task_plan` VALUES (319, 'SYS-E5A4D488', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-02-22-01', 'SYSTEM', '2026-08-08 00:55:43', '2026-08-08 00:55:54');
INSERT INTO `t_task_plan` VALUES (320, 'SYS-8A823E74', '入库', 2, 2, 'DONE', 'B04-02-24-01', 'B03-02-26-01', 'SYSTEM', '2026-08-08 00:55:43', '2026-08-08 00:55:56');
INSERT INTO `t_task_plan` VALUES (321, 'SYS-8EA193F1', '入库(含腾位)', 0, 3, 'CANCELLED', 'B04-02-25-01', 'B03-01-26-01', 'SYSTEM', '2026-08-08 00:56:03', '2026-08-08 00:57:10');
INSERT INTO `t_task_plan` VALUES (322, 'SYS-F84E0BF8', '出库', 0, 2, 'CANCELLED', 'B03-02-22-01', 'B04-02-18-01', 'SYSTEM', '2026-08-08 14:09:45', '2026-08-08 15:48:13');
INSERT INTO `t_task_plan` VALUES (323, 'SYS-BC97E058', '出库', 2, 2, 'DONE', 'B03-02-22-01', 'B04-02-18-01', 'SYSTEM', '2026-08-10 13:34:37', '2026-08-10 13:34:42');
INSERT INTO `t_task_plan` VALUES (324, 'SYS-69254A36', '出库', 2, 2, 'DONE', 'B02-01-20-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 12:42:39', '2026-08-12 12:42:44');
INSERT INTO `t_task_plan` VALUES (325, 'SYS-4F8D8802', '出库', 2, 2, 'DONE', 'B02-01-24-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 12:50:34', '2026-08-12 12:52:31');
INSERT INTO `t_task_plan` VALUES (326, 'SYS-AA82228E', '出库', 2, 2, 'DONE', 'B02-02-20-01', 'B04-02-19-01', 'SYSTEM', '2026-08-12 12:50:41', '2026-08-12 12:52:32');
INSERT INTO `t_task_plan` VALUES (327, 'SYS-995157D4', '移库', 0, 1, 'CANCELLED', 'B02-01-19-01', 'B02-01-22-01', 'SYSTEM', '2026-08-12 12:52:54', '2026-08-12 12:53:06');
INSERT INTO `t_task_plan` VALUES (328, 'SYS-45CD0968', '移库', 0, 1, 'CANCELLED', 'B02-02-19-01', 'B02-02-22-01', 'SYSTEM', '2026-08-12 12:52:57', '2026-08-12 12:53:05');
INSERT INTO `t_task_plan` VALUES (329, 'SYS-BF9CE083', '移库', 0, 1, 'CANCELLED', 'B02-01-19-01', 'B02-01-22-01', 'SYSTEM', '2026-08-12 12:53:25', '2026-08-12 12:59:28');
INSERT INTO `t_task_plan` VALUES (330, 'SYS-11981953', '移库', 0, 1, 'CANCELLED', 'B02-02-19-01', 'B02-02-22-01', 'SYSTEM', '2026-08-12 12:53:29', '2026-08-12 12:59:27');
INSERT INTO `t_task_plan` VALUES (331, 'SYS-994138CF', '出库', 2, 2, 'DONE', 'B01-01-19-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 13:03:12', '2026-08-12 13:03:57');
INSERT INTO `t_task_plan` VALUES (332, 'SYS-896F0E66', '出库', 2, 2, 'DONE', 'B01-02-19-01', 'B04-02-19-01', 'SYSTEM', '2026-08-12 13:03:12', '2026-08-12 13:03:29');
INSERT INTO `t_task_plan` VALUES (333, 'SYS-6CF0DAD9', '出库', 2, 2, 'DONE', 'B02-01-19-01', 'B04-02-20-01', 'SYSTEM', '2026-08-12 13:03:38', '2026-08-12 13:04:54');
INSERT INTO `t_task_plan` VALUES (334, 'SYS-35E820BF', '出库', 2, 2, 'DONE', 'B02-02-19-01', 'B04-02-21-01', 'SYSTEM', '2026-08-12 13:03:38', '2026-08-12 13:04:02');
INSERT INTO `t_task_plan` VALUES (335, 'SYS-81A4B015', '出库', 2, 2, 'DONE', 'B03-01-19-01', 'B04-02-22-01', 'SYSTEM', '2026-08-12 13:04:04', '2026-08-12 13:04:47');
INSERT INTO `t_task_plan` VALUES (336, 'SYS-36A6E71F', '移库', 0, 1, 'CANCELLED', 'B03-01-13-01', 'B03-01-17-01', 'SYSTEM', '2026-08-12 15:07:16', '2026-08-12 15:09:24');
INSERT INTO `t_task_plan` VALUES (337, 'SYS-3C76B02D', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-02-23-01', 'SYSTEM', '2026-08-12 15:10:29', '2026-08-12 15:10:39');
INSERT INTO `t_task_plan` VALUES (338, 'SYS-3515D2D0', '移库', 0, 1, 'CANCELLED', 'B02-02-14-01', 'B02-02-18-01', 'SYSTEM', '2026-08-12 15:12:57', '2026-08-12 15:13:39');
INSERT INTO `t_task_plan` VALUES (339, 'SYS-2AE2ED6E', '出库', 0, 2, 'CANCELLED', 'B03-02-23-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 15:17:01', '2026-08-12 15:17:41');
INSERT INTO `t_task_plan` VALUES (340, 'SYS-6FEB1CCE', '移库', 0, 1, 'CANCELLED', 'B03-02-09-01', 'B03-02-13-01', 'SYSTEM', '2026-08-12 15:17:52', '2026-08-12 15:35:06');
INSERT INTO `t_task_plan` VALUES (341, 'SYS-07280253', '移库', 1, 1, 'DONE', 'B03-01-14-01', 'B03-01-19-01', 'SYSTEM', '2026-08-12 15:35:11', '2026-08-12 15:35:15');
INSERT INTO `t_task_plan` VALUES (342, 'SYS-4B8A8AC0', '入库', 0, 2, 'CANCELLED', 'B04-02-23-01', 'B03-01-21-01', 'SYSTEM', '2026-08-12 15:35:38', '2026-08-12 15:35:43');
INSERT INTO `t_task_plan` VALUES (343, 'SYS-3AB99248', '出库(含补空架)', 0, 3, 'CANCELLED', 'B01-02-24-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 15:37:03', '2026-08-12 15:37:11');
INSERT INTO `t_task_plan` VALUES (344, 'SYS-B4FD7310', '出库', 0, 2, 'CANCELLED', 'B03-01-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-12 16:36:24', '2026-08-13 09:28:14');
INSERT INTO `t_task_plan` VALUES (345, 'SYS-6922837B', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B02-01-25-01', 'SYSTEM', '2026-08-13 10:19:17', '2026-08-13 10:19:54');
INSERT INTO `t_task_plan` VALUES (346, 'SYS-A882527B', '出库', 2, 2, 'DONE', 'B03-01-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-17 11:22:00', '2026-08-17 11:22:06');
INSERT INTO `t_task_plan` VALUES (347, 'SYS-1443234D', '出库(直运)', 1, 1, 'DONE', 'B02-01-25-01', 'B04-02-13-01', 'SYSTEM', '2026-08-17 11:44:03', '2026-08-17 11:44:06');
INSERT INTO `t_task_plan` VALUES (348, 'SYS-E8CAC2E2', '出库(直运)', 1, 1, 'DONE', 'B02-02-27-01', 'B04-02-17-01', 'SYSTEM', '2026-08-17 11:44:27', '2026-08-17 11:44:30');
INSERT INTO `t_task_plan` VALUES (349, 'SYS-4AD28B92', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B02-01-23-01', 'SYSTEM', '2026-08-17 11:45:07', '2026-08-17 11:45:09');
INSERT INTO `t_task_plan` VALUES (350, 'SYS-D9F7ED05', '出库(直接搬运)', 1, 1, 'DONE', 'B02-01-23-01', 'B04-02-18-01', 'SYSTEM', '2026-08-17 11:45:18', '2026-08-17 11:45:20');
INSERT INTO `t_task_plan` VALUES (351, 'SYS-AC7433FC', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-02-18-01', 'SYSTEM', '2026-08-17 16:58:32', '2026-08-17 16:58:37');
INSERT INTO `t_task_plan` VALUES (352, 'WMS000010', '出库', 2, 2, 'DONE', 'B02-02-18-01', 'B04-02-18-01', 'WMS', '2026-08-18 09:53:27', '2026-08-18 09:53:35');
INSERT INTO `t_task_plan` VALUES (353, 'WMS000011', '出库', 0, 2, 'CANCELLED', 'B03-01-21-01', 'B04-02-18-01', 'WMS', '2026-08-18 09:54:36', '2026-08-18 09:54:39');
INSERT INTO `t_task_plan` VALUES (354, 'SYS-BF6FCFA1', '出库', 2, 2, 'DONE', 'B03-01-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-18 09:55:07', '2026-08-18 09:59:05');
INSERT INTO `t_task_plan` VALUES (355, 'WMS000012', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:00:10', '2026-08-18 10:00:17');
INSERT INTO `t_task_plan` VALUES (356, 'WMS000013', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:00:52', '2026-08-18 10:01:05');
INSERT INTO `t_task_plan` VALUES (357, 'WMS000014', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:07:06', '2026-08-18 10:07:12');
INSERT INTO `t_task_plan` VALUES (358, 'WMS000015', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:09:23', '2026-08-18 10:10:05');
INSERT INTO `t_task_plan` VALUES (359, 'WMS000016', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:12:24', '2026-08-18 10:12:56');
INSERT INTO `t_task_plan` VALUES (360, 'WMS000017', '出库', 0, 2, 'CANCELLED', 'B03-01-19-01', 'B04-02-18-01', 'WMS', '2026-08-18 10:24:32', '2026-08-18 10:25:08');
INSERT INTO `t_task_plan` VALUES (361, 'SYS-3EF735E0', '出库', 2, 2, 'DONE', 'B03-01-19-01', 'B04-02-18-01', 'SYSTEM', '2026-08-19 10:01:12', '2026-08-19 10:01:17');
INSERT INTO `t_task_plan` VALUES (362, 'SYS-16B07079', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B02-02-21-01', 'WMS', '2026-08-20 12:11:27', '2026-08-20 14:37:02');
INSERT INTO `t_task_plan` VALUES (363, 'SYS-4303DC74', '入库', 2, 2, 'DONE', 'B04-02-24-01', 'B01-01-26-01', 'SYSTEM', '2026-08-20 12:16:37', '2026-08-20 14:37:05');
INSERT INTO `t_task_plan` VALUES (364, 'SYS-BFD46789', '出库', 2, 2, 'DONE', 'B01-01-26-01', 'B04-02-19-01', 'SYSTEM', '2026-08-20 14:37:20', '2026-08-20 14:37:28');
INSERT INTO `t_task_plan` VALUES (365, 'SYS-071F4B81', '出库', 2, 2, 'DONE', 'B02-02-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-20 14:37:24', '2026-08-20 14:37:32');
INSERT INTO `t_task_plan` VALUES (366, 'SYS-31010F57', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B01-02-17-01', 'WMS', '2026-08-20 14:40:32', '2026-08-20 14:42:21');
INSERT INTO `t_task_plan` VALUES (367, 'SYS-2D8EEC60', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B03-01-22-01', 'WMS', '2026-08-20 14:41:50', '2026-08-20 14:41:58');
INSERT INTO `t_task_plan` VALUES (368, 'SYS-9CAA4E14', '出库', 2, 2, 'DONE', 'B01-02-17-01', 'B04-02-18-01', 'SYSTEM', '2026-08-20 14:44:15', '2026-08-20 14:44:23');
INSERT INTO `t_task_plan` VALUES (369, 'SYS-CDD30A26', '出库', 2, 2, 'DONE', 'B03-01-22-01', 'B04-02-19-01', 'WMS', '2026-08-20 15:57:51', '2026-08-20 15:57:58');
INSERT INTO `t_task_plan` VALUES (370, 'SYS-72ABBA8E', '出库(含补空架)', 3, 3, 'DONE', 'B01-02-19-01', 'B04-02-20-01', 'SYSTEM', '2026-08-20 16:24:06', '2026-08-20 16:24:17');
INSERT INTO `t_task_plan` VALUES (371, 'SYS-59CFC1D1', '余料回库', 2, 2, 'DONE', 'B04-02-20-01', 'B01-01-26-01', 'SYSTEM', '2026-08-20 16:24:28', '2026-08-20 16:24:36');
INSERT INTO `t_task_plan` VALUES (372, 'SYS-B09DFDCB', '出库', 2, 2, 'DONE', 'B01-01-26-01', 'B04-02-20-01', 'SYSTEM', '2026-08-20 16:57:15', '2026-08-20 16:57:23');
INSERT INTO `t_task_plan` VALUES (373, 'SYS-FCF0626F', '余料回库', 2, 2, 'DONE', 'B04-02-20-01', 'B01-01-29-01', 'SYSTEM', '2026-08-20 16:57:33', '2026-08-20 16:57:40');
INSERT INTO `t_task_plan` VALUES (374, 'SYS-742228DA', '余料回库(含腾位)', 3, 3, 'DONE', 'B04-02-19-01', 'B01-01-22-01', 'SYSTEM', '2026-08-20 16:57:54', '2026-08-20 16:58:08');
INSERT INTO `t_task_plan` VALUES (375, 'SYS-95D4E856', '出库', 2, 2, 'DONE', 'B01-01-22-01', 'B04-02-19-01', 'SYSTEM', '2026-08-20 17:35:12', '2026-08-20 17:35:20');
INSERT INTO `t_task_plan` VALUES (376, 'SYS-EF42FAFC', '入库', 0, 2, 'CANCELLED', 'B04-02-23-01', 'B03-02-23-01', 'SYSTEM', '2026-08-20 18:08:58', '2026-08-20 18:09:57');
INSERT INTO `t_task_plan` VALUES (377, 'SYS-48F21086', '入库', 2, 2, 'DONE', 'B04-02-25-01', 'B03-01-26-01', 'SYSTEM', '2026-08-20 18:09:33', '2026-08-20 18:10:03');
INSERT INTO `t_task_plan` VALUES (378, 'SYS-1272D819', '出库', 2, 2, 'DONE', 'B01-01-20-01', 'B04-02-18-01', 'SYSTEM', '2026-08-21 09:22:37', '2026-08-21 09:22:44');
INSERT INTO `t_task_plan` VALUES (379, 'SYS-2B61EAEF', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-02-31-01', 'SYSTEM', '2026-08-21 09:22:45', '2026-08-21 09:22:52');
INSERT INTO `t_task_plan` VALUES (380, 'VACATE-1787278472696', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-21-01', 'B04-02-23-01', 'SYSTEM', '2026-08-21 10:15:01', '2026-08-21 10:15:04');
INSERT INTO `t_task_plan` VALUES (381, 'SYS-DC0125A7', '出库', 2, 2, 'DONE', 'B01-01-23-01', 'B04-02-21-01', 'SYSTEM', '2026-08-21 10:15:29', '2026-08-21 10:15:37');
INSERT INTO `t_task_plan` VALUES (382, 'VACATE-1787278472697', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B03-01-29-01', 'SYSTEM', '2026-08-21 10:16:20', '2026-08-21 10:16:27');
INSERT INTO `t_task_plan` VALUES (383, 'VACATE-1787278472698', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B03-02-36-01', 'SYSTEM', '2026-08-21 10:16:53', '2026-08-21 10:16:59');
INSERT INTO `t_task_plan` VALUES (384, 'VACATE-1787278472699', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B02-01-36-01', 'SYSTEM', '2026-08-21 10:17:35', '2026-08-21 10:17:41');
INSERT INTO `t_task_plan` VALUES (385, 'VACATE-1787278472700', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B03-01-29-01', 'SYSTEM', '2026-08-21 10:17:57', '2026-08-21 10:18:03');
INSERT INTO `t_task_plan` VALUES (386, 'VACATE-1787278472701', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B04-02-25-01', 'SYSTEM', '2026-08-21 10:22:16', '2026-08-21 10:22:22');
INSERT INTO `t_task_plan` VALUES (387, 'VACATE-1787278472703', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B02-02-29-01', 'SYSTEM', '2026-08-21 10:22:58', '2026-08-21 10:23:05');
INSERT INTO `t_task_plan` VALUES (388, 'VACATE-1787278472704', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B03-02-36-01', 'SYSTEM', '2026-08-21 10:23:24', '2026-08-21 10:23:31');
INSERT INTO `t_task_plan` VALUES (389, 'VACATE-1787278472705', '出库缓存区腾位', 1, 1, 'DONE', 'B04-02-22-01', 'B03-01-29-01', 'SYSTEM', '2026-08-21 10:24:30', '2026-08-21 10:24:36');
INSERT INTO `t_task_plan` VALUES (390, 'SYS-3E6DDA8F', '出库(含补空架)', 3, 3, 'DONE', 'B01-01-22-01', 'B04-02-19-01', 'SYSTEM', '2026-08-21 14:18:03', '2026-08-21 14:18:14');
INSERT INTO `t_task_plan` VALUES (391, 'SYS-2C3105D5', '出库', 2, 2, 'DONE', 'B03-02-27-01', 'B04-02-18-01', 'SYSTEM', '2026-08-21 14:58:33', '2026-08-21 14:59:25');
INSERT INTO `t_task_plan` VALUES (392, 'SYS-2BAC57A8', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-02-26-01', 'SYSTEM', '2026-08-22 15:23:09', '2026-08-22 15:23:17');
INSERT INTO `t_task_plan` VALUES (393, 'SYS-6647816B', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-26-01', 'B04-02-18-01', 'SYSTEM', '2026-08-22 21:21:12', '2026-08-22 21:21:17');
INSERT INTO `t_task_plan` VALUES (394, 'SYS-5A11CCAA', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B02-02-25-01', 'SYSTEM', '2026-08-22 21:21:36', '2026-08-22 21:21:40');
INSERT INTO `t_task_plan` VALUES (395, 'SYS-4E9F0FBC', '出库(直运)', 1, 1, 'DONE', 'B02-02-25-01', 'B04-02-13-01', 'SYSTEM', '2026-08-22 21:22:43', '2026-08-22 21:22:47');
INSERT INTO `t_task_plan` VALUES (396, 'SYS-4334040E', '入库(直运)', 1, 1, 'DONE', 'B04-02-23-01', 'B03-01-25-01', 'SYSTEM', '2026-08-23 16:19:37', '2026-08-23 16:19:41');
INSERT INTO `t_task_plan` VALUES (397, 'SYS-E1A08151', '入库(纯潜伏)', 1, 1, 'DONE', 'B04-02-23-01', 'B03-01-25-01', 'SYSTEM', '2026-08-23 16:20:46', '2026-08-23 16:20:50');
INSERT INTO `t_task_plan` VALUES (398, 'SYS-2DE7E22E', '出库(纯潜伏)', 1, 1, 'DONE', 'B03-01-25-01', 'B04-02-18-01', 'SYSTEM', '2026-08-23 16:20:55', '2026-08-23 16:20:59');
INSERT INTO `t_task_plan` VALUES (399, 'SYS-CC9F1250', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B02-01-24-01', 'SYSTEM', '2026-08-23 21:34:59', '2026-08-23 21:35:06');
INSERT INTO `t_task_plan` VALUES (400, 'SYS-ED9B879E', '余料回库', 2, 2, 'DONE', 'B05-01-12-01', 'B02-02-15-01', 'SYSTEM', '2026-08-24 09:58:20', '2026-08-24 09:58:27');
INSERT INTO `t_task_plan` VALUES (401, 'SYS-67DDD4F3', '余料回库(直运)', 1, 1, 'DONE', 'B04-02-17-01', 'B04-01-14-01', 'SYSTEM', '2026-08-24 10:02:47', '2026-08-24 10:02:51');
INSERT INTO `t_task_plan` VALUES (402, 'SYS-9DDB51E3', '余料回库(直运)', 1, 1, 'DONE', 'B04-02-18-01', 'B04-01-17-01', 'SYSTEM', '2026-08-24 10:02:55', '2026-08-24 10:02:59');
INSERT INTO `t_task_plan` VALUES (403, 'SYS-A6058854', '余料回库(直运)', 1, 1, 'DONE', 'B05-01-13-01', 'B04-01-20-01', 'SYSTEM', '2026-08-24 10:03:00', '2026-08-24 10:03:04');
INSERT INTO `t_task_plan` VALUES (404, 'SYS-B055BCA0', '出库(直运)', 1, 1, 'DONE', 'B04-01-17-01', 'B04-02-13-01', 'SYSTEM', '2026-08-24 10:12:30', '2026-08-24 10:12:34');
INSERT INTO `t_task_plan` VALUES (405, 'SYS-FD291513', '余料回库(直接搬运)', 1, 1, 'DONE', 'B05-01-13-01', 'B02-02-18-01', 'SYSTEM', '2026-08-24 10:18:59', '2026-08-24 10:19:03');
INSERT INTO `t_task_plan` VALUES (406, 'SYS-415DF017', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-19-01', 'B04-02-19-01', 'SYSTEM', '2026-08-24 10:19:24', '2026-08-24 10:19:28');
INSERT INTO `t_task_plan` VALUES (407, 'SYS-6334A118', '余料回库(直接搬运)', 1, 1, 'DONE', 'B05-01-11-01', 'B02-02-12-01', 'SYSTEM', '2026-08-24 10:19:39', '2026-08-24 10:19:42');
INSERT INTO `t_task_plan` VALUES (408, 'SYS-FC4589AB', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-12-01', 'B04-02-18-01', 'SYSTEM', '2026-08-24 11:44:26', '2026-08-24 11:44:30');
INSERT INTO `t_task_plan` VALUES (409, 'SYS-7E88452F', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B03-01-20-01', 'SYSTEM', '2026-08-24 12:21:20', '2026-08-24 12:21:24');
INSERT INTO `t_task_plan` VALUES (410, 'SYS-6A6EA3E6', '出库(含补空架)', 3, 3, 'DONE', 'B03-01-20-01', 'B04-02-18-01', 'SYSTEM', '2026-08-24 12:30:01', '2026-08-24 12:30:11');
INSERT INTO `t_task_plan` VALUES (411, 'SYS-098B6EBB', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B02-02-26-01', 'SYSTEM', '2026-08-24 12:30:17', '2026-08-24 12:30:24');
INSERT INTO `t_task_plan` VALUES (412, 'SYS-A0D21C15', '出库(直接搬运)', 1, 1, 'DONE', 'B02-02-26-01', 'B04-02-19-01', 'SYSTEM', '2026-08-24 12:30:37', '2026-08-24 12:30:40');
INSERT INTO `t_task_plan` VALUES (413, 'SYS-C5493304', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-19-01', 'B02-02-21-01', 'SYSTEM', '2026-08-24 12:30:44', '2026-08-24 12:30:48');
INSERT INTO `t_task_plan` VALUES (414, 'SYS-64E4483F', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B02-02-26-01', 'SYSTEM', '2026-08-24 12:30:54', '2026-08-24 12:30:58');
INSERT INTO `t_task_plan` VALUES (415, 'SYS-A11F9A3D', '入库(直运)', 1, 1, 'DONE', 'B04-02-23-01', 'B03-01-22-01', 'SYSTEM', '2026-08-24 14:37:21', '2026-08-24 14:37:25');
INSERT INTO `t_task_plan` VALUES (416, 'SYS-675A9A55', '入库(直运)', 1, 1, 'DONE', 'B04-02-23-01', 'B03-01-24-01', 'SYSTEM', '2026-08-24 14:41:17', '2026-08-24 14:41:20');
INSERT INTO `t_task_plan` VALUES (417, 'SYS-D3C2E125', '出库(直接搬运)', 1, 1, 'DONE', 'B03-01-24-01', 'B04-02-18-01', 'SYSTEM', '2026-08-24 14:44:28', '2026-08-24 14:44:32');
INSERT INTO `t_task_plan` VALUES (418, 'SYS-A5F7D466', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-26-01', 'B01-02-19-01', 'SYSTEM', '2026-08-24 14:44:42', '2026-08-24 14:44:46');
INSERT INTO `t_task_plan` VALUES (419, 'INS260825000166', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 10:33:26', '2026-08-25 10:33:34');
INSERT INTO `t_task_plan` VALUES (420, 'INS260825000167', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 11:24:44', '2026-08-25 11:24:53');
INSERT INTO `t_task_plan` VALUES (421, 'INS260825000168', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 11:27:26', '2026-08-25 11:27:31');
INSERT INTO `t_task_plan` VALUES (422, 'INS260825000169', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:07:16', '2026-08-25 13:13:50');
INSERT INTO `t_task_plan` VALUES (423, 'INS260825000170', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:20:40', '2026-08-25 13:23:04');
INSERT INTO `t_task_plan` VALUES (424, 'INS260825000171', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:23:51', '2026-08-25 13:25:58');
INSERT INTO `t_task_plan` VALUES (425, 'INS260825000172', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:27:35', '2026-08-25 13:28:51');
INSERT INTO `t_task_plan` VALUES (426, 'INS260825000173', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:33:08', '2026-08-25 13:34:04');
INSERT INTO `t_task_plan` VALUES (427, 'INS260825000174', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:35:05', '2026-08-25 13:35:25');
INSERT INTO `t_task_plan` VALUES (428, 'INS260825000175', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:36:17', '2026-08-25 13:38:26');
INSERT INTO `t_task_plan` VALUES (429, 'INS260825000176', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 13:51:40', '2026-08-25 14:33:54');
INSERT INTO `t_task_plan` VALUES (430, 'INS260825000177', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 14:41:31', '2026-08-25 14:49:45');
INSERT INTO `t_task_plan` VALUES (431, 'INS260825000178', '入库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 14:50:30', '2026-08-25 14:50:50');
INSERT INTO `t_task_plan` VALUES (432, 'INS260825000179', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 14:59:51', '2026-08-25 15:01:04');
INSERT INTO `t_task_plan` VALUES (433, 'INS260825000180', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 15:34:30', '2026-08-25 15:34:41');
INSERT INTO `t_task_plan` VALUES (434, 'INS260825000181', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 15:41:50', '2026-08-25 15:41:59');
INSERT INTO `t_task_plan` VALUES (435, 'INS260825000182', '入库(含腾位)', 3, 3, 'DONE', 'B04-02-24-01', 'B01-01-01-02', 'WMS', '2026-08-25 15:44:31', '2026-08-25 15:44:44');
INSERT INTO `t_task_plan` VALUES (436, 'INS260825000183', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-25 17:16:21', '2026-08-25 17:16:25');

-- ----------------------------
-- Table structure for t_task_step
-- ----------------------------
DROP TABLE IF EXISTS `t_task_step`;
CREATE TABLE `t_task_step`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `step_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '步骤唯一ID，如 STEP_xxx',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属任务单号',
  `step_no` int(0) NOT NULL COMMENT '步骤序号，从1开始',
  `step_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'AGV类型：LATENT/CARRY',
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
  `agv_status` tinyint(0) NULL DEFAULT NULL COMMENT '当前AGV状态：0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常',
  `pallet_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '托盘码',
  `pickup_completed` tinyint(0) NULL DEFAULT 0 COMMENT '取货是否完成：0=未完成 1=已完成',
  `storage_aisle_code` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '仓储位巷道',
  `assigned_agv_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '指派AGV编号',
  `max_height` int(0) NULL DEFAULT NULL COMMENT '入库最大堆高（仅最后一步保存，单位按 WMS 约定）',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_step_id`(`step_id`) USING BTREE,
  INDEX `idx_task_no`(`task_no`) USING BTREE,
  INDEX `idx_status`(`status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 796 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_step
-- ----------------------------
INSERT INTO `t_task_step` VALUES (518, 'STEP_6e160e5f60d24dc9', 'SYS-30F75D03', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6e160e5f60d24dc9', 'CANCELLED', '任务已取消', '2026-07-29 14:10:01', '2026-07-29 14:27:42', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_6e160e5f60d24dc9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (519, 'STEP_bb6418b0e07f41d0', 'SYS-30F75D03', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-10-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-29 14:10:01', '2026-07-29 14:27:42', '{\"shelfHeightUpperLimit\":120,\"targetCode\":\"ST-01-01-10-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_bb6418b0e07f41d0\"}', NULL, NULL, NULL, 0, 'A01', NULL, 120);
INSERT INTO `t_task_step` VALUES (520, 'STEP_b067c806c09d4733', 'SYS-350DAB58', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b067c806c09d4733', 'CANCELLED', '任务已取消', '2026-07-29 14:28:01', '2026-07-29 14:36:45', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_b067c806c09d4733\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (521, 'STEP_29cb8f4d03fa422b', 'SYS-350DAB58', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-29 14:28:01', '2026-07-29 14:36:45', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_29cb8f4d03fa422b\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (522, 'STEP_19308a6fca79429d', 'SYS-350DAB58', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-34-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-29 14:28:01', '2026-07-29 14:36:45', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"ST-02-01-34-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_19308a6fca79429d\"}', NULL, NULL, NULL, 0, 'A02', NULL, 1);
INSERT INTO `t_task_step` VALUES (523, 'STEP_2c35fd65da424d7f', 'SYS-753E64A4', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2c35fd65da424d7f', 'DONE', NULL, '2026-07-29 14:37:09', '2026-07-29 14:42:55', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_2c35fd65da424d7f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (524, 'STEP_0aab71edd41f412e', 'SYS-753E64A4', 2, 'LATENT', 'ST-04-02-28-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_0aab71edd41f412e', 'DONE', NULL, '2026-07-29 14:37:09', '2026-07-29 14:43:12', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-28-1\",\"batchNumber\":\"STEP_0aab71edd41f412e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (525, 'STEP_5f16bcee291146bc', 'SYS-753E64A4', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-45-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_5f16bcee291146bc', 'DONE', NULL, '2026-07-29 14:37:09', '2026-07-29 14:43:29', '{\"shelfHeightUpperLimit\":12,\"targetCode\":\"ST-02-01-45-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_5f16bcee291146bc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'CARRY-01', 12);
INSERT INTO `t_task_step` VALUES (526, 'STEP_0e4d037f865e46b6', 'SYS-D6C4F191', 1, 'LATENT', 'ST-04-02-28-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_0e4d037f865e46b6', 'DONE', NULL, '2026-07-29 14:44:07', '2026-07-29 14:50:05', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-28-1\",\"batchNumber\":\"STEP_0e4d037f865e46b6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (527, 'STEP_4a58941835ba4dbf', 'SYS-D6C4F191', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-04-4', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_4a58941835ba4dbf', 'DONE', NULL, '2026-07-29 14:44:07', '2026-07-29 16:33:02', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-01-01-04-4\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_4a58941835ba4dbf\"}', NULL, 4, NULL, 0, 'A01', 'CARRY-01', 123);
INSERT INTO `t_task_step` VALUES (528, 'STEP_41d2d8e6dae44e1d', 'AUTO-260729000001', 1, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_41d2d8e6dae44e1d', 'DONE', NULL, '2026-07-29 16:24:34', '2026-07-29 16:32:55', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_41d2d8e6dae44e1d\"}', NULL, 4, NULL, 0, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (529, 'STEP_daa472690d254936', 'AUTO-260729000002', 1, 'LATENT', 'ST-02-02-25-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_daa472690d254936', 'DONE', NULL, '2026-07-29 16:25:04', '2026-07-29 16:33:08', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-25-1\",\"batchNumber\":\"STEP_daa472690d254936\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (530, 'STEP_1473253b9cca45d6', 'AUTO-260729000003', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_1473253b9cca45d6', 'DONE', NULL, '2026-07-29 16:26:34', '2026-07-29 16:33:15', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_1473253b9cca45d6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (531, 'STEP_b45611e78f0443aa', 'SYS-A3DCE47F', 1, 'CARRY', 'ST-02-01-45-1', 'ST-03-01-39-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b45611e78f0443aa', 'DONE', NULL, '2026-07-29 17:09:17', '2026-07-29 17:09:20', '{\"targetCode\":\"ST-03-01-39-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-45-1\",\"batchNumber\":\"STEP_b45611e78f0443aa\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (532, 'STEP_0c3e3b94641145b3', 'SYS-1EE0B695', 1, 'LATENT', 'ST-04-02-20-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_0c3e3b94641145b3', 'DONE', NULL, '2026-07-29 17:58:26', '2026-07-29 17:59:03', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_0c3e3b94641145b3\"}', NULL, 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (533, 'STEP_fa68e64364bb4d14', 'SYS-1EE0B695', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-13-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_fa68e64364bb4d14', 'DONE', 'RCS下发失败: HTTP POST外部请求连接失败 SocketTimeoutException：Connect to 192.168.1.112:18888 [/192.168.1.112] failed: connect timed out', '2026-07-29 17:58:26', '2026-07-30 17:03:16', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-02-02-13-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_fa68e64364bb4d14\"}', NULL, 4, NULL, 0, 'A02', 'CARRY-01', 123);
INSERT INTO `t_task_step` VALUES (534, 'STEP_4e1380d07a3d4e91', 'SYS-0698DD9F', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4e1380d07a3d4e91', 'DONE', NULL, '2026-07-30 17:03:59', '2026-07-30 17:04:02', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-24-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_4e1380d07a3d4e91\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (535, 'STEP_e087d82f6c7a425a', 'SYS-0698DD9F', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_e087d82f6c7a425a', 'DONE', NULL, '2026-07-30 17:03:59', '2026-07-30 17:04:04', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_e087d82f6c7a425a\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'CARRY-01', 123);
INSERT INTO `t_task_step` VALUES (536, 'STEP_55e5bf60d54b4ede', 'SYS-CDB0989A', 1, 'CARRY', 'ST-02-02-18-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_55e5bf60d54b4ede', 'DONE', NULL, '2026-07-30 17:04:46', '2026-07-30 17:05:11', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-18-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_55e5bf60d54b4ede\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (537, 'STEP_f619d20f34f54a19', 'SYS-CDB0989A', 2, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f619d20f34f54a19', 'DONE', NULL, '2026-07-30 17:04:46', '2026-07-30 17:05:35', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_f619d20f34f54a19\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (538, 'STEP_80ccd4d521394cf8', 'SYS-90F2D689', 1, 'LATENT', 'ST-04-02-20-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_80ccd4d521394cf8', 'DONE', NULL, '2026-07-30 17:31:30', '2026-07-30 17:31:32', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-20-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_80ccd4d521394cf8\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (539, 'STEP_d869ff745935457f', 'SYS-90F2D689', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-15-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_d869ff745935457f', 'DONE', NULL, '2026-07-30 17:31:30', '2026-07-30 17:31:35', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-02-02-15-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_d869ff745935457f\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 0, 'A02', 'CARRY-01', 123);
INSERT INTO `t_task_step` VALUES (540, 'STEP_ad4fbcbd987c473f', 'SYS-9F26689F', 1, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_ad4fbcbd987c473f', 'CANCELLED', '任务已取消', '2026-07-30 18:45:28', '2026-07-30 18:46:25', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-15-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_ad4fbcbd987c473f\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (541, 'STEP_98a86092504a4374', 'SYS-9F26689F', 2, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 18:45:28', '2026-07-30 18:46:25', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_98a86092504a4374\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (542, 'STEP_fce7b9eee69f4a2d', 'SYS-3A04170F', 1, 'LATENT', 'ST-01-02-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_fce7b9eee69f4a2d', 'CANCELLED', '任务已取消', '2026-07-30 18:57:02', '2026-07-30 19:12:11', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_fce7b9eee69f4a2d\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (543, 'STEP_4b6dfc4898fc45a9', 'SYS-3A04170F', 2, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 18:57:02', '2026-07-30 19:12:11', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-15-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_4b6dfc4898fc45a9\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (544, 'STEP_1eb77aedcd1b48c8', 'SYS-3A04170F', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 18:57:02', '2026-07-30 19:12:11', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_1eb77aedcd1b48c8\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (545, 'STEP_bcbd82e592374b85', 'SYS-07E56878', 1, 'LATENT', 'ST-03-02-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_bcbd82e592374b85', 'CANCELLED', '任务已取消', '2026-07-30 19:17:43', '2026-07-30 19:18:26', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-03-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_bcbd82e592374b85\"}', NULL, 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (546, 'STEP_fed8f8a8c2d146aa', 'SYS-07E56878', 2, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:17:43', '2026-07-30 19:18:26', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-15-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_fed8f8a8c2d146aa\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (547, 'STEP_0fbf55ddd3ff47d1', 'SYS-07E56878', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:17:43', '2026-07-30 19:18:26', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_0fbf55ddd3ff47d1\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (548, 'STEP_e203cf2cc69d4990', 'SYS-741C088C', 1, 'LATENT', 'ST-01-01-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e203cf2cc69d4990', 'CANCELLED', '任务已取消', '2026-07-30 19:19:07', '2026-07-30 19:52:15', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_e203cf2cc69d4990\"}', NULL, 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (549, 'STEP_eb7839b0fdee475c', 'SYS-741C088C', 2, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:19:07', '2026-07-30 19:52:15', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-15-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_eb7839b0fdee475c\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (550, 'STEP_22518d867dc642bf', 'SYS-741C088C', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:19:07', '2026-07-30 19:52:15', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_22518d867dc642bf\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (551, 'STEP_0687f841cc004298', 'SYS-8F9EC16C', 1, 'LATENT', 'ST-01-01-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_0687f841cc004298', 'CANCELLED', '任务已取消', '2026-07-30 19:52:31', '2026-07-31 09:07:40', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_0687f841cc004298\"}', NULL, 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (552, 'STEP_5bc4f14f12ad4f17', 'SYS-8F9EC16C', 2, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:52:31', '2026-07-31 09:07:40', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-15-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_5bc4f14f12ad4f17\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (553, 'STEP_a5f0103a1a234613', 'SYS-8F9EC16C', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-30 19:52:31', '2026-07-31 09:07:40', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a5f0103a1a234613\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (554, 'STEP_8400674528014443', 'SYS-A930151B', 1, 'CARRY', 'ST-02-02-30-1', 'ST-02-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_8400674528014443', 'DONE', NULL, '2026-07-31 21:27:15', '2026-07-31 21:27:26', '{\"targetCode\":\"ST-02-01-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-30-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_8400674528014443\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (555, 'STEP_2949804c4c1a4419', 'SYS-A930151B', 2, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2949804c4c1a4419', 'DONE', NULL, '2026-07-31 21:27:15', '2026-07-31 21:27:31', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2949804c4c1a4419\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (556, 'STEP_ed7002d0f036407b', 'SYS-33046205', 1, 'LATENT', 'ST-04-02-20-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_ed7002d0f036407b', 'CANCELLED', '任务已取消', '2026-08-01 00:04:38', '2026-08-01 23:50:54', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-20-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_ed7002d0f036407b\"}', NULL, 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (557, 'STEP_92bd1cf935444bf0', 'SYS-33046205', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-20-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-01 00:04:38', '2026-08-01 23:50:54', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-02-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_92bd1cf935444bf0\"}', NULL, NULL, NULL, 0, 'A02', NULL, 123);
INSERT INTO `t_task_step` VALUES (558, 'STEP_12c41d35989f4d58', 'SYS-834D009D', 1, 'LATENT', 'ST-02-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_12c41d35989f4d58', 'CANCELLED', '任务已取消', '2026-08-02 16:11:05', '2026-08-02 16:11:16', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_12c41d35989f4d58\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (559, 'STEP_13365cad8ae14e5f', 'SYS-834D009D', 2, 'CARRY', 'ST-01-02-09-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 16:11:05', '2026-08-02 16:11:16', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_13365cad8ae14e5f\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (560, 'STEP_c8679d80a7274ad3', 'SYS-834D009D', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 16:11:05', '2026-08-02 16:11:16', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_c8679d80a7274ad3\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (561, 'STEP_f62c35595ac84fd3', 'SYS-257EC514', 1, 'CARRY', 'ST-01-02-09-1', 'ST-01-02-14-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f62c35595ac84fd3', 'CANCELLED', '任务已取消', '2026-08-02 16:11:23', '2026-08-02 16:11:27', '{\"targetCode\":\"ST-01-02-14-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-01-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_f62c35595ac84fd3\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A01', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (562, 'STEP_489ac00be6b74ffc', 'SYS-6FB880D6', 1, 'LATENT', 'ST-02-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_489ac00be6b74ffc', 'CANCELLED', '任务已取消', '2026-08-02 16:18:11', '2026-08-02 16:18:18', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_489ac00be6b74ffc\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (563, 'STEP_c39715ee2e884042', 'SYS-6FB880D6', 2, 'CARRY', 'ST-01-02-09-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 16:18:11', '2026-08-02 16:18:18', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_c39715ee2e884042\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (564, 'STEP_40acf6dc2d4540ef', 'SYS-6FB880D6', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 16:18:11', '2026-08-02 16:18:18', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_40acf6dc2d4540ef\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (565, 'STEP_7e1d8a418e054b6a', 'SYS-F2CF6C9E', 1, 'CARRY', 'ST-01-02-09-1', 'ST-01-02-10-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_7e1d8a418e054b6a', 'DONE', NULL, '2026-08-02 16:18:22', '2026-08-02 16:18:28', '{\"targetCode\":\"ST-01-02-10-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-01-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_7e1d8a418e054b6a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A01', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (566, 'STEP_68c01b298d134f1d', 'SYS-28EE97AE', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_68c01b298d134f1d', 'CANCELLED', '任务已取消', '2026-08-02 16:21:27', '2026-08-02 16:25:00', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-24-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_68c01b298d134f1d\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (567, 'STEP_7c902f4836f9439c', 'SYS-28EE97AE', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 16:21:27', '2026-08-02 16:25:00', '{\"shelfHeightUpperLimit\":23,\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_7c902f4836f9439c\"}', NULL, NULL, NULL, 0, 'A02', NULL, 23);
INSERT INTO `t_task_step` VALUES (568, 'STEP_5a51a877277b4a57', 'SYS-54C37CCE', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5a51a877277b4a57', 'DONE', NULL, '2026-08-02 16:29:33', '2026-08-02 16:29:38', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-24-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_5a51a877277b4a57\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (569, 'STEP_a80bcbdeef76427f', 'SYS-54C37CCE', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-17-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_a80bcbdeef76427f', 'DONE', NULL, '2026-08-02 16:29:33', '2026-08-02 16:29:40', '{\"shelfHeightUpperLimit\":12,\"targetCode\":\"ST-03-01-17-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-03-01-26-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_a80bcbdeef76427f\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A03', 'CARRY-01', 12);
INSERT INTO `t_task_step` VALUES (570, 'STEP_627401f608644921', 'SYS-3D2B9E29', 1, 'LATENT', 'ST-02-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_627401f608644921', 'DONE', NULL, '2026-08-02 16:48:33', '2026-08-02 20:26:44', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_627401f608644921\"}', NULL, 4, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (571, 'STEP_be646fec0cc84724', 'SYS-3D2B9E29', 2, 'CARRY', 'ST-01-02-10-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_be646fec0cc84724', 'DONE', NULL, '2026-08-02 16:48:33', '2026-08-02 21:04:20', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-01-02-10-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_be646fec0cc84724\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A01', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (572, 'STEP_4e5f53df24574d1d', 'SYS-3D2B9E29', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4e5f53df24574d1d', 'DONE', NULL, '2026-08-02 16:48:33', '2026-08-02 21:04:22', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_4e5f53df24574d1d\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (573, 'STEP_9f232fa7c30b44bf', 'SYS-BD0ED879', 1, 'CARRY', 'ST-03-01-17-1', 'ST-02-02-04-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9f232fa7c30b44bf', 'CANCELLED', '任务已取消', '2026-08-02 16:55:56', '2026-08-02 20:53:01', '{\"targetCode\":\"ST-02-02-04-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-03-01-17-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_9f232fa7c30b44bf\"}', NULL, 5, NULL, 0, 'A03', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (574, 'STEP_79ef39e30f3942df', 'SYS-3DC5087E', 1, 'CARRY', 'ST-03-01-17-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_79ef39e30f3942df', 'CANCELLED', '任务已取消', '2026-08-02 21:04:30', '2026-08-03 21:24:43', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-03-01-17-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_79ef39e30f3942df\"}', NULL, 5, NULL, 0, 'A03', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (575, 'STEP_7f920e67060546d6', 'SYS-3DC5087E', 2, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-22-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-02 21:04:30', '2026-08-03 21:24:43', '{\"targetCode\":\"ST-04-02-22-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_7f920e67060546d6\"}', NULL, NULL, NULL, 0, 'A03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (576, 'STEP_9f7d3ea2191a4cf3', 'SYS-FA2158BA', 1, 'CARRY', 'ST-02-02-12-1', 'ST-02-02-17-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9f7d3ea2191a4cf3', 'DONE', NULL, '2026-08-03 22:43:13', '2026-08-03 22:43:21', '{\"targetCode\":\"ST-02-02-17-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-12-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_9f7d3ea2191a4cf3\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (577, 'STEP_f5fbb42f7c724146', 'SYS-39660637', 1, 'CARRY', 'ST-02-02-09-1', 'ST-02-02-14-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f5fbb42f7c724146', 'CANCELLED', '任务已取消', '2026-08-03 23:30:44', '2026-08-04 22:05:34', '{\"targetCode\":\"ST-02-02-14-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_f5fbb42f7c724146\"}', NULL, 5, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (578, 'STEP_416e2d163e6f4d2b', 'SYS-70A328E3', 1, 'LATENT', 'ST-01-01-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_416e2d163e6f4d2b', 'CANCELLED', '任务已取消', '2026-08-04 22:05:46', '2026-08-05 13:38:33', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_416e2d163e6f4d2b\"}', NULL, 5, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (579, 'STEP_2842a0d8260a4fe3', 'SYS-70A328E3', 2, 'CARRY', 'ST-02-02-09-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-04 22:05:46', '2026-08-05 13:38:33', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2842a0d8260a4fe3\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (580, 'STEP_a87c5ca83b944a5a', 'SYS-70A328E3', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-04 22:05:46', '2026-08-05 13:38:33', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a87c5ca83b944a5a\"}', NULL, NULL, NULL, 0, 'A02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (581, 'STEP_1e7a82b2c9344c60', 'SYS-81400F1E', 1, 'LATENT', 'ST-01-01-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_1e7a82b2c9344c60', 'DONE', NULL, '2026-08-05 14:41:08', '2026-08-05 14:41:12', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-01-01-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_1e7a82b2c9344c60\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (582, 'STEP_fadef9da45ba4d8a', 'SYS-81400F1E', 2, 'CARRY', 'ST-02-02-09-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_fadef9da45ba4d8a', 'DONE', NULL, '2026-08-05 14:41:08', '2026-08-05 14:41:14', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-02-09-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_fadef9da45ba4d8a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (583, 'STEP_0e30110a2c4241a0', 'SYS-81400F1E', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_0e30110a2c4241a0', 'DONE', NULL, '2026-08-05 14:41:08', '2026-08-05 14:41:16', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_0e30110a2c4241a0\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (584, 'STEP_9b639d19bdf745fa', 'SYS-A359AC00', 1, 'LATENT', 'ST-04-02-20-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9b639d19bdf745fa', 'DONE', NULL, '2026-08-05 14:53:14', '2026-08-05 14:53:51', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-04-02-20-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_9b639d19bdf745fa\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 0, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (585, 'STEP_ee78d6bda0d246f0', 'SYS-A359AC00', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-16-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_ee78d6bda0d246f0', 'DONE', NULL, '2026-08-05 14:53:14', '2026-08-05 14:59:03', '{\"shelfHeightUpperLimit\":123,\"targetCode\":\"ST-02-01-16-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-01-25-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_ee78d6bda0d246f0\"}', NULL, 4, NULL, 0, 'A02', 'CARRY-01', 123);
INSERT INTO `t_task_step` VALUES (586, 'STEP_55557468dbb24b43', 'SYS-C379C1C1', 1, 'CARRY', 'ST-02-01-16-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_55557468dbb24b43', 'DONE', NULL, '2026-08-05 14:59:10', '2026-08-05 15:30:18', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-01-16-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_55557468dbb24b43\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (587, 'STEP_37123e3823e6428b', 'SYS-C379C1C1', 2, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_37123e3823e6428b', 'DONE', NULL, '2026-08-05 14:59:10', '2026-08-05 15:30:42', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-01-25-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_37123e3823e6428b\"}', NULL, 4, NULL, 1, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (588, 'STEP_685eeee2e8f04030', 'SYS-8B427848', 1, 'LATENT', 'ST-03-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_685eeee2e8f04030', 'CANCELLED', '任务已取消', '2026-08-05 21:26:13', '2026-08-05 23:16:15', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-03-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_685eeee2e8f04030\"}', NULL, 5, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (589, 'STEP_0c2e0c3301e64cea', 'SYS-8B427848', 2, 'CARRY', 'ST-01-02-12-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-05 21:26:13', '2026-08-05 23:16:15', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-12-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_0c2e0c3301e64cea\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (590, 'STEP_63e60bddae7b45c6', 'SYS-8B427848', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-05 21:26:13', '2026-08-05 23:16:15', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_63e60bddae7b45c6\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (591, 'STEP_5cdf99a309404cc2', 'SYS-BFA7188E', 1, 'LATENT', 'ST-03-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5cdf99a309404cc2', 'CANCELLED', '任务已取消', '2026-08-05 23:21:35', '2026-08-06 13:57:25', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-03-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_5cdf99a309404cc2\"}', NULL, 5, NULL, 0, 'A01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (592, 'STEP_f7d49f493df340b1', 'SYS-BFA7188E', 2, 'CARRY', 'ST-01-02-12-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-05 23:21:35', '2026-08-06 13:57:25', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-12-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_f7d49f493df340b1\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (593, 'STEP_a1ef12fc15474f7a', 'SYS-BFA7188E', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-05 23:21:35', '2026-08-06 13:57:25', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a1ef12fc15474f7a\"}', NULL, NULL, NULL, 0, 'A01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (594, 'STEP_de97fac4523e431c', 'SYS-77988E2D', 1, 'LATENT', 'ST-03-02-25-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_de97fac4523e431c', 'DONE', NULL, '2026-08-06 13:57:36', '2026-08-06 14:00:24', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-03-02-25-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_de97fac4523e431c\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (595, 'STEP_fda43bb726fb4096', 'SYS-77988E2D', 2, 'CARRY', 'ST-02-01-16-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_fda43bb726fb4096', 'DONE', NULL, '2026-08-06 13:57:36', '2026-08-06 14:00:27', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"ST-02-01-16-1\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_fda43bb726fb4096\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, 'A02', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (596, 'STEP_d5c50e7446504bb7', 'SYS-77988E2D', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d5c50e7446504bb7', 'DONE', NULL, '2026-08-06 13:57:36', '2026-08-06 14:01:13', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"ST-02-01-25-1\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_d5c50e7446504bb7\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, 'A02', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (597, 'STEP_48b0becb0fa84f1c', 'SYS-08D1D209', 1, 'LATENT', 'B04-02-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_48b0becb0fa84f1c', 'CANCELLED', '任务已取消', '2026-08-07 19:38:56', '2026-08-07 20:32:44', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-24-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_48b0becb0fa84f1c\"}', NULL, 5, NULL, 0, '01', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (598, 'STEP_55a78e2400c64126', 'SYS-08D1D209', 2, 'CARRY', 'B01-01-32-01', 'B01-01-25-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-07 19:38:56', '2026-08-07 20:32:44', '{\"shelfHeightUpperLimit\":2,\"targetCode\":\"B01-01-25-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_55a78e2400c64126\"}', NULL, NULL, NULL, 0, '01', NULL, 2);
INSERT INTO `t_task_step` VALUES (599, 'STEP_828657c6f9cd4870', 'SYS-415DB710', 1, 'LATENT', 'B04-02-23-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_828657c6f9cd4870', 'CANCELLED', '任务已取消', '2026-08-07 19:38:56', '2026-08-07 20:32:45', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_828657c6f9cd4870\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (600, 'STEP_9e1a7203a3184f77', 'SYS-415DB710', 2, 'CARRY', 'B03-01-29-01', 'B03-01-20-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-07 19:38:56', '2026-08-07 20:32:45', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-20-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_9e1a7203a3184f77\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (601, 'STEP_a775df73c8c442e4', 'SYS-CB2478F6', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a775df73c8c442e4', 'CANCELLED', '任务已取消', '2026-08-08 00:35:39', '2026-08-08 00:38:44', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a775df73c8c442e4\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (602, 'STEP_9d1158b9aaa84b68', 'SYS-CB2478F6', 2, 'CARRY', 'B03-02-36-01', 'B03-02-22-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-08 00:35:39', '2026-08-08 00:38:44', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_9d1158b9aaa84b68\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (603, 'STEP_b7f4f0e040454cf0', 'SYS-3A4F59AD', 1, 'LATENT', 'B04-02-24-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b7f4f0e040454cf0', 'DONE', NULL, '2026-08-08 00:35:39', '2026-08-08 00:52:03', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-24-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_b7f4f0e040454cf0\"}', NULL, 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (604, 'STEP_088a6b9360ef4e72', 'SYS-3A4F59AD', 2, 'CARRY', 'B03-01-29-01', 'B03-02-26-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_088a6b9360ef4e72', 'DONE', NULL, '2026-08-08 00:35:39', '2026-08-08 00:52:04', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-26-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_088a6b9360ef4e72\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (605, 'STEP_61f264de5a2b4f7f', 'SYS-B0B261F0', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_61f264de5a2b4f7f', 'DONE', NULL, '2026-08-08 00:38:56', '2026-08-08 00:52:06', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_61f264de5a2b4f7f\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (606, 'STEP_e17826e1f6574746', 'SYS-B0B261F0', 2, 'CARRY', 'B03-02-36-01', 'B03-02-21-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_e17826e1f6574746', 'DONE', NULL, '2026-08-08 00:38:56', '2026-08-08 00:52:07', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-21-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_e17826e1f6574746\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (607, 'STEP_704511315b3f461a', 'SYS-3D9374EA', 1, 'LATENT', 'B03-02-36-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_704511315b3f461a', 'DONE', NULL, '2026-08-08 00:53:22', '2026-08-08 00:53:49', '{\"targetCode\":\"B04-02-23-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_704511315b3f461a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (608, 'STEP_6e42fd639a334cab', 'SYS-3D9374EA', 2, 'LATENT', 'B04-02-25-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6e42fd639a334cab', 'DONE', NULL, '2026-08-08 00:53:22', '2026-08-08 00:54:06', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-25-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_6e42fd639a334cab\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (609, 'STEP_87dea7cb00c1436a', 'SYS-3D9374EA', 3, 'CARRY', 'B03-02-36-01', 'B03-02-24-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_87dea7cb00c1436a', 'DONE', NULL, '2026-08-08 00:53:22', '2026-08-08 00:54:11', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-24-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_87dea7cb00c1436a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (610, 'STEP_41f6f2a41d614afc', 'SYS-E5A4D488', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_41f6f2a41d614afc', 'DONE', NULL, '2026-08-08 00:55:43', '2026-08-08 00:55:51', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_41f6f2a41d614afc\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (611, 'STEP_354723031e3a4aa2', 'SYS-E5A4D488', 2, 'CARRY', 'B03-02-36-01', 'B03-02-22-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_354723031e3a4aa2', 'DONE', NULL, '2026-08-08 00:55:43', '2026-08-08 00:55:54', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-22-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_354723031e3a4aa2\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (612, 'STEP_72334318ecd749ad', 'SYS-8A823E74', 1, 'LATENT', 'B04-02-24-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_72334318ecd749ad', 'DONE', NULL, '2026-08-08 00:55:43', '2026-08-08 00:55:53', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B04-02-24-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_72334318ecd749ad\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (613, 'STEP_2e6fbc8a4bc246c6', 'SYS-8A823E74', 2, 'CARRY', 'B03-01-29-01', 'B03-02-26-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2e6fbc8a4bc246c6', 'DONE', NULL, '2026-08-08 00:55:43', '2026-08-08 00:55:56', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-26-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2e6fbc8a4bc246c6\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (614, 'STEP_c09330df13fb47f7', 'SYS-8EA193F1', 1, 'LATENT', 'B03-01-29-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_c09330df13fb47f7', 'CANCELLED', '任务已取消', '2026-08-08 00:56:03', '2026-08-08 00:57:10', '{\"targetCode\":\"B04-02-23-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_c09330df13fb47f7\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (615, 'STEP_a3b4ec28e71a4d97', 'SYS-8EA193F1', 2, 'LATENT', 'B04-02-25-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-08 00:56:03', '2026-08-08 00:57:10', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-25-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a3b4ec28e71a4d97\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (616, 'STEP_0536db2e50d74522', 'SYS-8EA193F1', 3, 'CARRY', 'B03-01-29-01', 'B03-01-26-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-08 00:56:03', '2026-08-08 00:57:10', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-26-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_0536db2e50d74522\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (617, 'STEP_36e1004de0b34cf5', 'SYS-F84E0BF8', 1, 'CARRY', 'B03-02-22-01', 'B03-02-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_36e1004de0b34cf5', 'CANCELLED', '任务已取消', '2026-08-08 14:09:45', '2026-08-08 15:48:13', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-02-22-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_36e1004de0b34cf5\"}', NULL, 5, NULL, 0, '03', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (618, 'STEP_1951a08f65114372', 'SYS-F84E0BF8', 2, 'LATENT', 'B03-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-08 14:09:45', '2026-08-08 15:48:13', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_1951a08f65114372\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (619, 'STEP_3973007f104a465f', 'SYS-BC97E058', 1, 'CARRY', 'B03-02-22-01', 'B03-02-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_3973007f104a465f', 'DONE', NULL, '2026-08-10 13:34:37', '2026-08-10 13:34:40', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B03-02-22-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_3973007f104a465f\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (620, 'STEP_b43a733679524980', 'SYS-BC97E058', 2, 'LATENT', 'B03-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b43a733679524980', 'DONE', NULL, '2026-08-10 13:34:37', '2026-08-10 13:34:42', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"robotId\":\"LATENT-01\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_b43a733679524980\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (621, 'STEP_ad1c244a4fc24604', 'SYS-69254A36', 1, 'CARRY', 'B02-01-20-01', 'B02-01-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_ad1c244a4fc24604', 'DONE', NULL, '2026-08-12 12:42:39', '2026-08-12 12:42:42', '{\"targetCode\":\"B02-01-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-20-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_ad1c244a4fc24604\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (622, 'STEP_9e570cc4a7f14aab', 'SYS-69254A36', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9e570cc4a7f14aab', 'DONE', NULL, '2026-08-12 12:42:39', '2026-08-12 12:42:44', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_9e570cc4a7f14aab\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (623, 'STEP_4d1ec2ff30454449', 'SYS-4F8D8802', 1, 'CARRY', 'B02-01-24-01', 'B02-01-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_4d1ec2ff30454449', 'DONE', NULL, '2026-08-12 12:50:34', '2026-08-12 12:50:53', '{\"targetCode\":\"B02-01-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-24-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_4d1ec2ff30454449\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (624, 'STEP_4366f9d191b64f6d', 'SYS-4F8D8802', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4366f9d191b64f6d', 'DONE', NULL, '2026-08-12 12:50:34', '2026-08-12 12:52:31', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_4366f9d191b64f6d\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (625, 'STEP_b82e2fb6f1314b5f', 'SYS-AA82228E', 1, 'CARRY', 'B02-02-20-01', 'B02-02-29-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_b82e2fb6f1314b5f', 'DONE', NULL, '2026-08-12 12:50:41', '2026-08-12 12:50:59', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-20-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_b82e2fb6f1314b5f\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (626, 'STEP_2d8f762835ed4fe6', 'SYS-AA82228E', 2, 'LATENT', 'B02-02-29-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2d8f762835ed4fe6', 'DONE', NULL, '2026-08-12 12:50:41', '2026-08-12 12:52:32', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2d8f762835ed4fe6\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (627, 'STEP_4b307b3b2e1c4648', 'SYS-995157D4', 1, 'CARRY', 'B02-01-19-01', 'B02-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4b307b3b2e1c4648', 'CANCELLED', '任务已取消', '2026-08-12 12:52:54', '2026-08-12 12:53:06', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-01-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_4b307b3b2e1c4648\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (628, 'STEP_c9ccb7687d7b4632', 'SYS-45CD0968', 1, 'CARRY', 'B02-02-19-01', 'B02-02-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_c9ccb7687d7b4632', 'CANCELLED', '任务已取消', '2026-08-12 12:52:57', '2026-08-12 12:53:05', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-02-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_c9ccb7687d7b4632\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (629, 'STEP_8e71ebd8a7dc4fe5', 'SYS-BF9CE083', 1, 'CARRY', 'B02-01-19-01', 'B02-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_8e71ebd8a7dc4fe5', 'CANCELLED', '任务已取消', '2026-08-12 12:53:25', '2026-08-12 12:59:28', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-01-22-01\",\"type\":\"TRANSPORT\",\"robotId\":\"CARRY-01\",\"sourceCode\":\"B02-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_8e71ebd8a7dc4fe5\"}', NULL, 5, NULL, 0, '02', 'CARRY-01', 1);
INSERT INTO `t_task_step` VALUES (630, 'STEP_d7665792d1f94df3', 'SYS-11981953', 1, 'CARRY', 'B02-02-19-01', 'B02-02-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d7665792d1f94df3', 'CANCELLED', '任务已取消', '2026-08-12 12:53:29', '2026-08-12 12:59:27', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-02-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_d7665792d1f94df3\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (631, 'STEP_b8c8af515c604fee', 'SYS-994138CF', 1, 'CARRY', 'B01-01-19-01', 'B01-01-32-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_b8c8af515c604fee', 'DONE', NULL, '2026-08-12 13:03:12', '2026-08-12 13:03:38', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_b8c8af515c604fee\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (632, 'STEP_58291a30229743fc', 'SYS-994138CF', 2, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_58291a30229743fc', 'DONE', NULL, '2026-08-12 13:03:12', '2026-08-12 13:03:57', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_58291a30229743fc\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (633, 'STEP_3f699f7054074894', 'SYS-896F0E66', 1, 'CARRY', 'B01-02-19-01', 'B01-02-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_3f699f7054074894', 'DONE', NULL, '2026-08-12 13:03:12', '2026-08-12 13:03:25', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_3f699f7054074894\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (634, 'STEP_25fa4c11e44f4f1a', 'SYS-896F0E66', 2, 'LATENT', 'B01-02-36-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_25fa4c11e44f4f1a', 'DONE', NULL, '2026-08-12 13:03:12', '2026-08-12 13:03:29', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_25fa4c11e44f4f1a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (635, 'STEP_0a529ae7bb764477', 'SYS-6CF0DAD9', 1, 'CARRY', 'B02-01-19-01', 'B02-01-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_0a529ae7bb764477', 'DONE', NULL, '2026-08-12 13:03:38', '2026-08-12 13:04:04', '{\"targetCode\":\"B02-01-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_0a529ae7bb764477\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (636, 'STEP_a3f8cc4f8fb742f1', 'SYS-6CF0DAD9', 2, 'LATENT', 'B02-01-36-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a3f8cc4f8fb742f1', 'DONE', NULL, '2026-08-12 13:03:38', '2026-08-12 13:04:54', '{\"targetCode\":\"B04-02-20-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a3f8cc4f8fb742f1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (637, 'STEP_b34b0ef66fff4ced', 'SYS-35E820BF', 1, 'CARRY', 'B02-02-19-01', 'B02-02-29-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_b34b0ef66fff4ced', 'DONE', NULL, '2026-08-12 13:03:38', '2026-08-12 13:04:01', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_b34b0ef66fff4ced\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (638, 'STEP_a92dc736bb1f4022', 'SYS-35E820BF', 2, 'LATENT', 'B02-02-29-01', 'B04-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a92dc736bb1f4022', 'DONE', NULL, '2026-08-12 13:03:38', '2026-08-12 13:04:02', '{\"targetCode\":\"B04-02-21-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_a92dc736bb1f4022\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (639, 'STEP_f1e5452748e048cf', 'SYS-81A4B015', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_f1e5452748e048cf', 'DONE', NULL, '2026-08-12 13:04:04', '2026-08-12 13:04:15', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_f1e5452748e048cf\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (640, 'STEP_388dcf41d3544e14', 'SYS-81A4B015', 2, 'LATENT', 'B03-01-29-01', 'B04-02-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_388dcf41d3544e14', 'DONE', NULL, '2026-08-12 13:04:04', '2026-08-12 13:04:47', '{\"targetCode\":\"B04-02-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_388dcf41d3544e14\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (641, 'STEP_7f371f981f1d4f73', 'SYS-36A6E71F', 1, 'CARRY', 'B03-01-13-01', 'B03-01-17-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:07:16', '2026-08-12 15:09:24', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-17-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-13-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_7f371f981f1d4f73\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (642, 'STEP_f14f29d940044a69', 'SYS-3C76B02D', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f14f29d940044a69', 'DONE', NULL, '2026-08-12 15:10:29', '2026-08-12 15:10:36', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_f14f29d940044a69\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (643, 'STEP_a25d3a3ad7014551', 'SYS-3C76B02D', 2, 'CARRY', 'B03-02-36-01', 'B03-02-23-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_a25d3a3ad7014551', 'DONE', NULL, '2026-08-12 15:10:29', '2026-08-12 15:10:39', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-23-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_a25d3a3ad7014551\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (644, 'STEP_a19e8ef5cef94f6f', 'SYS-3515D2D0', 1, 'CARRY', 'B02-02-14-01', 'B02-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:12:57', '2026-08-12 15:13:39', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-14-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_a19e8ef5cef94f6f\"}', NULL, NULL, NULL, 0, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (645, 'STEP_b7cd7b66f1ec4967', 'SYS-2AE2ED6E', 1, 'CARRY', 'B03-02-23-01', 'B03-02-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_b7cd7b66f1ec4967', 'CANCELLED', '任务已取消', '2026-08-12 15:17:01', '2026-08-12 15:17:41', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-23-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_b7cd7b66f1ec4967\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (646, 'STEP_ca1ff4846abe4abf', 'SYS-2AE2ED6E', 2, 'LATENT', 'B03-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:17:01', '2026-08-12 15:17:41', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_ca1ff4846abe4abf\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (647, 'STEP_054ea98a6fa84d3f', 'SYS-6FEB1CCE', 1, 'CARRY', 'B03-02-09-01', 'B03-02-13-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:17:52', '2026-08-12 15:35:06', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-13-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-09-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_054ea98a6fa84d3f\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (648, 'STEP_5f86889fc05643b6', 'SYS-07280253', 1, 'CARRY', 'B03-01-14-01', 'B03-01-19-01', NULL, 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5f86889fc05643b6', 'DONE', NULL, '2026-08-12 15:35:11', '2026-08-12 15:35:15', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-14-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_5f86889fc05643b6\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (649, 'STEP_947e241b63e74c39', 'SYS-4B8A8AC0', 1, 'LATENT', 'B04-02-23-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_947e241b63e74c39', 'CANCELLED', '任务已取消', '2026-08-12 15:35:38', '2026-08-12 15:35:43', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_947e241b63e74c39\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (650, 'STEP_5ca9a5f729544969', 'SYS-4B8A8AC0', 2, 'CARRY', 'B03-01-29-01', 'B03-01-21-01', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:35:38', '2026-08-12 15:35:43', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-21-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_5ca9a5f729544969\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (651, 'STEP_643bf7511a1b4ac0', 'SYS-3AB99248', 1, 'LATENT', 'B03-01-29-01', 'B01-02-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_643bf7511a1b4ac0', 'CANCELLED', '任务已取消', '2026-08-12 15:37:03', '2026-08-12 15:37:11', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_643bf7511a1b4ac0\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (652, 'STEP_a14c8ade03914cab', 'SYS-3AB99248', 2, 'CARRY', 'B01-02-24-01', 'B01-02-36-01', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:37:03', '2026-08-12 15:37:11', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-24-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_a14c8ade03914cab\"}', NULL, NULL, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (653, 'STEP_22af22bc1a0a43c1', 'SYS-3AB99248', 3, 'LATENT', 'B01-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 15:37:03', '2026-08-12 15:37:11', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_22af22bc1a0a43c1\"}', NULL, NULL, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (654, 'STEP_1d2e3c6447a64140', 'SYS-B4FD7310', 1, 'CARRY', 'B03-01-21-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_1d2e3c6447a64140', 'CANCELLED', '任务已取消', '2026-08-12 16:36:24', '2026-08-13 09:28:14', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-21-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_1d2e3c6447a64140\"}', NULL, 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (655, 'STEP_385fab7a0c97430e', 'SYS-B4FD7310', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-12 16:36:25', '2026-08-13 09:28:14', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_385fab7a0c97430e\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (656, 'STEP_0742ddfbaffd438d', 'SYS-6922837B', 1, 'LATENT', 'B04-02-23-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_0742ddfbaffd438d', 'DONE', NULL, '2026-08-13 10:19:17', '2026-08-13 10:19:47', '{\"targetCode\":\"B02-01-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_0742ddfbaffd438d\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (657, 'STEP_bd64dc0debc94829', 'SYS-6922837B', 2, 'CARRY', 'B02-01-36-01', 'B02-01-25-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_bd64dc0debc94829', 'DONE', NULL, '2026-08-13 10:19:17', '2026-08-13 10:19:54', '{\"targetCode\":\"B02-01-25-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_bd64dc0debc94829\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (658, 'STEP_8f759bb84fe24d44', 'SYS-A882527B', 1, 'CARRY', 'B03-01-21-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_8f759bb84fe24d44', 'DONE', NULL, '2026-08-17 11:22:00', '2026-08-17 11:22:03', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-21-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_8f759bb84fe24d44\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (659, 'STEP_6371d12b11f64522', 'SYS-A882527B', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6371d12b11f64522', 'DONE', NULL, '2026-08-17 11:22:00', '2026-08-17 11:22:06', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_6371d12b11f64522\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (660, 'STEP_52d0b311bdb64c39', 'SYS-1443234D', 1, 'CARRY', 'B02-01-25-01', 'B04-02-13-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_52d0b311bdb64c39', 'DONE', NULL, '2026-08-17 11:44:03', '2026-08-17 11:44:06', '{\"targetCode\":\"B04-02-13-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-25-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_52d0b311bdb64c39\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (661, 'STEP_761a8b44ffd045bc', 'SYS-E8CAC2E2', 1, 'CARRY', 'B02-02-27-01', 'B04-02-17-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_761a8b44ffd045bc', 'DONE', NULL, '2026-08-17 11:44:27', '2026-08-17 11:44:30', '{\"targetCode\":\"B04-02-17-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-27-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_761a8b44ffd045bc\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (662, 'STEP_06341263db784129', 'SYS-4AD28B92', 1, 'CARRY', 'B04-02-23-01', 'B02-01-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_06341263db784129', 'DONE', NULL, '2026-08-17 11:45:07', '2026-08-17 11:45:09', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-01-23-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_06341263db784129\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (663, 'STEP_82d569a5868d4bb2', 'SYS-D9F7ED05', 1, 'CARRY', 'B02-01-23-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_82d569a5868d4bb2', 'DONE', NULL, '2026-08-17 11:45:18', '2026-08-17 11:45:20', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-23-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_82d569a5868d4bb2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (664, 'STEP_ca430197149348fd', 'SYS-AC7433FC', 1, 'LATENT', 'B04-02-18-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_ca430197149348fd', 'DONE', NULL, '2026-08-17 16:58:32', '2026-08-17 16:58:34', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_ca430197149348fd\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (665, 'STEP_cb70243aa6a7421c', 'SYS-AC7433FC', 2, 'CARRY', 'B02-02-29-01', 'B02-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_cb70243aa6a7421c', 'DONE', NULL, '2026-08-17 16:58:32', '2026-08-17 16:58:37', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_cb70243aa6a7421c\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (666, 'STEP_069b9bf7b9f148ed', 'WMS000010', 1, 'CARRY', 'B02-02-18-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_069b9bf7b9f148ed', 'DONE', NULL, '2026-08-18 09:53:27', '2026-08-18 09:53:33', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-18-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_069b9bf7b9f148ed\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (667, 'STEP_220a42c3e1e74576', 'WMS000010', 2, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_220a42c3e1e74576', 'DONE', NULL, '2026-08-18 09:53:27', '2026-08-18 09:53:35', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_220a42c3e1e74576\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (668, 'STEP_d6f85a27b3f04068', 'WMS000011', 1, 'CARRY', 'B03-01-21-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_d6f85a27b3f04068', 'CANCELLED', '任务已取消', '2026-08-18 09:54:36', '2026-08-18 09:54:39', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-21-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_d6f85a27b3f04068\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (669, 'STEP_1bef99ab4c834a35', 'WMS000011', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 09:54:36', '2026-08-18 09:54:39', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_1bef99ab4c834a35\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (670, 'STEP_cc4ee6ef328b4e2e', 'SYS-BF6FCFA1', 1, 'CARRY', 'B03-01-21-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_cc4ee6ef328b4e2e', 'DONE', NULL, '2026-08-18 09:55:07', '2026-08-18 09:58:46', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-21-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_cc4ee6ef328b4e2e\"}', NULL, 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (671, 'STEP_f50743c9c09d4a75', 'SYS-BF6FCFA1', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f50743c9c09d4a75', 'DONE', NULL, '2026-08-18 09:55:07', '2026-08-18 09:59:05', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_f50743c9c09d4a75\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (672, 'STEP_9c32442f2bd444f3', 'WMS000012', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_9c32442f2bd444f3', 'CANCELLED', '任务已取消', '2026-08-18 10:00:10', '2026-08-18 10:00:17', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_9c32442f2bd444f3\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (673, 'STEP_744d8e7d94d6434d', 'WMS000012', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:00:10', '2026-08-18 10:00:17', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_744d8e7d94d6434d\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (674, 'STEP_506c858fbb904d5a', 'WMS000013', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_506c858fbb904d5a', 'CANCELLED', '任务已取消', '2026-08-18 10:00:52', '2026-08-18 10:01:11', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_506c858fbb904d5a\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (675, 'STEP_3d3d8d12472d4881', 'WMS000013', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:00:52', '2026-08-18 10:01:14', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_3d3d8d12472d4881\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (676, 'STEP_51c893c8f9664197', 'WMS000014', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_51c893c8f9664197', 'CANCELLED', '任务已取消', '2026-08-18 10:07:06', '2026-08-18 10:07:12', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_51c893c8f9664197\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (677, 'STEP_28abf02b74b34f61', 'WMS000014', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:07:06', '2026-08-18 10:07:12', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_28abf02b74b34f61\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (678, 'STEP_28612e3b26544eae', 'WMS000015', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_28612e3b26544eae', 'CANCELLED', '任务已取消', '2026-08-18 10:09:23', '2026-08-18 10:10:05', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_28612e3b26544eae\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (679, 'STEP_551ab0d4c9c74446', 'WMS000015', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:09:23', '2026-08-18 10:10:05', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_551ab0d4c9c74446\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (680, 'STEP_478bb86d39184ee7', 'WMS000016', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_478bb86d39184ee7', 'CANCELLED', '任务已取消', '2026-08-18 10:12:24', '2026-08-18 10:12:56', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_478bb86d39184ee7\"}', NULL, 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (681, 'STEP_71b9741af2ba4494', 'WMS000016', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:12:24', '2026-08-18 10:12:56', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_71b9741af2ba4494\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (682, 'STEP_bbd3974d702045f3', 'WMS000017', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_bbd3974d702045f3', 'CANCELLED', '任务已取消', '2026-08-18 10:24:32', '2026-08-18 10:25:08', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_bbd3974d702045f3\"}', NULL, 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (683, 'STEP_f027796dffb2407a', 'WMS000017', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-18 10:24:32', '2026-08-18 10:25:08', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_f027796dffb2407a\"}', NULL, NULL, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (684, 'STEP_2089895425401294848', 'SYS-3EF735E0', 1, 'CARRY', 'B03-01-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2089895425401294848', 'DONE', NULL, '2026-08-19 10:01:12', '2026-08-19 10:01:15', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2089895425401294848\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (685, 'STEP_2089895425443237888', 'SYS-3EF735E0', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2089895425443237888', 'DONE', NULL, '2026-08-19 10:01:12', '2026-08-19 10:01:17', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2089895425443237888\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (686, 'STEP_2090290589382873088', 'SYS-16B07079', 1, 'LATENT', 'B04-02-23-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090290589382873088', 'DONE', NULL, '2026-08-20 12:11:27', '2026-08-20 14:36:58', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090290589382873088\"}', NULL, 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (687, 'STEP_2090290589433204736', 'SYS-16B07079', 2, 'CARRY', 'B02-02-29-01', 'B02-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090290589433204736', 'DONE', NULL, '2026-08-20 12:11:27', '2026-08-20 14:37:02', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B02-02-21-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090290589433204736\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (688, 'STEP_2090291890426613760', 'SYS-4303DC74', 1, 'LATENT', 'B04-02-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090291890426613760', 'DONE', NULL, '2026-08-20 12:16:37', '2026-08-20 14:37:01', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090291890426613760\"}', NULL, 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (689, 'STEP_2090291890426613761', 'SYS-4303DC74', 2, 'CARRY', 'B01-01-32-01', 'B01-01-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090291890426613761', 'DONE', NULL, '2026-08-20 12:16:37', '2026-08-20 14:37:05', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B01-01-26-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090291890426613761\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (690, 'STEP_2090327300582281216', 'SYS-BFD46789', 1, 'CARRY', 'B01-01-26-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090327300582281216', 'DONE', NULL, '2026-08-20 14:37:20', '2026-08-20 14:37:24', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-26-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090327300582281216\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (691, 'STEP_2090327300620029952', 'SYS-BFD46789', 2, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090327300620029952', 'DONE', NULL, '2026-08-20 14:37:20', '2026-08-20 14:37:28', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090327300620029952\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (692, 'STEP_2090327321176313856', 'SYS-071F4B81', 1, 'CARRY', 'B02-02-21-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090327321176313856', 'DONE', NULL, '2026-08-20 14:37:25', '2026-08-20 14:37:28', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-21-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090327321176313856\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (693, 'STEP_2090327321176313857', 'SYS-071F4B81', 2, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090327321176313857', 'DONE', NULL, '2026-08-20 14:37:25', '2026-08-20 14:37:32', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090327321176313857\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (694, 'STEP_2090328107285352448', 'SYS-31010F57', 1, 'LATENT', 'B04-02-18-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090328107285352448', 'DONE', NULL, '2026-08-20 14:40:32', '2026-08-20 14:42:14', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090328107285352448\"}', NULL, 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (695, 'STEP_2090328107327295488', 'SYS-31010F57', 2, 'CARRY', 'B01-02-36-01', 'B01-02-17-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090328107327295488', 'DONE', NULL, '2026-08-20 14:40:32', '2026-08-20 14:42:21', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B01-02-17-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090328107327295488\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (696, 'STEP_2090328433946136576', 'SYS-2D8EEC60', 1, 'LATENT', 'B04-02-19-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090328433946136576', 'DONE', NULL, '2026-08-20 14:41:50', '2026-08-20 14:41:54', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090328433946136576\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (697, 'STEP_2090328434009051136', 'SYS-2D8EEC60', 2, 'CARRY', 'B03-01-29-01', 'B03-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090328434009051136', 'DONE', NULL, '2026-08-20 14:41:50', '2026-08-20 14:41:58', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090328434009051136\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (698, 'STEP_2090329043214929920', 'SYS-9CAA4E14', 1, 'CARRY', 'B01-02-17-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090329043214929920', 'DONE', NULL, '2026-08-20 14:44:15', '2026-08-20 14:44:19', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-17-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090329043214929920\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (699, 'STEP_2090329043214929921', 'SYS-9CAA4E14', 2, 'LATENT', 'B01-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090329043214929921', 'DONE', NULL, '2026-08-20 14:44:15', '2026-08-20 14:44:23', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090329043214929921\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (700, 'STEP_2090347564162486272', 'SYS-CDD30A26', 1, 'CARRY', 'B03-01-22-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090347564162486272', 'DONE', NULL, '2026-08-20 15:57:51', '2026-08-20 15:57:54', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-22-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090347564162486272\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (701, 'STEP_2090347564196040704', 'SYS-CDD30A26', 2, 'LATENT', 'B03-01-29-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090347564196040704', 'DONE', NULL, '2026-08-20 15:57:51', '2026-08-20 15:57:58', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090347564196040704\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (702, 'STEP_2090354170715574272', 'SYS-72ABBA8E', 1, 'LATENT', 'B03-01-29-01', 'B01-02-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090354170715574272', 'DONE', NULL, '2026-08-20 16:24:06', '2026-08-20 16:24:10', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090354170715574272\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (703, 'STEP_2090354170761711616', 'SYS-72ABBA8E', 2, 'CARRY', 'B01-02-19-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090354170761711616', 'DONE', NULL, '2026-08-20 16:24:06', '2026-08-20 16:24:13', '{\"targetCode\":\"B01-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-19-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090354170761711616\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (704, 'STEP_2090354170761711617', 'SYS-72ABBA8E', 3, 'LATENT', 'B01-02-36-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090354170761711617', 'DONE', NULL, '2026-08-20 16:24:06', '2026-08-20 16:24:17', '{\"targetCode\":\"B04-02-20-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090354170761711617\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (705, 'STEP_2090354264617652224', 'SYS-59CFC1D1', 1, 'LATENT', 'B04-02-20-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090354264617652224', 'DONE', NULL, '2026-08-20 16:24:28', '2026-08-20 16:24:32', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-20-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090354264617652224\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (706, 'STEP_2090354264617652225', 'SYS-59CFC1D1', 2, 'CARRY', 'B01-01-32-01', 'B01-01-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090354264617652225', 'DONE', NULL, '2026-08-20 16:24:28', '2026-08-20 16:24:36', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B01-01-26-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090354264617652225\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (707, 'STEP_2090362514079617024', 'SYS-B09DFDCB', 1, 'CARRY', 'B01-01-26-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090362514079617024', 'DONE', NULL, '2026-08-20 16:57:15', '2026-08-20 16:57:19', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-26-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090362514079617024\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (708, 'STEP_2090362514121560064', 'SYS-B09DFDCB', 2, 'LATENT', 'B01-01-32-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090362514121560064', 'DONE', NULL, '2026-08-20 16:57:15', '2026-08-20 16:57:23', '{\"targetCode\":\"B04-02-20-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090362514121560064\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (709, 'STEP_2090362587211501568', 'SYS-FCF0626F', 1, 'LATENT', 'B04-02-20-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090362587211501568', 'DONE', NULL, '2026-08-20 16:57:33', '2026-08-20 16:57:36', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-20-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090362587211501568\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (710, 'STEP_2090362587215695872', 'SYS-FCF0626F', 2, 'CARRY', 'B01-01-32-01', 'B01-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090362587215695872', 'DONE', NULL, '2026-08-20 16:57:33', '2026-08-20 16:57:40', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B01-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090362587215695872\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (711, 'STEP_2090362678857043968', 'SYS-742228DA', 1, 'LATENT', 'B01-01-32-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090362678857043968', 'DONE', NULL, '2026-08-20 16:57:54', '2026-08-20 16:57:58', '{\"targetCode\":\"B04-02-23-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090362678857043968\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (712, 'STEP_2090362678857043969', 'SYS-742228DA', 2, 'LATENT', 'B04-02-19-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090362678857043969', 'DONE', NULL, '2026-08-20 16:57:55', '2026-08-20 16:58:02', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090362678857043969\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (713, 'STEP_2090362678857043970', 'SYS-742228DA', 3, 'CARRY', 'B01-01-32-01', 'B01-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090362678857043970', 'DONE', NULL, '2026-08-20 16:57:55', '2026-08-20 16:58:08', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B01-01-22-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090362678857043970\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (714, 'STEP_2090372062853074944', 'SYS-95D4E856', 1, 'CARRY', 'B01-01-22-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090372062853074944', 'DONE', NULL, '2026-08-20 17:35:12', '2026-08-20 17:35:16', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-22-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090372062853074944\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (715, 'STEP_2090372062890823680', 'SYS-95D4E856', 2, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090372062890823680', 'DONE', NULL, '2026-08-20 17:35:12', '2026-08-20 17:35:19', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090372062890823680\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (716, 'STEP_2090380562308141056', 'SYS-EF42FAFC', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090380562308141056', 'CANCELLED', '任务已取消', '2026-08-20 18:08:58', '2026-08-20 18:09:57', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090380562308141056\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (717, 'STEP_2090380562341695488', 'SYS-EF42FAFC', 2, 'CARRY', 'B03-02-36-01', 'B03-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-08-20 18:08:58', '2026-08-20 18:09:57', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-23-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090380562341695488\"}', NULL, NULL, NULL, 0, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (718, 'STEP_2090380708072787968', 'SYS-48F21086', 1, 'LATENT', 'B04-02-25-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090380708072787968', 'DONE', NULL, '2026-08-20 18:09:33', '2026-08-20 18:09:49', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-25-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090380708072787968\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (719, 'STEP_2090380708072787969', 'SYS-48F21086', 2, 'CARRY', 'B03-01-29-01', 'B03-01-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090380708072787969', 'DONE', NULL, '2026-08-20 18:09:33', '2026-08-20 18:10:03', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-01-26-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090380708072787969\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (720, 'STEP_2090610488516939776', 'SYS-1272D819', 1, 'CARRY', 'B01-01-20-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090610488516939776', 'DONE', NULL, '2026-08-21 09:22:37', '2026-08-21 09:22:41', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-20-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090610488516939776\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (721, 'STEP_2090610488554688512', 'SYS-1272D819', 2, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090610488554688512', 'DONE', NULL, '2026-08-21 09:22:37', '2026-08-21 09:22:44', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090610488554688512\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (722, 'STEP_2090610521874239488', 'SYS-2B61EAEF', 1, 'LATENT', 'B04-02-23-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090610521874239488', 'DONE', NULL, '2026-08-21 09:22:45', '2026-08-21 09:22:48', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090610521874239488\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (723, 'STEP_2090610521874239489', 'SYS-2B61EAEF', 2, 'CARRY', 'B03-02-36-01', 'B03-02-31-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2090610521874239489', 'DONE', NULL, '2026-08-21 09:22:45', '2026-08-21 09:22:52', '{\"shelfHeightUpperLimit\":1,\"targetCode\":\"B03-02-31-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090610521874239489\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (724, 'STEP_2090623676130136064', 'VACATE-1787278472696', 1, 'LATENT', 'B04-02-21-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090623676130136064', 'DONE', NULL, '2026-08-21 10:15:01', '2026-08-21 10:15:04', '{\"targetCode\":\"B04-02-23-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-21-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090623676130136064\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (725, 'STEP_2090623795407753216', 'SYS-DC0125A7', 1, 'CARRY', 'B01-01-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090623795407753216', 'DONE', NULL, '2026-08-21 10:15:29', '2026-08-21 10:15:33', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-23-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090623795407753216\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (726, 'STEP_2090623795411947520', 'SYS-DC0125A7', 2, 'LATENT', 'B01-01-32-01', 'B04-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090623795411947520', 'DONE', NULL, '2026-08-21 10:15:30', '2026-08-21 10:15:37', '{\"targetCode\":\"B04-02-21-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090623795411947520\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (727, 'STEP_2090624007815696384', 'VACATE-1787278472697', 1, 'LATENT', 'B04-02-22-01', 'B03-01-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090624007815696384', 'DONE', NULL, '2026-08-21 10:16:20', '2026-08-21 10:16:27', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090624007815696384\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (728, 'STEP_2090624145317564416', 'VACATE-1787278472698', 1, 'LATENT', 'B04-02-22-01', 'B03-02-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090624145317564416', 'DONE', NULL, '2026-08-21 10:16:53', '2026-08-21 10:16:59', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090624145317564416\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (729, 'STEP_2090624322027786240', 'VACATE-1787278472699', 1, 'LATENT', 'B04-02-22-01', 'B02-01-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090624322027786240', 'DONE', NULL, '2026-08-21 10:17:35', '2026-08-21 10:17:41', '{\"targetCode\":\"B02-01-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090624322027786240\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (730, 'STEP_2090624414600269824', 'VACATE-1787278472700', 1, 'LATENT', 'B04-02-22-01', 'B03-01-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090624414600269824', 'DONE', NULL, '2026-08-21 10:17:57', '2026-08-21 10:18:03', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090624414600269824\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (731, 'STEP_2090625500782399488', 'VACATE-1787278472701', 1, 'LATENT', 'B04-02-22-01', 'B04-02-25-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090625500782399488', 'DONE', NULL, '2026-08-21 10:22:16', '2026-08-21 10:22:22', '{\"targetCode\":\"B04-02-25-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090625500782399488\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (732, 'STEP_2090625678859964416', 'VACATE-1787278472703', 1, 'LATENT', 'B04-02-22-01', 'B02-02-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090625678859964416', 'DONE', NULL, '2026-08-21 10:22:59', '2026-08-21 10:23:05', '{\"targetCode\":\"B02-02-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090625678859964416\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (733, 'STEP_2090625787110756352', 'VACATE-1787278472704', 1, 'LATENT', 'B04-02-22-01', 'B03-02-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090625787110756352', 'DONE', NULL, '2026-08-21 10:23:24', '2026-08-21 10:23:30', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090625787110756352\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (734, 'STEP_2090626061565038592', 'VACATE-1787278472705', 1, 'LATENT', 'B04-02-22-01', 'B03-01-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090626061565038592', 'DONE', NULL, '2026-08-21 10:24:30', '2026-08-21 10:24:36', '{\"targetCode\":\"B03-01-29-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-22-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090626061565038592\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (735, 'STEP_2090684837487841280', 'SYS-3E6DDA8F', 1, 'LATENT', 'B03-01-29-01', 'B01-01-32-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2090684837487841280', 'DONE', NULL, '2026-08-21 14:18:03', '2026-08-21 14:18:07', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090684837487841280\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (736, 'STEP_2090684837521395712', 'SYS-3E6DDA8F', 2, 'CARRY', 'B01-01-22-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090684837521395712', 'DONE', NULL, '2026-08-21 14:18:03', '2026-08-21 14:18:10', '{\"targetCode\":\"B01-01-32-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-22-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090684837521395712\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (737, 'STEP_2090684837521395713', 'SYS-3E6DDA8F', 3, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090684837521395713', 'DONE', NULL, '2026-08-21 14:18:03', '2026-08-21 14:18:14', '{\"targetCode\":\"B04-02-19-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090684837521395713\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (738, 'STEP_2090695030892269568', 'SYS-2C3105D5', 1, 'CARRY', 'B03-02-27-01', 'B03-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090695030892269568', 'DONE', NULL, '2026-08-21 14:58:33', '2026-08-21 14:59:18', '{\"targetCode\":\"B03-02-36-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-27-01\",\"robotTags\":\"1\",\"batchNumber\":\"STEP_2090695030892269568\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (739, 'STEP_2090695030930018304', 'SYS-2C3105D5', 2, 'LATENT', 'B03-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2090695030930018304', 'DONE', NULL, '2026-08-21 14:58:34', '2026-08-21 14:59:25', '{\"targetCode\":\"B04-02-18-01\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"robotTags\":\"2\",\"batchNumber\":\"STEP_2090695030930018304\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (740, 'STEP_2091063607994486784', 'SYS-2BAC57A8', 1, 'LATENT', 'B04-02-18-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091063607994486784', 'DONE', NULL, '2026-08-22 15:23:09', '2026-08-22 15:23:13', '{\"batchNumber\":\"STEP_2091063607994486784\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (741, 'STEP_2091063608233562112', 'SYS-2BAC57A8', 2, 'CARRY', 'B02-02-29-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091063608233562112', 'DONE', NULL, '2026-08-22 15:23:09', '2026-08-22 15:23:17', '{\"batchNumber\":\"STEP_2091063608233562112\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-26-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (742, 'STEP_2091153715514970112', 'SYS-6647816B', 1, 'CARRY', 'B02-02-26-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091153715514970112', 'DONE', NULL, '2026-08-22 21:21:12', '2026-08-22 21:21:17', '{\"batchNumber\":\"STEP_2091153715514970112\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-26-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (743, 'STEP_2091153815251324928', 'SYS-5A11CCAA', 1, 'CARRY', 'B04-02-23-01', 'B02-02-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091153815251324928', 'DONE', NULL, '2026-08-22 21:21:36', '2026-08-22 21:21:40', '{\"batchNumber\":\"STEP_2091153815251324928\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-25-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, 1);
INSERT INTO `t_task_step` VALUES (744, 'STEP_2091154095791542272', 'SYS-4E9F0FBC', 1, 'CARRY', 'B02-02-25-01', 'B04-02-13-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091154095791542272', 'DONE', NULL, '2026-08-22 21:22:43', '2026-08-22 21:22:47', '{\"batchNumber\":\"STEP_2091154095791542272\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-25-01\",\"targetCode\":\"B04-02-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (745, 'STEP_2091440207080591360', 'SYS-4334040E', 1, 'CARRY', 'B04-02-23-01', 'B03-01-25-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091440207080591360', 'DONE', NULL, '2026-08-23 16:19:37', '2026-08-23 16:19:41', '{\"batchNumber\":\"STEP_2091440207080591360\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-25-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (746, 'STEP_2091440496407875584', 'SYS-E1A08151', 1, 'LATENT', 'B04-02-23-01', 'B03-01-25-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091440496407875584', 'DONE', NULL, '2026-08-23 16:20:46', '2026-08-23 16:20:50', '{\"batchNumber\":\"STEP_2091440496407875584\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-25-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, 1);
INSERT INTO `t_task_step` VALUES (747, 'STEP_2091440535523954688', 'SYS-2DE7E22E', 1, 'LATENT', 'B03-01-25-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091440535523954688', 'DONE', NULL, '2026-08-23 16:20:56', '2026-08-23 16:20:59', '{\"batchNumber\":\"STEP_2091440535523954688\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-25-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (748, 'STEP_2091519572137086976', 'SYS-CC9F1250', 1, 'LATENT', 'B04-02-23-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091519572137086976', 'DONE', NULL, '2026-08-23 21:34:59', '2026-08-23 21:35:03', '{\"batchNumber\":\"STEP_2091519572137086976\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (749, 'STEP_2091519572296470528', 'SYS-CC9F1250', 2, 'CARRY', 'B02-01-36-01', 'B02-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091519572296470528', 'DONE', NULL, '2026-08-23 21:34:59', '2026-08-23 21:35:06', '{\"batchNumber\":\"STEP_2091519572296470528\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-01-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (750, 'STEP_2091706640662401024', 'SYS-ED9B879E', 1, 'LATENT', 'B05-01-12-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091706640662401024', 'DONE', NULL, '2026-08-24 09:58:20', '2026-08-24 09:58:24', '{\"batchNumber\":\"STEP_2091706640662401024\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B05-01-12-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (751, 'STEP_2091706640733704192', 'SYS-ED9B879E', 2, 'CARRY', 'B02-02-29-01', 'B02-02-15-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091706640733704192', 'DONE', NULL, '2026-08-24 09:58:20', '2026-08-24 09:58:27', '{\"batchNumber\":\"STEP_2091706640733704192\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-15-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (752, 'STEP_2091707762118627328', 'SYS-67DDD4F3', 1, 'CARRY', 'B04-02-17-01', 'B04-01-14-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091707762118627328', 'DONE', NULL, '2026-08-24 10:02:47', '2026-08-24 10:02:51', '{\"batchNumber\":\"STEP_2091707762118627328\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-17-01\",\"targetCode\":\"B04-01-14-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (753, 'STEP_2091707794897113088', 'SYS-9DDB51E3', 1, 'CARRY', 'B04-02-18-01', 'B04-01-17-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091707794897113088', 'DONE', NULL, '2026-08-24 10:02:55', '2026-08-24 10:02:59', '{\"batchNumber\":\"STEP_2091707794897113088\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B04-01-17-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (754, 'STEP_2091707816929792000', 'SYS-A6058854', 1, 'CARRY', 'B05-01-13-01', 'B04-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091707816929792000', 'DONE', NULL, '2026-08-24 10:03:00', '2026-08-24 10:03:04', '{\"batchNumber\":\"STEP_2091707816929792000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B05-01-13-01\",\"targetCode\":\"B04-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (755, 'STEP_2091710207565631488', 'SYS-B055BCA0', 1, 'CARRY', 'B04-01-17-01', 'B04-02-13-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091710207565631488', 'DONE', NULL, '2026-08-24 10:12:30', '2026-08-24 10:12:34', '{\"batchNumber\":\"STEP_2091710207565631488\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-17-01\",\"targetCode\":\"B04-02-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (756, 'STEP_2091711838273277952', 'SYS-FD291513', 1, 'CARRY', 'B05-01-13-01', 'B02-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091711838273277952', 'DONE', NULL, '2026-08-24 10:18:59', '2026-08-24 10:19:03', '{\"batchNumber\":\"STEP_2091711838273277952\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B05-01-13-01\",\"targetCode\":\"B02-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (757, 'STEP_2091711943940378624', 'SYS-415DF017', 1, 'CARRY', 'B02-02-19-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091711943940378624', 'DONE', NULL, '2026-08-24 10:19:24', '2026-08-24 10:19:28', '{\"batchNumber\":\"STEP_2091711943940378624\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-19-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (758, 'STEP_2091712004048949248', 'SYS-6334A118', 1, 'CARRY', 'B05-01-11-01', 'B02-02-12-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091712004048949248', 'DONE', NULL, '2026-08-24 10:19:39', '2026-08-24 10:19:42', '{\"batchNumber\":\"STEP_2091712004048949248\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B05-01-11-01\",\"targetCode\":\"B02-02-12-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (759, 'STEP_2091733343568793600', 'SYS-FC4589AB', 1, 'CARRY', 'B02-02-12-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091733343568793600', 'DONE', NULL, '2026-08-24 11:44:26', '2026-08-24 11:44:30', '{\"batchNumber\":\"STEP_2091733343568793600\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-12-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (760, 'STEP_2091742628851879936', 'SYS-7E88452F', 1, 'CARRY', 'B04-02-18-01', 'B03-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091742628851879936', 'DONE', NULL, '2026-08-24 12:21:20', '2026-08-24 12:21:24', '{\"batchNumber\":\"STEP_2091742628851879936\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B03-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (761, 'STEP_2091744811819339776', 'SYS-6A6EA3E6', 1, 'LATENT', 'B03-02-36-01', 'B03-01-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2091744811819339776', 'DONE', NULL, '2026-08-24 12:30:01', '2026-08-24 12:30:04', '{\"batchNumber\":\"STEP_2091744811819339776\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (762, 'STEP_2091744811890642944', 'SYS-6A6EA3E6', 2, 'CARRY', 'B03-01-20-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091744811890642944', 'DONE', NULL, '2026-08-24 12:30:01', '2026-08-24 12:30:08', '{\"batchNumber\":\"STEP_2091744811890642944\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-20-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (763, 'STEP_2091744811890642945', 'SYS-6A6EA3E6', 3, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091744811890642945', 'DONE', NULL, '2026-08-24 12:30:01', '2026-08-24 12:30:11', '{\"batchNumber\":\"STEP_2091744811890642945\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (764, 'STEP_2091744878873677824', 'SYS-098B6EBB', 1, 'LATENT', 'B04-02-23-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091744878873677824', 'DONE', NULL, '2026-08-24 12:30:17', '2026-08-24 12:30:20', '{\"batchNumber\":\"STEP_2091744878873677824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (765, 'STEP_2091744878873677825', 'SYS-098B6EBB', 2, 'CARRY', 'B02-02-29-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091744878873677825', 'DONE', NULL, '2026-08-24 12:30:17', '2026-08-24 12:30:24', '{\"batchNumber\":\"STEP_2091744878873677825\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (766, 'STEP_2091744963418263552', 'SYS-A0D21C15', 1, 'CARRY', 'B02-02-26-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091744963418263552', 'DONE', NULL, '2026-08-24 12:30:37', '2026-08-24 12:30:40', '{\"batchNumber\":\"STEP_2091744963418263552\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-26-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (767, 'STEP_2091744994439335936', 'SYS-C5493304', 1, 'CARRY', 'B04-02-19-01', 'B02-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091744994439335936', 'DONE', NULL, '2026-08-24 12:30:44', '2026-08-24 12:30:48', '{\"batchNumber\":\"STEP_2091744994439335936\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B02-02-21-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (768, 'STEP_2091745036818583552', 'SYS-64E4483F', 1, 'CARRY', 'B04-02-23-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091745036818583552', 'DONE', NULL, '2026-08-24 12:30:54', '2026-08-24 12:30:58', '{\"batchNumber\":\"STEP_2091745036818583552\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (769, 'STEP_2091776857384030208', 'SYS-A11F9A3D', 1, 'CARRY', 'B04-02-23-01', 'B03-01-22-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091776857384030208', 'DONE', NULL, '2026-08-24 14:37:21', '2026-08-24 14:37:25', '{\"batchNumber\":\"STEP_2091776857384030208\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-22-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (770, 'STEP_2091777845813710848', 'SYS-675A9A55', 1, 'CARRY', 'B04-02-23-01', 'B03-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2091777845813710848', 'DONE', NULL, '2026-08-24 14:41:17', '2026-08-24 14:41:20', '{\"batchNumber\":\"STEP_2091777845813710848\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (771, 'STEP_2091778649022926848', 'SYS-D3C2E125', 1, 'CARRY', 'B03-01-24-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091778649022926848', 'DONE', NULL, '2026-08-24 14:44:28', '2026-08-24 14:44:31', '{\"batchNumber\":\"STEP_2091778649022926848\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-24-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (772, 'STEP_2091778709206994944', 'SYS-A5F7D466', 1, 'CARRY', 'B04-02-26-01', 'B01-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2091778709206994944', 'DONE', NULL, '2026-08-24 14:44:42', '2026-08-24 14:44:46', '{\"batchNumber\":\"STEP_2091778709206994944\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-26-01\",\"targetCode\":\"B01-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (773, 'STEP_2092077862994710528', 'INS260825000166', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092077862994710528', 'DONE', NULL, '2026-08-25 10:33:26', '2026-08-25 10:33:30', '{\"batchNumber\":\"STEP_2092077862994710528\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (774, 'STEP_2092077863066013696', 'INS260825000166', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092077863066013696', 'DONE', NULL, '2026-08-25 10:33:26', '2026-08-25 10:33:33', '{\"batchNumber\":\"STEP_2092077863066013696\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (775, 'STEP_2092090771862851584', 'INS260825000167', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092090771862851584', 'DONE', NULL, '2026-08-25 11:24:44', '2026-08-25 11:24:49', '{\"batchNumber\":\"STEP_2092090771862851584\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (776, 'STEP_2092090771875434496', 'INS260825000167', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092090771875434496', 'DONE', NULL, '2026-08-25 11:24:44', '2026-08-25 11:24:53', '{\"batchNumber\":\"STEP_2092090771875434496\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (777, 'STEP_2092091453785378816', 'INS260825000168', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092091453785378816', 'DONE', NULL, '2026-08-25 11:27:27', '2026-08-25 11:27:30', '{\"batchNumber\":\"STEP_2092091453785378816\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (778, 'STEP_2092116573413314560', 'INS260825000169', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092116573413314560', 'DONE', NULL, '2026-08-25 13:07:16', '2026-08-25 13:13:49', '{\"batchNumber\":\"STEP_2092116573413314560\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', NULL, 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (779, 'STEP_2092119946778775552', 'INS260825000170', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092119946778775552', 'CANCELLED', '任务已取消', '2026-08-25 13:20:40', '2026-08-25 13:23:04', '{\"batchNumber\":\"STEP_2092119946778775552\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (780, 'STEP_2092120750310952960', 'INS260825000171', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092120750310952960', 'CANCELLED', '任务已取消', '2026-08-25 13:23:51', '2026-08-25 13:25:58', '{\"batchNumber\":\"STEP_2092120750310952960\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (781, 'STEP_2092121690086707200', 'INS260825000172', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092121690086707200', 'CANCELLED', '任务已取消', '2026-08-25 13:27:35', '2026-08-25 13:28:52', '{\"batchNumber\":\"STEP_2092121690086707200\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (782, 'STEP_2092123087414890496', 'INS260825000173', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092123087414890496', 'CANCELLED', '任务已取消', '2026-08-25 13:33:09', '2026-08-25 13:34:04', '{\"batchNumber\":\"STEP_2092123087414890496\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (783, 'STEP_2092123575829008384', 'INS260825000174', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092123575829008384', 'CANCELLED', '任务已取消', '2026-08-25 13:35:05', '2026-08-25 13:35:25', '{\"batchNumber\":\"STEP_2092123575829008384\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (784, 'STEP_2092123878456430592', 'INS260825000175', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092123878456430592', 'CANCELLED', '任务已取消', '2026-08-25 13:36:17', '2026-08-25 13:38:26', '{\"batchNumber\":\"STEP_2092123878456430592\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (785, 'STEP_2092127747349549056', 'INS260825000176', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092127747349549056', 'CANCELLED', '任务已取消', '2026-08-25 13:51:40', '2026-08-25 14:33:54', '{\"batchNumber\":\"STEP_2092127747349549056\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', NULL, 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (786, 'STEP_2092140292240183296', 'INS260825000177', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092140292240183296', 'CANCELLED', '任务已取消', '2026-08-25 14:41:31', '2026-08-25 14:49:45', '{\"batchNumber\":\"STEP_2092140292240183296\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (787, 'STEP_2092142557093040128', 'INS260825000178', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092142557093040128', 'CANCELLED', '任务已取消', '2026-08-25 14:50:31', '2026-08-25 14:50:50', '{\"batchNumber\":\"STEP_2092142557093040128\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (788, 'STEP_2092144906519842816', 'INS260825000179', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092144906519842816', 'DONE', NULL, '2026-08-25 14:59:51', '2026-08-25 15:01:04', '{\"batchNumber\":\"STEP_2092144906519842816\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (789, 'STEP_2092153629921382400', 'INS260825000180', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092153629921382400', 'DONE', NULL, '2026-08-25 15:34:30', '2026-08-25 15:34:41', '{\"batchNumber\":\"STEP_2092153629921382400\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (790, 'STEP_2092155475675189248', 'INS260825000181', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092155475675189248', 'DONE', NULL, '2026-08-25 15:41:51', '2026-08-25 15:41:54', '{\"batchNumber\":\"STEP_2092155475675189248\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (791, 'STEP_2092155475738103808', 'INS260825000181', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092155475738103808', 'DONE', NULL, '2026-08-25 15:41:51', '2026-08-25 15:41:59', '{\"batchNumber\":\"STEP_2092155475738103808\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (792, 'STEP_2092156147552358400', 'INS260825000182', 1, 'LATENT', 'B01-01-32-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092156147552358400', 'DONE', NULL, '2026-08-25 15:44:31', '2026-08-25 15:44:35', '{\"batchNumber\":\"STEP_2092156147552358400\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-23-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (793, 'STEP_2092156147556552704', 'INS260825000182', 2, 'LATENT', 'B04-02-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092156147556552704', 'DONE', NULL, '2026-08-25 15:44:31', '2026-08-25 15:44:39', '{\"batchNumber\":\"STEP_2092156147556552704\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (794, 'STEP_2092156147556552705', 'INS260825000182', 3, 'CARRY', 'B01-01-32-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092156147556552705', 'DONE', NULL, '2026-08-25 15:44:31', '2026-08-25 15:44:44', '{\"batchNumber\":\"STEP_2092156147556552705\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (795, 'STEP_2092179257676664832', 'INS260825000183', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092179257676664832', 'DONE', NULL, '2026-08-25 17:16:21', '2026-08-25 17:16:25', '{\"batchNumber\":\"STEP_2092179257676664832\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);

-- ----------------------------
-- Table structure for t_wms_callback_retry
-- ----------------------------
DROP TABLE IF EXISTS `t_wms_callback_retry`;
CREATE TABLE `t_wms_callback_retry`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务编号',
  `task_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务状态: CREATED/EXECUTING/DONE/FAILED/CANCELLED',
  `payload_json` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '回调请求体JSON（仅含taskNo和status）',
  `retry_count` int(0) NOT NULL DEFAULT 0 COMMENT '已重试次数',
  `max_retries` int(0) NOT NULL DEFAULT 5 COMMENT '最大重试次数',
  `last_error` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '最近一次失败的错误信息',
  `retry_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT '重试状态: SENDING=发送中(占位), PENDING=待重试, SUCCESS=成功, ABANDONED=已放弃',
  `next_retry_time` datetime(0) NOT NULL COMMENT '下次重试时间',
  `create_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NOT NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_taskno_status`(`task_no`, `task_status`) USING BTREE,
  INDEX `idx_retry_status_next`(`retry_status`, `next_retry_time`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 59 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'WMS回调记录表(唯一键uk_taskno_status保证每个任务每状态只回调一次)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_wms_callback_retry
-- ----------------------------
INSERT INTO `t_wms_callback_retry` VALUES (12, 'WMS000017', 'CANCELLED', '{\"taskNo\":\"WMS000017\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B03-01-19-01\",\"toCode\":\"B04-02-18-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:8080 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: connect', 'ABANDONED', '2026-08-18 14:44:14', '2026-08-18 10:25:08', '2026-08-18 14:44:47');
INSERT INTO `t_wms_callback_retry` VALUES (13, 'INS260825000169', 'DONE', '{\"taskNo\":\"INS260825000169\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:13:50', '2026-08-25 13:13:50', '2026-08-25 13:13:52');
INSERT INTO `t_wms_callback_retry` VALUES (14, 'INS260825000170', 'CREATED', '{\"taskNo\":\"INS260825000170\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:20:40', '2026-08-25 13:20:40', '2026-08-25 13:20:41');
INSERT INTO `t_wms_callback_retry` VALUES (15, 'INS260825000170', 'EXECUTING', '{\"taskNo\":\"INS260825000170\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:20:40', '2026-08-25 13:20:40', '2026-08-25 13:20:41');
INSERT INTO `t_wms_callback_retry` VALUES (16, 'INS260825000170', 'CANCELLED', '{\"taskNo\":\"INS260825000170\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 2, 3, 'HTTP POST外部请求连接失败 SocketTimeoutException：Read timed out', 'SUCCESS', '2026-08-25 13:26:04', '2026-08-25 13:23:04', '2026-08-25 13:26:08');
INSERT INTO `t_wms_callback_retry` VALUES (17, 'INS260825000171', 'CREATED', '{\"taskNo\":\"INS260825000171\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 2, 3, 'HTTP POST外部请求连接失败 SocketTimeoutException：Read timed out', 'SUCCESS', '2026-08-25 13:26:37', '2026-08-25 13:23:51', '2026-08-25 13:26:39');
INSERT INTO `t_wms_callback_retry` VALUES (18, 'INS260825000171', 'EXECUTING', '{\"taskNo\":\"INS260825000171\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:23:52', '2026-08-25 13:23:52', '2026-08-25 13:23:57');
INSERT INTO `t_wms_callback_retry` VALUES (19, 'INS260825000171', 'CANCELLED', '{\"taskNo\":\"INS260825000171\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:25:58', '2026-08-25 13:25:58', '2026-08-25 13:25:59');
INSERT INTO `t_wms_callback_retry` VALUES (20, 'INS260825000172', 'CREATED', '{\"taskNo\":\"INS260825000172\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:27:36', '2026-08-25 13:27:36', '2026-08-25 13:27:36');
INSERT INTO `t_wms_callback_retry` VALUES (21, 'INS260825000172', 'EXECUTING', '{\"taskNo\":\"INS260825000172\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:27:36', '2026-08-25 13:27:36', '2026-08-25 13:27:37');
INSERT INTO `t_wms_callback_retry` VALUES (22, 'INS260825000172', 'CANCELLED', '{\"taskNo\":\"INS260825000172\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:28:52', '2026-08-25 13:28:52', '2026-08-25 13:28:54');
INSERT INTO `t_wms_callback_retry` VALUES (23, 'INS260825000173', 'CREATED', '{\"taskNo\":\"INS260825000173\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:33:09', '2026-08-25 13:33:09', '2026-08-25 13:33:10');
INSERT INTO `t_wms_callback_retry` VALUES (24, 'INS260825000173', 'EXECUTING', '{\"taskNo\":\"INS260825000173\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:33:09', '2026-08-25 13:33:09', '2026-08-25 13:33:10');
INSERT INTO `t_wms_callback_retry` VALUES (25, 'INS260825000173', 'CANCELLED', '{\"taskNo\":\"INS260825000173\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 1, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'SUCCESS', '2026-08-25 13:34:34', '2026-08-25 13:34:04', '2026-08-25 13:34:47');
INSERT INTO `t_wms_callback_retry` VALUES (26, 'INS260825000174', 'CREATED', '{\"taskNo\":\"INS260825000174\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:35:05', '2026-08-25 13:35:05', '2026-08-25 13:35:06');
INSERT INTO `t_wms_callback_retry` VALUES (27, 'INS260825000174', 'EXECUTING', '{\"taskNo\":\"INS260825000174\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:35:06', '2026-08-25 13:35:06', '2026-08-25 13:35:07');
INSERT INTO `t_wms_callback_retry` VALUES (28, 'INS260825000174', 'CANCELLED', '{\"taskNo\":\"INS260825000174\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:35:25', '2026-08-25 13:35:25', '2026-08-25 13:35:27');
INSERT INTO `t_wms_callback_retry` VALUES (29, 'INS260825000175', 'CREATED', '{\"taskNo\":\"INS260825000175\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 SocketTimeoutException：Read timed out', 'ABANDONED', '2026-08-25 13:39:21', '2026-08-25 13:36:17', '2026-08-25 13:39:25');
INSERT INTO `t_wms_callback_retry` VALUES (30, 'INS260825000175', 'EXECUTING', '{\"taskNo\":\"INS260825000175\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:36:18', '2026-08-25 13:36:18', '2026-08-25 13:36:24');
INSERT INTO `t_wms_callback_retry` VALUES (31, 'INS260825000175', 'CANCELLED', '{\"taskNo\":\"INS260825000175\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:38:26', '2026-08-25 13:38:26', '2026-08-25 13:38:27');
INSERT INTO `t_wms_callback_retry` VALUES (32, 'INS260825000176', 'CREATED', '{\"taskNo\":\"INS260825000176\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:51:40', '2026-08-25 13:51:40', '2026-08-25 13:51:41');
INSERT INTO `t_wms_callback_retry` VALUES (33, 'INS260825000176', 'EXECUTING', '{\"taskNo\":\"INS260825000176\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 13:51:40', '2026-08-25 13:51:40', '2026-08-25 13:51:41');
INSERT INTO `t_wms_callback_retry` VALUES (34, 'INS260825000176', 'CANCELLED', '{\"taskNo\":\"INS260825000176\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, '任务不存在', 'FAILED', '2026-08-25 14:33:54', '2026-08-25 14:33:54', '2026-08-25 14:33:55');
INSERT INTO `t_wms_callback_retry` VALUES (35, 'INS260825000177', 'CREATED', '{\"taskNo\":\"INS260825000177\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:41:31', '2026-08-25 14:41:31', '2026-08-25 14:41:32');
INSERT INTO `t_wms_callback_retry` VALUES (36, 'INS260825000177', 'EXECUTING', '{\"taskNo\":\"INS260825000177\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:41:31', '2026-08-25 14:41:31', '2026-08-25 14:41:32');
INSERT INTO `t_wms_callback_retry` VALUES (37, 'INS260825000177', 'CANCELLED', '{\"taskNo\":\"INS260825000177\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:49:45', '2026-08-25 14:49:45', '2026-08-25 14:49:47');
INSERT INTO `t_wms_callback_retry` VALUES (38, 'INS260825000178', 'CREATED', '{\"taskNo\":\"INS260825000178\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:50:31', '2026-08-25 14:50:31', '2026-08-25 14:50:32');
INSERT INTO `t_wms_callback_retry` VALUES (39, 'INS260825000178', 'EXECUTING', '{\"taskNo\":\"INS260825000178\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:50:31', '2026-08-25 14:50:31', '2026-08-25 14:50:32');
INSERT INTO `t_wms_callback_retry` VALUES (40, 'INS260825000178', 'CANCELLED', '{\"taskNo\":\"INS260825000178\",\"status\":\"CANCELLED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:50:50', '2026-08-25 14:50:50', '2026-08-25 14:50:52');
INSERT INTO `t_wms_callback_retry` VALUES (41, 'INS260825000179', 'CREATED', '{\"taskNo\":\"INS260825000179\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:59:51', '2026-08-25 14:59:51', '2026-08-25 14:59:52');
INSERT INTO `t_wms_callback_retry` VALUES (42, 'INS260825000179', 'EXECUTING', '{\"taskNo\":\"INS260825000179\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 14:59:51', '2026-08-25 14:59:51', '2026-08-25 14:59:53');
INSERT INTO `t_wms_callback_retry` VALUES (43, 'INS260825000179', 'DONE', '{\"taskNo\":\"INS260825000179\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:01:04', '2026-08-25 15:01:04', '2026-08-25 15:01:06');
INSERT INTO `t_wms_callback_retry` VALUES (44, 'INS260825000180', 'CREATED', '{\"taskNo\":\"INS260825000180\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:34:31', '2026-08-25 15:34:31', '2026-08-25 15:34:30');
INSERT INTO `t_wms_callback_retry` VALUES (45, 'INS260825000180', 'EXECUTING', '{\"taskNo\":\"INS260825000180\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:34:31', '2026-08-25 15:34:31', '2026-08-25 15:34:31');
INSERT INTO `t_wms_callback_retry` VALUES (46, 'INS260825000180', 'DONE', '{\"taskNo\":\"INS260825000180\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:34:41', '2026-08-25 15:34:41', '2026-08-25 15:34:43');
INSERT INTO `t_wms_callback_retry` VALUES (47, 'INS260825000181', 'CREATED', '{\"taskNo\":\"INS260825000181\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:41:51', '2026-08-25 15:41:51', '2026-08-25 15:41:51');
INSERT INTO `t_wms_callback_retry` VALUES (48, 'INS260825000181', 'EXECUTING', '{\"taskNo\":\"INS260825000181\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:41:51', '2026-08-25 15:41:51', '2026-08-25 15:41:51');
INSERT INTO `t_wms_callback_retry` VALUES (50, 'INS260825000181', 'DONE', '{\"taskNo\":\"INS260825000181\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:41:59', '2026-08-25 15:41:59', '2026-08-25 15:42:00');
INSERT INTO `t_wms_callback_retry` VALUES (51, 'INS260825000182', 'CREATED', '{\"taskNo\":\"INS260825000182\",\"status\":\"CREATED\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:44:31', '2026-08-25 15:44:31', '2026-08-25 15:44:31');
INSERT INTO `t_wms_callback_retry` VALUES (52, 'INS260825000182', 'EXECUTING', '{\"taskNo\":\"INS260825000182\",\"status\":\"EXECUTING\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:44:32', '2026-08-25 15:44:32', '2026-08-25 15:44:32');
INSERT INTO `t_wms_callback_retry` VALUES (55, 'INS260825000182', 'DONE', '{\"taskNo\":\"INS260825000182\",\"status\":\"DONE\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 15:44:44', '2026-08-25 15:44:44', '2026-08-25 15:44:45');
INSERT INTO `t_wms_callback_retry` VALUES (56, 'INS260825000183', 'CREATED', '{\"taskNo\":\"INS260825000183\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 17:16:21', '2026-08-25 17:16:21', '2026-08-25 17:16:21');
INSERT INTO `t_wms_callback_retry` VALUES (57, 'INS260825000183', 'EXECUTING', '{\"taskNo\":\"INS260825000183\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 17:16:21', '2026-08-25 17:16:21', '2026-08-25 17:16:21');
INSERT INTO `t_wms_callback_retry` VALUES (58, 'INS260825000183', 'DONE', '{\"taskNo\":\"INS260825000183\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-25 17:16:25', '2026-08-25 17:16:25', '2026-08-25 17:16:26');

-- ----------------------------
-- Table structure for t_zone_type
-- ----------------------------
DROP TABLE IF EXISTS `t_zone_type`;
CREATE TABLE `t_zone_type`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT,
  `zone_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域编码，如 INBOUND_BUFFER / LINE_SIDE_BUFFER',
  `zone_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域显示名称',
  `zone_category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '区域大类: BUFFER(缓存区) / DOCK(接驳位) / STORAGE(存储区)',
  `allowed_states` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FREE,HAS_RACK,HAS_RACK_GOODS,LOCKED' COMMENT '允许的状态列表(逗号分隔)',
  `sort_order` int(0) NULL DEFAULT 0 COMMENT '排序权重',
  `enabled` tinyint(1) NULL DEFAULT 1 COMMENT '是否启用',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0),
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0),
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_zone_code`(`zone_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 7 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位区域类型配置表' ROW_FORMAT = Dynamic;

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
 RETURNS int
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
 RETURNS int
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

-- ----------------------------
-- 存量数据升级：标准仓库场景更名为移动支架仓库
-- ----------------------------
UPDATE `t_scene_config`
SET `scene_name` = '移动支架仓库',
    `description` = '移动支架仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度'
WHERE `scene_code` = 'STANDARD';
