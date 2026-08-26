# WCS Platform — AGV 仓储控制系统

> 一套连接 **WMS（仓储管理系统）**、**RCS（AGV 调度系统）** 与 **PLC（输送/提升设备）** 的轻量级仓库控制系统，提供从订单下达到任务完成的全链路编排与可视化监控。

<p align="center">
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen" alt="Spring Boot"></a>
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/Java-17-orange" alt="Java"></a>
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/MyBatis--Plus-3.5.13-blue" alt="MyBatis-Plus"></a>
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/Vue-3.4-green" alt="Vue"></a>
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/MySQL-8-blue" alt="MySQL"></a>
  <a href="https://gitee.com" target="_blank"><img src="https://img.shields.io/badge/License-MIT-green" alt="License"></a>
</p>

---

## 📌 这个系统能做什么？

WCS（Warehouse Control System，仓库控制系统）处于 WMS 与底层设备（AGV、PLC）之间，负责把**管理层的订单**翻译成**设备可执行的指令**。

- **接收订单**：对接 WMS 系统，接收入库 / 出库 / 移库 / 余料回库等任务单；
- **智能编排**：把一张订单拆解为「取货 → 搬运 → 放货 → 回库」等多个可执行步骤，自动处理腾位、补空架等复合场景；
- **调度 AGV**：通过 RCS 系统向潜伏式 / 搬运式 AGV 下发任务，支持多车编队与队列排队；
- **对接 PLC**：通过 S7 协议 / Modbus TCP 连接输送线、提升机、光电传感器，实现设备联动；
- **可视化监控**：Web 端实时查看库位状态、任务进度、设备运行状态、3D 场景漫游。

> 简言之：**WMS 下单一句话，WCS 让设备真正动起来。**

---

## ✨ 功能特性

| 模块 | 特性 |
|------|------|
| **任务编排** | 入库 / 出库 / 移库 / 余料回库 / 跨区补空架 / 含腾位 / 含补空架等复合任务自动编排，任务计划 + 步骤双表持久化，支持失败重试与中途取消 |
| **蓄单池（积放池）** | 订单先入池再按规则批量释放，避免任务洪峰冲击设备，支持按场景路由 |
| **多场景配置** | 数据库驱动的多场景模式（移动支架仓库 / 直接搬运无空架 / 固定支架），无需改代码即可切换作业模式 |
| **AGV 车队** | 支持潜伏式（latent）+ 搬运式（carry）混合编队，RCS 自主选车模式，任务队列排队 |
| **PLC 接入** | S7 协议 + Modbus TCP 双协议，设备 / 变量 / 产品 / 规则可视化配置，IO 光电模块 500ms 实时轮询，条件触发写入 |
| **规则引擎** | 场景路由 + 策略链 + 规则条件组合，低代码自定义执行策略 |
| **策略插件** | 基于 `strategy-template` 模板开发 Jar 插件，Web 上传、热加载、热卸载，无需重启 |
| **可靠回调** | WMS 任务状态回调失败自动重试（指数退避），`t_wms_callback_retry` 落库保证不丢单 |
| **资源锁** | 库位 / 货架 / 托盘级资源锁，防并发冲突，超时自动恢复 |
| **数据看板** | 设备状态统计、任务执行统计、实时报警，3D 立体仓库可视化（Three.js） |
| **审计日志** | 操作审计 + WMS/RCS 接口调用日志全程留痕 |
| **仿真模式** | 内置 AGV 仿真、PLC 仿真、故障注入与时间倍速，无硬件也可全流程演示 |

---

## 🏗️ 系统架构

### 架构总览

