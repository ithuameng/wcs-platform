<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from "vue";
import { ChevronDown, Check, X } from "lucide-vue-next";

interface Option {
  value: string;
  label: string;
  /** 状态色点颜色（可选） */
  color?: string;
}

interface Props {
  options: Option[];
  modelValue?: string | string[];
  multiple?: boolean;
  disabled?: boolean;
  placeholder?: string;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: "",
  multiple: false,
  disabled: false,
  placeholder: "请选择",
});

const emit = defineEmits<{
  (e: "update:modelValue", value: string | string[]): void;
}>();

const rootEl = ref<HTMLElement | null>(null);
const open = ref(false);

const selected = computed<string[]>(() => {
  const v = props.modelValue;
  return Array.isArray(v) ? v : v ? [v] : [];
});

const colorOf = (value: string) => props.options.find((o) => o.value === value)?.color ?? "";
const labelOf = (value: string) => props.options.find((o) => o.value === value)?.label ?? value;

function toggleOpen() {
  if (props.disabled) return;
  open.value = !open.value;
}

function toggleOption(value: string) {
  if (props.disabled) return;
  if (props.multiple) {
    const cur = selected.value;
    const next = cur.includes(value) ? cur.filter((v) => v !== value) : [...cur, value];
    emit("update:modelValue", next);
  } else {
    // 单选：再次点击已选项 = 取消选择（支持为空）
    const isSame = selected.value.includes(value);
    emit("update:modelValue", isSame ? "" : value);
    if (!isSame) open.value = false;
  }
}

function clearValue() {
  if (props.disabled) return;
  emit("update:modelValue", "");
}

function removeValue(value: string) {
  if (props.disabled) return;
  emit("update:modelValue", selected.value.filter((v) => v !== value));
}

function onDocClick(e: MouseEvent) {
  if (rootEl.value && !rootEl.value.contains(e.target as Node)) open.value = false;
}

onMounted(() => document.addEventListener("click", onDocClick));
onBeforeUnmount(() => document.removeEventListener("click", onDocClick));
</script>

<template>
  <div ref="rootEl" class="ds" :class="{ open, disabled }">
    <button
      type="button"
      class="ds-trigger"
      :class="{ 'has-value': selected.length > 0 }"
      :disabled="disabled"
      @click="toggleOpen"
    >
      <!-- 多选：胶囊标签 -->
      <template v-if="multiple">
        <span v-if="selected.length" class="ds-tags">
          <span v-for="v in selected" :key="v" class="ds-tag">
            <span v-if="colorOf(v)" class="ds-tag-dot" :style="{ background: colorOf(v) }"></span>
            {{ labelOf(v) }}
            <X :size="11" class="ds-tag-x" @click.stop="removeValue(v)" />
          </span>
        </span>
        <span v-else class="ds-ph">{{ placeholder }}</span>
      </template>
      <!-- 单选：状态色点 + 名称 + 代码 -->
      <template v-else>
        <template v-if="selected.length">
          <span v-if="colorOf(selected[0])" class="ds-dot" :style="{ background: colorOf(selected[0]) }"></span>
          <span class="ds-single">{{ labelOf(selected[0]) }}</span>
          <span class="ds-single-code">{{ selected[0] }}</span>
          <X v-if="!disabled" :size="13" class="ds-clear" @click.stop="clearValue" />
        </template>
        <span v-else class="ds-ph">{{ placeholder }}</span>
      </template>
      <ChevronDown :size="14" class="ds-caret" />
    </button>

    <Transition name="ds">
      <div v-if="open" class="ds-panel">
        <div
          v-for="o in options"
          :key="o.value"
          class="ds-opt"
          :class="{ active: selected.includes(o.value) }"
          @click="toggleOption(o.value)"
        >
          <span v-if="multiple" class="ds-box">
            <Check v-if="selected.includes(o.value)" :size="12" stroke-width="3" />
          </span>
          <span v-else-if="o.color" class="ds-dot" :style="{ background: o.color }"></span>
          <span class="ds-opt-lbl">{{ o.label }}</span>
          <span class="ds-opt-code">{{ o.value }}</span>
        </div>
        <div v-if="!options.length" class="ds-empty">暂无选项</div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.ds {
  position: relative;
  width: 100%;
}
/* 触发区：与全局 .input 同语言 */
.ds-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 30px;
  padding: 4px 10px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
  color: var(--text);
  font-size: 12.5px;
  font-family: inherit;
  cursor: pointer;
  text-align: left;
  box-sizing: border-box;
  transition: border-color 0.12s, box-shadow 0.12s, background 0.12s;
}
.ds-trigger:hover:not(:disabled) {
  border-color: var(--text-muted);
}
.ds-trigger:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
.ds.open .ds-trigger {
  border-color: var(--primary);
  box-shadow: 0 0 0 2px var(--primary-soft);
}

