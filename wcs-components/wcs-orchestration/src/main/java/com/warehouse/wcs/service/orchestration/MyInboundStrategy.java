package com.warehouse.wcs.service.orchestration;

import org.springframework.stereotype.Component;

@StrategyMetadata(
        name = "MyInboundStrategy",
        displayName = "我的入库策略",
        description = "示例：就近入库",
        group = "builtin",
        priority = 1
)
@Component
public class MyInboundStrategy implements OrchestrationStrategy {

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        // 通过 ctx.getPositionService() 选位，StepBuilder 组步骤，返回 TaskPlan
        return null; // 资源不满足时返回 null
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("MyInboundStrategy", false, false, false, 1, "INBOUND");
    }
}
