<script setup lang="ts">
const statusItems = [
  { label: "CORE ENGINE", tone: "success" },
  { label: "AGV LINK", tone: "warning" },
  { label: "PLC BUS", tone: "success" },
  { label: "DATA SYNC", tone: "warning" },
  { label: "SHELTER POOL", tone: "success" },
];
</script>

<template>
  <div class="home-page">
    <!-- 中央欢迎区 -->
    <div class="welcome">
      <div class="eyebrow">
        <span class="eyebrow-line" />
        <span class="eyebrow-text">HELMNEX CONTROL SYSTEM</span>
        <span class="eyebrow-line" />
      </div>

      <h1 class="title">
        欢迎使用 <span class="grad">衡枢</span> 智能仓储控制系统
      </h1>

      <div class="divider">
        <span class="divider-core" />
      </div>

      <p class="subtitle mono">HelmNex · Warehouse Control System</p>

      <div class="status-row">
        <div v-for="s in statusItems" :key="s.label" class="status-item">
          <i class="status-dot" :class="s.tone" />
          <span class="status-label">{{ s.label }}</span>
        </div>
      </div>
    </div>

  </div>
</template>

<style scoped>
.home-page {
  position: relative;
  height: 100%;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* ===== 中央欢迎区 ===== */
.welcome {
  position: relative;
  z-index: 2;
  text-align: center;
  padding: 0 40px;
  animation: fadeUp 0.9s ease both;
}
@keyframes fadeUp {
  from { opacity: 0; transform: translateY(16px); }
  to { opacity: 1; transform: translateY(0); }
}

.eyebrow {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 15px;
  margin-bottom: 28px;
}
.eyebrow-line {
  width: 72px;
  height: 1px;
  background: linear-gradient(90deg, transparent, var(--primary));
}
.eyebrow-line:last-child {
  background: linear-gradient(90deg, var(--primary), transparent);
}
.eyebrow-text {
  font-size: 12.5px;
  font-weight: 700;
  letter-spacing: 3.5px;
  color: var(--primary);
  font-family: var(--mono);
}

.title {
  margin: 0 0 26px;
  font-size: 48px;
  font-weight: 800;
  letter-spacing: 1px;
  color: var(--text);
  text-shadow: 0 0 32px var(--primary-soft);
}
.grad {
  background: linear-gradient(92deg, var(--primary), var(--accent));
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  filter: drop-shadow(0 0 14px var(--primary-soft));
}

.divider {
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 25px;
}
.divider-core {
  position: relative;
  width: 240px;
  height: 2px;
  border-radius: 2px;
  background: linear-gradient(90deg, transparent, var(--primary), var(--accent), transparent);
  overflow: visible;
}
.divider-core::after {
  content: "";
  position: absolute;
  top: 50%;
  left: 50%;
  width: 9px;
  height: 9px;
  transform: translate(-50%, -50%) rotate(45deg);
  background: var(--accent);
  box-shadow: 0 0 12px var(--accent);
}

.subtitle {
  margin: 0 0 40px;
  font-size: 16.5px;
  letter-spacing: 4.5px;
  color: var(--text-2);
}

/* ===== 状态指示灯 ===== */
.status-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 28px;
  flex-wrap: wrap;
}
.status-item {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 15px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}
.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}
.status-dot.success {
  background: var(--success);
  box-shadow: 0 0 8px var(--success);
  animation: breathe 2.4s ease-in-out infinite;
}
.status-dot.warning {
  background: var(--warning);
  box-shadow: 0 0 8px var(--warning);
  animation: breathe 1.4s ease-in-out infinite;
}
@keyframes breathe {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.35; }
}
.status-label {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 1.5px;
  color: var(--text-2);
  font-family: var(--mono);
}

</style>
