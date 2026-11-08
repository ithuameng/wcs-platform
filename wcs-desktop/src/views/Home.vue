<script setup lang="ts">
defineOptions({ inheritAttrs: false });
</script>

<template>
  <div class="home-viz">
    <!-- 欢迎词居中，背景仅保留网格 -->
    <div class="viz-greet">
      <h1 class="greet-hi">欢迎使用智能仓储控制系统</h1>
      <div class="greet-line"></div>
      <p class="greet-sub">Welcome to Intelligent Warehouse Control System</p>
    </div>
  </div>
</template>

<style scoped>
.home-viz {
  position: relative;
  height: 100%;
  min-height: 0;
  border: 1px solid var(--border);
  border-radius: 10px;
  overflow: hidden;
  background-color: var(--surface);
  /* 底噪网格铺满整张卡片 */
  background-image:
    repeating-linear-gradient(to right, var(--grid-line, var(--border)) 0 1px, transparent 1px 28px),
    repeating-linear-gradient(to bottom, var(--grid-line, var(--border)) 0 1px, transparent 1px 28px);
}
@supports (color: color-mix(in srgb, red 50%, transparent)) {
  .home-viz {
    --grid-line: color-mix(in srgb, var(--border) 50%, transparent);
  }
}

/* 欢迎词：整卡居中 */
.viz-greet {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 0 24px;
  pointer-events: none;
}
.greet-hi {
  margin: 0;
  font-size: clamp(24px, 3.6vh, 38px);
  font-weight: 700;
  letter-spacing: 3px;
  text-indent: 3px;
  line-height: 1.3;
  color: var(--text);
}
.greet-line {
  width: 56px;
  height: 2px;
  border-radius: 2px;
  margin: 12px auto 10px;
  background: var(--border-strong);
}
.greet-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.4px;
  text-indent: 1.4px;
  color: var(--text-muted);
}
</style>
