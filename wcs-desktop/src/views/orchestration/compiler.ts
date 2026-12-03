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

const SEARCH_PREVIEW_MSG =
  "编译预览不执行实际资源搜索，被绑定的 $变量 以占位值参与预演（后端口径一致）";

const SEARCH_ALGO_ANY = "ANY";

/**
 * 变量替换：优先图级参数，其次「资源搜索」节点在前序绑定的运行期变量；
 * 都未命中的视为运行期变量（$source / $target / $aisle）原样保留。
 */
function substitute(value: any, params: GraphParamDef[], vars?: Record<string, string>): any {
  if (typeof value !== "string") return value;
  return value.replace(/\$([A-Za-z_][A-Za-z0-9_.]*)/g, (raw, key: string) => {
    const hit = params.find((p) => p.key === key);
    if (hit) return hit.value;
    return vars && key in vars ? vars[key] : raw;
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
  /** 资源搜索绑定的变量（主线顺序遍历，前置搜索对后续步骤可见） */
  const vars: Record<string, string> = {};
  let searchPreviewWarned = false;

  if (starts.length === 1) {
    let stepNo = 0;
    let groupSeq = 0;

    const outEdgesOf = (id: string): GraphEdgeDef[] => outEdges.get(id) ?? [];
    const nodeOf = (id: string | null | undefined): GraphNodeDef | undefined =>
      id ? byId.get(id) : undefined;
    /** 单步前进：GUARD 走 pass 边，其余走唯一（首条）出边；无后继返回 null */
    const nextNodeId = (node: GraphNodeDef): string | null => {
      const outs = outEdgesOf(node.nodeId);
      if (node.nodeType === "GUARD") {
        return outs.find((e) => e.on === "pass")?.target ?? null;
      }
      return outs.length > 0 ? outs[0].target : null;
    };
    /** 沿分支主线前进，返回首个 PARALLEL_JOIN 节点ID；遇 END / 断链 / 环 / 嵌套分叉返回 null */
    const findJoinNode = (startId: string): string | null => {
      const seen = new Set<string>();
      let node = nodeOf(startId);
      while (node) {
        if (seen.has(node.nodeId)) return null;
        seen.add(node.nodeId);
        if (node.nodeType === "PARALLEL_JOIN") return node.nodeId;
        if (node.nodeType === "END" || node.nodeType === "PARALLEL_FORK") return null;
        const nxt = nextNodeId(node);
        if (!nxt) return null;
        node = nodeOf(nxt);
      }
      return null;
    };
    /** 运行期分支专用：穿过内层并行块，找到最外层汇聚 JOIN（与后端 findOuterJoinNode 同口径） */
    const findOuterJoinNode = (startId: string): string | null => {
      const seen = new Set<string>();
      let node = nodeOf(startId);
      let lastJoin: string | null = null;
      while (node) {
        if (seen.has(node.nodeId)) return lastJoin;
        seen.add(node.nodeId);
        if (node.nodeType === "END") return lastJoin;
        if (node.nodeType === "PARALLEL_JOIN") {
          lastJoin = node.nodeId;
          const outs = outEdgesOf(node.nodeId);
          if (outs.length === 0) return lastJoin;
          node = byId.get(outs[0].target);
          continue;
        }
        if (node.nodeType === "PARALLEL_FORK") {
          let inner: string | null = null;
          for (const e of outEdgesOf(node.nodeId)) {
            inner = findJoinNode(e.target);
            if (inner) break;
          }
          if (!inner) return lastJoin;
          const joinOuts = outEdgesOf(inner);
          node = joinOuts.length ? byId.get(joinOuts[0].target) : undefined;
          continue;
        }
        const nxt = nextNodeId(node);
        node = nxt ? byId.get(nxt) : undefined;
      }
      return lastJoin;
    };

    function compileChain(
      startId: string,
      branchNo: number,
      groupId: string | null,
      stopJoinId: string | null,
    ): void {
    let cur: GraphNodeDef | undefined = nodeOf(startId);

    while (cur) {
      if (stopJoinId !== null && stopJoinId === cur.nodeId) break;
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
      if (cur.nodeType === "END" || cur.nodeType === "PARALLEL_JOIN") break;

      if (cur.nodeType === "PARALLEL_FORK") {
        if (groupId !== null) {
          fail(`暂不支持并行分叉嵌套：节点「${cur.label}」位于另一并行块内`, cur.nodeId);
          break;
        }
        compileFork(cur, branchNo, stopJoinId);
        return;
      }
      if (cur.nodeType === "RUNTIME_GUARD") {
        if (groupId !== null) {
          fail(`运行期分支「${cur.label}」暂不支持位于并行块内`, cur.nodeId);
          break;
        }
        compileRuntimeGuard(cur, branchNo);
        return;
      }

      if (schema.emitsStep) {
        const built = buildStep(cur, graph, diagnostics, vars);
        if (built) {
          // 以 steps.length 为权威：运行期分支会在插入守卫后整体重排 stepNo
          stepNo = steps.length + 1;
          const step: CompiledStep = { ...built, stepNo };
          if (groupId !== null) {
            step.parallelGroup = groupId;
            step.branchNo = branchNo;
          }
          steps.push(step);
          warnUnresolvedVars(step, diagnostics);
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
        if (resolveSearch(cur, graph, diagnostics, vars) && !searchPreviewWarned) {
          searchPreviewWarned = true;
          warn(SEARCH_PREVIEW_MSG, cur.nodeId);
        }
      } else if (cur.nodeType === "SUB_CHAIN") {
        const ref = str(cur.params?.strategyName);
        if (!ref) {
          fail(`子流程节点「${cur.label}」未选择被引用的策略`, cur.nodeId);
        } else {
          warn(
            `子流程「${cur.label}」引用的「${ref}」将在实际编排时由后端内联展开，此处预览不展开其步骤`,
            cur.nodeId,
          );
        }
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
            `节点「${cur.label}」有 ${outs.length} 条出边，主线必须唯一（仅守卫 / 并行分叉节点允许分叉）`,
            cur.nodeId,
          );
        }
        next = outs.length > 0 ? byId.get(outs[0].target) : undefined;
      }
      cur = next;
    }
    }

    /**
     * 编译运行期条件分支块（S5）：守卫产出真实步骤，pass/fail 两分支互斥编译，
     * 必须汇聚到同一 PARALLEL_JOIN；守卫步骤的 stepConfig 记录两分支入口 stepNo。
     */
    function compileRuntimeGuard(guard: GraphNodeDef, branchNo: number): void {
      const cond = guard.params?.condition;
      if (!cond || (!Array.isArray(cond.rows) && !cond.expression)) {
        fail(`运行期分支「${guard.label}」未配置条件`, guard.nodeId);
      }
      const outs = outEdgesOf(guard.nodeId);
      const pass = outs.find((e: GraphEdgeDef) => e.on === "pass");
      const failEdge = outs.find((e: GraphEdgeDef) => e.on === "fail");
      if (!pass) fail(`运行期分支「${guard.label}」缺少「条件满足」分支连线`, guard.nodeId);
      if (!failEdge) fail(`运行期分支「${guard.label}」缺少「条件不满足」分支连线`, guard.nodeId);
      if (!pass || !failEdge) return;

      let joinId: string | null = null;
      for (const e of [pass, failEdge]) {
        const end = findOuterJoinNode(e.target);
        if (!end) {
          fail(`运行期分支「${guard.label}」的分支未汇聚到并行汇聚节点(PARALLEL_JOIN)`, guard.nodeId);
          continue;
        }
        if (joinId === null) joinId = end;
        else if (joinId !== end) {
          fail(`运行期分支「${guard.label}」的两分支必须汇聚到同一个并行汇聚节点`, guard.nodeId);
        }
      }
      if (!joinId) return;
      visited.add(joinId);

      // 守卫步骤占位（stepNo 在分支编译后回填，插入 steps 头部保持顺序）
      const guardMark = steps.length;
      const guardStep: CompiledStep = {
        stepNo: 0,
        nodeId: guard.nodeId,
        label: guard.label,
        kind: "RUNTIME_GUARD",
        vehicleClass: null,
        fromPosition: null,
        toPosition: null,
        expectFromState: null,
        expectToState: null,
        afterFromState: null,
        afterToState: null,
        storageAisleCode: null,
        stepConfig: { condition: cond, onEvalError: str(guard.params?.onEvalError) || "FAIL" },
        parallelGroup: null,
        branchNo: 0,
      };

      compileChain(pass.target, branchNo, null, joinId);
      const passSize = steps.length - guardMark;
      compileChain(failEdge.target, branchNo, null, joinId);
      const failSize = steps.length - guardMark - passSize;

      // stepNo = 数组下标+1；守卫占 guardMark+1，pass 从 guardMark+2 起
      const guardStepNo = guardMark + 1;
      const passFirst = passSize > 0 ? guardStepNo + 1 : 0;
      const passLast = passSize > 0 ? guardStepNo + passSize : -1;
      const failFirst = failSize > 0 ? guardStepNo + passSize + 1 : 0;
      const failLast = failSize > 0 ? guardStepNo + passSize + failSize : -1;
      guardStep.stepConfig = {
        condition: cond,
        onEvalError: str(guard.params?.onEvalError) || "FAIL",
        trueFirstStepNo: passFirst,
        trueLastStepNo: passLast,
        falseFirstStepNo: failFirst,
        falseLastStepNo: failLast,
        joinStepNo: Math.max(passLast, failLast) + 1,
      };
      steps.splice(guardMark, 0, guardStep);
      // 插入守卫后所有步骤 stepNo 顺延 1，并回填
      steps.forEach((s, i) => { s.stepNo = i + 1; });
      visited.add(guard.nodeId);

      const joinOuts = outEdgesOf(joinId);
      if (joinOuts.length === 0) return;
      compileChain(joinOuts[0].target, branchNo, null, null);
    }

    /**
     * 编译并行分叉块：各分支共享同一 groupId，按出边顺序编号 branchNo，
     * 随后继续编译汇聚节点之后的串行主线（主线在此处结束）。
     */
    function compileFork(fork: GraphNodeDef, branchNo: number, stopJoinId: string | null): void {
      const outs = outEdgesOf(fork.nodeId);
      if (outs.length < 2) {
        fail(`并行分叉「${fork.label}」至少需要 2 条分支连线`, fork.nodeId);
        return;
      }
      let joinId: string | null = null;
      for (const e of outs) {
        const end = findJoinNode(e.target);
        if (!end) {
          fail(`并行分叉「${fork.label}」的分支未汇聚到并行汇聚节点(PARALLEL_JOIN)`, fork.nodeId);
          continue;
        }
        if (joinId === null) joinId = end;
        else if (joinId !== end) {
          fail(`并行分叉「${fork.label}」的各分支必须汇聚到同一个并行汇聚节点`, fork.nodeId);
        }
      }
      if (!joinId) return;
      const groupId = `PG${++groupSeq}`;
      // 汇聚节点本身不产出步骤，标记已访问避免「不在主线路径上」告警
      visited.add(joinId);

      outs.forEach((e, b) => {
        if (!byId.has(e.target)) {
          fail(`并行分叉「${fork.label}」存在未连接的分支`, fork.nodeId);
          return;
        }
        compileChain(e.target, b, groupId, joinId);
      });

      const joinOuts = outEdgesOf(joinId);
      if (joinOuts.length === 0) return;
      if (joinOuts.length > 1) {
        warn("并行汇聚节点存在多条出边，仅取第一条连线作为主线", joinId);
      }
      compileChain(joinOuts[0].target, branchNo, null, stopJoinId);
    }

    compileChain(starts[0].nodeId, 0, null, null);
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
  vars: Record<string, string>,
): CompiledStep | null {
  const p = node.params ?? {};
  const fail = (message: string, nodeId?: string) =>
    diagnostics.push({ level: "error", message, nodeId });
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
    const v = substitute(p[key], graph.graphParams, vars);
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
    parallelGroup: null,
    branchNo: 0,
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
      expectFromState: stateOf(sub("expectFromState")),
      expectToState: stateOf(sub("expectToState")),
      afterFromState: stateOf(sub("afterFromState")),
      afterToState: stateOf(sub("afterToState")),
      storageAisleCode: sub("storageAisleCode"),
    });
    // requestData 由后端 StepBuilder.buildRequestData 依据 vehicleClass + from/to 派生，此处不重复捏造
    return ok ? base : base;
  }

  if (node.nodeType === "SIGNAL_WAIT") {
    need("timeout", "超时时长");
    const cfg: Record<string, any> = {
      mode: str(p.mode) ?? "LEVEL",
      timeout: sub("timeout"),
      onTimeout: str(p.onTimeout) ?? "SUSPEND",
      fanout: p.fanout === true,
    };
    const rawConditions: any[] = Array.isArray(p.conditions) ? p.conditions : [];
    if (rawConditions.length > 0) {
      // 多条件非空时覆盖顶层单信号字段（与后端 SignalWaitSpec.effectiveConditions 一致）
      cfg.conditions = rawConditions.map((c, i) => {
        const at = `信号等待「${node.label}」等待条件 ${i + 1}`;
        const device = str(substitute(c?.device, graph.graphParams, vars));
        const tag = str(substitute(c?.tag, graph.graphParams, vars));
        const expect = str(substitute(c?.expect, graph.graphParams, vars));
        if (!device) fail(`${at}缺少 PLC 设备编码`, node.nodeId);
        if (!tag) fail(`${at}缺少点位名称`, node.nodeId);
        if (!expect) fail(`${at}缺少期望值`, node.nodeId);
        return {
          device,
          tag,
          expect,
          mode: str(substitute(c?.mode, graph.graphParams, vars)) ?? "LEVEL",
        };
      });
      cfg.logic = str(sub(p.logic)) === "ANY" ? "ANY" : "ALL";
    } else {
      need("device", "PLC 设备编码");
      need("tag", "点位名称");
      need("expect", "期望值");
      cfg.device = sub("device");
      cfg.tag = sub("tag");
      cfg.expect = sub("expect");
    }
    base.stepConfig = cfg;
    return base;
  }

  if (node.nodeType === "SIGNAL_WRITE") {
    const cfg: Record<string, any> = { verify: p.verify === true };
    const rawWrites: any[] = Array.isArray(p.writes) ? p.writes : [];
    if (rawWrites.length > 0) {
      // 批量写非空时覆盖顶层单写字段（与后端 SignalWriteSpec.effectiveWrites 一致）
      cfg.writes = rawWrites.map((w, i) => {
        const at = `信号写入「${node.label}」写入项 ${i + 1}`;
        const device = str(substitute(w?.device, graph.graphParams, vars));
        const tag = str(substitute(w?.tag, graph.graphParams, vars));
        const value = str(substitute(w?.value, graph.graphParams, vars));
        if (!device) fail(`${at}缺少 PLC 设备编码`, node.nodeId);
        if (!tag) fail(`${at}缺少点位名称`, node.nodeId);
        if (!value) fail(`${at}缺少写入值`, node.nodeId);
        const pulse = Number(w?.pulseMs);
        return { device, tag, value, pulseMs: Number.isFinite(pulse) && pulse > 0 ? pulse : null };
      });
    } else {
      need("device", "PLC 设备编码");
      need("tag", "点位名称");
      need("value", "写入值");
      const pulse = Number(p.pulseMs);
      cfg.device = sub("device");
      cfg.tag = sub("tag");
      cfg.value = sub("value");
      cfg.pulseMs = Number.isFinite(pulse) && pulse > 0 ? pulse : null;
    }
    base.stepConfig = cfg;
    return base;
  }

  if (node.nodeType === "CONVEYOR_MOVE") {
    // 与后端 PlanGraphCompiler 的 CONVEYOR_MOVE 分支同口径：
    // device/startTag/doneTag/timeout 必填，startValue/doneExpect 缺省 "1"，
    // 到位等待由后端委托 SignalWaitManager（单信号 LEVEL，重启安全）。
    const ok =
      need("device", "输送线 PLC 设备") &&
      need("startTag", "启动点位") &&
      need("doneTag", "到位点位") &&
      need("timeout", "到位超时时长");
    const pulse = Number(p.startPulseMs);
    base.stepConfig = {
      device: sub("device"),
      startTag: sub("startTag"),
      startValue: str(sub("startValue")) || "1",
      startPulseMs: Number.isFinite(pulse) && pulse > 0 ? pulse : null,
      doneTag: sub("doneTag"),
      doneExpect: str(sub("doneExpect")) || "1",
      timeout: sub("timeout"),
      onTimeout: str(p.onTimeout) || "SUSPEND",
      fanout: p.fanout === true,
    };
    return ok ? base : base;
  }

  if (node.nodeType === "RUNTIME_GUARD") {
    const ok = !!p.condition && (Array.isArray(p.condition.rows) || !!p.condition.expression);
    base.stepConfig = {
      condition: p.condition ?? { logic: "AND", rows: [] },
      onEvalError: str(p.onEvalError) || "FAIL",
    };
    return ok ? base : base;
  }

  if (node.nodeType === "DEVICE_MOVE") {
    // 与后端 PlanGraphCompiler 的 DEVICE_MOVE 分支同口径：
    // device/command 必填；from/to 可选（留空取后端当前核心位）；
    // 规范下发报文（batchNumber/type/sourceCode/targetCode）由后端
    // StepBuilder.buildDeviceRequestData 派生，厂商字段映射由驱动适配。
    const ok = need("device", "设备实例编码") && need("command", "动作编码");
    Object.assign(base, {
      fromPosition: sub("fromPosition"),
      toPosition: sub("toPosition"),
      expectFromState: stateOf(sub("expectFromState")),
      expectToState: stateOf(sub("expectToState")),
      afterFromState: stateOf(sub("afterFromState")),
      afterToState: stateOf(sub("afterToState")),
      storageAisleCode: sub("storageAisleCode"),
      stepConfig: {
        device: sub("device"),
        command: sub("command"),
      },
    });
    return ok ? base : base;
  }

  return null;
}

