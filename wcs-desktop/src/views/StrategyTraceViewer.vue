<template>
  <div class="strategy-trace-viewer">
    <!-- 顶部：统计 + 筛选（与任务监控页同一套视觉） -->
    <div class="head card">
      <div class="stats">
        <div class="stat plain">
          <span class="num">{{ records.length }}</span>
          <span class="lbl">当前加载记录</span>
        </div>
        <div class="stat plain s-ok">
          <span class="num">{{ stats.successCount || 0 }}</span>
          <span class="lbl">成功</span>
        </div>
        <div class="stat plain s-fail">
          <span class="num">{{ stats.failureCount || 0 }}</span>
          <span class="lbl">失败</span>
        </div>
        <div class="stat plain">
          <span class="num">{{ successRate }}</span>
          <span class="lbl">成功率</span>
        </div>
        <div class="stat plain">
          <span class="num">{{ avgTimeMs }}<small>ms</small></span>
          <span class="lbl">平均耗时</span>
        </div>
      </div>

      <div class="filters">
        <div class="filter-chips">
          <button
            class="filter-chip"
            :class="{ active: filterDirection === '' }"
            @click="filterDirection = ''"
          >
            全部类型
          </button>
          <button
            v-for="([dir, count]) in directionDistribution"
            :key="dir"
            class="filter-chip"
            :class="{ active: filterDirection === dir }"
            @click="toggleDirection(dir)"
          >
            {{ dirLabel(dir) }}
            <span class="chip-count">{{ count }}</span>
          </button>
        </div>

        <div class="search">
          <Search :size="15" />
          <input
            v-model="filterTaskNo"
            class="input"
            placeholder="搜索任务编号"
            @keyup.enter="fetchTraces"
          />
          <button v-if="filterTaskNo" class="clear-search" @click="filterTaskNo = ''">
            <X :size="14" />
          </button>
        </div>

        <RefreshControl
          v-model:interval="pollInterval"
          :intervals="[0, 3, 5, 10]"
          :loading="loading"
          :last-update="lastUpdate"
          @refresh="refresh"
        />

        <button class="btn btn-ghost" @click="clearTraces">
          <Trash2 :size="14" /> 清空记录
        </button>
      </div>
    </div>

    <!-- Records List -->
    <div class="records-section">
      <div class="section-header">
        <span class="section-title">编排记录</span>
        <span class="section-count">{{ filteredRecords.length }} 条</span>
      </div>

      <div v-if="loading && records.length === 0" class="skeleton-list">
        <div v-for="n in 4" :key="n" class="skeleton-row">
          <div class="skeleton-left">
            <div class="skeleton-icon"></div>
            <div class="skeleton-texts">
              <div class="skeleton-line short"></div>
              <div class="skeleton-line"></div>
            </div>
          </div>
          <div class="skeleton-right">
            <div class="skeleton-bar"></div>
            <div class="skeleton-time"></div>
          </div>
        </div>
      </div>

      <EmptyState v-else-if="filteredRecords.length === 0" class="trace-empty" title="暂无策略执行记录" />

      <div v-else class="records-list">
        <div
          v-for="rec in filteredRecords"
          :key="rec.traceId"
          class="record-card"
          :class="{
            success: rec.success,
            failed: !rec.success,
            retrying: !rec.success && rec.retryCount > 0,
            expanded: expandedRecord === rec.traceId
          }"
        >
          <div class="record-gutter" :class="rec.success ? 'success' : 'failed'"></div>

          <div class="record-main" @click="toggleExpand(rec.traceId)">
            <div class="record-left">
              <div class="record-status-icon" :class="rec.success ? 'success' : 'failed'">
                <CheckCircle v-if="rec.success" :size="18" />
                <Loader v-else-if="rec.retryCount > 0" :size="18" class="spin-slow" />
                <XCircle v-else :size="18" />
              </div>

              <div class="record-info">
                <div class="record-title-row">
                  <span class="record-task-no">{{ rec.taskNo }}</span>
                  <span class="record-type" :class="'type-' + (rec.taskDirection || 'unknown').toLowerCase()">
                    {{ rec.taskTypeLabel || dirLabel(rec.taskDirection) }}
                  </span>
                  <span v-if="!rec.success && rec.retryCount > 0" class="retry-badge">
                    已重试 {{ rec.retryCount }} 次
                  </span>
                  <span class="record-status" :class="rec.success ? 'success' : 'failed'">
                    {{ rec.success ? '成功' : (rec.retryCount > 0 ? '重试中' : '失败') }}
                  </span>
                </div>
                <div class="record-path">
                  <div class="path-station">
                    <span class="station-dot origin"></span>
                    <MapPin :size="11" />
                    <span class="station-code">{{ rec.sourceCode || '-' }}</span>
                  </div>
                  <div class="path-track">
                    <ArrowRight :size="12" />
                  </div>
                  <div class="path-station">
                    <span class="station-dot destination"></span>
                    <MapPin :size="11" />
                    <span class="station-code">{{ rec.targetCode || '-' }}</span>
                  </div>
                  <div v-if="rec.finalStrategy" class="path-strategy">
                    <Target :size="10" />
                    <span>{{ rec.finalStrategy }}</span>
                  </div>
                </div>

                <!-- Inline mini phase bars -->
                <div class="record-phase-mini" v-if="rec.phaseTimingMs">
                  <div
                    v-for="p in phaseOrder"
                    :key="p"
                    class="phase-mini-segment"
                    :class="p"
                    :style="{ width: phasePercent(rec, p) + '%' }"
                    :title="`${phaseLabel(p)}: ${phaseMs(rec, p)}ms`"
                  ></div>
                </div>
              </div>
            </div>

            <div class="record-right">
              <div class="record-time">{{ totalMs(rec) }}ms</div>
              <div class="record-ts">
                <Clock :size="10" />
                {{ rec.lastAttemptAtStr || rec.createdAtStr }}
              </div>
              <div class="record-actions">
                <ChevronDown :size="18" :class="{ rotated: expandedRecord === rec.traceId }" />
              </div>
            </div>
          </div>

          <!-- Expanded Detail -->
          <div class="record-detail" v-if="expandedRecord === rec.traceId && selectedDetail?.traceId === rec.traceId">
            <!-- Retry Info -->
            <div class="detail-card retry-section" v-if="!selectedDetail.success && selectedDetail.retryCount > 0">
              <div class="detail-card-header">
                <AlertTriangle :size="16" />
                <h4>重试统计</h4>
              </div>
              <div class="retry-grid">
                <div class="retry-item">
                  <span class="retry-label">首次尝试</span>
                  <span class="retry-value">{{ selectedDetail.createdAtStr }}</span>
                </div>
                <div class="retry-item">
                  <span class="retry-label">最后尝试</span>
                  <span class="retry-value">{{ selectedDetail.lastAttemptAtStr }}</span>
                </div>
                <div class="retry-item">
                  <span class="retry-label">重试次数</span>
                  <span class="retry-value fail-text">{{ selectedDetail.retryCount }}</span>
                </div>
              </div>
            </div>

            <!-- Phase Timing -->
            <div class="detail-card" v-if="selectedDetail.phaseTimingMs">
              <div class="detail-card-header">
                <Gauge :size="16" />
                <h4>阶段耗时分布</h4>
                <span class="detail-subtitle">{{ totalMs(selectedDetail) }}ms 总计</span>
              </div>
              <div class="phase-bars">
                <div v-for="p in phaseOrder" :key="p" class="phase-row">
                  <span class="phase-label">{{ phaseLabel(p) }}</span>
                  <div class="phase-track">
                    <div class="phase-fill" :class="p" :style="{ width: phasePercent(selectedDetail, p) + '%' }"></div>
                  </div>
                  <span class="phase-value">{{ phaseMs(selectedDetail, p) }}ms</span>
                </div>
              </div>
            </div>

            <!-- Failure Reasons -->
            <div class="detail-card failure-section" v-if="selectedDetail.failureReasons?.length">
              <div class="detail-card-header">
                <XCircle :size="16" />
                <h4>失败原因</h4>
              </div>
              <ul class="failure-list">
                <li v-for="(reason, idx) in selectedDetail.failureReasons" :key="idx">
                  <span class="failure-index">{{ idx + 1 }}</span>
                  <span class="failure-text">{{ reason }}</span>
                </li>
              </ul>
            </div>

            <!-- Strategy Timeline -->
            <div class="detail-card" v-if="selectedDetail.strategyTraces?.length">
              <div class="detail-card-header">
                <Layers :size="16" />
                <h4>策略链执行</h4>
                <span class="detail-subtitle">{{ selectedDetail.strategyTraces.length }} 个策略</span>
              </div>
              <div class="strategy-timeline">
                <div
                  v-for="(st, idx) in selectedDetail.strategyTraces"
                  :key="idx"
                  class="strategy-node"
                  :class="{ success: st.success, failed: !st.success, last: idx === selectedDetail.strategyTraces.length - 1 }"
                >
                  <div class="node-connector">
                    <div class="node-dot" :class="st.success ? 'success' : 'failed'"></div>
                    <div v-if="idx !== selectedDetail.strategyTraces.length - 1" class="node-line"></div>
                  </div>
                  <div class="node-content">
                    <div class="node-header">
                      <span class="node-name">{{ st.strategyName }}</span>
                      <span class="node-time">{{ formatNano(st.buildTimeNanos) }}</span>
                    </div>
                    <div class="node-scope">{{ st.searchScope || '无搜索范围描述' }}</div>
                    <div v-if="st.failureReason" class="node-fail-reason">
                      {{ st.failureReason }}
                    </div>

                    <!-- Candidates -->
                    <div class="node-candidates" v-if="st.candidates?.length">
                      <div class="candidates-title">
                        <Target :size="12" />
                        候选位追踪 ({{ st.candidates.length }})
                      </div>
                      <div class="candidates-list">
                        <div
                          v-for="(c, cidx) in st.candidates.slice(0, 6)"
                          :key="cidx"
                          class="candidate-tag"
                          :class="c.selected ? 'selected' : 'rejected'"
                        >
                          <MapPin :size="10" />
                          <span class="candidate-code">{{ c.positionCode }}</span>
                          <span class="candidate-zone">{{ c.zoneType }}</span>
                          <span v-if="c.selected" class="candidate-result">命中</span>
                          <span v-else class="candidate-result">{{ c.rejectReason || '未命中' }}</span>
                        </div>
                      </div>
                      <div v-if="st.candidates.length > 6" class="candidates-more">
                        还有 {{ st.candidates.length - 6 }} 条...
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from "vue";
import {
  Search, Trash2, ChevronDown,
  CheckCircle, XCircle, Clock, Loader,
  MapPin, ArrowRight, Layers, AlertTriangle, Gauge,
  Target, X
} from "lucide-vue-next";
import http from "@/api/http";
import EmptyState from "@/components/EmptyState.vue";
import RefreshControl from "@/components/RefreshControl.vue";
import { toast } from "@/composables/useToast";

