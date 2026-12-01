/**
 * 策略图总览 —— 可视化查看与管理「用 JSON 定义的编排策略」。
 *
 * 数据来自后端 t_orchestration_graph（数据库为事实源，localStorage 仅离线镜像）。
 * 支持：启用/停用（仅启用中的图会被编排链路解析执行）、编译校验、删除、跳转设计器编辑。
 */
<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  Plus,
  Trash2,
  RefreshCw,
  Search,
  RotateCcw,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  ShieldCheck,
  PencilLine,
} from "lucide-vue-next";
import { listGraphs, deleteGraph, setGraphEnabled, validateGraph, type GraphSummary, type GraphValidation } from "@/api/orchestration";
import { useFlowNav } from "@/composables/useFlowNav";
import { toast } from "@/composables/useToast";
import ConfirmModal from "@/components/ConfirmModal.vue";
import EmptyState from "@/components/EmptyState.vue";
import Drawer from "@/components/Drawer.vue";

const emit = defineEmits<{ (e: "navigate", key: string): void }>();
const flowNav = useFlowNav();

const list = ref<GraphSummary[]>([]);
const loading = ref(false);
const search = ref("");
const togglingCode = ref("");

const confirmOpen = ref(false);
const deleting = ref(false);
const deleteTarget = ref<GraphSummary | null>(null);

const checkOpen = ref(false);
const checking = ref(false);
const checkResult = ref<GraphValidation | null>(null);
const checkTarget = ref<GraphSummary | null>(null);

const stats = computed(() => ({
  total: list.value.length,
  enabled: list.value.filter((g) => g.enabled !== false).length,
  disabled: list.value.filter((g) => g.enabled === false).length,
  steps: list.value.reduce((sum, g) => sum + (g.stepCount ?? 0), 0),
}));

const filtered = computed(() => {
  const q = search.value.trim().toLowerCase();
  if (!q) return list.value;
  return list.value.filter((g) =>
    (g.displayName || "").toLowerCase().includes(q) ||
    (g.graphCode || "").toLowerCase().includes(q) ||
    (g.strategyName || "").toLowerCase().includes(q) ||
    (g.directionCode || "").toLowerCase().includes(q));
});
const hasFilter = computed(() => !!search.value.trim());

async function fetchList() {
  loading.value = true;
  try {
    list.value = await listGraphs();
  } catch (e: any) {
    toast("error", e?.message || "加载策略图失败");
  } finally {
    loading.value = false;
  }
}

async function handleToggle(g: GraphSummary) {
  if (togglingCode.value) return;
  togglingCode.value = g.graphCode;
  try {
    await setGraphEnabled(g.graphCode, g.enabled === false);
    toast("success", g.enabled === false ? "已启用" : "已停用");
    await fetchList();
  } catch (e: any) {
    toast("error", e?.message || "操作失败");
  } finally {
    togglingCode.value = "";
  }
}

async function handleCheck(g: GraphSummary) {
  checkTarget.value = g;
  checkResult.value = null;
  checkOpen.value = true;
  checking.value = true;
  try {
    checkResult.value = await validateGraph(g);
  } catch (e: any) {
    checkOpen.value = false;
    toast("error", e?.message || "校验失败");
  } finally {
    checking.value = false;
  }
}

function openInDesigner(g: GraphSummary) {
  if (flowNav) flowNav.openGraph(g.graphCode);
  else emit("navigate", "flowDesigner");
}

function confirmDelete(g: GraphSummary) {
  deleteTarget.value = g;
  confirmOpen.value = true;
}

async function handleDelete() {
  if (!deleteTarget.value) return;
  deleting.value = true;
  try {
    await deleteGraph(deleteTarget.value.graphCode);
    toast("success", "策略图已删除");
    confirmOpen.value = false;
    deleteTarget.value = null;
    await fetchList();
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  } finally {
    deleting.value = false;
  }
}

onMounted(fetchList);
</script>

