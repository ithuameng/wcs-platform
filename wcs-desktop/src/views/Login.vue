<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from "vue";
import {
  Loader2,
  User,
  Lock,
  KeyRound,
  ArrowRight,
} from "lucide-vue-next";
import { login, register } from "@/api/auth";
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

/* ===== 注册 ===== */
const mode = ref<"login" | "register">("login");
const regUsername = ref("");
const regDisplayName = ref("");
const regPassword = ref("");
const regPassword2 = ref("");
const regCode = ref("");
const regLoading = ref(false);

async function submitRegister() {
  if (regLoading.value) return;
  const name = regUsername.value.trim();
  if (!name || !regPassword.value || !regPassword2.value) {
    toast("error", "请填写用户名和密码");
    return;
  }
  if (name.length < 3 || name.length > 32 || !/^[a-zA-Z0-9_]+$/.test(name)) {
    toast("error", "用户名需为 3~32 位字母、数字或下划线");
    return;
  }
  if (regPassword.value.length < 6 || regPassword.value.length > 32) {
    toast("error", "密码长度需为 6~32 位");
    return;
  }
  if (regPassword.value !== regPassword2.value) {
    toast("error", "两次输入的密码不一致");
    return;
  }
  if (!regCode.value.trim()) {
    toast("error", "请输入注册码");
    return;
  }
  regLoading.value = true;
  try {
    await register(name, regDisplayName.value.trim(), regPassword.value, regCode.value.trim());
    regPassword.value = "";
    regPassword2.value = "";
    regCode.value = "";
    toast("success", "注册成功，已自动登录");
    emit("done");
  } catch (e: any) {
    toast("error", e?.response?.data?.message || e?.message || "注册失败，请稍后重试");
  } finally {
    regLoading.value = false;
  }
}

/* ===== 登录 / 注册卡片翻转 ===== */
const flipWrap = ref<HTMLElement | null>(null);
const loginFace = ref<HTMLElement | null>(null);
const regFace = ref<HTMLElement | null>(null);
/** 与样式里翻转时长的一半一致：此时卡片正好转到 90°、宽度为 0，看不见 */
const FLIP_HALF_MS = 330;
const FLIP_MS = 660;
let heightTimer = 0;
let settleTimer = 0;
/** 翻转窗口期内的时间戳：期间不响应 ResizeObserver 的高度调整 */
let flippingUntil = 0;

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

/**
 * 隐藏面用 inert 屏蔽键盘焦点与辅助技术：
 * 当前 Vue 版本未把 inert 当布尔属性，模板传 false 会渲染成 inert="false" 仍然生效，
 * 因此直接操作 DOM 属性。
 */
function applyInert() {
  loginFace.value?.toggleAttribute("inert", mode.value !== "login");
  regFace.value?.toggleAttribute("inert", mode.value !== "register");
}

/** 卡片高度贴合当前展示面：正面矮、背面高，且错误提示出现时也能自动长高 */
function syncCardHeight(animated: boolean) {
  const wrap = flipWrap.value;
  const face = mode.value === "login" ? loginFace.value : regFace.value;
  if (!wrap || !face) return;
  const next = `${face.offsetHeight}px`;
  if (animated) {
    wrap.style.height = next;
    return;
  }
  // 瞬时生效：翻转中途卡片侧对用户，高度变化不可见
  wrap.style.transition = "none";
  wrap.style.height = next;
  void wrap.offsetHeight;
  wrap.style.transition = "";
}

function switchMode(m: "login" | "register") {
  if (m === mode.value) return;
  mode.value = m;
  applyInert();
  // 翻转窗口期内冻结 ResizeObserver 的高度跟随
  flippingUntil = performance.now() + FLIP_MS + 80;
  // 等卡片转到 90°（宽度为 0、完全侧对用户）时再换高度，跳变不可见
  window.clearTimeout(heightTimer);
  heightTimer = window.setTimeout(() => syncCardHeight(false), FLIP_HALF_MS);
  // 翻转结束后再校准一次：此时文字换行已稳定，避免测量偏差让页面多出滚动条
  window.clearTimeout(settleTimer);
  settleTimer = window.setTimeout(() => syncCardHeight(true), FLIP_MS + 80);
}