interface TraceRecord {
  traceId: string;
  taskNo: string;
  taskDirection: string;
  taskTypeLabel: string;
  success: boolean;
  retryCount: number;
  createdAtStr: string;
  lastAttemptAtStr: string;
  sourceCode?: string;
  targetCode?: string;
  finalStrategy?: string;
  totalTimeMs: number;
  phaseTimingMs?: Record<string, number>;
  failureReasons?: string[];
  strategyTraces?: StrategyTrace[];
}

interface StrategyTrace {
  strategyName: string;
  success: boolean;
  searchScope?: string;
  failureReason?: string;
  buildTimeNanos: number;
  candidates?: Candidate[];
}

interface Candidate {
  positionCode: string;
  zoneType: string;
  selected: boolean;
  rejectReason?: string;
}

const records = ref<TraceRecord[]>([]);
const stats = ref<Record<string, any>>({});
const selectedDetail = ref<TraceRecord | null>(null);
const expandedRecord = ref<string | null>(null);
const loading = ref(false);
const error = ref("");
const filterDirection = ref("");
const filterTaskNo = ref("");
const lastUpdate = ref("");
/** 自动刷新间隔（秒），0 = 关闭自动刷新（原逻辑默认 3 秒） */
const pollInterval = ref(3);
const capacity = 100;
let refreshTimer: any = null;

