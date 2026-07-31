<template>
  <div class="strategy-trace-viewer">
    <!-- Header -->
    <div class="page-header">
      <div class="header-left">
        <div class="header-icon">
          <Activity :size="22" />
        </div>
        <div class="header-title">
          <h2>编排策略追踪</h2>
          <p>策略链执行全链路决策分析</p>
        </div>
      </div>
      <div class="header-badges">
        <span class="capacity-badge">{{ records.length }}/{{ capacity }}</span>
        <div class="header-actions">
          <div class="live-indicator" :class="{ active: autoRefresh }">
            <span class="live-dot"></span>
            <span class="live-text">{{ autoRefresh ? '自动刷新' : '已暂停' }}</span>
          </div>
          <button class="icon-btn" @click="toggleAutoRefresh" :title="autoRefresh ? '暂停刷新' : '启用自动刷新'">
            <Pause v-if="autoRefresh" :size="18" />
            <Play v-else :size="18" />
          </button>
          <button class="icon-btn" @click="refresh" title="立即刷新">
            <RotateCw :size="18" :class="{ spin: loading }" />
          </button>
          <button class="icon-btn danger" @click="clearTraces" title="清空记录">
            <Trash2 :size="18" />
          </button>
        </div>
      </div>
    </div>

    <!-- KPI Cards -->
    <div class="kpi-grid">
      <div class="kpi-card primary">
        <div class="kpi-watermark">#</div>
        <div class="kpi-content">
          <div class="kpi-value">{{ stats.totalRecords || records.length }}</div>
          <div class="kpi-label">总编排记录</div>
          <div class="kpi-meta">内存中实际存储</div>
        </div>
        <div class="kpi-icon">
          <Database :size="24" />
        </div>
      </div>

      <div class="kpi-card success">
        <div class="kpi-watermark">%</div>
        <div class="kpi-content">
          <div class="kpi-value">{{ successRate }}</div>
          <div class="kpi-label">成功率</div>
          <div class="kpi-meta">{{ stats.successCount || 0 }} 成功 / {{ stats.failureCount || 0 }} 失败</div>
          <div class="kpi-bar">
            <div class="kpi-bar-fill" :style="{ width: successRate }"></div>
          </div>
        </div>
        <div class="kpi-icon">
          <TrendingUp :size="24" />
        </div>
      </div>

      <div class="kpi-card info">
        <div class="kpi-watermark">ms</div>
        <div class="kpi-content">
          <div class="kpi-value">{{ stats.avgTimeMs || '0.0' }}</div>
          <div class="kpi-label">平均编排耗时</div>
          <div class="kpi-meta">最近 {{ stats.totalRecords || 0 }} 条记录</div>
        </div>
        <div class="kpi-icon">
          <Timer :size="24" />
        </div>
      </div>

      <div class="kpi-card accent">
        <div class="kpi-watermark">→</div>
        <div class="kpi-content">
          <div class="kpi-label">方向分布</div>
          <div class="direction-chips">
            <button
              v-for="([dir, count]) in directionDistribution"
              :key="dir"
              class="direction-chip"
              :class="{ active: filterDirection === dir }"
              @click="toggleDirection(dir)"
            >
              {{ dirLabel(dir) }}
              <span class="chip-count">{{ count }}</span>
            </button>
          </div>
        </div>
        <div class="kpi-icon">
          <GitBranch :size="24" />
        </div>
      </div>
    </div>

    <!-- Filters -->
    <div class="filters-bar">
      <div class="filter-chips">
        <button
          class="filter-chip"
          :class="{ active: filterDirection === '' }"
          @click="filterDirection = ''"
        >
          全部类型
        </button>
        <button
          v-for="dir in ['INBOUND', 'OUTBOUND', 'REPLENISH', 'MOVE']"
          :key="dir"
          class="filter-chip"
          :class="{ active: filterDirection === dir }"
          @click="filterDirection = dir"
        >
          {{ dirLabel(dir) }}
        </button>
      </div>

      <div class="search-box">
        <Search :size="16" />
        <input
          v-model="filterTaskNo"
          placeholder="搜索任务编号..."
          @keyup.enter="fetchTraces"
        />
        <button v-if="filterTaskNo" class="clear-search" @click="filterTaskNo = ''">
          <X :size="14" />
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

      <div v-else-if="filteredRecords.length === 0" class="empty-state">
        <div class="empty-icon">
          <Search :size="40" />
        </div>
        <h3>暂无编排记录</h3>
        <p>{{ error || '当前没有符合条件的策略追踪数据' }}</p>
      </div>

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
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from "vue";
import {
  Search, RotateCw, Trash2, ChevronDown,
  CheckCircle, XCircle, Clock, Loader,
  Activity, Database, TrendingUp, Timer, GitBranch,
  MapPin, ArrowRight, Layers, AlertTriangle, Gauge,
  Target, Play, Pause, X
} from "lucide-vue-next";
import http from "@/api/http";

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
const autoRefresh = ref(true);
const capacity = 500;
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

