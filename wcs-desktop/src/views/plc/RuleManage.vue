<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import { use } from "echarts/core";
import { CanvasRenderer } from "echarts/renderers";
import { LineChart, BarChart } from "echarts/charts";
import { GridComponent, TooltipComponent, DataZoomComponent, MarkLineComponent, MarkPointComponent } from "echarts/components";
import VChart from "vue-echarts";
import {
  Plus, RefreshCw, Pencil, Trash2, Save, Zap, GitCompareArrows,
  CornerDownRight, ListChecks, ToggleLeft, ToggleRight,
  Beaker, Activity,
} from "lucide-vue-next";
import type { PlcRule, PlcRuleCondition, PlcRuleWrite, PlcDevice, RuleEvalResult, PlcRuleFireHistory } from "@/types/plc";
import {
  RULE_TRIGGER_MODES, RULE_TRIGGER_TEXT, RULE_OPERATORS, RULE_OPERATOR_TEXT,
  PLC_DATA_TYPES, RULE_ERROR_POLICIES, ALARM_LEVEL_META, ALARM_TYPE_TEXT,
} from "@/types/plc";
import {
  getRules, saveRule, deleteRule, getConditions, saveCondition, deleteCondition,
  getWrites, saveWrite, deleteWrite, evaluateRule, simulateRule, getFireHistoryChart, getFireStats, getActionLogs, retryAction, getDevices,
} from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";

use([CanvasRenderer, LineChart, BarChart, GridComponent, TooltipComponent, DataZoomComponent, MarkLineComponent, MarkPointComponent]);

const RULE_ACTION_TYPES = ["ALARM_NATIVE", "WEBHOOK", "EVENT", "WRITE"];
const RULE_ACTION_TEXT: Record<string, string> = { ALARM_NATIVE: "原生告警", WEBHOOK: "Webhook", EVENT: "事件", WRITE: "写回 PLC" };

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

const rules = ref<PlcRule[]>([]);
const devices = ref<PlcDevice[]>([]);
const selected = ref<PlcRule | null>(null);
const loading = ref(false);
const lastUpdate = ref("--");
const keyword = ref("");
const fireStats = ref<Record<string, { fireCount: number; lastFireTime: string | null }>>({});

async function fetchData() {
  loading.value = true;
  try {
    const [rulesResult, devicesResult, statsResult] = await Promise.all([
      getRules(), getDevices(), getFireStats().catch(() => []),
    ]);
    rules.value = rulesResult;
    devices.value = devicesResult;
    // 将 stats 转为 map
    const sm: Record<string, { fireCount: number; lastFireTime: string | null }> = {};
    for (const s of statsResult) {
      sm[s.ruleCode] = { fireCount: s.fireCount, lastFireTime: s.lastFireTime };
    }
    fireStats.value = sm;
    lastUpdate.value = new Date().toLocaleTimeString();
    if (selected.value) {
      const keep = rules.value.find((r) => r.id === selected.value!.id);
      selected.value = keep ?? null;
      if (!keep) { conditions.value = []; writes.value = []; }
    }
  } catch (e: any) {
    toast("error", e?.message || "加载规则失败");
  } finally {
    loading.value = false;
  }
}

const filteredRules = computed(() => {
  const k = keyword.value.trim().toLowerCase();
  if (!k) return rules.value;
  return rules.value.filter(
    (r) => r.ruleCode.toLowerCase().includes(k) || (r.ruleName?.toLowerCase().includes(k) ?? false)
  );
});

const enabledCount = computed(() => rules.value.filter((r) => r.enabled).length);
const conditionTotal = computed(() => rules.value.reduce((s, r) => s + (r.conditionCount ?? 0), 0));

onMounted(() => fetchData());
onBeforeUnmount(() => {});

// ==================== 规则 CRUD ====================
const drawerOpen = ref(false);
const saving = ref(false);
const editing = ref<PlcRule | null>(null);
const form = ref<Record<string, any>>({});

function blankForm() {
  return {
    ruleCode: "",
    ruleName: "",
    enabled: true,
    triggerMode: "EDGE",
    debounceMs: 0,
    logicExpr: "",
    holdMs: 0,
    cooldownMs: 0,
    errorPolicy: "SKIP",
    actionType: ["WRITE"],
    actionConfig: "",
    alarmConfig: { alarmLevel: "MAJOR", alarmType: "OVER_LIMIT", message: "" },
    payloadTemplate: "",
    description: "",
  };
}
function openCreate() {
  editing.value = null;
  form.value = blankForm();
  drawerOpen.value = true;
}
function openEdit(r: PlcRule) {
  editing.value = r;
  const cfg = parseActionConfig(r.actionConfig);
  form.value = {
    ruleCode: r.ruleCode,
    ruleName: r.ruleName,
    enabled: r.enabled,
    triggerMode: r.triggerMode,
    debounceMs: r.debounceMs ?? 0,
    logicExpr: r.logicExpr ?? "",
    holdMs: r.holdMs ?? 0,
    cooldownMs: r.cooldownMs ?? 0,
    errorPolicy: r.errorPolicy ?? "SKIP",
    actionType: r.actionType ? r.actionType.split(",").filter(Boolean) : ["WRITE"],
    actionConfig: r.actionConfig ?? "",
    alarmConfig: {
      alarmLevel: (cfg.alarmLevel as string) || "MAJOR",
      alarmType: (cfg.alarmType as string) || "OVER_LIMIT",
      message: (cfg.message as string) || "",
    },
    payloadTemplate: r.payloadTemplate ?? "",
    description: r.description ?? "",
  };
  drawerOpen.value = true;
}

function parseActionConfig(raw?: string | null): Record<string, any> {
  if (!raw || !raw.trim()) return {};
  try { return JSON.parse(raw) as Record<string, any>; } catch { return {}; }
}

function mergeActionConfig(): string {
  let obj: Record<string, any> = {};
  const raw = form.value.actionConfig?.trim();
  if (raw) {
    obj = parseActionConfig(raw);
    if (!Object.keys(obj).length) obj = { url: raw };
  }
  if (form.value.actionType.includes("ALARM_NATIVE")) {
    const ac = form.value.alarmConfig ?? {};
    obj.alarmLevel = ac.alarmLevel || "MAJOR";
    obj.alarmType = ac.alarmType || "OVER_LIMIT";
    obj.message = ac.message ?? "";
  }
  return Object.keys(obj).length ? JSON.stringify(obj) : "";
}

