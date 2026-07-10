-- ============================================================
-- WCS PLC(S7) 对接模块 - 数据表
-- 说明：在 wcs-orchestrator 库中执行本脚本即可建表
-- ============================================================

-- PLC 设备配置表
CREATE TABLE IF NOT EXISTS t_plc_device (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  device_code    VARCHAR(64)  NOT NULL COMMENT '设备编码(唯一, 业务侧引用)',
  device_name    VARCHAR(128) DEFAULT NULL COMMENT '设备名称',
  ip             VARCHAR(64)  NOT NULL COMMENT 'PLC IP 地址',
  port           INT          DEFAULT 102 COMMENT '端口, 默认 102',
  rack           INT          DEFAULT 0 COMMENT '机架号 rack',
  slot           INT          DEFAULT 1 COMMENT '槽号 slot',
  plc_type       VARCHAR(32)  DEFAULT 'S7-1200' COMMENT 'PLC型号: S7-1200/S7-1500/S7-300/S7-400/S7-200/S7-200_SMART',
  connect_timeout INT         DEFAULT 3000 COMMENT '连接超时(ms)',
  receive_timeout  INT         DEFAULT 3000 COMMENT '接收超时(ms)',
  enabled        TINYINT      DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  remark         VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_code (device_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC设备配置表';

-- PLC 变量点表配置
CREATE TABLE IF NOT EXISTS t_plc_variable (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  device_code    VARCHAR(64)  NOT NULL COMMENT '关联设备编码(t_plc_device.device_code)',
  var_name       VARCHAR(64)  NOT NULL COMMENT '变量名(业务侧引用, 如 agvArrived)',
  var_address    VARCHAR(64)  NOT NULL COMMENT 'PLC地址, 如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0',
  data_type      VARCHAR(16)  NOT NULL COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  rw_direction   VARCHAR(16)  DEFAULT 'READ' COMMENT '读写方向: READ/WRITE/READ_WRITE',
  poll_enable    TINYINT      DEFAULT 0 COMMENT '是否轮询(1轮询 0不轮询)',
  poll_interval  INT          DEFAULT 1000 COMMENT '轮询间隔(ms), 仅在 poll_enable=1 时生效',
  str_length     INT          DEFAULT 0 COMMENT 'STRING 类型读取长度(0=按S7字符串协议自动解析)',
  remark         VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_var (device_code, var_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC变量点表配置';

-- ============================================================
-- 初始化示例数据（演示用，可删除）
-- 一个 S7-1200 设备 + 两个变量：一个BOOL(到位信号) + 一个REAL(温度)
-- ============================================================
INSERT INTO t_plc_device (device_code, device_name, ip, port, rack, slot, plc_type, enabled, remark)
VALUES ('PLC-DEMO', '演示PLC', '192.168.0.1', 102, 0, 1, 'S7-1200', 1, '示例设备, 请改为真实IP')
ON DUPLICATE KEY UPDATE device_name = VALUES(device_name);

INSERT INTO t_plc_variable (device_code, var_name, var_address, data_type, rw_direction, poll_enable, poll_interval, remark)
VALUES
  ('PLC-DEMO', 'arrived',   'DB1.DBX0.0', 'BOOL',   'READ', 1, 500,  '物料到位信号'),
  ('PLC-DEMO', 'temp',      'DB1.DBD4',   'REAL',   'READ', 1, 1000, '当前温度'),
  ('PLC-DEMO', 'startCmd',  'DB1.DBX0.1', 'BOOL',   'WRITE', 0, 1000, '启动命令(下发)')
ON DUPLICATE KEY UPDATE var_address = VALUES(var_address);

-- ============================================================
-- PLC 复合条件规则（多地址同时满足才触发动作，覆盖大多数开发场景）
-- ============================================================

-- 规则头
CREATE TABLE IF NOT EXISTS t_plc_rule (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  rule_code       VARCHAR(64)  NOT NULL COMMENT '规则编码(唯一, 业务侧引用)',
  rule_name       VARCHAR(128) DEFAULT NULL COMMENT '规则名称',
  enabled         TINYINT      DEFAULT 1 COMMENT '是否启用(1启用 0停用)',
  trigger_mode    VARCHAR(16)  DEFAULT 'EDGE' COMMENT '触发方式: EDGE(跳变触发一次)/LEVEL(持续满足按间隔重发)',
  debounce_ms     INT          DEFAULT 0 COMMENT '防抖/最小触发间隔(ms), 仅 LEVEL 模式生效',
  logic_expr      VARCHAR(256) DEFAULT NULL COMMENT '逻辑表达式(引用条件alias, 支持 AND/OR/NOT/括号), 为空=全部AND',
  hold_ms         INT          DEFAULT 0 COMMENT '持续满足毫秒数(0=立即触发)',
  cooldown_ms     INT          DEFAULT 0 COMMENT '触发后冷却毫秒(0=无)',
  error_policy    VARCHAR(16)  DEFAULT 'FAIL' COMMENT '读失败策略: FAIL(视为不满足)/SKIP(本拍跳过, 保留状态)',
  action_type     VARCHAR(16)  DEFAULT 'EVENT' COMMENT '动作类型: WEBHOOK/EVENT, 可逗号分隔多动作(如 EVENT,WEBHOOK)',
  action_config   VARCHAR(512) DEFAULT NULL COMMENT '动作配置(JSON), 如 {"url":"http://...","method":"POST"}',
  payload_template VARCHAR(1024) DEFAULT NULL COMMENT '动作载荷模板(JSON), 用 ${别名} 引用捕获到的PLC值',
  description     VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rule_code (rule_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC复合条件规则头';

-- 规则条件行
CREATE TABLE IF NOT EXISTS t_plc_rule_condition (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  rule_id         BIGINT       NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  device_code     VARCHAR(64)  NOT NULL COMMENT '设备编码',
  var_name        VARCHAR(64)  DEFAULT NULL COMMENT '点表变量名(填了则从点表取地址+类型)',
  var_address     VARCHAR(64)  DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定)',
  data_type       VARCHAR(16)  DEFAULT 'BOOL' COMMENT '数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  operator        VARCHAR(8)   NOT NULL COMMENT '运算符: EQ/NE/GT/GE/LT/LE/TRUE/FALSE/BETWEEN',
  expected_value  VARCHAR(64)  DEFAULT NULL COMMENT '期望值(按类型解析); BETWEEN 用 "min,max"',
  alias           VARCHAR(64)  DEFAULT NULL COMMENT '该条件值的输出名, 用于 ${别名} 替换',
  bit_index       INT          DEFAULT NULL COMMENT '位提取(整型有效): 取该bit作为BOOL(0/1)再比较',
  seq             INT          DEFAULT 0 COMMENT '排序',
  description     VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rule_id (rule_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC复合条件规则-条件行';

-- 规则写回动作表（action_type 含 WRITE 时生效；支持一条规则写回多个 PLC 变量，实现闭环控制）
CREATE TABLE IF NOT EXISTS t_plc_rule_write (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  rule_id        BIGINT       NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  device_code    VARCHAR(64)  NOT NULL COMMENT '目标设备编码(写回哪台PLC)',
  var_name       VARCHAR(64)  DEFAULT NULL COMMENT '点表变量名(填了则地址/类型取自点表)',
  var_address    VARCHAR(64)  DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定; Modbus用 0x/1x/3x/4x+偏移, 如 4x100)',
  data_type      VARCHAR(16)  NOT NULL COMMENT '写入数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  write_value    VARCHAR(256) DEFAULT NULL COMMENT '写入值模板(支持 ${别名} 引用捕获值, 如 1 / ${agvId} / true)',
  seq            INT          DEFAULT 1 COMMENT '执行顺序',
  description    VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rule_id (rule_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC规则写回动作表';

-- 示例规则：到位信号=TRUE 且 温度>50 → 发事件
INSERT INTO t_plc_rule (rule_code, rule_name, enabled, trigger_mode, action_type, payload_template, description)
VALUES ('DEMO_DBL_SIGNAL', '示例-双信号联动', 1, 'EDGE', 'EVENT',
        '{"device":"${deviceCode}","arrived":"${arrived}","temp":"${temp}"}', '到位且温度超阈值时触发')
ON DUPLICATE KEY UPDATE rule_name = VALUES(rule_name);

SET @rule_id = (SELECT id FROM t_plc_rule WHERE rule_code = 'DEMO_DBL_SIGNAL');
INSERT INTO t_plc_rule_condition (rule_id, device_code, var_name, data_type, operator, expected_value, alias, seq, description)
VALUES
  (@rule_id, 'PLC-DEMO', 'arrived', 'BOOL', 'TRUE', NULL, 'arrived', 1, '物料到位'),
  (@rule_id, 'PLC-DEMO', 'temp',    'REAL', 'GT',   '50',  'temp',    2, '温度>50')
ON DUPLICATE KEY UPDATE operator = VALUES(operator);

-- ============================================================
-- 升级脚本（幂等：可重复执行，已存在的列自动跳过，不再报 1060）
-- 适用于从「不含 logic_expr/hold_ms/... 字段」的老库升级到新结构
-- ============================================================
DROP PROCEDURE IF EXISTS __plc_add_col;
DELIMITER $$
CREATE PROCEDURE __plc_add_col(IN p_tbl VARCHAR(64), IN p_col VARCHAR(64), IN p_def VARCHAR(256))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_tbl AND COLUMN_NAME = p_col
  ) THEN
    SET @sql = CONCAT('ALTER TABLE `', p_tbl, '` ADD COLUMN `', p_col, '` ', p_def);
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;

CALL __plc_add_col('t_plc_rule',          'logic_expr',   "VARCHAR(256) DEFAULT NULL COMMENT '逻辑表达式(引用条件alias, 支持 AND/OR/NOT/括号), 为空=全部AND'");
CALL __plc_add_col('t_plc_rule',          'hold_ms',      "INT DEFAULT 0 COMMENT '持续满足毫秒数(0=立即触发)'");
CALL __plc_add_col('t_plc_rule',          'cooldown_ms',  "INT DEFAULT 0 COMMENT '触发后冷却毫秒(0=无)'");
CALL __plc_add_col('t_plc_rule',          'error_policy', "VARCHAR(16) DEFAULT 'FAIL' COMMENT '读失败策略: FAIL(不满足)/SKIP(本拍跳过, 保留状态)'");
CALL __plc_add_col('t_plc_rule_condition', 'bit_index',   "INT DEFAULT NULL COMMENT '位提取(整型有效): 取该bit作为BOOL再比较'");
CALL __plc_add_col('t_plc_device', 'protocol', "VARCHAR(16) DEFAULT 'S7' COMMENT '协议: S7/MODBUS_TCP'");
CALL __plc_add_col('t_plc_device', 'modbus_unit_id', "INT DEFAULT 1 COMMENT 'Modbus从站地址(unitId), 仅 protocol=MODBUS_TCP 时生效'");
CREATE TABLE IF NOT EXISTS t_plc_rule_write (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  rule_id        BIGINT       NOT NULL COMMENT '所属规则(t_plc_rule.id)',
  device_code    VARCHAR(64)  NOT NULL COMMENT '目标设备编码(写回哪台PLC)',
  var_name       VARCHAR(64)  DEFAULT NULL COMMENT '点表变量名(填了则地址/类型取自点表)',
  var_address    VARCHAR(64)  DEFAULT NULL COMMENT 'PLC地址(未填var_name时直接指定; Modbus用 0x/1x/3x/4x+偏移, 如 4x100)',
  data_type      VARCHAR(16)  NOT NULL COMMENT '写入数据类型: BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING',
  write_value    VARCHAR(256) DEFAULT NULL COMMENT '写入值模板(支持 ${别名} 引用捕获值, 如 1 / ${agvId} / true)',
  seq            INT          DEFAULT 1 COMMENT '执行顺序',
  description    VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rule_id (rule_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC规则写回动作表';

DROP PROCEDURE __plc_add_col;

-- ============================================================
-- 高级示例：逻辑表达式 + 区间(BETWEEN) + 稳态(hold) + 冷却(cooldown)
-- logic_expr = "arrived AND (temp_ok OR temp_in_range)"  默认停用, 启用前请改真实地址
-- ============================================================
INSERT INTO t_plc_rule (rule_code, rule_name, enabled, trigger_mode, logic_expr, hold_ms, cooldown_ms, action_type, payload_template, description)
VALUES ('DEMO_ADV', '示例-高级复合规则', 0, 'EDGE', 'arrived AND (temp_ok OR temp_in_range)', 2000, 5000, 'EVENT',
        '{"device":"${deviceCode}","arrived":"${arrived}","temp":"${temp}"}', '演示逻辑表达式/稳态/区间/冷却(默认停用)')
ON DUPLICATE KEY UPDATE rule_name = VALUES(rule_name);

SET @adv_id = (SELECT id FROM t_plc_rule WHERE rule_code = 'DEMO_ADV');
INSERT INTO t_plc_rule_condition (rule_id, device_code, var_name, data_type, operator, expected_value, alias, seq, description)
VALUES
  (@adv_id, 'PLC-DEMO', 'arrived', 'BOOL', 'TRUE',    NULL,    'arrived',      1, '物料到位'),
  (@adv_id, 'PLC-DEMO', 'temp',    'REAL', 'GT',      '50',    'temp_ok',      2, '温度>50'),
  (@adv_id, 'PLC-DEMO', 'temp',    'REAL', 'BETWEEN', '0,100', 'temp_in_range', 3, '温度在0~100之间')
ON DUPLICATE KEY UPDATE operator = VALUES(operator);

-- 高级示例2：触发后写回 PLC（闭环）。arrived=TRUE 且 temp_ok → 写 startCmd=1 到 PLC-DEMO（默认停用）
INSERT INTO t_plc_rule (rule_code, rule_name, enabled, trigger_mode, logic_expr, action_type, payload_template, description)
VALUES ('DEMO_WRITE', '示例-写回PLC闭环', 0, 'EDGE', 'arrived AND temp_ok', 'WRITE',
        '{"device":"${deviceCode}","arrived":"${arrived}"}', '演示条件满足后自动写回PLC(默认停用)')
ON DUPLICATE KEY UPDATE rule_name = VALUES(rule_name);

SET @w_id = (SELECT id FROM t_plc_rule WHERE rule_code = 'DEMO_WRITE');
INSERT INTO t_plc_rule_condition (rule_id, device_code, var_name, data_type, operator, expected_value, alias, seq, description)
VALUES
  (@w_id, 'PLC-DEMO', 'arrived', 'BOOL', 'TRUE', NULL, 'arrived', 1, '物料到位'),
  (@w_id, 'PLC-DEMO', 'temp',    'REAL', 'GT',   '50',  'temp_ok', 2, '温度>50')
ON DUPLICATE KEY UPDATE operator = VALUES(operator);

INSERT INTO t_plc_rule_write (rule_id, device_code, var_name, data_type, write_value, seq, description)
VALUES (@w_id, 'PLC-DEMO', 'startCmd', 'BOOL', '1', 1, '写启动命令=1')
ON DUPLICATE KEY UPDATE write_value = VALUES(write_value);
