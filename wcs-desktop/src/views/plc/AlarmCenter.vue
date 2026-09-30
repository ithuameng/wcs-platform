<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import {
  RefreshCw,
  CheckCheck,
  BellRing,
  BellOff,
  CircleX,
  AlertTriangle,
  Bell,
  Eye,
  Save,
} from "lucide-vue-next";
import type { PlcAlarm, PlcDevice } from "@/types/plc";
import { ALARM_LEVEL_META, ALARM_STATUS_META, ALARM_TYPE_TEXT } from "@/types/plc";
import { getAlarmList, getActiveAlarms, getActiveAlarmCount, ackAlarm, ackAlarms, closeAlarm, shelveAlarm, getAlarmTodayStats, getDevices } from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ConfirmModal from "@/components/ConfirmModal.vue";
import ToastHost from "@/components/ToastHost.vue";
import { useConfirm, confirm } from "@/composables/useConfirm";
import { toast } from "@/composables/useToast";

const { open: confirmOpen, title: confirmTitle, message: confirmMessage, danger: confirmDanger, confirmText: confirmOkText, cancelText: confirmCancelText, busy: confirmBusy, onOk, onCancel } = useConfirm();

// ==================== 数据 ====================
const active = ref<PlcAlarm[]>([]);
const activeCount = ref(0);
const todayStats = ref<{ total: number; active: number }>({ total: 0, active: 0 });
const history = ref<PlcAlarm[]>([]);
const devices = ref<PlcDevice[]>([]);
const loading = ref(false);
const lastUpdate = ref("--");

const page = ref(1);
const size = ref(15);
const total = ref(0);

const fDevice = ref("");
const fLevel = ref("");
const fStatus = ref("");
const fStart = ref("");
const fEnd = ref("");

async function fetchActive() {
  try {
    active.value = await getActiveAlarms();
    activeCount.value = await getActiveAlarmCount();
  } catch (e: any) {
    toast("error", e?.message || "加载活动告警失败");
  }
}

async function fetchToday() {
  try {
    todayStats.value = await getAlarmTodayStats();
  } catch (e: any) {}
}

async function fetchHistory() {
  loading.value = true;
  try {
    const r = await getAlarmList({
      page: page.value,
      size: size.value,
      deviceCode: fDevice.value || undefined,
      alarmLevel: fLevel.value || undefined,
      alarmStatus: fStatus.value || undefined,
      startTime: fStart.value ? new Date(fStart.value).toISOString() : undefined,
      endTime: fEnd.value ? new Date(fEnd.value).toISOString() : undefined,
    });
    history.value = r.records;
    total.value = r.total;
  } catch (e: any) {
    toast("error", e?.message || "加载告警历史失败");
  } finally {
    loading.value = false;
  }
}

async function loadAll() {
  lastUpdate.value = new Date().toLocaleTimeString();
  await Promise.all([fetchActive(), fetchToday(), fetchHistory()]);
}

const polling = ref<number>(0);
let timer: any = null;
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(loadAll, polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}
onMounted(async () => {
  try {
    devices.value = await getDevices();
  } catch (e: any) {}
  await loadAll();
  startPoll();
});
onBeforeUnmount(stopPoll);
watch(polling, () => startPoll());
watch([page, fDevice, fLevel, fStatus, fStart, fEnd], () => {
  page.value = 1;
  fetchHistory();
});

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)));

function fmtTime(t: any): string {
  if (!t) return "-";
  const d = new Date(t);
  if (isNaN(d.getTime())) return String(t);
  return d.toLocaleString("zh-CN", { hour12: false });
}

// ==================== 操作 ====================
const detailOpen = ref(false);
const detailAlarm = ref<PlcAlarm | null>(null);

function openDetail(alarm: PlcAlarm) {
  detailAlarm.value = alarm;
  detailOpen.value = true;
}

const ackOpen = ref(false);
const ackMode = ref<"single" | "batch">("single");
const ackIds = ref<number[]>([]);
const ackOperator = ref("");
const ackRemark = ref("");
const ackBusy = ref(false);

