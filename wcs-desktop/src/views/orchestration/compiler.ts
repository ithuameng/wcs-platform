import type {
  CompiledStep,
  CompileResult,
  Diagnostic,
  GraphEdgeDef,
  GraphNodeDef,
  GraphParamDef,
  GuardSpec,
  PlanGraphDefinition,
  PositionState,
} from "@/types/flow";
import { getNodeType } from "./nodeCatalog";

/**
 * 图定义 → TaskPlan 的前端预演编译器。
 *
 * 与后端 PlanGraphCompiler 遵循同一份契约（StepKind × VehicleClass × stepConfig），
 * 因此本文件产出的 CompiledStep[] 与后端 TaskPlan.steps 字段一一对应。
 * 后端编译器上线后，此处仅保留「即时校验 + 预览」职责，最终计划仍由后端产出落库。
 *
 * 主线语义（MVP 定式，与现有 Java 策略同构）：
 *   START → 步骤节点(always) → 守卫(pass 继续 / fail 让位) → ... → END
 * 守卫不产出步骤，编译进 GuardSpec[]，由策略在 build() 入口求值。
 */

const STEP_LIKE_MSG =
  "资源搜索节点为下一阶段能力（对应 findAndLock），当前编译预览不产出资源锁步骤";

/** 图级参数替换：命中的 $key 展开为图参数值；未命中的视为运行期变量（$source 等）原样保留 */
function substitute(value: any, params: GraphParamDef[]): any {
  if (typeof value !== "string") return value;
  return value.replace(/\$([A-Za-z_][A-Za-z0-9_.]*)/g, (raw, key: string) => {
    const hit = params.find((p) => p.key === key);
    return hit ? hit.value : raw;
  });
}

function str(v: any): string | null {
  if (v === undefined || v === null) return null;
  const s = String(v).trim();
  return s === "" ? null : s;
}

function stateOf(v: any): PositionState | null {
  const s = str(v);
  return s ? (s as PositionState) : null;
}

export function compileGraph(graph: PlanGraphDefinition): CompileResult {
  const diagnostics: Diagnostic[] = [];
  const fail = (message: string, nodeId?: string) =>
    diagnostics.push({ level: "error", message, nodeId });
  const warn = (message: string, nodeId?: string) =>
    diagnostics.push({ level: "warning", message, nodeId });

  const byId = new Map(graph.nodes.map((n) => [n.nodeId, n]));
  const outEdges = new Map<string, GraphEdgeDef[]>();
  for (const e of graph.edges) {
    if (!byId.has(e.source) || !byId.has(e.target)) {
      warn("存在悬空连线（端点节点已被删除）");
      continue;
    }
    const list = outEdges.get(e.source) ?? [];
    list.push(e);
    outEdges.set(e.source, list);
  }

  if (!graph.strategyName.trim()) fail("未填写策略标识（strategyName）");
  if (!graph.displayName.trim()) fail("未填写策略名称");

  const starts = graph.nodes.filter((n) => n.nodeType === "START");
  const ends = graph.nodes.filter((n) => n.nodeType === "END");
  if (starts.length === 0) fail("缺少「任务触发」节点");
  if (starts.length > 1) fail("只允许一个「任务触发」节点");
  if (ends.length === 0) fail("缺少「编排结束」节点");

  const steps: CompiledStep[] = [];
  const guards: GuardSpec[] = [];
  const visited = new Set<string>();

  if (starts.length === 1) {
    let cur: GraphNodeDef | undefined = starts[0];
    let stepNo = 0;

    while (cur) {
      if (visited.has(cur.nodeId)) {
        fail(`检测到环：节点「${cur.label || cur.nodeId}」被重复经过`, cur.nodeId);
        break;
      }
      visited.add(cur.nodeId);
      const schema = getNodeType(cur.nodeType);
      if (!schema) {
        fail(`未知节点类型 ${cur.nodeType}`, cur.nodeId);
        break;
      }
      if (cur.nodeType === "END") break;

      if (schema.emitsStep) {
        const built = buildStep(cur, graph, diagnostics);
        if (built) {
          stepNo += 1;
          steps.push({ ...built, stepNo });
        }
      } else if (cur.nodeType === "GUARD") {
        const cond = cur.params?.condition;
        if (!cond || !Array.isArray(cond.rows) || cond.rows.length === 0) {
          fail(`守卫节点「${cur.label}」未配置条件`, cur.nodeId);
        }
        guards.push({
          nodeId: cur.nodeId,
          label: cur.label,
          condition: cond ?? { logic: "AND", rows: [] },
          onFail: cur.params?.failAction === "fail" ? "fail" : "yield",
        });
        if (starts.length && starts[0].nodeId !== outEdgeSourceBefore(graph, cur.nodeId)) {
          warn(
            `守卫「${cur.label}」不在链首；编译后守卫统一在计划构建入口求值`,
            cur.nodeId,
          );
        }
      } else if (cur.nodeType === "TARGET_SEARCH") {
        warn(`节点「${cur.label}」：${STEP_LIKE_MSG}`, cur.nodeId);
      }

      const outs: GraphEdgeDef[] = outEdges.get(cur.nodeId) ?? [];
      let next: GraphNodeDef | undefined;

      if (cur.nodeType === "GUARD") {
        const pass = outs.find((e: GraphEdgeDef) => e.on === "pass");
        const failEdge = outs.find((e: GraphEdgeDef) => e.on === "fail");
        if (!pass) fail(`守卫「${cur.label}」缺少「条件满足」分支连线`, cur.nodeId);
        if (!failEdge) fail(`守卫「${cur.label}」缺少「不满足」分支连线`, cur.nodeId);
        if (failEdge) {
          const branch = byId.get(failEdge.target);
          if (branch && branch.nodeType !== "END") {
            warn(
              `守卫「${cur.label}」的「不满足」分支当前仅支持指向「编排结束」，其余分支未纳入编译`,
              cur.nodeId,
            );
          }
        }
        next = pass ? byId.get(pass.target) : undefined;
      } else {
        if (outs.length === 0) {
          fail(`节点「${cur.label}」未连接到下一个节点`, cur.nodeId);
        } else if (outs.length > 1) {
          fail(
            `节点「${cur.label}」有 ${outs.length} 条出边，主线必须唯一（仅守卫节点允许分叉）`,
            cur.nodeId,
          );
        }
        next = outs.length > 0 ? byId.get(outs[0].target) : undefined;
      }
      cur = next;
    }
  }

  for (const n of graph.nodes) {
    if (visited.has(n.nodeId)) continue;
    warn(`节点「${n.label || n.nodeId}」不在主线路径上，不会产出步骤`, n.nodeId);
  }

  if (steps.length === 0 && starts.length === 1) {
    warn("当前链路不产出任何步骤，策略执行将直接完成");
  }

  return {
    ok: !diagnostics.some((d) => d.level === "error"),
    steps,
    guards,
    diagnostics,
  };
}

