# WCS Platform — 仓储控制系统

> **WMS 与 AGV 之间的核心编排调度系统**  
> 面向工业仓储场景，提供任务编排、AGV 调度、PLC 物联接入的一体化解决方案。

---

## 📋 目录

- [解决的问题](#-解决的问题)
- [架构设计](#-架构设计)
- [核心流程](#-核心流程)
- [功能特性](#-功能特性)
- [技术栈](#-技术栈)
- [模块说明](#-模块说明)
- [快速开始](#-快速开始)
- [开发指南](#-开发指南)
- [许可证](#-许可证)

---

## 🎯 解决的问题

传统仓储自动化项目中，**WMS（仓储管理系统）** 与 **AGV（自动导引车）** 之间缺乏统一的调度编排层，导致：

| 问题 | 说明 |
|------|------|
| **紧耦合** | WMS 直接对接各厂商 AGV 的 RCS，换厂商需重写集成代码 |
| **任务编排僵化** | 入库/出库/移库/补货等流程混合编排，难以按场景灵活配置 |
| **库位并发冲突** | 多任务同时操作同一库位导致数据不一致，缺少资源锁机制 |
| **蓄单积压** | 高峰时段任务直接下发 RCS 导致系统过载，缺少缓冲队列 |
| **设备碎片化** | 每台 PLC/Modbus/IO 设备需独立开发驱动，无统一物模型 |
| **工业协议多样** | S7、Modbus、自定义 TCP 协议需各自维护连接管理 |

**WCS Platform 作为中间编排层，将 WMS 的任务指令转化为 AGV 可执行步骤序列，同时统一管理底层 PLC 设备接入。**

---

## 🏗 架构设计

```
┌─────────────────────────────────────────────────┐
│                    WMS 系统                        │
│         入库单 / 出库单 / 移库 / 补货               │
└──────────────────┬──────────────────────────────┘
                   │ HTTP REST API
                   ▼
┌─────────────────────────────────────────────────┐
│              WCS Platform (端口 12000)            │
│                                                   │
│  ┌──────────┐  ┌──────────┐  ┌────────────────┐ │
│  │ WMS 协议层 │  │ RCS 协议层│  │ Dashboard/监控 │ │
│  └─────┬────┘  └─────┬────┘  └───────┬────────┘ │
│        │              │               │           │
│  ┌─────▼──────────────▼───────────────▼────────┐ │
│  │             编排调度引擎 (Orchestrator)        │ │
│  │  场景路由 → 策略链 → 步骤构建 → 任务下发      │ │
│  └─────┬──────────────┬───────────────┬────────┘ │
│        │              │               │           │
│  ┌─────▼────┐  ┌──────▼──────┐  ┌────▼────────┐ │
│  │ 蓄单池    │  │ 资源锁      │  │ AGV 任务队列 │ │
│  │ (缓冲)   │  │ (库位CAS)   │  │ (多巷道优先级)│ │
│  └──────────┘  └─────────────┘  └─────────────┘ │
│                                                   │
│  ┌─────────────────────────────────────────────┐ │
│  │            PLC 物联接入框架                    │ │
│  │  S7 / Modbus / IO / RFID  ·  四层物模型      │ │
│  │  规则引擎 · 可视化调试 · 虚拟仿真              │ │
│  └─────────────────────────────────────────────┘ │
└──────────────────┬──────────────────────────────┘
                   │ HTTP + TCP
                   ▼
┌─────────────────────────────────────────────────┐
│            RCS / 输送线 / 堆垛机 / RFID            │
│             AGV 车队 · PLC · 传感器                │
└─────────────────────────────────────────────────┘
```

### 分层架构（9 子模块）

```
wcs-app                → 业务应用层（REST API + 模拟器）
wcs-orchestration      → 编排调度引擎（待集成入 pom）
wcs-rule-engine        → 场景规则引擎（策略链）
wcs-accumulation-pool  → 蓄单池框架
wcs-resource-lock      → 库位资源锁
wcs-robot-task-queue   → 多 AGV 任务队列
wcs-reliable-callback  → 可靠回调框架
wcs-strategy-sdk       → 策略插件 SDK（SPI）
wcs-plc-starter        → PLC 物联接入框架
wcs-core               → 共享领域模型 + SPI + 工具
```

依赖方向：`accumulation-pool → orchestration → rule-engine → resource-lock / strategy-sdk`，`reliable-callback` 只依赖 `core`，无循环依赖。

---

## 🔄 核心流程

### 任务调度全景

```
WMS 下发入库/出库/移库/补货指令
       │
       ▼
  WmsController → WmsTaskService → TaskCommandService
       │
       ├──→ 蓄单池（积压时缓冲，按热力巷道加权排序）
       │         └──→ AccumulationTimer 定时释放 → TaskOrchestrator
       │
       └──→ 即时执行 → TaskOrchestrator
                         │
                    ┌────┴────┐
                    │         │
              场景路由    策略链(SPI)
                    │         │
                    └────┬────┘
                         │
                   位置锁 CAS
                    (resource-lock)
                         │
                   TaskPlanStore
                   内存+DB 双写
                         │
                   AgvTaskQueue
                 (巷道优先级调度)
                         │
                   StepExecutor
                 ┌─────┼─────┐
                 │     │     │
           Validate Lock Dispatch
                 │     │     │
           ┌──────┴─────┴─────┴──────┐
           │     等待 RCS 回调        │
           └──────────┬──────────────┘
                      │
                 WmsCallbackService → 通知 WMS
```

### 5 阶段步骤执行

每个任务步骤由 `StepExecutor` 执行为 5 个阶段：

1. **Validate** — 前置校验（库位状态、设备可达性）
2. **Lock** — CAS 库位锁定（`PositionService.preventiveLock`）
3. **Dispatch** — 下发 RCS（注入 AGV 车型标签，由 RCS 自主选车）
4. **Wait** — 异步等待 RCS 回调和 AGV 空闲信号
5. **Callback** — 状态更新 + 库位解锁 + WMS 通知

### 取消任务

`WmsTaskService.cancelTask` → 蓄单池移除 / 步骤取消失败判定（步骤 1 未取货或全 PENDING 可取消）→ `StepExecutor.cancelExecutingStep(RCS)` → `AgvTaskQueue.removeByTaskNo` → `PositionService.rollbackPositionsByTaskNo` → `TaskPlanStore.cancelPlan`

---

## ✨ 功能特性

### 任务编排
- **场景配置化路由**：通过 `t_scene_config` 配置编排策略（入库/出库/移库/补货/VACATE），支持多场景切换
- **策略链 SPI**：通过 `CustomStrategy` 扩展接口自定义编排步长，提供 `strategy-template` 独立模板工程
- **蓄单池缓冲**：高峰任务积压时自动缓冲，按热力巷道权重排序，定时释放
- **腾位兜底**：目标库位无空位时，自动生成 VACATE 任务挪出障碍托盘

### AGV 调度
- **多 AGV 编队**：支持潜伏式（LATENT）和叉车式（CARRY）等车型标签，RCS 按标签自主派车
- **巷道优先队列**：按巷道维度管理待执行任务，防止单巷道阻塞
- **AGV 并发控制**：信号量限流，避免 RCS 过载
- **RCS 协议适配**：提供 `AgvDriver` SPI，默认实现 HTTP 驱动对接通用 RCS

### 库位管理
- **CAS 资源锁**：悲观锁 + 状态机（FREE → LOCKED → HAS_RACK/HAS_RACK_GOODS），防止并发冲突
- **位置回滚**：任务失败时自动回滚已锁定库位
- **库位分区**：支持 `t_zone_type` 区域类型（存储区/入库缓冲区/出库缓冲区等）

### PLC 物联接入
- **四层物模型**：Device（设备）→ Channel（通道）→ Variable（变量）→ Rule（规则）
- **多协议支持**：S7（西门子）、Modbus TCP、通用 TCP IO、RFID 读写器
- **规则引擎**：条件触发（表达式引擎）+ 动作执行（写变量/Webhook/API 回调）
- **可视化调试**：ECharts 阶梯图展示触发历史，支持手动重试失败动作
- **虚拟仿真**：`VirtualPlcServer` 模拟 PLC 信号，开发无需真实硬件

### 可靠性与可观测
- **可靠回调**：WMS 通知落库 + 定时重试（30s/60s/120s 退避，3 次上限）
- **操作审计**：`t_audit_log` 记录所有关键操作
- **API 日志**：`t_api_log` 记录接口调用详情
- **编排轨迹**：`OrchestrationTraceStore` 记录编排决策链

---

## 🛠 技术栈

### 后端

| 组件 | 版本 | 许可证 |
|------|------|--------|
| Java | 17 (1.8 兼容) | — |
| Spring Boot | 3.5.16 | Apache 2.0 |
| MyBatis-Plus | 3.5.13 | Apache 2.0 |
| MySQL Connector/J | 8.0.33 | GPLv2 + FOSS Exception |
| Hutool | 5.8.47 | MulanPSL-2.0 |
| Apache POI | 5.2.5 | Apache 2.0 |
| s7connector | 2.1 | Apache 2.0 |
| iot-communication | 1.5.3 | MIT |

### 前端

| 组件 | 版本 |
|------|------|
| Vue 3 | ^3.5 |
| TypeScript | ~5.7 |
| Vite | ^5.4 |
| Three.js | 3D 场景可视化 |
| ECharts | 图表展示 |
| Lucide | 图标库 |

### 运行环境

- **MySQL 8.0+**
- **Node.js 18+**（前端构建）

---

## 📦 模块说明

| 模块 | 职责 | 关键类 |
|------|------|--------|
| **wcs-core** | 共享领域模型、SPI 定义、常量、工具 | `Entity`, `Mapper`, `AgvDriver`, `PositionService`, `HttpClientUtils` |
| **wcs-reliable-callback** | 出站通知落库 + 退避重试 | `ReliableCallbackService` |
| **wcs-robot-task-queue** | 多 AGV 任务队列 + 巷道优先级调度 | `AgvTaskQueue` |
| **wcs-accumulation-pool** | 蓄单池框架（缓冲 + 热力排序 + 定时释放） | `OrderPoolService`, `OrderPoolOrchestrator` |
| **wcs-resource-lock** | 库位 CAS 锁 + 状态机、位置回滚 | `PositionService` |
| **wcs-rule-engine** | 场景路由 + 策略链 + 步骤构建 | `TaskOrchestrator`, `OrchestrationStrategy` |
| **wcs-strategy-sdk** | 自定义策略 SPI + 编排上下文 | `CustomStrategy`, `OrchestrationContext` |
| **wcs-plc-starter** | PLC 物联框架（4 层物模型 + 多协议 + 规则引擎 + 仿真） | `PlcPollEngine`, `PlcRuleEngine`, `VirtualPlcServer` |
| **wcs-orchestration**（即将集成） | 编排调度引擎提取层 | `TaskOrchestrator`, `StepExecutor`, `TaskPlanStore` |
| **wcs-app** | 业务应用主模块：REST API、WMS/RCS 协议层、模拟器、AOP、配置 | `WmsController`, `RcsController`, `DashboardController` |

---

## 🚀 快速开始

### 前提条件

- JDK 17+
- Maven 3.6+
- MySQL 8.0+
- Node.js 18+（前端构建）

### 1. 克隆与构建

```bash
git clone <your-repo-url>
cd wcs-platform

# 后端编译
mvn clean package -DskipTests

# 前端构建
cd wcs-desktop
npm install
npm run build
```

### 2. 配置数据库

```yaml
# wcs-app/src/main/resources/application.yml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wcs_platform?useSSL=false&serverTimezone=Asia/Shanghai
    username: root
    password: your_password
```

### 3. 启动服务

```bash
# 启动后端
java -jar wcs-app/target/wcs-app.jar

# 启动前端（开发模式）
cd wcs-desktop
npm run dev
```

### 4. 访问系统

- 前端页面：`http://localhost:5177`
- 后端 API：`http://localhost:12000`
- 模拟器模式：`--spring.profiles.active=simulator` 启动内置 AGV + PLC 仿真

> **提示**：模拟器模式无需真实 AGV 和 PLC，开箱可体验完整调度流程。

---

## 🧪 开发指南

### 扩展自定义策略

1. 克隆 `strategy-template` 模板工程
2. 实现 `CustomStrategy` 接口
3. 打包为 JAR 放置于 `plugins/` 目录
4. 在 `t_custom_strategy` 表中注册后生效

### 扩展 PLC 协议

实现 `PlcDriver` 接口，注册到 `PlcDriverRegistry`，遵循四层物模型即可接入新协议设备。

### 扩展 AGV 驱动

实现 `AgvDriver` SPI，配置 `wcs.agv.driver` 切换驱动实现。

### 测试

```bash
mvn test                                   # 全部测试
mvn test -pl wcs-plc-starter -am           # 仅 PLC 模块测试
```

当前测试覆盖（~44 个测试类）：
- PLC 规则引擎测试（`PlcRuleEngineTest`, `PlcRuleServiceTest`）
- 编排回退测试（`TaskOrchestratorFallbackTest`）
- 步骤执行器测试（`StepExecutorTest`, `StepExecutorRuntimeTest`）
- 蓄单池测试（`OrderPoolOrchestratorTest`）
- 资源锁、Oracle HotSpot 策略内存测试等

---

## 🤝 贡献指南

欢迎提交 Issue 和 Pull Request。参与开发前请先阅读项目架构文档了解模块边界。

### 分支策略
- `master` — 稳定发布分支
- `develop` — 开发集成分支
- `feature/*` — 功能分支

---

## 📄 许可证

本项目采用 **MIT License**。

```
MIT License

Copyright (c) 2024-2026 WCS Platform

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files...
```

> **依赖声明**：本项目使用了 MySQL Connector/J（GPLv2 + Universal FOSS Exception）、Hutool（MulanPSL-2.0）、s7connector（Apache 2.0）、iot-communication（MIT）等第三方组件，使用本软件时请遵守各组件对应的许可证条款。