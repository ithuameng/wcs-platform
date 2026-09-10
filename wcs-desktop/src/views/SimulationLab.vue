<script setup lang="ts">
/**
 * 仿真实验室
 * <p>
 * 在 --spring.profiles.active=simulator 模式下生效，
 * 提供倍速控制、故障注入和实时状态监控。
 * 真实 WMS 任务通过 VirtualAgvDriver 拦截，自动模拟 AGV 回调。
 */
import { ref, onMounted, onUnmounted } from "vue";
import { Zap, AlertTriangle, Gauge, Activity, Play, WifiOff, Router, Clock, BookOpen } from "lucide-vue-next";
import { getWsClient } from "@/services/websocket";
import {
  getSimulationStatus, setSpeed, toggleFaultInject, injectFault,
  type SimulationStatus,
} from "@/api/ops";

const status = ref<SimulationStatus | null>(null);
const speedInput = ref(8);
const message = ref("");

let timer: number | null = null;

const speedPresets = [0.5, 1, 2, 4, 8, 16, 32, 64];

async function fetchStatus() {
  try {
    status.value = await getSimulationStatus();
    if (status.value) speedInput.value = status.value.speedMultiplier;
  } catch { /* 后端未启动仿真模式 */ }
}

async function onSetSpeed(factor: number) {
  try {
    await setSpeed(factor);
    speedInput.value = factor;
    showMsg(`倍速已设为 ${factor}x`);
    fetchStatus();
  } catch (e: any) {
    showMsg(e?.response?.data?.message || "设置失败");
  }
}

async function onCustomSpeed() {
  await onSetSpeed(speedInput.value);
}

async function onToggleFault() {
  const newVal = !status.value?.faultInjectEnabled;
  try {
    await toggleFaultInject(newVal);
    showMsg(`故障注入已${newVal ? "启用" : "禁用"}`);
    fetchStatus();
  } catch (e: any) {
    showMsg(e?.response?.data?.message || "操作失败");
  }
}

async function onInjectFault(type: string) {
  try {
    await injectFault(type);
    showMsg(`故障已注入: ${type}`);
    fetchStatus();
  } catch (e: any) {
    showMsg(e?.response?.data?.message || "注入失败");
  }
}

function showMsg(text: string) {
  message.value = text;
  setTimeout(() => { if (message.value === text) message.value = ""; }, 3000);
}

const wsClient = getWsClient();
let wsUnsub: (() => void) | null = null;

onMounted(() => {
  fetchStatus();
  wsClient.subscribe("sim:status");
  wsUnsub = wsClient.on("push", (msg) => {
    if (msg.topic === "sim:status") fetchStatus();
  });
});
onUnmounted(() => {
  wsClient.unsubscribe("sim:status");
  wsUnsub?.();
});
</script>