/**
 * 资源搜索节点：编排期 findAndLock（与后端 PlanGraphCompiler.resolveSearch 同口径）。
 * 预览阶段不查库、不锁位，只登记绑定变量与占位值，使后续步骤里的 $变量 可见。
 *
 * @returns true 表示已登记预览绑定（调用方据此给一条预览提示）
 */
function resolveSearch(
  node: GraphNodeDef,
  graph: PlanGraphDefinition,
  diagnostics: Diagnostic[],
  vars: Record<string, string>,
): boolean {
  const p = node.params ?? {};
  const err = (message: string) =>
    diagnostics.push({ level: "error", message, nodeId: node.nodeId });

  let bindTo = str(substitute(p.bindTo, graph.graphParams, vars));
  if (!bindTo) {
    err(`资源搜索「${node.label}」未填写「结果绑定变量」`);
    return false;
  }
  if (bindTo.startsWith("$")) bindTo = bindTo.slice(1);

  const zone = str(substitute(p.zoneType, graph.graphParams, vars));
  if (!zone) {
    err(`资源搜索「${node.label}」未选择目标库区类型`);
    return false;
  }
  const state = str(substitute(p.expectState, graph.graphParams, vars));
  if (!state) {
    err(`资源搜索「${node.label}」未选择候选状态`);
    return false;
  }
  if (state === "LOCKED") {
    err(`资源搜索「${node.label}」候选状态不能为 LOCKED`);
    return false;
  }

  const rules: any[] = Array.isArray(p.rules) ? p.rules : [];
  if (rules.length === 0) {
    err(`资源搜索「${node.label}」未配置搜索规则`);
    return false;
  }
  let invalid = false;
  rules.forEach((r, i) => {
    const algo = (str(r?.algo) ?? SEARCH_ALGO_ANY).toUpperCase();
    const at = `资源搜索「${node.label}」第 ${i + 1} 条规则`;
    if (algo === "DESIGNATED" && !str(r?.codes)) {
      err(`${at}选择「指定编码」但未填写编码列表`);
      invalid = true;
    } else if ((algo === "SAME_ROW" || algo === "EXACT_ROW") && (!str(r?.aisle) || !str(r?.rowNo))) {
      err(`${at}使用排级搜索必须同时填写巷道与排号`);
      invalid = true;
    } else if ((algo === "SAME_AISLE" || algo === "NEAREST_AISLE") && !str(r?.aisle)) {
      err(`${at}使用巷道搜索必须填写巷道（可填 $aisle）`);
      invalid = true;
    } else if (algo === "AISLE_DOCK_CONFIG" && !str(r?.role)) {
      diagnostics.push({
        level: "warning",
        nodeId: node.nodeId,
        message: `${at}未指定方向角色，将按当前流向（入库/出库）推导`,
      });
    }
    if (str(r?.expectState) === "LOCKED") {
      err(`${at}候选状态不能为 LOCKED`);
      invalid = true;
    }
  });
  if (invalid) return false;

  vars[bindTo] = `<搜索:${zone}/${state}>`;
  // 与后端 execute 口径对齐：命中后还会派生 .aisle / .rowNo / .zone 子变量
  vars[`${bindTo}.aisle`] = "＜搜索巷道＞";
  vars[`${bindTo}.rowNo`] = "＜搜索排号＞";
  vars[`${bindTo}.zone`] = zone;
  return true;
}

