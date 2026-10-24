<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  RefreshCw,
  Power,
  AlertTriangle,
  Circle,
  ArrowDownUp,
  Settings2,
  ShieldAlert,
} from "lucide-vue-next";
import {
  getControlStatus,
  toggleReplenish,
  getOrphanLockCheckStatus,
  toggleOrphanLockCheck,
  scanOrphanLockNow,
} from "@/api/ops";
import type { ControlStatus, OrphanLockCheckStatus } from "@/types";

// ==================== 状态 ====================
const data = ref<ControlStatus | null>(null);
const toggling = ref(false);
/** 孤儿锁巡检状态 */
const olc = ref<OrphanLockCheckStatus | null>(null);
const olcToggling = ref(false);
const olcScanning = ref(false);

// ==================== 计算 ====================
const replenish = computed(() => data.value?.replenish ?? { enabled: false, threshold: 0, intervalSec: 0 });
const dbSyncFail = computed(() => data.value?.dbSyncFailCount ?? 0);
const orphanCount = computed(() => olc.value?.orphanCount ?? 0);
const orphanLocks = computed(() => olc.value?.orphanLocks ?? []);

// ==================== 数据获取 ====================
async function fetchData() {
  try {
    data.value = await getControlStatus();
  } catch {
    // 请求失败兜底为演示数据，避免整页空白
    if (!data.value) data.value = demoData();
  }
  // 孤儿锁巡检独立拉取，不受上面接口成败影响
  await fetchOrphanLockCheck();
}

function demoData(): ControlStatus {
  return {
    replenish: { enabled: true, threshold: 3, intervalSec: 30 },
    agv: [],
    dbSyncFailCount: 0,
  };
}

// ==================== 操作 ====================
async function doToggleReplenish() {
  const target = !replenish.value.enabled;
  toggling.value = true;
  try {
    await toggleReplenish(target);
    fetchData();
  } catch {
    // 切换失败，静默
  } finally {
    toggling.value = false;
  }
}

// ==================== 孤儿锁巡检 ====================
async function fetchOrphanLockCheck() {
  try {
    olc.value = await getOrphanLockCheckStatus();
  } catch {
    // 拉取失败静默，保留上一次状态
  }
}

async function doToggleOrphanLockCheck() {
  if (!olc.value) return;
  const target = !olc.value.enabled;
  olcToggling.value = true;
  try {
    await toggleOrphanLockCheck(target);
    await fetchOrphanLockCheck();
  } catch {
    // 切换失败，静默
  } finally {
    olcToggling.value = false;
  }
}

async function doScanOrphanLock() {
  olcScanning.value = true;
  try {
    await scanOrphanLockNow();
    await fetchOrphanLockCheck();
  } catch {
    // 巡检失败，静默
  } finally {
    olcScanning.value = false;
  }
}

// 页面加载时拉取一次；开关操作后会自动重拉，故无需轮询
onMounted(() => { fetchData(); });

// ==================== 工具 ====================
</script>