<template>
  <div class="lab-page">

    <!-- 页面标题 -->
    <div class="page-header">
      <div class="header-left">
        <div class="header-icon-box">
          <Activity class="header-icon" />
        </div>
        <div>
          <h2 class="header-title">仿真实验室</h2>
          <p class="header-sub">虚拟 AGV 驱动，无需硬件即可演示完整业务流程</p>
        </div>
      </div>
      <div class="header-right">
        <div class="conn-dot" :class="{ ok: status }" />
        <span class="conn-text">{{ status ? "已连接" : "等待连接…" }}</span>
      </div>
    </div>

    <!-- 操作反馈 -->
    <Transition name="toast">
      <div v-if="message" class="toast">{{ message }}</div>
    </Transition>

    <!-- 状态指标卡 -->
    <div class="kpi-row">
      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--primary-soft);">
          <Gauge class="kpi-svg" style="color: var(--primary);" />
        </div>
        <div class="kpi-body">
          <div class="kpi-value">
            <span class="mono">{{ status?.speedMultiplier ?? "-" }}</span>
            <span class="kpi-unit">x</span>
          </div>
          <div class="kpi-label">当前倍速</div>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--success-soft);">
          <Activity class="kpi-svg" style="color: var(--success);" />
        </div>
        <div class="kpi-body">
          <div class="kpi-value mono">{{ status?.activeAgvCount ?? 0 }}</div>
          <div class="kpi-label">活跃 AGV</div>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-icon" style="background: var(--info-soft);">
          <Zap class="kpi-svg" style="color: var(--info);" />
        </div>
        <div class="kpi-body">
          <div class="kpi-value mono">{{ status?.completedTaskCount ?? 0 }}</div>
          <div class="kpi-label">已完成任务</div>
        </div>
      </div>

      <div class="kpi-card" :class="{ danger: status?.faultInjectEnabled }">
        <div class="kpi-icon" :style="status?.faultInjectEnabled
          ? 'background: var(--danger-soft);'
          : 'background: var(--surface-3);'">
          <AlertTriangle class="kpi-svg"
            :style="status?.faultInjectEnabled ? 'color: var(--danger);' : 'color: var(--text-muted);'" />
        </div>
        <div class="kpi-body">
          <div class="kpi-value" :class="{ 'text-danger': status?.faultInjectEnabled }">
            {{ status?.faultInjectEnabled ? "开启" : "关闭" }}
          </div>
          <div class="kpi-label">故障注入</div>
        </div>
      </div>
    </div>

    <!-- 主要内容双栏 -->
    <div class="main-grid">
      <!-- 倍速控制 -->
      <div class="card speed-card">
        <div class="card-header">
          <Gauge class="section-icon" />
          <span>倍速控制</span>
        </div>

        <div class="speed-visual">
          <div class="speed-gauge">
            <div class="gauge-fill mono" :style="{ width: Math.min((speedInput / 64) * 100, 100) + '%' }"></div>
          </div>
          <div class="gauge-label mono">{{ speedInput }}x</div>
        </div>

        <div class="preset-grid">
          <button
            v-for="p in speedPresets" :key="p"
            class="preset-btn"
            :class="{ on: status?.speedMultiplier === p }"
            @click="onSetSpeed(p)"
          >
            {{ p }}<span class="preset-x">x</span>
          </button>
        </div>

        <div class="custom-speed">
          <input
            class="input speed-input"
            type="number"
            v-model.number="speedInput"
            min="0.1" max="128" step="0.1"
            @keyup.enter="onCustomSpeed"
          />
          <button class="btn btn-primary" @click="onCustomSpeed">
            <Play :size="14" /> 应用
          </button>
        </div>
      </div>

      <!-- 故障注入 -->
      <div class="card fault-card" :class="{ danger: status?.faultInjectEnabled }">
        <div class="card-header">
          <AlertTriangle class="section-icon" :class="{ pulse: status?.faultInjectEnabled }" />
          <span>故障注入</span>
        </div>

        <div class="fault-toggle-row">
          <span class="fault-desc">
            {{ status?.faultInjectEnabled ? "已开启 · 10% 随机延迟 + 5% AGV 离线" : "开启后随机注入延迟与离线故障" }}
          </span>
          <button
            class="toggle-switch"
            :class="{ on: status?.faultInjectEnabled }"
            @click="onToggleFault"
          >
            <span class="toggle-thumb"></span>
          </button>
        </div>

        <div class="fault-divider"></div>
        <div class="fault-buttons">
          <button class="fault-btn" @click="onInjectFault('PLC_DISCONNECT')">
            <span class="fault-icon-box" style="background: var(--info-soft);">
              <WifiOff :size="15" style="color: var(--info);" />
            </span>
            <div class="fault-btn-text">
              <span class="fault-name">PLC 断连</span>
              <span class="fault-hint">模拟 PLC 通信中断</span>
            </div>
          </button>

          <button class="fault-btn" @click="onInjectFault('AGV_OFFLINE')">
            <span class="fault-icon-box" style="background: var(--danger-soft);">
              <Router :size="15" style="color: var(--danger);" />
            </span>
            <div class="fault-btn-text">
              <span class="fault-name">AGV 离线</span>
              <span class="fault-hint">模拟 AGV 掉线</span>
            </div>
          </button>

          <button class="fault-btn" @click="onInjectFault('NETWORK_DELAY')">
            <span class="fault-icon-box" style="background: var(--warning-soft);">
              <Clock :size="15" style="color: var(--warning);" />
            </span>
            <div class="fault-btn-text">
              <span class="fault-name">网络延迟</span>
              <span class="fault-hint">模拟网络超时</span>
            </div>
          </button>
        </div>
      </div>
    </div>

    <!-- 使用说明 -->
    <div class="card guide-card">
      <div class="card-header">
        <BookOpen class="section-icon" />
        <span>使用方式</span>
      </div>
      <div class="guide-steps">
        <div class="guide-step">
          <div class="step-num">1</div>
          <div class="step-body">
            <div class="step-title">启动仿真模式</div>
            <code class="step-code">--spring.profiles.active=simulator</code>
          </div>
        </div>
        <div class="guide-step">
          <div class="step-num">2</div>
          <div class="step-body">
            <div class="step-title">硬件驱动替换</div>
            <div class="step-desc">VirtualAgvDriver / 虚拟PLC服务器 自动接管</div>
          </div>
        </div>
        <div class="guide-step">
          <div class="step-num">3</div>
          <div class="step-body">
            <div class="step-title">下发任务</div>
            <div class="step-desc">通过 WMS 接口下发，AGV 回调自动模拟</div>
          </div>
        </div>
        <div class="guide-step">
          <div class="step-num">4</div>
          <div class="step-body">
            <div class="step-title">调节演示节奏</div>
            <div class="step-desc">调整倍速控制演示速度，故障注入测试容错</div>
          </div>
        </div>
      </div>
    </div>

  </div>
