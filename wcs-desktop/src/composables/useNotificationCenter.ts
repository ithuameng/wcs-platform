import { ref, computed, watch, onBeforeUnmount, type Ref } from "vue";
import {
  getExceptionSummary,
  listExceptions,
  type TaskExceptionItem,
} from "@/api/exceptions";
import { getActiveAlarmCount, getActiveAlarms } from "@/api/plc";
import type { PlcAlarm } from "@/types/plc";
import { toast } from "@/composables/useToast";

/** 轮询间隔：15s */
const POLL_MS = 15000;
/** 面板预览条数 */
const PREVIEW_COUNT = 5;

/** 异常类型文案（与 ExceptionCenter 保持一致） */
const EXCEPTION_TYPE_TEXT: Record<string, string> = {
  DISPATCH_FAIL: "下发失败",
  DEVICE_OFFLINE: "设备离线",
  PICK_FAIL: "取货失败",
  DROP_FAIL: "放货失败",
  LOCK_CONFLICT: "锁冲突",
  TIMEOUT: "执行超时",
  COMPENSATION_FAIL: "补偿失败",
  STEP_FAIL: "步骤失败",
  MANUAL: "人工介入",
};

export interface NotificationCenterAPI {
  /** 待处置异常数（openCount） */
  exceptionCount: Ref<number>;
  /** 活动告警数（active 状态，全级别） */
  alarmCount: Ref<number>;
  /** 徽标合计（异常 + 告警） */
  totalCount: Ref<number>;
  /** 最新待处置异常预览（最多 5 条） */
  exceptions: Ref<TaskExceptionItem[]>;
  /** 最新活动告警预览（最多 5 条） */
  alarms: Ref<PlcAlarm[]>;
  /** 拉取面板预览明细（面板展开时调用） */
  refreshItems: () => Promise<void>;
  /** 立即轮询一次（登录/登出切换用） */
  pollNow: () => void;
  /** 异常类型中文 */
  exceptionTypeText: (t: string) => string;
}

/**
 * 顶栏铃铛通知中心：
 * - 每 15s 轮询 /exceptions/summary 与 /plc/alarm/active-count；
 * - 计数较上次增加时弹 toast（首次加载不打扰）；
 * - 预览明细按需拉取（面板展开时），不参与轮询。
 */
export function useNotificationCenter(enabled: Ref<boolean>): NotificationCenterAPI {
  const exceptionCount = ref(0);
  const alarmCount = ref(0);
  const totalCount = computed(() => exceptionCount.value + alarmCount.value);
  const exceptions = ref<TaskExceptionItem[]>([]);
  const alarms = ref<PlcAlarm[]>([]);

  let timer: any = null;
  let initialized = false;
  let prevException = 0;
  let prevAlarm = 0;

  async function poll() {
    try {
      const [ex, al] = await Promise.all([getExceptionSummary(), getActiveAlarmCount()]);
      if (initialized) {
        if (ex > prevException) toast("info", `新增 ${ex - prevException} 条待处置异常`);
        if (al > prevAlarm) toast("info", `新增 ${al - prevAlarm} 条活动告警`);
      }
      prevException = ex;
      prevAlarm = al;
      exceptionCount.value = ex;
      alarmCount.value = al;
      initialized = true;
    } catch {
      // 网络抖动静默，下一轮重试
    }
  }

  function start() {
    stop();
    if (!enabled.value) return;
    void poll();
    timer = setInterval(poll, POLL_MS);
  }

  function stop() {
    if (timer) {
      clearInterval(timer);
      timer = null;
    }
  }

  async function refreshItems() {
    try {
      const [exList, alList] = await Promise.all([
        listExceptions({ status: "OPEN", limit: PREVIEW_COUNT }),
        getActiveAlarms(),
      ]);
      exceptions.value = exList.rows.slice(0, PREVIEW_COUNT);
      alarms.value = alList.slice(0, PREVIEW_COUNT);
    } catch {
      // 预览拉取失败保持旧数据
    }
  }

  watch(
    enabled,
    (v) => {
      if (v) start();
      else {
        stop();
        initialized = false;
        exceptionCount.value = 0;
        alarmCount.value = 0;
        exceptions.value = [];
        alarms.value = [];
      }
    },
    { immediate: true },
  );
  onBeforeUnmount(stop);

  function exceptionTypeText(t: string) {
    return EXCEPTION_TYPE_TEXT[t] || t || "-";
  }

  return {
    exceptionCount,
    alarmCount,
    totalCount,
    exceptions,
    alarms,
    refreshItems,
    pollNow: start,
    exceptionTypeText,
  };
}
