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
