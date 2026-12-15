<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import {
  Activity, ArrowUpRight, Check, CheckCircle2, CircleHelp, ClipboardCopy,
  FileWarning, GitFork, LockKeyhole, Pause, Play, RefreshCw,
  ScanLine, Search, ShieldCheck, Timer, TriangleAlert, WifiOff,
} from "lucide-vue-next";
import Pagination from "@/components/Pagination.vue";
import { useClientPaging } from "@/composables/useClientPaging";
import { useCopy } from "@/composables/useCopy";
import BlockingPath from "./BlockingPath.vue";
import { analyzeBlocking, type Issue, type MonitorTask, type Wait } from "./blocking";
import { advice, clock, diagnosisText, duration, labels, resource } from "./format";

type Snapshot = { tasks: MonitorTask[]; generatedAt: number };
const props = defineProps<Snapshot & {
  initialStepId?: string;
  offline?: boolean;
}>();
const emit = defineEmits<{ locate: [taskNo: string] }>();
const frozen = shallowRef<Snapshot>();
const snapshot = computed(() => frozen.value ?? props);
const now = computed(() => snapshot.value.generatedAt);
const mode = computed(() => props.offline ? "离线快照" : frozen.value ? "已定格" : "监控快照");
function freeze() {
  frozen.value = frozen.value ? undefined : { tasks: props.tasks, generatedAt: props.generatedAt };
}

const icons = {
  CYCLE: RefreshCw, DEVICE_OFFLINE: WifiOff, TASK_LOCK: LockKeyhole, BUSINESS_LOCK: LockKeyhole,
  STATE_MISMATCH: ScanLine, OPEN_EXCEPTION: FileWarning, GUARD: ShieldCheck,
  UNCONFIRMED: CircleHelp, OUTSIDE: TriangleAlert, UNKNOWN: CircleHelp,
};
const report = computed(() => analyzeBlocking(snapshot.value.tasks));
const search = ref("");
const selectedId = ref("");
const stepId = ref(props.initialStepId ?? "");
const term = computed(() => search.value.trim().toLowerCase());
function matches(w: Wait) {
  return [w.taskNo, w.step.stepId, w.owner, w.step.from, w.step.to, w.step.assignedAgvId, resource(w)]
    .some(text => text?.toLowerCase().includes(term.value));
}
function hasRow(issue: Issue, test: (w: Wait) => boolean) {
  return issue.direct.some(test) || issue.indirect.some(test);
}
const groups = computed(() => !term.value ? report.value.issues : report.value.issues.filter(g =>
  labels[g.kind]?.includes(term.value) || hasRow(g, matches)));
const current = computed(() => groups.value.find(g => g.id === selectedId.value) ??
  (stepId.value ? groups.value.find(g => hasRow(g, w => w.step.stepId === stepId.value)) : undefined) ?? groups.value[0]);
const rows = computed(() => current.value ? [...current.value.direct, ...current.value.indirect] : []);
const focus = computed(() => rows.value.find(w => w.step.stepId === stepId.value) ??
  rows.value.find(matches) ?? rows.value[0]);
const directCount = computed(() => new Set(current.value?.direct.map(w => w.taskNo)).size);
const { page, pageSize, paged, total } = useClientPaging(rows, 8);
const { page: groupPage, pageSize: groupSize, paged: pageGroups } = useClientPaging(groups, 30);
watch(term, () => { stepId.value = ""; selectedId.value = ""; });
watch(() => current.value?.id, () => {
  groupPage.value = Math.max(1, Math.floor(groups.value.indexOf(current.value) / groupSize.value) + 1);
}, { immediate: true });
watch(() => focus.value?.step.stepId, () => {
  page.value = Math.max(1, Math.floor(rows.value.indexOf(focus.value) / pageSize.value) + 1);
}, { immediate: true });
function pickGroup(g: Issue) {
  selectedId.value = g.id;
  stepId.value = "";
}
function pickWait(w: Wait) {
  selectedId.value = current.value.id;
  stepId.value = w.step.stepId;
}
function summary(g: Issue) {
  if (g.kind === "CYCLE") return g.direct.map(resource).join(" · ");
  return g.direct[0].owner || g.direct[0].step.dispatchBlock?.resource || g.direct[0].taskNo;
}
const { copy, copied, lastText } = useCopy();
const text = computed(() => current.value ? diagnosisText(current.value, now.value, mode.value) : "");
</script>

