# WCS Platform - 智能仓储控制系统

> 衡枢 HelmNex · 众仓 ZCNEST

WCS（Warehouse Control System）任务编排调度系统，连接 WMS 与 AGV 的核心编排层。

## 系统架构

WCS 采用「分层 + 模块化」设计：上游 WMS 下达任务，经 **蓄单池** 聚合 → **规则引擎** 编排 → **资源锁** 保护 → **AGV 队列** 驱动 RCS/AGV 执行；任务状态通过 **可靠回调** 反哺 WMS，形成完整闭环。所有模块依赖 `wcs-core` 共享领域模型，`wcs-app` 为宿主应用组装各模块。

### 架构总览

```mermaid
flowchart TB
    classDef ext fill:#fdecea,stroke:#e53935,color:#263238,stroke-width:2px
    classDef web fill:#e3f2fd,stroke:#1e88e5,color:#263238,stroke-width:2px
    classDef app fill:#e0f7fa,stroke:#00acc1,color:#263238,stroke-width:2px
    classDef biz fill:#fff8e1,stroke:#fbc02d,color:#263238,stroke-width:2px
    classDef base fill:#ede7f6,stroke:#7e57c2,color:#263238,stroke-width:2px
    classDef dev fill:#e8f5e9,stroke:#43a047,color:#263238,stroke-width:2px
    classDef db fill:#eceff1,stroke:#546e7a,color:#263238,stroke-width:2px

    subgraph layer1["外部系统"]
        WMS["WMS 仓储管理系统<br/>任务下发 / 状态订阅"]
        RCS["RCS 机器人调度系统"]
        AGV["AGV 车队<br/>潜伏车 / 搬运车"]
        PLC_DEV["PLC 设备<br/>输送线 / 提升机"]
    end

    subgraph layer2["展示层"]
        UI["wcs-desktop（Vue3 + TS）<br/>库位网格 · 任务监控 · 设备管理"]
    end

    subgraph layer3["应用层 wcs-app"]
        REST["REST 控制器<br/>Wms / Rcs / OpsTask / Dashboard"]
        SIM["仿真模拟器<br/>VirtualAgvDriver"]
        AOP["AOP 切面<br/>接口日志 · 审计日志"]
    end

    subgraph layer4["业务编排层"]
        POOL["蓄单池 wcs-accumulation-pool<br/>订单蓄积 · 巷道调度 · 批量编排"]
        ORCH["核心编排 wcs-orchestration<br/>TaskOrchestrator · StepExecutor · 自动补货"]
        RULE["规则引擎 wcs-rule-engine<br/>场景路由 · 策略链 · 步骤构建"]
        SDK["策略SDK wcs-strategy-sdk<br/>策略SPI · Jar插件扩展"]
    end

    subgraph layer5["基础能力层"]
        LOCK["资源锁 wcs-resource-lock<br/>库位CAS锁 · 预锁状态机"]
        QUEUE["AGV队列 wcs-robot-task-queue<br/>巷道优先 · 并发控制"]
        CB["可靠回调 wcs-reliable-callback<br/>落库 · 重试 · 指数退避"]
        CORE["wcs-core<br/>实体 · Mapper · SPI · 常量"]
    end

    subgraph layer6["设备接入层"]
        PLC["PLC接入 wcs-plc-starter<br/>S7 / Modbus / 告警引擎"]
    end

    subgraph layer7["数据层"]
        DB[("MySQL 8.0 / SQLite")]
    end

    WMS -- "入库/出库/移库任务" --> REST
    UI -- "HTTP/JSON" --> REST
    REST -- "订单入池" --> POOL
    REST -- "即时编排/手动触发" --> ORCH
    POOL -- "批量取单" --> ORCH
    ORCH -- "查询场景/策略" --> RULE
    RULE -- "构建步骤" --> SDK
    SDK -- "CAS预锁库位" --> LOCK
    ORCH -- "提交任务" --> QUEUE
    QUEUE -- "下发指令" --> RCS
    RCS -- "状态回报" --> AGV
    ORCH -- "任务完成" --> CB
    CB -- "at-least-once 回调" --> WMS
    REST -- "PLC指令" --> PLC
    PLC -- "读写点位" --> PLC_DEV
    SIM -- "模拟调度" --> RCS
    CORE -.-> POOL
    CORE -.-> ORCH
    CORE -.-> RULE
    CORE -.-> SDK
    CORE -.-> LOCK
    CORE -.-> QUEUE
    CORE -.-> CB
    CORE -.-> PLC
    DB -. "持久化" .-> REST
    DB -. "持久化" .-> POOL
    DB -. "持久化" .-> ORCH
    DB -. "持久化" .-> CB

    class WMS,RCS,AGV,PLC_DEV ext
    class UI web
    class REST,SIM,AOP app
    class POOL,ORCH,RULE,SDK biz
    class LOCK,QUEUE,CB,CORE base
    class PLC dev
    class DB db
```

