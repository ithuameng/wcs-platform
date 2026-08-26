<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import { Search } from "lucide-vue-next";
import { listScenes, getActiveScene, compareScenes } from "@/api/scene";
import type { SceneConfig } from "@/api/scene";
import { toast } from "@/composables/useToast";
import ToastHost from "@/components/ToastHost.vue";

// ==================== 状态 ====================

const scenes = ref<SceneConfig[]>([]);
const activeSceneCode = ref("");
const codeA = ref("");
const codeB = ref("");
const loading = ref(false);
const result = ref<any>(null);
const hasCompared = ref(false);

const quickPairs = computed(() => {
  if (scenes.value.length < 2) return [];
  if (!activeSceneCode.value) return [];
  return scenes.value
    .filter((s) => s.sceneCode !== activeSceneCode.value)
    .map((s) => ({ a: activeSceneCode.value, b: s.sceneCode }));
});

// ==================== 数据加载 ====================

async function init() {
  try {
    const [listRes, activeRes] = await Promise.all([listScenes(), getActiveScene()]);
    if (listRes.success) {
      scenes.value = listRes.data || [];
      if (!scenes.value.some((s) => s.active)) {
        scenes.value = scenes.value.map((s) => ({
          ...s,
          active: s.sceneCode === activeSceneCode.value,
        }));
      }
    }
    if (activeRes.success && activeRes.data) {
      activeSceneCode.value = activeRes.data.sceneCode || "";
      if (activeSceneCode.value && codeA.value === "") codeA.value = activeSceneCode.value;
      const other = scenes.value.find((s) => s.sceneCode !== activeSceneCode.value);
      if (other && codeB.value === "") codeB.value = other.sceneCode;
    }
    if (scenes.value.length >= 2 && !codeA.value && !codeB.value) {
      codeA.value = scenes.value[0].sceneCode;
      codeB.value = scenes.value[1].sceneCode;
    }
  } catch (e: any) {
    toast("error", "加载场景列表失败: " + (e?.message || e));
  }
}

function optionLabel(s: SceneConfig): string {
  return `${s.sceneName} (${s.sceneCode})${s.active ? " ★" : ""}`;
}

// ==================== 对比 ====================

async function doCompare() {
  if (!codeA.value || !codeB.value) return toast("error", "请选择两个场景");
  if (codeA.value === codeB.value) return toast("error", "请选择不同的场景");
  loading.value = true;
  try {
    const res = await compareScenes(codeA.value, codeB.value);
    if (!res.success) {
      toast("error", res.message || "对比失败");
      return;
    }
    result.value = res.data;
    hasCompared.value = true;
  } catch (e: any) {
    toast("error", "对比失败: " + (e?.message || e));
  } finally {
    loading.value = false;
  }
}

function quickCompare(a: string, b: string) {
  codeA.value = a;
  codeB.value = b;
  doCompare();
}

// ==================== 结果渲染 ====================

interface DiffRow {
  field: string;
  a: string;
  b: string;
  isList?: boolean;
  listA?: string[];
  listB?: string[];
  changed: boolean;
}

