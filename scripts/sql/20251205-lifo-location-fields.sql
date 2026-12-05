-- 地堆 LIFO 倒库链：库位与任务链字段扩展
-- 适用：已有 wcs-platform 数据库升级；执行前建议备份。

ALTER TABLE `t_location`
  ADD COLUMN `lane_code` varchar(32) NULL DEFAULT NULL COMMENT '物理通道/列号（地堆 LIFO）',
  ADD COLUMN `stack_code` varchar(32) NULL DEFAULT NULL COMMENT 'LIFO栈编码',
  ADD COLUMN `depth_index` int(11) NULL DEFAULT NULL COMMENT '栈内深度：1=最里，数字越大越外',
  ADD UNIQUE INDEX `uk_stack_depth` (`stack_code`, `depth_index`),
  ADD INDEX `idx_lane_stack` (`lane_code`, `stack_code`);

ALTER TABLE `t_task_plan`
  ADD COLUMN `chain_no` varchar(64) NULL DEFAULT NULL COMMENT '任务链编号：LIFO 倒库链使用',
  ADD INDEX `idx_chain_no` (`chain_no`);

ALTER TABLE `t_task_step`
  ADD COLUMN `chain_no` varchar(64) NULL DEFAULT NULL COMMENT '任务链编号：LIFO 倒库链使用',
  ADD COLUMN `seq_no` int(11) NULL DEFAULT NULL COMMENT '链内步骤序号',
  ADD COLUMN `step_role` varchar(32) NULL DEFAULT NULL COMMENT '步骤角色：REHANDLE_OUT/TARGET_MOVE/REHANDLE_BACK/INBOUND/MOVE',
  ADD INDEX `idx_chain_seq` (`chain_no`, `seq_no`);