const filteredRecords = computed(() => {
  return records.value.filter((r) => {
    const dirMatch = !filterDirection.value || r.taskDirection === filterDirection.value;
    const noMatch = !filterTaskNo.value || r.taskNo.toLowerCase().includes(filterTaskNo.value.toLowerCase());
    return dirMatch && noMatch;
  });
});

const successRate = computed(() => {
  const total = stats.value.totalRecords || records.value.length || 0;
  const success = stats.value.successCount || records.value.filter((r) => r.success).length || 0;
  if (total === 0) return "0%";
  return ((success / total) * 100).toFixed(1) + "%";
});

const directionDistribution = computed(() => {
  const map = new Map<string, number>();
  records.value.forEach((r) => {
    const dir = r.taskDirection || "UNKNOWN";
    map.set(dir, (map.get(dir) || 0) + 1);
  });
  return Array.from(map.entries()).sort((a, b) => b[1] - a[1]);
});

// 后端 stats 返回的是 avgTotalUs（微秒），转成 ms 展示
const avgTimeMs = computed(() => {
  const us = stats.value.avgTotalUs;
  if (!us || us <= 0) return "0.0";
  return (us / 1000).toFixed(1);
});

function dirLabel(dir: string) {
  const map: Record<string, string> = {
    INBOUND: "入库",
    OUTBOUND: "出库",
    REPLENISH: "补货",
    MOVE: "移库",
    UNKNOWN: "未知",
  };
  return map[dir?.toUpperCase()] || dir;
}