function toggleAutoRefresh() {
  autoRefresh.value = !autoRefresh.value;
}

function refresh() {
  fetchTraces();
  fetchStats();
}

async function fetchTraces() {
  loading.value = true;
  error.value = "";
  try {
    const params: any = { limit: 50 };
    if (filterDirection.value) params.direction = filterDirection.value;
    if (filterTaskNo.value) params.taskNo = filterTaskNo.value;

    const { data } = await http.get("/orchestration/trace/list", { params });
    if (data.success) {
      records.value = data.records || [];
    } else {
      error.value = data.message || "查询失败";
    }
  } catch (e: any) {
    error.value = e.message;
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
    await http.post("/orchestration/trace/clear");
    records.value = [];
    selectedDetail.value = null;
    expandedRecord.value = null;
  } catch (e) { /* ignore */ }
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

watch(autoRefresh, (val) => {
  if (val) {
    refresh();
    refreshTimer = setInterval(refresh, 3000);
  } else {
    clearInterval(refreshTimer);
  }
});

watch([filterDirection, filterTaskNo], () => {
  fetchTraces();
});

onMounted(() => {
  refresh();
  refreshTimer = setInterval(refresh, 3000);
});

onUnmounted(() => {
  clearInterval(refreshTimer);
});
</script>

<style scoped>
.strategy-trace-viewer {
  padding: 24px;
  min-height: 100%;
  background: var(--background);
  color: var(--text);
}

/* Header */
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.header-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: linear-gradient(135deg, var(--primary), var(--primary-light, #60a5fa));
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 24px rgba(59, 130, 246, 0.25);
}

.header-title h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  color: var(--text);
}

.header-title p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--text-muted);
}

.header-badges {
  display: flex;
  align-items: center;
  gap: 16px;
}

.capacity-badge {
  padding: 6px 12px;
  border-radius: 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.icon-btn {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s ease;
}

.icon-btn:hover {
  background: var(--surface-card);
  color: var(--text);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}

.icon-btn.danger:hover {
  background: rgba(239, 68, 68, 0.1);
  border-color: var(--danger);
  color: var(--danger);
}

.live-indicator {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-muted);
}

.live-indicator.active {
  color: var(--success);
  border-color: rgba(34, 197, 94, 0.3);
  background: rgba(34, 197, 94, 0.08);
}

.live-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--text-muted);
}

.live-indicator.active .live-dot {
  background: var(--success);
  animation: pulse 1.5s infinite;
}

@keyframes pulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50% { opacity: 0.5; transform: scale(1.2); }
}

.spin {
  animation: spin 1s linear infinite;
}

.spin-slow {
  animation: spin 2s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* KPI Cards */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

.kpi-card {
  position: relative;
  padding: 20px;
  border-radius: 16px;
  background: var(--surface);
  border: 1px solid var(--border);
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  overflow: hidden;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.08);
}

