<script setup lang="ts">
import { ref, onMounted } from "vue";
import { me } from "@/api/auth";
import WcsLogo from "@/components/WcsLogo.vue";

const displayName = ref("");
const username = ref("");
const today = ref("");

function pad2(n: number) {
  return String(n).padStart(2, "0");
}

onMounted(async () => {
  const d = new Date();
  today.value = `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
  try {
    const u = await me();
    displayName.value = u.displayName || u.username || "";
    username.value = u.username || "";
  } catch {
    /* 401 由 http.ts 统一跳登录 */
  }
});

defineOptions({ inheritAttrs: false });
</script>

<template>
  <div class="home-viz">
    <!-- 超大 LOGO 水印 -->
    <div class="viz-watermark" aria-hidden="true">
      <WcsLogo :size="300" />
    </div>

    <!-- 欢迎区 -->
    <div class="viz-greet">
      <span class="greet-tag mono anim" style="--i: 0">WCS · HOME</span>
      <h1 class="greet-hi anim" style="--i: 1">欢迎您，{{ displayName || "用户" }}</h1>
      <div class="greet-line anim" style="--i: 2"></div>
      <p class="greet-sub anim" style="--i: 3">Welcome, {{ username || "User" }} · Intelligent Warehouse Control System</p>
    </div>

    <!-- 右下角状态行 -->
    <div class="viz-status mono anim" style="--i: 4">
      <span>{{ today || "…" }}</span>
      <span class="status-sep">/</span>
      <span>v3.0 · Engine Ready</span>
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
}

/* LOGO 水印：右上，大而极淡，缓慢漂浮 */
.viz-watermark {
  position: absolute;
  top: -52px;
  right: -58px;
  opacity: 0.07;
  transform: rotate(-8deg);
  animation: wm-float 12s ease-in-out infinite;
  pointer-events: none;
}

/* 欢迎区：左对齐排版，制造非对称张力 */
.viz-greet {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  text-align: left;
  padding: 0 clamp(32px, 8vw, 96px);
  pointer-events: none;
}
.greet-tag {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 3px;
  color: var(--primary);
  padding: 4px 10px;
  border: 1px solid var(--primary-soft);
  border-radius: 999px;
  background: var(--primary-soft);
}
.greet-hi {
  margin: 20px 0 0;
  font-size: clamp(30px, 5vh, 54px);
  font-weight: 800;
  letter-spacing: 3px;
  line-height: 1.25;
  color: var(--text);
  max-width: 82%;
}
.greet-line {
  width: 64px;
  height: 3px;
  border-radius: 2px;
  margin: 22px 0 16px;
  background: linear-gradient(90deg, var(--primary), #38bdf8);
}
.greet-sub {
  margin: 0;
  font-size: 12.5px;
  font-weight: 500;
  letter-spacing: 1.6px;
  color: var(--text-muted);
}

/* 右下角状态行 */
.viz-status {
  position: absolute;
  right: 22px;
  bottom: 16px;
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 11px;
  letter-spacing: 1.5px;
  color: var(--text-muted);
  opacity: 0.85;
}
.status-sep {
  color: var(--border-strong);
}

/* 入场动效：依次上浮（ease-out-quart） */
.anim {
  animation: fade-up 0.65s cubic-bezier(0.25, 1, 0.5, 1) both;
  animation-delay: calc(var(--i) * 0.09s);
}
@keyframes fade-up {
  from { opacity: 0; transform: translateY(16px); }
  to { opacity: 1; transform: translateY(0); }
}
@keyframes wm-float {
  0%, 100% { transform: rotate(-8deg) translateY(0); }
  50% { transform: rotate(-8deg) translateY(-14px); }
}

/* 尊重系统减弱动效设置 */
@media (prefers-reduced-motion: reduce) {
  .anim,
  .viz-watermark {
    animation: none;
  }
}
</style>
