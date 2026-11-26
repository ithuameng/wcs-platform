# wcs-platform

**开源 WCS（Warehouse Control System）任务编排调度系统** —— 站在 WMS 与 AGV/RCS 之间的核心编排层：
接收上游 WMS 的入库/出库/移库指令，通过**可配置的策略链**把业务订单拆解为**可插拔的步骤类型组合**，
调度多品类 AGV 车队执行，全程留痕、可仿真、可观测。

<p align="center">
  <img src="docs/assets/wcs-overview.svg" alt="wcs-platform 全链路编排动画：WMS 订单 → 蓄单池凑批 → 策略链按序尝试（失败降级）→ 步骤计划 → AGV 取货送货 → 结果回告" width="880"/>
</p>

```text
WMS 订单 ──▶ 蓄单池 ──▶ 场景策略链编排 ──▶ 任务计划(TaskPlan) ──▶ 步骤队列 ──▶ AGV 车队 / PLC
                ▲              │                    │                │
                │         策略决策留痕          步骤级持久化        RCS 回调
                └── 失败自动回滚重试 ◀── 可视化追踪 ◀── 重启断点恢复 ◀──┘
```

## 为什么值得关注

- **策略链即配置**：内置入库 / 出库 / 补空架 / 移库四大任务方向，每个方向挂一条可拖拽编排的策略链。
  新增一种编排策略 = 写一个带注解的 Spring Bean，**工厂、枚举、数据库、前端下拉零改动**（注册表自动发现）。
- **步骤类型即插件**：任务由 `TaskStep` 序列组成，步骤种类（`StepKind`）与车辆品类正交解耦——
  车辆搬运（`VEHICLE_MOVE`）、信号等待（`SIGNAL_WAIT`）可以自由组合成"搬到位后等 PLC 信号放行"这类复合任务，
  新增步骤种类 = 实现一个 `StepRuntime` 插件接口，执行器外壳零改动。
- **品类配置化**：潜伏 / 搬运 / CTU…… 新增 AGV 车辆品类只需在 `application.yml` 加一段 `{robotTag, enabled}`，Java 零改动。
- **并发安全内建**：库位内存 CAS 预锁 + MySQL 同步 + 失败回滚 + 无主锁巡检自愈，策略实现不用自己操心锁竞争。
- **从第一天就是可仿真的**：内置虚拟 AGV 状态机（倍速 / 故障注入）与进程内 S7/Modbus 虚拟 PLC，
  不接一台真车也能完整跑通"建单 → 编排 → 下发 → 回调 → 库位状态迁移"全链路。

---

## 核心概念

| 概念 | 说明 | 代码入口 |
|---|---|---|
| **任务方向** | INBOUND（入库）/ OUTBOUND（出库）/ REPLENISH（补空架）/ MOVE（移库），另有 P2P 指定车、MULTI_POINT 多点与 MULTI_SEGMENT 多段混车型 | `TaskOrchestrator` |
| **策略链** | 每个方向一条有序策略序列，按序尝试、**首个成功即终局**，失败自动降级下一个并记录原因 | `OrchestrationStrategy` / `StrategyChainFactory` |
| **场景（Scene）** | 一组完整运行时快照：四条策略链 + 直运巷道 + 接驳位策略 + 无架模式 + 蓄单池参数 + 任务流向规则 | `t_scene_config` / `SceneRouter` |
| **步骤种类（StepKind）** | 步骤的执行语义，由对应 `StepRuntime` 插件实现；与"谁来做"（vehicleClass）正交 | `StepKind` / `StepRuntime` |
| **车辆品类** | LATENT / CARRY / 自定义品类，决定 robotTag 映射、车队槽位与品类调度 | `VehicleClassRegistry` |
| **蓄单池** | 订单蓄积 + 倒计时凑批 + 热力巷道加权 + 多巷道并发编排 + 失败回滚重试 + 巷道预热 | `OrderPoolOrchestrator` |
| **多段编排** | 一段一步的标准 `TaskStep` 序列，逐段可指定车辆品类 / 指定车 / 承载态，段间推进复用步骤执行链，中间点即交接点 | `SegmentSpec` / `MultiSegmentPlanBuilder` |
| **异常单（Exception）** | 所有失败路径的统一出口，带类型 / 库位 / 处置动作 / 处置人；处置能力由 SPI 扩展，新增处置只加一个 Bean | `t_task_exception` / `ExceptionResolveSpi` |
| **业务锁（BusinessLock）** | 与任务锁正交的长期占有（质检扣留 / 隔离 / 人工挂起），可按时间到期自动释放 | `t_location_lock` / `LocationLockService` |

