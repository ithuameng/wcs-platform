package com.warehouse.wcs.kernel.port;

import cn.hutool.json.JSONObject;
import com.warehouse.wcs.kernel.model.OrchestrationGraphView;
import com.warehouse.wcs.service.orchestration.graph.SubChainResolver;

import java.util.Set;

/**
 * 策略图只读端口：策略链工厂通过它加载启用的图定义。
 */
public interface OrchestrationGraphProvider {

    OrchestrationGraphView findEnabledByStrategyName(String strategyName);

    JSONObject resolveEnabledDefinition(String strategyNameOrGraphCode);

    Set<String> listEnabledStrategyNames();

    Set<String> requiredVehicleClasses(String payload, SubChainResolver resolver);

    int stepCount(String payload, SubChainResolver resolver);
}
