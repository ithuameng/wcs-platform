<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from "vue";
import { Loader2, User, Lock, ArrowRight } from "lucide-vue-next";
import { login } from "@/api/auth";
import WcsLogo from "@/components/WcsLogo.vue";
// ToastHost 挂载在 App.vue 根层，登录页与主界面共用同一右上角反馈通道
import { toast } from "@/composables/useToast";

const emit = defineEmits<{ (e: "done"): void }>();
const year = new Date().getFullYear();

const USERNAME_KEY = "wcs-login-username";

const savedUsername = localStorage.getItem(USERNAME_KEY) ?? "";
const username = ref(savedUsername);
const password = ref("");
/** 只有勾选过"记住用户名"才允许带出用户名 */
const remember = ref(!!savedUsername);
const loading = ref(false);

/** 取消勾选立即清掉本地缓存的用户名，避免下次仍被带出 */
watch(remember, (on) => {
  if (!on) localStorage.removeItem(USERNAME_KEY);
});

/* ===== 表单区等比自适应：空间不足时整体缩小，永不出滚动条 ===== */
const formPane = ref<HTMLElement | null>(null);
const formWrap = ref<HTMLElement | null>(null);

function fitForm() {
  const pane = formPane.value;
  const wrap = formWrap.value;
  if (!pane || !wrap) return;
  const cs = getComputedStyle(pane);
  const px = (v: string) => parseFloat(v) || 0;
  const availW = pane.clientWidth - px(cs.paddingLeft) - px(cs.paddingRight);
  const availH = pane.clientHeight - px(cs.paddingTop) - px(cs.paddingBottom);
  // offsetWidth/offsetHeight 不受 transform 影响，可作为未缩放的原始尺寸
  const w = wrap.offsetWidth;
  const h = wrap.offsetHeight;
  if (!w || !h || availW <= 0 || availH <= 0) return;
  const scale = Math.min(1, availW / w, availH / h);
  wrap.style.transform = scale > 0.995 ? "" : `scale(${scale.toFixed(4)})`;
}

onMounted(() => {
  fitForm();
  const fitObserver =
    typeof ResizeObserver === "undefined" ? null : new ResizeObserver(() => fitForm());
  if (fitObserver) {
    if (formPane.value) fitObserver.observe(formPane.value);
    if (formWrap.value) fitObserver.observe(formWrap.value);
  }
  onUnmounted(() => fitObserver?.disconnect());
});

