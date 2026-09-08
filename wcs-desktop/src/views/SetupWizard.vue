<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  Boxes, Check, ChevronRight, ChevronLeft,
  Zap, Loader2, ArrowRight,
  Sparkles, MapPin,
} from "lucide-vue-next";
import WcsLogo from "@/components/WcsLogo.vue";
import { getSceneTemplates, completeSetup } from "@/api/setup";
import type { SceneTemplate, PositionGridParams } from "@/api/setup";

const emit = defineEmits<{ done: [] }>();

// ==================== 状态 ====================

const currentStep = ref(0);
const submitting = ref(false);
const result = ref<{ success: boolean; message: string; steps: string[] } | null>(null);

const templates = ref<SceneTemplate[]>([]);
const loadingTemplates = ref(true);

// Step 1: 仓库类型
const selectedScene = ref("");

// Step 2: 库区地图（sample=示例数据 / custom=自定义网格 / skip=跳过不生成）
const gridMode = ref<"sample" | "custom" | "skip">("sample");
const gridParams = ref<PositionGridParams>({
  prefix: "",
  separator: "",
  aislePrefix: "",
  aislePad: 2,
  rowPad: 2,
  colPad: 2,
  layerPad: 1,
  aisleMin: 1,
  aisleMax: 6,
  rowMin: 1,
  rowMax: 2,
  colMin: 1,
  colMax: 15,
  layerMin: 1,
  layerMax: 4,
});

// ==================== 步骤定义 ====================

const steps = [
  { title: "选择仓库类型", icon: Boxes },
  { title: "库区地图", icon: MapPin },
  { title: "确认完成", icon: Sparkles },
];

// ==================== 计算属性 ====================

const isFirstStep = computed(() => currentStep.value === 0);
const isLastStep = computed(() => currentStep.value === steps.length - 1);

const canNext = computed(() => {
  switch (currentStep.value) {
    case 0: return selectedScene.value !== "";
    case 1: return true;
    case 2: return true;
    default: return false;
  }
});

// ==================== 生命周期 ====================

onMounted(async () => {
  try {
    const data = await getSceneTemplates();
    templates.value = data;
    if (data.length > 0) {
      selectedScene.value = data[0].sceneCode;
    }
  } catch (e) {
    console.warn("加载场景模板失败，使用默认", e);
    templates.value = [
      { sceneCode: "STANDARD", sceneName: "移动支架仓库", description: "移动支架仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度", chips: ["入库", "出库", "潜伏AGV", "搬运AGV"] },
      { sceneCode: "DIRECT_CARRY_NO_RACK", sceneName: "直接搬运仓库（无空架）", description: "无空架仓库：搬运AGV直达，源位不留空架", chips: ["入库", "出库", "搬运AGV"] },
      { sceneCode: "FIXED_DOCK", sceneName: "固定支架仓库", description: "接驳区固定支架常驻，双车协作转运", chips: ["入库", "出库", "潜伏AGV", "搬运AGV"] },
    ];
  }
  loadingTemplates.value = false;
});

// ==================== 导航 ====================

function next() {
  if (canNext.value && currentStep.value < steps.length - 1) {
    currentStep.value++;
  }
}

function prev() {
  if (currentStep.value > 0) {
    currentStep.value--;
  }
}

// ==================== 提交 ====================

async function submit() {
  submitting.value = true;
  try {
    const res = await completeSetup({
      sceneCode: selectedScene.value,
      positionGrid: gridMode.value === "custom" ? gridParams.value : null,
      skipPositions: gridMode.value === "skip",
    });
    result.value = res;
  } catch (e: any) {
    result.value = {
      success: false,
      message: e?.message || "初始化失败，请检查后端服务是否启动",
      steps: [],
    };
  }
  submitting.value = false;
}

const selectedTemplateName = computed(() =>
  templates.value.find(t => t.sceneCode === selectedScene.value)?.sceneName || selectedScene.value
);