```mermaid
flowchart TB
    subgraph 上层[管理层]
        WMS[WMS 仓储管理系统]
    end

    subgraph 本系统[WCS Platform - 仓库控制系统]
        subgraph 接入层[接入层]
            WmsApi[WMS 对接接口<br/>/api/wms/**]
            RcsApi[RCS 回调接口<br/>/rcsTaskResultBack]
        end

        subgraph 核心层[核心业务层]
            Pool[蓄单池<br/>OrderPool]
            Orchestrator[任务编排器<br/>TaskOrchestrator]
            Strategy[策略引擎<br/>规则链/自定义策略]
            Lock[资源锁<br/>库位/货架/托盘]
            Queue[AGV 任务队列<br/>RobotTaskQueue]
            Callback[可靠回调<br/>ReliableCallback]
        end

        subgraph 设备层[设备接入层]
            Plc[S7 / Modbus 接入<br/>wcs-plc-starter]
            Io[IO 光电模块轮询<br/>500ms]
        end

        subgraph 展示层[展示层]
            Desktop[Web 管理台<br/>Vue3 + ECharts + Three.js]
        end
    end

    subgraph 执行层[执行层]
        RCS[RCS AGV 调度系统]
        AGV1[潜伏式 AGV]
        AGV2[搬运式 AGV]
        PLC[输送线/提升机 PLC]
        Sensor[光电传感器]
    end

    WMS -->|订单/绑定/取消| WmsApi
    RCS -->|任务结果回调| RcsApi
    WmsApi --> Pool --> Orchestrator
    Orchestrator --> Strategy
    Orchestrator --> Lock
    Orchestrator --> Queue
    Queue -->|下发任务| RCS
    RCS --> AGV1
    RCS --> AGV2
    Orchestrator --> Plc --> PLC
    Io --> Sensor
    Orchestrator --> Callback
    Callback -->|状态回传| WMS
    Desktop -->|REST API| WcsApi
```

### 模块结构

```mermaid
flowchart LR
    App[wcs-app<br/>业务应用·启动入口] --> Core[wcs-core<br/>领域模型/SPI/公共能力]
    App --> Orc[wcs-orchestration<br/>任务编排框架]
    App --> Plc[wcs-plc-starter<br/>PLC 接入框架]
    App --> Call[wcs-reliable-callback<br/>可靠回调]
    App --> Queue[wcs-robot-task-queue<br/>AGV 任务队列]
    App --> Pool[wcs-accumulation-pool<br/>蓄单池]
    App --> Lock[wcs-resource-lock<br/>资源锁]
    App --> Rule[wcs-rule-engine<br/>规则引擎]
    Orc --> Core
    Orc --> Queue
    Orc --> Lock
    Orc --> Rule
    Orc --> Sdk[wcs-strategy-sdk<br/>策略 SDK]
    Sdk --> Core
    Rule --> Core
    Pool --> Core
    Call --> Core
```

| 模块 | 职责 |
|------|------|
| `wcs-core` | 领域模型、实体、Mapper、SPI 接口与公共工具，所有模块的依赖基座 |
| `wcs-strategy-sdk` | 策略开发 SDK：`TaskPlan`、`StepBuilder`，供策略插件开发者使用 |
| `wcs-orchestration` | 任务编排核心：任务计划存储、步骤执行器、编排轨迹，对外提供 `OrchestrationService` 门面 |
| `wcs-robot-task-queue` | 多 AGV 任务队列：选车、排队、下发、结果回执 |
| `wcs-resource-lock` | 库位 / 货架 / 托盘资源锁，防并发冲突 |
| `wcs-reliable-callback` | WMS 可靠回调：失败落库 + 定时扫描重发 + 指数退避 |
| `wcs-accumulation-pool` | 蓄单池（订单积放）：批量释放、场景路由 |
| `wcs-rule-engine` | 规则引擎：场景路由、策略链、规则条件组合 |
| `wcs-plc-starter` | PLC 接入框架：S7 / Modbus TCP 驱动、变量读写、规则触发、IO 轮询、告警 |
| `wcs-app` | 业务应用：组装全部模块，Spring Boot 启动入口，REST API |
| `wcs-desktop` | 前端管理台：Vue 3 + ECharts + Three.js |

---

## 🔄 业务架构

### 核心业务流：从 WMS 下单到任务完成

