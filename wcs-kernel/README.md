# WCS Kernel

WCS 内核框架。该目录接管原 `wcs-components` 的构建入口，把内核拆成四层：

```text
wcs-kernel
├── wcs-kernel-api                  # 模型 / 枚举 / SPI / 事件（无 MyBatis、无 Web）
├── wcs-kernel-jdbc                 # 实体 / Mapper / MySQL 序列（可替换适配层）
├── wcs-kernel-domain               # 编排 / 规则 / 锁 / 队列 / 蓄单池 / 可靠回调
└── wcs-kernel-spring-boot-starter  # 自动装配、默认 SPI、指标与健康检查
```

边界：

- 内核 API 不依赖 MyBatis、Web、数据库驱动，提供 `PositionPort`、`DirectionDefinition`、`RobotTagResolver`、`LocationCodeMappingProvider` 等端口/SPI。
- JDBC 适配层承载原有表和 Mapper，并让数据库方向字典实现 `DirectionDefinition`。
- Domain 承载原有业务能力，规划器与执行器已改为依赖 `PositionPort`、`TaskPlanStorePort` 等端口，不再直接依赖实体/Mapper 或 JDBC 模块。
- 任务接收规则也在 Domain：`TaskEntryService`（方向判定 + LIFO 路由）、`TaskDirectionResolver`、`TaskCreateService`、`OpsTaskRouter`；宿主只需提供 `PositionPort` 与可选 `SceneConfigProvider`。
- `wcs-kernel-spring-boot-starter` 统一装配 `StepBuilder` 实例与默认 SPI Bean，宿主不再需要在应用层写静态接线代码。
- Controller、鉴权、审计页面、仿真、桌面控制台仍留在 `wcs-app`，且应用层的 WMS/运营入口只是薄壳适配。
- PLC 协议在独立 `wcs-plc-starter`，仅依赖内核 API；SSE 推送保留为独立可选模块 `wcs-sse`。

## 模块开关与可替换性

各模块通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
自动装配，引入依赖即生效；`@EnableWcs` 只是聚合标记，**不含布尔开关**。关闭某个模块一律用配置项：

| 模块 | 开关（默认 `true`） |
|---|---|
| 核心编排 | `wcs.kernel.orchestration.enabled` |
| 多 AGV 任务队列 | `wcs.kernel.robot-task-queue.enabled` |
| 库位资源锁 | `wcs.kernel.resource-lock.enabled` |
| 任务流规则引擎 | `wcs.kernel.rule-engine.enabled` |
| 蓄单池 | `wcs.kernel.accumulation-pool.enabled` |
| 可靠回调 | `wcs.kernel.reliable-callback.enabled` |
| JDBC 适配层 | `wcs.kernel.jdbc.enabled` |
| 库结构迁移（Flyway） | `wcs.kernel.migration.enabled`（仅在宿主引入 flyway 时生效） |
| PLC 工业接入 | `wcs.plc.enabled`（默认 `false`） |

替换持久化实现：置 `wcs.kernel.jdbc.enabled=false`，宿主自行提供必需端口 Bean 即可，不需要从依赖里排除模块。

> 注意：若宿主在 `com.warehouse.wcs` 根包做 `@ComponentScan`（如 `wcs-app`），内核组件会被包扫描直接注册，
> 开关对这类宿主不生效。开关面向的是"只在自身业务包内扫描"的宿主——这也是内核给第三方复用的推荐形态。

## 配置项

所有运行期参数集中在 `WcsKernelProperties`（前缀 `wcs`，键名与历史 `@Value` 完全一致）：
`wcs.retry.*`、`wcs.gate.*`、`wcs.order-pool.*`、`wcs.unowned-lock-check.*`、`wcs.watchdog.*`、
`wcs.signal-link.*`、`wcs.aisle-priority.*`、`wcs.vehicle-lock.*`，以及历史的扁平键
`wcs.replenish-threshold` / `wcs.replenish-interval-sec` / `wcs.replenish-auto-start`。

## 观测

- 指标：`WcsKernelMetrics` 为门面，宿主引入 micrometer 时写入真实计量器，未引入时空转。
  已埋点：`wcs.queue.submit`、`wcs.queue.enqueue`、`wcs.queue.depth`（按品类）、`wcs.retry.scheduled`、`wcs.retry.executed`。
