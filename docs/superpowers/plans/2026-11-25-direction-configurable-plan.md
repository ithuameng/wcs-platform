# 任务方向完全可配置化 Implementation Plan

> **For agentic workers:** 按本计划逐项实施；用户已明确“不再逐节确认，直接实施”。

**Goal:** 以 DB 方向字典 + 通用建单/编排入口替代四方向硬编码。

**Architecture:** t_direction 作唯一来源；新建 /api/tasks/{directionCode}；场景 strategy_chains/enabled_directions Map 驱动；GenericDirectionPlanBuilder 统一编排；前端方向管理与场景页动态渲染。

**Tech Stack:** Spring Boot 2.7 + Java 8 语法 + MyBatis-Plus + Vue3/Vite + MySQL 5.7；JDK 17（D:\jdk-17）+ Maven 3.9.16（D:\maven\apache-maven-3.9.16\bin\mvn.cmd）。

**Spec:** docs/superpowers/specs/2026-11-25-direction-configurable-design.md

---

- [ ] 1. SQL：t_direction 建表/种子、t_scene_config 两列、主 SQL 同步、幂等升级脚本
- [ ] 2. wcs-core：DirectionEntity/Mapper、TaskDirection/TaskDirectionRegistry DB 加载、SceneConfig/Entity 新字段
- [ ] 3. wcs-rule-engine：SceneConfigService 读写合并、StrategyChainFactory Map 驱动；wcs-app：DirectionController
- [ ] 4. wcs-orchestration：GenericDirectionPlanBuilder 替代四 builder；TaskOrchestrator/门面兼容
- [ ] 5. wcs-app/wcs-accumulation-pool：TaskController + TaskCreateService + TaskCommandService.processByDirection + 旧入口委托
- [ ] 6. wcs-desktop：方向 API/store/管理页，场景页动态方向与策略链/流向规则，手工建单动态方向
- [ ] 7. 验证：后端 mvn test/编译、前端 vue-tsc、自定义方向建单与场景保存端到端检查
