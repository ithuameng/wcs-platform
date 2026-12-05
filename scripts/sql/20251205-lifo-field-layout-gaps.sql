-- 按现场实际库位数重建：一层 60，二层 425。
-- 每个 XXXX 表示 4 个栈列，| 表示 1 个间隔列：第 5/10/15... 列不写入库位。
-- 非间隔列序号 n → 实际 column_no = 5 * floor((n - 1) / 4) + mod(n - 1, 4) + 1
-- 即：1~4 → 1~4，5~8 → 6~9，9~12 → 11~14 ...
-- 二层上块 37 栈，下块 48 栈；上块从第 11 列开始，前 10 列为空。

DELETE FROM t_location WHERE location_code LIKE 'F1-%' OR location_code LIKE 'F2-%';

-- 一层：12 栈 × 5 深 = 60，显示方向反向（最外层 5 在最上）
INSERT INTO t_location
(location_code, zone_type, aisle_code, row_no, column_no, layer_no, state, lane_code, stack_code, depth_index, create_by, update_by)
SELECT
  CONCAT('F1-L01-S', LPAD(s.n, 2, '0'), '-D', LPAD(d.d, 2, '0'), '-F01'),
  'STORAGE',
  NULL,
  6 - d.d,
  5 * FLOOR((s.n - 1) / 4) + MOD(s.n - 1, 4) + 1,
  1,
  'HAS_RACK',
  'L01',
  CONCAT('L01-S', LPAD(s.n, 2, '0')),
  d.d,
  'system', 'system'
FROM (
  WITH RECURSIVE nums AS (
    SELECT 1 n UNION ALL SELECT n + 1 FROM nums WHERE n < 12
  )
  SELECT n FROM nums
) s
CROSS JOIN (
  WITH RECURSIVE depths AS (
    SELECT 1 d UNION ALL SELECT d + 1 FROM depths WHERE d < 5
  )
  SELECT d FROM depths
) d;

-- 二层上侧：37 栈 × 5 深 = 185，显示方向正向（最里层 1 在最上）
-- 上块从第 11 列开始，前 10 列为空
INSERT INTO t_location
(location_code, zone_type, aisle_code, row_no, column_no, layer_no, state, lane_code, stack_code, depth_index, create_by, update_by)
SELECT
  CONCAT('F2-L01-S', LPAD(s.n, 2, '0'), '-D', LPAD(d.d, 2, '0'), '-F02'),
  'STORAGE',
  NULL,
  d.d,
  5 * FLOOR((s.n + 7) / 4) + MOD(s.n + 7, 4) + 1,
  2,
  'HAS_RACK',
  'L01',
  CONCAT('L01-S', LPAD(s.n, 2, '0')),
  d.d,
  'system', 'system'
FROM (
  WITH RECURSIVE nums AS (
    SELECT 1 n UNION ALL SELECT n + 1 FROM nums WHERE n < 37
  )
  SELECT n FROM nums
) s
CROSS JOIN (
  WITH RECURSIVE depths AS (
    SELECT 1 d UNION ALL SELECT d + 1 FROM depths WHERE d < 5
  )
  SELECT d FROM depths
) d;

-- 二层下侧：48 栈 × 5 深 = 240，显示方向反向（最外层 5 在最上）
INSERT INTO t_location
(location_code, zone_type, aisle_code, row_no, column_no, layer_no, state, lane_code, stack_code, depth_index, create_by, update_by)
SELECT
  CONCAT('F2-L02-S', LPAD(s.n, 2, '0'), '-D', LPAD(d.d, 2, '0'), '-F02'),
  'STORAGE',
  NULL,
  6 - d.d,
  5 * FLOOR((s.n - 1) / 4) + MOD(s.n - 1, 4) + 1,
  2,
  'HAS_RACK',
  'L02',
  CONCAT('L02-S', LPAD(s.n, 2, '0')),
  d.d,
  'system', 'system'
FROM (
  WITH RECURSIVE nums AS (
    SELECT 1 n UNION ALL SELECT n + 1 FROM nums WHERE n < 48
  )
  SELECT n FROM nums
) s
CROSS JOIN (
  WITH RECURSIVE depths AS (
    SELECT 1 d UNION ALL SELECT d + 1 FROM depths WHERE d < 5
  )
  SELECT d FROM depths
) d;