/**
 * 运行期变量：由后端 GraphBasedStrategy.runtimeVars() 在编排时注入，
 * 无需前置「资源搜索」节点绑定。只放行精确名，形如 $source.aisle 的子变量运行期不注入，仍需搜索节点绑定。
 *
 * - source / target      ：任务起点 / 目标位编码
 * - aisle / rowNo        ：当前存储位巷道 / 排号
 * - taskNo / direction   ：任务号 / 流向
 * - sourceExpect / targetExpect：流向规则的作业前校验状态
 * - sourceAfter / targetAfter  ：流向规则的作业后状态（入库保留空架 / 出库清空等）
 * - sourceZone / targetZone    ：起点 / 目标库区编码
 * - taskType             ：任务类型标签
 */
const RUNTIME_VARS = new Set([
  "source",
  "target",
  "aisle",
  "rowNo",
  "taskNo",
  "direction",
  "sourceExpect",
  "targetExpect",
  "sourceAfter",
  "targetAfter",
  "sourceZone",
  "targetZone",
  "taskType",
]);

/** 步骤里仍残留 $变量 → 说明主线缺少前置「资源搜索」节点来绑定它 */
function warnUnresolvedVars(step: CompiledStep, diagnostics: Diagnostic[]): void {
  const fields: Array<[string, string | null]> = [
    ["起点位置", step.fromPosition],
    ["目标位置", step.toPosition],
    ["存储巷道", step.storageAisleCode],
  ];
  for (const [label, value] of fields) {
    const hit = value?.match(/\$[A-Za-z_][A-Za-z0-9_.]*/);
    if (!hit || RUNTIME_VARS.has(hit[0].slice(1))) continue;
    diagnostics.push({
      level: "warning",
      nodeId: step.nodeId,
      message: `步骤「${step.label}」的${label}引用了未绑定的变量 ${hit[0]}，主线中需要前置「资源搜索」节点来绑定它`,
    });
  }
}

