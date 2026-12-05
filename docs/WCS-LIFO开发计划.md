# WCS LIFO 开发计划

> 目标：WCS 只负责“接收最终动作 → 自动拆解 LIFO 倒库链 → 执行 → 异常补偿 → 回调 WMS”，不做 WMS 业务。

## 0. 背景约定

WMS 只发最终目标动作：

```text
出库：from → 发货位
移库：from → 目标栈 / 目标位
入库：来源位 → 目标栈
```

WCS 自动处理：

```text
识别 LIFO 栈
判断遮挡
生成倒库链
锁点位
调度 AGV
RCS 回调推进
失败 / 取消补偿
回调 WMS
```

## 1. P0：库位模型改造

P0 已完成。

### 1.1 数据库字段

`t_location` 新增：

```sql
lane_code   varchar(32)  -- 物理通道 / 列
stack_code  varchar(32)  -- LIFO 栈编码
depth_index int          -- 栈内深度：1=最里，数字越大越外
```

索引：

```sql
UNIQUE (stack_code, depth_index)
INDEX (lane_code, stack_code)
INDEX (stack_code, state)
```

迁移脚本：

```text
scripts/sql/20251205-lifo-location-fields.sql
```

### 1.2 任务链字段

`t_task_plan` 新增：

```sql
chain_no
```

`t_task_step` 新增：

```sql
chain_no
seq_no
step_role
```

`step_role` 取值：

```text
REHANDLE_OUT
TARGET_MOVE
REHANDLE_BACK
INBOUND
MOVE
```

### 1.3 实体与模型

已新增字段：

```java
Position
- laneCode
- stackCode
- depthIndex

TaskStep
- chainNo
- seqNo
- stepRole
```

## 2. P1：LIFO 倒库链规划器

P1 是当前下一步，目标是先做出库解阻链，再补移库和入库。

### 2.1 新增核心类

```text
wcs-components/wcs-orchestration/src/main/java/com/warehouse/wcs/service/orchestration/LifoChainPlanner.java
```

核心方法：

```java
planOutbound(...)
planMove(...)
planInbound(...)
findBlockers(...)
pickTransferPoint(...)
pickRehandleTarget(...)
```

### 2.2 出库链规则

输入：

```text
from = 目标库位
to   = 发货位
```

逻辑：

1. 找 `from` 的 `stack_code / depth_index`
2. 同栈内 `depth_index > 目标 depth_index` 且状态非 `FREE` 的库位都是遮挡
3. 按 `depth_index DESC` 依次倒到接驳位
4. 目标库位搬 `to`
5. 接驳位支架回迁到最外空位

### 2.3 移库链规则

输入：

```text
from = 源库位
toLane / toStackCode / to = 目标
```

逻辑：

1. 源端按出库规则解阻
2. 目标端如果是 LIFO 栈，放到 `max depth + 1`
3. 接驳位支架回迁

### 2.4 入库链规则

输入：

```text
from = 来源位
toLane / toStackCode = 目标栈
```

逻辑：

1. 找目标栈最外 `FREE` 库位
2. 生成普通搬运
3. 不允许插入已有支架内侧

### 2.5 接驳位策略

默认规则：

```text
每取一个目标后，立即回迁一个接驳位支架
不生成超过接驳位数量的占位链
```

### 2.6 P1 优先顺序

第一版建议只做：

```java
planOutbound(...)
```

先稳定后再补：

```java
planMove(...)
planInbound(...)
```

### 2.7 P1 单元测试

新增：

```text
LifoChainPlannerTest
```

至少覆盖：

```text
无遮挡出库
外侧 2 个支架出库
接驳位不足
目标在最外
目标在最里
移库跨栈
入库选最外空位
同 depth 唯一性校验
```

## 3. P2：任务创建和编排接入

### 3.1 新增 WMS 接口

```text
POST /api/wms/tasks/lifo/outbound
POST /api/wms/tasks/lifo/move
POST /api/wms/tasks/lifo/inbound
```

WMS 不传倒库步骤，只传最终动作。

### 3.2 新增任务方向 / 任务类型

```text
LIFO_OUTBOUND
LIFO_MOVE
LIFO_INBOUND
```

