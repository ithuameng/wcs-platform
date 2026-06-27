# 🏭 AGV 仓储 WCS 调度系统

> **版本**: v3.4 | **技术栈**: Spring Boot 2.7 + JavaFX 17 + MyBatis-Plus + MySQL 8.0

---

## 一、系统定位

本系统是仓储 WCS（Warehouse Control System）调度层，对接上游 **WMS** 和下游 **RCS**，负责：

- 接收 WMS 下发的入库/出库/移库任务
- 将任务拆解为 AGV 可执行的步骤序列（编排）
- 管理潜伏/搬运两型 AGV 车队的任务分发与并发调度
- 通过 HTTP 协议向 RCS 下发移动指令并接收回调
- 维护库位状态生命周期（FREE → HAS_RACK → HAS_RACK_GOODS）
- 支持 **6 种预设场景**一键切换，覆盖标准/纯潜伏/纯入库/纯出库/全域直运/无空架直运
- 低代码自定义策略编排 + 场景差异对比 + 任务全链路追踪甘特图
- 🆕 **v3.4** 内嵌 AI 运维助手（22 个 Function Calling 工具 + Markdown 富文本渲染）
- 提供 JavaFX 桌面监控面板 + Web 场景配置页面

```
┌──────────┐        ┌──────────────────────────┐        ┌──────────┐
│   WMS    │──REST──▶│     AGV WCS v3.4         │──HTTP──▶│   RCS    │
│ 仓库管理 │◀─回调──│ 编排 + 调度 + 执行 + 监控  │◀─回调──│ 机器人控制│
└──────────┘        └──────────────────────────┘        └──────────┘
```

---

## 二、整体架构分层

```
┌─────────────────────────────────────────────────────────────────┐
│                      🖥️ 表现层                                    │
│  JavaFX GUI (11 个面板)  │  Web 场景配置页 (4 个 HTML)            │
├─────────────────────────────────────────────────────────────────┤
│                      🌐 Web 层 (Spring MVC)                      │
│  WmsController  │  RcsController  │  SceneConfigController      │
├─────────────────────────────────────────────────────────────────┤
│                      📋 AOP 切面层                               │
│  ApiLogAspect → 接口请求/响应日志自动记录到 DB（WMS + RCS）         │
├─────────────────────────────────────────────────────────────────┤
│                      ⚙️ 服务层                                   │
│  ┌──────────────┬───────────────────┬──────────────────────────┐│
│  │ WmsTaskService│ TaskPlanStore     │ PositionService          ││
│  │ 任务路由 & 校验│ 计划存储 & 持久化  │ 库位 CRUD & CAS 锁定      ││
│  ├──────────────┼───────────────────┼──────────────────────────┤│
│  │ StepExecutor  │ OrderPoolService  │ AccumulationTimer        ││
│  │ 五阶段执行器  │ 蓄单池管理         │ 蓄单倒计时                ││
│  ├──────────────┼───────────────────┼──────────────────────────┤│
│  │ ActiveChannelMgr│ AutoReplenishScheduler│ WmsCallbackService ││
│  │ 活跃通道选择    │ 自动补空架定时器      │ WMS 回调+重试        ││
│  ├──────────────┼───────────────────┼──────────────────────────┤│
│  │ SceneConfigService│ SceneRouter  │ TaskHistoryService       ││
│  │ 多场景管理       │ 场景路由判断   │ 历史查询                  ││
│  ├──────────────┼───────────────────┼──────────────────────────┤│
│  │ 🆕 AiService  │ CustomStrategySvc│ ApiLogService            ││
│  │ AI 运维助手    │ 自定义策略管理    │ 接口日志查询（WMS+RCS）    ││
│  └──────────────┴───────────────────┴──────────────────────────┘│
├─────────────────────────────────────────────────────────────────┤
│                   🧩 编排层（策略模式）                            │
│  TaskOrchestrator + StrategyChainFactory + 10种内置策略           │
│  + DynamicCustomStrategy（低代码自定义，覆盖所有内置策略）         │
│  SceneRouter → 场景感知路由  │  OrderPoolOrchestrator → 蓄单编排  │
├─────────────────────────────────────────────────────────────────┤
│                   📬 队列层                                      │
│  AgvTaskQueue → 潜伏AGV共享队列 + 搬运AGV共享队列 + 多AGV槽位管理  │
├─────────────────────────────────────────────────────────────────┤
│                   💾 数据层                                      │
│  MySQL 8.0 + MyBatis-Plus → 9 张业务表 + 9 个 Mapper             │
└─────────────────────────────────────────────────────────────────┘
```