### 模块依赖

模块间遵循单向依赖，无循环引用：`wcs-app` 组装全部业务模块，`wcs-core` 被所有模块共享，`wcs-resource-lock` 为资源底层被上层逐步依赖。

```mermaid
graph LR
    classDef c fill:#ede7f6,stroke:#7e57c2,color:#263238,stroke-width:2px
    classDef h fill:#fff8e1,stroke:#fbc02d,color:#263238,stroke-width:2px

    CORE["wcs-core"]
    RES["wcs-resource-lock"]
    SDK["wcs-strategy-sdk"]
    RULE["wcs-rule-engine"]
    QUEUE["wcs-robot-task-queue"]
    CALLBACK["wcs-reliable-callback"]
    ORCH["wcs-orchestration"]
    POOL["wcs-accumulation-pool"]
    PLC["wcs-plc-starter"]
    APP["wcs-app"]
    DESK["wcs-desktop"]

    RES --> CORE
    SDK --> RES
    SDK --> CORE
    RULE --> RES
    RULE --> SDK
    RULE --> CORE
    QUEUE --> CORE
    CALLBACK --> CORE
    ORCH --> QUEUE
    ORCH --> RULE
    ORCH --> RES
    ORCH --> SDK
    ORCH --> CORE
    POOL --> ORCH
    POOL --> CORE
    PLC --> CORE
    APP --> POOL
    APP --> ORCH
    APP --> RULE
    APP --> QUEUE
    APP --> CALLBACK
    APP --> RES
    APP --> PLC
    APP --> SDK
    APP --> CORE
    DESK -. "HTTP/REST" .-> APP

    class CORE,RES,SDK,RULE,QUEUE,CALLBACK,PLC c
    class ORCH,POOL,APP h
```

### 核心业务时序

以「WMS 下发入库任务」为例，展示任务从入池到执行的完整链路：

```mermaid
sequenceDiagram
    participant WMS as WMS
    participant API as REST API
    participant POOL as 蓄单池
    participant ORCH as 编排器
    participant LOCK as 资源锁
    participant QUEUE as AGV队列
    participant RCS as RCS/AGV
    participant CB as 可靠回调

    WMS->>API: 下发任务（入库/出库/移库）
    API->>POOL: 订单入池（按巷道分组）
    Note over POOL: 倒计时结束，触发批量编排
    POOL->>ORCH: 按巷道优先级批量取单
    ORCH->>LOCK: CAS 预锁库位
    ORCH->>ORCH: 场景策略链构建任务步骤
    ORCH->>QUEUE: 提交任务步骤
    QUEUE->>RCS: 下发 AGV 指令
    RCS-->>QUEUE: 步骤完成回调
    QUEUE->>ORCH: 步骤执行完成，推进下一步
    ORCH->>LOCK: 释放库位锁
    ORCH->>CB: 登记任务完成状态
    CB-->>WMS: 可靠回调（失败自动重试）
```

### 架构分层

| 层级 | 模块 | 核心职责 |
|------|------|----------|
| 展示层 | `wcs-desktop` | 库位网格 3D 可视化、任务监控、设备管理、场景配置 |
| 应用层 | `wcs-app` | REST API 协议层（WMS/RCS 对接）、AOP 日志审计、仿真模拟器 |
| 业务编排层 | `wcs-accumulation-pool`、`wcs-orchestration`、`wcs-rule-engine`、`wcs-strategy-sdk` | 订单蓄积与巷道调度、任务编排与步骤执行、场景路由与策略链、策略扩展 SDK |
| 基础能力层 | `wcs-resource-lock`、`wcs-robot-task-queue`、`wcs-reliable-callback`、`wcs-core` | 库位 CAS 锁、多 AGV 队列调度、出站可靠回调、共享领域模型 |
| 设备接入层 | `wcs-plc-starter` | PLC 四层物模型、S7/Modbus 协议驱动、告警引擎（可独立复用） |
| 数据层 | MySQL 8.0 / SQLite（嵌入） | 任务计划、订单池、库位、场景配置、日志持久化 |

