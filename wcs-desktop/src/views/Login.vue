<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from "vue";
import {
  Loader2,
  User,
  Lock,
  KeyRound,
  AlertCircle,
  ArrowRight,
} from "lucide-vue-next";
import { login, register } from "@/api/auth";
import WcsLogo from "@/components/WcsLogo.vue";

const emit = defineEmits<{ (e: "done"): void }>();
const year = new Date().getFullYear();

const USERNAME_KEY = "wcs-login-username";

const savedUsername = localStorage.getItem(USERNAME_KEY) ?? "";
const username = ref(savedUsername);
const password = ref("");
/** 只有勾选过"记住用户名"才允许带出用户名 */
const remember = ref(!!savedUsername);
const error = ref("");
const loading = ref(false);

/**
 * 阻止浏览器密码管理器自动回填：
 * 两个输入框初始 readonly，浏览器会跳过自动填充；用户点击/聚焦后才解除只读。
 */
const userLocked = ref(true);
const pwdLocked = ref(true);
const pwdInput = ref<HTMLInputElement | null>(null);

function unlockUser() {
  userLocked.value = false;
}

function unlockPwd() {
  if (!pwdLocked.value) return;
  pwdLocked.value = false;
  nextTick(() => pwdInput.value?.focus());
}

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
const regError = ref("");
const regLoading = ref(false);