---

## 三、6 种内置场景

| # | 场景 | 代号 | 入库策略 | 出库策略 | AGV | 特点 |
|---|------|------|----------|----------|-----|------|
| 1 | **标准仓库** | `STANDARD` | 潜伏+搬运（2步） | 搬运+潜伏（2步） | 潜伏+搬运 | 经接驳位，支持腾位入库/补空架出库 |
| 2 | **纯潜伏** | `LATENT_ONLY` | 潜伏直达（1步） | 潜伏直达（1步） | 仅潜伏 | 无搬运AGV参与 |
| 3 | **纯入库** | `INBOUND_ONLY` | 潜伏+搬运（2步） | — | 潜伏+搬运 | 仅入库，自动补空架 |
| 4 | **纯出库** | `OUTBOUND_ONLY` | — | 搬运+潜伏（2步） | 潜伏+搬运 | 仅出库，自动补空架 |
| 5 | **全域直运** | `GLOBAL_DIRECT` | 搬运直达（1步） | 搬运直达（1步） | 仅搬运 | 跳过接驳位，留空架 |
| 6 | **无空架直运** | `DIRECT_CARRY_NO_RACK` | 搬运直达（1步） | 搬运直达（1步） | 仅搬运 | 跳过接驳位，源位不留空架 |

### 场景切换

- **Web 页面**：访问 `http://localhost:12000/scene-config.html` 可视化管理
- **桌面 AI 面板**：自然语言"切换到 GLOBAL_DIRECT 场景"
- **REST API**：`POST /api/scene/activate/{id}` 或 `POST /api/scene/activateByCode`
- **安全限制**：存在未完成任务或蓄单池非空时拒绝切换

---

## 四、🆕 v3.4 AI 运维助手

### 4.1 总体设计

```
用户输入 ──▶ AiChatPanel (JavaFX) ──▶ AiService ──▶ LLM (OpenAI/Azure/Ollama)
   ▲                                          │
   │                          LLM 返回 tool_call 指令
   │                                          │
   └──────── 渲染 Markdown 富文本 ◀──── executeTool() 执行 22 个工具
```

内嵌在桌面监控面板中的 AI 对话框，通过 **Function Calling** 机制让 LLM 自主决定调用哪个工具、传什么参数，具备真正的"动手能力"而非单纯问答。

### 4.2 22 个 AI 工具一览

#### 🔍 状态查询（7个）— 观
| 工具 | 功能 | 典型问法 |
|------|------|----------|
| `query_tasks` | 所有 AGV 任务状态实时查询 | "当前有哪些任务在执行？" |
| `query_agv_fleet` | 整个 AGV 车队忙闲/排队数 | "AGV 车队现在什么状态？" |
| `query_locations` | 各库区库位状态分布 | "查询入库缓存区的库位情况" |
| `query_order_pool` | 蓄单池概况 | "蓄单池现在有多少订单？" |
| `query_recent_logs` | 最近 WMS API 调用日志 | "最近 10 条 WMS 调用日志" |
| `task_history` | 按条件查询历史任务 | "过去 1 小时入库任务耗时分布" |
| `task_lifecycle` | **单任务全生命周期追踪** | "查一下 TASK-20240622-001 卡在哪步" |

#### 🩺 诊断分析（7个）— 诊
| 工具 | 功能 | 典型问法 |
|------|------|----------|
| `diagnose_failures` | 诊断最近失败任务原因 | "最近有没有失败的任务？" |
| `system_health` | **一键全局体检**，红绿灯报告 | "帮我做一次系统健康体检" |
| `stuck_tasks` | 检测卡住/僵死任务 | "有没有卡住超过 2 分钟的任务？" |
| `agv_workload` | AGV 负载均衡分析 | "哪台 AGV 最忙？" |
| `api_health` | 接口健康统计（WMS+RCS） | "接口最近调用正常吗？" |
| `replenish_status` | 自动补空架调度诊断 | "补空架现在什么状态？" |
| `accumulation_timer` | 蓄单倒计时详情 | "蓄单池还有多久编排？" |