</template>

<style scoped>
/* ========== 页面容器 ========== */
.lab-page {
  max-width: 860px;
  margin: 0 auto;
  padding: 28px 32px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* ========== 页头 ========== */
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 2px;
}
.header-left { display: flex; align-items: center; gap: 14px; }
.header-icon-box {
  width: 42px; height: 42px;
  border-radius: 12px;
  background: var(--accent-soft);
  display: grid;
  place-items: center;
}
.header-icon { width: 22px; height: 22px; color: var(--accent); }
.header-title { font-size: 20px; font-weight: 700; color: var(--text); margin: 0; line-height: 1.3; }
.header-sub { font-size: 13px; color: var(--text-muted); margin: 2px 0 0; }

.header-right { display: flex; align-items: center; gap: 8px; }
.conn-dot {
  width: 9px; height: 9px;
  border-radius: 50%;
  background: var(--text-muted);
  box-shadow: 0 0 0 3px var(--surface-3);
}
.conn-dot.ok {
  background: var(--success);
  box-shadow: 0 0 0 3px var(--success-soft);
  animation: pulse-dot 2s ease-in-out infinite;
}
.conn-text { font-size: 12px; color: var(--text-muted); font-family: var(--mono); }

@keyframes pulse-dot {
  0%, 100% { box-shadow: 0 0 0 3px var(--success-soft); }
  50% { box-shadow: 0 0 0 7px rgba(22, 163, 74, 0.12); }
}

/* ========== 操作 Toast ========== */
.toast {
  background: var(--primary);
  color: #fff;
  padding: 10px 20px;
  border-radius: var(--radius-sm);
  font-size: 13px;
  font-weight: 500;
  box-shadow: var(--shadow-md);
  text-align: center;
}
.toast-enter-active, .toast-leave-active { transition: all 0.25s ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translateY(-8px); }

/* ========== KPI 卡片行 ========== */
.kpi-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}
.kpi-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
  transition: all 0.15s ease;
}
.kpi-card:hover { box-shadow: var(--shadow); }
.kpi-card.danger {
  border-color: var(--danger);
  background: rgba(239, 68, 68, 0.04);
  box-shadow: 0 0 14px rgba(239, 68, 68, 0.15), var(--shadow-sm);
}

.kpi-icon {
  width: 42px; height: 42px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  transition: background 0.2s;
}
.kpi-svg { width: 20px; height: 20px; }

.kpi-body { min-width: 0; }
.kpi-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--text);
  line-height: 1.2;
}
.kpi-value.text-danger { color: var(--danger); }
.kpi-unit { font-size: 14px; font-weight: 500; color: var(--text-muted); }
.kpi-label { font-size: 12px; color: var(--text-muted); margin-top: 2px; }

/* ========== 双栏布局 ========== */
.main-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

/* ========== 卡片通用 ========== */
.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
  padding: 0;
  overflow: hidden;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.card-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 16px 20px 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
}
.section-icon { width: 18px; height: 18px; color: var(--accent); flex-shrink: 0; }
.section-icon.pulse { animation: icon-pulse 1.4s ease-in-out infinite; }

@keyframes icon-pulse {
  0%, 100% { color: var(--danger); }
  50% { color: var(--accent); }
}

