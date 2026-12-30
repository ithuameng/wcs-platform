<script setup lang="ts">
import { ref, watch, onUnmounted } from "vue";
import { X, Minimize2, Power, LogOut } from "lucide-vue-next";

/**
 * 桌面端点击窗口关闭按钮时的询问弹框（与 ConfirmModal 同一套 Linear 风格）。
 * 选择结果通过 resolve 事件交回主进程（hide 托盘 / 退出进程 / 取消）。
 */
const props = defineProps<{ open: boolean }>();

const emit = defineEmits<{
  (e: "update:open", v: boolean): void;
  (e: "resolve", payload: { action: "tray" | "quit" | "cancel"; remember: boolean }): void;
}>();

const remember = ref(false);
// 注意：不要用 ref 包 pending，否则取出来是 Vue reactive Proxy，跨 contextBridge 传给主进程会序列化失败
let pending: { action: "tray" | "quit" | "cancel"; remember: boolean } | null = null;

function onKeydown(e: KeyboardEvent) {
  if (e.key === "Escape") cancel();
}

watch(
  () => props.open,
  (v) => {
    if (v) {
      remember.value = false;
      pending = null;
      document.addEventListener("keydown", onKeydown);
    } else {
      document.removeEventListener("keydown", onKeydown);
    }
  },
  { immediate: true },
);
onUnmounted(() => document.removeEventListener("keydown", onKeydown));

function finish(action: "tray" | "quit" | "cancel") {
  if (pending) return;
  pending = { action, remember: action === "cancel" ? false : remember.value };
  emit("update:open", false);
}

/** 等弹框离场动画结束、DOM 真正移除后，再把结果交给主进程执行隐藏/退出，避免重开窗口时闪出弹框 */
function onAfterLeave() {
  if (!pending) return;
  const payload = { action: pending.action, remember: pending.remember };
  pending = null;
  emit("resolve", payload);
}
function cancel() {
  finish("cancel");
}
</script>

<template>
  <Teleport to="body">
    <Transition name="fade" @after-leave="onAfterLeave">
      <div v-if="open" class="cp-mask" @click.self="cancel">
        <div class="cp-dialog" role="dialog" aria-modal="true" aria-labelledby="cp-title">
          <div class="cp-head">
            <span class="cp-ico"><LogOut :size="16" /></span>
            <span id="cp-title" class="cp-title">关闭主窗口</span>
            <button type="button" class="cp-x" title="取消" @click="cancel">
              <X :size="15" />
            </button>
          </div>

          <div class="cp-body">
            <p class="cp-msg">要把程序最小化到系统托盘，还是直接退出？</p>
            <p class="cp-sub">
              最小化后程序继续在后台运行，可从系统托盘图标重新打开；退出将结束进程。
            </p>
          </div>

          <div class="cp-options">
            <label class="cp-remember">
              <input v-model="remember" type="checkbox" />
              <span>记住我的选择，不再提示</span>
            </label>
            <span class="cp-tip">后续可在「关于」中修改</span>
          </div>

          <div class="cp-foot">
            <button type="button" class="btn-mini" @click="cancel">取消</button>
            <button type="button" class="btn-mini primary" @click="finish('tray')">
              <Minimize2 :size="14" /> 最小化到托盘
            </button>
            <button type="button" class="btn-mini danger" @click="finish('quit')">
              <Power :size="14" /> 退出程序
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.cp-mask {
  position: fixed;
  inset: 0;
  background: color-mix(in srgb, #000 48%, transparent);
  backdrop-filter: blur(3px);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 3100;
}
.cp-dialog {
  width: 460px;
  max-width: 90vw;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  padding: 16px 18px;
}
.cp-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 14px;
  letter-spacing: -0.01em;
  color: var(--text);
  margin-bottom: 12px;
}
.cp-ico {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 7px;
  background: var(--primary-soft);
  color: var(--primary);
  flex-shrink: 0;
}
.cp-title {
  flex: 1;
}
.cp-x {
  margin-left: auto;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border-radius: 6px;
  transition: all 0.15s;
}
.cp-x:hover {
  color: var(--text);
  background: var(--surface-3);
  border-color: var(--border);
}
.cp-body {
  margin-bottom: 12px;
}
.cp-msg {
  margin: 0 0 4px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
  line-height: 1.55;
}
.cp-sub {
  margin: 0;
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.6;
}
.cp-options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.cp-remember {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-2);
  cursor: pointer;
  user-select: none;
}
.cp-remember input {
  width: 14px;
  height: 14px;
  margin: 0;
  accent-color: var(--primary);
  cursor: pointer;
}
.cp-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: nowrap;
}
.cp-tip {
  font-size: 11.5px;
  color: var(--text-muted);
}
.btn-mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  font-weight: 500;
  font-family: inherit;
  white-space: nowrap;
  flex-shrink: 0;
  cursor: pointer;
  transition: all 0.15s;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-2);
}
.btn-mini:hover:not(:disabled) {
  border-color: var(--border-strong);
  color: var(--text);
  background: var(--surface-3);
}
.btn-mini.primary {
  background: var(--primary);
  color: #fff;
  border-color: var(--primary);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
}
.btn-mini.primary:hover:not(:disabled) {
  background: var(--primary-600);
  border-color: var(--primary-600);
  color: #fff;
}
.btn-mini.danger {
  color: var(--danger);
  border-color: var(--danger);
  background: var(--surface);
}
.btn-mini.danger:hover:not(:disabled) {
  background: var(--danger);
  border-color: var(--danger);
  color: #fff;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.16s ease;
}
.fade-enter-active .cp-dialog,
.fade-leave-active .cp-dialog {
  transition: transform 0.16s cubic-bezier(0.22, 0.61, 0.36, 1);
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
.fade-enter-from .cp-dialog,
.fade-leave-to .cp-dialog {
  transform: translateY(8px) scale(0.985);
}
@media (prefers-reduced-motion: reduce) {
  .fade-enter-active,
  .fade-leave-active,
  .fade-enter-active .cp-dialog,
  .fade-leave-active .cp-dialog {
    transition: none;
  }
}
</style>
