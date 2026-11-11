---
name: wcs-task-diagnose
description: WCS 任务全生命周期诊断（日志驱动）。当用户要求"排查某个任务"、"任务卡住/编排失败/卡在执行中"、"为什么起点/目标货位状态不对"、"任务为什么无法编排"、"诊断 taskNo xxx"、"WMS 看不到任务完成"、"分析 agv-wcs.log"时使用。以 agv-wcs.log 为主，从日志还原任务从入池→编排→执行→回调的完整时间线与货位状态变更史，定位编排失败/状态异常根因。
---

# WCS 任务全生命周期诊断（日志驱动）

排障思路：**拿 taskNo（或货位号）在 agv-wcs.log 里还原时间线 → 定位卡在哪个阶段（入池/编排/执行/回调）→ 用"报错对照表"定位根因 → 需要时才查数据库/接口补充。**

生产现场通常只有日志文件，不连数据库。本 skill 优先纯日志分析。

## 快捷入口（先跑这个，省掉手工 grep）

项目内已有一键诊断工具：

- **双击** `tools/diagnose/诊断任务.bat` → 输入任务号（`SYS-9A9D2374`）或货位号（`B02-02-27-01`），自动检索 `logs/*.log` 及全部 `.gz` 归档，输出事件时间线、阶段判定、根因对照、关联货位/步骤/AGV，并把完整报告落到 `tools/diagnose/reports/`
- 命令行：`py tools/diagnose/task_diagnose.py --code SYS-9A9D2374`；`--list` 列最近任务号；`--full` 不聚合逐行输出；`--log-dir` 指定日志目录
- 输入 L 可列出最近任务号（不知道单号时用）；输入货位号则切换到货位溯源模式，输出状态变更史与责任任务
- bat 只是交互壳，分析逻辑在 `task_diagnose.py`（纯标准库，需 Python 3）。现场无 Python 时按下面第 0~5 节手工执行

## 0. 找到并读取日志

- 日志位置：`<部署目录>/logs/agv-wcs.log`，按天滚动归档为 `agv-wcs.log.YYYY-MM-DD.N.gz`
- 格式：`2026-11-06 10:25:25.832 [线程名] LEVEL  缩写Logger - 消息`（`com.warehouse.wcs` 为 DEBUG 级，关键细节都在）
- 读 .gz 归档（py 标准库）：
  ```
  py -c "import sys,gzip; sys.stdout.reconfigure(encoding='utf-8'); print(gzip.open(r'logs/agv-wcs.log.2026-11-05.0.gz','rt',encoding='utf-8',errors='replace').read())"
  ```
- 用户只给了一段日志/没给路径时，先确认日志覆盖的时间范围（grep 首尾行的时间戳），防止排查的任务不在当前文件里

## 1. 日志中的关键行模式（识别"事件"）

按 logger 前缀分类，这些行模式是诊断的"乐高积木"：

| 事件 | 日志行模式（真实样例） | 说明 |
|---|---|---|
| 入池/出池 | `[蓄单池] 订单出池 → 编排 taskNo=X, aisle=01, 池内剩余=n` | OrderPoolService，编排的开始 |
| 编排失败 | `[蓄单编排器] 编排失败: X → <原因>` (WARN) | 原因即 TaskOrchestrator 的判定文案，直接对照表 3 |
| 失败回滚 | `[蓄单池] 订单编排失败，已回滚到蓄单池 taskNo=X` | 回池重试；连续失败 50 次有安全阀 |
| 货位预锁成功 | `[位号] CAS可重入: 本任务已预锁, token=X` / `Phase 2 CAS锁定成功 ✓` | ValidateHandler/LockHandler (DEBUG) |
| **货位状态变更** | `[位号] 解锁并设置状态: 任务锁定中 → 空闲无空架 (token=X)` | **Position 的状态变更全程留痕，这是货位"历史表"的日志版** |
| 取货释放 | `取货完成，提前释放FROM位: STEP_xxx step=n #位号, from=旧状态 → {}` | StepExecutor；FROM 位提前释放 |
| 托盘绑定 | `取货完成 暂存托盘码: 位号 → step, pallet=托盘码` | 托盘与任务的绑定时刻 |
| 校验失败 | `源位状态不匹配: 期望=.., 实际=..` / `源位已被其他任务锁定: 位号 lockedBy=y` | ValidateHandler，执行期失败 |
| 锁定失败 | `锁定源位失败: 位号 (期望=..)` | LockHandler，失败自动回滚源位 |
| 任务状态 | `任务计划 X → CREATED/EXECUTING/DONE/FAILED` 类行（TaskPlanStore） | 任务级状态流转 |