const gridSummary = computed(() => {
  if (gridMode.value === "skip") return "跳过，不生成库位";
  if (gridMode.value === "sample") return "使用示例数据（6×2×15×4）";
  const g = gridParams.value;
  return `${g.aisleMax - g.aisleMin + 1}巷道 × ${g.rowMax - g.rowMin + 1}排 × ${g.colMax - g.colMin + 1}列 × ${g.layerMax - g.layerMin + 1}层`;
});
</script>

<template>
  <div class="setup-wizard">
    <!-- 顶部 -->
    <div class="setup-header">
      <div class="setup-brand">
        <div class="setup-logo"><WcsLogo :size="28" /></div>
        <div class="setup-brand-txt">
          <strong><i class="en">Z</i><i class="accent">C</i><i class="en">NEST</i><i class="cn">众仓</i></strong>
          <span>初始化向导 · 首次使用，几步完成配置</span>
        </div>
      </div>
      <span class="setup-version">v3.0</span>
    </div>

    <!-- 进度条 -->
    <div class="setup-progress" v-if="!result">
      <div class="progress-steps">
        <div
          v-for="(s, i) in steps"
          :key="i"
          class="progress-step"
          :class="{ active: i === currentStep, done: i < currentStep }"
        >
          <div class="step-dot">
            <Check v-if="i < currentStep" :size="14" />
            <component v-else :is="s.icon" :size="14" />
          </div>
          <span class="step-label">{{ s.title }}</span>
        </div>
      </div>
      <div class="progress-bar">
        <div class="progress-fill" :style="{ width: ((currentStep) / (steps.length - 1)) * 100 + '%' }" />
      </div>
    </div>

    <!-- 结果页 -->
    <div class="setup-body" v-if="result">
      <div class="result-card" :class="{ success: result.success, fail: !result.success }">
        <div class="result-icon">
          <Check v-if="result.success" :size="48" />
          <Zap v-else :size="48" />
        </div>
        <h2>{{ result.success ? "初始化完成！" : "初始化失败" }}</h2>
        <p class="result-msg">{{ result.message }}</p>
        <ul class="result-steps" v-if="result.steps.length > 0">
          <li v-for="(s, i) in result.steps" :key="i">{{ s }}</li>
        </ul>
        <button
          v-if="result.success"
          class="btn-done"
          @click="emit('done')"
        >
          进入系统
          <ArrowRight :size="16" />
        </button>
        <button
          v-else
          class="btn-retry"
          @click="result = null"
        >
          返回修改
        </button>
      </div>
    </div>

    <!-- Step 1: 选择仓库类型 -->
    <div class="setup-body" v-if="currentStep === 0 && !result">
      <div class="step-title">选择仓库类型</div>
      <p class="step-desc">选择一个适合您业务场景的仓库模板，系统将自动生成对应的库位和策略配置。</p>

      <div class="template-grid" v-if="!loadingTemplates">
        <div
          v-for="t in templates"
          :key="t.sceneCode"
          class="template-card"
          :class="{ selected: selectedScene === t.sceneCode }"
          @click="selectedScene = t.sceneCode"
        >
          <div class="template-card-header">
            <span class="template-code">{{ t.sceneCode }}</span>
            <Check v-if="selectedScene === t.sceneCode" :size="16" class="check-icon" />
          </div>
          <div class="template-name">{{ t.sceneName }}</div>
          <div class="template-desc">{{ t.description }}</div>
          <div class="template-chips" v-if="t.chips?.length">
            <span v-for="c in t.chips" :key="c" class="chip">{{ c }}</span>
          </div>
        </div>
      </div>
      <div v-else class="loading-placeholder">
        <Loader2 :size="24" class="spin" />
        <span>加载模板中...</span>
      </div>
    </div>

    <!-- Step 2: 库区地图 -->
    <div class="setup-body" v-if="currentStep === 1 && !result">
      <div class="step-title">配置库区地图</div>
      <p class="step-desc">选择使用示例数据快速体验，自定义巷道行列范围，或跳过库位配置。</p>

      <div class="map-options">
        <label class="radio-option">
          <input type="radio" v-model="gridMode" value="sample" />
          <div class="radio-content">
            <span class="radio-title">使用示例数据</span>
            <span class="radio-hint">6 巷道 × 2 排 × 15 列 × 4 层 = 720 个库位</span>
          </div>
        </label>
        <label class="radio-option">
          <input type="radio" v-model="gridMode" value="custom" />
          <div class="radio-content">
            <span class="radio-title">自定义网格参数</span>
            <span class="radio-hint">手动设置巷道、排、列、层范围</span>
          </div>
        </label>
        <label class="radio-option">
          <input type="radio" v-model="gridMode" value="skip" />
          <div class="radio-content">
            <span class="radio-title">跳过，不生成库位</span>
            <span class="radio-hint">完成初始化后，可在「库位管理」中手动生成</span>
          </div>
        </label>
      </div>

      <div class="grid-form" v-if="gridMode === 'custom'">
        <div class="grid-row">
          <div class="grid-field">
            <label>巷道范围</label>
            <div class="range-inputs">
              <input type="number" v-model.number="gridParams.aisleMin" min="1" class="range-inp" />
              <span>—</span>
              <input type="number" v-model.number="gridParams.aisleMax" min="1" class="range-inp" />
            </div>
          </div>
          <div class="grid-field">
            <label>排范围</label>
            <div class="range-inputs">
              <input type="number" v-model.number="gridParams.rowMin" min="1" class="range-inp" />
              <span>—</span>
              <input type="number" v-model.number="gridParams.rowMax" min="1" class="range-inp" />
            </div>
          </div>
        </div>
        <div class="grid-row">
          <div class="grid-field">
            <label>列范围</label>
            <div class="range-inputs">
              <input type="number" v-model.number="gridParams.colMin" min="1" class="range-inp" />
              <span>—</span>
              <input type="number" v-model.number="gridParams.colMax" min="1" class="range-inp" />
            </div>
          </div>
          <div class="grid-field">
            <label>层范围</label>
            <div class="range-inputs">
              <input type="number" v-model.number="gridParams.layerMin" min="1" class="range-inp" />
              <span>—</span>
              <input type="number" v-model.number="gridParams.layerMax" min="1" class="range-inp" />
            </div>
          </div>
        </div>
        <div class="grid-field full">
          <label>命名前缀</label>
          <input type="text" v-model="gridParams.prefix" class="text-inp" />
        </div>
      </div>
    </div>

    <!-- Step 3: 确认 -->
    <div class="setup-body" v-if="currentStep === 2 && !result">
      <div class="step-title">确认初始化配置</div>
      <p class="step-desc">请检查以下配置，确认无误后点击"完成初始化"。</p>

      <div class="summary-card">
        <div class="summary-item">
          <span class="summary-label">仓库类型</span>
          <span class="summary-val">{{ selectedTemplateName }}</span>
        </div>
        <div class="summary-item">
          <span class="summary-label">库区地图</span>
          <span class="summary-val">{{ gridSummary }}</span>
        </div>
      </div>

      <p class="hint-text">
        AGV 数量和 WMS 回调地址请在 <code>application.yml</code> 中手动配置。
      </p>

      <button class="btn-submit" @click="submit" :disabled="submitting">
        <Loader2 v-if="submitting" :size="18" class="spin" />
        <Sparkles v-else :size="18" />
        {{ submitting ? "正在初始化..." : "完成初始化" }}
      </button>
    </div>

    <!-- 导航按钮 -->
    <div class="setup-footer" v-if="!result">
      <button v-if="!isFirstStep" class="btn-nav btn-prev" @click="prev">
        <ChevronLeft :size="16" />
        上一步
      </button>
      <div v-else class="nav-spacer" />
      <button
        v-if="!isLastStep"
        class="btn-nav btn-next"
        :disabled="!canNext"
        @click="next"
      >
        下一步
        <ChevronRight :size="16" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.setup-wizard {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--background);
  color: var(--text);
  overflow: hidden;
}

