<script setup lang="ts">
import { ref } from "vue";
import { Loader2, User, Lock, AlertCircle, ArrowRight } from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import { login } from "@/api/auth";

const emit = defineEmits<{ (e: "done"): void }>();

const username = ref("");
const password = ref("");
const error = ref("");
const loading = ref(false);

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
    emit("done");
  } catch (e: any) {
    error.value = e?.response?.data?.message || e?.message || "登录失败，请稍后重试";
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="login-root">
    <!-- 插画背景：仓库横剖面（货架/彩箱/AGV），配色跟随明暗主题 -->
    <svg class="scene" viewBox="0 0 1200 700" preserveAspectRatio="xMidYMax slice" fill="none" aria-hidden="true">
      <!-- 云 -->
      <g class="sc-cloud cloud-a">
        <ellipse cx="150" cy="96" rx="52" ry="14" />
        <ellipse cx="196" cy="86" rx="34" ry="11" />
      </g>
      <g class="sc-cloud cloud-b">
        <ellipse cx="1010" cy="140" rx="46" ry="12" />
        <ellipse cx="1052" cy="131" rx="28" ry="9" />
      </g>

      <!-- 地面 -->
      <rect class="sc-floor" x="-60" y="566" width="1320" height="200" />
      <rect class="sc-floor-line" x="-60" y="562" width="1320" height="4" rx="2" />

      <!-- AGV 行进虚线 -->
      <path class="sc-route" d="M330 576 H890" stroke-dasharray="10 12" />

      <!-- 左货架 -->
      <g>
        <rect class="sc-post" x="90" y="340" width="10" height="226" rx="3" />
        <rect class="sc-post" x="205" y="340" width="10" height="226" rx="3" />
        <rect class="sc-post" x="320" y="340" width="10" height="226" rx="3" />
        <rect class="sc-shelf" x="90" y="396" width="240" height="8" rx="3" />
        <rect class="sc-shelf" x="90" y="456" width="240" height="8" rx="3" />
        <rect class="sc-shelf" x="90" y="516" width="240" height="8" rx="3" />
        <line class="sc-brace" x1="100" y1="350" x2="205" y2="396" />
        <line class="sc-brace" x1="215" y1="350" x2="320" y2="396" />
        <!-- 货箱 -->
        <g class="sc-box"><rect fill="#fb923c" x="112" y="362" width="46" height="34" rx="5"/><rect fill="#fff" opacity=".35" x="131" y="362" width="8" height="34"/></g>
        <g class="sc-box"><rect fill="#2dd4bf" x="166" y="366" width="36" height="30" rx="5"/><rect fill="#fff" opacity=".35" x="180" y="366" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#94a3b8" x="242" y="362" width="46" height="34" rx="5"/><rect fill="#fff" opacity=".3" x="260" y="362" width="9" height="34"/></g>
        <g class="sc-box"><rect fill="#2dd4bf" x="102" y="426" width="40" height="30" rx="5"/><rect fill="#fff" opacity=".35" x="118" y="426" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#fb923c" x="228" y="424" width="50" height="32" rx="5"/><rect fill="#fff" opacity=".35" x="248" y="424" width="9" height="32"/></g>
        <g class="sc-box"><rect fill="#94a3b8" x="150" y="486" width="44" height="30" rx="5"/><rect fill="#fff" opacity=".3" x="167" y="486" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#fb923c" x="250" y="484" width="42" height="32" rx="5"/><rect fill="#fff" opacity=".35" x="266" y="484" width="8" height="32"/></g>
      </g>

      <!-- 右货架 -->
      <g>
        <rect class="sc-post" x="870" y="340" width="10" height="226" rx="3" />
        <rect class="sc-post" x="985" y="340" width="10" height="226" rx="3" />
        <rect class="sc-post" x="1100" y="340" width="10" height="226" rx="3" />
        <rect class="sc-shelf" x="870" y="396" width="240" height="8" rx="3" />
        <rect class="sc-shelf" x="870" y="456" width="240" height="8" rx="3" />
        <rect class="sc-shelf" x="870" y="516" width="240" height="8" rx="3" />
        <line class="sc-brace" x1="880" y1="350" x2="985" y2="396" />
        <line class="sc-brace" x1="995" y1="350" x2="1100" y2="396" />
        <g class="sc-box"><rect fill="#2dd4bf" x="892" y="364" width="44" height="32" rx="5"/><rect fill="#fff" opacity=".35" x="909" y="364" width="8" height="32"/></g>
        <g class="sc-box"><rect fill="#fb923c" x="944" y="366" width="36" height="30" rx="5"/><rect fill="#fff" opacity=".35" x="958" y="366" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#94a3b8" x="1020" y="362" width="48" height="34" rx="5"/><rect fill="#fff" opacity=".3" x="1039" y="362" width="9" height="34"/></g>
        <g class="sc-box"><rect fill="#fb923c" x="884" y="426" width="42" height="30" rx="5"/><rect fill="#fff" opacity=".35" x="900" y="426" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#94a3b8" x="1008" y="424" width="50" height="32" rx="5"/><rect fill="#fff" opacity=".3" x="1028" y="424" width="9" height="32"/></g>
        <g class="sc-box"><rect fill="#2dd4bf" x="930" y="486" width="46" height="30" rx="5"/><rect fill="#fff" opacity=".35" x="948" y="486" width="8" height="30"/></g>
        <g class="sc-box"><rect fill="#fb923c" x="1040" y="484" width="40" height="32" rx="5"/><rect fill="#fff" opacity=".35" x="1055" y="484" width="8" height="32"/></g>
      </g>

      <!-- 右侧托盘堆 -->
      <g>
        <rect class="sc-pallet" x="1150" y="546" width="58" height="8" rx="2" />
        <rect fill="#2dd4bf" x="1156" y="518" width="40" height="28" rx="4" />
        <rect fill="#fb923c" x="1162" y="492" width="32" height="26" rx="4" />
      </g>

      <!-- AGV：沿虚线往返搬运 -->
      <g class="sc-agv">
        <animateTransform
          attributeName="transform"
          type="translate"
          values="0 0; 440 0; 0 0"
          keyTimes="0;0.5;1"
          calcMode="spline"
          keySplines="0.45 0 0.55 1;0.45 0 0.55 1"
          dur="11s"
          repeatCount="indefinite"
        />
        <rect class="sc-agv-body" x="348" y="526" width="68" height="26" rx="7" />
        <rect class="sc-agv-light" x="410" y="534" width="5" height="8" rx="2" />
        <circle class="sc-wheel" cx="364" cy="554" r="7" />
        <circle class="sc-wheel" cx="400" cy="554" r="7" />
        <rect fill="#fb923c" x="360" y="498" width="44" height="28" rx="5" />
        <rect fill="#fff" opacity=".35" x="377" y="498" width="8" height="28" />
      </g>
    </svg>

    <!-- 中央登录卡 -->
    <main class="login-card">
      <div class="card-pulse" aria-hidden="true"></div>

      <div class="login-brand">
        <WcsLogo :size="40" />
        <div class="brand-text">
          <h1>智能仓储控制系统</h1>
          <p>Warehouse Control System</p>
        </div>
      </div>

      <form class="login-form" @submit.prevent="submit">
        <label class="field">
          <span class="field-label">用户名</span>
          <div class="field-input">
            <User :size="15" class="field-icon" />
            <input
              v-model="username"
              type="text"
              placeholder="请输入用户名"
              autocomplete="username"
              autofocus
            />
          </div>
        </label>

        <label class="field">
          <span class="field-label">密码</span>
          <div class="field-input">
            <Lock :size="15" class="field-icon" />
            <input
              v-model="password"
              type="password"
              placeholder="请输入密码"
              autocomplete="current-password"
            />
          </div>
        </label>

        <div v-if="error" class="login-error" role="alert">
          <AlertCircle :size="14" />
          <span>{{ error }}</span>
        </div>

        <button type="submit" class="login-btn" :disabled="loading">
          <Loader2 v-if="loading" :size="15" class="spin" />
          <template v-else>登 录</template>
          <ArrowRight v-if="!loading" :size="15" />
        </button>
      </form>
    </main>

    <!-- 角落状态信息 -->
    <div class="corner left mono">v3.0</div>
    <div class="corner right mono">
      <i class="dot" aria-hidden="true"></i>ENGINE READY
    </div>
  </div>
</template>

<style scoped>
.login-root {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  background:
    radial-gradient(900px 480px at 18% 0%, color-mix(in srgb, var(--primary) 7%, transparent), transparent 65%),
    radial-gradient(760px 420px at 100% 100%, color-mix(in srgb, var(--accent-brand) 6%, transparent), transparent 60%),
    var(--background);
}

/* ===== 插画背景（配色用 color-mix 跟随主题） ===== */
.scene {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

.sc-floor { fill: color-mix(in srgb, var(--text-muted) 10%, var(--background)); }
.sc-floor-line { fill: color-mix(in srgb, var(--text-muted) 30%, var(--background)); }
.sc-post,
.sc-shelf { fill: var(--border-strong); }
.sc-brace { stroke: var(--border-strong); stroke-width: 3; stroke-linecap: round; opacity: 0.55; }
.sc-pallet { fill: var(--border-strong); }
.sc-route { stroke: var(--accent-brand); stroke-width: 2.5; opacity: 0.5; animation: route-dash 1.6s linear infinite; }
@keyframes route-dash {
  to { stroke-dashoffset: -44; }
}
.sc-agv-body { fill: var(--text-2); }
.sc-agv-light { fill: var(--accent-brand); }
.sc-wheel { fill: var(--text); }
.sc-cloud { fill: color-mix(in srgb, var(--text-muted) 22%, transparent); }
.cloud-a { animation: cloud-drift 46s ease-in-out infinite alternate; }
.cloud-b { animation: cloud-drift 58s ease-in-out -20s infinite alternate-reverse; }
@keyframes cloud-drift {
  from { transform: translateX(0); }
  to { transform: translateX(56px); }
}

/* ===== 中央登录卡 ===== */
.login-card {
  position: relative;
  width: min(360px, calc(100vw - 48px));
  padding: 30px 30px 26px;
  border: 1px solid var(--border);
  border-radius: 12px;
  background: var(--surface);
  box-shadow:
    0 1px 2px rgba(15, 23, 42, 0.04),
    0 24px 60px -12px rgba(15, 23, 42, 0.18);
  display: flex;
  flex-direction: column;
  gap: 24px;
  animation: card-in 0.4s cubic-bezier(0.16, 1, 0.3, 1);
}
@keyframes card-in {
  from { opacity: 0; transform: translateY(10px) scale(0.985); }
  to { opacity: 1; transform: none; }
}

/* 顶边运行指示条：橙色脉冲缓慢扫过，暗示系统在运行 */
.card-pulse {
  position: absolute;
  top: -1px;
  left: 12px;
  right: 12px;
  height: 2px;
  border-radius: 2px;
  overflow: hidden;
}
.card-pulse::after {
  content: "";
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent, var(--accent-brand), transparent);
  transform: translateX(-100%);
  animation: pulse-run 3.6s ease-in-out infinite;
}
@keyframes pulse-run {
  0% { transform: translateX(-100%); }
  55%, 100% { transform: translateX(100%); }
}

.login-brand {
  display: flex;
  align-items: center;
  gap: 13px;
}
.brand-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.brand-text h1 {
  margin: 0;
  font-size: 17.5px;
  font-weight: 800;
  letter-spacing: 1.5px;
  color: var(--text);
  white-space: nowrap;
}
.brand-text p {
  margin: 0;
  font-size: 9.5px;
  letter-spacing: 3.2px;
  text-transform: uppercase;
  color: var(--text-muted);
}

.login-form {
  display: flex;
  flex-direction: column;
  gap: 15px;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.field-label {
  font-size: 12px;
  color: var(--text-2);
  font-weight: 600;
  letter-spacing: 0.5px;
}
.field-input {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 42px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: 9px;
  background: var(--surface-2);
  transition: border-color 0.15s, box-shadow 0.15s;
}
.field-input:focus-within {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--primary-soft);
}
.field-icon {
  color: var(--text-muted);
  flex-shrink: 0;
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

.login-error {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border: 1px solid var(--danger-soft);
  border-radius: 8px;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12.5px;
  animation: error-in 0.22s cubic-bezier(0.16, 1, 0.3, 1);
}
@keyframes error-in {
  from { opacity: 0; transform: translateY(-4px); }
  to { opacity: 1; transform: none; }
}

.login-btn {
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  border: none;
  border-radius: 9px;
  background: var(--primary);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  font-family: inherit;
  letter-spacing: 3px;
  cursor: pointer;
  transition: filter 0.15s, transform 0.1s;
}
.login-btn:hover:not(:disabled) {
  filter: brightness(1.08);
}
.login-btn:active:not(:disabled) {
  transform: scale(0.99);
}
.login-btn:disabled {
  opacity: 0.75;
  cursor: not-allowed;
}

/* ===== 角落状态 ===== */
.corner {
  position: absolute;
  bottom: 16px;
  font-size: 10px;
  letter-spacing: 2px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 7px;
  z-index: 2;
}
.corner.left { left: 20px; }
.corner.right { right: 20px; }
.corner .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #22c55e;
  animation: dot-breathe 2.4s ease-in-out infinite;
}
@keyframes dot-breathe {
  0%, 100% { opacity: 0.45; }
  50% { opacity: 1; }
}

.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}

/* ===== 动效降级 ===== */
@media (prefers-reduced-motion: reduce) {
  .sc-route,
  .sc-agv,
  .cloud-a,
  .cloud-b,
  .card-pulse::after,
  .corner .dot,
  .login-error,
  .login-card {
    animation: none;
  }
  .card-pulse::after {
    transform: none;
    opacity: 0.35;
  }
}
</style>
