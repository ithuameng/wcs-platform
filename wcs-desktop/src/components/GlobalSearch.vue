<script setup lang="ts">
import { watch, nextTick, ref, computed } from "vue";
import { Search, MapPin, Activity, Layers, ArrowRight, Loader } from "lucide-vue-next";
import { useGlobalSearch, type SearchResult } from "@/composables/useGlobalSearch";

const emit = defineEmits<{
  navigate: [pageKey: string, payload?: Record<string, any>];
}>();

const gs = useGlobalSearch();
const inputRef = ref<HTMLInputElement | null>(null);

const idx = computed(() => gs.selectedIndex.value);
const resultList = computed(() => gs.results.value);

/* 自动聚焦 */
watch(
  () => gs.isOpen.value,
  async (v) => {
    if (v) {
      await nextTick();
      inputRef.value?.focus();
    }
  },
);

/* 修正 index 越界 */
watch(
  () => resultList.value.length,
  (len) => {
    if (gs.selectedIndex.value >= len) gs.selectedIndex.value = Math.max(0, len - 1);
  },
);

/* 滚动到选中项 */
watch(idx, () => {
  const el = document.querySelector(".gs-item--active") as HTMLElement | null;
  el?.scrollIntoView({ block: "nearest" });
});

/* 搜索结果按类型着色 */
type TypeColor = { dot: string; icon: string; bg: string };
const TYPE_STYLE: Record<SearchResult["type"], TypeColor> = {
  position: { dot: "#3b82f6", icon: "text-blue-400", bg: "rgba(59,130,246,0.1)" },
  task: { dot: "#00ffff", icon: "text-cyan-400", bg: "rgba(0,255,255,0.08)" },
  pool: { dot: "#f59e0b", icon: "text-amber-400", bg: "rgba(245,158,11,0.1)" },
  action: { dot: "#9ca3af", icon: "text-gray-400", bg: "rgba(156,163,175,0.08)" },
};

function getIcon(r: SearchResult) {
  switch (r.type) {
    case "position":
      return MapPin;
    case "task":
      return Activity;
    case "pool":
      return Layers;
    case "action":
      return ArrowRight;
  }
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === "ArrowDown") {
    e.preventDefault();
    gs.moveSelection(1);
  } else if (e.key === "ArrowUp") {
    e.preventDefault();
    gs.moveSelection(-1);
  } else if (e.key === "Enter") {
    e.preventDefault();
    const r = gs.confirm();
    if (r) emit("navigate", r.pageKey, r.payload);
  } else if (e.key === "Escape") {
    gs.close();
  }
}

function onClickItem(index: number) {
  gs.selectedIndex.value = index;
  const r = gs.confirm();
  if (r) emit("navigate", r.pageKey, r.payload);
}

function onBackdropClick() {
  gs.close();
}
</script>

<template>
  <Teleport to="body">
    <Transition name="gs-panel">
      <div v-if="gs.isOpen.value" class="gs-backdrop" @click="onBackdropClick">
        <div class="gs-panel" @click.stop>
          <!-- 搜索框 -->
          <div class="gs-input-wrap">
            <Search :size="18" class="gs-input-icon" />
            <input
              ref="inputRef"
              v-model="gs.query.value"
              type="text"
              class="gs-input"
              placeholder="搜索库位、任务、订单、AGV…"
              autocomplete="off"
              spellcheck="false"
              @keydown="onKeydown"
            />
            <kbd class="gs-hint">Esc</kbd>
          </div>

          <!-- 结果列表 -->
          <div class="gs-results">
            <!-- 加载中 -->
            <div v-if="gs.loading.value" class="gs-status">
              <Loader :size="16" class="gs-spin" /> 加载中…
            </div>

            <!-- 空提示 -->
            <div
              v-else-if="!gs.query.value.trim()"
              class="gs-status gs-status--hint"
            >
              输入关键字搜索库位、任务、订单…
            </div>

            <!-- 无结果 -->
            <div
              v-else-if="resultList.length === 0"
              class="gs-status gs-status--empty"
            >
              未找到匹配结果
            </div>

            <!-- 结果项 -->
            <template v-else>
              <div
                v-for="(r, i) in resultList"
                :key="r.id"
                class="gs-item"
                :class="{ 'gs-item--active': i === idx }"
                :style="{
                  '--gs-dot': TYPE_STYLE[r.type].dot,
                  '--gs-bg': TYPE_STYLE[r.type].bg,
                }"
                @click="onClickItem(i)"
                @mouseenter="gs.selectedIndex.value = i"
              >
                <div class="gs-item-left">
                  <component :is="getIcon(r)" :size="16" :class="'gs-item-icon ' + TYPE_STYLE[r.type].icon" />
                  <span class="gs-item-label">{{ r.label }}</span>
                </div>
                <span class="gs-item-desc">{{ r.desc }}</span>
              </div>
            </template>
          </div>

          <!-- 底部提示 -->
          <div v-if="resultList.length > 0" class="gs-footer">
            <span><kbd>↑↓</kbd> 导航</span>
            <span><kbd>Enter</kbd> 跳转</span>
            <span><kbd>Esc</kbd> 关闭</span>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