function toggleDirection(dir: string) {
  filterDirection.value = filterDirection.value === dir ? "" : dir;
}

function refresh() {
  fetchTraces();
  fetchStats();
  // #6 展开态详情随自动刷新保持最新
  if (pollInterval.value > 0 && expandedRecord.value) {
    fetchDetail(expandedRecord.value);
  }
}

async function fetchTraces() {
  loading.value = true;
  const prevError = error.value;
  error.value = "";
  try {
    const params: any = { limit: capacity };
    if (filterDirection.value) params.direction = filterDirection.value;
    if (filterTaskNo.value) params.taskNo = filterTaskNo.value;

    const { data } = await http.get("/orchestration/trace/list", { params });
    if (data.success) {
      records.value = data.records || [];
      lastUpdate.value = new Date().toLocaleTimeString();
    } else {
      error.value = data.message || "查询失败";
    }
  } catch (e: any) {
    const msg = e?.message || "查询失败";
    error.value = msg;
    // 3s 轮询：仅从正常→异常的第一跳报错，避免刷屏
    if (!prevError) toast("error", msg);
  } finally {
    loading.value = false;
  }
}

async function fetchStats() {
  try {
    const { data } = await http.get("/orchestration/trace/stats");
    if (data.success) stats.value = data.stats;
  } catch (e) { /* ignore */ }
}

async function fetchDetail(traceId: string) {
  try {
    const { data } = await http.get(`/orchestration/trace/detail/${traceId}`);
    if (data.success) selectedDetail.value = data.record;
  } catch (e) { /* ignore */ }
}

async function clearTraces() {
  try {
    const { data } = await http.post("/orchestration/trace/clear");
    if (data?.success === false) {
      toast("error", data.message || "清空记录失败");
      return;
    }
    records.value = [];
    selectedDetail.value = null;
    expandedRecord.value = null;
    toast("success", data?.message || "记录已清空");
  } catch (e: any) {
    toast("error", e?.message || "清空记录失败");
  }
}

function toggleExpand(traceId: string) {
  if (expandedRecord.value === traceId) {
    expandedRecord.value = null;
    selectedDetail.value = null;
  } else {
    expandedRecord.value = traceId;
    fetchDetail(traceId);
  }
}

const phaseOrder = ["validationUs", "preLockUs", "contextBuildUs", "strategiesTotalUs"];

function phaseLabel(p: string) {
  const map: Record<string, string> = {
    validationUs: "前置校验",
    preLockUs: "CAS 预锁",
    contextBuildUs: "构建上下文",
    strategiesTotalUs: "策略链执行",
  };
  return map[p] || p;
}

function phasePercent(rec: TraceRecord, p: string) {
  if (!rec.phaseTimingMs) return 0;
  const sum = phaseOrder.reduce((a, k) => a + (rec.phaseTimingMs![k] || 0), 0);
  if (sum <= 0) return 0;
  return Math.max(2, ((rec.phaseTimingMs[p] || 0) / sum) * 100);
}

function totalMs(rec: TraceRecord) {
  if (!rec.phaseTimingMs?.totalUs) return 0;
  return (rec.phaseTimingMs.totalUs / 1000).toFixed(1);
}

function phaseMs(rec: TraceRecord, p: string) {
  if (!rec.phaseTimingMs) return "0";
  return (rec.phaseTimingMs[p] / 1000).toFixed(1);
}

function formatNano(ns: number) {
  if (!ns || ns < 0) return "0μs";
  const us = ns / 1000;
  if (us < 1000) return us.toFixed(0) + "μs";
  return (us / 1000).toFixed(2) + "ms";
}