function openAck(alarm?: PlcAlarm) {
  ackMode.value = "single";
  ackIds.value = alarm ? [alarm.id] : [];
  ackOperator.value = "";
  ackRemark.value = "";
  ackOpen.value = true;
}
function openBatchAck() {
  const ids = checked.value;
  if (!ids.length) return toast("error", "请先勾选告警");
  ackMode.value = "batch";
  ackIds.value = ids;
  ackOperator.value = "";
  ackRemark.value = "";
  ackOpen.value = true;
}

async function submitAck() {
  if (!ackOperator.value.trim()) return toast("error", "请填写确认人");
  ackBusy.value = true;
  try {
    if (ackMode.value === "batch") {
      const r = await ackAlarms(ackIds.value, ackOperator.value.trim(), ackRemark.value.trim());
      toast("success", `已确认 ${r.ackCount} 条告警`);
    } else {
      await ackAlarm(ackIds.value[0], ackOperator.value.trim(), ackRemark.value.trim());
      toast("success", "告警已确认");
    }
    checked.value = [];
    ackOpen.value = false;
    await loadAll();
  } catch (e: any) {
    toast("error", e?.message || "确认失败");
  } finally {
    ackBusy.value = false;
  }
}

async function onClose(alarm: PlcAlarm) {
  const ok = await confirm({ title: "关闭告警", message: `关闭告警 #${alarm.id}（${alarm.alarmMessage ?? "-"}）？`, danger: true, confirmText: "确认关闭" });
  if (!ok) return;
  try {
    await closeAlarm(alarm.id);
    toast("success", "告警已关闭");
    await loadAll();
  } catch (e: any) {
    toast("error", e?.message || "关闭失败");
  }
}

async function onShelve(alarm: PlcAlarm) {
  const ok = await confirm({ title: "静默告警", message: `将告警 #${alarm.id} 静默，不再触发活动提醒？`, danger: true, confirmText: "确认静默" });
  if (!ok) return;
  try {
    await shelveAlarm(alarm.id, "控制台");
    toast("success", "告警已静默");
    await loadAll();
  } catch (e: any) {
    toast("error", e?.message || "静默失败");
  }
}

