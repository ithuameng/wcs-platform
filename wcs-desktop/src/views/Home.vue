<script setup lang="ts">
import type { Component } from "vue";
import {
  ArrowRight,
  ArrowDown,
  Sun,
  Moon,
  Workflow,
  Cpu,
  Activity,
  FlaskConical,
  ShieldCheck,
  Braces,
  Inbox,
  Route,
  GitBranch,
  Bot,
  CheckCircle2,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";

const props = withDefaults(
  defineProps<{ isDark?: boolean }>(),
  { isDark: false }
);

const emit = defineEmits<{
  (e: "enter"): void;
  (e: "toggle-theme"): void;
}>();

const year = new Date().getFullYear();

const flowSteps: { label: string; tag: string; icon: Component }[] = [
  { label: "任务接入", tag: "WMS", icon: Inbox },
  { label: "方向判定", tag: "ROUTE", icon: Route },
  { label: "策略编排", tag: "GRAPH", icon: GitBranch },
  { label: "设备执行", tag: "AGV / PLC", icon: Bot },
  { label: "执行完成", tag: "DONE", icon: CheckCircle2 },
];

const highlights = ["可视化编排", "多设备协同", "实时任务追踪", "开放可扩展"];

interface Feature {
  icon: Component;
  title: string;
  desc: string;
  color: string;
  soft: string;
}

const features: Feature[] = [
  {
    icon: Workflow,
    title: "可视化任务编排",
    desc: "拖拽式流程设计器，把库区流向与设备协作画成图，编译即生成可执行步骤链。",
    color: "var(--primary)",
    soft: "var(--primary-soft)",
  },
  {
    icon: Cpu,
    title: "多设备统一接入",
    desc: "AGV、输送线、PLC 共用一套驱动抽象，S7 / Modbus / OPC UA 即插即用。",
    color: "var(--info)",
    soft: "var(--info-soft)",
  },
  {
    icon: Activity,
    title: "全链路实时可视",
    desc: "从接单到完成的每一步都可追踪，异常与告警通过 SSE 实时推送到控制台。",
    color: "var(--accent-brand)",
    soft: "var(--accent-brand-soft)",
  },
  {
    icon: FlaskConical,
    title: "仿真沙箱验证",
    desc: "内置虚拟设备与仿真器，真实内核规则原样运行，上线前即可验证编排链路与异常处置。",
    color: "var(--success)",
    soft: "var(--success-soft)",
  },
  {
    icon: ShieldCheck,
    title: "异常补偿闭环",
    desc: "物理失败自动补偿与 Saga 回滚，超时挂起转人工，处置过程全程留痕。",
    color: "var(--warning)",
    soft: "var(--warning-soft)",
  },
  {
    icon: Braces,
    title: "开放可扩展内核",
    desc: "SPI 端口与插件式扩展点，宿主可替换持久化、设备与路由适配而不改内核。",
    color: "var(--danger)",
    soft: "var(--danger-soft)",
  },
];

const techs = [
  "Java 17",
  "Spring Boot 3.5",
  "四层内核架构",
  "SPI 可插拔",
  "图策略编排",
  "Flyway 演进",
];

function scrollToFeatures() {
  document.getElementById("home-features")?.scrollIntoView({ behavior: "smooth", block: "start" });
}
</script>

<template>
  <div class="home">
    <!-- 背景层：网格 + 光晕 + 编排折线 -->
    <div class="bg" aria-hidden="true">
      <span class="bg-grid"></span>
      <span class="glow glow-a"></span>
      <span class="glow glow-b"></span>
      <svg class="bg-route" viewBox="0 0 1200 760" preserveAspectRatio="xMidYMid slice">
        <path class="route-dim" d="M -40 210 H 300 V 120 H 720 V 250 H 1240" />
        <path class="route-main" d="M -40 560 H 260 V 360 H 640 V 520 H 1240" />
        <circle class="route-node" cx="260" cy="360" r="4.5" />
        <circle class="route-node" cx="640" cy="520" r="4.5" />
      </svg>
    </div>

    <!-- 顶部导航 -->
    <header class="nav">
      <div class="nav-brand">
        <span class="brand-logo"><WcsLogo :size="30" /></span>
        <strong class="brand-name">智能仓储控制系统</strong>
        <span class="brand-tag">WCS</span>
      </div>
      <div class="nav-actions">
        <button class="theme-btn" :title="props.isDark ? '切换亮色' : '切换暗色'" @click="emit('toggle-theme')">
          <Sun v-if="props.isDark" :size="16" />
          <Moon v-else :size="16" />
        </button>
        <button class="nav-enter" @click="emit('enter')">
          进入控制台 <ArrowRight :size="14" />
        </button>
      </div>
    </header>

    <!-- 主体（可滚动） -->
    <main class="main">
      <!-- ===== Hero ===== -->
      <section class="hero">
        <div class="hero-copy">
          <span class="eyebrow"><span class="eyebrow-dot"></span> WCS KERNEL · V3.0</span>
          <h1 class="hero-title">
            让仓储任务编排<br />
            <span class="accent">可视、可控、可信赖</span>
          </h1>
          <p class="hero-sub">
            连接 WMS 与现场设备的新一代控制内核。把接单、方向判定、策略编排与设备协作收敛到一处，
            用一张图描述任务如何流经仓库。
          </p>
          <div class="hero-actions">
            <button class="cta-primary" @click="emit('enter')">
              进入控制台 <ArrowRight :size="16" class="cta-arrow" />
            </button>
            <button class="cta-ghost" @click="scrollToFeatures">
              了解核心能力 <ArrowDown :size="15" />
            </button>
          </div>
          <div class="highlights">
            <span v-for="h in highlights" :key="h" class="highlight">
              <CheckCircle2 :size="13" /> {{ h }}
            </span>
          </div>
        </div>

        <!-- 编排链路示意 -->
        <div class="hero-visual" aria-hidden="true">
          <div class="flow-card">
            <div class="flow-head">
              <span class="flow-title">任务编排链路</span>
              <span class="flow-live"><span class="live-dot"></span> LIVE</span>
            </div>
            <div class="flow-list">
              <span class="flow-pulse"></span>
              <div v-for="(s, i) in flowSteps" :key="s.label" class="flow-step">
                <span class="flow-dot" :class="{ done: i < flowSteps.length - 1 }">
                  <component :is="s.icon" :size="14" />
                </span>
                <span class="flow-label">{{ s.label }}</span>
                <span class="flow-tag">{{ s.tag }}</span>
              </div>
            </div>
            <div class="flow-foot">
              <span>GRAPH-BASED STRATEGY</span>
              <span class="flow-foot-bars"><i></i><i></i><i></i><i></i></span>
            </div>
          </div>
        </div>
      </section>

      <!-- ===== 核心能力 ===== -->
      <section id="home-features" class="features">
        <header class="section-head">
          <span class="section-eyebrow">CORE CAPABILITIES</span>
          <h2>一套内核，覆盖仓储执行全链路</h2>
          <p>从任务编排到设备执行，从库位管理到异常补偿，业务规则集中在内核，应用层只做适配。</p>
        </header>
        <div class="feature-grid">
          <article v-for="f in features" :key="f.title" class="feature-card">
            <span class="feature-icon" :style="{ color: f.color, background: f.soft }">
              <component :is="f.icon" :size="20" />
            </span>
            <h3>{{ f.title }}</h3>
            <p>{{ f.desc }}</p>
          </article>
        </div>
      </section>

      <!-- ===== 技术特性 ===== -->
      <section class="tech-strip">
        <span v-for="t in techs" :key="t" class="tech-item">{{ t }}</span>
      </section>

      <!-- ===== 底部 CTA ===== -->
      <section class="bottom-cta">
        <div>
          <h2>准备好进入控制台了吗？</h2>
          <p>使用管理员账号登录，开始编排今天的仓库任务。</p>
        </div>
        <button class="cta-primary" @click="emit('enter')">
          立即登录 <ArrowRight :size="16" class="cta-arrow" />
        </button>
      </section>
    </main>

    <footer class="foot">Copyright © {{ year }} 智能仓储控制系统 · WCS Platform</footer>
  </div>
</template>

<style scoped>
.home {
  position: relative;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--bg);
}