async function submitRegister() {
  if (regLoading.value) return;
  regError.value = "";
  const name = regUsername.value.trim();
  if (!name || !regPassword.value || !regPassword2.value) {
    regError.value = "请填写用户名和密码";
    return;
  }
  if (name.length < 3 || name.length > 32 || !/^[a-zA-Z0-9_]+$/.test(name)) {
    regError.value = "用户名需为 3~32 位字母、数字或下划线";
    return;
  }
  if (regPassword.value.length < 6 || regPassword.value.length > 32) {
    regError.value = "密码长度需为 6~32 位";
    return;
  }
  if (regPassword.value !== regPassword2.value) {
    regError.value = "两次输入的密码不一致";
    return;
  }
  if (!regCode.value.trim()) {
    regError.value = "请输入注册码";
    return;
  }
  regLoading.value = true;
  try {
    await register(name, regDisplayName.value.trim(), regPassword.value, regCode.value.trim());
    regPassword.value = "";
    regPassword2.value = "";
    regCode.value = "";
    emit("done");
  } catch (e: any) {
    regError.value = e?.response?.data?.message || e?.message || "注册失败，请稍后重试";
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
  error.value = "";
  regError.value = "";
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
  error.value = "";
  if (!username.value.trim() || !password.value) {
    error.value = "请输入用户名和密码";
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
    error.value = e?.response?.data?.message || e?.message || "登录失败，请稍后重试";
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="login">
    <!-- 氛围层：网格肌理 -->
    <i class="grid-lines" aria-hidden="true"></i>

    <!-- 登录表单 -->
    <main ref="formPane" class="formpane">
      <div ref="formWrap" class="form-wrap">
          <div class="card-stage">
            <div ref="flipWrap" class="flip-stage" :class="{ 'is-flipped': mode === 'register' }">
              <div class="flip-card">
                <!-- 正面卡片：登录 -->
                <div
                  ref="loginFace"
                  class="card flip-face face-front"
                >
                  <div class="brand-row">
                    <WcsLogo :size="30" />
                    <div class="brand-copy">
                      <strong>智能仓储控制系统</strong>
                      <span>连接 WMS 与 AGV 的编排调度中枢</span>
                    </div>
                  </div>

                  <h2 class="card-title">欢迎回来</h2>
                  <p class="card-sub">登录以继续，开始今天的工作</p>

                  <form autocomplete="off" @submit.prevent="submit">
                    <label class="field">
                      <span class="field-label">用户名</span>
                      <div class="field-input">
                        <User :size="16" class="field-icon" />
                        <input
                          v-model="username"
                          type="text"
                          name="wcs-username"
                          placeholder="请输入用户名"
                          autocomplete="off"
                          autocapitalize="off"
                          spellcheck="false"
                          :readonly="userLocked"
                          @focus="unlockUser"
                        />
                      </div>
                    </label>

                    <label class="field">
                      <span class="field-label">密码</span>
                      <div class="field-input">
                        <Lock :size="16" class="field-icon" />
                        <input
                          ref="pwdInput"
                          v-model="password"
                          type="password"
                          name="wcs-password"
                          placeholder="请输入密码"
                          autocomplete="new-password"
                          :readonly="pwdLocked"
                          @focus="unlockPwd"
                        />
                      </div>
                    </label>

                    <div v-if="error" class="login-error" role="alert">
                      <AlertCircle :size="14" />
                      <span>{{ error }}</span>
                    </div>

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
                  <div class="brand-row">
                    <WcsLogo :size="30" />
                    <div class="brand-copy">
                      <strong>智能仓储控制系统</strong>
                      <span>连接 WMS 与 AGV 的编排调度中枢</span>
                    </div>
                  </div>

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

                    <div v-if="regError" class="login-error" role="alert">
                      <AlertCircle :size="14" />
                      <span>{{ regError }}</span>
                    </div>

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
      </main>

      <p class="copy">Copyright © {{ year }} 智能仓储控制系统</p>
  </div>
</template>

<style scoped>
.login {
  position: relative;
  flex: 1;
  /* 锁死视口高度：页面本身永不滚动 */
  height: 100%;
  min-height: 0;
  display: flex;
  /* 卡片 3D 翻转会瞬时撑出溢出区域：直接裁掉，不产生任何页面级滚动条 */
  overflow: hidden;
  /* 背景完全走主题令牌：浅色下淡雅、深色下沉稳，均由同一组变量派生 */
  background:
    radial-gradient(90% 70% at 50% 32%, var(--primary-soft), transparent 72%),
    linear-gradient(168deg, var(--surface) 0%, var(--bg) 55%, color-mix(in srgb, var(--bg) 90%, #000) 100%);
}

/* 极淡网格肌理，向四周淡出（线色由 --text-muted 派生，随主题变化） */
.grid-lines {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image:
    linear-gradient(to right, color-mix(in srgb, var(--text-muted) 9%, transparent) 1px, transparent 1px),
    linear-gradient(to bottom, color-mix(in srgb, var(--text-muted) 9%, transparent) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(90% 80% at 50% 42%, #000 0%, transparent 85%);
  mask-image: radial-gradient(90% 80% at 50% 42%, #000 0%, transparent 85%);
}


/* ============ 入场编排 ============ */

.copy {
  position: absolute;
  left: 50%;
  bottom: clamp(14px, 3vh, 32px);
  transform: translateX(-50%);
  z-index: 2;
  font-size: 11.5px;
  letter-spacing: 0.06em;
  color: color-mix(in srgb, var(--text-muted) 70%, transparent);
  white-space: nowrap;
}

/* ============ 表单区 ============ */
.formpane {
  position: relative;
  z-index: 2;
  flex: 1;
  width: 100%;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  /* 空间不足时由 JS 等比缩小表单，任何情况下都不产生滚动条 */
  overflow: hidden;
  padding: 40px 28px;
}
.form-wrap {
  width: min(392px, 100%);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 18px;
  flex: 0 0 auto;
  /* 缩放围绕自身中心，缩小后仍与表单区中心对齐 */
  transform-origin: center center;
}

.card {
  width: 100%;
  padding: 36px 32px 30px;
  border: 1px solid var(--border);
  border-radius: 14px;
  background: var(--surface);
  box-shadow: var(--shadow);
  display: flex;
  flex-direction: column;
  /* 入场动画放在外层舞台：卡片本身要承载 rotateY，不能被动画的 transform 覆盖 */
}
@keyframes card-in {
  from { opacity: 0; transform: translateY(10px); }
  to { opacity: 1; transform: none; }
}

/* ===== 登录 / 注册：整卡 3D 翻转 ===== */
.card-stage {
  width: 100%;
  animation: card-in 0.36s cubic-bezier(0.16, 1, 0.3, 1) 0.06s both;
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

/* 卡内品牌区：Logo + 产品名 + 场景化副标题 */
.brand-row {
  display: flex;
  align-items: center;
  gap: 11px;
  padding-bottom: 16px;
  margin-bottom: 20px;
  border-bottom: 1px solid var(--border);
}
.brand-copy {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.brand-copy strong {
  font-size: 13px;
  font-weight: 650;
  letter-spacing: 0.2px;
  color: var(--text);
}
.brand-copy span {
  font-size: 11px;
  color: var(--text-muted);
  white-space: nowrap;
}

.card-title {
  margin: 0 0 6px;
  font-size: 22px;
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
  border-radius: 8px;
  background: var(--surface-2);
  transition: border-color 0.15s, box-shadow 0.15s, background 0.15s;
}
.field-input:focus-within {
  border-color: var(--primary);
  background: var(--surface);
  box-shadow: 0 0 0 2px var(--primary-soft);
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
/* 初始 readonly 只为挡住浏览器自动填充，观感保持可编辑，点一下即可输入 */
.field-input input:read-only {
  cursor: pointer;
}

.login-error {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  margin-bottom: 12px;
  border: 1px solid var(--danger-soft);
  border-radius: var(--radius);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12.5px;
  animation: error-in 0.22s cubic-bezier(0.16, 1, 0.3, 1);
}
@keyframes error-in {
  from { opacity: 0; transform: translateY(-4px); }
  to { opacity: 1; transform: none; }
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
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: none;
  border-radius: 8px;
  background: var(--primary);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  font-family: inherit;
  letter-spacing: 1px;
  cursor: pointer;
  box-shadow: 0 10px 24px color-mix(in srgb, var(--primary) 22%, transparent);
  transition: filter 0.15s, transform 0.1s;
}
.submit-btn:hover:not(:disabled) {
  filter: brightness(1.07);
}
.submit-btn:active:not(:disabled) {
  transform: scale(0.99);
}
.submit-btn:disabled {
  opacity: 0.75;
  cursor: not-allowed;
}
.submit-btn .btn-arrow {
  transition: transform 0.18s ease;
}
.submit-btn:hover:not(:disabled) .btn-arrow {
  transform: translateX(3px);
}

/* ============ 响应式：窄屏收紧留白 ============ */
@media (max-width: 900px) {
  .formpane {
    padding: 34px 20px 44px;
  }
  .card {
    padding: 28px 24px 26px;
  }
}

/* ============ 矮屏：压缩表单规格，尽量避免内部滚动 ============ */
@media (max-height: 700px) {
  .formpane {
    padding: 22px 20px;
  }
  .form-wrap {
    gap: 12px;
  }
  .card {
    padding: 24px 26px 22px;
  }
  .brand-row {
    padding-bottom: 10px;
    margin-bottom: 12px;
  }
  .card-title {
    font-size: 20px;
    margin-bottom: 4px;
  }
  .card-sub {
    margin-bottom: 16px;
  }
  .code-hint,
  .help-line {
    font-size: 10.5px;
  }
  .field {
    gap: 5px;
    margin-bottom: 12px;
  }
  .field-input {
    height: 42px;
  }
  .remember-row {
    margin: 0 0 14px;
  }
  .submit-btn {
    height: 44px;
  }
  .switch-row {
    margin-top: 14px;
  }
  .copy {
    bottom: 10px;
  }
}

/* ============ 动效降级 ============ */
@media (prefers-reduced-motion: reduce) {
  .card,
  .login-error {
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
