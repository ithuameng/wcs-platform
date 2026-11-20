<script setup lang="ts">
import { RefreshCw } from "lucide-vue-next";

/**
 * 统一刷新控件：间隔下拉（0 = 暂停自动刷新）+ 立即刷新 + "更新于"时间。
 * 收编各页面手写的"间隔下拉 / 自动开关 / 暂停按钮 / 刷新按钮 / 更新时间"组合。
 * 轮询逻辑仍由父组件持有：组件只发 update:interval / refresh 事件。
 */
withDefaults(
  defineProps<{
    /** 轮询间隔（秒），0 = 关闭自动刷新 */
    interval: number;
    /** 可选间隔档位（秒），需含 0（关闭档） */
    intervals?: number[];
    /** 最近刷新时刻文本（父组件格式化后传入） */
    lastUpdate?: string;
    loading?: boolean;
    /** default = 页面工具栏；mini = 表头工具条 */
    size?: "default" | "mini";
  }>(),
  {
    intervals: () => [0, 1, 2, 5],
    lastUpdate: "",
    loading: false,
    size: "default",
  },
);

const emit = defineEmits<{
  (e: "update:interval", v: number): void;
  (e: "refresh"): void;
}>();

function onIntervalChange(e: Event) {
  emit("update:interval", Number((e.target as HTMLSelectElement).value));
}
</script>

<template>
  <div class="refresh-ctl" :class="`rc-${size}`">
    <select class="rc-select" :value="interval" title="自动刷新间隔（关闭 = 暂停）" @change="onIntervalChange">
      <option v-for="s in intervals" :key="s" :value="s">
        {{ s === 0 ? "自动刷新关" : `${s}s 刷新` }}
      </option>
    </select>
    <button class="rc-refresh" :disabled="loading" title="立即刷新" @click="emit('refresh')">
      <RefreshCw :size="size === 'mini' ? 13 : 15" :class="{ spin: loading }" /> 刷新
    </button>
    <span v-if="lastUpdate" class="rc-upd mono">{{ lastUpdate }}</span>
  </div>
</template>

<style scoped>
.refresh-ctl {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.rc-select {
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12.5px;
  padding: 4px 6px;
  cursor: pointer;
}
.rc-refresh {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--text-2);
  font-size: 12.5px;
  padding: 4px 10px;
  cursor: pointer;
  transition: color 0.15s, border-color 0.15s, background 0.15s;
}
.rc-refresh:hover:not(:disabled) {
  color: var(--primary);
  border-color: var(--primary);
  background: var(--primary-soft);
}
.rc-refresh:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.rc-upd {
  font-size: 11.5px;
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}
.spin {
  animation: rc-spin 0.8s linear infinite;
}
@keyframes rc-spin {
  to { transform: rotate(360deg); }
}

/* mini：表头工具条紧凑版 */
.rc-mini {
  gap: 6px;
}
.rc-mini .rc-select {
  font-size: 11.5px;
  padding: 2px 4px;
}
.rc-mini .rc-refresh {
  font-size: 11.5px;
  padding: 2px 7px;
  border-radius: var(--radius-sm);
}
.rc-mini .rc-upd {
  font-size: 10.5px;
}
</style>
