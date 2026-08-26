<script setup lang="ts">
// 众仓 ZCNEST 品牌 LOGO
// 设计概念：
//  - "H" 形 = 货架立柱 + 天平衡杆（智能调度）
//  - 中心同心亮点 = 仓储调度中枢
//  - 底部轨道线 = AGV 行驶轨迹 / 仓库地面
// 渐变采用主品牌色（橘黄 #f97316 → 琥珀 #f59e0b），深浅主题下均清晰。

withDefaults(
  defineProps<{
    size?: number | string;
  }>(),
  { size: 24 }
);

// 为每个实例生成唯一渐变 id，避免多个 LOGO 同时渲染时引用冲突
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
      <linearGradient :id="gid" x1="0" y1="0" x2="48" y2="48" gradientUnits="userSpaceOnUse">
        <stop offset="0" stop-color="#f97316" />
        <stop offset="1" stop-color="#f59e0b" />
      </linearGradient>
      <linearGradient :id="`${gid}-h`" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#ffffff" />
        <stop offset="1" stop-color="#ffedd5" />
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
    <circle cx="24" cy="24.5" r="4.4" fill="#fed7aa" />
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
