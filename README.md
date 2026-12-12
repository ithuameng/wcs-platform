# wcs-platform

WCS 任务编排调度内核，附带一个可运行的参考应用与桌面控制台。内核负责接单、方向判定、编排、库位锁与步骤执行；应用负责对外接口与设备适配；控制台负责可视化操作。

Java 17 · Spring Boot 3.5 · MyBatis-Plus · MySQL 8 · Vue 3 / Vite / TypeScript。

## 模块

```text
wcs-kernel/
├── wcs-kernel-api                   模型 / 枚举 / 端口与 SPI / 事件（无 Web、无 MyBatis）
├── wcs-kernel-domain                编排、规则、任务入口、队列、锁、蓄单池（只依赖端口）
├── wcs-kernel-jdbc                  实体 / Mapper / 默认持久化实现
└── wcs-kernel-spring-boot-starter   自动装配与 @EnableWcs
wcs-app/             参考应用
wcs-desktop/         桌面控制台
wcs-sse/             SSE 实时推送（可选）
wcs-plc-starter/     S7 / Modbus 接入（可选）
scripts/             SQL 与运维脚本
```

## 各层职责

- **内核**：API 定义模型与端口；Domain 承载全部业务规则且不依赖实体、Mapper 或 JDBC 模块；JDBC 提供默认持久化实现；Starter 负责自动配置与默认 SPI Bean。任务方向判定、LIFO 路由、建单分发都在 Domain。
- **wcs-app**：REST API、WMS/RCS 适配、鉴权与审计、仿真器、SSE/PLC 桥接。业务规则来自内核，本层主要做 HTTP 适配与组合。
- **wcs-desktop**：Vue 3 + Vite 控制台，含库位网格、任务监控、异常中心、场景与策略配置等页面；也支持 Electron 桌面端打包。开发端口 5177，`/api`、`/actuator` 代理到后端 8888。

配置前缀 `wcs.*`，均带默认值；内核分层边界与端口约定见 [wcs-kernel/README.md](wcs-kernel/README.md)。

## 构建与运行

```bash
mvn -f pom.xml clean test       # 全量回归
mvn -f pom.xml clean package    # 打包
```

启动后端前先导入 `scripts/sql/wcs-platform.sql`，并在 `wcs-app/src/main/resources/application.yml` 中配置数据源；默认端口 `8888`。

```bash
java -jar wcs-app/target/wcs-app.jar
cd wcs-desktop && npm install && npm run dev
```
