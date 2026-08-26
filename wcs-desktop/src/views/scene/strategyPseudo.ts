/** 内置策略伪代码（基于 Java 源码抽象，展示核心编排步骤和状态流转） */

export const STRATEGY_DESC: Record<string, string> = {
  NormalInboundStrategy: "标准入库：潜伏AGV送接驳位 → 搬运AGV送存储区（2步）",
  InboundWithClearStrategy: "腾位入库：先腾接驳位空架 → 再潜伏+搬运入库（3步）",
  NormalOutboundStrategy: "标准出库：搬运AGV送接驳位 → 潜伏AGV送缓存区（2步）",
  OutboundWithReplenishStrategy: "补空架出库：先补接驳位空架 → 搬运出库 → 潜伏回收（3步）",
  DirectCarryStrategy: "直运策略：搬运AGV直达，不经过接驳位（1步）",
  DirectCarryNoRackStrategy: "直运无空架：搬运AGV直达，源位不留空架（1步）",
  CrossAreaReplenishStrategy: "跨区补空架：从接驳区搬空架到入库缓存区（1步）",
  NormalMoveStrategy: "标准移库：搬运AGV单步从A存储区到B存储区（1步）",
  LatentOnlyInboundStrategy: "纯潜伏入库：潜伏AGV直接从缓存区到存储区（1步）",
  LatentOnlyOutboundStrategy: "纯潜伏出库：潜伏AGV直接从存储区到缓存区（1步）",
  FixedDockInboundStrategy: "固定支架入库：潜伏AGV放货至固定支架 → 搬运AGV转运至存储区（2步）",
  FixedDockOutboundStrategy: "固定支架出库：搬运AGV放货至固定支架 → 潜伏AGV搬走，支架留位（2步）",
};

export const STRATEGY_ICONS: Record<string, string> = {
  NormalInboundStrategy: "📥",
  InboundWithClearStrategy: "📥",
  LatentOnlyInboundStrategy: "📥",
  NormalOutboundStrategy: "📤",
  OutboundWithReplenishStrategy: "📤",
  LatentOnlyOutboundStrategy: "📤",
  NormalMoveStrategy: "↔️",
  DirectCarryStrategy: "🚀",
  DirectCarryNoRackStrategy: "🚀",
  CrossAreaReplenishStrategy: "🔄",
  FixedDockInboundStrategy: "🛗",
  FixedDockOutboundStrategy: "🛗",
};

export const STRATEGY_ICON_CLASS: Record<string, string> = {
  NormalInboundStrategy: "inbound",
  InboundWithClearStrategy: "inbound",
  LatentOnlyInboundStrategy: "inbound",
  NormalOutboundStrategy: "outbound",
  OutboundWithReplenishStrategy: "outbound",
  LatentOnlyOutboundStrategy: "outbound",
  NormalMoveStrategy: "move",
  DirectCarryStrategy: "carry",
  DirectCarryNoRackStrategy: "carry",
  CrossAreaReplenishStrategy: "replenish",
  FixedDockInboundStrategy: "inbound",
  FixedDockOutboundStrategy: "outbound",
};

export const STRATEGY_META: Record<string, { steps: number; agv: string; agvLabel: string }> = {
  NormalInboundStrategy: { steps: 2, agv: "latent+carry", agvLabel: "潜伏+搬运" },
  InboundWithClearStrategy: { steps: 3, agv: "latent+carry", agvLabel: "潜伏+搬运" },
  NormalOutboundStrategy: { steps: 2, agv: "latent+carry", agvLabel: "搬运+潜伏" },
  OutboundWithReplenishStrategy: { steps: 3, agv: "latent+carry", agvLabel: "潜伏+搬运+潜伏" },
  DirectCarryStrategy: { steps: 1, agv: "carry", agvLabel: "搬运AGV" },
  DirectCarryNoRackStrategy: { steps: 1, agv: "carry", agvLabel: "搬运AGV" },
  CrossAreaReplenishStrategy: { steps: 1, agv: "latent", agvLabel: "潜伏AGV" },
  NormalMoveStrategy: { steps: 1, agv: "carry", agvLabel: "搬运AGV" },
  LatentOnlyInboundStrategy: { steps: 1, agv: "latent", agvLabel: "潜伏AGV" },
  LatentOnlyOutboundStrategy: { steps: 1, agv: "latent", agvLabel: "潜伏AGV" },
  FixedDockInboundStrategy: { steps: 2, agv: "latent+carry", agvLabel: "潜伏+搬运" },
  FixedDockOutboundStrategy: { steps: 2, agv: "carry+latent", agvLabel: "搬运+潜伏" },
};