## 任务编排：策略链是怎么工作的

```text
buildInboundPlan (方向入口)
  └─ SceneRouter 场景权限校验 + 任务流向规则过滤
  └─ 库位 CAS 预锁（源位/目标位，失败即失败，绝不半锁）
  └─ 构建统一编排上下文 OrchestrationContext
  └─ Phase 4：按场景配置的策略链顺序尝试
       strategy[0].build(ctx) ── null ──▶ strategy[1].build(ctx) ── TaskPlan ──▶ 终局 ✔
       （每次尝试的候选/成功/失败原因全部写入 StrategyDecisionTrace）
  └─ 全部失败：汇总原因 + 回滚全部预锁，订单回蓄单池等待重试
```

设计要点：

- **策略之间不是接力，是候选**：同一个上下文依次喂给链上策略，策略只回答"我能排（返回 TaskPlan）"或"我不适用（返回 null + 失败原因）"；
- **每一步决策可回放**：编排全程留痕，前端「策略追踪」页面可以逐节点查看为什么选了 A、为什么跳过了 B；
- **兼容性前置校验**：保存场景时校验策略 AGV 品类需求 × 场景车队配置 × 接驳位策略，配错的链当场拦下。

### 30 行写一个自定义策略

```java
@Component
@StrategyMetadata(
    name = "HeavyPalletFirst",
    displayName = "重载优先入库",
    description = "重托盘走潜伏车，轻托盘走搬运车",
    group = "customer",                        // customer = 自定义策略，前端独立分组
    priority = 50                              // 数值越小越靠前
)
public class HeavyPalletFirstStrategy implements OrchestrationStrategy {

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        // 资源不满足？写入失败原因并返回 null —— 自动降级到链上下一个策略
        // ctx 已携带预锁好的源/目标位、区域类型、巷道信息，直接取用
        // 复用 StepBuilder.buildStep() 构建步骤，zone 校验/请求体组装全部内建
        ...
        return plan;   // 返回即终局
    }

    @Override
    public StrategyCapability getCapability() {
        // 自声明能力：所需车辆品类、是否需要接驳位、步骤数、适用方向
        // 用于保存场景时的兼容性校验与前端角标展示
        return new StrategyCapability("HeavyPalletFirst",
                Set.of("LATENT", "CARRY"), false, 1, "INBOUND");
    }
}
```

无需注册、无需改任何工厂：重启后端，策略自动出现在前端策略面板，拖入链即可生效。

## 步骤类型：可插拔的组合式任务

任务计划 = 步骤序列，每种步骤由一个 `StepRuntime` 插件定义执行语义：

```java
public interface StepRuntime {
    Set<String> supportedKinds();      // 处理哪些 StepKind
    void start(StepContext ctx);       // 开始执行（含恢复识别）
    default void rehydrate(StepContext ctx) { start(ctx); }  // 重启断点接管（幂等）
    default boolean cancel(StepContext ctx) { return true; } // 自定义取消清理
    default void forceComplete(StepContext ctx) { ... }      // 人工放行
}
```

执行器外壳统一处理 RCS 回调路由、取消、重试、强制完成、失败补偿、步骤推进——**这些对任何步骤种类天然通用**。

内置组合示例——**搬运 + 信号等待**（`MOVE_SIGNAL`）：车辆搬到位后插入 `SIGNAL_WAIT` 步骤，
事件驱动 + 轮询兜底等待 PLC 信号匹配（支持超时挂起人工放行、重启 rehydrate 接管），等待期间不占车辆：

```json
POST /api/ops/task/create
{
  "taskType": "MOVE_SIGNAL",
  "fromCode": "ST-01-01",
  "toCode": "ST-01-08",
  "robotId": "80001",
  "device": "SIM-PLC-01",
  "tag": "agvArrived",
  "expect": "1",
  "timeout": "PT10M",
  "onTimeout": "SUSPEND"
}
```

新增一种步骤类型（如充电、称重、扫码复核）= 加一个枚举值 + 一个插件类，位置锁语义、回调、恢复、监控页全部自动继承。

