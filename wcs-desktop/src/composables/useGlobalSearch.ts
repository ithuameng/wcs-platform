import { ref, computed, shallowRef } from "vue";
import type { Position, TaskPlan, PooledOrder } from "@/types";
import {
  POSITION_STATE_TEXT,
  TASK_TYPE_TEXT,
  STEP_STATUS_TEXT,
  ORDER_STATUS_TEXT,
} from "@/types";
import { getPositions, getTasks, getOrderPool } from "@/api/ops";

export interface SearchResult {
  id: string;
  type: "position" | "task" | "pool" | "action";
  label: string;
  desc: string;
  pageKey: string;
  payload?: Record<string, any>;
}

let instance: ReturnType<typeof createGlobalSearch> | null = null;

function createGlobalSearch() {
  const isOpen = ref(false);
  const query = ref("");
  const selectedIndex = ref(0);
  const loading = ref(false);

  const positions = shallowRef<Position[]>([]);
  const tasks = shallowRef<TaskPlan[]>([]);
  const poolOrders = shallowRef<PooledOrder[]>([]);

  let cacheTs = 0;
  const CACHE_TTL = 30_000;

  async function loadData(force = false) {
    if (!force && cacheTs && Date.now() - cacheTs < CACHE_TTL) return;
    loading.value = true;
    try {
      const [pos, tsk, pool] = await Promise.all([
        getPositions(),
        getTasks().then((r) => r.tasks),
        getOrderPool().then((r) => r.orders),
      ]);
      positions.value = pos;
      tasks.value = tsk;
      poolOrders.value = pool;
      cacheTs = Date.now();
    } catch {
      // silent — 搜索结果为空，用户可在对应页面内搜索
    } finally {
      loading.value = false;
    }
  }

  function matchAny(q: string, ...fields: (string | null | undefined)[]): boolean {
    return fields.some((f) => f != null && f.toLowerCase().includes(q));
  }

  const results = computed<SearchResult[]>(() => {
    const q = query.value.trim().toLowerCase();
    if (q.length < 1) return [];

    const out: SearchResult[] = [];
    const max = 5;

    /* ---- 库位 ---- */
    let n = 0;
    for (const p of positions.value) {
      if (
        matchAny(
          q,
          p.code,
          p.aisle,
          p.zoneDesc || p.zone,
          p.trayCode,
          POSITION_STATE_TEXT[p.state],
        )
      ) {
        out.push({
          id: `pos-${p.code}`,
          type: "position",
          label: p.code,
          desc: `${p.zoneDesc || p.zone} · ${p.aisle} · ${p.statusText}`,
          pageKey: "grid",
          payload: { code: p.code },
        });
        n++;
        if (n >= max) break;
      }
    }

    /* ---- 活跃任务 ---- */
    n = 0;
    for (const t of tasks.value) {
      if (
        matchAny(
          q,
          t.taskNo,
          TASK_TYPE_TEXT[t.taskType] || t.taskType,
          t.fromCode,
          t.toCode,
          ...t.steps.map((s) => s.assignedAgvId),
        )
      ) {
        const cur = t.steps.find((s) => s.status === "EXECUTING") ?? t.steps[t.steps.length - 1];
        const st = cur
          ? (STEP_STATUS_TEXT[cur.status as keyof typeof STEP_STATUS_TEXT] || cur.status)
          : "";
        out.push({
          id: `task-${t.taskNo}`,
          type: "task",
          label: t.taskNo,
          desc: `${TASK_TYPE_TEXT[t.taskType] || t.taskType} · ${t.fromCode || "-"} → ${t.toCode || "-"} · ${st}`,
          pageKey: "monitor",
          payload: { taskNo: t.taskNo },
        });
        n++;
        if (n >= max) break;
      }
    }

    /* ---- 蓄单池 ---- */
    n = 0;
    for (const o of poolOrders.value) {
      if (
        matchAny(
          q,
          o.taskNo,
          TASK_TYPE_TEXT[o.taskType] || o.taskType,
          o.from,
          o.to,
          o.aisle,
          ORDER_STATUS_TEXT[o.status as keyof typeof ORDER_STATUS_TEXT] || o.status,
        )
      ) {
        out.push({
          id: `pool-${o.taskNo}`,
          type: "pool",
          label: o.taskNo,
          desc: `${TASK_TYPE_TEXT[o.taskType] || o.taskType} · ${o.from || "-"} → ${o.to || "-"} · ${ORDER_STATUS_TEXT[o.status as keyof typeof ORDER_STATUS_TEXT] || o.status}`,
          pageKey: "pool",
          payload: { taskNo: o.taskNo },
        });
        n++;
        if (n >= max) break;
      }
    }

    /* ---- 快捷跳转（始终展示，方便用户在历史/日志中进一步搜索） ---- */
    const term = query.value.trim();
    out.push(
      {
        id: "act-history",
        type: "action",
        label: `在任务历史中搜索 "${term}"`,
        desc: "跳转到任务历史页面",
        pageKey: "history",
        payload: { search: term },
      },
      {
        id: "act-logs",
        type: "action",
        label: `在接口日志中搜索 "${term}"`,
        desc: "跳转到接口日志页面",
        pageKey: "apilog",
        payload: { search: term },
      },
      {
        id: "act-callback",
        type: "action",
        label: `在回调记录中搜索 "${term}"`,
        desc: "跳转到回调记录页面",
        pageKey: "callback",
        payload: { search: term },
      },
    );

    return out;
  });

  const navigateTarget = ref<SearchResult | null>(null);

  function open() {
    isOpen.value = true;
    query.value = "";
    selectedIndex.value = 0;
    navigateTarget.value = null;
    loadData();
  }

  function close() {
    isOpen.value = false;
    query.value = "";
    selectedIndex.value = 0;
    navigateTarget.value = null;
  }

  function moveSelection(delta: number) {
    const len = results.value.length;
    if (len === 0) return;
    selectedIndex.value = Math.max(0, Math.min(len - 1, selectedIndex.value + delta));
  }

  function confirm() {
    const r = results.value[selectedIndex.value];
    if (r) navigateTarget.value = r;
    return r;
  }

  function resetNavigate() {
    navigateTarget.value = null;
  }

  return {
    isOpen,
    query,
    selectedIndex,
    loading,
    results,
    navigateTarget,
    open,
    close,
    moveSelection,
    confirm,
    resetNavigate,
  };
}

export function useGlobalSearch() {
  if (!instance) instance = createGlobalSearch();
  return instance;
}
