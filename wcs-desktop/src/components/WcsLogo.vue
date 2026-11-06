<script setup lang="ts">
// 任务编排 LOGO（与首页「任务编排 · 分步执行」动画同源）
// 设计概念：
//  - 折线路径 = 一个任务从 A 经中转节点编排到 B 的完整路径
//  - 灰线为未走完的路径，橙色段为已执行进度
//  - 两个圆点 = 中转节点（蓄单/策略匹配），末端实心货箱 = 正在执行的货物
//  - 货箱外一圈橙色光晕，取自首页动画里货物的高亮效果

withDefaults(
  defineProps<{
    size?: number | string;
  }>(),
  { size: 24 }
);

let seq = 0;
const gid = `flow-${Date.now().toString(36)}-${seq++}`;
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 48 48"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    role="img"
    aria-label="智能仓储控制系统"
  >
    <defs>
      <linearGradient :id="`${gid}-bg`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="#1e293b" />
        <stop offset="100%" stop-color="#0f172a" />
      </linearGradient>
      <linearGradient :id="`${gid}-accent`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="#fb923c" />
        <stop offset="100%" stop-color="#ea580c" />
      </linearGradient>
      <radialGradient :id="`${gid}-glow`">
        <stop offset="0%" stop-color="#f97316" stop-opacity="0.45" />
        <stop offset="100%" stop-color="#f97316" stop-opacity="0" />
      </radialGradient>
    </defs>

    <!-- 深色科技感底色 -->
    <rect x="2" y="2" width="44" height="44" rx="12" :fill="`url(#${gid}-bg)`" />

    <!-- 编排路径：未执行部分 -->
    <path
      d="M9 17H22V31H34"
      stroke="#64748b"
      stroke-width="3"
      stroke-linecap="round"
      stroke-linejoin="round"
      opacity="0.9"
    />

    <!-- 编排路径：已执行进度（沿路径着色，2/3 处） -->
    <path
      d="M9 17H22V31H34"
      :stroke="`url(#${gid}-accent)`"
      stroke-width="3"
      stroke-linecap="round"
      stroke-linejoin="round"
      stroke-dasharray="26 100"
    />

    <!-- 起点 A -->
    <circle cx="9" cy="17" r="2.2" fill="#e2e8f0" />

    <!-- 中转节点 -->
    <circle cx="22" cy="17" r="2.6" fill="#0f172a" stroke="#e2e8f0" stroke-width="2" />
    <circle cx="22" cy="31" r="2.2" fill="#0f172a" stroke="#94a3b8" stroke-width="1.8" />

    <!-- 货物光晕 -->
    <circle cx="34" cy="31" r="9.5" :fill="`url(#${gid}-glow)`" />

    <!-- 正在执行的货箱 -->
    <rect
      x="28.5"
      y="27"
      width="11"
      height="8"
      rx="2.4"
      :fill="`url(#${gid}-accent)`"
      stroke="#0f172a"
      stroke-width="1"
    />
  </svg>
</template>
