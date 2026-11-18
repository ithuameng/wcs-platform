<script setup lang="ts">
import { ref, computed, watch } from "vue";
import { Eye, EyeOff, LayoutGrid, RotateCcw, Check } from "lucide-vue-next";
import Drawer from "./Drawer.vue";

interface MenuItemLite {
  key: string;
  label: string;
  desc: string;
  icon: any;
}

interface MenuGroupLite {
  title: string;
  tab: string;
  items: MenuItemLite[];
}

interface Props {
  open: boolean;
  groups: MenuGroupLite[];
}

/** 顶部 tab 的显示名 */
const TAB_LABEL: Record<string, string> = { ops: "运营", device: "设备" };

/** 按顶部 tab 归组，便于对照实际界面勾选 */
const tabbedGroups = computed(() => {
  const map = new Map<string, { tab: string; groups: MenuGroupLite[] }>();
  for (const g of props.groups) {
    if (!map.has(g.tab)) map.set(g.tab, { tab: g.tab, groups: [] });
    map.get(g.tab)!.groups.push(g);
  }
  return [...map.values()];
});

const props = defineProps<Props>();
const emit = defineEmits<{
  (e: "update:open", value: boolean): void;
  (e: "apply", hiddenKeys: string[]): void;
}>();

const STORAGE_KEY = "wcs-hidden-menus";

const hidden = ref<Set<string>>(new Set());
const toastMsg = ref("");
let toastTimer: ReturnType<typeof setTimeout> | null = null;

function showToast(msg: string) {
  toastMsg.value = msg;
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toastMsg.value = ""; }, 2000);
}

function loadHidden() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    hidden.value = new Set(saved ? (JSON.parse(saved) as string[]) : []);
  } catch {
    hidden.value = new Set();
  }
}

function persist() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify([...hidden.value]));
  emit("apply", [...hidden.value]);
}

function toggle(key: string) {
  const next = new Set(hidden.value);
  if (next.has(key)) next.delete(key);
  else next.add(key);
  hidden.value = next;
  persist();
}

function toggleGroup(g: { title: string; items: MenuItemLite[] }) {
  const keys = g.items.map(it => it.key);
  const allHidden = keys.every(k => hidden.value.has(k));
  const next = new Set(hidden.value);
  if (allHidden) keys.forEach(k => next.delete(k));
  else keys.forEach(k => next.add(k));
  hidden.value = next;
  persist();
}

function resetAll() {
  hidden.value = new Set();
  persist();
  showToast("已恢复全部菜单");
}

function onDone() {
  emit("update:open", false);
  showToast("菜单配置已保存");
}

const visibleCount = computed(() => {
  const total = props.groups.reduce((n, g) => n + g.items.length, 0);
  return total - hidden.value.size;
});

watch(() => props.open, (val) => {
  if (val) loadHidden();
});
</script>