/* ---- 遮罩 ---- */
.gs-backdrop {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background: rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(3px);
  display: flex;
  justify-content: center;
  padding-top: 14vh;
}

/* ---- 面板 ---- */
.gs-panel {
  width: 580px;
  max-width: 94vw;
  max-height: 68vh;
  background: var(--surface, #1a1c22);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.5);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  align-self: flex-start;
}

/* ---- 搜索框 ---- */
.gs-input-wrap {
  display: flex;
  align-items: center;
  padding: 14px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  gap: 10px;
}
.gs-input-icon {
  color: var(--text-secondary, #9ca3af);
  flex-shrink: 0;
}
.gs-input {
  flex: 1;
  background: transparent;
  border: none;
  outline: none;
  font-size: 15px;
  color: var(--text, #e5e7eb);
  caret-color: #00ffff;
}
.gs-input::placeholder {
  color: var(--text-secondary, #6b7280);
}
.gs-hint {
  font-size: 11px;
  padding: 2px 7px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  color: var(--text-secondary, #6b7280);
  font-family: inherit;
  flex-shrink: 0;
}

/* ---- 结果区 ---- */
.gs-results {
  flex: 1;
  overflow-y: auto;
  padding: 6px;
  min-height: 60px;
  max-height: 42vh;
}
.gs-results::-webkit-scrollbar {
  width: 5px;
}
.gs-results::-webkit-scrollbar-thumb {
  background: rgba(255, 255, 255, 0.12);
  border-radius: 3px;
}

/* ---- 状态文字 ---- */
.gs-status {
  padding: 28px 16px;
  text-align: center;
  color: var(--text-secondary, #6b7280);
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}
.gs-status--hint {
  color: rgba(255, 255, 255, 0.28);
  font-size: 14px;
}

/* ---- 结果项 ---- */
.gs-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.12s;
  margin-bottom: 2px;
}
.gs-item:hover,
.gs-item--active {
  background: var(--gs-bg, rgba(255, 255, 255, 0.05));
}
.gs-item--active {
  outline: 1px solid var(--gs-dot, #00ffff);
  outline-offset: -1px;
}
.gs-item-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  min-width: 0;
}
.gs-item-icon {
  flex-shrink: 0;
}
.gs-item-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--text, #e5e7eb);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.gs-item-desc {
  font-size: 12px;
  color: var(--text-secondary, #6b7280);
  white-space: nowrap;
  margin-left: 12px;
  flex-shrink: 0;
  max-width: 50%;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---- 底部 ---- */
.gs-footer {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 8px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
  font-size: 11px;
  color: var(--text-secondary, #6b7280);
}
.gs-footer kbd {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.08);
  margin-right: 2px;
  font-family: inherit;
}

/* ---- 旋转动画 ---- */
.gs-spin {
  animation: gs-spin 0.8s linear infinite;
}
@keyframes gs-spin {
  to {
    transform: rotate(360deg);
  }
}

/* ---- 出现/消失动画 ---- */
.gs-panel-enter-active {
  transition: all 0.18s ease-out;
}
.gs-panel-leave-active {
  transition: all 0.12s ease-in;
}
.gs-panel-enter-from {
  opacity: 0;
}
.gs-panel-enter-from .gs-panel {
  transform: translateY(-12px) scale(0.96);
  opacity: 0;
}
.gs-panel-leave-to {
  opacity: 0;
}
.gs-panel-leave-to .gs-panel {
  transform: translateY(-6px) scale(0.97);
  opacity: 0;
}

/* 小屏适配 */
@media (max-width: 600px) {
  .gs-backdrop {
    padding-top: 6vh;
  }
  .gs-item-desc {
    display: none;
  }
}
</style>
