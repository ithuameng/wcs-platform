# WCS Kernel

WCS 内核框架。该目录接管原 `wcs-components` 的构建入口，把内核拆成四层：

```text
wcs-kernel
├── wcs-kernel-api                  # 模型 / 枚举 / SPI / 事件（无 MyBatis、无 Web）
├── wcs-kernel-jdbc                 # 实体 / Mapper / MySQL 序列（可替换适配层）
├── wcs-kernel-domain               # 编排 / 规则 / 锁 / 队列 / 蓄单池 / 可靠回调
└── wcs-kernel-spring-boot-starter  # @EnableWcs 统一启用入口
```

边界：

- 内核 API 不依赖 MyBatis、Web、数据库驱动，提供 `PositionPort`、`DirectionDefinition`、`RobotTagResolver`、`LocationCodeMappingProvider` 等端口/SPI。
- JDBC 适配层承载原有表和 Mapper，并让数据库方向字典实现 `DirectionDefinition`。
- Domain 承载原有业务能力，规划器与执行器已改为依赖 `PositionPort`、`TaskPlanStorePort` 等端口，不再直接依赖实体/Mapper 或 JDBC 模块。
- 任务接收规则也在 Domain：`TaskEntryService`（方向判定 + LIFO 路由）、`TaskDirectionResolver`、`TaskCreateService`、`OpsTaskRouter`；宿主只需提供 `PositionPort` 与可选 `SceneConfigProvider`。
- `wcs-kernel-spring-boot-starter` 统一装配 `StepBuilder` 实例与默认 SPI Bean，宿主不再需要在应用层写静态接线代码。
- Controller、鉴权、审计页面、仿真、桌面控制台仍留在 `wcs-app`，且应用层的 WMS/运营入口只是薄壳适配。
- PLC 协议在独立 `wcs-plc-starter`，仅依赖内核 API；SSE 推送保留为独立可选模块 `wcs-sse`。

## 第二宿主接入示例

`wcs-second-host` 是一个与 `wcs-app` 无关的最小宿主：基础包为 `com.example.secondhost`，
只依赖 `wcs-kernel-spring-boot-starter` 并排除 `wcs-kernel-jdbc`，不引入 Web / `wcs-app`。
内核能力完全由 `AutoConfiguration.imports` 与 `@EnableWcs` 激活，宿主在
`HostKernelAdapters` 中提供端口实现并覆盖 `RobotTagResolver`。
`SecondHostIntegrationTest` 会真实启动 Spring 上下文，验证无 JDBC 适配层时内核仍可装配。

```bash
mvn -f pom.xml -pl wcs-second-host -am test
```

## SPI 兼容与版本策略

### 端口分类

| 类别 | 约定 | 代表 |
|---|---|---|
| 必需端口 | 宿主必须提供实现 Bean；不提供则上下文启动失败 | `PositionPort`/`UnownedLockPort`、`TaskPlanStorePort`、`AgvDriver`、`SequenceService`、`AgvFleetProvider`、`VehicleClassStateProvider`、`AgvClassResolver`、`OrderPoolProvider`、`LocationLockProvider`、`ExceptionCommandPort`、`TaskStepRuntimePort` |
| 默认 SPI | Starter 以 `@Bean @ConditionalOnMissingBean` 提供默认实现，宿主声明同名类型 Bean 即覆盖 | `RobotTagResolver`、`DirectionRegistry`、`RetryPolicy` |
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
- 自动配置通过各模块 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
  注册，**只允许登记本模块内的类**；跨模块配置由 `@EnableWcs` 的选择器按 classpath 探测导入。
- 内核不再使用静态全局钩子或静态注册表：`StepBuilder`、`DirectionRegistry` 均为实例 Bean，由构造器注入。
- 替换适配层的方式：在依赖中排除 `wcs-kernel-jdbc` 并自行实现必需端口；需要整体关闭某个自动配置时用
  `spring.autoconfigure.exclude`，覆盖单个默认 SPI 时直接声明宿主 Bean。

构建与回归：

```bash
mvn -f pom.xml clean test
```