**状态中文对照**：`空闲无空架`=FREE / `空架有货`=HAS_RACK_GOODS / `有空架无货`=HAS_RACK / `任务锁定中`=LOCKED。

**关联任务的三个键**：taskNo（如 `SYS-5614ABE7`）、stepId（`STEP_2118529624676896768`，即 RCS batchNumber）、货位号（`B01-01-32-01`，位号=区域-排-列-层）。同一个任务在日志里通过 `taskNo=..` 和 `token=..` 两种形式出现。

## 2. 主流程：还原单个任务的时间线

1. **粗筛**：grep taskNo（含 token= 形式），拿到首次出现→最后出现的时间窗口：
   ```
   grep / findstr "SYS-5614ABE7" logs\agv-wcs.log
   ```
   跨天任务要把滚动 .gz 一并搜（Step0 的 gzip 方法）。
2. **定位阶段**：按下面决策——
   - 只有 `订单出池 → 编排` + `编排失败: → 原因` + `已回滚`，反复出现 → **编排失败**，跳第 3 步
   - 只有出池没有后续 → 编排调度没轮到它（看 `[蓄单编排器] 开始编排轮次，池内订单=n`、活跃巷道锁定行）
   - 有 `CAS锁定成功`/`取货完成` 后长时间无新行 → **执行卡死**，跳第 4 步
   - 有完成/DONE 行但 WMS 无感 → **回调问题**，跳第 5 步
3. **编排失败深挖**：
   - 直接读 `编排失败: X → 原因`，查表 3 得根因和处置
   - 找同期 `[位号] 解锁并设置状态` / `预锁失败` 行，看失败那一刻起点/目标位的实际状态
   - 一批订单都失败 → 看失败原因是否相同（资源性故障：缓存区满/巷道停用/策略链空）
4. **执行卡死深挖**：
   - 看最后几行停在哪：`Phase 2 CAS锁定成功` 之后无 RCS 相关行 = 下发未成功；有 RCS 下发行之后无回调 = RCS 没回
   - grep stepId（`STEP_...`）看取货/放货各行是否成对出现
   - `锁定源位失败/目标位失败` → 回滚自动发生，任务 FAILED
5. **回调问题**：grep `callback`/taskNo，看回调调用报错（WMS 地址不通/HTTP 异常）；数据库可达时查 `t_wms_callback_retry`（见附录）
6. **汇总输出**：按时间线给用户一段"任务传记"：何时入池→何时编排→每步何时取货/放货→卡在哪一行→根因→建议动作。

## 3. 起点或目标货位状态异常的溯源（本 skill 的核心价值）

**货位没有状态变更历史表，但 DEBUG 日志里每次变更都有留痕。** 溯源步骤：

1. grep 货位号（如 `B01-01-32-01`），按时间排序得到该位**完整状态变更史**：
   - `[位号] 解锁并设置状态: 旧状态 → 新状态 (token=任务号)` —— 每一次状态迁移及责任人任务
   - `[位号] CAS可重入 / 预锁` —— 每次被哪个任务锁定
   - 编排期的 `预锁失败: 期望=xx 实际=xx lockedBy=yy` —— 曾经谁想锁它没锁成
2. **从最后一次"正确的状态"往后看，找第一个"不该发生的变更"**：
   - `→ 空闲无空架` 但 WMS 认为有货 = 托盘绑定丢失（对照该时刻是否有 `取货完成 暂存托盘码` 行——有取货行说明确实搬走了，WMS 数据滞后；没有取货行却变 FREE = 异常释放，查 token 任务是否 CANCELLED/FAILED 回滚）
   - 停在 `任务锁定中` 且最后一次 token 对应的任务 FAILED/CANCELLED = **回滚没释放锁**（无主锁）
   - `→ 空架有货` 出现在没任务 token 的时间点 = 人工 bind-rack/bind-pallet 接口操作（数据库可达时用 t_api_log 佐证）
3. 结合任务的 expect 状态判断"谁对谁错"：
   - 编排预期 `期望=有空架无货 实际=空闲无空架` → 上一个任务的放货回调没执行或执行错
   - `lockedBy=其他任务` → 先去诊断那个任务（僵尸任务），不是本任务的问题