```mermaid
sequenceDiagram
    participant WMS as WMS 系统
    participant WCS as WCS Platform
    participant RCS as RCS/AGV
    participant PLC as PLC 设备

    WMS->>WCS: 下发入库/出库订单
    WCS->>WCS: 订单入蓄单池（积放）
    WCS->>WCS: 任务编排（拆解为多步骤）
    WCS->>WCS: 场景路由 + 策略链匹配
    WCS->>WCS: 库位资源锁定
    WCS->>RCS: 创建搬运任务（选车/排队）
    RCS-->>WCS: 任务执行结果回调
    WCS->>PLC: 输送/提升设备动作（S7/Modbus）
    PLC-->>WCS: 设备到位反馈
    WCS->>WCS: 步骤推进 & 资源释放
    WCS-->>WMS: 任务状态回调（失败自动重试）
```

### 支持的作业任务类型

| 任务类型 | 说明 | 步骤数示例 |
|---------|------|-----------|
| 入库 | 从接驳位搬运到目标库位 | 2 步（取货 + 放货） |
| 入库（含腾位） | 目标库位被占，先腾位再入库 | 3 步（腾位 + 取货 + 放货） |
| 出库 | 从库位搬运到出货口 | 2 步 |
| 出库（含补空架） | 出库后自动补入空架 | 3 步 |
| 移库 | 库位间搬运调整 | 1 步 |
| 余料回库 | 作业余料返回库位 | 2 步 |
| 跨区补空架 | 区域间空架转运 | 1 步 |

> 任务状态机：`CREATED → EXECUTING → DONE / FAILED / CANCELLED`，全流程落库 `t_task_plan` + `t_task_step`，支持断点续跑与编排轨迹回溯。

### 库位编码规则

库位采用 `巷道-排-列-层` 分层编码（如 `ST-04-02-24-1`），支持货架 / 托盘两级绑定，区域类型与巷道接驳位可配置，为 AGV 导航与 PLC 联动提供统一坐标语义。

---

## 📦 功能清单

### 后端 API（wcs-app）

| 分组 | 接口前缀 | 能力 |
|------|---------|------|
| WMS 对接 | `/api/wms/tasks/**` | 入库 / 出库 / 移库 / 取消订单 |
| WMS 对接 | `/api/wms/positions/**` | 库位绑定 / 解绑（货架、托盘） |
| RCS 对接 | `/rcsTaskResultBack` | AGV 任务结果回调 |
| RCS 对接 | `/rcsLoadUnLoadPermission` | AGV 装卸货权限确认 |
| 策略引擎 | `/api/custom-strategy/**` | 自定义策略 CRUD、Step 原子列表 |
| 策略插件 | `/api/plugin/**` | 插件 Jar 上传 / 热加载 / 卸载 / 模板下载 |
| 编排追踪 | `/api/orchestration/trace/**` | 任务编排轨迹、执行统计 |
| 场景配置 | `/api/scene-config/**` | 多场景切换配置 |
| 区域类型 | `/api/zone-type/**` | 区域类型 CRUD |
| 巷道接驳位 | `/api/aisle-dock-config/**` | 接驳位配置 / 可用接驳位查询 |
| 运维任务 | `/api/ops/tasks/**` | 手工任务下发（运维用） |
| 数据看板 | `/api/dashboard/**` | 设备 / 任务统计 |
| 系统 | `/api/audit-log/**` `/api/setup/**` | 审计日志、初始化 |

### Web 管理台（wcs-desktop）

- 📊 **数据看板**：任务/设备统计、实时报警、3D 数字孪生（`Home` / `DigitalTwin3D` / `PlcDashboard`）
- ⚙️ **PLC 设备管理**：设备增删改查、连接状态、IO 光电实时监控、报警中心（`DeviceManage` / `IoMonitor` / `AlarmCenter`）
- 🧩 **PLC 配置**：变量管理、产品管理、规则管理（条件触发写入）（`VariableManage` / `ProductManage` / `RuleManage`）
- 🏬 **仓储管理**：库位网格视图、场景管理与对比、区域类型、巷道接驳位（`PositionManage` / `PositionGrid` / `SceneManage` / `SceneCompare`）
- 📋 **任务管理**：任务监控、任务历史、编排轨迹追踪、蓄单池管理（`TaskMonitor` / `TaskHistory` / `OrderPool` / `StrategyTraceViewer`）
- 🧬 **策略引擎**：自定义策略低代码编排、策略插件上传与热加载（`CustomStrategy` / `StrategyPlugin`）
- 🗂️ **系统管理**：审计日志、接口日志、回调记录、运维控制台、初始化向导、仿真实验室（`AuditLog` / `ApiLog` / `CallbackRecord` / `ControlPanel` / `SetupWizard` / `SimulationLab`）

