<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { Box, ListChecks, MoveRight } from "lucide-vue-next";
import { traceWait, type Issue, type Wait } from "./blocking";
import { labels, resource } from "./format";

const props = defineProps<{ issue: Issue; focus: Wait }>();
const emit = defineEmits<{ pick: [wait: Wait] }>();
const viewport = ref<HTMLElement>();
const trace = computed(() => traceWait(props.issue, props.focus));
const shown = computed(() => trace.value.path.slice(0, 20));
const more = computed(() => trace.value.path[shown.value.length]);
const loopAt = computed(() => more.value ? -1 : trace.value.loopAt);
const last = computed(() => shown.value[shown.value.length - 1]);
const count = computed(() => shown.value.length + Number(loopAt.value < 0));
const holderStatus = computed(() => {
  const steps = props.issue.holder?.steps;
  if (!steps) return labels[props.issue.kind];
  if (steps.some(s => s.status === "FAILED" || s.status === "SUSPENDED")) return "持锁中 · 有异常";
  return steps.some(s => s.status === "EXECUTING") ? "持锁中 · 执行中" : "持锁任务";
});
watch(() => props.focus.step.stepId, () => viewport.value?.scrollTo(0, 0), { flush: "post" });
</script>

<template>
  <div ref="viewport" class="viewport" aria-label="等待路径，箭头指向持锁方或等待条件">
    <div class="track" :class="{ dense: count > 3, compact: count >= 5, loop: loopAt >= 0 }"
         :style="{ '--count': count, '--entry': loopAt + 1 }">
      <div v-for="(w, index) in shown" :key="w.step.stepId" class="stop"
           :class="{ cycle: loopAt >= 0 && index >= loopAt }">
        <button class="node" :class="{ selected: index === 0 }" @click="emit('pick', w)"
                :title="`从 ${w.taskNo} 第 ${w.step.stepNo} 步开始追溯`">
          <strong class="mono">{{ w.taskNo }}</strong>
          <span><ListChecks :size="13" /> {{ w.taskType }} · 第 {{ w.step.stepNo }} 步</span>
        </button>
        <div v-if="index < count - 1" class="link">
          <span class="mono" :title="resource(w)">{{ w.owner ? resource(w) : '等待条件' }}</span>
        </div>
      </div>
      <div v-if="loopAt >= 0" class="return cycle">
        <span class="mono" :title="resource(last)">{{ resource(last) }}</span>
      </div>
      <button v-else-if="more" class="node continuation" @click="emit('pick', more)">
        继续追溯 <MoveRight :size="16" />
      </button>
      <div v-else class="node endpoint">
        <strong class="mono" :title="last.owner || resource(last)">{{ last.owner || last.step.dispatchBlock?.resource || '门禁' }}</strong>
        <span><Box :size="13" /> {{ holderStatus || '待复核' }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.viewport {
  container-type: inline-size;
  overflow-x: auto;
  background-color: var(--surface-2);
  background-image: radial-gradient(color-mix(in srgb, var(--border-strong) 75%, transparent) .8px, transparent 1px);
  background-size: 14px 14px;
  border-block: 1px solid var(--border);
}
.track {
  --width: 154px;
  --gap: 112px;
  --tone: var(--primary-600);
  display: grid;
  width: max-content;
  grid-template-columns: repeat(var(--count), var(--width));
  column-gap: var(--gap);
  margin: auto;
  padding: 24px 16px;
}
.track.dense { --width: 124px; --gap: 88px; }
.track.compact { --width: 104px; --gap: 68px; }
.compact .node { padding-inline: 7px; }
.compact .node strong { font-size: 13px; }
.compact .link span { padding-inline: 2px; }
.cycle { --tone: var(--danger); }
.stop { position: relative; display: flex; min-width: 0; }
.node {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: flex-start;
  gap: 4px;
  width: 100%;
  min-height: 62px;
  color: var(--text);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
  padding: 8px 12px;
  border: 1px solid color-mix(in srgb, var(--tone) 50%, var(--border));
  border-radius: 8px;
  font: inherit;
  text-align: left;
}
.node strong { font-size: 14px; line-height: 1.3; overflow-wrap: anywhere; }
.node span { display: flex; align-items: center; gap: 5px; font-size: 11.5px; color: var(--text-2); }
.node span svg { flex: none; color: var(--tone); }
button.node { cursor: pointer; }
.node.selected, button.node:hover { border-color: var(--tone); box-shadow: 0 0 0 3px color-mix(in srgb, var(--tone) 12%, transparent); }
.node.selected strong { color: var(--tone); }
.endpoint { --tone: var(--warning); }
.continuation { align-items: center; color: var(--tone); }
.link { position: absolute; left: 100%; width: var(--gap); top: 50%; border-top: 1.5px solid var(--tone); }
.return {
  position: relative;
  grid-row: 2;
  grid-column: var(--entry) / -1;
  margin: 0 calc(var(--width) / 2) 8px;
  height: 30px;
  border: 1.5px solid var(--tone);
  border-top: none;
  border-radius: 0 0 14px 14px;
}
.link::after,.return::before {
  content: "";
  position: absolute;
  width: 0;
  height: 0;
  border: 4px solid transparent;
  border-left: 7px solid var(--tone);
  border-right: 0;
  right: 0;
  top: -4.5px;
}
.return::before { transform: rotate(-90deg); left: -4.5px; right: auto; top: 0; }
.link span,.return span {
  position: absolute;
  left: 50%;
  transform: translateX(-50%);
  bottom: 5px;
  color: var(--tone);
  font-size: 11.5px;
  font-weight: 600;
  background: var(--surface-2);
  max-width: 95%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 0 6px;
}
.return span { bottom: -9px; }
@container (max-width: 826px) {
  .track { --width: 125px; --gap: 86px; }
  .track.dense { --width: 90px; --gap: 48px; }
  .node { padding-inline: 7px; }
}
@container (max-width: 640px) {
  .track, .track.dense {
    width: 100%; padding: 16px 12px; grid-template-columns: minmax(0, 1fr);
    grid-template-rows: repeat(var(--count), auto); gap: 30px 0;
  }
  .track.loop { grid-template-columns: minmax(0, 1fr) 88px; }
  .stop, .endpoint, .continuation { grid-column: 1; }
  .node { padding: 8px; min-height: 42px; flex-direction: row; justify-content: space-between; align-items: center; flex-wrap: wrap; }
  .node strong { font-size: 13px; }
  .link { top: 100%; left: 35%; height: 30px; width: 60%; border: none; border-left: 1px solid var(--tone); }
  .link::after { top: auto; right: auto; bottom: 0; left: -4px; transform: rotate(90deg); }
  .link span { left: 6px; transform: none; }
  .return {
    grid-column: 2; grid-row: var(--entry) / -1; width: 42px; height: auto; margin: 20px 0;
    border: 1px solid var(--tone); border-left: none; border-radius: 0 10px 10px 0;
  }
  .return::before { left: 0; top: -4.5px; transform: rotate(180deg); }
  .return span { max-width: 84px; left: 100%; top: 50%; bottom: auto; transform: translate(-50%, -50%); }
}
</style>