/* ===== 背景 ===== */
.bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
  overflow: hidden;
}
.bg-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(to right, rgba(148, 163, 184, 0.09) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(148, 163, 184, 0.09) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(95% 80% at 55% 20%, #000 0%, transparent 80%);
  mask-image: radial-gradient(95% 80% at 55% 20%, #000 0%, transparent 80%);
}
.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(90px);
}
.glow-a {
  width: 540px;
  height: 540px;
  top: -200px;
  right: -60px;
  background: rgba(94, 106, 210, 0.17);
}
.glow-b {
  width: 460px;
  height: 460px;
  top: 320px;
  left: -200px;
  background: rgba(249, 115, 22, 0.07);
}
.bg-route {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.route-main {
  fill: none;
  stroke: rgba(94, 106, 210, 0.15);
  stroke-width: 2;
  stroke-linejoin: round;
  stroke-linecap: round;
  stroke-dasharray: 6 8;
  animation: route-flow 30s linear infinite;
}
.route-dim {
  fill: none;
  stroke: rgba(94, 106, 210, 0.07);
  stroke-width: 2;
  stroke-linecap: round;
}
.route-node {
  fill: none;
  stroke: rgba(94, 106, 210, 0.28);
  stroke-width: 2;
}
@keyframes route-flow {
  to { stroke-dashoffset: -280; }
}
[data-theme="dark"] .bg-grid {
  background-image:
    linear-gradient(to right, rgba(255, 255, 255, 0.055) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(255, 255, 255, 0.055) 1px, transparent 1px);
}
[data-theme="dark"] .glow-a { background: rgba(94, 106, 210, 0.14); }
[data-theme="dark"] .glow-b { background: rgba(249, 115, 22, 0.06); }
[data-theme="dark"] .route-main { stroke: rgba(142, 147, 230, 0.18); }
[data-theme="dark"] .route-dim { stroke: rgba(142, 147, 230, 0.09); }
[data-theme="dark"] .route-node { stroke: rgba(142, 147, 230, 0.3); }

/* ===== 顶部导航 ===== */
.nav {
  position: relative;
  z-index: 2;
  flex-shrink: 0;
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 clamp(20px, 5vw, 64px);
}
.nav-brand {
  display: flex;
  align-items: center;
  gap: 11px;
}
.brand-logo {
  display: grid;
  place-items: center;
  filter: drop-shadow(0 6px 14px rgba(30, 41, 59, 0.18));
}
.brand-name {
  font-size: 14px;
  font-weight: 650;
  letter-spacing: 1px;
  color: var(--text);
}
.brand-tag {
  padding: 1px 7px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  font-family: var(--mono);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--text-muted);
}
.nav-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
.theme-btn,
.nav-enter {
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  border-radius: var(--radius);
  font-size: 12.5px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s ease;
}
.theme-btn {
  width: 34px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
}
.theme-btn:hover {
  color: var(--primary);
  border-color: var(--primary);
}
.nav-enter {
  padding: 0 14px;
  border: 1px solid var(--primary);
  background: var(--primary);
  color: #fff;
}
.nav-enter:hover {
  filter: brightness(1.07);
  box-shadow: 0 6px 16px rgba(94, 106, 210, 0.28);
}

/* ===== 主体 ===== */
.main {
  position: relative;
  z-index: 1;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
}

/* ===== Hero ===== */
.hero {
  max-width: 1120px;
  margin: 0 auto;
  padding: clamp(28px, 6vh, 68px) clamp(20px, 5vw, 40px) clamp(36px, 7vh, 76px);
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(300px, 0.85fr);
  gap: clamp(32px, 5vw, 72px);
  align-items: center;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 10px;
  border: 1px solid var(--primary-soft);
  border-radius: 999px;
  background: var(--primary-soft);
  color: var(--primary);
  font-family: var(--mono);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.1em;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--primary);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.hero-title {
  margin: 20px 0 18px;
  font-size: clamp(30px, 4.6vw, 50px);
  line-height: 1.18;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--text);
}
.hero-title .accent {
  background: linear-gradient(100deg, var(--primary) 0%, #8b93e8 48%, var(--accent-brand) 118%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.hero-sub {
  max-width: 520px;
  margin: 0;
  font-size: 14px;
  line-height: 1.85;
  color: var(--text-2);
}
.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 30px;
}
.cta-primary,
.cta-ghost {
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 9px;
  padding: 0 22px;
  border-radius: var(--radius);
  font-size: 13.5px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.16s ease;
}
.cta-primary {
  border: 1px solid var(--primary);
  background: var(--primary);
  color: #fff;
  box-shadow: 0 10px 24px rgba(94, 106, 210, 0.28);
}
.cta-primary:hover {
  filter: brightness(1.06);
  box-shadow: 0 14px 30px rgba(94, 106, 210, 0.36);
}
.cta-arrow {
  transition: transform 0.18s ease;
}
.cta-primary:hover .cta-arrow {
  transform: translateX(3px);
}
.cta-ghost {
  border: 1px solid var(--border-strong);
  background: var(--surface);
  color: var(--text-2);
}
.cta-ghost:hover {
  color: var(--primary);
  border-color: var(--primary);
}
.highlights {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 18px;
  margin-top: 30px;
}
.highlight {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-2);
}
.highlight svg {
  color: var(--success);
}

