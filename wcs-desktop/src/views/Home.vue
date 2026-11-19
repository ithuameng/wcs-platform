<script setup lang="ts">
import WcsLogo from "@/components/WcsLogo.vue";

defineOptions({ inheritAttrs: false });
</script>

<template>
  <div class="home-viz">
    <!-- 超大 LOGO 水印：全息投影感 -->
    <div class="viz-watermark" aria-hidden="true">
      <div class="wm-tilt">
        <WcsLogo :size="300" />
      </div>
    </div>

    <!-- 欢迎区 -->
    <div class="viz-greet">
      <h1 class="greet-hi anim" style="--i: 0">欢迎您使用智能仓储控制系统</h1>
      <div class="greet-line anim" style="--i: 1"></div>
      <p class="greet-sub anim" style="--i: 2">Welcome · Intelligent Warehouse Control System</p>
    </div>
  </div>
</template>

<style scoped>
.home-viz {
  position: relative;
  height: 100%;
  min-height: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
  background-color: var(--surface);
}

/* LOGO 水印：右上，全息投影感（3D 摆动） */
.viz-watermark {
  position: absolute;
  top: -52px;
  right: -58px;
  perspective: 900px;
  pointer-events: none;
}
.wm-tilt {
  position: relative;
  opacity: 0.08;
  transform-style: preserve-3d;
  animation: wm-holo 14s ease-in-out infinite;
}
/* 透明度参数化：亮/暗主题分别取值（暗色下 LOGO 底色与页面底近同色，需更实 + 轮廓光） */
.wm-tilt { --wm-o-low: 0.06; --wm-o-high: 0.11; }
@keyframes wm-holo {
  0% {
    transform: rotate(-8deg) rotateY(-18deg) rotateX(6deg) translateY(0);
    opacity: var(--wm-o-low);
  }
  50% {
    transform: rotate(-8deg) rotateY(14deg) rotateX(-5deg) translateY(-16px);
    opacity: var(--wm-o-high);
  }
  100% {
    transform: rotate(-8deg) rotateY(-18deg) rotateX(6deg) translateY(0);
    opacity: var(--wm-o-low);
  }
}


/* ===== 暗色主题适配 =====
   LOGO 底色（#0f172a 系）与暗色页面底（#131418）几乎同色，原 8% 透明度会完全融进背景。
   处理：提高不透明度露出底块轮廓 + 浅色 drop-shadow 勾边分离层次。 */
[data-theme="dark"] .wm-tilt {
  --wm-o-low: 0.14;
  --wm-o-high: 0.22;
  filter:
    drop-shadow(0 0 1px rgba(226, 232, 240, 0.22))
    drop-shadow(0 14px 44px rgba(249, 115, 22, 0.16));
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
.greet-hi {
  margin: 20px 0 0;
  font-size: clamp(30px, 5vh, 54px);
  font-weight: 600;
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
  .wm-tilt {
    animation: none;
  }
}
</style>