const resultRows = computed<DiffRow[]>(() => {
  const data = result.value;
  if (!data) return [];
  const sceneA: SceneConfig = data.sceneA;
  const sceneB: SceneConfig = data.sceneB;
  const diffFields = new Set((data.diffs || []).map((d: any) => d.field));

  const boolFmt = (v: boolean) => (v ? "✅ 启用" : "❌ 关闭");
  const empty = (v: any) => (v ? String(v) : "(无)");
  const listFmt = (l: string[]) => (l && l.length ? l.join(", ") : "(空)");

  const rows: DiffRow[] = [
    { field: "场景名称", a: sceneA.sceneName, b: sceneB.sceneName, changed: diffFields.has("场景名称") },
    { field: "描述", a: empty(sceneA.description), b: empty(sceneB.description), changed: diffFields.has("描述") },
    { field: "潜伏AGV", a: boolFmt(!!sceneA.latentEnabled), b: boolFmt(!!sceneB.latentEnabled), changed: diffFields.has("潜伏AGV") },
    { field: "搬运AGV", a: boolFmt(!!sceneA.carryEnabled), b: boolFmt(!!sceneB.carryEnabled), changed: diffFields.has("搬运AGV") },
    { field: "入库开关", a: boolFmt(!!sceneA.inboundEnabled), b: boolFmt(!!sceneB.inboundEnabled), changed: diffFields.has("入库开关") },
    { field: "出库开关", a: boolFmt(!!sceneA.outboundEnabled), b: boolFmt(!!sceneB.outboundEnabled), changed: diffFields.has("出库开关") },
    { field: "移库开关", a: boolFmt(!!sceneA.moveEnabled), b: boolFmt(!!sceneB.moveEnabled), changed: diffFields.has("移库开关") },
    { field: "补空架开关", a: boolFmt(!!sceneA.replenishEnabled), b: boolFmt(!!sceneB.replenishEnabled), changed: diffFields.has("补空架开关") },
    {
      field: "入库策略链", a: listFmt(sceneA.inboundStrategyChain), b: listFmt(sceneB.inboundStrategyChain),
      isList: true, listA: sceneA.inboundStrategyChain || [], listB: sceneB.inboundStrategyChain || [],
      changed: diffFields.has("入库策略链"),
    },
    {
      field: "出库策略链", a: listFmt(sceneA.outboundStrategyChain), b: listFmt(sceneB.outboundStrategyChain),
      isList: true, listA: sceneA.outboundStrategyChain || [], listB: sceneB.outboundStrategyChain || [],
      changed: diffFields.has("出库策略链"),
    },
    {
      field: "补空架策略链", a: listFmt(sceneA.replenishStrategyChain), b: listFmt(sceneB.replenishStrategyChain),
      isList: true, listA: sceneA.replenishStrategyChain || [], listB: sceneB.replenishStrategyChain || [],
      changed: diffFields.has("补空架策略链"),
    },
    {
      field: "移库策略链", a: listFmt(sceneA.moveStrategyChain), b: listFmt(sceneB.moveStrategyChain),
      isList: true, listA: sceneA.moveStrategyChain || [], listB: sceneB.moveStrategyChain || [],
      changed: diffFields.has("移库策略链"),
    },
    { field: "直运巷道", a: empty(sceneA.directAisles), b: empty(sceneB.directAisles), changed: diffFields.has("直运巷道") },
    { field: "全域直运", a: boolFmt(!!sceneA.globalDirect), b: boolFmt(!!sceneB.globalDirect), changed: diffFields.has("全域直运") },
    { field: "接驳位策略", a: sceneA.dockStrategy || "NORMAL", b: sceneB.dockStrategy || "NORMAL", changed: diffFields.has("接驳位策略") },
    { field: "无移动空架", a: boolFmt(!!sceneA.noRackMode), b: boolFmt(!!sceneB.noRackMode), changed: diffFields.has("无移动空架") },
    { field: "自动补空架", a: boolFmt(!!sceneA.replenishAutoStart), b: boolFmt(!!sceneB.replenishAutoStart), changed: diffFields.has("自动补空架") },
    { field: "补空架阈值", a: String(sceneA.replenishThreshold ?? "-"), b: String(sceneB.replenishThreshold ?? "-"), changed: diffFields.has("补空架阈值") },
    { field: "补空架间隔(秒)", a: String(sceneA.replenishIntervalSec ?? "-"), b: String(sceneB.replenishIntervalSec ?? "-"), changed: diffFields.has("补空架间隔(秒)") },
    { field: "蓄单池开关", a: boolFmt(!!sceneA.orderPoolEnabled), b: boolFmt(!!sceneB.orderPoolEnabled), changed: diffFields.has("蓄单池开关") },
    { field: "蓄单时长(秒)", a: String(sceneA.accumulationSeconds ?? "-"), b: String(sceneB.accumulationSeconds ?? "-"), changed: diffFields.has("蓄单时长(秒)") },
    { field: "最大活跃通道", a: String(sceneA.maxActiveChannels ?? "-"), b: String(sceneB.maxActiveChannels ?? "-"), changed: diffFields.has("最大活跃通道") },
    { field: "巷道优先调度", a: boolFmt(!!sceneA.aislePriorityEnabled), b: boolFmt(!!sceneB.aislePriorityEnabled), changed: diffFields.has("巷道优先调度") },
    { field: "巷道优先最大等待(ms)", a: String(sceneA.aislePriorityMaxWaitMs ?? "-"), b: String(sceneB.aislePriorityMaxWaitMs ?? "-"), changed: diffFields.has("巷道优先最大等待(ms)") },
    { field: "热力巷道开关", a: boolFmt(!!sceneA.hotAisleEnabled), b: boolFmt(!!sceneB.hotAisleEnabled), changed: diffFields.has("热力巷道开关") },
    { field: "热力巷道列表", a: empty(sceneA.highPriorityAisles), b: empty(sceneB.highPriorityAisles), changed: diffFields.has("热力巷道列表") },
    { field: "热力倍率", a: String(sceneA.hotAisleBoostFactor ?? "-"), b: String(sceneB.hotAisleBoostFactor ?? "-"), changed: diffFields.has("热力倍率") },
  ];
  return rows;
});

