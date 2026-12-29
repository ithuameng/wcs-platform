<script setup lang="ts">
import type { Component } from "vue";
import { CircleDashed } from "lucide-vue-next";

/**
 * 通用空状态（全项目唯一实现，页面禁止再手写 empty/center-msg/table-empty 等）。
 * 依赖全局 style.css 的 .empty-state / .empty-title / .empty-hint。
 * 挂载方式由父级决定：普通块、absolute 覆盖层、td 内均可。
 *
 * - 默认大空态用内置「空箱」小插画（多层 SVG，主题变量配色 + 浮动微动效），
 *   显式传 icon（lucide 组件）可覆盖为图标，传 null 表示无图标
 * - size="sm"：紧凑变体（小图标单行横排），用于抽屉/弹窗/侧栏等内嵌场景
 */
withDefaults(
  defineProps<{
    title?: string;
    hint?: string;
    /** 可选图标（lucide 组件），缺省用内置插画（md）或小图标（sm），显式传 null 表示无图标 */
    icon?: Component | null;
    /** md=默认大空态（插画）；sm=内嵌紧凑形态 */
    size?: "md" | "sm";
  }>(),
  { icon: undefined, size: "md" },
);
</script>

<template>
  <div class="empty-state" :class="{ 'empty-sm': size === 'sm' }">
    <div
      v-if="icon !== null"
      class="empty-visual"
      :class="{ 'is-icon': !!icon || size === 'sm' }"
    >
      <!-- md 默认：内置插画（打开的空箱 + 浮动点缀） -->
      <svg v-if="!icon && size !== 'sm'" class="empty-art" viewBox="0 0 120 92" fill="none" aria-hidden="true">
        <!-- 箱体内部（开口透视面） -->
        <path d="M40 50 L48 41 H72 L80 50 Z" fill="color-mix(in srgb, var(--text-muted) 16%, transparent)" />
        <!-- 箱体正面 -->
        <path
          d="M40 50 H80 V72 Q80 76 76 76 H44 Q40 76 40 72 Z"
          fill="color-mix(in srgb, var(--text-muted) 8%, transparent)"
          stroke="var(--border-strong)"
          stroke-width="1.5"
          stroke-linejoin="round"
        />
        <!-- 开口边缘 -->
        <path d="M40 50 L48 41 H72 L80 50" stroke="var(--border-strong)" stroke-width="1.5" stroke-linejoin="round" />
        <!-- 虚线：暗示"空" -->
        <path d="M52 62 H68" stroke="var(--border-strong)" stroke-width="1.5" stroke-linecap="round" stroke-dasharray="3 4" />
        <!-- 浮动点缀（主题色，微动效） -->
        <circle class="art-dot a" cx="94" cy="34" r="3" fill="var(--primary)" />
        <circle class="art-dot b" cx="24" cy="42" r="2.5" fill="var(--primary)" opacity="0.4" />
        <path
          class="art-spark"
          d="M100 50 l1.7 3.8 3.8 1.7 -3.8 1.7 -1.7 3.8 -1.7 -3.8 -3.8 -1.7 3.8 -1.7 Z"
          fill="var(--primary)"
          opacity="0.55"
        />
      </svg>
      <component :is="icon ?? CircleDashed" v-else :size="size === 'sm' ? 15 : 24" class="empty-ico" />
    </div>
    <p v-if="title" class="empty-title">{{ title }}</p>
    <p v-if="hint" class="empty-hint">{{ hint }}</p>
    <slot />
  </div>
</template>

<style scoped>
.empty-ico {
  color: var(--text-muted);
  opacity: 0.7;
  margin-bottom: 2px;
}

/* 图标态：柔和的虚线圆底，让普通 lucide 图标的空态也有一点质感 */
.empty-visual {
  display: grid;
  place-items: center;
}
.empty-visual.is-icon {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  border: 1px dashed var(--border-strong);
  background: var(--surface-2);
}
.empty-visual.is-icon .empty-ico {
  margin-bottom: 0;
  opacity: 0.85;
}

/* 内置插画：无背景，尺寸克制，随主题变量变色 */
.empty-art {
  width: 88px;
  height: auto;
  display: block;
  margin-bottom: 4px;
}

/* 空态内嵌操作按钮：与提示文案留出呼吸感 */
.empty-state :slotted(.btn),
.empty-state :slotted(button) {
  margin-top: 8px;
}
.art-dot.a {
  animation: art-float 3.2s ease-in-out infinite alternate;
}
.art-dot.b {
  animation: art-float 3.8s ease-in-out 0.6s infinite alternate;
}
.art-spark {
  animation: art-twinkle 2.8s ease-in-out infinite;
}
@keyframes art-float {
  from {
    transform: translateY(0);
  }
  to {
    transform: translateY(-4px);
  }
}
@keyframes art-twinkle {
  0%,
  100% {
    opacity: 0.25;
  }
  50% {
    opacity: 0.7;
  }
}

/* 紧凑变体：单行横排，适合抽屉/弹窗/侧栏等狭小空间 */
.empty-state.empty-sm {
  flex-direction: row;
  flex-wrap: wrap;
  justify-content: center;
  gap: 6px;
  padding: 14px 12px;
}
.empty-sm .empty-ico {
  margin-bottom: 0;
}
.empty-sm .empty-visual.is-icon {
  width: 28px;
  height: 28px;
}
.empty-sm .empty-title {
  font-size: 12.5px;
  font-weight: 500;
}
.empty-sm .empty-hint {
  font-size: 12px;
}
/* 同时有标题和提示时，提示换行到下一行整体居中 */
.empty-sm .empty-hint:not(:first-child) {
  flex-basis: 100%;
  text-align: center;
}

@media (prefers-reduced-motion: reduce) {
  .art-dot,
  .art-spark {
    animation: none;
  }
}
</style>
