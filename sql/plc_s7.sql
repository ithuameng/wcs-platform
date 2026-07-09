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