/* ===== 顶部 ===== */
.setup-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 28px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.setup-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}
.setup-logo {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: transparent;
}
.setup-brand-txt {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.setup-brand-txt strong {
  display: inline-flex;
  align-items: baseline;
  gap: 0;
  font-size: 16px;
  color: var(--text);
}
.setup-brand-txt strong i {
  font-style: normal;
}
.setup-brand-txt strong .en {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 17px;
  font-weight: 900;
  color: var(--text);
}
.setup-brand-txt strong .accent {
  font-family: "Segoe UI Black", "Segoe UI", "Helvetica Neue", sans-serif;
  font-size: 17px;
  font-weight: 900;
  color: #f97316;
}
.setup-brand-txt strong .cn {
  font-family: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", "Source Han Sans SC", sans-serif;
  font-weight: 700;
  letter-spacing: 1px;
  color: #f97316;
  margin-left: 6px;
}
.setup-brand-txt span {
  font-size: 12px;
  color: var(--text-muted);
}
.setup-version {
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 20px;
  background: var(--surface-3);
  color: var(--text-muted);
  font-weight: 500;
}

/* ===== 进度条 ===== */
.setup-progress {
  padding: 24px 28px 0;
  flex-shrink: 0;
}
.progress-steps {
  display: flex;
  justify-content: space-between;
  margin-bottom: 12px;
}
.progress-step {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  flex: 1;
  position: relative;
}
.step-dot {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--surface-3);
  color: var(--text-muted);
  border: 2px solid var(--border);
  transition: all 0.3s;
}
.progress-step.active .step-dot {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
  box-shadow: 0 0 0 4px var(--primary-soft);
}
.progress-step.done .step-dot {
  background: var(--success);
  border-color: var(--success);
  color: #fff;
}
.step-label {
  font-size: 11px;
  color: var(--text-muted);
  white-space: nowrap;
  transition: color 0.3s;
}
.progress-step.active .step-label {
  color: var(--primary);
  font-weight: 600;
}
.progress-step.done .step-label {
  color: var(--success);
}
.progress-bar {
  height: 3px;
  background: var(--surface-3);
  border-radius: 2px;
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  background: var(--primary);
  border-radius: 2px;
  transition: width 0.4s ease;
}

