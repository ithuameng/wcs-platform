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

 Date: 25/07/2026 13:15:00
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
INSERT INTO `sequence` VALUES ('seq_auto_num', 558, 1);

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
                                        PRIMARY KEY (`id`) USING BTREE,
                                        UNIQUE INDEX `uk_aisle`(`aisle_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '巷道指定接驳位配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_aisle_dock_config
-- ----------------------------
INSERT INTO `t_aisle_dock_config` VALUES (1, 'A01', 1, 'ST-01-02-25-1,ST-01-02-26-1,ST-01-01-26-1', 1, 'ST-01-01-25-1,ST-01-01-26-1,ST-01-02-25-1', '2026-07-20 11:41:23', '2026-07-20 11:41:23');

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
) ENGINE = InnoDB AUTO_INCREMENT = 89 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口调用日志（WMS + RCS）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_api_log
-- ----------------------------
INSERT INTO `t_api_log` VALUES (1, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-01-01-19-1\",\"taskNo\":\"WMS000001\",\"fromCode\":\"ST-02-02-20-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000001\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000001\"}', 1, NULL, 26, '2026-07-14 10:03:18');
INSERT INTO `t_api_log` VALUES (2, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"Z1784086359180\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 14, '2026-07-15 11:55:13');
INSERT INTO `t_api_log` VALUES (3, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-02-18-1\",\"taskNo\":\"WMS000002\",\"fromCode\":\"ST-02-02-21-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000002\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000002\"}', 1, NULL, 35, '2026-07-15 11:56:16');
INSERT INTO `t_api_log` VALUES (4, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 11:56:27');
INSERT INTO `t_api_log` VALUES (5, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":2}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 2, '2026-07-15 11:56:30');
INSERT INTO `t_api_log` VALUES (6, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 1, '2026-07-15 11:57:19');
INSERT INTO `t_api_log` VALUES (7, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 18, '2026-07-15 12:00:54');
INSERT INTO `t_api_log` VALUES (8, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000003\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 1, '2026-07-15 12:00:57');
INSERT INTO `t_api_log` VALUES (9, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 12:01:00');
INSERT INTO `t_api_log` VALUES (10, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 12:01:29');
INSERT INTO `t_api_log` VALUES (11, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000002\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 18043, '2026-07-15 12:01:55');
INSERT INTO `t_api_log` VALUES (12, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-02-18-1\",\"taskNo\":\"WMS000002\",\"fromCode\":\"ST-02-02-21-1\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: WMS000002\"}', 0, '任务号重复，已存在执行中/待执行的任务: WMS000002', 9, '2026-07-15 12:02:47');
INSERT INTO `t_api_log` VALUES (13, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-02-18-1\",\"taskNo\":\"WMS000002\",\"fromCode\":\"ST-02-02-21-1\"}', '{\"error\":\"任务号重复，已存在执行中/待执行的任务: WMS000002\"}', 0, '任务号重复，已存在执行中/待执行的任务: WMS000002', 3, '2026-07-15 12:02:51');
INSERT INTO `t_api_log` VALUES (14, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-02-18-1\",\"taskNo\":\"WMS000003\",\"fromCode\":\"ST-02-02-21-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000003\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000003\"}', 1, NULL, 49, '2026-07-15 12:02:56');
INSERT INTO `t_api_log` VALUES (15, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"WMS000003\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 83468, '2026-07-15 12:04:28');
INSERT INTO `t_api_log` VALUES (16, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-02-18-1\",\"taskNo\":\"WMS000004\",\"fromCode\":\"ST-02-02-21-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000004\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000004\"}', 1, NULL, 49, '2026-07-15 12:06:34');
INSERT INTO `t_api_log` VALUES (17, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_ff676ef9e3694c11\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 11, '2026-07-15 12:07:18');
INSERT INTO `t_api_log` VALUES (18, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_ff676ef9e3694c11\",\"status\":2}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 7, '2026-07-15 12:07:27');
INSERT INTO `t_api_log` VALUES (19, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_ff676ef9e3694c11\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 7, '2026-07-15 12:07:29');
INSERT INTO `t_api_log` VALUES (20, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_ff676ef9e3694c11\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 12, '2026-07-15 12:07:41');
INSERT INTO `t_api_log` VALUES (21, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_ff676ef9e3694c11\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 17, '2026-07-15 12:07:51');
INSERT INTO `t_api_log` VALUES (22, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-03-02-22-1\",\"taskNo\":\"WMS000005\",\"fromCode\":\"ST-02-02-18-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000005\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000005\"}', 1, NULL, 17, '2026-07-15 12:35:20');
INSERT INTO `t_api_log` VALUES (23, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_eac3365c75624885\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 7, '2026-07-15 12:36:09');
INSERT INTO `t_api_log` VALUES (24, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-02-01-11-1\",\"taskNo\":\"WMS000006\",\"fromCode\":\"ST-04-01-14-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000006\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000006\"}', 1, NULL, 51, '2026-07-15 12:42:47');
INSERT INTO `t_api_log` VALUES (25, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_eac3365c75624885\",\"status\":2}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 14, '2026-07-15 12:43:28');
INSERT INTO `t_api_log` VALUES (26, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_eac3365c75624885\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 6, '2026-07-15 12:43:33');
INSERT INTO `t_api_log` VALUES (27, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_eac3365c75624885\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 13, '2026-07-15 12:43:49');
INSERT INTO `t_api_log` VALUES (28, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_eac3365c75624885\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 19, '2026-07-15 12:43:55');
INSERT INTO `t_api_log` VALUES (29, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-05-01-14-1\",\"taskNo\":\"WMS000007\",\"fromCode\":\"ST-03-02-22-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000007\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000007\"}', 1, NULL, 21, '2026-07-15 12:44:30');
INSERT INTO `t_api_log` VALUES (30, '/api/wms/tasks/move', '接收移库任务', '{\"toCode\":\"ST-01-02-21-1\",\"taskNo\":\"WMS000008\",\"fromCode\":\"ST-02-01-11-1\"}', '{\"totalSteps\":1,\"message\":\"移库任务已下发: WMS000008\",\"taskType\":\"移库\",\"success\":true,\"taskNo\":\"WMS000008\"}', 1, NULL, 17, '2026-07-15 12:46:25');
INSERT INTO `t_api_log` VALUES (31, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"taskNo\":\"WMS000009\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"缺少必要字段: maxHeight\"}', 0, '缺少必要字段: maxHeight', 1, '2026-07-15 12:51:10');
INSERT INTO `t_api_log` VALUES (32, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"\",\"taskNo\":\"WMS000009\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"缺少必要字段: maxHeight\"}', 0, '缺少必要字段: maxHeight', 0, '2026-07-15 12:51:31');
INSERT INTO `t_api_log` VALUES (33, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000009\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A03\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000009\",\"success\":true,\"taskNo\":\"WMS000009\"}', 1, NULL, 6, '2026-07-15 12:51:41');
INSERT INTO `t_api_log` VALUES (34, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000010\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A03\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000010\",\"success\":true,\"taskNo\":\"WMS000010\"}', 1, NULL, 12, '2026-07-15 13:00:32');
INSERT INTO `t_api_log` VALUES (35, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000011\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A03\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000011\",\"success\":true,\"taskNo\":\"WMS000011\"}', 1, NULL, 15, '2026-07-15 13:01:52');
INSERT INTO `t_api_log` VALUES (36, '/api/wms/tasks/inbound', '接收入库任务', '{\"taskNo\":\"WMS000012\",\"fromCode\":\"ST-01-02-21-1\"}', '{\"error\":\"缺少必要字段: toCode\"}', 0, '缺少必要字段: toCode', 2, '2026-07-15 13:02:29');
INSERT INTO `t_api_log` VALUES (37, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000012\",\"fromCode\":\"ST-01-02-21-1\"}', '{\"aisleCode\":\"A01\",\"toCode\":\"ST-04-02-20-1\",\"poolSize\":1,\"message\":\"出库订单已入蓄单池: WMS000012\",\"success\":true,\"taskNo\":\"WMS000012\"}', 1, NULL, 13, '2026-07-15 13:02:34');
INSERT INTO `t_api_log` VALUES (38, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_5978fe695c6c4b4b\",\"status\":6}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 9, '2026-07-15 13:05:01');
INSERT INTO `t_api_log` VALUES (39, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_5978fe695c6c4b4b\",\"status\":5}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 1, '2026-07-15 13:06:28');
INSERT INTO `t_api_log` VALUES (40, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_5978fe695c6c4b4b\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 1, '2026-07-15 13:06:37');
INSERT INTO `t_api_log` VALUES (41, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_5978fe695c6c4b4b\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 13:06:46');
INSERT INTO `t_api_log` VALUES (42, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000011\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000011\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000011', 7, '2026-07-15 13:31:57');
INSERT INTO `t_api_log` VALUES (43, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000012\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000012\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000012', 2, '2026-07-15 13:32:05');
INSERT INTO `t_api_log` VALUES (44, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-03-01-18-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000013\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A03\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000013\",\"success\":true,\"taskNo\":\"WMS000013\"}', 1, NULL, 6, '2026-07-15 13:32:09');
INSERT INTO `t_api_log` VALUES (45, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":1}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 7, '2026-07-15 13:35:02');
INSERT INTO `t_api_log` VALUES (46, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":2}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 4, '2026-07-15 13:35:06');
INSERT INTO `t_api_log` VALUES (47, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":0,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 5, '2026-07-15 13:35:11');
INSERT INTO `t_api_log` VALUES (48, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":3}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 6, '2026-07-15 13:35:19');
INSERT INTO `t_api_log` VALUES (49, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 8, '2026-07-15 13:35:50');
INSERT INTO `t_api_log` VALUES (50, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 13:35:59');
INSERT INTO `t_api_log` VALUES (51, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 0, '2026-07-15 13:35:59');
INSERT INTO `t_api_log` VALUES (52, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 2, '2026-07-15 13:36:00');
INSERT INTO `t_api_log` VALUES (53, '/rcsTaskResultBack', 'RCS指令任务回传', '{\"loadCompleted\":3,\"batchNumber\":\"STEP_a0772b739dae4019\",\"status\":4}', '{\"msg\":\"success\",\"code\":0}', 1, NULL, 1, '2026-07-15 13:36:00');
INSERT INTO `t_api_log` VALUES (54, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 10, '2026-07-15 14:54:29');
INSERT INTO `t_api_log` VALUES (55, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"绑定失败: 仓位 ST-04-02-24-1 不存在或状态不是 FREE\"}', 0, '绑定失败: 仓位 ST-04-02-24-1 不存在或状态不是 FREE', 1, '2026-07-15 14:54:32');
INSERT INTO `t_api_log` VALUES (56, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"绑定失败: 仓位 ST-04-02-24-1 不存在或状态不是 FREE\"}', 0, '绑定失败: 仓位 ST-04-02-24-1 不存在或状态不是 FREE', 0, '2026-07-15 14:54:34');
INSERT INTO `t_api_log` VALUES (57, '/api/wms/positions/unbind-rack', '空架解绑仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架解绑成功\",\"success\":true,\"currentState\":\"FREE\"}', 1, NULL, 1, '2026-07-15 14:55:00');
INSERT INTO `t_api_log` VALUES (58, '/api/wms/positions/unbind-rack', '空架解绑仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK\"}', 0, '解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK', 0, '2026-07-15 14:55:02');
INSERT INTO `t_api_log` VALUES (59, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 3, '2026-07-15 14:55:06');
INSERT INTO `t_api_log` VALUES (60, '/api/wms/positions/unbind-rack', '空架解绑仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架解绑成功\",\"success\":true,\"currentState\":\"FREE\"}', 1, NULL, 3, '2026-07-15 14:55:09');
INSERT INTO `t_api_log` VALUES (61, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 2, '2026-07-15 14:55:11');
INSERT INTO `t_api_log` VALUES (62, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"缺少必要字段: palletCode\"}', 0, '缺少必要字段: palletCode', 1, '2026-07-15 14:55:39');
INSERT INTO `t_api_log` VALUES (63, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-07-15 14:55:41');
INSERT INTO `t_api_log` VALUES (64, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘解绑成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 2, '2026-07-15 14:56:10');
INSERT INTO `t_api_log` VALUES (65, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"123\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 0, '2026-07-15 14:56:15');
INSERT INTO `t_api_log` VALUES (66, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 3, '2026-07-15 14:56:19');
INSERT INTO `t_api_log` VALUES (67, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"123\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"error\":\"解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配\"}', 0, '解绑失败: 仓位 ST-04-02-24-1 不存在或状态不是 HAS_RACK_GOODS 或托盘不匹配', 0, '2026-07-15 14:56:21');
INSERT INTO `t_api_log` VALUES (68, '/api/wms/positions/unbind-pallet', '托盘解绑仓位', '{\"palletCode\":\"\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘解绑成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 3, '2026-07-15 14:56:27');
INSERT INTO `t_api_log` VALUES (69, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-07-15 14:56:37');
INSERT INTO `t_api_log` VALUES (70, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 3, '2026-07-15 14:57:46');
INSERT INTO `t_api_log` VALUES (71, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 2, '2026-07-15 14:57:49');
INSERT INTO `t_api_log` VALUES (72, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-27-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000013\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000013\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000013', 3, '2026-07-15 14:58:11');
INSERT INTO `t_api_log` VALUES (73, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-27-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000015\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A01\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000015\",\"success\":true,\"taskNo\":\"WMS000015\"}', 1, NULL, 7, '2026-07-15 14:58:20');
INSERT INTO `t_api_log` VALUES (74, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-27-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000015\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000015\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000015', 2, '2026-07-15 14:58:27');
INSERT INTO `t_api_log` VALUES (75, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-27-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000015\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000015\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000015', 1, '2026-07-15 14:58:29');
INSERT INTO `t_api_log` VALUES (76, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-04-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000015\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000015\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000015', 1, '2026-07-15 14:59:57');
INSERT INTO `t_api_log` VALUES (77, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-04-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000016\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A01\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000016\",\"success\":true,\"taskNo\":\"WMS000016\"}', 1, NULL, 3, '2026-07-15 15:00:06');
INSERT INTO `t_api_log` VALUES (78, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-04-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000017\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A01\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000017\",\"success\":true,\"taskNo\":\"WMS000017\"}', 1, NULL, 14, '2026-07-15 15:02:24');
INSERT INTO `t_api_log` VALUES (79, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000012\",\"fromCode\":\"ST-01-01-04-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000012\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000012', 10, '2026-07-15 15:32:52');
INSERT INTO `t_api_log` VALUES (80, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000016\",\"fromCode\":\"ST-01-01-04-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000016\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000016', 2, '2026-07-15 15:32:56');
INSERT INTO `t_api_log` VALUES (81, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000017\",\"fromCode\":\"ST-01-01-04-1\"}', '{\"error\":\"任务号重复，已存在执行中/蓄单池中: WMS000017\"}', 0, '任务号重复，已存在执行中/蓄单池中: WMS000017', 2, '2026-07-15 15:32:58');
INSERT INTO `t_api_log` VALUES (82, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000018\",\"fromCode\":\"ST-01-01-04-1\"}', '{\"aisleCode\":\"A01\",\"toCode\":\"ST-04-02-20-1\",\"poolSize\":1,\"message\":\"出库订单已入蓄单池: WMS000018\",\"success\":true,\"taskNo\":\"WMS000018\"}', 1, NULL, 19, '2026-07-15 15:33:02');
INSERT INTO `t_api_log` VALUES (83, '/api/wms/positions/bind-rack', '空架绑定仓位', '{\"positionCode\":\"ST-04-02-24-1\"}', '{\"positionCode\":\"ST-04-02-24-1\",\"message\":\"空架绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK\"}', 1, NULL, 3, '2026-07-15 15:34:20');
INSERT INTO `t_api_log` VALUES (84, '/api/wms/positions/bind-pallet', '托盘绑定仓位', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\"}', '{\"palletCode\":\"TEST00001\",\"positionCode\":\"ST-04-02-24-1\",\"message\":\"托盘绑定成功\",\"success\":true,\"currentState\":\"HAS_RACK_GOODS\"}', 1, NULL, 4, '2026-07-15 15:34:23');
INSERT INTO `t_api_log` VALUES (85, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"ST-01-01-04-1\",\"maxHeight\":\"1\",\"taskNo\":\"WMS000019\",\"fromCode\":\"ST-04-02-24-1\"}', '{\"aisleCode\":\"A01\",\"poolSize\":1,\"message\":\"入库订单已入蓄单池: WMS000019\",\"success\":true,\"taskNo\":\"WMS000019\"}', 1, NULL, 3, '2026-07-15 15:34:26');
INSERT INTO `t_api_log` VALUES (86, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"WMS000020\",\"fromCode\":\"ST-01-01-04-1\"}', '{\"aisleCode\":\"A01\",\"toCode\":\"ST-04-02-20-1\",\"poolSize\":1,\"message\":\"出库订单已入蓄单池: WMS000020\",\"success\":true,\"taskNo\":\"WMS000020\"}', 1, NULL, 6, '2026-07-15 15:34:57');
INSERT INTO `t_api_log` VALUES (87, '/api/wms/tasks/inbound', '接收入库任务', '{\"toCode\":\"123123\",\"maxHeight\":\"123123\",\"taskNo\":\"123123\",\"fromCode\":\"123123\"}', '{\"error\":\"入库源位置不存在: 123123\"}', 0, '入库源位置不存在: 123123', 7, '2026-07-17 13:09:10');
INSERT INTO `t_api_log` VALUES (88, '/api/wms/tasks/outbound', '接收出库任务', '{\"taskNo\":\"213213\",\"fromCode\":\"12312\"}', '{\"error\":\"出库源位置不存在: 12312\"}', 0, '出库源位置不存在: 12312', 12, '2026-07-19 10:45:50');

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
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '操作审计日志表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_audit_log
-- ----------------------------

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
) ENGINE = InnoDB AUTO_INCREMENT = 5666 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '库位表(含巷道/层/侧维度)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_location
-- ----------------------------
INSERT INTO `t_location` VALUES (3985, 'ST-01-01-01-1', 'STORAGE', 'A01', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (3986, 'ST-01-01-01-2', 'STORAGE', 'A01', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (3987, 'ST-01-01-01-3', 'STORAGE', 'A01', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (3988, 'ST-01-01-01-4', 'STORAGE', 'A01', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (3989, 'ST-01-01-02-1', 'STORAGE', 'A01', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (3990, 'ST-01-01-02-2', 'STORAGE', 'A01', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (3991, 'ST-01-01-02-3', 'STORAGE', 'A01', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (3992, 'ST-01-01-02-4', 'STORAGE', 'A01', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (3993, 'ST-01-01-03-1', 'STORAGE', 'A01', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (3994, 'ST-01-01-03-2', 'STORAGE', 'A01', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (3995, 'ST-01-01-03-3', 'STORAGE', 'A01', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (3996, 'ST-01-01-03-4', 'STORAGE', 'A01', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (3997, 'ST-01-01-04-1', 'STORAGE', 'A01', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (3998, 'ST-01-01-04-2', 'STORAGE', 'A01', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (3999, 'ST-01-01-04-3', 'STORAGE', 'A01', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4000, 'ST-01-01-04-4', 'STORAGE', 'A01', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4001, 'ST-01-01-05-1', 'STORAGE', 'A01', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4002, 'ST-01-01-05-2', 'STORAGE', 'A01', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4003, 'ST-01-01-05-3', 'STORAGE', 'A01', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4004, 'ST-01-01-05-4', 'STORAGE', 'A01', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4005, 'ST-01-01-06-1', 'STORAGE', 'A01', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4006, 'ST-01-01-06-2', 'STORAGE', 'A01', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4007, 'ST-01-01-06-3', 'STORAGE', 'A01', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4008, 'ST-01-01-06-4', 'STORAGE', 'A01', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4009, 'ST-01-01-07-1', 'STORAGE', 'A01', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4010, 'ST-01-01-07-2', 'STORAGE', 'A01', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4011, 'ST-01-01-07-3', 'STORAGE', 'A01', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4012, 'ST-01-01-07-4', 'STORAGE', 'A01', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4013, 'ST-01-01-08-1', 'STORAGE', 'A01', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4014, 'ST-01-01-08-2', 'STORAGE', 'A01', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4015, 'ST-01-01-08-3', 'STORAGE', 'A01', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4016, 'ST-01-01-08-4', 'STORAGE', 'A01', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4017, 'ST-01-01-09-1', 'STORAGE', 'A01', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4018, 'ST-01-01-09-2', 'STORAGE', 'A01', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4019, 'ST-01-01-09-3', 'STORAGE', 'A01', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4020, 'ST-01-01-09-4', 'STORAGE', 'A01', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4021, 'ST-01-01-10-1', 'STORAGE', 'A01', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4022, 'ST-01-01-10-2', 'STORAGE', 'A01', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4023, 'ST-01-01-10-3', 'STORAGE', 'A01', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4024, 'ST-01-01-10-4', 'STORAGE', 'A01', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4025, 'ST-01-01-11-1', 'STORAGE', 'A01', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4026, 'ST-01-01-11-2', 'STORAGE', 'A01', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4027, 'ST-01-01-11-3', 'STORAGE', 'A01', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4028, 'ST-01-01-11-4', 'STORAGE', 'A01', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4029, 'ST-01-01-12-1', 'STORAGE', 'A01', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4030, 'ST-01-01-12-2', 'STORAGE', 'A01', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4031, 'ST-01-01-12-3', 'STORAGE', 'A01', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4032, 'ST-01-01-12-4', 'STORAGE', 'A01', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4033, 'ST-01-01-13-1', 'STORAGE', 'A01', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4034, 'ST-01-01-13-2', 'STORAGE', 'A01', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4035, 'ST-01-01-13-3', 'STORAGE', 'A01', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4036, 'ST-01-01-13-4', 'STORAGE', 'A01', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4037, 'ST-01-01-14-1', 'STORAGE', 'A01', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4038, 'ST-01-01-14-2', 'STORAGE', 'A01', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4039, 'ST-01-01-14-3', 'STORAGE', 'A01', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4040, 'ST-01-01-14-4', 'STORAGE', 'A01', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4041, 'ST-01-01-15-1', 'STORAGE', 'A01', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4042, 'ST-01-01-15-2', 'STORAGE', 'A01', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4043, 'ST-01-01-15-3', 'STORAGE', 'A01', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4044, 'ST-01-01-15-4', 'STORAGE', 'A01', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4045, 'ST-01-01-16-1', 'STORAGE', 'A01', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4046, 'ST-01-01-16-2', 'STORAGE', 'A01', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4047, 'ST-01-01-16-3', 'STORAGE', 'A01', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4048, 'ST-01-01-16-4', 'STORAGE', 'A01', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4049, 'ST-01-01-17-1', 'STORAGE', 'A01', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4050, 'ST-01-01-17-2', 'STORAGE', 'A01', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4051, 'ST-01-01-17-3', 'STORAGE', 'A01', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4052, 'ST-01-01-17-4', 'STORAGE', 'A01', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4053, 'ST-01-01-18-1', 'STORAGE', 'A01', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4054, 'ST-01-01-18-2', 'STORAGE', 'A01', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4055, 'ST-01-01-18-3', 'STORAGE', 'A01', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4056, 'ST-01-01-18-4', 'STORAGE', 'A01', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4057, 'ST-01-01-19-1', 'STORAGE', 'A01', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4058, 'ST-01-01-19-2', 'STORAGE', 'A01', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4059, 'ST-01-01-19-3', 'STORAGE', 'A01', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4060, 'ST-01-01-19-4', 'STORAGE', 'A01', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4061, 'ST-01-01-20-1', 'STORAGE', 'A01', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4062, 'ST-01-01-20-2', 'STORAGE', 'A01', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4063, 'ST-01-01-20-3', 'STORAGE', 'A01', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4064, 'ST-01-01-20-4', 'STORAGE', 'A01', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4065, 'ST-01-01-21-1', 'STORAGE', 'A01', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4066, 'ST-01-01-21-2', 'STORAGE', 'A01', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4067, 'ST-01-01-21-3', 'STORAGE', 'A01', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4068, 'ST-01-01-21-4', 'STORAGE', 'A01', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4069, 'ST-01-01-22-1', 'STORAGE', 'A01', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4070, 'ST-01-01-22-2', 'STORAGE', 'A01', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4071, 'ST-01-01-22-3', 'STORAGE', 'A01', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4072, 'ST-01-01-22-4', 'STORAGE', 'A01', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4073, 'ST-01-01-23-1', 'STORAGE', 'A01', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4074, 'ST-01-01-23-2', 'STORAGE', 'A01', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4075, 'ST-01-01-23-3', 'STORAGE', 'A01', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4076, 'ST-01-01-23-4', 'STORAGE', 'A01', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4077, 'ST-01-01-24-1', 'STORAGE', 'A01', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4078, 'ST-01-01-24-2', 'STORAGE', 'A01', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4079, 'ST-01-01-24-3', 'STORAGE', 'A01', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4080, 'ST-01-01-24-4', 'STORAGE', 'A01', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4081, 'ST-01-01-25-1', 'DOCK', 'A01', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4082, 'ST-01-01-25-2', 'STORAGE', 'A01', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4083, 'ST-01-01-25-3', 'STORAGE', 'A01', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4084, 'ST-01-01-25-4', 'STORAGE', 'A01', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4085, 'ST-01-01-26-1', 'DOCK', 'A01', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4086, 'ST-01-01-26-2', 'STORAGE', 'A01', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4087, 'ST-01-01-26-3', 'STORAGE', 'A01', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4088, 'ST-01-01-26-4', 'STORAGE', 'A01', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4089, 'ST-01-01-27-1', 'STORAGE', 'A01', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4090, 'ST-01-01-27-2', 'STORAGE', 'A01', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4091, 'ST-01-01-27-3', 'STORAGE', 'A01', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4092, 'ST-01-01-27-4', 'STORAGE', 'A01', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4093, 'ST-01-01-28-1', 'STORAGE', 'A01', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4094, 'ST-01-01-28-2', 'STORAGE', 'A01', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4095, 'ST-01-01-28-3', 'STORAGE', 'A01', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4096, 'ST-01-01-28-4', 'STORAGE', 'A01', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4097, 'ST-01-01-29-1', 'STORAGE', 'A01', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4098, 'ST-01-01-29-2', 'STORAGE', 'A01', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4099, 'ST-01-01-29-3', 'STORAGE', 'A01', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4100, 'ST-01-01-29-4', 'STORAGE', 'A01', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4101, 'ST-01-01-30-1', 'STORAGE', 'A01', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4102, 'ST-01-01-30-2', 'STORAGE', 'A01', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4103, 'ST-01-01-30-3', 'STORAGE', 'A01', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4104, 'ST-01-01-30-4', 'STORAGE', 'A01', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4105, 'ST-01-01-31-1', 'STORAGE', 'A01', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4106, 'ST-01-01-31-2', 'STORAGE', 'A01', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4107, 'ST-01-01-31-3', 'STORAGE', 'A01', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4108, 'ST-01-01-31-4', 'STORAGE', 'A01', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4109, 'ST-01-01-32-1', 'STORAGE', 'A01', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4110, 'ST-01-01-32-2', 'STORAGE', 'A01', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4111, 'ST-01-01-32-3', 'STORAGE', 'A01', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4112, 'ST-01-01-32-4', 'STORAGE', 'A01', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4113, 'ST-01-01-33-1', 'STORAGE', 'A01', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4114, 'ST-01-01-33-2', 'STORAGE', 'A01', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4115, 'ST-01-01-33-3', 'STORAGE', 'A01', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4116, 'ST-01-01-33-4', 'STORAGE', 'A01', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4117, 'ST-01-01-34-1', 'STORAGE', 'A01', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4118, 'ST-01-01-34-2', 'STORAGE', 'A01', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4119, 'ST-01-01-34-3', 'STORAGE', 'A01', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4120, 'ST-01-01-34-4', 'STORAGE', 'A01', 1, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4121, 'ST-01-01-35-1', 'STORAGE', 'A01', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4122, 'ST-01-01-35-2', 'STORAGE', 'A01', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4123, 'ST-01-01-35-3', 'STORAGE', 'A01', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4124, 'ST-01-01-35-4', 'STORAGE', 'A01', 1, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4125, 'ST-01-01-36-1', 'STORAGE', 'A01', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4126, 'ST-01-01-36-2', 'STORAGE', 'A01', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4127, 'ST-01-01-36-3', 'STORAGE', 'A01', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4128, 'ST-01-01-36-4', 'STORAGE', 'A01', 1, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4129, 'ST-01-01-37-1', 'STORAGE', 'A01', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4130, 'ST-01-01-37-2', 'STORAGE', 'A01', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4131, 'ST-01-01-37-3', 'STORAGE', 'A01', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4132, 'ST-01-01-37-4', 'STORAGE', 'A01', 1, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4133, 'ST-01-01-38-1', 'STORAGE', 'A01', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4134, 'ST-01-01-38-2', 'STORAGE', 'A01', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4135, 'ST-01-01-38-3', 'STORAGE', 'A01', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4136, 'ST-01-01-38-4', 'STORAGE', 'A01', 1, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4137, 'ST-01-01-39-1', 'STORAGE', 'A01', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4138, 'ST-01-01-39-2', 'STORAGE', 'A01', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4139, 'ST-01-01-39-3', 'STORAGE', 'A01', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4140, 'ST-01-01-39-4', 'STORAGE', 'A01', 1, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4141, 'ST-01-01-40-1', 'STORAGE', 'A01', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4142, 'ST-01-01-40-2', 'STORAGE', 'A01', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4143, 'ST-01-01-40-3', 'STORAGE', 'A01', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4144, 'ST-01-01-40-4', 'STORAGE', 'A01', 1, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4145, 'ST-01-01-41-1', 'STORAGE', 'A01', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4146, 'ST-01-01-41-2', 'STORAGE', 'A01', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4147, 'ST-01-01-41-3', 'STORAGE', 'A01', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4148, 'ST-01-01-41-4', 'STORAGE', 'A01', 1, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4149, 'ST-01-01-42-1', 'STORAGE', 'A01', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4150, 'ST-01-01-42-2', 'STORAGE', 'A01', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4151, 'ST-01-01-42-3', 'STORAGE', 'A01', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4152, 'ST-01-01-42-4', 'STORAGE', 'A01', 1, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4153, 'ST-01-01-43-1', 'STORAGE', 'A01', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4154, 'ST-01-01-43-2', 'STORAGE', 'A01', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4155, 'ST-01-01-43-3', 'STORAGE', 'A01', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4156, 'ST-01-01-43-4', 'STORAGE', 'A01', 1, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4157, 'ST-01-01-44-1', 'STORAGE', 'A01', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4158, 'ST-01-01-44-2', 'STORAGE', 'A01', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4159, 'ST-01-01-44-3', 'STORAGE', 'A01', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4160, 'ST-01-01-44-4', 'STORAGE', 'A01', 1, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4161, 'ST-01-01-45-1', 'STORAGE', 'A01', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4162, 'ST-01-01-45-2', 'STORAGE', 'A01', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4163, 'ST-01-01-45-3', 'STORAGE', 'A01', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4164, 'ST-01-01-45-4', 'STORAGE', 'A01', 1, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4165, 'ST-01-02-01-1', 'STORAGE', 'A01', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4166, 'ST-01-02-01-2', 'STORAGE', 'A01', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4167, 'ST-01-02-01-3', 'STORAGE', 'A01', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4168, 'ST-01-02-01-4', 'STORAGE', 'A01', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4169, 'ST-01-02-02-1', 'STORAGE', 'A01', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4170, 'ST-01-02-02-2', 'STORAGE', 'A01', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4171, 'ST-01-02-02-3', 'STORAGE', 'A01', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4172, 'ST-01-02-02-4', 'STORAGE', 'A01', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4173, 'ST-01-02-03-1', 'STORAGE', 'A01', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4174, 'ST-01-02-03-2', 'STORAGE', 'A01', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4175, 'ST-01-02-03-3', 'STORAGE', 'A01', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4176, 'ST-01-02-03-4', 'STORAGE', 'A01', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4177, 'ST-01-02-04-1', 'STORAGE', 'A01', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4178, 'ST-01-02-04-2', 'STORAGE', 'A01', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4179, 'ST-01-02-04-3', 'STORAGE', 'A01', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4180, 'ST-01-02-04-4', 'STORAGE', 'A01', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4181, 'ST-01-02-05-1', 'STORAGE', 'A01', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4182, 'ST-01-02-05-2', 'STORAGE', 'A01', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4183, 'ST-01-02-05-3', 'STORAGE', 'A01', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4184, 'ST-01-02-05-4', 'STORAGE', 'A01', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4185, 'ST-01-02-06-1', 'STORAGE', 'A01', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4186, 'ST-01-02-06-2', 'STORAGE', 'A01', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4187, 'ST-01-02-06-3', 'STORAGE', 'A01', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4188, 'ST-01-02-06-4', 'STORAGE', 'A01', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4189, 'ST-01-02-07-1', 'STORAGE', 'A01', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4190, 'ST-01-02-07-2', 'STORAGE', 'A01', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4191, 'ST-01-02-07-3', 'STORAGE', 'A01', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4192, 'ST-01-02-07-4', 'STORAGE', 'A01', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4193, 'ST-01-02-08-1', 'STORAGE', 'A01', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4194, 'ST-01-02-08-2', 'STORAGE', 'A01', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4195, 'ST-01-02-08-3', 'STORAGE', 'A01', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4196, 'ST-01-02-08-4', 'STORAGE', 'A01', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4197, 'ST-01-02-09-1', 'STORAGE', 'A01', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4198, 'ST-01-02-09-2', 'STORAGE', 'A01', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4199, 'ST-01-02-09-3', 'STORAGE', 'A01', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4200, 'ST-01-02-09-4', 'STORAGE', 'A01', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4201, 'ST-01-02-10-1', 'STORAGE', 'A01', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4202, 'ST-01-02-10-2', 'STORAGE', 'A01', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4203, 'ST-01-02-10-3', 'STORAGE', 'A01', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4204, 'ST-01-02-10-4', 'STORAGE', 'A01', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4205, 'ST-01-02-11-1', 'STORAGE', 'A01', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4206, 'ST-01-02-11-2', 'STORAGE', 'A01', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4207, 'ST-01-02-11-3', 'STORAGE', 'A01', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4208, 'ST-01-02-11-4', 'STORAGE', 'A01', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4209, 'ST-01-02-12-1', 'STORAGE', 'A01', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4210, 'ST-01-02-12-2', 'STORAGE', 'A01', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4211, 'ST-01-02-12-3', 'STORAGE', 'A01', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4212, 'ST-01-02-12-4', 'STORAGE', 'A01', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4213, 'ST-01-02-13-1', 'STORAGE', 'A01', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4214, 'ST-01-02-13-2', 'STORAGE', 'A01', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4215, 'ST-01-02-13-3', 'STORAGE', 'A01', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4216, 'ST-01-02-13-4', 'STORAGE', 'A01', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4217, 'ST-01-02-14-1', 'STORAGE', 'A01', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4218, 'ST-01-02-14-2', 'STORAGE', 'A01', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4219, 'ST-01-02-14-3', 'STORAGE', 'A01', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4220, 'ST-01-02-14-4', 'STORAGE', 'A01', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4221, 'ST-01-02-15-1', 'STORAGE', 'A01', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4222, 'ST-01-02-15-2', 'STORAGE', 'A01', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4223, 'ST-01-02-15-3', 'STORAGE', 'A01', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4224, 'ST-01-02-15-4', 'STORAGE', 'A01', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4225, 'ST-01-02-16-1', 'STORAGE', 'A01', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4226, 'ST-01-02-16-2', 'STORAGE', 'A01', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4227, 'ST-01-02-16-3', 'STORAGE', 'A01', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4228, 'ST-01-02-16-4', 'STORAGE', 'A01', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4229, 'ST-01-02-17-1', 'STORAGE', 'A01', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4230, 'ST-01-02-17-2', 'STORAGE', 'A01', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4231, 'ST-01-02-17-3', 'STORAGE', 'A01', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4232, 'ST-01-02-17-4', 'STORAGE', 'A01', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4233, 'ST-01-02-18-1', 'STORAGE', 'A01', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4234, 'ST-01-02-18-2', 'STORAGE', 'A01', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4235, 'ST-01-02-18-3', 'STORAGE', 'A01', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4236, 'ST-01-02-18-4', 'STORAGE', 'A01', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4237, 'ST-01-02-19-1', 'STORAGE', 'A01', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4238, 'ST-01-02-19-2', 'STORAGE', 'A01', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4239, 'ST-01-02-19-3', 'STORAGE', 'A01', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4240, 'ST-01-02-19-4', 'STORAGE', 'A01', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4241, 'ST-01-02-20-1', 'STORAGE', 'A01', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4242, 'ST-01-02-20-2', 'STORAGE', 'A01', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4243, 'ST-01-02-20-3', 'STORAGE', 'A01', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4244, 'ST-01-02-20-4', 'STORAGE', 'A01', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4245, 'ST-01-02-21-1', 'STORAGE', 'A01', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4246, 'ST-01-02-21-2', 'STORAGE', 'A01', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4247, 'ST-01-02-21-3', 'STORAGE', 'A01', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4248, 'ST-01-02-21-4', 'STORAGE', 'A01', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4249, 'ST-01-02-22-1', 'STORAGE', 'A01', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4250, 'ST-01-02-22-2', 'STORAGE', 'A01', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4251, 'ST-01-02-22-3', 'STORAGE', 'A01', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4252, 'ST-01-02-22-4', 'STORAGE', 'A01', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4253, 'ST-01-02-23-1', 'STORAGE', 'A01', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4254, 'ST-01-02-23-2', 'STORAGE', 'A01', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4255, 'ST-01-02-23-3', 'STORAGE', 'A01', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4256, 'ST-01-02-23-4', 'STORAGE', 'A01', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4257, 'ST-01-02-24-1', 'STORAGE', 'A01', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4258, 'ST-01-02-24-2', 'STORAGE', 'A01', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4259, 'ST-01-02-24-3', 'STORAGE', 'A01', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4260, 'ST-01-02-24-4', 'STORAGE', 'A01', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4261, 'ST-01-02-25-1', 'DOCK', 'A01', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4262, 'ST-01-02-25-2', 'STORAGE', 'A01', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4263, 'ST-01-02-25-3', 'STORAGE', 'A01', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4264, 'ST-01-02-25-4', 'STORAGE', 'A01', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4265, 'ST-01-02-26-1', 'DOCK', 'A01', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4266, 'ST-01-02-26-2', 'STORAGE', 'A01', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4267, 'ST-01-02-26-3', 'STORAGE', 'A01', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4268, 'ST-01-02-26-4', 'STORAGE', 'A01', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4269, 'ST-01-02-27-1', 'STORAGE', 'A01', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4270, 'ST-01-02-27-2', 'STORAGE', 'A01', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4271, 'ST-01-02-27-3', 'STORAGE', 'A01', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4272, 'ST-01-02-27-4', 'STORAGE', 'A01', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4273, 'ST-01-02-28-1', 'STORAGE', 'A01', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4274, 'ST-01-02-28-2', 'STORAGE', 'A01', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4275, 'ST-01-02-28-3', 'STORAGE', 'A01', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4276, 'ST-01-02-28-4', 'STORAGE', 'A01', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4277, 'ST-01-02-29-1', 'STORAGE', 'A01', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4278, 'ST-01-02-29-2', 'STORAGE', 'A01', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4279, 'ST-01-02-29-3', 'STORAGE', 'A01', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4280, 'ST-01-02-29-4', 'STORAGE', 'A01', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4281, 'ST-01-02-30-1', 'STORAGE', 'A01', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4282, 'ST-01-02-30-2', 'STORAGE', 'A01', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4283, 'ST-01-02-30-3', 'STORAGE', 'A01', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4284, 'ST-01-02-30-4', 'STORAGE', 'A01', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4285, 'ST-01-02-31-1', 'STORAGE', 'A01', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4286, 'ST-01-02-31-2', 'STORAGE', 'A01', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4287, 'ST-01-02-31-3', 'STORAGE', 'A01', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4288, 'ST-01-02-31-4', 'STORAGE', 'A01', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4289, 'ST-01-02-32-1', 'STORAGE', 'A01', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4290, 'ST-01-02-32-2', 'STORAGE', 'A01', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4291, 'ST-01-02-32-3', 'STORAGE', 'A01', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4292, 'ST-01-02-32-4', 'STORAGE', 'A01', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4293, 'ST-01-02-33-1', 'STORAGE', 'A01', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4294, 'ST-01-02-33-2', 'STORAGE', 'A01', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4295, 'ST-01-02-33-3', 'STORAGE', 'A01', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4296, 'ST-01-02-33-4', 'STORAGE', 'A01', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4297, 'ST-01-02-34-1', 'STORAGE', 'A01', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4298, 'ST-01-02-34-2', 'STORAGE', 'A01', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4299, 'ST-01-02-34-3', 'STORAGE', 'A01', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4300, 'ST-01-02-34-4', 'STORAGE', 'A01', 2, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4301, 'ST-01-02-35-1', 'STORAGE', 'A01', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4302, 'ST-01-02-35-2', 'STORAGE', 'A01', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4303, 'ST-01-02-35-3', 'STORAGE', 'A01', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4304, 'ST-01-02-35-4', 'STORAGE', 'A01', 2, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4305, 'ST-01-02-36-1', 'STORAGE', 'A01', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4306, 'ST-01-02-36-2', 'STORAGE', 'A01', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4307, 'ST-01-02-36-3', 'STORAGE', 'A01', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4308, 'ST-01-02-36-4', 'STORAGE', 'A01', 2, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4309, 'ST-01-02-37-1', 'STORAGE', 'A01', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4310, 'ST-01-02-37-2', 'STORAGE', 'A01', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4311, 'ST-01-02-37-3', 'STORAGE', 'A01', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4312, 'ST-01-02-37-4', 'STORAGE', 'A01', 2, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4313, 'ST-01-02-38-1', 'STORAGE', 'A01', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4314, 'ST-01-02-38-2', 'STORAGE', 'A01', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4315, 'ST-01-02-38-3', 'STORAGE', 'A01', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4316, 'ST-01-02-38-4', 'STORAGE', 'A01', 2, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4317, 'ST-01-02-39-1', 'STORAGE', 'A01', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4318, 'ST-01-02-39-2', 'STORAGE', 'A01', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4319, 'ST-01-02-39-3', 'STORAGE', 'A01', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4320, 'ST-01-02-39-4', 'STORAGE', 'A01', 2, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4321, 'ST-01-02-40-1', 'STORAGE', 'A01', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4322, 'ST-01-02-40-2', 'STORAGE', 'A01', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4323, 'ST-01-02-40-3', 'STORAGE', 'A01', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4324, 'ST-01-02-40-4', 'STORAGE', 'A01', 2, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4325, 'ST-01-02-41-1', 'STORAGE', 'A01', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4326, 'ST-01-02-41-2', 'STORAGE', 'A01', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4327, 'ST-01-02-41-3', 'STORAGE', 'A01', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4328, 'ST-01-02-41-4', 'STORAGE', 'A01', 2, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4329, 'ST-01-02-42-1', 'STORAGE', 'A01', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4330, 'ST-01-02-42-2', 'STORAGE', 'A01', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4331, 'ST-01-02-42-3', 'STORAGE', 'A01', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4332, 'ST-01-02-42-4', 'STORAGE', 'A01', 2, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4333, 'ST-01-02-43-1', 'STORAGE', 'A01', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4334, 'ST-01-02-43-2', 'STORAGE', 'A01', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4335, 'ST-01-02-43-3', 'STORAGE', 'A01', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4336, 'ST-01-02-43-4', 'STORAGE', 'A01', 2, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4337, 'ST-01-02-44-1', 'STORAGE', 'A01', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4338, 'ST-01-02-44-2', 'STORAGE', 'A01', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4339, 'ST-01-02-44-3', 'STORAGE', 'A01', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4340, 'ST-01-02-44-4', 'STORAGE', 'A01', 2, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4341, 'ST-01-02-45-1', 'STORAGE', 'A01', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4342, 'ST-01-02-45-2', 'STORAGE', 'A01', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4343, 'ST-01-02-45-3', 'STORAGE', 'A01', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4344, 'ST-01-02-45-4', 'STORAGE', 'A01', 2, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4345, 'ST-02-01-01-1', 'STORAGE', 'A02', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4346, 'ST-02-01-01-2', 'STORAGE', 'A02', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4347, 'ST-02-01-01-3', 'STORAGE', 'A02', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4348, 'ST-02-01-01-4', 'STORAGE', 'A02', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4349, 'ST-02-01-02-1', 'STORAGE', 'A02', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4350, 'ST-02-01-02-2', 'STORAGE', 'A02', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4351, 'ST-02-01-02-3', 'STORAGE', 'A02', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4352, 'ST-02-01-02-4', 'STORAGE', 'A02', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4353, 'ST-02-01-03-1', 'STORAGE', 'A02', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4354, 'ST-02-01-03-2', 'STORAGE', 'A02', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4355, 'ST-02-01-03-3', 'STORAGE', 'A02', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4356, 'ST-02-01-03-4', 'STORAGE', 'A02', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4357, 'ST-02-01-04-1', 'STORAGE', 'A02', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4358, 'ST-02-01-04-2', 'STORAGE', 'A02', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4359, 'ST-02-01-04-3', 'STORAGE', 'A02', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4360, 'ST-02-01-04-4', 'STORAGE', 'A02', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4361, 'ST-02-01-05-1', 'STORAGE', 'A02', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4362, 'ST-02-01-05-2', 'STORAGE', 'A02', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4363, 'ST-02-01-05-3', 'STORAGE', 'A02', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4364, 'ST-02-01-05-4', 'STORAGE', 'A02', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4365, 'ST-02-01-06-1', 'STORAGE', 'A02', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4366, 'ST-02-01-06-2', 'STORAGE', 'A02', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4367, 'ST-02-01-06-3', 'STORAGE', 'A02', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4368, 'ST-02-01-06-4', 'STORAGE', 'A02', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4369, 'ST-02-01-07-1', 'STORAGE', 'A02', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4370, 'ST-02-01-07-2', 'STORAGE', 'A02', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4371, 'ST-02-01-07-3', 'STORAGE', 'A02', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4372, 'ST-02-01-07-4', 'STORAGE', 'A02', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4373, 'ST-02-01-08-1', 'STORAGE', 'A02', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4374, 'ST-02-01-08-2', 'STORAGE', 'A02', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4375, 'ST-02-01-08-3', 'STORAGE', 'A02', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4376, 'ST-02-01-08-4', 'STORAGE', 'A02', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4377, 'ST-02-01-09-1', 'STORAGE', 'A02', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4378, 'ST-02-01-09-2', 'STORAGE', 'A02', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4379, 'ST-02-01-09-3', 'STORAGE', 'A02', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4380, 'ST-02-01-09-4', 'STORAGE', 'A02', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4381, 'ST-02-01-10-1', 'STORAGE', 'A02', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4382, 'ST-02-01-10-2', 'STORAGE', 'A02', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4383, 'ST-02-01-10-3', 'STORAGE', 'A02', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4384, 'ST-02-01-10-4', 'STORAGE', 'A02', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4385, 'ST-02-01-11-1', 'STORAGE', 'A02', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4386, 'ST-02-01-11-2', 'STORAGE', 'A02', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4387, 'ST-02-01-11-3', 'STORAGE', 'A02', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4388, 'ST-02-01-11-4', 'STORAGE', 'A02', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4389, 'ST-02-01-12-1', 'STORAGE', 'A02', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4390, 'ST-02-01-12-2', 'STORAGE', 'A02', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4391, 'ST-02-01-12-3', 'STORAGE', 'A02', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4392, 'ST-02-01-12-4', 'STORAGE', 'A02', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4393, 'ST-02-01-13-1', 'STORAGE', 'A02', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4394, 'ST-02-01-13-2', 'STORAGE', 'A02', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4395, 'ST-02-01-13-3', 'STORAGE', 'A02', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4396, 'ST-02-01-13-4', 'STORAGE', 'A02', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4397, 'ST-02-01-14-1', 'STORAGE', 'A02', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4398, 'ST-02-01-14-2', 'STORAGE', 'A02', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4399, 'ST-02-01-14-3', 'STORAGE', 'A02', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4400, 'ST-02-01-14-4', 'STORAGE', 'A02', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4401, 'ST-02-01-15-1', 'STORAGE', 'A02', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4402, 'ST-02-01-15-2', 'STORAGE', 'A02', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4403, 'ST-02-01-15-3', 'STORAGE', 'A02', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4404, 'ST-02-01-15-4', 'STORAGE', 'A02', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4405, 'ST-02-01-16-1', 'STORAGE', 'A02', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4406, 'ST-02-01-16-2', 'STORAGE', 'A02', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4407, 'ST-02-01-16-3', 'STORAGE', 'A02', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4408, 'ST-02-01-16-4', 'STORAGE', 'A02', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4409, 'ST-02-01-17-1', 'STORAGE', 'A02', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4410, 'ST-02-01-17-2', 'STORAGE', 'A02', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4411, 'ST-02-01-17-3', 'STORAGE', 'A02', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4412, 'ST-02-01-17-4', 'STORAGE', 'A02', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4413, 'ST-02-01-18-1', 'STORAGE', 'A02', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4414, 'ST-02-01-18-2', 'STORAGE', 'A02', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4415, 'ST-02-01-18-3', 'STORAGE', 'A02', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4416, 'ST-02-01-18-4', 'STORAGE', 'A02', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4417, 'ST-02-01-19-1', 'STORAGE', 'A02', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4418, 'ST-02-01-19-2', 'STORAGE', 'A02', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4419, 'ST-02-01-19-3', 'STORAGE', 'A02', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4420, 'ST-02-01-19-4', 'STORAGE', 'A02', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4421, 'ST-02-01-20-1', 'STORAGE', 'A02', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4422, 'ST-02-01-20-2', 'STORAGE', 'A02', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4423, 'ST-02-01-20-3', 'STORAGE', 'A02', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4424, 'ST-02-01-20-4', 'STORAGE', 'A02', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4425, 'ST-02-01-21-1', 'STORAGE', 'A02', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4426, 'ST-02-01-21-2', 'STORAGE', 'A02', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4427, 'ST-02-01-21-3', 'STORAGE', 'A02', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4428, 'ST-02-01-21-4', 'STORAGE', 'A02', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4429, 'ST-02-01-22-1', 'STORAGE', 'A02', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4430, 'ST-02-01-22-2', 'STORAGE', 'A02', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4431, 'ST-02-01-22-3', 'STORAGE', 'A02', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4432, 'ST-02-01-22-4', 'STORAGE', 'A02', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4433, 'ST-02-01-23-1', 'STORAGE', 'A02', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4434, 'ST-02-01-23-2', 'STORAGE', 'A02', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4435, 'ST-02-01-23-3', 'STORAGE', 'A02', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4436, 'ST-02-01-23-4', 'STORAGE', 'A02', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4437, 'ST-02-01-24-1', 'STORAGE', 'A02', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4438, 'ST-02-01-24-2', 'STORAGE', 'A02', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4439, 'ST-02-01-24-3', 'STORAGE', 'A02', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4440, 'ST-02-01-24-4', 'STORAGE', 'A02', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4441, 'ST-02-01-25-1', 'DOCK', 'A02', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4442, 'ST-02-01-25-2', 'STORAGE', 'A02', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4443, 'ST-02-01-25-3', 'STORAGE', 'A02', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4444, 'ST-02-01-25-4', 'STORAGE', 'A02', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4445, 'ST-02-01-26-1', 'DOCK', 'A02', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4446, 'ST-02-01-26-2', 'STORAGE', 'A02', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4447, 'ST-02-01-26-3', 'STORAGE', 'A02', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4448, 'ST-02-01-26-4', 'STORAGE', 'A02', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4449, 'ST-02-01-27-1', 'STORAGE', 'A02', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4450, 'ST-02-01-27-2', 'STORAGE', 'A02', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4451, 'ST-02-01-27-3', 'STORAGE', 'A02', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4452, 'ST-02-01-27-4', 'STORAGE', 'A02', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4453, 'ST-02-01-28-1', 'STORAGE', 'A02', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4454, 'ST-02-01-28-2', 'STORAGE', 'A02', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4455, 'ST-02-01-28-3', 'STORAGE', 'A02', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4456, 'ST-02-01-28-4', 'STORAGE', 'A02', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4457, 'ST-02-01-29-1', 'STORAGE', 'A02', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4458, 'ST-02-01-29-2', 'STORAGE', 'A02', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4459, 'ST-02-01-29-3', 'STORAGE', 'A02', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4460, 'ST-02-01-29-4', 'STORAGE', 'A02', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4461, 'ST-02-01-30-1', 'STORAGE', 'A02', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4462, 'ST-02-01-30-2', 'STORAGE', 'A02', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4463, 'ST-02-01-30-3', 'STORAGE', 'A02', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4464, 'ST-02-01-30-4', 'STORAGE', 'A02', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4465, 'ST-02-01-31-1', 'STORAGE', 'A02', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4466, 'ST-02-01-31-2', 'STORAGE', 'A02', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4467, 'ST-02-01-31-3', 'STORAGE', 'A02', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4468, 'ST-02-01-31-4', 'STORAGE', 'A02', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4469, 'ST-02-01-32-1', 'STORAGE', 'A02', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4470, 'ST-02-01-32-2', 'STORAGE', 'A02', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4471, 'ST-02-01-32-3', 'STORAGE', 'A02', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4472, 'ST-02-01-32-4', 'STORAGE', 'A02', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4473, 'ST-02-01-33-1', 'STORAGE', 'A02', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4474, 'ST-02-01-33-2', 'STORAGE', 'A02', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4475, 'ST-02-01-33-3', 'STORAGE', 'A02', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4476, 'ST-02-01-33-4', 'STORAGE', 'A02', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4477, 'ST-02-01-34-1', 'STORAGE', 'A02', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4478, 'ST-02-01-34-2', 'STORAGE', 'A02', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4479, 'ST-02-01-34-3', 'STORAGE', 'A02', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4480, 'ST-02-01-34-4', 'STORAGE', 'A02', 1, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4481, 'ST-02-01-35-1', 'STORAGE', 'A02', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4482, 'ST-02-01-35-2', 'STORAGE', 'A02', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4483, 'ST-02-01-35-3', 'STORAGE', 'A02', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4484, 'ST-02-01-35-4', 'STORAGE', 'A02', 1, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4485, 'ST-02-01-36-1', 'STORAGE', 'A02', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4486, 'ST-02-01-36-2', 'STORAGE', 'A02', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4487, 'ST-02-01-36-3', 'STORAGE', 'A02', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4488, 'ST-02-01-36-4', 'STORAGE', 'A02', 1, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4489, 'ST-02-01-37-1', 'STORAGE', 'A02', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4490, 'ST-02-01-37-2', 'STORAGE', 'A02', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4491, 'ST-02-01-37-3', 'STORAGE', 'A02', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4492, 'ST-02-01-37-4', 'STORAGE', 'A02', 1, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4493, 'ST-02-01-38-1', 'STORAGE', 'A02', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4494, 'ST-02-01-38-2', 'STORAGE', 'A02', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4495, 'ST-02-01-38-3', 'STORAGE', 'A02', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4496, 'ST-02-01-38-4', 'STORAGE', 'A02', 1, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4497, 'ST-02-01-39-1', 'STORAGE', 'A02', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4498, 'ST-02-01-39-2', 'STORAGE', 'A02', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4499, 'ST-02-01-39-3', 'STORAGE', 'A02', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4500, 'ST-02-01-39-4', 'STORAGE', 'A02', 1, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4501, 'ST-02-01-40-1', 'STORAGE', 'A02', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4502, 'ST-02-01-40-2', 'STORAGE', 'A02', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4503, 'ST-02-01-40-3', 'STORAGE', 'A02', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4504, 'ST-02-01-40-4', 'STORAGE', 'A02', 1, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4505, 'ST-02-01-41-1', 'STORAGE', 'A02', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4506, 'ST-02-01-41-2', 'STORAGE', 'A02', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4507, 'ST-02-01-41-3', 'STORAGE', 'A02', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4508, 'ST-02-01-41-4', 'STORAGE', 'A02', 1, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4509, 'ST-02-01-42-1', 'STORAGE', 'A02', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4510, 'ST-02-01-42-2', 'STORAGE', 'A02', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4511, 'ST-02-01-42-3', 'STORAGE', 'A02', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4512, 'ST-02-01-42-4', 'STORAGE', 'A02', 1, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4513, 'ST-02-01-43-1', 'STORAGE', 'A02', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4514, 'ST-02-01-43-2', 'STORAGE', 'A02', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4515, 'ST-02-01-43-3', 'STORAGE', 'A02', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4516, 'ST-02-01-43-4', 'STORAGE', 'A02', 1, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4517, 'ST-02-01-44-1', 'STORAGE', 'A02', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4518, 'ST-02-01-44-2', 'STORAGE', 'A02', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4519, 'ST-02-01-44-3', 'STORAGE', 'A02', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4520, 'ST-02-01-44-4', 'STORAGE', 'A02', 1, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4521, 'ST-02-01-45-1', 'STORAGE', 'A02', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4522, 'ST-02-01-45-2', 'STORAGE', 'A02', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4523, 'ST-02-01-45-3', 'STORAGE', 'A02', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4524, 'ST-02-01-45-4', 'STORAGE', 'A02', 1, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4525, 'ST-02-02-01-1', 'STORAGE', 'A02', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4526, 'ST-02-02-01-2', 'STORAGE', 'A02', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4527, 'ST-02-02-01-3', 'STORAGE', 'A02', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4528, 'ST-02-02-01-4', 'STORAGE', 'A02', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4529, 'ST-02-02-02-1', 'STORAGE', 'A02', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4530, 'ST-02-02-02-2', 'STORAGE', 'A02', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4531, 'ST-02-02-02-3', 'STORAGE', 'A02', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4532, 'ST-02-02-02-4', 'STORAGE', 'A02', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4533, 'ST-02-02-03-1', 'STORAGE', 'A02', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4534, 'ST-02-02-03-2', 'STORAGE', 'A02', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4535, 'ST-02-02-03-3', 'STORAGE', 'A02', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4536, 'ST-02-02-03-4', 'STORAGE', 'A02', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4537, 'ST-02-02-04-1', 'STORAGE', 'A02', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4538, 'ST-02-02-04-2', 'STORAGE', 'A02', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4539, 'ST-02-02-04-3', 'STORAGE', 'A02', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4540, 'ST-02-02-04-4', 'STORAGE', 'A02', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4541, 'ST-02-02-05-1', 'STORAGE', 'A02', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4542, 'ST-02-02-05-2', 'STORAGE', 'A02', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4543, 'ST-02-02-05-3', 'STORAGE', 'A02', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4544, 'ST-02-02-05-4', 'STORAGE', 'A02', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4545, 'ST-02-02-06-1', 'STORAGE', 'A02', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4546, 'ST-02-02-06-2', 'STORAGE', 'A02', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4547, 'ST-02-02-06-3', 'STORAGE', 'A02', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4548, 'ST-02-02-06-4', 'STORAGE', 'A02', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4549, 'ST-02-02-07-1', 'STORAGE', 'A02', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4550, 'ST-02-02-07-2', 'STORAGE', 'A02', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4551, 'ST-02-02-07-3', 'STORAGE', 'A02', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4552, 'ST-02-02-07-4', 'STORAGE', 'A02', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4553, 'ST-02-02-08-1', 'STORAGE', 'A02', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4554, 'ST-02-02-08-2', 'STORAGE', 'A02', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4555, 'ST-02-02-08-3', 'STORAGE', 'A02', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4556, 'ST-02-02-08-4', 'STORAGE', 'A02', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4557, 'ST-02-02-09-1', 'STORAGE', 'A02', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4558, 'ST-02-02-09-2', 'STORAGE', 'A02', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4559, 'ST-02-02-09-3', 'STORAGE', 'A02', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4560, 'ST-02-02-09-4', 'STORAGE', 'A02', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4561, 'ST-02-02-10-1', 'STORAGE', 'A02', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4562, 'ST-02-02-10-2', 'STORAGE', 'A02', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4563, 'ST-02-02-10-3', 'STORAGE', 'A02', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4564, 'ST-02-02-10-4', 'STORAGE', 'A02', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4565, 'ST-02-02-11-1', 'STORAGE', 'A02', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4566, 'ST-02-02-11-2', 'STORAGE', 'A02', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4567, 'ST-02-02-11-3', 'STORAGE', 'A02', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4568, 'ST-02-02-11-4', 'STORAGE', 'A02', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4569, 'ST-02-02-12-1', 'STORAGE', 'A02', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4570, 'ST-02-02-12-2', 'STORAGE', 'A02', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4571, 'ST-02-02-12-3', 'STORAGE', 'A02', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4572, 'ST-02-02-12-4', 'STORAGE', 'A02', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4573, 'ST-02-02-13-1', 'STORAGE', 'A02', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4574, 'ST-02-02-13-2', 'STORAGE', 'A02', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4575, 'ST-02-02-13-3', 'STORAGE', 'A02', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4576, 'ST-02-02-13-4', 'STORAGE', 'A02', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4577, 'ST-02-02-14-1', 'STORAGE', 'A02', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4578, 'ST-02-02-14-2', 'STORAGE', 'A02', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4579, 'ST-02-02-14-3', 'STORAGE', 'A02', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4580, 'ST-02-02-14-4', 'STORAGE', 'A02', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4581, 'ST-02-02-15-1', 'STORAGE', 'A02', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4582, 'ST-02-02-15-2', 'STORAGE', 'A02', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4583, 'ST-02-02-15-3', 'STORAGE', 'A02', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4584, 'ST-02-02-15-4', 'STORAGE', 'A02', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4585, 'ST-02-02-16-1', 'STORAGE', 'A02', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4586, 'ST-02-02-16-2', 'STORAGE', 'A02', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4587, 'ST-02-02-16-3', 'STORAGE', 'A02', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4588, 'ST-02-02-16-4', 'STORAGE', 'A02', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4589, 'ST-02-02-17-1', 'STORAGE', 'A02', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4590, 'ST-02-02-17-2', 'STORAGE', 'A02', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4591, 'ST-02-02-17-3', 'STORAGE', 'A02', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4592, 'ST-02-02-17-4', 'STORAGE', 'A02', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4593, 'ST-02-02-18-1', 'STORAGE', 'A02', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4594, 'ST-02-02-18-2', 'STORAGE', 'A02', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4595, 'ST-02-02-18-3', 'STORAGE', 'A02', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4596, 'ST-02-02-18-4', 'STORAGE', 'A02', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4597, 'ST-02-02-19-1', 'STORAGE', 'A02', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4598, 'ST-02-02-19-2', 'STORAGE', 'A02', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4599, 'ST-02-02-19-3', 'STORAGE', 'A02', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4600, 'ST-02-02-19-4', 'STORAGE', 'A02', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4601, 'ST-02-02-20-1', 'STORAGE', 'A02', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4602, 'ST-02-02-20-2', 'STORAGE', 'A02', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4603, 'ST-02-02-20-3', 'STORAGE', 'A02', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4604, 'ST-02-02-20-4', 'STORAGE', 'A02', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4605, 'ST-02-02-21-1', 'STORAGE', 'A02', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4606, 'ST-02-02-21-2', 'STORAGE', 'A02', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4607, 'ST-02-02-21-3', 'STORAGE', 'A02', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4608, 'ST-02-02-21-4', 'STORAGE', 'A02', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4609, 'ST-02-02-22-1', 'STORAGE', 'A02', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4610, 'ST-02-02-22-2', 'STORAGE', 'A02', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4611, 'ST-02-02-22-3', 'STORAGE', 'A02', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4612, 'ST-02-02-22-4', 'STORAGE', 'A02', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4613, 'ST-02-02-23-1', 'STORAGE', 'A02', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4614, 'ST-02-02-23-2', 'STORAGE', 'A02', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4615, 'ST-02-02-23-3', 'STORAGE', 'A02', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4616, 'ST-02-02-23-4', 'STORAGE', 'A02', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4617, 'ST-02-02-24-1', 'STORAGE', 'A02', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4618, 'ST-02-02-24-2', 'STORAGE', 'A02', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4619, 'ST-02-02-24-3', 'STORAGE', 'A02', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4620, 'ST-02-02-24-4', 'STORAGE', 'A02', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4621, 'ST-02-02-25-1', 'DOCK', 'A02', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4622, 'ST-02-02-25-2', 'STORAGE', 'A02', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4623, 'ST-02-02-25-3', 'STORAGE', 'A02', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4624, 'ST-02-02-25-4', 'STORAGE', 'A02', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4625, 'ST-02-02-26-1', 'DOCK', 'A02', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4626, 'ST-02-02-26-2', 'STORAGE', 'A02', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4627, 'ST-02-02-26-3', 'STORAGE', 'A02', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4628, 'ST-02-02-26-4', 'STORAGE', 'A02', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4629, 'ST-02-02-27-1', 'STORAGE', 'A02', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4630, 'ST-02-02-27-2', 'STORAGE', 'A02', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4631, 'ST-02-02-27-3', 'STORAGE', 'A02', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4632, 'ST-02-02-27-4', 'STORAGE', 'A02', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4633, 'ST-02-02-28-1', 'STORAGE', 'A02', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4634, 'ST-02-02-28-2', 'STORAGE', 'A02', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4635, 'ST-02-02-28-3', 'STORAGE', 'A02', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4636, 'ST-02-02-28-4', 'STORAGE', 'A02', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4637, 'ST-02-02-29-1', 'STORAGE', 'A02', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4638, 'ST-02-02-29-2', 'STORAGE', 'A02', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4639, 'ST-02-02-29-3', 'STORAGE', 'A02', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4640, 'ST-02-02-29-4', 'STORAGE', 'A02', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4641, 'ST-02-02-30-1', 'STORAGE', 'A02', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4642, 'ST-02-02-30-2', 'STORAGE', 'A02', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4643, 'ST-02-02-30-3', 'STORAGE', 'A02', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4644, 'ST-02-02-30-4', 'STORAGE', 'A02', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4645, 'ST-02-02-31-1', 'STORAGE', 'A02', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4646, 'ST-02-02-31-2', 'STORAGE', 'A02', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4647, 'ST-02-02-31-3', 'STORAGE', 'A02', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4648, 'ST-02-02-31-4', 'STORAGE', 'A02', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4649, 'ST-02-02-32-1', 'STORAGE', 'A02', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4650, 'ST-02-02-32-2', 'STORAGE', 'A02', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4651, 'ST-02-02-32-3', 'STORAGE', 'A02', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4652, 'ST-02-02-32-4', 'STORAGE', 'A02', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4653, 'ST-02-02-33-1', 'STORAGE', 'A02', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4654, 'ST-02-02-33-2', 'STORAGE', 'A02', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4655, 'ST-02-02-33-3', 'STORAGE', 'A02', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4656, 'ST-02-02-33-4', 'STORAGE', 'A02', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4657, 'ST-02-02-34-1', 'STORAGE', 'A02', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4658, 'ST-02-02-34-2', 'STORAGE', 'A02', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4659, 'ST-02-02-34-3', 'STORAGE', 'A02', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4660, 'ST-02-02-34-4', 'STORAGE', 'A02', 2, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4661, 'ST-02-02-35-1', 'STORAGE', 'A02', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4662, 'ST-02-02-35-2', 'STORAGE', 'A02', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4663, 'ST-02-02-35-3', 'STORAGE', 'A02', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4664, 'ST-02-02-35-4', 'STORAGE', 'A02', 2, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4665, 'ST-02-02-36-1', 'STORAGE', 'A02', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4666, 'ST-02-02-36-2', 'STORAGE', 'A02', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4667, 'ST-02-02-36-3', 'STORAGE', 'A02', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4668, 'ST-02-02-36-4', 'STORAGE', 'A02', 2, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4669, 'ST-02-02-37-1', 'STORAGE', 'A02', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4670, 'ST-02-02-37-2', 'STORAGE', 'A02', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4671, 'ST-02-02-37-3', 'STORAGE', 'A02', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4672, 'ST-02-02-37-4', 'STORAGE', 'A02', 2, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4673, 'ST-02-02-38-1', 'STORAGE', 'A02', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4674, 'ST-02-02-38-2', 'STORAGE', 'A02', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4675, 'ST-02-02-38-3', 'STORAGE', 'A02', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4676, 'ST-02-02-38-4', 'STORAGE', 'A02', 2, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4677, 'ST-02-02-39-1', 'STORAGE', 'A02', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4678, 'ST-02-02-39-2', 'STORAGE', 'A02', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4679, 'ST-02-02-39-3', 'STORAGE', 'A02', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4680, 'ST-02-02-39-4', 'STORAGE', 'A02', 2, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4681, 'ST-02-02-40-1', 'STORAGE', 'A02', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4682, 'ST-02-02-40-2', 'STORAGE', 'A02', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4683, 'ST-02-02-40-3', 'STORAGE', 'A02', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4684, 'ST-02-02-40-4', 'STORAGE', 'A02', 2, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4685, 'ST-02-02-41-1', 'STORAGE', 'A02', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4686, 'ST-02-02-41-2', 'STORAGE', 'A02', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4687, 'ST-02-02-41-3', 'STORAGE', 'A02', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4688, 'ST-02-02-41-4', 'STORAGE', 'A02', 2, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4689, 'ST-02-02-42-1', 'STORAGE', 'A02', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4690, 'ST-02-02-42-2', 'STORAGE', 'A02', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4691, 'ST-02-02-42-3', 'STORAGE', 'A02', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4692, 'ST-02-02-42-4', 'STORAGE', 'A02', 2, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4693, 'ST-02-02-43-1', 'STORAGE', 'A02', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4694, 'ST-02-02-43-2', 'STORAGE', 'A02', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4695, 'ST-02-02-43-3', 'STORAGE', 'A02', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4696, 'ST-02-02-43-4', 'STORAGE', 'A02', 2, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4697, 'ST-02-02-44-1', 'STORAGE', 'A02', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4698, 'ST-02-02-44-2', 'STORAGE', 'A02', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4699, 'ST-02-02-44-3', 'STORAGE', 'A02', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4700, 'ST-02-02-44-4', 'STORAGE', 'A02', 2, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4701, 'ST-02-02-45-1', 'STORAGE', 'A02', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4702, 'ST-02-02-45-2', 'STORAGE', 'A02', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4703, 'ST-02-02-45-3', 'STORAGE', 'A02', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4704, 'ST-02-02-45-4', 'STORAGE', 'A02', 2, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4705, 'ST-03-01-01-1', 'STORAGE', 'A03', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4706, 'ST-03-01-01-2', 'STORAGE', 'A03', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4707, 'ST-03-01-01-3', 'STORAGE', 'A03', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4708, 'ST-03-01-01-4', 'STORAGE', 'A03', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4709, 'ST-03-01-02-1', 'STORAGE', 'A03', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4710, 'ST-03-01-02-2', 'STORAGE', 'A03', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4711, 'ST-03-01-02-3', 'STORAGE', 'A03', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4712, 'ST-03-01-02-4', 'STORAGE', 'A03', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4713, 'ST-03-01-03-1', 'STORAGE', 'A03', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4714, 'ST-03-01-03-2', 'STORAGE', 'A03', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4715, 'ST-03-01-03-3', 'STORAGE', 'A03', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4716, 'ST-03-01-03-4', 'STORAGE', 'A03', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4717, 'ST-03-01-04-1', 'STORAGE', 'A03', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4718, 'ST-03-01-04-2', 'STORAGE', 'A03', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4719, 'ST-03-01-04-3', 'STORAGE', 'A03', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4720, 'ST-03-01-04-4', 'STORAGE', 'A03', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4721, 'ST-03-01-05-1', 'STORAGE', 'A03', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4722, 'ST-03-01-05-2', 'STORAGE', 'A03', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4723, 'ST-03-01-05-3', 'STORAGE', 'A03', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:34', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4724, 'ST-03-01-05-4', 'STORAGE', 'A03', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4725, 'ST-03-01-06-1', 'STORAGE', 'A03', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4726, 'ST-03-01-06-2', 'STORAGE', 'A03', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4727, 'ST-03-01-06-3', 'STORAGE', 'A03', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4728, 'ST-03-01-06-4', 'STORAGE', 'A03', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4729, 'ST-03-01-07-1', 'STORAGE', 'A03', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4730, 'ST-03-01-07-2', 'STORAGE', 'A03', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4731, 'ST-03-01-07-3', 'STORAGE', 'A03', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4732, 'ST-03-01-07-4', 'STORAGE', 'A03', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4733, 'ST-03-01-08-1', 'STORAGE', 'A03', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4734, 'ST-03-01-08-2', 'STORAGE', 'A03', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4735, 'ST-03-01-08-3', 'STORAGE', 'A03', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4736, 'ST-03-01-08-4', 'STORAGE', 'A03', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4737, 'ST-03-01-09-1', 'STORAGE', 'A03', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4738, 'ST-03-01-09-2', 'STORAGE', 'A03', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4739, 'ST-03-01-09-3', 'STORAGE', 'A03', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4740, 'ST-03-01-09-4', 'STORAGE', 'A03', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4741, 'ST-03-01-10-1', 'STORAGE', 'A03', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4742, 'ST-03-01-10-2', 'STORAGE', 'A03', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4743, 'ST-03-01-10-3', 'STORAGE', 'A03', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4744, 'ST-03-01-10-4', 'STORAGE', 'A03', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4745, 'ST-03-01-11-1', 'STORAGE', 'A03', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4746, 'ST-03-01-11-2', 'STORAGE', 'A03', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4747, 'ST-03-01-11-3', 'STORAGE', 'A03', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4748, 'ST-03-01-11-4', 'STORAGE', 'A03', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4749, 'ST-03-01-12-1', 'STORAGE', 'A03', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4750, 'ST-03-01-12-2', 'STORAGE', 'A03', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4751, 'ST-03-01-12-3', 'STORAGE', 'A03', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4752, 'ST-03-01-12-4', 'STORAGE', 'A03', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4753, 'ST-03-01-13-1', 'STORAGE', 'A03', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4754, 'ST-03-01-13-2', 'STORAGE', 'A03', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4755, 'ST-03-01-13-3', 'STORAGE', 'A03', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4756, 'ST-03-01-13-4', 'STORAGE', 'A03', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4757, 'ST-03-01-14-1', 'STORAGE', 'A03', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4758, 'ST-03-01-14-2', 'STORAGE', 'A03', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4759, 'ST-03-01-14-3', 'STORAGE', 'A03', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4760, 'ST-03-01-14-4', 'STORAGE', 'A03', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4761, 'ST-03-01-15-1', 'STORAGE', 'A03', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4762, 'ST-03-01-15-2', 'STORAGE', 'A03', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4763, 'ST-03-01-15-3', 'STORAGE', 'A03', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4764, 'ST-03-01-15-4', 'STORAGE', 'A03', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4765, 'ST-03-01-16-1', 'STORAGE', 'A03', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4766, 'ST-03-01-16-2', 'STORAGE', 'A03', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4767, 'ST-03-01-16-3', 'STORAGE', 'A03', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4768, 'ST-03-01-16-4', 'STORAGE', 'A03', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4769, 'ST-03-01-17-1', 'STORAGE', 'A03', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4770, 'ST-03-01-17-2', 'STORAGE', 'A03', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4771, 'ST-03-01-17-3', 'STORAGE', 'A03', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4772, 'ST-03-01-17-4', 'STORAGE', 'A03', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4773, 'ST-03-01-18-1', 'STORAGE', 'A03', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4774, 'ST-03-01-18-2', 'STORAGE', 'A03', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4775, 'ST-03-01-18-3', 'STORAGE', 'A03', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4776, 'ST-03-01-18-4', 'STORAGE', 'A03', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4777, 'ST-03-01-19-1', 'STORAGE', 'A03', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4778, 'ST-03-01-19-2', 'STORAGE', 'A03', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4779, 'ST-03-01-19-3', 'STORAGE', 'A03', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4780, 'ST-03-01-19-4', 'STORAGE', 'A03', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4781, 'ST-03-01-20-1', 'STORAGE', 'A03', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4782, 'ST-03-01-20-2', 'STORAGE', 'A03', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4783, 'ST-03-01-20-3', 'STORAGE', 'A03', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4784, 'ST-03-01-20-4', 'STORAGE', 'A03', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4785, 'ST-03-01-21-1', 'STORAGE', 'A03', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4786, 'ST-03-01-21-2', 'STORAGE', 'A03', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4787, 'ST-03-01-21-3', 'STORAGE', 'A03', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4788, 'ST-03-01-21-4', 'STORAGE', 'A03', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4789, 'ST-03-01-22-1', 'STORAGE', 'A03', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4790, 'ST-03-01-22-2', 'STORAGE', 'A03', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4791, 'ST-03-01-22-3', 'STORAGE', 'A03', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4792, 'ST-03-01-22-4', 'STORAGE', 'A03', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4793, 'ST-03-01-23-1', 'STORAGE', 'A03', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4794, 'ST-03-01-23-2', 'STORAGE', 'A03', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4795, 'ST-03-01-23-3', 'STORAGE', 'A03', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4796, 'ST-03-01-23-4', 'STORAGE', 'A03', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4797, 'ST-03-01-24-1', 'STORAGE', 'A03', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4798, 'ST-03-01-24-2', 'STORAGE', 'A03', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4799, 'ST-03-01-24-3', 'STORAGE', 'A03', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4800, 'ST-03-01-24-4', 'STORAGE', 'A03', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4801, 'ST-03-01-25-1', 'DOCK', 'A03', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4802, 'ST-03-01-25-2', 'STORAGE', 'A03', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4803, 'ST-03-01-25-3', 'STORAGE', 'A03', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4804, 'ST-03-01-25-4', 'STORAGE', 'A03', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4805, 'ST-03-01-26-1', 'DOCK', 'A03', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4806, 'ST-03-01-26-2', 'STORAGE', 'A03', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4807, 'ST-03-01-26-3', 'STORAGE', 'A03', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4808, 'ST-03-01-26-4', 'STORAGE', 'A03', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4809, 'ST-03-01-27-1', 'STORAGE', 'A03', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4810, 'ST-03-01-27-2', 'STORAGE', 'A03', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4811, 'ST-03-01-27-3', 'STORAGE', 'A03', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4812, 'ST-03-01-27-4', 'STORAGE', 'A03', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4813, 'ST-03-01-28-1', 'STORAGE', 'A03', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4814, 'ST-03-01-28-2', 'STORAGE', 'A03', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4815, 'ST-03-01-28-3', 'STORAGE', 'A03', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4816, 'ST-03-01-28-4', 'STORAGE', 'A03', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4817, 'ST-03-01-29-1', 'STORAGE', 'A03', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4818, 'ST-03-01-29-2', 'STORAGE', 'A03', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4819, 'ST-03-01-29-3', 'STORAGE', 'A03', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4820, 'ST-03-01-29-4', 'STORAGE', 'A03', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4821, 'ST-03-01-30-1', 'STORAGE', 'A03', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4822, 'ST-03-01-30-2', 'STORAGE', 'A03', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4823, 'ST-03-01-30-3', 'STORAGE', 'A03', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4824, 'ST-03-01-30-4', 'STORAGE', 'A03', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4825, 'ST-03-01-31-1', 'STORAGE', 'A03', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4826, 'ST-03-01-31-2', 'STORAGE', 'A03', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4827, 'ST-03-01-31-3', 'STORAGE', 'A03', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4828, 'ST-03-01-31-4', 'STORAGE', 'A03', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4829, 'ST-03-01-32-1', 'STORAGE', 'A03', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4830, 'ST-03-01-32-2', 'STORAGE', 'A03', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4831, 'ST-03-01-32-3', 'STORAGE', 'A03', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4832, 'ST-03-01-32-4', 'STORAGE', 'A03', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4833, 'ST-03-01-33-1', 'STORAGE', 'A03', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4834, 'ST-03-01-33-2', 'STORAGE', 'A03', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4835, 'ST-03-01-33-3', 'STORAGE', 'A03', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4836, 'ST-03-01-33-4', 'STORAGE', 'A03', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4837, 'ST-03-01-34-1', 'STORAGE', 'A03', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4838, 'ST-03-01-34-2', 'STORAGE', 'A03', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4839, 'ST-03-01-34-3', 'STORAGE', 'A03', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4840, 'ST-03-01-34-4', 'STORAGE', 'A03', 1, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4841, 'ST-03-01-35-1', 'STORAGE', 'A03', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4842, 'ST-03-01-35-2', 'STORAGE', 'A03', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4843, 'ST-03-01-35-3', 'STORAGE', 'A03', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4844, 'ST-03-01-35-4', 'STORAGE', 'A03', 1, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4845, 'ST-03-01-36-1', 'STORAGE', 'A03', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4846, 'ST-03-01-36-2', 'STORAGE', 'A03', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4847, 'ST-03-01-36-3', 'STORAGE', 'A03', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4848, 'ST-03-01-36-4', 'STORAGE', 'A03', 1, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4849, 'ST-03-01-37-1', 'STORAGE', 'A03', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4850, 'ST-03-01-37-2', 'STORAGE', 'A03', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4851, 'ST-03-01-37-3', 'STORAGE', 'A03', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4852, 'ST-03-01-37-4', 'STORAGE', 'A03', 1, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4853, 'ST-03-01-38-1', 'STORAGE', 'A03', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4854, 'ST-03-01-38-2', 'STORAGE', 'A03', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4855, 'ST-03-01-38-3', 'STORAGE', 'A03', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4856, 'ST-03-01-38-4', 'STORAGE', 'A03', 1, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4857, 'ST-03-01-39-1', 'STORAGE', 'A03', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4858, 'ST-03-01-39-2', 'STORAGE', 'A03', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4859, 'ST-03-01-39-3', 'STORAGE', 'A03', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4860, 'ST-03-01-39-4', 'STORAGE', 'A03', 1, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4861, 'ST-03-01-40-1', 'STORAGE', 'A03', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4862, 'ST-03-01-40-2', 'STORAGE', 'A03', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4863, 'ST-03-01-40-3', 'STORAGE', 'A03', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4864, 'ST-03-01-40-4', 'STORAGE', 'A03', 1, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4865, 'ST-03-01-41-1', 'STORAGE', 'A03', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4866, 'ST-03-01-41-2', 'STORAGE', 'A03', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4867, 'ST-03-01-41-3', 'STORAGE', 'A03', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4868, 'ST-03-01-41-4', 'STORAGE', 'A03', 1, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4869, 'ST-03-01-42-1', 'STORAGE', 'A03', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4870, 'ST-03-01-42-2', 'STORAGE', 'A03', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4871, 'ST-03-01-42-3', 'STORAGE', 'A03', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4872, 'ST-03-01-42-4', 'STORAGE', 'A03', 1, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4873, 'ST-03-01-43-1', 'STORAGE', 'A03', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4874, 'ST-03-01-43-2', 'STORAGE', 'A03', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4875, 'ST-03-01-43-3', 'STORAGE', 'A03', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4876, 'ST-03-01-43-4', 'STORAGE', 'A03', 1, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4877, 'ST-03-01-44-1', 'STORAGE', 'A03', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4878, 'ST-03-01-44-2', 'STORAGE', 'A03', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4879, 'ST-03-01-44-3', 'STORAGE', 'A03', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4880, 'ST-03-01-44-4', 'STORAGE', 'A03', 1, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4881, 'ST-03-01-45-1', 'STORAGE', 'A03', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4882, 'ST-03-01-45-2', 'STORAGE', 'A03', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4883, 'ST-03-01-45-3', 'STORAGE', 'A03', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4884, 'ST-03-01-45-4', 'STORAGE', 'A03', 1, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4885, 'ST-03-02-01-1', 'STORAGE', 'A03', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4886, 'ST-03-02-01-2', 'STORAGE', 'A03', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4887, 'ST-03-02-01-3', 'STORAGE', 'A03', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4888, 'ST-03-02-01-4', 'STORAGE', 'A03', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4889, 'ST-03-02-02-1', 'STORAGE', 'A03', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4890, 'ST-03-02-02-2', 'STORAGE', 'A03', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4891, 'ST-03-02-02-3', 'STORAGE', 'A03', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4892, 'ST-03-02-02-4', 'STORAGE', 'A03', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4893, 'ST-03-02-03-1', 'STORAGE', 'A03', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4894, 'ST-03-02-03-2', 'STORAGE', 'A03', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4895, 'ST-03-02-03-3', 'STORAGE', 'A03', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4896, 'ST-03-02-03-4', 'STORAGE', 'A03', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4897, 'ST-03-02-04-1', 'STORAGE', 'A03', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4898, 'ST-03-02-04-2', 'STORAGE', 'A03', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4899, 'ST-03-02-04-3', 'STORAGE', 'A03', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4900, 'ST-03-02-04-4', 'STORAGE', 'A03', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4901, 'ST-03-02-05-1', 'STORAGE', 'A03', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4902, 'ST-03-02-05-2', 'STORAGE', 'A03', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4903, 'ST-03-02-05-3', 'STORAGE', 'A03', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4904, 'ST-03-02-05-4', 'STORAGE', 'A03', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4905, 'ST-03-02-06-1', 'STORAGE', 'A03', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4906, 'ST-03-02-06-2', 'STORAGE', 'A03', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4907, 'ST-03-02-06-3', 'STORAGE', 'A03', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4908, 'ST-03-02-06-4', 'STORAGE', 'A03', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4909, 'ST-03-02-07-1', 'STORAGE', 'A03', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4910, 'ST-03-02-07-2', 'STORAGE', 'A03', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4911, 'ST-03-02-07-3', 'STORAGE', 'A03', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4912, 'ST-03-02-07-4', 'STORAGE', 'A03', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4913, 'ST-03-02-08-1', 'STORAGE', 'A03', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4914, 'ST-03-02-08-2', 'STORAGE', 'A03', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4915, 'ST-03-02-08-3', 'STORAGE', 'A03', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4916, 'ST-03-02-08-4', 'STORAGE', 'A03', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4917, 'ST-03-02-09-1', 'STORAGE', 'A03', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4918, 'ST-03-02-09-2', 'STORAGE', 'A03', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4919, 'ST-03-02-09-3', 'STORAGE', 'A03', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4920, 'ST-03-02-09-4', 'STORAGE', 'A03', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (4921, 'ST-03-02-10-1', 'STORAGE', 'A03', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4922, 'ST-03-02-10-2', 'STORAGE', 'A03', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4923, 'ST-03-02-10-3', 'STORAGE', 'A03', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4924, 'ST-03-02-10-4', 'STORAGE', 'A03', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4925, 'ST-03-02-11-1', 'STORAGE', 'A03', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4926, 'ST-03-02-11-2', 'STORAGE', 'A03', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4927, 'ST-03-02-11-3', 'STORAGE', 'A03', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4928, 'ST-03-02-11-4', 'STORAGE', 'A03', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4929, 'ST-03-02-12-1', 'STORAGE', 'A03', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4930, 'ST-03-02-12-2', 'STORAGE', 'A03', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4931, 'ST-03-02-12-3', 'STORAGE', 'A03', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4932, 'ST-03-02-12-4', 'STORAGE', 'A03', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4933, 'ST-03-02-13-1', 'STORAGE', 'A03', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4934, 'ST-03-02-13-2', 'STORAGE', 'A03', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4935, 'ST-03-02-13-3', 'STORAGE', 'A03', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4936, 'ST-03-02-13-4', 'STORAGE', 'A03', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4937, 'ST-03-02-14-1', 'STORAGE', 'A03', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4938, 'ST-03-02-14-2', 'STORAGE', 'A03', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4939, 'ST-03-02-14-3', 'STORAGE', 'A03', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4940, 'ST-03-02-14-4', 'STORAGE', 'A03', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4941, 'ST-03-02-15-1', 'STORAGE', 'A03', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4942, 'ST-03-02-15-2', 'STORAGE', 'A03', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4943, 'ST-03-02-15-3', 'STORAGE', 'A03', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4944, 'ST-03-02-15-4', 'STORAGE', 'A03', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4945, 'ST-03-02-16-1', 'STORAGE', 'A03', 2, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4946, 'ST-03-02-16-2', 'STORAGE', 'A03', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4947, 'ST-03-02-16-3', 'STORAGE', 'A03', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4948, 'ST-03-02-16-4', 'STORAGE', 'A03', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4949, 'ST-03-02-17-1', 'STORAGE', 'A03', 2, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4950, 'ST-03-02-17-2', 'STORAGE', 'A03', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4951, 'ST-03-02-17-3', 'STORAGE', 'A03', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4952, 'ST-03-02-17-4', 'STORAGE', 'A03', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4953, 'ST-03-02-18-1', 'STORAGE', 'A03', 2, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4954, 'ST-03-02-18-2', 'STORAGE', 'A03', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4955, 'ST-03-02-18-3', 'STORAGE', 'A03', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4956, 'ST-03-02-18-4', 'STORAGE', 'A03', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4957, 'ST-03-02-19-1', 'STORAGE', 'A03', 2, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4958, 'ST-03-02-19-2', 'STORAGE', 'A03', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4959, 'ST-03-02-19-3', 'STORAGE', 'A03', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4960, 'ST-03-02-19-4', 'STORAGE', 'A03', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4961, 'ST-03-02-20-1', 'STORAGE', 'A03', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4962, 'ST-03-02-20-2', 'STORAGE', 'A03', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4963, 'ST-03-02-20-3', 'STORAGE', 'A03', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4964, 'ST-03-02-20-4', 'STORAGE', 'A03', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4965, 'ST-03-02-21-1', 'STORAGE', 'A03', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4966, 'ST-03-02-21-2', 'STORAGE', 'A03', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4967, 'ST-03-02-21-3', 'STORAGE', 'A03', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4968, 'ST-03-02-21-4', 'STORAGE', 'A03', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4969, 'ST-03-02-22-1', 'STORAGE', 'A03', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4970, 'ST-03-02-22-2', 'STORAGE', 'A03', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4971, 'ST-03-02-22-3', 'STORAGE', 'A03', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4972, 'ST-03-02-22-4', 'STORAGE', 'A03', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4973, 'ST-03-02-23-1', 'STORAGE', 'A03', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4974, 'ST-03-02-23-2', 'STORAGE', 'A03', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4975, 'ST-03-02-23-3', 'STORAGE', 'A03', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4976, 'ST-03-02-23-4', 'STORAGE', 'A03', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4977, 'ST-03-02-24-1', 'STORAGE', 'A03', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4978, 'ST-03-02-24-2', 'STORAGE', 'A03', 2, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4979, 'ST-03-02-24-3', 'STORAGE', 'A03', 2, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4980, 'ST-03-02-24-4', 'STORAGE', 'A03', 2, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4981, 'ST-03-02-25-1', 'DOCK', 'A03', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4982, 'ST-03-02-25-2', 'STORAGE', 'A03', 2, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4983, 'ST-03-02-25-3', 'STORAGE', 'A03', 2, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4984, 'ST-03-02-25-4', 'STORAGE', 'A03', 2, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4985, 'ST-03-02-26-1', 'DOCK', 'A03', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4986, 'ST-03-02-26-2', 'STORAGE', 'A03', 2, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4987, 'ST-03-02-26-3', 'STORAGE', 'A03', 2, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4988, 'ST-03-02-26-4', 'STORAGE', 'A03', 2, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (4989, 'ST-03-02-27-1', 'STORAGE', 'A03', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4990, 'ST-03-02-27-2', 'STORAGE', 'A03', 2, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4991, 'ST-03-02-27-3', 'STORAGE', 'A03', 2, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4992, 'ST-03-02-27-4', 'STORAGE', 'A03', 2, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (4993, 'ST-03-02-28-1', 'STORAGE', 'A03', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4994, 'ST-03-02-28-2', 'STORAGE', 'A03', 2, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4995, 'ST-03-02-28-3', 'STORAGE', 'A03', 2, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4996, 'ST-03-02-28-4', 'STORAGE', 'A03', 2, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (4997, 'ST-03-02-29-1', 'STORAGE', 'A03', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4998, 'ST-03-02-29-2', 'STORAGE', 'A03', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (4999, 'ST-03-02-29-3', 'STORAGE', 'A03', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5000, 'ST-03-02-29-4', 'STORAGE', 'A03', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5001, 'ST-03-02-30-1', 'STORAGE', 'A03', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5002, 'ST-03-02-30-2', 'STORAGE', 'A03', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5003, 'ST-03-02-30-3', 'STORAGE', 'A03', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5004, 'ST-03-02-30-4', 'STORAGE', 'A03', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5005, 'ST-03-02-31-1', 'STORAGE', 'A03', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5006, 'ST-03-02-31-2', 'STORAGE', 'A03', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5007, 'ST-03-02-31-3', 'STORAGE', 'A03', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5008, 'ST-03-02-31-4', 'STORAGE', 'A03', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5009, 'ST-03-02-32-1', 'STORAGE', 'A03', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5010, 'ST-03-02-32-2', 'STORAGE', 'A03', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5011, 'ST-03-02-32-3', 'STORAGE', 'A03', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5012, 'ST-03-02-32-4', 'STORAGE', 'A03', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5013, 'ST-03-02-33-1', 'STORAGE', 'A03', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5014, 'ST-03-02-33-2', 'STORAGE', 'A03', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5015, 'ST-03-02-33-3', 'STORAGE', 'A03', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5016, 'ST-03-02-33-4', 'STORAGE', 'A03', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5017, 'ST-03-02-34-1', 'STORAGE', 'A03', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5018, 'ST-03-02-34-2', 'STORAGE', 'A03', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5019, 'ST-03-02-34-3', 'STORAGE', 'A03', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5020, 'ST-03-02-34-4', 'STORAGE', 'A03', 2, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5021, 'ST-03-02-35-1', 'STORAGE', 'A03', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5022, 'ST-03-02-35-2', 'STORAGE', 'A03', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5023, 'ST-03-02-35-3', 'STORAGE', 'A03', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5024, 'ST-03-02-35-4', 'STORAGE', 'A03', 2, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5025, 'ST-03-02-36-1', 'STORAGE', 'A03', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5026, 'ST-03-02-36-2', 'STORAGE', 'A03', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5027, 'ST-03-02-36-3', 'STORAGE', 'A03', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5028, 'ST-03-02-36-4', 'STORAGE', 'A03', 2, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5029, 'ST-03-02-37-1', 'STORAGE', 'A03', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5030, 'ST-03-02-37-2', 'STORAGE', 'A03', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5031, 'ST-03-02-37-3', 'STORAGE', 'A03', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5032, 'ST-03-02-37-4', 'STORAGE', 'A03', 2, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5033, 'ST-03-02-38-1', 'STORAGE', 'A03', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5034, 'ST-03-02-38-2', 'STORAGE', 'A03', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5035, 'ST-03-02-38-3', 'STORAGE', 'A03', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5036, 'ST-03-02-38-4', 'STORAGE', 'A03', 2, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5037, 'ST-03-02-39-1', 'STORAGE', 'A03', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5038, 'ST-03-02-39-2', 'STORAGE', 'A03', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5039, 'ST-03-02-39-3', 'STORAGE', 'A03', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5040, 'ST-03-02-39-4', 'STORAGE', 'A03', 2, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5041, 'ST-03-02-40-1', 'STORAGE', 'A03', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5042, 'ST-03-02-40-2', 'STORAGE', 'A03', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5043, 'ST-03-02-40-3', 'STORAGE', 'A03', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5044, 'ST-03-02-40-4', 'STORAGE', 'A03', 2, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5045, 'ST-03-02-41-1', 'STORAGE', 'A03', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5046, 'ST-03-02-41-2', 'STORAGE', 'A03', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5047, 'ST-03-02-41-3', 'STORAGE', 'A03', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5048, 'ST-03-02-41-4', 'STORAGE', 'A03', 2, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5049, 'ST-03-02-42-1', 'STORAGE', 'A03', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5050, 'ST-03-02-42-2', 'STORAGE', 'A03', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5051, 'ST-03-02-42-3', 'STORAGE', 'A03', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5052, 'ST-03-02-42-4', 'STORAGE', 'A03', 2, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5053, 'ST-03-02-43-1', 'STORAGE', 'A03', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5054, 'ST-03-02-43-2', 'STORAGE', 'A03', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5055, 'ST-03-02-43-3', 'STORAGE', 'A03', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5056, 'ST-03-02-43-4', 'STORAGE', 'A03', 2, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5057, 'ST-03-02-44-1', 'STORAGE', 'A03', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5058, 'ST-03-02-44-2', 'STORAGE', 'A03', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5059, 'ST-03-02-44-3', 'STORAGE', 'A03', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5060, 'ST-03-02-44-4', 'STORAGE', 'A03', 2, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5061, 'ST-03-02-45-1', 'STORAGE', 'A03', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5062, 'ST-03-02-45-2', 'STORAGE', 'A03', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5063, 'ST-03-02-45-3', 'STORAGE', 'A03', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5064, 'ST-03-02-45-4', 'STORAGE', 'A03', 2, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5065, 'ST-04-01-01-1', 'STORAGE', 'A04', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5066, 'ST-04-01-01-2', 'STORAGE', 'A04', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5067, 'ST-04-01-01-3', 'STORAGE', 'A04', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5068, 'ST-04-01-01-4', 'STORAGE', 'A04', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5069, 'ST-04-01-02-1', 'STORAGE', 'A04', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5070, 'ST-04-01-02-2', 'STORAGE', 'A04', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5071, 'ST-04-01-02-3', 'STORAGE', 'A04', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5072, 'ST-04-01-02-4', 'STORAGE', 'A04', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5073, 'ST-04-01-03-1', 'STORAGE', 'A04', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5074, 'ST-04-01-03-2', 'STORAGE', 'A04', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5075, 'ST-04-01-03-3', 'STORAGE', 'A04', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5076, 'ST-04-01-03-4', 'STORAGE', 'A04', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5077, 'ST-04-01-04-1', 'STORAGE', 'A04', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5078, 'ST-04-01-04-2', 'STORAGE', 'A04', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5079, 'ST-04-01-04-3', 'STORAGE', 'A04', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5080, 'ST-04-01-04-4', 'STORAGE', 'A04', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5081, 'ST-04-01-05-1', 'STORAGE', 'A04', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5082, 'ST-04-01-05-2', 'STORAGE', 'A04', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5083, 'ST-04-01-05-3', 'STORAGE', 'A04', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5084, 'ST-04-01-05-4', 'STORAGE', 'A04', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5085, 'ST-04-01-06-1', 'STORAGE', 'A04', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5086, 'ST-04-01-06-2', 'STORAGE', 'A04', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5087, 'ST-04-01-06-3', 'STORAGE', 'A04', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5088, 'ST-04-01-06-4', 'STORAGE', 'A04', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5089, 'ST-04-01-07-1', 'STORAGE', 'A04', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5090, 'ST-04-01-07-2', 'STORAGE', 'A04', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5091, 'ST-04-01-07-3', 'STORAGE', 'A04', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5092, 'ST-04-01-07-4', 'STORAGE', 'A04', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5093, 'ST-04-01-08-1', 'STORAGE', 'A04', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5094, 'ST-04-01-08-2', 'STORAGE', 'A04', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5095, 'ST-04-01-08-3', 'STORAGE', 'A04', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5096, 'ST-04-01-08-4', 'STORAGE', 'A04', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5097, 'ST-04-01-09-1', 'STORAGE', 'A04', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5098, 'ST-04-01-09-2', 'STORAGE', 'A04', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5099, 'ST-04-01-09-3', 'STORAGE', 'A04', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5100, 'ST-04-01-09-4', 'STORAGE', 'A04', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5101, 'ST-04-01-10-1', 'STORAGE', 'A04', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5102, 'ST-04-01-10-2', 'STORAGE', 'A04', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5103, 'ST-04-01-10-3', 'STORAGE', 'A04', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5104, 'ST-04-01-10-4', 'STORAGE', 'A04', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5105, 'ST-04-01-11-1', 'STORAGE', 'A04', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5106, 'ST-04-01-11-2', 'STORAGE', 'A04', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5107, 'ST-04-01-11-3', 'STORAGE', 'A04', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5108, 'ST-04-01-11-4', 'STORAGE', 'A04', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5109, 'ST-04-01-12-1', 'STORAGE', 'A04', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5110, 'ST-04-01-12-2', 'STORAGE', 'A04', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5111, 'ST-04-01-12-3', 'STORAGE', 'A04', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5112, 'ST-04-01-12-4', 'STORAGE', 'A04', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5113, 'ST-04-01-13-1', 'STORAGE', 'A04', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5114, 'ST-04-01-13-2', 'STORAGE', 'A04', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5115, 'ST-04-01-13-3', 'STORAGE', 'A04', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5116, 'ST-04-01-13-4', 'STORAGE', 'A04', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5117, 'ST-04-01-14-1', 'STORAGE', 'A04', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5118, 'ST-04-01-14-2', 'STORAGE', 'A04', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5119, 'ST-04-01-14-3', 'STORAGE', 'A04', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5120, 'ST-04-01-14-4', 'STORAGE', 'A04', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5121, 'ST-04-01-15-1', 'STORAGE', 'A04', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5122, 'ST-04-01-15-2', 'STORAGE', 'A04', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5123, 'ST-04-01-15-3', 'STORAGE', 'A04', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5124, 'ST-04-01-15-4', 'STORAGE', 'A04', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5125, 'ST-04-01-16-1', 'STORAGE', 'A04', 1, 16, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5126, 'ST-04-01-16-2', 'STORAGE', 'A04', 1, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5127, 'ST-04-01-16-3', 'STORAGE', 'A04', 1, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5128, 'ST-04-01-16-4', 'STORAGE', 'A04', 1, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5129, 'ST-04-01-17-1', 'STORAGE', 'A04', 1, 17, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5130, 'ST-04-01-17-2', 'STORAGE', 'A04', 1, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5131, 'ST-04-01-17-3', 'STORAGE', 'A04', 1, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5132, 'ST-04-01-17-4', 'STORAGE', 'A04', 1, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5133, 'ST-04-01-18-1', 'STORAGE', 'A04', 1, 18, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5134, 'ST-04-01-18-2', 'STORAGE', 'A04', 1, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5135, 'ST-04-01-18-3', 'STORAGE', 'A04', 1, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5136, 'ST-04-01-18-4', 'STORAGE', 'A04', 1, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5137, 'ST-04-01-19-1', 'STORAGE', 'A04', 1, 19, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5138, 'ST-04-01-19-2', 'STORAGE', 'A04', 1, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5139, 'ST-04-01-19-3', 'STORAGE', 'A04', 1, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5140, 'ST-04-01-19-4', 'STORAGE', 'A04', 1, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5141, 'ST-04-01-20-1', 'STORAGE', 'A04', 1, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5142, 'ST-04-01-20-2', 'STORAGE', 'A04', 1, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5143, 'ST-04-01-20-3', 'STORAGE', 'A04', 1, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5144, 'ST-04-01-20-4', 'STORAGE', 'A04', 1, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5145, 'ST-04-01-21-1', 'STORAGE', 'A04', 1, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5146, 'ST-04-01-21-2', 'STORAGE', 'A04', 1, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5147, 'ST-04-01-21-3', 'STORAGE', 'A04', 1, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5148, 'ST-04-01-21-4', 'STORAGE', 'A04', 1, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5149, 'ST-04-01-22-1', 'STORAGE', 'A04', 1, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5150, 'ST-04-01-22-2', 'STORAGE', 'A04', 1, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5151, 'ST-04-01-22-3', 'STORAGE', 'A04', 1, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5152, 'ST-04-01-22-4', 'STORAGE', 'A04', 1, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5153, 'ST-04-01-23-1', 'STORAGE', 'A04', 1, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5154, 'ST-04-01-23-2', 'STORAGE', 'A04', 1, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5155, 'ST-04-01-23-3', 'STORAGE', 'A04', 1, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5156, 'ST-04-01-23-4', 'STORAGE', 'A04', 1, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5157, 'ST-04-01-24-1', 'STORAGE', 'A04', 1, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5158, 'ST-04-01-24-2', 'STORAGE', 'A04', 1, 24, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5159, 'ST-04-01-24-3', 'STORAGE', 'A04', 1, 24, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5160, 'ST-04-01-24-4', 'STORAGE', 'A04', 1, 24, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5161, 'ST-04-01-25-1', 'DOCK', 'A04', 1, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5162, 'ST-04-01-25-2', 'STORAGE', 'A04', 1, 25, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5163, 'ST-04-01-25-3', 'STORAGE', 'A04', 1, 25, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5164, 'ST-04-01-25-4', 'STORAGE', 'A04', 1, 25, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5165, 'ST-04-01-26-1', 'DOCK', 'A04', 1, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5166, 'ST-04-01-26-2', 'STORAGE', 'A04', 1, 26, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5167, 'ST-04-01-26-3', 'STORAGE', 'A04', 1, 26, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5168, 'ST-04-01-26-4', 'STORAGE', 'A04', 1, 26, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5169, 'ST-04-01-27-1', 'STORAGE', 'A04', 1, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5170, 'ST-04-01-27-2', 'STORAGE', 'A04', 1, 27, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5171, 'ST-04-01-27-3', 'STORAGE', 'A04', 1, 27, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5172, 'ST-04-01-27-4', 'STORAGE', 'A04', 1, 27, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5173, 'ST-04-01-28-1', 'STORAGE', 'A04', 1, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5174, 'ST-04-01-28-2', 'STORAGE', 'A04', 1, 28, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5175, 'ST-04-01-28-3', 'STORAGE', 'A04', 1, 28, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5176, 'ST-04-01-28-4', 'STORAGE', 'A04', 1, 28, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5177, 'ST-04-01-29-1', 'STORAGE', 'A04', 1, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5178, 'ST-04-01-29-2', 'STORAGE', 'A04', 1, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5179, 'ST-04-01-29-3', 'STORAGE', 'A04', 1, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5180, 'ST-04-01-29-4', 'STORAGE', 'A04', 1, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5181, 'ST-04-01-30-1', 'STORAGE', 'A04', 1, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5182, 'ST-04-01-30-2', 'STORAGE', 'A04', 1, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5183, 'ST-04-01-30-3', 'STORAGE', 'A04', 1, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5184, 'ST-04-01-30-4', 'STORAGE', 'A04', 1, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5185, 'ST-04-01-31-1', 'STORAGE', 'A04', 1, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5186, 'ST-04-01-31-2', 'STORAGE', 'A04', 1, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5187, 'ST-04-01-31-3', 'STORAGE', 'A04', 1, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5188, 'ST-04-01-31-4', 'STORAGE', 'A04', 1, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5189, 'ST-04-01-32-1', 'STORAGE', 'A04', 1, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5190, 'ST-04-01-32-2', 'STORAGE', 'A04', 1, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5191, 'ST-04-01-32-3', 'STORAGE', 'A04', 1, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5192, 'ST-04-01-32-4', 'STORAGE', 'A04', 1, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5193, 'ST-04-01-33-1', 'STORAGE', 'A04', 1, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5194, 'ST-04-01-33-2', 'STORAGE', 'A04', 1, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5195, 'ST-04-01-33-3', 'STORAGE', 'A04', 1, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5196, 'ST-04-01-33-4', 'STORAGE', 'A04', 1, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5197, 'ST-04-01-34-1', 'STORAGE', 'A04', 1, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5198, 'ST-04-01-34-2', 'STORAGE', 'A04', 1, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5199, 'ST-04-01-34-3', 'STORAGE', 'A04', 1, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5200, 'ST-04-01-34-4', 'STORAGE', 'A04', 1, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5201, 'ST-04-01-35-1', 'STORAGE', 'A04', 1, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5202, 'ST-04-01-35-2', 'STORAGE', 'A04', 1, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5203, 'ST-04-01-35-3', 'STORAGE', 'A04', 1, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5204, 'ST-04-01-35-4', 'STORAGE', 'A04', 1, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5205, 'ST-04-01-36-1', 'STORAGE', 'A04', 1, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5206, 'ST-04-01-36-2', 'STORAGE', 'A04', 1, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5207, 'ST-04-01-36-3', 'STORAGE', 'A04', 1, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5208, 'ST-04-01-36-4', 'STORAGE', 'A04', 1, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5209, 'ST-04-01-37-1', 'STORAGE', 'A04', 1, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5210, 'ST-04-01-37-2', 'STORAGE', 'A04', 1, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5211, 'ST-04-01-37-3', 'STORAGE', 'A04', 1, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5212, 'ST-04-01-37-4', 'STORAGE', 'A04', 1, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5213, 'ST-04-01-38-1', 'STORAGE', 'A04', 1, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5214, 'ST-04-01-38-2', 'STORAGE', 'A04', 1, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5215, 'ST-04-01-38-3', 'STORAGE', 'A04', 1, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5216, 'ST-04-01-38-4', 'STORAGE', 'A04', 1, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5217, 'ST-04-01-39-1', 'STORAGE', 'A04', 1, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5218, 'ST-04-01-39-2', 'STORAGE', 'A04', 1, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5219, 'ST-04-01-39-3', 'STORAGE', 'A04', 1, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5220, 'ST-04-01-39-4', 'STORAGE', 'A04', 1, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5221, 'ST-04-01-40-1', 'STORAGE', 'A04', 1, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5222, 'ST-04-01-40-2', 'STORAGE', 'A04', 1, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5223, 'ST-04-01-40-3', 'STORAGE', 'A04', 1, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5224, 'ST-04-01-40-4', 'STORAGE', 'A04', 1, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5225, 'ST-04-01-41-1', 'STORAGE', 'A04', 1, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5226, 'ST-04-01-41-2', 'STORAGE', 'A04', 1, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5227, 'ST-04-01-41-3', 'STORAGE', 'A04', 1, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5228, 'ST-04-01-41-4', 'STORAGE', 'A04', 1, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5229, 'ST-04-01-42-1', 'STORAGE', 'A04', 1, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5230, 'ST-04-01-42-2', 'STORAGE', 'A04', 1, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5231, 'ST-04-01-42-3', 'STORAGE', 'A04', 1, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5232, 'ST-04-01-42-4', 'STORAGE', 'A04', 1, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5233, 'ST-04-01-43-1', 'STORAGE', 'A04', 1, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5234, 'ST-04-01-43-2', 'STORAGE', 'A04', 1, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5235, 'ST-04-01-43-3', 'STORAGE', 'A04', 1, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5236, 'ST-04-01-43-4', 'STORAGE', 'A04', 1, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5237, 'ST-04-01-44-1', 'STORAGE', 'A04', 1, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5238, 'ST-04-01-44-2', 'STORAGE', 'A04', 1, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5239, 'ST-04-01-44-3', 'STORAGE', 'A04', 1, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5240, 'ST-04-01-44-4', 'STORAGE', 'A04', 1, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5241, 'ST-04-01-45-1', 'STORAGE', 'A04', 1, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5242, 'ST-04-01-45-2', 'STORAGE', 'A04', 1, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5243, 'ST-04-01-45-3', 'STORAGE', 'A04', 1, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5244, 'ST-04-01-45-4', 'STORAGE', 'A04', 1, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5245, 'ST-04-02-01-1', 'STORAGE', 'A04', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5246, 'ST-04-02-01-2', 'STORAGE', 'A04', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5247, 'ST-04-02-01-3', 'STORAGE', 'A04', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5248, 'ST-04-02-01-4', 'STORAGE', 'A04', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5249, 'ST-04-02-02-1', 'STORAGE', 'A04', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5250, 'ST-04-02-02-2', 'STORAGE', 'A04', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5251, 'ST-04-02-02-3', 'STORAGE', 'A04', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5252, 'ST-04-02-02-4', 'STORAGE', 'A04', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5253, 'ST-04-02-03-1', 'STORAGE', 'A04', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5254, 'ST-04-02-03-2', 'STORAGE', 'A04', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5255, 'ST-04-02-03-3', 'STORAGE', 'A04', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5256, 'ST-04-02-03-4', 'STORAGE', 'A04', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5257, 'ST-04-02-04-1', 'STORAGE', 'A04', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5258, 'ST-04-02-04-2', 'STORAGE', 'A04', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5259, 'ST-04-02-04-3', 'STORAGE', 'A04', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5260, 'ST-04-02-04-4', 'STORAGE', 'A04', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5261, 'ST-04-02-05-1', 'STORAGE', 'A04', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5262, 'ST-04-02-05-2', 'STORAGE', 'A04', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5263, 'ST-04-02-05-3', 'STORAGE', 'A04', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5264, 'ST-04-02-05-4', 'STORAGE', 'A04', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5265, 'ST-04-02-06-1', 'STORAGE', 'A04', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5266, 'ST-04-02-06-2', 'STORAGE', 'A04', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5267, 'ST-04-02-06-3', 'STORAGE', 'A04', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5268, 'ST-04-02-06-4', 'STORAGE', 'A04', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5269, 'ST-04-02-07-1', 'STORAGE', 'A04', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5270, 'ST-04-02-07-2', 'STORAGE', 'A04', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5271, 'ST-04-02-07-3', 'STORAGE', 'A04', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5272, 'ST-04-02-07-4', 'STORAGE', 'A04', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5273, 'ST-04-02-08-1', 'STORAGE', 'A04', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5274, 'ST-04-02-08-2', 'STORAGE', 'A04', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5275, 'ST-04-02-08-3', 'STORAGE', 'A04', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5276, 'ST-04-02-08-4', 'STORAGE', 'A04', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5277, 'ST-04-02-09-1', 'STORAGE', 'A04', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5278, 'ST-04-02-09-2', 'STORAGE', 'A04', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5279, 'ST-04-02-09-3', 'STORAGE', 'A04', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5280, 'ST-04-02-09-4', 'STORAGE', 'A04', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5281, 'ST-04-02-10-1', 'STORAGE', 'A04', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5282, 'ST-04-02-10-2', 'STORAGE', 'A04', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5283, 'ST-04-02-10-3', 'STORAGE', 'A04', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5284, 'ST-04-02-10-4', 'STORAGE', 'A04', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5285, 'ST-04-02-11-1', 'STORAGE', 'A04', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5286, 'ST-04-02-11-2', 'STORAGE', 'A04', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5287, 'ST-04-02-11-3', 'STORAGE', 'A04', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5288, 'ST-04-02-11-4', 'STORAGE', 'A04', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5289, 'ST-04-02-12-1', 'STORAGE', 'A04', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5290, 'ST-04-02-12-2', 'STORAGE', 'A04', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5291, 'ST-04-02-12-3', 'STORAGE', 'A04', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5292, 'ST-04-02-12-4', 'STORAGE', 'A04', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5293, 'ST-04-02-13-1', 'STORAGE', 'A04', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5294, 'ST-04-02-13-2', 'STORAGE', 'A04', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5295, 'ST-04-02-13-3', 'STORAGE', 'A04', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5296, 'ST-04-02-13-4', 'STORAGE', 'A04', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5297, 'ST-04-02-14-1', 'STORAGE', 'A04', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5298, 'ST-04-02-14-2', 'STORAGE', 'A04', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5299, 'ST-04-02-14-3', 'STORAGE', 'A04', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5300, 'ST-04-02-14-4', 'STORAGE', 'A04', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5301, 'ST-04-02-15-1', 'STORAGE', 'A04', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5302, 'ST-04-02-15-2', 'STORAGE', 'A04', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5303, 'ST-04-02-15-3', 'STORAGE', 'A04', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5304, 'ST-04-02-15-4', 'STORAGE', 'A04', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5305, 'ST-04-02-16-1', 'OUTBOUND_RACK_BUFFER', 'A04', 2, 16, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5306, 'ST-04-02-16-2', 'STORAGE', 'A04', 2, 16, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5307, 'ST-04-02-16-3', 'STORAGE', 'A04', 2, 16, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5308, 'ST-04-02-16-4', 'STORAGE', 'A04', 2, 16, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5309, 'ST-04-02-17-1', 'OUTBOUND_RACK_BUFFER', 'A04', 2, 17, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5310, 'ST-04-02-17-2', 'STORAGE', 'A04', 2, 17, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5311, 'ST-04-02-17-3', 'STORAGE', 'A04', 2, 17, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5312, 'ST-04-02-17-4', 'STORAGE', 'A04', 2, 17, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5313, 'ST-04-02-18-1', 'OUTBOUND_RACK_BUFFER', 'A04', 2, 18, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5314, 'ST-04-02-18-2', 'STORAGE', 'A04', 2, 18, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5315, 'ST-04-02-18-3', 'STORAGE', 'A04', 2, 18, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5316, 'ST-04-02-18-4', 'STORAGE', 'A04', 2, 18, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5317, 'ST-04-02-19-1', 'OUTBOUND_RACK_BUFFER', 'A04', 2, 19, 1, 'HAS_RACK', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5318, 'ST-04-02-19-2', 'STORAGE', 'A04', 2, 19, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5319, 'ST-04-02-19-3', 'STORAGE', 'A04', 2, 19, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5320, 'ST-04-02-19-4', 'STORAGE', 'A04', 2, 19, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5321, 'ST-04-02-20-1', 'OUTBOUND_BUFFER', 'A04', 2, 20, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5322, 'ST-04-02-20-2', 'STORAGE', 'A04', 2, 20, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5323, 'ST-04-02-20-3', 'STORAGE', 'A04', 2, 20, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5324, 'ST-04-02-20-4', 'STORAGE', 'A04', 2, 20, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5325, 'ST-04-02-21-1', 'OUTBOUND_BUFFER', 'A04', 2, 21, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5326, 'ST-04-02-21-2', 'STORAGE', 'A04', 2, 21, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5327, 'ST-04-02-21-3', 'STORAGE', 'A04', 2, 21, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5328, 'ST-04-02-21-4', 'STORAGE', 'A04', 2, 21, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5329, 'ST-04-02-22-1', 'OUTBOUND_BUFFER', 'A04', 2, 22, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5330, 'ST-04-02-22-2', 'STORAGE', 'A04', 2, 22, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5331, 'ST-04-02-22-3', 'STORAGE', 'A04', 2, 22, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5332, 'ST-04-02-22-4', 'STORAGE', 'A04', 2, 22, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5333, 'ST-04-02-23-1', 'OUTBOUND_BUFFER', 'A04', 2, 23, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5334, 'ST-04-02-23-2', 'STORAGE', 'A04', 2, 23, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5335, 'ST-04-02-23-3', 'STORAGE', 'A04', 2, 23, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5336, 'ST-04-02-23-4', 'STORAGE', 'A04', 2, 23, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5337, 'ST-04-02-24-1', 'INBOUND_BUFFER', 'A04', 2, 24, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5341, 'ST-04-02-25-1', 'INBOUND_BUFFER', 'A04', 2, 25, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5345, 'ST-04-02-26-1', 'INBOUND_BUFFER', 'A04', 2, 26, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5349, 'ST-04-02-27-1', 'INBOUND_BUFFER', 'A04', 2, 27, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5353, 'ST-04-02-28-1', 'INBOUND_BUFFER', 'A04', 2, 28, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5357, 'ST-04-02-29-1', 'STORAGE', 'A04', 2, 29, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5358, 'ST-04-02-29-2', 'STORAGE', 'A04', 2, 29, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5359, 'ST-04-02-29-3', 'STORAGE', 'A04', 2, 29, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5360, 'ST-04-02-29-4', 'STORAGE', 'A04', 2, 29, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5361, 'ST-04-02-30-1', 'STORAGE', 'A04', 2, 30, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5362, 'ST-04-02-30-2', 'STORAGE', 'A04', 2, 30, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5363, 'ST-04-02-30-3', 'STORAGE', 'A04', 2, 30, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5364, 'ST-04-02-30-4', 'STORAGE', 'A04', 2, 30, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5365, 'ST-04-02-31-1', 'STORAGE', 'A04', 2, 31, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5366, 'ST-04-02-31-2', 'STORAGE', 'A04', 2, 31, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5367, 'ST-04-02-31-3', 'STORAGE', 'A04', 2, 31, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5368, 'ST-04-02-31-4', 'STORAGE', 'A04', 2, 31, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5369, 'ST-04-02-32-1', 'STORAGE', 'A04', 2, 32, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5370, 'ST-04-02-32-2', 'STORAGE', 'A04', 2, 32, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5371, 'ST-04-02-32-3', 'STORAGE', 'A04', 2, 32, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5372, 'ST-04-02-32-4', 'STORAGE', 'A04', 2, 32, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5373, 'ST-04-02-33-1', 'STORAGE', 'A04', 2, 33, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5374, 'ST-04-02-33-2', 'STORAGE', 'A04', 2, 33, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5375, 'ST-04-02-33-3', 'STORAGE', 'A04', 2, 33, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5376, 'ST-04-02-33-4', 'STORAGE', 'A04', 2, 33, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5377, 'ST-04-02-34-1', 'STORAGE', 'A04', 2, 34, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5378, 'ST-04-02-34-2', 'STORAGE', 'A04', 2, 34, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5379, 'ST-04-02-34-3', 'STORAGE', 'A04', 2, 34, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5380, 'ST-04-02-34-4', 'STORAGE', 'A04', 2, 34, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5381, 'ST-04-02-35-1', 'STORAGE', 'A04', 2, 35, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5382, 'ST-04-02-35-2', 'STORAGE', 'A04', 2, 35, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5383, 'ST-04-02-35-3', 'STORAGE', 'A04', 2, 35, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5384, 'ST-04-02-35-4', 'STORAGE', 'A04', 2, 35, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5385, 'ST-04-02-36-1', 'STORAGE', 'A04', 2, 36, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5386, 'ST-04-02-36-2', 'STORAGE', 'A04', 2, 36, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5387, 'ST-04-02-36-3', 'STORAGE', 'A04', 2, 36, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5388, 'ST-04-02-36-4', 'STORAGE', 'A04', 2, 36, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5389, 'ST-04-02-37-1', 'STORAGE', 'A04', 2, 37, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5390, 'ST-04-02-37-2', 'STORAGE', 'A04', 2, 37, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5391, 'ST-04-02-37-3', 'STORAGE', 'A04', 2, 37, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5392, 'ST-04-02-37-4', 'STORAGE', 'A04', 2, 37, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5393, 'ST-04-02-38-1', 'STORAGE', 'A04', 2, 38, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5394, 'ST-04-02-38-2', 'STORAGE', 'A04', 2, 38, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5395, 'ST-04-02-38-3', 'STORAGE', 'A04', 2, 38, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5396, 'ST-04-02-38-4', 'STORAGE', 'A04', 2, 38, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5397, 'ST-04-02-39-1', 'STORAGE', 'A04', 2, 39, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5398, 'ST-04-02-39-2', 'STORAGE', 'A04', 2, 39, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5399, 'ST-04-02-39-3', 'STORAGE', 'A04', 2, 39, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5400, 'ST-04-02-39-4', 'STORAGE', 'A04', 2, 39, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5401, 'ST-04-02-40-1', 'STORAGE', 'A04', 2, 40, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5402, 'ST-04-02-40-2', 'STORAGE', 'A04', 2, 40, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5403, 'ST-04-02-40-3', 'STORAGE', 'A04', 2, 40, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5404, 'ST-04-02-40-4', 'STORAGE', 'A04', 2, 40, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5405, 'ST-04-02-41-1', 'STORAGE', 'A04', 2, 41, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5406, 'ST-04-02-41-2', 'STORAGE', 'A04', 2, 41, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5407, 'ST-04-02-41-3', 'STORAGE', 'A04', 2, 41, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5408, 'ST-04-02-41-4', 'STORAGE', 'A04', 2, 41, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5409, 'ST-04-02-42-1', 'STORAGE', 'A04', 2, 42, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5410, 'ST-04-02-42-2', 'STORAGE', 'A04', 2, 42, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5411, 'ST-04-02-42-3', 'STORAGE', 'A04', 2, 42, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5412, 'ST-04-02-42-4', 'STORAGE', 'A04', 2, 42, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5413, 'ST-04-02-43-1', 'STORAGE', 'A04', 2, 43, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5414, 'ST-04-02-43-2', 'STORAGE', 'A04', 2, 43, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5415, 'ST-04-02-43-3', 'STORAGE', 'A04', 2, 43, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5416, 'ST-04-02-43-4', 'STORAGE', 'A04', 2, 43, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5417, 'ST-04-02-44-1', 'STORAGE', 'A04', 2, 44, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5418, 'ST-04-02-44-2', 'STORAGE', 'A04', 2, 44, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5419, 'ST-04-02-44-3', 'STORAGE', 'A04', 2, 44, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5420, 'ST-04-02-44-4', 'STORAGE', 'A04', 2, 44, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5421, 'ST-04-02-45-1', 'STORAGE', 'A04', 2, 45, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5422, 'ST-04-02-45-2', 'STORAGE', 'A04', 2, 45, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5423, 'ST-04-02-45-3', 'STORAGE', 'A04', 2, 45, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5424, 'ST-04-02-45-4', 'STORAGE', 'A04', 2, 45, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:40:35', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5425, 'ST-05-01-01-1', 'STORAGE', 'A05', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5426, 'ST-05-01-01-2', 'STORAGE', 'A05', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5427, 'ST-05-01-01-3', 'STORAGE', 'A05', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5428, 'ST-05-01-01-4', 'STORAGE', 'A05', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5429, 'ST-05-01-02-1', 'STORAGE', 'A05', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5430, 'ST-05-01-02-2', 'STORAGE', 'A05', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5431, 'ST-05-01-02-3', 'STORAGE', 'A05', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5432, 'ST-05-01-02-4', 'STORAGE', 'A05', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5433, 'ST-05-01-03-1', 'STORAGE', 'A05', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5434, 'ST-05-01-03-2', 'STORAGE', 'A05', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5435, 'ST-05-01-03-3', 'STORAGE', 'A05', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5436, 'ST-05-01-03-4', 'STORAGE', 'A05', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5437, 'ST-05-01-04-1', 'STORAGE', 'A05', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5438, 'ST-05-01-04-2', 'STORAGE', 'A05', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5439, 'ST-05-01-04-3', 'STORAGE', 'A05', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5440, 'ST-05-01-04-4', 'STORAGE', 'A05', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5441, 'ST-05-01-05-1', 'STORAGE', 'A05', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5442, 'ST-05-01-05-2', 'STORAGE', 'A05', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5443, 'ST-05-01-05-3', 'STORAGE', 'A05', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5444, 'ST-05-01-05-4', 'STORAGE', 'A05', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5445, 'ST-05-01-06-1', 'STORAGE', 'A05', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5446, 'ST-05-01-06-2', 'STORAGE', 'A05', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5447, 'ST-05-01-06-3', 'STORAGE', 'A05', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5448, 'ST-05-01-06-4', 'STORAGE', 'A05', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5449, 'ST-05-01-07-1', 'STORAGE', 'A05', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5450, 'ST-05-01-07-2', 'STORAGE', 'A05', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5451, 'ST-05-01-07-3', 'STORAGE', 'A05', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5452, 'ST-05-01-07-4', 'STORAGE', 'A05', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5453, 'ST-05-01-08-1', 'STORAGE', 'A05', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5454, 'ST-05-01-08-2', 'STORAGE', 'A05', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5455, 'ST-05-01-08-3', 'STORAGE', 'A05', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5456, 'ST-05-01-08-4', 'STORAGE', 'A05', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5457, 'ST-05-01-09-1', 'STORAGE', 'A05', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5458, 'ST-05-01-09-2', 'STORAGE', 'A05', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5459, 'ST-05-01-09-3', 'STORAGE', 'A05', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5460, 'ST-05-01-09-4', 'STORAGE', 'A05', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5461, 'ST-05-01-10-1', 'STORAGE', 'A05', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5462, 'ST-05-01-10-2', 'STORAGE', 'A05', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5463, 'ST-05-01-10-3', 'STORAGE', 'A05', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5464, 'ST-05-01-10-4', 'STORAGE', 'A05', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5465, 'ST-05-01-11-1', 'STORAGE', 'A05', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5466, 'ST-05-01-11-2', 'STORAGE', 'A05', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5467, 'ST-05-01-11-3', 'STORAGE', 'A05', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5468, 'ST-05-01-11-4', 'STORAGE', 'A05', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5469, 'ST-05-01-12-1', 'STORAGE', 'A05', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5470, 'ST-05-01-12-2', 'STORAGE', 'A05', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5471, 'ST-05-01-12-3', 'STORAGE', 'A05', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5472, 'ST-05-01-12-4', 'STORAGE', 'A05', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5473, 'ST-05-01-13-1', 'STORAGE', 'A05', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5474, 'ST-05-01-13-2', 'STORAGE', 'A05', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5475, 'ST-05-01-13-3', 'STORAGE', 'A05', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5476, 'ST-05-01-13-4', 'STORAGE', 'A05', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5477, 'ST-05-01-14-1', 'STORAGE', 'A05', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5478, 'ST-05-01-14-2', 'STORAGE', 'A05', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5479, 'ST-05-01-14-3', 'STORAGE', 'A05', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5480, 'ST-05-01-14-4', 'STORAGE', 'A05', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5481, 'ST-05-01-15-1', 'STORAGE', 'A05', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5482, 'ST-05-01-15-2', 'STORAGE', 'A05', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5483, 'ST-05-01-15-3', 'STORAGE', 'A05', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5484, 'ST-05-01-15-4', 'STORAGE', 'A05', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5485, 'ST-05-02-01-1', 'STORAGE', 'A05', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5486, 'ST-05-02-01-2', 'STORAGE', 'A05', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5487, 'ST-05-02-01-3', 'STORAGE', 'A05', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5488, 'ST-05-02-01-4', 'STORAGE', 'A05', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5489, 'ST-05-02-02-1', 'STORAGE', 'A05', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5490, 'ST-05-02-02-2', 'STORAGE', 'A05', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5491, 'ST-05-02-02-3', 'STORAGE', 'A05', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5492, 'ST-05-02-02-4', 'STORAGE', 'A05', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5493, 'ST-05-02-03-1', 'STORAGE', 'A05', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5494, 'ST-05-02-03-2', 'STORAGE', 'A05', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5495, 'ST-05-02-03-3', 'STORAGE', 'A05', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5496, 'ST-05-02-03-4', 'STORAGE', 'A05', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5497, 'ST-05-02-04-1', 'STORAGE', 'A05', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5498, 'ST-05-02-04-2', 'STORAGE', 'A05', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5499, 'ST-05-02-04-3', 'STORAGE', 'A05', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5500, 'ST-05-02-04-4', 'STORAGE', 'A05', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5501, 'ST-05-02-05-1', 'STORAGE', 'A05', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5502, 'ST-05-02-05-2', 'STORAGE', 'A05', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5503, 'ST-05-02-05-3', 'STORAGE', 'A05', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5504, 'ST-05-02-05-4', 'STORAGE', 'A05', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5505, 'ST-05-02-06-1', 'STORAGE', 'A05', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5506, 'ST-05-02-06-2', 'STORAGE', 'A05', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5507, 'ST-05-02-06-3', 'STORAGE', 'A05', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5508, 'ST-05-02-06-4', 'STORAGE', 'A05', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5509, 'ST-05-02-07-1', 'STORAGE', 'A05', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5510, 'ST-05-02-07-2', 'STORAGE', 'A05', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5511, 'ST-05-02-07-3', 'STORAGE', 'A05', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5512, 'ST-05-02-07-4', 'STORAGE', 'A05', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5513, 'ST-05-02-08-1', 'STORAGE', 'A05', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5514, 'ST-05-02-08-2', 'STORAGE', 'A05', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5515, 'ST-05-02-08-3', 'STORAGE', 'A05', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5516, 'ST-05-02-08-4', 'STORAGE', 'A05', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5517, 'ST-05-02-09-1', 'STORAGE', 'A05', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5518, 'ST-05-02-09-2', 'STORAGE', 'A05', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5519, 'ST-05-02-09-3', 'STORAGE', 'A05', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5520, 'ST-05-02-09-4', 'STORAGE', 'A05', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5521, 'ST-05-02-10-1', 'STORAGE', 'A05', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5522, 'ST-05-02-10-2', 'STORAGE', 'A05', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5523, 'ST-05-02-10-3', 'STORAGE', 'A05', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5524, 'ST-05-02-10-4', 'STORAGE', 'A05', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5525, 'ST-05-02-11-1', 'STORAGE', 'A05', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5526, 'ST-05-02-11-2', 'STORAGE', 'A05', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5527, 'ST-05-02-11-3', 'STORAGE', 'A05', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5528, 'ST-05-02-11-4', 'STORAGE', 'A05', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5529, 'ST-05-02-12-1', 'STORAGE', 'A05', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5530, 'ST-05-02-12-2', 'STORAGE', 'A05', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5531, 'ST-05-02-12-3', 'STORAGE', 'A05', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5532, 'ST-05-02-12-4', 'STORAGE', 'A05', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5533, 'ST-05-02-13-1', 'STORAGE', 'A05', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5534, 'ST-05-02-13-2', 'STORAGE', 'A05', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5535, 'ST-05-02-13-3', 'STORAGE', 'A05', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5536, 'ST-05-02-13-4', 'STORAGE', 'A05', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5537, 'ST-05-02-14-1', 'STORAGE', 'A05', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5538, 'ST-05-02-14-2', 'STORAGE', 'A05', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5539, 'ST-05-02-14-3', 'STORAGE', 'A05', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5540, 'ST-05-02-14-4', 'STORAGE', 'A05', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5541, 'ST-05-02-15-1', 'STORAGE', 'A05', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5542, 'ST-05-02-15-2', 'STORAGE', 'A05', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5543, 'ST-05-02-15-3', 'STORAGE', 'A05', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5544, 'ST-05-02-15-4', 'STORAGE', 'A05', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5545, 'ST-06-01-01-1', 'STORAGE', 'A06', 1, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5546, 'ST-06-01-01-2', 'STORAGE', 'A06', 1, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5547, 'ST-06-01-01-3', 'STORAGE', 'A06', 1, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5548, 'ST-06-01-01-4', 'STORAGE', 'A06', 1, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5549, 'ST-06-01-02-1', 'STORAGE', 'A06', 1, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5550, 'ST-06-01-02-2', 'STORAGE', 'A06', 1, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5551, 'ST-06-01-02-3', 'STORAGE', 'A06', 1, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5552, 'ST-06-01-02-4', 'STORAGE', 'A06', 1, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5553, 'ST-06-01-03-1', 'STORAGE', 'A06', 1, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5554, 'ST-06-01-03-2', 'STORAGE', 'A06', 1, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5555, 'ST-06-01-03-3', 'STORAGE', 'A06', 1, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5556, 'ST-06-01-03-4', 'STORAGE', 'A06', 1, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5557, 'ST-06-01-04-1', 'STORAGE', 'A06', 1, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5558, 'ST-06-01-04-2', 'STORAGE', 'A06', 1, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5559, 'ST-06-01-04-3', 'STORAGE', 'A06', 1, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5560, 'ST-06-01-04-4', 'STORAGE', 'A06', 1, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5561, 'ST-06-01-05-1', 'STORAGE', 'A06', 1, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5562, 'ST-06-01-05-2', 'STORAGE', 'A06', 1, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5563, 'ST-06-01-05-3', 'STORAGE', 'A06', 1, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5564, 'ST-06-01-05-4', 'STORAGE', 'A06', 1, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5565, 'ST-06-01-06-1', 'STORAGE', 'A06', 1, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5566, 'ST-06-01-06-2', 'STORAGE', 'A06', 1, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5567, 'ST-06-01-06-3', 'STORAGE', 'A06', 1, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5568, 'ST-06-01-06-4', 'STORAGE', 'A06', 1, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5569, 'ST-06-01-07-1', 'STORAGE', 'A06', 1, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5570, 'ST-06-01-07-2', 'STORAGE', 'A06', 1, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5571, 'ST-06-01-07-3', 'STORAGE', 'A06', 1, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5572, 'ST-06-01-07-4', 'STORAGE', 'A06', 1, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5573, 'ST-06-01-08-1', 'STORAGE', 'A06', 1, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5574, 'ST-06-01-08-2', 'STORAGE', 'A06', 1, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5575, 'ST-06-01-08-3', 'STORAGE', 'A06', 1, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5576, 'ST-06-01-08-4', 'STORAGE', 'A06', 1, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5577, 'ST-06-01-09-1', 'STORAGE', 'A06', 1, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5578, 'ST-06-01-09-2', 'STORAGE', 'A06', 1, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5579, 'ST-06-01-09-3', 'STORAGE', 'A06', 1, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5580, 'ST-06-01-09-4', 'STORAGE', 'A06', 1, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5581, 'ST-06-01-10-1', 'STORAGE', 'A06', 1, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5582, 'ST-06-01-10-2', 'STORAGE', 'A06', 1, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5583, 'ST-06-01-10-3', 'STORAGE', 'A06', 1, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5584, 'ST-06-01-10-4', 'STORAGE', 'A06', 1, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5585, 'ST-06-01-11-1', 'STORAGE', 'A06', 1, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5586, 'ST-06-01-11-2', 'STORAGE', 'A06', 1, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5587, 'ST-06-01-11-3', 'STORAGE', 'A06', 1, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5588, 'ST-06-01-11-4', 'STORAGE', 'A06', 1, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5589, 'ST-06-01-12-1', 'STORAGE', 'A06', 1, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5590, 'ST-06-01-12-2', 'STORAGE', 'A06', 1, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5591, 'ST-06-01-12-3', 'STORAGE', 'A06', 1, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5592, 'ST-06-01-12-4', 'STORAGE', 'A06', 1, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5593, 'ST-06-01-13-1', 'STORAGE', 'A06', 1, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5594, 'ST-06-01-13-2', 'STORAGE', 'A06', 1, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5595, 'ST-06-01-13-3', 'STORAGE', 'A06', 1, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5596, 'ST-06-01-13-4', 'STORAGE', 'A06', 1, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5597, 'ST-06-01-14-1', 'STORAGE', 'A06', 1, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5598, 'ST-06-01-14-2', 'STORAGE', 'A06', 1, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5599, 'ST-06-01-14-3', 'STORAGE', 'A06', 1, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5600, 'ST-06-01-14-4', 'STORAGE', 'A06', 1, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5601, 'ST-06-01-15-1', 'STORAGE', 'A06', 1, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5602, 'ST-06-01-15-2', 'STORAGE', 'A06', 1, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5603, 'ST-06-01-15-3', 'STORAGE', 'A06', 1, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5604, 'ST-06-01-15-4', 'STORAGE', 'A06', 1, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5605, 'ST-06-02-01-1', 'STORAGE', 'A06', 2, 1, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5606, 'ST-06-02-01-2', 'STORAGE', 'A06', 2, 1, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5607, 'ST-06-02-01-3', 'STORAGE', 'A06', 2, 1, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5608, 'ST-06-02-01-4', 'STORAGE', 'A06', 2, 1, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5609, 'ST-06-02-02-1', 'STORAGE', 'A06', 2, 2, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5610, 'ST-06-02-02-2', 'STORAGE', 'A06', 2, 2, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5611, 'ST-06-02-02-3', 'STORAGE', 'A06', 2, 2, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5612, 'ST-06-02-02-4', 'STORAGE', 'A06', 2, 2, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:54');
INSERT INTO `t_location` VALUES (5613, 'ST-06-02-03-1', 'STORAGE', 'A06', 2, 3, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5614, 'ST-06-02-03-2', 'STORAGE', 'A06', 2, 3, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5615, 'ST-06-02-03-3', 'STORAGE', 'A06', 2, 3, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5616, 'ST-06-02-03-4', 'STORAGE', 'A06', 2, 3, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5617, 'ST-06-02-04-1', 'STORAGE', 'A06', 2, 4, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5618, 'ST-06-02-04-2', 'STORAGE', 'A06', 2, 4, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5619, 'ST-06-02-04-3', 'STORAGE', 'A06', 2, 4, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5620, 'ST-06-02-04-4', 'STORAGE', 'A06', 2, 4, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5621, 'ST-06-02-05-1', 'STORAGE', 'A06', 2, 5, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5622, 'ST-06-02-05-2', 'STORAGE', 'A06', 2, 5, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5623, 'ST-06-02-05-3', 'STORAGE', 'A06', 2, 5, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5624, 'ST-06-02-05-4', 'STORAGE', 'A06', 2, 5, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5625, 'ST-06-02-06-1', 'STORAGE', 'A06', 2, 6, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5626, 'ST-06-02-06-2', 'STORAGE', 'A06', 2, 6, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5627, 'ST-06-02-06-3', 'STORAGE', 'A06', 2, 6, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5628, 'ST-06-02-06-4', 'STORAGE', 'A06', 2, 6, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5629, 'ST-06-02-07-1', 'STORAGE', 'A06', 2, 7, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5630, 'ST-06-02-07-2', 'STORAGE', 'A06', 2, 7, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5631, 'ST-06-02-07-3', 'STORAGE', 'A06', 2, 7, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5632, 'ST-06-02-07-4', 'STORAGE', 'A06', 2, 7, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:50');
INSERT INTO `t_location` VALUES (5633, 'ST-06-02-08-1', 'STORAGE', 'A06', 2, 8, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5634, 'ST-06-02-08-2', 'STORAGE', 'A06', 2, 8, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5635, 'ST-06-02-08-3', 'STORAGE', 'A06', 2, 8, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5636, 'ST-06-02-08-4', 'STORAGE', 'A06', 2, 8, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5637, 'ST-06-02-09-1', 'STORAGE', 'A06', 2, 9, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5638, 'ST-06-02-09-2', 'STORAGE', 'A06', 2, 9, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5639, 'ST-06-02-09-3', 'STORAGE', 'A06', 2, 9, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5640, 'ST-06-02-09-4', 'STORAGE', 'A06', 2, 9, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5641, 'ST-06-02-10-1', 'STORAGE', 'A06', 2, 10, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5642, 'ST-06-02-10-2', 'STORAGE', 'A06', 2, 10, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5643, 'ST-06-02-10-3', 'STORAGE', 'A06', 2, 10, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5644, 'ST-06-02-10-4', 'STORAGE', 'A06', 2, 10, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5645, 'ST-06-02-11-1', 'STORAGE', 'A06', 2, 11, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5646, 'ST-06-02-11-2', 'STORAGE', 'A06', 2, 11, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5647, 'ST-06-02-11-3', 'STORAGE', 'A06', 2, 11, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5648, 'ST-06-02-11-4', 'STORAGE', 'A06', 2, 11, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5649, 'ST-06-02-12-1', 'STORAGE', 'A06', 2, 12, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5650, 'ST-06-02-12-2', 'STORAGE', 'A06', 2, 12, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5651, 'ST-06-02-12-3', 'STORAGE', 'A06', 2, 12, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5652, 'ST-06-02-12-4', 'STORAGE', 'A06', 2, 12, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5653, 'ST-06-02-13-1', 'STORAGE', 'A06', 2, 13, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5654, 'ST-06-02-13-2', 'STORAGE', 'A06', 2, 13, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5655, 'ST-06-02-13-3', 'STORAGE', 'A06', 2, 13, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5656, 'ST-06-02-13-4', 'STORAGE', 'A06', 2, 13, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:51');
INSERT INTO `t_location` VALUES (5657, 'ST-06-02-14-1', 'STORAGE', 'A06', 2, 14, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5658, 'ST-06-02-14-2', 'STORAGE', 'A06', 2, 14, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5659, 'ST-06-02-14-3', 'STORAGE', 'A06', 2, 14, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5660, 'ST-06-02-14-4', 'STORAGE', 'A06', 2, 14, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:52');
INSERT INTO `t_location` VALUES (5661, 'ST-06-02-15-1', 'STORAGE', 'A06', 2, 15, 1, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5662, 'ST-06-02-15-2', 'STORAGE', 'A06', 2, 15, 2, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5663, 'ST-06-02-15-3', 'STORAGE', 'A06', 2, 15, 3, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');
INSERT INTO `t_location` VALUES (5664, 'ST-06-02-15-4', 'STORAGE', 'A06', 2, 15, 4, 'FREE', NULL, 0, NULL, NULL, '2026-06-03 16:41:11', '2026-07-21 08:51:53');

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC告警记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_alarm_record
-- ----------------------------
INSERT INTO `t_plc_alarm_record` VALUES (1, 'RULE-TEMP-HIGH', 'DEV-S7-01', 'motorTemp', 'MAJOR', 'OVER_LIMIT', 'CLOSED', '设备 DEV-S7-01 电机温度过高: 92.5℃', '{\"motorTemp\":92.5}', NULL, 'admin', '2026-07-25 13:12:48', '', '2026-07-25 13:12:50', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_alarm_record` VALUES (2, 'RULE-TEMP-HIGH', 'DEV-S7-01', 'motorTemp', 'MINOR', 'OVER_LIMIT', 'CLOSED', '设备 DEV-S7-01 电机温度偏高: 85.0℃', '{\"motorTemp\":85.0}', NULL, 'admin', '2026-07-25 12:30:00', '已通知运维巡检', '2026-07-25 13:12:45', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device
-- ----------------------------
INSERT INTO `t_plc_device` VALUES (1, 'DEV-S7-01', '1号输送线PLC(S7-1200)', '127.0.0.1', 102, 0, 1, 'S7-1200', 3000, 3000, 1, 'ProtoForge 模拟 S7', '2026-07-25 13:11:45', '2026-07-25 13:11:45', 'S7', 1, 'S7-1200-STD', '输送线A段');
INSERT INTO `t_plc_device` VALUES (2, 'DEV-MB-01', '环境采集Modbus', '127.0.0.1', 502, 0, 1, NULL, 3000, 3000, 1, 'ProtoForge 模拟 ModbusTCP', '2026-07-25 13:11:45', '2026-07-25 13:11:45', 'MODBUS_TCP', 1, 'MODBUS-TCP-STD', '环境区');
INSERT INTO `t_plc_device` VALUES (3, 'DEV-IO-01', '8路光电IO模块', '127.0.0.1', 10001, 0, 1, NULL, 3000, 3000, 1, 'ProtoForge 模拟 IO', '2026-07-25 13:11:45', '2026-07-25 13:11:45', 'MODBUS_IO', 1, 'IO-MODULE-8CH', '输送线A段');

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
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC设备运行统计表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_device_stats
-- ----------------------------
INSERT INTO `t_plc_device_stats` VALUES (1, 'TEST-01', '2026-07-25', 0, 0, 7, 7, 0, 0, NULL, NULL, 'ONLINE', '2026-07-25 13:02:47', '2026-07-25 13:02:47');
INSERT INTO `t_plc_device_stats` VALUES (2, 'DEV-S7-01', '2026-07-25', 1, 0, 125, 123, 5, 5, '2026-07-25 13:00:00', NULL, 'ONLINE', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_device_stats` VALUES (3, 'DEV-MB-01', '2026-07-25', 1, 0, 85, 85, 0, 0, '2026-07-25 13:00:00', NULL, 'ONLINE', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_device_stats` VALUES (4, 'DEV-IO-01', '2026-07-25', 3, 0, 200, 200, 0, 0, '2026-07-25 13:14:05', NULL, 'ONLINE', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品模板表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product
-- ----------------------------
INSERT INTO `t_plc_product` VALUES (1, 'S7-1200-STD', '西门子S7-1200标准版', 'S7', 'S7-1200', NULL, 102, 0, 1, 1, 1000, 1, '适用于所有S7-1200系列PLC', '2026-07-21 15:50:18', '2026-07-21 15:50:18', 1);
INSERT INTO `t_plc_product` VALUES (2, 'MODBUS-TCP-STD', 'Modbus TCP标准版', 'MODBUS_TCP', NULL, NULL, 502, 0, 1, 1, 1000, 1, '适用于所有Modbus TCP设备', '2026-07-21 15:50:18', '2026-07-21 15:50:18', 1);
INSERT INTO `t_plc_product` VALUES (3, 'IO-MODULE-8CH', 'IO无线模块-8路光电传感器', 'MODBUS_IO', NULL, NULL, 10001, 0, 1, 1, 500, 1, '8路离散输入光电传感器，功能码02', '2026-07-21 15:50:18', '2026-07-21 15:50:18', 1);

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
) ENGINE = InnoDB AUTO_INCREMENT = 21 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC产品物模型点表(设备从这里继承)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_product_variable
-- ----------------------------
INSERT INTO `t_plc_product_variable` VALUES (1, 'S7-1200-STD', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ', 1, 1000, 0, 0, 'AGV到位信号', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (2, 'S7-1200-STD', 'convRun', 'DB1.DBX0.1', 'BOOL', 'READ', 1, 1000, 0, 0, '输送线运行状态', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (3, 'S7-1200-STD', 'faultCode', 'DB1.DBW2', 'INT', 'READ', 1, 1000, 0, 0, '故障码 0=正常', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (4, 'S7-1200-STD', 'motorTemp', 'DB1.DBD4', 'REAL', 'READ', 1, 1000, 0, 0, '电机温度 ℃', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (5, 'S7-1200-STD', 'motorSpeed', 'DB1.DBD8', 'REAL', 'READ', 1, 1000, 0, 0, '电机转速 rpm', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (6, 'S7-1200-STD', 'sysReady', 'M0.0', 'BOOL', 'READ', 1, 1000, 0, 0, '系统就绪', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (7, 'S7-1200-STD', 'startCmd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '启动命令(写后校验)', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (8, 'S7-1200-STD', 'stopCmd', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '停止命令(写后校验)', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (9, 'S7-1200-STD', 'speedSet', 'DB1.DBD12', 'REAL', 'WRITE', 0, 1000, 0, 0, '速度设定', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (10, 'MODBUS-TCP-STD', 'envTemp', '4x100', 'REAL', 'READ', 1, 1000, 0, 0, '环境温度', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (11, 'MODBUS-TCP-STD', 'envHum', '4x102', 'REAL', 'READ', 1, 1000, 0, 0, '环境湿度', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (12, 'MODBUS-TCP-STD', 'envAlarm', '0x0', 'BOOL', 'WRITE', 0, 1000, 0, 0, '报警输出线圈', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (13, 'IO-MODULE-8CH', 'ch01', '1x0', 'BOOL', 'READ', 1, 500, 0, 0, '工位1光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (14, 'IO-MODULE-8CH', 'ch02', '1x1', 'BOOL', 'READ', 1, 500, 0, 0, '工位2光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (15, 'IO-MODULE-8CH', 'ch03', '1x2', 'BOOL', 'READ', 1, 500, 0, 0, '工位3光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (16, 'IO-MODULE-8CH', 'ch04', '1x3', 'BOOL', 'READ', 1, 500, 0, 0, '工位4光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (17, 'IO-MODULE-8CH', 'ch05', '1x4', 'BOOL', 'READ', 1, 500, 0, 0, '工位5光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (18, 'IO-MODULE-8CH', 'ch06', '1x5', 'BOOL', 'READ', 1, 500, 0, 0, '工位6光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (19, 'IO-MODULE-8CH', 'ch07', '1x6', 'BOOL', 'READ', 1, 500, 0, 0, '工位7光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_product_variable` VALUES (20, 'IO-MODULE-8CH', 'ch08', '1x7', 'BOOL', 'READ', 1, 500, 0, 0, '工位8光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则头' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule
-- ----------------------------
INSERT INTO `t_plc_rule` VALUES (1, 'RULE-TEMP-HIGH', '电机温度超限告警', 1, 'EDGE', 0, NULL, 0, 5000, 'FAIL', 'ALARM_NATIVE', '{\"alarmLevel\":\"MAJOR\",\"alarmType\":\"OVER_LIMIT\",\"message\":\"设备 {deviceCode} 电机温度过高: ${temp}℃\"}', '{\"deviceCode\":\"${deviceCode}\",\"temp\":${temp}}', '电机温度 > 80℃ 触发本地告警', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_rule` VALUES (2, 'RULE-AGV-START', 'AGV到位启动输送线', 1, 'EDGE', 0, NULL, 0, 2000, 'FAIL', 'WRITE,EVENT', '{\"url\":\"http://localhost:8080/api/wcs/agv/callback\",\"method\":\"POST\"}', '{\"deviceCode\":\"${deviceCode}\",\"arrived\":${arrived}}', 'AGV到位 → 写启动命令 + 通知业务', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC复合条件规则-条件行' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_rule_condition
-- ----------------------------
INSERT INTO `t_plc_rule_condition` VALUES (1, 1, 'DEV-S7-01', 'motorTemp', 'DB1.DBD4', 'REAL', 'GT', '80', 'temp', NULL, 1, NULL, '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_rule_condition` VALUES (2, 2, 'DEV-S7-01', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'TRUE', NULL, 'arrived', NULL, 1, NULL, '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
INSERT INTO `t_plc_rule_write` VALUES (1, 2, 'DEV-S7-01', 'startCmd', 'DB1.DBX1.0', 'BOOL', '1', 1, 'AGV到位写启动命令', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 21 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'PLC变量点表配置' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_plc_variable
-- ----------------------------
INSERT INTO `t_plc_variable` VALUES (1, 'DEV-S7-01', 'agvArrived', 'DB1.DBX0.0', 'BOOL', 'READ', 1, 1000, 0, 0, 'AGV到位信号', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (2, 'DEV-S7-01', 'convRun', 'DB1.DBX0.1', 'BOOL', 'READ', 1, 1000, 0, 0, '输送线运行状态', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (3, 'DEV-S7-01', 'faultCode', 'DB1.DBW2', 'INT', 'READ', 1, 1000, 0, 0, '故障码 0=正常', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (4, 'DEV-S7-01', 'motorTemp', 'DB1.DBD4', 'REAL', 'READ', 1, 1000, 0, 0, '电机温度 ℃', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (5, 'DEV-S7-01', 'motorSpeed', 'DB1.DBD8', 'REAL', 'READ', 1, 1000, 0, 0, '电机转速 rpm', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (6, 'DEV-S7-01', 'sysReady', 'M0.0', 'BOOL', 'READ', 1, 1000, 0, 0, '系统就绪', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (7, 'DEV-S7-01', 'startCmd', 'DB1.DBX1.0', 'BOOL', 'WRITE', 0, 1000, 0, 1, '启动命令(写后校验)', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (8, 'DEV-S7-01', 'stopCmd', 'DB1.DBX1.1', 'BOOL', 'WRITE', 0, 1000, 0, 1, '停止命令(写后校验)', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (9, 'DEV-S7-01', 'speedSet', 'DB1.DBD12', 'REAL', 'WRITE', 0, 1000, 0, 0, '速度设定', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (10, 'DEV-MB-01', 'envTemp', '4x100', 'REAL', 'READ', 1, 1000, 0, 0, '环境温度', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (11, 'DEV-MB-01', 'envHum', '4x102', 'REAL', 'READ', 1, 1000, 0, 0, '环境湿度', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (12, 'DEV-MB-01', 'envAlarm', '0x0', 'BOOL', 'WRITE', 0, 1000, 0, 0, '报警输出线圈', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (13, 'DEV-IO-01', 'ch01', '1x0', 'BOOL', 'READ', 1, 500, 0, 0, '工位1光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (14, 'DEV-IO-01', 'ch02', '1x1', 'BOOL', 'READ', 1, 500, 0, 0, '工位2光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (15, 'DEV-IO-01', 'ch03', '1x2', 'BOOL', 'READ', 1, 500, 0, 0, '工位3光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (16, 'DEV-IO-01', 'ch04', '1x3', 'BOOL', 'READ', 1, 500, 0, 0, '工位4光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (17, 'DEV-IO-01', 'ch05', '1x4', 'BOOL', 'READ', 1, 500, 0, 0, '工位5光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (18, 'DEV-IO-01', 'ch06', '1x5', 'BOOL', 'READ', 1, 500, 0, 0, '工位6光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (19, 'DEV-IO-01', 'ch07', '1x6', 'BOOL', 'READ', 1, 500, 0, 0, '工位7光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');
INSERT INTO `t_plc_variable` VALUES (20, 'DEV-IO-01', 'ch08', '1x7', 'BOOL', 'READ', 1, 500, 0, 0, '工位8光电', '2026-07-25 13:11:45', '2026-07-25 13:11:45');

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
) ENGINE = InnoDB AUTO_INCREMENT = 67 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '仓库场景配置表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_scene_config
-- ----------------------------
INSERT INTO `t_scene_config` VALUES (61, 'STANDARD', '标准仓库', '标准AGV仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度', 1, 1, 1, 1, 1, 1, 1, '[\"NormalInboundStrategy\",\"InboundWithClearStrategy\"]', '[\"NormalOutboundStrategy\",\"OutboundWithReplenishStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[\"NormalMoveStrategy\"]', '(A04)', 0, 'NORMAL', 0, 3, 30, 1, 300, 1, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-11 09:06:07');
INSERT INTO `t_scene_config` VALUES (62, 'LATENT_ONLY', '纯潜伏仓库', '仅使用潜伏AGV顶升搬运，无搬运AGV，适合小型仓库', 0, 1, 0, 1, 1, 0, 1, '[\"LatentOnlyInboundStrategy\"]', '[\"LatentOnlyOutboundStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[]', '', 0, 'NORMAL', 0, 3, 30, 0, 300, 1, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-10 14:31:12');
INSERT INTO `t_scene_config` VALUES (63, 'INBOUND_ONLY', '纯入库仓库', '仅支持入库操作，出库和移库被禁用，适合进货旺季', 0, 1, 1, 1, 0, 0, 1, '[\"NormalInboundStrategy\",\"InboundWithClearStrategy\"]', '[]', '[\"CrossAreaReplenishStrategy\"]', '[]', '(A04)', 0, 'NORMAL', 1, 5, 15, 0, 120, 2, 0, 300000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-10 14:31:12');
INSERT INTO `t_scene_config` VALUES (64, 'DIRECT_CARRY_NO_RACK', '直接搬运仓库（无空架）', '无空架仓库：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态', 0, 0, 1, 1, 1, 1, 0, '[\"DirectCarryNoRackStrategy\"]', '[\"DirectCarryNoRackStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 1, 'SKIP', 0, 0, 30, 0, 300, 1, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-10 14:31:12');
INSERT INTO `t_scene_config` VALUES (65, 'GLOBAL_DIRECT', '全域直运仓库', '所有巷道均为直运模式，搬运AGV直达，无需潜伏AGV和接驳位', 0, 0, 1, 1, 1, 1, 0, '[\"DirectCarryStrategy\"]', '[\"DirectCarryStrategy\"]', '[]', '[\"NormalMoveStrategy\"]', '', 1, 'SKIP', 0, 0, 30, 0, 300, 1, 0, 600000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-10 14:31:12');
INSERT INTO `t_scene_config` VALUES (66, 'OUTBOUND_ONLY', '纯出库仓库', '仅支持出库操作，入库和移库被禁用，适合发货旺季、退货仓', 0, 1, 1, 0, 1, 0, 1, '[]', '[\"NormalOutboundStrategy\",\"OutboundWithReplenishStrategy\"]', '[\"CrossAreaReplenishStrategy\"]', '[]', '(A04)', 0, 'NORMAL', 1, 5, 15, 0, 120, 2, 0, 300000, 0, '', 2, '{\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}},\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"出库\"}},\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\",\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}},\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\",\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\",\"taskLabels\":{\"STORAGE\":\"移库\"}}}', '{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}', '2026-07-10 14:31:12', '2026-07-10 14:31:12');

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
) ENGINE = InnoDB AUTO_INCREMENT = 240 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务计划表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_plan
-- ----------------------------
INSERT INTO `t_task_plan` VALUES (57, 'VAC-UI-1783234026778', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-21-1', 'ST-01-02-26-1', NULL, '2026-07-05 14:47:27', '2026-07-05 14:49:37');
INSERT INTO `t_task_plan` VALUES (58, 'Z1783247788259', '入库(含腾位)', -1, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-01-01-28-1', NULL, '2026-07-05 18:59:43', '2026-07-05 19:00:12');
INSERT INTO `t_task_plan` VALUES (59, 'Z1783249178207', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-20-1', 'ST-04-02-16-1', NULL, '2026-07-05 19:05:07', '2026-07-05 19:05:16');
INSERT INTO `t_task_plan` VALUES (60, 'Z1783249575062', '余料回库(直运)', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-04-01-16-1', NULL, '2026-07-05 19:10:03', '2026-07-05 19:10:10');
INSERT INTO `t_task_plan` VALUES (61, 'Z1783249800422', '余料回库', -1, 2, 'CANCELLED', 'ST-04-02-20-1', 'ST-02-01-20-1', NULL, '2026-07-05 19:10:23', '2026-07-05 19:10:35');
INSERT INTO `t_task_plan` VALUES (62, 'Z1783249817112', '余料回库(直运)', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-04-01-20-1', NULL, '2026-07-05 19:10:44', '2026-07-05 19:21:53');
INSERT INTO `t_task_plan` VALUES (63, 'Z1783250582981', '余料回库(直运)', 1, 1, 'DONE', 'ST-04-02-16-1', 'ST-04-01-15-1', NULL, '2026-07-05 19:23:13', '2026-07-05 19:23:19');
INSERT INTO `t_task_plan` VALUES (64, 'Z1783250592384', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-15-1', 'ST-04-02-16-1', NULL, '2026-07-05 19:23:25', '2026-07-05 19:23:29');
INSERT INTO `t_task_plan` VALUES (65, 'VAC-UI-1783301455000', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:33:31', '2026-07-06 09:33:44');
INSERT INTO `t_task_plan` VALUES (66, 'VAC-UI-1783301455001', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:33:55', '2026-07-06 09:34:00');
INSERT INTO `t_task_plan` VALUES (67, 'VAC-UI-1783301819933', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:37:13', '2026-07-06 09:37:17');
INSERT INTO `t_task_plan` VALUES (68, 'VAC-UI-1783302139007', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:42:36', '2026-07-06 09:42:43');
INSERT INTO `t_task_plan` VALUES (69, 'VAC-UI-1783302355591', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:46:38', '2026-07-06 09:49:43');
INSERT INTO `t_task_plan` VALUES (70, 'VAC-UI-1783302572608', '出库缓存区腾位', 1, 1, 'DONE', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:49:49', '2026-07-06 09:49:56');
INSERT INTO `t_task_plan` VALUES (71, 'Z1783302587639', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-06 09:50:00', '2026-07-06 09:50:15');
INSERT INTO `t_task_plan` VALUES (72, 'VAC-UI-1783302572612', '出库缓存区腾位', -1, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-06 09:55:37', '2026-07-06 09:55:46');
INSERT INTO `t_task_plan` VALUES (73, 'Z1783416602537', '出库', -1, 2, 'CANCELLED', 'ST-03-01-22-1', 'ST-04-02-20-1', NULL, '2026-07-07 17:36:06', '2026-07-07 17:36:10');
INSERT INTO `t_task_plan` VALUES (74, 'AUTO-260707000077', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-07 17:36:32', '2026-07-07 19:10:57');
INSERT INTO `t_task_plan` VALUES (75, 'AUTO-260707000089', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-07 19:11:13', '2026-07-08 11:01:18');
INSERT INTO `t_task_plan` VALUES (76, 'AUTO-260708000249', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 11:01:42', '2026-07-08 11:16:17');
INSERT INTO `t_task_plan` VALUES (77, 'AUTO-260708000271', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 11:16:23', '2026-07-08 11:24:31');
INSERT INTO `t_task_plan` VALUES (78, 'AUTO-260708000276', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 11:27:54', '2026-07-08 11:32:48');
INSERT INTO `t_task_plan` VALUES (79, 'AUTO-260708000286', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 13:45:31', '2026-07-08 13:45:46');
INSERT INTO `t_task_plan` VALUES (80, 'Z1783489501838', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-27-4', 'ST-04-02-20-1', NULL, '2026-07-08 13:50:28', '2026-07-08 13:51:02');
INSERT INTO `t_task_plan` VALUES (81, 'AUTO-260708000287', '跨区补空架', 1, 1, 'DONE', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 14:24:48', '2026-07-08 14:25:15');
INSERT INTO `t_task_plan` VALUES (82, 'AUTO-260708000288', '跨区补空架', 1, 1, 'DONE', 'ST-02-01-26-1', 'ST-04-02-25-1', NULL, '2026-07-08 14:25:18', '2026-07-08 14:25:36');
INSERT INTO `t_task_plan` VALUES (83, 'AUTO-260708000289', '跨区补空架', -1, 1, 'CANCELLED', 'ST-01-01-26-1', 'ST-04-02-26-1', NULL, '2026-07-08 14:25:48', '2026-07-08 14:25:54');
INSERT INTO `t_task_plan` VALUES (84, 'AUTO-260708000290', '跨区补空架', -1, 1, 'CANCELLED', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 14:26:37', '2026-07-08 14:42:59');
INSERT INTO `t_task_plan` VALUES (85, 'AUTO-260708000291', '跨区补空架', -1, 1, 'CANCELLED', 'ST-02-01-26-1', 'ST-04-02-25-1', NULL, '2026-07-08 14:27:07', '2026-07-08 14:43:02');
INSERT INTO `t_task_plan` VALUES (86, 'AUTO-260708000292', '跨区补空架', -1, 1, 'CANCELLED', 'ST-01-01-26-1', 'ST-04-02-26-1', NULL, '2026-07-08 14:27:37', '2026-07-08 14:43:04');
INSERT INTO `t_task_plan` VALUES (87, 'AUTO-260708000293', '跨区补空架', 1, 1, 'DONE', 'ST-03-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 14:48:33', '2026-07-08 15:12:22');
INSERT INTO `t_task_plan` VALUES (88, 'AUTO-260708000294', '跨区补空架', -1, 1, 'CANCELLED', 'ST-02-01-26-1', 'ST-04-02-25-1', NULL, '2026-07-08 14:52:05', '2026-07-08 15:05:45');
INSERT INTO `t_task_plan` VALUES (89, 'AUTO-260708000295', '跨区补空架', 1, 1, 'DONE', 'ST-01-01-26-1', 'ST-04-02-26-1', NULL, '2026-07-08 14:52:35', '2026-07-08 15:12:26');
INSERT INTO `t_task_plan` VALUES (90, 'Z1783494323912', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-21-1', 'ST-04-02-21-1', NULL, '2026-07-08 15:05:54', '2026-07-08 15:12:41');
INSERT INTO `t_task_plan` VALUES (91, 'Z1783494896737', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-22-1', 'ST-04-02-20-1', NULL, '2026-07-08 15:15:36', '2026-07-08 15:50:18');
INSERT INTO `t_task_plan` VALUES (92, 'AUTO-260708000302', '跨区补空架', 1, 1, 'DONE', 'ST-01-02-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 15:15:56', '2026-07-08 15:50:15');
INSERT INTO `t_task_plan` VALUES (93, 'AUTO-260708000303', '跨区补空架', 1, 1, 'DONE', 'ST-01-01-26-1', 'ST-04-02-25-1', NULL, '2026-07-08 15:16:26', '2026-07-08 15:50:21');
INSERT INTO `t_task_plan` VALUES (94, 'AUTO-260708000364', '跨区补空架', 1, 1, 'DONE', 'ST-03-02-25-1', 'ST-04-02-24-1', NULL, '2026-07-08 15:53:52', '2026-07-08 16:50:32');
INSERT INTO `t_task_plan` VALUES (95, 'Z1783497082541', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-19-1', 'ST-04-02-20-1', NULL, '2026-07-08 15:54:02', '2026-07-08 16:51:01');
INSERT INTO `t_task_plan` VALUES (96, 'Z1783500456054', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-19-2', 'ST-04-02-20-1', NULL, '2026-07-08 16:51:25', '2026-07-08 16:53:20');
INSERT INTO `t_task_plan` VALUES (97, 'Z1783500922215', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-19-1', 'ST-04-02-20-1', NULL, '2026-07-08 16:55:42', '2026-07-08 16:56:02');
INSERT INTO `t_task_plan` VALUES (98, 'Z1783500938755', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-19-1', 'ST-04-02-20-1', NULL, '2026-07-08 16:56:39', '2026-07-08 16:56:54');
INSERT INTO `t_task_plan` VALUES (99, 'AUTO-260708000488', '跨区补空架', 1, 1, 'DONE', 'ST-02-01-26-1', 'ST-04-02-24-1', NULL, '2026-07-08 18:17:20', '2026-07-08 18:17:50');
INSERT INTO `t_task_plan` VALUES (100, 'Z1783505811590', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-08 18:18:07', '2026-07-08 18:18:30');
INSERT INTO `t_task_plan` VALUES (101, 'Z1783506457030', '移库', 1, 1, 'DONE', 'ST-01-01-01-1', 'ST-01-01-02-2', NULL, '2026-07-08 18:28:22', '2026-07-08 18:30:12');
INSERT INTO `t_task_plan` VALUES (102, 'Z1783506590247', '出库', 2, 2, 'DONE', 'ST-01-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-08 18:31:10', '2026-07-08 18:31:31');
INSERT INTO `t_task_plan` VALUES (103, 'Z1783557193125', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-21-1', 'ST-04-02-21-1', NULL, '2026-07-09 08:34:07', '2026-07-09 09:20:59');
INSERT INTO `t_task_plan` VALUES (104, 'AUTO-260709000504', '跨区补空架', 1, 1, 'DONE', 'ST-03-02-26-1', 'ST-04-02-24-1', NULL, '2026-07-09 08:34:56', '2026-07-09 09:20:33');
INSERT INTO `t_task_plan` VALUES (105, 'AUTO-260709000505', '跨区补空架', 0, 1, 'CANCELLED', 'ST-01-02-26-1', 'ST-04-02-25-1', NULL, '2026-07-09 08:35:26', '2026-07-09 09:11:35');
INSERT INTO `t_task_plan` VALUES (106, 'AUTO-260709000506', '跨区补空架', 1, 1, 'DONE', 'ST-01-01-26-1', 'ST-04-02-26-1', NULL, '2026-07-09 08:35:56', '2026-07-09 09:20:34');
INSERT INTO `t_task_plan` VALUES (107, 'Z1783557686860', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-18-1', 'ST-04-02-16-1', NULL, '2026-07-09 08:41:47', '2026-07-09 09:19:38');
INSERT INTO `t_task_plan` VALUES (108, 'Z1783557683792', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-17-1', 'ST-04-02-17-1', NULL, '2026-07-09 08:41:47', '2026-07-09 09:19:45');
INSERT INTO `t_task_plan` VALUES (109, 'Z1783557241153', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-16-1', 'ST-04-02-18-1', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:31');
INSERT INTO `t_task_plan` VALUES (110, 'Z1783557689812', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-19-1', 'ST-04-02-22-1', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:35');
INSERT INTO `t_task_plan` VALUES (111, 'Z1783557692794', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-20-1', 'ST-04-02-19-1', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:40');
INSERT INTO `t_task_plan` VALUES (112, 'Z1783557699691', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-21-1', 'ST-04-02-20-1', NULL, '2026-07-09 08:51:41', '2026-07-09 09:19:42');
INSERT INTO `t_task_plan` VALUES (113, 'Z1783559073151', '移库', 1, 1, 'DONE', 'ST-02-01-17-1', 'ST-02-01-20-1', NULL, '2026-07-09 09:05:40', '2026-07-09 09:20:37');
INSERT INTO `t_task_plan` VALUES (114, 'Z1783559394378', '入库', 2, 2, 'DONE', 'ST-04-02-25-1', 'ST-01-02-29-1', NULL, '2026-07-09 09:11:57', '2026-07-09 09:21:00');
INSERT INTO `t_task_plan` VALUES (115, 'AUTO-260709000507', '跨区补空架', 1, 1, 'DONE', 'ST-01-02-26-1', 'ST-04-02-27-1', NULL, '2026-07-09 09:12:56', '2026-07-09 09:20:56');
INSERT INTO `t_task_plan` VALUES (116, 'Z1783559510943', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 09:21:36', '2026-07-09 09:23:35');
INSERT INTO `t_task_plan` VALUES (117, 'Z1783560089778', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-20-1', 'ST-04-02-16-1', NULL, '2026-07-09 09:21:45', '2026-07-09 09:23:29');
INSERT INTO `t_task_plan` VALUES (118, 'Z1783560100915', '出库', 0, 2, 'CANCELLED', 'ST-02-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 09:23:58', '2026-07-09 09:24:05');
INSERT INTO `t_task_plan` VALUES (119, 'Z1783560231276', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-20-1', 'ST-04-02-16-1', NULL, '2026-07-09 09:23:58', '2026-07-09 09:24:09');
INSERT INTO `t_task_plan` VALUES (120, 'Z1783560234642', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 09:24:18', '2026-07-09 09:48:09');
INSERT INTO `t_task_plan` VALUES (121, 'Z1783560254509', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-20-1', 'ST-04-02-16-1', NULL, '2026-07-09 09:24:29', '2026-07-09 09:48:06');
INSERT INTO `t_task_plan` VALUES (122, 'Z1783561934147', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-18-1', 'ST-04-02-20-1', NULL, '2026-07-09 09:52:37', '2026-07-09 09:53:17');
INSERT INTO `t_task_plan` VALUES (123, 'Z1783561949820', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-19-1', 'ST-04-02-16-1', NULL, '2026-07-09 09:52:38', '2026-07-09 09:53:00');
INSERT INTO `t_task_plan` VALUES (124, 'Z1783563082312', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-01-28-1', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:37');
INSERT INTO `t_task_plan` VALUES (125, 'Z1783563101904', '入库(直运)', 1, 1, 'DONE', 'ST-04-02-25-1', 'ST-04-01-29-1', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:33');
INSERT INTO `t_task_plan` VALUES (126, 'Z1783563113123', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-01-29-1', NULL, '2026-07-09 10:13:03', '2026-07-09 10:14:37');
INSERT INTO `t_task_plan` VALUES (127, 'Z1783563171123', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-01-23-1', NULL, '2026-07-09 10:14:50', '2026-07-09 10:15:03');
INSERT INTO `t_task_plan` VALUES (128, 'Z1783563727693', '入库', 2, 2, 'DONE', 'ST-04-02-25-1', 'ST-02-01-24-1', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:29');
INSERT INTO `t_task_plan` VALUES (129, 'Z1783563708192', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-01-21-1', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:33');
INSERT INTO `t_task_plan` VALUES (130, 'Z1783563733142', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-02-28-1', NULL, '2026-07-09 10:23:57', '2026-07-09 10:24:19');
INSERT INTO `t_task_plan` VALUES (131, 'Z1783565251571', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-02-01-29-1', NULL, '2026-07-09 10:59:40', '2026-07-09 11:36:09');
INSERT INTO `t_task_plan` VALUES (132, 'Z1783568077635', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 11:37:48', '2026-07-09 11:40:11');
INSERT INTO `t_task_plan` VALUES (133, 'Z1783568603838', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 11:43:48', '2026-07-09 11:44:36');
INSERT INTO `t_task_plan` VALUES (134, 'Z1783568622136', '移库', 1, 1, 'DONE', 'ST-03-02-19-1', 'ST-03-02-23-1', NULL, '2026-07-09 11:47:53', '2026-07-09 11:48:05');
INSERT INTO `t_task_plan` VALUES (135, 'Z1783569144747', '出库(含补空架)', 3, 3, 'DONE', 'ST-03-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 11:52:42', '2026-07-09 11:53:22');
INSERT INTO `t_task_plan` VALUES (136, 'Z1783569157046', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 11:54:55', '2026-07-09 11:59:58');
INSERT INTO `t_task_plan` VALUES (137, 'Z1783569574351', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-17-2', 'ST-04-02-20-1', NULL, '2026-07-09 12:00:15', '2026-07-09 12:59:35');
INSERT INTO `t_task_plan` VALUES (138, 'Z1783572196978', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-19-1', 'ST-04-02-17-1', NULL, '2026-07-09 13:00:03', '2026-07-09 13:12:14');
INSERT INTO `t_task_plan` VALUES (139, 'Z1783573194872', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-19-1', 'ST-04-02-19-1', NULL, '2026-07-09 13:12:28', '2026-07-09 13:12:37');
INSERT INTO `t_task_plan` VALUES (140, 'Z1783573943360', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-19-1', 'ST-04-02-20-1', NULL, '2026-07-09 13:13:00', '2026-07-09 13:36:15');
INSERT INTO `t_task_plan` VALUES (141, 'Z1783575434994', '移库', 1, 1, 'DONE', 'ST-01-02-14-1', 'ST-03-01-21-1', NULL, '2026-07-09 13:37:28', '2026-07-09 13:48:30');
INSERT INTO `t_task_plan` VALUES (142, 'Z1783576124279', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-19-1', 'ST-04-02-20-1', NULL, '2026-07-09 13:48:50', '2026-07-09 13:49:33');
INSERT INTO `t_task_plan` VALUES (143, 'Z1783576442076', '移库', 0, 1, 'CANCELLED', 'ST-02-02-17-1', 'ST-02-02-18-1', NULL, '2026-07-09 13:54:29', '2026-07-09 13:55:03');
INSERT INTO `t_task_plan` VALUES (144, 'Z1783576539304', '移库', 0, 1, 'CANCELLED', 'ST-01-02-15-4', 'ST-04-01-19-1', NULL, '2026-07-09 13:56:34', '2026-07-09 13:57:03');
INSERT INTO `t_task_plan` VALUES (145, 'Z1783576723958', '移库', 0, 1, 'CANCELLED', 'ST-02-02-17-1', 'ST-02-02-20-1', NULL, '2026-07-09 13:58:57', '2026-07-09 13:59:05');
INSERT INTO `t_task_plan` VALUES (146, 'Z1783577002410', '移库', 0, 1, 'CANCELLED', 'ST-01-02-15-4', 'ST-04-01-28-4', NULL, '2026-07-09 14:03:41', '2026-07-09 14:03:56');
INSERT INTO `t_task_plan` VALUES (147, 'Z1783577019431', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-17-1', 'ST-04-02-20-1', NULL, '2026-07-09 14:04:42', '2026-07-09 14:06:24');
INSERT INTO `t_task_plan` VALUES (148, 'Z1783577078033', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-02-30-1', NULL, '2026-07-09 14:05:02', '2026-07-09 14:06:43');
INSERT INTO `t_task_plan` VALUES (149, 'Z1783577099012', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 14:14:39', '2026-07-09 14:16:08');
INSERT INTO `t_task_plan` VALUES (150, 'Z1783579775591', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-28-1', 'ST-04-02-20-1', NULL, '2026-07-09 14:51:28', '2026-07-09 14:55:56');
INSERT INTO `t_task_plan` VALUES (151, 'Z1783580743902', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-18-1', 'ST-04-02-16-1', NULL, '2026-07-09 15:06:25', '2026-07-09 15:09:55');
INSERT INTO `t_task_plan` VALUES (152, 'Z1783581000709', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-18-1', 'ST-04-02-16-1', NULL, '2026-07-09 15:10:52', '2026-07-09 15:11:07');
INSERT INTO `t_task_plan` VALUES (153, 'Z1783581320393', '移库', 0, 1, 'CANCELLED', 'ST-03-02-18-4', 'ST-04-01-20-1', NULL, '2026-07-09 15:15:44', '2026-07-09 15:16:26');
INSERT INTO `t_task_plan` VALUES (154, 'Z1783581342586', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-15-1', 'ST-04-02-20-1', NULL, '2026-07-09 15:16:57', '2026-07-09 17:01:17');
INSERT INTO `t_task_plan` VALUES (155, 'Z1783581408502', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-26-1', 'ST-02-01-29-1', NULL, '2026-07-09 15:17:58', '2026-07-09 17:01:53');
INSERT INTO `t_task_plan` VALUES (156, 'Z1783587666704', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-01-20-1', 'ST-04-02-20-1', NULL, '2026-07-09 17:02:14', '2026-07-09 17:54:38');
INSERT INTO `t_task_plan` VALUES (157, 'Z1783651931438', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-10 10:54:06', '2026-07-11 09:05:06');
INSERT INTO `t_task_plan` VALUES (158, 'Z1783666059103', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-01-30-1', NULL, '2026-07-10 14:47:56', '2026-07-10 14:48:07');
INSERT INTO `t_task_plan` VALUES (159, 'Z1783731888731', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-01-31-1', NULL, '2026-07-11 09:05:19', '2026-07-11 09:05:22');
INSERT INTO `t_task_plan` VALUES (160, 'Z1783731917925', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-01-31-1', NULL, '2026-07-11 09:06:18', '2026-07-11 09:06:32');
INSERT INTO `t_task_plan` VALUES (161, 'Z1783731972399', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-01-31-1', NULL, '2026-07-11 09:11:36', '2026-07-11 09:14:06');
INSERT INTO `t_task_plan` VALUES (162, 'VAC-UI-1783735172282', '出库缓存区腾位', 0, 1, 'CANCELLED', 'ST-04-02-20-1', 'ST-01-02-26-1', NULL, '2026-07-11 10:00:54', '2026-07-11 10:01:20');
INSERT INTO `t_task_plan` VALUES (163, 'VAC-UI-1783735172281', '出库缓存区腾位', 0, 1, 'CANCELLED', 'ST-04-02-21-1', 'ST-01-01-25-1', NULL, '2026-07-11 10:00:54', '2026-07-11 10:01:23');
INSERT INTO `t_task_plan` VALUES (164, 'Z1783735298892', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-20-1', 'ST-04-02-19-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:02:59');
INSERT INTO `t_task_plan` VALUES (165, 'Z1783735252041', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-17-1', 'ST-04-02-17-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:01');
INSERT INTO `t_task_plan` VALUES (166, 'Z1783735293908', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-18-1', 'ST-04-02-20-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:03');
INSERT INTO `t_task_plan` VALUES (167, 'Z1783735301890', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-21-1', 'ST-04-02-16-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:05');
INSERT INTO `t_task_plan` VALUES (168, 'Z1783735296826', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-19-1', 'ST-04-02-18-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:07');
INSERT INTO `t_task_plan` VALUES (169, 'Z1783735304079', '出库(直运)', 1, 1, 'DONE', 'ST-04-01-22-1', 'ST-04-02-21-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:09');
INSERT INTO `t_task_plan` VALUES (170, 'Z1783735211688', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-03-02-28-1', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:12');
INSERT INTO `t_task_plan` VALUES (171, 'Z1783735306861', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-02-29-1', NULL, '2026-07-11 10:07:01', '2026-07-11 10:20:50');
INSERT INTO `t_task_plan` VALUES (172, 'Z1783737900996', '出库', 0, 2, 'CANCELLED', 'ST-03-02-18-1', 'ST-04-02-20-1', NULL, '2026-07-11 11:44:57', '2026-07-11 11:45:28');
INSERT INTO `t_task_plan` VALUES (173, 'Z1783741370115', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-18-1', 'ST-04-02-16-1', NULL, '2026-07-11 11:45:04', '2026-07-11 11:45:31');
INSERT INTO `t_task_plan` VALUES (174, 'Z1783741411200', '出库(直运)', 0, 1, 'CANCELLED', 'ST-04-01-19-1', 'ST-04-02-17-1', NULL, '2026-07-11 11:45:05', '2026-07-11 11:45:33');
INSERT INTO `t_task_plan` VALUES (175, 'Z1783751625880', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-20-1', 'ST-04-02-20-1', NULL, '2026-07-11 14:34:09', '2026-07-11 23:27:07');
INSERT INTO `t_task_plan` VALUES (176, 'Z1783751642866', '入库', 2, 2, 'DONE', 'ST-04-02-25-1', 'ST-03-01-29-1', NULL, '2026-07-11 14:59:29', '2026-07-11 23:27:10');
INSERT INTO `t_task_plan` VALUES (177, 'Z1783991434511', '移库', 0, 1, 'CANCELLED', 'ST-02-01-16-1', 'ST-02-01-20-1', 'SYSTEM', '2026-07-14 09:10:48', '2026-07-14 10:32:22');
INSERT INTO `t_task_plan` VALUES (178, 'AUTO-260714000508', '跨区补空架', 0, 1, 'CANCELLED', 'ST-04-02-22-1', 'ST-04-02-24-1', 'SYSTEM', '2026-07-14 09:11:38', '2026-07-14 09:12:47');
INSERT INTO `t_task_plan` VALUES (179, 'AUTO-260714000509', '跨区补空架', 0, 1, 'CANCELLED', 'ST-04-02-21-1', 'ST-04-02-25-1', 'SYSTEM', '2026-07-14 09:12:08', '2026-07-14 09:12:50');
INSERT INTO `t_task_plan` VALUES (180, 'Z1783994391273', '入库', 2, 2, 'DONE', 'ST-04-02-25-1', 'ST-03-02-30-1', 'SYSTEM', '2026-07-14 10:01:16', '2026-07-14 10:32:22');
INSERT INTO `t_task_plan` VALUES (181, 'WMS000001', '移库', 1, 1, 'DONE', 'ST-02-02-20-1', 'ST-01-01-19-1', 'WMS', '2026-07-14 10:03:18', '2026-07-14 10:05:42');
INSERT INTO `t_task_plan` VALUES (182, 'AUTO-260714000515', '跨区补空架', 1, 1, 'DONE', 'ST-04-02-21-1', 'ST-04-02-24-1', 'SYSTEM', '2026-07-14 10:03:39', '2026-07-14 10:05:48');
INSERT INTO `t_task_plan` VALUES (183, 'Z1784086359180', '移库', 1, 1, 'DONE', 'ST-02-02-18-1', 'ST-02-02-21-1', 'SYSTEM', '2026-07-15 11:32:58', '2026-07-15 11:55:39');
INSERT INTO `t_task_plan` VALUES (184, 'WMS000002', '移库', 0, 1, 'CANCELLED', 'ST-02-02-21-1', 'ST-02-02-18-1', 'WMS', '2026-07-15 11:56:16', '2026-07-15 12:02:38');
INSERT INTO `t_task_plan` VALUES (185, 'WMS000003', '移库', 0, 1, 'CANCELLED', 'ST-02-02-21-1', 'ST-02-02-18-1', 'WMS', '2026-07-15 12:02:56', '2026-07-15 12:06:18');
INSERT INTO `t_task_plan` VALUES (186, 'WMS000004', '移库', 1, 1, 'DONE', 'ST-02-02-21-1', 'ST-02-02-18-1', 'WMS', '2026-07-15 12:06:34', '2026-07-15 12:07:51');
INSERT INTO `t_task_plan` VALUES (187, 'WMS000005', '移库', 1, 1, 'DONE', 'ST-02-02-18-1', 'ST-03-02-22-1', 'WMS', '2026-07-15 12:35:20', '2026-07-15 12:43:55');
INSERT INTO `t_task_plan` VALUES (188, 'WMS000006', '移库', 1, 1, 'DONE', 'ST-04-01-14-1', 'ST-02-01-11-1', 'WMS', '2026-07-15 12:42:47', '2026-07-15 12:45:18');
INSERT INTO `t_task_plan` VALUES (189, 'WMS000007', '移库', 1, 1, 'DONE', 'ST-03-02-22-1', 'ST-05-01-14-1', 'WMS', '2026-07-15 12:44:30', '2026-07-15 12:49:37');
INSERT INTO `t_task_plan` VALUES (190, 'WMS000008', '移库', 1, 1, 'DONE', 'ST-02-01-11-1', 'ST-01-02-21-1', 'WMS', '2026-07-15 12:46:25', '2026-07-15 12:49:49');
INSERT INTO `t_task_plan` VALUES (191, 'WMS000009', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-01-18-1', 'WMS', '2026-07-15 12:51:46', '2026-07-15 13:00:15');
INSERT INTO `t_task_plan` VALUES (192, 'WMS000010', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-01-18-1', 'WMS', '2026-07-15 13:00:34', '2026-07-15 13:01:01');
INSERT INTO `t_task_plan` VALUES (193, 'WMS000011', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-01-18-1', 'WMS', '2026-07-15 13:01:54', '2026-07-15 13:04:21');
INSERT INTO `t_task_plan` VALUES (194, 'WMS000012', '出库', 2, 2, 'DONE', 'ST-01-02-21-1', 'ST-04-02-20-1', 'WMS', '2026-07-15 13:02:46', '2026-07-15 13:09:32');
INSERT INTO `t_task_plan` VALUES (195, 'WMS000013', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-01-18-1', 'WMS', '2026-07-15 13:32:21', '2026-07-15 13:36:27');
INSERT INTO `t_task_plan` VALUES (196, 'WMS000015', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-01-01-27-1', 'WMS', '2026-07-15 14:58:57', '2026-07-15 14:59:47');
INSERT INTO `t_task_plan` VALUES (197, 'WMS000016', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-01-01-04-1', 'WMS', '2026-07-15 15:00:11', '2026-07-15 15:01:22');
INSERT INTO `t_task_plan` VALUES (198, 'WMS000017', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-01-01-04-1', 'WMS', '2026-07-15 15:02:26', '2026-07-15 15:08:39');
INSERT INTO `t_task_plan` VALUES (199, 'Z1784098919605', '入库', 2, 2, 'DONE', 'ST-04-02-25-1', 'ST-02-01-29-1', 'SYSTEM', '2026-07-15 15:08:03', '2026-07-15 15:08:42');
INSERT INTO `t_task_plan` VALUES (200, 'WMS000018', '出库', 2, 2, 'DONE', 'ST-01-01-04-1', 'ST-04-02-20-1', 'WMS', '2026-07-15 15:33:09', '2026-07-15 15:33:46');
INSERT INTO `t_task_plan` VALUES (201, 'WMS000019', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-01-01-04-1', 'WMS', '2026-07-15 15:34:30', '2026-07-15 15:34:45');
INSERT INTO `t_task_plan` VALUES (202, 'WMS000020', '出库', 2, 2, 'DONE', 'ST-01-01-04-1', 'ST-04-02-20-1', 'WMS', '2026-07-15 15:35:02', '2026-07-15 15:35:37');
INSERT INTO `t_task_plan` VALUES (203, 'Z1784101550886', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-01-02-29-1', 'SYSTEM', '2026-07-15 15:54:26', '2026-07-15 16:05:47');
INSERT INTO `t_task_plan` VALUES (204, 'Z1784109613285', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-02-19-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-15 18:02:32', '2026-07-15 18:03:04');
INSERT INTO `t_task_plan` VALUES (205, 'AUTO-260716000518', '跨区补空架', 0, 1, 'CANCELLED', 'ST-01-01-26-1', 'ST-04-02-24-1', 'SYSTEM', '2026-07-16 13:18:43', '2026-07-16 13:39:17');
INSERT INTO `t_task_plan` VALUES (206, 'Z1784180374200', '出库', 2, 2, 'DONE', 'ST-01-01-19-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-16 13:39:45', '2026-07-16 13:41:18');
INSERT INTO `t_task_plan` VALUES (207, 'Z1784180335966', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-01-28-1', 'SYSTEM', '2026-07-16 13:39:45', '2026-07-16 13:41:15');
INSERT INTO `t_task_plan` VALUES (208, 'Z1784181310476', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-01-02-31-1', 'SYSTEM', '2026-07-16 13:57:20', '2026-07-16 13:58:29');
INSERT INTO `t_task_plan` VALUES (209, 'Z1784181434290', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-17-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-16 13:57:20', '2026-07-16 13:58:35');
INSERT INTO `t_task_plan` VALUES (210, 'Z1784181436290', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-01-02-30-1', 'SYSTEM', '2026-07-16 13:59:30', '2026-07-16 14:48:55');
INSERT INTO `t_task_plan` VALUES (211, 'Z1784181548364', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-16-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-16 13:59:30', '2026-07-16 14:49:10');
INSERT INTO `t_task_plan` VALUES (212, 'Z1784251797425', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-01-02-20-1', 'SYSTEM', '2026-07-17 09:32:59', '2026-07-17 09:33:42');
INSERT INTO `t_task_plan` VALUES (213, 'Z1784257308504', '出库', 2, 2, 'DONE', 'ST-01-02-20-1', 'ST-04-02-21-1', 'SYSTEM', '2026-07-17 11:01:54', '2026-07-17 11:02:05');
INSERT INTO `t_task_plan` VALUES (214, 'Z1784261684863', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-02-29-1', 'SYSTEM', '2026-07-17 12:15:30', '2026-07-17 12:16:25');
INSERT INTO `t_task_plan` VALUES (215, 'Z1784262298108', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-02-28-1', 'SYSTEM', '2026-07-17 12:28:36', '2026-07-17 12:28:58');
INSERT INTO `t_task_plan` VALUES (216, 'Z1784262501562', '出库(含补空架)', 3, 3, 'DONE', 'ST-02-01-17-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-17 12:28:44', '2026-07-17 12:29:07');
INSERT INTO `t_task_plan` VALUES (217, 'Z1784266649666', '出库', 2, 2, 'DONE', 'ST-02-02-28-1', 'ST-04-02-21-1', 'SYSTEM', '2026-07-17 13:38:48', '2026-07-17 13:38:57');
INSERT INTO `t_task_plan` VALUES (218, 'Z1784273050633', '入库(含腾位)', 0, 3, 'CANCELLED', 'ST-04-02-24-1', 'ST-02-01-31-1', 'SYSTEM', '2026-07-17 15:35:36', '2026-07-17 15:36:21');
INSERT INTO `t_task_plan` VALUES (219, 'Z1784273721880', '出库', 0, 2, 'CANCELLED', 'ST-02-01-19-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-17 15:35:36', '2026-07-17 15:36:07');
INSERT INTO `t_task_plan` VALUES (220, 'Z1784273795728', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-19-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-17 15:36:43', '2026-07-17 15:37:46');
INSERT INTO `t_task_plan` VALUES (221, 'Z1784273731097', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-02-01-31-1', 'SYSTEM', '2026-07-17 15:36:43', '2026-07-17 15:37:43');
INSERT INTO `t_task_plan` VALUES (222, 'Z1784300589229', '余料回库', 2, 2, 'DONE', 'ST-04-02-21-1', 'ST-03-01-20-1', 'SYSTEM', '2026-07-17 23:03:30', '2026-07-17 23:18:29');
INSERT INTO `t_task_plan` VALUES (223, 'Z1784357818205', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-02-02-30-1', 'SYSTEM', '2026-07-18 15:14:25', '2026-07-18 15:31:28');
INSERT INTO `t_task_plan` VALUES (224, 'Z1784358854621', '出库', 2, 2, 'DONE', 'ST-03-01-20-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-18 15:14:25', '2026-07-18 15:31:33');
INSERT INTO `t_task_plan` VALUES (225, 'Z1784361454164', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-02-11-1', 'ST-04-02-20-1', 'WMS', '2026-07-18 16:06:25', '2026-07-18 16:06:37');
INSERT INTO `t_task_plan` VALUES (226, 'Z1784363346890', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-02-12-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-18 16:29:33', '2026-07-18 16:31:38');
INSERT INTO `t_task_plan` VALUES (227, 'Z1784377857433', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-03-01-19-1', 'ST-04-02-21-1', 'SYSTEM', '2026-07-18 20:31:33', '2026-07-18 21:19:02');
INSERT INTO `t_task_plan` VALUES (228, 'Z1784377882698', '出库(含补空架)', 3, 3, 'DONE', 'ST-03-01-19-1', 'ST-04-02-22-1', 'SYSTEM', '2026-07-18 21:19:49', '2026-07-18 21:20:32');
INSERT INTO `t_task_plan` VALUES (229, 'Z1784390088809', '移库', 1, 1, 'DONE', 'ST-02-02-15-1', 'ST-02-02-29-1', 'SYSTEM', '2026-07-18 23:58:50', '2026-07-19 00:03:15');
INSERT INTO `t_task_plan` VALUES (230, 'Z1784390363026', '出库(含补空架)', 3, 3, 'DONE', 'ST-01-01-20-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-19 00:02:55', '2026-07-19 00:03:47');
INSERT INTO `t_task_plan` VALUES (231, 'Z1784390329045', '入库', 2, 2, 'DONE', 'ST-04-02-24-1', 'ST-03-02-29-1', 'SYSTEM', '2026-07-19 00:03:02', '2026-07-19 00:03:42');
INSERT INTO `t_task_plan` VALUES (232, 'Z1784434857326', '移库', 0, 1, 'CANCELLED', 'ST-03-01-18-1', 'ST-01-02-19-4', 'SYSTEM', '2026-07-19 13:14:30', '2026-07-19 13:14:46');
INSERT INTO `t_task_plan` VALUES (233, 'Z1784438067883', '移库', 0, 1, 'CANCELLED', 'ST-03-01-18-1', 'ST-01-02-28-1', 'SYSTEM', '2026-07-19 13:14:54', '2026-07-19 15:01:25');
INSERT INTO `t_task_plan` VALUES (234, 'Z1784439032853', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-02-02-21-1', 'ST-04-02-20-1', 'SYSTEM', '2026-07-19 15:33:43', '2026-07-20 09:41:00');
INSERT INTO `t_task_plan` VALUES (235, 'Z1784509613478', '移库', 0, 1, 'CANCELLED', 'ST-03-01-09-1', 'ST-03-01-14-1', 'SYSTEM', '2026-07-20 09:07:13', '2026-07-20 09:40:57');
INSERT INTO `t_task_plan` VALUES (236, 'Z1784509677135', '出库(含补空架)', 0, 3, 'CANCELLED', 'ST-01-01-30-1', 'ST-04-02-21-1', 'SYSTEM', '2026-07-20 09:08:14', '2026-07-20 09:40:49');
INSERT INTO `t_task_plan` VALUES (237, 'Z1784509631588', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-03-01-32-1', 'SYSTEM', '2026-07-20 09:08:14', '2026-07-20 09:40:54');
INSERT INTO `t_task_plan` VALUES (238, 'Z1784518843701', '入库(含腾位)', 3, 3, 'DONE', 'ST-04-02-24-1', 'ST-01-01-31-1', 'SYSTEM', '2026-07-20 11:42:58', '2026-07-20 11:43:22');
INSERT INTO `t_task_plan` VALUES (239, 'Z1784542399515', '入库', 0, 2, 'CANCELLED', 'ST-04-02-24-1', 'ST-02-02-22-1', 'SYSTEM', '2026-07-20 18:20:48', '2026-07-21 08:51:45');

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
                                `priority` int(11) NULL DEFAULT 0 COMMENT '步骤优先级',
                                `parallel_group` int(11) NULL DEFAULT 0 COMMENT '并行分组：0=单步 1=组1 2=组2（尾单并行）',
                                PRIMARY KEY (`id`) USING BTREE,
                                UNIQUE INDEX `uk_step_id`(`step_id`) USING BTREE,
                                INDEX `idx_task_no`(`task_no`) USING BTREE,
                                INDEX `idx_status`(`status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 454 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务步骤表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_task_step
-- ----------------------------
INSERT INTO `t_task_step` VALUES (118, 'STEP_0b07aeaeafde4595', 'VAC-UI-1783234026778', 1, 'LATENT', 'ST-04-02-21-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_0b07aeaeafde4595', 'CANCELLED', '任务已取消', '2026-07-05 14:47:27', '2026-07-05 14:49:37', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_0b07aeaeafde4595\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (119, 'STEP_a212b90d3b404c33', 'Z1783247788259', 1, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a212b90d3b404c33', 'CANCELLED', '任务已取消', '2026-07-05 18:59:43', '2026-07-05 19:00:12', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_a212b90d3b404c33\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (120, 'STEP_05b5ea8a912d4360', 'Z1783247788259', 2, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-05 18:59:43', '2026-07-05 19:00:12', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_05b5ea8a912d4360\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (121, 'STEP_774f68aac0244676', 'Z1783247788259', 3, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-05 18:59:43', '2026-07-05 19:00:12', '{\"targetCode\":\"ST-01-01-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_774f68aac0244676\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (122, 'STEP_bd1d5ae6c11b4602', 'Z1783249178207', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_bd1d5ae6c11b4602', 'DONE', NULL, '2026-07-05 19:05:07', '2026-07-05 19:05:16', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_bd1d5ae6c11b4602\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (123, 'STEP_d0c0df1325224acb', 'Z1783249575062', 1, 'CARRY', 'ST-04-02-20-1', 'ST-04-01-16-1', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_d0c0df1325224acb', 'CANCELLED', '任务已取消', '2026-07-05 19:10:03', '2026-07-05 19:10:10', '{\"targetCode\":\"ST-04-01-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_d0c0df1325224acb\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (124, 'STEP_e94c3d2aa9404966', 'Z1783249800422', 1, 'LATENT', 'ST-04-02-20-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e94c3d2aa9404966', 'CANCELLED', '任务已取消', '2026-07-05 19:10:23', '2026-07-05 19:10:35', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_e94c3d2aa9404966\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (125, 'STEP_5ad7850ad92841d9', 'Z1783249800422', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-20-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-05 19:10:23', '2026-07-05 19:10:35', '{\"targetCode\":\"ST-02-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_5ad7850ad92841d9\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (126, 'STEP_3f933bf2e4474e51', 'Z1783249817112', 1, 'CARRY', 'ST-04-02-20-1', 'ST-04-01-20-1', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_3f933bf2e4474e51', 'CANCELLED', '任务已取消', '2026-07-05 19:10:44', '2026-07-05 19:21:53', '{\"targetCode\":\"ST-04-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_3f933bf2e4474e51\"}', NULL, 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (127, 'STEP_8f5732aa86c94a35', 'Z1783250582981', 1, 'CARRY', 'ST-04-02-16-1', 'ST-04-01-15-1', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_8f5732aa86c94a35', 'DONE', NULL, '2026-07-05 19:23:13', '2026-07-05 19:23:19', '{\"targetCode\":\"ST-04-01-15-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-16-1\",\"batchNumber\":\"STEP_8f5732aa86c94a35\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (128, 'STEP_3d13e56b00ab460b', 'Z1783250592384', 1, 'CARRY', 'ST-04-01-15-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_3d13e56b00ab460b', 'DONE', NULL, '2026-07-05 19:23:25', '2026-07-05 19:23:29', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-15-1\",\"batchNumber\":\"STEP_3d13e56b00ab460b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (129, 'STEP_f19079b62c7043e1', 'VAC-UI-1783301455000', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_f19079b62c7043e1', 'CANCELLED', '任务已取消', '2026-07-06 09:33:31', '2026-07-06 09:33:44', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_f19079b62c7043e1\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (130, 'STEP_4bad20d61f014570', 'VAC-UI-1783301455001', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_4bad20d61f014570', 'CANCELLED', '任务已取消', '2026-07-06 09:33:55', '2026-07-06 09:34:00', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_4bad20d61f014570\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (131, 'STEP_a5077f7278d14124', 'VAC-UI-1783301819933', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a5077f7278d14124', 'CANCELLED', '任务已取消', '2026-07-06 09:37:13', '2026-07-06 09:37:17', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_a5077f7278d14124\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (132, 'STEP_3b0a9e0f7c454292', 'VAC-UI-1783302139007', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_3b0a9e0f7c454292', 'CANCELLED', '任务已取消', '2026-07-06 09:42:36', '2026-07-06 09:42:43', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_3b0a9e0f7c454292\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (133, 'STEP_e42b5d05b321490b', 'VAC-UI-1783302355591', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e42b5d05b321490b', 'CANCELLED', '任务已取消', '2026-07-06 09:46:38', '2026-07-06 09:49:43', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_e42b5d05b321490b\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (134, 'STEP_98ccd3d41ee84778', 'VAC-UI-1783302572608', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_98ccd3d41ee84778', 'DONE', NULL, '2026-07-06 09:49:49', '2026-07-06 09:49:56', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_98ccd3d41ee84778\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (135, 'STEP_b1436a3ce6d84a8d', 'Z1783302587639', 1, 'LATENT', 'ST-04-02-21-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b1436a3ce6d84a8d', 'DONE', NULL, '2026-07-06 09:50:00', '2026-07-06 09:50:11', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_b1436a3ce6d84a8d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (136, 'STEP_7a3813dc5952417a', 'Z1783302587639', 2, 'CARRY', 'ST-02-01-20-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_7a3813dc5952417a', 'DONE', NULL, '2026-07-06 09:50:00', '2026-07-06 09:50:13', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-20-1\",\"batchNumber\":\"STEP_7a3813dc5952417a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (137, 'STEP_923ed67b6c97439d', 'Z1783302587639', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_923ed67b6c97439d', 'DONE', NULL, '2026-07-06 09:50:00', '2026-07-06 09:50:15', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_923ed67b6c97439d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (138, 'STEP_700b449e0db24104', 'VAC-UI-1783302572612', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_700b449e0db24104', 'CANCELLED', '任务已取消', '2026-07-06 09:55:37', '2026-07-06 09:55:46', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_700b449e0db24104\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (139, 'STEP_d4cccfee1c8d4c84', 'Z1783416602537', 1, 'CARRY', 'ST-03-01-22-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_d4cccfee1c8d4c84', 'CANCELLED', '任务已取消', '2026-07-07 17:36:06', '2026-07-07 17:36:10', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-22-1\",\"batchNumber\":\"STEP_d4cccfee1c8d4c84\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (140, 'STEP_df6e87c7bc2a451d', 'Z1783416602537', 2, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-07 17:36:06', '2026-07-07 17:36:10', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_df6e87c7bc2a451d\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (141, 'STEP_5abd3142185240fc', 'AUTO-260707000077', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5abd3142185240fc', 'CANCELLED', '任务已取消', '2026-07-07 17:36:32', '2026-07-07 19:10:57', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_5abd3142185240fc\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (142, 'STEP_420ff2be3d0b4c3a', 'AUTO-260707000089', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_420ff2be3d0b4c3a', 'CANCELLED', '任务已取消', '2026-07-07 19:11:13', '2026-07-08 11:01:18', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_420ff2be3d0b4c3a\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (143, 'STEP_43c6f57821ae49ec', 'AUTO-260708000249', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_43c6f57821ae49ec', 'CANCELLED', '任务已取消', '2026-07-08 11:01:42', '2026-07-08 11:16:17', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_43c6f57821ae49ec\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (144, 'STEP_e65abf19444d4db8', 'AUTO-260708000271', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e65abf19444d4db8', 'CANCELLED', '任务已取消', '2026-07-08 11:16:23', '2026-07-08 11:24:31', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_e65abf19444d4db8\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (145, 'STEP_f2900a8bb2ff4a11', 'AUTO-260708000276', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_f2900a8bb2ff4a11', 'CANCELLED', '任务已取消', '2026-07-08 11:27:54', '2026-07-08 11:32:48', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_f2900a8bb2ff4a11\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (146, 'STEP_a9add35256664880', 'AUTO-260708000286', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a9add35256664880', 'CANCELLED', '任务已取消', '2026-07-08 13:45:31', '2026-07-08 13:45:46', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_a9add35256664880\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (147, 'STEP_d100a1e8788a41c0', 'Z1783489501838', 1, 'LATENT', 'ST-03-01-26-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d100a1e8788a41c0', 'DONE', NULL, '2026-07-08 13:50:28', '2026-07-08 13:50:45', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_d100a1e8788a41c0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (148, 'STEP_4521acd7d80046cc', 'Z1783489501838', 2, 'CARRY', 'ST-02-02-27-4', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_4521acd7d80046cc', 'DONE', NULL, '2026-07-08 13:50:28', '2026-07-08 13:50:55', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-27-4\",\"batchNumber\":\"STEP_4521acd7d80046cc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (149, 'STEP_1f4761c292604b4c', 'Z1783489501838', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_1f4761c292604b4c', 'DONE', NULL, '2026-07-08 13:50:28', '2026-07-08 13:51:02', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_1f4761c292604b4c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (150, 'STEP_b75e6b6c781d4d36', 'AUTO-260708000287', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b75e6b6c781d4d36', 'DONE', NULL, '2026-07-08 14:24:48', '2026-07-08 14:25:15', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_b75e6b6c781d4d36\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (151, 'STEP_9d26470a46974830', 'AUTO-260708000288', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_9d26470a46974830', 'DONE', NULL, '2026-07-08 14:25:18', '2026-07-08 14:25:36', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_9d26470a46974830\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (152, 'STEP_5b0eeba4e6b14cfa', 'AUTO-260708000289', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5b0eeba4e6b14cfa', 'CANCELLED', '任务已取消', '2026-07-08 14:25:48', '2026-07-08 14:25:54', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_5b0eeba4e6b14cfa\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (153, 'STEP_59eb47ba436146a2', 'AUTO-260708000290', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_59eb47ba436146a2', 'CANCELLED', '任务已取消', '2026-07-08 14:26:37', '2026-07-08 14:42:59', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_59eb47ba436146a2\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (154, 'STEP_d21e2ffe867943da', 'AUTO-260708000291', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d21e2ffe867943da', 'CANCELLED', '任务已取消', '2026-07-08 14:27:07', '2026-07-08 14:43:02', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_d21e2ffe867943da\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (155, 'STEP_19fde44a650b45e4', 'AUTO-260708000292', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_19fde44a650b45e4', 'CANCELLED', '任务已取消', '2026-07-08 14:27:37', '2026-07-08 14:43:04', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_19fde44a650b45e4\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (156, 'STEP_584fd7f43ab84622', 'AUTO-260708000293', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_584fd7f43ab84622', 'DONE', NULL, '2026-07-08 14:48:33', '2026-07-08 15:12:22', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_584fd7f43ab84622\"}', NULL, 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (157, 'STEP_5c3e0bf2f8004f61', 'AUTO-260708000294', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', NULL, 'CANCELLED', '任务已取消', '2026-07-08 14:52:05', '2026-07-08 15:05:45', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_5c3e0bf2f8004f61\"}', NULL, 0, NULL, NULL, NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (158, 'STEP_20369a7bfcd54672', 'AUTO-260708000295', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_20369a7bfcd54672', 'DONE', NULL, '2026-07-08 14:52:35', '2026-07-08 15:12:26', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_20369a7bfcd54672\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (159, 'STEP_d2d6792b4ff34675', 'Z1783494323912', 1, 'LATENT', 'ST-02-01-26-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d2d6792b4ff34675', 'DONE', NULL, '2026-07-08 15:05:54', '2026-07-08 15:12:29', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_d2d6792b4ff34675\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (160, 'STEP_6316c80ed437495e', 'Z1783494323912', 2, 'CARRY', 'ST-01-01-21-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_6316c80ed437495e', 'DONE', NULL, '2026-07-08 15:05:54', '2026-07-08 15:12:31', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-21-1\",\"batchNumber\":\"STEP_6316c80ed437495e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (161, 'STEP_7d0a55693cf94381', 'Z1783494323912', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_7d0a55693cf94381', 'DONE', NULL, '2026-07-08 15:05:54', '2026-07-08 15:12:41', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_7d0a55693cf94381\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (162, 'STEP_1e7ff6297c5142df', 'Z1783494896737', 1, 'LATENT', 'ST-02-02-26-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_1e7ff6297c5142df', 'DONE', NULL, '2026-07-08 15:15:36', '2026-07-08 15:37:38', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_1e7ff6297c5142df\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (163, 'STEP_128759c819fc49d7', 'Z1783494896737', 2, 'CARRY', 'ST-01-01-22-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_128759c819fc49d7', 'DONE', NULL, '2026-07-08 15:15:36', '2026-07-08 15:38:07', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-22-1\",\"batchNumber\":\"STEP_128759c819fc49d7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (164, 'STEP_72b09339928f40d6', 'Z1783494896737', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_72b09339928f40d6', 'DONE', NULL, '2026-07-08 15:15:36', '2026-07-08 15:50:18', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_72b09339928f40d6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (165, 'STEP_e10d26429aec4175', 'AUTO-260708000302', 1, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e10d26429aec4175', 'DONE', NULL, '2026-07-08 15:15:56', '2026-07-08 15:50:15', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_e10d26429aec4175\"}', NULL, 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (166, 'STEP_faeaad1c52814f24', 'AUTO-260708000303', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_faeaad1c52814f24', 'DONE', NULL, '2026-07-08 15:16:26', '2026-07-08 15:50:21', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_faeaad1c52814f24\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (167, 'STEP_ac0bc9c5b0f44c00', 'AUTO-260708000364', 1, 'LATENT', 'ST-03-02-25-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_ac0bc9c5b0f44c00', 'DONE', NULL, '2026-07-08 15:53:52', '2026-07-08 16:50:32', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_ac0bc9c5b0f44c00\"}', NULL, 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (168, 'STEP_456d86f15b5645eb', 'Z1783497082541', 1, 'LATENT', 'ST-02-01-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_456d86f15b5645eb', 'CANCELLED', '任务已取消', '2026-07-08 15:54:02', '2026-07-08 16:51:01', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_456d86f15b5645eb\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (169, 'STEP_7058c0a445124469', 'Z1783497082541', 2, 'CARRY', 'ST-01-02-19-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-08 15:54:02', '2026-07-08 16:51:01', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-19-1\",\"batchNumber\":\"STEP_7058c0a445124469\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (170, 'STEP_d8ce42b0f9634df4', 'Z1783497082541', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-08 15:54:02', '2026-07-08 16:51:01', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_d8ce42b0f9634df4\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (171, 'STEP_dcc70fc597b44a66', 'Z1783500456054', 1, 'LATENT', 'ST-02-01-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_dcc70fc597b44a66', 'DONE', NULL, '2026-07-08 16:51:25', '2026-07-08 16:52:55', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_dcc70fc597b44a66\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (172, 'STEP_287904a6c52f4196', 'Z1783500456054', 2, 'CARRY', 'ST-01-02-19-2', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_287904a6c52f4196', 'DONE', NULL, '2026-07-08 16:51:25', '2026-07-08 16:53:09', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-19-2\",\"batchNumber\":\"STEP_287904a6c52f4196\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (173, 'STEP_190ad76bcde24ca8', 'Z1783500456054', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_190ad76bcde24ca8', 'DONE', NULL, '2026-07-08 16:51:25', '2026-07-08 16:53:20', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_190ad76bcde24ca8\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (174, 'STEP_25fd80bf2cbc4820', 'Z1783500922215', 1, 'LATENT', 'ST-04-02-21-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_25fd80bf2cbc4820', 'DONE', NULL, '2026-07-08 16:55:42', '2026-07-08 16:55:50', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_25fd80bf2cbc4820\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (175, 'STEP_8f776cfdb2fd4d09', 'Z1783500922215', 2, 'CARRY', 'ST-01-01-19-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_8f776cfdb2fd4d09', 'DONE', NULL, '2026-07-08 16:55:42', '2026-07-08 16:55:56', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-19-1\",\"batchNumber\":\"STEP_8f776cfdb2fd4d09\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (176, 'STEP_e7a4f35d94e24304', 'Z1783500922215', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e7a4f35d94e24304', 'DONE', NULL, '2026-07-08 16:55:42', '2026-07-08 16:56:02', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_e7a4f35d94e24304\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (177, 'STEP_d9d867fa54e34a5d', 'Z1783500938755', 1, 'LATENT', 'ST-02-02-25-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d9d867fa54e34a5d', 'DONE', NULL, '2026-07-08 16:56:39', '2026-07-08 16:56:47', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-25-1\",\"batchNumber\":\"STEP_d9d867fa54e34a5d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (178, 'STEP_119394b055034d48', 'Z1783500938755', 2, 'CARRY', 'ST-01-01-19-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_119394b055034d48', 'DONE', NULL, '2026-07-08 16:56:39', '2026-07-08 16:56:50', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-19-1\",\"batchNumber\":\"STEP_119394b055034d48\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (179, 'STEP_8f9c1dba46084674', 'Z1783500938755', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_8f9c1dba46084674', 'DONE', NULL, '2026-07-08 16:56:39', '2026-07-08 16:56:54', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_8f9c1dba46084674\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (180, 'STEP_96a307233c8c4daa', 'AUTO-260708000488', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_96a307233c8c4daa', 'DONE', NULL, '2026-07-08 18:17:20', '2026-07-08 18:17:49', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_96a307233c8c4daa\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (181, 'STEP_1a8fdb2922954f34', 'Z1783505811590', 1, 'LATENT', 'ST-02-02-26-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_1a8fdb2922954f34', 'DONE', NULL, '2026-07-08 18:18:07', '2026-07-08 18:18:18', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_1a8fdb2922954f34\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (182, 'STEP_5979660c145f4159', 'Z1783505811590', 2, 'CARRY', 'ST-01-01-20-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_5979660c145f4159', 'DONE', NULL, '2026-07-08 18:18:07', '2026-07-08 18:18:27', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-20-1\",\"batchNumber\":\"STEP_5979660c145f4159\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (183, 'STEP_480092a7720f4478', 'Z1783505811590', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_480092a7720f4478', 'DONE', NULL, '2026-07-08 18:18:07', '2026-07-08 18:18:30', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_480092a7720f4478\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (184, 'STEP_ca6a8688bb0c44d6', 'Z1783506457030', 1, 'CARRY', 'ST-01-01-01-1', 'ST-01-01-02-2', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_ca6a8688bb0c44d6', 'DONE', NULL, '2026-07-08 18:28:22', '2026-07-08 18:30:12', '{\"targetCode\":\"ST-01-01-02-2\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-01-1\",\"batchNumber\":\"STEP_ca6a8688bb0c44d6\"}', NULL, 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (185, 'STEP_4eb897ab6ef24715', 'Z1783506590247', 1, 'CARRY', 'ST-01-02-20-1', 'ST-01-02-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_4eb897ab6ef24715', 'DONE', NULL, '2026-07-08 18:31:10', '2026-07-08 18:31:24', '{\"targetCode\":\"ST-01-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-20-1\",\"batchNumber\":\"STEP_4eb897ab6ef24715\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (186, 'STEP_49d3587d94144823', 'Z1783506590247', 2, 'LATENT', 'ST-01-02-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_49d3587d94144823', 'DONE', NULL, '2026-07-08 18:31:10', '2026-07-08 18:31:31', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-25-1\",\"batchNumber\":\"STEP_49d3587d94144823\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (187, 'STEP_0c2121b95f4c480a', 'Z1783557193125', 1, 'LATENT', 'ST-03-01-25-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_0c2121b95f4c480a', 'DONE', NULL, '2026-07-09 08:34:07', '2026-07-09 09:19:27', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-25-1\",\"batchNumber\":\"STEP_0c2121b95f4c480a\"}', NULL, 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (188, 'STEP_a4d5e057ff6345e0', 'Z1783557193125', 2, 'CARRY', 'ST-02-02-21-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_a4d5e057ff6345e0', 'DONE', NULL, '2026-07-09 08:34:07', '2026-07-09 09:20:54', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-21-1\",\"batchNumber\":\"STEP_a4d5e057ff6345e0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (189, 'STEP_a699253ae76b415f', 'Z1783557193125', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a699253ae76b415f', 'DONE', NULL, '2026-07-09 08:34:07', '2026-07-09 09:20:59', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_a699253ae76b415f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (190, 'STEP_593fc949c6f64261', 'AUTO-260709000504', 1, 'LATENT', 'ST-03-02-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_593fc949c6f64261', 'DONE', NULL, '2026-07-09 08:34:56', '2026-07-09 09:20:33', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-26-1\",\"batchNumber\":\"STEP_593fc949c6f64261\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (191, 'STEP_ca34285881264695', 'AUTO-260709000505', 1, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', NULL, 'CANCELLED', '任务已取消', '2026-07-09 08:35:26', '2026-07-09 09:11:35', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_ca34285881264695\"}', NULL, 0, NULL, NULL, NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (192, 'STEP_f2c0cc1eae9b43b6', 'AUTO-260709000506', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_f2c0cc1eae9b43b6', 'DONE', NULL, '2026-07-09 08:35:56', '2026-07-09 09:20:34', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_f2c0cc1eae9b43b6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (193, 'STEP_fff78a2f455b425f', 'Z1783557686860', 1, 'CARRY', 'ST-04-01-18-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_fff78a2f455b425f', 'DONE', NULL, '2026-07-09 08:41:47', '2026-07-09 09:19:38', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-18-1\",\"batchNumber\":\"STEP_fff78a2f455b425f\"}', NULL, 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (194, 'STEP_20414ff9952a4d6a', 'Z1783557683792', 1, 'CARRY', 'ST-04-01-17-1', 'ST-04-02-17-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_20414ff9952a4d6a', 'DONE', NULL, '2026-07-09 08:41:47', '2026-07-09 09:19:45', '{\"targetCode\":\"ST-04-02-17-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-17-1\",\"batchNumber\":\"STEP_20414ff9952a4d6a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (195, 'STEP_f3e5e74b39ac4552', 'Z1783557241153', 1, 'CARRY', 'ST-04-01-16-1', 'ST-04-02-18-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_f3e5e74b39ac4552', 'DONE', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:31', '{\"targetCode\":\"ST-04-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-16-1\",\"batchNumber\":\"STEP_f3e5e74b39ac4552\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (196, 'STEP_00fa3ff9533441a6', 'Z1783557689812', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-22-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_00fa3ff9533441a6', 'DONE', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:35', '{\"targetCode\":\"ST-04-02-22-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_00fa3ff9533441a6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (197, 'STEP_d7527781803c4e3e', 'Z1783557692794', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-19-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_d7527781803c4e3e', 'DONE', NULL, '2026-07-09 08:41:47', '2026-07-09 09:20:40', '{\"targetCode\":\"ST-04-02-19-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_d7527781803c4e3e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (198, 'STEP_f5da13c5857b4815', 'Z1783557699691', 1, 'CARRY', 'ST-04-01-21-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_f5da13c5857b4815', 'DONE', NULL, '2026-07-09 08:51:41', '2026-07-09 09:19:42', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-21-1\",\"batchNumber\":\"STEP_f5da13c5857b4815\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (199, 'STEP_31296af7f57c4e07', 'Z1783559073151', 1, 'CARRY', 'ST-02-01-17-1', 'ST-02-01-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_31296af7f57c4e07', 'DONE', NULL, '2026-07-09 09:05:40', '2026-07-09 09:20:37', '{\"targetCode\":\"ST-02-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-17-1\",\"batchNumber\":\"STEP_31296af7f57c4e07\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (200, 'STEP_2f763938c8994c0e', 'Z1783559394378', 1, 'LATENT', 'ST-04-02-25-1', 'ST-01-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2f763938c8994c0e', 'DONE', NULL, '2026-07-09 09:11:57', '2026-07-09 09:20:55', '{\"targetCode\":\"ST-01-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_2f763938c8994c0e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (201, 'STEP_8ed7d7351bbe4f35', 'Z1783559394378', 2, 'CARRY', 'ST-01-02-25-1', 'ST-01-02-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_8ed7d7351bbe4f35', 'DONE', NULL, '2026-07-09 09:11:57', '2026-07-09 09:21:00', '{\"targetCode\":\"ST-01-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-25-1\",\"batchNumber\":\"STEP_8ed7d7351bbe4f35\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (202, 'STEP_96752e4764294a61', 'AUTO-260709000507', 1, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-27-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_96752e4764294a61', 'DONE', NULL, '2026-07-09 09:12:56', '2026-07-09 09:20:56', '{\"targetCode\":\"ST-04-02-27-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_96752e4764294a61\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (203, 'STEP_680f0bdb59be48c7', 'Z1783559510943', 1, 'LATENT', 'ST-03-01-26-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_680f0bdb59be48c7', 'DONE', NULL, '2026-07-09 09:21:36', '2026-07-09 09:22:02', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_680f0bdb59be48c7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (204, 'STEP_8430f707bbaf4b11', 'Z1783559510943', 2, 'CARRY', 'ST-02-01-20-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_8430f707bbaf4b11', 'DONE', NULL, '2026-07-09 09:21:36', '2026-07-09 09:23:33', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-20-1\",\"batchNumber\":\"STEP_8430f707bbaf4b11\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (205, 'STEP_078d0422e3d4441d', 'Z1783559510943', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_078d0422e3d4441d', 'DONE', NULL, '2026-07-09 09:21:36', '2026-07-09 09:23:35', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_078d0422e3d4441d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (206, 'STEP_26adfa0f75484767', 'Z1783560089778', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_26adfa0f75484767', 'CANCELLED', '任务已取消', '2026-07-09 09:21:45', '2026-07-09 09:23:29', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_26adfa0f75484767\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (207, 'STEP_eed500135cfe489d', 'Z1783560100915', 1, 'CARRY', 'ST-02-01-20-1', 'ST-02-02-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_eed500135cfe489d', 'CANCELLED', '任务已取消', '2026-07-09 09:23:58', '2026-07-09 09:24:05', '{\"targetCode\":\"ST-02-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-20-1\",\"batchNumber\":\"STEP_eed500135cfe489d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (208, 'STEP_55bdb14298db4f19', 'Z1783560100915', 2, 'LATENT', 'ST-02-02-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 09:23:58', '2026-07-09 09:24:05', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-25-1\",\"batchNumber\":\"STEP_55bdb14298db4f19\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (209, 'STEP_5ab5d34478684b7c', 'Z1783560231276', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_5ab5d34478684b7c', 'CANCELLED', '任务已取消', '2026-07-09 09:23:58', '2026-07-09 09:24:09', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_5ab5d34478684b7c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (210, 'STEP_857205afbb35464e', 'Z1783560234642', 1, 'LATENT', 'ST-03-01-25-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_857205afbb35464e', 'DONE', NULL, '2026-07-09 09:24:18', '2026-07-09 09:24:44', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-25-1\",\"batchNumber\":\"STEP_857205afbb35464e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (211, 'STEP_194e9804cc414f94', 'Z1783560234642', 2, 'CARRY', 'ST-02-01-20-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_194e9804cc414f94', 'DONE', NULL, '2026-07-09 09:24:18', '2026-07-09 09:48:08', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-20-1\",\"batchNumber\":\"STEP_194e9804cc414f94\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (212, 'STEP_b53a12a9bfaa46ac', 'Z1783560234642', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b53a12a9bfaa46ac', 'DONE', NULL, '2026-07-09 09:24:18', '2026-07-09 09:48:09', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_b53a12a9bfaa46ac\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (213, 'STEP_f03cc8754b824f48', 'Z1783560254509', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_f03cc8754b824f48', 'CANCELLED', '任务已取消', '2026-07-09 09:24:29', '2026-07-09 09:48:06', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_f03cc8754b824f48\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (214, 'STEP_d72e9d2916204e84', 'Z1783561934147', 1, 'LATENT', 'ST-03-01-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d72e9d2916204e84', 'DONE', NULL, '2026-07-09 09:52:37', '2026-07-09 09:52:51', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-25-1\",\"batchNumber\":\"STEP_d72e9d2916204e84\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (215, 'STEP_103be816f3674446', 'Z1783561934147', 2, 'CARRY', 'ST-01-02-18-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_103be816f3674446', 'DONE', NULL, '2026-07-09 09:52:37', '2026-07-09 09:53:06', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-18-1\",\"batchNumber\":\"STEP_103be816f3674446\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (216, 'STEP_dde7c32e830c4a6b', 'Z1783561934147', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_dde7c32e830c4a6b', 'DONE', NULL, '2026-07-09 09:52:37', '2026-07-09 09:53:17', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_dde7c32e830c4a6b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (217, 'STEP_248421d86da744a6', 'Z1783561949820', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_248421d86da744a6', 'DONE', NULL, '2026-07-09 09:52:38', '2026-07-09 09:53:00', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_248421d86da744a6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (218, 'STEP_d2cecf0722704e6a', 'Z1783563082312', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d2cecf0722704e6a', 'DONE', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:08', '{\"targetCode\":\"ST-04-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_d2cecf0722704e6a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (219, 'STEP_32e7bd69a1de421a', 'Z1783563082312', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_32e7bd69a1de421a', 'DONE', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:31', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_32e7bd69a1de421a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (220, 'STEP_b3f9c77ece4f4fc9', 'Z1783563082312', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_b3f9c77ece4f4fc9', 'DONE', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:37', '{\"targetCode\":\"ST-02-01-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_b3f9c77ece4f4fc9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (221, 'STEP_715d3cdfef0c47ef', 'Z1783563101904', 1, 'CARRY', 'ST-04-02-25-1', 'ST-04-01-29-1', 'HAS_RACK_GOODS', 'FREE', 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_715d3cdfef0c47ef', 'DONE', NULL, '2026-07-09 10:11:56', '2026-07-09 10:12:33', '{\"targetCode\":\"ST-04-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_715d3cdfef0c47ef\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (222, 'STEP_967f5b28f34f494a', 'Z1783563113123', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-27-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_967f5b28f34f494a', 'DONE', NULL, '2026-07-09 10:13:03', '2026-07-09 10:13:11', '{\"targetCode\":\"ST-04-02-27-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_967f5b28f34f494a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (223, 'STEP_2f8a61a4babd4df6', 'Z1783563113123', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2f8a61a4babd4df6', 'DONE', NULL, '2026-07-09 10:13:03', '2026-07-09 10:14:35', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_2f8a61a4babd4df6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (224, 'STEP_79d20198edda4bb7', 'Z1783563113123', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_79d20198edda4bb7', 'DONE', NULL, '2026-07-09 10:13:03', '2026-07-09 10:14:37', '{\"targetCode\":\"ST-02-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_79d20198edda4bb7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (225, 'STEP_4ba0fac24e4b44d0', 'Z1783563171123', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4ba0fac24e4b44d0', 'DONE', NULL, '2026-07-09 10:14:50', '2026-07-09 10:14:58', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_4ba0fac24e4b44d0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (226, 'STEP_304bc2e671ad4959', 'Z1783563171123', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-23-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_304bc2e671ad4959', 'DONE', NULL, '2026-07-09 10:14:50', '2026-07-09 10:15:03', '{\"targetCode\":\"ST-02-01-23-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_304bc2e671ad4959\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (227, 'STEP_44d44890d5664566', 'Z1783563727693', 1, 'LATENT', 'ST-04-02-25-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_44d44890d5664566', 'DONE', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:04', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_44d44890d5664566\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (228, 'STEP_f3a133b7323149ce', 'Z1783563727693', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-24-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_f3a133b7323149ce', 'DONE', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:29', '{\"targetCode\":\"ST-02-01-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_f3a133b7323149ce\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (229, 'STEP_b88c3e51ca324b45', 'Z1783563708192', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-28-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b88c3e51ca324b45', 'DONE', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:18', '{\"targetCode\":\"ST-04-02-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_b88c3e51ca324b45\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (230, 'STEP_df15af370ace44f5', 'Z1783563708192', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_df15af370ace44f5', 'DONE', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:25', '{\"targetCode\":\"ST-02-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_df15af370ace44f5\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (231, 'STEP_3041636fa1b94c1c', 'Z1783563708192', 3, 'CARRY', 'ST-02-01-26-1', 'ST-02-01-21-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_3041636fa1b94c1c', 'DONE', NULL, '2026-07-09 10:22:17', '2026-07-09 10:23:33', '{\"targetCode\":\"ST-02-01-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_3041636fa1b94c1c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (232, 'STEP_9646ebc718a64930', 'Z1783563733142', 1, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_9646ebc718a64930', 'DONE', NULL, '2026-07-09 10:23:57', '2026-07-09 10:24:06', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_9646ebc718a64930\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (233, 'STEP_30e15930bd474b74', 'Z1783563733142', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_30e15930bd474b74', 'DONE', NULL, '2026-07-09 10:23:57', '2026-07-09 10:24:17', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_30e15930bd474b74\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (234, 'STEP_3cae3aebdc104e1a', 'Z1783563733142', 3, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_3cae3aebdc104e1a', 'DONE', NULL, '2026-07-09 10:23:57', '2026-07-09 10:24:19', '{\"targetCode\":\"ST-02-02-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_3cae3aebdc104e1a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (235, 'STEP_b053169e5e69445c', 'Z1783565251571', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b053169e5e69445c', 'CANCELLED', '任务已取消', '2026-07-09 10:59:40', '2026-07-09 11:36:09', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_b053169e5e69445c\"}', NULL, 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (236, 'STEP_f682d0fa95774a49', 'Z1783565251571', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 10:59:40', '2026-07-09 11:36:09', '{\"targetCode\":\"ST-02-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_f682d0fa95774a49\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (237, 'STEP_1fa868d8db904028', 'Z1783565251571', 3, 'CARRY', 'ST-02-01-26-1', 'ST-02-01-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 10:59:40', '2026-07-09 11:36:09', '{\"targetCode\":\"ST-02-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_1fa868d8db904028\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (238, 'STEP_5a220a13d4eb40e9', 'Z1783568077635', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5a220a13d4eb40e9', 'DONE', NULL, '2026-07-09 11:37:48', '2026-07-09 11:39:56', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_5a220a13d4eb40e9\"}', NULL, 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (239, 'STEP_1295f084ab80491e', 'Z1783568077635', 2, 'CARRY', 'ST-02-02-20-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_1295f084ab80491e', 'DONE', NULL, '2026-07-09 11:37:48', '2026-07-09 11:40:08', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-20-1\",\"batchNumber\":\"STEP_1295f084ab80491e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (240, 'STEP_52851de7361043b9', 'Z1783568077635', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_52851de7361043b9', 'DONE', NULL, '2026-07-09 11:37:48', '2026-07-09 11:40:11', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_52851de7361043b9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (241, 'STEP_9f9b2233fb6b4cb0', 'Z1783568603838', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_9f9b2233fb6b4cb0', 'DONE', NULL, '2026-07-09 11:43:48', '2026-07-09 11:44:32', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_9f9b2233fb6b4cb0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (242, 'STEP_959c51ac5079437b', 'Z1783568603838', 2, 'CARRY', 'ST-02-02-20-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_959c51ac5079437b', 'DONE', NULL, '2026-07-09 11:43:48', '2026-07-09 11:44:34', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-20-1\",\"batchNumber\":\"STEP_959c51ac5079437b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (243, 'STEP_230ad431d16f4f21', 'Z1783568603838', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_230ad431d16f4f21', 'DONE', NULL, '2026-07-09 11:43:48', '2026-07-09 11:44:36', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_230ad431d16f4f21\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (244, 'STEP_eab7b85099274586', 'Z1783568622136', 1, 'CARRY', 'ST-03-02-19-1', 'ST-03-02-23-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_eab7b85099274586', 'DONE', NULL, '2026-07-09 11:47:53', '2026-07-09 11:48:05', '{\"targetCode\":\"ST-03-02-23-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-19-1\",\"batchNumber\":\"STEP_eab7b85099274586\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (245, 'STEP_52ec9456d68b4fd4', 'Z1783569144747', 1, 'LATENT', 'ST-04-01-26-1', 'ST-03-01-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_52ec9456d68b4fd4', 'DONE', NULL, '2026-07-09 11:52:42', '2026-07-09 11:53:12', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-26-1\",\"batchNumber\":\"STEP_52ec9456d68b4fd4\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (246, 'STEP_a45aab8fe6184f81', 'Z1783569144747', 2, 'CARRY', 'ST-03-01-20-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_a45aab8fe6184f81', 'DONE', NULL, '2026-07-09 11:52:42', '2026-07-09 11:53:18', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-20-1\",\"batchNumber\":\"STEP_a45aab8fe6184f81\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (247, 'STEP_b4983ed398c24529', 'Z1783569144747', 3, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b4983ed398c24529', 'DONE', NULL, '2026-07-09 11:52:42', '2026-07-09 11:53:22', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_b4983ed398c24529\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (248, 'STEP_53aa7c46a9bf4c55', 'Z1783569157046', 1, 'LATENT', 'ST-04-02-21-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_53aa7c46a9bf4c55', 'DONE', NULL, '2026-07-09 11:54:55', '2026-07-09 11:59:52', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_53aa7c46a9bf4c55\"}', NULL, 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (249, 'STEP_8cf96337ccd04ce4', 'Z1783569157046', 2, 'CARRY', 'ST-02-02-20-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_8cf96337ccd04ce4', 'DONE', NULL, '2026-07-09 11:54:55', '2026-07-09 11:59:54', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-20-1\",\"batchNumber\":\"STEP_8cf96337ccd04ce4\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (250, 'STEP_f65bf0bedc17454d', 'Z1783569157046', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f65bf0bedc17454d', 'DONE', NULL, '2026-07-09 11:54:55', '2026-07-09 11:59:58', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_f65bf0bedc17454d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (251, 'STEP_49b30139823d44e6', 'Z1783569574351', 1, 'LATENT', 'ST-03-02-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_49b30139823d44e6', 'CANCELLED', '任务已取消', '2026-07-09 12:00:15', '2026-07-09 12:59:35', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-26-1\",\"batchNumber\":\"STEP_49b30139823d44e6\"}', NULL, 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (252, 'STEP_3aee18854cfa41bc', 'Z1783569574351', 2, 'CARRY', 'ST-01-02-17-2', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 12:00:15', '2026-07-09 12:59:35', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-17-2\",\"batchNumber\":\"STEP_3aee18854cfa41bc\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (253, 'STEP_902457dabb4241bc', 'Z1783569574351', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 12:00:15', '2026-07-09 12:59:35', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_902457dabb4241bc\"}', NULL, 0, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (254, 'STEP_1d7999d1fda0413f', 'Z1783572196978', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-17-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_1d7999d1fda0413f', 'CANCELLED', '任务已取消', '2026-07-09 13:00:03', '2026-07-09 13:12:14', '{\"targetCode\":\"ST-04-02-17-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_1d7999d1fda0413f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (255, 'STEP_daf90d45071f4883', 'Z1783573194872', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-19-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_daf90d45071f4883', 'CANCELLED', '任务已取消', '2026-07-09 13:12:28', '2026-07-09 13:12:37', '{\"targetCode\":\"ST-04-02-19-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_daf90d45071f4883\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (256, 'STEP_905f576eeede4963', 'Z1783573943360', 1, 'LATENT', 'ST-04-01-26-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_905f576eeede4963', 'DONE', NULL, '2026-07-09 13:13:00', '2026-07-09 13:35:56', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-26-1\",\"batchNumber\":\"STEP_905f576eeede4963\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (257, 'STEP_5ff2847909dc4330', 'Z1783573943360', 2, 'CARRY', 'ST-01-02-19-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_5ff2847909dc4330', 'DONE', NULL, '2026-07-09 13:13:00', '2026-07-09 13:36:06', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-19-1\",\"batchNumber\":\"STEP_5ff2847909dc4330\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (258, 'STEP_89e388ed563240f8', 'Z1783573943360', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_89e388ed563240f8', 'DONE', NULL, '2026-07-09 13:13:00', '2026-07-09 13:36:15', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_89e388ed563240f8\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (259, 'STEP_5956f35bfede400f', 'Z1783575434994', 1, 'CARRY', 'ST-01-02-14-1', 'ST-03-01-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5956f35bfede400f', 'DONE', 'RCS下发失败: HTTP POST外部请求连接失败 SocketTimeoutException：Connect to 192.168.1.112:18888 [/192.168.1.112] failed: connect timed out', '2026-07-09 13:37:28', '2026-07-09 13:48:30', '{\"targetCode\":\"ST-03-01-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-14-1\",\"batchNumber\":\"STEP_5956f35bfede400f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (260, 'STEP_75ec03b0f19d445a', 'Z1783576124279', 1, 'LATENT', 'ST-03-02-25-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_75ec03b0f19d445a', 'DONE', NULL, '2026-07-09 13:48:50', '2026-07-09 13:49:25', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_75ec03b0f19d445a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (261, 'STEP_366ee8b96c9b4434', 'Z1783576124279', 2, 'CARRY', 'ST-02-01-19-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_366ee8b96c9b4434', 'DONE', NULL, '2026-07-09 13:48:50', '2026-07-09 13:49:30', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-19-1\",\"batchNumber\":\"STEP_366ee8b96c9b4434\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (262, 'STEP_1201cf77c6bb49ef', 'Z1783576124279', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_1201cf77c6bb49ef', 'DONE', NULL, '2026-07-09 13:48:50', '2026-07-09 13:49:33', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_1201cf77c6bb49ef\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (263, 'STEP_e6b430c9117f4dfd', 'Z1783576442076', 1, 'CARRY', 'ST-02-02-17-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e6b430c9117f4dfd', 'CANCELLED', '任务已取消', '2026-07-09 13:54:29', '2026-07-09 13:55:03', '{\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-17-1\",\"batchNumber\":\"STEP_e6b430c9117f4dfd\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (264, 'STEP_5ce17b535f544c4c', 'Z1783576539304', 1, 'CARRY', 'ST-01-02-15-4', 'ST-04-01-19-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5ce17b535f544c4c', 'CANCELLED', '任务已取消', '2026-07-09 13:56:34', '2026-07-09 13:57:03', '{\"targetCode\":\"ST-04-01-19-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-15-4\",\"batchNumber\":\"STEP_5ce17b535f544c4c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (265, 'STEP_d0ecc06b511b4f5c', 'Z1783576723958', 1, 'CARRY', 'ST-02-02-17-1', 'ST-02-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d0ecc06b511b4f5c', 'CANCELLED', '任务已取消', '2026-07-09 13:58:57', '2026-07-09 13:59:05', '{\"targetCode\":\"ST-02-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-17-1\",\"batchNumber\":\"STEP_d0ecc06b511b4f5c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (266, 'STEP_b27811bfc4494e73', 'Z1783577002410', 1, 'CARRY', 'ST-01-02-15-4', 'ST-04-01-28-4', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b27811bfc4494e73', 'CANCELLED', '任务已取消', '2026-07-09 14:03:41', '2026-07-09 14:03:56', '{\"targetCode\":\"ST-04-01-28-4\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-15-4\",\"batchNumber\":\"STEP_b27811bfc4494e73\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (267, 'STEP_085333ce9cb649d7', 'Z1783577019431', 1, 'LATENT', 'ST-03-02-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_085333ce9cb649d7', 'DONE', NULL, '2026-07-09 14:04:42', '2026-07-09 14:05:38', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_085333ce9cb649d7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (268, 'STEP_a710ba8acd5e484c', 'Z1783577019431', 2, 'CARRY', 'ST-01-02-17-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_a710ba8acd5e484c', 'DONE', NULL, '2026-07-09 14:04:42', '2026-07-09 14:06:00', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-17-1\",\"batchNumber\":\"STEP_a710ba8acd5e484c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (269, 'STEP_6eee8da1981e457b', 'Z1783577019431', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6eee8da1981e457b', 'DONE', NULL, '2026-07-09 14:04:42', '2026-07-09 14:06:24', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_6eee8da1981e457b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (270, 'STEP_7d4c1e4a605a42fc', 'Z1783577078033', 1, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_7d4c1e4a605a42fc', 'DONE', NULL, '2026-07-09 14:05:02', '2026-07-09 14:06:13', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_7d4c1e4a605a42fc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (271, 'STEP_3cabec73b7054631', 'Z1783577078033', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_3cabec73b7054631', 'DONE', NULL, '2026-07-09 14:05:02', '2026-07-09 14:06:35', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_3cabec73b7054631\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (272, 'STEP_c2d42af5d78c4d4e', 'Z1783577078033', 3, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-30-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_c2d42af5d78c4d4e', 'DONE', NULL, '2026-07-09 14:05:02', '2026-07-09 14:06:43', '{\"targetCode\":\"ST-02-02-30-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_c2d42af5d78c4d4e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (273, 'STEP_b88c7487e6b74f95', 'Z1783577099012', 1, 'LATENT', 'ST-03-01-25-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_b88c7487e6b74f95', 'DONE', NULL, '2026-07-09 14:14:39', '2026-07-09 14:15:38', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-25-1\",\"batchNumber\":\"STEP_b88c7487e6b74f95\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (274, 'STEP_40c48e1c0d7341fd', 'Z1783577099012', 2, 'CARRY', 'ST-01-01-20-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_40c48e1c0d7341fd', 'DONE', NULL, '2026-07-09 14:14:39', '2026-07-09 14:16:01', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-20-1\",\"batchNumber\":\"STEP_40c48e1c0d7341fd\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (275, 'STEP_5a3070c3b5694d11', 'Z1783577099012', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5a3070c3b5694d11', 'DONE', NULL, '2026-07-09 14:14:39', '2026-07-09 14:16:08', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_5a3070c3b5694d11\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (276, 'STEP_a53d6b58baab4851', 'Z1783579775591', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a53d6b58baab4851', 'DONE', NULL, '2026-07-09 14:51:28', '2026-07-09 14:55:50', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_a53d6b58baab4851\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (277, 'STEP_aa658cf0df5d4303', 'Z1783579775591', 2, 'CARRY', 'ST-02-02-28-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_aa658cf0df5d4303', 'DONE', NULL, '2026-07-09 14:51:28', '2026-07-09 14:55:54', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-28-1\",\"batchNumber\":\"STEP_aa658cf0df5d4303\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (278, 'STEP_7fc981ba668649f9', 'Z1783579775591', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_7fc981ba668649f9', 'DONE', NULL, '2026-07-09 14:51:28', '2026-07-09 14:55:56', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_7fc981ba668649f9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (279, 'STEP_dd41d32dd7af4158', 'Z1783580743902', 1, 'CARRY', 'ST-04-01-18-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_dd41d32dd7af4158', 'CANCELLED', '任务已取消', '2026-07-09 15:06:25', '2026-07-09 15:09:55', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-18-1\",\"batchNumber\":\"STEP_dd41d32dd7af4158\"}', NULL, 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (280, 'STEP_86ff5dcc86014bc0', 'Z1783581000709', 1, 'CARRY', 'ST-04-01-18-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_86ff5dcc86014bc0', 'CANCELLED', '任务已取消', '2026-07-09 15:10:52', '2026-07-09 15:11:07', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-18-1\",\"batchNumber\":\"STEP_86ff5dcc86014bc0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (281, 'STEP_454d8e59e2334c67', 'Z1783581320393', 1, 'CARRY', 'ST-03-02-18-4', 'ST-04-01-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_454d8e59e2334c67', 'CANCELLED', '任务已取消', '2026-07-09 15:15:44', '2026-07-09 15:16:26', '{\"targetCode\":\"ST-04-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-18-4\",\"batchNumber\":\"STEP_454d8e59e2334c67\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (282, 'STEP_0cfe1654262c4545', 'Z1783581342586', 1, 'LATENT', 'ST-04-02-23-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_0cfe1654262c4545', 'DONE', NULL, '2026-07-09 15:16:57', '2026-07-09 16:59:29', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-23-1\",\"batchNumber\":\"STEP_0cfe1654262c4545\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (283, 'STEP_61242b39a4f84d12', 'Z1783581342586', 2, 'CARRY', 'ST-01-01-15-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_61242b39a4f84d12', 'DONE', NULL, '2026-07-09 15:16:57', '2026-07-09 16:59:33', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-15-1\",\"batchNumber\":\"STEP_61242b39a4f84d12\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (284, 'STEP_57a1add1f8b24993', 'Z1783581342586', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_57a1add1f8b24993', 'DONE', NULL, '2026-07-09 15:16:57', '2026-07-09 17:01:17', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_57a1add1f8b24993\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (285, 'STEP_759d5fd8f9b741f6', 'Z1783581408502', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_759d5fd8f9b741f6', 'DONE', NULL, '2026-07-09 15:17:58', '2026-07-09 16:59:57', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_759d5fd8f9b741f6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (286, 'STEP_2f4bb3e8cc7f4cf3', 'Z1783581408502', 2, 'LATENT', 'ST-04-02-26-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2f4bb3e8cc7f4cf3', 'DONE', NULL, '2026-07-09 15:17:58', '2026-07-09 17:01:51', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-26-1\",\"batchNumber\":\"STEP_2f4bb3e8cc7f4cf3\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (287, 'STEP_9b1f6a62d3a445ee', 'Z1783581408502', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_9b1f6a62d3a445ee', 'DONE', NULL, '2026-07-09 15:17:58', '2026-07-09 17:01:53', '{\"targetCode\":\"ST-02-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_9b1f6a62d3a445ee\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (288, 'STEP_a7ec2126a233469d', 'Z1783587666704', 1, 'LATENT', 'ST-03-01-25-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a7ec2126a233469d', 'CANCELLED', '任务已取消', '2026-07-09 17:02:14', '2026-07-09 17:54:38', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-25-1\",\"batchNumber\":\"STEP_a7ec2126a233469d\"}', NULL, 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (289, 'STEP_f704e39ea46d4e96', 'Z1783587666704', 2, 'CARRY', 'ST-02-01-20-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 17:02:14', '2026-07-09 17:54:38', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-20-1\",\"batchNumber\":\"STEP_f704e39ea46d4e96\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (290, 'STEP_539557aa327b437c', 'Z1783587666704', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-09 17:02:14', '2026-07-09 17:54:38', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_539557aa327b437c\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (291, 'STEP_718d16111bd149c4', 'Z1783651931438', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_718d16111bd149c4', 'CANCELLED', '任务已取消', '2026-07-10 10:54:06', '2026-07-11 09:05:06', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_718d16111bd149c4\"}', NULL, 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (292, 'STEP_0ca8fca588ef4e9b', 'Z1783651931438', 2, 'CARRY', 'ST-02-02-20-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-10 10:54:06', '2026-07-11 09:05:06', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-20-1\",\"batchNumber\":\"STEP_0ca8fca588ef4e9b\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (293, 'STEP_18e9d1fbecde4389', 'Z1783651931438', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-10 10:54:06', '2026-07-11 09:05:06', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_18e9d1fbecde4389\"}', NULL, 0, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (294, 'STEP_034ab04d26c04aa3', 'Z1783666059103', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', NULL, 'CANCELLED', '任务已取消', '2026-07-10 14:47:56', '2026-07-10 14:48:07', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_034ab04d26c04aa3\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (295, 'STEP_ef42da1eda5e4b5d', 'Z1783666059103', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-10 14:47:56', '2026-07-10 14:48:07', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_ef42da1eda5e4b5d\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (296, 'STEP_11427d0e8dcd4d3f', 'Z1783666059103', 3, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-30-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-10 14:47:56', '2026-07-10 14:48:07', '{\"targetCode\":\"ST-03-01-30-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_11427d0e8dcd4d3f\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (297, 'STEP_86a0b06edca44e86', 'Z1783731888731', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_86a0b06edca44e86', 'CANCELLED', '任务已取消', '2026-07-11 09:05:19', '2026-07-11 09:05:22', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_86a0b06edca44e86\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (298, 'STEP_43af45ed017a4438', 'Z1783731888731', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:05:19', '2026-07-11 09:05:22', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_43af45ed017a4438\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (299, 'STEP_037c22cc12ac40da', 'Z1783731888731', 3, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:05:19', '2026-07-11 09:05:22', '{\"targetCode\":\"ST-03-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_037c22cc12ac40da\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (300, 'STEP_f445f4c8193a448b', 'Z1783731917925', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_f445f4c8193a448b', 'CANCELLED', '任务已取消', '2026-07-11 09:06:18', '2026-07-11 09:06:32', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_f445f4c8193a448b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (301, 'STEP_73569f9606c549d8', 'Z1783731917925', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:06:18', '2026-07-11 09:06:32', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_73569f9606c549d8\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (302, 'STEP_252fd163ef634a27', 'Z1783731917925', 3, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:06:18', '2026-07-11 09:06:32', '{\"targetCode\":\"ST-03-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_252fd163ef634a27\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (303, 'STEP_62996850143c4c25', 'Z1783731972399', 1, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_62996850143c4c25', 'CANCELLED', '任务已取消', '2026-07-11 09:11:36', '2026-07-11 09:14:06', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_62996850143c4c25\"}', NULL, 5, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (304, 'STEP_4a0996df00d44bec', 'Z1783731972399', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:11:36', '2026-07-11 09:14:06', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_4a0996df00d44bec\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (305, 'STEP_b4a0ee93663b4eb4', 'Z1783731972399', 3, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 09:11:36', '2026-07-11 09:14:06', '{\"targetCode\":\"ST-03-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_b4a0ee93663b4eb4\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (306, 'STEP_a6f2adff1f004cba', 'VAC-UI-1783735172281', 1, 'LATENT', 'ST-04-02-21-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a6f2adff1f004cba', 'CANCELLED', '任务已取消', '2026-07-11 10:00:54', '2026-07-11 10:01:23', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_a6f2adff1f004cba\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (307, 'STEP_5ef415d916a64185', 'VAC-UI-1783735172282', 1, 'LATENT', 'ST-04-02-20-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5ef415d916a64185', 'CANCELLED', '任务已取消', '2026-07-11 10:00:54', '2026-07-11 10:01:20', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-20-1\",\"batchNumber\":\"STEP_5ef415d916a64185\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (308, 'STEP_a1d84b14fe8e47bc', 'Z1783735298892', 1, 'CARRY', 'ST-04-01-20-1', 'ST-04-02-19-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_a1d84b14fe8e47bc', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:02:59', '{\"targetCode\":\"ST-04-02-19-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-20-1\",\"batchNumber\":\"STEP_a1d84b14fe8e47bc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (309, 'STEP_4caa4f82f092485f', 'Z1783735252041', 1, 'CARRY', 'ST-04-01-17-1', 'ST-04-02-17-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_4caa4f82f092485f', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:01', '{\"targetCode\":\"ST-04-02-17-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-17-1\",\"batchNumber\":\"STEP_4caa4f82f092485f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (310, 'STEP_f1753a06bde945b6', 'Z1783735293908', 1, 'CARRY', 'ST-04-01-18-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_f1753a06bde945b6', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:03', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-18-1\",\"batchNumber\":\"STEP_f1753a06bde945b6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (311, 'STEP_6b6f5797ee764c00', 'Z1783735301890', 1, 'CARRY', 'ST-04-01-21-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_6b6f5797ee764c00', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:05', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-21-1\",\"batchNumber\":\"STEP_6b6f5797ee764c00\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (312, 'STEP_ff4606d249c14537', 'Z1783735296826', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-18-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_ff4606d249c14537', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:07', '{\"targetCode\":\"ST-04-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_ff4606d249c14537\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (313, 'STEP_754a77e498604ca9', 'Z1783735304079', 1, 'CARRY', 'ST-04-01-22-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_754a77e498604ca9', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:09', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-22-1\",\"batchNumber\":\"STEP_754a77e498604ca9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (314, 'STEP_ebb3bcb170944e37', 'Z1783735211688', 1, 'LATENT', 'ST-03-02-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_ebb3bcb170944e37', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:02:54', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_ebb3bcb170944e37\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (315, 'STEP_d7499814ac284e2e', 'Z1783735211688', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d7499814ac284e2e', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:02:56', '{\"targetCode\":\"ST-03-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_d7499814ac284e2e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (316, 'STEP_864319974f2446be', 'Z1783735211688', 3, 'CARRY', 'ST-03-02-25-1', 'ST-03-02-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_864319974f2446be', 'DONE', NULL, '2026-07-11 10:02:33', '2026-07-11 10:03:12', '{\"targetCode\":\"ST-03-02-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_864319974f2446be\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (317, 'STEP_73c66747d08247e8', 'Z1783735306861', 1, 'LATENT', 'ST-03-02-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_73c66747d08247e8', 'CANCELLED', '任务已取消', '2026-07-11 10:07:01', '2026-07-11 10:20:50', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_73c66747d08247e8\"}', NULL, 5, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (318, 'STEP_d2204130e8cb4304', 'Z1783735306861', 2, 'LATENT', 'ST-04-02-24-1', 'ST-03-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 10:07:01', '2026-07-11 10:20:50', '{\"targetCode\":\"ST-03-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_d2204130e8cb4304\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (319, 'STEP_113b93f9d9ac4c75', 'Z1783735306861', 3, 'CARRY', 'ST-03-02-25-1', 'ST-03-02-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 10:07:01', '2026-07-11 10:20:50', '{\"targetCode\":\"ST-03-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_113b93f9d9ac4c75\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (320, 'STEP_4c512e2e7f2d416e', 'Z1783737900996', 1, 'CARRY', 'ST-03-02-18-1', 'ST-03-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_4c512e2e7f2d416e', 'CANCELLED', '任务已取消', '2026-07-11 11:44:57', '2026-07-11 11:45:28', '{\"targetCode\":\"ST-03-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-18-1\",\"batchNumber\":\"STEP_4c512e2e7f2d416e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (321, 'STEP_e2787e59739f4bac', 'Z1783737900996', 2, 'LATENT', 'ST-03-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-11 11:44:57', '2026-07-11 11:45:28', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-26-1\",\"batchNumber\":\"STEP_e2787e59739f4bac\"}', NULL, 0, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (322, 'STEP_97c65e9f06364a45', 'Z1783741370115', 1, 'CARRY', 'ST-04-01-18-1', 'ST-04-02-16-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_97c65e9f06364a45', 'CANCELLED', '任务已取消', '2026-07-11 11:45:04', '2026-07-11 11:45:31', '{\"targetCode\":\"ST-04-02-16-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-18-1\",\"batchNumber\":\"STEP_97c65e9f06364a45\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (323, 'STEP_366aa845830d445f', 'Z1783741411200', 1, 'CARRY', 'ST-04-01-19-1', 'ST-04-02-17-1', 'HAS_RACK_GOODS', 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_366aa845830d445f', 'CANCELLED', '任务已取消', '2026-07-11 11:45:05', '2026-07-11 11:45:33', '{\"targetCode\":\"ST-04-02-17-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-19-1\",\"batchNumber\":\"STEP_366aa845830d445f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (324, 'STEP_a01e447b755a47ad', 'Z1783751625880', 1, 'LATENT', 'ST-04-02-22-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a01e447b755a47ad', 'DONE', NULL, '2026-07-11 14:34:09', '2026-07-11 20:50:09', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_a01e447b755a47ad\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (325, 'STEP_5b468a8addc04a6f', 'Z1783751625880', 2, 'CARRY', 'ST-01-02-20-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_5b468a8addc04a6f', 'DONE', NULL, '2026-07-11 14:34:09', '2026-07-11 23:26:59', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-20-1\",\"batchNumber\":\"STEP_5b468a8addc04a6f\"}', NULL, 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (326, 'STEP_9bcf5dca017b416f', 'Z1783751625880', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9bcf5dca017b416f', 'DONE', NULL, '2026-07-11 14:34:09', '2026-07-11 23:27:07', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_9bcf5dca017b416f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (327, 'STEP_5f1198a443204459', 'Z1783751642866', 1, 'LATENT', 'ST-04-02-25-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5f1198a443204459', 'DONE', NULL, '2026-07-11 14:59:29', '2026-07-11 23:27:03', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_5f1198a443204459\"}', NULL, 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (328, 'STEP_98ddc90802df44a9', 'Z1783751642866', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_98ddc90802df44a9', 'DONE', NULL, '2026-07-11 14:59:29', '2026-07-11 23:27:10', '{\"targetCode\":\"ST-03-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_98ddc90802df44a9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (329, 'STEP_75fd56b911e64b38', 'Z1783991434511', 1, 'CARRY', 'ST-02-01-16-1', 'ST-02-01-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_75fd56b911e64b38', 'CANCELLED', '任务已取消', '2026-07-14 09:10:48', '2026-07-14 09:12:52', '{\"targetCode\":\"ST-02-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-16-1\",\"batchNumber\":\"STEP_75fd56b911e64b38\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (330, 'STEP_190fc77f3a204309', 'AUTO-260714000508', 1, 'LATENT', 'ST-04-02-22-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_190fc77f3a204309', 'CANCELLED', '任务已取消', '2026-07-14 09:11:38', '2026-07-14 09:12:47', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_190fc77f3a204309\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (331, 'STEP_e7f58453dc6447dc', 'AUTO-260714000509', 1, 'LATENT', 'ST-04-02-21-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e7f58453dc6447dc', 'CANCELLED', '任务已取消', '2026-07-14 09:12:08', '2026-07-14 09:12:50', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_e7f58453dc6447dc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (332, 'STEP_c9396daa2d984585', 'Z1783994391273', 1, 'LATENT', 'ST-04-02-25-1', 'ST-03-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_c9396daa2d984585', 'DONE', NULL, '2026-07-14 10:01:16', '2026-07-14 10:05:44', '{\"targetCode\":\"ST-03-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_c9396daa2d984585\"}', NULL, 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (333, 'STEP_e8fc291307824af1', 'Z1783994391273', 2, 'CARRY', 'ST-03-02-25-1', 'ST-03-02-30-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_e8fc291307824af1', 'DONE', NULL, '2026-07-14 10:01:16', '2026-07-14 10:05:47', '{\"targetCode\":\"ST-03-02-30-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_e8fc291307824af1\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (334, 'STEP_1278e53158ed4ded', 'WMS000001', 1, 'CARRY', 'ST-02-02-20-1', 'ST-01-01-19-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_1278e53158ed4ded', 'DONE', NULL, '2026-07-14 10:03:18', '2026-07-14 10:05:42', '{\"targetCode\":\"ST-01-01-19-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-20-1\",\"batchNumber\":\"STEP_1278e53158ed4ded\"}', NULL, 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (335, 'STEP_5290399ef2ea4afe', 'AUTO-260714000515', 1, 'LATENT', 'ST-04-02-21-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_5290399ef2ea4afe', 'DONE', NULL, '2026-07-14 10:03:39', '2026-07-14 10:05:48', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_5290399ef2ea4afe\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (336, 'STEP_32b189b1688745a0', 'Z1784086359180', 1, 'CARRY', 'ST-02-02-18-1', 'ST-02-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_32b189b1688745a0', 'DONE', NULL, '2026-07-15 11:32:58', '2026-07-15 11:55:39', '{\"targetCode\":\"ST-02-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-18-1\",\"batchNumber\":\"STEP_32b189b1688745a0\"}', NULL, 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (337, 'STEP_496f3cfb6b1e4443', 'WMS000002', 1, 'CARRY', 'ST-02-02-21-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_496f3cfb6b1e4443', 'CANCELLED', '任务已取消', '2026-07-15 11:56:16', '2026-07-15 12:02:38', '{\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-21-1\",\"batchNumber\":\"STEP_496f3cfb6b1e4443\"}', NULL, 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (338, 'STEP_3794c7f6523a451d', 'WMS000003', 1, 'CARRY', 'ST-02-02-21-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_3794c7f6523a451d', 'CANCELLED', '任务已取消', '2026-07-15 12:02:56', '2026-07-15 12:06:18', '{\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-21-1\",\"batchNumber\":\"STEP_3794c7f6523a451d\"}', NULL, 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (339, 'STEP_ff676ef9e3694c11', 'WMS000004', 1, 'CARRY', 'ST-02-02-21-1', 'ST-02-02-18-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_ff676ef9e3694c11', 'DONE', NULL, '2026-07-15 12:06:34', '2026-07-15 12:07:51', '{\"targetCode\":\"ST-02-02-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-21-1\",\"batchNumber\":\"STEP_ff676ef9e3694c11\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (340, 'STEP_eac3365c75624885', 'WMS000005', 1, 'CARRY', 'ST-02-02-18-1', 'ST-03-02-22-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_eac3365c75624885', 'DONE', NULL, '2026-07-15 12:35:20', '2026-07-15 12:43:55', '{\"targetCode\":\"ST-03-02-22-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-18-1\",\"batchNumber\":\"STEP_eac3365c75624885\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (341, 'STEP_094a08de141d415f', 'WMS000006', 1, 'CARRY', 'ST-04-01-14-1', 'ST-02-01-11-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_094a08de141d415f', 'DONE', NULL, '2026-07-15 12:42:47', '2026-07-15 12:45:18', '{\"targetCode\":\"ST-02-01-11-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-14-1\",\"batchNumber\":\"STEP_094a08de141d415f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A04', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (342, 'STEP_192f8cb605f94299', 'WMS000007', 1, 'CARRY', 'ST-03-02-22-1', 'ST-05-01-14-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_192f8cb605f94299', 'DONE', NULL, '2026-07-15 12:44:30', '2026-07-15 12:49:37', '{\"targetCode\":\"ST-05-01-14-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-22-1\",\"batchNumber\":\"STEP_192f8cb605f94299\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (343, 'STEP_c6af38e749e044b1', 'WMS000008', 1, 'CARRY', 'ST-02-01-11-1', 'ST-01-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_c6af38e749e044b1', 'DONE', NULL, '2026-07-15 12:46:25', '2026-07-15 12:49:49', '{\"targetCode\":\"ST-01-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-11-1\",\"batchNumber\":\"STEP_c6af38e749e044b1\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (344, 'STEP_a9c0b659a38040dd', 'WMS000009', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a9c0b659a38040dd', 'DONE', NULL, '2026-07-15 12:51:46', '2026-07-15 12:59:53', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_a9c0b659a38040dd\"}', NULL, 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (345, 'STEP_2c4407b5398c4e5a', 'WMS000009', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_2c4407b5398c4e5a', 'DONE', NULL, '2026-07-15 12:51:46', '2026-07-15 13:00:15', '{\"targetCode\":\"ST-03-01-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_2c4407b5398c4e5a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (346, 'STEP_cfa816f1674544ce', 'WMS000010', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_cfa816f1674544ce', 'DONE', NULL, '2026-07-15 13:00:34', '2026-07-15 13:00:52', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_cfa816f1674544ce\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (347, 'STEP_e677156e7ec84f33', 'WMS000010', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_e677156e7ec84f33', 'DONE', NULL, '2026-07-15 13:00:34', '2026-07-15 13:01:01', '{\"targetCode\":\"ST-03-01-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_e677156e7ec84f33\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (348, 'STEP_68ac5ebf246d4275', 'WMS000011', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_68ac5ebf246d4275', 'DONE', NULL, '2026-07-15 13:01:54', '2026-07-15 13:03:25', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_68ac5ebf246d4275\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (349, 'STEP_0fc74c24efcc4043', 'WMS000011', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_0fc74c24efcc4043', 'DONE', NULL, '2026-07-15 13:01:55', '2026-07-15 13:04:21', '{\"targetCode\":\"ST-03-01-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_0fc74c24efcc4043\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (350, 'STEP_6f2f97ce232f4571', 'WMS000012', 1, 'CARRY', 'ST-01-02-21-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_6f2f97ce232f4571', 'DONE', NULL, '2026-07-15 13:02:46', '2026-07-15 13:03:41', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-21-1\",\"batchNumber\":\"STEP_6f2f97ce232f4571\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (351, 'STEP_5978fe695c6c4b4b', 'WMS000012', 2, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5978fe695c6c4b4b', 'DONE', '源位状态不匹配: 期望=空架有货, 实际=有空架无货 (位置=ST-01-02-26-1)', '2026-07-15 13:02:46', '2026-07-15 13:09:32', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_5978fe695c6c4b4b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (352, 'STEP_a0772b739dae4019', 'WMS000013', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_a0772b739dae4019', 'DONE', NULL, '2026-07-15 13:32:21', '2026-07-15 13:35:50', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_a0772b739dae4019\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (353, 'STEP_637864c04bf24a5c', 'WMS000013', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-18-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_637864c04bf24a5c', 'DONE', NULL, '2026-07-15 13:32:21', '2026-07-15 13:36:27', '{\"targetCode\":\"ST-03-01-18-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_637864c04bf24a5c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (354, 'STEP_d93d40af3c834478', 'WMS000015', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d93d40af3c834478', 'CANCELLED', '任务已取消', '2026-07-15 14:58:57', '2026-07-15 14:59:47', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_d93d40af3c834478\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (355, 'STEP_d4a7cd7f3e8249a5', 'WMS000015', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-27-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-15 14:58:57', '2026-07-15 14:59:47', '{\"targetCode\":\"ST-01-01-27-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_d4a7cd7f3e8249a5\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (356, 'STEP_302687d5d1c44887', 'WMS000016', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_302687d5d1c44887', 'DONE', NULL, '2026-07-15 15:00:11', '2026-07-15 15:01:11', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_302687d5d1c44887\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (357, 'STEP_4fa933e047404c72', 'WMS000016', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-04-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_4fa933e047404c72', 'DONE', NULL, '2026-07-15 15:00:11', '2026-07-15 15:01:22', '{\"targetCode\":\"ST-01-01-04-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_4fa933e047404c72\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (358, 'STEP_7b631671996f4462', 'WMS000017', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_7b631671996f4462', 'DONE', NULL, '2026-07-15 15:02:26', '2026-07-15 15:08:19', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_7b631671996f4462\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (359, 'STEP_86b15472afb3498c', 'WMS000017', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-04-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_86b15472afb3498c', 'DONE', NULL, '2026-07-15 15:02:26', '2026-07-15 15:08:39', '{\"targetCode\":\"ST-01-01-04-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_86b15472afb3498c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (360, 'STEP_28dc8704b53d4558', 'Z1784098919605', 1, 'LATENT', 'ST-04-02-25-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_28dc8704b53d4558', 'DONE', NULL, '2026-07-15 15:08:03', '2026-07-15 15:08:41', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-25-1\",\"batchNumber\":\"STEP_28dc8704b53d4558\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (361, 'STEP_d11e652370b84064', 'Z1784098919605', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_d11e652370b84064', 'DONE', NULL, '2026-07-15 15:08:03', '2026-07-15 15:08:42', '{\"targetCode\":\"ST-02-01-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_d11e652370b84064\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (362, 'STEP_106febf5c50a40a6', 'WMS000018', 1, 'CARRY', 'ST-01-01-04-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_106febf5c50a40a6', 'DONE', NULL, '2026-07-15 15:33:09', '2026-07-15 15:33:42', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-04-1\",\"batchNumber\":\"STEP_106febf5c50a40a6\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (363, 'STEP_d5ba40ae96074634', 'WMS000018', 2, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d5ba40ae96074634', 'DONE', NULL, '2026-07-15 15:33:09', '2026-07-15 15:33:46', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_d5ba40ae96074634\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (364, 'STEP_440eebcf879b422a', 'WMS000019', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_440eebcf879b422a', 'DONE', NULL, '2026-07-15 15:34:30', '2026-07-15 15:34:42', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_440eebcf879b422a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (365, 'STEP_65654145ac794221', 'WMS000019', 2, 'CARRY', 'ST-01-01-25-1', 'ST-01-01-04-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_65654145ac794221', 'DONE', NULL, '2026-07-15 15:34:30', '2026-07-15 15:34:45', '{\"targetCode\":\"ST-01-01-04-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_65654145ac794221\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (366, 'STEP_d338ef7cbd884319', 'WMS000020', 1, 'CARRY', 'ST-01-01-04-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_d338ef7cbd884319', 'DONE', NULL, '2026-07-15 15:35:02', '2026-07-15 15:35:22', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-04-1\",\"batchNumber\":\"STEP_d338ef7cbd884319\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (367, 'STEP_b80f5aed81664569', 'WMS000020', 2, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b80f5aed81664569', 'DONE', NULL, '2026-07-15 15:35:02', '2026-07-15 15:35:37', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_b80f5aed81664569\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, 'TEST00001', 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (368, 'STEP_3451176b656e418d', 'Z1784101550886', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_3451176b656e418d', 'CANCELLED', '任务已取消', '2026-07-15 15:54:26', '2026-07-15 16:05:47', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_3451176b656e418d\"}', NULL, 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (369, 'STEP_3aac7e030dfe4cfe', 'Z1784101550886', 2, 'CARRY', 'ST-01-02-26-1', 'ST-01-02-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-15 15:54:26', '2026-07-15 16:05:47', '{\"targetCode\":\"ST-01-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_3aac7e030dfe4cfe\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (370, 'STEP_69ea24030a804edb', 'Z1784109613285', 1, 'LATENT', 'ST-01-02-25-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_69ea24030a804edb', 'DONE', NULL, '2026-07-15 18:02:32', '2026-07-15 18:02:52', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-25-1\",\"batchNumber\":\"STEP_69ea24030a804edb\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (371, 'STEP_5309494493f04b54', 'Z1784109613285', 2, 'CARRY', 'ST-02-02-19-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_5309494493f04b54', 'DONE', NULL, '2026-07-15 18:02:32', '2026-07-15 18:02:58', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-19-1\",\"batchNumber\":\"STEP_5309494493f04b54\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (372, 'STEP_6753440fea6e4b2e', 'Z1784109613285', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6753440fea6e4b2e', 'DONE', NULL, '2026-07-15 18:02:32', '2026-07-15 18:03:04', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_6753440fea6e4b2e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (373, 'STEP_60deacdec5a44689', 'AUTO-260716000518', 1, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-24-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_60deacdec5a44689', 'CANCELLED', '任务已取消', '2026-07-16 13:18:43', '2026-07-16 13:39:17', '{\"targetCode\":\"ST-04-02-24-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_60deacdec5a44689\"}', NULL, 5, NULL, NULL, 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (374, 'STEP_d2dee9334d274e24', 'Z1784180374200', 1, 'CARRY', 'ST-01-01-19-1', 'ST-01-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_d2dee9334d274e24', 'DONE', NULL, '2026-07-16 13:39:45', '2026-07-16 13:41:03', '{\"targetCode\":\"ST-01-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-19-1\",\"batchNumber\":\"STEP_d2dee9334d274e24\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (375, 'STEP_4f4b2b24f6c0422b', 'Z1784180374200', 2, 'LATENT', 'ST-01-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4f4b2b24f6c0422b', 'DONE', NULL, '2026-07-16 13:39:45', '2026-07-16 13:41:18', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_4f4b2b24f6c0422b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (376, 'STEP_ddcd08d103e94d0c', 'Z1784180335966', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_ddcd08d103e94d0c', 'DONE', NULL, '2026-07-16 13:39:45', '2026-07-16 13:40:59', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_ddcd08d103e94d0c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (377, 'STEP_3c4a92b5b5b9461c', 'Z1784180335966', 2, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_3c4a92b5b5b9461c', 'DONE', NULL, '2026-07-16 13:39:45', '2026-07-16 13:41:15', '{\"targetCode\":\"ST-02-01-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_3c4a92b5b5b9461c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (378, 'STEP_84f2ef1ee9a14d5e', 'Z1784181310476', 1, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_84f2ef1ee9a14d5e', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:57:35', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_84f2ef1ee9a14d5e\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (379, 'STEP_2c8c928094a14d5c', 'Z1784181310476', 2, 'LATENT', 'ST-04-02-24-1', 'ST-01-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2c8c928094a14d5c', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:58:20', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_2c8c928094a14d5c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (380, 'STEP_6ff31e82a9414d24', 'Z1784181310476', 3, 'CARRY', 'ST-01-02-26-1', 'ST-01-02-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_6ff31e82a9414d24', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:58:29', '{\"targetCode\":\"ST-01-02-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_6ff31e82a9414d24\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (381, 'STEP_7d660bc4ca4c4799', 'Z1784181434290', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_7d660bc4ca4c4799', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:58:06', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_7d660bc4ca4c4799\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (382, 'STEP_9d473e5ac59543c7', 'Z1784181434290', 2, 'CARRY', 'ST-02-01-17-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_9d473e5ac59543c7', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:58:23', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-17-1\",\"batchNumber\":\"STEP_9d473e5ac59543c7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (383, 'STEP_e91677ac8f874245', 'Z1784181434290', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e91677ac8f874245', 'DONE', NULL, '2026-07-16 13:57:20', '2026-07-16 13:58:35', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_e91677ac8f874245\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (384, 'STEP_e0626c6ac69747b0', 'Z1784181436290', 1, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_e0626c6ac69747b0', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:48:35', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_e0626c6ac69747b0\"}', NULL, 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (385, 'STEP_6043bdc48b164f98', 'Z1784181436290', 2, 'LATENT', 'ST-04-02-24-1', 'ST-01-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_6043bdc48b164f98', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:48:42', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_6043bdc48b164f98\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (386, 'STEP_57f4cae47b96477b', 'Z1784181436290', 3, 'CARRY', 'ST-01-02-26-1', 'ST-01-02-30-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_57f4cae47b96477b', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:48:55', '{\"targetCode\":\"ST-01-02-30-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_57f4cae47b96477b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (387, 'STEP_92f15507be5e4003', 'Z1784181548364', 1, 'LATENT', 'ST-04-02-22-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_92f15507be5e4003', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:48:51', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-22-1\",\"batchNumber\":\"STEP_92f15507be5e4003\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (388, 'STEP_e7e3347742be428b', 'Z1784181548364', 2, 'CARRY', 'ST-02-01-16-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_e7e3347742be428b', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:49:07', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-16-1\",\"batchNumber\":\"STEP_e7e3347742be428b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (389, 'STEP_f2adbf85c9b14b41', 'Z1784181548364', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f2adbf85c9b14b41', 'DONE', NULL, '2026-07-16 13:59:30', '2026-07-16 14:49:10', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_f2adbf85c9b14b41\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (390, 'STEP_3c681428604642e7', 'Z1784251797425', 1, 'LATENT', 'ST-04-02-24-1', 'ST-01-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_3c681428604642e7', 'DONE', NULL, '2026-07-17 09:32:59', '2026-07-17 09:33:31', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_3c681428604642e7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (391, 'STEP_daa8fdc827a94811', 'Z1784251797425', 2, 'CARRY', 'ST-01-02-26-1', 'ST-01-02-20-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_daa8fdc827a94811', 'DONE', NULL, '2026-07-17 09:32:59', '2026-07-17 09:33:42', '{\"targetCode\":\"ST-01-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_daa8fdc827a94811\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (392, 'STEP_da1266f971404aba', 'Z1784257308504', 1, 'CARRY', 'ST-01-02-20-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_da1266f971404aba', 'DONE', NULL, '2026-07-17 11:01:54', '2026-07-17 11:02:02', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-20-1\",\"batchNumber\":\"STEP_da1266f971404aba\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (393, 'STEP_4963b49c65324f7f', 'Z1784257308504', 2, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_4963b49c65324f7f', 'DONE', NULL, '2026-07-17 11:01:54', '2026-07-17 11:02:05', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_4963b49c65324f7f\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (394, 'STEP_e324c81aa2914f6b', 'Z1784261684863', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e324c81aa2914f6b', 'DONE', NULL, '2026-07-17 12:15:30', '2026-07-17 12:16:24', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_e324c81aa2914f6b\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (395, 'STEP_93a13116d89446d4', 'Z1784261684863', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_93a13116d89446d4', 'DONE', NULL, '2026-07-17 12:15:30', '2026-07-17 12:16:25', '{\"targetCode\":\"ST-02-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_93a13116d89446d4\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', 11, 0, 0);
INSERT INTO `t_task_step` VALUES (396, 'STEP_f9ac578983ef40a5', 'Z1784262298108', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_f9ac578983ef40a5', 'DONE', NULL, '2026-07-17 12:28:36', '2026-07-17 12:28:53', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_f9ac578983ef40a5\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (397, 'STEP_307d80c860f84d43', 'Z1784262298108', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-28-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_307d80c860f84d43', 'DONE', NULL, '2026-07-17 12:28:36', '2026-07-17 12:28:58', '{\"shelfHeightUpperLimit\":120,\"targetCode\":\"ST-02-02-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_307d80c860f84d43\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', 120, 0, 0);
INSERT INTO `t_task_step` VALUES (398, 'STEP_67f6a81bca764cf8', 'Z1784262501562', 1, 'LATENT', 'ST-01-01-26-1', 'ST-02-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_67f6a81bca764cf8', 'DONE', NULL, '2026-07-17 12:28:44', '2026-07-17 12:29:01', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-26-1\",\"batchNumber\":\"STEP_67f6a81bca764cf8\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (399, 'STEP_2d53746dab7046bf', 'Z1784262501562', 2, 'CARRY', 'ST-02-01-17-1', 'ST-02-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_2d53746dab7046bf', 'DONE', NULL, '2026-07-17 12:28:44', '2026-07-17 12:29:04', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-17-1\",\"batchNumber\":\"STEP_2d53746dab7046bf\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (400, 'STEP_bce82e9e07004458', 'Z1784262501562', 3, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_bce82e9e07004458', 'DONE', NULL, '2026-07-17 12:28:44', '2026-07-17 12:29:07', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_bce82e9e07004458\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (401, 'STEP_35ab543ea5594bd0', 'Z1784266649666', 1, 'CARRY', 'ST-02-02-28-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_35ab543ea5594bd0', 'DONE', NULL, '2026-07-17 13:38:48', '2026-07-17 13:38:53', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-28-1\",\"batchNumber\":\"STEP_35ab543ea5594bd0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (402, 'STEP_19fdbd8dc6454c62', 'Z1784266649666', 2, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_19fdbd8dc6454c62', 'DONE', NULL, '2026-07-17 13:38:48', '2026-07-17 13:38:57', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_19fdbd8dc6454c62\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (403, 'STEP_fc62073fc7cb4afe', 'Z1784273050633', 1, 'LATENT', 'ST-02-01-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_fc62073fc7cb4afe', 'CANCELLED', '任务已取消', '2026-07-17 15:35:36', '2026-07-17 15:36:21', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_fc62073fc7cb4afe\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (404, 'STEP_c93b2e66e6f04b23', 'Z1784273050633', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-17 15:35:36', '2026-07-17 15:36:21', '{\"targetCode\":\"ST-02-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_c93b2e66e6f04b23\"}', NULL, NULL, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (405, 'STEP_df25591b183d4389', 'Z1784273050633', 3, 'CARRY', 'ST-02-01-25-1', 'ST-02-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-17 15:35:36', '2026-07-17 15:36:21', '{\"shelfHeightUpperLimit\":300,\"targetCode\":\"ST-02-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_df25591b183d4389\"}', NULL, NULL, NULL, 'A02', NULL, 300, 0, 0);
INSERT INTO `t_task_step` VALUES (406, 'STEP_0626e5096c9a4ce2', 'Z1784273721880', 1, 'CARRY', 'ST-02-01-19-1', 'ST-02-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_0626e5096c9a4ce2', 'CANCELLED', '任务已取消', '2026-07-17 15:35:36', '2026-07-17 15:36:07', '{\"targetCode\":\"ST-02-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-19-1\",\"batchNumber\":\"STEP_0626e5096c9a4ce2\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (407, 'STEP_86590955e8534c5f', 'Z1784273721880', 2, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-17 15:35:36', '2026-07-17 15:36:07', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_86590955e8534c5f\"}', NULL, NULL, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (408, 'STEP_97156fcc88e04c33', 'Z1784273795728', 1, 'LATENT', 'ST-02-01-25-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_97156fcc88e04c33', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:21', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-25-1\",\"batchNumber\":\"STEP_97156fcc88e04c33\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (409, 'STEP_b3c1c66e1128458a', 'Z1784273795728', 2, 'CARRY', 'ST-01-01-19-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_b3c1c66e1128458a', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:38', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-19-1\",\"batchNumber\":\"STEP_b3c1c66e1128458a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (410, 'STEP_e4a18a83b12649c7', 'Z1784273795728', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e4a18a83b12649c7', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:46', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_e4a18a83b12649c7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (411, 'STEP_2e92a1883cf54046', 'Z1784273731097', 1, 'LATENT', 'ST-02-01-26-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_2e92a1883cf54046', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:29', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_2e92a1883cf54046\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (412, 'STEP_9c5be0adbe614a90', 'Z1784273731097', 2, 'LATENT', 'ST-04-02-24-1', 'ST-02-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_9c5be0adbe614a90', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:33', '{\"targetCode\":\"ST-02-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_9c5be0adbe614a90\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (413, 'STEP_e7b664e08dd64c0d', 'Z1784273731097', 3, 'CARRY', 'ST-02-01-26-1', 'ST-02-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_e7b664e08dd64c0d', 'DONE', NULL, '2026-07-17 15:36:43', '2026-07-17 15:37:43', '{\"shelfHeightUpperLimit\":12,\"targetCode\":\"ST-02-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_e7b664e08dd64c0d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', 12, 0, 0);
INSERT INTO `t_task_step` VALUES (414, 'STEP_d7cb6ad4d2b141b0', 'Z1784300589229', 1, 'LATENT', 'ST-04-02-21-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d7cb6ad4d2b141b0', 'DONE', NULL, '2026-07-17 23:03:30', '2026-07-17 23:18:26', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-21-1\",\"batchNumber\":\"STEP_d7cb6ad4d2b141b0\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (415, 'STEP_0fa085da85ff40d3', 'Z1784300589229', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-20-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_0fa085da85ff40d3', 'DONE', NULL, '2026-07-17 23:03:30', '2026-07-17 23:18:29', '{\"shelfHeightUpperLimit\":120,\"targetCode\":\"ST-03-01-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_0fa085da85ff40d3\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', 120, 0, 0);
INSERT INTO `t_task_step` VALUES (416, 'STEP_5b6d7ff419444adf', 'Z1784357818205', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_5b6d7ff419444adf', 'DONE', NULL, '2026-07-18 15:14:25', '2026-07-18 15:31:25', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_5b6d7ff419444adf\"}', NULL, 4, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (417, 'STEP_d5975dbb305c4e03', 'Z1784357818205', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-30-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_d5975dbb305c4e03', 'DONE', NULL, '2026-07-18 15:14:25', '2026-07-18 15:31:28', '{\"shelfHeightUpperLimit\":11,\"targetCode\":\"ST-02-02-30-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_d5975dbb305c4e03\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', 11, 0, 0);
INSERT INTO `t_task_step` VALUES (418, 'STEP_29c5b26784984e55', 'Z1784358854621', 1, 'CARRY', 'ST-03-01-20-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_29c5b26784984e55', 'DONE', NULL, '2026-07-18 15:14:25', '2026-07-18 15:31:26', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-20-1\",\"batchNumber\":\"STEP_29c5b26784984e55\"}', NULL, 4, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (419, 'STEP_c18b7b68fa704e11', 'Z1784358854621', 2, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_c18b7b68fa704e11', 'DONE', NULL, '2026-07-18 15:14:25', '2026-07-18 15:31:33', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_c18b7b68fa704e11\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (420, 'STEP_a39bf0b87b264ac9', 'Z1784361454164', 1, 'LATENT', 'ST-03-02-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_a39bf0b87b264ac9', 'CANCELLED', '任务已取消', '2026-07-18 16:06:25', '2026-07-18 16:06:37', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_a39bf0b87b264ac9\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (421, 'STEP_d46bcbc1a45d46af', 'Z1784361454164', 2, 'CARRY', 'ST-01-02-11-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-18 16:06:25', '2026-07-18 16:06:37', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-11-1\",\"batchNumber\":\"STEP_d46bcbc1a45d46af\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (422, 'STEP_64d056cfd1ed413a', 'Z1784361454164', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-18 16:06:25', '2026-07-18 16:06:37', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_64d056cfd1ed413a\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (423, 'STEP_c70323ad42d84e0c', 'Z1784363346890', 1, 'LATENT', 'ST-02-02-25-1', 'ST-01-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_c70323ad42d84e0c', 'DONE', NULL, '2026-07-18 16:29:33', '2026-07-18 16:31:32', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-25-1\",\"batchNumber\":\"STEP_c70323ad42d84e0c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (424, 'STEP_6c8e6cce7b794d81', 'Z1784363346890', 2, 'CARRY', 'ST-01-02-12-1', 'ST-01-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_6c8e6cce7b794d81', 'DONE', NULL, '2026-07-18 16:29:33', '2026-07-18 16:31:35', '{\"targetCode\":\"ST-01-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-12-1\",\"batchNumber\":\"STEP_6c8e6cce7b794d81\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (425, 'STEP_2ee012e7d2414ab3', 'Z1784363346890', 3, 'LATENT', 'ST-01-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_2ee012e7d2414ab3', 'DONE', NULL, '2026-07-18 16:29:33', '2026-07-18 16:31:38', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_2ee012e7d2414ab3\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (426, 'STEP_050929a3e2a14d06', 'Z1784377857433', 1, 'LATENT', 'ST-01-02-26-1', 'ST-03-01-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_050929a3e2a14d06', 'CANCELLED', '任务已取消', '2026-07-18 20:31:33', '2026-07-18 21:19:02', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_050929a3e2a14d06\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (427, 'STEP_ed159c7b49d04cc1', 'Z1784377857433', 2, 'CARRY', 'ST-03-01-19-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-18 20:31:33', '2026-07-18 21:19:02', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-19-1\",\"batchNumber\":\"STEP_ed159c7b49d04cc1\"}', NULL, NULL, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (428, 'STEP_540716a74ac34d55', 'Z1784377857433', 3, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-18 20:31:33', '2026-07-18 21:19:02', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_540716a74ac34d55\"}', NULL, NULL, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (429, 'STEP_3286c91e15a54a60', 'Z1784377882698', 1, 'LATENT', 'ST-01-02-26-1', 'ST-03-01-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_3286c91e15a54a60', 'DONE', NULL, '2026-07-18 21:19:49', '2026-07-18 21:19:57', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-26-1\",\"batchNumber\":\"STEP_3286c91e15a54a60\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (430, 'STEP_7932a66569b04185', 'Z1784377882698', 2, 'CARRY', 'ST-03-01-19-1', 'ST-03-01-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_7932a66569b04185', 'DONE', NULL, '2026-07-18 21:19:49', '2026-07-18 21:20:28', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-19-1\",\"batchNumber\":\"STEP_7932a66569b04185\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, '123213123', 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (431, 'STEP_d25b9f509db249dc', 'Z1784377882698', 3, 'LATENT', 'ST-03-01-26-1', 'ST-04-02-22-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d25b9f509db249dc', 'DONE', NULL, '2026-07-18 21:19:49', '2026-07-18 21:20:32', '{\"targetCode\":\"ST-04-02-22-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_d25b9f509db249dc\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, '123213123', 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (432, 'STEP_827c2af70a3b4a78', 'Z1784390088809', 1, 'CARRY', 'ST-02-02-15-1', 'ST-02-02-29-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_827c2af70a3b4a78', 'DONE', NULL, '2026-07-18 23:58:50', '2026-07-19 00:03:15', '{\"targetCode\":\"ST-02-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-15-1\",\"batchNumber\":\"STEP_827c2af70a3b4a78\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A02', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (433, 'STEP_d3b9306c3661433a', 'Z1784390363026', 1, 'LATENT', 'ST-02-01-26-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_d3b9306c3661433a', 'DONE', NULL, '2026-07-19 00:02:55', '2026-07-19 00:03:24', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-01-26-1\",\"batchNumber\":\"STEP_d3b9306c3661433a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (434, 'STEP_0bde85bb69cd453c', 'Z1784390363026', 2, 'CARRY', 'ST-01-01-20-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', 'STEP_0bde85bb69cd453c', 'DONE', NULL, '2026-07-19 00:02:55', '2026-07-19 00:03:31', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-20-1\",\"batchNumber\":\"STEP_0bde85bb69cd453c\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (435, 'STEP_d8774e5ed4d44c3a', 'Z1784390363026', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_d8774e5ed4d44c3a', 'DONE', NULL, '2026-07-19 00:02:55', '2026-07-19 00:03:47', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_d8774e5ed4d44c3a\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (436, 'STEP_710a4a1f6acd40e7', 'Z1784390329045', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_710a4a1f6acd40e7', 'DONE', NULL, '2026-07-19 00:03:02', '2026-07-19 00:03:28', '{\"targetCode\":\"ST-03-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_710a4a1f6acd40e7\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (437, 'STEP_d175269e42d74e66', 'Z1784390329045', 2, 'CARRY', 'ST-03-02-25-1', 'ST-03-02-29-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_d175269e42d74e66', 'DONE', NULL, '2026-07-19 00:03:02', '2026-07-19 00:03:42', '{\"shelfHeightUpperLimit\":111,\"targetCode\":\"ST-03-02-29-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-02-25-1\",\"batchNumber\":\"STEP_d175269e42d74e66\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A03', 'CARRY-01', 111, 0, 0);
INSERT INTO `t_task_step` VALUES (438, 'STEP_fa85cefc57294284', 'Z1784434857326', 1, 'CARRY', 'ST-03-01-18-1', 'ST-01-02-19-4', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_fa85cefc57294284', 'CANCELLED', '任务已取消', '2026-07-19 13:14:30', '2026-07-19 13:14:46', '{\"targetCode\":\"ST-01-02-19-4\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-18-1\",\"batchNumber\":\"STEP_fa85cefc57294284\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (439, 'STEP_b243f3eddb9c4527', 'Z1784438067883', 1, 'CARRY', 'ST-03-01-18-1', 'ST-01-02-28-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b243f3eddb9c4527', 'CANCELLED', '任务已取消', '2026-07-19 13:14:54', '2026-07-19 15:01:25', '{\"targetCode\":\"ST-01-02-28-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-18-1\",\"batchNumber\":\"STEP_b243f3eddb9c4527\"}', NULL, 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (440, 'STEP_92e7b143f1034c60', 'Z1784439032853', 1, 'LATENT', 'ST-04-01-25-1', 'ST-02-02-26-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_92e7b143f1034c60', 'CANCELLED', '任务已取消', '2026-07-19 15:33:43', '2026-07-20 09:41:00', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-01-25-1\",\"batchNumber\":\"STEP_92e7b143f1034c60\"}', NULL, 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (441, 'STEP_60293a4f70614ea6', 'Z1784439032853', 2, 'CARRY', 'ST-02-02-21-1', 'ST-02-02-26-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-19 15:33:43', '2026-07-20 09:41:00', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-21-1\",\"batchNumber\":\"STEP_60293a4f70614ea6\"}', NULL, NULL, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (442, 'STEP_071665023f3340bc', 'Z1784439032853', 3, 'LATENT', 'ST-02-02-26-1', 'ST-04-02-20-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-19 15:33:43', '2026-07-20 09:41:00', '{\"targetCode\":\"ST-04-02-20-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_071665023f3340bc\"}', NULL, NULL, NULL, 'A02', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (443, 'STEP_1ee079c633d64ebc', 'Z1784509613478', 1, 'CARRY', 'ST-03-01-09-1', 'ST-03-01-14-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_1ee079c633d64ebc', 'CANCELLED', '任务已取消', '2026-07-20 09:07:13', '2026-07-20 09:40:57', '{\"targetCode\":\"ST-03-01-14-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-09-1\",\"batchNumber\":\"STEP_1ee079c633d64ebc\"}', NULL, 5, NULL, 'A03', 'CARRY-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (444, 'STEP_d2ea6a77f11a4fa8', 'Z1784509677135', 1, 'LATENT', 'ST-04-02-23-1', 'ST-01-01-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', NULL, 'CANCELLED', '任务已取消', '2026-07-20 09:08:14', '2026-07-20 09:40:49', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-23-1\",\"batchNumber\":\"STEP_d2ea6a77f11a4fa8\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (445, 'STEP_ad9a35bf01e44239', 'Z1784509677135', 2, 'CARRY', 'ST-01-01-30-1', 'ST-01-01-25-1', NULL, 'HAS_RACK', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-20 09:08:14', '2026-07-20 09:40:49', '{\"targetCode\":\"ST-01-01-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-30-1\",\"batchNumber\":\"STEP_ad9a35bf01e44239\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (446, 'STEP_02e5abf283644d16', 'Z1784509677135', 3, 'LATENT', 'ST-01-01-25-1', 'ST-04-02-21-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-20 09:08:14', '2026-07-20 09:40:49', '{\"targetCode\":\"ST-04-02-21-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-01-25-1\",\"batchNumber\":\"STEP_02e5abf283644d16\"}', NULL, NULL, NULL, 'A01', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (447, 'STEP_4456ef66716f494f', 'Z1784509631588', 1, 'LATENT', 'ST-04-02-24-1', 'ST-03-01-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-20 09:08:14', '2026-07-20 09:40:54', '{\"targetCode\":\"ST-03-01-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_4456ef66716f494f\"}', NULL, NULL, NULL, 'A03', NULL, NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (448, 'STEP_2a28d6de5d4c461d', 'Z1784509631588', 2, 'CARRY', 'ST-03-01-26-1', 'ST-03-01-32-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-20 09:08:14', '2026-07-20 09:40:54', '{\"shelfHeightUpperLimit\":123213,\"targetCode\":\"ST-03-01-32-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-03-01-26-1\",\"batchNumber\":\"STEP_2a28d6de5d4c461d\"}', NULL, NULL, NULL, 'A03', NULL, 123213, 0, 0);
INSERT INTO `t_task_step` VALUES (449, 'STEP_f6fcd70bf5e24a4d', 'Z1784518843701', 1, 'LATENT', 'ST-01-02-25-1', 'ST-04-02-25-1', 'HAS_RACK', 'FREE', 'FREE', 'HAS_RACK', 'STEP_f6fcd70bf5e24a4d', 'DONE', NULL, '2026-07-20 11:42:58', '2026-07-20 11:43:14', '{\"targetCode\":\"ST-04-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-25-1\",\"batchNumber\":\"STEP_f6fcd70bf5e24a4d\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (450, 'STEP_b226ac615a5e4e27', 'Z1784518843701', 2, 'LATENT', 'ST-04-02-24-1', 'ST-01-02-25-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_b226ac615a5e4e27', 'DONE', NULL, '2026-07-20 11:42:58', '2026-07-20 11:43:18', '{\"targetCode\":\"ST-01-02-25-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_b226ac615a5e4e27\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (451, 'STEP_508c87b860634807', 'Z1784518843701', 3, 'CARRY', 'ST-01-02-25-1', 'ST-01-01-31-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', 'STEP_508c87b860634807', 'DONE', NULL, '2026-07-20 11:42:58', '2026-07-20 11:43:22', '{\"shelfHeightUpperLimit\":111,\"targetCode\":\"ST-01-01-31-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-01-02-25-1\",\"batchNumber\":\"STEP_508c87b860634807\"}', '{\"rcsEnabled\":false,\"result\":\"skipped\"}', 4, NULL, 'A01', 'CARRY-01', 111, 0, 0);
INSERT INTO `t_task_step` VALUES (452, 'STEP_e37d91dbb1984b06', 'Z1784542399515', 1, 'LATENT', 'ST-04-02-24-1', 'ST-02-02-26-1', 'HAS_RACK_GOODS', 'FREE', 'FREE', 'HAS_RACK_GOODS', 'STEP_e37d91dbb1984b06', 'CANCELLED', '任务已取消', '2026-07-20 18:20:48', '2026-07-21 08:51:45', '{\"targetCode\":\"ST-02-02-26-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-04-02-24-1\",\"batchNumber\":\"STEP_e37d91dbb1984b06\"}', NULL, 5, NULL, 'A02', 'LATENT-01', NULL, 0, 0);
INSERT INTO `t_task_step` VALUES (453, 'STEP_68a55dbb8c9947c0', 'Z1784542399515', 2, 'CARRY', 'ST-02-02-26-1', 'ST-02-02-22-1', 'HAS_RACK_GOODS', NULL, 'HAS_RACK', 'HAS_RACK_GOODS', NULL, 'CANCELLED', '任务已取消', '2026-07-20 18:20:48', '2026-07-21 08:51:45', '{\"shelfHeightUpperLimit\":12312,\"targetCode\":\"ST-02-02-22-1\",\"type\":\"TRANSPORT\",\"sourceCode\":\"ST-02-02-26-1\",\"batchNumber\":\"STEP_68a55dbb8c9947c0\"}', NULL, NULL, NULL, 'A02', NULL, 12312, 0, 0);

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
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = 'WMS回调记录表(唯一键uk_taskno_status保证每个任务每状态只回调一次)' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_wms_callback_retry
-- ----------------------------
INSERT INTO `t_wms_callback_retry` VALUES (1, 'WMS000017', 'CREATED', '{\"taskNo\":\"WMS000017\",\"status\":\"CREATED\",\"taskType\":\"入库\",\"fromCode\":\"ST-04-02-24-1\",\"toCode\":\"ST-01-01-04-1\"}', 0, 3, NULL, 'PENDING', '2026-07-15 15:17:36', '2026-07-15 15:02:26', '2026-07-15 15:17:35');
INSERT INTO `t_wms_callback_retry` VALUES (2, 'WMS000017', 'EXECUTING', '{\"taskNo\":\"WMS000017\",\"status\":\"EXECUTING\",\"taskType\":\"入库\",\"fromCode\":\"ST-04-02-24-1\",\"toCode\":\"ST-01-01-04-1\"}', 0, 3, NULL, 'PENDING', '2026-07-15 15:17:33', '2026-07-15 15:02:26', '2026-07-15 15:17:33');
INSERT INTO `t_wms_callback_retry` VALUES (4, 'WMS000017', 'DONE', '{\"taskNo\":\"WMS000017\",\"status\":\"DONE\",\"taskType\":\"入库\",\"fromCode\":\"ST-04-02-24-1\",\"toCode\":\"ST-01-01-04-1\"}', 0, 3, NULL, 'PENDING', '2026-07-15 15:20:22', '2026-07-15 15:08:39', '2026-07-15 15:20:21');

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