// ==================== 批量勾选（活动告警） ====================
const checked = ref<number[]>([]);
function toggleCheck(id: number) {
  const i = checked.value.indexOf(id);
  if (i >= 0) checked.value.splice(i, 1);
  else checked.value.push(id);
}
function toggleAll() {
  if (checked.value.length === active.value.length) checked.value = [];
  else checked.value = active.value.map((a) => a.id);
}
const allChecked = computed(() => active.value.length > 0 && checked.value.length === active.value.length);
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ todayStats.total }}</span><span class="lbl">今日告警</span></div>
        <div class="stat s-active"><span class="num">{{ todayStats.active }}</span><span class="lbl">今日活动</span></div>
        <div class="stat s-now"><span class="num">{{ activeCount }}</span><span class="lbl">当前活动</span></div>
      </div>
      <div class="filters">
        <select v-model="fDevice" class="input sel-mid">
          <option value="">全部设备</option>
          <option v-for="d in devices" :key="d.deviceCode" :value="d.deviceCode">{{ d.deviceCode }}</option>
        </select>
        <select v-model="fLevel" class="input sel-sm">
          <option value="">全部等级</option>
          <option v-for="(m, k) in ALARM_LEVEL_META" :key="k" :value="k">{{ m.label }}</option>
        </select>
        <select v-model="fStatus" class="input sel-sm">
          <option value="">全部状态</option>
          <option v-for="(m, k) in ALARM_STATUS_META" :key="k" :value="k">{{ m.label }}</option>
        </select>
        <input v-model="fStart" type="datetime-local" class="input sel-date" title="开始时间" />
        <span class="sep">~</span>
        <input v-model="fEnd" type="datetime-local" class="input sel-date" title="结束时间" />
        <select v-model.number="polling" class="input sel-sm">
          <option :value="0">不自动刷新</option>
          <option :value="5">5s 刷新</option>
          <option :value="10">10s 刷新</option>
        </select>
        <button class="btn" :disabled="loading" @click="loadAll">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>
    </div>

    <!-- 活动告警 -->
    <div class="card">
      <div class="panel-head">
        <BellRing :size="16" class="ic-active" /><span>活动告警</span>
        <span class="panel-sub">{{ active.length }} 条未处理</span>
        <button class="btn btn-sm btn-primary" :disabled="!checked.length" @click="openBatchAck">
          <CheckCheck :size="14" /> 批量确认（{{ checked.length }}）
        </button>
      </div>
      <table class="tbl">
        <thead>
          <tr>
            <th class="chk-col"><input type="checkbox" :checked="allChecked" @change="toggleAll" /></th>
            <th>#</th>
            <th>等级</th>
            <th>设备</th>
            <th>变量</th>
            <th>消息</th>
            <th>类型</th>
            <th>快照值</th>
            <th>发生时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in active" :key="a.id">
            <td><input type="checkbox" :checked="checked.includes(a.id)" @change="toggleCheck(a.id)" /></td>
            <td class="mono">{{ a.id }}</td>
            <td>
              <span class="lv" :style="{ background: ALARM_LEVEL_META[a.alarmLevel]?.soft, color: ALARM_LEVEL_META[a.alarmLevel]?.color }">
                {{ ALARM_LEVEL_META[a.alarmLevel]?.label || a.alarmLevel }}
              </span>
            </td>
            <td class="mono">{{ a.deviceCode || "-" }}</td>
            <td class="mono">{{ a.varName || "-" }}</td>
            <td class="msg">{{ a.alarmMessage || "-" }}</td>
            <td>{{ ALARM_TYPE_TEXT[a.alarmType || ""] || a.alarmType || "-" }}</td>
            <td class="mono">{{ a.snapshotValue ?? "-" }}</td>
            <td class="mono">{{ fmtTime(a.createTime) }}</td>
            <td class="ops">
              <button class="op" title="详情" @click="openDetail(a)"><Eye :size="13" /></button>
              <button class="op" title="确认" @click="openAck(a)"><CheckCheck :size="13" /></button>
              <button class="op" title="静默" @click="onShelve(a)"><BellOff :size="13" /></button>
              <button class="op op-danger" title="关闭" @click="onClose(a)"><CircleX :size="13" /></button>
            </td>
          </tr>
          <tr v-if="!active.length">
            <td colspan="10" class="empty-cell">
              <div class="empty-box">
                <Bell :size="30" />
                <p>当前没有活动告警，一切正常</p>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- 历史告警 -->
    <div class="card">
      <div class="panel-head">
        <AlertTriangle :size="16" class="ic-hist" /><span>告警历史</span>
        <span class="panel-sub">共 {{ total }} 条</span>
      </div>
      <table class="tbl">
        <thead>
          <tr>
            <th>#</th>
            <th>等级</th>
            <th>状态</th>
            <th>设备</th>
            <th>变量</th>
            <th>消息</th>
            <th>快照值</th>
            <th>确认人</th>
            <th>发生时间</th>
            <th>确认时间</th>
            <th>恢复时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in history" :key="a.id">
            <td class="mono">{{ a.id }}</td>
            <td>
              <span class="lv" :style="{ background: ALARM_LEVEL_META[a.alarmLevel]?.soft, color: ALARM_LEVEL_META[a.alarmLevel]?.color }">
                {{ ALARM_LEVEL_META[a.alarmLevel]?.label || a.alarmLevel }}
              </span>
            </td>
            <td><span class="badge" :class="ALARM_STATUS_META[a.alarmStatus]?.cls || 'badge-muted'">{{ ALARM_STATUS_META[a.alarmStatus]?.label || a.alarmStatus }}</span></td>
            <td class="mono">{{ a.deviceCode || "-" }}</td>
            <td class="mono">{{ a.varName || "-" }}</td>
            <td class="msg">{{ a.alarmMessage || "-" }}</td>
            <td class="mono">{{ a.snapshotValue ?? "-" }}</td>
            <td class="mono">{{ a.ackBy || "-" }}</td>
            <td class="mono">{{ fmtTime(a.createTime) }}</td>
            <td class="mono">{{ fmtTime(a.ackTime) }}</td>
            <td class="mono">{{ fmtTime(a.recoveredAt) }}</td>
            <td class="ops"><button class="op" title="详情" @click="openDetail(a)"><Eye :size="13" /></button></td>
          </tr>
          <tr v-if="!history.length">
            <td colspan="12" class="empty-cell">
              <div class="empty-box">
                <p>暂无符合条件的告警记录</p>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <button class="btn btn-sm" :disabled="page <= 1" @click="page--">上一页</button>
        <span class="pg mono">第 {{ page }} / {{ totalPages }} 页</span>
        <button class="btn btn-sm" :disabled="page >= totalPages" @click="page++">下一页</button>
        <select v-model.number="size" class="input sel-size">
          <option :value="15">15 条/页</option>
          <option :value="30">30 条/页</option>
          <option :value="50">50 条/页</option>
        </select>
      </div>
    </div>

    <!-- 告警详情抽屉 -->
    <Drawer v-model:open="detailOpen" title="告警详情" :width="560">
      <div v-if="detailAlarm" class="detail">
        <div class="detail-grid">
          <div class="d-field"><span class="d-lbl">告警 ID</span><span class="mono">{{ detailAlarm.id }}</span></div>
          <div class="d-field">
            <span class="d-lbl">等级</span>
            <span class="lv" :style="{ background: ALARM_LEVEL_META[detailAlarm.alarmLevel]?.soft, color: ALARM_LEVEL_META[detailAlarm.alarmLevel]?.color }">
              {{ ALARM_LEVEL_META[detailAlarm.alarmLevel]?.label || detailAlarm.alarmLevel }}
            </span>
          </div>
          <div class="d-field">
            <span class="d-lbl">状态</span>
            <span class="badge" :class="ALARM_STATUS_META[detailAlarm.alarmStatus]?.cls || 'badge-muted'">{{ ALARM_STATUS_META[detailAlarm.alarmStatus]?.label || detailAlarm.alarmStatus }}</span>
          </div>
          <div class="d-field"><span class="d-lbl">类型</span><span>{{ ALARM_TYPE_TEXT[detailAlarm.alarmType || ""] || detailAlarm.alarmType || "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">设备</span><span class="mono">{{ detailAlarm.deviceCode || "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">变量</span><span class="mono">{{ detailAlarm.varName || "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">规则编码</span><span class="mono">{{ detailAlarm.ruleCode || "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">快照值</span><span class="mono">{{ detailAlarm.snapshotValue ?? "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">发生时间</span><span class="mono">{{ fmtTime(detailAlarm.createTime) }}</span></div>
          <div class="d-field"><span class="d-lbl">确认人</span><span class="mono">{{ detailAlarm.ackBy || "-" }}</span></div>
          <div class="d-field"><span class="d-lbl">确认时间</span><span class="mono">{{ fmtTime(detailAlarm.ackTime) }}</span></div>
          <div class="d-field"><span class="d-lbl">恢复时间</span><span class="mono">{{ fmtTime(detailAlarm.recoveredAt) }}</span></div>
        </div>
        <div class="d-block">
          <span class="d-lbl">确认备注</span>
          <div class="d-msg">{{ detailAlarm.ackRemark || "-" }}</div>
        </div>
        <div class="d-block">
          <span class="d-lbl">告警消息（完整）</span>
          <div class="d-msg pre">{{ detailAlarm.alarmMessage || "-" }}</div>
        </div>
      </div>
    </Drawer>

    <!-- 确认抽屉 -->
    <Drawer v-model:open="ackOpen" title="告警确认" :width="480">
      <div class="form-grid">
        <label class="field full">
          <span class="field-lbl">确认人 *</span>
          <input v-model="ackOperator" class="input" placeholder="请输入操作员姓名" />
        </label>
        <label class="field full">
          <span class="field-lbl">确认备注</span>
          <textarea v-model="ackRemark" class="input txt" rows="3" placeholder="处理说明，可空"></textarea>
        </label>
        <div class="ack-info full">
          {{ ackMode === "batch" ? `将批量确认 ${ackIds.length} 条告警` : `将确认告警 #${ackIds[0]}` }}
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="ackOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="ackBusy" @click="submitAck">
          <Save :size="15" /> {{ ackBusy ? "提交中…" : "确认" }}
        </button>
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
.page { display: flex; flex-direction: column; gap: 14px; }

.head { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.stats { display: flex; gap: 10px; }
.stat {
  display: flex; flex-direction: column; gap: 2px; min-width: 92px;
  padding: 8px 14px; border-radius: var(--radius-sm);
  border: 1px solid var(--border); background: var(--surface-2);
}
.stat .num { font-size: 20px; font-weight: 700; font-family: var(--mono); color: var(--text); }
.stat.s-active .num { color: var(--danger); }
.stat.s-now .num { color: var(--warning); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-mid { min-width: 140px; }
.sel-sm { width: 100px; }
.sel-date { width: 170px; }
.sep { color: var(--text-muted); }
.upd { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.spin { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.card { display: flex; flex-direction: column; overflow: hidden; }
.panel-head {
  display: flex; align-items: center; gap: 8px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  font-weight: 600; font-size: 14px; color: var(--text); background: var(--surface-2);
}
.ic-active { color: var(--danger); }
.ic-hist { color: var(--warning); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.tbl { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.tbl th {
  text-align: left; padding: 8px 10px; background: var(--surface-2);
  border-bottom: 1px solid var(--border); color: var(--text-2);
  font-size: 12px; font-weight: 600; white-space: nowrap;
}
.tbl td { padding: 7px 10px; border-bottom: 1px solid var(--border); }
.chk-col { width: 28px; }
.chk-col input, .tbl td input { accent-color: var(--primary); cursor: pointer; }
.msg { max-width: 320px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ops { white-space: nowrap; }
.lv {
  display: inline-block; padding: 2px 9px; border-radius: 999px;
  font-size: 12px; font-weight: 600;
}
.op {
  width: 24px; height: 24px; display: inline-grid; place-items: center;
  border: 1px solid var(--border); border-radius: 6px;
  background: var(--surface); color: var(--text-2); cursor: pointer; transition: all 0.15s;
  margin-right: 3px;
}
.op:hover { border-color: var(--primary); color: var(--primary); }
.op-danger:hover { border-color: var(--danger); color: var(--danger); }

.pager {
  display: flex; align-items: center; gap: 10px; padding: 10px 14px;
  border-top: 1px solid var(--border);
}
.pg { font-size: 12.5px; color: var(--text-muted); }
.sel-size { width: 90px; }
.btn-sm { padding: 4px 10px; font-size: 12.5px; }

.empty-cell { padding: 0; }
.empty-box {
  min-height: 240px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-muted);
  font-size: 13px;
  text-align: center;
}
.empty-box p { margin: 0; }

.form-grid { display: grid; grid-template-columns: 1fr; gap: 12px; }
.field { display: flex; flex-direction: column; gap: 5px; }
.field.full { grid-column: 1 / -1; }
.field-lbl { font-size: 12px; color: var(--text-2); font-weight: 500; }
.txt { resize: vertical; font-family: var(--mono); font-size: 12px; }
.ack-info {
  padding: 9px 12px; border-radius: var(--radius-sm);
  background: var(--info-soft); color: var(--info); font-size: 12.5px;
}
.ack-info.full { grid-column: 1 / -1; }
.detail { display: flex; flex-direction: column; gap: 12px; }
.detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.d-field { display: flex; flex-direction: column; gap: 4px; padding: 8px 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-2); }
.d-field .d-lbl { font-size: 11px; color: var(--text-muted); }
.d-field > span:last-child { font-size: 12.5px; color: var(--text); }
.d-block { display: flex; flex-direction: column; gap: 6px; }
.d-msg { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--surface-2); border: 1px solid var(--border); font-size: 12.5px; line-height: 1.6; color: var(--text); }
.d-msg.pre { white-space: pre-wrap; word-break: break-all; font-family: var(--mono); max-height: 260px; overflow: auto; }
</style>