## 模块说明

| 模块 | 职责 | 说明 |
|------|------|------|
| **wcs-core** | 核心定义 | 实体、Mapper、SPI接口、常量、工具类 |
| **wcs-resource-lock** | 资源锁 | 库位CAS锁引擎、位置管理、库区类型配置 |
| **wcs-rule-engine** | 规则引擎 | 编排策略、场景配置、巷道接驳位、自定义策略 |
| **wcs-strategy-sdk** | 策略SDK | 策略接口定义、步骤构建器、编排上下文 |
| **wcs-robot-task-queue** | AGV队列 | AGV任务队列、并发控制、巷道优先调度 |
| **wcs-orchestration** | 核心编排 | 任务编排器、步骤执行器、任务计划存储、自动补货 |
| **wcs-accumulation-pool** | 蓄单池 | 订单蓄积、批量编排、巷道调度、场景运行时同步 |
| **wcs-reliable-callback** | 可靠回调 | WMS状态回调、幂等重试、失败恢复 |
| **wcs-plc-starter** | PLC设备 | S7/Modbus协议、设备管理、变量轮询、告警引擎 |
| **wcs-app** | 应用层 | WMS/RCS协议层、控制器、模拟器、宿主配置 |
| **wcs-desktop** | 前端 | Vue 3 + TypeScript，库位网格、任务监控、设备管理 |

## 业务功能

### 1. 任务编排

| 功能 | 说明 |
|------|------|
| 入库任务 | 接驳位 → 存储位（潜伏AGV + 搬运AGV协作） |
| 出库任务 | 存储位 → 出库缓存区 |
| 移库任务 | 存储位 → 存储位 |
| 跨区补空架 | 出库缓存区/接驳位 → 入库缓存区 |
| 自动补空架 | 定时检测入库缓存区空架数量，低于阈值自动生成补空架任务 |
| 腾位任务 | 出库缓存区满时，自动将空架移到接驳位 |

### 2. 蓄单池

| 功能 | 说明 |
|------|------|
| 订单蓄积 | WMS订单入池，按巷道分组存储 |
| 倒计时编排 | 蓄积时间结束后，批量编排同巷道订单 |
| 巷道优先 | 优先编排订单数最多的巷道 |
| 巷道预热 | 当前巷道只剩最后一步时，提前编排下一巷道订单 |
| 超时保护 | 单巷道等待超时强制切换 |

### 3. AGV调度

| 功能 | 说明 |
|------|------|
| 双车协作 | 潜伏AGV（取货架）+ 搬运AGV（搬运货物） |
| 并发控制 | 防止多AGV同时操作同一库位 |
| 巷道优先 | 支持按巷道优先调度AGV |
| 任务队列 | 支持按AGV类型分队列调度 |

### 4. 库位管理

| 功能 | 说明 |
|------|------|
| 库位网格 | 三维网格可视化展示库位状态 |
| 批量生成 | 支持按巷道/排/列/层批量生成库位 |
| 状态管理 | 空闲/空架/有货/锁定四种状态 |
| 区域类型 | 入库缓存区/出库缓存区/存储区/接驳位 |
| CAS锁 | 基于CAS的库位锁定机制，保证并发安全 |

### 5. 设备管理（PLC）

| 功能 | 说明 |
|------|------|
| 协议支持 | S7协议、Modbus TCP、Modbus IO |
| 设备台账 | PLC设备配置管理 |
| 变量点表 | 寄存器与点位映射 |
| 实时轮询 | 定时读取PLC变量值 |
| 告警引擎 | 阈值告警、联动规则 |
| IO监控 | 实时点位信号监控 |

### 6. 场景配置