#### 📊 深入分析（4个）— 析
| 工具 | 功能 | 典型问法 |
|------|------|----------|
| `throughput_stats` | 吞吐量统计（按类型×状态） | "当前系统吞吐量统计" |
| `pool_details` | 蓄单池微观分析 | "蓄单池哪个巷道积压最严重？" |
| `channel_status` | 活跃/静默通道全貌 | "活跃通道分布情况怎样？" |
| `compare_scenes` | 两场景 23 维度并排对比 | "对比 STANDARD 和 GLOBAL_DIRECT" |

#### ⚙️ 配置管理（4个）— 调
| 工具 | 功能 | 典型问法 |
|------|------|----------|
| `list_custom_strategies` | 列出所有注册策略 | "查看有哪些自定义策略" |
| `create_custom_strategy` | 自然语言创建新策略 | "帮我创建一个纯潜伏入库的策略" |
| `query_scenes` | 查看/切换场景 | "切换到 GLOBAL_DIRECT 场景" |
| `create_scene` | 配置并创建新场景 | "创建一个 3 潜伏 + 2 搬运的场景" |

### 4.3 界面特性

- **欢迎卡片**：按四大类别展示可点击的示例问题，用户无需记忆命令
- **Markdown 富文本渲染**：AI 回复支持表格、标题层级、代码块、列表、引用块、粗体、分割线、图片
- **消息气泡**：头像 + 角色标签 + 时间戳 + 淡入动画
- **复制按钮**：每条 AI 回复可一键复制

### 4.4 配置

```yaml
# application.yml
agv.ai:
  enabled: true
  base-url: https://api.openai.com/v1   # 或 Azure/Ollama 等兼容 API
  api-key: sk-xxxxxxxx
  model: gpt-3.5-turbo                  # 也支持 gpt-4 / qwen-turbo
  timeout: 30
  max-history-rounds: 10
```

---

## 五、核心功能亮点

### 5.1 🚗 多 AGV 车队并发调度

每种类型 AGV 共享一个队列，通过 `AtomicBoolean` CAS 实现无锁抢占。

```yaml
# application.yml — 加车只需增加列表项
wcs.agv.fleet:
  latent:
    - id: "LATENT-01"
    - id: "LATENT-02"      # 加一台
  carry:
    - id: "CARRY-01"
```

| 组件 | 说明 |
|---|---|
| **AgvSlot** | 每台 AGV 一个槽位，含独立工作线程 + `AtomicBoolean` 忙闲标记 |
| **共享队列** | 每种类型共享一个 `ConcurrentLinkedDeque` |
| **调度策略** | 提交时先 CAS 抢占空闲 AGV，全忙则入队等待 |
| **robotId 注入** | 执行时动态注入 AGV 编号到 RCS 指令 JSON |
| **Double-Check** | AGV 完成回调时防 Lost Wake-Up |
| **巷道优先** | 空闲时优先选同巷道任务，减少跨区移动 |

```
submit(LATENT, step)
  ├─ 遍历 LATENT-01, LATENT-02...
  ├─ 找到空闲 → CAS busyFlag → assignedAgvId = "LATENT-02" → 立即执行
  └─ 全忙 → 入共享队列 → 等待任意 AGV 完成回调时自动出队
```

### 5.2 📦 蓄单池 + 批量编排

任务逐单即时编排效率低，蓄单池将同巷道订单聚合后批量处理：

```
WMS 持续下发 ──▶ 蓄单池 ──⏱️ 倒计时 ──▶ 批量编排
                    ▲ 新单重置倒计时
                    │
                ┌──────────┐  ┌──────────┐
                │ 巷道A: 3单│  │ 巷道B: 5单│  ...
                └──────────┘  └──────────┘
                      │             │
                 max-active-channels 选最优巷道
                      │
                      ▼
                 逐单编排 → 提交 AGV 队列
```

