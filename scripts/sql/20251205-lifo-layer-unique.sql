-- 地堆 LIFO：层作为真实生成维度
-- 唯一性从 stack_code + depth_index 扩展为 stack_code + depth_index + layer_no
-- 适用：已执行 20251205-lifo-location-fields.sql 的数据库升级。

ALTER TABLE `t_location`
  DROP INDEX `uk_stack_depth`,
  ADD UNIQUE INDEX `uk_lifo_stack_depth_layer` (`stack_code`, `depth_index`, `layer_no`);