export const STRATEGY_PSEUDO: Record<string, string> = {
  NormalInboundStrategy: `// 入库标准路径 — 2步（潜伏AGV + 搬运AGV，经接驳位）
// 前置条件：目标存储位所在巷道存在 FREE 状态的接驳位

function build(ctx) {
  dock = findFreeDock(storageAisle, storageRowNo)
        // 在目标巷道内按排优先级查找 FREE 接驳位
        // 优先同排，再找其他排

  if (dock == null) return null  // 无可用接驳位，降级

  // Step 1: 潜伏AGV 顶升货架+货物，从缓存区送到接驳位
  plan.addStep(1, LATENT,
    from: BUFFER(HAS_RACK_GOODS → FREE),
    to:   DOCK(FREE → HAS_RACK_GOODS))

  // Step 2: 搬运AGV 从接驳位搬运到存储区
  plan.addStep(2, CARRY,
    from: DOCK(HAS_RACK_GOODS → HAS_RACK),
    to:   STORAGE(FREE → HAS_RACK_GOODS))

  return plan
}`,

  InboundWithClearStrategy: `// 入库含腾位路径 — 3步（先腾位，再入库）
// 前置条件：目标巷道无 FREE 接驳位，但有 HAS_RACK 接驳位可腾

function build(ctx) {
  dockWithRack = findHAS_RACK_Dock(storageAisle, storageRowNo)
               // 在目标巷道按排优先级查找 HAS_RACK 接驳位

  if (dockWithRack == null) return null

  freeBuffer = findFreeInboundBuffer(excludes={source})
             // 入库缓存区按编码升序找 FREE 位
  if (freeBuffer == null)
    freeBuffer = findFreeDockSameAisle(storageAisle)
               // 降级1：同巷道 DOCK(FREE) 不限排
  if (freeBuffer == null)
    freeBuffer = findFreeInNearestAisle(storageAisle)
               // 降级2：跨巷道最近扩散找 DOCK(FREE)

  if (freeBuffer == null) {
    unlock(dockWithRack)
    return null
  }

  // Step 1(腾位): 潜伏AGV 把空架从接驳位移到入库缓存区
  plan.addStep(1, LATENT,
    from: DOCK(HAS_RACK → FREE),
    to:   INBOUND_BUFFER(FREE → HAS_RACK))

  // Step 2(入库): 潜伏AGV 把货物从缓存区送到刚腾出的接驳位
  plan.addStep(2, LATENT,
    from: BUFFER(HAS_RACK_GOODS → FREE),
    to:   DOCK(FREE → HAS_RACK_GOODS))

  // Step 3(搬运): 搬运AGV 从接驳位到存储区
  plan.addStep(3, CARRY,
    from: DOCK(HAS_RACK_GOODS → HAS_RACK),
    to:   STORAGE(FREE → HAS_RACK_GOODS))

  return plan
}`,

  NormalOutboundStrategy: `// 出库标准路径 — 2步（搬运AGV + 潜伏AGV，经接驳位）
// 前置条件：源存储位所在巷道存在 HAS_RACK 接驳位（空架）

function build(ctx) {
  dock = findHAS_RACK_Dock(storageAisle, storageRowNo)
        // 在目标巷道按排优先级查找 HAS_RACK 接驳位

  if (dock == null) return null  // 无空架接驳位，降级

  // Step 1: 搬运AGV 从存储区取货架+货物到接驳位
  plan.addStep(1, CARRY,
    from: STORAGE(HAS_RACK_GOODS → FREE),
    to:   DOCK(HAS_RACK → HAS_RACK_GOODS))

  // Step 2: 潜伏AGV 从接驳位送到出库缓存区
  plan.addStep(2, LATENT,
    from: DOCK(HAS_RACK_GOODS → FREE),
    to:   OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS))

  return plan
}`,

  OutboundWithReplenishStrategy: `// 出库含补空架路径 — 3步（先补空架，再出库）
// 前置条件：源巷道无 HAS_RACK 接驳位，需先补空架

function build(ctx) {
  freeDock = findFreeDock(storageAisle, storageRowNo)
           // 在目标巷道找 FREE 接驳位（补空架目标）
  if (freeDock == null) return null

  rackSrc = findHAS_RACK_InOutboundBuffer(excludes={target})
          // 优先从出库缓存区找 HAS_RACK 空架
  if (rackSrc == null)
    rackSrc = findHAS_RACK_DockSameAisle(storageAisle)
            // 降级1：同巷道 DOCK(HAS_RACK) 不限排
  if (rackSrc == null)
    rackSrc = findHAS_RACK_InNearestAisle(storageAisle)
            // 降级2：跨巷道最近扩散找 DOCK(HAS_RACK)

  if (rackSrc == null) {
    unlock(freeDock)
    return null
  }

  // Step 1(补空架): 潜伏AGV 把空架从别处搬到目标接驳位
  plan.addStep(1, LATENT,
    from: rackSrc(HAS_RACK → FREE),
    to:   DOCK(FREE → HAS_RACK))

  // Step 2(出库): 搬运AGV 从存储区取货到接驳位
  plan.addStep(2, CARRY,
    from: STORAGE(HAS_RACK_GOODS → FREE),
    to:   DOCK(HAS_RACK → HAS_RACK_GOODS))

  // Step 3(回收): 潜伏AGV 从接驳位送到出库缓存区
  plan.addStep(3, LATENT,
    from: DOCK(HAS_RACK_GOODS → FREE),
    to:   OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS))

  return plan
}`,

  DirectCarryStrategy: `// 直运策略 — 1步搬运AGV直达（不经接驳位）
// 适用于配置了直运的巷道

function build(ctx) {
  sourceZone = getZoneType(sourceCode)
  isInbound = (sourceZone == INBOUND_BUFFER
            || sourceZone == OUTBOUND_BUFFER)

  if (isInbound) {
    // 入库：搬运AGV: BUFFER(HAS_RACK_GOODS) → STORAGE(FREE)
    //       源位剩空架(HAS_RACK)，目标位放货(HAS_RACK_GOODS)
    sourceAfter = HAS_RACK
    targetAfter = HAS_RACK_GOODS
    taskType = "入库(直运)"
  } else {
    // 出库：搬运AGV: STORAGE(HAS_RACK_GOODS) → OUTBOUND_BUFFER(HAS_RACK)
    //       源位清空(FREE)，目标位放货(HAS_RACK_GOODS)
    sourceAfter = FREE
    targetAfter = HAS_RACK_GOODS
    taskType = "出库(直运)"
  }

  // 单步：搬运AGV从源直达目标
  plan.addStep(1, CARRY,
    from: sourceCode → sourceAfter,
    to:   targetCode → targetAfter)

  return plan
}`,

  DirectCarryNoRackStrategy: `// 直接搬运策略（无空架）— 1步搬运AGV直达
// 搬运AGV直接从源位搬货到目标位，源位不留空架
// 与 DirectCarryStrategy 区别：源位变 FREE 而非 HAS_RACK

function build(ctx) {
  isInbound = (sourceZone == INBOUND_BUFFER || sourceZone == OUTBOUND_BUFFER)

  if (isInbound) {
    // 入库：BUFFER(HAS_RACK_GOODS → FREE) → STORE(FREE → HAS_RACK_GOODS)
    plan.addStep(1, CARRY,
      from: BUFFER(HAS_RACK_GOODS → FREE),
      to:   STORAGE(FREE → HAS_RACK_GOODS))
  } else {
    // 出库：STORE(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
    plan.addStep(1, CARRY,
      from: STORAGE(HAS_RACK_GOODS → FREE),
      to:   OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS))
  }

  return plan
}`,

  CrossAreaReplenishStrategy: `// 跨区补空架 — 1步潜伏AGV
// 从接驳区搬空架到入库缓存区

function build(ctx) {
  // 单步：潜伏AGV: DOCK(HAS_RACK) → INBOUND_BUFFER(FREE)
  plan.addStep(1, LATENT,
    from: DOCK(HAS_RACK → FREE),
    to:   INBOUND_BUFFER(FREE → HAS_RACK))

  return plan
}`,

  NormalMoveStrategy: `// 移库策略 — 1步搬运AGV直达（无需潜伏AGV和接驳位）

function build(ctx) {
  // 前置校验：源位必须是存储区
  if (sourceZoneType != STORAGE) return null

  // 单步：搬运AGV: STORAGE_A(HAS_RACK_GOODS) → STORAGE_B(FREE)
  plan.addStep(1, CARRY,
    from: STORAGE_A(HAS_RACK_GOODS → FREE),
    to:   STORAGE_B(FREE → HAS_RACK_GOODS))

  return plan
}`,

  LatentOnlyInboundStrategy: `// 纯潜伏AGV入库 — 1步（不使用搬运AGV和接驳位）

function build(ctx) {
  // 单步：潜伏AGV从缓存区直接顶升货物到存储区
  plan.addStep(1, LATENT,
    from: INBOUND_BUFFER(HAS_RACK_GOODS → FREE),
    to:   STORAGE(FREE → HAS_RACK_GOODS))

  return plan
}`,

  LatentOnlyOutboundStrategy: `// 纯潜伏AGV出库 — 1步（不使用搬运AGV和接驳位）

function build(ctx) {
  // 单步：潜伏AGV从存储区直接顶升货物到出库缓存区
  plan.addStep(1, LATENT,
    from: STORAGE(HAS_RACK_GOODS → FREE),
    to:   OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS))

  return plan
}`,

  FixedDockInboundStrategy: `// 固定支架入库路径 — 2步（潜伏AGV + 搬运AGV，经固定支架）
// 与标准入库的区别：接驳位查找状态为 HAS_RACK（固定支架常驻），而非 FREE 空位

function build(ctx) {
  dock = findHAS_RACK_Dock(storageAisle, storageRowNo)
        // 在目标巷道按排优先级查找 HAS_RACK 固定支架
        // 排级模式下仅限同排

  if (dock == null) return null  // 无固定支架可用，降级

  // Step 1: 潜伏AGV 从入库缓存区顶升货架+货物，放到固定支架
  plan.addStep(1, LATENT,
    from: INBOUND_BUFFER(HAS_RACK_GOODS → FREE),
    to:   DOCK(HAS_RACK → HAS_RACK_GOODS))

  // Step 2: 搬运AGV 从固定支架转运到存储区
  plan.addStep(2, CARRY,
    from: DOCK(HAS_RACK_GOODS → HAS_RACK),
    to:   STORAGE(FREE → HAS_RACK_GOODS))

  return plan
}`,

  FixedDockOutboundStrategy: `// 固定支架出库路径 — 2步（搬运AGV + 潜伏AGV，经固定支架）
// 与标准出库的区别：Step2 取货后支架回到 HAS_RACK（支架留位常驻），而非 FREE

function build(ctx) {
  dock = findHAS_RACK_Dock(storageAisle, storageRowNo)
        // 在目标巷道按排优先级查找 HAS_RACK 固定支架

  if (dock == null) return null  // 无固定支架可用，降级

  // Step 1: 搬运AGV 从存储区取货架+货物，放到固定支架
  plan.addStep(1, CARRY,
    from: STORAGE(HAS_RACK_GOODS → FREE),
    to:   DOCK(HAS_RACK → HAS_RACK_GOODS))

  // Step 2: 潜伏AGV 从固定支架搬走货架+货物，支架回到 HAS_RACK（留位）
  plan.addStep(2, LATENT,
    from: DOCK(HAS_RACK_GOODS → HAS_RACK),
    to:   OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS))

  return plan
}`,
};

/** 为自定义策略生成步骤预览伪代码 */
export function customPseudo(strategyName: string, item: any): string {
  const lines: string[] = [];
  lines.push(`// 自定义策略 — 低代码编排`);
  lines.push(`策略名称: ${strategyName}`);
  lines.push(`任务类型: ${item?.taskType || ""}`);
  lines.push(`步骤数: ${item?.stepCount || 0}`);
  lines.push("");
  lines.push(`// 步骤定义：`);
  (item?.steps || []).forEach((s: any, i: number) => {
    const agv = s.stepType === "LATENT" ? "潜伏AGV" : "搬运AGV";
    const fromLabel = s.fromZone || "?";
    const toLabel = s.toZone || "?";
    lines.push(
      `Step${i + 1}(${agv}): ${fromLabel}(${s.fromExpect || "?"}→${s.fromAfter || "?"}) → ${toLabel}(${s.toExpect || "?"}→${s.toAfter || "?"})`
    );
  });
  return lines.join("\n");
}
