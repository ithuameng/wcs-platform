<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import {
  Power,
  Circle,
  Settings2,
  ShieldAlert,
} from "lucide-vue-next";
import RefreshButton from "@/components/RefreshButton.vue";
import {
  getControlStatus,
  toggleReplenish,
  getUnownedLockCheckStatus,
  toggleUnownedLockCheck,
  scanUnownedLockNow,
} from "@/api/ops";
import type { ControlStatus, UnownedLockCheckStatus } from "@/types";
import { getActiveScene } from "@/api/scene";
import type { SceneConfig } from "@/api/scene";
import { toast } from "@/composables/useToast";

// ==================== 状态 ====================
const data = ref<ControlStatus | null>(null);
const toggling = ref(false);
const offline = ref(false);
const errorMsg = ref("");
/** 当前激活场景（决定自动补空架卡片是否显示） */
const activeScene = ref<SceneConfig | null>(null);
/** 无主锁巡检状态 */
const ulc = ref<UnownedLockCheckStatus | null>(null);
const ulcToggling = ref(false);
const ulcScanning = ref(false);

// ==================== 计算 ====================
const replenish = computed(() => data.value?.replenish ?? { enabled: false, threshold: 0, intervalSec: 0 });
/** 自动补空架卡片：存在激活场景且未开启"无移动空架"(固定支架模式) 时才显示 */
const showReplenish = computed(() => !!activeScene.value && !activeScene.value.noRackMode);
const unownedCount = computed(() => ulc.value?.unownedCount ?? 0);
const unownedLocks = computed(() => ulc.value?.unownedLocks ?? []);

// ==================== 数据获取 ====================
async function fetchData() {
  try {
    data.value = await getControlStatus();
    offline.value = false;
    errorMsg.value = "";
  } catch (e: any) {
    // 离线：不回退演示数据，明确报错并禁用操作
    if (!offline.value) toast("error", e?.message || "加载控制面板失败");
    offline.value = true;
    errorMsg.value = e?.message || "加载失败";
  }
  // 当前激活场景（决定补空架卡片是否显示），独立拉取不受上面接口成败影响
  await fetchActiveScene();
  // 无主锁巡检独立拉取，不受上面接口成败影响
  await fetchUnownedLockCheck();
}

/** 拉取当前激活场景；无场景或请求失败置 null（隐藏自动补空架卡片） */
async function fetchActiveScene() {
  try {
    const res = await getActiveScene();
    activeScene.value = res.success ? res.data : null;
  } catch {
    activeScene.value = null;
  }
}

// ==================== 操作 ====================
async function doToggleReplenish() {
  const target = !replenish.value.enabled;
  toggling.value = true;
  try {
    await toggleReplenish(target);
    toast("success", target ? "已开启自动补空架" : "已关闭自动补空架");
    fetchData();
  } catch (e: any) {
    toast("error", e?.message || "切换失败");
  } finally {
    toggling.value = false;
  }
}

// ==================== 无主锁巡检 ====================
async function fetchUnownedLockCheck() {
  try {
    ulc.value = await getUnownedLockCheckStatus();
  } catch {
    // 拉取失败静默，保留上一次状态
  }
}

async function doToggleUnownedLockCheck() {
  if (!ulc.value) return;
  const target = !ulc.value.enabled;
  ulcToggling.value = true;
  try {
    await toggleUnownedLockCheck(target);
    toast("success", target ? "已开启无主锁巡检" : "已关闭无主锁巡检");
    await fetchUnownedLockCheck();
  } catch (e: any) {
    toast("error", e?.message || "切换失败");
  } finally {
    ulcToggling.value = false;
  }
}

async function doScanUnownedLock() {
  ulcScanning.value = true;
  try {
    await scanUnownedLockNow();
    toast("success", "已执行一次无主锁巡检");
    await fetchUnownedLockCheck();
  } catch (e: any) {
    toast("error", e?.message || "巡检失败");
  } finally {
    ulcScanning.value = false;
  }
}

// 页面加载时拉取一次；开关操作后会自动重拉，故无需轮询
onMounted(() => { fetchData(); });

// ==================== 工具 ====================
</script>