onMounted(() => {
  syncCardHeight(false);
  applyInert();
  fitForm();
  const observer =
    typeof ResizeObserver === "undefined"
      ? null
      : // 面内内容变化（如校验报错）时跟随调整卡片高度
        new ResizeObserver(() => {
          // 翻转过程中高度由 90° 切换和收尾校准负责，避免中途可见的高度伸缩
          if (performance.now() < flippingUntil) return;
          syncCardHeight(true);
        });
  if (observer) {
    if (loginFace.value) observer.observe(loginFace.value);
    if (regFace.value) observer.observe(regFace.value);
  }
  // 视口或卡片尺寸变化时重新计算缩放比
  const fitObserver =
    typeof ResizeObserver === "undefined" ? null : new ResizeObserver(() => fitForm());
  if (fitObserver) {
    if (formPane.value) fitObserver.observe(formPane.value);
    if (formWrap.value) fitObserver.observe(formWrap.value);
  }
  onUnmounted(() => {
    observer?.disconnect();
    fitObserver?.disconnect();
    window.clearTimeout(heightTimer);
    window.clearTimeout(settleTimer);
  });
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
        <div ref="flipWrap" class="flip-stage" :class="{ 'is-flipped': mode === 'register' }">
          <div class="flip-card">
            <!-- 正面卡片：登录 -->
            <div
              ref="loginFace"
              class="card flip-face face-front"
            >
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

                <p class="switch-row">
                  还没有账号？<button type="button" class="link-btn" @click="switchMode('register')">立即注册</button>
                </p>
                <p class="help-line">忘记密码？请联系系统管理员</p>
              </form>
            </div>

            <!-- 背面卡片：注册 -->
            <div
              ref="regFace"
              class="card flip-face face-back"
            >
              <h2 class="card-title">创建账号</h2>
              <p class="card-sub">需管理员提供的注册码（一次性），注册后自动登录</p>

              <form autocomplete="off" @submit.prevent="submitRegister">
                <label class="field">
                  <span class="field-label">用户名</span>
                  <div class="field-input">
                    <User :size="16" class="field-icon" />
                    <input
                      v-model="regUsername"
                      type="text"
                      placeholder="3~32 位字母、数字或下划线"
                      autocomplete="off"
                      autocapitalize="off"
                      spellcheck="false"
                      maxlength="32"
                    />
                  </div>
                </label>

                <label class="field">
                  <span class="field-label">显示名 <em class="optional">（可选）</em></span>
                  <div class="field-input">
                    <User :size="16" class="field-icon" />
                    <input
                      v-model="regDisplayName"
                      type="text"
                      placeholder="如不填，默认使用用户名"
                      autocomplete="off"
                      maxlength="32"
                    />
                  </div>
                </label>

                <label class="field">
                  <span class="field-label">密码</span>
                  <div class="field-input">
                    <Lock :size="16" class="field-icon" />
                    <input
                      v-model="regPassword"
                      type="password"
                      placeholder="6~32 位"
                      autocomplete="new-password"
                      maxlength="32"
                    />
                  </div>
                </label>

                <label class="field">
                  <span class="field-label">确认密码</span>
                  <div class="field-input">
                    <Lock :size="16" class="field-icon" />
                    <input
                      v-model="regPassword2"
                      type="password"
                      placeholder="再次输入密码"
                      autocomplete="new-password"
                      maxlength="32"
                    />
                  </div>
                </label>

                <label class="field">
                  <span class="field-label">注册码</span>
                  <div class="field-input">
                    <KeyRound :size="16" class="field-icon" />
                    <input
                      v-model="regCode"
                      type="text"
                      placeholder="请输入注册码"
                      autocomplete="off"
                      autocapitalize="off"
                      spellcheck="false"
                      maxlength="64"
                    />
                  </div>
                  <p class="code-hint"><KeyRound :size="12" /> 注册码由管理员生成，一次性有效</p>
                </label>

                <button type="submit" class="submit-btn" :disabled="regLoading">
                  <Loader2 v-if="regLoading" :size="16" class="spin" />
                  <span>{{ regLoading ? "注册中…" : "注 册" }}</span>
                  <ArrowRight v-if="!regLoading" :size="16" class="btn-arrow" />
                </button>

                <p class="switch-row">
                  已有账号？<button type="button" class="link-btn" @click="switchMode('login')">返回登录</button>
                </p>
              </form>
            </div>
          </div>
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
  /* 卡片 3D 翻转会瞬时撑出溢出区域：直接裁掉，不产生任何页面级滚动条 */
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

.flip-stage {
  position: relative;
  perspective: 1600px;
  /* 两面高度不同：卡片转到 90°（侧对用户）时才切换高度 */
  transition: height 0.3s cubic-bezier(0.22, 1, 0.36, 1);
}
.flip-card {
  position: relative;
  transform-style: preserve-3d;
  /* 对称缓动：50% 时间点正好转到 90°，此刻切高度完全不可见 */
  transition: transform 0.66s cubic-bezier(0.65, 0, 0.35, 1);
}
.flip-stage.is-flipped .flip-card {
  transform: rotateY(180deg);
}
.flip-face {
  backface-visibility: hidden;
  -webkit-backface-visibility: hidden;
}
/* 显式旋转 0°，确保各浏览器都按 3D 平面处理正面的背面隐藏 */
.face-front {
  transform: rotateY(0deg);
}
/* 正面卡片在文档流内撑开高度，背面卡片与其背对背叠放 */
.face-back {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  transform: rotateY(180deg);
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

/* 注册码获取指引：与错误条同色系但更轻，避免与校验错误混淆 */
.code-hint {
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 6px 0 0;
  font-size: 11px;
  color: var(--text-muted);
}

/* 忘记密码引导：纯文案，后端无自助重置流程 */
.help-line {
  margin: 8px 0 0;
  font-size: 11px;
  color: var(--text-muted);
  text-align: center;
}

/* 登录 / 注册切换行 */
.switch-row {
  margin: 18px 0 0;
  font-size: 12.5px;
  color: var(--text-muted);
  text-align: center;
}
.link-btn {
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  font-weight: 600;
  color: var(--primary);
  cursor: pointer;
  transition: filter 0.15s;
}
.link-btn:hover {
  filter: brightness(1.15);
  text-decoration: underline;
}
.optional {
  font-style: normal;
  font-weight: 400;
  color: var(--text-muted);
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
  .submit-btn .btn-arrow,
  .flip-stage,
  .flip-card {
    transition: none;
  }
}
</style>