---

## 🛠️ 技术栈

| 层次 | 技术 |
|------|------|
| 后端框架 | Spring Boot 3.5.16 · Spring Framework 6.2 · Spring AOP |
| 语言 | Java 17（JDK 17 LTS） |
| 持久层 | MyBatis-Plus 3.5.13 · MySQL 8 |
| 设备通信 | S7 协议（西门子 PLC）· Modbus TCP（IO 光电模块） |
| 工具库 | Hutool · Apache POI · Lombok |
| 测试 | JUnit 5 · Mockito 5 · Spring Boot Test |
| 前端 | Vue 3.4 · Vite 5 · TypeScript 5.5 · Lucide 图标 |
| 可视化 | ECharts 6 · Three.js（3D 数字孪生） |
| 构建 | Maven 3.9+ · npm |

---

## 🚀 快速开始

### 环境要求

| 依赖 | 版本 |
|------|------|
| JDK | 17（LTS） |
| Maven | 3.9+ |
| MySQL | 8.0+ |
| Node.js | 18+（仅前端开发时需要） |

### 第一步：初始化数据库

```bash
# 创建数据库（UTF-8）
CREATE DATABASE wcs-platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

# 导入建表脚本
mysql -uroot -p wcs-platform < sql/wcs-platform.sql
```

### 第二步：修改配置

编辑 `wcs-app/src/main/resources/application.yml`，将数据源指向你自己的数据库：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wcs-platform?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8
    username: root
    password: your-password
```

根据现场情况开关对接能力：

```yaml
wms:
  callback:
    enabled: false        # 是否启用 WMS 回调
rcs:
  enabled: false          # 是否启用 RCS（AGV 调度）
wcs:
  plc:
    enabled: true         # PLC(S7) 对接总开关
  io-module:
    enabled: true         # IO 光电模块轮询
```

### 第三步：启动后端

```bash
# 方式一：Maven 直接运行
mvn spring-boot:run -pl wcs-app

# 方式二：打包后运行
mvn clean package -DskipTests
java -jar wcs-app/target/wcs-app.jar
```

启动成功后访问：

- 后端 API：`http://localhost:12000`
- 健康检查：`http://localhost:12000/actuator/health`

### 第四步：启动前端

```bash
cd wcs-desktop
npm install
npm run dev
```

浏览器访问 `http://localhost:5177`（开发服务器已配置 `/api` 代理到 `12000`）。

### 第五步（可选）：体验仿真模式

无需真实硬件即可全流程演示：

```bash
java -jar wcs-app/target/wcs-app.jar --spring.profiles.active=simulator
```

仿真模式内置 **AGV 仿真**、**PLC 仿真**、**故障注入** 与 **时间倍速** 能力，适合功能演示、测试与教学。

---

## 🔌 外部系统对接

```mermaid
flowchart LR
    WMS[WMS 系统] <-->|HTTP /api/wms| WCS[WCS Platform]
    WCS <-->|HTTP /external/order| RCS[RCS 调度系统]
    RCS -->|任务结果| WCS
    WCS <-->|S7 / Modbus TCP| PLC[PLC 设备]
    WCS <-->|Modbus TCP 500ms| IO[IO 光电模块]
```

