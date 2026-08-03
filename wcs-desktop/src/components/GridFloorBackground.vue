<script setup lang="ts">
import { ref, onMounted, onUnmounted } from "vue";

const dark = ref(true);

function checkTheme() {
  dark.value = document.documentElement.getAttribute("data-theme") === "dark";
}

let mo: MutationObserver | null = null;

onMounted(() => {
  checkTheme();
  mo = new MutationObserver(checkTheme);
  mo.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme"] });
});

onUnmounted(() => {
  mo?.disconnect();
});
</script>

<template>
  <div class="grid-floor" :class="{ light: !dark }" />
</template>

<style scoped>
.grid-floor {
  position: fixed;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  opacity: 0.28;
  /* 仓库网格线 - 使用 CSS 透视网格 */
  background-image:
    /* 竖线 (aisle) */
    repeating-linear-gradient(
      90deg,
      rgba(106, 174, 212, 0.25) 0px,
      rgba(106, 174, 212, 0.25) 1px,
      transparent 1px,
      transparent 80px
    ),
    /* 横线 (row) */
    repeating-linear-gradient(
      0deg,
      rgba(106, 174, 212, 0.2) 0px,
      rgba(106, 174, 212, 0.2) 1px,
      transparent 1px,
      transparent 60px
    ),
    /* 次要竖线 */
    repeating-linear-gradient(
      90deg,
      rgba(106, 174, 212, 0.06) 0px,
      rgba(106, 174, 212, 0.06) 1px,
      transparent 1px,
      transparent 16px
    ),
    /* 次要横线 */
    repeating-linear-gradient(
      0deg,
      rgba(106, 174, 212, 0.05) 0px,
      rgba(106, 174, 212, 0.05) 1px,
      transparent 1px,
      transparent 12px
    );
  /* 透视变换：模拟俯视仓库 */
  transform: perspective(800px) rotateX(60deg) scaleY(2.2);
  transform-origin: center top;
  mask-image: radial-gradient(ellipse 70% 60% at 50% 40%, black 30%, transparent 70%);
  -webkit-mask-image: radial-gradient(ellipse 70% 60% at 50% 40%, black 30%, transparent 70%);
}

.grid-floor.light {
  opacity: 0.18;
  background-image:
    repeating-linear-gradient(
      90deg,
      rgba(37, 99, 235, 0.2) 0px,
      rgba(37, 99, 235, 0.2) 1px,
      transparent 1px,
      transparent 80px
    ),
    repeating-linear-gradient(
      0deg,
      rgba(37, 99, 235, 0.15) 0px,
      rgba(37, 99, 235, 0.15) 1px,
      transparent 1px,
      transparent 60px
    ),
    repeating-linear-gradient(
      90deg,
      rgba(37, 99, 235, 0.05) 0px,
      rgba(37, 99, 235, 0.05) 1px,
      transparent 1px,
      transparent 16px
    ),
    repeating-linear-gradient(
      0deg,
      rgba(37, 99, 235, 0.04) 0px,
      rgba(37, 99, 235, 0.04) 1px,
      transparent 1px,
      transparent 12px
    );
}
</style>
