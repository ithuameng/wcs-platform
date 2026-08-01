<p align="center">
  <img src="https://img.shields.io/badge/version-3.0.0--SNAPSHOT-blue" alt="version">
  <img src="https://img.shields.io/badge/JDK-1.8-orange" alt="JDK">
  <img src="https://img.shields.io/badge/Spring%20Boot-2.7.18-brightgreen" alt="Spring Boot">
  <img src="https://img.shields.io/badge/Vue-3.4-4FC08D?logo=vue.js" alt="Vue">
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql" alt="MySQL">
  <img src="https://img.shields.io/badge/License-Apache%202.0-yellow" alt="License">
</p>

<h1 align="center">🚀 WCS Platform</h1>
<h3 align="center">连接 WMS 与 AGV 的核心编排调度引擎</h3>

<p align="center">
  <strong>仓库控制系统 | 任务编排 | 多 AGV 调度 | 资源锁 | 规则引擎 | PLC 工业接入</strong>
</p>

---

## 📖 这是什么？

**WCS Platform** 是一套开源的仓库控制系统（Warehouse Control System），定位在 WMS（仓库管理系统）和 RCS（机器人调度系统）之间，负责将仓库业务任务翻译成设备可执行的指令。

简单来说：

> **WMS 说**："把 A 库位的 10 箱物料搬到 B 库位"
> **WCS 做**：找空闲 AGV → 排队调度 → 锁定库位 → 下发 PLC 指令 → 等待完成 → 通知 WMS

你不需要关心 AGV 怎么走、PLC 怎么通信、任务怎么排队——WCS Platform 全部帮你搞定。

---

## 🎯 能给你带来什么？

### 如果你是 **系统集成商 / 方案公司**

| 痛点 | WCS Platform 的解法 |
|------|-------------------|
| 😫 每个项目都要重新写 WMS ↔ AGV 对接 | ✅ **标准化 REST API**，一套接口对接所有上游 WMS |
| 😫 不同品牌 AGV 协议五花八门 | ✅ 通过 RCS 适配层统一调度，不绑定厂商 |
| 😫 巷道资源冲突、死锁问题难处理 | ✅ 内置 **CAS 资源锁** + 防饥饿调度，开箱即用 |
| 😫 客户要求 PLC 联动（输送线、提升机） | ✅ **S7 / Modbus 双协议** PLC 接入框架，配置化规则引擎 |
| 😫 实施周期长、回款慢 | ✅ Java 8 + Spring Boot，团队零门槛上手，**2 周可完成标准部署** |

### 如果你是 **甲方 IT / 工厂数字化负责人**

| 痛点 | WCS Platform 的解法 |
|------|-------------------|
| 😫 被 AGV 厂商锁定，二期扩容被动 | ✅ 开源可控，不绑定任何厂商 |
| 😫 系统黑盒，出了问题只能等厂商排期 | ✅ 全链路日志 + 运维面板 + 策略追踪，**自己就能排查** |
| 😫 业务变化快，重新开发周期长 | ✅ **场景配置化** + 可插拔策略 SDK，改规则不用改代码 |
| 😫 需要同时对接多套上位系统 | ✅ 双 UI（Web + 桌面端），支持 WMS/RCS 多实例 |

### 如果你是 **开发者 / 学习者**

| 你能学到 | 在 WCS Platform 中的体现 |
|---------|------------------------|
| 🧠 **多模块 Maven 工程架构** | 10 个模块，依赖链清晰：core → starter → engine → app |
| 🧠 **策略模式 + SPI 插件机制** | 策略 SDK，第三方 Jar 热加载 |
| 🧠 **CAS 乐观锁实战** | 库位资源锁，生产级并发控制 |
| 🧠 **状态机驱动编排** | 5 阶段任务执行器：校验 → 锁定 → 下发 → 等待 → 回调 |
| 🧠 **可靠回调框架** | 落库 + 定时扫描 + 指数退避重试 |
| 🧠 **IoT 工业协议** | S7 (西门子 PLC)、Modbus TCP |
| 🧠 **Vue 3 可视化大屏** | ECharts 实时看板 + 库位热力图 + 运维面板 |

---

## 🏗 系统架构

