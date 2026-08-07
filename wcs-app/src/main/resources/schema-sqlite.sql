-- ============================================================================
-- WCS Platform SQLite 嵌入式存储 DDL
-- 基于 Java Entity 类自动生成，与 MyBatis-Plus 字段映射完全一致
-- 所有时间字段使用 TEXT 存储（通过 SqliteLocalDateTimeTypeHandler 转换）
-- ============================================================================

-- 1. 库位表
CREATE TABLE IF NOT EXISTS t_location (
                                          id                INTEGER PRIMARY KEY,
                                          location_code     TEXT    NOT NULL,
                                          zone_type         TEXT,
                                          aisle_code        TEXT,
                                          row_no            INTEGER,
                                          column_no         INTEGER,
                                          layer_no          INTEGER,
                                          state             TEXT,
                                          locked_by_task    TEXT,
                                          locked_at         INTEGER,
                                          pre_lock_state    TEXT,
                                          pallet_code       TEXT,
                                          create_time       TEXT    NOT NULL,
                                          update_time       TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_location_code ON t_location(location_code);
CREATE INDEX IF NOT EXISTS idx_location_aisle ON t_location(aisle_code);
CREATE INDEX IF NOT EXISTS idx_location_state ON t_location(state);

-- 2. 场景配置表
CREATE TABLE IF NOT EXISTS t_scene_config (
                                              id                        INTEGER PRIMARY KEY,
                                              scene_code                TEXT    NOT NULL,
                                              scene_name                TEXT,
                                              description               TEXT,
                                              active                    INTEGER DEFAULT 0,
                                              latent_enabled            INTEGER DEFAULT 1,
                                              carry_enabled             INTEGER DEFAULT 1,
                                              inbound_enabled           INTEGER DEFAULT 1,
                                              outbound_enabled          INTEGER DEFAULT 1,
                                              move_enabled              INTEGER DEFAULT 1,
                                              replenish_enabled         INTEGER DEFAULT 0,
                                              inbound_strategy_chain    TEXT,
                                              outbound_strategy_chain   TEXT,
                                              replenish_strategy_chain  TEXT,
                                              move_strategy_chain       TEXT,
                                              direct_aisles             TEXT,
                                              global_direct             INTEGER DEFAULT 0,
                                              dock_strategy             TEXT DEFAULT 'NORMAL',
                                              replenish_auto_start      INTEGER DEFAULT 0,
                                              replenish_threshold       INTEGER DEFAULT 3,
                                              replenish_interval_sec    INTEGER DEFAULT 300,
                                              order_pool_enabled        INTEGER DEFAULT 0,
                                              accumulation_seconds      INTEGER DEFAULT 10,
                                              max_active_channels       INTEGER DEFAULT 3,
                                              max_wait_minutes          INTEGER DEFAULT 30,
                                              retry_interval_ms         INTEGER DEFAULT 3000,
                                              timeout_check_interval_ms INTEGER DEFAULT 30000,
                                              aisle_priority_enabled    INTEGER DEFAULT 0,
                                              aisle_priority_max_wait_ms INTEGER DEFAULT 60000,
                                              hot_aisle_enabled         INTEGER DEFAULT 0,
                                              high_priority_aisles      TEXT,
                                              hot_aisle_boost_factor    INTEGER DEFAULT 2,
                                              task_flow_rules           TEXT,
                                              inbound_task_labels       TEXT,
                                              create_time               TEXT    NOT NULL,
                                              update_time               TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_scene_code ON t_scene_config(scene_code);

-- 3. 任务计划表
CREATE TABLE IF NOT EXISTS t_task_plan (
                                           id                  INTEGER PRIMARY KEY,
                                           task_no             TEXT    NOT NULL,
                                           task_type           TEXT,
                                           source              TEXT,
                                           current_step_index  INTEGER DEFAULT -1,
                                           total_steps         INTEGER DEFAULT 0,
                                           status              TEXT,
                                           from_code           TEXT,
                                           to_code             TEXT,
                                           create_time         TEXT    NOT NULL,
                                           update_time         TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_task_no ON t_task_plan(task_no);
CREATE INDEX IF NOT EXISTS idx_tp_status ON t_task_plan(status);

-- 4. 任务步骤表
CREATE TABLE IF NOT EXISTS t_task_step (
                                           id                  INTEGER PRIMARY KEY,
                                           step_id             TEXT,
                                           task_no             TEXT    NOT NULL,
                                           step_no             INTEGER,
                                           step_type           TEXT,
                                           from_position       TEXT,
                                           to_position         TEXT,
                                           expect_from_state   TEXT,
                                           expect_to_state     TEXT,
                                           after_from_state    TEXT,
                                           after_to_state      TEXT,
                                           agv_command_id      TEXT,
                                           status              TEXT,
                                           fail_reason         TEXT,
                                           request_data        TEXT,
                                           response_data       TEXT,
                                           pallet_code         TEXT,
                                           storage_aisle_code  TEXT,
                                           assigned_agv_id     TEXT,
                                           max_height          INTEGER,
                                           agv_status          INTEGER DEFAULT 0,
                                           create_time         TEXT    NOT NULL,
                                           update_time         TEXT
);
CREATE INDEX IF NOT EXISTS idx_ts_task_no ON t_task_step(task_no);
CREATE INDEX IF NOT EXISTS idx_ts_status ON t_task_step(status);

-- 5. 自定义策略表
CREATE TABLE IF NOT EXISTS t_custom_strategy (
                                                 id                INTEGER PRIMARY KEY,
                                                 strategy_name     TEXT    NOT NULL,
                                                 display_name      TEXT,
                                                 description       TEXT,
                                                 task_type         TEXT,
                                                 step_definitions  TEXT,
                                                 enabled           INTEGER DEFAULT 1,
                                                 create_time       TEXT    NOT NULL,
                                                 update_time       TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_strategy_name ON t_custom_strategy(strategy_name);

-- 6. API日志表
CREATE TABLE IF NOT EXISTS t_api_log (
                                         id              INTEGER PRIMARY KEY,
                                         api_path        TEXT,
                                         api_desc        TEXT,
                                         request_body    TEXT,
                                         response_body   TEXT,
                                         success         INTEGER DEFAULT 1,
                                         error_message   TEXT,
                                         duration_ms     INTEGER,
                                         create_time     TEXT    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_api_path ON t_api_log(api_path);
CREATE INDEX IF NOT EXISTS idx_api_create_time ON t_api_log(create_time);

-- 7. 审计日志表
CREATE TABLE IF NOT EXISTS t_audit_log (
                                           id              INTEGER PRIMARY KEY,
                                           operator        TEXT,
                                           operate_type    TEXT,
                                           target_type     TEXT,
                                           target_key      TEXT,
                                           target_id       INTEGER,
                                           description     TEXT,
                                           request_params  TEXT,
                                           before_data     TEXT,
                                           after_data      TEXT,
                                           client_ip       TEXT,
                                           success         INTEGER DEFAULT 1,
                                           error_message   TEXT,
                                           duration_ms     INTEGER,
                                           create_time     TEXT    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_audit_create_time ON t_audit_log(create_time);
CREATE INDEX IF NOT EXISTS idx_audit_target ON t_audit_log(target_type, target_key);

-- 8. 蓄单池订单表
CREATE TABLE IF NOT EXISTS t_pooled_order (
                                              task_no             TEXT    PRIMARY KEY,
                                              task_type           TEXT,
                                              from_code           TEXT,
                                              to_code             TEXT,
                                              storage_aisle_code  TEXT,
                                              priority            INTEGER DEFAULT 0,
                                              status              TEXT,
                                              create_time         TEXT,
                                              max_height          INTEGER
);
CREATE INDEX IF NOT EXISTS idx_po_status ON t_pooled_order(status);
CREATE INDEX IF NOT EXISTS idx_po_aisle ON t_pooled_order(storage_aisle_code);

-- 9. 巷道接驳位配置表
CREATE TABLE IF NOT EXISTS t_aisle_dock_config (
                                                   id                   INTEGER PRIMARY KEY,
                                                   aisle_code           TEXT    NOT NULL,
                                                   inbound_enabled      INTEGER DEFAULT 0,
                                                   inbound_dock_codes   TEXT,
                                                   outbound_enabled     INTEGER DEFAULT 0,
                                                   outbound_dock_codes  TEXT,
                                                   create_time          TEXT,
                                                   update_time          TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_aisle ON t_aisle_dock_config(aisle_code);

-- 10. 区域类型配置表
CREATE TABLE IF NOT EXISTS t_zone_type (
                                           id              INTEGER PRIMARY KEY,
                                           zone_code       TEXT    NOT NULL,
                                           zone_name       TEXT,
                                           zone_category   TEXT,
                                           allowed_states  TEXT,
                                           sort_order      INTEGER DEFAULT 0,
                                           enabled         INTEGER DEFAULT 1,
                                           create_time     TEXT    NOT NULL,
                                           update_time     TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_zone_code ON t_zone_type(zone_code);

-- 11. WMS回调重试表
CREATE TABLE IF NOT EXISTS t_wms_callback_retry (
                                                    id               INTEGER PRIMARY KEY,
                                                    task_no          TEXT    NOT NULL,
                                                    task_status      TEXT    NOT NULL,
                                                    payload_json     TEXT,
                                                    retry_count      INTEGER DEFAULT 0,
                                                    max_retries      INTEGER DEFAULT 3,
                                                    last_error       TEXT,
                                                    retry_status     TEXT    DEFAULT 'PENDING',
                                                    next_retry_time  TEXT,
                                                    create_time      TEXT    NOT NULL,
                                                    update_time      TEXT
);
CREATE INDEX IF NOT EXISTS idx_wcr_status ON t_wms_callback_retry(retry_status);
CREATE INDEX IF NOT EXISTS idx_wcr_next_retry ON t_wms_callback_retry(next_retry_time);

-- ============================================================================
-- 序列号表（模拟 MySQL AUTO_INCREMENT 序列，供 SqliteSequenceService 使用）
-- ============================================================================
CREATE TABLE IF NOT EXISTS t_sequence (
                                          seq_name    TEXT    PRIMARY KEY,
                                          current_val INTEGER NOT NULL DEFAULT 0
);

INSERT OR IGNORE INTO t_sequence (seq_name, current_val) VALUES ('task_no', 0);
INSERT OR IGNORE INTO t_sequence (seq_name, current_val) VALUES ('step_id', 0);
INSERT OR IGNORE INTO t_sequence (seq_name, current_val) VALUES ('location_code', 0);
INSERT OR IGNORE INTO t_sequence (seq_name, current_val) VALUES ('strategy_name', 0);