/* ========== 倍速控制 ========== */
.speed-card { padding-bottom: 20px; }

.speed-visual {
  padding: 18px 20px 14px;
  display: flex;
  align-items: center;
  gap: 14px;
}
.speed-gauge {
  flex: 1;
  height: 6px;
  border-radius: 3px;
  background: var(--surface-3);
  overflow: hidden;
}
.gauge-fill {
  height: 100%;
  border-radius: 3px;
  background: linear-gradient(90deg, var(--accent), var(--primary));
  transition: width 0.4s cubic-bezier(0.4, 0, 0.2, 1);
}
.gauge-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-2);
  min-width: 40px;
  text-align: right;
}

.preset-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 6px;
  padding: 0 20px 14px;
}
.preset-btn {
  padding: 8px 0;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--text-2);
  cursor: pointer;
  font-size: 15px;
  font-weight: 600;
  font-family: var(--mono);
  transition: all 0.15s ease;
  text-align: center;
}
.preset-btn:hover {
  border-color: var(--accent);
  color: var(--accent);
  background: var(--accent-soft);
}
.preset-btn.on {
  background: var(--accent);
  border-color: var(--accent);
  color: #fff;
  box-shadow: 0 2px 8px rgba(8, 145, 178, 0.3);
}
.preset-x { font-size: 11px; font-weight: 500; opacity: 0.7; }

.custom-speed {
  display: flex;
  gap: 8px;
  padding: 0 20px;
}
.speed-input { width: 100px; }

/* ========== 故障注入 ========== */
.fault-card.danger {
  border-color: var(--danger);
  box-shadow: 0 0 16px rgba(239, 68, 68, 0.12), var(--shadow-sm);
}

.fault-toggle-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  gap: 14px;
}
.fault-desc {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.5;
}

/* 拨动开关 */
.toggle-switch {
  width: 44px;
  height: 26px;
  border-radius: 13px;
  background: var(--surface-3);
  border: 1px solid var(--border);
  cursor: pointer;
  position: relative;
  transition: all 0.2s ease;
  flex-shrink: 0;
}
.toggle-switch.on {
  background: var(--danger);
  border-color: var(--danger);
}
.toggle-thumb {
  position: absolute;
  top: 2px; left: 2px;
  width: 20px; height: 20px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(0,0,0,0.15);
  transition: transform 0.2s cubic-bezier(0.4, 0, 0.2, 1);
}
.toggle-switch.on .toggle-thumb { transform: translateX(18px); }

.fault-divider {
  height: 1px;
  background: var(--border);
  margin: 0 20px;
}

.fault-buttons {
  padding: 14px 20px 20px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.fault-btn {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  cursor: pointer;
  text-align: left;
  transition: all 0.15s ease;
}
.fault-btn:hover {
  border-color: var(--primary);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}

.fault-icon-box {
  width: 34px; height: 34px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.fault-btn-text { display: flex; flex-direction: column; gap: 1px; }
.fault-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}
.fault-hint {
  font-size: 11px;
  color: var(--text-muted);
}

/* ========== 使用说明 ========== */
.guide-card { padding-bottom: 20px; }

.guide-steps {
  padding: 14px 20px 0;
  display: flex;
  flex-direction: column;
  gap: 0;
}

.guide-step {
  display: flex;
  gap: 14px;
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}
.guide-step:last-child { border-bottom: none; }

.step-num {
  width: 26px; height: 26px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 12px;
  font-weight: 700;
  font-family: var(--mono);
  display: grid;
  place-items: center;
  flex-shrink: 0;
  margin-top: 1px;
}

.step-body { flex: 1; }
.step-title { font-size: 13px; font-weight: 600; color: var(--text); margin-bottom: 3px; }
.step-desc { font-size: 12px; color: var(--text-muted); }
.step-code {
  display: inline-block;
  padding: 2px 8px;
  background: var(--surface-3);
  border-radius: 4px;
  font-size: 12px;
  font-family: var(--mono);
  color: var(--info);
  margin-top: 2px;
}

/* ========== 响应式 ========== */
@media (max-width: 760px) {
  .lab-page { padding: 20px 16px; gap: 14px; }
  .kpi-row { grid-template-columns: repeat(2, 1fr); }
  .main-grid { grid-template-columns: 1fr; }
}
</style>