| 功能 | 说明 |
|------|------|
| 多场景支持 | 支持多个业务场景配置 |
| 策略链 | 每种任务类型可配置多个编排策略 |
| 动态切换 | 支持运行时切换场景配置 |
| 热更新 | 配置修改后立即生效 |

### 7. WMS对接

| 功能 | 说明 |
|------|------|
| 任务接收 | 接收入库/出库/移库任务 |
| 状态回调 | 任务状态变更时回调WMS |
| 可靠回调 | 幂等重试，保证回调成功 |
| 接口日志 | 记录所有接口调用日志 |

## 技术栈

### 后端

| 技术 | 版本 | 说明 |
|------|------|------|
| Java | 1.8 | 主要开发语言 |
| Spring Boot | 2.7.18 | 应用框架 |
| MyBatis Plus | 3.5.3.1 | ORM框架 |
| Hutool | 5.6.2 | 工具库 |
| MySQL | 8.0.33 | 关系型数据库 |
| iot-communication | 1.5.3 | PLC通信库 |

### 前端

| 技术 | 版本 | 说明 |
|------|------|------|
| Vue | 3.4.38 | 前端框架 |
| TypeScript | 5.5.4 | 类型安全 |
| Three.js | 0.185.1 | 3D数字孪生 |
| ECharts | 6.1.0 | 图表库 |
| Lucide | 0.439.0 | 图标库 |

## 快速开始

### 环境要求

- JDK 1.8+
- Maven 3.6+
- MySQL 8.0+
- Node.js 16+（前端开发）

### 后端启动

```bash
# 1. 克隆项目
git clone <repository-url>

# 2. 编译打包
mvn clean package -DskipTests

# 3. 启动应用
java -jar wcs-app/target/wcs-app.jar
```

### 前端开发

```bash
# 1. 进入前端目录
cd wcs-desktop

# 2. 安装依赖
npm install

# 3. 启动开发服务器
npm run dev
```

## 项目结构

```
wcs-platform/
├── wcs-core/                    # 核心定义
│   └── src/main/java/com/warehouse/wcs/
│       ├── constant/            # 常量定义
│       ├── entity/              # 数据库实体
│       ├── mapper/              # MyBatis Mapper
│       ├── model/               # 领域模型
│       ├── spi/                 # SPI接口定义
│       └── utils/               # 工具类
│
├── wcs-resource-lock/           # 资源锁
│   └── src/main/java/com/warehouse/wcs/service/
│       ├── config/              # 库区类型配置
│       └── position/            # 库位管理、CAS锁
│
├── wcs-rule-engine/             # 规则引擎
│   └── src/main/java/com/warehouse/wcs/service/
│       ├── config/              # 场景配置、巷道接驳位
│       └── orchestration/       # 编排策略、策略链工厂
│
├── wcs-strategy-sdk/            # 策略SDK
│   └── src/main/java/com/warehouse/wcs/
│       ├── service/orchestration/  # 策略接口、步骤构建器
│       └── strategy/sdk/          # 策略能力定义
│
├── wcs-robot-task-queue/        # AGV任务队列
│   └── src/main/java/com/warehouse/wcs/queue/
│       └── AgvTaskQueue.java    # AGV队列、并发控制
│
├── wcs-orchestration/           # 核心编排
│   └── src/main/java/com/warehouse/wcs/service/
│       ├── orchestration/       # 任务编排器、编排追踪
│       ├── replenish/           # 自动补货调度器
│       ├── setup/               # 初始化服务
│       └── task/                # 步骤执行器、任务计划存储
│
├── wcs-accumulation-pool/       # 蓄单池
│   └── src/main/java/com/warehouse/wcs/service/
│       ├── orchestration/       # 蓄单池编排调度器
│       └── pool/                # 订单池、计时器、通道管理
│
├── wcs-reliable-callback/       # 可靠回调
│   └── src/main/java/com/warehouse/wcs/
│       ├── callback/            # 回调服务、重试调度
│       └── entity/              # 回调记录实体
│
├── wcs-plc-starter/             # PLC设备
│   └── src/main/java/com/warehouse/wcs/plc/
│       ├── controller/          # 设备管理接口
│       ├── core/                # 设备驱动核心
│       ├── engine/              # 规则引擎
│       ├── modbus/              # Modbus协议
│       └── s7/                  # S7协议
│
├── wcs-app/                     # 应用层
│   └── src/main/java/com/warehouse/wcs/
│       ├── agv/                 # AGV驱动实现
│       ├── aspect/              # AOP切面（日志、审计）
│       ├── config/              # 应用配置
│       ├── controller/          # REST控制器
│       ├── dto/                 # 数据传输对象
│       ├── service/             # 业务服务
│       └── simulator/           # 仿真模拟器
│
├── wcs-desktop/                 # 前端应用
│   └── src/
│       ├── api/                 # API接口定义
│       ├── components/          # 公共组件
│       ├── composables/         # 组合式函数
│       ├── views/               # 页面视图
│       └── types/               # TypeScript类型定义
│
├── sql/                         # 数据库脚本
├── docs/                        # 项目文档
└── pom.xml                      # Maven父工程配置
```