| 机制 | 说明 |
|---|---|
| **倒计时重置** | 每次新单入池自动重置，避免过早编排 |
| **活跃通道选择** | 按各巷道订单数降序排列，取前 N 个 |
| **try-confirm-rollback** | 两阶段编排，失败自动回滚 |
| **容错编排** | 单条失败不影响同通道其他订单 |
| **手动触发** | GUI 提供"立即编排"按钮 |

### 5.3 🧩 策略模式编排引擎

**10 种内置策略 + 动态自定义策略**，通过 `StrategyChainFactory` 自动注册，场景配置按优先级链依次尝试：

```
OrchestrationStrategy (接口)
  ├── NormalInboundStrategy          入库: 潜伏→接驳位 + 搬运→存储区 (2步)
  ├── InboundWithClearStrategy       腾位入库: 腾接驳位 + 潜伏入库 + 搬运入库 (3步)
  ├── NormalOutboundStrategy         出库: 搬运→接驳位 + 潜伏→出库缓存区 (2步)
  ├── OutboundWithReplenishStrategy  补空架出库: 补空架 + 出库 + 回收 (3步)
  ├── DirectCarryStrategy            直运: 搬运AGV直达，留空架 (1步)
  ├── DirectCarryNoRackStrategy      直运无空架: 搬运AGV直达，不留空架 (1步)
  ├── CrossAreaReplenishStrategy     跨区补空架: 潜伏直达 (1步)
  ├── NormalMoveStrategy             移库: 搬运AGV A→B (1步)
  ├── LatentOnlyInboundStrategy      纯潜伏入库: 潜伏直达 (1步)
  ├── LatentOnlyOutboundStrategy     纯潜伏出库: 潜伏直达 (1步)
  └── DynamicCustomStrategy          低代码自定义策略，可100%覆盖以上所有内置策略
```

**策略选择规则**：SceneRouter 根据当前激活场景的策略链按优先级依次尝试，首个成功即返回。自定义策略与内置 Java 策略平级使用，支持 Web 页面可视化编排。

### 5.4 ⚡ 五阶段步骤执行器

每个 `TaskStep` 经过严格 5 阶段执行：

```
Phase 1  前置强校验
  ├─ 位置存在性校验
  ├─ 源位/目标位期望状态校验（含可重入：本任务预锁放行）
  ├─ 锁定竞争校验
  └─ zone-aware 合法性校验

Phase 2  CAS 原子锁定
  ├─ 缓存区/接驳位：positionService.lockPosition(expectState, token)
  ├─ 存储区：不锁定，由 WMS 管理
  └─ 目标位锁定失败 → 回滚已锁定的源位

Phase 3  下发 AGV 指令
  ├─ 构建 RCS 请求 JSON
  ├─ injectRobotId() 注入指派 AGV 编号
  ├─ HTTP POST → RCS
  └─ 注册 pendingSteps 等待回调

Phase 4  等待 RCS 回调
  ├─ 中间状态回调 → 更新 agvStatus + 暂存 palletCode
  └─ 最终完成回调 → Phase 5

Phase 5  回调处理
  ├─ 更新库位状态
  ├─ 自动提交下一步到队列
  ├─ 失败 → 持久化 failReason + WMS 回调通知
  └─ 最后一步完成 → 标记 TaskPlan DONE
```

| 容错场景 | 处理方式 |
|---|---|
| 崩溃恢复 | 启动时检测 EXECUTING 步骤，跳过 Phase 1/2，直接恢复等待回调 |
| 可重入 | Phase 1 识别本任务预锁，允许 LOCKED 状态放行 |
| 部分失败回滚 | 目标位锁定失败自动释放已锁源位 |
| 托盘码持久化 | RCS 回调时暂存 palletCode 到内存+DB |

### 5.5 🔁 自动补空架

定时检测入库缓存区空架数量，低于阈值自动生成补空架任务：

```
@Scheduled 定时检测
  入库缓存区 HAS_RACK 数量 < replenishThreshold
  → CrossAreaReplenishStrategy
  → 搬运AGV 取空架 → 接驳位 → 潜伏AGV 搬至入库缓存区
```

### 5.6 📡 RCS 协议集成

```
WCS ──POST──▶ RCS /external/order/add     (创建搬运任务)
           ▶ RCS /external/order/cancel   (取消任务)

RCS ──POST──▶ WCS /rcsTaskResultBack       (状态回调)
           参数: batchNumber(匹配stepId), status(0-6), pickupCompleted
```

