# WCS Kernel

WCS 内核：接单、方向判定、编排、库位锁与步骤执行。按四层拆分，业务规则集中在领域层，持久化与自动装配各自独立。

Java 17 · Spring Boot 3.5 · MyBatis-Plus · MySQL 8。

## 分层

```text
wcs-kernel/
├── wcs-kernel-api                   模型 / 枚举 / 端口与 SPI / 事件（无 Web、无 MyBatis）
├── wcs-kernel-domain                编排、规则、任务入口、队列、锁、蓄单池（只依赖端口）
├── wcs-kernel-jdbc                  实体 / Mapper / 默认持久化实现
└── wcs-kernel-spring-boot-starter   自动装配与 @EnableWcs
```

- API 定义模型与端口；Domain 不依赖实体、Mapper 或 JDBC 模块。
- JDBC 提供默认持久化实现；Starter 负责自动配置与默认 SPI Bean。
- 任务接收规则（方向判定、LIFO 路由、建单分发）都在 Domain。

## 构建

```bash
mvn -f pom.xml clean test       # 全量回归
mvn -f pom.xml clean package    # 打包
```

仓库中另有 `wcs-sse`、`wcs-plc-starter`、`wcs-app`、`wcs-desktop` 等可选模块与参考实现，同属一次构建。

配置前缀 `wcs.*`，均带默认值；分层边界与端口约定见 [wcs-kernel/README.md](wcs-kernel/README.md)。