/* ===== 编排链路示意 ===== */
.hero-visual {
  display: flex;
  justify-content: center;
}
.flow-card {
  width: 100%;
  max-width: 340px;
  padding: 18px 18px 14px;
  border: 1px solid var(--border);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: var(--shadow-lg);
  animation: visual-in 0.55s cubic-bezier(0.16, 1, 0.3, 1) 0.12s both;
}
@keyframes visual-in {
  from { opacity: 0; transform: translateY(16px) scale(0.98); }
  to { opacity: 1; transform: none; }
}
.flow-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
}
.flow-title {
  font-size: 12.5px;
  font-weight: 650;
  color: var(--text);
}
.flow-live {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: var(--mono);
  font-size: 9.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--accent-brand);
}
.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent-brand);
  box-shadow: 0 0 0 3px var(--accent-brand-soft);
  animation: live-pulse 2s ease-in-out infinite;
}
@keyframes live-pulse {
  50% { box-shadow: 0 0 0 6px transparent; }
}
.flow-list {
  position: relative;
  padding: 12px 0 8px;
}
.flow-list::before {
  content: "";
  position: absolute;
  left: 15px;
  top: 26px;
  bottom: 26px;
  width: 1px;
  background: linear-gradient(to bottom, var(--primary), var(--border));
}
.flow-step {
  position: relative;
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 7px 0;
}
.flow-dot {
  position: relative;
  z-index: 1;
  width: 31px;
  height: 31px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: 50%;
  background: var(--surface);
  color: var(--text-muted);
}
.flow-dot.done {
  border-color: var(--primary-soft);
  background: var(--primary-soft);
  color: var(--primary);
}
.flow-label {
  flex: 1;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text);
}
.flow-tag {
  padding: 2px 7px;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  color: var(--text-muted);
  font-family: var(--mono);
  font-size: 9.5px;
  letter-spacing: 0.04em;
}
.flow-pulse {
  position: absolute;
  left: 12px;
  width: 7px;
  height: 7px;
  z-index: 2;
  border-radius: 50%;
  background: var(--accent-brand);
  box-shadow: 0 0 10px 2px var(--accent-brand-soft);
  animation: flow-move 5s cubic-bezier(0.45, 0, 0.55, 1) infinite;
}
@keyframes flow-move {
  0%   { top: 26px; opacity: 0; }
  12%  { opacity: 1; }
  88%  { opacity: 1; }
  100% { top: calc(100% - 26px); opacity: 0; }
}
.flow-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--border);
  font-family: var(--mono);
  font-size: 9.5px;
  letter-spacing: 0.06em;
  color: var(--text-muted);
}
.flow-foot-bars {
  display: inline-flex;
  align-items: flex-end;
  gap: 3px;
  height: 12px;
}
.flow-foot-bars i {
  width: 3px;
  border-radius: 2px;
  background: var(--primary);
  opacity: 0.6;
  animation: bar 1.4s ease-in-out infinite;
}
.flow-foot-bars i:nth-child(1) { height: 5px; animation-delay: 0s; }
.flow-foot-bars i:nth-child(2) { height: 11px; animation-delay: 0.2s; }
.flow-foot-bars i:nth-child(3) { height: 7px; animation-delay: 0.4s; }
.flow-foot-bars i:nth-child(4) { height: 9px; animation-delay: 0.6s; }
@keyframes bar {
  50% { opacity: 1; transform: scaleY(0.6); }
}