**robotId 注入**：编排时不指定 AGV，执行时由 `AgvTaskQueue.submit()` 选定空闲 AGV 后注入。

### 5.7 🖥️ JavaFX 桌面监控面板

**11 个功能面板**，深色主题：

| 面板 | 功能 |
|---|---|
| **AiChatPanel** 🆕 | AI 运维助手对话框，自然语言查询/诊断/分析/配置 |
| **ControlPanel** | RCS 连接控制、补空架开关、蓄单池开关、场景切换 |
| **TaskMonitorPanel** | 实时任务步骤状态、AGV 车队状态指示、步骤详情弹窗 |
| **OrderPoolPanel** | 蓄单池列表、手动编排、订单取消、统计汇总 |
| **PositionManagePanel** | 库位状态可视化（表格+网格双视图）、按区域筛选 |
| **TaskHistoryPanel** | 历史任务查询、多条件筛选、步骤时间线详情 |
| **WmsTaskPanel** | WMS 任务模拟下发（入库/出库/移库） |
| **ApiLogPanel** | 接口调用日志查询（WMS + RCS） |

### 5.8 🌐 Web 页面

| 页面 | 路径 | 功能 |
|------|------|------|
| 场景配置 | `/scene-config.html` | 6 种内置场景卡片式展示、CRUD、激活、可视化策略链 |
| 自定义策略 | `/custom-strategy.html` | 低代码策略编排、8 个预设模板、Step 原子组合 |
| 场景对比 | `/scene-compare.html` | 任意两场景 23 维度并排对比，差异高亮 |
| 链路追踪 | `/task-trace.html` | 任务全链路甘特图，各步骤耗时可视化 |

### 5.9 🔗 WMS 回调通知 + 重试

```
回调时机: EXECUTING / DONE / FAILED / CANCELLED
失败重试: max-retries=3, 退避间隔 30s/60s/120s
超过上限 → 标记 ABANDONED，后续定时扫描重发
```

### 5.10 📋 全链路持久化

| 时机 | 内容 |
|---|---|
| 编排完成 | TaskPlan + 全部 TaskStep 批量写入 DB |
| 步骤开始执行 | 状态 → EXECUTING |
| RCS 中间回调 | agvStatus、palletCode |
| 步骤完成/失败 | 最终状态 + failReason |
| 任务取消 | 所有未完成步骤 → CANCELLED |

启动时从 DB 恢复未完成任务，EXECUTING 步骤恢复等待 RCS 回调。

---

## 六、核心数据模型

### 库位状态机

```
FREE ──bindRack()──▶ HAS_RACK ──bindGoods()──▶ HAS_RACK_GOODS
  ▲                      ▲                          │
  │                      │                          │
  └──unbindRack()────────┘              unlockPosition() / 搬运完成
```

### 任务步骤状态机

```
PENDING → EXECUTING → DONE
               ↘ FAILED
```

### 蓄单订单状态机

```
POOLING → ORCHESTRATING → ORCHESTRATED
                    ↘ FAILED (回滚到 POOLING)
   ↘ CANCELLED
```

---

## 七、数据库设计

| 表名 | 用途 | 核心字段 |
|---|---|---|
| `t_location` | 库位表 | code, state, zone_type, rack_code, locked, locked_by_task |
| `t_task_plan` | 任务计划表 | task_no, task_type, status, total_steps, from_code, to_code |
| `t_task_step` | 任务步骤表 | step_id, task_no, step_no, step_type, from_position, to_position, agv_command_id, status, assigned_agv_id |
| `t_pooled_order` | 蓄单池订单 | task_no, aisle_code, priority, status |
| `t_active_channel` | 活跃通道 | aisle_code, round_no |
| `t_api_log` | 接口调用日志（WMS+RCS） | api_path, request_body, response_body, duration_ms |
| `t_wms_callback_retry` | WMS回调重试 | task_no, status, retry_count |
| `t_scene_config` | 场景配置 | scene_code, scene_name, inbound_strategy_chain, outbound_strategy_chain, dock_strategy, scheduling 参数 |
| `t_custom_strategy` | 自定义策略 | strategy_name, task_type, step_definitions (JSON) |
| `t_task_trace` | 任务全链路追踪 | task_no, step_id, node_type, duration_ms, total_ms |
| `sequence` | 序列号生成 | seq_name, current_value |