<template>
  <div class="diagnostics">
    <header class="toolbar">
      <div class="source" :class="{ stale: offline || frozen }">
        <component :is="offline ? WifiOff : frozen ? Pause : Activity" :size="15" />
        {{ mode }} <span class="mono">{{ clock(now) }}</span>
      </div>
      <div class="tools">
        <button class="btn" :disabled="!now" @click="freeze">
          <component :is="frozen ? Play : Pause" :size="13" /> {{ frozen ? '跟随监控' : '定格快照' }}
        </button>
        <button class="btn" :disabled="!current" @click="copy(text)">
          <template v-if="copied && lastText === text"><Check :size="14" /> 已复制</template>
          <template v-else><ClipboardCopy :size="14" /> 复制诊断</template>
        </button>
      </div>
    </header>
    <div v-if="offline" class="notice" role="status">
      <WifiOff :size="14" /> {{ now ? '监控连接已断开，当前为上次采集的快照。' : '监控连接已断开，尚无可用快照。' }}
    </div>
    <div v-if="now" class="metrics">
      <div><span>阻塞任务</span><strong>{{ report.taskCount }}</strong><small>共 {{ report.stepCount }} 步</small></div>
      <div><span>阻塞原因分组</span><strong>{{ report.issues.length }}</strong></div>
      <div :class="{ danger: report.cycleCount }"><span>循环等待</span><strong>{{ report.cycleCount }}</strong><small>组</small></div>
      <div><span>最长观测时长</span><strong>{{ duration(now, report.oldest) }}</strong></div>
    </div>
    <div v-if="!now || !report.stepCount" class="blank">
      <component :is="!now ? Activity : CheckCircle2" :size="32" />
      <b>{{ !now ? '等待任务快照' : '当前没有被门禁阻塞的任务' }}</b>
      <span>任务进入已阻塞状态后，可在这里查看等待路径和关联任务。</span>
    </div>
    <div v-else class="workspace">
      <aside>
        <label class="search"><Search :size="14" /><input v-model="search" class="input" type="search" placeholder="任务号 / 库位 / 设备" aria-label="搜索阻塞原因" /></label>
        <div class="list">
          <button v-for="g in pageGroups" :key="g.id" class="group" :class="{ cycle: g.kind === 'CYCLE' }"
                  :aria-pressed="current?.id === g.id" @click="pickGroup(g)">
            <component :is="icons[g.kind] || CircleHelp" :size="16" />
            <b>{{ labels[g.kind] || '待门禁复查' }}</b><span>{{ g.taskCount }} 单</span>
            <small class="mono" :title="summary(g)">{{ summary(g) }}</small>
          </button>
        </div>
        <Pagination v-model:page="groupPage" v-model:page-size="groupSize" :total="groups.length"
                    :show-total="false" :show-size-changer="false" hide-on-single-page />
      </aside>
      <div v-if="!current || !focus" class="blank"><Search :size="26" />没有匹配的阻塞记录<button class="btn" @click="search = ''">清空搜索</button></div>
      <main v-else>
        <div class="heading">
          <b><GitFork :size="16" /> 等待路径</b>
          <span class="badge" :class="current.kind === 'CYCLE' ? 'badge-danger' : 'badge-warning'">{{ labels[current.kind] || '待门禁复查' }}</span>
          <span v-if="current.taskCount > directCount">
            {{ directCount }} 单{{ current.kind === 'CYCLE' ? '在环内' : '直接受阻' }}，另有 {{ current.taskCount - directCount }} 单受影响
          </span>
          <span class="legend">箭头指向持锁方或等待条件</span>
        </div>
        <BlockingPath :issue="current" :focus="focus" @pick="pickWait" />
        <div class="evidence">
          <div><b>门禁记录</b><span>{{ focus.step.failReason || '暂无记录' }}</span>
            <small><Timer :size="13" /> {{ clock(focus.step.dispatchBlock?.checkedAt) }}</small>
          </div>
          <div><b>核查建议</b><span>{{ advice(current) }}</span></div>
        </div>
        <div class="heading rows-head">
          <b>关联任务</b><span>{{ current.taskCount }} 单 · {{ total }} 个阻塞步骤</span>
          <button class="btn" :disabled="offline" @click="emit('locate', focus.taskNo)">
            定位所选任务 <ArrowUpRight :size="13" />
          </button>
        </div>
        <div class="table-wrap">
          <div class="row columns"><span>关系</span><span>等待任务</span><span>步骤</span><span>等待资源</span><span>持锁任务</span><span>已观测时长</span></div>
          <button v-for="(w, i) in paged" :key="w.step.stepId" class="row wait"
                  :aria-pressed="focus.step.stepId === w.step.stepId" @click="pickWait(w)">
            <span v-if="(page - 1) * pageSize + i >= current.direct.length" class="secondary">间接</span>
            <span v-else-if="current.kind === 'CYCLE'" class="danger">环内</span>
            <span v-else>直接</span>
            <b class="mono" :title="w.taskNo">{{ w.taskNo }}</b>
            <span>#{{ w.step.stepNo }}<template v-if="w.step.parallelGroup"> · 支{{ (w.step.branchNo ?? 0) + 1 }}</template></span>
            <span class="mono" :title="resource(w)">{{ resource(w) }}</span>
            <span class="mono" :title="w.owner">{{ w.owner || '—' }}</span>
            <span class="mono">{{ duration(now, w.step.dispatchBlock?.since) }}</span>
          </button>
        </div>
        <Pagination v-model:page="page" v-model:page-size="pageSize" :total="total" :show-size-changer="false" hide-on-single-page />
      </main>
    </div>
    <footer>按任务去重，同一任务可关联多个原因。时长从本次连续阻塞首次被观测时算起，服务重启后重新计时。</footer>
  </div>