/** 自动布局：主线竖向单列，并行分支横向展开后在汇聚点合拢，游离节点排到右侧 */
export function autoLayout(
  graph: PlanGraphDefinition,
): Record<string, { x: number; y: number }> {
  const pos: Record<string, { x: number; y: number }> = {};
  const byId = new Map(graph.nodes.map((n) => [n.nodeId, n]));
  const VGAP = 122;
  const BRANCH_X = 300;
  const ORPHAN_X = 660;

  const outsOf = (id: string) => graph.edges.filter((e) => e.source === id);
  const nextOf = (node: GraphNodeDef): string | null => {
    const outs = outsOf(node.nodeId);
    if (node.nodeType === "GUARD") return outs.find((e) => e.on === "pass")?.target ?? null;
    return outs.length > 0 ? outs[0].target : null;
  };
  const findJoin = (startId: string): string | null => {
    const seen = new Set<string>();
    let node = byId.get(startId);
    while (node) {
      if (seen.has(node.nodeId)) return null;
      seen.add(node.nodeId);
      if (node.nodeType === "PARALLEL_JOIN") return node.nodeId;
      if (node.nodeType === "END" || node.nodeType === "PARALLEL_FORK") return null;
      const nxt = nextOf(node);
      if (!nxt) return null;
      node = byId.get(nxt);
    }
    return null;
  };

  const placed = new Set<string>();

  /** 布局一段链条，返回末端之后应继续的 y 坐标 */
  const layoutChain = (
    startId: string | null | undefined,
    x: number,
    y0: number,
    stopJoinId: string | null,
  ): number => {
    let cur = startId ? byId.get(startId) : undefined;
    let y = y0;
    while (cur && !placed.has(cur.nodeId)) {
      if (stopJoinId !== null && stopJoinId === cur.nodeId) return y;
      if (cur.nodeType === "PARALLEL_JOIN") return y;
      placed.add(cur.nodeId);
      pos[cur.nodeId] = { x, y };
      y += VGAP;
      if (cur.nodeType === "END") return y;

      const outs = outsOf(cur.nodeId);
      if (cur.nodeType === "PARALLEL_FORK" && outs.length > 0) {
        let joinId: string | null = null;
        for (const e of outs) {
          if (joinId === null) joinId = findJoin(e.target);
        }
        const branchTop = y;
        let maxY = y;
        outs.forEach((e, i) => {
          const bx = x + (i - (outs.length - 1) / 2) * BRANCH_X;
          maxY = Math.max(maxY, layoutChain(e.target, bx, branchTop, joinId));
        });
        const join = joinId ? byId.get(joinId) : undefined;
        if (!join) return maxY;
        placed.add(join.nodeId);
        pos[join.nodeId] = { x, y: maxY };
        const afterJoin = nextOf(join);
        return afterJoin ? layoutChain(afterJoin, x, maxY + VGAP, null) : maxY + VGAP;
      }

      const nxt = nextOf(cur);
      cur = nxt ? byId.get(nxt) : undefined;
    }
    return y;
  };

  const start = graph.nodes.find((n) => n.nodeType === "START");
  layoutChain(start?.nodeId, 0, 0, null);

  let row = 0;
  for (const n of graph.nodes) {
    if (placed.has(n.nodeId)) continue;
    pos[n.nodeId] = { x: ORPHAN_X, y: row * VGAP };
    row += 1;
  }
  return pos;
}