<template>
  <div class="sg-page">
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ stats.total }}</span><span class="lbl">策略总数</span></div>
        <div class="stat"><span class="num">{{ stats.enabled }}</span><span class="lbl">启用中</span></div>
        <div class="stat"><span class="num">{{ stats.disabled }}</span><span class="lbl">已停用</span></div>
        <div class="stat"><span class="num">{{ stats.steps }}</span><span class="lbl">步骤合计</span></div>
      </div>
      <div class="filters">
        <div class="search">
          <Search :size="15" />
          <input v-model="search" class="input" placeholder="搜索名称 / 策略标识 / 方向" />
        </div>
        <button v-if="hasFilter" class="btn btn-ghost" @click="search = ''"><RotateCcw :size="14" /> 重置</button>
        <button class="btn btn-ghost refresh-btn" :disabled="loading" @click="fetchList">
          <RefreshCw :size="14" :class="{ spin: loading }" /> 刷新
        </button>
        <button class="btn btn-primary" @click="emit('navigate', 'flowDesigner')">
          <Plus :size="14" /> 新建策略
        </button>
      </div>
    </div>

    <div class="tbl-wrap">
      <div v-if="loading" class="center-msg"><div class="spinner" /><p>加载中...</p></div>
      <EmptyState v-else-if="!filtered.length && !search" title="暂无策略图">
      </EmptyState>
      <EmptyState v-else-if="!filtered.length" title="未找到匹配的策略">
        <button class="btn btn-ghost" @click="search = ''">清除筛选</button>
      </EmptyState>
      <table v-else class="data-tbl">
        <thead>
          <tr>
            <th class="col-name">策略名称</th>
            <th class="col-strategy">策略标识</th>
            <th class="col-dir">方向</th>
            <th class="col-num">节点</th>
            <th class="col-num">步骤</th>
            <th class="col-on">状态</th>
            <th class="col-time">更新时间</th>
            <th class="col-act">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="g in filtered" :key="g.graphCode" :class="{ off: g.enabled === false }">
            <td class="col-name">
              <div class="name-cell">
                <span class="gname">{{ g.displayName || g.graphCode }}</span>
                <small v-if="g.description" class="gdesc">{{ g.description }}</small>
              </div>
            </td>
            <td class="col-strategy"><code class="scode">{{ g.strategyName }}</code></td>
            <td class="col-dir">
              <span class="dir-badge">{{ g.directionCode || "通用" }}</span>
            </td>
            <td class="col-num"><span class="mono">{{ g.nodes?.length ?? "—" }}</span></td>
            <td class="col-num"><span class="mono">{{ g.stepCount ?? "—" }}</span></td>
            <td class="col-on">
              <button class="on-badge" :class="g.enabled === false ? 'off' : 'on'" :disabled="togglingCode === g.graphCode" title="点击切换启停" @click="handleToggle(g)">
                {{ g.enabled === false ? "停用" : "启用" }}
              </button>
            </td>
            <td class="col-time"><span class="mono time">{{ g.updateTime || "—" }}</span></td>
            <td class="col-act">
              <div class="act-row">
                <button class="ico-btn" title="编译校验" @click="handleCheck(g)"><ShieldCheck :size="14" /></button>
                <button class="ico-btn edit" title="在设计器中打开" @click="openInDesigner(g)"><PencilLine :size="14" /></button>
                <button class="ico-btn del" title="删除" @click="confirmDelete(g)"><Trash2 :size="14" /></button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Drawer v-model:open="checkOpen" width="560">
      <template #title>
        <div class="drawer-title-wrap">
          <ShieldCheck :size="18" />
          <span>编译校验 · {{ checkTarget?.displayName || checkTarget?.graphCode }}</span>
        </div>
      </template>
      <div v-if="checking" class="center-msg"><div class="spinner" /><p>编译中...</p></div>
      <div v-else-if="checkResult" class="check-body">
        <div class="check-summary" :class="checkResult.ok ? 'ok' : 'bad'">
          <CheckCircle2 v-if="checkResult.ok" :size="16" />
          <XCircle v-else :size="16" />
          <span>{{ checkResult.ok ? "编译通过" : "编译存在错误" }} · 产出 {{ checkResult.stepCount }} 个步骤</span>
        </div>

        <div v-if="checkResult.diagnostics.length" class="diag-list">
          <div v-for="(d, i) in checkResult.diagnostics" :key="i" class="diag" :class="d.level">
            <AlertTriangle :size="13" />
            <span>{{ d.message }}</span>
          </div>
        </div>
        <div v-else class="diag-none">无诊断信息</div>

        <div v-if="checkResult.steps.length" class="steps">
          <span class="section-label">步骤预览</span>
          <div v-for="(s, i) in checkResult.steps" :key="i" class="step-row">
            <span class="step-no">{{ s.stepNo ?? i + 1 }}</span>
            <span class="step-kind">{{ s.kind }}</span>
            <span class="step-io">
              {{ s.fromPosition || "—" }}
              <template v-if="s.toPosition"> → {{ s.toPosition }}</template>
              <em v-if="s.vehicleClass"> · {{ s.vehicleClass }}</em>
            </span>
          </div>
        </div>
      </div>
    </Drawer>

    <ConfirmModal
      :open="confirmOpen"
      title="删除策略图"
      :message="`确定要删除「${deleteTarget?.displayName || deleteTarget?.graphCode || ''}」吗？引用该策略的场景策略链需要手动清理。`"
      danger
      :busy="deleting"
      @confirm="handleDelete"
      @cancel="confirmOpen = false"
    />
  </div>
