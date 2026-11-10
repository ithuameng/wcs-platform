<script setup lang="ts">
import { ref, onMounted } from "vue";
import { me } from "@/api/auth";
import WcsLogo from "@/components/WcsLogo.vue";

const displayName = ref("");
const username = ref("");

onMounted(async () => {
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
    <!-- 超大 LOGO 水印：全息投影感 -->
    <div class="viz-watermark" aria-hidden="true">
      <i class="wm-glow"></i>
      <div class="wm-tilt">
        <WcsLogo :size="300" />
      </div>
    </div>

    <!-- 欢迎区 -->
    <div class="viz-greet">
      <span class="greet-tag mono anim" style="--i: 0">WCS · HOME</span>
      <h1 class="greet-hi anim" style="--i: 1">欢迎您，{{ displayName || "用户" }}</h1>
      <div class="greet-line anim" style="--i: 2"></div>
      <p class="greet-sub anim" style="--i: 3">Welcome, {{ username || "User" }} · Intelligent Warehouse Control System</p>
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

/* LOGO 水印：右上，全息投影感（3D 摆动 + 辉光呼吸） */
.viz-watermark {
  position: absolute;
  top: -52px;
  right: -58px;
  perspective: 900px;
  pointer-events: none;
}
.wm-glow {
  position: absolute;
  inset: -60px;
  background: radial-gradient(
    closest-side,
    color-mix(in srgb, var(--primary) 45%, transparent),
    transparent 72%
  );
  filter: blur(56px);
  animation: wm-glow 14s ease-in-out infinite;
}
.wm-tilt {
  position: relative;
  opacity: 0.08;
  transform-style: preserve-3d;
  animation: wm-holo 14s ease-in-out infinite;
}
@keyframes wm-holo {
  0% {
    transform: rotate(-8deg) rotateY(-18deg) rotateX(6deg) translateY(0);
    opacity: 0.06;
  }
  50% {
    transform: rotate(-8deg) rotateY(14deg) rotateX(-5deg) translateY(-16px);
    opacity: 0.11;
  }
  100% {
    transform: rotate(-8deg) rotateY(-18deg) rotateX(6deg) translateY(0);
    opacity: 0.06;
  }
}
@keyframes wm-glow {
  0%, 100% { opacity: 0.25; transform: scale(0.96); }
  50% { opacity: 0.5; transform: scale(1.04); }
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

/* 入场动效：依次上浮（ease-out-quart） */
.anim {
  animation: fade-up 0.65s cubic-bezier(0.25, 1, 0.5, 1) both;
  animation-delay: calc(var(--i) * 0.09s);
}
@keyframes fade-up {
  from { opacity: 0; transform: translateY(16px); }
  to { opacity: 1; transform: translateY(0); }
}
/* 尊重系统减弱动效设置 */
@media (prefers-reduced-motion: reduce) {
  .anim,
  .wm-tilt,
  .wm-glow {
    animation: none;
  }
}
</style>
