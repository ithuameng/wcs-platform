<script setup lang="ts">
import { computed } from "vue";
import { Gift, Loader2, AlertCircle } from "lucide-vue-next";
import type { UpdateStatus } from "@/composables/useDesktopUpdater";

const props = defineProps<{
  visible: boolean;
  status: UpdateStatus;
  latestVersion: string;
  progress: number;
  progressKnown?: boolean;
  errorMessage?: string;
}>();

const emit = defineEmits<{
  (e: "dismiss"): void;
  (e: "download"): void;
  (e: "install"): void;
  (e: "retry"): void;
}>();

const title = computed(() => {
  switch (props.status) {
    case "available":
      return `发现新版本${props.latestVersion ? ` v${props.latestVersion}` : ""}`;
    case "downloading":
      return props.progressKnown ? `正在下载更新… ${props.progress}%` : "正在下载更新…";
    case "downloaded":
      return "更新已就绪，等待安装";
    case "error":
      return "更新下载失败";
    default:
      return "";
  }
});
</script>

<template>
  <Transition name="ub">
    <div v-if="visible && title" class="ub" role="status">
      <div class="ub-icon" :class="status">
        <Loader2 v-if="status === 'downloading'" :size="18" class="spin" />
        <AlertCircle v-else-if="status === 'error'" :size="18" />
        <Gift v-else :size="18" />
      </div>

      <div class="ub-title" :title="status === 'error' ? errorMessage : title">{{ title }}</div>

      <div class="ub-actions">
        <button type="button" class="ub-later" @click="emit('dismiss')">稍后</button>
        <button
          v-if="status === 'available'"
          type="button"
          class="ub-primary"
          @click="emit('download')"
        >
          下载更新
        </button>
        <button
          v-else-if="status === 'downloaded'"
          type="button"
          class="ub-primary"
          @click="emit('install')"
        >
          重启并更新
        </button>
        <button
          v-else-if="status === 'error'"
          type="button"
          class="ub-primary"
          @click="emit('retry')"
        >
          重试
        </button>
      </div>

      <div v-if="status === 'downloading'" class="ub-progress">
        <div
          v-if="progressKnown"
          class="ub-progress-fill"
          :style="{ width: progress + '%' }"
        />
        <div v-else class="ub-progress-indeterminate" />
      </div>
    </div>
  </Transition>
</template>

<style scoped>
.ub {
  position: fixed;
  right: 22px;
  bottom: 22px;
  z-index: 3400;
  display: flex;
  align-items: center;
  gap: 12px;
  max-width: min(480px, calc(100vw - 32px));
  padding: 10px 12px 10px 14px;
  overflow: hidden;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface);
  color: var(--text);
  box-shadow: var(--shadow-lg);
}
.ub-icon {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  color: var(--text-2);
}
.ub-icon.error {
  color: var(--danger);
}
.ub-title {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
}
.ub-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 6px;
}
.ub-later {
  height: 30px;
  padding: 0 8px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  font-size: 12.5px;
  font-family: inherit;
  cursor: pointer;
  transition: color 0.12s ease, background 0.12s ease;
}
.ub-later:hover {
  color: var(--text);
  background: var(--surface-3);
}
.ub-primary {
  height: 32px;
  padding: 0 13px;
  border: 1px solid var(--primary);
  border-radius: 6px;
  background: var(--primary);
  color: #fff;
  font-size: 12.5px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.12s ease, border-color 0.12s ease;
}
.ub-primary:hover {
  background: var(--primary-600);
  border-color: var(--primary-600);
}
.ub-progress {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 2px;
  background: var(--surface-3);
}
.ub-progress-fill {
  height: 100%;
  background: linear-gradient(90deg, var(--primary), var(--accent));
  transition: width 0.15s ease-out;
}
.ub-progress-indeterminate {
  width: 40%;
  height: 100%;
  background: linear-gradient(90deg, var(--primary), var(--accent));
  animation: ub-indeterminate 1.1s ease-in-out infinite;
}
@keyframes ub-indeterminate {
  0% {
    transform: translateX(-110%);
  }
  100% {
    transform: translateX(260%);
  }
}
.spin {
  animation: ub-spin 0.8s linear infinite;
}
@keyframes ub-spin {
  to {
    transform: rotate(360deg);
  }
}
.ub-enter-active,
.ub-leave-active {
  transition: opacity 0.16s ease, transform 0.16s ease;
}
.ub-enter-from,
.ub-leave-to {
  opacity: 0;
  transform: translateY(8px);
}
@media (prefers-reduced-motion: reduce) {
  .ub-enter-active,
  .ub-leave-active {
    transition: none;
  }
}
</style>