```
                          ┌─────────────────────┐
                          │   ERP / MES / WMS    │
                          │  (业务系统，上游)      │
                          └──────────┬──────────┘
                                     │ REST API
                                     ▼
┌────────────────────────────────────────────────────────────┐
│                     WCS Platform v3.0                       │
│                                                             │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌───────────┐  │
│  │ 蓄单池    │  │ 任务编排器 │  │AGV任务队列│  │ 规则引擎   │  │
│  │ 订单聚合   │─▶│ 策略链    │─▶│ 巷道调度   │◀─│ 场景路由   │  │
│  │ 热力加权   │  │ CAS预锁   │  │ 防饥饿    │  │ 策略链     │  │
│  └──────────┘  └──────────┘  └──────────┘  └───────────┘  │
│                                                             │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌───────────┐  │
│  │ 资源锁    │  │PLC接入层  │  │可靠回调   │  │ 策略SDK    │  │
│  │ CAS库位   │  │ S7/Modbus│  │ 重试+告警 │  │ 热加载Jar  │  │
│  └──────────┘  └──────────┘  └──────────┘  └───────────┘  │
└──────────────────────────┬─────────────────────────────────┘
                           │ 设备指令
                           ▼
          ┌────────────────┼────────────────┐
          ▼                ▼                 ▼
   ┌──────────┐    ┌──────────┐     ┌──────────┐
   │   RCS    │    │ PLC/输送线│     │ AGV 车队  │
   └──────────┘    └──────────┘     └──────────┘
```

---

## ✨ 核心功能

### 1. 任务编排引擎
- **双路径调度**：即时任务直发 + 蓄单池批量聚合，兼顾时效与效率
- **5 阶段执行器**：前置校验 → CAS 锁定 → 下发 RCS → 等待回调 → 回调处理
- **多场景配置化**：STANDARD / GLOBAL_DIRECT / LATENT_ONLY，数据库驱动切换
- **可视化策略追踪**：每一步用了哪个策略、什么结果，前端可回溯

### 2. 智能蓄单池
- 按巷道聚合订单，减少 AGV 空跑
- 热力巷道加权，热点库区动态调整优先级
- 单托合并，同巷道同批次合并搬运
- 可配置时间窗口，超时自动释放

### 3. 多 AGV 任务队列
- 按巷道优先级调度，避免跨区冲突
- 防饥饿算法，确保低优先级任务不被无限推迟
- 多 AGV 实例负载均衡
- 实时任务状态可监控

### 4. 库位资源锁
- 基于 CAS 的乐观锁机制，高并发下安全占用
- 预锁状态机：FREE → LOCKED → OCCUPIED → FREE
- 支持按巷道 / Zone 批量查找空闲库位

### 5. 规则引擎
- 场景路由：一个场景对应一条策略链
- 策略链：内置策略 + 自定义策略串联执行
- 步骤构建器：链式 API 定义任务流
- Provider SPI：与业务配置完全解耦

### 6. PLC 工业接入
- **S7 协议**：西门子 PLC 读写
- **Modbus TCP**：通用工业设备接入
- **四层物模型**：设备 → 功能块 → 变量 → 动作
- **规则引擎联动**：复合条件触发（如：`温度>30℃ AND 运行状态=ON → 启动风扇`）

### 7. 可靠回调
- 出站通知先落库，保证不丢
- 定时扫描重试，指数退避（1s → 2s → 4s → ...）
- 达到最大重试次数自动告警

### 8. 双 UI 界面

| 界面 | 技术栈 | 特点 |
|------|--------|------|
| **Web 管理端** | Vue 3 + TS + ECharts 6 | 运维看板、库位热力图、策略追踪、仿真实验室 |
| **桌面客户端** | JavaFX 17 | 暗黑 Cyberpunk 主题，工业现场工控机直连 |

### 9. 运维面板
- JVM 堆/非堆内存实时监控
- GC 次数与耗时
- DB 连接池状态（活跃/空闲/等待）
- Tomcat 线程池 + CPU 使用率
- 系统运行时长

---

## 🧩 模块结构