这是任务方向 / 入口，不是新增 `StepKind`。

### 3.3 接入建单流程

流程：

```text
WMS 请求
→ 识别 LIFO 任务
→ LifoChainPlanner 生成步骤
→ TaskPlanStore 保存
→ 投递 AGV 执行
```

### 3.4 不新增图策略

不改：

```text
PlanGraphCompiler.java
TaskFlowDesigner.vue
nodeCatalog.ts
```

倒库链是动态步骤，不走固定图策略。

## 4. P3：执行闭环和异常补偿

### 4.1 StepExecutor 适配

确认：

```text
REHANDLE_OUT 完成后点位状态变化正确
TARGET_MOVE 完成后推进链
REHANDLE_BACK 完成后释放接驳位
多步骤串行推进正常
stepRole 写入步骤详情
```

### 4.2 失败和取消补偿

重点处理：

```text
接驳位上有支架时失败
链中途取消
目标已搬走但回迁失败
AGV 取货后失败
```

规则：

```text
接驳位不能遗留无主支架
剩余步骤要取消
补偿步骤不能进入正常推进链
```

### 4.3 WMS 回调

最终回调：

```text
taskNo / chainNo / DONE / FAILED
```

可选进度回调：

```text
stepRole / from / to / status
```

如果 WMS 要同步库位账，就需要进度回调。

## 5. P4：前端改造

### 5.1 库位管理

展示和筛选：

```text
lane_code
stack_code
depth_index
```

表格列：

```text
通道
LIFO 栈
深度
```

### 5.2 任务监控

步骤展示：

```text
chainNo
seqNo
stepRole
```

展示效果：

```text
CH-001
  1 REHANDLE_OUT  L1-D05 → TP-1
  2 REHANDLE_OUT  L1-D04 → TP-2
  3 TARGET_MOVE   L1-D03 → SHIP-1
  4 REHANDLE_BACK TP-1 → L1-D06
  5 REHANDLE_BACK TP-2 → L1-D07
```

### 5.3 接驳位看板

第一版可以先不做单独页面。

如果任务监控能看清接驳位占用，就够用。

## 6. P5：测试和联调

### 6.1 单元测试

新增：

```text
LifoChainPlannerTest
```

### 6.2 集成联调

必须验证：

```text
WMS 发起出库
WCS 生成倒库链
AGV 逐条执行
RCS 回调推进
接驳位释放
WMS 收到最终回调
库位状态最终一致
```

### 6.3 异常场景

必须验证：

```text
AGV 失败
中途取消
接驳位占用冲突
目标库位被锁
回迁目标被锁
任务重启恢复
```

## 7. 暂不做清单

WCS 这期不做：

```text
支架台账
容器码生成
装货页面
卸货页面
库存视图
物料分配策略
出库数量核销
区域物料属性
订单 / 批次账
```

这些全部留在 WMS。

## 8. 建议起手顺序

```text
P0 库位字段
→ P1 LifoChainPlanner
→ P2 出库接口
→ P3 执行补偿
→ P4 监控展示
```

最小可跑版本先只做：

```text
LIFO 出库解阻链
```

跑通后再补：

```text
移库
入库
接驳位不足
失败补偿
```

## 9. 当前现场布局约定

当前已按现场库位数重建：

```text
一层：60 条
二层：425 条
合计：485 条
```

布局：

```text
一层：
3 组 × 4 栈 × 5 深 = 60

二层上块：
9 组 × 4 栈 + 1 栈 = 37 栈 × 5 深 = 185

二层下块：
12 组 × 4 栈 = 48 栈 × 5 深 = 240
```

网格间隔列：

```text
第 5 / 10 / 15 / 20 / 25 / 30 / 35 / 40 / 45 / 50 / 55 列为空
```

二层上块从第 `11` 列开始，前 `10` 列为空。

## 10. 当前代码状态

已完成：

- `Position` 支持 `laneCode / stackCode / depthIndex`
- `TaskStep` 支持 `chainNo / seqNo / stepRole`
- LIFO 批量生成支持“列间隔”
- 网格视图支持 LIFO 分块布局
- 存储区 `HAS_RACK_GOODS` 图标改为“空架 + 货物”
- 前后端编译通过
