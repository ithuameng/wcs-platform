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

 Date: 03/09/2026 13:25:18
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
INSERT INTO `sequence` VALUES ('seq_auto_num', 17, 1);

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
) ENGINE = InnoDB AUTO_INCREMENT = 346 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口调用日志（WMS + RCS）' ROW_FORMAT = Dynamic;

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
INSERT INTO `t_api_log` VALUES (140, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000184\",\"fromCode\":\"B01-01-01-01\"}', '{\"error\":\"出库任务编排失败: 源位/目标位预锁失败: 源=B01-01-01-01(期望HAS_RACK_GOODS), 目标=B04-02-18-01(期望FREE)\"}', 0, '出库任务编排失败: 源位/目标位预锁失败: 源=B01-01-01-01(期望HAS_RACK_GOODS), 目标=B04-02-18-01(期望FREE)', 40, '2026-08-26 09:02:00');
INSERT INTO `t_api_log` VALUES (141, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000184\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000184\",\"taskNo\":\"INS260826000184\",\"taskType\":\"出库(含补空架)\",\"totalSteps\":3,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 62, '2026-08-26 09:02:50');
INSERT INTO `t_api_log` VALUES (142, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-26 09:23:31');
INSERT INTO `t_api_log` VALUES (143, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 5, '2026-08-26 09:23:34');
INSERT INTO `t_api_log` VALUES (144, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 09:23:36');
INSERT INTO `t_api_log` VALUES (145, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000184\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260826000184\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260826000184', 2, '2026-08-26 09:23:40');
INSERT INTO `t_api_log` VALUES (146, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 09:25:35');
INSERT INTO `t_api_log` VALUES (147, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B0317011\",\"taskNo\":\"INS260826000201\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"入库任务编排失败: 区间校验失败: B04-02-23-01→B0317011 与任务类型 入库 不匹配\"}', 0, '入库任务编排失败: 区间校验失败: B04-02-23-01→B0317011 与任务类型 入库 不匹配', 3, '2026-08-26 09:25:40');
INSERT INTO `t_api_log` VALUES (148, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 09:29:18');
INSERT INTO `t_api_log` VALUES (149, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000202\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000202\",\"taskNo\":\"INS260826000202\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 17, '2026-08-26 09:29:30');
INSERT INTO `t_api_log` VALUES (150, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 09:30:05');
INSERT INTO `t_api_log` VALUES (151, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000202\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: INS260826000202\"}', 0, '任务号重复，已存在执行中/待执行的任务: INS260826000202', 1, '2026-08-26 09:30:10');
INSERT INTO `t_api_log` VALUES (152, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000202\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000202\",\"taskNo\":\"INS260826000202\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 170, '2026-08-26 09:31:30');
INSERT INTO `t_api_log` VALUES (153, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000203\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000203\",\"taskNo\":\"INS260826000203\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 20, '2026-08-26 09:33:50');
INSERT INTO `t_api_log` VALUES (154, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000204\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000204\",\"taskNo\":\"INS260826000204\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 15, '2026-08-26 09:34:10');
INSERT INTO `t_api_log` VALUES (155, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000205\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000205\",\"taskNo\":\"INS260826000205\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 23, '2026-08-26 09:36:20');
INSERT INTO `t_api_log` VALUES (156, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000206\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000206\",\"taskNo\":\"INS260826000206\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 14, '2026-08-26 09:37:20');
INSERT INTO `t_api_log` VALUES (157, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000207\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000207\",\"taskNo\":\"INS260826000207\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 15, '2026-08-26 09:38:54');
INSERT INTO `t_api_log` VALUES (158, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000208\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000208\",\"taskNo\":\"INS260826000208\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 13, '2026-08-26 09:41:40');
INSERT INTO `t_api_log` VALUES (159, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000209\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000209\",\"taskNo\":\"INS260826000209\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 14, '2026-08-26 09:43:40');
INSERT INTO `t_api_log` VALUES (160, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000210\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000210\",\"taskNo\":\"INS260826000210\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 11, '2026-08-26 09:48:10');
INSERT INTO `t_api_log` VALUES (161, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000211\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000211\",\"taskNo\":\"INS260826000211\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 15, '2026-08-26 09:50:50');
INSERT INTO `t_api_log` VALUES (162, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000212\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000212\",\"taskNo\":\"INS260826000212\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 12, '2026-08-26 09:52:20');
INSERT INTO `t_api_log` VALUES (163, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000213\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000213\",\"taskNo\":\"INS260826000213\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 11, '2026-08-26 09:54:30');
INSERT INTO `t_api_log` VALUES (164, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000214\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000214\",\"taskNo\":\"INS260826000214\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-19-01\"}', 1, NULL, 14, '2026-08-26 09:55:10');
INSERT INTO `t_api_log` VALUES (165, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000215\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000215\",\"taskNo\":\"INS260826000215\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-19-01\"}', 1, NULL, 12, '2026-08-26 09:57:00');
INSERT INTO `t_api_log` VALUES (166, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000216\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000216\",\"taskNo\":\"INS260826000216\",\"taskType\":\"出库\",\"totalSteps\":2,\"toCode\":\"B04-02-19-01\"}', 1, NULL, 12, '2026-08-26 09:58:00');
INSERT INTO `t_api_log` VALUES (167, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-19-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 7, '2026-08-26 10:02:51');
INSERT INTO `t_api_log` VALUES (168, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 2, '2026-08-26 10:03:28');
INSERT INTO `t_api_log` VALUES (169, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 0, '2026-08-26 10:03:34');
INSERT INTO `t_api_log` VALUES (170, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 1, '2026-08-26 10:03:38');
INSERT INTO `t_api_log` VALUES (171, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-19-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 0, '2026-08-26 10:03:40');
INSERT INTO `t_api_log` VALUES (172, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-19-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 3, '2026-08-26 10:03:54');
INSERT INTO `t_api_log` VALUES (173, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 10:08:00');
INSERT INTO `t_api_log` VALUES (174, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000217\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000217\",\"taskNo\":\"INS260826000217\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 13, '2026-08-26 10:14:34');
INSERT INTO `t_api_log` VALUES (175, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000218\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000218\",\"taskNo\":\"INS260826000218\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 12, '2026-08-26 10:25:50');
INSERT INTO `t_api_log` VALUES (176, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000219\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000219\",\"taskNo\":\"INS260826000219\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 8, '2026-08-26 10:32:10');
INSERT INTO `t_api_log` VALUES (177, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000220\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260826000220\",\"taskNo\":\"INS260826000220\",\"taskType\":\"出库(含补空架)\",\"totalSteps\":3,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 16, '2026-08-26 10:44:10');
INSERT INTO `t_api_log` VALUES (178, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 2, '2026-08-26 10:44:33');
INSERT INTO `t_api_log` VALUES (179, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 7, '2026-08-26 10:47:35');
INSERT INTO `t_api_log` VALUES (180, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 1, '2026-08-26 10:47:41');
INSERT INTO `t_api_log` VALUES (181, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-24-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 4, '2026-08-26 10:47:45');
INSERT INTO `t_api_log` VALUES (182, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 7, '2026-08-26 10:47:55');
INSERT INTO `t_api_log` VALUES (183, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000221\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260826000221\",\"taskNo\":\"INS260826000221\",\"taskType\":\"入库\",\"totalSteps\":2}', 1, NULL, 28, '2026-08-26 10:48:10');
INSERT INTO `t_api_log` VALUES (184, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B0317011\",\"taskNo\":\"INS260826000222\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"入库任务编排失败: 区间校验失败: B04-02-24-01→B0317011 与任务类型 入库 不匹配\"}', 0, '入库任务编排失败: 区间校验失败: B04-02-24-01→B0317011 与任务类型 入库 不匹配', 5, '2026-08-26 10:48:10');
INSERT INTO `t_api_log` VALUES (185, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 5, '2026-08-26 10:55:10');
INSERT INTO `t_api_log` VALUES (186, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"空架绑定成功\",\"positionCode\":\"B04-02-24-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 5, '2026-08-26 10:55:11');
INSERT INTO `t_api_log` VALUES (187, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 10:55:16');
INSERT INTO `t_api_log` VALUES (188, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 10:55:21');
INSERT INTO `t_api_log` VALUES (189, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000223\",\"taskNo\":\"INS260826000223\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 7, '2026-08-26 10:56:20');
INSERT INTO `t_api_log` VALUES (190, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B0317011\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"入库目标位置不存在: B0317011\"}', 0, '入库目标位置不存在: B0317011', 2, '2026-08-26 10:56:20');
INSERT INTO `t_api_log` VALUES (191, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: INS260826000223\"}', 0, '任务号重复，已存在执行中/蓄单池中: INS260826000223', 0, '2026-08-26 10:58:20');
INSERT INTO `t_api_log` VALUES (192, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000224\",\"taskNo\":\"INS260826000224\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 3, '2026-08-26 10:58:20');
INSERT INTO `t_api_log` VALUES (193, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 10:59:30');
INSERT INTO `t_api_log` VALUES (194, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 10:59:34');
INSERT INTO `t_api_log` VALUES (195, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: INS260826000223\"}', 0, '任务号重复，已存在执行中/蓄单池中: INS260826000223', 1, '2026-08-26 10:59:50');
INSERT INTO `t_api_log` VALUES (196, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: INS260826000224\"}', 0, '任务号重复，已存在执行中/蓄单池中: INS260826000224', 1, '2026-08-26 10:59:50');
INSERT INTO `t_api_log` VALUES (197, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:00:32');
INSERT INTO `t_api_log` VALUES (198, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:00:37');
INSERT INTO `t_api_log` VALUES (199, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000223\",\"taskNo\":\"INS260826000223\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 25, '2026-08-26 11:02:50');
INSERT INTO `t_api_log` VALUES (200, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000224\",\"taskNo\":\"INS260826000224\",\"aisleCode\":\"01\",\"poolSize\":2}', 1, NULL, 7, '2026-08-26 11:02:50');
INSERT INTO `t_api_log` VALUES (201, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 11:06:11');
INSERT INTO `t_api_log` VALUES (202, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:06:13');
INSERT INTO `t_api_log` VALUES (203, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: INS260826000223\"}', 0, '任务号重复，已存在执行中/蓄单池中: INS260826000223', 0, '2026-08-26 11:06:30');
INSERT INTO `t_api_log` VALUES (204, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: INS260826000224\"}', 0, '任务号重复，已存在执行中/蓄单池中: INS260826000224', 1, '2026-08-26 11:06:30');
INSERT INTO `t_api_log` VALUES (205, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000223\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000223\",\"taskNo\":\"INS260826000223\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 16, '2026-08-26 11:12:10');
INSERT INTO `t_api_log` VALUES (206, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000224\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000224\",\"taskNo\":\"INS260826000224\",\"aisleCode\":\"01\",\"poolSize\":2}', 1, NULL, 4, '2026-08-26 11:12:10');
INSERT INTO `t_api_log` VALUES (207, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:14:11');
INSERT INTO `t_api_log` VALUES (208, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:14:16');
INSERT INTO `t_api_log` VALUES (209, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000251\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000251\",\"taskNo\":\"INS260826000251\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 4, '2026-08-26 11:14:30');
INSERT INTO `t_api_log` VALUES (210, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000252\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000252\",\"taskNo\":\"INS260826000252\",\"aisleCode\":\"01\",\"poolSize\":2}', 1, NULL, 4, '2026-08-26 11:14:30');
INSERT INTO `t_api_log` VALUES (211, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000253\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库订单已入蓄单池: INS260826000253\",\"taskNo\":\"INS260826000253\",\"toCode\":\"B04-02-18-01\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 4, '2026-08-26 11:19:00');
INSERT INTO `t_api_log` VALUES (212, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000254\",\"fromCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"出库订单已入蓄单池: INS260826000254\",\"taskNo\":\"INS260826000254\",\"toCode\":\"B04-02-19-01\",\"aisleCode\":\"01\",\"poolSize\":2}', 1, NULL, 3, '2026-08-26 11:19:00');
INSERT INTO `t_api_log` VALUES (213, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 4, '2026-08-26 11:20:11');
INSERT INTO `t_api_log` VALUES (214, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000255\",\"fromCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000255\",\"taskNo\":\"INS260826000255\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 3, '2026-08-26 11:20:30');
INSERT INTO `t_api_log` VALUES (215, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000256\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库订单已入蓄单池: INS260826000256\",\"taskNo\":\"INS260826000256\",\"toCode\":\"B04-02-18-01\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 6, '2026-08-26 11:24:50');
INSERT INTO `t_api_log` VALUES (216, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"HAS_RACK\"}', 1, NULL, 2, '2026-08-26 11:26:15');
INSERT INTO `t_api_log` VALUES (217, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 11:32:12');
INSERT INTO `t_api_log` VALUES (218, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000257\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000257\",\"taskNo\":\"INS260826000257\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 3, '2026-08-26 11:32:20');
INSERT INTO `t_api_log` VALUES (219, '/api/wms/tasks/outbound', '接收出库任务', '{\"toCode\":\"B04-02-18-01\",\"taskNo\":\"INS260826000258\",\"fromCode\":\"B01-01-01-01\"}', '{\"error\":\"出库任务目标位置校验失败: WMS 指定目标位置状态不符合: B04-02-18-01 期望=FREE 实际=HAS_RACK lockedBy=null\"}', 0, '出库任务目标位置校验失败: WMS 指定目标位置状态不符合: B04-02-18-01 期望=FREE 实际=HAS_RACK lockedBy=null', 3, '2026-08-26 11:38:20');
INSERT INTO `t_api_log` VALUES (220, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000258\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库订单已入蓄单池: INS260826000258\",\"taskNo\":\"INS260826000258\",\"toCode\":\"B04-02-19-01\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 5, '2026-08-26 12:21:10');
INSERT INTO `t_api_log` VALUES (221, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000259\",\"fromCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000259\",\"taskNo\":\"INS260826000259\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 3, '2026-08-26 12:22:20');
INSERT INTO `t_api_log` VALUES (222, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260826000260\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库订单已入蓄单池: INS260826000260\",\"taskNo\":\"INS260826000260\",\"toCode\":\"B04-02-19-01\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 5, '2026-08-26 12:24:10');
INSERT INTO `t_api_log` VALUES (223, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260826000261\",\"fromCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"入库订单已入蓄单池: INS260826000261\",\"taskNo\":\"INS260826000261\",\"aisleCode\":\"01\",\"poolSize\":1}', 1, NULL, 3, '2026-08-26 12:26:00');
INSERT INTO `t_api_log` VALUES (224, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260826000262\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"移库任务已下发: INS260826000262\",\"taskNo\":\"INS260826000262\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 14, '2026-08-26 12:35:40');
INSERT INTO `t_api_log` VALUES (225, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 3, '2026-08-26 13:52:25');
INSERT INTO `t_api_log` VALUES (226, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-26 14:01:24');
INSERT INTO `t_api_log` VALUES (227, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-26 14:02:00');
INSERT INTO `t_api_log` VALUES (228, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 30, '2026-08-26 14:11:03');
INSERT INTO `t_api_log` VALUES (229, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-26 14:13:37');
INSERT INTO `t_api_log` VALUES (230, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-26 14:13:41');
INSERT INTO `t_api_log` VALUES (231, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 4, '2026-08-26 14:13:48');
INSERT INTO `t_api_log` VALUES (232, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-26 14:14:16');
INSERT INTO `t_api_log` VALUES (233, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-26 14:14:21');
INSERT INTO `t_api_log` VALUES (234, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 92, '2026-08-31 09:19:47');
INSERT INTO `t_api_log` VALUES (235, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000263\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000263\",\"taskNo\":\"INS260831000263\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 152, '2026-08-31 09:20:00');
INSERT INTO `t_api_log` VALUES (236, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 09:28:25');
INSERT INTO `t_api_log` VALUES (237, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000264\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000264\",\"taskNo\":\"INS260831000264\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 11, '2026-08-31 09:28:30');
INSERT INTO `t_api_log` VALUES (238, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 09:49:14');
INSERT INTO `t_api_log` VALUES (239, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B01-01-01-01\",\"currentState\":\"FREE\"}', 1, NULL, 3, '2026-08-31 09:50:31');
INSERT INTO `t_api_log` VALUES (240, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 09:51:23');
INSERT INTO `t_api_log` VALUES (241, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-02\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 09:53:25');
INSERT INTO `t_api_log` VALUES (242, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 09:55:11');
INSERT INTO `t_api_log` VALUES (243, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000265\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000265\",\"taskNo\":\"INS260831000265\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 8, '2026-08-31 09:55:20');
INSERT INTO `t_api_log` VALUES (244, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260831000266\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"移库任务已下发: INS260831000266\",\"taskNo\":\"INS260831000266\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 11, '2026-08-31 09:56:50');
INSERT INTO `t_api_log` VALUES (245, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B01-01-01-02\",\"currentState\":\"FREE\"}', 1, NULL, 2, '2026-08-31 09:57:15');
INSERT INTO `t_api_log` VALUES (246, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 09:57:15');
INSERT INTO `t_api_log` VALUES (247, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000267\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000267\",\"taskNo\":\"INS260831000267\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 10, '2026-08-31 09:58:20');
INSERT INTO `t_api_log` VALUES (248, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000268\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000268\",\"taskNo\":\"INS260831000268\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 7, '2026-08-31 09:58:50');
INSERT INTO `t_api_log` VALUES (249, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 10:01:03');
INSERT INTO `t_api_log` VALUES (250, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 10:01:08');
INSERT INTO `t_api_log` VALUES (251, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 10:01:11');
INSERT INTO `t_api_log` VALUES (252, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 10:01:13');
INSERT INTO `t_api_log` VALUES (253, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 2, '2026-08-31 10:01:14');
INSERT INTO `t_api_log` VALUES (254, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 10:01:18');
INSERT INTO `t_api_log` VALUES (255, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 10:01:20');
INSERT INTO `t_api_log` VALUES (256, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"error\":\"绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B01-01-01-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 10:01:32');
INSERT INTO `t_api_log` VALUES (257, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B01-01-01-01\",\"currentState\":\"FREE\"}', 1, NULL, 3, '2026-08-31 10:06:38');
INSERT INTO `t_api_log` VALUES (258, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-31 10:07:52');
INSERT INTO `t_api_log` VALUES (259, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000269\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000269\",\"taskNo\":\"INS260831000269\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 13, '2026-08-31 10:08:00');
INSERT INTO `t_api_log` VALUES (260, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000270\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000270\",\"taskNo\":\"INS260831000270\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 64, '2026-08-31 10:15:10');
INSERT INTO `t_api_log` VALUES (261, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260831000270\"}', '{\"success\":true,\"message\":\"任务已取消: INS260831000270\",\"taskNo\":\"INS260831000270\",\"rcsResult\":\"accepted\",\"removedSteps\":0,\"rolledBackPositions\":2}', 1, NULL, 13, '2026-08-31 10:24:21');
INSERT INTO `t_api_log` VALUES (262, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000271\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000271\",\"taskNo\":\"INS260831000271\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 13, '2026-08-31 10:28:50');
INSERT INTO `t_api_log` VALUES (263, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000272\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000272\",\"taskNo\":\"INS260831000272\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 10, '2026-08-31 10:30:20');
INSERT INTO `t_api_log` VALUES (264, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260831000272\"}', '{\"success\":true,\"message\":\"任务已取消: INS260831000272\",\"taskNo\":\"INS260831000272\",\"rcsResult\":\"accepted\",\"removedSteps\":0,\"rolledBackPositions\":2}', 1, NULL, 10, '2026-08-31 10:30:29');
INSERT INTO `t_api_log` VALUES (265, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000273\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000273\",\"taskNo\":\"INS260831000273\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 8, '2026-08-31 10:30:40');
INSERT INTO `t_api_log` VALUES (266, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260831000274\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"移库任务已下发: INS260831000274\",\"taskNo\":\"INS260831000274\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 10, '2026-08-31 10:37:10');
INSERT INTO `t_api_log` VALUES (267, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B01-01-01-02\",\"currentState\":\"FREE\"}', 1, NULL, 3, '2026-08-31 10:37:37');
INSERT INTO `t_api_log` VALUES (268, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 10:37:37');
INSERT INTO `t_api_log` VALUES (269, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000275\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000275\",\"taskNo\":\"INS260831000275\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 15, '2026-08-31 10:41:30');
INSERT INTO `t_api_log` VALUES (270, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"FREE\"}', 1, NULL, 4, '2026-08-31 10:41:39');
INSERT INTO `t_api_log` VALUES (271, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 11:01:57');
INSERT INTO `t_api_log` VALUES (272, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000276\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000276\",\"taskNo\":\"INS260831000276\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 11, '2026-08-31 11:02:00');
INSERT INTO `t_api_log` VALUES (273, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000277\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000277\",\"taskNo\":\"INS260831000277\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 16, '2026-08-31 11:06:10');
INSERT INTO `t_api_log` VALUES (274, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000278\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000278\",\"taskNo\":\"INS260831000278\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 7, '2026-08-31 11:10:10');
INSERT INTO `t_api_log` VALUES (275, '/api/wms/tasks/outbound', '接收出库任务', '{\"toCode\":\"B04-02-18-01\",\"taskNo\":\"INS260831000279\",\"fromCode\":\"B01-01-01-01\"}', '{\"error\":\"出库任务编排失败: 源位/目标位预锁失败: 源=B01-01-01-01(期望HAS_RACK_GOODS), 目标=B04-02-18-01(期望FREE)\"}', 0, '出库任务编排失败: 源位/目标位预锁失败: 源=B01-01-01-01(期望HAS_RACK_GOODS), 目标=B04-02-18-01(期望FREE)', 19, '2026-08-31 12:41:20');
INSERT INTO `t_api_log` VALUES (276, '/api/wms/tasks/cancel', '取消任务', '{\"taskNo\":\"INS260831000279\"}', '{\"success\":false,\"message\":\"任务不存在: INS260831000279\",\"taskNo\":\"INS260831000279\"}', 1, NULL, 1, '2026-08-31 12:41:48');
INSERT INTO `t_api_log` VALUES (277, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"positionCode\":\"B01-01-01-01\",\"zoneCode\":\"STORAGE\",\"zoneType\":\"STORAGE\",\"zoneDesc\":\"存储区\",\"state\":\"HAS_RACK_GOODS\",\"stateDesc\":\"空架有货\",\"aisleCode\":\"01\",\"rowNo\":1,\"columnNo\":1,\"layerNo\":1,\"lockedAt\":0,\"palletCode\":\"250207000378\"}', 1, NULL, 3, '2026-08-31 12:50:02');
INSERT INTO `t_api_log` VALUES (278, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"positionCode\":\"B01-01-01-01\",\"zoneCode\":\"STORAGE\",\"zoneType\":\"STORAGE\",\"zoneDesc\":\"存储区\",\"state\":\"HAS_RACK_GOODS\",\"stateDesc\":\"空架有货\",\"aisleCode\":\"01\",\"rowNo\":1,\"columnNo\":1,\"layerNo\":1,\"lockedAt\":0,\"palletCode\":\"250207000378\"}', 1, NULL, 0, '2026-08-31 12:50:18');
INSERT INTO `t_api_log` VALUES (279, '/api/wms/positions/state', 'positionState', 'INBOUND_BUFFER', '{\"success\":true,\"message\":\"查询成功\",\"zoneCode\":\"INBOUND_BUFFER\",\"count\":10,\"positions\":[{\"positionCode\":\"B04-02-23-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":23,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-24-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":24,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-25-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":25,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-26-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":26,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-27-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":27,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-28-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":28,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-29-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":29,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-30-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":30,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-31-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":31,\"layerNo\":1,\"lockedAt\":0},{\"positionCode\":\"B04-02-32-01\",\"zoneCode\":\"INBOUND_BUFFER\",\"zoneType\":\"INBOUND_BUFFER\",\"zoneDesc\":\"入库缓存区\",\"state\":\"FREE\",\"stateDesc\":\"空闲无空架\",\"aisleCode\":\"04\",\"rowNo\":2,\"columnNo\":32,\"layerNo\":1,\"lockedAt\":0}]}', 1, NULL, 3, '2026-08-31 12:50:24');
INSERT INTO `t_api_log` VALUES (280, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"positionCode\":\"B01-01-01-01\",\"zoneCode\":\"STORAGE\",\"zoneType\":\"STORAGE\",\"zoneDesc\":\"存储区\",\"state\":\"HAS_RACK_GOODS\",\"stateDesc\":\"空架有货\",\"aisleCode\":\"01\",\"rowNo\":1,\"columnNo\":1,\"layerNo\":1,\"lockedAt\":0,\"palletCode\":\"250207000378\"}', 1, NULL, 1, '2026-08-31 12:50:42');
INSERT INTO `t_api_log` VALUES (281, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"positionCode\":\"B01-01-01-01\",\"zoneCode\":\"STORAGE\",\"zoneType\":\"STORAGE\",\"zoneDesc\":\"存储区\",\"state\":\"HAS_RACK_GOODS\",\"stateDesc\":\"空架有货\",\"aisleCode\":\"01\",\"rowNo\":1,\"columnNo\":1,\"layerNo\":1,\"lockedAt\":0,\"palletCode\":\"250207000378\"}', 1, NULL, 0, '2026-08-31 12:57:26');
INSERT INTO `t_api_log` VALUES (282, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"positionCode\":\"B01-01-01-01\",\"zoneCode\":\"STORAGE\",\"zoneType\":\"STORAGE\",\"zoneDesc\":\"存储区\",\"state\":\"HAS_RACK_GOODS\",\"stateDesc\":\"空架有货\",\"aisleCode\":\"01\",\"rowNo\":1,\"columnNo\":1,\"layerNo\":1,\"lockedAt\":0,\"palletCode\":\"250207000378\"}', 1, NULL, 0, '2026-08-31 12:57:27');
INSERT INTO `t_api_log` VALUES (283, '/api/wms/positions/state', 'positionState', 'B01-01-01-01', '{\"success\":true,\"message\":\"查询成功\",\"state\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-31 12:57:44');
INSERT INTO `t_api_log` VALUES (284, '/api/wms/tasks/outbound', '接收出库任务', '{\"toCode\":\"B04-02-18-01\",\"taskNo\":\"INS260831000279\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000279\",\"taskNo\":\"INS260831000279\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 57, '2026-08-31 13:20:30');
INSERT INTO `t_api_log` VALUES (285, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000280\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000280\",\"taskNo\":\"INS260831000280\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 9, '2026-08-31 13:21:30');
INSERT INTO `t_api_log` VALUES (286, '/api/wms/tasks/outbound', '接收出库任务', '{\"toCode\":\"B04-02-20-01\",\"taskNo\":\"INS260831000281\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000281\",\"taskNo\":\"INS260831000281\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-20-01\"}', 1, NULL, 14, '2026-08-31 13:22:30');
INSERT INTO `t_api_log` VALUES (287, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000282\",\"fromCode\":\"B04-02-20-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000282\",\"taskNo\":\"INS260831000282\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 9, '2026-08-31 13:22:50');
INSERT INTO `t_api_log` VALUES (288, '/api/wms/tasks/outbound', '接收出库任务', '{\"toCode\":\"B04-02-19-01\",\"taskNo\":\"INS260831000283\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000283\",\"taskNo\":\"INS260831000283\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-19-01\"}', 1, NULL, 8, '2026-08-31 13:23:50');
INSERT INTO `t_api_log` VALUES (289, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000284\",\"fromCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000284\",\"taskNo\":\"INS260831000284\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 8, '2026-08-31 13:24:10');
INSERT INTO `t_api_log` VALUES (290, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000285\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000285\",\"taskNo\":\"INS260831000285\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 10, '2026-08-31 13:24:40');
INSERT INTO `t_api_log` VALUES (291, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"FREE\"}', 1, NULL, 2, '2026-08-31 13:24:51');
INSERT INTO `t_api_log` VALUES (292, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B01-01-01-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 13:34:23');
INSERT INTO `t_api_log` VALUES (293, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 13:39:56');
INSERT INTO `t_api_log` VALUES (294, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 13:40:08');
INSERT INTO `t_api_log` VALUES (295, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 13:40:19');
INSERT INTO `t_api_log` VALUES (296, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260831000286\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000286\",\"taskNo\":\"INS260831000286\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 11, '2026-08-31 13:40:30');
INSERT INTO `t_api_log` VALUES (297, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000287\",\"fromCode\":\"B04-02-23-01\"}', '{\"error\":\"出库任务编排失败: 出库源位区域不允许: B04-02-23-01 (实际=INBOUND_BUFFER, 允许=STORAGE)\"}', 0, '出库任务编排失败: 出库源位区域不允许: B04-02-23-01 (实际=INBOUND_BUFFER, 允许=STORAGE)', 34, '2026-08-31 14:58:30');
INSERT INTO `t_api_log` VALUES (298, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000288\",\"fromCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000288\",\"taskNo\":\"INS260831000288\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 91, '2026-08-31 14:58:30');
INSERT INTO `t_api_log` VALUES (299, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-31 15:03:24');
INSERT INTO `t_api_log` VALUES (300, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 15:03:25');
INSERT INTO `t_api_log` VALUES (301, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-23-01\",\"currentState\":\"FREE\"}', 1, NULL, 3, '2026-08-31 15:04:10');
INSERT INTO `t_api_log` VALUES (302, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"S0000042\"}', '{\"error\":\"绑定失败: 仓位 S0000042 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 S0000042 不存在或状态不是 HAS_RACK', 0, '2026-08-31 15:25:46');
INSERT INTO `t_api_log` VALUES (303, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-25-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-25-01\",\"palletCode\":\"250207000409\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-08-31 15:26:50');
INSERT INTO `t_api_log` VALUES (304, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000409\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 20, '2026-08-31 16:46:35');
INSERT INTO `t_api_log` VALUES (305, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 16:48:08');
INSERT INTO `t_api_log` VALUES (306, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 16:48:26');
INSERT INTO `t_api_log` VALUES (307, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 16:48:30');
INSERT INTO `t_api_log` VALUES (308, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 16:48:34');
INSERT INTO `t_api_log` VALUES (309, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000409\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 1, '2026-08-31 16:48:37');
INSERT INTO `t_api_log` VALUES (310, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000289\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000289\",\"taskNo\":\"INS260831000289\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 117, '2026-08-31 16:49:50');
INSERT INTO `t_api_log` VALUES (311, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"解绑失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 2, '2026-08-31 16:54:49');
INSERT INTO `t_api_log` VALUES (312, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-08-31 16:55:24');
INSERT INTO `t_api_log` VALUES (313, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 16:56:01');
INSERT INTO `t_api_log` VALUES (314, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 16:56:05');
INSERT INTO `t_api_log` VALUES (315, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-24-01\",\"currentState\":\"FREE\"}', 1, NULL, 4, '2026-08-31 16:56:10');
INSERT INTO `t_api_log` VALUES (316, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000290\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-24-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-24-01(期望HAS_RACK_GOODS), 目标=B01-01-01-01(期望FREE)', 5, '2026-08-31 16:56:10');
INSERT INTO `t_api_log` VALUES (317, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-23-01 不存在或状态不是 HAS_RACK', 0, '2026-08-31 16:56:23');
INSERT INTO `t_api_log` VALUES (318, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000290\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000290\",\"taskNo\":\"INS260831000290\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 21, '2026-08-31 16:58:50');
INSERT INTO `t_api_log` VALUES (319, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000379\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 16:59:47');
INSERT INTO `t_api_log` VALUES (320, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260831000291\",\"fromCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000291\",\"taskNo\":\"INS260831000291\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 9, '2026-08-31 17:00:00');
INSERT INTO `t_api_log` VALUES (321, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000292\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000292\",\"taskNo\":\"INS260831000292\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 13, '2026-08-31 17:00:50');
INSERT INTO `t_api_log` VALUES (322, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"INS260831000293\",\"fromCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260831000293\",\"taskNo\":\"INS260831000293\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-19-01\"}', 1, NULL, 9, '2026-08-31 17:00:50');
INSERT INTO `t_api_log` VALUES (323, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-18-01\",\"currentState\":\"FREE\"}', 1, NULL, 2, '2026-08-31 17:01:14');
INSERT INTO `t_api_log` VALUES (324, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"250207000379\",\"positionCode\":\"B04-02-19-01\"}', '{\"success\":true,\"message\":\"托盘解绑成功\",\"positionCode\":\"B04-02-19-01\",\"currentState\":\"FREE\"}', 1, NULL, 2, '2026-08-31 17:01:14');
INSERT INTO `t_api_log` VALUES (325, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-08-31 17:01:44');
INSERT INTO `t_api_log` VALUES (326, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260831000294\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260831000294\",\"taskNo\":\"INS260831000294\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 7, '2026-08-31 17:01:50');
INSERT INTO `t_api_log` VALUES (327, '/api/wms/tasks', 'createTask', '{\"taskNo\":\"WMS000001\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\",\"maxHeight\":\"1\"}', '{\"success\":true,\"message\":\"入库任务已下发: WMS000001\",\"taskNo\":\"WMS000001\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 71, '2026-09-01 08:10:23');
INSERT INTO `t_api_log` VALUES (328, '/api/wms/tasks', 'createTask', '{\"taskNo\":\"WMS000002\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-01\",\"maxHeight\":\"1\"}', '{\"error\":\"流向校验失败: 源位置与目标位置相同，任务无意义: B01-01-01-01\"}', 0, '流向校验失败: 源位置与目标位置相同，任务无意义: B01-01-01-01', 1, '2026-09-01 08:10:44');
INSERT INTO `t_api_log` VALUES (329, '/api/wms/tasks', 'createTask', '{\"taskNo\":\"WMS000002\",\"fromCode\":\"B01-01-01-01\",\"maxHeight\":\"1\"}', '{\"success\":true,\"message\":\"出库任务已下发: WMS000002\",\"taskNo\":\"WMS000002\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 18, '2026-09-01 08:10:48');
INSERT INTO `t_api_log` VALUES (330, '/api/wms/tasks', 'createTask', '{\"taskNo\":\"WMS000003\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\",\"maxHeight\":\"1\"}', '{\"success\":true,\"message\":\"入库任务已下发: WMS000003\",\"taskNo\":\"WMS000003\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 11, '2026-09-01 08:11:17');
INSERT INTO `t_api_log` VALUES (331, '/api/wms/tasks', 'createTask', '{\"taskNo\":\"WMS000004\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-02-01\",\"maxHeight\":\"1\"}', '{\"success\":true,\"message\":\"移库任务已下发: WMS000004\",\"taskNo\":\"WMS000004\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 13, '2026-09-01 08:11:34');
INSERT INTO `t_api_log` VALUES (332, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000378\",\"positionCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-23-01\",\"palletCode\":\"250207000378\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 51, '2026-09-01 08:54:52');
INSERT INTO `t_api_log` VALUES (333, '/api/wms/tasks', 'createTask', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260901000295\",\"fromCode\":\"B04-02-23-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260901000295\",\"taskNo\":\"INS260901000295\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 32, '2026-09-01 08:55:30');
INSERT INTO `t_api_log` VALUES (334, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260901000296\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"移库任务已下发: INS260901000296\",\"taskNo\":\"INS260901000296\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 69, '2026-09-01 08:58:10');
INSERT INTO `t_api_log` VALUES (335, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260901000297\",\"fromCode\":\"B01-01-01-02\"}', '{\"success\":true,\"message\":\"移库任务已下发: INS260901000297\",\"taskNo\":\"INS260901000297\",\"taskType\":\"移库\",\"totalSteps\":1}', 1, NULL, 12, '2026-09-01 08:58:30');
INSERT INTO `t_api_log` VALUES (336, '/api/wms/tasks', '接收搬运任务', '{\"taskNo\":\"INS260901000298\",\"fromCode\":\"B01-01-01-01\"}', '{\"success\":true,\"message\":\"出库任务已下发: INS260901000298\",\"taskNo\":\"INS260901000298\",\"taskType\":\"出库(直接搬运)\",\"totalSteps\":1,\"toCode\":\"B04-02-18-01\"}', 1, NULL, 14, '2026-09-01 09:00:10');
INSERT INTO `t_api_log` VALUES (337, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260901000299\",\"fromCode\":\"B04-02-18-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260901000299\",\"taskNo\":\"INS260901000299\",\"taskType\":\"余料回库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 10, '2026-09-01 09:00:50');
INSERT INTO `t_api_log` VALUES (338, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000437\",\"positionCode\":\"B04-02-25-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-25-01\",\"palletCode\":\"250207000437\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 5, '2026-09-01 10:12:35');
INSERT INTO `t_api_log` VALUES (339, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260901000300\",\"fromCode\":\"B04-02-25-01\"}', '{\"error\":\"入库任务编排失败: [FixedDockInboundStrategy] 巷道 01 排 1 无 HAS_RACK 固定支架可用（不可跨排）\"}', 0, '入库任务编排失败: [FixedDockInboundStrategy] 巷道 01 排 1 无 HAS_RACK 固定支架可用（不可跨排）', 21, '2026-09-01 10:13:50');
INSERT INTO `t_api_log` VALUES (340, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000396\",\"positionCode\":\"B04-02-24-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-24-01\",\"palletCode\":\"250207000396\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 5, '2026-09-01 10:50:32');
INSERT INTO `t_api_log` VALUES (341, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000396\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 1, '2026-09-01 10:51:11');
INSERT INTO `t_api_log` VALUES (342, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000397\",\"positionCode\":\"B04-02-24-01\"}', '{\"error\":\"绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK\"}', 0, '绑定失败: 仓位 B04-02-24-01 不存在或状态不是 HAS_RACK', 0, '2026-09-01 10:51:20');
INSERT INTO `t_api_log` VALUES (343, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"250207000397\",\"positionCode\":\"B04-02-25-01\"}', '{\"success\":true,\"message\":\"托盘绑定成功\",\"positionCode\":\"B04-02-25-01\",\"palletCode\":\"250207000397\",\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-09-01 10:51:25');
INSERT INTO `t_api_log` VALUES (344, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-01\",\"taskNo\":\"INS260901000301\",\"fromCode\":\"B04-02-25-01\"}', '{\"success\":true,\"message\":\"入库任务已下发: INS260901000301\",\"taskNo\":\"INS260901000301\",\"taskType\":\"入库(直接搬运)\",\"totalSteps\":1}', 1, NULL, 30, '2026-09-01 10:51:30');
INSERT INTO `t_api_log` VALUES (345, '/api/wms/tasks', '接收搬运任务', '{\"toCode\":\"B01-01-01-02\",\"taskNo\":\"INS260901000302\",\"fromCode\":\"B04-02-24-01\"}', '{\"error\":\"入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-24-01(期望HAS_RACK_GOODS), 目标=B01-01-01-02(期望FREE)\"}', 0, '入库任务编排失败: 源位/目标位预锁失败: 源=B04-02-24-01(期望HAS_RACK_GOODS), 目标=B01-01-01-02(期望FREE)', 3, '2026-09-01 11:04:30');

-- ----------------------------
-- Table structure for t_audit_log
-- ----------------------------
DROP TABLE IF EXISTS `t_audit_log`;
CREATE TABLE `t_audit_log`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `operator` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'anonymous' COMMENT '操作人',
  `operate_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作类型: SAVE/DELETE/CONNECT/WRITE_VAR 等',
  `target_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标类型: DEVICE/VARIABLE/RULE/PRODUCT',
  `target_key` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '目标标识(设备编码/变量名等)',
  `target_id` bigint(20) NULL DEFAULT NULL COMMENT '目标ID',
  `description` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '操作描述',
  `request_params` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '请求参数(JSON, 最多2000字符)',
  `before_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '变更前数据(JSON)',
  `after_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '变更后数据(JSON, 最多1000字符)',
  `client_ip` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '客户端IP',
  `success` tinyint(4) NULL DEFAULT 1 COMMENT '是否成功: 0=失败 1=成功',
  `error_message` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '错误信息',
  `duration_ms` int(11) NULL DEFAULT 0 COMMENT '耗时(毫秒)',
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_operator`(`operator`) USING BTREE,
  INDEX `idx_operate_type`(`operate_type`) USING BTREE,
  INDEX `idx_target_type`(`target_type`) USING BTREE,
  INDEX `idx_create_time`(`create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 134 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '操作审计日志表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_audit_log
-- ----------------------------
INSERT INTO `t_audit_log` VALUES (1, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"stackHeight\",\"value\":222}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 7, '2026-08-31 11:16:30');
INSERT INTO `t_audit_log` VALUES (2, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-08-31 11:16:42');
INSERT INTO `t_audit_log` VALUES (3, 'anonymous', 'SAVE', 'VARIABLE', NULL, NULL, '保存变量', '{\"entity\":{\"id\":22,\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"varAddress\":\"1x0\",\"dataType\":\"BOOL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":500,\"strLength\":0,\"remark\":\"出库口1光电\",\"createTime\":null,\"updateTime\":null}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 11:30:51');
INSERT INTO `t_audit_log` VALUES (4, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 11:30:54');
INSERT INTO `t_audit_log` VALUES (5, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 11:31:00');
INSERT INTO `t_audit_log` VALUES (6, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 11:31:08');
INSERT INTO `t_audit_log` VALUES (7, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 11:31:28');
INSERT INTO `t_audit_log` VALUES (8, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2, '2026-09-01 11:31:38');
INSERT INTO `t_audit_log` VALUES (9, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2, '2026-09-01 11:33:12');
INSERT INTO `t_audit_log` VALUES (10, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 16, '2026-09-01 11:36:58');
INSERT INTO `t_audit_log` VALUES (11, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-09-01 11:37:43');
INSERT INTO `t_audit_log` VALUES (12, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 11:38:10');
INSERT INTO `t_audit_log` VALUES (13, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 17, '2026-09-01 11:41:22');
INSERT INTO `t_audit_log` VALUES (14, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 14, '2026-09-01 11:43:13');
INSERT INTO `t_audit_log` VALUES (15, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 14, '2026-09-01 11:45:21');
INSERT INTO `t_audit_log` VALUES (16, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-09-01 11:45:29');
INSERT INTO `t_audit_log` VALUES (17, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 15, '2026-09-01 12:13:01');
INSERT INTO `t_audit_log` VALUES (18, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 14, '2026-09-01 13:13:39');
INSERT INTO `t_audit_log` VALUES (19, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:43');
INSERT INTO `t_audit_log` VALUES (20, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:43');
INSERT INTO `t_audit_log` VALUES (21, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:44');
INSERT INTO `t_audit_log` VALUES (22, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:44');
INSERT INTO `t_audit_log` VALUES (23, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:44');
INSERT INTO `t_audit_log` VALUES (24, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:13:44');
INSERT INTO `t_audit_log` VALUES (25, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:45');
INSERT INTO `t_audit_log` VALUES (26, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-09-01 13:13:45');
INSERT INTO `t_audit_log` VALUES (27, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:46');
INSERT INTO `t_audit_log` VALUES (28, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:47');
INSERT INTO `t_audit_log` VALUES (29, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:47');
INSERT INTO `t_audit_log` VALUES (30, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:48');
INSERT INTO `t_audit_log` VALUES (31, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:13:48');
INSERT INTO `t_audit_log` VALUES (32, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:48');
INSERT INTO `t_audit_log` VALUES (33, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:49');
INSERT INTO `t_audit_log` VALUES (34, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"palletAtDock\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:13:49');
INSERT INTO `t_audit_log` VALUES (35, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:14:19');
INSERT INTO `t_audit_log` VALUES (36, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:14:25');
INSERT INTO `t_audit_log` VALUES (37, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:14:26');
INSERT INTO `t_audit_log` VALUES (38, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:14:39');
INSERT INTO `t_audit_log` VALUES (39, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:14:42');
INSERT INTO `t_audit_log` VALUES (40, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:14:55');
INSERT INTO `t_audit_log` VALUES (41, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:14:57');
INSERT INTO `t_audit_log` VALUES (42, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:15:07');
INSERT INTO `t_audit_log` VALUES (43, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:15:08');
INSERT INTO `t_audit_log` VALUES (44, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:15:09');
INSERT INTO `t_audit_log` VALUES (45, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:15:12');
INSERT INTO `t_audit_log` VALUES (46, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:15:13');
INSERT INTO `t_audit_log` VALUES (47, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:15:24');
INSERT INTO `t_audit_log` VALUES (48, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:15:25');
INSERT INTO `t_audit_log` VALUES (49, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:15:26');
INSERT INTO `t_audit_log` VALUES (50, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:15:28');
INSERT INTO `t_audit_log` VALUES (51, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:15:43');
INSERT INTO `t_audit_log` VALUES (52, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:23');
INSERT INTO `t_audit_log` VALUES (53, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:25');
INSERT INTO `t_audit_log` VALUES (54, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:25');
INSERT INTO `t_audit_log` VALUES (55, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:25');
INSERT INTO `t_audit_log` VALUES (56, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:26');
INSERT INTO `t_audit_log` VALUES (57, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:26');
INSERT INTO `t_audit_log` VALUES (58, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:26');
INSERT INTO `t_audit_log` VALUES (59, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:26');
INSERT INTO `t_audit_log` VALUES (60, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:26');
INSERT INTO `t_audit_log` VALUES (61, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (62, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (63, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (64, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (65, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (66, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:27');
INSERT INTO `t_audit_log` VALUES (67, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:28');
INSERT INTO `t_audit_log` VALUES (68, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:28');
INSERT INTO `t_audit_log` VALUES (69, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:28');
INSERT INTO `t_audit_log` VALUES (70, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:28');
INSERT INTO `t_audit_log` VALUES (71, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:16:29');
INSERT INTO `t_audit_log` VALUES (72, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:29');
INSERT INTO `t_audit_log` VALUES (73, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:29');
INSERT INTO `t_audit_log` VALUES (74, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:29');
INSERT INTO `t_audit_log` VALUES (75, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:30');
INSERT INTO `t_audit_log` VALUES (76, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2, '2026-09-01 13:16:30');
INSERT INTO `t_audit_log` VALUES (77, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:31');
INSERT INTO `t_audit_log` VALUES (78, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:31');
INSERT INTO `t_audit_log` VALUES (79, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:16:34');
INSERT INTO `t_audit_log` VALUES (80, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:16:37');
INSERT INTO `t_audit_log` VALUES (81, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:36');
INSERT INTO `t_audit_log` VALUES (82, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:38');
INSERT INTO `t_audit_log` VALUES (83, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:40');
INSERT INTO `t_audit_log` VALUES (84, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:42:40');
INSERT INTO `t_audit_log` VALUES (85, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:40');
INSERT INTO `t_audit_log` VALUES (86, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:40');
INSERT INTO `t_audit_log` VALUES (87, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:41');
INSERT INTO `t_audit_log` VALUES (88, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:41');
INSERT INTO `t_audit_log` VALUES (89, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:41');
INSERT INTO `t_audit_log` VALUES (90, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:41');
INSERT INTO `t_audit_log` VALUES (91, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:42');
INSERT INTO `t_audit_log` VALUES (92, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:42');
INSERT INTO `t_audit_log` VALUES (93, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:42');
INSERT INTO `t_audit_log` VALUES (94, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:42');
INSERT INTO `t_audit_log` VALUES (95, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:42:56');
INSERT INTO `t_audit_log` VALUES (96, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 6, '2026-09-01 13:42:56');
INSERT INTO `t_audit_log` VALUES (97, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:56');
INSERT INTO `t_audit_log` VALUES (98, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:57');
INSERT INTO `t_audit_log` VALUES (99, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:58');
INSERT INTO `t_audit_log` VALUES (100, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 7, '2026-09-01 13:42:59');
INSERT INTO `t_audit_log` VALUES (101, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:59');
INSERT INTO `t_audit_log` VALUES (102, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:42:59');
INSERT INTO `t_audit_log` VALUES (103, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:00');
INSERT INTO `t_audit_log` VALUES (104, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:00');
INSERT INTO `t_audit_log` VALUES (105, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:00');
INSERT INTO `t_audit_log` VALUES (106, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:01');
INSERT INTO `t_audit_log` VALUES (107, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:01');
INSERT INTO `t_audit_log` VALUES (108, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:01');
INSERT INTO `t_audit_log` VALUES (109, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:01');
INSERT INTO `t_audit_log` VALUES (110, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:02');
INSERT INTO `t_audit_log` VALUES (111, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:02');
INSERT INTO `t_audit_log` VALUES (112, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:02');
INSERT INTO `t_audit_log` VALUES (113, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:02');
INSERT INTO `t_audit_log` VALUES (114, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:03');
INSERT INTO `t_audit_log` VALUES (115, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:03');
INSERT INTO `t_audit_log` VALUES (116, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":true}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-01 13:43:03');
INSERT INTO `t_audit_log` VALUES (117, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:03');
INSERT INTO `t_audit_log` VALUES (118, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-01 13:43:04');
INSERT INTO `t_audit_log` VALUES (119, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-S7-02\",\"varName\":\"conveyorFwd\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-01 13:43:04');
INSERT INTO `t_audit_log` VALUES (120, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-IO-02\",\"varName\":\"dock01\",\"value\":false}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 17, '2026-09-03 09:19:17');
INSERT INTO `t_audit_log` VALUES (121, 'anonymous', 'SAVE', 'VARIABLE', NULL, NULL, '保存变量', '{\"entity\":{\"id\":18,\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"varAddress\":\"4x100\",\"dataType\":\"REAL\",\"readWrite\":\"READ_WRITE\",\"writeVerify\":false,\"pollEnable\":false,\"pollInterval\":1000,\"strLength\":0,\"remark\":\"空气压力 MPa\",\"createTime\":null,\"updateTime\":null}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 9, '2026-09-03 09:51:30');
INSERT INTO `t_audit_log` VALUES (122, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":3}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-03 09:51:43');
INSERT INTO `t_audit_log` VALUES (123, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":3}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-03 09:52:48');
INSERT INTO `t_audit_log` VALUES (124, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":7}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-03 09:53:03');
INSERT INTO `t_audit_log` VALUES (125, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":3}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-03 09:53:13');
INSERT INTO `t_audit_log` VALUES (126, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":33}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-03 09:53:33');
INSERT INTO `t_audit_log` VALUES (127, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":12}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 3, '2026-09-03 10:02:30');
INSERT INTO `t_audit_log` VALUES (128, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":2}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-03 10:41:08');
INSERT INTO `t_audit_log` VALUES (129, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":23}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 4, '2026-09-03 10:41:45');
INSERT INTO `t_audit_log` VALUES (130, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":3}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 2, '2026-09-03 10:42:13');
INSERT INTO `t_audit_log` VALUES (131, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":6}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 11, '2026-09-03 11:25:44');
INSERT INTO `t_audit_log` VALUES (132, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":1}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 5, '2026-09-03 11:25:51');
INSERT INTO `t_audit_log` VALUES (133, 'anonymous', 'WRITE_VAR', 'VARIABLE', NULL, NULL, '手动写入变量', '{\"body\":{\"deviceCode\":\"DEV-MB-02\",\"varName\":\"airPressure\",\"value\":0}}', NULL, NULL, '0:0:0:0:0:0:0:1', 1, NULL, 10, '2026-09-03 11:30:47');

-- ----------------------------
-- Table structure for t_custom_strategy
-- ----------------------------
DROP TABLE IF EXISTS `t_custom_strategy`;
CREATE TABLE `t_custom_strategy`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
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
) ENGINE = InnoDB AUTO_INCREMENT = 8699 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位表(含巷道/层/侧维度)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location
-- ----------------------------
INSERT INTO `t_location` VALUES (7405, 'B01-01-01-01', 'STORAGE', '01', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-03 08:41:34');
INSERT INTO `t_location` VALUES (7406, 'B01-01-01-02', 'STORAGE', '01', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7407, 'B01-01-01-03', 'STORAGE', '01', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7408, 'B01-01-02-01', 'STORAGE', '01', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7409, 'B01-01-02-02', 'STORAGE', '01', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7410, 'B01-01-02-03', 'STORAGE', '01', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7411, 'B01-01-03-01', 'STORAGE', '01', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7412, 'B01-01-03-02', 'STORAGE', '01', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7413, 'B01-01-03-03', 'STORAGE', '01', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7414, 'B01-01-04-01', 'STORAGE', '01', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7415, 'B01-01-04-02', 'STORAGE', '01', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7416, 'B01-01-04-03', 'STORAGE', '01', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7417, 'B01-01-05-01', 'STORAGE', '01', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7418, 'B01-01-05-02', 'STORAGE', '01', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7419, 'B01-01-05-03', 'STORAGE', '01', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7420, 'B01-01-06-01', 'STORAGE', '01', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7421, 'B01-01-06-02', 'STORAGE', '01', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7422, 'B01-01-06-03', 'STORAGE', '01', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7423, 'B01-01-07-01', 'STORAGE', '01', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7424, 'B01-01-07-02', 'STORAGE', '01', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7425, 'B01-01-07-03', 'STORAGE', '01', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7426, 'B01-01-08-01', 'STORAGE', '01', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7427, 'B01-01-08-02', 'STORAGE', '01', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7428, 'B01-01-08-03', 'STORAGE', '01', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7429, 'B01-01-09-01', 'STORAGE', '01', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7430, 'B01-01-09-02', 'STORAGE', '01', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7431, 'B01-01-09-03', 'STORAGE', '01', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7432, 'B01-01-10-01', 'STORAGE', '01', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7433, 'B01-01-10-02', 'STORAGE', '01', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7434, 'B01-01-10-03', 'STORAGE', '01', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7435, 'B01-01-11-01', 'STORAGE', '01', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7436, 'B01-01-11-02', 'STORAGE', '01', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7437, 'B01-01-11-03', 'STORAGE', '01', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7438, 'B01-01-12-01', 'STORAGE', '01', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7439, 'B01-01-12-02', 'STORAGE', '01', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7440, 'B01-01-12-03', 'STORAGE', '01', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7441, 'B01-01-13-01', 'STORAGE', '01', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7442, 'B01-01-13-02', 'STORAGE', '01', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7443, 'B01-01-13-03', 'STORAGE', '01', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7444, 'B01-01-14-01', 'STORAGE', '01', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7445, 'B01-01-14-02', 'STORAGE', '01', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7446, 'B01-01-14-03', 'STORAGE', '01', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7447, 'B01-01-15-01', 'STORAGE', '01', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:26:12');
INSERT INTO `t_location` VALUES (7448, 'B01-01-15-02', 'STORAGE', '01', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7449, 'B01-01-15-03', 'STORAGE', '01', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7450, 'B01-01-16-01', 'STORAGE', '01', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7451, 'B01-01-16-02', 'STORAGE', '01', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7452, 'B01-01-16-03', 'STORAGE', '01', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7453, 'B01-01-17-01', 'STORAGE', '01', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7454, 'B01-01-17-02', 'STORAGE', '01', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7455, 'B01-01-17-03', 'STORAGE', '01', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7456, 'B01-01-18-01', 'STORAGE', '01', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7457, 'B01-01-18-02', 'STORAGE', '01', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7458, 'B01-01-18-03', 'STORAGE', '01', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7459, 'B01-01-19-01', 'STORAGE', '01', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7460, 'B01-01-19-02', 'STORAGE', '01', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7461, 'B01-01-19-03', 'STORAGE', '01', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7462, 'B01-01-20-01', 'STORAGE', '01', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7463, 'B01-01-20-02', 'STORAGE', '01', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7464, 'B01-01-20-03', 'STORAGE', '01', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7465, 'B01-01-21-01', 'STORAGE', '01', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7466, 'B01-01-21-02', 'STORAGE', '01', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7467, 'B01-01-21-03', 'STORAGE', '01', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7468, 'B01-01-22-01', 'STORAGE', '01', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7469, 'B01-01-22-02', 'STORAGE', '01', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7470, 'B01-01-22-03', 'STORAGE', '01', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7471, 'B01-01-23-01', 'STORAGE', '01', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7472, 'B01-01-23-02', 'STORAGE', '01', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7473, 'B01-01-23-03', 'STORAGE', '01', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7474, 'B01-01-24-01', 'STORAGE', '01', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7475, 'B01-01-24-02', 'STORAGE', '01', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7476, 'B01-01-24-03', 'STORAGE', '01', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7477, 'B01-01-25-01', 'STORAGE', '01', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7478, 'B01-01-25-02', 'STORAGE', '01', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7479, 'B01-01-25-03', 'STORAGE', '01', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7480, 'B01-01-26-01', 'STORAGE', '01', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7481, 'B01-01-26-02', 'STORAGE', '01', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7482, 'B01-01-26-03', 'STORAGE', '01', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7483, 'B01-01-27-01', 'STORAGE', '01', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7484, 'B01-01-27-02', 'STORAGE', '01', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7485, 'B01-01-27-03', 'STORAGE', '01', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7486, 'B01-01-28-01', 'STORAGE', '01', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7487, 'B01-01-28-02', 'STORAGE', '01', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7488, 'B01-01-28-03', 'STORAGE', '01', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7489, 'B01-01-29-01', 'STORAGE', '01', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7490, 'B01-01-29-02', 'STORAGE', '01', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7491, 'B01-01-29-03', 'STORAGE', '01', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7492, 'B01-01-30-01', 'STORAGE', '01', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7493, 'B01-01-30-02', 'STORAGE', '01', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7494, 'B01-01-30-03', 'STORAGE', '01', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7495, 'B01-01-31-01', 'STORAGE', '01', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7496, 'B01-01-31-02', 'STORAGE', '01', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7497, 'B01-01-31-03', 'STORAGE', '01', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7498, 'B01-01-32-01', 'DOCK', '01', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7499, 'B01-01-32-02', 'STORAGE', '01', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7500, 'B01-01-32-03', 'STORAGE', '01', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7501, 'B01-01-33-01', 'STORAGE', '01', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7502, 'B01-01-33-02', 'STORAGE', '01', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7503, 'B01-01-33-03', 'STORAGE', '01', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7504, 'B01-01-34-01', 'STORAGE', '01', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7505, 'B01-01-34-02', 'STORAGE', '01', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7506, 'B01-01-34-03', 'STORAGE', '01', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7507, 'B01-01-35-01', 'STORAGE', '01', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7508, 'B01-01-35-02', 'STORAGE', '01', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7509, 'B01-01-35-03', 'STORAGE', '01', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7510, 'B01-01-36-01', 'STORAGE', '01', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7511, 'B01-01-36-02', 'STORAGE', '01', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7512, 'B01-01-36-03', 'STORAGE', '01', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7513, 'B01-01-37-01', 'STORAGE', '01', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7514, 'B01-01-37-02', 'STORAGE', '01', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7515, 'B01-01-37-03', 'STORAGE', '01', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7516, 'B01-01-38-01', 'STORAGE', '01', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7517, 'B01-01-38-02', 'STORAGE', '01', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7518, 'B01-01-38-03', 'STORAGE', '01', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7519, 'B01-01-39-01', 'STORAGE', '01', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7520, 'B01-01-39-02', 'STORAGE', '01', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7521, 'B01-01-39-03', 'STORAGE', '01', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7522, 'B01-01-40-01', 'STORAGE', '01', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7523, 'B01-01-40-02', 'STORAGE', '01', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7524, 'B01-01-40-03', 'STORAGE', '01', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:34:50', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7526, 'B01-02-01-01', 'STORAGE', '01', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7527, 'B01-02-01-02', 'STORAGE', '01', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7528, 'B01-02-01-03', 'STORAGE', '01', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7529, 'B01-02-02-01', 'STORAGE', '01', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7530, 'B01-02-02-02', 'STORAGE', '01', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7531, 'B01-02-02-03', 'STORAGE', '01', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7532, 'B01-02-03-01', 'STORAGE', '01', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7533, 'B01-02-03-02', 'STORAGE', '01', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7534, 'B01-02-03-03', 'STORAGE', '01', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7535, 'B01-02-04-01', 'STORAGE', '01', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7536, 'B01-02-04-02', 'STORAGE', '01', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7537, 'B01-02-04-03', 'STORAGE', '01', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7538, 'B01-02-05-01', 'STORAGE', '01', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7539, 'B01-02-05-02', 'STORAGE', '01', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7540, 'B01-02-05-03', 'STORAGE', '01', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7541, 'B01-02-06-01', 'STORAGE', '01', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7542, 'B01-02-06-02', 'STORAGE', '01', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7543, 'B01-02-06-03', 'STORAGE', '01', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7544, 'B01-02-07-01', 'STORAGE', '01', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7545, 'B01-02-07-02', 'STORAGE', '01', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7546, 'B01-02-07-03', 'STORAGE', '01', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7547, 'B01-02-08-01', 'STORAGE', '01', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7548, 'B01-02-08-02', 'STORAGE', '01', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7549, 'B01-02-08-03', 'STORAGE', '01', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7550, 'B01-02-09-01', 'STORAGE', '01', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7551, 'B01-02-09-02', 'STORAGE', '01', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7552, 'B01-02-09-03', 'STORAGE', '01', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7553, 'B01-02-10-01', 'STORAGE', '01', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7554, 'B01-02-10-02', 'STORAGE', '01', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7555, 'B01-02-10-03', 'STORAGE', '01', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7556, 'B01-02-11-01', 'STORAGE', '01', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7557, 'B01-02-11-02', 'STORAGE', '01', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7558, 'B01-02-11-03', 'STORAGE', '01', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7559, 'B01-02-12-01', 'STORAGE', '01', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7560, 'B01-02-12-02', 'STORAGE', '01', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7561, 'B01-02-12-03', 'STORAGE', '01', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7562, 'B01-02-13-01', 'STORAGE', '01', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7563, 'B01-02-13-02', 'STORAGE', '01', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7564, 'B01-02-13-03', 'STORAGE', '01', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7565, 'B01-02-14-01', 'STORAGE', '01', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7566, 'B01-02-14-02', 'STORAGE', '01', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7567, 'B01-02-14-03', 'STORAGE', '01', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7568, 'B01-02-15-01', 'STORAGE', '01', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:29:18');
INSERT INTO `t_location` VALUES (7569, 'B01-02-15-02', 'STORAGE', '01', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7570, 'B01-02-15-03', 'STORAGE', '01', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7571, 'B01-02-16-01', 'STORAGE', '01', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7572, 'B01-02-16-02', 'STORAGE', '01', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7573, 'B01-02-16-03', 'STORAGE', '01', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7574, 'B01-02-17-01', 'STORAGE', '01', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7575, 'B01-02-17-02', 'STORAGE', '01', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7576, 'B01-02-17-03', 'STORAGE', '01', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7577, 'B01-02-18-01', 'STORAGE', '01', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7578, 'B01-02-18-02', 'STORAGE', '01', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7579, 'B01-02-18-03', 'STORAGE', '01', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7580, 'B01-02-19-01', 'STORAGE', '01', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7581, 'B01-02-19-02', 'STORAGE', '01', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7582, 'B01-02-19-03', 'STORAGE', '01', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7583, 'B01-02-20-01', 'STORAGE', '01', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7584, 'B01-02-20-02', 'STORAGE', '01', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7585, 'B01-02-20-03', 'STORAGE', '01', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7586, 'B01-02-21-01', 'STORAGE', '01', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7587, 'B01-02-21-02', 'STORAGE', '01', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7588, 'B01-02-21-03', 'STORAGE', '01', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7589, 'B01-02-22-01', 'STORAGE', '01', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7590, 'B01-02-22-02', 'STORAGE', '01', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7591, 'B01-02-22-03', 'STORAGE', '01', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7592, 'B01-02-23-01', 'STORAGE', '01', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7593, 'B01-02-23-02', 'STORAGE', '01', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7594, 'B01-02-23-03', 'STORAGE', '01', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7595, 'B01-02-24-01', 'STORAGE', '01', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7596, 'B01-02-24-02', 'STORAGE', '01', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7597, 'B01-02-24-03', 'STORAGE', '01', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7598, 'B01-02-25-01', 'STORAGE', '01', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7599, 'B01-02-25-02', 'STORAGE', '01', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7600, 'B01-02-25-03', 'STORAGE', '01', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7601, 'B01-02-26-01', 'STORAGE', '01', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7602, 'B01-02-26-02', 'STORAGE', '01', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7603, 'B01-02-26-03', 'STORAGE', '01', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7604, 'B01-02-27-01', 'STORAGE', '01', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7605, 'B01-02-27-02', 'STORAGE', '01', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7606, 'B01-02-27-03', 'STORAGE', '01', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7607, 'B01-02-28-01', 'STORAGE', '01', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7608, 'B01-02-28-02', 'STORAGE', '01', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7609, 'B01-02-28-03', 'STORAGE', '01', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7610, 'B01-02-29-01', 'STORAGE', '01', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7611, 'B01-02-29-02', 'STORAGE', '01', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7612, 'B01-02-29-03', 'STORAGE', '01', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7613, 'B01-02-30-01', 'STORAGE', '01', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7614, 'B01-02-30-02', 'STORAGE', '01', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7615, 'B01-02-30-03', 'STORAGE', '01', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7616, 'B01-02-31-01', 'STORAGE', '01', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7617, 'B01-02-31-02', 'STORAGE', '01', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7618, 'B01-02-31-03', 'STORAGE', '01', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7619, 'B01-02-32-01', 'STORAGE', '01', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7620, 'B01-02-32-02', 'STORAGE', '01', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7621, 'B01-02-32-03', 'STORAGE', '01', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7622, 'B01-02-33-01', 'STORAGE', '01', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7623, 'B01-02-33-02', 'STORAGE', '01', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7624, 'B01-02-33-03', 'STORAGE', '01', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7625, 'B01-02-34-01', 'STORAGE', '01', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7626, 'B01-02-34-02', 'STORAGE', '01', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7627, 'B01-02-34-03', 'STORAGE', '01', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7628, 'B01-02-35-01', 'STORAGE', '01', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7629, 'B01-02-35-02', 'STORAGE', '01', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7630, 'B01-02-35-03', 'STORAGE', '01', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7631, 'B01-02-36-01', 'DOCK', '01', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7632, 'B01-02-36-02', 'STORAGE', '01', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7633, 'B01-02-36-03', 'STORAGE', '01', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7634, 'B01-02-37-01', 'STORAGE', '01', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7635, 'B01-02-37-02', 'STORAGE', '01', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7636, 'B01-02-37-03', 'STORAGE', '01', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7637, 'B01-02-38-01', 'STORAGE', '01', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7638, 'B01-02-38-02', 'STORAGE', '01', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7639, 'B01-02-38-03', 'STORAGE', '01', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7640, 'B01-02-39-01', 'STORAGE', '01', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7641, 'B01-02-39-02', 'STORAGE', '01', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7642, 'B01-02-39-03', 'STORAGE', '01', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7643, 'B01-02-40-01', 'STORAGE', '01', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7644, 'B01-02-40-02', 'STORAGE', '01', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7645, 'B01-02-40-03', 'STORAGE', '01', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7646, 'B01-02-41-01', 'STORAGE', '01', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7647, 'B01-02-41-02', 'STORAGE', '01', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7648, 'B01-02-41-03', 'STORAGE', '01', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7649, 'B01-02-42-01', 'STORAGE', '01', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7650, 'B01-02-42-02', 'STORAGE', '01', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7651, 'B01-02-42-03', 'STORAGE', '01', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7652, 'B01-02-43-01', 'STORAGE', '01', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7653, 'B01-02-43-02', 'STORAGE', '01', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7654, 'B01-02-43-03', 'STORAGE', '01', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7655, 'B01-02-44-01', 'STORAGE', '01', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7656, 'B01-02-44-02', 'STORAGE', '01', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7657, 'B01-02-44-03', 'STORAGE', '01', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7658, 'B01-02-45-01', 'STORAGE', '01', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7659, 'B01-02-45-02', 'STORAGE', '01', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7660, 'B01-02-45-03', 'STORAGE', '01', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:37:52', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7661, 'B02-01-01-01', 'STORAGE', '02', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7662, 'B02-01-01-02', 'STORAGE', '02', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7663, 'B02-01-01-03', 'STORAGE', '02', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7664, 'B02-01-02-01', 'STORAGE', '02', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7665, 'B02-01-02-02', 'STORAGE', '02', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7666, 'B02-01-02-03', 'STORAGE', '02', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7667, 'B02-01-03-01', 'STORAGE', '02', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7668, 'B02-01-03-02', 'STORAGE', '02', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7669, 'B02-01-03-03', 'STORAGE', '02', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7670, 'B02-01-04-01', 'STORAGE', '02', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7671, 'B02-01-04-02', 'STORAGE', '02', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7672, 'B02-01-04-03', 'STORAGE', '02', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7673, 'B02-01-05-01', 'STORAGE', '02', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7674, 'B02-01-05-02', 'STORAGE', '02', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7675, 'B02-01-05-03', 'STORAGE', '02', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7676, 'B02-01-06-01', 'STORAGE', '02', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7677, 'B02-01-06-02', 'STORAGE', '02', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7678, 'B02-01-06-03', 'STORAGE', '02', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7679, 'B02-01-07-01', 'STORAGE', '02', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7680, 'B02-01-07-02', 'STORAGE', '02', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7681, 'B02-01-07-03', 'STORAGE', '02', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7682, 'B02-01-08-01', 'STORAGE', '02', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7683, 'B02-01-08-02', 'STORAGE', '02', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7684, 'B02-01-08-03', 'STORAGE', '02', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7685, 'B02-01-09-01', 'STORAGE', '02', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7686, 'B02-01-09-02', 'STORAGE', '02', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7687, 'B02-01-09-03', 'STORAGE', '02', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7688, 'B02-01-10-01', 'STORAGE', '02', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7689, 'B02-01-10-02', 'STORAGE', '02', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7690, 'B02-01-10-03', 'STORAGE', '02', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7691, 'B02-01-11-01', 'STORAGE', '02', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7692, 'B02-01-11-02', 'STORAGE', '02', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7693, 'B02-01-11-03', 'STORAGE', '02', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7694, 'B02-01-12-01', 'STORAGE', '02', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7695, 'B02-01-12-02', 'STORAGE', '02', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7696, 'B02-01-12-03', 'STORAGE', '02', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7697, 'B02-01-13-01', 'STORAGE', '02', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7698, 'B02-01-13-02', 'STORAGE', '02', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7699, 'B02-01-13-03', 'STORAGE', '02', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7700, 'B02-01-14-01', 'STORAGE', '02', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7701, 'B02-01-14-02', 'STORAGE', '02', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7702, 'B02-01-14-03', 'STORAGE', '02', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7703, 'B02-01-15-01', 'STORAGE', '02', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7704, 'B02-01-15-02', 'STORAGE', '02', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7705, 'B02-01-15-03', 'STORAGE', '02', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7706, 'B02-01-16-01', 'STORAGE', '02', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7707, 'B02-01-16-02', 'STORAGE', '02', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7708, 'B02-01-16-03', 'STORAGE', '02', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7709, 'B02-01-17-01', 'STORAGE', '02', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7710, 'B02-01-17-02', 'STORAGE', '02', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7711, 'B02-01-17-03', 'STORAGE', '02', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7712, 'B02-01-18-01', 'STORAGE', '02', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7713, 'B02-01-18-02', 'STORAGE', '02', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7714, 'B02-01-18-03', 'STORAGE', '02', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7715, 'B02-01-19-01', 'STORAGE', '02', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7716, 'B02-01-19-02', 'STORAGE', '02', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7717, 'B02-01-19-03', 'STORAGE', '02', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7718, 'B02-01-20-01', 'STORAGE', '02', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7719, 'B02-01-20-02', 'STORAGE', '02', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7720, 'B02-01-20-03', 'STORAGE', '02', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7721, 'B02-01-21-01', 'STORAGE', '02', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7722, 'B02-01-21-02', 'STORAGE', '02', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7723, 'B02-01-21-03', 'STORAGE', '02', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7724, 'B02-01-22-01', 'STORAGE', '02', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7725, 'B02-01-22-02', 'STORAGE', '02', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7726, 'B02-01-22-03', 'STORAGE', '02', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7727, 'B02-01-23-01', 'STORAGE', '02', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7728, 'B02-01-23-02', 'STORAGE', '02', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7729, 'B02-01-23-03', 'STORAGE', '02', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7730, 'B02-01-24-01', 'STORAGE', '02', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7731, 'B02-01-24-02', 'STORAGE', '02', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7732, 'B02-01-24-03', 'STORAGE', '02', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7733, 'B02-01-25-01', 'STORAGE', '02', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7734, 'B02-01-25-02', 'STORAGE', '02', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7735, 'B02-01-25-03', 'STORAGE', '02', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7736, 'B02-01-26-01', 'STORAGE', '02', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7737, 'B02-01-26-02', 'STORAGE', '02', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7738, 'B02-01-26-03', 'STORAGE', '02', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7739, 'B02-01-27-01', 'STORAGE', '02', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7740, 'B02-01-27-02', 'STORAGE', '02', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7741, 'B02-01-27-03', 'STORAGE', '02', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7742, 'B02-01-28-01', 'STORAGE', '02', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7743, 'B02-01-28-02', 'STORAGE', '02', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7744, 'B02-01-28-03', 'STORAGE', '02', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7745, 'B02-01-29-01', 'STORAGE', '02', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7746, 'B02-01-29-02', 'STORAGE', '02', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7747, 'B02-01-29-03', 'STORAGE', '02', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7748, 'B02-01-30-01', 'STORAGE', '02', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7749, 'B02-01-30-02', 'STORAGE', '02', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7750, 'B02-01-30-03', 'STORAGE', '02', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7751, 'B02-01-31-01', 'STORAGE', '02', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7752, 'B02-01-31-02', 'STORAGE', '02', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7753, 'B02-01-31-03', 'STORAGE', '02', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7754, 'B02-01-32-01', 'STORAGE', '02', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7755, 'B02-01-32-02', 'STORAGE', '02', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7756, 'B02-01-32-03', 'STORAGE', '02', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7757, 'B02-01-33-01', 'STORAGE', '02', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7758, 'B02-01-33-02', 'STORAGE', '02', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7759, 'B02-01-33-03', 'STORAGE', '02', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7760, 'B02-01-34-01', 'STORAGE', '02', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7761, 'B02-01-34-02', 'STORAGE', '02', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7762, 'B02-01-34-03', 'STORAGE', '02', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:31', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7763, 'B02-01-35-01', 'STORAGE', '02', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7764, 'B02-01-35-02', 'STORAGE', '02', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7765, 'B02-01-35-03', 'STORAGE', '02', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7766, 'B02-01-36-01', 'DOCK', '02', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7767, 'B02-01-36-02', 'STORAGE', '02', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7768, 'B02-01-36-03', 'STORAGE', '02', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7769, 'B02-01-37-01', 'STORAGE', '02', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7770, 'B02-01-37-02', 'STORAGE', '02', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7771, 'B02-01-37-03', 'STORAGE', '02', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7772, 'B02-01-38-01', 'STORAGE', '02', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7773, 'B02-01-38-02', 'STORAGE', '02', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7774, 'B02-01-38-03', 'STORAGE', '02', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7775, 'B02-01-39-01', 'STORAGE', '02', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7776, 'B02-01-39-02', 'STORAGE', '02', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7777, 'B02-01-39-03', 'STORAGE', '02', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7778, 'B02-01-40-01', 'STORAGE', '02', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7779, 'B02-01-40-02', 'STORAGE', '02', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7780, 'B02-01-40-03', 'STORAGE', '02', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7781, 'B02-01-41-01', 'STORAGE', '02', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7782, 'B02-01-41-02', 'STORAGE', '02', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7783, 'B02-01-41-03', 'STORAGE', '02', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7784, 'B02-01-42-01', 'STORAGE', '02', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7785, 'B02-01-42-02', 'STORAGE', '02', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7786, 'B02-01-42-03', 'STORAGE', '02', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7787, 'B02-01-43-01', 'STORAGE', '02', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7788, 'B02-01-43-02', 'STORAGE', '02', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7789, 'B02-01-43-03', 'STORAGE', '02', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7790, 'B02-01-44-01', 'STORAGE', '02', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7791, 'B02-01-44-02', 'STORAGE', '02', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7792, 'B02-01-44-03', 'STORAGE', '02', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7793, 'B02-01-45-01', 'STORAGE', '02', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7794, 'B02-01-45-02', 'STORAGE', '02', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7795, 'B02-01-45-03', 'STORAGE', '02', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 10:42:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7796, 'B02-02-01-01', 'STORAGE', '02', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7797, 'B02-02-01-02', 'STORAGE', '02', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7798, 'B02-02-01-03', 'STORAGE', '02', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7799, 'B02-02-02-01', 'STORAGE', '02', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7800, 'B02-02-02-02', 'STORAGE', '02', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7801, 'B02-02-02-03', 'STORAGE', '02', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7802, 'B02-02-03-01', 'STORAGE', '02', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7803, 'B02-02-03-02', 'STORAGE', '02', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7804, 'B02-02-03-03', 'STORAGE', '02', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7805, 'B02-02-04-01', 'STORAGE', '02', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7806, 'B02-02-04-02', 'STORAGE', '02', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7807, 'B02-02-04-03', 'STORAGE', '02', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7808, 'B02-02-05-01', 'STORAGE', '02', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7809, 'B02-02-05-02', 'STORAGE', '02', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7810, 'B02-02-05-03', 'STORAGE', '02', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7811, 'B02-02-06-01', 'STORAGE', '02', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7812, 'B02-02-06-02', 'STORAGE', '02', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7813, 'B02-02-06-03', 'STORAGE', '02', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7814, 'B02-02-07-01', 'STORAGE', '02', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7815, 'B02-02-07-02', 'STORAGE', '02', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7816, 'B02-02-07-03', 'STORAGE', '02', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7817, 'B02-02-08-01', 'STORAGE', '02', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7818, 'B02-02-08-02', 'STORAGE', '02', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7819, 'B02-02-08-03', 'STORAGE', '02', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7820, 'B02-02-09-01', 'STORAGE', '02', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7821, 'B02-02-09-02', 'STORAGE', '02', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7822, 'B02-02-09-03', 'STORAGE', '02', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7823, 'B02-02-10-01', 'STORAGE', '02', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7824, 'B02-02-10-02', 'STORAGE', '02', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7825, 'B02-02-10-03', 'STORAGE', '02', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7826, 'B02-02-11-01', 'STORAGE', '02', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7827, 'B02-02-11-02', 'STORAGE', '02', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7828, 'B02-02-11-03', 'STORAGE', '02', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7829, 'B02-02-12-01', 'STORAGE', '02', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7830, 'B02-02-12-02', 'STORAGE', '02', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7831, 'B02-02-12-03', 'STORAGE', '02', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7832, 'B02-02-13-01', 'STORAGE', '02', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7833, 'B02-02-13-02', 'STORAGE', '02', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7834, 'B02-02-13-03', 'STORAGE', '02', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7835, 'B02-02-14-01', 'STORAGE', '02', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7836, 'B02-02-14-02', 'STORAGE', '02', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7837, 'B02-02-14-03', 'STORAGE', '02', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7838, 'B02-02-15-01', 'STORAGE', '02', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7839, 'B02-02-15-02', 'STORAGE', '02', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7840, 'B02-02-15-03', 'STORAGE', '02', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7841, 'B02-02-16-01', 'STORAGE', '02', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7842, 'B02-02-16-02', 'STORAGE', '02', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7843, 'B02-02-16-03', 'STORAGE', '02', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7844, 'B02-02-17-01', 'STORAGE', '02', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7845, 'B02-02-17-02', 'STORAGE', '02', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7846, 'B02-02-17-03', 'STORAGE', '02', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7847, 'B02-02-18-01', 'STORAGE', '02', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7848, 'B02-02-18-02', 'STORAGE', '02', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7849, 'B02-02-18-03', 'STORAGE', '02', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7850, 'B02-02-19-01', 'STORAGE', '02', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7851, 'B02-02-19-02', 'STORAGE', '02', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7852, 'B02-02-19-03', 'STORAGE', '02', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7853, 'B02-02-20-01', 'STORAGE', '02', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7854, 'B02-02-20-02', 'STORAGE', '02', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7855, 'B02-02-20-03', 'STORAGE', '02', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7856, 'B02-02-21-01', 'STORAGE', '02', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7857, 'B02-02-21-02', 'STORAGE', '02', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7858, 'B02-02-21-03', 'STORAGE', '02', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7859, 'B02-02-22-01', 'STORAGE', '02', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7860, 'B02-02-22-02', 'STORAGE', '02', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7861, 'B02-02-22-03', 'STORAGE', '02', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7862, 'B02-02-23-01', 'STORAGE', '02', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7863, 'B02-02-23-02', 'STORAGE', '02', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7864, 'B02-02-23-03', 'STORAGE', '02', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7865, 'B02-02-24-01', 'STORAGE', '02', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7866, 'B02-02-24-02', 'STORAGE', '02', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7867, 'B02-02-24-03', 'STORAGE', '02', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7868, 'B02-02-25-01', 'STORAGE', '02', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7869, 'B02-02-25-02', 'STORAGE', '02', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7870, 'B02-02-25-03', 'STORAGE', '02', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7871, 'B02-02-26-01', 'STORAGE', '02', 2, 26, 1, 'FREE', NULL, 0, NULL, '250207000396', '2026-08-07 11:00:20', '2026-09-01 11:02:23');
INSERT INTO `t_location` VALUES (7872, 'B02-02-26-02', 'STORAGE', '02', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7873, 'B02-02-26-03', 'STORAGE', '02', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7874, 'B02-02-27-01', 'STORAGE', '02', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7875, 'B02-02-27-02', 'STORAGE', '02', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7876, 'B02-02-27-03', 'STORAGE', '02', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7877, 'B02-02-28-01', 'STORAGE', '02', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7878, 'B02-02-28-02', 'STORAGE', '02', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7879, 'B02-02-28-03', 'STORAGE', '02', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7880, 'B02-02-29-01', 'DOCK', '02', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-03 08:41:46');
INSERT INTO `t_location` VALUES (7881, 'B02-02-29-02', 'STORAGE', '02', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7882, 'B02-02-29-03', 'STORAGE', '02', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7883, 'B02-02-30-01', 'STORAGE', '02', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7884, 'B02-02-30-02', 'STORAGE', '02', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7885, 'B02-02-30-03', 'STORAGE', '02', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7886, 'B02-02-31-01', 'STORAGE', '02', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7887, 'B02-02-31-02', 'STORAGE', '02', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7888, 'B02-02-31-03', 'STORAGE', '02', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7889, 'B02-02-32-01', 'STORAGE', '02', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7890, 'B02-02-32-02', 'STORAGE', '02', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7891, 'B02-02-32-03', 'STORAGE', '02', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7892, 'B02-02-33-01', 'STORAGE', '02', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7893, 'B02-02-33-02', 'STORAGE', '02', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7894, 'B02-02-33-03', 'STORAGE', '02', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7895, 'B02-02-34-01', 'STORAGE', '02', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7896, 'B02-02-34-02', 'STORAGE', '02', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7897, 'B02-02-34-03', 'STORAGE', '02', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7898, 'B02-02-35-01', 'STORAGE', '02', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7899, 'B02-02-35-02', 'STORAGE', '02', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7900, 'B02-02-35-03', 'STORAGE', '02', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7901, 'B02-02-36-01', 'STORAGE', '02', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7902, 'B02-02-36-02', 'STORAGE', '02', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7903, 'B02-02-36-03', 'STORAGE', '02', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7904, 'B02-02-37-01', 'STORAGE', '02', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7905, 'B02-02-37-02', 'STORAGE', '02', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7906, 'B02-02-37-03', 'STORAGE', '02', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:20', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7907, 'B03-01-01-01', 'STORAGE', '03', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7908, 'B03-01-01-02', 'STORAGE', '03', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7909, 'B03-01-01-03', 'STORAGE', '03', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7910, 'B03-01-02-01', 'STORAGE', '03', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7911, 'B03-01-02-02', 'STORAGE', '03', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7912, 'B03-01-02-03', 'STORAGE', '03', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7913, 'B03-01-03-01', 'STORAGE', '03', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7914, 'B03-01-03-02', 'STORAGE', '03', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7915, 'B03-01-03-03', 'STORAGE', '03', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7916, 'B03-01-04-01', 'STORAGE', '03', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7917, 'B03-01-04-02', 'STORAGE', '03', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7918, 'B03-01-04-03', 'STORAGE', '03', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7919, 'B03-01-05-01', 'STORAGE', '03', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7920, 'B03-01-05-02', 'STORAGE', '03', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7921, 'B03-01-05-03', 'STORAGE', '03', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7922, 'B03-01-06-01', 'STORAGE', '03', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7923, 'B03-01-06-02', 'STORAGE', '03', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7924, 'B03-01-06-03', 'STORAGE', '03', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7925, 'B03-01-07-01', 'STORAGE', '03', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7926, 'B03-01-07-02', 'STORAGE', '03', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7927, 'B03-01-07-03', 'STORAGE', '03', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7928, 'B03-01-08-01', 'STORAGE', '03', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7929, 'B03-01-08-02', 'STORAGE', '03', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7930, 'B03-01-08-03', 'STORAGE', '03', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7931, 'B03-01-09-01', 'STORAGE', '03', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7932, 'B03-01-09-02', 'STORAGE', '03', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7933, 'B03-01-09-03', 'STORAGE', '03', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7934, 'B03-01-10-01', 'STORAGE', '03', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7935, 'B03-01-10-02', 'STORAGE', '03', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7936, 'B03-01-10-03', 'STORAGE', '03', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7937, 'B03-01-11-01', 'STORAGE', '03', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7938, 'B03-01-11-02', 'STORAGE', '03', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7939, 'B03-01-11-03', 'STORAGE', '03', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7940, 'B03-01-12-01', 'STORAGE', '03', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7941, 'B03-01-12-02', 'STORAGE', '03', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7942, 'B03-01-12-03', 'STORAGE', '03', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7943, 'B03-01-13-01', 'STORAGE', '03', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7944, 'B03-01-13-02', 'STORAGE', '03', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7945, 'B03-01-13-03', 'STORAGE', '03', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7946, 'B03-01-14-01', 'STORAGE', '03', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7947, 'B03-01-14-02', 'STORAGE', '03', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7948, 'B03-01-14-03', 'STORAGE', '03', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7949, 'B03-01-15-01', 'STORAGE', '03', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7950, 'B03-01-15-02', 'STORAGE', '03', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7951, 'B03-01-15-03', 'STORAGE', '03', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7952, 'B03-01-16-01', 'STORAGE', '03', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7953, 'B03-01-16-02', 'STORAGE', '03', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7954, 'B03-01-16-03', 'STORAGE', '03', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7955, 'B03-01-17-01', 'STORAGE', '03', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7956, 'B03-01-17-02', 'STORAGE', '03', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7957, 'B03-01-17-03', 'STORAGE', '03', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7958, 'B03-01-18-01', 'STORAGE', '03', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7959, 'B03-01-18-02', 'STORAGE', '03', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7960, 'B03-01-18-03', 'STORAGE', '03', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7961, 'B03-01-19-01', 'STORAGE', '03', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7962, 'B03-01-19-02', 'STORAGE', '03', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7963, 'B03-01-19-03', 'STORAGE', '03', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7964, 'B03-01-20-01', 'STORAGE', '03', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7965, 'B03-01-20-02', 'STORAGE', '03', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7966, 'B03-01-20-03', 'STORAGE', '03', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7967, 'B03-01-21-01', 'STORAGE', '03', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7968, 'B03-01-21-02', 'STORAGE', '03', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7969, 'B03-01-21-03', 'STORAGE', '03', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7970, 'B03-01-22-01', 'STORAGE', '03', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7971, 'B03-01-22-02', 'STORAGE', '03', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7972, 'B03-01-22-03', 'STORAGE', '03', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7973, 'B03-01-23-01', 'STORAGE', '03', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7974, 'B03-01-23-02', 'STORAGE', '03', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7975, 'B03-01-23-03', 'STORAGE', '03', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7976, 'B03-01-24-01', 'STORAGE', '03', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7977, 'B03-01-24-02', 'STORAGE', '03', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7978, 'B03-01-24-03', 'STORAGE', '03', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7979, 'B03-01-25-01', 'STORAGE', '03', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7980, 'B03-01-25-02', 'STORAGE', '03', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7981, 'B03-01-25-03', 'STORAGE', '03', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7982, 'B03-01-26-01', 'STORAGE', '03', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7983, 'B03-01-26-02', 'STORAGE', '03', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7984, 'B03-01-26-03', 'STORAGE', '03', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7985, 'B03-01-27-01', 'STORAGE', '03', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7986, 'B03-01-27-02', 'STORAGE', '03', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7987, 'B03-01-27-03', 'STORAGE', '03', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7988, 'B03-01-28-01', 'STORAGE', '03', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7989, 'B03-01-28-02', 'STORAGE', '03', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7990, 'B03-01-28-03', 'STORAGE', '03', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (7991, 'B03-01-29-01', 'DOCK', '03', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7992, 'B03-01-29-02', 'STORAGE', '03', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7993, 'B03-01-29-03', 'STORAGE', '03', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7994, 'B03-01-30-01', 'STORAGE', '03', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7995, 'B03-01-30-02', 'STORAGE', '03', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7996, 'B03-01-30-03', 'STORAGE', '03', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (7997, 'B03-01-31-01', 'STORAGE', '03', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7998, 'B03-01-31-02', 'STORAGE', '03', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (7999, 'B03-01-31-03', 'STORAGE', '03', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8000, 'B03-01-32-01', 'STORAGE', '03', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8001, 'B03-01-32-02', 'STORAGE', '03', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8002, 'B03-01-32-03', 'STORAGE', '03', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8003, 'B03-01-33-01', 'STORAGE', '03', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8004, 'B03-01-33-02', 'STORAGE', '03', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8005, 'B03-01-33-03', 'STORAGE', '03', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8006, 'B03-01-34-01', 'STORAGE', '03', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8007, 'B03-01-34-02', 'STORAGE', '03', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8008, 'B03-01-34-03', 'STORAGE', '03', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8009, 'B03-01-35-01', 'STORAGE', '03', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8010, 'B03-01-35-02', 'STORAGE', '03', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8011, 'B03-01-35-03', 'STORAGE', '03', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8012, 'B03-01-36-01', 'STORAGE', '03', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8013, 'B03-01-36-02', 'STORAGE', '03', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8014, 'B03-01-36-03', 'STORAGE', '03', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8015, 'B03-01-37-01', 'STORAGE', '03', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8016, 'B03-01-37-02', 'STORAGE', '03', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8017, 'B03-01-37-03', 'STORAGE', '03', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:00:49', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8153, 'B04-01-01-01', 'STORAGE', '04', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8154, 'B04-01-01-02', 'STORAGE', '04', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8155, 'B04-01-01-03', 'STORAGE', '04', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8156, 'B04-01-02-01', 'STORAGE', '04', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8157, 'B04-01-02-02', 'STORAGE', '04', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8158, 'B04-01-02-03', 'STORAGE', '04', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8159, 'B04-01-03-01', 'STORAGE', '04', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8160, 'B04-01-03-02', 'STORAGE', '04', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8161, 'B04-01-03-03', 'STORAGE', '04', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8162, 'B04-01-04-01', 'STORAGE', '04', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8163, 'B04-01-04-02', 'STORAGE', '04', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8164, 'B04-01-04-03', 'STORAGE', '04', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8165, 'B04-01-05-01', 'STORAGE', '04', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8166, 'B04-01-05-02', 'STORAGE', '04', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8167, 'B04-01-05-03', 'STORAGE', '04', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8168, 'B04-01-06-01', 'STORAGE', '04', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8169, 'B04-01-06-02', 'STORAGE', '04', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8170, 'B04-01-06-03', 'STORAGE', '04', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8171, 'B04-01-07-01', 'STORAGE', '04', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8172, 'B04-01-07-02', 'STORAGE', '04', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8173, 'B04-01-07-03', 'STORAGE', '04', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8174, 'B04-01-08-01', 'STORAGE', '04', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8175, 'B04-01-08-02', 'STORAGE', '04', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8176, 'B04-01-08-03', 'STORAGE', '04', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8177, 'B04-01-09-01', 'STORAGE', '04', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8178, 'B04-01-09-02', 'STORAGE', '04', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8179, 'B04-01-09-03', 'STORAGE', '04', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8180, 'B04-01-10-01', 'STORAGE', '04', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8181, 'B04-01-10-02', 'STORAGE', '04', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8182, 'B04-01-10-03', 'STORAGE', '04', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8183, 'B04-01-11-01', 'STORAGE', '04', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8184, 'B04-01-11-02', 'STORAGE', '04', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8185, 'B04-01-11-03', 'STORAGE', '04', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8186, 'B04-01-12-01', 'STORAGE', '04', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8187, 'B04-01-12-02', 'STORAGE', '04', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8188, 'B04-01-12-03', 'STORAGE', '04', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8189, 'B04-01-13-01', 'STORAGE', '04', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8190, 'B04-01-13-02', 'STORAGE', '04', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8191, 'B04-01-13-03', 'STORAGE', '04', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8192, 'B04-01-14-01', 'STORAGE', '04', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8193, 'B04-01-14-02', 'STORAGE', '04', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8194, 'B04-01-14-03', 'STORAGE', '04', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8195, 'B04-01-15-01', 'STORAGE', '04', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8196, 'B04-01-15-02', 'STORAGE', '04', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8197, 'B04-01-15-03', 'STORAGE', '04', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8198, 'B04-01-16-01', 'STORAGE', '04', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8199, 'B04-01-16-02', 'STORAGE', '04', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8200, 'B04-01-16-03', 'STORAGE', '04', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8201, 'B04-01-17-01', 'STORAGE', '04', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8202, 'B04-01-17-02', 'STORAGE', '04', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8203, 'B04-01-17-03', 'STORAGE', '04', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8204, 'B04-01-18-01', 'STORAGE', '04', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8205, 'B04-01-18-02', 'STORAGE', '04', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8206, 'B04-01-18-03', 'STORAGE', '04', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8207, 'B04-01-19-01', 'STORAGE', '04', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8208, 'B04-01-19-02', 'STORAGE', '04', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8209, 'B04-01-19-03', 'STORAGE', '04', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8210, 'B04-01-20-01', 'STORAGE', '04', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8211, 'B04-01-20-02', 'STORAGE', '04', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8212, 'B04-01-20-03', 'STORAGE', '04', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8213, 'B04-01-21-01', 'STORAGE', '04', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8214, 'B04-01-21-02', 'STORAGE', '04', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8215, 'B04-01-21-03', 'STORAGE', '04', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8216, 'B04-01-22-01', 'STORAGE', '04', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8217, 'B04-01-22-02', 'STORAGE', '04', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8218, 'B04-01-22-03', 'STORAGE', '04', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8219, 'B04-01-23-01', 'STORAGE', '04', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8220, 'B04-01-23-02', 'STORAGE', '04', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8221, 'B04-01-23-03', 'STORAGE', '04', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8222, 'B04-01-24-01', 'STORAGE', '04', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8223, 'B04-01-24-02', 'STORAGE', '04', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8224, 'B04-01-24-03', 'STORAGE', '04', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8225, 'B04-01-25-01', 'STORAGE', '04', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8226, 'B04-01-25-02', 'STORAGE', '04', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8227, 'B04-01-25-03', 'STORAGE', '04', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8228, 'B04-01-26-01', 'STORAGE', '04', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8229, 'B04-01-26-02', 'STORAGE', '04', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8230, 'B04-01-26-03', 'STORAGE', '04', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8231, 'B04-01-27-01', 'STORAGE', '04', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8232, 'B04-01-27-02', 'STORAGE', '04', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8233, 'B04-01-27-03', 'STORAGE', '04', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8234, 'B04-01-28-01', 'STORAGE', '04', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8235, 'B04-01-28-02', 'STORAGE', '04', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8236, 'B04-01-28-03', 'STORAGE', '04', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8237, 'B04-01-29-01', 'STORAGE', '04', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8238, 'B04-01-29-02', 'STORAGE', '04', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8239, 'B04-01-29-03', 'STORAGE', '04', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8240, 'B04-01-30-01', 'STORAGE', '04', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8241, 'B04-01-30-02', 'STORAGE', '04', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8242, 'B04-01-30-03', 'STORAGE', '04', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8243, 'B04-01-31-01', 'STORAGE', '04', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8244, 'B04-01-31-02', 'STORAGE', '04', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8245, 'B04-01-31-03', 'STORAGE', '04', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8246, 'B04-01-32-01', 'STORAGE', '04', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8247, 'B04-01-32-02', 'STORAGE', '04', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8248, 'B04-01-32-03', 'STORAGE', '04', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8249, 'B04-01-33-01', 'STORAGE', '04', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8250, 'B04-01-33-02', 'STORAGE', '04', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8251, 'B04-01-33-03', 'STORAGE', '04', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8252, 'B04-01-34-01', 'STORAGE', '04', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8253, 'B04-01-34-02', 'STORAGE', '04', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8254, 'B04-01-34-03', 'STORAGE', '04', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8255, 'B04-01-35-01', 'STORAGE', '04', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8256, 'B04-01-35-02', 'STORAGE', '04', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8257, 'B04-01-35-03', 'STORAGE', '04', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8258, 'B04-01-36-01', 'STORAGE', '04', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8259, 'B04-01-36-02', 'STORAGE', '04', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8260, 'B04-01-36-03', 'STORAGE', '04', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8261, 'B04-01-37-01', 'STORAGE', '04', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8262, 'B04-01-37-02', 'STORAGE', '04', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8263, 'B04-01-37-03', 'STORAGE', '04', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8264, 'B04-01-38-01', 'STORAGE', '04', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8265, 'B04-01-38-02', 'STORAGE', '04', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8266, 'B04-01-38-03', 'STORAGE', '04', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8267, 'B04-01-39-01', 'STORAGE', '04', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8268, 'B04-01-39-02', 'STORAGE', '04', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8269, 'B04-01-39-03', 'STORAGE', '04', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8270, 'B04-01-40-01', 'STORAGE', '04', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8271, 'B04-01-40-02', 'STORAGE', '04', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8272, 'B04-01-40-03', 'STORAGE', '04', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8273, 'B04-01-41-01', 'STORAGE', '04', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8274, 'B04-01-41-02', 'STORAGE', '04', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8275, 'B04-01-41-03', 'STORAGE', '04', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8276, 'B04-01-42-01', 'STORAGE', '04', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8277, 'B04-01-42-02', 'STORAGE', '04', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8278, 'B04-01-42-03', 'STORAGE', '04', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8279, 'B04-01-43-01', 'STORAGE', '04', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8280, 'B04-01-43-02', 'STORAGE', '04', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8281, 'B04-01-43-03', 'STORAGE', '04', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8282, 'B04-01-44-01', 'STORAGE', '04', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8283, 'B04-01-44-02', 'STORAGE', '04', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8284, 'B04-01-44-03', 'STORAGE', '04', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8285, 'B04-01-45-01', 'STORAGE', '04', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8286, 'B04-01-45-02', 'STORAGE', '04', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8287, 'B04-01-45-03', 'STORAGE', '04', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:36', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8288, 'B04-02-01-01', 'STORAGE', '04', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8289, 'B04-02-01-02', 'STORAGE', '04', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8290, 'B04-02-01-03', 'STORAGE', '04', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8291, 'B04-02-02-01', 'STORAGE', '04', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8292, 'B04-02-02-02', 'STORAGE', '04', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8293, 'B04-02-02-03', 'STORAGE', '04', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8294, 'B04-02-03-01', 'STORAGE', '04', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8295, 'B04-02-03-02', 'STORAGE', '04', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8296, 'B04-02-03-03', 'STORAGE', '04', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8297, 'B04-02-04-01', 'STORAGE', '04', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8298, 'B04-02-04-02', 'STORAGE', '04', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8299, 'B04-02-04-03', 'STORAGE', '04', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8300, 'B04-02-05-01', 'STORAGE', '04', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8301, 'B04-02-05-02', 'STORAGE', '04', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8302, 'B04-02-05-03', 'STORAGE', '04', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8303, 'B04-02-06-01', 'STORAGE', '04', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8304, 'B04-02-06-02', 'STORAGE', '04', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8305, 'B04-02-06-03', 'STORAGE', '04', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8306, 'B04-02-07-01', 'STORAGE', '04', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8307, 'B04-02-07-02', 'STORAGE', '04', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8308, 'B04-02-07-03', 'STORAGE', '04', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8309, 'B04-02-08-01', 'STORAGE', '04', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8310, 'B04-02-08-02', 'STORAGE', '04', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8311, 'B04-02-08-03', 'STORAGE', '04', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8312, 'B04-02-09-01', 'STORAGE', '04', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8313, 'B04-02-09-02', 'STORAGE', '04', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8314, 'B04-02-09-03', 'STORAGE', '04', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8315, 'B04-02-10-01', 'STORAGE', '04', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8316, 'B04-02-10-02', 'STORAGE', '04', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8317, 'B04-02-10-03', 'STORAGE', '04', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8318, 'B04-02-11-01', 'STORAGE', '04', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8319, 'B04-02-11-02', 'STORAGE', '04', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8320, 'B04-02-11-03', 'STORAGE', '04', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8321, 'B04-02-12-01', 'STORAGE', '04', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8322, 'B04-02-12-02', 'STORAGE', '04', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8323, 'B04-02-12-03', 'STORAGE', '04', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8324, 'B04-02-13-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 13, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8325, 'B04-02-13-02', 'STORAGE', '04', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8326, 'B04-02-13-03', 'STORAGE', '04', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8327, 'B04-02-14-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 14, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8328, 'B04-02-14-02', 'STORAGE', '04', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8329, 'B04-02-14-03', 'STORAGE', '04', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8330, 'B04-02-15-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 15, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8331, 'B04-02-15-02', 'STORAGE', '04', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8332, 'B04-02-15-03', 'STORAGE', '04', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8333, 'B04-02-16-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 16, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8334, 'B04-02-16-02', 'STORAGE', '04', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8335, 'B04-02-16-03', 'STORAGE', '04', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8336, 'B04-02-17-01', 'OUTBOUND_RACK_BUFFER', '04', 2, 17, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:21:38');
INSERT INTO `t_location` VALUES (8337, 'B04-02-17-02', 'STORAGE', '04', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8338, 'B04-02-17-03', 'STORAGE', '04', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8339, 'B04-02-18-01', 'OUTBOUND_BUFFER', '04', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:39:40');
INSERT INTO `t_location` VALUES (8340, 'B04-02-18-02', 'STORAGE', '04', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8341, 'B04-02-18-03', 'STORAGE', '04', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8342, 'B04-02-19-01', 'OUTBOUND_BUFFER', '04', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8343, 'B04-02-19-02', 'STORAGE', '04', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8344, 'B04-02-19-03', 'STORAGE', '04', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8345, 'B04-02-20-01', 'OUTBOUND_BUFFER', '04', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8346, 'B04-02-20-02', 'STORAGE', '04', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8347, 'B04-02-20-03', 'STORAGE', '04', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8348, 'B04-02-21-01', 'OUTBOUND_BUFFER', '04', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8349, 'B04-02-21-02', 'STORAGE', '04', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8350, 'B04-02-21-03', 'STORAGE', '04', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8351, 'B04-02-22-01', 'OUTBOUND_BUFFER', '04', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8352, 'B04-02-22-02', 'STORAGE', '04', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8353, 'B04-02-22-03', 'STORAGE', '04', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8354, 'B04-02-23-01', 'INBOUND_BUFFER', '04', 2, 23, 1, 'HAS_RACK_GOODS', NULL, 0, NULL, '250207000397', '2026-08-07 11:01:55', '2026-09-03 08:41:48');
INSERT INTO `t_location` VALUES (8357, 'B04-02-24-01', 'INBOUND_BUFFER', '04', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 11:02:07');
INSERT INTO `t_location` VALUES (8360, 'B04-02-25-01', 'INBOUND_BUFFER', '04', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:51:31');
INSERT INTO `t_location` VALUES (8363, 'B04-02-26-01', 'INBOUND_BUFFER', '04', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8366, 'B04-02-27-01', 'INBOUND_BUFFER', '04', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:38:26');
INSERT INTO `t_location` VALUES (8369, 'B04-02-28-01', 'INBOUND_BUFFER', '04', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:21:40');
INSERT INTO `t_location` VALUES (8372, 'B04-02-29-01', 'INBOUND_BUFFER', '04', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8375, 'B04-02-30-01', 'INBOUND_BUFFER', '04', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-02 13:13:04');
INSERT INTO `t_location` VALUES (8378, 'B04-02-31-01', 'INBOUND_BUFFER', '04', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8381, 'B04-02-32-01', 'INBOUND_BUFFER', '04', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:01:55', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8384, 'B05-01-01-01', 'STORAGE', '05', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8385, 'B05-01-01-02', 'STORAGE', '05', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8386, 'B05-01-01-03', 'STORAGE', '05', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8387, 'B05-01-02-01', 'STORAGE', '05', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8388, 'B05-01-02-02', 'STORAGE', '05', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8389, 'B05-01-02-03', 'STORAGE', '05', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8390, 'B05-01-03-01', 'STORAGE', '05', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8391, 'B05-01-03-02', 'STORAGE', '05', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8392, 'B05-01-03-03', 'STORAGE', '05', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8393, 'B05-01-04-01', 'STORAGE', '05', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8394, 'B05-01-04-02', 'STORAGE', '05', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8395, 'B05-01-04-03', 'STORAGE', '05', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8396, 'B05-01-05-01', 'STORAGE', '05', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8397, 'B05-01-05-02', 'STORAGE', '05', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8398, 'B05-01-05-03', 'STORAGE', '05', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8399, 'B05-01-06-01', 'STORAGE', '05', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8400, 'B05-01-06-02', 'STORAGE', '05', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8401, 'B05-01-06-03', 'STORAGE', '05', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8402, 'B05-01-07-01', 'STORAGE', '05', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8403, 'B05-01-07-02', 'STORAGE', '05', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8404, 'B05-01-07-03', 'STORAGE', '05', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8405, 'B05-01-08-01', 'STORAGE', '05', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8406, 'B05-01-08-02', 'STORAGE', '05', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8407, 'B05-01-08-03', 'STORAGE', '05', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8408, 'B05-01-09-01', 'STORAGE', '05', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8409, 'B05-01-09-02', 'STORAGE', '05', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8410, 'B05-01-09-03', 'STORAGE', '05', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8411, 'B05-01-10-01', 'STORAGE', '05', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8412, 'B05-01-10-02', 'STORAGE', '05', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8413, 'B05-01-10-03', 'STORAGE', '05', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8414, 'B05-01-11-01', 'STORAGE', '05', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8415, 'B05-01-11-02', 'STORAGE', '05', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8416, 'B05-01-11-03', 'STORAGE', '05', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8417, 'B05-01-12-01', 'STORAGE', '05', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8418, 'B05-01-12-02', 'STORAGE', '05', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8419, 'B05-01-12-03', 'STORAGE', '05', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8420, 'B05-01-13-01', 'STORAGE', '05', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8421, 'B05-01-13-02', 'STORAGE', '05', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8422, 'B05-01-13-03', 'STORAGE', '05', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8423, 'B05-01-14-01', 'STORAGE', '05', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8424, 'B05-01-14-02', 'STORAGE', '05', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8425, 'B05-01-14-03', 'STORAGE', '05', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8426, 'B05-01-15-01', 'STORAGE', '05', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8427, 'B05-01-15-02', 'STORAGE', '05', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8428, 'B05-01-15-03', 'STORAGE', '05', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:32', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8429, 'B05-02-01-01', 'STORAGE', '05', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8430, 'B05-02-01-02', 'STORAGE', '05', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8431, 'B05-02-01-03', 'STORAGE', '05', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8432, 'B05-02-02-01', 'STORAGE', '05', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8433, 'B05-02-02-02', 'STORAGE', '05', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8434, 'B05-02-02-03', 'STORAGE', '05', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8435, 'B05-02-03-01', 'STORAGE', '05', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8436, 'B05-02-03-02', 'STORAGE', '05', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8437, 'B05-02-03-03', 'STORAGE', '05', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8438, 'B05-02-04-01', 'STORAGE', '05', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8439, 'B05-02-04-02', 'STORAGE', '05', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8440, 'B05-02-04-03', 'STORAGE', '05', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8441, 'B05-02-05-01', 'STORAGE', '05', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8442, 'B05-02-05-02', 'STORAGE', '05', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8443, 'B05-02-05-03', 'STORAGE', '05', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8444, 'B05-02-06-01', 'STORAGE', '05', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8445, 'B05-02-06-02', 'STORAGE', '05', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8446, 'B05-02-06-03', 'STORAGE', '05', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8447, 'B05-02-07-01', 'STORAGE', '05', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8448, 'B05-02-07-02', 'STORAGE', '05', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8449, 'B05-02-07-03', 'STORAGE', '05', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8450, 'B05-02-08-01', 'STORAGE', '05', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8451, 'B05-02-08-02', 'STORAGE', '05', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8452, 'B05-02-08-03', 'STORAGE', '05', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8453, 'B05-02-09-01', 'STORAGE', '05', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8454, 'B05-02-09-02', 'STORAGE', '05', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8455, 'B05-02-09-03', 'STORAGE', '05', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8456, 'B05-02-10-01', 'STORAGE', '05', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8457, 'B05-02-10-02', 'STORAGE', '05', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8458, 'B05-02-10-03', 'STORAGE', '05', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8459, 'B05-02-11-01', 'STORAGE', '05', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8460, 'B05-02-11-02', 'STORAGE', '05', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8461, 'B05-02-11-03', 'STORAGE', '05', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8462, 'B05-02-12-01', 'STORAGE', '05', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8463, 'B05-02-12-02', 'STORAGE', '05', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8464, 'B05-02-12-03', 'STORAGE', '05', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8465, 'B05-02-13-01', 'STORAGE', '05', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8466, 'B05-02-13-02', 'STORAGE', '05', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8467, 'B05-02-13-03', 'STORAGE', '05', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8468, 'B05-02-14-01', 'STORAGE', '05', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8469, 'B05-02-14-02', 'STORAGE', '05', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8470, 'B05-02-14-03', 'STORAGE', '05', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8471, 'B05-02-15-01', 'STORAGE', '05', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8472, 'B05-02-15-02', 'STORAGE', '05', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8473, 'B05-02-15-03', 'STORAGE', '05', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:11:58', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8474, 'B06-01-01-01', 'STORAGE', '06', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8475, 'B06-01-01-02', 'STORAGE', '06', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8476, 'B06-01-01-03', 'STORAGE', '06', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8477, 'B06-01-02-01', 'STORAGE', '06', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8478, 'B06-01-02-02', 'STORAGE', '06', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8479, 'B06-01-02-03', 'STORAGE', '06', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8480, 'B06-01-03-01', 'STORAGE', '06', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8481, 'B06-01-03-02', 'STORAGE', '06', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8482, 'B06-01-03-03', 'STORAGE', '06', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8483, 'B06-01-04-01', 'STORAGE', '06', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8484, 'B06-01-04-02', 'STORAGE', '06', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8485, 'B06-01-04-03', 'STORAGE', '06', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8486, 'B06-01-05-01', 'STORAGE', '06', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8487, 'B06-01-05-02', 'STORAGE', '06', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8488, 'B06-01-05-03', 'STORAGE', '06', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8489, 'B06-01-06-01', 'STORAGE', '06', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8490, 'B06-01-06-02', 'STORAGE', '06', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8491, 'B06-01-06-03', 'STORAGE', '06', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8492, 'B06-01-07-01', 'STORAGE', '06', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8493, 'B06-01-07-02', 'STORAGE', '06', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8494, 'B06-01-07-03', 'STORAGE', '06', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8495, 'B06-01-08-01', 'STORAGE', '06', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8496, 'B06-01-08-02', 'STORAGE', '06', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8497, 'B06-01-08-03', 'STORAGE', '06', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8498, 'B06-01-09-01', 'STORAGE', '06', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8499, 'B06-01-09-02', 'STORAGE', '06', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8500, 'B06-01-09-03', 'STORAGE', '06', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8501, 'B06-01-10-01', 'STORAGE', '06', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8502, 'B06-01-10-02', 'STORAGE', '06', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8503, 'B06-01-10-03', 'STORAGE', '06', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8504, 'B06-01-11-01', 'STORAGE', '06', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8505, 'B06-01-11-02', 'STORAGE', '06', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8506, 'B06-01-11-03', 'STORAGE', '06', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8507, 'B06-01-12-01', 'STORAGE', '06', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8508, 'B06-01-12-02', 'STORAGE', '06', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8509, 'B06-01-12-03', 'STORAGE', '06', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8510, 'B06-01-13-01', 'STORAGE', '06', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8511, 'B06-01-13-02', 'STORAGE', '06', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8512, 'B06-01-13-03', 'STORAGE', '06', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8513, 'B06-01-14-01', 'STORAGE', '06', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8514, 'B06-01-14-02', 'STORAGE', '06', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8515, 'B06-01-14-03', 'STORAGE', '06', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8516, 'B06-01-15-01', 'STORAGE', '06', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8517, 'B06-01-15-02', 'STORAGE', '06', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8518, 'B06-01-15-03', 'STORAGE', '06', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8519, 'B06-02-01-01', 'STORAGE', '06', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8520, 'B06-02-01-02', 'STORAGE', '06', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8521, 'B06-02-01-03', 'STORAGE', '06', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8522, 'B06-02-02-01', 'STORAGE', '06', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8523, 'B06-02-02-02', 'STORAGE', '06', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8524, 'B06-02-02-03', 'STORAGE', '06', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8525, 'B06-02-03-01', 'STORAGE', '06', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8526, 'B06-02-03-02', 'STORAGE', '06', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8527, 'B06-02-03-03', 'STORAGE', '06', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8528, 'B06-02-04-01', 'STORAGE', '06', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8529, 'B06-02-04-02', 'STORAGE', '06', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8530, 'B06-02-04-03', 'STORAGE', '06', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8531, 'B06-02-05-01', 'STORAGE', '06', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8532, 'B06-02-05-02', 'STORAGE', '06', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8533, 'B06-02-05-03', 'STORAGE', '06', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8534, 'B06-02-06-01', 'STORAGE', '06', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8535, 'B06-02-06-02', 'STORAGE', '06', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8536, 'B06-02-06-03', 'STORAGE', '06', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8537, 'B06-02-07-01', 'STORAGE', '06', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8538, 'B06-02-07-02', 'STORAGE', '06', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8539, 'B06-02-07-03', 'STORAGE', '06', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8540, 'B06-02-08-01', 'STORAGE', '06', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8541, 'B06-02-08-02', 'STORAGE', '06', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8542, 'B06-02-08-03', 'STORAGE', '06', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8543, 'B06-02-09-01', 'STORAGE', '06', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8544, 'B06-02-09-02', 'STORAGE', '06', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8545, 'B06-02-09-03', 'STORAGE', '06', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8546, 'B06-02-10-01', 'STORAGE', '06', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8547, 'B06-02-10-02', 'STORAGE', '06', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8548, 'B06-02-10-03', 'STORAGE', '06', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8549, 'B06-02-11-01', 'STORAGE', '06', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8550, 'B06-02-11-02', 'STORAGE', '06', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8551, 'B06-02-11-03', 'STORAGE', '06', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8552, 'B06-02-12-01', 'STORAGE', '06', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8553, 'B06-02-12-02', 'STORAGE', '06', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8554, 'B06-02-12-03', 'STORAGE', '06', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8555, 'B06-02-13-01', 'STORAGE', '06', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8556, 'B06-02-13-02', 'STORAGE', '06', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8557, 'B06-02-13-03', 'STORAGE', '06', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8558, 'B06-02-14-01', 'STORAGE', '06', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8559, 'B06-02-14-02', 'STORAGE', '06', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8560, 'B06-02-14-03', 'STORAGE', '06', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8561, 'B06-02-15-01', 'STORAGE', '06', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8562, 'B06-02-15-02', 'STORAGE', '06', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8563, 'B06-02-15-03', 'STORAGE', '06', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:12:29', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8564, 'B03-02-01-01', 'STORAGE', '03', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8565, 'B03-02-01-02', 'STORAGE', '03', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8566, 'B03-02-01-03', 'STORAGE', '03', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8567, 'B03-02-02-01', 'STORAGE', '03', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8568, 'B03-02-02-02', 'STORAGE', '03', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8569, 'B03-02-02-03', 'STORAGE', '03', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8570, 'B03-02-03-01', 'STORAGE', '03', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8571, 'B03-02-03-02', 'STORAGE', '03', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8572, 'B03-02-03-03', 'STORAGE', '03', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8573, 'B03-02-04-01', 'STORAGE', '03', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8574, 'B03-02-04-02', 'STORAGE', '03', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8575, 'B03-02-04-03', 'STORAGE', '03', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8576, 'B03-02-05-01', 'STORAGE', '03', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:12', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8577, 'B03-02-05-02', 'STORAGE', '03', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8578, 'B03-02-05-03', 'STORAGE', '03', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8579, 'B03-02-06-01', 'STORAGE', '03', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8580, 'B03-02-06-02', 'STORAGE', '03', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8581, 'B03-02-06-03', 'STORAGE', '03', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8582, 'B03-02-07-01', 'STORAGE', '03', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8583, 'B03-02-07-02', 'STORAGE', '03', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8584, 'B03-02-07-03', 'STORAGE', '03', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8585, 'B03-02-08-01', 'STORAGE', '03', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8586, 'B03-02-08-02', 'STORAGE', '03', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8587, 'B03-02-08-03', 'STORAGE', '03', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8588, 'B03-02-09-01', 'STORAGE', '03', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8589, 'B03-02-09-02', 'STORAGE', '03', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8590, 'B03-02-09-03', 'STORAGE', '03', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8591, 'B03-02-10-01', 'STORAGE', '03', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8592, 'B03-02-10-02', 'STORAGE', '03', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8593, 'B03-02-10-03', 'STORAGE', '03', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8594, 'B03-02-11-01', 'STORAGE', '03', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8595, 'B03-02-11-02', 'STORAGE', '03', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8596, 'B03-02-11-03', 'STORAGE', '03', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8597, 'B03-02-12-01', 'STORAGE', '03', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8598, 'B03-02-12-02', 'STORAGE', '03', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8599, 'B03-02-12-03', 'STORAGE', '03', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8600, 'B03-02-13-01', 'STORAGE', '03', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8601, 'B03-02-13-02', 'STORAGE', '03', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8602, 'B03-02-13-03', 'STORAGE', '03', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8603, 'B03-02-14-01', 'STORAGE', '03', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8604, 'B03-02-14-02', 'STORAGE', '03', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8605, 'B03-02-14-03', 'STORAGE', '03', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8606, 'B03-02-15-01', 'STORAGE', '03', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8607, 'B03-02-15-02', 'STORAGE', '03', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8608, 'B03-02-15-03', 'STORAGE', '03', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8609, 'B03-02-16-01', 'STORAGE', '03', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8610, 'B03-02-16-02', 'STORAGE', '03', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8611, 'B03-02-16-03', 'STORAGE', '03', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8612, 'B03-02-17-01', 'STORAGE', '03', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8613, 'B03-02-17-02', 'STORAGE', '03', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8614, 'B03-02-17-03', 'STORAGE', '03', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8615, 'B03-02-18-01', 'STORAGE', '03', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8616, 'B03-02-18-02', 'STORAGE', '03', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8617, 'B03-02-18-03', 'STORAGE', '03', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8618, 'B03-02-19-01', 'STORAGE', '03', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8619, 'B03-02-19-02', 'STORAGE', '03', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8620, 'B03-02-19-03', 'STORAGE', '03', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8621, 'B03-02-20-01', 'STORAGE', '03', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8622, 'B03-02-20-02', 'STORAGE', '03', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8623, 'B03-02-20-03', 'STORAGE', '03', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8624, 'B03-02-21-01', 'STORAGE', '03', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8625, 'B03-02-21-02', 'STORAGE', '03', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8626, 'B03-02-21-03', 'STORAGE', '03', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8627, 'B03-02-22-01', 'STORAGE', '03', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8628, 'B03-02-22-02', 'STORAGE', '03', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8629, 'B03-02-22-03', 'STORAGE', '03', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8630, 'B03-02-23-01', 'STORAGE', '03', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8631, 'B03-02-23-02', 'STORAGE', '03', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8632, 'B03-02-23-03', 'STORAGE', '03', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8633, 'B03-02-24-01', 'STORAGE', '03', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8634, 'B03-02-24-02', 'STORAGE', '03', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8635, 'B03-02-24-03', 'STORAGE', '03', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8636, 'B03-02-25-01', 'STORAGE', '03', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8637, 'B03-02-25-02', 'STORAGE', '03', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8638, 'B03-02-25-03', 'STORAGE', '03', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8639, 'B03-02-26-01', 'STORAGE', '03', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8640, 'B03-02-26-02', 'STORAGE', '03', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8641, 'B03-02-26-03', 'STORAGE', '03', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8642, 'B03-02-27-01', 'STORAGE', '03', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8643, 'B03-02-27-02', 'STORAGE', '03', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8644, 'B03-02-27-03', 'STORAGE', '03', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8645, 'B03-02-28-01', 'STORAGE', '03', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8646, 'B03-02-28-02', 'STORAGE', '03', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8647, 'B03-02-28-03', 'STORAGE', '03', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8648, 'B03-02-29-01', 'STORAGE', '03', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8649, 'B03-02-29-02', 'STORAGE', '03', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8650, 'B03-02-29-03', 'STORAGE', '03', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8651, 'B03-02-30-01', 'STORAGE', '03', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8652, 'B03-02-30-02', 'STORAGE', '03', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8653, 'B03-02-30-03', 'STORAGE', '03', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8654, 'B03-02-31-01', 'STORAGE', '03', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8655, 'B03-02-31-02', 'STORAGE', '03', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8656, 'B03-02-31-03', 'STORAGE', '03', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8657, 'B03-02-32-01', 'STORAGE', '03', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8658, 'B03-02-32-02', 'STORAGE', '03', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8659, 'B03-02-32-03', 'STORAGE', '03', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8660, 'B03-02-33-01', 'STORAGE', '03', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8661, 'B03-02-33-02', 'STORAGE', '03', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8662, 'B03-02-33-03', 'STORAGE', '03', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8663, 'B03-02-34-01', 'STORAGE', '03', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-02 13:10:47');
INSERT INTO `t_location` VALUES (8664, 'B03-02-34-02', 'STORAGE', '03', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8665, 'B03-02-34-03', 'STORAGE', '03', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8666, 'B03-02-35-01', 'STORAGE', '03', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8667, 'B03-02-35-02', 'STORAGE', '03', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8668, 'B03-02-35-03', 'STORAGE', '03', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8669, 'B03-02-36-01', 'DOCK', '03', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8670, 'B03-02-36-02', 'STORAGE', '03', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8671, 'B03-02-36-03', 'STORAGE', '03', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8672, 'B03-02-37-01', 'STORAGE', '03', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8673, 'B03-02-37-02', 'STORAGE', '03', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8674, 'B03-02-37-03', 'STORAGE', '03', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8675, 'B03-02-38-01', 'STORAGE', '03', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8676, 'B03-02-38-02', 'STORAGE', '03', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8677, 'B03-02-38-03', 'STORAGE', '03', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8678, 'B03-02-39-01', 'STORAGE', '03', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8679, 'B03-02-39-02', 'STORAGE', '03', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8680, 'B03-02-39-03', 'STORAGE', '03', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8681, 'B03-02-40-01', 'STORAGE', '03', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8682, 'B03-02-40-02', 'STORAGE', '03', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8683, 'B03-02-40-03', 'STORAGE', '03', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8684, 'B03-02-41-01', 'STORAGE', '03', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8685, 'B03-02-41-02', 'STORAGE', '03', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8686, 'B03-02-41-03', 'STORAGE', '03', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8687, 'B03-02-42-01', 'STORAGE', '03', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8688, 'B03-02-42-02', 'STORAGE', '03', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8689, 'B03-02-42-03', 'STORAGE', '03', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8690, 'B03-02-43-01', 'STORAGE', '03', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8691, 'B03-02-43-02', 'STORAGE', '03', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8692, 'B03-02-43-03', 'STORAGE', '03', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:52');
INSERT INTO `t_location` VALUES (8693, 'B03-02-44-01', 'STORAGE', '03', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8694, 'B03-02-44-02', 'STORAGE', '03', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8695, 'B03-02-44-03', 'STORAGE', '03', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:51');
INSERT INTO `t_location` VALUES (8696, 'B03-02-45-01', 'STORAGE', '03', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8697, 'B03-02-45-02', 'STORAGE', '03', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');
INSERT INTO `t_location` VALUES (8698, 'B03-02-45-03', 'STORAGE', '03', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-08-07 11:40:13', '2026-09-01 10:13:50');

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
  `station_mapping` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'IO工位映射(逗号分隔,8路)',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_code`(`device_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device
-- ----------------------------
INSERT INTO `t_plc_device` VALUES (4, 'DEV-S7-02', '2号输送线PLC(S7-1500)', '127.0.0.1', 102, 0, 1, 'S7-1500', 3000, 3000, 1, '输送线B段主控', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'S7', 1, 'S7-1500-STD', '输送线B段', NULL);
INSERT INTO `t_plc_device` VALUES (5, 'DEV-S7-03', '3号堆垛机PLC(S7-1200)', '127.0.0.1', 103, 0, 1, 'S7-1200', 3000, 3000, 1, '堆垛机控制（当前停用）', '2026-08-09 09:00:00', '2026-08-09 20:24:32', 'S7', 1, 'S7-1200-STD', '堆垛机区', NULL);
INSERT INTO `t_plc_device` VALUES (6, 'DEV-MB-02', '空压机Modbus采集', '127.0.0.1', 502, 0, 1, NULL, 3000, 3000, 1, '动力区空压机', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'MODBUS_TCP', 1, 'MODBUS-TCP-COMPRESSOR', '动力区', NULL);
INSERT INTO `t_plc_device` VALUES (7, 'DEV-IO-02', '出库口IO模块', '127.0.0.1', 10002, 0, 1, NULL, 3000, 3000, 1, '出库口4路光电', '2026-08-09 09:00:00', '2026-08-09 20:08:11', 'MODBUS_IO', 1, 'IO-MODULE-4CH', '出库区', 'dock01,CH-02,CH-03,CH-03,CH-05,CH-06,CH-07,CH-08');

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
) ENGINE = InnoDB AUTO_INCREMENT = 34 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备运行统计表' ROW_FORMAT = Dynamic;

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
INSERT INTO `t_plc_device_stats` VALUES (22, 'DEV-S7-02', '2026-08-29', 2, 1, 503, 503, 4, 4, '2026-08-29 16:08:37', '2026-08-29 11:13:15', 'ONLINE', '2026-08-29 11:13:08', '2026-08-29 11:13:08');
INSERT INTO `t_plc_device_stats` VALUES (23, 'DEV-MB-02', '2026-08-29', 1, 1, 188, 188, 0, 0, '2026-08-29 11:13:09', '2026-08-29 11:13:14', 'ONLINE', '2026-08-29 11:13:09', '2026-08-29 11:13:09');
INSERT INTO `t_plc_device_stats` VALUES (24, 'DEV-S7-03', '2026-08-29', 2, 1, 200, 200, 0, 0, '2026-08-29 16:08:38', '2026-08-29 11:13:13', 'ONLINE', '2026-08-29 11:13:09', '2026-08-29 11:13:09');
INSERT INTO `t_plc_device_stats` VALUES (25, 'DEV-IO-02', '2026-08-29', 2, 1, 0, 0, 0, 0, '2026-08-29 11:13:21', '2026-08-29 11:13:14', 'ONLINE', '2026-08-29 11:13:14', '2026-08-29 11:13:14');
INSERT INTO `t_plc_device_stats` VALUES (26, 'DEV-S7-02', '2026-08-30', 0, 0, 3401, 3401, 15, 15, NULL, NULL, 'ONLINE', '2026-08-30 19:36:34', '2026-08-30 19:36:34');
INSERT INTO `t_plc_device_stats` VALUES (27, 'DEV-S7-02', '2026-08-31', 0, 0, 18668, 18668, 2, 2, NULL, NULL, 'ONLINE', '2026-08-31 08:37:52', '2026-08-31 08:37:52');
INSERT INTO `t_plc_device_stats` VALUES (28, 'DEV-MB-02', '2026-09-01', 0, 1, 2, 2, 0, 0, NULL, '2026-09-01 13:41:44', 'OFFLINE', '2026-09-01 11:19:07', '2026-09-01 11:19:07');
INSERT INTO `t_plc_device_stats` VALUES (29, 'DEV-IO-02', '2026-09-01', 0, 1, 0, 0, 14, 8, NULL, '2026-09-01 13:41:44', 'OFFLINE', '2026-09-01 11:30:54', '2026-09-01 11:30:54');
INSERT INTO `t_plc_device_stats` VALUES (30, 'DEV-S7-02', '2026-09-01', 0, 1, 0, 0, 102, 85, NULL, '2026-09-01 13:41:43', 'OFFLINE', '2026-09-01 13:13:39', '2026-09-01 13:13:39');
INSERT INTO `t_plc_device_stats` VALUES (31, 'DEV-S7-02', '2026-09-03', 0, 0, 24, 24, 0, 0, NULL, NULL, 'ONLINE', '2026-09-03 09:01:14', '2026-09-03 09:01:14');
INSERT INTO `t_plc_device_stats` VALUES (32, 'DEV-IO-02', '2026-09-03', 0, 0, 0, 0, 1, 1, NULL, NULL, 'OFFLINE', '2026-09-03 09:19:17', '2026-09-03 09:19:17');
INSERT INTO `t_plc_device_stats` VALUES (33, 'DEV-MB-02', '2026-09-03', 0, 0, 1192, 1192, 12, 12, NULL, NULL, 'ONLINE', '2026-09-03 09:51:34', '2026-09-03 09:51:34');

-- ----------------------------
-- Table structure for t_plc_product
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_product`;
CREATE TABLE `t_plc_product`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '产品编码(唯一)',
  `product_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '产品名称',
  `protocol` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '协议: S7 / MODBUS_TCP / MODBUS_IO',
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
INSERT INTO `t_plc_rule` VALUES (1, 'RULE-PRESSURE-LOW', '空压机气压过低告警', 0, 'EDGE', 0, NULL, 0, 10000, 'FAIL', 'ALARM_NATIVE', '{\"alarmLevel\":\"CRITICAL\",\"alarmType\":\"OVER_LIMIT\",\"message\":\"设备 {deviceCode} 气压过低: ${press}MPa\"}', '{\"deviceCode\":\"${deviceCode}\",\"press\":${press}}', '空压机压力 < 6.0 MPa 触发本地告警', '2026-08-09 09:00:00', '2026-09-03 10:01:01');
INSERT INTO `t_plc_rule` VALUES (2, 'RULE-STACK-LEVEL', '堆高超限停输送', 0, 'EDGE', 0, NULL, 0, 5000, 'FAIL', 'WRITE,EVENT', '{\"url\":\"http://localhost:8080/api/wcs/stack/callback\",\"method\":\"POST\"}', '{\"deviceCode\":\"${deviceCode}\",\"height\":${height}}', '堆高 > 12 层 → 写停止输送 + 通知业务', '2026-08-09 09:00:00', '2026-08-12 09:07:17');
INSERT INTO `t_plc_rule` VALUES (3, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 0, 'EDGE', 1000, '', 0, 0, 'SKIP', 'WEBHOOK', '{\"url\":\"http://localhost:8080/api/wcs/dock/occupied\",\"method\":\"POST\"}', '{\"deviceCode\":\"${deviceCode}\",\"occupied\":${occupied}}', '出库口1光电遮挡持续2秒 → 上报占用', '2026-08-09 09:00:00', '2026-09-03 13:22:05');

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
) ENGINE = InnoDB AUTO_INCREMENT = 137 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '规则动作执行日志' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_action_log
-- ----------------------------
INSERT INTO `t_plc_rule_action_log` VALUES (136, 117, 'RULE-DOCK-OCCUPIED', 'WEBHOOK', 0, 42, 'Webhook 推送失败: RULE-DOCK-OCCUPIED -> I/O error on POST request for \"http://localhost:8080/api/wcs/dock/occupied\": Connection refused: connect', '{\"deviceCode\":\"${deviceCode}\",\"occupied\":${occupied}}', '2026-09-03 12:55:44');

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
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则-条件行' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_condition
-- ----------------------------
INSERT INTO `t_plc_rule_condition` VALUES (1, 3, 'DEV-MB-02', 'airPressure', '4x100', 'REAL', 'LT', '6.0', 'press', NULL, 1, '气压低于6.0MPa', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_rule_condition` VALUES (2, 4, 'DEV-S7-02', 'stackHeight', 'DB1.DBW4', 'INT', 'GT', '12', 'height', NULL, 1, '堆高超过12层', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_rule_condition` VALUES (3, 5, 'DEV-IO-02', 'dock01', '1x0', 'BOOL', 'TRUE', NULL, 'occupied', NULL, 1, '出库口1光电遮挡', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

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
) ENGINE = InnoDB AUTO_INCREMENT = 118 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '规则触发历史记录' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_fire_history
-- ----------------------------
INSERT INTO `t_plc_rule_fire_history` VALUES (70, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:55');
INSERT INTO `t_plc_rule_fire_history` VALUES (71, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:55');
INSERT INTO `t_plc_rule_fire_history` VALUES (72, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:55');
INSERT INTO `t_plc_rule_fire_history` VALUES (73, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:56');
INSERT INTO `t_plc_rule_fire_history` VALUES (74, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:56');
INSERT INTO `t_plc_rule_fire_history` VALUES (75, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:56');
INSERT INTO `t_plc_rule_fire_history` VALUES (76, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:56');
INSERT INTO `t_plc_rule_fire_history` VALUES (77, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 5}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 5, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:43:56');
INSERT INTO `t_plc_rule_fire_history` VALUES (78, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:50:48');
INSERT INTO `t_plc_rule_fire_history` VALUES (79, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 3}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 3, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:52:01');
INSERT INTO `t_plc_rule_fire_history` VALUES (80, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:20');
INSERT INTO `t_plc_rule_fire_history` VALUES (81, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:21');
INSERT INTO `t_plc_rule_fire_history` VALUES (82, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:22');
INSERT INTO `t_plc_rule_fire_history` VALUES (83, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:23');
INSERT INTO `t_plc_rule_fire_history` VALUES (84, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:24');
INSERT INTO `t_plc_rule_fire_history` VALUES (85, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:52:25');
INSERT INTO `t_plc_rule_fire_history` VALUES (86, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 7}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 7, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 09:53:03');
INSERT INTO `t_plc_rule_fire_history` VALUES (87, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 3}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 3, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 09:53:14');
INSERT INTO `t_plc_rule_fire_history` VALUES (88, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 33}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 33, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:01:23');
INSERT INTO `t_plc_rule_fire_history` VALUES (89, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": null}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": null, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:01:30');
INSERT INTO `t_plc_rule_fire_history` VALUES (90, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": null}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": null, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:01:31');
INSERT INTO `t_plc_rule_fire_history` VALUES (91, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 6}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 6, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:01:48');
INSERT INTO `t_plc_rule_fire_history` VALUES (92, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 6}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 6, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:01:50');
INSERT INTO `t_plc_rule_fire_history` VALUES (93, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": null}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": null, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:02:39');
INSERT INTO `t_plc_rule_fire_history` VALUES (94, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 6}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 6, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:04:25');
INSERT INTO `t_plc_rule_fire_history` VALUES (95, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 2}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 2, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:04:26');
INSERT INTO `t_plc_rule_fire_history` VALUES (96, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 10:04:49');
INSERT INTO `t_plc_rule_fire_history` VALUES (97, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 6}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 6, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:36:29');
INSERT INTO `t_plc_rule_fire_history` VALUES (98, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 2}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 2, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:37:36');
INSERT INTO `t_plc_rule_fire_history` VALUES (99, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": null}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": null, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:37:39');
INSERT INTO `t_plc_rule_fire_history` VALUES (100, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 7}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 7, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:37:45');
INSERT INTO `t_plc_rule_fire_history` VALUES (101, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 2}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 2, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 10:41:16');
INSERT INTO `t_plc_rule_fire_history` VALUES (102, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 23}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 23, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:41:53');
INSERT INTO `t_plc_rule_fire_history` VALUES (103, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 0, '{\"press\": 2}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 2, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 10:42:02');
INSERT INTO `t_plc_rule_fire_history` VALUES (104, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 3}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 3, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 10:42:13');
INSERT INTO `t_plc_rule_fire_history` VALUES (105, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 10:52:59');
INSERT INTO `t_plc_rule_fire_history` VALUES (106, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:07:22');
INSERT INTO `t_plc_rule_fire_history` VALUES (107, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:11:36');
INSERT INTO `t_plc_rule_fire_history` VALUES (108, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:23:50');
INSERT INTO `t_plc_rule_fire_history` VALUES (109, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 0, 0, '{\"press\": 6}', '[{\"ok\": false, \"alias\": \"press\", \"error\": null, \"value\": 6, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', NULL, NULL, '2026-09-03 11:25:45');
INSERT INTO `t_plc_rule_fire_history` VALUES (110, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 1}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 1, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:25:52');
INSERT INTO `t_plc_rule_fire_history` VALUES (111, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:26:35');
INSERT INTO `t_plc_rule_fire_history` VALUES (112, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:29:08');
INSERT INTO `t_plc_rule_fire_history` VALUES (113, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:32:08');
INSERT INTO `t_plc_rule_fire_history` VALUES (114, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:36:21');
INSERT INTO `t_plc_rule_fire_history` VALUES (115, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 11:40:27');
INSERT INTO `t_plc_rule_fire_history` VALUES (116, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 12:54:34');
INSERT INTO `t_plc_rule_fire_history` VALUES (117, 'RULE-DOCK-OCCUPIED', '出库口占用通知', 'DEV-MB-02', 1, 1, '{\"press\": 0}', '[{\"ok\": true, \"alias\": \"press\", \"error\": null, \"value\": 0, \"varName\": \"airPressure\", \"operator\": \"LT\", \"deviceCode\": \"DEV-MB-02\", \"varAddress\": \"4x100\", \"expectedValue\": \"6.0\"}]', 'WEBHOOK', NULL, '2026-09-03 12:55:44');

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
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_device_var`(`device_code`, `var_name`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 26 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量点表配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable
-- ----------------------------
INSERT INTO `t_plc_variable` VALUES (2, 'DEV-S7-02', 'palletAtDock', 'DB1.DBX0.0', 'BOOL', 'READ', 0, 1000, 0, 0, '托盘到位信号', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (3, 'DEV-S7-02', 'liftUpDone', 'DB1.DBX0.1', 'BOOL', 'READ', 0, 1000, 0, 0, '顶升到位', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (4, 'DEV-S7-02', 'liftDownDone', 'DB1.DBX0.2', 'BOOL', 'READ', 0, 1000, 0, 0, '下降到位', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (5, 'DEV-S7-02', 'conveyorFwd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送正转命令(写后校验)', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (6, 'DEV-S7-02', 'conveyorRev', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '输送反转命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (7, 'DEV-S7-02', 'stackHeight', 'DB1.DBW4', 'INT', 'READ', 0, 1000, 0, 0, '当前堆高(层)', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (8, 'DEV-S7-02', 'flowRate', 'DB1.DBD8', 'REAL', 'READ', 0, 1000, 0, 0, '物料流量 t/h', '2026-08-09 09:00:00', '2026-09-03 09:01:13');
INSERT INTO `t_plc_variable` VALUES (9, 'DEV-S7-03', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ', 0, 1000, 0, 0, 'AGV到位信号', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (10, 'DEV-S7-03', 'convRun', 'DB1.DBX0.1', 'BOOL', 'READ', 0, 1000, 0, 0, '输送线运行状态', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (11, 'DEV-S7-03', 'faultCode', 'DB1.DBW2', 'INT', 'READ', 0, 1000, 0, 0, '故障码 0=正常', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (12, 'DEV-S7-03', 'motorTemp', 'DB1.DBD4', 'REAL', 'READ', 0, 1000, 0, 0, '电机温度 ℃', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (13, 'DEV-S7-03', 'motorSpeed', 'DB1.DBD8', 'REAL', 'READ', 0, 1000, 0, 0, '电机转速 rpm', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (14, 'DEV-S7-03', 'sysReady', 'M0.0', 'BOOL', 'READ', 0, 1000, 0, 0, '系统就绪', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (15, 'DEV-S7-03', 'startCmd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '启动命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (16, 'DEV-S7-03', 'stopCmd', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '停止命令(写后校验)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (17, 'DEV-S7-03', 'speedSet', 'DB1.DBD12', 'REAL', 'WRITE', 0, 1000, 0, 0, '速度设定', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (18, 'DEV-MB-02', 'airPressure', '4x100', 'REAL', 'READ_WRITE', 0, 1000, 0, 0, '空气压力 MPa', '2026-08-09 09:00:00', '2026-09-03 09:51:30');
INSERT INTO `t_plc_variable` VALUES (19, 'DEV-MB-02', 'runHours', '4x102', 'REAL', 'READ', 0, 1000, 0, 0, '累计运行小时', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (20, 'DEV-MB-02', 'motorFreq', '4x104', 'REAL', 'READ', 0, 1000, 0, 0, '运行频率 Hz', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (21, 'DEV-MB-02', 'startStopCmd', '0x0', 'BOOL', 'WRITE', 0, 1000, 0, 0, '启停命令(0停1启)', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (22, 'DEV-IO-02', 'dock01', '1x0', 'BOOL', 'READ_WRITE', 0, 500, 0, 0, '出库口1光电', '2026-08-09 09:00:00', '2026-09-01 11:30:50');
INSERT INTO `t_plc_variable` VALUES (23, 'DEV-IO-02', 'dock02', '1x1', 'BOOL', 'READ', 0, 500, 0, 0, '出库口2光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (24, 'DEV-IO-02', 'dock03', '1x2', 'BOOL', 'READ', 0, 500, 0, 0, '出库口3光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');
INSERT INTO `t_plc_variable` VALUES (25, 'DEV-IO-02', 'dock04', '1x3', 'BOOL', 'READ', 0, 500, 0, 0, '出库口4光电', '2026-08-09 09:00:00', '2026-08-09 09:00:00');

-- ----------------------------
-- Table structure for t_plc_variable_record
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record`;
CREATE TABLE `t_plc_variable_record`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '变量值(文本化: 布尔true/false、数字字符串、STRING原文)',
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record
-- ----------------------------

-- ----------------------------
-- Table structure for t_plc_variable_record_202608
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record_202608`;
CREATE TABLE `t_plc_variable_record_202608`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '变量值(文本化)',
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 255 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record_202608
-- ----------------------------
INSERT INTO `t_plc_variable_record_202608` VALUES (1, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (2, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (3, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (4, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (5, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (6, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (7, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (8, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 19:35:38');
INSERT INTO `t_plc_variable_record_202608` VALUES (9, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (10, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (11, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (12, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (13, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (14, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (15, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (16, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (17, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (18, 'DEV-IO-02', 'CH-04', 'true', '2026-08-30 19:35:50');
INSERT INTO `t_plc_variable_record_202608` VALUES (19, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (20, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (21, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (22, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (23, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (24, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (25, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (26, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 19:38:02');
INSERT INTO `t_plc_variable_record_202608` VALUES (27, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 19:38:03');
INSERT INTO `t_plc_variable_record_202608` VALUES (28, 'DEV-IO-02', 'CH-04', 'true', '2026-08-30 19:38:03');
INSERT INTO `t_plc_variable_record_202608` VALUES (29, 'DEV-S7-02', 'conveyorFwd', 'true', '2026-08-30 19:39:48');
INSERT INTO `t_plc_variable_record_202608` VALUES (30, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-30 19:40:20');
INSERT INTO `t_plc_variable_record_202608` VALUES (31, 'DEV-S7-02', 'conveyorFwd', 'true', '2026-08-30 19:40:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (32, 'DEV-S7-02', 'stackHeight', '0', '2026-08-30 19:42:04');
INSERT INTO `t_plc_variable_record_202608` VALUES (33, 'DEV-S7-02', 'stackHeight', '123', '2026-08-30 19:42:26');
INSERT INTO `t_plc_variable_record_202608` VALUES (34, 'DEV-S7-02', 'stackHeight', '11', '2026-08-30 19:42:28');
INSERT INTO `t_plc_variable_record_202608` VALUES (35, 'DEV-S7-02', 'stackHeight', '222', '2026-08-30 19:42:31');
INSERT INTO `t_plc_variable_record_202608` VALUES (36, 'DEV-S7-02', 'conveyorRev', 'false', '2026-08-30 19:53:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (37, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (38, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (39, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (40, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (41, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (42, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (43, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (44, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (45, 'DEV-IO-02', 'CH-01', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (46, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (47, 'DEV-IO-02', 'CH-03', 'false', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (48, 'DEV-IO-02', 'CH-04', 'true', '2026-08-30 19:54:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (49, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-30 19:54:14');
INSERT INTO `t_plc_variable_record_202608` VALUES (50, 'DEV-S7-02', 'stackHeight', '0', '2026-08-30 19:54:14');
INSERT INTO `t_plc_variable_record_202608` VALUES (51, 'DEV-S7-02', 'stackHeight', '', '2026-08-30 19:58:53');
INSERT INTO `t_plc_variable_record_202608` VALUES (52, 'DEV-S7-02', 'stackHeight', 'fdfdsfds', '2026-08-30 19:59:03');
INSERT INTO `t_plc_variable_record_202608` VALUES (53, 'DEV-S7-02', 'stackHeight', '0', '2026-08-30 19:59:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (54, 'DEV-S7-02', 'stackHeight', '1', '2026-08-30 19:59:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (55, 'DEV-S7-02', 'conveyorFwd', 'true', '2026-08-30 20:04:14');
INSERT INTO `t_plc_variable_record_202608` VALUES (56, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-30 20:04:46');
INSERT INTO `t_plc_variable_record_202608` VALUES (57, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (58, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (59, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (60, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (61, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (62, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (63, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (64, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (65, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (66, 'DEV-IO-02', 'CH-03', 'false', '2026-08-30 20:16:32');
INSERT INTO `t_plc_variable_record_202608` VALUES (67, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-30 20:16:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (68, 'DEV-S7-02', 'stackHeight', '0', '2026-08-30 20:16:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (69, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (70, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (71, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (72, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (73, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (74, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (75, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (76, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 21:05:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (77, 'DEV-IO-02', 'CH-01', 'false', '2026-08-30 21:05:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (78, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 21:05:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (79, 'DEV-IO-02', 'CH-03', 'false', '2026-08-30 21:05:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (80, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (81, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (82, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (83, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (84, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (85, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (86, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (87, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (88, 'DEV-IO-02', 'CH-02', 'true', '2026-08-30 21:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (89, 'DEV-IO-02', 'CH-01', 'true', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (90, 'DEV-IO-02', 'CH-02', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (91, 'DEV-IO-02', 'CH-03', 'true', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (92, 'DEV-IO-02', 'CH-04', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (93, 'DEV-IO-02', 'CH-05', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (94, 'DEV-IO-02', 'CH-06', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (95, 'DEV-IO-02', 'CH-07', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (96, 'DEV-IO-02', 'CH-08', 'false', '2026-08-30 22:08:35');
INSERT INTO `t_plc_variable_record_202608` VALUES (97, 'DEV-IO-02', 'CH-01', 'false', '2026-08-30 22:08:36');
INSERT INTO `t_plc_variable_record_202608` VALUES (98, 'DEV-IO-02', 'CH-03', 'false', '2026-08-30 22:08:36');
INSERT INTO `t_plc_variable_record_202608` VALUES (99, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (100, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (101, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (102, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (103, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (104, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (105, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (106, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (107, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (108, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (109, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 08:22:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (110, 'DEV-S7-02', 'palletAtDock', 'false', '2026-08-31 08:37:52');
INSERT INTO `t_plc_variable_record_202608` VALUES (111, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 08:37:53');
INSERT INTO `t_plc_variable_record_202608` VALUES (112, 'DEV-S7-02', 'conveyorRev', 'false', '2026-08-31 08:37:53');
INSERT INTO `t_plc_variable_record_202608` VALUES (113, 'DEV-S7-02', 'liftDownDone', 'false', '2026-08-31 08:37:54');
INSERT INTO `t_plc_variable_record_202608` VALUES (114, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (115, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (116, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (117, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (118, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (119, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (120, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (121, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (122, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 11:16:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (123, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 11:16:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (124, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 11:16:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (125, 'DEV-S7-02', 'stackHeight', '222', '2026-08-31 11:16:30');
INSERT INTO `t_plc_variable_record_202608` VALUES (126, 'DEV-S7-02', 'conveyorFwd', 'true', '2026-08-31 11:16:43');
INSERT INTO `t_plc_variable_record_202608` VALUES (127, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (128, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (129, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (130, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (131, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (132, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (133, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (134, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (135, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (136, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 12:49:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (137, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 12:49:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (138, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 12:49:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (139, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (140, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (141, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (142, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (143, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (144, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (145, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (146, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 12:57:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (147, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 12:57:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (148, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 12:57:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (149, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 12:57:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (150, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 12:57:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (151, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 12:57:42');
INSERT INTO `t_plc_variable_record_202608` VALUES (152, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 12:57:42');
INSERT INTO `t_plc_variable_record_202608` VALUES (153, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (154, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (155, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (156, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (157, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (158, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (159, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (160, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 13:15:39');
INSERT INTO `t_plc_variable_record_202608` VALUES (161, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 13:15:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (162, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 13:15:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (163, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 13:15:40');
INSERT INTO `t_plc_variable_record_202608` VALUES (164, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 13:15:42');
INSERT INTO `t_plc_variable_record_202608` VALUES (165, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 13:15:42');
INSERT INTO `t_plc_variable_record_202608` VALUES (166, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (167, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (168, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (169, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (170, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (171, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (172, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (173, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 13:55:13');
INSERT INTO `t_plc_variable_record_202608` VALUES (174, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 13:55:14');
INSERT INTO `t_plc_variable_record_202608` VALUES (175, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 13:55:14');
INSERT INTO `t_plc_variable_record_202608` VALUES (176, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 13:55:16');
INSERT INTO `t_plc_variable_record_202608` VALUES (177, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 13:55:16');
INSERT INTO `t_plc_variable_record_202608` VALUES (178, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (179, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (180, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (181, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (182, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (183, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (184, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (185, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 13:57:55');
INSERT INTO `t_plc_variable_record_202608` VALUES (186, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 13:57:56');
INSERT INTO `t_plc_variable_record_202608` VALUES (187, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 13:57:56');
INSERT INTO `t_plc_variable_record_202608` VALUES (188, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 13:57:58');
INSERT INTO `t_plc_variable_record_202608` VALUES (189, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 13:57:58');
INSERT INTO `t_plc_variable_record_202608` VALUES (190, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (191, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (192, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (193, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (194, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (195, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (196, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (197, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 14:08:06');
INSERT INTO `t_plc_variable_record_202608` VALUES (198, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 14:08:09');
INSERT INTO `t_plc_variable_record_202608` VALUES (199, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 14:08:09');
INSERT INTO `t_plc_variable_record_202608` VALUES (200, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (201, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (202, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (203, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (204, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (205, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (206, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (207, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 14:14:22');
INSERT INTO `t_plc_variable_record_202608` VALUES (208, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 14:14:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (209, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 14:14:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (210, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 14:14:23');
INSERT INTO `t_plc_variable_record_202608` VALUES (211, 'DEV-S7-02', 'conveyorFwd', 'false', '2026-08-31 14:14:25');
INSERT INTO `t_plc_variable_record_202608` VALUES (212, 'DEV-S7-02', 'stackHeight', '0', '2026-08-31 14:14:25');
INSERT INTO `t_plc_variable_record_202608` VALUES (213, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (214, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (215, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (216, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (217, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (218, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (219, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (220, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 16:27:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (221, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 16:27:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (222, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 16:27:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (223, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 16:27:12');
INSERT INTO `t_plc_variable_record_202608` VALUES (224, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (225, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (226, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (227, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (228, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (229, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (230, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (231, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 16:35:57');
INSERT INTO `t_plc_variable_record_202608` VALUES (232, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 16:35:58');
INSERT INTO `t_plc_variable_record_202608` VALUES (233, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 16:35:58');
INSERT INTO `t_plc_variable_record_202608` VALUES (234, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (235, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (236, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (237, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (238, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (239, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (240, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (241, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 17:58:10');
INSERT INTO `t_plc_variable_record_202608` VALUES (242, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 17:58:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (243, 'DEV-IO-02', 'CH-02', 'true', '2026-08-31 17:58:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (244, 'DEV-IO-02', 'CH-03', 'false', '2026-08-31 17:58:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (245, 'DEV-IO-02', 'CH-04', 'true', '2026-08-31 17:58:11');
INSERT INTO `t_plc_variable_record_202608` VALUES (246, 'DEV-IO-02', 'CH-01', 'true', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (247, 'DEV-IO-02', 'CH-02', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (248, 'DEV-IO-02', 'CH-03', 'true', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (249, 'DEV-IO-02', 'CH-04', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (250, 'DEV-IO-02', 'CH-05', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (251, 'DEV-IO-02', 'CH-06', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (252, 'DEV-IO-02', 'CH-07', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (253, 'DEV-IO-02', 'CH-08', 'false', '2026-08-31 18:19:21');
INSERT INTO `t_plc_variable_record_202608` VALUES (254, 'DEV-IO-02', 'CH-01', 'false', '2026-08-31 18:19:22');

-- ----------------------------
-- Table structure for t_plc_variable_record_202609
-- ----------------------------
DROP TABLE IF EXISTS `t_plc_variable_record_202609`;
CREATE TABLE `t_plc_variable_record_202609`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '设备编码',
  `var_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '变量名',
  `value` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '变量值(文本化: 布尔true/false、数字字符串、STRING原文)',
  `record_time` datetime(0) NOT NULL COMMENT '采集时间',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_dev_var_time`(`device_code`, `var_name`, `record_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 516 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable_record_202609
-- ----------------------------
INSERT INTO `t_plc_variable_record_202609` VALUES (1, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (2, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (3, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (4, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (5, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (6, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (7, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (8, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (9, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (10, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 08:09:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (11, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (12, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (13, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (14, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (15, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (16, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (17, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (18, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (19, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (20, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (21, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 08:57:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (22, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (23, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (24, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (25, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (26, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (27, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (28, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (29, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:29:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (30, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (31, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (32, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (33, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (34, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (35, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (36, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (37, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:31:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (38, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (39, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (40, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (41, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (42, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (43, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (44, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (45, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:37:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (46, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (47, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (48, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (49, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (50, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (51, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (52, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (53, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:38:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (54, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:38:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (55, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:38:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (56, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (57, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (58, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (59, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (60, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (61, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (62, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (63, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:41:42');
INSERT INTO `t_plc_variable_record_202609` VALUES (64, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (65, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (66, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (67, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (68, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (69, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (70, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (71, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:44:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (72, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (73, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (74, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (75, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (76, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (77, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (78, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (79, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:45:51');
INSERT INTO `t_plc_variable_record_202609` VALUES (80, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (81, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (82, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (83, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (84, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (85, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (86, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (87, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:46:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (88, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (89, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (90, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (91, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (92, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (93, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (94, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (95, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:47:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (96, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (97, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (98, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (99, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (100, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (101, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (102, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (103, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:47:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (104, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:47:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (105, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 09:47:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (106, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 09:47:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (107, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 09:47:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (108, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (109, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (110, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (111, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (112, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (113, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (114, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (115, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (116, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (117, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 09:49:12');
INSERT INTO `t_plc_variable_record_202609` VALUES (118, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:49:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (119, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 09:49:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (120, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (121, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (122, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (123, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (124, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (125, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (126, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (127, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (128, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (129, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 10:00:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (130, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (131, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (132, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (133, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (134, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (135, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (136, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (137, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (138, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 10:02:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (139, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (140, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (141, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (142, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (143, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (144, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (145, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (146, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (147, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (148, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 10:26:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (149, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (150, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (151, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (152, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (153, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (154, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (155, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (156, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 10:28:36');
INSERT INTO `t_plc_variable_record_202609` VALUES (157, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 10:28:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (158, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 10:28:37');
INSERT INTO `t_plc_variable_record_202609` VALUES (159, 'DEV-MB-02', 'motorFreq', '0.0', '2026-09-01 11:19:07');
INSERT INTO `t_plc_variable_record_202609` VALUES (160, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (161, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (162, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (163, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (164, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (165, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (166, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (167, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 11:36:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (168, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 11:36:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (169, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 11:36:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (170, 'DEV-IO-02', 'dock01', 'true', '2026-09-01 11:37:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (171, 'DEV-IO-02', 'dock01', 'false', '2026-09-01 11:37:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (172, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (173, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (174, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (175, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (176, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (177, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (178, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (179, 'DEV-IO-02', 'CH-04', 'true', '2026-09-01 11:40:09');
INSERT INTO `t_plc_variable_record_202609` VALUES (180, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (181, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (182, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (183, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (184, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (185, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (186, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (187, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 11:41:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (188, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 11:41:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (189, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 11:41:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (190, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 11:41:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (191, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:41:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (192, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 11:41:23');
INSERT INTO `t_plc_variable_record_202609` VALUES (193, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (194, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (195, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (196, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (197, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (198, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (199, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (200, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (201, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 11:42:20');
INSERT INTO `t_plc_variable_record_202609` VALUES (202, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 11:43:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (203, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:43:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (204, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (205, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (206, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (207, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (208, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (209, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (210, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (211, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 11:44:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (212, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 11:45:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (213, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 11:45:29');
INSERT INTO `t_plc_variable_record_202609` VALUES (214, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (215, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (216, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (217, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (218, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (219, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (220, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (221, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 12:12:21');
INSERT INTO `t_plc_variable_record_202609` VALUES (222, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 12:12:22');
INSERT INTO `t_plc_variable_record_202609` VALUES (223, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 12:13:01');
INSERT INTO `t_plc_variable_record_202609` VALUES (224, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (225, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (226, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (227, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (228, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (229, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (230, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (231, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (232, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (233, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 12:14:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (234, 'DEV-IO-02', 'CH-01', 'true', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (235, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (236, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (237, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (238, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (239, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (240, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (241, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (242, 'DEV-IO-02', 'CH-01', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (243, 'DEV-IO-02', 'CH-02', 'true', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (244, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 12:17:27');
INSERT INTO `t_plc_variable_record_202609` VALUES (245, 'DEV-IO-02', 'dock01', 'true', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (246, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (247, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (248, 'DEV-IO-02', 'CH-04', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (249, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (250, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (251, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (252, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 12:19:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (253, 'DEV-IO-02', 'dock01', 'true', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (254, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (255, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (256, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (257, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (258, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (259, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (260, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 13:56:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (261, 'DEV-IO-02', 'dock01', 'false', '2026-09-01 13:56:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (262, 'DEV-IO-02', 'dock01', 'true', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (263, 'DEV-IO-02', 'CH-02', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (264, 'DEV-IO-02', 'CH-03', 'true', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (265, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (266, 'DEV-IO-02', 'CH-05', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (267, 'DEV-IO-02', 'CH-06', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (268, 'DEV-IO-02', 'CH-07', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (269, 'DEV-IO-02', 'CH-08', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (270, 'DEV-IO-02', 'dock01', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (271, 'DEV-IO-02', 'CH-03', 'false', '2026-09-01 13:57:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (272, 'DEV-IO-02', 'dock01', 'true', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (273, 'DEV-IO-02', 'CH-02', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (274, 'DEV-IO-02', 'CH-03', 'true', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (275, 'DEV-IO-02', 'CH-03', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (276, 'DEV-IO-02', 'CH-05', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (277, 'DEV-IO-02', 'CH-06', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (278, 'DEV-IO-02', 'CH-07', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (279, 'DEV-IO-02', 'CH-08', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (280, 'DEV-IO-02', 'dock01', 'false', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (281, 'DEV-IO-02', 'CH-02', 'true', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (282, 'DEV-IO-02', 'CH-03', 'true', '2026-09-02 09:51:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (283, 'DEV-IO-02', 'dock01', 'true', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (284, 'DEV-IO-02', 'CH-02', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (285, 'DEV-IO-02', 'CH-03', 'true', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (286, 'DEV-IO-02', 'CH-03', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (287, 'DEV-IO-02', 'CH-05', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (288, 'DEV-IO-02', 'CH-06', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (289, 'DEV-IO-02', 'CH-07', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (290, 'DEV-IO-02', 'CH-08', 'false', '2026-09-02 14:20:47');
INSERT INTO `t_plc_variable_record_202609` VALUES (291, 'DEV-IO-02', 'dock01', 'false', '2026-09-02 14:20:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (292, 'DEV-IO-02', 'CH-03', 'false', '2026-09-02 14:20:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (293, 'DEV-IO-02', 'dock01', 'true', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (294, 'DEV-IO-02', 'CH-02', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (295, 'DEV-IO-02', 'CH-03', 'true', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (296, 'DEV-IO-02', 'CH-03', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (297, 'DEV-IO-02', 'CH-05', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (298, 'DEV-IO-02', 'CH-06', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (299, 'DEV-IO-02', 'CH-07', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (300, 'DEV-IO-02', 'CH-08', 'false', '2026-09-02 17:38:31');
INSERT INTO `t_plc_variable_record_202609` VALUES (301, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (302, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (303, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (304, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (305, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (306, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (307, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (308, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 08:16:58');
INSERT INTO `t_plc_variable_record_202609` VALUES (309, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 08:16:59');
INSERT INTO `t_plc_variable_record_202609` VALUES (310, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 08:16:59');
INSERT INTO `t_plc_variable_record_202609` VALUES (311, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 08:16:59');
INSERT INTO `t_plc_variable_record_202609` VALUES (312, 'DEV-S7-02', 'palletAtDock', 'false', '2026-09-03 09:01:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (313, 'DEV-S7-02', 'liftDownDone', 'false', '2026-09-03 09:01:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (314, 'DEV-S7-02', 'liftUpDone', 'false', '2026-09-03 09:01:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (315, 'DEV-S7-02', 'stackHeight', '0', '2026-09-03 09:01:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (316, 'DEV-S7-02', 'flowRate', '0.0', '2026-09-03 09:01:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (317, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (318, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (319, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (320, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (321, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (322, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (323, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (324, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (325, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 09:18:26');
INSERT INTO `t_plc_variable_record_202609` VALUES (326, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 09:19:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (327, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 09:20:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (328, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (329, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (330, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (331, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (332, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (333, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (334, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (335, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (336, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 09:39:13');
INSERT INTO `t_plc_variable_record_202609` VALUES (337, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (338, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (339, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (340, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (341, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (342, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (343, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (344, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (345, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 09:43:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (346, 'DEV-MB-02', 'airPressure', '0.0', '2026-09-03 09:51:34');
INSERT INTO `t_plc_variable_record_202609` VALUES (347, 'DEV-MB-02', 'airPressure', '3.0', '2026-09-03 09:51:44');
INSERT INTO `t_plc_variable_record_202609` VALUES (348, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (349, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (350, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (351, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (352, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (353, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (354, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (355, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (356, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 09:52:15');
INSERT INTO `t_plc_variable_record_202609` VALUES (357, 'DEV-MB-02', 'airPressure', '0.0', '2026-09-03 09:52:17');
INSERT INTO `t_plc_variable_record_202609` VALUES (358, 'DEV-MB-02', 'airPressure', '3.0', '2026-09-03 09:52:48');
INSERT INTO `t_plc_variable_record_202609` VALUES (359, 'DEV-MB-02', 'airPressure', '7.0', '2026-09-03 09:53:04');
INSERT INTO `t_plc_variable_record_202609` VALUES (360, 'DEV-MB-02', 'airPressure', '3.0', '2026-09-03 09:53:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (361, 'DEV-MB-02', 'airPressure', '33.0', '2026-09-03 09:53:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (362, 'DEV-MB-02', 'airPressure', '12.0', '2026-09-03 10:02:30');
INSERT INTO `t_plc_variable_record_202609` VALUES (363, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (364, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (365, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (366, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (367, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (368, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (369, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (370, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (371, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (372, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (373, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 10:04:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (374, 'DEV-MB-02', 'airPressure', '0.0', '2026-09-03 10:04:49');
INSERT INTO `t_plc_variable_record_202609` VALUES (375, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (376, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (377, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (378, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (379, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (380, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (381, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (382, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (383, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:07:43');
INSERT INTO `t_plc_variable_record_202609` VALUES (384, 'DEV-MB-02', 'airPressure', '0.0', '2026-09-03 10:07:45');
INSERT INTO `t_plc_variable_record_202609` VALUES (385, 'DEV-MB-02', 'airPressure', '2.0', '2026-09-03 10:41:08');
INSERT INTO `t_plc_variable_record_202609` VALUES (386, 'DEV-MB-02', 'airPressure', '23.0', '2026-09-03 10:41:46');
INSERT INTO `t_plc_variable_record_202609` VALUES (387, 'DEV-MB-02', 'airPressure', '3.0', '2026-09-03 10:42:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (388, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (389, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (390, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (391, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (392, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (393, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (394, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (395, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 10:52:55');
INSERT INTO `t_plc_variable_record_202609` VALUES (396, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 10:52:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (397, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 10:52:56');
INSERT INTO `t_plc_variable_record_202609` VALUES (398, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (399, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (400, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (401, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (402, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (403, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (404, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (405, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (406, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (407, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (408, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (409, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:03:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (410, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (411, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (412, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (413, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (414, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (415, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (416, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (417, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:11:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (418, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 11:11:34');
INSERT INTO `t_plc_variable_record_202609` VALUES (419, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 11:11:34');
INSERT INTO `t_plc_variable_record_202609` VALUES (420, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:11:34');
INSERT INTO `t_plc_variable_record_202609` VALUES (421, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:11:34');
INSERT INTO `t_plc_variable_record_202609` VALUES (422, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:22:14');
INSERT INTO `t_plc_variable_record_202609` VALUES (423, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (424, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (425, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (426, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (427, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (428, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (429, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (430, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (431, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (432, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:26:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (433, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (434, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (435, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (436, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (437, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (438, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (439, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (440, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (441, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (442, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (443, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:29:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (444, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (445, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (446, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (447, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (448, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (449, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (450, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (451, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:32:05');
INSERT INTO `t_plc_variable_record_202609` VALUES (452, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 11:32:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (453, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:32:06');
INSERT INTO `t_plc_variable_record_202609` VALUES (454, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (455, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (456, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (457, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (458, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (459, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (460, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (461, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (462, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (463, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:36:18');
INSERT INTO `t_plc_variable_record_202609` VALUES (464, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (465, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (466, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (467, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (468, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (469, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (470, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (471, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:40:24');
INSERT INTO `t_plc_variable_record_202609` VALUES (472, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 11:40:25');
INSERT INTO `t_plc_variable_record_202609` VALUES (473, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:40:25');
INSERT INTO `t_plc_variable_record_202609` VALUES (474, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (475, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (476, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (477, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (478, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (479, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (480, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (481, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:41:02');
INSERT INTO `t_plc_variable_record_202609` VALUES (482, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 11:41:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (483, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:41:03');
INSERT INTO `t_plc_variable_record_202609` VALUES (484, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (485, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (486, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (487, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (488, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (489, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (490, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (491, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 11:43:32');
INSERT INTO `t_plc_variable_record_202609` VALUES (492, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 11:43:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (493, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 11:43:33');
INSERT INTO `t_plc_variable_record_202609` VALUES (494, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (495, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (496, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (497, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (498, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (499, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (500, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (501, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (502, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (503, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (504, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 12:47:16');
INSERT INTO `t_plc_variable_record_202609` VALUES (505, 'DEV-IO-02', 'dock01', 'true', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (506, 'DEV-IO-02', 'CH-02', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (507, 'DEV-IO-02', 'CH-03', 'true', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (508, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (509, 'DEV-IO-02', 'CH-05', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (510, 'DEV-IO-02', 'CH-06', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (511, 'DEV-IO-02', 'CH-07', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (512, 'DEV-IO-02', 'CH-08', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (513, 'DEV-IO-02', 'dock01', 'false', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (514, 'DEV-IO-02', 'CH-02', 'true', '2026-09-03 12:55:41');
INSERT INTO `t_plc_variable_record_202609` VALUES (515, 'DEV-IO-02', 'CH-03', 'false', '2026-09-03 12:55:41');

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
  `create_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT CURRENT_TIMESTAMP(0) ON UPDATE CURRENT_TIMESTAMP(0) COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_scene_code`(`scene_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 140 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '仓库场景配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_scene_config
-- ----------------------------
INSERT INTO `t_scene_config` VALUES (137, 'STANDARD', '移动支架仓库', '移动支架仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度', 0, 1, 1, 1, 1, 1, 1, '[\"NormalInboundStrategy\",\"InboundWithClearStrategy\"]', '[\"NormalOutboundStrategy\",\"OutboundWithReplenishStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[\"NormalMoveStrategy\"]', '(04)', 0, 'NORMAL', 0, 0, 3, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-31 17:57:21', '2026-09-01 10:29:05');
INSERT INTO `t_scene_config` VALUES (138, 'DIRECT_CARRY_NO_RACK', '直接搬运仓库（无空架）', '无空架仓库：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态', 1, 0, 1, 1, 1, 1, 0, '[\"DirectCarryNoRackStrategy\"]', '[\"DirectCarryNoRackStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 1, 'NO_DOCK', 0, 0, 0, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"INBOUND_BUFFER\"],\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-08-31 17:57:21', '2026-09-01 10:29:05');
INSERT INTO `t_scene_config` VALUES (139, 'FIXED_DOCK', '固定支架仓库', '接驳区固定支架常驻：潜伏AGV放货/取货于固定支架，搬运AGV转运存储位，支架不移动', 0, 1, 1, 1, 1, 1, 0, '[\"FixedDockInboundStrategy\"]', '[\"FixedDockOutboundStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 0, 'NORMAL', 1, 0, 0, 30, 0, 300, 1, 30, 3000, 30000, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZones\":[\"STORAGE\"],\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\"}', '2026-08-31 17:57:21', '2026-09-01 10:13:53');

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
) ENGINE = InnoDB AUTO_INCREMENT = 592 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务计划表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_plan
-- ----------------------------
INSERT INTO `t_task_plan` VALUES (465, 'INS260826000223', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-26 11:12:13', '2026-08-26 11:12:19');
INSERT INTO `t_task_plan` VALUES (466, 'INS260826000224', '入库(含腾位)', 3, 3, 'DONE', 'B04-02-24-01', 'B01-01-01-02', 'WMS', '2026-08-26 11:12:19', '2026-08-26 11:12:27');
INSERT INTO `t_task_plan` VALUES (467, 'INS260826000251', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-26 11:14:40', '2026-08-26 11:14:45');
INSERT INTO `t_task_plan` VALUES (468, 'INS260826000252', '入库(含腾位)', 3, 3, 'DONE', 'B04-02-24-01', 'B01-01-01-02', 'WMS', '2026-08-26 11:14:46', '2026-08-26 11:14:54');
INSERT INTO `t_task_plan` VALUES (469, 'INS260826000253', '出库', 2, 2, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-26 11:19:05', '2026-08-26 11:19:11');
INSERT INTO `t_task_plan` VALUES (470, 'INS260826000254', '出库(含补空架)', 3, 3, 'DONE', 'B01-01-01-02', 'B04-02-19-01', 'WMS', '2026-08-26 11:19:33', '2026-08-26 11:19:40');
INSERT INTO `t_task_plan` VALUES (471, 'INS260826000255', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B01-01-01-01', 'WMS', '2026-08-26 11:20:33', '2026-08-26 11:20:38');
INSERT INTO `t_task_plan` VALUES (472, 'AUTO-260826000011', '跨区补空架', 1, 1, 'DONE', 'B04-02-18-01', 'B04-02-24-01', 'SYSTEM', '2026-08-26 11:21:14', '2026-08-26 11:21:16');
INSERT INTO `t_task_plan` VALUES (473, 'AUTO-260826000012', '跨区补空架', 1, 1, 'DONE', 'B01-01-32-01', 'B04-02-25-01', 'SYSTEM', '2026-08-26 11:21:44', '2026-08-26 11:21:47');
INSERT INTO `t_task_plan` VALUES (474, 'INS260826000256', '出库(含补空架)', 3, 3, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-26 11:25:53', '2026-08-26 11:26:00');
INSERT INTO `t_task_plan` VALUES (475, 'AUTO-260826000013', '跨区补空架', 1, 1, 'DONE', 'B04-02-20-01', 'B04-02-26-01', 'SYSTEM', '2026-08-26 11:32:14', '2026-08-26 11:32:17');
INSERT INTO `t_task_plan` VALUES (476, 'INS260826000257', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-26 11:32:24', '2026-08-26 11:32:29');
INSERT INTO `t_task_plan` VALUES (477, 'INS260826000258', '出库', 2, 2, 'DONE', 'B01-01-01-01', 'B04-02-19-01', 'WMS', '2026-08-26 12:21:33', '2026-08-26 12:21:39');
INSERT INTO `t_task_plan` VALUES (478, 'INS260826000259', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B01-01-01-01', 'WMS', '2026-08-26 12:22:29', '2026-08-26 12:22:34');
INSERT INTO `t_task_plan` VALUES (479, 'INS260826000260', '出库', 2, 2, 'DONE', 'B01-01-01-01', 'B04-02-19-01', 'WMS', '2026-08-26 12:24:23', '2026-08-26 12:24:28');
INSERT INTO `t_task_plan` VALUES (480, 'INS260826000261', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B01-01-01-01', 'WMS', '2026-08-26 12:27:00', '2026-08-26 12:27:05');
INSERT INTO `t_task_plan` VALUES (481, 'INS260826000262', '移库', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-01-02', 'WMS', '2026-08-26 12:35:40', '2026-08-26 12:35:43');
INSERT INTO `t_task_plan` VALUES (482, 'SYS-75874A7C', '移库', 1, 1, 'DONE', 'B01-01-01-02', 'B01-01-01-01', 'SYSTEM', '2026-08-26 12:37:01', '2026-08-26 12:37:04');
INSERT INTO `t_task_plan` VALUES (483, 'AUTO-260826000014', '跨区补空架', 1, 1, 'DONE', 'B04-02-18-01', 'B04-02-23-01', 'SYSTEM', '2026-08-26 13:32:46', '2026-08-26 13:32:49');
INSERT INTO `t_task_plan` VALUES (484, 'SYS-D2740BEA', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-02-31-01', 'SYSTEM', '2026-08-26 13:38:28', '2026-08-26 13:38:33');
INSERT INTO `t_task_plan` VALUES (485, 'SYS-9431C0A9', '出库', 2, 2, 'DONE', 'B03-02-31-01', 'B04-02-18-01', 'SYSTEM', '2026-08-26 13:38:47', '2026-08-26 13:38:52');
INSERT INTO `t_task_plan` VALUES (486, 'SYS-B684DD22', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B02-02-23-01', 'SYSTEM', '2026-08-26 14:01:31', '2026-08-26 14:01:34');
INSERT INTO `t_task_plan` VALUES (487, 'SYS-B3EC9495', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B02-02-21-01', 'SYSTEM', '2026-08-26 14:15:11', '2026-08-26 14:15:14');
INSERT INTO `t_task_plan` VALUES (488, 'SYS-F1EE63B3', '出库', 2, 2, 'DONE', 'B02-02-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-26 14:15:43', '2026-08-26 14:15:49');
INSERT INTO `t_task_plan` VALUES (489, 'SYS-8B7E9582', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B02-01-18-01', 'SYSTEM', '2026-08-26 17:41:22', '2026-08-26 17:41:24');
INSERT INTO `t_task_plan` VALUES (490, 'SYS-BF6A02D1', '出库', 2, 2, 'DONE', 'B02-01-18-01', 'B04-02-18-01', 'SYSTEM', '2026-08-26 19:27:12', '2026-08-26 19:27:17');
INSERT INTO `t_task_plan` VALUES (491, 'SYS-7260EFE2', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-01-19-01', 'SYSTEM', '2026-08-26 19:27:51', '2026-08-26 19:27:56');
INSERT INTO `t_task_plan` VALUES (492, 'SYS-F58AA23C', '出库', 2, 2, 'DONE', 'B02-01-19-01', 'B04-02-18-01', 'SYSTEM', '2026-08-26 19:29:55', '2026-08-26 19:29:59');
INSERT INTO `t_task_plan` VALUES (493, 'SYS-E4F625EE', '出库', 2, 2, 'DONE', 'B02-02-21-01', 'B04-02-19-01', 'SYSTEM', '2026-08-26 19:29:55', '2026-08-26 19:30:00');
INSERT INTO `t_task_plan` VALUES (494, 'SYS-A24C0D70', '出库', 2, 2, 'DONE', 'B01-01-24-01', 'B04-02-20-01', 'SYSTEM', '2026-08-26 19:29:59', '2026-08-26 19:30:05');
INSERT INTO `t_task_plan` VALUES (495, 'SYS-A95975A1', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-02-20-01', 'SYSTEM', '2026-08-26 19:32:29', '2026-08-26 19:32:34');
INSERT INTO `t_task_plan` VALUES (496, 'SYS-A722AF25', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B02-01-20-01', 'SYSTEM', '2026-08-26 19:34:10', '2026-08-26 19:34:15');
INSERT INTO `t_task_plan` VALUES (497, 'SYS-CB6DFC45', '出库', 2, 2, 'DONE', 'B02-02-20-01', 'B04-02-18-01', 'SYSTEM', '2026-08-26 19:34:57', '2026-08-26 19:35:02');
INSERT INTO `t_task_plan` VALUES (498, 'SYS-56A59DA1', '移库', 1, 1, 'DONE', 'B02-01-20-01', 'B02-01-13-01', 'SYSTEM', '2026-08-26 19:38:32', '2026-08-26 19:38:35');
INSERT INTO `t_task_plan` VALUES (499, 'SYS-8FD4091D', '移库', 1, 1, 'DONE', 'B02-01-13-01', 'B02-01-05-01', 'SYSTEM', '2026-08-26 19:41:33', '2026-08-26 19:41:35');
INSERT INTO `t_task_plan` VALUES (500, 'SYS-E7CC1D57', '出库', 2, 2, 'DONE', 'B02-01-05-01', 'B04-02-19-01', 'SYSTEM', '2026-08-26 19:48:05', '2026-08-26 19:48:11');
INSERT INTO `t_task_plan` VALUES (501, 'SYS-F44B2DD9', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B02-02-26-01', 'SYSTEM', '2026-08-27 21:00:45', '2026-08-27 21:00:50');
INSERT INTO `t_task_plan` VALUES (502, 'SYS-B67E685F', '出库', 2, 2, 'DONE', 'B02-02-26-01', 'B04-02-18-01', 'SYSTEM', '2026-08-27 21:01:02', '2026-08-27 21:01:06');
INSERT INTO `t_task_plan` VALUES (503, 'SYS-B1568D4F', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-01-18-01', 'SYSTEM', '2026-08-27 21:01:53', '2026-08-27 21:01:58');
INSERT INTO `t_task_plan` VALUES (504, 'SYS-18FEC8FA', '出库', 2, 2, 'DONE', 'B02-01-18-01', 'B04-02-18-01', 'SYSTEM', '2026-08-27 21:02:10', '2026-08-27 21:02:15');
INSERT INTO `t_task_plan` VALUES (505, 'SYS-68E70983', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-01-15-01', 'SYSTEM', '2026-08-27 21:02:22', '2026-08-27 21:02:27');
INSERT INTO `t_task_plan` VALUES (506, 'SYS-13796CED', '移库', 1, 1, 'DONE', 'B02-01-15-01', 'B02-01-21-01', 'SYSTEM', '2026-08-27 21:02:33', '2026-08-27 21:02:36');
INSERT INTO `t_task_plan` VALUES (507, 'SYS-C54EE722', '出库', 2, 2, 'DONE', 'B02-01-21-01', 'B04-02-18-01', 'SYSTEM', '2026-08-27 21:34:13', '2026-08-27 21:34:18');
INSERT INTO `t_task_plan` VALUES (508, 'SYS-DDDB6D1D', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B01-02-13-01', 'SYSTEM', '2026-08-27 21:38:36', '2026-08-27 21:38:42');
INSERT INTO `t_task_plan` VALUES (509, 'SYS-7A1AF096', '出库', 2, 2, 'DONE', 'B01-02-13-01', 'B04-02-18-01', 'SYSTEM', '2026-08-27 22:17:48', '2026-08-27 22:17:53');
INSERT INTO `t_task_plan` VALUES (510, 'SYS-A5DACE4B', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B01-02-23-01', 'SYSTEM', '2026-08-29 11:33:03', '2026-08-29 11:33:09');
INSERT INTO `t_task_plan` VALUES (511, 'SYS-6802EC51', '出库', 2, 2, 'DONE', 'B01-02-23-01', 'B04-02-18-01', 'SYSTEM', '2026-08-29 16:39:05', '2026-08-29 16:39:10');
INSERT INTO `t_task_plan` VALUES (512, 'SYS-41609DC6', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B01-01-07-01', 'SYSTEM', '2026-08-29 16:39:29', '2026-08-29 16:39:34');
INSERT INTO `t_task_plan` VALUES (513, 'SYS-739FBD86', '出库', 2, 2, 'DONE', 'B01-01-07-01', 'B04-02-18-01', 'SYSTEM', '2026-08-29 17:40:29', '2026-08-29 17:40:34');
INSERT INTO `t_task_plan` VALUES (514, 'SYS-36CD7372', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B01-01-19-01', 'SYSTEM', '2026-08-29 17:55:50', '2026-08-29 18:10:15');
INSERT INTO `t_task_plan` VALUES (515, 'SYS-9DDD0A34', '出库', 2, 2, 'DONE', 'B01-02-28-01', 'B04-02-19-01', 'SYSTEM', '2026-08-29 18:08:21', '2026-08-29 19:54:44');
INSERT INTO `t_task_plan` VALUES (516, 'SYS-7D1F4E5A', '入库', 2, 2, 'DONE', 'B04-02-23-01', 'B03-01-25-01', 'SYSTEM', '2026-08-29 18:09:06', '2026-08-29 19:54:43');
INSERT INTO `t_task_plan` VALUES (517, 'SYS-DFB759BA', '出库', 2, 2, 'DONE', 'B01-01-19-01', 'B04-02-18-01', 'SYSTEM', '2026-08-29 20:00:04', '2026-08-30 17:08:25');
INSERT INTO `t_task_plan` VALUES (518, 'SYS-AFB561A1', '余料回库', 2, 2, 'DONE', 'B04-02-19-01', 'B01-02-24-01', 'SYSTEM', '2026-08-29 20:00:04', '2026-08-30 17:08:22');
INSERT INTO `t_task_plan` VALUES (519, 'SYS-13DAC7A7', '出库', 2, 2, 'DONE', 'B03-01-25-01', 'B04-02-20-01', 'SYSTEM', '2026-08-29 20:30:24', '2026-08-30 17:08:20');
INSERT INTO `t_task_plan` VALUES (520, 'SYS-CC7ACF0E', '出库', 2, 2, 'DONE', 'B01-02-24-01', 'B04-02-19-01', 'SYSTEM', '2026-08-30 17:08:33', '2026-08-30 17:08:38');
INSERT INTO `t_task_plan` VALUES (521, 'INS260831000263', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 09:20:00', '2026-08-31 09:20:03');
INSERT INTO `t_task_plan` VALUES (522, 'INS260831000264', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 09:28:30', '2026-08-31 09:28:32');
INSERT INTO `t_task_plan` VALUES (523, 'INS260831000265', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 09:55:20', '2026-08-31 09:55:22');
INSERT INTO `t_task_plan` VALUES (524, 'INS260831000266', '移库', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-01-02', 'WMS', '2026-08-31 09:56:50', '2026-08-31 09:56:52');
INSERT INTO `t_task_plan` VALUES (525, 'INS260831000267', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 09:58:20', '2026-08-31 09:58:22');
INSERT INTO `t_task_plan` VALUES (526, 'INS260831000268', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-08-31 09:58:50', '2026-08-31 09:58:52');
INSERT INTO `t_task_plan` VALUES (527, 'INS260831000269', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 10:08:00', '2026-08-31 10:08:02');
INSERT INTO `t_task_plan` VALUES (528, 'INS260831000270', '出库(直接搬运)', 0, 1, 'CANCELLED', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 10:15:10', '2026-08-31 10:24:21');
INSERT INTO `t_task_plan` VALUES (529, 'INS260831000271', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 10:28:50', '2026-08-31 10:29:29');
INSERT INTO `t_task_plan` VALUES (530, 'INS260831000272', '余料回库(直接搬运)', 0, 1, 'CANCELLED', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-08-31 10:30:20', '2026-08-31 10:30:29');
INSERT INTO `t_task_plan` VALUES (531, 'INS260831000273', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-08-31 10:30:40', '2026-08-31 10:30:45');
INSERT INTO `t_task_plan` VALUES (532, 'INS260831000274', '移库', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-01-02', 'WMS', '2026-08-31 10:37:10', '2026-08-31 10:37:26');
INSERT INTO `t_task_plan` VALUES (533, 'INS260831000275', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 10:41:30', '2026-08-31 10:41:35');
INSERT INTO `t_task_plan` VALUES (534, 'INS260831000276', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 11:02:00', '2026-08-31 11:03:10');
INSERT INTO `t_task_plan` VALUES (535, 'INS260831000277', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 11:06:10', '2026-08-31 11:08:30');
INSERT INTO `t_task_plan` VALUES (536, 'INS260831000278', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-08-31 11:10:10', '2026-08-31 11:10:29');
INSERT INTO `t_task_plan` VALUES (537, 'INS260831000279', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 13:20:30', '2026-08-31 13:20:32');
INSERT INTO `t_task_plan` VALUES (538, 'INS260831000280', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-08-31 13:21:30', '2026-08-31 13:21:33');
INSERT INTO `t_task_plan` VALUES (539, 'INS260831000281', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-20-01', 'WMS', '2026-08-31 13:22:30', '2026-08-31 13:22:33');
INSERT INTO `t_task_plan` VALUES (540, 'INS260831000282', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-20-01', 'B01-01-01-01', 'WMS', '2026-08-31 13:22:50', '2026-08-31 13:22:53');
INSERT INTO `t_task_plan` VALUES (541, 'INS260831000283', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-19-01', 'WMS', '2026-08-31 13:23:50', '2026-08-31 13:23:52');
INSERT INTO `t_task_plan` VALUES (542, 'INS260831000284', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-19-01', 'B01-01-01-01', 'WMS', '2026-08-31 13:24:10', '2026-08-31 13:24:12');
INSERT INTO `t_task_plan` VALUES (543, 'INS260831000285', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 13:24:40', '2026-08-31 13:24:42');
INSERT INTO `t_task_plan` VALUES (544, 'INS260831000286', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-02', 'WMS', '2026-08-31 13:40:30', '2026-08-31 13:40:32');
INSERT INTO `t_task_plan` VALUES (545, 'INS260831000288', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-02', 'B04-02-18-01', 'WMS', '2026-08-31 14:58:30', '2026-08-31 14:58:33');
INSERT INTO `t_task_plan` VALUES (546, 'INS260831000289', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-24-01', 'B01-01-01-01', 'WMS', '2026-08-31 16:49:50', '2026-08-31 16:49:52');
INSERT INTO `t_task_plan` VALUES (547, 'INS260831000290', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-24-01', 'B01-01-01-01', 'WMS', '2026-08-31 16:58:50', '2026-08-31 16:58:53');
INSERT INTO `t_task_plan` VALUES (548, 'INS260831000291', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-24-01', 'B01-01-01-02', 'WMS', '2026-08-31 17:00:00', '2026-08-31 17:00:03');
INSERT INTO `t_task_plan` VALUES (549, 'INS260831000292', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-08-31 17:00:50', '2026-08-31 17:00:52');
INSERT INTO `t_task_plan` VALUES (550, 'INS260831000293', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-02', 'B04-02-19-01', 'WMS', '2026-08-31 17:00:50', '2026-08-31 17:00:53');
INSERT INTO `t_task_plan` VALUES (551, 'INS260831000294', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-08-31 17:01:50', '2026-08-31 17:01:52');
INSERT INTO `t_task_plan` VALUES (552, 'SYS-77BF8180', '出库(直接搬运)', 1, 1, 'DONE', 'B04-01-10-01', 'B04-02-18-01', 'SYSTEM', '2026-08-31 17:49:26', '2026-08-31 17:49:29');
INSERT INTO `t_task_plan` VALUES (553, 'SYS-AB8E4731', '出库(直接搬运)', 1, 1, 'DONE', 'B04-01-14-01', 'B04-02-19-01', 'SYSTEM', '2026-08-31 17:49:51', '2026-08-31 17:49:53');
INSERT INTO `t_task_plan` VALUES (554, 'SYS-0C57F9E8', '出库(直运)', 1, 1, 'DONE', 'B04-01-17-01', 'B04-02-13-01', 'SYSTEM', '2026-08-31 17:56:13', '2026-08-31 17:56:16');
INSERT INTO `t_task_plan` VALUES (555, 'SYS-93996838', '出库(直运)', 1, 1, 'DONE', 'B04-01-16-01', 'B04-02-14-01', 'SYSTEM', '2026-08-31 17:58:42', '2026-08-31 17:58:45');
INSERT INTO `t_task_plan` VALUES (556, 'SYS-9EB445D9', '出库(直接搬运)', 1, 1, 'DONE', 'B04-01-17-01', 'B04-02-20-01', 'SYSTEM', '2026-08-31 18:04:10', '2026-08-31 18:04:12');
INSERT INTO `t_task_plan` VALUES (557, 'SYS-DD76A5EB', '出库', 2, 2, 'DONE', 'B04-01-21-01', 'B04-02-21-01', 'SYSTEM', '2026-08-31 18:05:12', '2026-08-31 18:05:17');
INSERT INTO `t_task_plan` VALUES (558, 'SYS-B0C159DA', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-21-01', 'B02-01-24-01', 'SYSTEM', '2026-08-31 18:09:26', '2026-08-31 18:09:28');
INSERT INTO `t_task_plan` VALUES (559, 'WMS000001', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-09-01 08:10:23', '2026-09-01 08:10:25');
INSERT INTO `t_task_plan` VALUES (560, 'WMS000002', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-09-01 08:10:48', '2026-09-01 08:10:51');
INSERT INTO `t_task_plan` VALUES (561, 'WMS000003', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-09-01 08:11:17', '2026-09-01 08:11:19');
INSERT INTO `t_task_plan` VALUES (562, 'WMS000004', '移库', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-02-01', 'WMS', '2026-09-01 08:11:34', '2026-09-01 08:11:36');
INSERT INTO `t_task_plan` VALUES (563, 'INS260901000295', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-01-01-01', 'WMS', '2026-09-01 08:55:30', '2026-09-01 08:55:33');
INSERT INTO `t_task_plan` VALUES (564, 'INS260901000296', '移库', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-01-02', 'WMS', '2026-09-01 08:58:10', '2026-09-01 08:58:13');
INSERT INTO `t_task_plan` VALUES (565, 'INS260901000297', '移库', 1, 1, 'DONE', 'B01-01-01-02', 'B01-01-01-01', 'WMS', '2026-09-01 08:58:30', '2026-09-01 08:58:33');
INSERT INTO `t_task_plan` VALUES (566, 'INS260901000298', '出库(直接搬运)', 1, 1, 'DONE', 'B01-01-01-01', 'B04-02-18-01', 'WMS', '2026-09-01 09:00:10', '2026-09-01 09:00:13');
INSERT INTO `t_task_plan` VALUES (567, 'INS260901000299', '余料回库(直接搬运)', 1, 1, 'DONE', 'B04-02-18-01', 'B01-01-01-01', 'WMS', '2026-09-01 09:00:50', '2026-09-01 09:00:53');
INSERT INTO `t_task_plan` VALUES (568, 'SYS-423DCE59', '点对点搬运(带货)', 0, 1, 'CANCELLED', 'B01-01-01-01', 'B01-01-01-02', 'SYSTEM', '2026-09-01 09:31:52', '2026-09-01 09:32:14');
INSERT INTO `t_task_plan` VALUES (569, 'SYS-C4D354EF', '点对点搬运(带货)', 0, 1, 'CANCELLED', 'B01-01-01-01', 'B01-01-01-02', 'SYSTEM', '2026-09-01 09:37:12', '2026-09-01 09:37:14');
INSERT INTO `t_task_plan` VALUES (570, 'SYS-8157180C', '点对点搬运(带货)', 1, 1, 'DONE', 'B03-01-29-01', 'B03-01-24-01', 'SYSTEM', '2026-09-01 09:39:05', '2026-09-01 09:44:26');
INSERT INTO `t_task_plan` VALUES (571, 'SYS-78758A4A', '点对点搬运(带货)', 0, 1, 'CANCELLED', 'B01-01-01-01', 'B01-01-01-02', 'SYSTEM', '2026-09-01 09:41:50', '2026-09-01 09:41:51');
INSERT INTO `t_task_plan` VALUES (572, 'SYS-5200FA0F', '点对点搬运(带货)', 0, 1, 'CANCELLED', 'B01-01-01-01', 'B01-01-01-02', 'SYSTEM', '2026-09-01 09:44:20', '2026-09-01 09:48:16');
INSERT INTO `t_task_plan` VALUES (573, 'SYS-92568999', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-01-01-01', 'B01-01-12-01', 'SYSTEM', '2026-09-01 09:45:02', '2026-09-01 09:45:08');
INSERT INTO `t_task_plan` VALUES (574, 'SYS-3FB85442', '移库', 1, 1, 'DONE', 'B01-01-12-01', 'B01-01-01-01', 'SYSTEM', '2026-09-01 09:45:13', '2026-09-01 09:45:15');
INSERT INTO `t_task_plan` VALUES (575, 'SYS-42CC1E45', '点对点搬运(带货)', 1, 1, 'DONE', 'B03-01-24-01', 'B03-01-29-01', 'SYSTEM', '2026-09-01 09:46:02', '2026-09-01 09:46:04');
INSERT INTO `t_task_plan` VALUES (576, 'SYS-A0EAF721', '点对点搬运(带货)', 1, 1, 'DONE', 'B03-01-29-01', 'B04-02-31-01', 'SYSTEM', '2026-09-01 09:46:29', '2026-09-01 09:46:32');
INSERT INTO `t_task_plan` VALUES (577, 'SYS-A739B077', '点对点搬运(带货)', 0, 1, 'CANCELLED', 'B04-02-31-01', 'B04-02-20-01', 'SYSTEM', '2026-09-01 09:48:13', '2026-09-01 09:48:18');
INSERT INTO `t_task_plan` VALUES (578, 'SYS-C77CE71E', '点对点搬运(带货)', 1, 1, 'DONE', 'B04-02-31-01', 'B02-01-19-01', 'SYSTEM', '2026-09-01 09:50:56', '2026-09-01 09:50:58');
INSERT INTO `t_task_plan` VALUES (579, 'SYS-FCEBA896', '出库(含补空架)', 3, 3, 'DONE', 'B02-01-19-01', 'B04-02-18-01', 'SYSTEM', '2026-09-01 09:51:15', '2026-09-01 09:51:23');
INSERT INTO `t_task_plan` VALUES (580, 'SYS-1ED3C957', '点对点搬运(带货)', 1, 1, 'DONE', 'B04-02-18-01', 'B02-02-23-01', 'SYSTEM', '2026-09-01 09:51:31', '2026-09-01 09:51:34');
INSERT INTO `t_task_plan` VALUES (581, 'SYS-2BCA4C96', '出库(含补空架)', 3, 3, 'DONE', 'B02-02-23-01', 'B04-02-18-01', 'SYSTEM', '2026-09-01 09:55:46', '2026-09-01 09:55:53');
INSERT INTO `t_task_plan` VALUES (582, 'SYS-9C937FD0', '余料回库', 2, 2, 'DONE', 'B04-02-18-01', 'B02-02-22-01', 'SYSTEM', '2026-09-01 09:57:05', '2026-09-01 09:57:10');
INSERT INTO `t_task_plan` VALUES (583, 'SYS-F38ADE7E', '点对点搬运(空架)', 1, 1, 'DONE', 'B02-02-29-01', 'B04-02-29-01', 'SYSTEM', '2026-09-01 10:03:43', '2026-09-01 10:03:45');
INSERT INTO `t_task_plan` VALUES (584, 'SYS-A2A5DB36', '点对点搬运(空架)', 1, 1, 'DONE', 'B04-02-29-01', 'B02-02-29-01', 'SYSTEM', '2026-09-01 10:04:28', '2026-09-01 10:04:30');
INSERT INTO `t_task_plan` VALUES (585, 'SYS-3D0941EB', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-01-15-01', 'B04-02-23-01', 'SYSTEM', '2026-09-01 10:26:11', '2026-09-01 10:26:14');
INSERT INTO `t_task_plan` VALUES (586, 'SYS-A916579F', '点对点搬运(带货)', 1, 1, 'DONE', 'B04-02-23-01', 'B01-02-15-01', 'SYSTEM', '2026-09-01 10:28:54', '2026-09-01 10:28:56');
INSERT INTO `t_task_plan` VALUES (587, 'SYS-56B44061', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-02-15-01', 'B04-02-27-01', 'SYSTEM', '2026-09-01 10:29:17', '2026-09-01 10:29:20');
INSERT INTO `t_task_plan` VALUES (588, 'INS260901000301', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-25-01', 'B01-01-01-01', 'WMS', '2026-09-01 10:51:30', '2026-09-01 10:51:32');
INSERT INTO `t_task_plan` VALUES (589, 'SYS-DBB75D8A', '入库(直接搬运)', 1, 1, 'DONE', 'B04-02-24-01', 'B02-02-26-01', 'SYSTEM', '2026-09-01 11:02:07', '2026-09-01 11:02:09');
INSERT INTO `t_task_plan` VALUES (590, 'SYS-5EBA1164', '点对点搬运(带货)', 1, 1, 'DONE', 'B01-01-01-01', 'B02-02-29-01', 'SYSTEM', '2026-09-03 08:41:33', '2026-09-03 08:41:35');
INSERT INTO `t_task_plan` VALUES (591, 'SYS-A52E49AD', '点对点搬运(带货)', 1, 1, 'DONE', 'B02-02-29-01', 'B04-02-23-01', 'SYSTEM', '2026-09-03 08:41:46', '2026-09-03 08:41:48');

-- ----------------------------
-- Table structure for t_task_step
-- ----------------------------
DROP TABLE IF EXISTS `t_task_step`;
CREATE TABLE `t_task_step`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `step_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '步骤唯一ID，如 STEP_xxx',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属任务单号',
  `step_no` int(11) NOT NULL COMMENT '步骤序号，从1开始',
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
) ENGINE = InnoDB AUTO_INCREMENT = 1032 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_step
-- ----------------------------
INSERT INTO `t_task_step` VALUES (851, 'STEP_2092450011769081856', 'INS260826000223', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092450011769081856', 'DONE', NULL, '2026-08-26 11:12:13', '2026-08-26 11:12:16', '{\"batchNumber\":\"STEP_2092450011769081856\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (852, 'STEP_2092450011861356544', 'INS260826000223', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092450011861356544', 'DONE', NULL, '2026-08-26 11:12:13', '2026-08-26 11:12:19', '{\"batchNumber\":\"STEP_2092450011861356544\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (853, 'STEP_2092450037748600832', 'INS260826000224', 1, 'LATENT', 'B01-01-32-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092450037748600832', 'DONE', NULL, '2026-08-26 11:12:20', '2026-08-26 11:12:22', '{\"batchNumber\":\"STEP_2092450037748600832\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-23-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (854, 'STEP_2092450037748600833', 'INS260826000224', 2, 'LATENT', 'B04-02-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092450037748600833', 'DONE', NULL, '2026-08-26 11:12:20', '2026-08-26 11:12:25', '{\"batchNumber\":\"STEP_2092450037748600833\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (855, 'STEP_2092450037752795136', 'INS260826000224', 3, 'CARRY', 'B01-01-32-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092450037752795136', 'DONE', NULL, '2026-08-26 11:12:20', '2026-08-26 11:12:27', '{\"batchNumber\":\"STEP_2092450037752795136\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (856, 'STEP_2092450627413217280', 'INS260826000251', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092450627413217280', 'DONE', NULL, '2026-08-26 11:14:40', '2026-08-26 11:14:43', '{\"batchNumber\":\"STEP_2092450627413217280\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (857, 'STEP_2092450627413217281', 'INS260826000251', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092450627413217281', 'DONE', NULL, '2026-08-26 11:14:40', '2026-08-26 11:14:45', '{\"batchNumber\":\"STEP_2092450627413217281\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (858, 'STEP_2092450652889419776', 'INS260826000252', 1, 'LATENT', 'B01-01-32-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092450652889419776', 'DONE', NULL, '2026-08-26 11:14:46', '2026-08-26 11:14:49', '{\"batchNumber\":\"STEP_2092450652889419776\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-23-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (859, 'STEP_2092450652893614080', 'INS260826000252', 2, 'LATENT', 'B04-02-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092450652893614080', 'DONE', NULL, '2026-08-26 11:14:46', '2026-08-26 11:14:51', '{\"batchNumber\":\"STEP_2092450652893614080\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (860, 'STEP_2092450652893614081', 'INS260826000252', 3, 'CARRY', 'B01-01-32-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092450652893614081', 'DONE', NULL, '2026-08-26 11:14:46', '2026-08-26 11:14:54', '{\"batchNumber\":\"STEP_2092450652893614081\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (861, 'STEP_2092451740627636224', 'INS260826000253', 1, 'CARRY', 'B01-01-01-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092451740627636224', 'DONE', NULL, '2026-08-26 11:19:05', '2026-08-26 11:19:08', '{\"batchNumber\":\"STEP_2092451740627636224\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (862, 'STEP_2092451740627636225', 'INS260826000253', 2, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092451740627636225', 'DONE', NULL, '2026-08-26 11:19:05', '2026-08-26 11:19:11', '{\"batchNumber\":\"STEP_2092451740627636225\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (863, 'STEP_2092451854536544256', 'INS260826000254', 1, 'LATENT', 'B02-01-36-01', 'B01-01-32-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092451854536544256', 'DONE', NULL, '2026-08-26 11:19:33', '2026-08-26 11:19:35', '{\"batchNumber\":\"STEP_2092451854536544256\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (864, 'STEP_2092451854536544257', 'INS260826000254', 2, 'CARRY', 'B01-01-01-02', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092451854536544257', 'DONE', NULL, '2026-08-26 11:19:33', '2026-08-26 11:19:37', '{\"batchNumber\":\"STEP_2092451854536544257\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-02\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (865, 'STEP_2092451854536544258', 'INS260826000254', 3, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092451854536544258', 'DONE', NULL, '2026-08-26 11:19:33', '2026-08-26 11:19:40', '{\"batchNumber\":\"STEP_2092451854536544258\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (866, 'STEP_2092452108900110336', 'INS260826000255', 1, 'LATENT', 'B04-02-19-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092452108900110336', 'DONE', NULL, '2026-08-26 11:20:33', '2026-08-26 11:20:36', '{\"batchNumber\":\"STEP_2092452108900110336\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (867, 'STEP_2092452108900110337', 'INS260826000255', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092452108900110337', 'DONE', NULL, '2026-08-26 11:20:33', '2026-08-26 11:20:38', '{\"batchNumber\":\"STEP_2092452108900110337\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (868, 'STEP_2092452278953971712', 'AUTO-260826000011', 1, 'LATENT', 'B04-02-18-01', 'B04-02-24-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092452278953971712', 'DONE', NULL, '2026-08-26 11:21:14', '2026-08-26 11:21:16', '{\"batchNumber\":\"STEP_2092452278953971712\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B04-02-24-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (869, 'STEP_2092452404904726528', 'AUTO-260826000012', 1, 'LATENT', 'B01-01-32-01', 'B04-02-25-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092452404904726528', 'DONE', NULL, '2026-08-26 11:21:44', '2026-08-26 11:21:47', '{\"batchNumber\":\"STEP_2092452404904726528\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-25-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (870, 'STEP_2092453449810710528', 'INS260826000256', 1, 'LATENT', 'B04-02-19-01', 'B01-01-32-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092453449810710528', 'DONE', NULL, '2026-08-26 11:25:53', '2026-08-26 11:25:55', '{\"batchNumber\":\"STEP_2092453449810710528\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (871, 'STEP_2092453449810710529', 'INS260826000256', 2, 'CARRY', 'B01-01-01-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092453449810710529', 'DONE', NULL, '2026-08-26 11:25:53', '2026-08-26 11:25:58', '{\"batchNumber\":\"STEP_2092453449810710529\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (872, 'STEP_2092453449810710530', 'INS260826000256', 3, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092453449810710530', 'DONE', NULL, '2026-08-26 11:25:53', '2026-08-26 11:26:00', '{\"batchNumber\":\"STEP_2092453449810710530\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (873, 'STEP_2092455048146718720', 'AUTO-260826000013', 1, 'LATENT', 'B04-02-20-01', 'B04-02-26-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092455048146718720', 'DONE', NULL, '2026-08-26 11:32:14', '2026-08-26 11:32:17', '{\"batchNumber\":\"STEP_2092455048146718720\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-20-01\",\"targetCode\":\"B04-02-26-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (874, 'STEP_2092455090530160640', 'INS260826000257', 1, 'LATENT', 'B04-02-23-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092455090530160640', 'DONE', NULL, '2026-08-26 11:32:24', '2026-08-26 11:32:27', '{\"batchNumber\":\"STEP_2092455090530160640\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (875, 'STEP_2092455090530160641', 'INS260826000257', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092455090530160641', 'DONE', NULL, '2026-08-26 11:32:24', '2026-08-26 11:32:29', '{\"batchNumber\":\"STEP_2092455090530160641\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (876, 'STEP_2092467459306164224', 'INS260826000258', 1, 'CARRY', 'B01-01-01-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092467459306164224', 'DONE', NULL, '2026-08-26 12:21:33', '2026-08-26 12:21:36', '{\"batchNumber\":\"STEP_2092467459306164224\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (877, 'STEP_2092467459314552832', 'INS260826000258', 2, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092467459314552832', 'DONE', NULL, '2026-08-26 12:21:33', '2026-08-26 12:21:39', '{\"batchNumber\":\"STEP_2092467459314552832\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (878, 'STEP_2092467695000883200', 'INS260826000259', 1, 'LATENT', 'B04-02-19-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092467695000883200', 'DONE', NULL, '2026-08-26 12:22:29', '2026-08-26 12:22:32', '{\"batchNumber\":\"STEP_2092467695000883200\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (879, 'STEP_2092467695000883201', 'INS260826000259', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092467695000883201', 'DONE', NULL, '2026-08-26 12:22:29', '2026-08-26 12:22:34', '{\"batchNumber\":\"STEP_2092467695000883201\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (880, 'STEP_2092468170454601728', 'INS260826000260', 1, 'CARRY', 'B01-01-01-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092468170454601728', 'DONE', NULL, '2026-08-26 12:24:23', '2026-08-26 12:24:25', '{\"batchNumber\":\"STEP_2092468170454601728\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (881, 'STEP_2092468170454601729', 'INS260826000260', 2, 'LATENT', 'B01-01-32-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092468170454601729', 'DONE', NULL, '2026-08-26 12:24:23', '2026-08-26 12:24:28', '{\"batchNumber\":\"STEP_2092468170454601729\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (882, 'STEP_2092468831321722880', 'INS260826000261', 1, 'LATENT', 'B04-02-19-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092468831321722880', 'DONE', NULL, '2026-08-26 12:27:00', '2026-08-26 12:27:03', '{\"batchNumber\":\"STEP_2092468831321722880\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (883, 'STEP_2092468831321722881', 'INS260826000261', 2, 'CARRY', 'B01-01-32-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092468831321722881', 'DONE', NULL, '2026-08-26 12:27:00', '2026-08-26 12:27:05', '{\"batchNumber\":\"STEP_2092468831321722881\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (884, 'STEP_2092471012028452864', 'INS260826000262', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092471012028452864', 'DONE', NULL, '2026-08-26 12:35:40', '2026-08-26 12:35:43', '{\"batchNumber\":\"STEP_2092471012028452864\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (885, 'STEP_2092471350659780608', 'SYS-75874A7C', 1, 'CARRY', 'B01-01-01-02', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092471350659780608', 'DONE', NULL, '2026-08-26 12:37:01', '2026-08-26 12:37:04', '{\"batchNumber\":\"STEP_2092471350659780608\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-02\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (886, 'STEP_2092485381609099264', 'AUTO-260826000014', 1, 'LATENT', 'B04-02-18-01', 'B04-02-23-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2092485381609099264', 'DONE', NULL, '2026-08-26 13:32:46', '2026-08-26 13:32:49', '{\"batchNumber\":\"STEP_2092485381609099264\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B04-02-23-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, NULL, NULL);
INSERT INTO `t_task_step` VALUES (887, 'STEP_2092486817004785664', 'SYS-D2740BEA', 1, 'LATENT', 'B04-02-23-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092486817004785664', 'DONE', NULL, '2026-08-26 13:38:28', '2026-08-26 13:38:31', '{\"batchNumber\":\"STEP_2092486817004785664\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (888, 'STEP_2092486817088671744', 'SYS-D2740BEA', 2, 'CARRY', 'B03-01-29-01', 'B03-02-31-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092486817088671744', 'DONE', NULL, '2026-08-26 13:38:28', '2026-08-26 13:38:33', '{\"batchNumber\":\"STEP_2092486817088671744\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B03-02-31-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (889, 'STEP_2092486895870283776', 'SYS-9431C0A9', 1, 'CARRY', 'B03-02-31-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092486895870283776', 'DONE', NULL, '2026-08-26 13:38:47', '2026-08-26 13:38:50', '{\"batchNumber\":\"STEP_2092486895870283776\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-31-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (890, 'STEP_2092486895870283777', 'SYS-9431C0A9', 2, 'LATENT', 'B03-01-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092486895870283777', 'DONE', NULL, '2026-08-26 13:38:47', '2026-08-26 13:38:52', '{\"batchNumber\":\"STEP_2092486895870283777\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (891, 'STEP_2092492617177763840', 'SYS-B684DD22', 1, 'CARRY', 'B04-02-23-01', 'B02-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092492617177763840', 'DONE', NULL, '2026-08-26 14:01:31', '2026-08-26 14:01:34', '{\"batchNumber\":\"STEP_2092492617177763840\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-23-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (892, 'STEP_2092496056628678656', 'SYS-B3EC9495', 1, 'CARRY', 'B04-02-23-01', 'B02-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092496056628678656', 'DONE', NULL, '2026-08-26 14:15:11', '2026-08-26 14:15:14', '{\"batchNumber\":\"STEP_2092496056628678656\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-21-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (893, 'STEP_2092496190955458560', 'SYS-F1EE63B3', 1, 'CARRY', 'B02-02-21-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092496190955458560', 'DONE', NULL, '2026-08-26 14:15:43', '2026-08-26 14:15:46', '{\"batchNumber\":\"STEP_2092496190955458560\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-21-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (894, 'STEP_2092496190959652864', 'SYS-F1EE63B3', 2, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092496190959652864', 'DONE', NULL, '2026-08-26 14:15:43', '2026-08-26 14:15:49', '{\"batchNumber\":\"STEP_2092496190959652864\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (895, 'STEP_2092547941754605568', 'SYS-8B7E9582', 1, 'CARRY', 'B04-02-18-01', 'B02-01-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092547941754605568', 'DONE', NULL, '2026-08-26 17:41:22', '2026-08-26 17:41:24', '{\"batchNumber\":\"STEP_2092547941754605568\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-01-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (896, 'STEP_2092574576277065728', 'SYS-BF6A02D1', 1, 'CARRY', 'B02-01-18-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092574576277065728', 'DONE', NULL, '2026-08-26 19:27:12', '2026-08-26 19:27:15', '{\"batchNumber\":\"STEP_2092574576277065728\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-18-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (897, 'STEP_2092574576386117632', 'SYS-BF6A02D1', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092574576386117632', 'DONE', NULL, '2026-08-26 19:27:12', '2026-08-26 19:27:17', '{\"batchNumber\":\"STEP_2092574576386117632\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (898, 'STEP_2092574741104824320', 'SYS-7260EFE2', 1, 'LATENT', 'B04-02-18-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092574741104824320', 'DONE', NULL, '2026-08-26 19:27:51', '2026-08-26 19:27:53', '{\"batchNumber\":\"STEP_2092574741104824320\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (899, 'STEP_2092574741104824321', 'SYS-7260EFE2', 2, 'CARRY', 'B02-01-36-01', 'B02-01-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092574741104824321', 'DONE', NULL, '2026-08-26 19:27:51', '2026-08-26 19:27:56', '{\"batchNumber\":\"STEP_2092574741104824321\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-01-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (900, 'STEP_2092575259583713280', 'SYS-F58AA23C', 1, 'CARRY', 'B02-01-19-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092575259583713280', 'DONE', NULL, '2026-08-26 19:29:55', '2026-08-26 19:29:57', '{\"batchNumber\":\"STEP_2092575259583713280\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (901, 'STEP_2092575259587907584', 'SYS-F58AA23C', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092575259587907584', 'DONE', NULL, '2026-08-26 19:29:55', '2026-08-26 19:29:59', '{\"batchNumber\":\"STEP_2092575259587907584\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (902, 'STEP_2092575259638239232', 'SYS-E4F625EE', 1, 'CARRY', 'B02-02-21-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092575259638239232', 'DONE', NULL, '2026-08-26 19:29:55', '2026-08-26 19:29:57', '{\"batchNumber\":\"STEP_2092575259638239232\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-21-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (903, 'STEP_2092575259642433536', 'SYS-E4F625EE', 2, 'LATENT', 'B02-02-29-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092575259642433536', 'DONE', NULL, '2026-08-26 19:29:55', '2026-08-26 19:30:00', '{\"batchNumber\":\"STEP_2092575259642433536\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (904, 'STEP_2092575279322107904', 'SYS-A24C0D70', 1, 'CARRY', 'B01-01-24-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092575279322107904', 'DONE', NULL, '2026-08-26 19:29:59', '2026-08-26 19:30:02', '{\"batchNumber\":\"STEP_2092575279322107904\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-24-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (905, 'STEP_2092575279322107905', 'SYS-A24C0D70', 2, 'LATENT', 'B01-01-32-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092575279322107905', 'DONE', NULL, '2026-08-26 19:29:59', '2026-08-26 19:30:05', '{\"batchNumber\":\"STEP_2092575279322107905\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-20-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (906, 'STEP_2092575907729510400', 'SYS-A95975A1', 1, 'LATENT', 'B04-02-18-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092575907729510400', 'DONE', NULL, '2026-08-26 19:32:29', '2026-08-26 19:32:32', '{\"batchNumber\":\"STEP_2092575907729510400\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (907, 'STEP_2092575907733704704', 'SYS-A95975A1', 2, 'CARRY', 'B02-02-29-01', 'B02-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092575907733704704', 'DONE', NULL, '2026-08-26 19:32:29', '2026-08-26 19:32:34', '{\"batchNumber\":\"STEP_2092575907733704704\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (908, 'STEP_2092576330804760576', 'SYS-A722AF25', 1, 'LATENT', 'B04-02-19-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092576330804760576', 'DONE', NULL, '2026-08-26 19:34:10', '2026-08-26 19:34:13', '{\"batchNumber\":\"STEP_2092576330804760576\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (909, 'STEP_2092576330909618176', 'SYS-A722AF25', 2, 'CARRY', 'B02-01-36-01', 'B02-01-20-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092576330909618176', 'DONE', NULL, '2026-08-26 19:34:10', '2026-08-26 19:34:15', '{\"batchNumber\":\"STEP_2092576330909618176\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-01-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (910, 'STEP_2092576526292881408', 'SYS-CB6DFC45', 1, 'CARRY', 'B02-02-20-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092576526292881408', 'DONE', NULL, '2026-08-26 19:34:57', '2026-08-26 19:34:59', '{\"batchNumber\":\"STEP_2092576526292881408\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-20-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (911, 'STEP_2092576526297075712', 'SYS-CB6DFC45', 2, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092576526297075712', 'DONE', NULL, '2026-08-26 19:34:57', '2026-08-26 19:35:02', '{\"batchNumber\":\"STEP_2092576526297075712\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (912, 'STEP_2092577430500937728', 'SYS-56A59DA1', 1, 'CARRY', 'B02-01-20-01', 'B02-01-13-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092577430500937728', 'DONE', NULL, '2026-08-26 19:38:32', '2026-08-26 19:38:35', '{\"batchNumber\":\"STEP_2092577430500937728\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-20-01\",\"targetCode\":\"B02-01-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (913, 'STEP_2092578188512333824', 'SYS-8FD4091D', 1, 'CARRY', 'B02-01-13-01', 'B02-01-05-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092578188512333824', 'DONE', NULL, '2026-08-26 19:41:33', '2026-08-26 19:41:35', '{\"batchNumber\":\"STEP_2092578188512333824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-13-01\",\"targetCode\":\"B02-01-05-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (914, 'STEP_2092579834243977216', 'SYS-E7CC1D57', 1, 'CARRY', 'B02-01-05-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092579834243977216', 'DONE', NULL, '2026-08-26 19:48:05', '2026-08-26 19:48:08', '{\"batchNumber\":\"STEP_2092579834243977216\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-05-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (915, 'STEP_2092579834252365824', 'SYS-E7CC1D57', 2, 'LATENT', 'B02-01-36-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092579834252365824', 'DONE', NULL, '2026-08-26 19:48:05', '2026-08-26 19:48:11', '{\"batchNumber\":\"STEP_2092579834252365824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (916, 'STEP_2092960509384069120', 'SYS-F44B2DD9', 1, 'LATENT', 'B04-02-23-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960509384069120', 'DONE', NULL, '2026-08-27 21:00:45', '2026-08-27 21:00:48', '{\"batchNumber\":\"STEP_2092960509384069120\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (917, 'STEP_2092960509459566592', 'SYS-F44B2DD9', 2, 'CARRY', 'B02-02-29-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092960509459566592', 'DONE', NULL, '2026-08-27 21:00:45', '2026-08-27 21:00:50', '{\"batchNumber\":\"STEP_2092960509459566592\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (918, 'STEP_2092960577499566080', 'SYS-B67E685F', 1, 'CARRY', 'B02-02-26-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960577499566080', 'DONE', NULL, '2026-08-27 21:01:02', '2026-08-27 21:01:04', '{\"batchNumber\":\"STEP_2092960577499566080\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-26-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (919, 'STEP_2092960577499566081', 'SYS-B67E685F', 2, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960577499566081', 'DONE', NULL, '2026-08-27 21:01:02', '2026-08-27 21:01:06', '{\"batchNumber\":\"STEP_2092960577499566081\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (920, 'STEP_2092960791652339712', 'SYS-B1568D4F', 1, 'LATENT', 'B04-02-18-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960791652339712', 'DONE', NULL, '2026-08-27 21:01:53', '2026-08-27 21:01:55', '{\"batchNumber\":\"STEP_2092960791652339712\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (921, 'STEP_2092960791652339713', 'SYS-B1568D4F', 2, 'CARRY', 'B02-01-36-01', 'B02-01-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092960791652339713', 'DONE', NULL, '2026-08-27 21:01:53', '2026-08-27 21:01:58', '{\"batchNumber\":\"STEP_2092960791652339713\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-01-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (922, 'STEP_2092960865262374912', 'SYS-18FEC8FA', 1, 'CARRY', 'B02-01-18-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960865262374912', 'DONE', NULL, '2026-08-27 21:02:10', '2026-08-27 21:02:13', '{\"batchNumber\":\"STEP_2092960865262374912\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-18-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (923, 'STEP_2092960865262374913', 'SYS-18FEC8FA', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960865262374913', 'DONE', NULL, '2026-08-27 21:02:10', '2026-08-27 21:02:15', '{\"batchNumber\":\"STEP_2092960865262374913\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (924, 'STEP_2092960914113433600', 'SYS-68E70983', 1, 'LATENT', 'B04-02-18-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960914113433600', 'DONE', NULL, '2026-08-27 21:02:22', '2026-08-27 21:02:24', '{\"batchNumber\":\"STEP_2092960914113433600\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (925, 'STEP_2092960914113433601', 'SYS-68E70983', 2, 'CARRY', 'B02-01-36-01', 'B02-01-15-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092960914113433601', 'DONE', NULL, '2026-08-27 21:02:22', '2026-08-27 21:02:27', '{\"batchNumber\":\"STEP_2092960914113433601\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-01-15-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (926, 'STEP_2092960961265799168', 'SYS-13796CED', 1, 'CARRY', 'B02-01-15-01', 'B02-01-21-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092960961265799168', 'DONE', NULL, '2026-08-27 21:02:33', '2026-08-27 21:02:36', '{\"batchNumber\":\"STEP_2092960961265799168\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-15-01\",\"targetCode\":\"B02-01-21-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (927, 'STEP_2092968930208518144', 'SYS-C54EE722', 1, 'CARRY', 'B02-01-21-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092968930208518144', 'DONE', NULL, '2026-08-27 21:34:13', '2026-08-27 21:34:15', '{\"batchNumber\":\"STEP_2092968930208518144\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-21-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (928, 'STEP_2092968930263044096', 'SYS-C54EE722', 2, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092968930263044096', 'DONE', NULL, '2026-08-27 21:34:13', '2026-08-27 21:34:18', '{\"batchNumber\":\"STEP_2092968930263044096\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (929, 'STEP_2092970034094804992', 'SYS-DDDB6D1D', 1, 'LATENT', 'B04-02-18-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092970034094804992', 'DONE', NULL, '2026-08-27 21:38:36', '2026-08-27 21:38:39', '{\"batchNumber\":\"STEP_2092970034094804992\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (930, 'STEP_2092970034107387904', 'SYS-DDDB6D1D', 2, 'CARRY', 'B01-02-36-01', 'B01-02-13-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2092970034107387904', 'DONE', NULL, '2026-08-27 21:38:36', '2026-08-27 21:38:41', '{\"batchNumber\":\"STEP_2092970034107387904\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B01-02-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (931, 'STEP_2092979897092935680', 'SYS-7A1AF096', 1, 'CARRY', 'B01-02-13-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092979897092935680', 'DONE', NULL, '2026-08-27 22:17:48', '2026-08-27 22:17:50', '{\"batchNumber\":\"STEP_2092979897092935680\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-13-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (932, 'STEP_2092979897097129984', 'SYS-7A1AF096', 2, 'LATENT', 'B01-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2092979897097129984', 'DONE', NULL, '2026-08-27 22:17:48', '2026-08-27 22:17:53', '{\"batchNumber\":\"STEP_2092979897097129984\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (933, 'STEP_2093542418166190080', 'SYS-A5DACE4B', 1, 'LATENT', 'B04-02-18-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093542418166190080', 'DONE', NULL, '2026-08-29 11:33:03', '2026-08-29 11:33:06', '{\"batchNumber\":\"STEP_2093542418166190080\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (934, 'STEP_2093542418275241984', 'SYS-A5DACE4B', 2, 'CARRY', 'B01-02-36-01', 'B01-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093542418275241984', 'DONE', NULL, '2026-08-29 11:33:03', '2026-08-29 11:33:08', '{\"batchNumber\":\"STEP_2093542418275241984\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B01-02-23-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (935, 'STEP_2093619431694536704', 'SYS-6802EC51', 1, 'CARRY', 'B01-02-23-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093619431694536704', 'DONE', NULL, '2026-08-29 16:39:05', '2026-08-29 16:39:07', '{\"batchNumber\":\"STEP_2093619431694536704\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-23-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (936, 'STEP_2093619431778422784', 'SYS-6802EC51', 2, 'LATENT', 'B01-02-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093619431778422784', 'DONE', NULL, '2026-08-29 16:39:05', '2026-08-29 16:39:10', '{\"batchNumber\":\"STEP_2093619431778422784\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (937, 'STEP_2093619532039065600', 'SYS-41609DC6', 1, 'LATENT', 'B04-02-18-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093619532039065600', 'DONE', NULL, '2026-08-29 16:39:29', '2026-08-29 16:39:31', '{\"batchNumber\":\"STEP_2093619532039065600\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (938, 'STEP_2093619532043259904', 'SYS-41609DC6', 2, 'CARRY', 'B01-01-32-01', 'B01-01-07-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093619532043259904', 'DONE', NULL, '2026-08-29 16:39:29', '2026-08-29 16:39:34', '{\"batchNumber\":\"STEP_2093619532043259904\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-07-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (939, 'STEP_2093634884496134144', 'SYS-739FBD86', 1, 'CARRY', 'B01-01-07-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093634884496134144', 'DONE', NULL, '2026-08-29 17:40:29', '2026-08-29 17:40:32', '{\"batchNumber\":\"STEP_2093634884496134144\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-07-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (940, 'STEP_2093634884609380352', 'SYS-739FBD86', 2, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093634884609380352', 'DONE', NULL, '2026-08-29 17:40:29', '2026-08-29 17:40:34', '{\"batchNumber\":\"STEP_2093634884609380352\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (941, 'STEP_2093638748066680832', 'SYS-36CD7372', 1, 'LATENT', 'B04-02-18-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093638748066680832', 'DONE', NULL, '2026-08-29 17:55:50', '2026-08-29 18:09:34', '{\"batchNumber\":\"STEP_2093638748066680832\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"2\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (942, 'STEP_2093638748167344128', 'SYS-36CD7372', 2, 'CARRY', 'B01-01-32-01', 'B01-01-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093638748167344128', 'DONE', NULL, '2026-08-29 17:55:50', '2026-08-29 18:10:15', '{\"batchNumber\":\"STEP_2093638748167344128\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B01-01-19-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (943, 'STEP_2093641895623397376', 'SYS-9DDD0A34', 1, 'CARRY', 'B01-02-28-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093641895623397376', 'DONE', NULL, '2026-08-29 18:08:21', '2026-08-29 19:54:27', '{\"batchNumber\":\"STEP_2093641895623397376\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-28-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (944, 'STEP_2093641895627591680', 'SYS-9DDD0A34', 2, 'LATENT', 'B01-02-36-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093641895627591680', 'DONE', NULL, '2026-08-29 18:08:21', '2026-08-29 19:54:44', '{\"batchNumber\":\"STEP_2093641895627591680\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (945, 'STEP_2093642084228665344', 'SYS-7D1F4E5A', 1, 'LATENT', 'B04-02-23-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093642084228665344', 'DONE', NULL, '2026-08-29 18:09:06', '2026-08-29 19:40:21', '{\"batchNumber\":\"STEP_2093642084228665344\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"2\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (946, 'STEP_2093642084237053952', 'SYS-7D1F4E5A', 2, 'CARRY', 'B03-01-29-01', 'B03-01-25-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093642084237053952', 'DONE', NULL, '2026-08-29 18:09:06', '2026-08-29 19:54:43', '{\"batchNumber\":\"STEP_2093642084237053952\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B03-01-25-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (947, 'STEP_2093670011066519552', 'SYS-DFB759BA', 1, 'CARRY', 'B01-01-19-01', 'B01-01-32-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093670011066519552', 'DONE', NULL, '2026-08-29 20:00:04', '2026-08-30 17:08:24', '{\"batchNumber\":\"STEP_2093670011066519552\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-19-01\",\"targetCode\":\"B01-01-32-01\",\"robotTags\":\"1\"}', NULL, 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (948, 'STEP_2093670011070713856', 'SYS-DFB759BA', 2, 'LATENT', 'B01-01-32-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093670011070713856', 'DONE', NULL, '2026-08-29 20:00:04', '2026-08-30 17:08:25', '{\"batchNumber\":\"STEP_2093670011070713856\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-32-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (949, 'STEP_2093670011121045504', 'SYS-AFB561A1', 1, 'LATENT', 'B04-02-19-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093670011121045504', 'DONE', NULL, '2026-08-29 20:00:04', '2026-08-29 20:07:09', '{\"batchNumber\":\"STEP_2093670011121045504\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"2\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (950, 'STEP_2093670011121045505', 'SYS-AFB561A1', 2, 'CARRY', 'B01-02-36-01', 'B01-02-24-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093670011121045505', 'DONE', NULL, '2026-08-29 20:00:04', '2026-08-30 17:08:22', '{\"batchNumber\":\"STEP_2093670011121045505\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B01-02-24-01\",\"robotTags\":\"1\"}', NULL, 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (951, 'STEP_2093677643437314048', 'SYS-13DAC7A7', 1, 'CARRY', 'B03-01-25-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093677643437314048', 'DONE', NULL, '2026-08-29 20:30:24', '2026-08-30 17:08:19', '{\"batchNumber\":\"STEP_2093677643437314048\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-25-01\",\"targetCode\":\"B03-01-29-01\",\"robotTags\":\"1\"}', NULL, 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (952, 'STEP_2093677643437314049', 'SYS-13DAC7A7', 2, 'LATENT', 'B03-01-29-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093677643437314049', 'DONE', NULL, '2026-08-29 20:30:24', '2026-08-30 17:08:20', '{\"batchNumber\":\"STEP_2093677643437314049\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B04-02-20-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '03', NULL, NULL);
INSERT INTO `t_task_step` VALUES (953, 'STEP_2093989236398231552', 'SYS-CC7ACF0E', 1, 'CARRY', 'B01-02-24-01', 'B01-02-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2093989236398231552', 'DONE', NULL, '2026-08-30 17:08:33', '2026-08-30 17:08:35', '{\"batchNumber\":\"STEP_2093989236398231552\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-24-01\",\"targetCode\":\"B01-02-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (954, 'STEP_2093989236503089152', 'SYS-CC7ACF0E', 2, 'LATENT', 'B01-02-36-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2093989236503089152', 'DONE', NULL, '2026-08-30 17:08:33', '2026-08-30 17:08:38', '{\"batchNumber\":\"STEP_2093989236503089152\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-36-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (955, 'STEP_2094233709816451072', 'INS260831000263', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094233709816451072', 'DONE', NULL, '2026-08-31 09:20:00', '2026-08-31 09:20:03', '{\"batchNumber\":\"STEP_2094233709816451072\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (956, 'STEP_2094235848735330304', 'INS260831000264', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094235848735330304', 'DONE', NULL, '2026-08-31 09:28:30', '2026-08-31 09:28:32', '{\"batchNumber\":\"STEP_2094235848735330304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (957, 'STEP_2094242601560576000', 'INS260831000265', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094242601560576000', 'DONE', NULL, '2026-08-31 09:55:20', '2026-08-31 09:55:22', '{\"batchNumber\":\"STEP_2094242601560576000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (958, 'STEP_2094242979043741696', 'INS260831000266', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094242979043741696', 'DONE', NULL, '2026-08-31 09:56:50', '2026-08-31 09:56:52', '{\"batchNumber\":\"STEP_2094242979043741696\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (959, 'STEP_2094243356539490304', 'INS260831000267', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094243356539490304', 'DONE', NULL, '2026-08-31 09:58:20', '2026-08-31 09:58:22', '{\"batchNumber\":\"STEP_2094243356539490304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (960, 'STEP_2094243482356027392', 'INS260831000268', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094243482356027392', 'DONE', NULL, '2026-08-31 09:58:50', '2026-08-31 09:58:52', '{\"batchNumber\":\"STEP_2094243482356027392\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (961, 'STEP_2094245789256781824', 'INS260831000269', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094245789256781824', 'DONE', NULL, '2026-08-31 10:08:00', '2026-08-31 10:08:02', '{\"batchNumber\":\"STEP_2094245789256781824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (962, 'STEP_2094247592933330944', 'INS260831000270', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094247592933330944', 'CANCELLED', '任务已取消', '2026-08-31 10:15:10', '2026-08-31 10:24:21', '{\"batchNumber\":\"STEP_2094247592933330944\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (963, 'STEP_2094251032128393216', 'INS260831000271', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094251032128393216', 'DONE', NULL, '2026-08-31 10:28:50', '2026-08-31 10:29:29', '{\"batchNumber\":\"STEP_2094251032128393216\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (964, 'STEP_2094251409603170304', 'INS260831000272', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094251409603170304', 'CANCELLED', '任务已取消', '2026-08-31 10:30:20', '2026-08-31 10:30:29', '{\"batchNumber\":\"STEP_2094251409603170304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (965, 'STEP_2094251493489250304', 'INS260831000273', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094251493489250304', 'DONE', NULL, '2026-08-31 10:30:40', '2026-08-31 10:30:45', '{\"batchNumber\":\"STEP_2094251493489250304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (966, 'STEP_2094253129263616000', 'INS260831000274', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094253129263616000', 'DONE', NULL, '2026-08-31 10:37:10', '2026-08-31 10:37:26', '{\"batchNumber\":\"STEP_2094253129263616000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (967, 'STEP_2094254219807821824', 'INS260831000275', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094254219807821824', 'DONE', NULL, '2026-08-31 10:41:30', '2026-08-31 10:41:35', '{\"batchNumber\":\"STEP_2094254219807821824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (968, 'STEP_2094259378784964608', 'INS260831000276', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094259378784964608', 'DONE', NULL, '2026-08-31 11:02:00', '2026-08-31 11:03:10', '{\"batchNumber\":\"STEP_2094259378784964608\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (969, 'STEP_2094260427390324736', 'INS260831000277', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094260427390324736', 'DONE', NULL, '2026-08-31 11:06:10', '2026-08-31 11:08:30', '{\"batchNumber\":\"STEP_2094260427390324736\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (970, 'STEP_2094261433985536000', 'INS260831000278', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094261433985536000', 'DONE', NULL, '2026-08-31 11:10:10', '2026-08-31 11:10:29', '{\"batchNumber\":\"STEP_2094261433985536000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (971, 'STEP_2094294233887412224', 'INS260831000279', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094294233887412224', 'DONE', NULL, '2026-08-31 13:20:30', '2026-08-31 13:20:32', '{\"batchNumber\":\"STEP_2094294233887412224\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (972, 'STEP_2094294485105250304', 'INS260831000280', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094294485105250304', 'DONE', NULL, '2026-08-31 13:21:30', '2026-08-31 13:21:33', '{\"batchNumber\":\"STEP_2094294485105250304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (973, 'STEP_2094294736830599168', 'INS260831000281', 1, 'CARRY', 'B01-01-01-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094294736830599168', 'DONE', NULL, '2026-08-31 13:22:30', '2026-08-31 13:22:33', '{\"batchNumber\":\"STEP_2094294736830599168\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (974, 'STEP_2094294820649570304', 'INS260831000282', 1, 'CARRY', 'B04-02-20-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094294820649570304', 'DONE', NULL, '2026-08-31 13:22:50', '2026-08-31 13:22:53', '{\"batchNumber\":\"STEP_2094294820649570304\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-20-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (975, 'STEP_2094295072299421696', 'INS260831000283', 1, 'CARRY', 'B01-01-01-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094295072299421696', 'DONE', NULL, '2026-08-31 13:23:50', '2026-08-31 13:23:52', '{\"batchNumber\":\"STEP_2094295072299421696\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (976, 'STEP_2094295156189696000', 'INS260831000284', 1, 'CARRY', 'B04-02-19-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094295156189696000', 'DONE', NULL, '2026-08-31 13:24:10', '2026-08-31 13:24:12', '{\"batchNumber\":\"STEP_2094295156189696000\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-19-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (977, 'STEP_2094295282039787520', 'INS260831000285', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094295282039787520', 'DONE', NULL, '2026-08-31 13:24:40', '2026-08-31 13:24:42', '{\"batchNumber\":\"STEP_2094295282039787520\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (978, 'STEP_2094299266624393216', 'INS260831000286', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094299266624393216', 'DONE', NULL, '2026-08-31 13:40:30', '2026-08-31 13:40:32', '{\"batchNumber\":\"STEP_2094299266624393216\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (979, 'STEP_2094318896323629056', 'INS260831000288', 1, 'CARRY', 'B01-01-01-02', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094318896323629056', 'DONE', NULL, '2026-08-31 14:58:30', '2026-08-31 14:58:33', '{\"batchNumber\":\"STEP_2094318896323629056\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-02\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (980, 'STEP_2094346914014302208', 'INS260831000289', 1, 'CARRY', 'B04-02-24-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094346914014302208', 'DONE', NULL, '2026-08-31 16:49:50', '2026-08-31 16:49:52', '{\"batchNumber\":\"STEP_2094346914014302208\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000409', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (981, 'STEP_2094349178871353344', 'INS260831000290', 1, 'CARRY', 'B04-02-24-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094349178871353344', 'DONE', NULL, '2026-08-31 16:58:50', '2026-08-31 16:58:53', '{\"batchNumber\":\"STEP_2094349178871353344\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (982, 'STEP_2094349472464244736', 'INS260831000291', 1, 'CARRY', 'B04-02-24-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094349472464244736', 'DONE', NULL, '2026-08-31 17:00:00', '2026-08-31 17:00:03', '{\"batchNumber\":\"STEP_2094349472464244736\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (983, 'STEP_2094349682217193472', 'INS260831000292', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094349682217193472', 'DONE', NULL, '2026-08-31 17:00:50', '2026-08-31 17:00:52', '{\"batchNumber\":\"STEP_2094349682217193472\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (984, 'STEP_2094349682343022592', 'INS260831000293', 1, 'CARRY', 'B01-01-01-02', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094349682343022592', 'DONE', NULL, '2026-08-31 17:00:50', '2026-08-31 17:00:53', '{\"batchNumber\":\"STEP_2094349682343022592\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-02\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000379', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (985, 'STEP_2094349933825101824', 'INS260831000294', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094349933825101824', 'DONE', NULL, '2026-08-31 17:01:50', '2026-08-31 17:01:52', '{\"batchNumber\":\"STEP_2094349933825101824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (986, 'STEP_2094361913583603712', 'SYS-77BF8180', 1, 'CARRY', 'B04-01-10-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094361913583603712', 'DONE', NULL, '2026-08-31 17:49:26', '2026-08-31 17:49:29', '{\"batchNumber\":\"STEP_2094361913583603712\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-10-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (987, 'STEP_2094362015706517504', 'SYS-AB8E4731', 1, 'CARRY', 'B04-01-14-01', 'B04-02-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094362015706517504', 'DONE', NULL, '2026-08-31 17:49:51', '2026-08-31 17:49:53', '{\"batchNumber\":\"STEP_2094362015706517504\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-14-01\",\"targetCode\":\"B04-02-19-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (988, 'STEP_2094363621105733632', 'SYS-0C57F9E8', 1, 'CARRY', 'B04-01-17-01', 'B04-02-13-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094363621105733632', 'DONE', NULL, '2026-08-31 17:56:13', '2026-08-31 17:56:16', '{\"batchNumber\":\"STEP_2094363621105733632\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-17-01\",\"targetCode\":\"B04-02-13-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (989, 'STEP_2094364245142671360', 'SYS-93996838', 1, 'CARRY', 'B04-01-16-01', 'B04-02-14-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094364245142671360', 'DONE', NULL, '2026-08-31 17:58:42', '2026-08-31 17:58:45', '{\"batchNumber\":\"STEP_2094364245142671360\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-16-01\",\"targetCode\":\"B04-02-14-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (990, 'STEP_2094365620136185856', 'SYS-9EB445D9', 1, 'CARRY', 'B04-01-17-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094365620136185856', 'DONE', NULL, '2026-08-31 18:04:10', '2026-08-31 18:04:12', '{\"batchNumber\":\"STEP_2094365620136185856\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-17-01\",\"targetCode\":\"B04-02-20-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (991, 'STEP_2094365879402893312', 'SYS-DD76A5EB', 1, 'CARRY', 'B04-01-21-01', 'B04-01-35-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094365879402893312', 'DONE', NULL, '2026-08-31 18:05:12', '2026-08-31 18:05:15', '{\"batchNumber\":\"STEP_2094365879402893312\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-21-01\",\"targetCode\":\"B04-01-35-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (992, 'STEP_2094365879411281920', 'SYS-DD76A5EB', 2, 'LATENT', 'B04-01-35-01', 'B04-02-21-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2094365879411281920', 'DONE', NULL, '2026-08-31 18:05:12', '2026-08-31 18:05:17', '{\"batchNumber\":\"STEP_2094365879411281920\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-01-35-01\",\"targetCode\":\"B04-02-21-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '04', NULL, NULL);
INSERT INTO `t_task_step` VALUES (993, 'STEP_2094366943929831424', 'SYS-B0C159DA', 1, 'CARRY', 'B04-02-21-01', 'B02-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094366943929831424', 'DONE', NULL, '2026-08-31 18:09:26', '2026-08-31 18:09:28', '{\"batchNumber\":\"STEP_2094366943929831424\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-21-01\",\"targetCode\":\"B02-01-24-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (994, 'STEP_2094578576308441088', 'WMS000001', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094578576308441088', 'DONE', NULL, '2026-09-01 08:10:23', '2026-09-01 08:10:25', '{\"batchNumber\":\"STEP_2094578576308441088\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (995, 'STEP_2094578682491441152', 'WMS000002', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094578682491441152', 'DONE', NULL, '2026-09-01 08:10:48', '2026-09-01 08:10:50', '{\"batchNumber\":\"STEP_2094578682491441152\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (996, 'STEP_2094578802284957696', 'WMS000003', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094578802284957696', 'DONE', NULL, '2026-09-01 08:11:17', '2026-09-01 08:11:19', '{\"batchNumber\":\"STEP_2094578802284957696\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (997, 'STEP_2094578873894309888', 'WMS000004', 1, 'CARRY', 'B01-01-01-01', 'B01-01-02-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094578873894309888', 'DONE', NULL, '2026-09-01 08:11:34', '2026-09-01 08:11:36', '{\"batchNumber\":\"STEP_2094578873894309888\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-02-01\",\"shelfHeightUpperLimit\":1,\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '01', NULL, 1);
INSERT INTO `t_task_step` VALUES (998, 'STEP_2094589931920953344', 'INS260901000295', 1, 'CARRY', 'B04-02-23-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094589931920953344', 'DONE', NULL, '2026-09-01 08:55:30', '2026-09-01 08:55:33', '{\"batchNumber\":\"STEP_2094589931920953344\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (999, 'STEP_2094590603135422464', 'INS260901000296', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094590603135422464', 'DONE', NULL, '2026-09-01 08:58:10', '2026-09-01 08:58:13', '{\"batchNumber\":\"STEP_2094590603135422464\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1000, 'STEP_2094590686862118912', 'INS260901000297', 1, 'CARRY', 'B01-01-01-02', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094590686862118912', 'DONE', NULL, '2026-09-01 08:58:30', '2026-09-01 08:58:33', '{\"batchNumber\":\"STEP_2094590686862118912\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-02\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1001, 'STEP_2094591106305101824', 'INS260901000298', 1, 'CARRY', 'B01-01-01-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094591106305101824', 'DONE', NULL, '2026-09-01 09:00:10', '2026-09-01 09:00:13', '{\"batchNumber\":\"STEP_2094591106305101824\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1002, 'STEP_2094591274068873216', 'INS260901000299', 1, 'CARRY', 'B04-02-18-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094591274068873216', 'DONE', NULL, '2026-09-01 09:00:50', '2026-09-01 09:00:53', '{\"batchNumber\":\"STEP_2094591274068873216\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1003, 'STEP_2094599081870626816', 'SYS-423DCE59', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094599081870626816', 'CANCELLED', '任务已取消', '2026-09-01 09:31:52', '2026-09-01 09:32:14', '{\"batchNumber\":\"STEP_2094599081820295168\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotTags\":\"1\",\"robotId\":\"CARRY-01\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1004, 'STEP_2094600427340435456', 'SYS-C4D354EF', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094600427340435456', 'CANCELLED', '任务已取消', '2026-09-01 09:37:12', '2026-09-01 09:37:15', '{\"batchNumber\":\"STEP_2094600427281715200\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotId\":\"CARRY-01\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1005, 'STEP_2094600900717973504', 'SYS-8157180C', 1, 'LATENT', 'B03-01-29-01', 'B03-01-24-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094600900717973504', 'DONE', NULL, '2026-09-01 09:39:05', '2026-09-01 09:44:26', '{\"batchNumber\":\"STEP_2094600900646670336\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B03-01-24-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1006, 'STEP_2094601590060224512', 'SYS-78758A4A', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094601590060224512', 'CANCELLED', '任务已取消', '2026-09-01 09:41:50', '2026-09-01 09:41:51', '{\"batchNumber\":\"STEP_2094601589988921344\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotId\":\"CARRY-01\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1007, 'STEP_2094602221755961344', 'SYS-5200FA0F', 1, 'CARRY', 'B01-01-01-01', 'B01-01-01-02', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094602221755961344', 'CANCELLED', '任务已取消', '2026-09-01 09:44:20', '2026-09-01 09:48:16', '{\"batchNumber\":\"STEP_2094602221684658176\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-01-02\",\"robotId\":\"CARRY-01\"}', NULL, 5, NULL, 0, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1008, 'STEP_2094602395697942528', 'SYS-92568999', 1, 'CARRY', 'B01-01-01-01', 'B01-01-12-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094602395697942528', 'DONE', NULL, '2026-09-01 09:45:02', '2026-09-01 09:45:08', '{\"batchNumber\":\"STEP_2094602395693748224\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B01-01-12-01\",\"robotId\":\"CARRY-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1009, 'STEP_2094602443114549248', 'SYS-3FB85442', 1, 'CARRY', 'B01-01-12-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094602443114549248', 'DONE', NULL, '2026-09-01 09:45:13', '2026-09-01 09:45:15', '{\"batchNumber\":\"STEP_2094602443114549248\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-12-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000378', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1010, 'STEP_2094602646878031872', 'SYS-42CC1E45', 1, 'CARRY', 'B03-01-24-01', 'B03-01-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094602646878031872', 'DONE', NULL, '2026-09-01 09:46:02', '2026-09-01 09:46:04', '{\"batchNumber\":\"STEP_2094602646878031872\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-24-01\",\"targetCode\":\"B03-01-29-01\",\"robotId\":\"CARRY-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1011, 'STEP_2094602761860681728', 'SYS-A0EAF721', 1, 'LATENT', 'B03-01-29-01', 'B04-02-31-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094602761860681728', 'DONE', NULL, '2026-09-01 09:46:29', '2026-09-01 09:46:32', '{\"batchNumber\":\"STEP_2094602761860681728\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-01-29-01\",\"targetCode\":\"B04-02-31-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1012, 'STEP_2094603196847755264', 'SYS-A739B077', 1, 'LATENT', 'B04-02-31-01', 'B04-02-20-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094603196847755264', 'CANCELLED', '任务已取消', '2026-09-01 09:48:13', '2026-09-01 09:48:18', '{\"batchNumber\":\"STEP_2094603196847755264\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-31-01\",\"targetCode\":\"B04-02-20-01\",\"robotId\":\"LATENT-01\"}', '{\"driverEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 0, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1013, 'STEP_2094603880305397760', 'SYS-C77CE71E', 1, 'LATENT', 'B04-02-31-01', 'B02-01-19-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094603880305397760', 'DONE', NULL, '2026-09-01 09:50:56', '2026-09-01 09:50:58', '{\"batchNumber\":\"STEP_2094603880305397760\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-31-01\",\"targetCode\":\"B02-01-19-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1014, 'STEP_2094603962115297280', 'SYS-FCEBA896', 1, 'LATENT', 'B03-02-36-01', 'B02-01-36-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2094603962115297280', 'DONE', NULL, '2026-09-01 09:51:15', '2026-09-01 09:51:18', '{\"batchNumber\":\"STEP_2094603962115297280\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B03-02-36-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1015, 'STEP_2094603962115297281', 'SYS-FCEBA896', 2, 'CARRY', 'B02-01-19-01', 'B02-01-36-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094603962115297281', 'DONE', NULL, '2026-09-01 09:51:15', '2026-09-01 09:51:20', '{\"batchNumber\":\"STEP_2094603962115297281\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-19-01\",\"targetCode\":\"B02-01-36-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1016, 'STEP_2094603962115297282', 'SYS-FCEBA896', 3, 'LATENT', 'B02-01-36-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094603962115297282', 'DONE', NULL, '2026-09-01 09:51:15', '2026-09-01 09:51:23', '{\"batchNumber\":\"STEP_2094603962115297282\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1017, 'STEP_2094604030444703744', 'SYS-1ED3C957', 1, 'LATENT', 'B04-02-18-01', 'B02-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094604030444703744', 'DONE', NULL, '2026-09-01 09:51:31', '2026-09-01 09:51:34', '{\"batchNumber\":\"STEP_2094604030444703744\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-02-23-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1018, 'STEP_2094605098289336320', 'SYS-2BCA4C96', 1, 'LATENT', 'B02-01-36-01', 'B02-02-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2094605098289336320', 'DONE', NULL, '2026-09-01 09:55:46', '2026-09-01 09:55:48', '{\"batchNumber\":\"STEP_2094605098289336320\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-01-36-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1019, 'STEP_2094605098293530624', 'SYS-2BCA4C96', 2, 'CARRY', 'B02-02-23-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094605098293530624', 'DONE', NULL, '2026-09-01 09:55:46', '2026-09-01 09:55:51', '{\"batchNumber\":\"STEP_2094605098293530624\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-23-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1020, 'STEP_2094605098293530625', 'SYS-2BCA4C96', 3, 'LATENT', 'B02-02-29-01', 'B04-02-18-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094605098293530625', 'DONE', NULL, '2026-09-01 09:55:46', '2026-09-01 09:55:53', '{\"batchNumber\":\"STEP_2094605098293530625\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-18-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1021, 'STEP_2094605429144424448', 'SYS-9C937FD0', 1, 'LATENT', 'B04-02-18-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094605429144424448', 'DONE', NULL, '2026-09-01 09:57:05', '2026-09-01 09:57:07', '{\"batchNumber\":\"STEP_2094605429144424448\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-18-01\",\"targetCode\":\"B02-02-29-01\",\"robotTags\":\"2\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1022, 'STEP_2094605429144424449', 'SYS-9C937FD0', 2, 'CARRY', 'B02-02-29-01', 'B02-02-22-01', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2094605429144424449', 'DONE', NULL, '2026-09-01 09:57:05', '2026-09-01 09:57:10', '{\"batchNumber\":\"STEP_2094605429144424449\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B02-02-22-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1023, 'STEP_2094607098775212032', 'SYS-F38ADE7E', 1, 'LATENT', 'B02-02-29-01', 'B04-02-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2094607098775212032', 'DONE', NULL, '2026-09-01 10:03:43', '2026-09-01 10:03:45', '{\"batchNumber\":\"STEP_2094607098775212032\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-29-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1024, 'STEP_2094607285987971072', 'SYS-A2A5DB36', 1, 'LATENT', 'B04-02-29-01', 'B02-02-29-01', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2094607285987971072', 'DONE', NULL, '2026-09-01 10:04:28', '2026-09-01 10:04:30', '{\"batchNumber\":\"STEP_2094607285987971072\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-29-01\",\"targetCode\":\"B02-02-29-01\",\"robotId\":\"LATENT-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'LATENT-01', NULL);
INSERT INTO `t_task_step` VALUES (1025, 'STEP_2094612753149988864', 'SYS-3D0941EB', 1, 'CARRY', 'B01-01-15-01', 'B04-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094612753149988864', 'DONE', NULL, '2026-09-01 10:26:11', '2026-09-01 10:26:14', '{\"batchNumber\":\"STEP_2094612753149988864\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-15-01\",\"targetCode\":\"B04-02-23-01\",\"robotId\":\"CARRY-01\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, 'CARRY-01', NULL);
INSERT INTO `t_task_step` VALUES (1026, 'STEP_2094613437261942784', 'SYS-A916579F', 1, 'CARRY', 'B04-02-23-01', 'B01-02-15-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094613437261942784', 'DONE', NULL, '2026-09-01 10:28:54', '2026-09-01 10:28:56', '{\"batchNumber\":\"STEP_2094613437261942784\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-23-01\",\"targetCode\":\"B01-02-15-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` VALUES (1027, 'STEP_2094613533995175936', 'SYS-56B44061', 1, 'LATENT', 'B01-02-15-01', 'B04-02-27-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094613533995175936', 'DONE', NULL, '2026-09-01 10:29:17', '2026-09-01 10:29:20', '{\"batchNumber\":\"STEP_2094613533995175936\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-02-15-01\",\"targetCode\":\"B04-02-27-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, NULL, 1, NULL, '60002', NULL);
INSERT INTO `t_task_step` VALUES (1028, 'STEP_2094619124293570560', 'INS260901000301', 1, 'CARRY', 'B04-02-25-01', 'B01-01-01-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094619124293570560', 'DONE', NULL, '2026-09-01 10:51:30', '2026-09-01 10:51:32', '{\"batchNumber\":\"STEP_2094619124293570560\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-25-01\",\"targetCode\":\"B01-01-01-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000397', 1, '01', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1029, 'STEP_2094621794773372928', 'SYS-DBB75D8A', 1, 'CARRY', 'B04-02-24-01', 'B02-02-26-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2094621794773372928', 'DONE', NULL, '2026-09-01 11:02:07', '2026-09-01 11:02:09', '{\"batchNumber\":\"STEP_2094621794773372928\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B04-02-24-01\",\"targetCode\":\"B02-02-26-01\",\"robotTags\":\"1\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000396', 1, '02', NULL, NULL);
INSERT INTO `t_task_step` VALUES (1030, 'STEP_2095311196239564800', 'SYS-5EBA1164', 1, 'CARRY', 'B01-01-01-01', 'B02-02-29-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2095311196239564800', 'DONE', NULL, '2026-09-03 08:41:33', '2026-09-03 08:41:35', '{\"batchNumber\":\"STEP_2095311196239564800\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B01-01-01-01\",\"targetCode\":\"B02-02-29-01\",\"robotId\":\"80001\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000397', 1, NULL, '80001', NULL);
INSERT INTO `t_task_step` VALUES (1031, 'STEP_2095311250195091456', 'SYS-A52E49AD', 1, 'LATENT', 'B02-02-29-01', 'B04-02-23-01', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2095311250195091456', 'DONE', NULL, '2026-09-03 08:41:46', '2026-09-03 08:41:48', '{\"batchNumber\":\"STEP_2095311250195091456\",\"type\":\"TRANSPORT\",\"sourceCode\":\"B02-02-29-01\",\"targetCode\":\"B04-02-23-01\",\"robotId\":\"60002\"}', '{\"code\":0,\"msg\":\"virtual dispatch success\"}', 4, '250207000397', 1, NULL, '60002', NULL);

-- ----------------------------
-- Table structure for t_wms_callback_retry
-- ----------------------------
DROP TABLE IF EXISTS `t_wms_callback_retry`;
CREATE TABLE `t_wms_callback_retry`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务编号',
  `task_status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '任务状态: CREATED/EXECUTING/DONE/FAILED/CANCELLED',
  `payload_json` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '回调请求体JSON（仅含taskNo和status）',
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
) ENGINE = InnoDB AUTO_INCREMENT = 330 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'WMS回调记录表(唯一键uk_taskno_status保证每个任务每状态只回调一次)' ROW_FORMAT = Dynamic;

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
INSERT INTO `t_wms_callback_retry` VALUES (59, 'INS260826000184', 'CREATED', '{\"taskNo\":\"INS260826000184\",\"status\":\"CREATED\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:02:50', '2026-08-26 09:02:50', '2026-08-26 09:02:50');
INSERT INTO `t_wms_callback_retry` VALUES (60, 'INS260826000184', 'EXECUTING', '{\"taskNo\":\"INS260826000184\",\"status\":\"EXECUTING\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:02:50', '2026-08-26 09:02:50', '2026-08-26 09:02:50');
INSERT INTO `t_wms_callback_retry` VALUES (61, 'INS260826000184', 'CANCELLED', '{\"taskNo\":\"INS260826000184\",\"status\":\"CANCELLED\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, '处理失败: 未找到对应的本地任务: INS260826000184', 'FAILED', '2026-08-26 09:05:09', '2026-08-26 09:05:09', '2026-08-26 09:05:09');
INSERT INTO `t_wms_callback_retry` VALUES (62, 'INS260826000202', 'CREATED', '{\"taskNo\":\"INS260826000202\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:29:30', '2026-08-26 09:29:30', '2026-08-26 09:29:30');
INSERT INTO `t_wms_callback_retry` VALUES (63, 'INS260826000202', 'EXECUTING', '{\"taskNo\":\"INS260826000202\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:29:30', '2026-08-26 09:29:30', '2026-08-26 09:29:30');
INSERT INTO `t_wms_callback_retry` VALUES (64, 'INS260826000202', 'CANCELLED', '{\"taskNo\":\"INS260826000202\",\"status\":\"CANCELLED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:33:21', '2026-08-26 09:29:51', '2026-08-26 09:33:22');
INSERT INTO `t_wms_callback_retry` VALUES (68, 'INS260826000203', 'CREATED', '{\"taskNo\":\"INS260826000203\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:33:50', '2026-08-26 09:33:50', '2026-08-26 09:33:50');
INSERT INTO `t_wms_callback_retry` VALUES (69, 'INS260826000203', 'EXECUTING', '{\"taskNo\":\"INS260826000203\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:33:50', '2026-08-26 09:33:50', '2026-08-26 09:33:50');
INSERT INTO `t_wms_callback_retry` VALUES (70, 'INS260826000203', 'CANCELLED', '{\"taskNo\":\"INS260826000203\",\"status\":\"CANCELLED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:33:56', '2026-08-26 09:33:56', '2026-08-26 09:33:55');
INSERT INTO `t_wms_callback_retry` VALUES (71, 'INS260826000204', 'CREATED', '{\"taskNo\":\"INS260826000204\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:34:10', '2026-08-26 09:34:10', '2026-08-26 09:34:10');
INSERT INTO `t_wms_callback_retry` VALUES (72, 'INS260826000204', 'EXECUTING', '{\"taskNo\":\"INS260826000204\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:34:10', '2026-08-26 09:34:10', '2026-08-26 09:34:10');
INSERT INTO `t_wms_callback_retry` VALUES (73, 'INS260826000204', 'CANCELLED', '{\"taskNo\":\"INS260826000204\",\"status\":\"CANCELLED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:34:19', '2026-08-26 09:34:19', '2026-08-26 09:34:18');
INSERT INTO `t_wms_callback_retry` VALUES (74, 'INS260826000205', 'CREATED', '{\"taskNo\":\"INS260826000205\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:36:20', '2026-08-26 09:36:20', '2026-08-26 09:36:20');
INSERT INTO `t_wms_callback_retry` VALUES (75, 'INS260826000205', 'EXECUTING', '{\"taskNo\":\"INS260826000205\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:36:20', '2026-08-26 09:36:20', '2026-08-26 09:36:20');
INSERT INTO `t_wms_callback_retry` VALUES (77, 'INS260826000205', 'DONE', '{\"taskNo\":\"INS260826000205\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:36:33', '2026-08-26 09:36:33', '2026-08-26 09:36:33');
INSERT INTO `t_wms_callback_retry` VALUES (78, 'INS260826000206', 'CREATED', '{\"taskNo\":\"INS260826000206\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:37:20', '2026-08-26 09:37:20', '2026-08-26 09:37:20');
INSERT INTO `t_wms_callback_retry` VALUES (79, 'INS260826000206', 'EXECUTING', '{\"taskNo\":\"INS260826000206\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:37:20', '2026-08-26 09:37:20', '2026-08-26 09:37:20');
INSERT INTO `t_wms_callback_retry` VALUES (80, 'INS260826000206', 'CANCELLED', '{\"taskNo\":\"INS260826000206\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 1, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'SUCCESS', '2026-08-26 09:38:15', '2026-08-26 09:37:45', '2026-08-26 09:38:22');
INSERT INTO `t_wms_callback_retry` VALUES (81, 'INS260826000207', 'CREATED', '{\"taskNo\":\"INS260826000207\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:38:54', '2026-08-26 09:38:54', '2026-08-26 09:38:54');
INSERT INTO `t_wms_callback_retry` VALUES (82, 'INS260826000207', 'EXECUTING', '{\"taskNo\":\"INS260826000207\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:38:54', '2026-08-26 09:38:54', '2026-08-26 09:38:54');
INSERT INTO `t_wms_callback_retry` VALUES (83, 'INS260826000207', 'CANCELLED', '{\"taskNo\":\"INS260826000207\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:40:00', '2026-08-26 09:40:00', '2026-08-26 09:40:00');
INSERT INTO `t_wms_callback_retry` VALUES (84, 'INS260826000208', 'CREATED', '{\"taskNo\":\"INS260826000208\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:41:40', '2026-08-26 09:41:40', '2026-08-26 09:41:40');
INSERT INTO `t_wms_callback_retry` VALUES (85, 'INS260826000208', 'EXECUTING', '{\"taskNo\":\"INS260826000208\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:41:40', '2026-08-26 09:41:40', '2026-08-26 09:41:40');
INSERT INTO `t_wms_callback_retry` VALUES (86, 'INS260826000208', 'CANCELLED', '{\"taskNo\":\"INS260826000208\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:43:22', '2026-08-26 09:43:22', '2026-08-26 09:43:22');
INSERT INTO `t_wms_callback_retry` VALUES (87, 'INS260826000209', 'CREATED', '{\"taskNo\":\"INS260826000209\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:43:40', '2026-08-26 09:43:40', '2026-08-26 09:43:40');
INSERT INTO `t_wms_callback_retry` VALUES (88, 'INS260826000209', 'EXECUTING', '{\"taskNo\":\"INS260826000209\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:43:40', '2026-08-26 09:43:40', '2026-08-26 09:43:40');
INSERT INTO `t_wms_callback_retry` VALUES (89, 'INS260826000209', 'CANCELLED', '{\"taskNo\":\"INS260826000209\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:43:42', '2026-08-26 09:43:42', '2026-08-26 09:43:42');
INSERT INTO `t_wms_callback_retry` VALUES (90, 'INS260826000210', 'CREATED', '{\"taskNo\":\"INS260826000210\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:48:10', '2026-08-26 09:48:10', '2026-08-26 09:48:10');
INSERT INTO `t_wms_callback_retry` VALUES (91, 'INS260826000210', 'EXECUTING', '{\"taskNo\":\"INS260826000210\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:48:10', '2026-08-26 09:48:10', '2026-08-26 09:48:10');
INSERT INTO `t_wms_callback_retry` VALUES (92, 'INS260826000210', 'CANCELLED', '{\"taskNo\":\"INS260826000210\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:48:25', '2026-08-26 09:48:25', '2026-08-26 09:48:24');
INSERT INTO `t_wms_callback_retry` VALUES (93, 'INS260826000211', 'CREATED', '{\"taskNo\":\"INS260826000211\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:50:50', '2026-08-26 09:50:50', '2026-08-26 09:50:50');
INSERT INTO `t_wms_callback_retry` VALUES (94, 'INS260826000211', 'EXECUTING', '{\"taskNo\":\"INS260826000211\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:50:50', '2026-08-26 09:50:50', '2026-08-26 09:50:50');
INSERT INTO `t_wms_callback_retry` VALUES (95, 'INS260826000211', 'CANCELLED', '{\"taskNo\":\"INS260826000211\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:50:52', '2026-08-26 09:50:52', '2026-08-26 09:50:52');
INSERT INTO `t_wms_callback_retry` VALUES (96, 'INS260826000212', 'CREATED', '{\"taskNo\":\"INS260826000212\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:52:20', '2026-08-26 09:52:20', '2026-08-26 09:52:20');
INSERT INTO `t_wms_callback_retry` VALUES (97, 'INS260826000212', 'EXECUTING', '{\"taskNo\":\"INS260826000212\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:52:20', '2026-08-26 09:52:20', '2026-08-26 09:52:20');
INSERT INTO `t_wms_callback_retry` VALUES (98, 'INS260826000212', 'CANCELLED', '{\"taskNo\":\"INS260826000212\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:52:24', '2026-08-26 09:52:24', '2026-08-26 09:52:24');
INSERT INTO `t_wms_callback_retry` VALUES (99, 'INS260826000213', 'CREATED', '{\"taskNo\":\"INS260826000213\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:54:30', '2026-08-26 09:54:30', '2026-08-26 09:54:30');
INSERT INTO `t_wms_callback_retry` VALUES (100, 'INS260826000213', 'EXECUTING', '{\"taskNo\":\"INS260826000213\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:54:30', '2026-08-26 09:54:30', '2026-08-26 09:54:30');
INSERT INTO `t_wms_callback_retry` VALUES (101, 'INS260826000213', 'CANCELLED', '{\"taskNo\":\"INS260826000213\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:54:39', '2026-08-26 09:54:39', '2026-08-26 09:54:38');
INSERT INTO `t_wms_callback_retry` VALUES (102, 'INS260826000214', 'CREATED', '{\"taskNo\":\"INS260826000214\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:55:10', '2026-08-26 09:55:10', '2026-08-26 09:55:10');
INSERT INTO `t_wms_callback_retry` VALUES (103, 'INS260826000214', 'EXECUTING', '{\"taskNo\":\"INS260826000214\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:55:10', '2026-08-26 09:55:10', '2026-08-26 09:55:10');
INSERT INTO `t_wms_callback_retry` VALUES (104, 'INS260826000214', 'CANCELLED', '{\"taskNo\":\"INS260826000214\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:56:26', '2026-08-26 09:56:26', '2026-08-26 09:56:26');
INSERT INTO `t_wms_callback_retry` VALUES (105, 'INS260826000215', 'CREATED', '{\"taskNo\":\"INS260826000215\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:57:00', '2026-08-26 09:57:00', '2026-08-26 09:57:00');
INSERT INTO `t_wms_callback_retry` VALUES (106, 'INS260826000215', 'EXECUTING', '{\"taskNo\":\"INS260826000215\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:57:00', '2026-08-26 09:57:00', '2026-08-26 09:57:00');
INSERT INTO `t_wms_callback_retry` VALUES (107, 'INS260826000215', 'CANCELLED', '{\"taskNo\":\"INS260826000215\",\"status\":\"CANCELLED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:57:41', '2026-08-26 09:57:41', '2026-08-26 09:57:40');
INSERT INTO `t_wms_callback_retry` VALUES (108, 'INS260826000216', 'CREATED', '{\"taskNo\":\"INS260826000216\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:58:00', '2026-08-26 09:58:00', '2026-08-26 09:58:00');
INSERT INTO `t_wms_callback_retry` VALUES (109, 'INS260826000216', 'EXECUTING', '{\"taskNo\":\"INS260826000216\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:58:00', '2026-08-26 09:58:00', '2026-08-26 09:58:00');
INSERT INTO `t_wms_callback_retry` VALUES (111, 'INS260826000216', 'DONE', '{\"taskNo\":\"INS260826000216\",\"status\":\"DONE\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 09:58:16', '2026-08-26 09:58:16', '2026-08-26 09:58:16');
INSERT INTO `t_wms_callback_retry` VALUES (112, 'INS260826000217', 'CREATED', '{\"taskNo\":\"INS260826000217\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:14:34', '2026-08-26 10:14:34', '2026-08-26 10:14:34');
INSERT INTO `t_wms_callback_retry` VALUES (113, 'INS260826000217', 'EXECUTING', '{\"taskNo\":\"INS260826000217\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:14:34', '2026-08-26 10:14:34', '2026-08-26 10:14:34');
INSERT INTO `t_wms_callback_retry` VALUES (114, 'INS260826000217', 'DONE', '{\"taskNo\":\"INS260826000217\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:15:04', '2026-08-26 10:15:04', '2026-08-26 10:15:04');
INSERT INTO `t_wms_callback_retry` VALUES (115, 'INS260826000218', 'CREATED', '{\"taskNo\":\"INS260826000218\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:25:50', '2026-08-26 10:25:50', '2026-08-26 10:25:50');
INSERT INTO `t_wms_callback_retry` VALUES (116, 'INS260826000218', 'EXECUTING', '{\"taskNo\":\"INS260826000218\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:25:50', '2026-08-26 10:25:50', '2026-08-26 10:25:50');
INSERT INTO `t_wms_callback_retry` VALUES (117, 'INS260826000218', 'DONE', '{\"taskNo\":\"INS260826000218\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:25:55', '2026-08-26 10:25:55', '2026-08-26 10:25:54');
INSERT INTO `t_wms_callback_retry` VALUES (118, 'INS260826000219', 'CREATED', '{\"taskNo\":\"INS260826000219\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:32:10', '2026-08-26 10:32:10', '2026-08-26 10:32:10');
INSERT INTO `t_wms_callback_retry` VALUES (119, 'INS260826000219', 'EXECUTING', '{\"taskNo\":\"INS260826000219\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:32:10', '2026-08-26 10:32:10', '2026-08-26 10:32:10');
INSERT INTO `t_wms_callback_retry` VALUES (120, 'INS260826000219', 'DONE', '{\"taskNo\":\"INS260826000219\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:32:19', '2026-08-26 10:32:19', '2026-08-26 10:32:19');
INSERT INTO `t_wms_callback_retry` VALUES (121, 'INS260826000220', 'CREATED', '{\"taskNo\":\"INS260826000220\",\"status\":\"CREATED\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:44:10', '2026-08-26 10:44:10', '2026-08-26 10:44:10');
INSERT INTO `t_wms_callback_retry` VALUES (122, 'INS260826000220', 'EXECUTING', '{\"taskNo\":\"INS260826000220\",\"status\":\"EXECUTING\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:44:10', '2026-08-26 10:44:10', '2026-08-26 10:44:10');
INSERT INTO `t_wms_callback_retry` VALUES (125, 'INS260826000220', 'DONE', '{\"taskNo\":\"INS260826000220\",\"status\":\"DONE\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:44:22', '2026-08-26 10:44:22', '2026-08-26 10:44:21');
INSERT INTO `t_wms_callback_retry` VALUES (126, 'INS260826000221', 'CREATED', '{\"taskNo\":\"INS260826000221\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:48:10', '2026-08-26 10:48:10', '2026-08-26 10:48:10');
INSERT INTO `t_wms_callback_retry` VALUES (127, 'INS260826000221', 'EXECUTING', '{\"taskNo\":\"INS260826000221\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:48:10', '2026-08-26 10:48:10', '2026-08-26 10:48:10');
INSERT INTO `t_wms_callback_retry` VALUES (129, 'INS260826000221', 'DONE', '{\"taskNo\":\"INS260826000221\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:48:15', '2026-08-26 10:48:15', '2026-08-26 10:48:15');
INSERT INTO `t_wms_callback_retry` VALUES (130, 'INS260826000223', 'CREATED', '{\"taskNo\":\"INS260826000223\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:57:21', '2026-08-26 10:57:21', '2026-08-26 10:57:20');
INSERT INTO `t_wms_callback_retry` VALUES (131, 'INS260826000223', 'EXECUTING', '{\"taskNo\":\"INS260826000223\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:57:21', '2026-08-26 10:57:21', '2026-08-26 10:57:20');
INSERT INTO `t_wms_callback_retry` VALUES (133, 'INS260826000223', 'DONE', '{\"taskNo\":\"INS260826000223\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:57:26', '2026-08-26 10:57:26', '2026-08-26 10:57:25');
INSERT INTO `t_wms_callback_retry` VALUES (134, 'INS260826000224', 'CREATED', '{\"taskNo\":\"INS260826000224\",\"status\":\"CREATED\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:58:32', '2026-08-26 10:58:32', '2026-08-26 10:58:32');
INSERT INTO `t_wms_callback_retry` VALUES (135, 'INS260826000224', 'EXECUTING', '{\"taskNo\":\"INS260826000224\",\"status\":\"EXECUTING\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:58:32', '2026-08-26 10:58:32', '2026-08-26 10:58:32');
INSERT INTO `t_wms_callback_retry` VALUES (138, 'INS260826000224', 'DONE', '{\"taskNo\":\"INS260826000224\",\"status\":\"DONE\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 10:58:40', '2026-08-26 10:58:40', '2026-08-26 10:58:39');
INSERT INTO `t_wms_callback_retry` VALUES (157, 'INS260826000251', 'CREATED', '{\"taskNo\":\"INS260826000251\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:40', '2026-08-26 11:14:40', '2026-08-26 11:14:40');
INSERT INTO `t_wms_callback_retry` VALUES (158, 'INS260826000251', 'EXECUTING', '{\"taskNo\":\"INS260826000251\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:40', '2026-08-26 11:14:40', '2026-08-26 11:14:40');
INSERT INTO `t_wms_callback_retry` VALUES (160, 'INS260826000251', 'DONE', '{\"taskNo\":\"INS260826000251\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:45', '2026-08-26 11:14:45', '2026-08-26 11:14:45');
INSERT INTO `t_wms_callback_retry` VALUES (161, 'INS260826000252', 'CREATED', '{\"taskNo\":\"INS260826000252\",\"status\":\"CREATED\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:46', '2026-08-26 11:14:46', '2026-08-26 11:14:46');
INSERT INTO `t_wms_callback_retry` VALUES (162, 'INS260826000252', 'EXECUTING', '{\"taskNo\":\"INS260826000252\",\"status\":\"EXECUTING\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:46', '2026-08-26 11:14:46', '2026-08-26 11:14:46');
INSERT INTO `t_wms_callback_retry` VALUES (165, 'INS260826000252', 'DONE', '{\"taskNo\":\"INS260826000252\",\"status\":\"DONE\",\"taskType\":\"入库(含腾位)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:14:54', '2026-08-26 11:14:54', '2026-08-26 11:14:53');
INSERT INTO `t_wms_callback_retry` VALUES (166, 'INS260826000253', 'CREATED', '{\"taskNo\":\"INS260826000253\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:05', '2026-08-26 11:19:05', '2026-08-26 11:19:05');
INSERT INTO `t_wms_callback_retry` VALUES (167, 'INS260826000253', 'EXECUTING', '{\"taskNo\":\"INS260826000253\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:06', '2026-08-26 11:19:06', '2026-08-26 11:19:05');
INSERT INTO `t_wms_callback_retry` VALUES (169, 'INS260826000253', 'DONE', '{\"taskNo\":\"INS260826000253\",\"status\":\"DONE\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:11', '2026-08-26 11:19:11', '2026-08-26 11:19:10');
INSERT INTO `t_wms_callback_retry` VALUES (170, 'INS260826000254', 'CREATED', '{\"taskNo\":\"INS260826000254\",\"status\":\"CREATED\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:33', '2026-08-26 11:19:33', '2026-08-26 11:19:32');
INSERT INTO `t_wms_callback_retry` VALUES (171, 'INS260826000254', 'EXECUTING', '{\"taskNo\":\"INS260826000254\",\"status\":\"EXECUTING\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:33', '2026-08-26 11:19:33', '2026-08-26 11:19:32');
INSERT INTO `t_wms_callback_retry` VALUES (174, 'INS260826000254', 'DONE', '{\"taskNo\":\"INS260826000254\",\"status\":\"DONE\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:19:40', '2026-08-26 11:19:40', '2026-08-26 11:19:39');
INSERT INTO `t_wms_callback_retry` VALUES (175, 'INS260826000255', 'CREATED', '{\"taskNo\":\"INS260826000255\",\"status\":\"CREATED\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:20:33', '2026-08-26 11:20:33', '2026-08-26 11:20:33');
INSERT INTO `t_wms_callback_retry` VALUES (176, 'INS260826000255', 'EXECUTING', '{\"taskNo\":\"INS260826000255\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:20:33', '2026-08-26 11:20:33', '2026-08-26 11:20:33');
INSERT INTO `t_wms_callback_retry` VALUES (178, 'INS260826000255', 'DONE', '{\"taskNo\":\"INS260826000255\",\"status\":\"DONE\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:20:38', '2026-08-26 11:20:38', '2026-08-26 11:20:38');
INSERT INTO `t_wms_callback_retry` VALUES (179, 'INS260826000256', 'CREATED', '{\"taskNo\":\"INS260826000256\",\"status\":\"CREATED\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:25:53', '2026-08-26 11:25:53', '2026-08-26 11:25:53');
INSERT INTO `t_wms_callback_retry` VALUES (180, 'INS260826000256', 'EXECUTING', '{\"taskNo\":\"INS260826000256\",\"status\":\"EXECUTING\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:25:53', '2026-08-26 11:25:53', '2026-08-26 11:25:53');
INSERT INTO `t_wms_callback_retry` VALUES (183, 'INS260826000256', 'DONE', '{\"taskNo\":\"INS260826000256\",\"status\":\"DONE\",\"taskType\":\"出库(含补空架)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:26:00', '2026-08-26 11:26:00', '2026-08-26 11:26:00');
INSERT INTO `t_wms_callback_retry` VALUES (184, 'INS260826000257', 'CREATED', '{\"taskNo\":\"INS260826000257\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:32:24', '2026-08-26 11:32:24', '2026-08-26 11:32:24');
INSERT INTO `t_wms_callback_retry` VALUES (185, 'INS260826000257', 'EXECUTING', '{\"taskNo\":\"INS260826000257\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:32:24', '2026-08-26 11:32:24', '2026-08-26 11:32:24');
INSERT INTO `t_wms_callback_retry` VALUES (187, 'INS260826000257', 'DONE', '{\"taskNo\":\"INS260826000257\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 11:32:29', '2026-08-26 11:32:29', '2026-08-26 11:32:29');
INSERT INTO `t_wms_callback_retry` VALUES (188, 'INS260826000258', 'CREATED', '{\"taskNo\":\"INS260826000258\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:21:33', '2026-08-26 12:21:33', '2026-08-26 12:21:33');
INSERT INTO `t_wms_callback_retry` VALUES (189, 'INS260826000258', 'EXECUTING', '{\"taskNo\":\"INS260826000258\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:21:33', '2026-08-26 12:21:33', '2026-08-26 12:21:33');
INSERT INTO `t_wms_callback_retry` VALUES (191, 'INS260826000258', 'DONE', '{\"taskNo\":\"INS260826000258\",\"status\":\"DONE\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:21:39', '2026-08-26 12:21:39', '2026-08-26 12:21:38');
INSERT INTO `t_wms_callback_retry` VALUES (192, 'INS260826000259', 'CREATED', '{\"taskNo\":\"INS260826000259\",\"status\":\"CREATED\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:22:29', '2026-08-26 12:22:29', '2026-08-26 12:22:29');
INSERT INTO `t_wms_callback_retry` VALUES (193, 'INS260826000259', 'EXECUTING', '{\"taskNo\":\"INS260826000259\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:22:29', '2026-08-26 12:22:29', '2026-08-26 12:22:29');
INSERT INTO `t_wms_callback_retry` VALUES (195, 'INS260826000259', 'DONE', '{\"taskNo\":\"INS260826000259\",\"status\":\"DONE\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:22:34', '2026-08-26 12:22:34', '2026-08-26 12:22:34');
INSERT INTO `t_wms_callback_retry` VALUES (196, 'INS260826000260', 'CREATED', '{\"taskNo\":\"INS260826000260\",\"status\":\"CREATED\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:24:23', '2026-08-26 12:24:23', '2026-08-26 12:24:22');
INSERT INTO `t_wms_callback_retry` VALUES (197, 'INS260826000260', 'EXECUTING', '{\"taskNo\":\"INS260826000260\",\"status\":\"EXECUTING\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:24:23', '2026-08-26 12:24:23', '2026-08-26 12:24:22');
INSERT INTO `t_wms_callback_retry` VALUES (199, 'INS260826000260', 'DONE', '{\"taskNo\":\"INS260826000260\",\"status\":\"DONE\",\"taskType\":\"出库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:24:28', '2026-08-26 12:24:28', '2026-08-26 12:24:27');
INSERT INTO `t_wms_callback_retry` VALUES (200, 'INS260826000261', 'CREATED', '{\"taskNo\":\"INS260826000261\",\"status\":\"CREATED\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:27:00', '2026-08-26 12:27:00', '2026-08-26 12:27:00');
INSERT INTO `t_wms_callback_retry` VALUES (201, 'INS260826000261', 'EXECUTING', '{\"taskNo\":\"INS260826000261\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:27:00', '2026-08-26 12:27:00', '2026-08-26 12:27:00');
INSERT INTO `t_wms_callback_retry` VALUES (203, 'INS260826000261', 'DONE', '{\"taskNo\":\"INS260826000261\",\"status\":\"DONE\",\"taskType\":\"余料回库\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:27:05', '2026-08-26 12:27:05', '2026-08-26 12:27:05');
INSERT INTO `t_wms_callback_retry` VALUES (204, 'INS260826000262', 'CREATED', '{\"taskNo\":\"INS260826000262\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:35:40', '2026-08-26 12:35:40', '2026-08-26 12:35:40');
INSERT INTO `t_wms_callback_retry` VALUES (205, 'INS260826000262', 'EXECUTING', '{\"taskNo\":\"INS260826000262\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:35:40', '2026-08-26 12:35:40', '2026-08-26 12:35:40');
INSERT INTO `t_wms_callback_retry` VALUES (206, 'INS260826000262', 'DONE', '{\"taskNo\":\"INS260826000262\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-26 12:35:43', '2026-08-26 12:35:43', '2026-08-26 12:35:42');
INSERT INTO `t_wms_callback_retry` VALUES (207, 'INS260831000263', 'CREATED', '{\"taskNo\":\"INS260831000263\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:20:00', '2026-08-31 09:20:00', '2026-08-31 09:20:00');
INSERT INTO `t_wms_callback_retry` VALUES (208, 'INS260831000263', 'EXECUTING', '{\"taskNo\":\"INS260831000263\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:20:00', '2026-08-31 09:20:00', '2026-08-31 09:20:00');
INSERT INTO `t_wms_callback_retry` VALUES (209, 'INS260831000263', 'DONE', '{\"taskNo\":\"INS260831000263\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:20:03', '2026-08-31 09:20:03', '2026-08-31 09:20:02');
INSERT INTO `t_wms_callback_retry` VALUES (210, 'INS260831000264', 'CREATED', '{\"taskNo\":\"INS260831000264\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:28:30', '2026-08-31 09:28:30', '2026-08-31 09:28:30');
INSERT INTO `t_wms_callback_retry` VALUES (211, 'INS260831000264', 'EXECUTING', '{\"taskNo\":\"INS260831000264\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:28:30', '2026-08-31 09:28:30', '2026-08-31 09:28:30');
INSERT INTO `t_wms_callback_retry` VALUES (212, 'INS260831000264', 'DONE', '{\"taskNo\":\"INS260831000264\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:28:32', '2026-08-31 09:28:32', '2026-08-31 09:28:32');
INSERT INTO `t_wms_callback_retry` VALUES (213, 'INS260831000265', 'CREATED', '{\"taskNo\":\"INS260831000265\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:55:20', '2026-08-31 09:55:20', '2026-08-31 09:55:20');
INSERT INTO `t_wms_callback_retry` VALUES (214, 'INS260831000265', 'EXECUTING', '{\"taskNo\":\"INS260831000265\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:55:20', '2026-08-31 09:55:20', '2026-08-31 09:55:20');
INSERT INTO `t_wms_callback_retry` VALUES (215, 'INS260831000265', 'DONE', '{\"taskNo\":\"INS260831000265\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:55:22', '2026-08-31 09:55:22', '2026-08-31 09:55:22');
INSERT INTO `t_wms_callback_retry` VALUES (216, 'INS260831000266', 'CREATED', '{\"taskNo\":\"INS260831000266\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:56:50', '2026-08-31 09:56:50', '2026-08-31 09:56:50');
INSERT INTO `t_wms_callback_retry` VALUES (217, 'INS260831000266', 'EXECUTING', '{\"taskNo\":\"INS260831000266\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:56:50', '2026-08-31 09:56:50', '2026-08-31 09:56:50');
INSERT INTO `t_wms_callback_retry` VALUES (218, 'INS260831000266', 'DONE', '{\"taskNo\":\"INS260831000266\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:56:52', '2026-08-31 09:56:52', '2026-08-31 09:56:52');
INSERT INTO `t_wms_callback_retry` VALUES (219, 'INS260831000267', 'CREATED', '{\"taskNo\":\"INS260831000267\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:20', '2026-08-31 09:58:20', '2026-08-31 09:58:20');
INSERT INTO `t_wms_callback_retry` VALUES (220, 'INS260831000267', 'EXECUTING', '{\"taskNo\":\"INS260831000267\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:20', '2026-08-31 09:58:20', '2026-08-31 09:58:20');
INSERT INTO `t_wms_callback_retry` VALUES (221, 'INS260831000267', 'DONE', '{\"taskNo\":\"INS260831000267\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:22', '2026-08-31 09:58:22', '2026-08-31 09:58:22');
INSERT INTO `t_wms_callback_retry` VALUES (222, 'INS260831000268', 'CREATED', '{\"taskNo\":\"INS260831000268\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:50', '2026-08-31 09:58:50', '2026-08-31 09:58:50');
INSERT INTO `t_wms_callback_retry` VALUES (223, 'INS260831000268', 'EXECUTING', '{\"taskNo\":\"INS260831000268\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:50', '2026-08-31 09:58:50', '2026-08-31 09:58:50');
INSERT INTO `t_wms_callback_retry` VALUES (224, 'INS260831000268', 'DONE', '{\"taskNo\":\"INS260831000268\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 09:58:52', '2026-08-31 09:58:52', '2026-08-31 09:58:52');
INSERT INTO `t_wms_callback_retry` VALUES (225, 'INS260831000269', 'CREATED', '{\"taskNo\":\"INS260831000269\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:08:00', '2026-08-31 10:08:00', '2026-08-31 10:08:00');
INSERT INTO `t_wms_callback_retry` VALUES (226, 'INS260831000269', 'EXECUTING', '{\"taskNo\":\"INS260831000269\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:08:00', '2026-08-31 10:08:00', '2026-08-31 10:08:00');
INSERT INTO `t_wms_callback_retry` VALUES (227, 'INS260831000269', 'DONE', '{\"taskNo\":\"INS260831000269\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:08:02', '2026-08-31 10:08:02', '2026-08-31 10:08:02');
INSERT INTO `t_wms_callback_retry` VALUES (228, 'INS260831000270', 'CREATED', '{\"taskNo\":\"INS260831000270\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:15:10', '2026-08-31 10:15:10', '2026-08-31 10:15:10');
INSERT INTO `t_wms_callback_retry` VALUES (229, 'INS260831000270', 'EXECUTING', '{\"taskNo\":\"INS260831000270\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:15:10', '2026-08-31 10:15:10', '2026-08-31 10:15:10');
INSERT INTO `t_wms_callback_retry` VALUES (230, 'INS260831000270', 'CANCELLED', '{\"taskNo\":\"INS260831000270\",\"status\":\"CANCELLED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:24:21', '2026-08-31 10:24:21', '2026-08-31 10:24:21');
INSERT INTO `t_wms_callback_retry` VALUES (231, 'INS260831000271', 'CREATED', '{\"taskNo\":\"INS260831000271\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:28:50', '2026-08-31 10:28:50', '2026-08-31 10:28:50');
INSERT INTO `t_wms_callback_retry` VALUES (232, 'INS260831000271', 'EXECUTING', '{\"taskNo\":\"INS260831000271\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:28:50', '2026-08-31 10:28:50', '2026-08-31 10:28:50');
INSERT INTO `t_wms_callback_retry` VALUES (233, 'INS260831000271', 'DONE', '{\"taskNo\":\"INS260831000271\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:29:29', '2026-08-31 10:29:29', '2026-08-31 10:29:28');
INSERT INTO `t_wms_callback_retry` VALUES (234, 'INS260831000272', 'CREATED', '{\"taskNo\":\"INS260831000272\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:20', '2026-08-31 10:30:20', '2026-08-31 10:30:20');
INSERT INTO `t_wms_callback_retry` VALUES (235, 'INS260831000272', 'EXECUTING', '{\"taskNo\":\"INS260831000272\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:20', '2026-08-31 10:30:20', '2026-08-31 10:30:20');
INSERT INTO `t_wms_callback_retry` VALUES (236, 'INS260831000272', 'CANCELLED', '{\"taskNo\":\"INS260831000272\",\"status\":\"CANCELLED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:29', '2026-08-31 10:30:29', '2026-08-31 10:30:28');
INSERT INTO `t_wms_callback_retry` VALUES (237, 'INS260831000273', 'CREATED', '{\"taskNo\":\"INS260831000273\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:40', '2026-08-31 10:30:40', '2026-08-31 10:30:40');
INSERT INTO `t_wms_callback_retry` VALUES (238, 'INS260831000273', 'EXECUTING', '{\"taskNo\":\"INS260831000273\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:40', '2026-08-31 10:30:40', '2026-08-31 10:30:40');
INSERT INTO `t_wms_callback_retry` VALUES (239, 'INS260831000273', 'DONE', '{\"taskNo\":\"INS260831000273\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:30:45', '2026-08-31 10:30:45', '2026-08-31 10:30:44');
INSERT INTO `t_wms_callback_retry` VALUES (240, 'INS260831000274', 'CREATED', '{\"taskNo\":\"INS260831000274\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:37:10', '2026-08-31 10:37:10', '2026-08-31 10:37:10');
INSERT INTO `t_wms_callback_retry` VALUES (241, 'INS260831000274', 'EXECUTING', '{\"taskNo\":\"INS260831000274\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:37:10', '2026-08-31 10:37:10', '2026-08-31 10:37:10');
INSERT INTO `t_wms_callback_retry` VALUES (242, 'INS260831000274', 'DONE', '{\"taskNo\":\"INS260831000274\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:37:26', '2026-08-31 10:37:26', '2026-08-31 10:37:25');
INSERT INTO `t_wms_callback_retry` VALUES (243, 'INS260831000275', 'CREATED', '{\"taskNo\":\"INS260831000275\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:41:30', '2026-08-31 10:41:30', '2026-08-31 10:41:30');
INSERT INTO `t_wms_callback_retry` VALUES (244, 'INS260831000275', 'EXECUTING', '{\"taskNo\":\"INS260831000275\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:41:30', '2026-08-31 10:41:30', '2026-08-31 10:41:30');
INSERT INTO `t_wms_callback_retry` VALUES (245, 'INS260831000275', 'DONE', '{\"taskNo\":\"INS260831000275\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 10:41:35', '2026-08-31 10:41:35', '2026-08-31 10:41:35');
INSERT INTO `t_wms_callback_retry` VALUES (246, 'INS260831000276', 'CREATED', '{\"taskNo\":\"INS260831000276\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:02:00', '2026-08-31 11:02:00', '2026-08-31 11:02:00');
INSERT INTO `t_wms_callback_retry` VALUES (247, 'INS260831000276', 'EXECUTING', '{\"taskNo\":\"INS260831000276\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:02:00', '2026-08-31 11:02:00', '2026-08-31 11:02:00');
INSERT INTO `t_wms_callback_retry` VALUES (248, 'INS260831000276', 'DONE', '{\"taskNo\":\"INS260831000276\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:03:10', '2026-08-31 11:03:10', '2026-08-31 11:03:09');
INSERT INTO `t_wms_callback_retry` VALUES (249, 'INS260831000277', 'CREATED', '{\"taskNo\":\"INS260831000277\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:06:10', '2026-08-31 11:06:10', '2026-08-31 11:06:10');
INSERT INTO `t_wms_callback_retry` VALUES (250, 'INS260831000277', 'EXECUTING', '{\"taskNo\":\"INS260831000277\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:06:10', '2026-08-31 11:06:10', '2026-08-31 11:06:10');
INSERT INTO `t_wms_callback_retry` VALUES (251, 'INS260831000277', 'DONE', '{\"taskNo\":\"INS260831000277\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:08:30', '2026-08-31 11:08:30', '2026-08-31 11:08:30');
INSERT INTO `t_wms_callback_retry` VALUES (252, 'INS260831000278', 'CREATED', '{\"taskNo\":\"INS260831000278\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:10:10', '2026-08-31 11:10:10', '2026-08-31 11:10:10');
INSERT INTO `t_wms_callback_retry` VALUES (253, 'INS260831000278', 'EXECUTING', '{\"taskNo\":\"INS260831000278\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:10:10', '2026-08-31 11:10:10', '2026-08-31 11:10:10');
INSERT INTO `t_wms_callback_retry` VALUES (254, 'INS260831000278', 'DONE', '{\"taskNo\":\"INS260831000278\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 11:10:29', '2026-08-31 11:10:29', '2026-08-31 11:10:29');
INSERT INTO `t_wms_callback_retry` VALUES (255, 'INS260831000279', 'CREATED', '{\"taskNo\":\"INS260831000279\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:20:30', '2026-08-31 13:20:30', '2026-08-31 13:20:30');
INSERT INTO `t_wms_callback_retry` VALUES (256, 'INS260831000279', 'EXECUTING', '{\"taskNo\":\"INS260831000279\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:20:30', '2026-08-31 13:20:30', '2026-08-31 13:20:30');
INSERT INTO `t_wms_callback_retry` VALUES (257, 'INS260831000279', 'DONE', '{\"taskNo\":\"INS260831000279\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:20:32', '2026-08-31 13:20:32', '2026-08-31 13:20:32');
INSERT INTO `t_wms_callback_retry` VALUES (258, 'INS260831000280', 'CREATED', '{\"taskNo\":\"INS260831000280\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:21:30', '2026-08-31 13:21:30', '2026-08-31 13:21:30');
INSERT INTO `t_wms_callback_retry` VALUES (259, 'INS260831000280', 'EXECUTING', '{\"taskNo\":\"INS260831000280\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:21:30', '2026-08-31 13:21:30', '2026-08-31 13:21:30');
INSERT INTO `t_wms_callback_retry` VALUES (260, 'INS260831000280', 'DONE', '{\"taskNo\":\"INS260831000280\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:21:33', '2026-08-31 13:21:33', '2026-08-31 13:21:32');
INSERT INTO `t_wms_callback_retry` VALUES (261, 'INS260831000281', 'CREATED', '{\"taskNo\":\"INS260831000281\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-20-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:30', '2026-08-31 13:22:30', '2026-08-31 13:22:30');
INSERT INTO `t_wms_callback_retry` VALUES (262, 'INS260831000281', 'EXECUTING', '{\"taskNo\":\"INS260831000281\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-20-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:30', '2026-08-31 13:22:30', '2026-08-31 13:22:30');
INSERT INTO `t_wms_callback_retry` VALUES (263, 'INS260831000281', 'DONE', '{\"taskNo\":\"INS260831000281\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-20-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:33', '2026-08-31 13:22:33', '2026-08-31 13:22:32');
INSERT INTO `t_wms_callback_retry` VALUES (264, 'INS260831000282', 'CREATED', '{\"taskNo\":\"INS260831000282\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-20-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:50', '2026-08-31 13:22:50', '2026-08-31 13:22:50');
INSERT INTO `t_wms_callback_retry` VALUES (265, 'INS260831000282', 'EXECUTING', '{\"taskNo\":\"INS260831000282\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-20-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:50', '2026-08-31 13:22:50', '2026-08-31 13:22:50');
INSERT INTO `t_wms_callback_retry` VALUES (266, 'INS260831000282', 'DONE', '{\"taskNo\":\"INS260831000282\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-20-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:22:53', '2026-08-31 13:22:53', '2026-08-31 13:22:52');
INSERT INTO `t_wms_callback_retry` VALUES (267, 'INS260831000283', 'CREATED', '{\"taskNo\":\"INS260831000283\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:23:50', '2026-08-31 13:23:50', '2026-08-31 13:23:50');
INSERT INTO `t_wms_callback_retry` VALUES (268, 'INS260831000283', 'EXECUTING', '{\"taskNo\":\"INS260831000283\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:23:50', '2026-08-31 13:23:50', '2026-08-31 13:23:50');
INSERT INTO `t_wms_callback_retry` VALUES (269, 'INS260831000283', 'DONE', '{\"taskNo\":\"INS260831000283\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:23:52', '2026-08-31 13:23:52', '2026-08-31 13:23:52');
INSERT INTO `t_wms_callback_retry` VALUES (270, 'INS260831000284', 'CREATED', '{\"taskNo\":\"INS260831000284\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:10', '2026-08-31 13:24:10', '2026-08-31 13:24:10');
INSERT INTO `t_wms_callback_retry` VALUES (271, 'INS260831000284', 'EXECUTING', '{\"taskNo\":\"INS260831000284\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:10', '2026-08-31 13:24:10', '2026-08-31 13:24:10');
INSERT INTO `t_wms_callback_retry` VALUES (272, 'INS260831000284', 'DONE', '{\"taskNo\":\"INS260831000284\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-19-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:12', '2026-08-31 13:24:12', '2026-08-31 13:24:12');
INSERT INTO `t_wms_callback_retry` VALUES (273, 'INS260831000285', 'CREATED', '{\"taskNo\":\"INS260831000285\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:40', '2026-08-31 13:24:40', '2026-08-31 13:24:40');
INSERT INTO `t_wms_callback_retry` VALUES (274, 'INS260831000285', 'EXECUTING', '{\"taskNo\":\"INS260831000285\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:40', '2026-08-31 13:24:40', '2026-08-31 13:24:40');
INSERT INTO `t_wms_callback_retry` VALUES (275, 'INS260831000285', 'DONE', '{\"taskNo\":\"INS260831000285\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:24:42', '2026-08-31 13:24:42', '2026-08-31 13:24:42');
INSERT INTO `t_wms_callback_retry` VALUES (276, 'INS260831000286', 'CREATED', '{\"taskNo\":\"INS260831000286\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:40:30', '2026-08-31 13:40:30', '2026-08-31 13:40:30');
INSERT INTO `t_wms_callback_retry` VALUES (277, 'INS260831000286', 'EXECUTING', '{\"taskNo\":\"INS260831000286\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:40:30', '2026-08-31 13:40:30', '2026-08-31 13:40:30');
INSERT INTO `t_wms_callback_retry` VALUES (278, 'INS260831000286', 'DONE', '{\"taskNo\":\"INS260831000286\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 13:40:32', '2026-08-31 13:40:32', '2026-08-31 13:40:32');
INSERT INTO `t_wms_callback_retry` VALUES (279, 'INS260831000288', 'CREATED', '{\"taskNo\":\"INS260831000288\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 14:58:30', '2026-08-31 14:58:30', '2026-08-31 14:58:30');
INSERT INTO `t_wms_callback_retry` VALUES (280, 'INS260831000288', 'EXECUTING', '{\"taskNo\":\"INS260831000288\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 14:58:30', '2026-08-31 14:58:30', '2026-08-31 14:58:30');
INSERT INTO `t_wms_callback_retry` VALUES (281, 'INS260831000288', 'DONE', '{\"taskNo\":\"INS260831000288\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 14:58:33', '2026-08-31 14:58:33', '2026-08-31 14:58:32');
INSERT INTO `t_wms_callback_retry` VALUES (282, 'INS260831000289', 'CREATED', '{\"taskNo\":\"INS260831000289\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:49:50', '2026-08-31 16:49:50', '2026-08-31 16:49:50');
INSERT INTO `t_wms_callback_retry` VALUES (283, 'INS260831000289', 'EXECUTING', '{\"taskNo\":\"INS260831000289\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:49:50', '2026-08-31 16:49:50', '2026-08-31 16:49:50');
INSERT INTO `t_wms_callback_retry` VALUES (284, 'INS260831000289', 'DONE', '{\"taskNo\":\"INS260831000289\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:49:52', '2026-08-31 16:49:52', '2026-08-31 16:49:52');
INSERT INTO `t_wms_callback_retry` VALUES (285, 'INS260831000290', 'CREATED', '{\"taskNo\":\"INS260831000290\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:58:50', '2026-08-31 16:58:50', '2026-08-31 16:58:50');
INSERT INTO `t_wms_callback_retry` VALUES (286, 'INS260831000290', 'EXECUTING', '{\"taskNo\":\"INS260831000290\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:58:50', '2026-08-31 16:58:50', '2026-08-31 16:58:50');
INSERT INTO `t_wms_callback_retry` VALUES (287, 'INS260831000290', 'DONE', '{\"taskNo\":\"INS260831000290\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 16:58:53', '2026-08-31 16:58:53', '2026-08-31 16:58:52');
INSERT INTO `t_wms_callback_retry` VALUES (288, 'INS260831000291', 'CREATED', '{\"taskNo\":\"INS260831000291\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:00', '2026-08-31 17:00:00', '2026-08-31 17:00:00');
INSERT INTO `t_wms_callback_retry` VALUES (289, 'INS260831000291', 'EXECUTING', '{\"taskNo\":\"INS260831000291\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:00', '2026-08-31 17:00:00', '2026-08-31 17:00:00');
INSERT INTO `t_wms_callback_retry` VALUES (290, 'INS260831000291', 'DONE', '{\"taskNo\":\"INS260831000291\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-24-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:03', '2026-08-31 17:00:03', '2026-08-31 17:00:02');
INSERT INTO `t_wms_callback_retry` VALUES (291, 'INS260831000292', 'CREATED', '{\"taskNo\":\"INS260831000292\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:50', '2026-08-31 17:00:50', '2026-08-31 17:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (292, 'INS260831000292', 'EXECUTING', '{\"taskNo\":\"INS260831000292\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:50', '2026-08-31 17:00:50', '2026-08-31 17:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (293, 'INS260831000293', 'CREATED', '{\"taskNo\":\"INS260831000293\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:50', '2026-08-31 17:00:50', '2026-08-31 17:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (294, 'INS260831000293', 'EXECUTING', '{\"taskNo\":\"INS260831000293\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:50', '2026-08-31 17:00:50', '2026-08-31 17:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (295, 'INS260831000292', 'DONE', '{\"taskNo\":\"INS260831000292\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:52', '2026-08-31 17:00:52', '2026-08-31 17:00:52');
INSERT INTO `t_wms_callback_retry` VALUES (296, 'INS260831000293', 'DONE', '{\"taskNo\":\"INS260831000293\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B04-02-19-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:00:53', '2026-08-31 17:00:53', '2026-08-31 17:00:52');
INSERT INTO `t_wms_callback_retry` VALUES (297, 'INS260831000294', 'CREATED', '{\"taskNo\":\"INS260831000294\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:01:50', '2026-08-31 17:01:50', '2026-08-31 17:01:50');
INSERT INTO `t_wms_callback_retry` VALUES (298, 'INS260831000294', 'EXECUTING', '{\"taskNo\":\"INS260831000294\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:01:50', '2026-08-31 17:01:50', '2026-08-31 17:01:50');
INSERT INTO `t_wms_callback_retry` VALUES (299, 'INS260831000294', 'DONE', '{\"taskNo\":\"INS260831000294\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-08-31 17:01:52', '2026-08-31 17:01:52', '2026-08-31 17:01:52');
INSERT INTO `t_wms_callback_retry` VALUES (300, 'WMS000001', 'CREATED', '{\"taskNo\":\"WMS000001\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:12:56', '2026-09-01 08:10:23', '2026-09-01 08:12:56');
INSERT INTO `t_wms_callback_retry` VALUES (301, 'WMS000001', 'EXECUTING', '{\"taskNo\":\"WMS000001\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:12:56', '2026-09-01 08:10:23', '2026-09-01 08:12:56');
INSERT INTO `t_wms_callback_retry` VALUES (302, 'WMS000001', 'DONE', '{\"taskNo\":\"WMS000001\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:12:56', '2026-09-01 08:10:25', '2026-09-01 08:12:56');
INSERT INTO `t_wms_callback_retry` VALUES (303, 'WMS000002', 'CREATED', '{\"taskNo\":\"WMS000002\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:26', '2026-09-01 08:10:48', '2026-09-01 08:13:26');
INSERT INTO `t_wms_callback_retry` VALUES (304, 'WMS000002', 'EXECUTING', '{\"taskNo\":\"WMS000002\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:26', '2026-09-01 08:10:48', '2026-09-01 08:13:26');
INSERT INTO `t_wms_callback_retry` VALUES (305, 'WMS000002', 'DONE', '{\"taskNo\":\"WMS000002\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:26', '2026-09-01 08:10:51', '2026-09-01 08:13:26');
INSERT INTO `t_wms_callback_retry` VALUES (306, 'WMS000003', 'CREATED', '{\"taskNo\":\"WMS000003\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:56', '2026-09-01 08:11:17', '2026-09-01 08:13:56');
INSERT INTO `t_wms_callback_retry` VALUES (307, 'WMS000003', 'EXECUTING', '{\"taskNo\":\"WMS000003\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:56', '2026-09-01 08:11:17', '2026-09-01 08:13:56');
INSERT INTO `t_wms_callback_retry` VALUES (308, 'WMS000003', 'DONE', '{\"taskNo\":\"WMS000003\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:13:56', '2026-09-01 08:11:19', '2026-09-01 08:13:56');
INSERT INTO `t_wms_callback_retry` VALUES (309, 'WMS000004', 'CREATED', '{\"taskNo\":\"WMS000004\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-02-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:14:26', '2026-09-01 08:11:34', '2026-09-01 08:14:26');
INSERT INTO `t_wms_callback_retry` VALUES (310, 'WMS000004', 'EXECUTING', '{\"taskNo\":\"WMS000004\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-02-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:14:26', '2026-09-01 08:11:34', '2026-09-01 08:14:26');
INSERT INTO `t_wms_callback_retry` VALUES (311, 'WMS000004', 'DONE', '{\"taskNo\":\"WMS000004\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-02-01\"}', 3, 3, 'HTTP POST外部请求连接失败 IOException：Connect to localhost:18100 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: getsockopt', 'ABANDONED', '2026-09-01 08:14:26', '2026-09-01 08:11:36', '2026-09-01 08:14:26');
INSERT INTO `t_wms_callback_retry` VALUES (312, 'INS260901000295', 'CREATED', '{\"taskNo\":\"INS260901000295\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:55:30', '2026-09-01 08:55:30', '2026-09-01 08:55:30');
INSERT INTO `t_wms_callback_retry` VALUES (313, 'INS260901000295', 'EXECUTING', '{\"taskNo\":\"INS260901000295\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:55:30', '2026-09-01 08:55:30', '2026-09-01 08:55:30');
INSERT INTO `t_wms_callback_retry` VALUES (314, 'INS260901000295', 'DONE', '{\"taskNo\":\"INS260901000295\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-23-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:55:33', '2026-09-01 08:55:33', '2026-09-01 08:55:32');
INSERT INTO `t_wms_callback_retry` VALUES (315, 'INS260901000296', 'CREATED', '{\"taskNo\":\"INS260901000296\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:10', '2026-09-01 08:58:10', '2026-09-01 08:58:10');
INSERT INTO `t_wms_callback_retry` VALUES (316, 'INS260901000296', 'EXECUTING', '{\"taskNo\":\"INS260901000296\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:10', '2026-09-01 08:58:10', '2026-09-01 08:58:10');
INSERT INTO `t_wms_callback_retry` VALUES (317, 'INS260901000296', 'DONE', '{\"taskNo\":\"INS260901000296\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B01-01-01-02\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:13', '2026-09-01 08:58:13', '2026-09-01 08:58:12');
INSERT INTO `t_wms_callback_retry` VALUES (318, 'INS260901000297', 'CREATED', '{\"taskNo\":\"INS260901000297\",\"status\":\"CREATED\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:30', '2026-09-01 08:58:30', '2026-09-01 08:58:30');
INSERT INTO `t_wms_callback_retry` VALUES (319, 'INS260901000297', 'EXECUTING', '{\"taskNo\":\"INS260901000297\",\"status\":\"EXECUTING\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:30', '2026-09-01 08:58:30', '2026-09-01 08:58:30');
INSERT INTO `t_wms_callback_retry` VALUES (320, 'INS260901000297', 'DONE', '{\"taskNo\":\"INS260901000297\",\"status\":\"DONE\",\"taskType\":\"移库\",\"fromCode\":\"B01-01-01-02\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 08:58:33', '2026-09-01 08:58:33', '2026-09-01 08:58:32');
INSERT INTO `t_wms_callback_retry` VALUES (321, 'INS260901000298', 'CREATED', '{\"taskNo\":\"INS260901000298\",\"status\":\"CREATED\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:10', '2026-09-01 09:00:10', '2026-09-01 09:00:10');
INSERT INTO `t_wms_callback_retry` VALUES (322, 'INS260901000298', 'EXECUTING', '{\"taskNo\":\"INS260901000298\",\"status\":\"EXECUTING\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:10', '2026-09-01 09:00:10', '2026-09-01 09:00:10');
INSERT INTO `t_wms_callback_retry` VALUES (323, 'INS260901000298', 'DONE', '{\"taskNo\":\"INS260901000298\",\"status\":\"DONE\",\"taskType\":\"出库(直接搬运)\",\"fromCode\":\"B01-01-01-01\",\"toCode\":\"B04-02-18-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:13', '2026-09-01 09:00:13', '2026-09-01 09:00:12');
INSERT INTO `t_wms_callback_retry` VALUES (324, 'INS260901000299', 'CREATED', '{\"taskNo\":\"INS260901000299\",\"status\":\"CREATED\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:50', '2026-09-01 09:00:50', '2026-09-01 09:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (325, 'INS260901000299', 'EXECUTING', '{\"taskNo\":\"INS260901000299\",\"status\":\"EXECUTING\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:50', '2026-09-01 09:00:50', '2026-09-01 09:00:50');
INSERT INTO `t_wms_callback_retry` VALUES (326, 'INS260901000299', 'DONE', '{\"taskNo\":\"INS260901000299\",\"status\":\"DONE\",\"taskType\":\"余料回库(直接搬运)\",\"fromCode\":\"B04-02-18-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 09:00:53', '2026-09-01 09:00:53', '2026-09-01 09:00:52');
INSERT INTO `t_wms_callback_retry` VALUES (327, 'INS260901000301', 'CREATED', '{\"taskNo\":\"INS260901000301\",\"status\":\"CREATED\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-25-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 10:51:30', '2026-09-01 10:51:30', '2026-09-01 10:51:30');
INSERT INTO `t_wms_callback_retry` VALUES (328, 'INS260901000301', 'EXECUTING', '{\"taskNo\":\"INS260901000301\",\"status\":\"EXECUTING\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-25-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 10:51:30', '2026-09-01 10:51:30', '2026-09-01 10:51:30');
INSERT INTO `t_wms_callback_retry` VALUES (329, 'INS260901000301', 'DONE', '{\"taskNo\":\"INS260901000301\",\"status\":\"DONE\",\"taskType\":\"入库(直接搬运)\",\"fromCode\":\"B04-02-25-01\",\"toCode\":\"B01-01-01-01\"}', 0, 3, NULL, 'SUCCESS', '2026-09-01 10:51:32', '2026-09-01 10:51:32', '2026-09-01 10:51:32');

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