/** 上级节点 id（用于判断守卫是否处于链首），无上级返回 null */
function outEdgeSourceBefore(
  graph: PlanGraphDefinition,
  nodeId: string,
): string | null {
  const incoming = graph.edges.filter((e) => e.target === nodeId);
  return incoming.length > 0 ? incoming[0].source : null;
}

function buildStep(
  node: GraphNodeDef,
  graph: PlanGraphDefinition,
  diagnostics: Diagnostic[],
): CompiledStep | null {
  const p = node.params ?? {};
  const need = (key: string, label: string): boolean => {
    const v = p[key];
    if (v === undefined || v === null || String(v).trim() === "") {
      diagnostics.push({
        level: "error",
        nodeId: node.nodeId,
        message: `节点「${node.label}」缺少必填参数：${label}`,
      });
      return false;
    }
    return true;
  };
  const sub = (key: string) => {
    const v = substitute(p[key], graph.graphParams);
    return str(v);
  };

  const base: CompiledStep = {
    stepNo: 0,
    nodeId: node.nodeId,
    label: node.label,
    kind: node.nodeType as CompiledStep["kind"],
    vehicleClass: null,
    fromPosition: null,
    toPosition: null,
    expectFromState: null,
    expectToState: null,
    afterFromState: null,
    afterToState: null,
    storageAisleCode: null,
    stepConfig: null,
  };

  if (node.nodeType === "VEHICLE_MOVE") {
    const ok =
      need("vehicleClass", "车辆品类") &&
      need("fromPosition", "起点位置") &&
      need("toPosition", "目标位置");
    Object.assign(base, {
      vehicleClass: str(p.vehicleClass),
      fromPosition: sub("fromPosition"),
      toPosition: sub("toPosition"),
      expectFromState: stateOf(p.expectFromState),
      expectToState: stateOf(p.expectToState),
      afterFromState: stateOf(p.afterFromState),
      afterToState: stateOf(p.afterToState),
      storageAisleCode: sub("storageAisleCode"),
    });
    // requestData 由后端 StepBuilder.buildRequestData 依据 vehicleClass + from/to 派生，此处不重复捏造
    return ok ? base : base;
  }

  if (node.nodeType === "SIGNAL_WAIT") {
    need("device", "PLC 设备编码");
    need("tag", "点位名称");
    need("expect", "期望值");
    need("timeout", "超时时长");
    base.stepConfig = {
      device: sub("device"),
      tag: sub("tag"),
      expect: sub("expect"),
      mode: str(p.mode) ?? "LEVEL",
      timeout: sub("timeout"),
      onTimeout: str(p.onTimeout) ?? "SUSPEND",
      fanout: p.fanout === true,
    };
    return base;
  }

  if (node.nodeType === "SIGNAL_WRITE") {
    need("device", "PLC 设备编码");
    need("tag", "点位名称");
    need("value", "写入值");
    const pulse = Number(p.pulseMs);
    base.stepConfig = {
      device: sub("device"),
      tag: sub("tag"),
      value: sub("value"),
      pulseMs: Number.isFinite(pulse) && pulse > 0 ? pulse : null,
      verify: p.verify === true,
    };
    return base;
  }

  return null;
}

/** 自动布局：主线竖向单列，游离节点排到右侧 */
export function autoLayout(
  graph: PlanGraphDefinition,
): Record<string, { x: number; y: number }> {
  const pos: Record<string, { x: number; y: number }> = {};
  const byId = new Map(graph.nodes.map((n) => [n.nodeId, n]));
  const VGAP = 122;
  const COL_X = 360;

  const seen = new Set<string>();
  const main: string[] = [];
  let cur = graph.nodes.find((n) => n.nodeType === "START");
  while (cur && !seen.has(cur.nodeId)) {
    seen.add(cur.nodeId);
    main.push(cur.nodeId);
    const outs = graph.edges.filter((e) => e.source === cur!.nodeId);
    const next = outs.find((e) => e.on === "always") ?? outs.find((e) => e.on === "pass");
    cur = next ? byId.get(next.target) : undefined;
  }
  main.forEach((id, i) => {
    pos[id] = { x: 0, y: i * VGAP };
  });

  let row = 0;
  for (const n of graph.nodes) {
    if (seen.has(n.nodeId)) continue;
    pos[n.nodeId] = { x: COL_X, y: row * VGAP };
    row += 1;
  }
  return pos;
}
