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
    <div class="login-card">
      <div class="login-brand">
        <WcsLogo :size="56" />
        <div class="login-title">
          <span>智能仓储控制系统</span>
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

        <div v-if="error" class="login-error">
          <AlertCircle :size="14" />
          <span>{{ error }}</span>
        </div>

        <button type="submit" class="login-btn" :disabled="loading">
          <Loader2 v-if="loading" :size="15" class="spin" />
          <template v-else>登 录</template>
          <ArrowRight v-if="!loading" :size="15" />
        </button>
      </form>

      <div class="login-foot mono">v3.0 · Engine Ready</div>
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
  background:
    radial-gradient(1200px 500px at 20% -10%, rgba(37, 99, 235, 0.10), transparent 60%),
    radial-gradient(900px 420px at 110% 110%, rgba(249, 115, 22, 0.08), transparent 55%),
    var(--background);
}

.login-card {
  width: 380px;
  padding: 36px 34px 22px;
  border: 1px solid var(--border);
  border-radius: 16px;
  background: var(--surface);
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.10);
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.login-brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.login-title {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.login-title span {
  font-size: 11px;
  letter-spacing: 2.5px;
  color: var(--text-muted);
}

.login-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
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
}
.field-input {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 40px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: 10px;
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
}

.login-btn {
  height: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  border: none;
  border-radius: 10px;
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

.login-foot {
  text-align: center;
  font-size: 10.5px;
  letter-spacing: 1.5px;
  color: var(--text-muted);
  opacity: 0.85;
}

.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
