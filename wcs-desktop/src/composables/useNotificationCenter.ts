import { ref, computed, watch, onBeforeUnmount, type Ref } from "vue";
import {
  getExceptionSummary,
  listExceptions,
  type TaskExceptionItem,
} from "@/api/exceptions";
import { getActiveAlarmCount, getActiveAlarms } from "@/api/plc";
import type { PlcAlarm } from "@/types/plc";
import { toast } from "@/composables/useToast";
import { createEventSource } from "@/api/sse";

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
  /** 主动校准一次计数（登录切换/怀疑漂移时兜底） */
  pollNow: () => void;
  /** 异常类型中文 */
  exceptionTypeText: (t: string) => string;
}

/**
 * 顶栏铃铛通知中心（SSE 实时推送版）：
 *
 * - 登录后建立一条 SSE 连接，订阅 exception / alarm 两个 topic；
 * - 服务端在异常单新建/处置、告警新建/确认/静默/关闭的瞬间推送事件，
 *   payload 携带最新计数（服务端算好，前端直接赋值，不做本地加减避免漂移）；
 * - 新建类事件弹 toast；断线由 EventSource 自动重连，
 *   重连成功后服务端补发 SNAPSHOT 快照校正计数（断线期间错过的新增不补 toast）；
 * - 预览明细按需拉取（面板展开时），不参与推送。
 */
export function useNotificationCenter(enabled: Ref<boolean>): NotificationCenterAPI {
  const exceptionCount = ref(0);
  const alarmCount = ref(0);
  const totalCount = computed(() => exceptionCount.value + alarmCount.value);
  const exceptions = ref<TaskExceptionItem[]>([]);
  const alarms = ref<PlcAlarm[]>([]);

  let es: EventSource | null = null;
  /** 连接代次：createEventSource 改为异步（clientId 认领）后用于丢弃迟到的连接 */
  let gen = 0;

  /** SSE 事件统一入口 */
  function handleEvent(type: string, data: any) {
    // 连接建立/重连成功：服务端补发两个 topic 的计数快照，直接校正
    if (type === "SNAPSHOT") {
      if (typeof data?.openCount === "number") exceptionCount.value = data.openCount;
      if (typeof data?.activeCount === "number") alarmCount.value = data.activeCount;
      return;
    }
    switch (type) {
      case "EXCEPTION_CREATED":
        exceptionCount.value = data.count ?? exceptionCount.value + 1;
        toast(
          "info",
          `新增待处置异常：${EXCEPTION_TYPE_TEXT[data.type] || data.type || "未知"}`
            + (data.taskNo ? `（${data.taskNo}）` : ""),
        );
        break;
      case "EXCEPTION_RESOLVED":
        exceptionCount.value = data.count ?? Math.max(0, exceptionCount.value - 1);
        break;
      case "ALARM_RAISED":
        alarmCount.value = data.count ?? alarmCount.value + 1;
        toast(
          "info",
          `新增活动告警：${data.alarmMessage || data.ruleCode || "未知"}`
            + (data.deviceCode ? `（${data.deviceCode}）` : ""),
        );
        break;
      case "ALARM_ACKED":
      case "ALARM_SHELVED":
      case "ALARM_CLOSED":
        alarmCount.value = data.count ?? Math.max(0, alarmCount.value - 1);
        break;
      default:
        break;
    }
  }

  function start() {
    stop();
    if (!enabled.value) return;
    const myGen = ++gen;
    createEventSource(
      ["exception", "alarm"],
      handleEvent,
      [
        "SNAPSHOT",
        "EXCEPTION_CREATED",
        "EXCEPTION_RESOLVED",
        "ALARM_RAISED",
        "ALARM_ACKED",
        "ALARM_SHELVED",
        "ALARM_CLOSED",
      ],
    ).then((source) => {
      // 认领 id 期间可能已 stop/重启：迟到连接直接关闭丢弃
      if (myGen !== gen) {
        source.close();
        return;
      }
      es = source;
    });
  }

  function stop() {
    gen++;
    if (es) {
      es.close();
      es = null;
    }
  }

  /** 主动校准一次计数（兜底：怀疑漂移/推送链路异常时拉 summary） */
  async function refreshCounts() {
    try {
      const [ex, al] = await Promise.all([getExceptionSummary(), getActiveAlarmCount()]);
      exceptionCount.value = ex;
      alarmCount.value = al;
    } catch {
      // 网络抖动静默，等下一次事件/重连快照校正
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
    pollNow: refreshCounts,
    exceptionTypeText,
  };
}