/* ===== 核心能力 ===== */
.features {
  max-width: 1120px;
  margin: 0 auto;
  padding: clamp(36px, 6vh, 72px) clamp(20px, 5vw, 40px);
  border-top: 1px solid var(--border);
  scroll-margin-top: 16px;
}
.section-head {
  text-align: center;
  margin-bottom: 34px;
}
.section-eyebrow {
  font-family: var(--mono);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  color: var(--primary);
}
.section-head h2 {
  margin: 12px 0 10px;
  font-size: clamp(21px, 2.8vw, 29px);
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text);
}
.section-head p {
  max-width: 580px;
  margin: 0 auto;
  font-size: 13px;
  line-height: 1.8;
  color: var(--text-2);
}
.feature-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}
.feature-card {
  padding: 22px;
  border: 1px solid var(--border);
  border-radius: 14px;
  background: var(--surface);
  box-shadow: var(--shadow-sm);
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
  animation: card-rise 0.5s cubic-bezier(0.16, 1, 0.3, 1) both;
}
.feature-card:nth-child(1) { animation-delay: 0.04s; }
.feature-card:nth-child(2) { animation-delay: 0.09s; }
.feature-card:nth-child(3) { animation-delay: 0.14s; }
.feature-card:nth-child(4) { animation-delay: 0.19s; }
.feature-card:nth-child(5) { animation-delay: 0.24s; }
.feature-card:nth-child(6) { animation-delay: 0.29s; }
@keyframes card-rise {
  from { opacity: 0; transform: translateY(14px); }
  to { opacity: 1; transform: none; }
}
.feature-card:hover {
  transform: translateY(-4px);
  border-color: var(--primary-soft);
  box-shadow: var(--shadow-md);
}
.feature-icon {
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  border-radius: 11px;
}
.feature-card h3 {
  margin: 16px 0 8px;
  font-size: 14.5px;
  font-weight: 650;
  color: var(--text);
}
.feature-card p {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.75;
  color: var(--text-2);
}

