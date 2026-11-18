<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from "vue";
import {
  Loader2,
  User,
  Lock,
  KeyRound,
  AlertCircle,
  ArrowRight,
  Workflow,
  Route,
  Activity,
  Webhook,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import { login, register } from "@/api/auth";

const emit = defineEmits<{ (e: "done"): void }>();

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

/** 左栏能力点：覆盖 接单 → 执行 → 监控 → 回调 的完整链路 */
const capabilities = [
  { icon: Workflow, title: "任务编排", desc: "蓄单池批量成组，按库区与巷道择优匹配" },
  { icon: Route, title: "分步执行", desc: "步骤级下发与串行推进，异常自动回退" },
  { icon: Activity, title: "实时监控", desc: "库位、任务与设备状态秒级刷新" },
  { icon: Webhook, title: "可靠回调", desc: "结果投递带退避重试，全链路可追溯" },
];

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
    <div class="split">
      <!-- ===== 左栏：品牌叙事（恒深海军蓝，不随主题变化） ===== -->
      <aside class="brandpane">
        <i class="grid-lines" aria-hidden="true"></i>
        <i class="glow glow-a" aria-hidden="true"></i>
        <i class="glow glow-b" aria-hidden="true"></i>

        <div class="brandpane-inner">
          <header class="brand-head">
            <span class="brand-logo"><WcsLogo :size="42" /></span>
            <span class="brand-id">
              <strong>智能仓储控制系统</strong>
              <em>WCS · Warehouse Control System</em>
            </span>
          </header>

          <div class="brand-body">
            <h1 class="brand-title">
              把每一个任务<br />
              编排成<span class="hl">一条清晰的路径</span>
            </h1>
            <p class="brand-sub">从 WMS 接单到 AGV 送达，全链路可视、可控、可回溯。</p>

            <!-- 路径编排：光路被逐渐绘出，节点随到位点亮，光珠沿线持续流转 -->
            <svg class="route-viz" viewBox="0 0 600 120" fill="none" aria-hidden="true" preserveAspectRatio="xMidYMid meet">
              <defs>
                <linearGradient id="route-grad" gradientUnits="userSpaceOnUse" x1="30" y1="96" x2="570" y2="24">
                  <stop offset="0" stop-color="#60a5fa" stop-opacity="0.15" />
                  <stop offset="0.55" stop-color="#60a5fa" />
                  <stop offset="1" stop-color="#38bdf8" />
                </linearGradient>
              </defs>
              <!-- 底线：隐约可见的"待编排"路径 -->
              <path class="rv-base" pathLength="100"
                d="M 30 96 H 380 Q 400 96 400 76 V 44 Q 400 24 420 24 H 570" />
              <!-- 光路：入场时从 0 绘制到全长 -->
              <path class="rv-draw" pathLength="100"
                d="M 30 96 H 380 Q 400 96 400 76 V 44 Q 400 24 420 24 H 570" />
              <!-- 节点：入库口 / 巷道转折 / 货位 -->
              <g class="rv-node n1"><circle cx="30" cy="96" r="4" /><circle cx="30" cy="96" r="9" class="ring" /></g>
              <g class="rv-node n2"><circle cx="400" cy="60" r="4" /><circle cx="400" cy="60" r="9" class="ring" /></g>
              <g class="rv-node n3"><circle cx="570" cy="24" r="4" /><circle cx="570" cy="24" r="9" class="ring" /></g>
              <!-- 流转光珠：主珠 + 两颗渐弱尾珠（相位回拨形成拖尾） -->
              <circle class="rv-orb" r="2.6" fill="#7cc4fb">
                <animateMotion dur="9s" begin="2.4s" repeatCount="indefinite"
                  path="M 30 96 H 380 Q 400 96 400 76 V 44 Q 400 24 420 24 H 570" />
              </circle>
              <circle class="rv-orb tail" r="1.8" fill="#60a5fa">
                <animateMotion dur="9s" begin="2.2s" repeatCount="indefinite"
                  path="M 30 96 H 380 Q 400 96 400 76 V 44 Q 400 24 420 24 H 570" />
              </circle>
              <circle class="rv-orb tail" r="1.2" fill="#60a5fa">
                <animateMotion dur="9s" begin="2.05s" repeatCount="indefinite"
                  path="M 30 96 H 380 Q 400 96 400 76 V 44 Q 400 24 420 24 H 570" />
              </circle>
            </svg>

            <ul class="cap-list">
              <li v-for="c in capabilities" :key="c.title" class="cap">
                <span class="cap-ic"><component :is="c.icon" :size="16" /></span>
                <span class="cap-txt">
                  <strong>{{ c.title }}</strong>
                  <span>{{ c.desc }}</span>
                </span>
              </li>
            </ul>
          </div>

          <footer class="brand-foot">
            <span class="copy">Copyright © 2026 智能仓储控制系统</span>
          </footer>
        </div>
      </aside>

      <!-- ===== 右栏：登录表单（跟随应用明暗主题） ===== -->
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
                          placeholder="请向管理员索取，一次性有效"
                          autocomplete="off"
                          autocapitalize="off"
                          spellcheck="false"
                          maxlength="64"
                        />
                      </div>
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

          <p class="m-copy">Copyright © 2026 智能仓储控制系统</p>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.login {
  flex: 1;
  /* 锁死视口高度：页面本身永不滚动，避免滚动后左栏底部露出空白 */
  height: 100%;
  min-height: 0;
  display: flex;
  /* 卡片 3D 翻转会瞬时撑出溢出区域：直接裁掉，不产生任何页面级滚动条 */
  overflow: hidden;
  background: transparent;
}

.split {
  display: flex;
  width: 100%;
  height: 100%;
  min-height: 0;
  animation: split-in 0.5s cubic-bezier(0.16, 1, 0.3, 1);
}
@keyframes split-in {
  from { opacity: 0; }
  to { opacity: 1; }
}

/* ============ 左栏：恒定深色品牌区 ============ */
.brandpane {
  position: relative;
  /* 左 6.5 : 右 3.5 */
  flex: 6.5 1 0;
  min-width: 320px;
  overflow: hidden;
  /* 与 WcsLogo 图标底色同源的深海军蓝 */
  background: linear-gradient(158deg, #1e293b 0%, #152034 44%, #0b1220 100%);
  color: #e2e8f0;
  /* 两栏接缝：暗色主题下右栏底色与左栏接近，需要一道细边分开 */
  border-right: 1px solid rgba(148, 163, 184, 0.14);
  display: flex;
}

/* 极淡网格肌理，向边缘淡出 */
.grid-lines {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image:
    linear-gradient(to right, rgba(148, 163, 184, 0.075) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(148, 163, 184, 0.075) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(120% 90% at 20% 10%, #000 0%, transparent 78%);
  mask-image: radial-gradient(120% 90% at 20% 10%, #000 0%, transparent 78%);
}

.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(90px);
  pointer-events: none;
}
.glow-a {
  width: 460px;
  height: 380px;
  left: -160px;
  top: -140px;
  background: rgba(37, 99, 235, 0.3);
  animation: drift-a 26s ease-in-out infinite alternate;
}
.glow-b {
  width: 420px;
  height: 360px;
  right: -170px;
  bottom: -160px;
  background: rgba(56, 189, 248, 0.14);
  animation: drift-b 30s ease-in-out infinite alternate;
}
@keyframes drift-a {
  from { transform: translate(0, 0) scale(1); }
  to { transform: translate(64px, 44px) scale(1.1); }
}
@keyframes drift-b {
  from { transform: translate(0, 0) scale(1.06); }
  to { transform: translate(-52px, -36px) scale(1); }
}

.brandpane-inner {
  position: relative;
  z-index: 1;
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 44px;
  padding: 52px 52px 36px;
}

.brand-head {
  display: flex;
  align-items: center;
  gap: 14px;
}
.brand-logo {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  border-radius: var(--radius);
}
.brand-id {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.brand-id strong {
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 2.2px;
  color: #f1f5f9;
}
.brand-id em {
  font-style: normal;
  font-size: 10.5px;
  letter-spacing: 1.6px;
  color: rgba(148, 163, 184, 0.85);
  white-space: nowrap;
}

.brand-body {
  margin-top: auto;
  margin-bottom: auto;
}
.brand-title {
  margin: 0 0 14px;
  font-size: clamp(28px, 2.1vw, 36px);
  line-height: 1.34;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: #f8fafc;
}
.brand-title .hl {
  color: #fb923c;
}
.brand-sub {
  margin: 0 0 34px;
  max-width: 460px;
  font-size: 13px;
  line-height: 1.7;
  color: rgba(203, 213, 225, 0.72);
}

/* ============ 路径编排动画 ============ */
/* 隐喻即产品：路径被"编排"绘出 → 节点（任务节点）依次点亮 → 光珠（任务）持续流转。
   pathLength=100 归一化：绘制进度 0→100 线性对应路径位置百分比，
   节点点亮 delay = 绘制时长 × 节点在路径上的位置。 */
.route-viz {
  display: block;
  width: min(560px, 100%);
  height: auto;
  margin: 0 0 34px;
  /* 底线 */
  --rv-draw-dur: 2.4s;
}
.rv-base {
  stroke: rgba(148, 163, 184, 0.3);
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-dasharray: 3 7;
}
.rv-draw {
  stroke: url(#route-grad);
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-dasharray: 100;
  stroke-dashoffset: 100;
  animation: rv-draw var(--rv-draw-dur) cubic-bezier(0.65, 0, 0.35, 1) 0.5s forwards;
}
@keyframes rv-draw {
  to { stroke-dashoffset: 0; }
}

/* 节点：静态灰点 + 到位点亮（点亮后保持微光呼吸） */
.rv-node circle {
  fill: rgba(148, 163, 184, 0.55);
}
.rv-node .ring {
  fill: rgba(96, 165, 250, 0.2);
  stroke: none;
  opacity: 0;
  transform-origin: center;
  transform-box: fill-box;
}
.n1 .ring { animation: rv-node-pop 0.7s ease-out 0.55s forwards; }
.n2 .ring { animation: rv-node-pop 0.7s ease-out calc(0.5s + var(--rv-draw-dur) * 0.55) forwards; }
.n3 .ring { animation: rv-node-pop 0.7s ease-out calc(0.5s + var(--rv-draw-dur) * 0.96) forwards; }
@keyframes rv-node-pop {
  0% { opacity: 0; transform: scale(0.4); }
  45% { opacity: 1; transform: scale(1.25); }
  100% { opacity: 0.75; transform: scale(1); }
}
.n1 circle:first-child,
.n2 circle:first-child,
.n3 circle:first-child {
  animation: rv-node-core 0.6s ease-out forwards;
}
.n1 circle:first-child { animation-delay: 0.6s; }
.n2 circle:first-child { animation-delay: calc(0.55s + var(--rv-draw-dur) * 0.55); }
.n3 circle:first-child { animation-delay: calc(0.55s + var(--rv-draw-dur) * 0.96); }
@keyframes rv-node-core {
  to { fill: #93c5fd; }
}

/* 光珠流转：只在路径绘制完成后出现（SMIL begin=2.4s），持续循环 */
.rv-orb {
  opacity: 0;
  animation: rv-orb-in 0.8s ease-out 2.5s forwards;
}
@keyframes rv-orb-in {
  to { opacity: 1; }
}
.rv-orb.tail {
  animation-delay: 2.35s;
}

/* ============ 左栏叙事入场编排 ============ */
.brand-title {
  animation: brand-up 0.55s cubic-bezier(0.16, 1, 0.3, 1) both;
}
.brand-sub {
  animation: brand-up 0.55s cubic-bezier(0.16, 1, 0.3, 1) 0.08s both;
}
.route-viz {
  animation: brand-up 0.65s cubic-bezier(0.16, 1, 0.3, 1) 0.18s both;
}
.cap-list .cap {
  animation: brand-up 0.5s cubic-bezier(0.16, 1, 0.3, 1) both;
}
.cap-list .cap:nth-child(1) { animation-delay: 0.26s; }
.cap-list .cap:nth-child(2) { animation-delay: 0.32s; }
.cap-list .cap:nth-child(3) { animation-delay: 0.38s; }
.cap-list .cap:nth-child(4) { animation-delay: 0.44s; }
@keyframes brand-up {
  from { opacity: 0; transform: translateY(14px); }
  to { opacity: 1; transform: translateY(0); }
}

/* 左栏变宽后能力点走两列，避免右侧大片空白 */
.cap-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px 28px;
  max-width: 660px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.cap {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}
/* 左栏恒为深海军蓝，图标直接裸放，不做底块：
   跟随主题的 --surface-2/--border 在亮色下会变成白色方块，固定半透明底也仍是多余装饰 */
.cap-ic {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  /* 让 16px 图标与右侧 13.5px 标题在视觉上居中对齐 */
  margin-top: 2px;
  color: #93c5fd;
}
.cap-txt {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.cap-txt strong {
  font-size: 13.5px;
  font-weight: 600;
  letter-spacing: 0.4px;
  color: #e2e8f0;
}
.cap-txt span {
  font-size: 12px;
  line-height: 1.55;
  color: rgba(148, 163, 184, 0.82);
}

.brand-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}
.copy {
  font-size: 11.5px;
  letter-spacing: 0.08em;
  color: rgba(148, 163, 184, 0.6);
  white-space: nowrap;
}

/* ============ 右栏：表单区（跟随主题） ============ */
.formpane {
  flex: 3.5 1 0;
  /* 表单区窄于 380px 会挤压输入框，此时让左栏退让 */
  min-width: 380px;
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
  padding: 34px 32px 30px;
  border: 1px solid var(--border);
  border-radius: 18px;
  background: var(--surface);
  box-shadow:
    var(--shadow),
    0 28px 70px -28px rgba(15, 23, 42, 0.35);
  display: flex;
  flex-direction: column;
  /* 入场动画放在外层舞台：卡片本身要承载 rotateY，不能被动画的 transform 覆盖 */
}
@keyframes card-in {
  from { opacity: 0; transform: translateY(14px); }
  to { opacity: 1; transform: none; }
}

/* ===== 登录 / 注册：整卡 3D 翻转 ===== */
.card-stage {
  width: 100%;
  animation: card-in 0.5s cubic-bezier(0.16, 1, 0.3, 1) 0.08s both;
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

.card-title {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: var(--text);
}
.card-sub {
  margin: 0 0 26px;
  font-size: 12.5px;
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
  border-radius: 11px;
  background: var(--surface-2);
  transition: border-color 0.15s, box-shadow 0.15s, background 0.15s;
}
.field-input:focus-within {
  border-color: var(--primary);
  background: var(--surface);
  box-shadow: 0 0 0 4px var(--primary-soft);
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
  height: 47px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: none;
  border-radius: 11px;
  background: var(--primary);
  color: #fff;
  font-size: 14.5px;
  font-weight: 600;
  font-family: inherit;
  letter-spacing: 3px;
  cursor: pointer;
  box-shadow: 0 14px 28px color-mix(in srgb, var(--primary) 30%, transparent);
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

.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}

/* 移动端版权（桌面端在左栏底部） */
.m-copy {
  display: none;
  margin: 0;
  font-size: 11.5px;
  letter-spacing: 0.06em;
  color: var(--text-muted);
  text-align: center;
}

/* ============ 响应式：窄屏降级为单栏 ============ */
@media (max-width: 900px) {
  .split {
    flex-direction: column;
  }
  /* 左栏退化为顶部品牌条，只保留标识 */
  .brandpane {
    flex: none;
    width: 100%;
    max-width: none;
    min-width: 0;
    border-right: none;
    border-bottom: 1px solid rgba(148, 163, 184, 0.14);
  }
  .brandpane-inner {
    gap: 0;
    padding: 26px 24px;
  }
  .brand-body,
  .brand-foot {
    display: none;
  }
  .brand-head {
    justify-content: center;
  }
  .brand-id strong {
    font-size: 14px;
    letter-spacing: 1.6px;
  }
  .brand-id em {
    display: none;
  }
  .formpane {
    flex: 1;
    min-width: 0;
    padding: 34px 20px 44px;
  }
  .card {
    padding: 28px 24px 26px;
  }
  .m-copy {
    display: block;
  }
}

/* ============ 矮屏（笔记本 768p 及以下）：收紧左栏留白 ============ */
@media (max-height: 760px) and (min-width: 901px) {
  .brandpane-inner {
    padding: 38px 44px 28px;
    gap: 28px;
  }
  .brand-title {
    font-size: 26px;
    margin-bottom: 10px;
  }
  .brand-sub {
    margin-bottom: 24px;
  }
  .cap-list {
    gap: 14px 24px;
  }
  .route-viz {
    margin-bottom: 24px;
    max-height: 96px;
  }
}

/* ============ 矮屏：压缩表单规格，尽量避免右栏内部滚动 ============ */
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
  .card-title {
    font-size: 21px;
    margin-bottom: 4px;
  }
  .card-sub {
    margin-bottom: 18px;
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
}

/* ============ 动效降级 ============ */
@media (prefers-reduced-motion: reduce) {
  .split,
  .card,
  .glow-a,
  .glow-b,
  .login-error,
  .brand-title,
  .brand-sub,
  .route-viz,
  .rv-draw,
  .rv-node .ring,
  .rv-node circle:first-child,
  .cap-list .cap {
    animation: none;
  }
  /* 降级为静态画面：路径完整呈现、节点全亮、光珠隐藏 */
  .rv-draw { stroke-dashoffset: 0; }
  .rv-node .ring { opacity: 0.75; }
  .rv-node circle:first-child { fill: #93c5fd; }
  .rv-orb { display: none; }
  .submit-btn,
  .submit-btn .btn-arrow,
  .flip-stage,
  .flip-card {
    transition: none;
  }
}
</style>