const summary = computed(() => {
  const data = result.value;
  if (!data?.summary) return null;
  return data.summary as { totalFields: number; diffCount: number; sameCount: number };
});

function listTagCls(item: string, other: string[] | undefined, side: "a" | "b"): string {
  if (!other || other.length === 0) return "same";
  if (other.includes(item)) return "same";
  return side === "a" ? "removed" : "added";
}

onMounted(init);
</script>

<template>
  <div class="page">
    <!-- ===== 场景选择器 ===== -->
    <div class="card selector-bar">
      <div class="sel-row">
        <select v-model="codeA" class="input sel" @change="codeA && codeB ? doCompare() : null">
          <option value="">-- 选择场景 A --</option>
          <option v-for="s in scenes" :key="'a' + s.sceneCode" :value="s.sceneCode">{{ optionLabel(s) }}</option>
        </select>
        <span class="vs-badge">VS</span>
        <select v-model="codeB" class="input sel" @change="codeA && codeB ? doCompare() : null">
          <option value="">-- 选择场景 B --</option>
          <option v-for="s in scenes" :key="'b' + s.sceneCode" :value="s.sceneCode">{{ optionLabel(s) }}</option>
        </select>
        <button class="btn btn-primary" :disabled="loading" @click="doCompare">
          <Search :size="15" /> {{ loading ? '对比中...' : '开始对比' }}
        </button>
      </div>
      <div class="quick-compare">
        <span class="qlabel">⚡ 快速对比:</span>
        <template v-if="quickPairs.length">
          <button v-for="(p, i) in quickPairs" :key="i" class="btn btn-sm" @click="quickCompare(p.a, p.b)">
            ★ {{ p.a }} vs {{ p.b }}
          </button>
        </template>
        <span v-else-if="scenes.length < 2" class="muted">需要至少 2 个场景才能对比</span>
        <span v-else class="muted">请先激活一个场景以启用快速对比</span>
      </div>
    </div>

    <!-- ===== 结果区 ===== -->
    <div v-if="!hasCompared" class="empty-state">
      <span class="icon">⚖️</span>
      <h3>选择两个场景进行对比</h3>
      <p>对比场景的策略链、开关与调度参数差异</p>
    </div>

    <template v-else-if="result && summary">
      <div class="summary">
        <div class="summary-card diff"><span class="num">{{ summary.diffCount }}</span><span class="label">🔶 差异项</span></div>
        <div class="summary-card same"><span class="num">{{ summary.sameCount }}</span><span class="label">✅ 相同项</span></div>
        <div class="summary-card"><span class="num">{{ summary.totalFields }}</span><span class="label">📊 总字段</span></div>
      </div>

      <div class="compare-panel">
        <div class="panel-header">
          <div class="field-h">字段</div>
          <div class="scene-h">
            {{ result.sceneA.sceneName }}
            <span v-if="result.sceneA.sceneCode === activeSceneCode" class="active-badge">当前</span>
          </div>
          <div class="scene-h">
            {{ result.sceneB.sceneName }}
            <span v-if="result.sceneB.sceneCode === activeSceneCode" class="active-badge">当前</span>
          </div>
        </div>

        <div v-for="(row, i) in resultRows" :key="i" class="diff-row" :class="{ changed: row.changed }">
          <div class="field-name">{{ row.changed ? '⚠ ' : '' }}{{ row.field }}</div>
          <div class="value">
            <template v-if="row.isList">
              <span v-if="!row.listA || !row.listA.length" class="empty-txt">(空)</span>
              <span v-else v-for="item in row.listA" :key="'a' + item" class="strategy-tag" :class="listTagCls(item, row.listB, 'a')">{{ item }}</span>
            </template>
            <template v-else>{{ row.a }}</template>
          </div>
          <div class="value">
            <template v-if="row.isList">
              <span v-if="!row.listB || !row.listB.length" class="empty-txt">(空)</span>
              <span v-else v-for="item in row.listB" :key="'b' + item" class="strategy-tag" :class="listTagCls(item, row.listA, 'b')">{{ item }}</span>
            </template>
            <template v-else>{{ row.b }}</template>
          </div>
        </div>
      </div>
    </template>

    <ToastHost />
  </div>