/* ===== 技术特性 ===== */
.tech-strip {
  max-width: 1120px;
  margin: 0 auto;
  padding: 0 clamp(20px, 5vw, 40px) clamp(36px, 6vh, 64px);
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
}
.tech-item {
  padding: 6px 13px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--surface);
  color: var(--text-2);
  font-family: var(--mono);
  font-size: 11px;
  letter-spacing: 0.03em;
}

/* ===== 底部 CTA ===== */
.bottom-cta {
  max-width: 1120px;
  margin: 0 auto clamp(24px, 5vh, 56px);
  padding: clamp(24px, 4vw, 38px) clamp(24px, 5vw, 48px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  border: 1px solid var(--primary-soft);
  border-radius: 18px;
  background:
    radial-gradient(600px 200px at 90% 0%, var(--primary-soft) 0%, transparent 70%),
    var(--surface);
  box-shadow: var(--shadow);
}
.bottom-cta h2 {
  margin: 0 0 8px;
  font-size: clamp(18px, 2.4vw, 23px);
  font-weight: 700;
  color: var(--text);
}
.bottom-cta p {
  margin: 0;
  font-size: 13px;
  color: var(--text-2);
}

/* ===== 版权 ===== */
.foot {
  position: relative;
  z-index: 1;
  flex-shrink: 0;
  padding: 0 20px 20px;
  text-align: center;
  font-size: 11px;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

/* ===== 响应式 ===== */
@media (max-width: 900px) {
  .hero {
    grid-template-columns: 1fr;
    gap: 36px;
  }
  .hero-visual {
    justify-content: flex-start;
  }
  .feature-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 560px) {
  .brand-name { display: none; }
  .hero-actions .cta-primary,
  .hero-actions .cta-ghost { flex: 1; }
  .feature-grid { grid-template-columns: 1fr; }
  .bottom-cta { flex-direction: column; align-items: flex-start; }
}

/* ===== 动效降级 ===== */
@media (prefers-reduced-motion: reduce) {
  .route-main,
  .live-dot,
  .flow-pulse,
  .flow-foot-bars i,
  .feature-card,
  .flow-card {
    animation: none !important;
  }
}
</style>