<template>
  <Drawer :open="open" @update:open="emit('update:open', $event)" :width="480">
    <template #title>
      <div style="display: flex; align-items: center; gap: 8px;">
        <LayoutGrid :size="18" />
        菜单配置
      </div>
    </template>

    <div class="menu-cfg-hint">
      控制侧边栏菜单项的显示与隐藏，设置即时生效并自动保存。当前显示 {{ visibleCount }} 个菜单。
    </div>

    <div class="menu-cfg-groups">
      <div v-for="t in tabbedGroups" :key="t.tab" class="menu-cfg-tab">
        <div class="menu-cfg-tab-title">{{ TAB_LABEL[t.tab] ?? t.tab }}</div>
        <div v-for="g in t.groups" :key="g.title" class="menu-cfg-group">
          <div class="menu-cfg-group-head" @click="toggleGroup(g)">
            <span class="menu-cfg-group-title">{{ g.title }}</span>
            <button class="menu-cfg-group-toggle" :title="g.items.every(it => hidden.has(it.key)) ? '显示整组' : '隐藏整组'">
              <EyeOff v-if="g.items.every(it => hidden.has(it.key))" :size="14" />
              <Eye v-else :size="14" />
              {{ g.items.every(it => hidden.has(it.key)) ? "显示整组" : "隐藏整组" }}
            </button>
          </div>
          <div
            v-for="it in g.items"
            :key="it.key"
            class="menu-cfg-row"
            :class="{ hidden: hidden.has(it.key) }"
            @click="toggle(it.key)"
          >
            <div class="menu-cfg-page">
              <component :is="it.icon" :size="16" />
              <div class="menu-cfg-txt">
                <span class="menu-cfg-label">{{ it.label }}</span>
                <span class="menu-cfg-desc">{{ it.desc }}</span>
              </div>
            </div>
            <button
              class="menu-cfg-eye"
              :class="{ off: hidden.has(it.key) }"
              :title="hidden.has(it.key) ? '点击显示' : '点击隐藏'"
            >
              <EyeOff v-if="hidden.has(it.key)" :size="15" />
              <Eye v-else :size="15" />
            </button>
          </div>
        </div>
      </div>
    </div>

    <template #footer>
      <button class="btn-mini ghost" @click="resetAll">
        <RotateCcw :size="14" /> 恢复全部
      </button>
      <button class="btn-mini primary" @click="onDone">
        <Check :size="14" /> 完成
      </button>
    </template>
  </Drawer>

  <!-- Toast -->
  <Teleport to="body">
    <Transition name="toast-fade">
      <div v-if="toastMsg" class="menu-cfg-toast">
        <Check :size="14" />
        {{ toastMsg }}
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.menu-cfg-hint {
  font-size: 12px;
  color: var(--text-muted);
  margin-bottom: 12px;
  padding: 8px 12px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
  line-height: 1.6;
}

.menu-cfg-groups {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.menu-cfg-tab {
  padding: 10px 8px 6px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
}
.menu-cfg-tab-title {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: var(--primary);
  padding: 0 6px 8px;
}

.menu-cfg-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 12px 6px;
  border-bottom: 1px solid var(--border);
}

.menu-cfg-group-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-2);
  letter-spacing: 0.5px;
}

.menu-cfg-group-toggle {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  font-size: 11.5px;
  cursor: pointer;
  transition: all 0.15s;
}

.menu-cfg-group-toggle:hover {
  color: var(--primary);
  border-color: var(--primary);
}

.menu-cfg-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 12px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background 0.15s, opacity 0.15s;
}

.menu-cfg-row:hover {
  background: var(--surface-2);
}

.menu-cfg-row.hidden .menu-cfg-page {
  opacity: 0.45;
}

.menu-cfg-page {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--text);
  min-width: 0;
}

.menu-cfg-txt {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.menu-cfg-label {
  font-size: 13px;
  font-weight: 500;
}

.menu-cfg-desc {
  font-size: 11px;
  color: var(--text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-cfg-eye {
  width: 28px;
  height: 28px;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--success);
  cursor: pointer;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  transition: all 0.15s;
}

.menu-cfg-eye:hover {
  border-color: var(--border);
  background: var(--surface-3);
}

.menu-cfg-eye.off {
  color: var(--text-muted);
}

.menu-cfg-eye.off:hover {
  color: var(--danger);
  border-color: var(--danger);
}

.btn-mini {
  background: var(--surface-2);
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: var(--radius);
  padding: 7px 12px;
  font-size: 13px;
  cursor: pointer;
  transition: 0.15s;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.btn-mini:hover {
  background: var(--surface-3);
  border-color: var(--border-strong);
}

.btn-mini.primary {
  background: var(--primary);
  border-color: var(--primary);
  color: #fff;
}

.btn-mini.primary:hover {
  filter: brightness(1.1);
}

.btn-mini.ghost {
  background: transparent;
  border-color: var(--border);
}

.btn-mini.ghost:hover {
  background: var(--surface-2);
}

.menu-cfg-toast {
  position: fixed;
  top: 80px;
  right: 24px;
  z-index: 9999;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  background: var(--success);
  color: #fff;
  border-radius: var(--radius);
  font-size: 13px;
  font-weight: 500;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.2);
}

.toast-fade-enter-active,
.toast-fade-leave-active {
  transition: all 0.3s ease;
}

.toast-fade-enter-from,
.toast-fade-leave-to {
  opacity: 0;
  transform: translateX(20px);
}
</style>