```
wcs-platform/
├── wcs-core                  # 共享领域模型层
│   ├── Entity / Mapper / DTO / Model
│   ├── 通用常量 / 枚举 / 异常
│   └── SPI 接口定义
│
├── wcs-strategy-sdk          # 策略开发 SDK（第三方引入此包即可开发自定义策略）
│
├── wcs-resource-lock         # 库位资源锁（CAS 乐观锁 + 预锁状态机）
├── wcs-robot-task-queue      # 多 AGV 任务队列（巷道调度 + 防饥饿）
├── wcs-accumulation-pool     # 蓄单池（订单聚合 + 热力加权）
├── wcs-rule-engine           # 规则引擎（场景路由 + 策略链 + 步骤构建器）
├── wcs-reliable-callback     # 可靠回调（落库 + 重试 + 告警）
├── wcs-plc-starter           # PLC 接入（S7 / Modbus + 物模型 + 规则联动）
│
├── wcs-app                   # 业务应用主模块
│   ├── REST API（161+ 端点）
│   ├── JavaFX GUI（11 个 Panel）
│   └── 任务编排 / WMS/RCS 适配
│
├── wcs-desktop               # Vue 3 Web 前端
│   ├── 10 个功能页面
│   ├── ECharts 实时数据大屏
│   └── 暗黑主题
│
└── strategy-template         # 第三方策略开发模板工程
```

---

## 🚀 快速开始

### 环境要求

| 组件 | 版本 |
|------|------|
| JDK | 1.8+ |
| Maven | 3.6+ |
| MySQL | 8.0+ |
| Node.js (前端) | 18+ |

### 1. 初始化数据库

```bash
# 创建数据库并导入初始 schema
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS \`wcs-platform\` DEFAULT CHARSET utf8mb4;"
mysql -u root -p wcs-platform < sql/wcs-platform.sql
```

### 2. 修改配置

编辑 `wcs-app/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wcs-platform?useSSL=false&serverTimezone=Asia/Shanghai
    username: root
    password: 你的密码
```

### 3. 启动后端

```bash
# 编译打包
mvn clean package -DskipTests

# 启动 REST API 模式（默认）
java -jar wcs-app/target/wcs-app-3.0.0-SNAPSHOT.jar

# 启动桌面 GUI 模式
java -jar wcs-app/target/wcs-app-3.0.0-SNAPSHOT.jar --gui

# 使用 SQLite 嵌入模式（无需 MySQL）
java -jar wcs-app/target/wcs-app-3.0.0-SNAPSHOT.jar --spring.profiles.active=embedded
```

后端启动后访问：`http://localhost:12000`

### 4. 启动前端（可选）

```bash
cd wcs-desktop
npm install
npm run dev
```

前端启动后访问：`http://localhost:5177`

### 5. 验证

```bash
# 检查健康状态
curl http://localhost:12000/actuator/health

# 查看系统指标
curl http://localhost:12000/actuator/metrics
```

---

## 📊 前端截图

> 以下为 wcs-desktop（Vue 3 Web 端）主要页面

| Dashboard 运维大屏 | 库位热力图 |
|:---:|:---:|
| KPI 卡片 + 实时吞吐 + 运维面板 | 库位状态可视化 + 巷道筛选 |

| 任务监控 | 策略追踪 |
|:---:|:---:|
| 实时任务状态 + 执行时间线 | 编排策略链可视化回溯 |

| 蓄单池 | 仿真实验室 |
|:---:|:---:|
| 订单聚合 + 巷道热力权重 | 无设备环境下的端到端模拟 |

---

## 📡 API 总览

### WMS 对接接口（`/api/wms`）

```
POST   /api/wms/task              # 下发任务
GET    /api/wms/task/{id}         # 查询任务状态
POST   /api/wms/task/cancel       # 取消任务
GET    /api/wms/position          # 查询库位状态
```

### 运维接口（`/api/ops`）

```
GET    /api/ops/positions         # 库位全量
GET    /api/ops/tasks             # 任务列表
GET    /api/ops/task/history      # 任务历史
GET    /api/ops/pooled-orders     # 蓄单池
GET    /api/ops/dashboard/cards   # 看板 KPI
```

### PLC 接口（`/api/plc`）