.kpi-watermark {
  position: absolute;
  right: 12px;
  top: 8px;
  font-size: 72px;
  font-weight: 800;
  opacity: 0.04;
  line-height: 1;
  pointer-events: none;
}

.kpi-content {
  z-index: 1;
}

.kpi-value {
  font-size: 32px;
  font-weight: 800;
  line-height: 1.1;
  margin-bottom: 6px;
}

.kpi-label {
  font-size: 13px;
  color: var(--text-muted);
  font-weight: 500;
  margin-bottom: 4px;
}

.kpi-meta {
  font-size: 11px;
  color: var(--text-muted);
  opacity: 0.8;
}

.kpi-icon {
  color: var(--text-muted);
  opacity: 0.5;
}

.kpi-card.primary .kpi-value { color: var(--primary); }
.kpi-card.success .kpi-value { color: var(--success); }
.kpi-card.info .kpi-value { color: var(--info); }
.kpi-card.accent .kpi-value { color: var(--accent); }

.kpi-bar {
  width: 120px;
  height: 5px;
  border-radius: 3px;
  background: var(--surface-card);
  margin-top: 10px;
  overflow: hidden;
}

.kpi-bar-fill {
  height: 100%;
  border-radius: 3px;
  background: linear-gradient(90deg, var(--success), #86efac);
  transition: width 0.6s ease;
}

.direction-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.direction-chip {
  padding: 4px 10px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: transparent;
  color: var(--text-muted);
  font-size: 11px;
  cursor: pointer;
  transition: all 0.2s ease;
  display: flex;
  align-items: center;
  gap: 4px;
}

.direction-chip:hover {
  border-color: var(--primary);
  color: var(--primary);
}

.direction-chip.active {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}

.chip-count {
  padding: 1px 5px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.2);
  font-weight: 700;
}

/* Filters */
.filters-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
  padding: 12px 16px;
  border-radius: 14px;
  background: var(--surface);
  border: 1px solid var(--border);
}

.filter-chips {
  display: flex;
  gap: 8px;
}

.filter-chip {
  padding: 8px 16px;
  border-radius: 10px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-muted);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.filter-chip:hover {
  background: var(--surface-card);
  color: var(--text);
}

.filter-chip.active {
  background: linear-gradient(135deg, var(--primary), var(--primary-light, #60a5fa));
  color: #fff;
  box-shadow: 0 4px 14px rgba(59, 130, 246, 0.25);
}

.search-box {
  position: relative;
  display: flex;
  align-items: center;
  width: 260px;
}

.search-box svg {
  position: absolute;
  left: 12px;
  color: var(--text-muted);
}

.search-box input {
  width: 100%;
  padding: 9px 32px 9px 36px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--background);
  color: var(--text);
  font-size: 13px;
  outline: none;
  transition: border-color 0.2s ease;
}

.search-box input:focus {
  border-color: var(--primary);
}

.search-box input::placeholder {
  color: var(--text-muted);
}

.clear-search {
  position: absolute;
  right: 8px;
  width: 20px;
  height: 20px;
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
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: 16px;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  padding: 0 4px;
}

.section-title {
  font-size: 15px;
  font-weight: 700;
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
  gap: 12px;
}

.skeleton-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px;
  border-radius: 12px;
  background: var(--background);
  border: 1px solid var(--border);
}

.skeleton-left {
  display: flex;
  align-items: center;
  gap: 12px;
  flex: 1;
}