async function submit() {
  if (loading.value) return;
  if (!username.value.trim() || !password.value) {
    toast("error", "请输入用户名和密码");
    return;
  }
  loading.value = true;
  try {
    await login(username.value.trim(), password.value);
    if (remember.value) {
      localStorage.setItem(USERNAME_KEY, username.value.trim());
    } else {
      localStorage.removeItem(USERNAME_KEY);
    }
    password.value = "";
    emit("done");
  } catch (e: any) {
    toast("error", e?.response?.data?.message || e?.message || "登录失败，请稍后重试");
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div ref="formPane" class="login">
    <!-- 背景层：细网格 + 任务编排折线（静默主视觉） -->
    <div class="bg" aria-hidden="true">
      <span class="bg-grid"></span>
      <svg class="bg-route" viewBox="0 0 1200 760" preserveAspectRatio="xMidYMid slice">
        <path class="route-dim" d="M -60 300 H 320" />
        <path class="route-main" d="M -60 560 H 320 V 300 H 700 V 470 H 1260" />
        <circle class="route-node" cx="320" cy="300" r="4.5" />
        <circle class="route-node" cx="320" cy="560" r="4.5" />
        <circle class="route-node" cx="700" cy="470" r="4.5" />
      </svg>
    </div>

    <!-- 品牌标识：左上角 -->
    <header class="brand-head">
      <span class="brand-logo"><WcsLogo :size="44" /></span>
      <span class="brand-id">
        <strong>智能仓储控制系统</strong>
        <em>Intelligent Warehouse Control System</em>
      </span>
    </header>

    <!-- 内容层：居中单列 -->
    <div ref="formWrap" class="stack">
      <div class="card-stage">
        <div class="card">
          <h2 class="card-title">欢迎回来</h2>
          <p class="card-sub">登录以继续，开始今天的工作</p>

          <form autocomplete="on" @submit.prevent="submit">
            <label class="field">
              <span class="field-label">用户名</span>
              <div class="field-input">
                <User :size="16" class="field-icon" />
                <input
                  v-model="username"
                  type="text"
                  name="username"
                  placeholder="请输入用户名"
                  autocomplete="username"
                  autocapitalize="off"
                  spellcheck="false"
                />
              </div>
            </label>

            <label class="field">
              <span class="field-label">密码</span>
              <div class="field-input">
                <Lock :size="16" class="field-icon" />
                <input
                  v-model="password"
                  type="password"
                  name="password"
                  placeholder="请输入密码"
                  autocomplete="current-password"
                />
              </div>
            </label>

            <label class="remember-row">
              <input v-model="remember" type="checkbox" class="remember-box" />
              <span>记住用户名</span>
            </label>

            <button type="submit" class="submit-btn" :disabled="loading">
              <Loader2 v-if="loading" :size="16" class="spin" />
              <span>{{ loading ? "登录中…" : "登 录" }}</span>
              <ArrowRight v-if="!loading" :size="16" class="btn-arrow" />
            </button>

            <p class="help-line">忘记密码？请联系系统管理员</p>
          </form>
        </div>
      </div>
    </div>

    <!-- 版权：页面底部 -->
    <footer class="foot">Copyright © {{ year }} 智能仓储控制系统</footer>
  </div>
</template>

<style scoped>
/* ============ 舞台：浅色科技氛围底 ============ */
.login {
  position: relative;
  flex: 1;
  /* 锁死视口高度：页面本身永不滚动 */
  height: 100%;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  /* 表单等比缩放不产生页面级滚动条 */
  overflow: hidden;
  /* 上下留白为固定的品牌头/版权尾让位，卡片始终居中且不与其重叠 */
  padding: 104px 28px 72px;
  background: var(--bg);
}

.bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
  overflow: hidden;
}

/* 极淡网格肌理，向四周淡出 */
.bg-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(to right, rgba(31, 32, 36, 0.045) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(31, 32, 36, 0.045) 1px, transparent 1px);
  background-size: 44px 44px;
  -webkit-mask-image: radial-gradient(88% 78% at 50% 42%, #000 0%, transparent 84%);
  mask-image: radial-gradient(88% 78% at 50% 42%, #000 0%, transparent 84%);
}

/* 编排折线主视觉：静默、低透明，保留产品身份 */
.bg-route {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.route-main {
  fill: none;
  stroke: rgba(94, 106, 210, 0.16);
  stroke-width: 2;
  stroke-linejoin: round;
  stroke-linecap: round;
  stroke-dasharray: 6 8;
  animation: route-flow 26s linear infinite;
}
.route-dim {
  fill: none;
  stroke: rgba(94, 106, 210, 0.08);
  stroke-width: 2;
  stroke-linecap: round;
}
@keyframes route-flow {
  to { stroke-dashoffset: -280; }
}
.route-node {
  fill: none;
  stroke: rgba(94, 106, 210, 0.32);
  stroke-width: 2;
}

/* ============ 内容：居中单列 ============ */
.stack {
  position: relative;
  z-index: 1;
  width: min(430px, 100%);
  display: flex;
  flex-direction: column;
  align-items: stretch;
  flex: 0 0 auto;
  /* 缩放围绕自身中心，缩小后仍与舞台中心对齐 */
  transform-origin: center center;
}

/* 品牌标识：固定左上角，不参与居中列布局 */
.brand-head {
  position: absolute;
  top: 34px;
  left: 38px;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 13px;
}
.brand-logo {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  border-radius: 13px;
  box-shadow: 0 10px 26px rgba(30, 41, 59, 0.22);
}
.brand-id {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.brand-id strong {
  font-size: 15px;
  font-weight: 650;
  letter-spacing: 1.6px;
  color: var(--text);
}
.brand-id em {
  font-style: normal;
  font-size: 10.5px;
  letter-spacing: 1.2px;
  color: var(--text-muted);
  white-space: nowrap;
}

/* ============ 玻璃卡片 ============ */
.card-stage {
  animation: card-in 0.42s cubic-bezier(0.16, 1, 0.3, 1) 0.06s both;
}
@keyframes card-in {
  from { opacity: 0; transform: translateY(12px); }
  to { opacity: 1; transform: none; }
}

.card {
  width: 100%;
  padding: 32px 30px 28px;
  border-radius: 18px;
  /* 磨砂玻璃：半透明面板 + 背景模糊 + 细边 + 柔和长投影 */
  background: rgba(255, 255, 255, 0.74);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow:
    0 24px 60px rgba(23, 26, 60, 0.12),
    0 2px 8px rgba(23, 26, 60, 0.05),
    inset 0 1px 0 rgba(255, 255, 255, 0.6);
  -webkit-backdrop-filter: blur(18px) saturate(1.4);
  backdrop-filter: blur(18px) saturate(1.4);
  display: flex;
  flex-direction: column;
}

.card-title {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 650;
  letter-spacing: -0.01em;
  color: var(--text);
}
.card-sub {
  margin: 0 0 22px;
  font-size: 12px;
  color: var(--text-muted);
}

form {
  display: flex;
  flex-direction: column;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 16px;
}
.field-label {
  font-size: 12px;
  color: var(--text-2);
  font-weight: 600;
  letter-spacing: 0.5px;
  transition: color 0.15s;
}
.field-input {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 46px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.66);
  transition: border-color 0.15s, box-shadow 0.15s, background 0.15s;
}
.field-input:focus-within {
  border-color: var(--primary);
  background: var(--surface);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.field:focus-within .field-label,
.field:focus-within .field-icon {
  color: var(--primary);
}
.field-icon {
  color: var(--text-muted);
  flex-shrink: 0;
  transition: color 0.15s;
}
.field-input input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  color: var(--text);
  font-size: 13.5px;
  font-family: inherit;
}
.field-input input::placeholder {
  color: var(--text-muted);
}
.remember-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 2px 0 20px;
  font-size: 12.5px;
  color: var(--text-2);
  cursor: pointer;
  user-select: none;
}
.remember-box {
  width: 15px;
  height: 15px;
  accent-color: var(--primary);
  cursor: pointer;
}

/* 忘记密码引导：纯文案，后端无自助重置流程 */
.help-line {
  margin: 8px 0 0;
  font-size: 11px;
  color: var(--text-muted);
  text-align: center;
}

.submit-btn {
  height: 46px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(180deg, #6a75d8 0%, #5e6ad2 100%);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  font-family: inherit;
  letter-spacing: 1px;
  cursor: pointer;
  box-shadow: 0 12px 26px rgba(94, 106, 210, 0.3);
  transition: filter 0.15s, transform 0.1s, box-shadow 0.15s;
}
.submit-btn:hover:not(:disabled) {
  filter: brightness(1.05);
  box-shadow: 0 14px 30px rgba(94, 106, 210, 0.38);
}
.submit-btn:active:not(:disabled) {
  transform: scale(0.99);
}
.submit-btn:disabled {
  opacity: 0.72;
  cursor: not-allowed;
}
.submit-btn .btn-arrow {
  transition: transform 0.18s ease;
}
.submit-btn:hover:not(:disabled) .btn-arrow {
  transform: translateX(3px);
}

/* 版权：固定页面底部，不参与居中列布局 */
.foot {
  position: absolute;
  bottom: 26px;
  left: 0;
  right: 0;
  z-index: 2;
  font-size: 11.5px;
  letter-spacing: 0.06em;
  color: var(--text-muted);
  text-align: center;
}

/* ============ 深色主题适配 ============ */
[data-theme="dark"] .bg-grid {
  background-image:
    linear-gradient(to right, rgba(255, 255, 255, 0.05) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
}
[data-theme="dark"] .route-main {
  stroke: rgba(142, 147, 230, 0.2);
}
[data-theme="dark"] .route-dim {
  stroke: rgba(142, 147, 230, 0.1);
}
[data-theme="dark"] .route-node {
  stroke: rgba(142, 147, 230, 0.34);
}
[data-theme="dark"] .card {
  background: rgba(25, 26, 33, 0.72);
  border-color: rgba(255, 255, 255, 0.08);
  box-shadow:
    0 24px 60px rgba(0, 0, 0, 0.45),
    0 2px 8px rgba(0, 0, 0, 0.3),
    inset 0 1px 0 rgba(255, 255, 255, 0.05);
}
[data-theme="dark"] .field-input {
  background: rgba(255, 255, 255, 0.04);
}

/* ============ 矮屏：收紧纵向留白 ============ */
@media (max-height: 780px) {
  .login { padding: 26px 24px; }
  .brand-head { top: 22px; left: 26px; }
  .foot { bottom: 16px; }
  .card { padding: 26px 26px 24px; }
  .card-title { font-size: 19px; margin-bottom: 4px; }
  .card-sub { margin-bottom: 16px; }
  .field { gap: 5px; margin-bottom: 12px; }
  .field-input { height: 42px; }
  .remember-row { margin: 0 0 14px; }
  .submit-btn { height: 44px; }
}

/* ============ 动效降级 ============ */
@media (prefers-reduced-motion: reduce) {
  .card-stage,
  .route-main {
    animation: none;
  }
  .submit-btn,
  .submit-btn .btn-arrow {
    transition: none;
  }
}
</style>