async function saveForm() {
  if (!form.value.ruleCode?.trim()) return toast("error", "规则编码不能为空");
  if (!form.value.ruleName?.trim()) return toast("error", "规则名称不能为空");
  if (!form.value.actionType?.length) return toast("error", "请至少选择一种动作类型");
  saving.value = true;
  try {
    const body = { ...form.value, actionType: form.value.actionType.join(","), actionConfig: mergeActionConfig() };
    await saveRule(body);
    toast("success", editing.value ? "规则已更新" : "规则已创建");
    drawerOpen.value = false;
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

async function onDeleteRule(r: PlcRule) {
  const ok = await confirm({
    title: "删除规则", message: `删除规则 ${r.ruleCode} 将同时删除其条件和写回动作，确定？`,
    danger: true, confirmText: "确认删除",
  });
  if (!ok) return;
  try {
    await deleteRule(r.id!);
    toast("success", "规则已删除");
    if (selected.value?.id === r.id) { selected.value = null; conditions.value = []; writes.value = []; }
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  }
}

async function toggleEnabled(r: PlcRule) {
  try {
    await saveRule({ ...r, enabled: !r.enabled });
    await fetchData();
    toast("success", r.enabled ? "规则已停用" : "规则已启用");
  } catch (e: any) {
    toast("error", e?.message || "操作失败");
  }
}

// ==================== 条件 ====================
const conditions = ref<PlcRuleCondition[]>([]);
const condLoading = ref(false);

async function selectRule(r: PlcRule) {
  selected.value = r;
  chartData.value = [];
  await Promise.all([loadConditions(r.id!), loadWrites(r.id!)]);
  loadChartData(r.ruleCode);
}
async function loadConditions(ruleId: number) {
  condLoading.value = true;
  try {
    conditions.value = await getConditions(ruleId);
  } catch (e: any) {
    toast("error", e?.message || "加载条件失败");
  } finally {
    condLoading.value = false;
  }
}

const condDrawer = ref(false);
const condSaving = ref(false);
const condEditing = ref<PlcRuleCondition | null>(null);
const condForm = ref<Record<string, any>>({});

function openCondCreate() {
  if (!selected.value) return;
  condEditing.value = null;
  condForm.value = { ruleId: selected.value.id, deviceCode: devices.value[0]?.deviceCode ?? "", varName: "", varAddress: "", dataType: "BOOL", operator: "EQ", expectedValue: "true", alias: "", bitIndex: 0, seq: conditions.value.length + 1, description: "" };
  condDrawer.value = true;
}
function openCondEdit(c: PlcRuleCondition) {
  condEditing.value = c;
  condForm.value = { ...c };
  condDrawer.value = true;
}
async function saveCond() {
  if (!condForm.value.deviceCode) return toast("error", "请选择设备");
  if (!condForm.value.varName && !condForm.value.varAddress) return toast("error", "请填写变量名或地址");
  condSaving.value = true;
  try {
    await saveCondition(condForm.value);
    toast("success", "条件已保存");
    condDrawer.value = false;
    await loadConditions(selected.value!.id!);
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    condSaving.value = false;
  }
}
async function onDeleteCond(c: PlcRuleCondition) {
  const ok = await confirm({ title: "删除条件", message: "确定删除该条件？", danger: true, confirmText: "确认删除" });
  if (!ok) return;
  try {
    await deleteCondition(c.id!);
    toast("success", "条件已删除");
    await loadConditions(selected.value!.id!);
    await fetchData();
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  }
}

// ==================== 写回动作 ====================
const writes = ref<PlcRuleWrite[]>([]);
const writeLoading = ref(false);
async function loadWrites(ruleId: number) {
  writeLoading.value = true;
  try {
    writes.value = await getWrites(ruleId);
  } catch (e: any) {
    toast("error", e?.message || "加载写回动作失败");
  } finally {
    writeLoading.value = false;
  }
}

const writeDrawer = ref(false);
const writeSaving = ref(false);
const writeEditing = ref<PlcRuleWrite | null>(null);
const writeForm = ref<Record<string, any>>({});

function openWriteCreate() {
  if (!selected.value) return;
  writeEditing.value = null;
  writeForm.value = { ruleId: selected.value.id, deviceCode: devices.value[0]?.deviceCode ?? "", varName: "", varAddress: "", dataType: "BOOL", writeValue: "true", seq: writes.value.length + 1, description: "" };
  writeDrawer.value = true;
}
function openWriteEdit(w: PlcRuleWrite) {
  writeEditing.value = w;
  writeForm.value = { ...w };
  writeDrawer.value = true;
}
async function saveWriteFn() {
  if (!writeForm.value.deviceCode) return toast("error", "请选择设备");
  if (!writeForm.value.varName && !writeForm.value.varAddress) return toast("error", "请填写变量名或地址");
  writeSaving.value = true;
  try {
    await saveWrite(writeForm.value);
    toast("success", "写回动作已保存");
    writeDrawer.value = false;
    await loadWrites(selected.value!.id!);
  } catch (e: any) {
    toast("error", e?.message || "保存失败");
  } finally {
    writeSaving.value = false;
  }
}
async function onDeleteWrite(w: PlcRuleWrite) {
  const ok = await confirm({ title: "删除写回动作", message: "确定删除该写回动作？", danger: true, confirmText: "确认删除" });
  if (!ok) return;
  try {
    await deleteWrite(w.id!);
    toast("success", "写回动作已删除");
    await loadWrites(selected.value!.id!);
  } catch (e: any) {
    toast("error", e?.message || "删除失败");
  }
}

// ==================== 手动评估与模拟执行 ====================
const evalOpen = ref(false);
const evalLoading = ref(false);
const evalMode = ref<"live" | "simulate">("live");
const evalResult = ref<RuleEvalResult | null>(null);
const mockValues = ref<Record<string, string>>({});

async function runEvaluate() {
  if (!selected.value) return;
  evalMode.value = "live";
  evalLoading.value = true;
  try {
    evalResult.value = await evaluateRule(selected.value.ruleCode);
    evalOpen.value = true;
  } catch (e: any) {
    toast("error", e?.message || "评估失败");
  } finally {
    evalLoading.value = false;
  }
}

function openSimulate() {
  if (!selected.value || !conditions.value.length) return toast("info", "请先选择一条含条件的规则");
  evalMode.value = "simulate";
  // 初始化 mock 值，以条件别名/变量名为键
  const mocks: Record<string, string> = {};
  for (const c of conditions.value) {
    const key = c.alias || c.varName || `addr_${c.varAddress}`;
    if (key) mocks[key] = c.expectedValue ?? "";
  }
  mockValues.value = mocks;
  evalResult.value = null;
  evalOpen.value = true;
}

async function runSimulate() {
  if (!selected.value) return;
  evalLoading.value = true;
  try {
    // 将字符串 mock 值转为适当类型
    const parsed: Record<string, any> = {};
    for (const [k, v] of Object.entries(mockValues.value)) {
      if (v === "" || v === undefined) { parsed[k] = null; continue; }
      const num = Number(v);
      parsed[k] = isNaN(num) ? v : num;
    }
    evalResult.value = await simulateRule(selected.value.ruleCode, parsed);
  } catch (e: any) {
    toast("error", e?.message || "模拟执行失败");
  } finally {
    evalLoading.value = false;
  }
}

// ==================== 触发历史图表 ====================
const chartRange = ref("24");
const chartData = ref<PlcRuleFireHistory[]>([]);
const chartLoading = ref(false);

const HISTORY_RANGES = [
  { label: "1 小时", value: "1" },
  { label: "6 小时", value: "6" },
  { label: "24 小时", value: "24" },
  { label: "7 天", value: "168" },
];

const actionLogsMap = ref<Record<number, { actionType: string; success: boolean; durationMs: number; errorMessage: string | null }[]>>({});

async function loadChartData(ruleCode: string) {
  chartLoading.value = true;
  actionLogsMap.value = {};
  try {
    chartData.value = await getFireHistoryChart(ruleCode, Number(chartRange.value));
    // 并行加载触发过的历史记录的动作日志
    const triggeredIds = chartData.value.filter((p) => p.triggered).map((p) => p.id);
    if (triggeredIds.length) {
      const logEntries = await Promise.all(
        triggeredIds.map((id) => getActionLogs(id).catch(() => []))
      );
      const map: Record<number, any[]> = {};
      for (let i = 0; i < triggeredIds.length; i++) {
        if (logEntries[i]?.length) map[triggeredIds[i]] = logEntries[i];
      }
      actionLogsMap.value = map;
    }
  } catch (e: any) {
    chartData.value = [];
  } finally {
    chartLoading.value = false;
  }
}

/** 点击图表标记时触发：重试第一条失败的动作 */
async function onChartPointClick(historyId: number) {
  const logs = actionLogsMap.value[historyId];
  if (!logs?.length) {
    toast("info", "该触发点没有动作记录");
    return;
  }
  const firstFailed = logs.find((a: any) => !a.success) as any;
  if (!firstFailed) {
    toast("success", "所有动作均已成功");
    return;
  }
  const ok = await confirm({
    title: "重试动作",
    message: `确定要重试 ${firstFailed.actionType} 动作吗？`,
    danger: true,
    confirmText: "重试",
  });
  if (!ok) return;
  try {
    const result = await retryAction(firstFailed.id);
    if (result?.success) {
      // 更新本地缓存，避免重新加载
      firstFailed.success = true;
      firstFailed.errorMessage = null;
      firstFailed.durationMs = result.durationMs || 0;
      toast("success", "重试成功");
    } else {
      toast("error", "重试失败: " + (result?.message || "未知错误"));
    }
  } catch (e: any) {
    toast("error", "重试失败: " + (e?.message || "未知错误"));
  }
}

/** 点击图表事件：处理 markPoint（感叹号标记）点击 */
function onChartClick(params: any) {
  if (!params) return;
  // 点击的是 markPoint（感叹号标记）
  if (params.componentType === 'markPoint') {
    const historyId = params.data?.historyId;
    if (historyId) {
      onChartPointClick(historyId);
    }
    return;
  }
  // 点击的是普通数据点
  if (params.dataIndex !== undefined) {
    const p = chartData.value[params.dataIndex];
    if (p && p.triggered) {
      onChartPointClick(p.id);
    }
  }
}

function onChartRangeChange(val: string) {
  chartRange.value = val;
  if (selected.value) loadChartData(selected.value.ruleCode);
}

/** 图表 ECharts 配置 */
const chartOption = computed(() => {
  const points = chartData.value;
  if (!points.length) return null;

  // 时间轴
  const times = points.map((p) => p.createTime ?? "");
  // 状态值：0=不满足，1=满足
  const values = points.map((p) => (p.satisfied ? 1 : 0));

  // 触发标记
  const markData = points
    .filter((p) => p.triggered)
    .map((p) => {
      const logs = actionLogsMap.value[p.id];
      const hasFailed = logs?.some((a: any) => !a.success);
      return {
        name: "触发",
        value: p.createTime,
        xAxis: p.createTime,
        yAxis: p.satisfied ? 1.05 : 0.5,
        historyId: p.id,
        itemStyle: { color: hasFailed ? "#ef4444" : "#22c55e" },
        label: { show: true, formatter: hasFailed ? "✗" : "✓", fontSize: 14, fontWeight: "bold", color: "#fff" },
      };
    });

  return {
    tooltip: {
      trigger: "axis",
      enterable: true,
      hideDelay: 800,
      transitionDuration: 0,
      formatter: (params: any[]) => {
        if (!params?.length) return "";
        const idx = params[0].dataIndex;
        const p = points[idx];
        if (!p) return "";
        const state = p.satisfied ? "满足" : "不满足";
        const trigger = p.triggered ? " ✅ 已触发" : "";
        let detail = "";
        if (p.captured) {
          try {
            const cap = JSON.parse(p.captured);
            detail = Object.entries(cap)
              .map(([k, v]) => `${k}=${v}`)
              .join(", ");
          } catch {}
        }
        let actionHtml = "";
        if (p.triggered && actionLogsMap.value[p.id]?.length) {
          const logs = actionLogsMap.value[p.id];
          let items = [];
          for (let i = 0; i < logs.length; i++) {
            const a = logs[i];
            const icon = a.success ? "&#10003;" : "&#10007;";
            const color = a.success ? "#22c55e" : "#ef4444";
            let item = "<span style='color:" + color + "'>" + icon + " " + a.actionType + "</span> " + a.durationMs + "ms";
            if (a.errorMessage) item += " &middot; " + a.errorMessage;
            items.push(item);
          }
          actionHtml = "<br/><hr style='margin:4px 0;border:none;border-top:1px solid #e2e8f0'/><b>动作执行：</b><br/>" + items.join("<br/>");
        }
        return "<div style='font-size:12px'>" +
          "<b>" + p.createTime + "</b><br/>" +
          "状态：<span style='color:" + (p.satisfied ? "#22c55e" : "#94a3b8") + "'>" + state + "</span>" + trigger +
          (detail ? "<br/>捕获值：" + detail : "") +
          actionHtml +
          "</div>";
      },
    },
    grid: { left: 50, right: 20, top: 30, bottom: 30 },
    xAxis: {
      type: "category",
      data: times,
      axisLabel: {
        fontSize: 11,
        color: "#94a3b8",
        formatter: (v: string) => (v ? v.slice(11, 16) : ""),
      },
      axisLine: { lineStyle: { color: "#e2e8f0" } },
      splitLine: { show: false },
    },
    yAxis: {
      type: "value",
      min: -0.2,
      max: 1.3,
      splitNumber: 1,
      axisLabel: {
        fontSize: 11,
        color: "#94a3b8",
        formatter: (v: number) => (v === 0 ? "不满足" : v === 1 ? "满足" : ""),
      },
      axisLine: { show: false },
      splitLine: { lineStyle: { color: "#f1f5f9", type: "dashed" } },
    },
    series: [
      {
        type: "line",
        data: values,
        step: "end",
        smooth: false,
        showSymbol: points.length <= 40,
        symbolSize: 6,
        lineStyle: { width: 2, color: "#3b82f6" },
        areaStyle: {
          color: {
            type: "linear",
            x: 0, y: 0, x2: 0, y2: 1,
            colorStops: [
              { offset: 0, color: "rgba(59, 130, 246, 0.25)" },
              { offset: 1, color: "rgba(59, 130, 246, 0.02)" },
            ],
          },
        },
        itemStyle: {
          color: (params: any) => {
            const p = points[params.dataIndex];
            if (!p) return "#94a3b8";
            if (p.triggered) return "#f59e0b";
            return p.satisfied ? "#22c55e" : "#94a3b8";
          },
        },
        markPoint: markData.length
          ? {
              data: markData,
              symbol: "pin",
              symbolSize: 32,
            }
          : undefined,
      },
    ],
    dataZoom: points.length > 30
      ? [
          {
            type: "inside",
            start: Math.max(0, 100 - (30 / points.length) * 100),
            end: 100,
          },
        ]
      : undefined,
  };
});

function formatTime(t?: string | null): string {
  if (!t) return "--";
  return t.length > 19 ? t.slice(5, 19) : t;
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ rules.length }}</span><span class="lbl">规则总数</span></div>
        <div class="stat s-on"><span class="num">{{ enabledCount }}</span><span class="lbl">启用中</span></div>
        <div class="stat s-cond"><span class="num">{{ conditionTotal }}</span><span class="lbl">条件总数</span></div>
      </div>
      <div class="filters">
        <input v-model="keyword" class="input in-search" placeholder="搜索规则编码 / 名称" />
        <button class="btn" :disabled="loading" @click="fetchData">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
        <button class="btn btn-primary" @click="openCreate"><Plus :size="15" /> 新增规则</button>
      </div>
    </div>

    <div class="body">
      <!-- 左：规则列表 -->
      <div class="side card">
        <div class="panel-head"><GitCompareArrows :size="16" /><span>规则列表</span></div>
        <div class="rule-list">
          <div
            v-for="r in filteredRules"
            :key="r.id"
            class="rule"
            :class="{ active: selected?.id === r.id }"
            @click="selectRule(r)"
          >
            <div class="rule-main">
              <div class="rule-top">
                <span class="mono code">{{ r.ruleCode }}</span>
                <span class="trigger" :class="r.enabled ? '' : 'off'">{{ RULE_TRIGGER_TEXT[r.triggerMode] || r.triggerMode }}</span>
              </div>
              <div class="rule-name">{{ r.ruleName }}</div>
              <div class="rule-tags">
                <span class="badge badge-muted">{{ r.conditionCount ?? 0 }} 条件</span>
                <span v-for="a in (r.actionType || '').split(',').filter(Boolean)" :key="a" class="badge badge-info">{{ RULE_ACTION_TEXT[a] || a }}</span>
              </div>
              <div class="rule-stats" v-if="fireStats[r.ruleCode]">
                <span class="stat-item"><b>{{ fireStats[r.ruleCode].fireCount }}</b> 次触发</span>
                <span class="stat-item muted" v-if="fireStats[r.ruleCode].lastFireTime">{{ formatTime(fireStats[r.ruleCode].lastFireTime) }}</span>
              </div>
            </div>
            <div class="rule-side">
              <span class="badge" :class="r.enabled ? 'badge-success' : 'badge-muted'">{{ r.enabled ? "启用" : "停用" }}</span>
              <div class="rule-ops">
                <button class="op" @click.stop="toggleEnabled(r)">
                  <ToggleLeft v-if="r.enabled" :size="13" />
                  <ToggleRight v-else :size="13" />
                </button>
                <button class="op" @click.stop="openEdit(r)"><Pencil :size="13" /></button>
                <button class="op op-danger" @click.stop="onDeleteRule(r)"><Trash2 :size="13" /></button>
              </div>
            </div>
          </div>
          <div v-if="!filteredRules.length" class="empty-mini">暂无匹配规则</div>
        </div>
      </div>

      <!-- 右：规则详情 -->
      <div class="main card">
        <div class="panel-head">
          <Zap :size="16" />
          <span>{{ selected ? `${selected.ruleCode} · ${selected.ruleName}` : "规则详情" }}</span>
          <div class="head-actions" v-if="selected">
            <button class="btn btn-sm" @click="runEvaluate" :disabled="evalLoading">
              <ListChecks :size="14" /> 手动评估
            </button>
            <button class="btn btn-sm" @click="openSimulate" :disabled="!conditions.length">
              <Beaker :size="14" /> 模拟执行
            </button>
          </div>
        </div>

        <template v-if="selected">
          <div class="rule-meta">
            <div class="meta-item"><span class="meta-lbl">触发方式</span><span class="meta-val">{{ RULE_TRIGGER_TEXT[selected.triggerMode] }}</span></div>
            <div class="meta-item"><span class="meta-lbl">防抖 ms</span><span class="meta-val mono">{{ selected.debounceMs ?? "-" }}</span></div>
            <div class="meta-item"><span class="meta-lbl">逻辑表达式</span><span class="meta-val mono">{{ selected.logicExpr || "-" }}</span></div>
            <div class="meta-item"><span class="meta-lbl">保持 ms</span><span class="meta-val mono">{{ selected.holdMs ?? "-" }}</span></div>
            <div class="meta-item"><span class="meta-lbl">冷却 ms</span><span class="meta-val mono">{{ selected.cooldownMs ?? "-" }}</span></div>
            <div class="meta-item"><span class="meta-lbl">失败策略</span><span class="meta-val">{{ selected.errorPolicy === "FAIL" ? "FAIL（阻断）" : "SKIP（跳过）" }}</span></div>
            <div class="meta-item span2"><span class="meta-lbl">动作</span><span class="meta-val">{{ (selected.actionType || "").split(",").filter(Boolean).map((a) => RULE_ACTION_TEXT[a] || a).join("、") }}</span></div>
            <div class="meta-item span2" v-if="selected.payloadTemplate"><span class="meta-lbl">负载模板</span><span class="meta-val mono tpl">{{ selected.payloadTemplate }}</span></div>
            <div class="meta-item span2" v-if="selected.description"><span class="meta-lbl">说明</span><span class="meta-val">{{ selected.description }}</span></div>
          </div>

          <div class="sec">
            <div class="sec-head">
              <CornerDownRight :size="15" />
              <span>触发条件 <i v-if="conditions.length" class="mono">({{ conditions.length }})</i></span>
              <button class="btn btn-sm" @click="openCondCreate"><Plus :size="13" /> 添加条件</button>
            </div>
            <table class="tbl">
              <thead>
                <tr>
                  <th>#</th><th>设备</th><th>变量 / 地址</th><th>操作符</th><th>期望值</th><th>别名</th><th>说明</th><th></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="c in conditions" :key="c.id">
                  <td class="mono">{{ c.seq ?? "-" }}</td>
                  <td class="mono">{{ c.deviceCode }}</td>
                  <td class="mono">{{ c.varName || c.varAddress || "-" }}</td>
                  <td><span class="badge badge-muted">{{ RULE_OPERATOR_TEXT[c.operator] || c.operator }}</span></td>
                  <td class="mono">{{ c.expectedValue ?? "-" }}</td>
                  <td class="mono">{{ c.alias || "-" }}</td>
                  <td class="muted-txt">{{ c.description || "-" }}</td>
                  <td class="ops">
                    <button class="op" @click="openCondEdit(c)"><Pencil :size="13" /></button>
                    <button class="op op-danger" @click="onDeleteCond(c)"><Trash2 :size="13" /></button>
                  </td>
                </tr>
                <tr v-if="!conditions.length && !condLoading"><td colspan="8" class="empty-mini">暂无条件（空条件规则恒为真）</td></tr>
              </tbody>
            </table>
          </div>

          <div class="sec">
            <div class="sec-head">
              <CornerDownRight :size="15" />
              <span>写回动作 <i v-if="writes.length" class="mono">({{ writes.length }})</i></span>
              <button class="btn btn-sm" @click="openWriteCreate"><Plus :size="13" /> 添加写回</button>
            </div>
            <table class="tbl">
              <thead>
                <tr><th>#</th><th>设备</th><th>变量 / 地址</th><th>类型</th><th>写回值</th><th>说明</th><th></th></tr>
              </thead>
              <tbody>
                <tr v-for="w in writes" :key="w.id">
                  <td class="mono">{{ w.seq ?? "-" }}</td>
                  <td class="mono">{{ w.deviceCode }}</td>
                  <td class="mono">{{ w.varName || w.varAddress || "-" }}</td>
                  <td>{{ w.dataType ?? "-" }}</td>
                  <td class="mono"><span class="chip-val">{{ w.writeValue }}</span></td>
                  <td class="muted-txt">{{ w.description || "-" }}</td>
                  <td class="ops">
                    <button class="op" @click="openWriteEdit(w)"><Pencil :size="13" /></button>
                    <button class="op op-danger" @click="onDeleteWrite(w)"><Trash2 :size="13" /></button>
                  </td>
                </tr>
                <tr v-if="!writes.length && !writeLoading"><td colspan="7" class="empty-mini">暂无写回动作</td></tr>
              </tbody>
            </table>
          </div>

          <!-- 触发历史图表 -->
          <div class="sec">
            <div class="sec-head">
              <Activity :size="15" />
              <span>触发历史</span>
              <span v-if="chartData.length" class="mono muted">({{ chartData.length }} 次状态变化)</span>
              <div class="head-right">
                <div class="range-tabs">
                  <button
                    v-for="r in HISTORY_RANGES"
                    :key="r.value"
                    class="range-tab"
                    :class="{ active: chartRange === r.value }"
                    @click="onChartRangeChange(r.value)"
                  >{{ r.label }}</button>
                </div>
                <button class="btn btn-sm" @click="loadChartData(selected?.ruleCode ?? '')" :disabled="chartLoading">
                  <RefreshCw :size="12" :class="{ spin: chartLoading }" />
                </button>
              </div>
            </div>
            <div class="hist-chart-wrap">
              <div v-if="chartLoading" class="empty-mini" style="padding:24px 0;">加载中...</div>
              <v-chart v-else-if="chartOption" class="hist-chart" :option="chartOption" autoresize @click="onChartClick" />
              <div v-else class="empty-mini" style="padding:24px 0;">
                <Activity :size="24" />
                <p>该时间范围内没有状态变化记录</p>
              </div>
            </div>
          </div>
        </template>
        <div v-else class="empty-mini pad">
          <GitCompareArrows :size="34" />
          <p>选择左侧规则查看条件与写回动作</p>
        </div>
      </div>
    </div>

    <!-- 规则抽屉 -->
    <Drawer v-model:open="drawerOpen" :title="editing ? '编辑规则' : '新增规则'" :width="620">
      <div class="form-grid">
        <label class="field">
          <span class="field-lbl">规则编码 *</span>
          <input v-model="form.ruleCode" class="input mono" placeholder="如 CONV-STUCK" :disabled="!!editing" />
        </label>
        <label class="field">
          <span class="field-lbl">规则名称 *</span>
          <input v-model="form.ruleName" class="input" placeholder="如 输送线卡阻检测" />
        </label>
        <label class="field">
          <span class="field-lbl">触发方式</span>
          <select v-model="form.triggerMode" class="input">
            <option v-for="m in RULE_TRIGGER_MODES" :key="m" :value="m">{{ RULE_TRIGGER_TEXT[m] }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">失败策略</span>
          <select v-model="form.errorPolicy" class="input">
            <option v-for="p in RULE_ERROR_POLICIES" :key="p" :value="p">{{ p === "FAIL" ? "FAIL（阻断）" : "SKIP（跳过）" }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">防抖 (ms)</span>
          <input v-model.number="form.debounceMs" type="number" class="input" min="0" />
        </label>
        <label class="field">
          <span class="field-lbl">保持 (ms)</span>
          <input v-model.number="form.holdMs" type="number" class="input" min="0" />
        </label>
        <label class="field">
          <span class="field-lbl">冷却 (ms)</span>
          <input v-model.number="form.cooldownMs" type="number" class="input" min="0" />
        </label>
        <label class="field">
          <span class="field-lbl">逻辑表达式</span>
          <input v-model="form.logicExpr" class="input mono" placeholder="如 (C1 AND C2) OR C3" />
        </label>
        <fieldset class="field full">
          <span class="field-lbl">动作类型 *</span>
          <div class="chk-row">
            <label v-for="a in RULE_ACTION_TYPES" :key="a" class="chk">
              <input v-model="form.actionType" type="checkbox" :value="a" />
              <span>{{ RULE_ACTION_TEXT[a] }}</span>
            </label>
          </div>
        </fieldset>
        <label class="field full" v-if="form.actionType.includes('WEBHOOK')">
          <span class="field-lbl">Webhook 配置</span>
          <input v-model="form.actionConfig" class="input mono" placeholder="动作参数 JSON，如 {&quot;url&quot;:&quot;http://host/api&quot;}" />
        </label>
        <template v-if="form.actionType.includes('ALARM_NATIVE')">
          <div class="field full alarm-config">
            <span class="field-lbl">原生告警配置</span>
            <div class="alarm-grid">
              <label class="field">
                <span class="field-lbl">告警级别</span>
                <select v-model="form.alarmConfig.alarmLevel" class="input">
                  <option v-for="(m, k) in ALARM_LEVEL_META" :key="k" :value="k">{{ m.label }}</option>
                </select>
              </label>
              <label class="field">
                <span class="field-lbl">告警类型</span>
                <select v-model="form.alarmConfig.alarmType" class="input">
                  <option v-for="(t, k) in ALARM_TYPE_TEXT" :key="k" :value="k">{{ t }}</option>
                </select>
              </label>
            </div>
            <label class="field">
              <span class="field-lbl">告警消息模板</span>
              <textarea v-model="form.alarmConfig.message" class="input txt" rows="2" placeholder="如：设备 {deviceCode} 超重，当前重量 ${weight} kg" />
            </label>
          </div>
        </template>
        <label class="field full">
          <span class="field-lbl">负载模板</span>
          <textarea v-model="form.payloadTemplate" class="input txt" rows="3" placeholder="如 {&quot;device&quot;:&quot;{{deviceCode}}&quot;,&quot;value&quot;:&quot;{{value}}&quot;}" />
        </label>
        <label class="field full">
          <span class="field-lbl">说明</span>
          <input v-model="form.description" class="input" />
        </label>
        <label class="switch-row full">
          <input v-model="form.enabled" type="checkbox" />
          <span>启用该规则</span>
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="drawerOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveForm">
          <Save :size="15" /> {{ saving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 条件抽屉 -->
    <Drawer v-model:open="condDrawer" :title="condEditing ? '编辑条件' : '添加条件'" :width="560">
      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">设备 *</span>
          <select v-model="condForm.deviceCode" class="input">
            <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">变量名</span>
          <input v-model="condForm.varName" class="input mono" placeholder="优先使用变量名" />
        </label>
        <label class="field">
          <span class="field-lbl">PLC 地址</span>
          <input v-model="condForm.varAddress" class="input mono" placeholder="如 DB1.DBD0" />
        </label>
        <label class="field">
          <span class="field-lbl">数据类型</span>
          <select v-model="condForm.dataType" class="input">
            <option v-for="t in PLC_DATA_TYPES" :key="t" :value="t">{{ t }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">操作符</span>
          <select v-model="condForm.operator" class="input">
            <option v-for="o in RULE_OPERATORS" :key="o" :value="o">{{ RULE_OPERATOR_TEXT[o] }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">期望值</span>
          <input v-model="condForm.expectedValue" class="input mono" placeholder="如 true / 50" />
        </label>
        <label class="field">
          <span class="field-lbl">别名</span>
          <input v-model="condForm.alias" class="input mono" placeholder="逻辑表达式中的变量名" />
        </label>
        <label class="field">
          <span class="field-lbl">位索引</span>
          <input v-model.number="condForm.bitIndex" type="number" class="input" min="0" />
        </label>
        <label class="field">
          <span class="field-lbl">序号</span>
          <input v-model.number="condForm.seq" type="number" class="input" min="1" />
        </label>
        <label class="field full">
          <span class="field-lbl">说明</span>
          <input v-model="condForm.description" class="input" />
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="condDrawer = false">取消</button>
        <button class="btn btn-primary" :disabled="condSaving" @click="saveCond">
          <Save :size="15" /> {{ condSaving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 写回动作抽屉 -->
    <Drawer v-model:open="writeDrawer" :title="writeEditing ? '编辑写回动作' : '添加写回动作'" :width="560">
      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">设备 *</span>
          <select v-model="writeForm.deviceCode" class="input">
            <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}（{{ d.deviceName }}）</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">变量名</span>
          <input v-model="writeForm.varName" class="input mono" placeholder="优先使用变量名" />
        </label>
        <label class="field">
          <span class="field-lbl">PLC 地址</span>
          <input v-model="writeForm.varAddress" class="input mono" placeholder="如 DB1.DBX0.0" />
        </label>
        <label class="field">
          <span class="field-lbl">数据类型</span>
          <select v-model="writeForm.dataType" class="input">
            <option v-for="t in PLC_DATA_TYPES" :key="t" :value="t">{{ t }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-lbl">写回值 *</span>
          <input v-model="writeForm.writeValue" class="input mono" placeholder="如 true / 50 / 3.14" />
        </label>
        <label class="field">
          <span class="field-lbl">序号</span>
          <input v-model.number="writeForm.seq" type="number" class="input" min="1" />
        </label>
        <label class="field full">
          <span class="field-lbl">说明</span>
          <input v-model="writeForm.description" class="input" />
        </label>
      </div>
      <template #footer>
        <button class="btn" @click="writeDrawer = false">取消</button>
        <button class="btn btn-primary" :disabled="writeSaving" @click="saveWriteFn">
          <Save :size="15" /> {{ writeSaving ? "保存中…" : "保存" }}
        </button>
      </template>
    </Drawer>

    <!-- 评估/模拟结果抽屉 -->
    <Drawer v-model:open="evalOpen" :title="evalMode === 'live' ? '实时评估结果' : '模拟执行结果'" :width="620">
      <!-- 模式切换标签 -->
      <div class="eval-tabs">
        <button class="eval-tab" :class="{ active: evalMode === 'live' }" @click="evalMode = 'live'; evalResult = null; runEvaluate()">
          <ListChecks :size="14" /> 实时评估
        </button>
        <button class="eval-tab" :class="{ active: evalMode === 'simulate' }" @click="evalMode = 'simulate'">
          <Beaker :size="14" /> 模拟执行
        </button>
      </div>

      <!-- 模拟执行：mock 值输入 -->
      <div v-if="evalMode === 'simulate'" class="mock-section">
        <div class="mock-grid">
          <div v-for="(_val, key) in mockValues" :key="key" class="mock-field">
            <span class="mock-label mono">{{ key }}</span>
            <input v-model="mockValues[key]" class="input mono" placeholder="输入模拟值" />
          </div>
        </div>
        <button class="btn btn-primary" :disabled="evalLoading" @click="runSimulate" style="margin-top:10px;width:100%;">
          <Beaker :size="15" /> {{ evalLoading ? "模拟中…" : "运行模拟" }}
        </button>
      </div>

      <template v-if="evalResult">
        <div class="eval-head">
          <span class="badge" :class="evalResult.satisfied ? 'badge-success' : 'badge-muted'">
            {{ evalResult.satisfied ? "条件满足" : "条件不满足" }}
          </span>
          <span class="mono code">{{ evalResult.ruleCode }}</span>
        </div>
        <div class="eval-captured" v-if="evalResult.captured">
          <div class="meta-lbl">捕获值</div>
          <pre class="pre mono">{{ JSON.stringify(evalResult.captured, null, 2) }}</pre>
        </div>
        <div class="sec-head"><CornerDownRight :size="15" /><span>条件明细</span></div>
        <table class="tbl">
          <thead>
            <tr><th>变量/地址</th><th>操作符</th><th>期望</th><th>实测</th><th>结果</th><th>错误</th></tr>
          </thead>
          <tbody>
            <tr v-for="(d, i) in evalResult.detail" :key="i">
              <td class="mono">{{ d.alias || d.varName || d.varAddress || "-" }}</td>
              <td><span class="badge badge-muted">{{ RULE_OPERATOR_TEXT[d.operator || ""] || d.operator || "-" }}</span></td>
              <td class="mono">{{ d.expectedValue ?? "-" }}</td>
              <td class="mono">{{ d.value ?? "-" }}</td>
              <td>
                <span v-if="d.error" class="badge badge-danger">{{ d.error }}</span>
                <span v-else class="badge" :class="d.ok ? 'badge-success' : 'badge-danger'">{{ d.ok ? "满足" : "不满足" }}</span>
              </td>
              <td class="muted-txt">{{ d.error ?? "-" }}</td>
            </tr>
          </tbody>
        </table>
      </template>
      <template #footer>
        <button class="btn btn-primary" @click="evalOpen = false">关闭</button>
      </template>
    </Drawer>

    <ConfirmModal
      :open="confirmOpen"
      :title="confirmTitle"
      :message="confirmMessage"
      :danger="confirmDanger"
      :confirm-text="confirmOkText"
      :cancel-text="confirmCancelText"
      :busy="confirmBusy"
      @update:open="confirmOpen = $event"
      @confirm="onOk"
      @cancel="onCancel"
    />
    <ToastHost />
  </div>
</template>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; height: 100%; }

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 19px; font-weight: 600; font-family: var(--mono); color: var(--text); font-variant-numeric: tabular-nums; }
.stat.s-on .num { color: var(--success); }
.stat.s-cond .num { color: var(--info); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.in-search { width: 220px; }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.body {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 14px;
  align-items: stretch;
  flex: 1;
  min-height: 0;
}
@media (max-width: 1100px) {
  /* 单列后改自然文档流：避免两行分摊固定高度挤压规则详情区 */
  .page { height: auto; min-height: 100%; }
  .body { grid-template-columns: 1fr; flex: none; }
  .side { overflow: visible; }
  .main { overflow-y: visible; }
}

.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.head-actions { margin-left: auto; display: flex; gap: 8px; }

.side { display: flex; flex-direction: column; overflow: hidden; align-self: start; }
.rule-list { max-height: 700px; overflow-y: auto; display: flex; flex-direction: column; }
.rule {
  display: flex; align-items: center; gap: 10px;
  padding: 10px 12px; border-bottom: 1px solid var(--border);
  cursor: pointer; transition: background 0.12s;
}
.rule:hover { background: var(--surface-2); }
.rule.active { background: var(--primary-soft); }
.rule-main { flex: 1; min-width: 0; }
.rule-top { display: flex; align-items: center; gap: 8px; }
.code { font-size: 13px; font-weight: 600; color: var(--text); }
.trigger {
  font-size: 10.5px; padding: 1px 7px; border-radius: var(--radius-sm);
  background: var(--surface-3); color: var(--text-muted);
}
.trigger.off { background: var(--surface-3); color: var(--text-muted); text-decoration: line-through; }
.rule-name { font-size: 12px; color: var(--text-muted); margin: 2px 0 4px; }
.rule-tags { display: flex; gap: 4px; flex-wrap: wrap; }
.rule-stats { display: flex; gap: 8px; margin-top: 3px; font-size: 11px; }
.rule-stats .stat-item { color: var(--text-muted); }
.rule-stats .stat-item b { color: var(--text); font-weight: 600; }
.rule-stats .stat-item.muted { color: var(--text-muted); }
.rule-side { display: flex; flex-direction: column; align-items: flex-end; gap: 5px; }
.rule-ops { display: flex; gap: 3px; opacity: 0; transition: opacity 0.15s; }
.rule:hover .rule-ops { opacity: 1; }
.op {
  width: 24px; height: 24px; display: grid; place-items: center;
  border: 1px solid var(--border); border-radius: 6px;
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
}
.op:hover { border-color: var(--primary); color: var(--primary); }
.op-danger:hover { border-color: var(--danger); color: var(--danger); }

.main { display: flex; flex-direction: column; overflow-y: auto; }

.rule-meta {
  display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
}
@media (max-width: 1200px) { .rule-meta { grid-template-columns: repeat(2, 1fr); } }
.meta-item { display: flex; flex-direction: column; gap: 3px; }
.meta-item.span2 { grid-column: span 2; }
.meta-lbl { font-size: 11px; color: var(--text-muted); }
.meta-val { font-size: 13px; color: var(--text); }
.tpl { font-size: 11px; background: var(--surface-2); padding: 4px 8px; border-radius: 6px; overflow-x: auto; }

.sec { padding: 12px 14px; border-bottom: 1px solid var(--border); }
.sec-head {
  display: flex; align-items: center; gap: 7px;
  font-weight: 600; font-size: 13.5px; color: var(--text); margin-bottom: 8px;
}
.sec-head i { font-style: normal; color: var(--text-muted); }
.sec-head .btn-sm { margin-left: auto; }
.btn-sm { padding: 4px 10px; font-size: 12.5px; }

.tbl { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.tbl th {
  text-align: left; padding: 7px 10px; background: var(--surface-2);
  border-bottom: 1px solid var(--border); color: var(--text-2);
  font-size: 12px; font-weight: 600; white-space: nowrap;
}
.tbl td { padding: 7px 10px; border-bottom: 1px solid var(--border); }
.tbl.mini { font-size: 11.5px; }
.tbl.mini th { font-size: 11px; padding: 5px 8px; }
.tbl.mini td { padding: 5px 8px; }
.ops { white-space: nowrap; }
.muted-txt { color: var(--text-muted); }
.muted { color: var(--text-muted); }
.chip-val {
  display: inline-flex; align-items: center;
  font-size: 11.5px; font-weight: 500; line-height: 1.7;
  padding: 1px 7px; border-radius: var(--radius-sm);
  border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
  background: var(--primary-soft); color: var(--primary-600);
  white-space: nowrap;
}
.empty-mini {
  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px;
  color: var(--text-muted); font-size: 13px; padding: 20px 0; text-align: center;
}
.empty-mini p { margin: 0; }
/* 面板空状态：占满面板高度并居中 */
.empty-mini.pad { flex: 1; min-height: 320px; padding: 24px 16px; }
/* 子表空提示：单元格内垂直居中 */
td.empty-mini { vertical-align: middle; min-height: 160px; }

.eval-head { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.eval-captured { margin-bottom: 12px; }
.pre {
  background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius-sm);
  padding: 10px; font-size: 12px; overflow-x: auto; margin: 6px 0 0;
}

/* 评估/模拟标签 */
.eval-tabs {
  display: flex; gap: 6px; margin-bottom: 14px;
  border-bottom: 1px solid var(--border); padding-bottom: 10px;
}
.eval-tab {
  display: flex; align-items: center; gap: 6px;
  padding: 6px 14px; border-radius: var(--radius-sm);
  font-size: 13px; font-weight: 500; cursor: pointer;
  border: 1px solid var(--border); background: var(--surface); color: var(--text-2);
  transition: all 0.15s;
}
.eval-tab:hover { border-color: var(--primary); color: var(--primary); }
.eval-tab.active { background: var(--primary); border-color: var(--primary); color: #fff; }

/* 模拟值输入 */
.mock-section { margin-bottom: 16px; }
.mock-grid {
  display: grid; grid-template-columns: 1fr 1fr; gap: 10px;
}
.mock-field {
  display: flex; flex-direction: column; gap: 4px;
}
.mock-label { font-size: 12px; font-weight: 600; color: var(--text-2); }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
.alarm-config {
  padding: 11px 13px; border: 1px dashed var(--border-strong);
  border-radius: var(--radius); background: var(--surface-2);
  display: flex; flex-direction: column; gap: 12px;
}
.alarm-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.chk-row { display: flex; gap: 16px; flex-wrap: wrap; }
.chk { display: flex; align-items: center; gap: 6px; font-size: 13px; color: var(--text); cursor: pointer; }
.chk input { accent-color: var(--primary); }
.switch-row { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--text-2); }
.switch-row.full { grid-column: 1 / -1; }
.switch-row input { accent-color: var(--primary); }
.txt { resize: vertical; font-family: var(--mono); font-size: 12px; }

/* 触发历史图表 */
.hist-chart-wrap { margin-bottom: 4px; }
.hist-chart { width: 100%; height: 200px; }
/* ECharts tooltip 跟随主题 */
:deep(.echarts-tooltip) {
  background: var(--surface-2) !important;
  border: 1px solid var(--border) !important;
  color: var(--text) !important;
  border-radius: var(--radius-sm) !important;
}
:deep(.echarts-tooltip .echarts-tooltip-content) {
  background: var(--surface-2) !important;
  color: var(--text) !important;
}
.head-right { margin-left: auto; display: flex; align-items: center; gap: 8px; }
.range-tabs { display: flex; gap: 3px; }
.range-tab {
  padding: 2px 8px; font-size: 11px; border-radius: 4px;
  border: 1px solid var(--border); background: var(--surface);
  color: var(--text-2); cursor: pointer; transition: all 0.12s;
}
.range-tab:hover { border-color: var(--primary); color: var(--primary); }
.range-tab.active { background: var(--primary); border-color: var(--primary); color: #fff; }
</style>