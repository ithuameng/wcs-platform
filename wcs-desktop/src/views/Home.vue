<script setup lang="ts">
import { Boxes, Cpu, GitBranch, Shuffle, Package, Layers, Shield } from "lucide-vue-next";

const features = [
  {
    icon: Cpu,
    title: "核心引擎",
    desc: "连接 WMS（仓库管理系统）与 AGV（自动导引车）的核心编排调度系统， 支撑仓库全自动化作业流程。",
  },
  {
    icon: GitBranch,
    title: "场景化编排",
    desc: "基于规则引擎的任务流编排架构，支持入库、出库、移库、补货、腾仓等多场景， 通过场景配置 + 策略链实现灵活的任务路由与调度。",
  },
  {
    icon: Shuffle,
    title: "多 AGV 调度",
    desc: "内置多 AGV 任务队列，支持巷道优先级调度与防饥饿策略， 配合蓄单池实现订单聚合与热力巷道加权，最大化 AGV 利用率。",
  },
  {
    icon: Package,
    title: "库位资源管理",
    desc: "CAS 乐观锁机制的库位资源锁，支持 FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED 四种状态， 确保多任务并发场景下的库位分配一致性。",
  },
  {
    icon: Layers,
    title: "PLC 工业接入",
    desc: "提供完整的 PLC 设备接入框架，支持 S7 / Modbus 协议， 四层物模型抽象 + 规则引擎，实现与自动化产线的无缝对接。",
  },
  {
    icon: Shield,
    title: "可靠回调",
    desc: "出站通知持久化落库 + 定时扫描重试的双重保障机制， 确保 WCS 与 WMS 之间的状态同步最终一致。",
  },
];

const modules = [
  { name: "wcs-core", desc: "共享领域模型层 — Entity / Mapper / DTO / 常量 / 异常 / SPI 接口" },
  { name: "wcs-plc-starter", desc: "PLC 工业设备接入框架 — S7 / Modbus 协议、四层物模型、规则引擎" },
  { name: "wcs-rule-engine", desc: "任务流规则引擎 — 场景路由 + 策略链 + 步骤构建器" },
  { name: "wcs-robot-task-queue", desc: "多 AGV 任务队列 — 巷道优先级调度、防饥饿" },
  { name: "wcs-accumulation-pool", desc: "蓄单池框架 — 订单聚合、热力巷道加权" },
  { name: "wcs-resource-lock", desc: "库位资源锁 — CAS 库位占用 / 预锁状态机" },
  { name: "wcs-reliable-callback", desc: "可靠回调框架 — 出站通知落库 + 定时扫描重试" },
  { name: "wcs-app", desc: "业务应用主模块 — REST API + JavaFX GUI，组装所有模块" },
];

const flowSteps = [
  { label: "WMS 下发任务", detail: "通过 REST API 接收 WMS 任务指令" },
  { label: "任务编排", detail: "场景配置化编排，CAS 预锁 + 策略链匹配" },
  { label: "任务入队", detail: "内存 + DB 双写，推入 AGV 任务队列" },
  { label: "下发执行", detail: "五阶段执行：前置校验 → CAS 锁定 → 下发 RCS → 等待回调 → 回调处理" },
  { label: "RCS 回调", detail: "AGV 任务完成回调，更新任务状态" },
  { label: "WMS 通知", detail: "可靠回调机制通知 WMS 任务结果" },
];
</script>