```
POST   /api/plc/read              # 读取 PLC 变量
POST   /api/plc/write             # 写入 PLC 变量
POST   /api/plc/rule/execute      # 执行规则
GET    /api/plc/alarm/list        # 告警列表
```

### 系统接口

```
GET    /actuator/health           # 健康检查
GET    /actuator/metrics          # 系统指标
GET    /actuator/info             # 应用信息
```

> 完整的 161+ 端点文档请参考 `docs/` 目录下的 HTML 接口文档。

---

## 🔧 场景配置示例

WCS Platform v3.1 支持数据库驱动的多场景配置，以下为 STANDARD 场景的编排流程：

```yaml
场景: STANDARD
策略链:
  1. LatentAssignStrategy       # 分配潜伏式 AGV 执行库内搬运
  2. CarryAssignStrategy        # 分配搬运式 AGV 执行跨区运输
  3. PriorityEvaluateStrategy   # 根据库位热力 + 订单时效计算优先级
  4. ResourceLockStrategy       # CAS 锁定目标库位
执行步骤:
  STEP_1: 潜伏 AGV 从起始位取货 → 放置到交接位
  STEP_2: 搬运 AGV 从交接位取货 → 运送到目标巷道
  STEP_3: 潜伏 AGV 从交接位取货 → 放置到目标库位
回调:
  - 每步完成后回调 WMS
  - 异常时立即告警 + 落库
```

---

## 🧪 自定义策略开发

只需引入 `wcs-strategy-sdk`，实现 `CustomStrategy` 接口即可：

```java
@StrategyMeta(
    name = "我的自定义策略",
    scene = "STANDARD",
    order = 100
)
public class MyCustomStrategy implements CustomStrategy {

    @Override
    public StrategyResult evaluate(StrategyContext ctx) {
        // 你的业务逻辑
        return StrategyResult.pass();
    }
}
```

打包成 Jar 放到 `strategies/` 目录，前端 **策略管理** 页面一键加载，无需重启。

---

## 📁 项目结构

```
wcs-platform/
├── pom.xml                          # 父 POM（统一依赖版本管理）
├── sql/                             # 数据库初始化脚本
├── docs/                            # 接口文档 & 用户手册
│   ├── WMS接口文档.html
│   ├── RCS接口文档.html
│   ├── 设备管理使用手册.html
│   └── wms-product-design.html      # WMS 产品设计规格书
├── strategy-template/               # 第三方策略开发模板
├── wcs-core/                        # 共享领域层
├── wcs-plc-starter/                 # PLC 工业接入
├── wcs-reliable-callback/           # 可靠回调
├── wcs-robot-task-queue/            # AGV 任务队列
├── wcs-accumulation-pool/           # 蓄单池
├── wcs-resource-lock/               # 资源锁
├── wcs-rule-engine/                 # 规则引擎
├── wcs-strategy-sdk/                # 策略 SDK
├── wcs-app/                         # 业务应用主模块
│   └── src/main/java/com/warehouse/wcs/
│       ├── controller/              # REST 控制器
│       ├── service/                 # 业务服务
│       │   ├── orchestration/       # 任务编排
│       │   └── task/                # 任务执行
│       ├── config/                  # 配置类
│       └── ui/                      # JavaFX GUI Panel
└── wcs-desktop/                     # Vue 3 前端
    └── src/
        ├── views/                   # 页面组件
        ├── api/                     # API 调用
        └── components/              # 通用组件
```

---

## 🤝 贡献指南

欢迎提交 Issue 和 Pull Request！

### 贡献方向

- 🐛 Bug 修复
- ✨ 新设备协议驱动（如 EtherCAT、OPC UA）
- 📝 文档完善
- 🧪 单元测试补充
- 🎨 前端 UI 优化
- 🔌 第三方 WMS/ERP 适配器

### 开发规范

```bash
# 代码格式化（后端）
mvn spotless:apply

# 运行测试
mvn test

# 前端 Lint
cd wcs-desktop && npm run lint
```

---

## 📄 License

Apache License 2.0 — 可自由使用、修改、商用。

---

## ⭐ Star History

如果这个项目对你有帮助，请给个 Star ⭐ 支持一下！

<p align="center">
  <sub>Built with ❤️ for the warehouse automation community</sub>
</p>
