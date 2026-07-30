# WCS Platform 开发交接文档

## 项目概述

WCS Platform (v3.0.0-SNAPSHOT) — 连接 WMS 与 AGV 的核心编排调度系统。

- **技术栈**：Spring Boot 2.7.18 + Java 8 + MyBatis-Plus 3.5.3.1 + MySQL 8.0.33 + Vue 3 + TypeScript + Vite
- **8 个子模块**：wcs-core / wcs-plc-starter / wcs-reliable-callback / wcs-robot-task-queue / wcs-accumulation-pool / wcs-resource-lock / wcs-rule-engine / wcs-app
- **服务端口**：12000，前端端口：5177

---

## P1.1 — 一键初始化向导可行性分析

### 功能目标

首次启动自动进入 Web 向导（`/setup`），引导用户 5 步完成初始化，目标：首次上线时间从 2 天 → 30 分钟。

### 五步对应现有能力

| 步骤 | 内容 | 现有 API / 能力 | 缺失 |
|------|------|----------------|------|
| 1 | 选择仓库类型 | `GET /api/scene/templates` — 已返回 6 种内置模板 + 空白模板（含 icon/tag/chips） | 高位立体库/料箱库/环形线库/缓存库模板需新增 JSON |
| 2 | 配置 AGV | `wcs.agv.fleet.latent/carry` 在 application.yml 静态定义 | 需新建 `t_agv_config` 表 + CRUD API，充电策略暂不实现 |
| 3 | 导入库区地图 | `POST /api/ops/locations/batch-generate` 支持行列层范围参数批量生成 | CSV 上传解析、示例数据模板、接驳位自动生成 |
| 4 | 连接 PLC | PlcController 已有 15+ 端点，连接测试/健康检查/点表 CRUD 完整 | 几乎无缺失 |
| 5 | 配置 WMS 回调 | `wms.callback.*` 在 application.yml 静态定义 | 需新建 `t_system_config` 表 + API 支持运行时修改 |

### 选择模板后的自动生成流程

```
选择 STANDARD 模板
  ├── 激活 SceneConfig（已有 API：POST /api/scene/activateByCode）
  ├── 生成库位网格（已有 API：POST /api/ops/locations/batch-generate）
  ├── 初始化 ZoneType 记录（SceneConfigService @PostConstruct 首次自动写入）
  ├── 生成 AisleDockConfig（每条巷道 × 入库/出库接驳位编码）
  └── 写入 AGV 配置（需新建 API）
```

### 待新建组件

| 组件 | 复杂度 | 说明 |
|------|--------|------|
| `t_agv_config` 表 + Entity/Mapper/Service/Controller | 低 | 存储潜伏/搬运 AGV 数量 |
| `t_system_config` 表 + API | 低 | 存储 WMS 回调 URL、认证等运行时配置 |
| 系统初始化检测标志 | 低 | 首次启动检测，决定是否 `/setup` 或直接 `/` |
| CSV 库位导入端点 | 低 | `MultipartFile` 上传 + 解析 |
| `/setup` 前端页面 | 中 | Vue 3 向导 UI，5 步流程，调用上述 API |
| 自动生成编排 Service | 中 | 胶水代码，按序调用各 API + 错误回滚 |

### 新增仓库模板需的策略工作

高位立体库/料箱库/环形线库/缓存库 如果与现有 6 种模板的策略逻辑差异较大，需要在 `wcs-rule-engine` 中新增 Strategy 实现类，这是**全功能中最不确定的部分**。

### 推荐分阶段

| 阶段 | 范围 | 预估 |
|------|------|------|
| 第 1 阶段 | 现有 6 种模板 + 完整 5 步向导 | ~1 周 |
| 第 2 阶段 | 新增仓库类型模板 + 对应策略链 | 1~2 周 |

### 基础覆盖率

现有基础设施覆盖约 **60%**（SceneConfig 模板、Position 批量生成、PLC CRUD、ZoneType/AisleDockConfig 全部就绪），核心工作是**编排现有 API + 补几个小表 + 前端向导 UI**。

### 好实现 vs 需要策略的工作

> **核心向导功能本身很好实现，技术难点不在向导上。**

**好实现的部分（约 90% 工作量）**：

| 组件 | 难度 | 说明 |
|------|------|------|
| 前端 5 步向导页面 | 低 | Vue 3 项目现成，加 `/setup` 路由 + 步骤组件 |
| 仓库模板选择 | ✅ 已有 | `GET /api/scene/templates` 已返回模板列表 |
| 库位批量生成 | ✅ 已有 | `POST /api/ops/locations/batch-generate` 现成可用 |
| PLC 配置 | ✅ 已有 | 15+ 端点全覆盖 |
| AGV 数量配置 | 低 | 新建小表 + CRUD，半天 |
| WMS 回调 URL | 低 | 新建小表 + API，半天 |
| CSV 导入 | 低 | 加 `MultipartFile` 解析端点，半天 |
| 自动编排（一键生成） | 低 | 按顺序调已有 API 的胶水代码，一天 |
| 系统初始化检测 | 低 | 加个标志位，两小时 |

这些都是物理操作：建表、写 CRUD、调已有 API，**没有技术难点**。

**不好实现的部分（约 10% 工作量，可跳过）**：

只有一件事有难度 — **高位立体库、料箱库、环形线库**这三种新仓库类型需要写新的策略类（怎么选源库位、怎么分派 AGV、多深巷道怎么处理），这是核心调度算法的改动。但**不影响向导功能上线**，可以：

- **本期**：现有 6 种模板把向导做完，三种新仓库入口置灰 + 「开发中」
- **下期**：业务策略明确后补策略类 + 解除置灰

---

## 关键文件速查

| 用途 | 路径 |
|------|------|
| 场景模板种子数据 | `wcs-app/src/main/resources/scene-config-seed.json` |
| SceneConfig API | `wcs-app/.../controller/SceneConfigController.java` |
| 库位批量生成 | `wcs-app/.../service/position/LocationManageService.java` |
| 库位 Ops API | `wcs-app/.../controller/DashboardController.java` |
| PLC 设备 API | `wcs-plc-starter/.../plc/controller/PlcController.java` |
| AisleDockConfig API | `wcs-app/.../controller/AisleDockConfigController.java` |
| ZoneType API | `wcs-app/.../controller/ZoneTypeController.java` |
| WMS 回调配置 | `wcs-app/src/main/resources/application.yml` (wms.callback.*) |
| 编排追踪存储 | `wcs-app/.../service/orchestration/OrchestrationTraceStore.java` |
| 前端主页 | `wcs-desktop/src/App.vue` |
| 前端全局样式 | `wcs-desktop/src/style.css` |

---

## 启动命令

```bash
# 后端（Java）
cd wcs-app
mvn spring-boot:run

# 前端（Vue 3）
cd wcs-desktop
npm run dev
```