---

## 八、项目结构

```
agv-simulator/
├── sql/
│   └── agv-simulator.sql              # 核心业务表 DDL + 初始数据
├── docs/
│   └── WMS接口文档.html               # WMS 接口规范
├── pom.xml
├── src/main/java/com/warehouse/simulator/
│   ├── AgvSimulatorApplication.java   # Spring Boot 入口
│   ├── aspect/ApiLogAspect.java       # 接口日志 AOP 切面（WMS+RCS）
│   ├── config/                        # 配置类
│   │   ├── AgvFleetConfig.java        # AGV 车队配置
│   │   ├── AiConfig.java              # 🆕 AI 助手配置
│   │   ├── RcsApiConfig.java          # RCS 连接配置
│   │   ├── WmsCallbackConfig.java     # WMS 回调配置
│   │   ├── SpringContextHolder.java   # Spring 上下文持有者
│   │   └── MyMetaObjectHandler.java   # MyBatis-Plus 自动填充
│   ├── constant/CommonConst.java      # 常量定义
│   ├── controller/                    # REST 控制器
│   │   ├── WmsController.java         # WMS 任务接收
│   │   ├── RcsController.java         # RCS 回调接收
│   │   ├── SceneConfigController.java # 场景配置 API
│   │   └── GlobalExceptionHandler.java# 全局异常处理
│   ├── dto/                           # 数据传输对象
│   ├── entity/                        # 数据库实体 (8 个)
│   ├── exception/ServiceException.java# 业务异常
│   ├── mapper/                        # MyBatis Mapper (9 个)
│   ├── model/                         # 领域模型
│   │   ├── SceneConfig.java           # 场景配置模型 + 6 个工厂方法
│   │   ├── Position.java / PositionState.java
│   │   ├── TaskPlan.java / TaskStep.java / StepStatus.java / StepType.java
│   │   ├── PooledOrder.java / ZoneType.java
│   │   └── ...
│   ├── queue/AgvTaskQueue.java        # 多 AGV 任务队列
│   ├── scheduler/WmsCallbackRetryScheduler.java  # WMS 回调重试调度
│   ├── service/
│   │   ├── AiService.java             # 🆕 AI 助手核心 (22 个 Function Calling 工具)
│   │   ├── WmsTaskService.java        # WMS 任务处理
│   │   ├── StepExecutor.java          # 五阶段步骤执行器
│   │   ├── PositionService.java       # 库位管理
│   │   ├── TaskPlanStore.java         # 任务计划存储
│   │   ├── OrderPoolService.java      # 蓄单池管理
│   │   ├── AccumulationTimer.java     # 蓄单倒计时
│   │   ├── ActiveChannelManager.java  # 活跃通道管理
│   │   ├── AutoReplenishScheduler.java# 自动补空架调度
│   │   ├── SceneConfigService.java    # 多场景管理
│   │   ├── WmsCallbackService.java    # WMS 回调+重试
│   │   ├── TaskHistoryService.java    # 历史任务查询
│   │   ├── ApiLogService.java         # 接口日志查询（WMS+RCS）
│   │   ├── CustomStrategyService.java # 自定义策略管理
│   │   ├── ZoneTypeConfigService.java # 区域类型配置
│   │   └── orchestration/             # 编排引擎 (19 个类)
│   │       ├── OrchestrationStrategy.java    # 策略接口
│   │       ├── OrchestrationContext.java     # 编排上下文
│   │       ├── TaskOrchestrator.java         # 任务编排器
│   │       ├── StrategyChainFactory.java     # 策略链工厂
│   │       ├── SceneRouter.java              # 场景路由
│   │       ├── StepBuilder.java              # 步骤构建器
│   │       ├── OrderPoolOrchestrator.java    # 蓄单编排器
│   │       └── *Strategy.java               # 10 个内置策略 + DynamicCustomStrategy
│   ├── ui/                            # JavaFX GUI (14 个文件 + CSS)
│   │   ├── AiChatPanel.java           # 🆕 AI 助手对话框
│   │   ├── GuiMain.java               # 主窗口
│   │   ├── ControlPanel.java          # 控制面板
│   │   ├── TaskMonitorPanel.java      # 任务监控
│   │   ├── OrderPoolPanel.java        # 蓄单池面板
│   │   ├── PositionManagePanel.java   # 库位管理
│   │   ├── TaskHistoryPanel.java      # 历史查询
│   │   ├── WmsTaskPanel.java          # WMS 任务模拟
│   │   ├── ApiLogPanel.java           # API 日志（WMS+RCS）
│   │   ├── style.css                  # 深色主题样式
│   │   └── ...
│   └── utils/HttpClientUtils.java     # HTTP 工具
└── src/main/resources/
    ├── application.yml                # 全量配置
    └── static/
        ├── index.html                  # 首页入口
        ├── scene-config.html           # Web 场景配置页
        ├── custom-strategy.html        # 自定义策略低代码编排
        ├── scene-compare.html          # 场景差异可视化对比
        └── task-trace.html             # 任务全链路追踪甘特图
```

