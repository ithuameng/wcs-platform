import type { Issue, IssueKind, Wait } from "./blocking";

export const labels: Record<IssueKind, string> = {
  CYCLE: "循环等待", DEVICE_OFFLINE: "设备离线", TASK_LOCK: "任务占位", BUSINESS_LOCK: "业务锁",
  STATE_MISMATCH: "库位状态不符", OPEN_EXCEPTION: "未关闭异常单", GUARD: "就绪守卫",
  UNCONFIRMED: "持锁方待复核", OUTSIDE: "持锁任务未在列表", UNKNOWN: "待门禁复查",
};

export function advice(issue: Issue) {
  switch (issue.kind) {
    case "CYCLE": return "按箭头核对环内各任务的占位和取放货回执，先确认是否仍有并行分支在推进。循环等待可能自行解除。";
    case "TASK_LOCK": return issue.holder?.steps.some(s => s.status === "SUSPENDED" || s.status === "FAILED")
      ? "持锁任务有失败或挂起步骤，先在任务监控中核对该任务的异常单和设备回执。"
      : "先查看持锁任务的执行进度和取放货回执，再核对库位是否按计划释放。";
    case "OUTSIDE": return "持锁方未出现在活跃任务中。请核对任务历史和库位占用记录，确认是否由其他实例持有。";
    case "UNCONFIRMED": return "本次快照无法确认原持锁方，已从等待图中移除该依赖。请对照库位网格，留意下一次门禁复查结果。";
    case "DEVICE_OFFLINE": return "检查设备心跳、通信连接和调度平台在线状态。恢复后关注门禁复查结果。";
    case "BUSINESS_LOCK": return "核对业务锁的原因、关联单号和释放条件。质检或隔离中的库位需由对应业务方确认。";
    case "STATE_MISMATCH": return "对照库位网格和实物，核查上游任务是否完成取放货，以及回执是否已更新库存状态。";
    case "OPEN_EXCEPTION": return "在异常中心按库位查询未关闭异常单，核实现场货物和处置进度。";
    case "GUARD": return "根据门禁返回的原因，核对对应设备、接驳位和项目就绪条件。";
    default: return "当前仅有历史原因，缺少结构化观测。请确认门禁重扫是否开启，等待复查结果。";
  }
}

export function resource(w: Wait) {
  return w.step.dispatchBlock?.resource || "—";
}

export function clock(time?: number) {
  return time ? new Date(time).toLocaleTimeString("zh-CN", { hour12: false }) : "—";
}

/** 统一按服务端快照计算，断线或暂停时不继续累计。 */
export function duration(now: number, since?: number) {
  if (!now || !since || since > now) return "—";
  const total = Math.floor((now - since) / 1000);
  return [Math.floor(total / 3600), Math.floor(total / 60) % 60, total % 60]
    .map(n => String(n).padStart(2, "0")).join(":");
}

export function diagnosisText(issue: Issue, time: number, mode: string) {
  const lines = [
    `WCS 阻塞诊断 · ${mode} · ${new Date(time).toLocaleString("zh-CN", { hour12: false })}`,
    `${labels[issue.kind]}，关联 ${issue.taskCount} 个任务`,
    advice(issue),
  ];
  for (const [role, rows] of [[issue.kind === "CYCLE" ? "环内" : "直接", issue.direct], ["间接", issue.indirect]] as const) {
    for (const w of rows) {
      const block = w.step.dispatchBlock;
      const owner = w.owner ? `，等待 ${w.owner}` : "";
      lines.push(`[${role}] ${w.taskNo} #${w.step.stepNo} · ${resource(w)}${owner} · 已观测 ${duration(time, block?.since)} · 门禁 ${clock(block?.checkedAt)} · ${w.step.failReason || "原因未记录"}`);
    }
  }
  return lines.join("\n");
}
