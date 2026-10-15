import { reactive, ref, onMounted, onBeforeUnmount } from "vue";

/**
 * echarts 主题色解析 composable。
 *
 * canvas 渲染不支持 CSS 变量，需把 --primary/--danger 等令牌解析为实际色值。
 * 统一在组件挂载时解析，并监听 window 上的 `wcs-theme-changed` 事件，
 * 主题切换时自动刷新 colors 与 version（供图表 computed 依赖触发重算）。
 */
export interface ChartColors {
  primary: string;
  accent: string;
  danger: string;
  warning: string;
  success: string;
  info: string;
  text: string;
  text2: string;
  muted: string;
  border: string;
  surface: string;
}

const VAR_MAP: Record<keyof ChartColors, string> = {
  primary: "--primary",
  accent: "--accent",
  danger: "--danger",
  warning: "--warning",
  success: "--success",
  info: "--info",
  text: "--text",
  text2: "--text-2",
  muted: "--text-muted",
  border: "--border",
  surface: "--surface",
};

export function cssVar(name: string, fallback = ""): string {
  try {
    const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
    return v || fallback;
  } catch {
    return fallback;
  }
}

/** 从形如 "var(--danger)" 的 meta.color 中提取变量名并解析为实际色值 */
export function resolveCssVarRef(raw: string, fallback = "#94a3b8"): string {
  const m = /var\(\s*(--[^)]+)\s*\)/.exec(raw);
  return m ? cssVar(m[1], fallback) : raw;
}

export function useChartTheme() {
  const colors = reactive<ChartColors>({
    primary: "#2563eb",
    accent: "#06b6d4",
    danger: "#ef4444",
    warning: "#f59e0b",
    success: "#10b981",
    info: "#3b82f6",
    text: "#0f172a",
    text2: "#64748b",
    muted: "#94a3b8",
    border: "rgba(148,163,184,0.15)",
    surface: "#ffffff",
  });
  const version = ref(0);

  function resolve() {
    for (const k in VAR_MAP) {
      const v = cssVar(VAR_MAP[k as keyof ChartColors]);
      if (v) colors[k as keyof ChartColors] = v;
    }
    version.value++;
  }

  const onThemeChange = () => resolve();

  onMounted(() => {
    resolve();
    window.addEventListener("wcs-theme-changed", onThemeChange);
  });
  onBeforeUnmount(() => {
    window.removeEventListener("wcs-theme-changed", onThemeChange);
  });

  return { colors, version, resolve, cssVar, resolveCssVarRef };
}
