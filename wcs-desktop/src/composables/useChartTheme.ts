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
  chart1: string;
  chart2: string;
  chart3: string;
  chart4: string;
  chart5: string;
  chart6: string;
  chart7: string;
  chart8: string;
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
  chart1: "--chart-1",
  chart2: "--chart-2",
  chart3: "--chart-3",
  chart4: "--chart-4",
  chart5: "--chart-5",
  chart6: "--chart-6",
  chart7: "--chart-7",
  chart8: "--chart-8",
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
    primary: "#5e6ad2",
    accent: "#727ae0",
    danger: "#d4505c",
    warning: "#b07d25",
    success: "#2e9e6e",
    info: "#6f6ad8",
    text: "#18181b",
    text2: "#52525b",
    muted: "#8c8c96",
    border: "#e5e5e9",
    surface: "#ffffff",
    chart1: "#5e6ad2",
    chart2: "#2e9e6e",
    chart3: "#c08a2a",
    chart4: "#d4505c",
    chart5: "#4f86e8",
    chart6: "#8a7ce6",
    chart7: "#2a9fb0",
    chart8: "#d078a8",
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
