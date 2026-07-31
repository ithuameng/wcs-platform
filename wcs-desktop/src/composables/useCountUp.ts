import { ref, watch, onBeforeUnmount } from "vue";

/**
 * 数字滚动动画 composable
 * 当 target 变化时，display 从旧值平滑滚动到新值
 *
 * @param target - 目标值的 getter（ref/computed 直接传入）
 * @param duration - 动画时长 ms，默认 600
 * @returns 当前显示值的 ref
 */
export function useCountUp(
  target: () => number | string,
  duration = 600
) {
  const display = ref(0);
  let raf = 0;
  let current = 0;

  function easeOutQuad(t: number): number {
    return t * (2 - t);
  }

  function animate(from: number, to: number, decimals: number) {
    cancelAnimationFrame(raf);
    const start = performance.now();

    function step(now: number) {
      const elapsed = now - start;
      const progress = Math.min(elapsed / duration, 1);
      const eased = easeOutQuad(progress);
      const val = from + (to - from) * eased;
      display.value = decimals > 0 ? Number(val.toFixed(decimals)) : Math.round(val);

      if (progress < 1) {
        raf = requestAnimationFrame(step);
      } else {
        current = to;
      }
    }

    raf = requestAnimationFrame(step);
  }

  function resolve(v: number | string): { num: number; decimals: number } {
    if (typeof v === "number") {
      const s = v.toString();
      const dot = s.indexOf(".");
      return { num: v, decimals: dot >= 0 ? s.length - dot - 1 : 0 };
    }
    const n = Number(v);
    if (isNaN(n)) return { num: 0, decimals: 0 };
    const dot = v.indexOf(".");
    return { num: n, decimals: dot >= 0 ? v.length - dot - 1 : 0 };
  }

  // 初始化
  const init = resolve(target());
  display.value = init.num;
  current = init.num;

  watch(
    target,
    (next) => {
      const r = resolve(next);
      if (r.num !== current) {
        animate(current, r.num, r.decimals);
        current = r.num;
      }
    },
    { immediate: false }
  );

  onBeforeUnmount(() => cancelAnimationFrame(raf));

  return display;
}