function stopTimer() {
  if (refreshTimer) {
    clearInterval(refreshTimer);
    refreshTimer = null;
  }
}
function startTimer() {
  stopTimer();
  if (pollInterval.value > 0) {
    refreshTimer = setInterval(refresh, pollInterval.value * 1000);
  }
}

watch(pollInterval, (val) => {
  if (val > 0) refresh();
  startTimer();
});

watch(filterDirection, () => {
  fetchTraces();
});

onMounted(() => {
  refresh();
  startTimer();
});

onUnmounted(stopTimer);
</script>

<style scoped>
.strategy-trace-viewer {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 100%;
  color: var(--text);
}

/* ====== 顶栏：统计 + 筛选（与任务监控页同一套视觉） ====== */
.head {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 92px;
  padding: 8px 14px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: inherit;
  cursor: pointer;
  font-family: inherit;
  transition: background 0.12s, border-color 0.12s;
}
.stat.plain {
  cursor: default;
}
.stat .num {
  font-size: 19px;
  font-weight: 600;
  font-family: var(--mono);
  font-variant-numeric: tabular-nums;
  color: var(--text);
  line-height: 1.15;
}
.stat .num small {
  font-size: 11px;
  font-weight: 500;
  color: var(--text-muted);
  margin-left: 2px;
}
.stat .lbl {
  font-size: 12px;
  color: var(--text-2);
  white-space: nowrap;
}
.stat.s-ok .num { color: var(--success); }
.stat.s-fail .num { color: var(--danger); }

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.search {
  position: relative;
  display: flex;
  align-items: center;
}
.search svg {
  position: absolute;
  left: 10px;
  color: var(--text-muted);
  pointer-events: none;
}
.search .input {
  padding-left: 32px;
  padding-right: 28px;
  width: 220px;
}

.chip-count {
  padding: 1px 4px;
  border-radius: var(--radius-sm);
  background: color-mix(in srgb, #fff 20%, transparent);
  font-weight: 600;
  font-size: 10px;
}

/* Filters */
.filter-chips {
  display: flex;
  gap: 4px;
}

.filter-chip {
  padding: 5px 11px;
  border-radius: var(--radius-sm);
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-muted);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s;
}

.filter-chip:hover {
  background: var(--surface-3);
  color: var(--text);
}

.filter-chip.active {
  background: var(--primary);
  color: #fff;
  box-shadow: 0 2px 8px rgba(59, 130, 246, 0.25);
}

.clear-search {
  position: absolute;
  right: 6px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: none;
  background: var(--surface-card);
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* Records Section */
.records-section {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px;
  overflow: auto;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  padding: 0 2px;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}

.section-count {
  font-size: 12px;
  color: var(--text-muted);
}

/* Skeleton */
.skeleton-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.skeleton-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px;
  border-radius: var(--radius);
  background: var(--background);
  border: 1px solid var(--border);
}

.skeleton-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
}

