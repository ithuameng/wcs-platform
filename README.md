# WCS Platform

> WCS 任务编排调度系统 —— 连接 WMS 与 AGV/RCS 的核心编排层（WCS：Warehouse Control System）

`WCS Platform` 是一套面向智能仓储 / 智能制造场景的**仓库控制系统**，位于上层 WMS（仓储管理系统）与下层 AGV/RCS（搬运执行）、PLC（自动化设备）之间的核心调度位置。系统以**任务编排调度**为主线，覆盖「任务接收 → 蓄单聚合 → 场景路由 → 策略编排 → 步骤执行 → 可靠回调」的全链路，并内置完整的 **PLC 设备接入框架**与**全流程仿真环境**，开箱即可演示与二次开发。

![JDK](https://img.shields.io/badge/JDK-17-blue) ![SpringBoot](https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen) ![Vue](https://img.shields.io/badge/Vue-3.4-%2342b883) ![MyBatis-Plus](https://img.shields.io/badge/MyBatis--Plus-3.5.13-orange) ![MySQL](https://img.shields.io/badge/MySQL-8.0-blue) ![License](https://img.shields.io/badge/License-Apache--2.0-lightgrey)

---

## 目录

- [项目简介](#项目简介)
- [核心特性](#核心特性)
- [系统架构](#系统架构)
- [技术栈](#技术栈)
- [目录结构](#目录结构)
- [核心业务概念](#核心业务概念)
- [模块功能详解](#模块功能详解)
- [快速开始](#快速开始)
- [仿真模式](#仿真模式)
- [接口协议](#接口协议)
- [二次开发](#二次开发)
- [文档](#文档)
- [License](#license)

---

## 项目简介

系统定位为**仓储调度中间层**，向上对接 WMS 仓储管理系统，向下对接：

| 对接对象 | 方向 | 方式 |
|---|---|---|
| WMS（仓储管理） | 接收任务指令 + 回传执行状态 | REST（`/api/wms`）+ 可靠回调（落库重试） |
| RCS / AGV（搬运调度） | 下发任务 + 接收状态回传 / 权限申请 | HTTP（可配置 RCS 地址） |
| PLC / IO 模块（输送线、光电等） | 数据采集 / 控制写值 | TCP（S7 / Modbus TCP / 自定义 IO 模块） |

核心设计思路：

- **可配置、不写死**：仓储场景（巷道、接驳位、库区）、作业策略、AGV 车队均支持运行时配置，部分支持热切换 / 热加载。
- **策略即代码，也即配置**：内置 10+ 种标准策略，同时提供「策略 SDK + Jar 插件热加载」与「数据库自定义策略」两种二次开发通道。
- **内存 + 数据库双写**：库位、任务等高频读写对象以内存镜像为主副本（CAS 原子操作），MySQL 持久化，兼顾调度性能与可靠性。
- **仿真即生产**：提供 AGV 仿真、PLC 协议级进程内仿真、信号翻转引擎，可在无任何真实硬件的情况下跑通完整业务流程。

---

## 核心特性

- **任务编排调度**：支持入库 / 出库 / 移库 / 补空架等任务类型，统一任务入口免声明类型自动判定，任务计划（Plan）+ 步骤（Step）两层模型，步骤级推进与状态回传。
- **蓄单池（Accumulation Pool）**：按巷道优先级聚合订单、单托合并、默认 60s 蓄单计时、热力巷道加权，兼顾吞吐与路径效率。
- **场景化策略引擎**：多场景模式（标准 / 直搬无空架 / 固定支架等）可切换；策略链 = 内置策略 + 插件策略 + 自定义策略，支持逐步追踪。
- **库位资源管理**：五类标准库区 + 数据库动态注册自定义库区；库位状态机（空闲 / 空架 / 有货 / 锁定）；批量生成、网格/3D 可视化。
- **多 AGV 队列调度**：按 AGV 类型（潜伏 / 搬运）分队列，巷道优先级 + 防饥饿；支持 RCS 自主分配直通模式。
- **PLC 接入框架**：驱动可插拔（新增协议只需实现一个 `PlcDriver` 接口），产品物模型点表模板化，变量轮询 / 事件发布 / 规则联动 / 告警统计。
- **可靠回调**：任务状态回传 WMS 采用「落库 + 定时扫描 + 指数退避重试 + 超限告警」，保证 at-least-once 投递与幂等。
- **一体化仿真**：`--spring.profiles.active=simulator` 一条命令拉起全仿真环境（虚拟 AGV、虚拟 PLC 协议服务器、故障注入、倍速控制）。
- **审计与追溯**：接口日志、审计日志、策略编排追踪（内存环形缓冲）、回调记录全覆盖。

---

## 系统架构

### 逻辑分层

```
┌────────────────────────────────────────────────────────────────────────┐
│                         上游 WMS 仓储管理系统                          │
│             HTTP  /api/wms（任务指令）    ◀── 可靠回调(落库重试) ──│   │
└───────────────────────────────┬────────────────────────────────────────┘
                                │
┌───────────────────────────────▼────────────────────────────────────────┐
│                      wcs-app（Spring Boot 宿主，:12000）                │
│   WMS/RCS 适配 · 运营 REST · 初始化向导 · 策略插件 · 仿真控制           │
├────────────────────────────────────────────────────────────────────────┤
│                     wcs-orchestration 任务编排执行层                    │
│           任务计划存储/步骤执行/历史 · 补空架调度 · 编排追踪             │
├──────────────┬───────────────┬───────────────┬───────────────┬─────────┤
│ wcs-rule-engine│ wcs-accumulation-pool │ wcs-robot-task-queue │         │
│  场景路由+策略链│   蓄单池（60s聚合）      │  多AGV任务队列         │         │
├──────────────┼───────────────┼───────────────┼───────────────┤         │
│ wcs-resource-lock │ wcs-reliable-callback │ wcs-strategy-sdk │       │
│  库位资源锁(CAS)  │  可靠回调/出站重试      │  策略开发扩展SDK    │       │
├────────────────────────────────────────────────────────────────────────┤
│   wcs-core  共享领域模型（任务/库位/实体/Mapper）· SPI · 常量 · 工具    │
└───────────────────────────────┬────────────────────────────────────────┘
                                │
                  ┌─────────────┴─────────────┐
                  ▼                           ▼
         wcs-plc-starter(PLC接入)         MySQL(wcs-platform)
         S7 / MODBUS_TCP / MODBUS_IO        库位/任务/配置持久化
                  │
                  ▼
          PLC / 输送线 / IO 模块（光电）
                            
                                ▲
        wcs-desktop（Vue3 桌面控制台 :5177，反代 /api→:12000）
        任务监控 · 库位网格 · 3D数字孪生 · 场景配置 · 仿真实验室
```

### 依赖关系

自底向上构建，任何应用只需引入 `wcs-app` 即可获得全部能力（亦可通过 `@EnableWcs` 聚合注解按需开启子框架）：

```
wcs-core（基石）
   │
   ├─► wcs-resource-lock    库位资源锁
   ├─► wcs-robot-task-queue AGV 任务队列
   ├─► wcs-strategy-sdk     策略扩展 SDK（SPI 定义）
   ├─► wcs-reliable-callback 可靠回调框架
   ├─► wcs-accumulation-pool 蓄单池
   ├─► wcs-rule-engine      场景路由 + 策略链
   ├─► wcs-orchestration    任务编排执行（组装以上框架）
   │
   ├─► wcs-plc-starter      PLC 设备接入框架（可独立使用）
   │
   └─► wcs-app              Spring Boot 宿主应用
```

---

## 技术栈

**后端**

| 类别 | 选型 |
|---|---|
| 语言 / 运行时 | Java 17 |
| 主框架 | Spring Boot 3.5.16 |
| ORM | MyBatis-Plus 3.5.13（MyBatis 3） |
| 数据库 | MySQL 8.0（InnoDB / utf8mb4） |
| PLC 通信 | s7connector 2.1（S7）、iot-communication 1.5.3（S7 / Modbus TCP） |
| 其他 | Hutool 5.8、Apache HttpClient 4.5、POI 5.2（导入导出）、Lombok |

**前端（wcs-desktop）**

| 类别 | 选型 |
|---|---|
| 框架 | Vue 3.4 + TypeScript |
| 构建 | Vite 5（开发端口 5177，`/api`、`/actuator` 反代到 :12000） |
| 可视化 | ECharts 6、Three.js（3D 数字孪生）、lucide 图标 |
| 请求 | Axios |

---

## 目录结构

```
wcs-platform/
├── pom.xml                     # 父 POM（统一依赖版本）
├── sql/
│   └── wcs-platform.sql        # 一键建库脚本（22 张业务表）
├── docs/                       # 对接/使用文档
│   ├── WMS接口文档.html
│   ├── RCS接口文档.html
│   └── 设备管理使用手册.html
├── strategy-template/          # 策略插件模板工程（随应用打入 classpath 供下载）
├── tools/
│   └── schema-mapper/          # 配套代码生成工具（表结构 → 映射模板）
├── wcs-core/                   # 共享领域模型与基础能力
├── wcs-resource-lock/          # 库位资源锁框架
├── wcs-robot-task-queue/       # 多 AGV 任务队列框架
├── wcs-strategy-sdk/           # 策略开发扩展包（SPI）
├── wcs-reliable-callback/      # 可靠回调 / 出站重试框架
├── wcs-accumulation-pool/      # 蓄单池框架
├── wcs-rule-engine/            # 任务流规则引擎（场景 + 策略链）
├── wcs-orchestration/          # 任务编排调度与执行
├── wcs-plc-starter/            # PLC 设备接入框架（协议驱动 + 仿真）
├── wcs-app/                    # Spring Boot 宿主应用（可执行）
└── wcs-desktop/                # Vue3 前端桌面控制台
```

---

## 核心业务概念

### 任务模型

- **任务来源**：`WMS`（外部指令）/ `SYSTEM`（桌面端手工创建，不回传 WMS）。
- **任务类型**：入库 `INBOUND`、出库 `OUTBOUND`、移库 `MOVE`。WMS 统一任务入口无需声明类型，按区域自动判定。
- **两层模型**：`TaskPlan`（任务计划）→ `TaskStep`（任务步骤），RCS 回执按 `batchNumber` 匹配步骤，驱动锁释放与步骤推进。

### 库位模型

- **区域类型**：内置入库缓存区、出库缓存区、出库货架缓存区、月台、仓储区五类标准库区（`ZoneType`），并支持通过 `t_zone_type` 动态注册自定义库区。
- **库位状态机**：`FREE`（空闲）→ `HAS_RACK`（空架绑定）→ `HAS_RACK_GOODS`（托盘绑定），另有任务锁定态，互斥由内存 CAS 保证。
- **存储方式**：`t_location` 单表扁平化 + 内存镜像（`ConcurrentHashMap`），启动全量加载，读写走内存、状态变更回写 MySQL。

### 场景与策略

- **场景（Scene）**：一组可运行的调度配置集合（含直运模式、AGV 类型、接驳位、策略链等），支持多场景管理与一键切换，典型模式：标准堆垛 `STANDARD`、直搬无空架 `DIRECT_CARRY_NO_RACK`、固定支架 `FIXED_DOCK`。
- **策略（Strategy）**：内置 10+ 种（含腾位、补空架、跨区补空架、固定支架出入库、潜伏搬运协同等），策略链按场景动态组合，执行过程可追踪。

---

## 模块功能详解

### wcs-core（共享核心）
共享领域模型（`Position` / 任务常量 / 实体 / Mapper）、`AgvDriver` 等 SPI 定义、`@EnableWcs` 聚合注解、通用工具与异常。

### wcs-orchestration（任务编排执行层）
`TaskPlanStore`（计划存储）、`StepExecutor`（步骤执行）、任务历史、补空架调度（`AutoReplenishScheduler`）、编排追踪（内存环形缓冲）。

### wcs-accumulation-pool（蓄单池）
`OrderPoolService` 按巷道分组聚合订单，`AccumulationTimer` 60s 蓄单倒计时到点触发编排；热力巷道加权、单托合并；支持宕机后持久化恢复 `POOLING` 订单。

### wcs-rule-engine（规则引擎）
`SceneRouter` 场景路由（任务允许性 / 直运 / AGV 类型 / 接驳位策略）；`StrategyChainFactory` 策略链工厂聚合「内置 + 插件 + 数据库自定义」三类策略并逐步执行。

### wcs-resource-lock（库位资源锁）
`PositionService` 内存 + MySQL 双写、CAS 原子状态迁移、按巷道 / 区域查找加锁；`ZoneTypeConfigService` 库区配置；批量库位生成（四维分段模板、预览、上限保护 20 万）。

### wcs-robot-task-queue（AGV 队列）
按 AGV 类型（潜伏 `latent` / 搬运 `carry`）各建共享双端队列；巷道优先级 + 防饥饿；支持 RCS 自主分配直通模式（`rcs-assign`）。

### wcs-reliable-callback（可靠回调）
回调任务落库 → 每 30s 扫描重发 → 指数退避（如 `30,60,120` 秒）→ 超限标记废弃并告警；`(task_no, task_status)` 唯一键保证幂等。

### wcs-strategy-sdk（策略 SDK）
暴露 `OrchestrationStrategy` 等 SPI 接口与元数据注解，第三方项目引入 SDK 即可开发独立策略 Jar。

### wcs-plc-starter（PLC 接入框架）
- **协议可插拔**：内置 `S7`（西门子 S7）、`MODBUS_TCP`、`MODBUS_IO`（无线光电 IO 模块）三种驱动，`DriverRegistry` 自动注册、`PlcIoRouter` 统一分发——**新增协议只需实现一个 `PlcDriver`**。
- **产品物模型**：产品 → 物模型点表模板 → 克隆到设备（支持模板同步），点表变量地址 / 数据类型驱动通用读写。
- **轮询与事件**：`PlcPollEngine` 批量读变量、变化即发布 `PlcDataEvent`；IO 模块独立轮询（默认 500ms）。
- **规则联动**：`t_plc_rule` 条件满足自动执行写动作（如光电遮挡联动设备状态）。
- **监控运维**：设备统计、变量历史记录、告警中心。
- **仿真**：进程内协议服务器（S7 / Modbus server on `127.0.0.1`）+ 信号翻转引擎，驱动栈连接仿真端与连真实 PLC 完全一致。

### wcs-app（宿主应用）
组装全部子模块并暴露 REST 接口，含 WMS/RCS 适配、初始化向导、策略插件管理、仿真控制等，`application.yml` 提供全套业务开关。

---

## 快速开始

### 环境要求

| 依赖 | 版本 |
|---|---|
| JDK | 17+ |
| Maven | 3.8+ |
| Node.js | 18+（前端） |
| MySQL | 8.0 |

### 1. 初始化数据库

```bash
mysql -uroot -p < sql/wcs-platform.sql
```

执行 `sql/wcs-platform.sql` 完成建库（`wcs-platform`）与建表。数据库连接信息在 `wcs-app/src/main/resources/application.yml` 中调整：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wcs-platform?...
    username: root
    password: <你的密码>
```

### 2. 启动后端

```bash
# 构建（含全部子模块）
mvn -pl wcs-app -am clean package -DskipTests

# 运行
java -jar wcs-app/target/wcs-app.jar
```

默认端口 **12000**，健康检查：`http://localhost:12000/actuator/health`。

### 3. 启动前端

```bash
cd wcs-desktop
npm install
npm run dev
```

浏览器访问 `http://localhost:5177`（开发服务器已将 `/api` 反代至 `:12000`）。

生产部署时将 `wcs-desktop` 构建产物（`npm run build` 生成的 `dist/`）交由任意 Web 服务器托管，并将 `/api`、`/actuator` 反代到后端即可。

> 首次使用建议从「初始化向导」开始：选择场景模板 → 一键生成库位与场景配置，即可在无外部系统的情况下体验完整调度流程。

---

## 仿真模式

无需任何真实硬件即可全流程演示/开发：

```bash
java -jar wcs-app.jar --spring.profiles.active=simulator
```

| 能力 | 说明 |
|---|---|
| AGV 仿真 | 默认 5 台虚拟 AGV，支持倍速（1× / 8× / 64×） |
| PLC 仿真 | 进程内启动 S7 / Modbus 协议服务器（`127.0.0.1`），驱动栈真实读写 |
| 信号翻转 | `VirtualSignalEngine` 按点表自动生成输入信号变化 |
| 故障注入 | 断连 / 重启 / 通道锁定等故障场景演练（`wcs.simulation.fault-inject=true`） |
| 库位规模 | 默认 200 个虚拟库位，可配置 |

仿真 REST：`/api/simulation/*`（状态 / 倍速 / 故障注入 / 重置）、`/api/simulation/plc/*`（PLC 内存 / 启停 / 断连注入）。

---

## 接口协议

### REST API 前缀一览

| 前缀 | 用途 |
|---|---|
| `/api/wms/*` | WMS 对接：任务统一入口 / 入库 / 出库 / 移库 / 取消；空架绑定 / 托盘绑定 / 解绑 |
| `/api/rcs/*` | RCS 回调：任务状态回传、权限申请（按 `batchNumber` 匹配步骤推进） |
| `/api/ops/*` | 运营监控台：任务快照 / AGV 状态 / 库位 / 蓄单池 / 历史 / 日志 / 回调记录 / 控制面板 |
| `/api/ops/task/*` | 桌面端手工建任务（来源标记 SYSTEM，不回传 WMS） |
| `/api/scene/*` | 场景配置 CRUD 与激活切换 |
| `/api/custom-strategy/*` | 数据库自定义策略管理 |
| `/api/strategy-plugin/*` | 策略 Jar 插件上传 / 热加载 |
| `/api/orchestration/trace/*` | 策略编排全链路追踪 |
| `/api/setup/*` | 初始化向导（状态 / 模板 / 一键完成） |
| `/api/zone-type/*` | 库区区域类型管理 |
| `/api/aisle-dock-config/*` | 巷道指定接驳位配置 |
| `/api/audit-log/*` | 审计日志 |
| `/api/plc/*` | PLC 设备 / 产品物模型 / 点表 / 规则 / 告警 / 变量历史 |
| `/api/io-module/*` | IO 模块监控 |
| `/api/simulation/*` | 仿真控制 |

### 下行：WMS 回调
任务状态变化通过「可靠回调」通知 WMS（`wms.callback.url`），失败自动重试、指数退避、幂等去重，详见 `docs/WMS接口文档.html`。

### 上行：RCS 对接
向 RCS 下发任务 / 取消（`rcs.*` 配置），并接收 RCS 状态回传回调，详见 `docs/RCS接口文档.html`。

---

## 二次开发

### 新增调度策略（插件 Jar）
1. 以 `strategy-template` 为模板创建工程，引入 `wcs-strategy-sdk`；
2. 实现 `OrchestrationStrategy` 接口，通过元数据注解声明策略名称 / 能力（支持动作、AGV 类型等）；
3. 打包 Jar 后在「策略插件」页面上传，**无需重启**即热加载生效，可在场景中配置组合。

### 新增调度策略（数据库配置）
在「自定义策略」页面以可视化方式编排条件与动作，保存即生效。

### 新增 PLC 协议
在 `wcs-plc-starter` 下新增一个 `@Component` 并实现 `PlcDriver`（协议标识、连接、读写/批量读），注册后自动被 `DriverRegistry` 发现，设备管理选择对应协议即可，路由层零改动。

### 对接新 AGV
实现 `AgvDriver` SPI（真实环境走 HTTP 下发 RCS；仿真环境走进程内虚拟驱动），车队规模在配置中增减即可。

### 定制前端
`wcs-desktop` 页面按业务域拆分（任务 / 库位 / 场景 / PLC / 仿真），可独立二次开发后重新构建。

---

## 文档

| 文档 | 说明 |
|---|---|
| `docs/WMS接口文档.html` | 上游 WMS 对接协议 |
| `docs/RCS接口文档.html` | 下游 RCS / AGV 对接协议 |
| `docs/设备管理使用手册.html` | PLC 设备 / 点表 / 产品物模型使用说明 |

---

## License

Apache License 2.0

---

> 本项目为仓库调度领域的工程化实践，如有问题欢迎提交 [Issue](https://gitee.com/your-org/wcs-platform/issues) 或 [Pull Request](https://gitee.com/your-org/wcs-platform/pulls)。