- 健康检查：宿主引入 actuator 时注册 `wcsKernel`，把"开关开着但 Bean 缺失"这类静默失配报为 `DOWN`。
- 线程：内核后台线程统一由 `WcsThreadFactory` 创建，名称前缀 `wcs-`，全部为守护线程，容器关闭时各自 `@PreDestroy` 收口。

## 库结构演进

存量库由 `scripts/sql/wcs-platform.sql` 初始化，接入 Flyway 后 `baselineOnMigrate` 会直接标记为 `V1`；
之后的变更新增 `V2__xxx.sql`、`V3__xxx.sql` 放在 `wcs-kernel-jdbc/src/main/resources/db/migration`。
存储过程/函数含 MySQL 客户端 `DELIMITER` 指令，Flyway 不支持，仍由全量脚本负责初始化。

## SPI 兼容与版本策略

### 端口分类

| 类别 | 约定 | 代表 |
|---|---|---|
| 必需端口 | 宿主必须提供实现 Bean；不提供则上下文启动失败 | `PositionPort`/`UnownedLockPort`、`TaskPlanStorePort`、`AgvDriver`、`SequenceService`、`AgvFleetProvider`、`VehicleClassStateProvider`、`AgvClassResolver`、`OrderPoolProvider`、`LocationLockProvider`、`ExceptionCommandPort`、`TaskStepRuntimePort` |
| 默认 SPI | Starter 以 `@Bean @ConditionalOnMissingBean` 提供默认实现，宿主声明同名类型 Bean 即覆盖 | `RobotTagResolver`、`DirectionRegistry`、`RetryPolicy`、`WcsKernelMetrics` |
| 可选 SPI | 内核经 `ObjectProvider` 获取，缺失时降级 | `SceneConfigProvider`、`RcsRouter`、`AisleDockProvider`、`OrchestrationGraphProvider`、`DispatchGuardProvider`、`DeviceOnlineProvider`、`PlcSignalBridge`、`TargetAllocatorSpi`、`LocationCodeMappingProvider` |
| 扩展点 | 以 `List<T>` 注入多个实现，新增实现不影响既有宿主 | `OrchestrationStrategy`、`StepRuntime`、`StepKindDescriptor` |

必需端口的接口只能定义在 `wcs-kernel-api` 或 `wcs-kernel-domain`；具体实现放在适配层
（`wcs-kernel-jdbc`）或宿主模块，`Domain` 不得出现实体/Mapper、`Class.forName` 字符串耦合。

### 兼容规则

- 版本号采用 `MAJOR.MINOR.PATCH`（当前 `3.0.0-SNAPSHOT`），四个内核模块与示例统一版本发布。
- **MAJOR**：删除或重命名端口方法、改变返回值语义、修改 Bean 名称/`wcs.*` 配置键、更换模块坐标；需提供迁移说明。
- **MINOR**：新增端口或可选 SPI、给接口增加 `default` 方法、新增自动配置；不得让现有宿主在没有新 Bean 时启动失败，新增必需端口必须同时给出默认实现。
- **PATCH**：缺陷修复与内部实现调整，不改变任何端口签名、Bean 名称、配置键和任务语义。
- 废弃流程：先标注 `@Deprecated` 并在本文档记录替代方案，至少保留一个 MINOR 版本；删除只在 MAJOR 发生。
- 默认 Bean 名以 `wcs` 前缀命名，避免与宿主业务 Bean 冲突；`wcs.*` 配置必须带默认值，未提供时行为等价于当前默认。
- 自动配置通过各模块 `AutoConfiguration.imports` 注册，一律带 `@ConditionalOnProperty` 开关，
  只允许登记本模块内的类，禁止 `Class.forName` / 字符串形式的类名条件。
- 内核不再使用静态全局钩子或静态注册表：`StepBuilder`、`DirectionRegistry` 均为实例 Bean，由构造器或装配层注入。
- 替换适配层：用 `wcs.kernel.jdbc.enabled=false` 关掉默认实现并自备必需端口；
  覆盖单个默认 SPI 时直接声明宿主 Bean；确需整体排除某个自动配置时才用 `spring.autoconfigure.exclude`。

构建与回归：

```bash
mvn -f pom.xml clean test
```
