import { onMounted, onBeforeUnmount } from "vue";

/** 简单的 setInterval 生命周期封装：组件挂载即开始，卸载即停止 */
export function useInterval(fn: () => void | Promise<void>, intervalMs = 3000) {
  let timer: number | undefined;

  const start = () => {
    stop();
    timer = window.setInterval(fn, intervalMs);
  };
  const stop = () => {
    if (timer !== undefined) {
      window.clearInterval(timer);
      timer = undefined;
    }
  };
  const restart = () => start();

  onMounted(start);
  onBeforeUnmount(stop);

  return { start, stop, restart };
}