</template>

<script lang="ts">
export default { name: "SceneCompare" };
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }

/* ===== 选择器 ===== */
.selector-bar { padding: 20px 24px; }
.sel-row { display: flex; gap: 14px; align-items: center; flex-wrap: wrap; }
.sel { min-width: 240px; flex: 1; max-width: 320px; }
.vs-badge {
  font-size: 17px; font-weight: 800; color: var(--primary);
  background: var(--primary-soft); border: 1px solid var(--primary);
  padding: 7px 12px; border-radius: var(--radius-sm);
}
.quick-compare {
  display: flex; gap: 8px; flex-wrap: wrap; align-items: center;
  margin-top: 14px; padding-top: 14px; border-top: 1px solid var(--border);
}
.qlabel { font-size: 12px; color: var(--text-muted); font-weight: 600; }
.btn-sm { padding: 5px 12px; font-size: 12px; }
.muted { font-size: 12px; color: var(--text-muted); }

/* ===== 空状态 ===== */
.empty-state {
  text-align: center; padding: 70px 20px; color: var(--text-muted);
  background: var(--surface); border: 2px dashed var(--border-strong);
  border-radius: var(--radius-lg);
}
.empty-state .icon { font-size: 52px; margin-bottom: 12px; opacity: 0.3; display: block; }
.empty-state h3 { font-size: 17px; color: var(--text-2); margin: 0 0 6px; }
.empty-state p { font-size: 13px; margin: 0; }

/* ===== 摘要 ===== */
.summary { display: flex; gap: 14px; flex-wrap: wrap; }
.summary-card {
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius);
  padding: 16px 24px; text-align: center; min-width: 130px; flex: 1;
  display: flex; flex-direction: column; gap: 4px;
}
.summary-card .num { font-size: 32px; font-weight: 800; letter-spacing: -1px; }
.summary-card .label { font-size: 12px; color: var(--text-muted); }
.summary-card.diff { border-color: var(--warning); background: var(--warning-soft); }
.summary-card.diff .num { color: var(--warning); }
.summary-card.same { border-color: var(--success); background: var(--success-soft); }
.summary-card.same .num { color: var(--success); }

/* ===== 对比面板 ===== */
.compare-panel {
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius);
  overflow: hidden; box-shadow: var(--shadow-sm);
}
.panel-header {
  display: grid; grid-template-columns: 220px 1fr 1fr;
  background: var(--surface-2); border-bottom: 1px solid var(--border);
}
.panel-header div { padding: 13px 20px; font-weight: 700; font-size: 13.5px; display: flex; align-items: center; gap: 8px; }
.field-h { color: var(--text-muted); font-size: 12px; }
.scene-h { color: var(--text); justify-content: center; }
.active-badge { font-size: 10px; background: var(--success); color: #fff; padding: 2px 8px; border-radius: 4px; font-weight: 600; }

.diff-row { display: grid; grid-template-columns: 220px 1fr 1fr; border-bottom: 1px solid var(--border); }
.diff-row:last-child { border-bottom: none; }
.diff-row .field-name {
  padding: 12px 18px; font-size: 13px; color: var(--text-muted); font-weight: 500;
  display: flex; align-items: center; border-right: 1px solid var(--border);
}
.diff-row .value { padding: 12px 18px; font-size: 13px; display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.diff-row .value:nth-of-type(2) { border-right: 1px solid var(--border); }
.diff-row.changed { background: var(--warning-soft); }
.diff-row.changed .field-name { color: var(--warning); font-weight: 700; }
.diff-row.changed .value { color: var(--warning); }

.empty-txt { color: var(--text-muted); font-style: italic; font-size: 12px; }
.strategy-tag {
  display: inline-block; padding: 3px 10px; border-radius: 5px;
  font-size: 11px; margin: 1px; font-weight: 600; font-family: var(--mono);
  border: 1px solid transparent;
}
.strategy-tag.same { background: var(--surface-3); color: var(--text-muted); border-color: var(--border); }
.strategy-tag.added { background: var(--success-soft); color: var(--success); border-color: var(--success); }
.strategy-tag.removed { background: var(--danger-soft); color: var(--danger); text-decoration: line-through; border-color: var(--danger); }

@media (max-width: 900px) {
  .panel-header, .diff-row { grid-template-columns: 140px 1fr 1fr; }
  .field-h, .field-name { font-size: 12px; }
}
</style>
