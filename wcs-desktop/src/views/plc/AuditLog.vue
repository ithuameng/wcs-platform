<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import { RefreshCw, FileClock, Search } from "lucide-vue-next";
import type { AuditLogItem } from "@/types/plc";
import { AUDIT_OPERATE_TYPES, AUDIT_TARGET_TYPES } from "@/types/plc";
import { getAuditLogs } from "@/api/plc";
import Drawer from "@/components/Drawer.vue";
import ToastHost from "@/components/ToastHost.vue";
import { toast } from "@/composables/useToast";

const OPERATE_TYPE_TEXT: Record<string, string> = {
  SAVE: "保存",
  DELETE: "删除",
  UPDATE: "更新",
  IMPORT: "导入",
  EXPORT: "导出",
  WRITE: "写入",
  WRITE_VAR: "写变量",
  GROUP: "分组",
  CONNECT: "连接",
};
const TARGET_TYPE_TEXT: Record<string, string> = {
  DEVICE: "设备",
  VARIABLE: "变量",
  PRODUCT: "产品",
  RULE: "规则",
  OTHER: "其他",
};

const records = ref<AuditLogItem[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const lastUpdate = ref("--");

const fOperator = ref("");
const fType = ref("");
const fTarget = ref("");
const fStart = ref("");
const fEnd = ref("");

async function fetchList() {
  loading.value = true;
  try {
    const r = await getAuditLogs({
      page: page.value,
      size: size.value,
      operator: fOperator.value.trim() || undefined,
      operateType: fType.value || undefined,
      targetType: fTarget.value || undefined,
      startTime: fStart.value ? new Date(fStart.value).toISOString() : undefined,
      endTime: fEnd.value ? new Date(fEnd.value).toISOString() : undefined,
    });
    records.value = r.records;
    total.value = r.total;
    lastUpdate.value = new Date().toLocaleTimeString();
  } catch (e: any) {
    toast("error", e?.message || "加载审计日志失败");
  } finally {
    loading.value = false;
  }
}

const polling = ref<number>(0);
let timer: any = null;
function startPoll() {
  stopPoll();
  if (polling.value <= 0) return;
  timer = setInterval(fetchList, polling.value * 1000);
}
function stopPoll() {
  if (timer) { clearInterval(timer); timer = null; }
}
onMounted(() => { fetchList(); startPoll(); });
onBeforeUnmount(stopPoll);
watch(polling, () => startPoll());
watch([page, size, fType, fTarget, fStart, fEnd], () => {
  page.value = 1;
  fetchList();
});

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)));

function applySearch() {
  page.value = 1;
  fetchList();
}

function fmtTime(t: any): string {
  if (!t) return "-";
  const d = new Date(t);
  if (isNaN(d.getTime())) return String(t);
  return d.toLocaleString("zh-CN", { hour12: false });
}

// ==================== 详情 ====================
const detailOpen = ref(false);
const detail = ref<AuditLogItem | null>(null);
function openDetail(item: AuditLogItem) {
  detail.value = item;
  detailOpen.value = true;
}
</script>

