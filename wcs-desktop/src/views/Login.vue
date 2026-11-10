<script setup lang="ts">
import { ref } from "vue";
import { Loader2, User, Lock, AlertCircle } from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import { login } from "@/api/auth";

const emit = defineEmits<{ (e: "done"): void }>();

const USERNAME_KEY = "wcs-login-username";

const savedUsername = localStorage.getItem(USERNAME_KEY) ?? "";
const username = ref(savedUsername);
const password = ref("");
const remember = ref(!!savedUsername);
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
    if (remember.value) {
      localStorage.setItem(USERNAME_KEY, username.value.trim());
    } else {
      localStorage.removeItem(USERNAME_KEY);
    }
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
    <!-- 背景装饰：两团极淡光斑 -->
    <i class="glow glow-a" aria-hidden="true"></i>
    <i class="glow glow-b" aria-hidden="true"></i>

    <main class="stage">
      <!-- 品牌区：深底大字 -->
      <header class="brand">
        <WcsLogo :size="44" />
        <h1 class="brand-name">智能仓储控制系统</h1>
        <p class="brand-slogan">任务编排 · 分步执行 · 准时抵达</p>
      </header>

      <!-- 登录卡 -->
      <section class="card">
        <!-- 编排微动画：细线依次点亮 3 个节点 -->
        <svg class="oline" viewBox="0 0 264 20" fill="none" aria-hidden="true">
          <path class="oline-path" d="M10 10 H254" />
          <circle class="oline-dot d1" cx="10" cy="10" r="4" />
          <circle class="oline-dot d2" cx="132" cy="10" r="4" />
          <circle class="oline-dot d3" cx="254" cy="10" r="4" />
          <circle class="oline-halo" cx="254" cy="10" r="4" />
        </svg>

        <h2 class="card-title">欢迎回来</h2>
        <p class="card-sub">登录以继续，开始今天的调度工作</p>

        <form @submit.prevent="submit">
          <label class="field">
            <span class="field-label">用户名</span>
            <div class="field-input">
              <User :size="16" class="field-icon" />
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
              <Lock :size="16" class="field-icon" />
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

          <label class="remember-row">
            <input v-model="remember" type="checkbox" class="remember-box" />
            <span>记住用户名</span>
          </label>

          <button type="submit" class="submit-btn" :disabled="loading">
            <Loader2 v-if="loading" :size="16" class="spin" />
            <span>{{ loading ? "登录中…" : "登 录" }}</span>
          </button>
        </form>
      </section>
    </main>

    <footer class="copy">Copyright © 2026 智能仓储控制系统 All Rights Reserved.</footer>
  </div>
</template>

<style scoped>
.login {
  position: relative;
  z-index: 1;
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 44px 24px 64px;
  overflow: hidden;
  /* 恒定深色底：深海军蓝渐变 */
  background: linear-gradient(135deg, #071120 0%, #0f1b33 46%, #14294b 100%);
}

/* ===== 背景光斑：极淡、缓慢漂移 ===== */
.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(100px);
  pointer-events: none;
}
.glow-a {
  width: 520px;
  height: 440px;
  left: -140px;
  top: -160px;
  background: rgba(37, 99, 235, 0.28);
  animation: drift-a 24s ease-in-out infinite alternate;
}
.glow-b {
  width: 480px;
  height: 420px;
  right: -150px;
  bottom: -180px;
  background: rgba(249, 115, 22, 0.16);
  animation: drift-b 28s ease-in-out infinite alternate;
}
@keyframes drift-a {
  from { transform: translate(0, 0) scale(1); }
  to { transform: translate(70px, 50px) scale(1.12); }
}
@keyframes drift-b {
  from { transform: translate(0, 0) scale(1.08); }
  to { transform: translate(-60px, -40px) scale(1); }
}

/* ===== 舞台：品牌 + 卡片，整体入场 ===== */
.stage {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  animation: stage-in 0.55s cubic-bezier(0.16, 1, 0.3, 1);
}
@keyframes stage-in {
  from { opacity: 0; transform: translateY(16px); }
  to { opacity: 1; transform: none; }
}

.brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  margin-bottom: 30px;
  text-align: center;
}
.brand-name {
  margin: 4px 0 0;
  font-size: 26px;
  font-weight: 800;
  letter-spacing: 3px;
  color: #f1f5f9;
}
.brand-slogan {
  margin: 0;
  font-size: 12px;
  letter-spacing: 4px;
  color: rgba(226, 232, 240, 0.6);
}

/* ===== 登录卡：跟随应用明暗主题 ===== */
.card {
  width: min(400px, calc(100vw - 48px));
  padding: 28px 34px 30px;
  border: 1px solid var(--border);
  border-radius: 18px;
  background: var(--surface);
  box-shadow:
    0 2px 6px rgba(2, 8, 23, 0.18),
    0 30px 80px -20px rgba(2, 8, 23, 0.55);
  display: flex;
  flex-direction: column;
}

/* 编排微动画：细线绘制 + 节点依次亮起，末端持续呼吸 */
.oline {
  width: 180px;
  height: 14px;
  margin: 0 auto 20px;
  display: block;
}
.oline-path {
  stroke: var(--border-strong);
  stroke-width: 2;
  stroke-linecap: round;
}
.oline-dot {
  fill: var(--accent-brand);
  transform-box: fill-box;
  transform-origin: center;
  transform: scale(0);
  animation: dot-pop 0.45s cubic-bezier(0.16, 1, 0.3, 1) forwards;
}
.d1 { animation-delay: 0.4s; }
.d2 { animation-delay: 0.9s; }
.d3 { animation-delay: 1.4s; }
@keyframes dot-pop {
  from { transform: scale(0); }
  to { transform: scale(1); }
}
.oline-halo {
  fill: none;
  stroke: var(--accent-brand);
  stroke-width: 1.5;
  transform-box: fill-box;
  transform-origin: center;
  opacity: 0;
  animation: halo-breathe 2.6s ease-out 1.9s infinite;
}
@keyframes halo-breathe {
  0% { transform: scale(1); opacity: 0.7; }
  70%, 100% { transform: scale(2.4); opacity: 0; }
}

.card-title {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 0.5px;
  color: var(--text);
}
.card-sub {
  margin: 0 0 24px;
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
  height: 48px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: 12px;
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

.login-error {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  margin-bottom: 12px;
  border: 1px solid var(--danger-soft);
  border-radius: 10px;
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
  margin: 2px 0 18px;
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

.submit-btn {
  height: 48px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: none;
  border-radius: 12px;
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

/* ===== 底部版权（恒定深底，用固定浅色） ===== */
.copy {
  position: fixed;
  bottom: 0;
  left: 0;
  width: 100%;
  padding: 12px 0;
  text-align: center;
  color: rgba(226, 232, 240, 0.55);
  font-size: 11.5px;
  letter-spacing: 0.08em;
}

.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}

/* ===== 动效降级 ===== */
@media (prefers-reduced-motion: reduce) {
  .glow-a,
  .glow-b,
  .oline-dot,
  .oline-halo,
  .login-error,
  .stage {
    animation: none;
  }
  .oline-dot { transform: scale(1); }
}
</style>
