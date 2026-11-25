# 任务方向完全可配置化设计（2026-11-25）

## 目标
让 WCS 脱离硬编码的入库/出库/补空架/移库四方向，任意上游系统（WMS/MES/ERP/WES）均可通过统一接口按方向码建单；新增方向通过页面配置即可参与建单、蓄单池、编排和场景策略链配置。步骤类型本次不改造。

## 数据模型
- 新建 `t_direction`（DB 唯一来源）：code（UK）、display_name、user_creatable、api_creatable、auto_resolvable、requires_target_code、supports_auto_target、aisle_source（FROM/TO/NONE）、supports_direct_aisle、resolve_order、enabled、description、审计四字段。内置四方向为种子数据。
- `t_scene_config` 增加 `enabled_directions TEXT`（JSON 数组）与 `strategy_chains TEXT`（JSON Map<code, string[]>）；旧四组开关/策略链列保留并双向兼容。
- MySQL 5.7 升级脚本必须幂等（information_schema 探测动态 ALTER），防止昨日还原后物理库残留。

## 后端
- 新 `POST /api/tasks/{directionCode}` 通用入口；旧 `/api/wms/tasks/inbound|outbound|move` 保留为薄封装；新增 `TaskSource.EXTERNAL`，不触发 WMS 回调。
- 新 `TaskCreateService` 统一参数校验与分发；`WmsTaskService` 保留旧签名委托，移除 handler map。
- `TaskCommandService.processByDirection(...)` 统一建单：方向校验、蓄单池通用入池（按 aisle_source 推巷道）、直接编排。
- 编排层收敛为 `GenericDirectionPlanBuilder`，删除 4 个专属 builder；`StrategyChainFactory.buildChain` 改为 Map 驱动。
- 方向 CRUD API：`/api/directions`（list/save/delete/toggle）。

## 前端
- 新方向管理页（CRUD）与方向 store/API；场景页方向卡片、策略链画布、流向规则全部由方向字典动态渲染；保存时缺失字段继承库中原值。
- 库位右键菜单/手工建单弹窗改为接口拉方向字典；P2P/AGV 原语、历史文案映射保持不变。

## 兼容与验证
- 旧 `buildInboundPlan/buildOutboundPlan/...` 与 `processInbound/Outbound/Move` 保留为废弃薄壳。
- 验证：JDK 17 + Maven 3.9.16 全量编译；前端 `vue-tsc --noEmit`；自定义方向（如 RETURN）建单与场景保存端到端验证。