<template>
  <div class="ctrl-root">
    <!-- ====== 卡片区 ====== -->
    <div class="card-grid">

      <!-- 自动补空架 -->
      <div class="card card-replenish">
        <div class="card-head">
          <Settings2 :size="18" />
          <span>自动补空架</span>
        </div>
        <div class="card-body">
          <div class="toggle-row">
            <button
              class="toggle"
              :class="{ on: replenish.enabled, busy: toggling }"
              :disabled="toggling"
              @click="doToggleReplenish"
            >
              <span class="toggle-knob">
                <Power v-if="replenish.enabled" :size="13" />
                <Circle v-else :size="13" />
              </span>
              <span class="toggle-label">{{ replenish.enabled ? '已开启' : '已关闭' }}</span>
            </button>
          </div>
          <div class="replenish-meta">
            <div class="meta-row">
              <span class="meta-lbl">检测阈值</span>
              <span class="meta-val">{{ replenish.threshold }} 个空架</span>
            </div>
            <div class="meta-row">
              <span class="meta-lbl">检测间隔</span>
              <span class="meta-val">{{ replenish.intervalSec }} 秒</span>
            </div>
            <div class="meta-hint">
              <ArrowDownUp :size="12" />
              入库缓存区空闲架数 &lt; 阈值时自动生成补空架任务
            </div>
          </div>
        </div>
      </div>

      <!-- DB 双写监控 -->
      <div class="card card-db" :class="{ warn: dbSyncFail > 0 }">
        <div class="card-head">
          <AlertTriangle :size="18" />
          <span>DB 双写监控</span>
        </div>
        <div class="card-body">
          <div class="db-count" :class="{ fail: dbSyncFail > 0 }">
            {{ dbSyncFail }}
            <span class="db-unit">次失败</span>
          </div>
          <div class="db-hint">
            <template v-if="dbSyncFail === 0">
              <Circle :size="10" class="c-green" /> 库位状态内存 ↔ 数据库同步正常
            </template>
            <template v-else>
              <AlertTriangle :size="10" class="c-red" /> 存在 {{ dbSyncFail }} 次双写失败，建议排查
            </template>
          </div>
        </div>
      </div>

      <!-- 孤儿锁巡检 -->
      <div class="card card-orphan" :class="{ warn: orphanCount > 0 }">
        <div class="card-head">
          <ShieldAlert :size="18" />
          <span>孤儿锁巡检</span>
          <span v-if="orphanCount > 0" class="head-badge">{{ orphanCount }}</span>
        </div>
        <div class="card-body">
          <div class="toggle-row">
            <button
              class="toggle"
              :class="{ on: olc?.enabled, busy: olcToggling }"
              :disabled="olcToggling || !olc"
              @click="doToggleOrphanLockCheck"
            >
              <span class="toggle-knob">
                <Power v-if="olc?.enabled" :size="13" />
                <Circle v-else :size="13" />
              </span>
              <span class="toggle-label">{{ olc?.enabled ? '已开启' : '已关闭' }}</span>
            </button>
            <button
              class="btn-scan"
              :disabled="olcScanning || !olc"
              title="立即执行一次巡检（不受开关限制）"
              @click="doScanOrphanLock"
            >
              <RefreshCw :size="13" :class="{ spinning: olcScanning }" />
              {{ olcScanning ? '巡检中' : '立即巡检' }}
            </button>
          </div>

          <div class="olc-meta">
            <div class="meta-row">
              <span class="meta-lbl">当前孤儿锁</span>
              <span class="meta-val" :class="{ 'val-red': orphanCount > 0 }">{{ orphanCount }} 个</span>
            </div>
            <div class="meta-row">
              <span class="meta-lbl">检测间隔</span>
              <span class="meta-val">{{ olc?.intervalSec ?? '-' }} 秒</span>
            </div>
            <div class="meta-row">
              <span class="meta-lbl">自动恢复</span>
              <span class="meta-val" :class="{ 'val-amber': olc && !olc.autoRecover }">
                {{ olc?.autoRecover ? '已开启' : '关闭（仅告警）' }}
              </span>
            </div>
            <div class="meta-row">
              <span class="meta-lbl">恢复条件</span>
              <span class="meta-val">{{ olc?.recoverOnlyWhenBlocked ? '仅阻塞业务时' : '发现即恢复' }}</span>
            </div>
          </div>

          <div v-if="orphanCount > 0" class="orphan-list">
            <div v-for="p in orphanLocks" :key="p.code" class="orphan-item">
              <span class="orphan-code">{{ p.code }}</span>
              <span class="orphan-zone">{{ p.zone }}</span>
              <span class="orphan-pallet">{{ p.palletCode || '无托盘' }}</span>
            </div>
          </div>

          <div class="meta-hint">
            <ShieldAlert :size="12" />
            状态为「锁定」但有任务持有的库位会导致编排永久卡死，巡检将自动检测并恢复
          </div>
        </div>
      </div>

    </div>
  </div>

</template>

<style scoped>
.ctrl-root {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.spinning { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ====== 卡片网格 ====== */
.card-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
@media (max-width: 900px) {
  .card-grid { grid-template-columns: 1fr; }
}

.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  overflow: hidden;
}
.card.warn { border-color: var(--warning); }
.card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--border);
  font-weight: 600;
  font-size: 14px;
  color: var(--text);
  background: var(--surface-2);
}
.card-body {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* ====== 补空架开关 ====== */
.toggle-row {
  display: flex;
  align-items: center;
}
.toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 16px;
  border-radius: 10px;
  border: 2px solid var(--border);
  background: var(--surface-2);
  color: var(--text-muted);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: 0.2s;
}
.toggle:hover { border-color: var(--border-strong); }
.toggle.on {
  background: var(--success-soft);
  border-color: var(--success);
  color: var(--success);
}
.toggle.busy { opacity: 0.6; cursor: wait; }
.toggle-knob { display: flex; }
.toggle-label { white-space: nowrap; }

.replenish-meta,
.olc-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
  background: var(--surface-3);
  border-radius: 8px;
  padding: 12px 14px;
}
.meta-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}
.meta-lbl { color: var(--text-muted); }
.meta-val { color: var(--text); font-weight: 600; }
.meta-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  font-size: 11.5px;
  color: var(--text-muted);
  line-height: 1.5;
  padding-top: 4px;
  border-top: 1px dashed var(--border);
}

/* ====== 孤儿锁巡检 ====== */
.head-badge {
  margin-left: auto;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  background: var(--danger);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}
.btn-scan {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text);
  font-size: 13px;
  cursor: pointer;
  transition: 0.2s;
}
.btn-scan:hover:not(:disabled) {
  border-color: var(--border-strong);
  background: var(--surface-3);
}
.btn-scan:disabled { opacity: 0.6; cursor: wait; }

.orphan-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  background: var(--danger-soft);
  border-radius: 8px;
  padding: 10px 12px;
  max-height: 140px;
  overflow-y: auto;
}
.orphan-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}
.orphan-code { color: var(--danger); font-weight: 700; }
.orphan-zone { color: var(--text-muted); }
.orphan-pallet { margin-left: auto; color: var(--text-muted); }

.val-red { color: var(--danger); font-weight: 700; }
.val-amber { color: var(--warning); font-weight: 700; }

/* ====== DB ====== */
.db-count {
  font-size: 40px;
  font-weight: 800;
  color: var(--success);
  line-height: 1;
  display: flex;
  align-items: baseline;
  gap: 6px;
}
.db-count.fail { color: var(--danger); }
.db-unit { font-size: 14px; font-weight: 500; color: var(--text-muted); }
.db-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--text-2);
}
.c-green { color: var(--success); }
.c-red { color: var(--danger); }

</style>
