<script setup lang="ts">
// 衡枢 HelmNex 品牌 LOGO
// 设计概念：
//  - "H" 形 = 货架立柱 + 天平衡杆（"衡"：权衡调度）
//  - 中心同心亮点 = 枢轴（"枢"：调度中枢）
//  - 底部轨道线 = AGV 行驶轨迹 / 仓库地面
// 渐变采用主品牌色（蓝 #2563eb → 青 #06b6d4），深浅主题下均清晰。

withDefaults(
  defineProps<{
    size?: number | string;
  }>(),
  { size: 24 }
);

// 为每个实例生成唯一渐变 id，避免多个 LOGO 同时渲染时引用冲突
let seq = 0;
const gid = `helmnx-${Date.now().toString(36)}-${seq++}`;
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 48 48"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    role="img"
    aria-label="衡枢 HelmNex"
  >
    <defs>
      <linearGradient :id="gid" x1="0" y1="0" x2="48" y2="48" gradientUnits="userSpaceOnUse">
        <stop offset="0" stop-color="#2563eb" />
        <stop offset="1" stop-color="#06b6d4" />
      </linearGradient>
      <linearGradient :id="`${gid}-h`" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#ffffff" />
        <stop offset="1" stop-color="#dbeafe" />
      </linearGradient>
    </defs>

    <!-- 渐变底 -->
    <rect x="2" y="2" width="44" height="44" rx="12" :fill="`url(#${gid})`" />

    <!-- H 形：货架立柱 + 衡杆 -->
    <path
      d="M15 33V16m0 8.5h18M33 16v17"
      :stroke="`url(#${gid}-h)`"
      stroke-width="4.6"
      stroke-linecap="round"
      stroke-linejoin="round"
    />

    <!-- 枢轴亮点 -->
    <circle cx="24" cy="24.5" r="4.4" fill="#a5f3fc" />
    <circle cx="24" cy="24.5" r="1.9" fill="#ffffff" />

    <!-- AGV 轨道 -->
    <path
      d="M10 39h28"
      :stroke="`url(#${gid}-h)`"
      stroke-width="3.2"
      stroke-linecap="round"
      opacity="0.85"
    />
  </svg>
</template>
