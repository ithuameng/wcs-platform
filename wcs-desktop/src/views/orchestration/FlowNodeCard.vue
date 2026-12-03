<script setup lang="ts">
import { computed } from "vue";
import { Handle, Position } from "@vue-flow/core";
import { describeCondition, getNodeType } from "./nodeCatalog";

interface NodeData {
  nodeType: string;
  label: string;
  params: Record<string, any>;
  invalid?: boolean;
  invalidMsg?: string;
}

const props = defineProps<{
  id: string;
  data: NodeData;
  selected?: boolean;
}>();

const schema = computed(() => getNodeType(props.data.nodeType));
const tone = computed(() => schema.value?.tone ?? "var(--text-muted)");
const hasTarget = computed(() => props.data.nodeType !== "START");
const hasSource = computed(() => props.data.nodeType !== "END");
const isGuard = computed(() => props.data.nodeType === "GUARD" || props.data.nodeType === "RUNTIME_GUARD");

const subtitle = computed(() => {
  const t = props.data.nodeType;
  if (t === "GUARD" || t === "RUNTIME_GUARD") return describeCondition(props.data.params?.condition);
  if (t === "VEHICLE_MOVE") {
    const from = props.data.params?.fromPosition || "?";
    const to = props.data.params?.toPosition || "?";
    return `${from} → ${to}`;
  }
  if (t === "SIGNAL_WAIT") {
    const d = props.data.params?.device || "?";
    const tag = props.data.params?.tag || "?";
    return `${d}.${tag} = ${props.data.params?.expect ?? "?"}`;
  }
  if (t === "SIGNAL_WRITE") {
    const d = props.data.params?.device || "?";
    const tag = props.data.params?.tag || "?";
    return `${d}.${tag} ← ${props.data.params?.value ?? "?"}`;
  }
  if (t === "CONVEYOR_MOVE") {
    const d = props.data.params?.device || "?";
    const start = props.data.params?.startTag || "?";
    const done = props.data.params?.doneTag || "?";
    return `${d}：启动 ${start} → 到位 ${done}`;
  }
  if (t === "DEVICE_MOVE") {
    const d = props.data.params?.device || "?";
    const cmd = props.data.params?.command || "?";
    return `${d}：${cmd} → 等回调`;
  }
  if (t === "TARGET_SEARCH") {
    const zone = props.data.params?.zoneType || "?";
    return `搜索 ${zone} · ${props.data.params?.expectState || "?"}`;
  }
  return schema.value?.desc ?? "";
});

const vehicleClass = computed(() =>
  props.data.nodeType === "VEHICLE_MOVE"
    ? props.data.params?.vehicleClass || ""
    : "",
);
</script>

<template>
  <div
    class="fn"
    :class="{ 'is-selected': selected, 'is-invalid': data.invalid }"
    :style="{ '--tone': tone }"
  >
    <Handle v-if="hasTarget" type="target" :position="Position.Top" />

    <div class="fn-head">
      <span class="fn-icon">
        <component :is="schema?.icon" :size="14" />
      </span>
      <span class="fn-title">{{ data.label }}</span>
    </div>

    <div class="fn-sub">{{ subtitle }}</div>

    <div class="fn-foot">
      <span class="fn-kind">{{ schema?.displayName }}</span>
      <span v-if="vehicleClass" class="fn-veh">{{ vehicleClass }}</span>
    </div>

    <div v-if="data.invalid && data.invalidMsg" class="fn-err">
      {{ data.invalidMsg }}
    </div>

    <template v-if="isGuard">
      <Handle id="pass" type="source" :position="Position.Bottom" />
      <Handle id="fail" type="source" :position="Position.Right" />
      <span class="fn-hint fn-hint-pass">满足</span>
      <span class="fn-hint fn-hint-fail">不满足</span>
    </template>
    <Handle v-else-if="hasSource" type="source" :position="Position.Bottom" />
  </div>
</template>

<style scoped>
.fn {
  position: relative;
  min-width: 196px;
  max-width: 240px;
  padding: 10px 12px 9px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--surface);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.24);
  border-left: 3px solid var(--tone);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
  font-size: 12px;
}

.fn.is-selected {
  border-color: var(--primary);
  border-left-color: var(--tone);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--primary) 35%, transparent),
    0 4px 12px rgba(0, 0, 0, 0.3);
}

.fn.is-invalid {
  border-color: var(--danger, #e5484d);
}

.fn-head {
  display: flex;
  align-items: center;
  gap: 7px;
}

.fn-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 7px;
  color: var(--tone);
  background: color-mix(in srgb, var(--tone) 16%, transparent);
  flex: none;
}

.fn-title {
  font-weight: 600;
  color: var(--text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.fn-sub {
  margin-top: 6px;
  color: var(--text-muted);
  font-size: 11px;
  line-height: 1.45;
  word-break: break-all;
}

.fn-foot {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.fn-kind {
  font-size: 10px;
  letter-spacing: 0.02em;
  color: var(--text-dim, var(--text-muted));
  text-transform: uppercase;
}

.fn-veh {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  color: var(--primary);
  background: color-mix(in srgb, var(--primary) 18%, transparent);
}

.fn-err {
  margin-top: 7px;
  font-size: 10px;
  color: var(--danger, #e5484d);
  line-height: 1.4;
}

.fn-hint {
  position: absolute;
  font-size: 9px;
  color: var(--text-muted);
  pointer-events: none;
}

.fn-hint-pass {
  bottom: -15px;
  left: 50%;
  transform: translateX(-50%);
}

.fn-hint-fail {
  right: -30px;
  top: 50%;
  transform: translateY(-50%);
}
</style>
