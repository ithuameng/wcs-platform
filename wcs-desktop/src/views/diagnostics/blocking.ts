import type { DispatchBlock, TaskStep } from "@/types";

type Step = Pick<TaskStep, "stepId" | "stepNo" | "status" | "from" | "to" | "assignedAgvId" |
  "parallelGroup" | "branchNo" | "failReason" | "dispatchBlock">;
export interface MonitorTask {
  taskNo: string;
  taskType: string;
  steps: Step[];
}

export interface Wait {
  taskNo: string;
  taskType: string;
  step: Step;
  /** 仅包含本次快照复核通过的任务锁。 */
  owner?: string;
}

export type IssueKind = DispatchBlock["cause"] | "CYCLE" | "UNCONFIRMED" | "UNKNOWN" | "OUTSIDE";
export interface Issue {
  id: string;
  kind: IssueKind;
  /** 环内边、等待同一持锁方的边，或同一资源上的同类门禁拒绝。 */
  direct: Wait[];
  indirect: Wait[];
  taskCount: number;
  holder?: MonitorTask;
}

type Adjacency = Map<string, Wait[]>;
function append(map: Adjacency, key: string, wait: Wait) {
  const rows = map.get(key);
  if (rows) rows.push(wait);
  else map.set(key, [wait]);
}

/** 迭代版 Kosaraju。并行步骤保留多条边，按任务求强连通分量，入环的上游任务不属于环。 */
function findCycles(out: Adjacency, incoming: Adjacency) {
  const visited = new Set<string>();
  const order: string[] = [];
  for (const root of out.keys()) {
    if (visited.has(root)) continue;
    visited.add(root);
    const stack = [{ id: root, next: 0 }];
    while (stack.length) {
      const node = stack[stack.length - 1];
      const rows = out.get(node.id)!;
      if (node.next === rows.length) {
        order.push(node.id);
        stack.pop();
        continue;
      }
      const next = rows[node.next++].owner;
      if (next && out.has(next) && !visited.has(next)) {
        visited.add(next);
        stack.push({ id: next, next: 0 });
      }
    }
  }

  const cycles = new Map<string, string>();
  while (order.length) {
    const root = order.pop()!;
    if (!visited.delete(root)) continue;
    const members = [root];
    for (const id of members) {
      for (const w of incoming.get(id) ?? []) {
        if (visited.delete(w.taskNo)) members.push(w.taskNo);
      }
    }
    if (members.length < 2) continue;
    const key = members.sort()[0];
    for (const id of members) cycles.set(id, key);
  }
  return cycles;
}

/** 按反向依赖逐层查找受影响的任务。同一任务的并行步骤分别展示，影响数去重。 */
function collectImpact(issue: Issue, incoming: Adjacency) {
  const tasks = new Set(issue.direct.map(w => w.taskNo));
  const direct = new Set(issue.direct);
  for (const task of tasks) {
    for (const w of incoming.get(task) ?? []) {
      if (direct.has(w)) continue;
      issue.indirect.push(w);
      tasks.add(w.taskNo);
    }
  }
  issue.taskCount = tasks.size;
}

export function analyzeBlocking(tasks: MonitorTask[]) {
  const plans = new Map(tasks.map(t => [t.taskNo, t]));
  const out: Adjacency = new Map();
  const incoming: Adjacency = new Map();
  let oldest: number | undefined;
  let stepCount = 0;
  for (const { taskNo, taskType, steps } of tasks) {
    for (const step of steps) {
      if (step.status !== "BLOCKED") continue;
      stepCount++;
      const b = step.dispatchBlock;
      const w: Wait = { taskNo, taskType, step };
      if (b?.since && (!oldest || b.since < oldest)) oldest = b.since;
      if (b?.cause === "TASK_LOCK" && b.ownerConfirmed === true && b.ownerTaskNo &&
          b.ownerTaskNo !== taskNo && b.resource && (b.resource === step.from || b.resource === step.to)) {
        w.owner = b.ownerTaskNo;
        append(incoming, w.owner, w);
      }
      append(out, taskNo, w);
    }
  }

  const cycles = findCycles(out, incoming);
  const groups = new Map<string, Issue>();
  for (const waits of out.values()) {
    for (const w of waits) {
      const block = w.step.dispatchBlock;
      let kind: IssueKind = block?.cause ?? "UNKNOWN";
      let key = block?.resource || w.step.stepId;
      if (w.owner && out.has(w.owner)) {
        // 普通中间边会由下游问题反向收集。环内边归入同一个循环等待组。
        const cycle = cycles.get(w.taskNo);
        if (!cycle || cycle !== cycles.get(w.owner)) continue;
        kind = "CYCLE";
        key = cycle;
      } else if (w.owner) {
        kind = plans.has(w.owner) ? "TASK_LOCK" : "OUTSIDE";
        key = w.owner;
      } else if (kind === "TASK_LOCK") {
        kind = "UNCONFIRMED";
      }
      const id = JSON.stringify([kind, key]);
      let issue = groups.get(id);
      if (!issue) {
        issue = { id, kind, direct: [], indirect: [], taskCount: 0,
          holder: kind === "TASK_LOCK" && w.owner ? plans.get(w.owner) : undefined };
        groups.set(id, issue);
      }
      issue.direct.push(w);
    }
  }
  const issues = [...groups.values()];
  for (const issue of issues) collectImpact(issue, incoming);
  issues.sort((a, b) => Number(b.kind === "CYCLE") - Number(a.kind === "CYCLE") ||
    b.taskCount - a.taskCount || a.id.localeCompare(b.id));
  return { issues, taskCount: out.size, stepCount, oldest,
    cycleCount: issues.filter(g => g.kind === "CYCLE").length };
}

/** 从选中步骤沿最短的上游追溯路径进入问题组。环内有多条分支时，求一条包含入口边的闭合路径。 */
export function traceWait(issue: Issue, start: Wait) {
  const next = new Map<string, Wait>();
  for (const w of [...issue.direct, ...issue.indirect]) {
    if (!next.has(w.taskNo)) next.set(w.taskNo, w);
  }
  const direct = new Set(issue.direct);
  const path: Wait[] = [];
  let row: Wait | undefined = start;
  while (row && !direct.has(row)) {
    path.push(row);
    row = row.owner ? next.get(row.owner) : undefined;
  }
  if (!row) return { path, loopAt: -1 };
  const entry = row;
  path.push(entry);
  if (issue.kind !== "CYCLE") return { path, loopAt: -1 };

  const loopAt = path.length - 1;
  const reverse: Adjacency = new Map();
  for (const w of issue.direct) if (w.owner) append(reverse, w.owner, w);
  const toEntry = new Map<string, Wait>();
  const queue = new Set([entry.taskNo]);
  for (const target of queue) {
    if (target === entry.owner) break;
    for (const w of reverse.get(target) ?? []) {
      if (queue.has(w.taskNo)) continue;
      queue.add(w.taskNo);
      toEntry.set(w.taskNo, w);
    }
  }
  let owner = entry.owner;
  while (owner && owner !== entry.taskNo) {
    const edge = toEntry.get(owner);
    if (!edge) return { path, loopAt: -1 };
    path.push(edge);
    owner = edge.owner;
  }
  return { path, loopAt };
}
