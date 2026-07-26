# WCS Platform · 仓储调度编排平台

<div align="center">

![version](https://img.shields.io/badge/version-3.0.0--SNAPSHOT-blue.svg)
![license](https://img.shields.io/badge/license-Apache--2.0-green.svg)
![spring-boot](https://img.shields.io/badge/Spring%20Boot-2.7.18-brightgreen.svg)
![java](https://img.shields.io/badge/Java-1.8-orange.svg)
![platform](https://img.shields.io/badge/platform-Windows%20%7C%20Linux%20%7C%20macOS-lightgrey.svg)

**连接 WMS 与 AGV/PLC 的核心任务编排层 —— 让仓库"自己思考"怎么搬。**

[项目简介](#-项目简介) · [快速开始](#-快速开始新手必读) · [任务编排](#四任务编排重点一) · [设备管理](#五设备管理重点二) · [贡献指南](#-贡献指南)

</div>

---

## 📖 项目简介

**WCS Platform** 是一套面向智能仓储场景的 **仓库控制（WCS）调度系统**。它作为 WMS（上层仓储管理系统）与 AGV / PLC / RCS（下层执行设备）之间的**中间编排层**，负责把"入库 / 出库 / 补货"等抽象业务指令，翻译成可执行的设备任务，并完成调度、冲突规避、状态追踪与可靠回调。

> 相比"流程写死"的传统 WCS，本项目的两大差异化能力是：
> - **任务编排可配置**：调度策略由数据库中的策略配置驱动，按"场景"动态切换执行链路；
> - **设备接入可插拔**：PLC 抽象为"产品模板 → 设备 → 点表 → 规则"四层物模型，新设备零代码接入。

本仓库脱胎于真实产线，已在多巷道、多 AGV 车型的仓库稳定运行，适合：

- 想研究 **WCS / 仓储自动化 / 工业调度** 的开发者；
- 需要一套**可二次开发的调度底座**的团队；
- 准备相关面试、希望精读真实工程代码的学习者。

---

## 🗂 目录

- [一、系统架构总览](#一系统架构总览)
- [二、核心概念（先理解这几个词）](#二核心概念先理解这几个词)
- [三、快速开始（新手必读）](#三快速开始新手必读)
- [四、任务编排（重点一）](#四任务编排重点一)
- [五、设备管理（重点二）](#五设备管理重点二)
- [六、REST API 速览](#六rest-api-速览)
- [七、典型二次开发场景](#七典型二次开发场景新手实践)
- [八、配置参考](#八配置参考)
- [九、贡献指南](#九贡献指南)
- [十、Roadmap / 许可证 / 致谢](#十roadmap--许可证--致谢)

---

## 一、系统架构总览

### 1.1 分层位置

```
                          ┌─────────────────────┐
                          │        WMS          │  上层业务系统（下发指令 / 接收状态）
                          └──────────┬──────────┘
                                     │  HTTP（/api/wms/*  指令下发 / 状态回调）
                  ┌──────────────────▼───────────────────┐
                  │            WCS Platform              │
                  │  ┌────────────────────────────────┐  │
                  │  │  Controller  (REST 入口)         │  │
                  │  ├────────────────────────────────┤  │
                  │  │  Task Orchestration（任务编排）   │  │  ◀── 重点一
                  │  │   TaskOrchestrator / SceneRouter  │  │
                  │  │   StrategyChainFactory / OrderPool │  │
                  │  ├────────────────────────────────┤  │
                  │  │  PLC / Device Mgmt（设备管理）    │  │  ◀── 重点二
                  │  │   PlcIoRouter / PlcRuleEngine     │  │
                  │  ├────────────────────────────────┤  │
                  │  │  Scheduler（定时调度 / 重试 / 恢复）│  │
                  │  └────────────────────────────────┘  │
                  └───────┬───────────────┬─────────────┘
                          │               │
            ┌─────────────▼──┐      ┌─────▼──────────┐
            │  MySQL 8.0     │      │  AGV / PLC / RCS│  下层执行设备
            └────────────────┘      └────────────────┘
                                     （/api/rcs/* 下发搬运任务）

  运行形态：Spring Boot（REST API）+ JavaFX（桌面 GUI）共享同一容器
```

### 1.2 技术栈

| 分类 | 选型 |
|---|---|
| 后端框架 | Spring Boot 2.7.18 |
| 持久层 | MyBatis-Plus 3.5.3.1 + MySQL 8.0.33 |
| 桌面 GUI | JavaFX 17.0.6（Controls / Web / FXML） |
| 工业通信 | S7 PLC（s7connector / iot-communication）、Modbus TCP/IO（iot-communication 1.5.3） |
| HTTP 客户端 | Apache HttpClient 4.5.14 + RestTemplate（Webhook 回调） |
| 工具库 | Hutool 5.6.2、Lombok、Apache Commons Lang3、Apache POI 5.2.3 |
| 构建 | Maven（已配阿里云镜像加速） |
| JDK | 1.8 |

### 1.3 模块全景（Maven 多模块）

项目为 **8 个 Maven 模块** 的父子工程（父 pom 统一管理版本），依赖关系严格单向、无环：

```
wcs-core ────────────── 共享领域层（模型/枚举/DTO/常量/SPI），被所有模块依赖
  ├─ wcs-reliable-callback   可靠回调（失败落库 + 指数退避重发）
  ├─ wcs-robot-task-queue    AGV 任务队列（CAS 选车 / 共享队列）
  ├─ wcs-accumulation-pool   蓄单池（订单聚合 / 倒计时编排）
  ├─ wcs-plc-starter         PLC 设备接入框架（S7 / Modbus / 规则引擎）
  ├─ wcs-resource-lock       库位资源锁（CAS 预占 / 回滚）
  │    └─ wcs-rule-engine    调度规则引擎（场景路由 / 策略链 / TaskPlan 构建）
  └─ wcs-app                 应用终端（REST / GUI / 持久化 / 编排入口，聚合上述全部模块）
```

| 模块 | 职责 | 关键类 |
|---|---|---|
| `wcs-core` | 共享模型 / 枚举 / DTO / 常量 / 工具 / SPI 接口 | TaskStep、Position、SceneConfig、spi.PositionRollback |
| `wcs-reliable-callback` | 可靠回调重试 | ReliableCallbackService |
| `wcs-robot-task-queue` | AGV 任务队列 | AgvTaskQueue |
| `wcs-accumulation-pool` | 蓄单池 | OrderPoolService、AccumulationTimer |
| `wcs-resource-lock` | 库位锁定 / 回滚 | PositionService |
| `wcs-rule-engine` | **任务编排核心** | SceneRouter、StrategyChainFactory、TaskPlan |
| `wcs-plc-starter` | **设备管理与 PLC 对接** | PlcController、PlcIoRouter、PlcRuleEngine、IoPollEngine |
| `wcs-app` | REST 入口 / JavaFX GUI / 持久化 / WMS 对接 | WmsController、TaskOrchestrator、TaskPlanStore、StepExecutor |

### 1.4 双形态运行

同一 Jar 包，两种启动方式：

- **桌面 GUI 模式**：自动弹出 JavaFX 主窗口（库位网格视图、场景配置、PLC 配置等）；
- **纯后端 API 模式**：`--nogui` 关闭 GUI，仅跑 REST 服务，适合服务器部署。

---

## 二、核心概念（先理解这几个词）

| 概念 | 说明 |
|---|---|
| **TaskPlan（任务计划）** | 一次业务请求的聚合根，包含多个有序 **TaskStep**。例如"入库"= 取货步骤 + 搬运放货步骤。 |
| **TaskStep（任务步骤）** | 最小可执行单元，对应一次 AGV 搬运动作；含 `StepType`（如 LATENT / CARRY）、`StepStatus`。 |
| **Scene（场景）** | 调度策略集合的开关。`t_scene_config` 配置当前走哪套编排策略。 |
| **蓄单池（Order Pool）** | 把同向 / 同区域的零散任务聚合成批，提升单台 AGV 吞吐、降低空驶。 |
| **库位锁定** | 任务下发前预占源 / 目标库位（CAS 方式），失败自动回滚，杜绝双任务抢同一位。 |
| **产品 / 设备 / 变量 / 规则** | 设备管理的四层物模型（详见第五节）。 |

---

## 三、快速开始（新手必读）

### 环境要求

- JDK 1.8
- Maven 3.x
- MySQL 8.0（字符集 utf8mb4）
- （可选）S7 / Modbus PLC、RCS 服务用于联调真机（关闭开关也可纯逻辑跑通）

### 步骤 1：初始化数据库

```bash
mysql -uroot -p
CREATE DATABASE `wcs-platform` DEFAULT CHARACTER SET utf8mb4;
use `wcs-platform`;
source sql/wcs-platform.sql;
```

> 脚本含 21 张表，包括任务（`t_task_plan` / `t_task_step`）、调度（`t_scene_config` / `t_custom_strategy` / `t_pooled_order`）、设备（`t_plc_*`）、回调（`t_wms_callback_retry`）、日志（`t_api_log` / `t_audit_log`）等。

### 步骤 2：修改配置

编辑 `wcs-app/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wcs-platform?useSSL=false&serverTimezone=Asia/Shanghai
    username: root
    password: your_password
```

> 暂无真机时，把 `wcs.plc.enabled: false`、`rcs.enabled: false`，系统仍可正常启动并跑通调度逻辑。

### 步骤 3：构建与运行

```bash
# 方式一：Maven 直接运行（带 JavaFX 桌面 GUI）
mvn -pl wcs-app -am spring-boot:run

# 方式二：打包后运行（带 GUI）——多模块工程在根目录整体构建
mvn clean package
java -jar wcs-app/target/wcs-app.jar

# 方式三：纯后端 API 模式（不启动 GUI，推荐服务器部署）
java -jar wcs-app/target/wcs-app.jar --nogui

# 运行全部单元测试（240+ 用例，分布在各业务模块的 src/test 下，纯 mock 无需数据库）
mvn test
```

服务默认端口 **12000**。启动后：

- 桌面 GUI：自动弹出 JavaFX 主窗口（库位网格可视化、场景 / PLC 配置）
- 运营监控台：`http://localhost:12000/monitor.html`（任务监控）、`/device-dashboard.html`（设备中心）、`/orderpool.html`、`/locations.html` 等
- 健康检查：`http://localhost:12000/actuator/health`

### 步骤 4：新手阅读路径（建议顺序）

1. 先把项目跑起来，打开 `/monitor.html` 看任务监控页；
2. 读 `wcs-rule-engine` 的 `service/orchestration/TaskPlan.java` 与 `wcs-core` 的 `model/TaskStep.java`，理解"任务长什么样"；
3. 读 `wcs-app` 的 `controller/WmsController.java` 看 WMS 指令入口；
4. 读 `wcs-app` 的 `service/orchestration/TaskOrchestrator.java` 看编排主线；
5. 读 `wcs-plc-starter` 的 `plc/controller/PlcController.java` + `plc/core/PlcIoRouter.java` 看设备如何读写。

---

## 四、任务编排（重点一）

> 涉及模块：`wcs-rule-engine`（SceneRouter / StrategyChainFactory / TaskPlan）、`wcs-accumulation-pool`（蓄单池）、`wcs-robot-task-queue`（AGV 队列）、`wcs-resource-lock`（库位锁）、`wcs-reliable-callback`（回调重试）、`wcs-app`（TaskOrchestrator / StepExecutor 等编排入口）

### 4.1 端到端流程：一条 WMS 指令如何变成 AGV 多步任务

以"入库"为例（出库 / 移库 / 补空架同构，仅策略链不同）：

```
 WMS ──POST /api/wms/tasks/inbound──► WmsController
   │                                      │
   │                            WmsTaskService.processInbound()
   │                                      │
   │                       ┌── 蓄单池启用? ──┐
   │                 是    │              │ 否
   │                       ▼              ▼
   │             OrderPoolService      TaskOrchestrator.buildInboundPlan()
   │             .addOrder() (入池+写库        │ 1. SceneRouter 校验场景/直运
   │             +启动倒计时)                  │ 2. StrategyChainFactory 取策略链
   │                       │                  │ 3. tryLockSourceTarget() 预锁源/目标位(CAS)
   │                       │                  │ 4. 策略链逐个 build()：
   │                       │                  │    NormalInboundStrategy → 2步 (LATENT+CARRY)
   │                       │                  │    (失败则下一策略兜底)
   │                       │                  │ 5. 失败 → rollbackSourceTargetLock() 回滚
   │                       ▼                  ▼
   │                  [蓄单池倒计时结束]   TaskPlan(聚合根: 多 TaskStep)
   │             OrderPoolOrchestrator          │
   │             .doOrchestrate() ──►           │
   │                                       TaskPlanStore.savePlan()
   │                                          (内存 planMap + 写库 t_task_plan/t_task_step)
   │                                          WmsCallbackService.notifyStatus(CREATED) ──► WMS
   │                                                  │
   │                                          AgvTaskQueue.submit(step, ...)
   │                                          (选空闲 AGV: CAS busy / 或入共享队列)
   │                                                  │
   │                                          StepExecutor.executeStep()
   │                                          Phase1 校验 → Phase2 CAS锁定 → Phase3 HTTP下发RCS
   │                                                  │
   │                                          RCS 异步回调 RcsController
   │                                          StepExecutor.handleRcsCallback()
   │                                             status=3 取货完成→提前释放 FROM 位
   │                                             status=4 完成→更新库位 + onStepDone()
   │                                                ├ 有下一步 → 提交下一步到队列
   │                                                └ 全完成 → notifyStatus(DONE) ──► WMS
```

### 4.2 关键类清单

| 类 | 职责 |
|---|---|
| `WmsController` / `WmsTaskService` | WMS 指令入口（入库 / 出库 / 移库） |
| `TaskOrchestrator` | 编排总入口：场景校验 → 取策略链 → 预锁库位 → 构建 TaskPlan |
| `SceneRouter` | 按 `t_scene_config` 选择当前场景，决定走哪套编排策略 |
| `StrategyChainFactory` | 工厂：按场景组装"策略链"，策略链逐个 `build()`，失败则下一兜底 |
| `OrderPoolService` / `OrderPoolOrchestrator` | 蓄单池：订单入池、计时、聚合后统一编排 |
| `TaskPlanStore` | 任务计划存储：内存 `planMap` + DB，提供查询 / 完成回调 |
| `StepExecutor` | 单步执行：校验 → 锁定 → 下发 RCS → 处理 RCS 回调 |
| `AgvTaskQueue` | AGV 任务队列：CAS 选取空闲 AGV 或入共享队列 |
| `WmsCallbackService` | 状态回写 WMS（CREATED / DONE / 失败），失败落库重试 |
| `AutoReplenishScheduler` | 定时扫描库位利用率，低则自动触发补空架 |

### 4.3 设计模式

| 模式 | 落点 |
|---|---|
| **策略模式（Strategy）** | `StrategyChainFactory` 按场景挑选不同 `InboundStrategy` 实现 |
| **责任链模式（Chain）** | 策略链逐个 `build()`，前一个失败交由下一个兜底 |
| **模板方法（Template）** | `StepExecutor.executeStep()` 固定"校验→锁定→下发"三阶段骨架 |
| **CAS / 乐观锁** | 库位预锁 `tryLockSourceTarget`、AGV 选取 `busy` 标记，冲突时回滚 |
| **事件驱动** | RCS 回调经 `RcsController` 异步驱动 `onStepDone()`，解耦执行与状态 |

### 4.4 五大业务特性工作原理

**① 多场景切换（SceneRouter + StrategyChainFactory）**
同一个 `buildInboundPlan()`，根据 `t_scene_config` 的当前场景选出不同策略链——例如"标准"走两段式搬运，"直运"跳过暂存直接转运。一套代码适配多种业务形态。

**② 蓄单池（OrderPoolService）**
同向 / 同区域订单进入池子，`AccumulationTimer` 倒计时结束后由 `OrderPoolOrchestrator.doOrchestrate()` 统一编排。减少 AGV 空驶、提升单次搬运量。

**③ 直运优化（Direct Transport）**
针对"入库即出库"热点，跳过暂存环节直接转运，缩短路径、降低设备占用。由场景策略开启。

**④ 自动补空架（AutoReplenishScheduler）**
定时扫描库位占用率，低于阈值时自动创建补货任务，保障后续出库可用性。

**⑤ 可靠回调重试（WMS Callback Retry）**
回调失败写入 `t_wms_callback_retry`，定时扫描按 `30s / 60s / 120s` 指数退避重发，超 `max-retries` 标记 `ABANDONED`，保证业务状态不丢。

### 4.5 并发与可恢复性

- **库位预锁回滚**：任务生成即预占，异常 / 失败 `rollbackSourceTargetLock()` 释放，杜绝双占。
- **启动恢复**：系统重启时从 `t_task_plan` / `t_task_step` 恢复未完成计划的运行状态，避免丢任务。
- **读写锁 / CAS**：AGV 选取、库位锁定均用并发安全的 CAS 标记，支撑多 AGV 并发。

---

## 五、设备管理（重点二）

> 涉及模块：`wcs-plc-starter`，包 `plc/`（controller、service、core、s7、modbus、engine、rule）
> 这是一套**类工业互联网平台的物模型管理体系**，把 PLC 抽象成四层模型。

### 5.1 四层模型

```
┌──────────────────────────────────────────────────────────────┐
│ 第1层 产品模板 Template                                        │
│   表: t_plc_product / t_plc_product_variable                  │
│   定义协议、默认连接参数、默认轮询策略、物模型点表（一套点表批量复制）│
└───────────────────────────────┬──────────────────────────────┘
                                 │ 设备指定 productCode → 克隆点表快照
                                 ▼
┌──────────────────────────────────────────────────────────────┐
│ 第2层 设备实例 Device                                          │
│   表: t_plc_device                                            │
│   IP/端口/机架/槽号/unitId/启用分组；启动时加载进内存缓存        │
└───────────────────────────────┬──────────────────────────────┘
                                 │ deviceCode + varName 维度点表
                                 ▼
┌──────────────────────────────────────────────────────────────┐
│ 第3层 点表变量 Variable（业务名 ↔ PLC 物理地址 解耦）            │
│   表: t_plc_variable                                          │
│   可读写方向 / 轮询开关 / 写后回读校验 / 数据类型                │
└───────────────────────────────┬──────────────────────────────┘
                                 │ rule_id 关联多条条件 + 动作
                                 ▼
┌──────────────────────────────────────────────────────────────┐
│ 第4层 联动规则 Rule（事件驱动）                                 │
│   表: t_plc_rule / t_plc_rule_condition / t_plc_rule_write     │
│   条件满足 → 触发 EVENT / WEBHOOK / WRITE / ALARM_NATIVE 动作    │
└──────────────────────────────────────────────────────────────┘
```

| 层 | 表 | 关键类 |
|---|---|---|
| 产品模板 | `t_plc_product`、`t_plc_product_variable` | `PlcProductService`、`PlcProductVariableService` |
| 设备实例 | `t_plc_device` | `PlcDeviceService` |
| 点表变量 | `t_plc_variable` | `PlcVariableService`（Excel 导入导出用 `PlcVariableExcelService`） |
| 联动规则 | `t_plc_rule`、`t_plc_rule_condition`、`t_plc_rule_write`、`t_plc_alarm_record` | `PlcRuleEngine`、`PlcRuleActionExecutor` 族 |
| 运行统计 | `t_plc_device_stats` | `PlcDeviceStatsService` |

> 设备创建时若指定 `productCode`，会把产品物模型点表**克隆快照**到本设备；产品更新后可差量同步到所有继承设备。

### 5.2 支持的通信协议

| 协议 | 连接管理器 | 驱动 | 特点 |
|---|---|---|---|
| **S7** | `S7ConnectionManager` | `S7Driver` | 西门子 S7-1200/1500/300/400 等 |
| **MODBUS_TCP** | `ModbusConnectionManager` | `ModbusDriver` | 含 `unitId`；`connectAllEnabled()` 只连该协议设备 |
| **MODBUS_IO** | `ModbusConnectionManager` + `IoModuleDriver` | `IoModuleDriver` | 离散输入（功能码 02）/ 写线圈；8 通道 |

**统一路由**：`PlcIoRouter` 通过 `DriverRegistry` 按「设备 → 产品 → 协议」链路定位驱动。新增协议只需新增一个 `@Component` 实现 `PlcDriver` 接口，**无需改动** `PlcIoRouter`。

### 5.3 完整数据流：读变量 → 触发规则 → 动作

```
  PlcPollEngine / IoPollEngine (@Scheduled 500ms)
        │  readVarsBatch 批量读（按设备分组压缩请求）
        ▼
  PlcIoRouter.readVarsBatch → PlcDriver.readVarsBatch
        │  值变化 → 发布 PlcDataEvent
        ▼
  PlcDataPublisher.publish(event)
    └─ 业务侧 @EventListener(PlcDataEvent) / PlcDataListener 订阅
        │
        ▼
  PlcRuleEngine.tick() @Scheduled 500ms
    → LogicEvaluator(AND/OR/NOT) 求值 + hold_ms 稳态 + 边沿/电平判定 + cooldown 防抖
    → fire(rule, captured)
        │
        ▼  按 action_type 分发（executorMap）
   ┌────┼───────────────┬───────────────┐
   ▼    ▼               ▼               ▼
 EVENT WEBHOOK         WRITE            ALARM_NATIVE
 (发布 (RestTemplate   (PlcIoRouter    (写 t_plc_alarm_record)
  PlcRuleFiredEvent)  推送 HTTP)       写回 PLC)
```

`PlcRuleEngine.fire()` 用 `resolveTemplate(payloadTemplate, captured)` 把 `${别名}` 替换为实时值后下发。

### 5.4 IoPollEngine 轮询与暂停 / 恢复

`IoPollEngine` 专门轮询 `MODBUS_IO` 设备：

- **启动**：`@PostConstruct` 用单线程 `ScheduledExecutorService`，每 500ms `pollAll()`；
- **边沿检测**：与 `lastState` 逐通道比对，变化才发 `PlcDataEvent`；
- **暂停 / 恢复**：`pause(deviceCode)` 加入 `pausedDevices` 并清缓存（断开时调用）；`resume(deviceCode)` 移除（重连时调用）；`isPaused()` 查询；
- **运行时态**：`DeviceRuntime{connected,lastError,lastBits}` 存于 `runtime` Map，供 `isConnected` / `getCachedState` 查询。

> S7 / Modbus TCP 由 `PlcPollEngine`（500ms）负责，会跳过 `MODBUS_IO` 设备，避免重复读。

### 5.5 规则引擎实现要点（PlcRuleEngine）

- **复合条件**：规则头 `logicExpr` 支持 `(arrived AND temp_ok) OR busy`，内部 `LogicEvaluator` 递归下降解析 AND/OR/NOT/括号；为空时默认全部 AND。
- **触发方式**：`EDGE`（不成立→成立跳变触发一次）/ `LEVEL`（成立后按间隔重发）。
- **抗抖 / 稳态 / 冷却**：`holdMs`（持续满足才生效）、`debounceMs` / `cooldownMs`（`lastFiredTime` 控最小间隔）、`errorPolicy`（FAIL/SKIP）。
- **条件运算**：`EQ/NE/GT/GE/LT/LE/TRUE/FALSE/BETWEEN`，整型可配 `bitIndex` 取某 bit 比较。
- **动作类型**：`EVENT` / `WEBHOOK` / `WRITE` / `ALARM_NATIVE`，逗号分隔可多出口。
- **载荷模板**：`${别名}` 引用捕获的实时值；告警里额外支持 `{deviceCode}` 替换。

### 5.6 运行统计（设备在线率）

`PlcDeviceStatsService` 按"设备 + 统计日期"一天一条（`getOrCreateToday`）：

- `recordConnect/Disconnect`：更新连接 / 断开次数、`currentStatus=ONLINE/OFFLINE`；
- `recordRead/Write`：累加读 / 写成功数，算**读写成功率**；
- `getDeviceHealth` / `getAllDeviceHealthList`：含健康评分（ONLINE=100 / 曾在线=50 / 从未在线=0）。

### 5.7 设计模式

| 模式 | 落点 |
|---|---|
| **策略模式** | `PlcDriver` 接口 + `S7Driver`/`ModbusDriver`/`IoModuleDriver`，`DriverRegistry` 按协议选策略 |
| **注册中心 / 工厂** | `DriverRegistry` 收集所有 `PlcDriver`；`PlcRuleEngine.executorMap` 收集所有 `PlcRuleActionExecutor` |
| **观察者 / 事件驱动** | `PlcDataEvent` + `PlcDataPublisher` 发布，业务侧 `@EventListener` 订阅；规则触发发 `PlcRuleFiredEvent` |
| **模板方法** | `PlcDriver.read/write/readVarsBatch` 统一 IO 契约；动作执行器统一 `execute` 契约 |
| **缓存（空间换时间）** | 设备 / 变量 / 产品用 `ConcurrentHashMap` 启动加载，`getByXxx` 为 O(1) |

---

## 六、REST API 速览

| 模块 | 前缀 | 说明 |
|---|---|---|
| WMS 对接 | `/api/wms/*` | 接收 WMS 下发入库 / 出库 / 移库指令 |
| RCS 对接 | `/api/rcs/*` | AGV 搬运 / 移动任务下发与取消、状态回调 |
| 运营监控 | `/api/ops/*` | 任务 / AGV / 蓄单池 / 库位 / 日志 / 回调 实时快照（供 Web 控制台轮询） |
| 设备管理 | `/api/plc/*` | 设备（连接/断开/健康）、点表变量、手动读写字（调试） |
| 场景配置 | `/api/scene-config` | 多场景调度参数 CRUD |
| 自定义策略 | `/api/custom-strategy` | 低代码策略编排 |
| 接驳位配置 | `/api/aisle-dock-config` | 巷道接驳点管理 |
| 区域类型 | `/api/zone-type` | 巷道 / 区域分组 |

**设备管理与监控常用端点（`/api/plc`）**

```
设备:  /device/save  /device/list  /device/connect  /device/disconnect
       /device/connect-all  /device/status  /device/health/{code}  /device/health-all
变量:  /variable/save  /variable/toggle-poll  /variable/list
       /variable/export  /variable/template  /variable/import/{deviceCode}
调试:  /read(按地址)  /write  /read-var(按变量名)  /write-var
```

---

## 七、典型二次开发场景（新手实践）

### 场景 A：新增一个自定义入库策略

1. 实现 `InboundStrategy`（或继承现有策略）的 `build()` 方法，返回 `List<TaskStep>`；
2. 在 `StrategyChainFactory` 中按场景把新策略加入策略链；
3. （或在 `t_scene_config` / `t_custom_strategy` 配置，无需改代码，取决于实现）。

### 场景 B：接入一台新 PLC

1. 在"PLC 配置"页（或 `POST /api/plc/device/save`）选产品模板 → 填 IP / 端口 / 协议；
2. 在设备下勾选要轮询的变量（`t_plc_variable`）；
3. 配一条联动规则（`t_plc_rule`），选触发条件与动作（EVENT/WEBHOOK/WRITE/ALARM_NATIVE）；
4. 点"连接"，即可上线联动——**全程零代码**。

### 场景 C：加一条联动规则

在 `t_plc_rule` 配 `logicExpr`（如 `agvArrived AND NOT busy`）、`triggerMode=EDGE`、动作 `WRITE`，并在 `t_plc_rule_write` 定义写回地址；规则引擎每 500ms 评估，命中即写回 PLC。

---

## 八、配置参考（application.yml）

```yaml
server:
  port: 12000

wcs:
  scene:
    enabled: true            # true=数据库驱动场景，false=yml 降级
    default-scene: STANDARD
  plc:
    enabled: true            # PLC 总开关（false=不加载任何 PLC Bean）
  io-module:
    enabled: true            # MODBUS_IO 后台轮询开关
    poll-interval-ms: 500
  wms:
    callback:
      enabled: false
      retry-enabled: true
      max-retries: 3
      retry-backoff-sec: 30,60,120   # 指数退避重发间隔
  rcs:
    enabled: false           # RCS（AGV 调度）对接开关
```

---

## 九、贡献指南

欢迎参与开发！

1. **Fork** 本仓库到你的 Gitee 账号
2. 创建特性分支：`git checkout -b feature/your-feature`
3. 提交：`git commit -m "feat: 描述改动"`
4. 推送：`git push origin feature/your-feature`
5. 在 Gitee 提交 **Pull Request**

约定：

- 代码风格与现有一致（Java 1.8 语法）
- 新增业务开关默认可降级关闭，不影响存量部署
- 涉及数据库变更请同步更新 `sql/wcs-platform.sql`
- 提交信息建议约定式提交（feat / fix / docs / refactor / chore）

---

## 十、Roadmap / 许可证 / 致谢

### Roadmap

- [ ] 多 AGV 车队协同调度（潜伏 / 搬运混编）
- [ ] 调度策略可视化拖拽编排
- [ ] 设备健康度与预测性维护看板
- [ ] Docker / Kubernetes 一键部署
- [ ] 单元测试覆盖率提升

### 许可证

基于 **Apache License 2.0** 开源，可自由用于学习、二次开发及商业用途，请保留原作者版权声明。

### 致谢

- [Spring Boot](https://spring.io/projects/spring-boot) —— 应用框架
- [MyBatis-Plus](https://baomidou.com/) —— 持久层增强
- [JavaFX](https://openjfx.io/) —— 桌面 GUI
- [s7connector](https://github.com/s7connector) / [iot-communication](https://github.com/xingshuangs/iot-communication) —— 工业通信
- [Hutool](https://hutool.cn/) —— Java 工具集

---

<div align="center">

**如果本项目对你有帮助，欢迎 ⭐ Star 支持一下！**

</div>