.skeleton-icon {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

.skeleton-texts {
  display: flex;
  flex-direction: column;
  gap: 6px;
  flex: 1;
}

.skeleton-line {
  height: 8px;
  border-radius: 4px;
  width: 60%;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

.skeleton-line.short {
  width: 30%;
}

.skeleton-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.skeleton-bar {
  width: 100px;
  height: 6px;
  border-radius: 3px;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

.skeleton-time {
  width: 70px;
  height: 6px;
  border-radius: 3px;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* Empty State：flex:1 撑满剩余空间（基础排版走全局 .empty-state / EmptyState 组件） */
.trace-empty {
  flex: 1;
  padding: 48px 16px;
}

/* Record Card */
.records-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.record-card {
  position: relative;
  border-radius: var(--radius);
  background: var(--background);
  border: 1px solid var(--border);
  overflow: hidden;
  transition: all 0.15s;
}

.record-card:hover {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
  border-color: rgba(59, 130, 246, 0.3);
}

.record-card.expanded {
  border-color: var(--primary);
  box-shadow: 0 6px 24px rgba(59, 130, 246, 0.12);
}

.record-gutter {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
}

.record-gutter.success { background: var(--success); }
.record-gutter.failed { background: var(--danger); }

.record-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  cursor: pointer;
  gap: 12px;
}

.record-left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  flex: 1;
  min-width: 0;
}

.record-status-icon {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 2px;
}

.record-status-icon.success {
  background: rgba(34, 197, 94, 0.12);
  color: var(--success);
}

.record-status-icon.failed {
  background: rgba(239, 68, 68, 0.12);
  color: var(--danger);
}

.record-info {
  flex: 1;
  min-width: 0;
}

.record-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 4px;
}

.record-task-no {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

/* 类型 / 状态 / 重试标签：与全局 .badge 同规格（半透明语义底 + 1px 同色描边） */
.record-type,
.record-status,
.retry-badge {
  display: inline-flex;
  align-items: center;
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  padding: 1px 7px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  white-space: nowrap;
}

.type-inbound { background: var(--primary-soft); color: var(--primary); border-color: color-mix(in srgb, var(--primary) 30%, transparent); }
.type-outbound { background: var(--success-soft); color: var(--success); border-color: color-mix(in srgb, var(--success) 30%, transparent); }
.type-replenish { background: var(--warning-soft); color: var(--warning); border-color: color-mix(in srgb, var(--warning) 30%, transparent); }
.type-move { background: var(--accent-soft); color: var(--accent); border-color: color-mix(in srgb, var(--accent) 30%, transparent); }
.type-unknown { background: var(--surface-3); color: var(--text-2); border-color: color-mix(in srgb, var(--text-muted) 24%, transparent); }

.record-status.success {
  background: var(--success-soft);
  color: var(--success);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}

.record-status.failed {
  background: var(--danger-soft);
  color: var(--danger);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}

.retry-badge {
  background: var(--warning-soft);
  color: var(--warning);
  border-color: color-mix(in srgb, var(--warning) 30%, transparent);
}

.record-path {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 8px;
  flex-wrap: wrap;
}

.path-station {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border-radius: 16px;
  background: var(--surface);
  border: 1px solid var(--border);
  position: relative;
  transition: border-color 0.15s;
}

.path-station:hover {
  border-color: var(--border-strong);
}

.station-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  flex-shrink: 0;
}

.station-dot.origin {
  background: var(--primary);
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.2);
}

.station-dot.destination {
  background: var(--success);
  box-shadow: 0 0 0 2px rgba(34, 197, 94, 0.2);
}

.station-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-weight: 600;
  font-size: 11px;
  color: var(--text);
}

.path-track {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  position: relative;
  color: var(--text-muted);
}

.path-track::before {
  content: '';
  position: absolute;
  top: 50%;
  left: 0;
  right: 0;
  height: 1px;
  background: linear-gradient(90deg, var(--border), var(--border-strong), var(--border));
  transform: translateY(-50%);
}

.path-track svg {
  position: relative;
  z-index: 1;
  background: var(--background);
  padding: 0 2px;
  color: var(--text-2);
}

.path-strategy {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 4px;
  padding: 3px 8px;
  border-radius: 6px;
  background: rgba(59, 130, 246, 0.08);
  border: 1px solid rgba(59, 130, 246, 0.2);
  color: var(--primary);
  font-size: 10px;
  font-weight: 600;
}

.record-phase-mini {
  display: flex;
  height: 4px;
  border-radius: 2px;
  overflow: hidden;
  max-width: 300px;
  opacity: 0.85;
}

.phase-mini-segment {
  height: 100%;
  transition: width 0.4s ease;
  min-width: 2px;
}

.phase-mini-segment.validationUs { background: var(--primary); }
.phase-mini-segment.preLockUs { background: var(--warning); }
.phase-mini-segment.contextBuildUs { background: var(--info); }
.phase-mini-segment.strategiesTotalUs { background: var(--accent); }

.record-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  flex-shrink: 0;
}

.record-time {
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
  display: flex;
  align-items: center;
  gap: 3px;
}

.record-time::before {
  content: "⚡";
  font-size: 11px;
}

.record-ts {
  font-size: 10px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 3px;
}

.record-actions {
  color: var(--text-muted);
  transition: transform 0.15s;
  margin-top: 2px;
}

.record-actions .rotated {
  transform: rotate(180deg);
}

/* Detail */
.record-detail {
  padding: 0 16px 16px 48px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  animation: slideDown 0.2s ease;
}

@keyframes slideDown {
  from { opacity: 0; transform: translateY(-8px); }
  to { opacity: 1; transform: translateY(0); }
}

.detail-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 12px;
}

.detail-card-header {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  color: var(--text);
}