/* ===== 主体 ===== */
.setup-body {
  flex: 1;
  overflow: auto;
  padding: 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.step-title {
  font-size: 22px;
  font-weight: 700;
  color: var(--text);
  margin-bottom: 6px;
}
.step-desc {
  font-size: 14px;
  color: var(--text-muted);
  margin-bottom: 28px;
  text-align: center;
  max-width: 500px;
}

/* ===== Step 1: 模板卡片 ===== */
.template-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 16px;
  width: 100%;
  max-width: 860px;
}
.template-card {
  padding: 20px;
  border: 2px solid var(--border);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s;
  background: var(--surface);
  position: relative;
}
.template-card:hover {
  border-color: var(--primary);
  box-shadow: 0 4px 16px var(--primary-soft);
}
.template-card.selected {
  border-color: var(--primary);
  background: var(--primary-soft);
}
.template-card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 10px;
}
.template-code {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 4px;
  background: var(--primary-soft);
  color: var(--primary);
  text-transform: uppercase;
}
.check-icon {
  color: var(--primary);
}
.template-name {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 6px;
}
.template-desc {
  font-size: 13px;
  color: var(--text-muted);
  margin-bottom: 12px;
}
.template-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.chip {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 20px;
  background: var(--surface-3);
  color: var(--text-2);
}

.loading-placeholder {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--text-muted);
  padding: 40px;
}