## 车辆品类：一段 yml 接入新车队

```yaml
rcs:
  fleet:
    classes:
      LATENT: [ { id: "60002" } ]
      CARRY:  [ { id: "80001" } ]
  vehicle-classes:
    LATENT: { robotTag: "2", enabled: true }
    CARRY:  { robotTag: "1", enabled: true }
    # CTU:  { robotTag: "3", enabled: false }   # 新品类示例：取消注释即接入
```

- `enabled: false` 拒绝该品类派车；`areaLimit` 预留区域限制；
- 品类映射经 `RobotTagResolver` SPI 注入下发链路，未配置回退内置默认（LATENT→"2"、CARRY→"1"）；
- 支持 **RCS 自主派车**（`rcs-assign: true`，凭 robotTags 选车）与**指定车**（请求体带 `robotId` 精确派发）两种模式。

## 更多内建能力

- **库位资源锁**：内存 CAS + MySQL 同步、预期状态校验、zone 类型合法性校验、按任务号整体回滚、无主锁巡检自愈（dry-run / 自动恢复两档）。
- **蓄单池编排**：订单蓄积倒计时凑批 → 热力巷道加权 → 最多 N 条巷道并发编排 → 失败回滚重试 → 车辆空闲联动巷道预热 → 超时强制踢出。
- **可靠性**：步骤级持久化 + 重启断点恢复（EXECUTING 步骤由各 Runtime 幂等 rehydrate）；WMS 回调失败落表 + 退避重试（30/60/120s）。
- **无人值守治理**：`StepStatus` 七态（含 `SUSPENDED` 挂起 / `BLOCKED` 阻塞 / `COMPENSATED` 已补偿待确认）统一判定；步骤超时看门狗扫 `EXECUTING` 无进展的段，**只挂起不判失败**；失败按白名单自动重试（30s→60s→120s 封顶 300s，取货/放货/锁冲突永不重试）。
- **异常治理闭环**：任何失败必落一条异常单，禁止直接改任务状态；处置走 SPI（条件恢复续做 / 生成归位任务送回起点 / 就地入库到最近可用位），**新增第四种处置只加一个 Bean**；货已离位时自动生成物理补偿段，补偿失败则该库位禁派。
- **派单门禁**：下发前五证校验（设备在线 / 无他人任务锁 / 无业务锁 / 前置条件满足 / 无未关闭异常单），不满足置 `BLOCKED` 写明原因且**不消耗重试次数**，条件恢复后由重扫器自愈。
- **载具台账**：空货架 / 托盘 / 铁桶登记、绑定、丢失标记与找回，任务占用转 `IN_USE`、完成自动归 `IDLE`，按区域统计空闲载具数供水位控制使用。
- **PLC 接入（可选 starter）**：S7 / Modbus 双驱动、500ms 轮询引擎、条件→动作规则引擎（告警 / 钉钉 / Webhook / 写回）、设备离线检测、变量历史分表；写路径**延迟回读校验**（写完立即回读必读旧值）、连接退避防风暴、按设备隔离连接锁、应用层心跳补轮询空缺。
- **仿真实验室**：虚拟 AGV（多车 / 倍速 / AGV 掉线与网络延迟故障注入）+ 进程内虚拟 PLC（真实驱动栈连 127.0.0.1 即可跑通），一键 reset。
- **可观测性**：策略决策追踪、API 调用切面日志、任务监控 / 历史、回调记录、SSE 实时推送。
- **Web 控制台**：库位网格（右键建单 / 串点提交多点任务）、任务监控、蓄单池、场景画布（策略链拖拽编排）、策略追踪、PLC Dashboard（可拖拽 widget）等 26 个页面。

## 快速开始

### 环境要求

- JDK 17、Maven 3.8+、MySQL 8、Node.js 18+（前端）

### 1. 初始化数据库

```sql
CREATE DATABASE wcs DEFAULT CHARACTER SET utf8mb4;
SOURCE scripts/sql/wcs-platform.sql;   -- 31 张表全量建表脚本（增量升级脚本见 scripts/sql/upgrade-*.sql）
```

### 2. 启动后端

```bash
# 修改 wcs-app/src/main/resources/application.yml 中的数据源连接
mvn package -DskipTests
java -jar wcs-app/target/wcs-platform.jar
# 后端默认端口 8888
```

