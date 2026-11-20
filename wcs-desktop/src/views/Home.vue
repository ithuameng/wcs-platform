<script setup lang="ts">
import WcsLogo from "@/components/WcsLogo.vue";
import { Activity, Boxes, Cpu, LayoutGrid, TriangleAlert } from "lucide-vue-next";

defineOptions({ inheritAttrs: false });

/** 功能地图：key 与 App.vue 的 PageKey 一致，点击后由框架层执行跳转 */
const shortcuts = [
  { title: "网格视图", path: "运营 › 库位", icon: LayoutGrid, key: "grid" },
  { title: "任务监控", path: "运营 › 任务", icon: Activity, key: "monitor" },
  { title: "异常中心", path: "运营 › 任务", icon: TriangleAlert, key: "exception" },
  { title: "蓄单池", path: "运营 › 任务", icon: Boxes, key: "pool" },
  { title: "监控看板", path: "设备 › 运行监控", icon: Cpu, key: "plcDashboard" },
];

const emit = defineEmits<{ (e: "navigate", key: string): void }>();
</script>

<template>
  <div class="home-viz">
    <!-- 品牌水印：仅在空间充足时作为背景层出现 -->
    <div class="viz-watermark" aria-hidden="true">
      <div class="wm-tilt">
        <WcsLogo :size="280" />
      </div>
    </div>

    <div class="viz-content">
      <!-- 欢迎区 -->
      <section class="viz-greet">
        <h1 class="greet-hi anim" style="--i: 0">欢迎您使用智能仓储控制系统</h1>
        <div class="greet-line anim" style="--i: 1"></div>
        <p class="greet-sub anim" style="--i: 2">Welcome · Intelligent Warehouse Control System</p>
      </section>

      <!-- 功能地图：点击由框架层跳转到对应页面 -->
      <section class="viz-guide">
        <p class="guide-label anim" style="--i: 3">常用功能入口</p>
        <div class="guide-grid">
          <button
            v-for="(item, i) in shortcuts"
            :key="item.title"
            type="button"
            class="guide-card anim"
            :style="{ '--i': 4 + i }"
            :title="`跳转到${item.title}`"
            @click="emit('navigate', item.key)"
          >
            <component :is="item.icon" :size="17" class="guide-icon" />
            <div class="guide-body">
              <strong>{{ item.title }}</strong>
              <span>{{ item.path }}</span>
            </div>
          </button>
        </div>
        <p class="guide-foot anim" style="--i: 9">快捷键可在 工具 → 快捷键配置 中自定义</p>
      </section>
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
  background:
    radial-gradient(70% 90% at 100% 0%, var(--primary-soft), transparent 70%),
    var(--surface);
}

/* 巨型 Logo 水印：固定低透明度背景层，颜色/轮廓均由主题令牌派生 */
.viz-watermark {
  position: absolute;
  top: -56px;
  right: -64px;
  pointer-events: none;
}
.wm-tilt {
  opacity: 0.055;
  transform: rotate(-7deg);
  filter: drop-shadow(0 0 1px color-mix(in srgb, var(--text) 20%, transparent));
}
[data-theme="dark"] .wm-tilt {
  opacity: 0.18;
}

/* 内容区：欢迎文案 + 功能地图 */
.viz-content {
  position: relative;
  z-index: 1;
  box-sizing: border-box;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(28px, 5vw, 72px);
  padding: clamp(32px, 6vw, 88px);
}

/* 欢迎区：左对齐排版，制造非对称张力 */
.viz-greet {
  flex: 1 1 auto;
  min-width: 0;
}
.greet-hi {
  margin: 0;
  font-size: clamp(26px, 3.6vw, 44px);
  font-weight: 650;
  letter-spacing: -0.01em;
  line-height: 1.3;
  color: var(--text);
}
.greet-line {
  width: 48px;
  height: 2px;
  border-radius: 2px;
  margin: 20px 0 14px;
  background: linear-gradient(90deg, var(--primary), transparent);
}
.greet-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.2px;
  color: var(--text-muted);
}

/* 功能地图：按钮卡片，点击跳转 */
.viz-guide {
  flex: 0 0 auto;
  width: min(440px, 42%);
}
.guide-label {
  margin: 0 0 12px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
}
.guide-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.guide-card {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  width: 100%;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: color-mix(in srgb, var(--surface-2) 60%, transparent);
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease;
}
.guide-card:hover {
  transform: translateY(-2px);
  border-color: color-mix(in srgb, var(--primary) 40%, var(--border));
}
/* 5 张卡在两列布局下最后一张落单：让“监控看板”横跨整行收口 */
.guide-card:last-child {
  grid-column: 1 / -1;
}
.guide-icon {
  flex-shrink: 0;
  margin-top: 1px;
  color: var(--primary);
}
.guide-body {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.guide-body strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.guide-body span {
  font-size: 11px;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.guide-foot {
  margin: 14px 0 0;
  font-size: 11px;
  color: var(--text-muted);
}

/* 依次上浮入场（ease-out-quart） */
.anim {
  animation: fade-up 0.36s cubic-bezier(0.16, 1, 0.3, 1) both;
  animation-delay: calc(var(--i) * 0.05s);
}
@keyframes fade-up {
  from { opacity: 0; transform: translateY(10px); }
  to { opacity: 1; transform: translateY(0); }
}

/* 窄屏：纵向排列，功能地图两列，水印让位 */
@media (max-width: 900px) {
  .viz-content {
    flex-direction: column;
    align-items: stretch;
    justify-content: center;
    gap: clamp(20px, 4vh, 36px);
    padding: clamp(24px, 5vw, 48px);
  }
  .viz-guide {
    width: 100%;
  }
  .greet-hi {
    font-size: clamp(24px, 5vw, 36px);
  }
  .viz-watermark {
    display: none;
  }
}

/* 矮屏：压缩留白并隐藏水印，保持无滚动条 */
@media (max-height: 700px) {
  .viz-watermark {
    display: none;
  }
  .viz-content {
    padding: 22px 28px;
    gap: 18px;
  }
  .greet-line {
    margin: 12px 0 10px;
  }
  .guide-card {
    padding: 9px 11px;
  }
  .guide-foot {
    margin-top: 8px;
  }
}

/* 尊重系统减弱动效设置 */
@media (prefers-reduced-motion: reduce) {
  .anim {
    animation: none;
  }
  .guide-card {
    transition: none;
  }
}
</style>