.skeleton-icon {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

.skeleton-texts {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.skeleton-line {
  height: 10px;
  border-radius: 5px;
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
  gap: 8px;
}

.skeleton-bar {
  width: 120px;
  height: 8px;
  border-radius: 4px;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

.skeleton-time {
  width: 80px;
  height: 8px;
  border-radius: 4px;
  background: linear-gradient(90deg, var(--surface-card) 25%, var(--border) 50%, var(--surface-card) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.5s infinite;
}

@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* Empty State */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 20px;
  color: var(--text-muted);
  text-align: center;
}

.empty-icon {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: var(--background);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
  color: var(--text-muted);
}

.empty-state h3 {
  margin: 0 0 8px;
  font-size: 16px;
  color: var(--text);
}

.empty-state p {
  margin: 0;
  font-size: 13px;
}

/* Record Card */
.records-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.record-card {
  position: relative;
  border-radius: 14px;
  background: var(--background);
  border: 1px solid var(--border);
  overflow: hidden;
  transition: all 0.2s ease;
}

.record-card:hover {
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  border-color: rgba(59, 130, 246, 0.3);
}

.record-card.expanded {
  border-color: var(--primary);
  box-shadow: 0 8px 32px rgba(59, 130, 246, 0.12);
}

.record-gutter {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
}

.record-gutter.success { background: var(--success); }
.record-gutter.failed { background: var(--danger); }

.record-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  cursor: pointer;
  gap: 16px;
}

.record-left {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  flex: 1;
  min-width: 0;
}

.record-status-icon {
  width: 34px;
  height: 34px;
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
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 6px;
}

.record-task-no {
  font-size: 15px;
  font-weight: 700;
  color: var(--text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.record-type {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 10px;
  font-weight: 600;
}

.type-inbound { background: rgba(59, 130, 246, 0.12); color: var(--primary); }
.type-outbound { background: rgba(34, 197, 94, 0.12); color: var(--success); }
.type-replenish { background: rgba(245, 158, 11, 0.12); color: var(--warning); }
.type-move { background: rgba(168, 85, 247, 0.12); color: var(--accent); }
.type-unknown { background: var(--surface-card); color: var(--text-muted); }

.record-status {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 10px;
  font-weight: 600;
}

.record-status.success {
  background: rgba(34, 197, 94, 0.12);
  color: var(--success);
}

.record-status.failed {
  background: rgba(239, 68, 68, 0.12);
  color: var(--danger);
}

.retry-badge {
  font-size: 10px;
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(245, 158, 11, 0.15);
  color: var(--warning);
  font-weight: 600;
}

.record-path {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.path-station {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  position: relative;
  transition: border-color 0.2s ease;
}

.path-station:hover {
  border-color: var(--border-strong);
}

.station-dot {
  width: 6px;
  height: 6px;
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
  color: var(--text);
}

.path-track {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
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
  padding: 0 3px;
  color: var(--text-2);
}

.path-strategy {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-left: 6px;
  padding: 4px 10px;
  border-radius: 8px;
  background: rgba(59, 130, 246, 0.08);
  border: 1px solid rgba(59, 130, 246, 0.2);
  color: var(--primary);
  font-size: 11px;
  font-weight: 600;
}

.record-phase-mini {
  display: flex;
  height: 5px;
  border-radius: 3px;
  overflow: hidden;
  max-width: 360px;
  opacity: 0.85;
}

.phase-mini-segment {
  height: 100%;
  transition: width 0.4s ease;
  min-width: 2px;
}

.phase-mini-segment.validation { background: var(--primary); }
.phase-mini-segment.casLock { background: var(--warning); }
.phase-mini-segment.contextBuild { background: var(--info); }
.phase-mini-segment.strategyChain { background: var(--accent); }

.record-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  flex-shrink: 0;
}

.record-time {
  font-size: 15px;
  font-weight: 700;
  color: var(--text);
  display: flex;
  align-items: center;
  gap: 4px;
}

.record-time::before {
  content: "⚡";
  font-size: 12px;
}

.record-ts {
  font-size: 11px;
  color: var(--text-muted);
  display: flex;
  align-items: center;
  gap: 4px;
}

.record-actions {
  color: var(--text-muted);
  transition: transform 0.2s ease;
  margin-top: 4px;
}

.record-actions .rotated {
  transform: rotate(180deg);
}

/* Detail */
.record-detail {
  padding: 0 20px 20px 58px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  animation: slideDown 0.25s ease;
}

@keyframes slideDown {
  from { opacity: 0; transform: translateY(-10px); }
  to { opacity: 1; transform: translateY(0); }
}

.detail-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 16px;
}

.detail-card-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  color: var(--text);
}

.detail-card-header h4 {
  margin: 0;
  font-size: 14px;
  font-weight: 700;
}

.detail-subtitle {
  margin-left: auto;
  font-size: 11px;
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
  gap: 40px;
  flex-wrap: wrap;
}

.retry-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.retry-label {
  font-size: 11px;
  color: var(--text-muted);
}

.retry-value {
  font-size: 13px;
  color: var(--text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.fail-text {
  color: var(--danger);
  font-weight: 700;
  font-size: 18px;
}

/* Phase Bars */
.phase-bars {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.phase-row {
  display: grid;
  grid-template-columns: 90px 1fr 70px;
  align-items: center;
  gap: 12px;
}

.phase-label {
  font-size: 12px;
  color: var(--text-muted);
}

.phase-track {
  height: 8px;
  border-radius: 4px;
  background: var(--surface-card);
  overflow: hidden;
}

.phase-fill {
  height: 100%;
  border-radius: 4px;
  transition: width 0.5s ease;
}

.phase-fill.validation { background: linear-gradient(90deg, var(--primary), #93c5fd); }
.phase-fill.casLock { background: linear-gradient(90deg, var(--warning), #fcd34d); }
.phase-fill.contextBuild { background: linear-gradient(90deg, var(--info), #67e8f9); }
.phase-fill.strategyChain { background: linear-gradient(90deg, var(--accent), #d8b4fe); }

.phase-value {
  font-size: 12px;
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
  gap: 8px;
}

.failure-list li {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 13px;
  color: var(--text);
}

.failure-index {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: rgba(239, 68, 68, 0.12);
  color: var(--danger);
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.failure-text {
  line-height: 1.5;
  padding-top: 2px;
}

/* Strategy Timeline */
.strategy-timeline {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.strategy-node {
  display: flex;
  gap: 14px;
  padding: 10px 0;
}

.node-connector {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 20px;
  flex-shrink: 0;
}

.node-dot {
  width: 12px;
  height: 12px;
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
  width: 2px;
  background: var(--border);
  margin: 4px 0;
}

.node-content {
  flex: 1;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.strategy-node.last .node-content {
  border-bottom: none;
}

.node-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.node-name {
  font-size: 13px;
  font-weight: 700;
  color: var(--text);
}

.node-time {
  font-size: 11px;
  color: var(--text-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.node-scope {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.node-fail-reason {
  font-size: 12px;
  color: var(--danger);
  background: rgba(239, 68, 68, 0.08);
  padding: 6px 10px;
  border-radius: 8px;
  margin-bottom: 8px;
}

.node-candidates {
  margin-top: 8px;
}

.candidates-title {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.candidates-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.candidate-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 8px;
  font-size: 11px;
  border: 1px solid;
}

.candidate-tag.selected {
  background: rgba(34, 197, 94, 0.1);
  border-color: rgba(34, 197, 94, 0.3);
  color: var(--success);
}

.candidate-tag.rejected {
  background: rgba(239, 68, 68, 0.08);
  border-color: rgba(239, 68, 68, 0.25);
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
  padding: 1px 5px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.15);
  font-size: 10px;
}

.candidates-more {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 4px;
}

/* Responsive */
@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 768px) {
  .strategy-trace-viewer {
    padding: 16px;
  }

  .page-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 16px;
  }

  .kpi-grid {
    grid-template-columns: 1fr;
  }

  .filters-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 12px;
  }

  .filter-chips {
    flex-wrap: wrap;
  }

  .search-box {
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
    padding-left: 20px;
  }

  .phase-row {
    grid-template-columns: 70px 1fr 60px;
  }

  .retry-grid {
    gap: 20px;
  }
}
</style>