</template>

<style scoped>
.diagnostics { color: var(--text); font-size: 13px; min-width: 0; }
button { font-family: inherit; cursor: pointer; }
button:disabled { cursor: not-allowed; }
.toolbar, .tools, .heading, .heading b, .source, .notice, .evidence small {
  display: flex; align-items: center; gap: 7px;
}
.toolbar, .tools, .heading { flex-wrap: wrap; }
.toolbar { gap: 10px 18px; margin-bottom: 14px; }
.tools, .legend, .rows-head button { margin-left: auto; }
.source { color: var(--success); font-weight: 600; white-space: nowrap; }
.source.stale, .notice { color: var(--warning); }
.source .mono { margin-left: 2px; color: var(--text-2); font-weight: 400; }
.notice { padding: 8px; margin-bottom: 10px; background: var(--warning-soft); }
.metrics, .workspace { display: grid; border: 1px solid var(--border); border-radius: 9px; overflow: hidden; }
.metrics { grid-template-columns: repeat(4, 1fr); margin-bottom: 14px; padding: 12px 0; background: var(--surface-2); }
.metrics div { padding: 0 18px; display: flex; align-items: baseline; gap: 4px 9px; flex-wrap: wrap; }
.metrics div + div { border-left: 1px solid var(--border); }
.metrics span { width: 100%; color: var(--text-2); font-size: 12px; }
.metrics strong { font: 600 23px/1.2 var(--mono); letter-spacing: -.6px; }
.metrics small { color: var(--text-2); font-size: 12px; }
.danger { color: var(--danger); }
.workspace { grid-template-columns: 248px minmax(0, 1fr); }
aside { min-width: 0; padding: 12px; border-right: 1px solid var(--border); background: var(--surface-2); }
.search { display: flex; position: relative; align-items: center; margin-bottom: 12px; }
.search svg { position: absolute; left: 9px; color: var(--text-2); }
.search input { width: 100%; padding-left: 30px; }
.list { display: grid; grid-template-columns: minmax(0, 1fr); gap: 5px; max-height: 450px; overflow-y: auto; }
.group {
  --tone: var(--primary-600); --tint: var(--primary-soft);
  display: grid; grid-template-columns: auto 1fr auto; gap: 4px 8px;
  align-items: center; text-align: left; min-width: 0;
  color: var(--text); background: transparent; padding: 11px 10px;
  border: 1px solid transparent; border-radius: 7px; font-size: 13px;
}
.group.cycle { --tone: var(--danger); --tint: var(--danger-soft); }
.group svg { color: var(--tone); }
.group span, .group small { color: var(--text-2); font-size: 12px; }
.group small { grid-column: 2/-1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.group:hover, .wait:hover { background: var(--surface-3); }
.group[aria-pressed=true] { background: var(--tint); border-color: color-mix(in srgb, var(--tone) 35%, transparent); }
.group[aria-pressed=true] b, .group[aria-pressed=true] span { color: var(--tone); }
.heading { min-height: 44px; padding: 9px 16px; color: var(--text-2); font-size: 12px; gap: 9px; }
.heading b { color: var(--text); font-size: 13px; }
.heading b svg { color: var(--primary-600); }
.evidence { padding: 13px 16px; font-size: 12.5px; border-bottom: 1px solid var(--border); }
.evidence div { display: flex; gap: 10px; align-items: baseline; }
.evidence div + div { margin-top: 7px; }
.evidence b { flex-shrink: 0; font-weight: 500; color: var(--text-2); }
.evidence span { overflow-wrap: anywhere; }
.evidence small { margin-left: auto; font: 12px var(--mono); color: var(--text-2); gap: 4px; white-space: nowrap; }
.table-wrap { container-type: inline-size; overflow-x: auto; padding-bottom: 8px; }
.pagination { max-width: 100%; padding: 6px; overflow-x: auto; }
.row {
  width: 100%; min-width: 590px; display: grid; grid-template-columns: 48px 1.15fr .64fr 1fr 1.15fr 86px;
  padding: 9px 16px; gap: 8px; align-items: center; color: var(--text); border: 0; text-align: left;
  border-top: 1px solid var(--border); background: transparent; font-size: 12.5px;
}
.columns { background: var(--surface-2); color: var(--text-2); font-size: 12px; padding-block: 7px; }
.row > * { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.row > :last-child { text-align: right; }
.wait[aria-pressed=true] { background: var(--primary-soft); box-shadow: inset 3px 0 var(--primary); }
.wait[aria-pressed=true] b { color: var(--primary-600); }
.secondary, footer, .blank { color: var(--text-2); }
@container (max-width: 590px) {
  .columns { display: none; }
  .wait { min-width: 0; padding-inline: 10px; grid-template-columns: 32px 1fr .62fr 65px; gap: 4px; font-size: 12px; }
  .wait > :last-child { grid-area: 1/4; }
  .wait > :nth-child(4) { grid-column: 1/3; }
  .wait > :nth-child(5) { grid-column: 3/5; }
  .wait > :nth-child(4)::before { content: '等待 '; font-family: var(--font); color: var(--text-2); }
  .wait > :nth-child(5)::before { content: '持锁 '; font-family: var(--font); color: var(--text-2); }
}
footer { font-size: 11.5px; margin-top: 10px; }
.blank { display: flex; align-items: center; justify-content: center; flex-direction: column; text-align: center; padding: 54px 22px; gap: 12px; }
.blank svg { color: var(--primary-600); }
.blank b { font-size: 15px; color: var(--text); }
@media (max-width: 1050px) {
  .workspace { grid-template-columns: 212px minmax(0, 1fr); }
  .group { padding: 9px 6px; }
  aside { padding: 9px; }
}
@media (max-width: 880px) {
  .workspace { grid-template-columns: minmax(0, 1fr); }
  aside { border-bottom: 1px solid var(--border); border-right: 0; }
  .list { display: flex; overflow-x: auto; }
  .group { flex: 0 0 190px; }
  .tools { margin-left: 0; }
  .metrics div { padding: 0 10px; }
  .evidence div { display: grid; grid-template-columns: auto 1fr; gap: 5px 8px; }
  .evidence small { grid-column: 2; margin-left: 0; }
}
@media (max-width: 560px) {
  .metrics { grid-template-columns: repeat(2, 1fr); row-gap: 14px; }
  .metrics strong { font-size: 19px; }
  .tools .btn { padding-inline: 7px; }
  .heading { gap: 6px; }
  .legend { margin-left: 0; }
}
</style>
