<script setup lang="ts">
import { ref, onMounted } from "vue";
import { me } from "@/api/auth";

const displayName = ref("");
const username = ref("");

onMounted(async () => {
  try {
    const u = await me();
    displayName.value = u.displayName || u.username || "";
    username.value = u.username || "";
  } catch {
    /* 401 由 http.ts 统一跳登录 */
  }
});

defineOptions({ inheritAttrs: false });
</script>

<template>
  <div class="home-viz">
    <!-- 欢迎词居中，背景仅保留网格 -->
    <div class="viz-greet">
      <h1 class="greet-hi">欢迎您，{{ displayName || "用户" }}</h1>
      <div class="greet-line"></div>
      <p class="greet-sub">Welcome, {{ username || "User" }} · Intelligent Warehouse Control System</p>
    </div>
  </div>
</template>

<style scoped>
.home-viz {
  position: relative;
  height: 100%;
  min-height: 0;
  border: 1px solid var(--border);
  border-radius: 10px;
  overflow: hidden;
  background-color: var(--surface);
}

/* 欢迎词：整卡居中 */
.viz-greet {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 0 24px;
  pointer-events: none;
}
.greet-hi {
  margin: 0;
  font-size: clamp(24px, 3.6vh, 38px);
  font-weight: 700;
  letter-spacing: 3px;
  text-indent: 3px;
  line-height: 1.3;
  color: var(--text);
}
.greet-line {
  width: 56px;
  height: 2px;
  border-radius: 2px;
  margin: 12px auto 10px;
  background: var(--border-strong);
}
.greet-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 1.4px;
  text-indent: 1.4px;
  color: var(--text-muted);
}
</style>