4. 结论输出格式：`位号：10:25:26 由任务 A 置为空架有货 → 11:03:00 任务 B 预锁失败(实际=空闲无空架) → 根因：任务 A 的放货回调缺失/WMS 数据未同步`。

## 4. 报错文案 → 根因 → 处置 对照表（编排/执行失败原因穷举）

| 报错文案（日志原文） | 根因 | 处置 |
|---|---|---|
| `自动分配出库缓存区失败：无 FREE 位置可用` | 出库缓存区满 | 正常触发腾位兜底；长期出现=缓存区规划不足 |
| `源位/目标位预锁失败: x 期望=.. 实际=.. lockedBy=..` | 货位实际状态与任务预期不符或被锁 | 第 3 节溯源流程 |
| `源位/目标位已被其他任务锁定: x lockedBy=y` | 僵尸任务占位 | 转去诊断任务 y |
| `源位状态不可搬运 / 源位状态不匹配: 期望=.. 实际=..` | WMS 认知与 WCS 货位不一致 | 多为托盘绑定丢失：补绑定或重下发 |
| `目标位状态不满足: x 期望=空闲无空架 实际=..` | 目标位已被占 | 查上一任务回调是否漏写 after 状态 |
| `源位区域 x 不在允许列表` / `区域校验失败` | 场景流向规则与货位 zone_type 不匹配 | 查场景配置 task_flow_rules、货位区域是否被改 |
| `xx策略链为空，无可用策略` | 策略链没配/插件 jar 没传 | 查 t_scene_config.*_strategy_chain |
| `[XxxStrategy] 资源不满足（无可用的接驳位/缓存区位置）` | 接驳位全被占 | 查巷道接驳位启停与占用 |
| `出库空架缓存区货架只能回库到直运巷道...` | 空架回流规则限制 | 检查目标巷道是否直运巷道 |
| `WMS 指定目标位置不存在/区域不符/状态不符合` | WMS 指定的目标位本身有问题 | 分别=位号错/zone 不对/状态或被锁(看 lockedBy) |
| `区间校验失败: from→to 与任务类型不匹配` | from/to 颠倒 | 检查下发参数 |
| `位置不存在: from=.., to=..` | 货位号不在系统 | 对比建库数据/WMS 主数据 |
| `Phase 2 CAS锁定失败` 后任务 FAILED | 执行期锁竞争 | 回滚已自动发生，看回滚后位状态是否正确复原 |

## 5. 数据库/接口补充手段（日志不够时才用，需用户认可）

仅当日志时间线仍有缺口（如日志滚走、需要实时状态）时使用，连接信息从目标项目 `wcs-app/src/main/resources/application.yml` 现场读取（dev 默认 `localhost:3306/wcs-platform`，后端 `localhost:12000`）：

```bash
# 编排策略追踪（内存环形缓冲 500 条，重启即丢——重要，排查前别重启服务）
curl -s "http://localhost:12000/api/orchestration/trace/list?taskNo=X"
# 蓄单池快照（含每个订单内存中的 failReason）
curl -s "http://localhost:12000/api/ops/order-pool"
```

```sql
-- 任务三层现状（t_task_plan / t_task_step / t_pooled_order，字段见 scripts/sql/wcs-platform.sql）
SELECT * FROM t_task_step WHERE task_no='X' ORDER BY step_no;   -- fail_reason/agv_status/request_data
SELECT * FROM t_location WHERE location_code IN ('from','to');  -- state/locked_by_task/pre_lock_state/pallet_code
SELECT * FROM t_wms_callback_retry WHERE task_no='X';           -- 回调重试状态
```

红旗判读（与日志互证）：`state=LOCKED AND locked_by_task IS NULL`=无主锁；`pallet_code IS NULL` 但 WMS 称有货=绑定丢失；step 卡 EXECUTING 且 agv_status=3=RCS 未回调（batchNumber 与 stepId 不一致会永久卡死）。

## 6. 安全与注意

- **诊断全程只读**；force-unlock、手动改状态、重下发必须先确认现场实物状态并经用户同意
- 编排追踪和池内 failReason 是内存值，**先取证再重启**
- 日志按天滚动，跨天任务务必把 .gz 归档一起搜
- 下游项目日志格式相同，但库表结构可能落后，SQL 前先 `SHOW COLUMNS` 确认字段存在
