import { ref } from "vue";

/**
 * 剪贴板复制 composable —— 复制文字并返回短暂反馈状态
 *
 * @param timeout - 反馈持续时间 ms，默认 1800
 * @returns { copied, copy, lastText }
 *   copied: 是否刚复制（true 持续 timeout 毫秒后自动变 false）
 *   copy(text): 执行复制并触发反馈
 *   lastText: 最近一次复制的文本
 */
export function useCopy(timeout = 1800) {
  const copied = ref(false);
  const lastText = ref("");
  let timer: ReturnType<typeof setTimeout> | null = null;

  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      lastText.value = text;
      copied.value = true;
      if (timer) clearTimeout(timer);
      timer = setTimeout(() => {
        copied.value = false;
      }, timeout);
    } catch {
      // 降级方案
      const ta = document.createElement("textarea");
      ta.value = text;
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      document.body.removeChild(ta);
      lastText.value = text;
      copied.value = true;
      if (timer) clearTimeout(timer);
      timer = setTimeout(() => {
        copied.value = false;
      }, timeout);
    }
  }

  return { copied, copy, lastText };
}