> 推荐先体验仿真模式——不接任何真实设备即可跑通全链路（虚拟 AGV + 虚拟 PLC）：
> `java -jar wcs-app/target/wcs-platform.jar --spring.profiles.active=simulator`

### 3. 启动前端

```bash
cd wcs-desktop
npm install
npm run dev        # http://localhost:5177，/api 已代理到 8888
```

### 4. 跑通第一单

1. **库位管理**：选择区域类型 → 批量生成库位（IB/OB/ST 区）；
2. **场景管理**：确认四条策略链（内置直运 / 标准移库策略），保存并激活场景；
3. **库位网格**：给库位绑定货架 / 托盘 → 右键发起出库；
4. **任务监控**：观察 任务创建 → 蓄单池凑批 → 策略链编排 → AGV 下发 → 回调完成 → 库位状态迁移 全过程；
5. 进阶：`StrategyTraceViewer` 回放这次编排的每一步决策。

## 配置速查

基线配置在 `wcs-app/src/main/resources/application.yml`（本地开发/仿真可运行），每个保守开关处均有「现场含义」注释。默认值栏为该文件当前值。

| 配置项 | 默认值 | 说明 / 现场何时改 |
|---|---|---|
| `server.port` | `8888` | 后端端口；`wcs-desktop/vite.config.ts` 的 `/api`、`/actuator` 代理同步指向它 |
| `rcs.enabled` | `true` | 全局总闸（仍留在 yml）：是否真发 HTTP 到 RCS。false=仿真跑通不下发；接真车前确认 true |
| `t_rcs_instance.rcs_assign` | `1` | 选车模式（原 `rcs.rcs-assign`，已迁库）：1=RCS 自主派车（不注入 robotId、隐藏 AGV 车队面板）；0=WCS 侧选车。在「RCS 配置」页维护 |
| `rcs.fleet.classes.<品类>` | 内置默认 | AGV 车队 ID 列表；yml 中该段已删除，当前回退代码内置 LATENT-01/CARRY-01 |
| `t_rcs_vehicle_class` | — | 品类注册（robotTag / enabled / rcs_instance，原 `rcs.vehicle-classes.*`，已迁库）。在「RCS 配置」页维护 |
| `vehicle-lock.granularity` | `task` | 车辆锁粒度，task=同任务同品类步骤复用同一台车 |
| `feature.step-runtime.enabled` | `true` | 步骤框架新路径（非车辆步骤仅新路径支持） |
| `wcs.scene.enabled` | `true` | true=场景配置由数据库驱动；库里无场景时用 `default-scene` |
| `wcs.plc.enabled` | `true` | PLC 总开关（false 时零 Bean 加载，无 PLC 现场可关） |
| `wcs.plc.demo.enabled` | `true` | 演示接口，**生产环境务必改 false** |
| `wcs.signal-wait.poll-interval-ms` | `1000` | SIGNAL_WAIT 轮询兜底间隔 |
| `wcs.unowned-lock-check.enabled` | `false` | 无主锁巡检，默认关（只观察不处理）。启用两步：先 `auto-recover=false` dry-run，确认无误判再开自愈 |
| `wcs.retry.enabled` | `false` | 失败自动重试，默认关（失败落异常单人工处置）。RCS/设备稳定且处置流程就位后可开；物理状态已改变的失败永不重试 |
| `wcs.watchdog.*` | 开 / 10min / 60s | 步骤超时看门狗：只挂起不判失败，阈值按现场单趟耗时留余量 |
| `wcs.gate.rescan-enabled` | `true` | BLOCKED 步骤自动重扫放行（SUSPENDED 不在范围，需人工） |
| `wcs.location-lock.*` | 30s 巡检 | 业务锁到期巡检：间隔 / 首延迟（仅 TIME 类型自动释放） |
| `wcs.plc.reliability.*` | 见 yml | PLC 写后回读延迟与次数 / 连接退避 / 应用层心跳 |
| `wcs.sse.path` | `/api/sse/stream` | SSE 推送端点 |
| `wms.callback.enabled` | `true` | WMS 状态回告；失败落表 + 退避重试（30/60/120s） |
| `upload.enabled` | `true` | 页面「服务更新」入口，生产不需要可关；`jar-dir`/`script-path` 需按现场改 |

## 对外接口概览