</template>

<style scoped>
.sg-page { padding: 1px 0 0; height: 100%; display: flex; flex-direction: column; overflow: auto; gap: 14px; }
.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; flex-wrap: wrap; }
.stat { display: flex; flex-direction: column; gap: 2px; min-width: 108px; padding: 8px 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); }
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); font-variant-numeric: tabular-nums; color: var(--text); line-height: 1.15; }
.stat .lbl { font-size: 12px; color: var(--text-2); white-space: nowrap; }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.search { position: relative; display: flex; align-items: center; }
.search svg { position: absolute; left: 10px; color: var(--text-muted); pointer-events: none; }
.search .input { padding-left: 32px; width: 260px; }
.refresh-btn { display: inline-flex; align-items: center; gap: 6px; height: 34px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--text-2); font-size: 13px; font-weight: 500; cursor: pointer; transition: all .15s; font-family: inherit; }
.refresh-btn:hover:not(:disabled) { color: var(--primary); border-color: var(--primary); background: var(--primary-soft); }
.refresh-btn:disabled { opacity: .5; cursor: not-allowed; }
.spin { animation: sg-spin .8s linear infinite; }
@keyframes sg-spin { to { transform: rotate(360deg); } }
.tbl-wrap { flex: 1; overflow: auto; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); }
.tbl-wrap:has(.center-msg), .tbl-wrap:has(.empty-state) { display: flex; flex-direction: column; }
.tbl-wrap > .empty-state { flex: 1; }
.data-tbl { width: 100%; min-width: 940px; border-collapse: separate; border-spacing: 0; font-size: 13px; }
.data-tbl thead { position: sticky; top: 0; z-index: 2; }
.data-tbl th { background: var(--surface-2); color: var(--text-muted); font-weight: 600; font-size: 11px; text-transform: uppercase; letter-spacing: .5px; text-align: center; padding: 12px 14px; border-bottom: 1px solid var(--border); white-space: nowrap; }
.data-tbl td { padding: 12px 14px; border-bottom: 1px solid var(--border); color: var(--text); text-align: center; vertical-align: middle; transition: background .15s; }
.data-tbl tbody tr:hover { background: var(--surface-2); }
.data-tbl tbody tr.off { opacity: .55; }
.data-tbl tbody tr.off:hover { opacity: .72; }
.col-name { width: 24%; min-width: 180px; text-align: left; }
.col-strategy { width: 16%; min-width: 130px; }
.col-dir { width: 9%; min-width: 80px; }
.col-num { width: 7%; min-width: 60px; }
.col-on { width: 9%; min-width: 80px; }
.col-time { width: 16%; min-width: 140px; }
.col-act { width: 12%; min-width: 110px; }
.name-cell { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.gname { font-weight: 500; }
.gdesc { color: var(--text-muted); font-size: 11.5px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.scode { font-family: var(--mono); font-size: 11.5px; line-height: 1.7; background: var(--primary-soft); padding: 1px 7px; border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent); border-radius: var(--radius-sm); color: var(--primary-600); font-weight: 500; }
.dir-badge { display: inline-flex; padding: 1px 7px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); color: var(--text-2); font-size: 11.5px; font-weight: 500; line-height: 1.7; }
.mono { font-family: var(--mono); font-size: 12px; font-variant-numeric: tabular-nums; color: var(--text-2); }
.time { font-size: 11.5px; }
.on-badge { display: inline-flex; padding: 1px 7px; border: 1px solid transparent; border-radius: var(--radius-sm); font-size: 11.5px; font-weight: 500; line-height: 1.7; cursor: pointer; font-family: inherit; }
.on-badge:disabled { opacity: .6; cursor: not-allowed; }
.on-badge.on { background: color-mix(in srgb, var(--success) 12%, transparent); border-color: color-mix(in srgb, var(--success) 30%, transparent); color: var(--success); }
.on-badge.off { background: color-mix(in srgb, var(--text-muted) 10%, transparent); border-color: color-mix(in srgb, var(--text-muted) 26%, transparent); color: var(--text-muted); }
.act-row { display: flex; gap: 6px; justify-content: center; }
.ico-btn { width: 30px; height: 30px; display: flex; align-items: center; justify-content: center; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--text-2); cursor: pointer; transition: all .15s; }
.ico-btn:hover { color: var(--primary); border-color: var(--primary); background: var(--primary-soft); }
.ico-btn.del:hover { color: #ef4444; border-color: #ef4444; background: #fef2f2; }
.center-msg { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; padding: 40px 20px; color: var(--text-muted); }
.spinner { width: 28px; height: 28px; border: 3px solid var(--border); border-top-color: var(--primary); border-radius: 50%; animation: sg-spin .6s linear infinite; }
.drawer-title-wrap { display: flex; align-items: center; gap: 8px; color: var(--primary); }
.check-body { display: flex; flex-direction: column; gap: 12px; }
.check-summary { display: flex; align-items: center; gap: 8px; padding: 10px 12px; border-radius: var(--radius-sm); font-size: 13px; font-weight: 500; }
.check-summary.ok { color: var(--success); background: color-mix(in srgb, var(--success) 10%, transparent); border: 1px solid color-mix(in srgb, var(--success) 28%, transparent); }
.check-summary.bad { color: #ef4444; background: color-mix(in srgb, #ef4444 8%, transparent); border: 1px solid color-mix(in srgb, #ef4444 25%, transparent); }
.diag-list { display: flex; flex-direction: column; gap: 6px; }
.diag { display: flex; align-items: flex-start; gap: 6px; padding: 8px 10px; border-radius: var(--radius-sm); font-size: 12.5px; background: var(--surface-2); border: 1px solid var(--border); }
.diag.error { color: #ef4444; border-color: color-mix(in srgb, #ef4444 25%, transparent); }
.diag.warning { color: #d97706; border-color: color-mix(in srgb, #d97706 25%, transparent); }
.diag-none { font-size: 12.5px; color: var(--text-muted); }
.steps { display: flex; flex-direction: column; gap: 6px; }
.section-label { font-size: 12px; font-weight: 600; color: var(--text-muted); text-transform: uppercase; letter-spacing: .5px; }
.step-row { display: flex; align-items: center; gap: 10px; padding: 7px 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); font-size: 12.5px; }
.step-no { flex: none; width: 20px; height: 20px; display: flex; align-items: center; justify-content: center; border-radius: 50%; background: var(--primary-soft); color: var(--primary); font-size: 11px; font-weight: 600; font-family: var(--mono); }
.step-kind { flex: none; font-weight: 600; }
.step-io { color: var(--text-2); min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.step-io em { font-style: normal; color: var(--text-muted); }
</style>