/* 多选胶囊标签 */
.ds-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  flex: 1;
}
.ds-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 4px 2px 7px;
  border-radius: 6px;
  background: var(--primary-soft);
  color: var(--primary);
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
}
.ds-tag-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
}
.ds-tag-x {
  color: var(--primary);
  opacity: 0.6;
  cursor: pointer;
  border-radius: 3px;
  transition: opacity 0.12s, background 0.12s;
  flex-shrink: 0;
}
.ds-tag-x:hover {
  opacity: 1;
  background: var(--primary-soft);
}

/* 单选内容 */
.ds-single {
  flex: 1;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ds-single-code {
  font-size: 10.5px;
  color: var(--text-muted);
  font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
  flex-shrink: 0;
}
.ds-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.ds-ph {
  flex: 1;
  color: var(--text-muted);
  font-size: 13px;
}
.ds-caret {
  flex-shrink: 0;
  color: var(--text-muted);
  transition: transform 0.18s ease;
}
.ds-clear {
  flex-shrink: 0;
  color: var(--text-muted);
  opacity: 0.75;
  cursor: pointer;
  border-radius: 3px;
  transition: opacity 0.12s, color 0.12s;
}
.ds-clear:hover {
  opacity: 1;
  color: var(--text);
}
.ds.open .ds-caret {
  transform: rotate(180deg);
}

/* 下拉面板 */
.ds-panel {
  position: absolute;
  top: calc(100% + 6px);
  left: 0;
  right: 0;
  min-width: 100%;
  z-index: 300;
  background: var(--surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  box-shadow: var(--shadow-md);
  padding: 3px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: 240px;
  overflow-y: auto;
}
.ds-opt {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 9px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  font-size: 12.5px;
  color: var(--text-2);
  transition: background 0.12s, color 0.12s;
}
.ds-opt:hover {
  background: var(--surface-2);
  color: var(--text);
}
.ds-opt.active {
  color: var(--primary);
  background: var(--primary-soft);
  font-weight: 500;
}
.ds-box {
  width: 16px;
  height: 16px;
  border-radius: 5px;
  flex-shrink: 0;
  border: 1.5px solid var(--border-strong);
  background: var(--surface);
  color: #fff;
  display: grid;
  place-items: center;
  transition: all 0.12s;
}
.ds-opt.active .ds-box {
  background: var(--primary);
  border-color: var(--primary);
}
.ds-opt-lbl {
  flex: 1;
}
.ds-opt-code {
  font-size: 10.5px;
  color: var(--text-muted);
  font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
}
.ds-opt.active .ds-opt-code {
  color: var(--primary);
  opacity: 0.75;
}
.ds-empty {
  padding: 10px;
  text-align: center;
  color: var(--text-muted);
  font-size: 12px;
}

/* 展开动画 */
.ds-enter-active,
.ds-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.ds-enter-from,
.ds-leave-to {
  opacity: 0;
  transform: translateY(-5px) scale(0.98);
}
</style>