| 前缀 | 用途 |
|---|---|
| `/api/wms` | WMS 对接：入库 / 出库 / 移库 / P2P 建单、取消、库位绑定货架 / 托盘 |
| `/rcsTaskResultBack` | RCS 回调：AGV 任务状态（1 分解 → 2 派发 → 3 取货完成 → 4 完成 / 5 取消 / 6 异常） |
| `/api/ops` | 运维大盘：任务 / AGV / 库位 / 蓄单池 / 历史 / 日志 / 强制解锁 / 自动补空架 |
| `/api/ops/task` | 运维建单：P2P / 多点 / 多段（MULTI_SEGMENT）/ 搬运+信号等待（MOVE_SIGNAL） |
| `/api/exceptions` | 异常中心：异常单查询、处置（`POST /{exceptionNo}/resolve`） |
| `/api/asset` | 载具台账：登记 / 统计 / 丢失找回 / 绑定解绑 / 类型字典 |
| `/api/scene` | 场景 CRUD / 激活 / 策略列表 / 兼容性校验 |
| `/api/orchestration/trace` | 策略决策追踪查询 |
| `/api/plc`、`/api/plc/rule` | PLC 设备 / 变量 / 读写 / 规则引擎 |
| `/api/simulation`、`/api/simulation/plc` | AGV 仿真控制（倍速 / 故障注入）、虚拟 PLC |
| `/api/sse/stream` | 实时事件推送 |

## 模块结构

```text
wcs-platform
├── wcs-components/
│   ├── wcs-core              # 领域模型 / 枚举 / SPI / 异常单与处置 / 重试策略 / @EnableWcs 聚合注解
│   ├── wcs-rule-engine       # 场景路由 + 策略链工厂 + 策略/步骤元数据
│   ├── wcs-orchestration     # 任务编排器 + 步骤执行框架 + 多段引擎 + 看门狗 + 补偿 + 门禁
│   ├── wcs-robot-task-queue  # 多品类车队队列 / 品类注册表 / 派车模式
│   ├── wcs-accumulation-pool # 蓄单池 / 巷道并发编排 / 任务指令服务
│   ├── wcs-resource-lock     # 库位 CAS 锁 / 业务锁 / 无主锁自愈 / 区域类型
│   ├── wcs-asset             # 载具台账 / 类型字典 / 占用跟随 / 区域统计
│   ├── wcs-reliable-callback # WMS 回调可靠投递（落表 + 退避重试）
│   └── wcs-sse               # 通用 SSE 推送框架
├── wcs-plc-starter/          # 可选 PLC starter：S7/Modbus 驱动 / 轮询 / 规则引擎 / 虚拟 PLC
├── wcs-app/                  # 组合根：Controller / WMS·RCS 适配 / 仿真驱动 / API 日志切面
└── wcs-desktop/              # 前端控制台（Vue 3 + Vite + TS + ECharts）
```

## 技术栈

后端：Java 17 · Spring Boot 3.5 · MyBatis-Plus · MySQL 8 · Hutool · s7connector / iot-communication
前端：Vue 3 · Vite 5 · TypeScript · ECharts · Three.js

## 文档

- `docs/WCS步骤框架改造计划.md` —— 步骤框架（StepKind / StepRuntime / 品类配置化 / 多点任务）设计文档
- `docs/平台内部接口补充.md` —— 异常中心 / 载具台账 / 多段任务 / 业务锁等新增内部接口
- `docs/WMS接口文档.html` / `docs/RCS接口文档.html` —— 上游 WMS 与下游 RCS 对接协议

## Roadmap

- [ ] 更多内置步骤类型（充电对接、称重复核、扫码校验）
- [ ] 策略展示元数据由后端 `getCapability()` 统一下发（替代前端手工表）
- [ ] 任务类型泛化：策略链配置通用化，新增业务方向零代码
- [x] 单元测试基线：140 例覆盖重试 / 补偿 / 门禁 / 业务锁 / 载具台账 / 多段编排 / PLC 可靠性
- [ ] 策略链编排核心路径单测（当前仅靠端到端验证）
- [ ] 库位 ↔ RCS 点位映射、水位控制、上架策略插件（随第二个项目触发）

## 参与贡献

欢迎 Issue / PR：新增策略与步骤类型插件是最直接的贡献方式——参考上文两个代码示例，
`wcs-rule-engine`（策略）与 `wcs-orchestration`（Runtime 插件）下已有可对照的内置实现。