/* ===== Step 2: 地图 ===== */
.map-options {
  width: 100%;
  max-width: 560px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 24px;
}
.radio-option {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 16px;
  border: 1px solid var(--border);
  border-radius: 12px;
  cursor: pointer;
  background: var(--surface);
  transition: all 0.15s;
}
.radio-option:hover {
  border-color: var(--primary);
}
.radio-option input[type="radio"] {
  margin-top: 2px;
  accent-color: var(--primary);
}
.radio-content {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.radio-title {
  font-size: 14px;
  font-weight: 600;
}
.radio-hint {
  font-size: 12px;
  color: var(--text-muted);
}

.grid-form {
  width: 100%;
  max-width: 480px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.grid-row {
  display: flex;
  gap: 16px;
}
.grid-field {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.grid-field.full {
  flex: none;
  width: 100%;
}
.grid-field label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
}
.range-inputs {
  display: flex;
  align-items: center;
  gap: 8px;
}
.range-inputs span {
  color: var(--text-muted);
}
.range-inp {
  width: 70px;
  height: 36px;
  text-align: center;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--text);
  font-size: 14px;
}
.text-inp {
  width: 100%;
  height: 40px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--text);
  font-size: 14px;
}
.text-inp:focus, .range-inp:focus {
  outline: none;
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--primary-soft);
}

/* ===== Step 3: 确认 ===== */
.summary-card {
  width: 100%;
  max-width: 560px;
  border: 1px solid var(--border);
  border-radius: 12px;
  overflow: hidden;
  margin-bottom: 20px;
  background: var(--surface);
}
.summary-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 20px;
  border-bottom: 1px solid var(--border);
}
.summary-item:last-child {
  border-bottom: none;
}
.summary-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-2);
}
.summary-val {
  font-size: 13px;
  color: var(--text);
  font-weight: 500;
}

.hint-text {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 24px;
  text-align: center;
}
.hint-text code {
  padding: 2px 6px;
  background: var(--surface-3);
  border-radius: 4px;
  font-size: 12px;
}

.btn-submit {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 36px;
  border: none;
  border-radius: 12px;
  background: linear-gradient(135deg, var(--primary), var(--accent));
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
  box-shadow: 0 4px 16px var(--primary-soft);
}
.btn-submit:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 6px 24px var(--primary-soft);
}
.btn-submit:disabled {
  opacity: 0.7;
  cursor: not-allowed;
}

/* ===== 导航按钮 ===== */
.setup-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 28px;
  border-top: 1px solid var(--border);
  flex-shrink: 0;
}
.nav-spacer {
  flex: 1;
}
.btn-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 22px;
  border-radius: 10px;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}
.btn-prev {
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
}
.btn-prev:hover {
  border-color: var(--primary);
  color: var(--primary);
  background: var(--primary-soft);
}
.btn-next {
  border: none;
  background: var(--primary);
  color: #fff;
}
.btn-next:hover:not(:disabled) {
  background: var(--primary-600);
  box-shadow: 0 2px 8px var(--primary-soft);
}
.btn-next:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

/* ===== 结果页 ===== */
.result-card {
  text-align: center;
  max-width: 500px;
  padding: 40px;
}
.result-card.success .result-icon {
  color: var(--success);
  margin-bottom: 16px;
}
.result-card.fail .result-icon {
  color: var(--danger);
  margin-bottom: 16px;
}
.result-card h2 {
  font-size: 20px;
  margin-bottom: 8px;
}
.result-msg {
  color: var(--text-muted);
  font-size: 14px;
  margin-bottom: 20px;
}
.result-steps {
  text-align: left;
  list-style: none;
  padding: 0;
  margin: 0 auto 24px;
  max-width: 400px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.result-steps li {
  font-size: 13px;
  color: var(--text-2);
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--surface-3);
}
.result-steps li::before {
  content: "✓ ";
  color: var(--success);
  font-weight: 700;
}

.btn-done, .btn-retry {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 32px;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}
.btn-done {
  border: none;
  background: var(--primary);
  color: #fff;
}
.btn-done:hover {
  background: var(--primary-600);
  box-shadow: 0 4px 16px var(--primary-soft);
}
.btn-retry {
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
}
.btn-retry:hover {
  border-color: var(--primary);
  color: var(--primary);
}

/* ===== 动画 ===== */
.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