| 对接方 | 协议 | 方向 | 说明 |
|-------|------|------|------|
| WMS | HTTP JSON | WMS → WCS | 订单下发（入库/出库/移库/取消）、库位绑定 |
| WMS | HTTP JSON | WCS → WMS | 任务状态回调（失败自动重试、指数退避） |
| RCS | HTTP JSON | WCS → RCS | 创建 / 取消 AGV 任务 |
| RCS | HTTP JSON | RCS → WCS | 任务结果回调、装卸货权限确认 |
| PLC | S7 | WCS ↔ PLC | 输送线 / 提升机读写控制 |
| IO 模块 | Modbus TCP | WCS → IO | 光电传感器 8 路离散输入轮询（500ms） |

---

## 📁 项目目录

```
wcs-platform/
├── pom.xml                    # 父 POM（依赖统一管理）
├── sql/
│   └── wcs-platform.sql       # 建库建表脚本（21 张表）
├── strategy-template/         # 策略插件开发模板（Maven 工程）
├── wcs-core/                  # 领域模型 / 实体 / Mapper / SPI
├── wcs-strategy-sdk/          # 策略开发 SDK
├── wcs-orchestration/         # 任务编排框架
├── wcs-robot-task-queue/      # AGV 任务队列
├── wcs-resource-lock/         # 资源锁
├── wcs-reliable-callback/     # 可靠回调
├── wcs-accumulation-pool/     # 蓄单池
├── wcs-rule-engine/           # 规则引擎
├── wcs-plc-starter/           # PLC 接入框架
├── wcs-app/                   # 后端业务应用（启动入口）
└── wcs-desktop/               # Web 管理台（Vue 3）
```

---

## 📊 数据库表（21 张）

| 分类 | 表 |
|------|-----|
| 任务 | `t_task_plan` 任务计划 · `t_task_step` 任务步骤 · `t_pooled_order` 蓄单池 |
| 库位 | `t_location` 库位 · `t_zone_type` 区域类型 · `t_aisle_dock_config` 巷道接驳位 · `t_scene_config` 场景配置 |
| PLC | `t_plc_device` 设备 · `t_plc_variable` 变量 · `t_plc_product` 产品 · `t_plc_product_variable` 产品变量 · `t_plc_rule` 规则 · `t_plc_rule_condition` 规则条件 · `t_plc_rule_write` 规则写入 · `t_plc_alarm_record` 报警 · `t_plc_device_stats` 设备统计 |
| 策略 | `t_custom_strategy` 自定义策略 |
| 系统 | `t_audit_log` 审计日志 · `t_api_log` 接口日志 · `t_wms_callback_retry` 回调重试 · `sequence` 单号 |

---

## ❓ 常见问题

<details>
<summary><b>1. 没有 PLC / AGV 硬件可以跑起来吗？</b></summary>

可以。使用仿真模式 `--spring.profiles.active=simulator`，内置 AGV 与 PLC 仿真器，还支持故障注入和时间倍速，适合演示与联调。
</details>

<details>
<summary><b>2. 如何开发一个新的作业策略？</b></summary>

基于 `strategy-template` 模板创建策略工程，使用 `wcs-strategy-sdk` 提供的 `TaskPlan` / `StepBuilder` 编写策略类，打包为 Jar 后在「策略插件」页面上传，系统支持热加载，无需重启。
</details>

<details>
<summary><b>3. WMS 回调失败会不会丢单？</b></summary>

不会。回调失败会写入 `t_wms_callback_retry`，由定时任务按指数退避（30s / 60s / 120s）重发，超过最大重试次数标记为 `ABANDONED` 供人工介入。
</details>

<details>
<summary><b>4. 如何切换作业模式？</b></summary>

系统支持多场景配置（数据库驱动）。在「仓储管理 → 场景配置」中维护场景并切换，无需改代码。默认提供移动支架仓库（STANDARD）、直接搬运仓库无空架（DIRECT_CARRY_NO_RACK）、固定支架仓库（FIXED_DOCK）三种预设。
</details>

---

## 📄 License

[MIT](LICENSE) © wcs-platform contributors

---

> **更多文档**：项目 `docs/` 目录下提供详细设计文档，欢迎阅读并参与共建。