---

## 九、启动方式

```bash
# 前置条件：MySQL 已启动，执行 sql/agv-simulator.sql 建库建表
# 修改 application.yml 中的数据库连接信息

# GUI 模式（默认，启动 JavaFX 监控面板 + AI 助手）
mvn spring-boot:run

# 纯后端模式（不启动窗口，适用于服务器部署）
java -jar agv-simulator.jar --nogui
```

启动后访问：

| 地址 | 功能 |
|------|------|
| `http://localhost:12000/` | Web 首页入口 |
| `http://localhost:12000/scene-config.html` | 场景配置（主入口） |
| `http://localhost:12000/custom-strategy.html` | 自定义策略编排 |
| `http://localhost:12000/scene-compare.html` | 场景对比 |
| `http://localhost:12000/task-trace.html` | 任务链路追踪 |
| `http://localhost:12000/actuator/health` | 健康检查 |

---

## 十、配置要点

```yaml
# 服务端口
server.port: 12000

# 多 AGV 车队（核心）
wcs.agv.fleet.latent:
  - id: "LATENT-01"
  - id: "LATENT-02"       # 加车只需增加列表项
wcs.agv.fleet.carry:
  - id: "CARRY-01"

# 多场景模式
wcs.scene.enabled: true
wcs.scene.default-scene: STANDARD

# 🆕 AI 助手
agv.ai:
  enabled: true
  base-url: https://api.openai.com/v1   # 支持 OpenAI / Azure / Ollama
  api-key: sk-xxxxxxxx                  # 必填
  model: gpt-3.5-turbo                  # 也支持 gpt-4 / qwen-turbo
  timeout: 30
  max-history-rounds: 10

# RCS 连接
rcs.enabled: false        # 开发调试时关闭
rcs.ip: 192.168.1.112
rcs.port: 18888

# WMS 回调
wms.callback.enabled: false
wms.callback.retry-enabled: true
wms.callback.max-retries: 3

# 数据库
spring.datasource.url: jdbc:mysql://localhost:3306/agv-simulator?...
spring.datasource.username: root
spring.datasource.password: your_password
```

---

## 十一、关键技术决策

| 决策 | 理由 |
|---|---|
| **Java 8** | 目标运行环境兼容性 |
| **Spring Boot 2.7.18** | 长期支持版本，生态成熟 |
| **JavaFX 17** | 现代桌面 UI、CSS 样式支持 |
| **MyBatis-Plus 3.5** | 简化 CRUD，Lambda 条件构造器 |
| **策略模式** | 编排逻辑可扩展，新增场景只需加策略类 |
| **ConcurrentLinkedDeque** | 无锁队列，高并发入队/出队 |
| **AtomicBoolean CAS** | AGV 忙闲标记，无锁抢占 |
| **AtomicReference<SceneConfig>** | 场景热切换，线程安全 |
| **try-confirm-rollback** | 编排原子性保证 |
| **Hutool 5.6** | 轻量工具集 |
| **Function Calling** 🆕 | LLM 自主选择+调用工具，22 个工具覆盖"观测→诊断→分析→调整"闭环 |
| **Apache HttpClient 4.5** | LLM API 调用 + RCS 指令下发，稳定可靠 |