<template>
  <div class="ctrl-root">

    <!-- ====== 设置面板：左说明 + 右操作 ====== -->
    <div class="panel">

      <!-- 自动补空架（仅当存在场景且未配置"无移动空架"时显示） -->
      <div v-if="showReplenish" class="sec">
        <div class="sec-info">
          <div class="sec-name">
            <Settings2 :size="14" />
            自动补空架
          </div>
          <p class="sec-desc">
            入库缓存区空闲架数低于 <b>{{ replenish.threshold }}</b> 个时，每
            <b>{{ replenish.intervalSec }}</b> 秒自动生成补空架任务
          </p>
        </div>
        <div class="sec-actions">
          <button
            class="toggle"
            :class="{ on: replenish.enabled, busy: toggling }"
            :disabled="toggling || offline"
            @click="doToggleReplenish"
          >
            <span class="toggle-knob">
              <Power v-if="replenish.enabled" :size="12" />
              <Circle v-else :size="12" />
            </span>
            <span class="toggle-label">{{ replenish.enabled ? '已开启' : '已关闭' }}</span>
          </button>
        </div>
      </div>

      <!-- 无主锁巡检 -->
      <div class="sec" :class="{ warn: unownedCount > 0 }">
        <div class="sec-info">
          <div class="sec-name">
            <ShieldAlert :size="14" />
            无主锁巡检
            <span v-if="unownedCount > 0" class="head-badge">{{ unownedCount }}</span>
          </div>
          <p class="sec-desc">
            每 <b>{{ ulc?.intervalSec ?? '-' }}</b> 秒检测「锁定但无任务持有」的库位并自动恢复；
            当前无主锁 <b :class="{ 'val-red': unownedCount > 0 }">{{ unownedCount }}</b> 个
          </p>
          <div v-if="unownedCount > 0" class="unowned-list">
            <div v-for="p in unownedLocks" :key="p.code" class="unowned-item">
              <span class="unowned-code">{{ p.code }}</span>
              <span class="unowned-zone">{{ p.zone }}</span>
              <span class="unowned-pallet">{{ p.palletCode || '无托盘' }}</span>
            </div>
          </div>
        </div>
        <div class="sec-actions">
          <RefreshButton
            class="btn-scan"
            :loading="ulcScanning"
            :disabled="!ulc"
            :label="ulcScanning ? '巡检中' : '立即巡检'"
            title="立即执行一次巡检（不受开关限制）"
            @click="doScanUnownedLock"
          />
          <button
            class="toggle"
            :class="{ on: ulc?.enabled, busy: ulcToggling }"
            :disabled="ulcToggling || !ulc || offline"
            @click="doToggleUnownedLockCheck"
          >
            <span class="toggle-knob">
              <Power v-if="ulc?.enabled" :size="12" />
              <Circle v-else :size="12" />
            </span>
            <span class="toggle-label">{{ ulc?.enabled ? '已开启' : '已关闭' }}</span>
          </button>
        </div>
      </div>

    </div>
  </div>
</template>

<style scoped>
.ctrl-root {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

/* ====== 设置面板：Linear 设置页式分段列表 ====== */
.panel {
  width: min(660px, 100%);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
}

.sec {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 14px 16px;
}
.sec + .sec { border-top: 1px solid var(--border); }
.sec.warn { border-left: 2px solid var(--danger); }

.sec-info {
  flex: 1;
  min-width: 0;
}
.sec-name {
  display: flex;
  align-items: center;
  gap: 7px;
  font-weight: 600;
  font-size: 13.5px;
  color: var(--text);
}
.sec-name svg { color: var(--text-muted); flex-shrink: 0; }
.sec-desc {
  margin: 4px 0 0;
  font-size: 12.5px;
  color: var(--text-muted);
  line-height: 1.55;
}
.sec-desc b { color: var(--text); font-weight: 600; }

.sec-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

/* ====== 开关（紧凑版） ====== */
.toggle {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 5px 11px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text-muted);
  font-size: 13px;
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

/* ====== 无主锁巡检 ====== */
.head-badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: var(--radius-sm);
  background: var(--danger);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}
.btn-scan {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 11px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--text);
  font-size: 12.5px;
  cursor: pointer;
  transition: 0.2s;
}
.btn-scan:hover:not(:disabled) {
  border-color: var(--border-strong);
  background: var(--surface-3);
}
.btn-scan:disabled { opacity: 0.6; cursor: wait; }

/* 告警列表：说明句下方展开 */
.unowned-list {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  gap: 5px;
  background: var(--danger-soft);
  border-radius: var(--radius-sm);
  padding: 8px 10px;
  max-height: 120px;
  overflow-y: auto;
}
.unowned-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}
.unowned-code { color: var(--danger); font-weight: 600; }
.unowned-zone { color: var(--text-muted); }
.unowned-pallet { margin-left: auto; color: var(--text-muted); }

.val-red { color: var(--danger); font-weight: 600; }
.val-amber { color: var(--warning); font-weight: 600; }

/* 窄屏：操作件退到说明下方 */
@media (max-width: 640px) {
  .sec { flex-direction: column; align-items: stretch; gap: 10px; }
  .sec-actions { justify-content: flex-end; }
}

</style>
