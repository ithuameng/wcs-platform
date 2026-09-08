<script setup lang="ts">
// 众仓 ZCNEST 品牌 LOGO
// 设计概念：
//  - "Z" 形 = ZCNEST 首字母，同时表现仓库货架结构（三横 = 层架，斜线 = 货物流动）
//  - 深色底 + 白色 Z 标 = 简洁、现代、科技感
//  - 橙色亮点 = 品牌色点缀，喻示智能调度中枢
// 深浅主题下均清晰可辨。

withDefaults(
  defineProps<{
    size?: number | string;
  }>(),
  { size: 24 }
);

let seq = 0;
const gid = `zcnest-${Date.now().toString(36)}-${seq++}`;
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 48 48"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    role="img"
    aria-label="ZCNEST 众仓"
  >
    <defs>
      <linearGradient :id="`${gid}-bg`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="#1e293b" />
        <stop offset="100%" stop-color="#0f172a" />
      </linearGradient>
      <linearGradient :id="`${gid}-accent`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="#f97316" />
        <stop offset="100%" stop-color="#ea580c" />
      </linearGradient>
    </defs>

    <!-- 深色科技感底色 -->
    <rect x="2" y="2" width="44" height="44" rx="12" :fill="`url(#${gid}-bg)`" />

    <!-- Z 形标志：ZCNEST 首字母，同时表现货架结构 -->
    <path
      d="M14 16h20L14 32h20"
      stroke="white"
      stroke-width="4.5"
      stroke-linecap="round"
      stroke-linejoin="round"
    />

    <!-- 品牌色点缀：智能调度中枢 -->
    <circle cx="34" cy="16" r="2.5" :fill="`url(#${gid}-accent)`" />
  </svg>
</template>