.detail-card-header h4 {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.detail-subtitle {
  margin-left: auto;
  font-size: 10px;
  color: var(--text-muted);
  font-weight: 500;
}

/* Retry Section */
.retry-section {
  background: rgba(239, 68, 68, 0.06);
  border-color: rgba(239, 68, 68, 0.2);
}

.retry-grid {
  display: flex;
  gap: 24px;
  flex-wrap: wrap;
}

.retry-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.retry-label {
  font-size: 10px;
  color: var(--text-muted);
}

.retry-value {
  font-size: 12px;
  color: var(--text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.fail-text {
  color: var(--danger);
  font-weight: 600;
  font-size: 16px;
}

/* Phase Bars */
.phase-bars {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.phase-row {
  display: grid;
  grid-template-columns: 80px 1fr 60px;
  align-items: center;
  gap: 10px;
}

.phase-label {
  font-size: 11px;
  color: var(--text-muted);
}

.phase-track {
  height: 6px;
  border-radius: 3px;
  background: var(--surface-card);
  overflow: hidden;
}

.phase-fill {
  height: 100%;
  border-radius: 3px;
  transition: width 0.5s ease;
}

.phase-fill.validationUs { background: linear-gradient(90deg, var(--primary), #93c5fd); }
.phase-fill.preLockUs { background: linear-gradient(90deg, var(--warning), #fcd34d); }
.phase-fill.contextBuildUs { background: linear-gradient(90deg, var(--info), #67e8f9); }
.phase-fill.strategiesTotalUs { background: linear-gradient(90deg, var(--accent), #d8b4fe); }

.phase-value {
  font-size: 11px;
  color: var(--text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  text-align: right;
}

/* Failure List */
.failure-section {
  background: rgba(239, 68, 68, 0.04);
  border-color: rgba(239, 68, 68, 0.18);
}

.failure-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.failure-list li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 12px;
  color: var(--text);
}

.failure-index {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 10px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.failure-text {
  line-height: 1.5;
  padding-top: 1px;
}

/* Strategy Timeline */
.strategy-timeline {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.strategy-node {
  display: flex;
  gap: 12px;
  padding: 8px 0;
}

.node-connector {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 18px;
  flex-shrink: 0;
}

.node-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 2px solid;
  background: var(--surface);
}

.node-dot.success {
  border-color: var(--success);
  background: var(--success);
}

.node-dot.failed {
  border-color: var(--danger);
  background: var(--danger);
}

.node-line {
  flex: 1;
  width: 1px;
  background: var(--border);
  margin: 3px 0;
}

.node-content {
  flex: 1;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--border);
}

.strategy-node.last .node-content {
  border-bottom: none;
}

.node-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 3px;
}

.node-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--text);
}

.node-time {
  font-size: 10px;
  color: var(--text-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.node-scope {
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 4px;
}

.node-fail-reason {
  font-size: 11px;
  color: var(--danger);
  background: rgba(239, 68, 68, 0.08);
  padding: 4px 8px;
  border-radius: 6px;
  margin-bottom: 6px;
}

.node-candidates {
  margin-top: 6px;
}

.candidates-title {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 10px;
  color: var(--text-muted);
  margin-bottom: 4px;
}

.candidates-list {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.candidate-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 1px 7px;
  border-radius: var(--radius-sm);
  font-size: 11.5px;
  font-weight: 500;
  line-height: 1.7;
  border: 1px solid transparent;
  white-space: nowrap;
}

.candidate-tag.selected {
  background: var(--success-soft);
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
  color: var(--success);
}

.candidate-tag.rejected {
  background: var(--danger-soft);
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
  color: var(--danger);
}

.candidate-code {
  font-weight: 600;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.candidate-zone {
  opacity: 0.8;
}

.candidate-result {
  padding: 1px 4px;
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.15);
  font-size: 9px;
}

.candidates-more {
  font-size: 10px;
  color: var(--text-muted);
  margin-top: 3px;
}

/* Responsive */
@media (max-width: 768px) {
  .filter-chips {
    flex-wrap: wrap;
  }

  .search .input {
    width: 100%;
  }

  .record-main {
    flex-direction: column;
    align-items: flex-start;
  }

  .record-right {
    flex-direction: row;
    align-items: center;
    width: 100%;
    justify-content: space-between;
  }

  .record-detail {
    padding-left: 16px;
  }

  .phase-row {
    grid-template-columns: 60px 1fr 50px;
  }

  .retry-grid {
    gap: 16px;
  }
}
</style>