<template>
  <div class="page">
    <!-- 顶部 -->
    <div class="head card">
      <div class="stats">
        <div class="stat"><span class="num">{{ total }}</span><span class="lbl">记录总数</span></div>
        <div class="stat s-ok"><span class="num">{{ records.filter((r) => r.success !== 0).length }}</span><span class="lbl">当前页成功</span></div>
        <div class="stat s-fail"><span class="num">{{ records.filter((r) => r.success === 0).length }}</span><span class="lbl">当前页失败</span></div>
      </div>
      <div class="filters">
        <input v-model="fOperator" class="input sel-mid" placeholder="操作人" @keyup.enter="applySearch" />
        <select v-model="fType" class="input sel-sm">
          <option value="">全部操作</option>
          <option v-for="t in AUDIT_OPERATE_TYPES" :key="t" :value="t">{{ OPERATE_TYPE_TEXT[t] || t }}</option>
        </select>
        <select v-model="fTarget" class="input sel-sm">
          <option value="">全部对象</option>
          <option v-for="t in AUDIT_TARGET_TYPES" :key="t" :value="t">{{ TARGET_TYPE_TEXT[t] || t }}</option>
        </select>
        <input v-model="fStart" type="datetime-local" class="input sel-date" title="开始时间" />
        <span class="sep">~</span>
        <input v-model="fEnd" type="datetime-local" class="input sel-date" title="结束时间" />
        <select v-model.number="polling" class="input sel-sm">
          <option :value="0">不自动刷新</option>
          <option :value="10">10s 刷新</option>
        </select>
        <button class="btn btn-primary" @click="applySearch"><Search :size="15" /> 查询</button>
        <button class="btn" :disabled="loading" @click="fetchList">
          <RefreshCw :size="15" :class="{ spin: loading }" /> 刷新
        </button>
        <span class="upd mono">{{ lastUpdate }}</span>
      </div>
    </div>

    <!-- 表格 -->
    <div class="card">
      <div class="panel-head">
        <FileClock :size="16" class="ic-audit" /><span>审计日志</span>
        <span class="panel-sub">点击行查看详情</span>
      </div>
      <table class="tbl">
        <thead>
          <tr>
            <th>#</th>
            <th>时间</th>
            <th>操作人</th>
            <th>操作</th>
            <th>对象</th>
            <th>描述</th>
            <th>结果</th>
            <th>耗时</th>
            <th>来源 IP</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="it in records" :key="it.id" class="row-click" @click="openDetail(it)">
            <td class="mono">{{ it.id }}</td>
            <td class="mono">{{ fmtTime(it.createTime) }}</td>
            <td class="mono">{{ it.operator || "-" }}</td>
            <td>
              <span class="badge badge-info">{{ OPERATE_TYPE_TEXT[it.operateType || ""] || it.operateType || "-" }}</span>
            </td>
            <td><span class="badge badge-muted">{{ TARGET_TYPE_TEXT[it.targetType || ""] || it.targetType || "-" }}</span></td>
            <td class="msg">{{ it.description || "-" }}</td>
            <td>
              <span class="badge" :class="it.success === 0 ? 'badge-danger' : 'badge-success'">
                {{ it.success === 0 ? "失败" : "成功" }}
              </span>
            </td>
            <td class="mono">{{ it.durationMs != null ? `${it.durationMs}ms` : "-" }}</td>
            <td class="mono">{{ it.clientIp || "-" }}</td>
          </tr>
          <tr v-if="!records.length && !loading">
            <td colspan="9" class="empty-mini"><p>暂无审计日志</p></td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <button class="btn btn-sm" :disabled="page <= 1" @click="page--">上一页</button>
        <span class="pg mono">第 {{ page }} / {{ totalPages }} 页 · 共 {{ total }} 条</span>
        <button class="btn btn-sm" :disabled="page >= totalPages" @click="page++">下一页</button>
        <select v-model.number="size" class="input sel-size">
          <option :value="20">20 条/页</option>
          <option :value="50">50 条/页</option>
          <option :value="100">100 条/页</option>
        </select>
      </div>
    </div>

    <!-- 详情抽屉 -->
    <Drawer v-model:open="detailOpen" title="审计日志详情" :width="620">
      <template v-if="detail">
        <div class="d-head">
          <span class="badge" :class="detail.success === 0 ? 'badge-danger' : 'badge-success'">
            {{ detail.success === 0 ? "失败" : "成功" }}
          </span>
          <span class="mono code">#{{ detail.id }}</span>
          <span class="d-time mono">{{ fmtTime(detail.createTime) }}</span>
        </div>
        <div class="kv">
          <div class="kv-row"><span class="kv-lbl">操作人</span><span class="kv-val mono">{{ detail.operator || "-" }}</span></div>
          <div class="kv-row"><span class="kv-lbl">操作类型</span><span class="kv-val">{{ OPERATE_TYPE_TEXT[detail.operateType || ""] || detail.operateType || "-" }}</span></div>
          <div class="kv-row"><span class="kv-lbl">操作对象</span><span class="kv-val">{{ TARGET_TYPE_TEXT[detail.targetType || ""] || detail.targetType || "-" }}</span></div>
          <div class="kv-row"><span class="kv-lbl">描述</span><span class="kv-val">{{ detail.description || "-" }}</span></div>
          <div class="kv-row"><span class="kv-lbl">耗时</span><span class="kv-val mono">{{ detail.durationMs != null ? `${detail.durationMs}ms` : "-" }}</span></div>
          <div class="kv-row"><span class="kv-lbl">来源 IP</span><span class="kv-val mono">{{ detail.clientIp || "-" }}</span></div>
        </div>
        <div class="blk">
          <div class="blk-lbl">请求参数</div>
          <pre class="pre mono">{{ detail.requestParams || "(空)" }}</pre>
        </div>
        <div class="blk">
          <div class="blk-lbl">执行后数据</div>
          <pre class="pre mono">{{ detail.afterData || "(空)" }}</pre>
        </div>
        <div class="blk" v-if="detail.success === 0">
          <div class="blk-lbl">错误信息</div>
          <pre class="pre pre-err mono">{{ detail.errorMessage || "(无)" }}</pre>
        </div>
      </template>
      <template #footer>
        <button class="btn btn-primary" @click="detailOpen = false">关闭</button>
      </template>
    </Drawer>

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
.stat.s-ok .num { color: var(--success); }
.stat.s-fail .num { color: var(--danger); }
.stat .lbl { font-size: 12px; color: var(--text-2); }
.filters { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.sel-mid { min-width: 120px; }
.sel-sm { width: 110px; }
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
.ic-audit { color: var(--info); }
.panel-sub { margin-left: auto; font-size: 12px; font-weight: 500; color: var(--text-muted); }

.tbl { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.tbl th {
  text-align: left; padding: 8px 10px; background: var(--surface-2);
  border-bottom: 1px solid var(--border); color: var(--text-2);
  font-size: 12px; font-weight: 600; white-space: nowrap;
}
.tbl td { padding: 7px 10px; border-bottom: 1px solid var(--border); }
.row-click { cursor: pointer; }
.row-click:hover { background: var(--surface-2); }
.msg { max-width: 360px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.pager {
  display: flex; align-items: center; gap: 10px; padding: 10px 14px;
  border-top: 1px solid var(--border);
}
.pg { font-size: 12.5px; color: var(--text-muted); }
.sel-size { width: 90px; }
.btn-sm { padding: 4px 10px; font-size: 12.5px; }

.empty-mini { color: var(--text-muted); font-size: 13px; padding: 26px 0; text-align: center; }
.empty-mini p { margin: 0; }

.d-head { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; }
.code { font-weight: 700; }
.d-time { margin-left: auto; font-size: 12px; color: var(--text-muted); }
.kv { border: 1px solid var(--border); border-radius: var(--radius-sm); overflow: hidden; margin-bottom: 14px; }
.kv-row { display: flex; border-bottom: 1px solid var(--border); }
.kv-row:last-child { border-bottom: none; }
.kv-lbl { width: 100px; flex-shrink: 0; padding: 8px 12px; background: var(--surface-2); font-size: 12px; color: var(--text-muted); }
.kv-val { padding: 8px 12px; font-size: 13px; color: var(--text); }
.blk { margin-bottom: 14px; }
.blk-lbl { font-size: 12px; color: var(--text-muted); margin-bottom: 6px; }
.pre {
  background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius-sm);
  padding: 10px; font-size: 12px; overflow-x: auto; margin: 0;
  max-height: 220px; overflow-y: auto; white-space: pre-wrap; word-break: break-all;
}
.pre-err { border-color: var(--danger-soft); color: var(--danger); }
</style>