<template>
  <div class="home-page">
    <!-- Hero 区域 -->
    <div class="hero">
      <div class="hero-icon">
        <Boxes :size="42" />
      </div>
      <h1 class="hero-title">WCS 仓库控制系统</h1>
      <p class="hero-subtitle">Warehouse Control System — WMS 与 AGV 的智能编排调度中间件</p>
      <p class="hero-version">v3.0.0-SNAPSHOT · Spring Boot 2.7 + Java 8 + Vue 3 + TypeScript</p>
    </div>

    <!-- 核心能力卡片 -->
    <h2 class="section-title">核心能力</h2>
    <div class="feature-grid">
      <div v-for="f in features" :key="f.title" class="feature-card" v-tilt>
        <div class="feature-icon">
          <component :is="f.icon" :size="22" />
        </div>
        <h3 class="feature-title">{{ f.title }}</h3>
        <p class="feature-desc">{{ f.desc }}</p>
      </div>
    </div>

    <!-- 模块架构 -->
    <h2 class="section-title">系统模块</h2>
    <div class="module-list">
      <div v-for="m in modules" :key="m.name" class="module-item" v-tilt>
        <code class="module-name">{{ m.name }}</code>
        <span class="module-desc">{{ m.desc }}</span>
      </div>
    </div>

    <!-- 业务流程 -->
    <h2 class="section-title">核心流程</h2>
    <div class="flow-section">
      <div class="flow-chain">
        <template v-for="(step, idx) in flowSteps" :key="step.label">
          <div class="flow-node" v-tilt>
            <div class="flow-node-index">{{ idx + 1 }}</div>
            <div class="flow-node-label">{{ step.label }}</div>
            <div class="flow-node-detail">{{ step.detail }}</div>
          </div>
          <div v-if="idx < flowSteps.length - 1" class="flow-arrow">
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M5 12h14M13 5l7 7-7 7"/></svg>
          </div>
        </template>
      </div>
    </div>

    <!-- 技术栈 -->
    <h2 class="section-title">技术栈</h2>
    <div class="tech-bar">
      <span class="tech-tag backend">Spring Boot 2.7.18</span>
      <span class="tech-tag backend">Java 8</span>
      <span class="tech-tag backend">MyBatis-Plus 3.5</span>
      <span class="tech-tag storage">MySQL 8.0</span>
      <span class="tech-tag frontend">Vue 3</span>
      <span class="tech-tag frontend">TypeScript</span>
      <span class="tech-tag frontend">Vite</span>
      <span class="tech-tag frontend">JavaFX 17</span>
    </div>
  </div>
</template>

<style scoped>
.home-page {
  max-width: 1100px;
  margin: 0 auto;
  padding-bottom: 40px;
}

/* ===== Hero ===== */
.hero {
  text-align: center;
  padding: 48px 0 32px;
}
.hero-icon {
  width: 80px;
  height: 80px;
  margin: 0 auto 20px;
  border-radius: 20px;
  display: grid;
  place-items: center;
  color: #fff;
  background: linear-gradient(135deg, var(--primary), var(--accent));
  box-shadow: 0 8px 32px var(--primary-soft);
}
.hero-title {
  font-size: 32px;
  font-weight: 800;
  color: var(--text);
  margin: 0 0 8px;
  letter-spacing: -0.5px;
}
.hero-subtitle {
  font-size: 15px;
  color: var(--text-2);
  margin: 0 0 6px;
}
.hero-version {
  font-size: 12px;
  color: var(--text-muted);
  font-family: var(--mono);
  margin: 0;
}

/* ===== Section Title ===== */
.section-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--text);
  margin: 36px 0 16px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

/* ===== Feature Cards ===== */
.feature-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 14px;
}
.feature-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 20px;
  transition: box-shadow 0.2s, border-color 0.2s;
}
.feature-card:hover {
  box-shadow: var(--shadow);
  border-color: var(--primary);
}
.feature-icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  color: var(--primary);
  background: var(--primary-soft);
  margin-bottom: 12px;
}
.feature-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text);
  margin: 0 0 6px;
}
.feature-desc {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.65;
  margin: 0;
}

/* ===== Module List ===== */
.module-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
  background: var(--border);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
}
.module-item {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 18px;
  background: var(--surface);
}
.module-name {
  font-family: var(--mono);
  font-size: 13px;
  font-weight: 600;
  color: var(--primary);
  background: var(--primary-soft);
  padding: 3px 10px;
  border-radius: 5px;
  white-space: nowrap;
  flex-shrink: 0;
}
.module-desc {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.5;
}

/* ===== Flow Section ===== */
.flow-section {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 28px 24px;
  overflow-x: auto;
}
.flow-chain {
  display: flex;
  align-items: flex-start;
  gap: 0;
  min-width: max-content;
  justify-content: center;
}
.flow-node {
  text-align: center;
  min-width: 140px;
  max-width: 170px;
}
.flow-node-index {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--primary);
  color: #fff;
  font-size: 14px;
  font-weight: 700;
  display: grid;
  place-items: center;
  margin: 0 auto 8px;
}
.flow-node-label {
  font-size: 14px;
  font-weight: 700;
  color: var(--text);
  margin-bottom: 4px;
}
.flow-node-detail {
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.5;
}
.flow-arrow {
  display: flex;
  align-items: center;
  padding-top: 5px;
  color: var(--text-muted);
  flex-shrink: 0;
}

/* ===== Tech Tags ===== */
.tech-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.tech-tag {
  font-size: 12px;
  font-weight: 600;
  padding: 5px 12px;
  border-radius: 6px;
  font-family: var(--mono);
}
.tech-tag.backend {
  background: var(--info-soft);
  color: var(--info);
}
.tech-tag.storage {
  background: var(--success-soft);
  color: var(--success);
}
.tech-tag.frontend {
  background: var(--warning-soft);
  color: var(--warning);
}
</style>