## 接口说明

### WMS接口

| 接口 | 方法 | 说明 |
|------|------|------|
| `/api/wms/tasks/inbound` | POST | 接收入库任务 |
| `/api/wms/tasks/outbound` | POST | 接收出库任务 |
| `/api/wms/tasks/move` | POST | 接收移库任务 |
| `/api/wms/tasks/cancel` | POST | 取消任务 |
| `/api/wms/positions/bind-rack` | POST | 空架绑定库位 |
| `/api/wms/positions/bind-pallet` | POST | 托盘绑定空架 |
| `/api/wms/positions/unbind-rack` | POST | 空架解绑库位 |
| `/api/wms/positions/unbind-pallet` | POST | 托盘解绑空架 |

### RCS接口

| 接口 | 方法 | 说明 |
|------|------|------|
| `/api/rcs/callback` | POST | AGV任务状态回调 |

### 运维接口

| 接口 | 方法 | 说明 |
|------|------|------|
| `/api/dashboard/*` | GET/POST | 仪表盘数据 |
| `/api/scene/*` | GET/POST | 场景配置管理 |
| `/api/setup/*` | GET/POST | 系统初始化 |

## 配置说明

### 核心配置

```yaml
wcs:
  # 蓄单池配置
  accumulation-seconds: 300        # 蓄积时间（秒）
  max-active-channels: 1           # 最大活跃通道数
  
  # 自动补货配置
  replenish-threshold: 2           # 补货阈值
  replenish-interval-sec: 30       # 检测间隔（秒）
  replenish-auto-start: false      # 是否自动启动
  
  # AGV配置
  agv:
    enabled: true                  # 是否启用AGV
    rcs-url: http://localhost:8080 # RCS服务地址
    
  # PLC配置
  plc:
    enabled: false                 # 是否启用PLC
```

## 开发指南

### 添加新的编排策略

1. 实现 `OrchestrationStrategy` 接口
2. 在 `StrategyChainFactory` 中注册策略
3. 在场景配置中添加策略到策略链

### 添加新的任务类型

1. 在 `TaskType` 枚举中添加新类型
2. 实现对应的编排策略
3. 在 `WmsController` 中添加接口
4. 在 `WmsTaskService` 中添加处理逻辑

### 添加新的PLC协议

1. 实现 `PlcDriver` 接口
2. 在 `DriverRegistry` 中注册驱动
3. 在设备管理界面添加协议选项

## 常见问题

### Q: 如何切换场景配置？

A: 在前端「场景配置」页面，选择目标场景，点击「激活」按钮。

### Q: 如何手动触发蓄单池编排？

A: 在前端「蓄单池」页面，点击「手动触发编排」按钮。

### Q: 如何查看任务执行历史？

A: 在前端「任务历史」页面，可以按时间范围、任务类型、状态筛选查询。

### Q: 如何配置WMS回调地址？

A: 在 `application.yml` 中配置 `wcs.callback.url` 参数。

## 版本历史

- **v3.0.0** - 模块化重构，功能下沉到各专业模块
- **v2.0.0** - 新增蓄单池、场景配置、自动补货
- **v1.0.0** - 初始版本，基础任务编排功能

## 许可证

内部项目，仅供参考学习。

---

**众仓 (ZCNEST)** · **衡枢 HelmNex**
