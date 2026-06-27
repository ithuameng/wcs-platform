package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.Position;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * query_locations 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class QueryLocationsTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryLocationsTool.class);

    public QueryLocationsTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_locations", this::execute);
        log.info("[QueryLocationsTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_locations";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_locations");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_locations");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String zoneFilter = args.getStr("zone_type", "ALL");
                    String stateFilter = args.getStr("state", null);
                    String aisleFilter = args.getStr("aisle_code", null);
                    boolean detail = args.getBool("detail", false);
                    int limit = args.getInt("limit", 20);
                    Map<String, Position> allPos = positionService.getAllPositions();

                    // 收集匹配的库位
                    List<Position> matched = new ArrayList<>();
                    Map<String, Map<String, Integer>> stats = new LinkedHashMap<>();

                    for (Position pos : allPos.values()) {
                        String zone = pos.getZoneType() != null ? pos.getZoneType().name() : "UNKNOWN";
                        String state = pos.getState() != null ? pos.getState().name() : "UNKNOWN";
                        String aisle = pos.getAisleCode() != null ? pos.getAisleCode() : "-";

                        if (!"ALL".equals(zoneFilter) && !zoneFilter.equals(zone)) continue;
                        if (stateFilter != null && !stateFilter.equals(state)) continue;
                        if (aisleFilter != null && !aisleFilter.equals(aisle)) continue;

                        matched.add(pos);

                        // 统计
                        stats.computeIfAbsent(zone, k -> new LinkedHashMap<>())
                                .merge(state, 1, Integer::sum);
                    }

                    JSONObject result = new JSONObject();
                    result.set("total", allPos.size());
                    result.set("matched", matched.size());
                    result.set("filter", zoneFilter);
                    if (stateFilter != null) result.set("stateFilter", stateFilter);
                    if (aisleFilter != null) result.set("aisleFilter", aisleFilter);

                    // 统计
                    JSONObject breakdown = new JSONObject();
                    for (Map.Entry<String, Map<String, Integer>> zoneEntry : stats.entrySet()) {
                        JSONObject stateObj = new JSONObject();
                        for (Map.Entry<String, Integer> se : zoneEntry.getValue().entrySet()) {
                            stateObj.set(se.getKey(), se.getValue());
                        }
                        breakdown.set(zoneEntry.getKey(), stateObj);
                    }
                    result.set("breakdown", breakdown);

                    // 详情列表（按编码排序，取前 N 条）
                    if (detail) {
                        matched.sort(Comparator.comparing(Position::getPositionCode));
                        int count = Math.min(limit, matched.size());
                        JSONArray list = new JSONArray();
                        for (int i = 0; i < count; i++) {
                            Position p = matched.get(i);
                            JSONObject item = new JSONObject();
                            item.set("locationCode", p.getPositionCode());
                            item.set("zoneType", p.getZoneType() != null ? p.getZoneType().getDesc() : "UNKNOWN");
                            item.set("state", p.getState() != null ? p.getState().getDesc() : "UNKNOWN");
                            item.set("aisleCode", p.getAisleCode());
                            item.set("rowNo", p.getRowNo());
                            item.set("columnNo", p.getColumnNo());
                            item.set("layerNo", p.getLayerNo());
                            list.add(item);
                        }
                        result.set("locations", list);
                    }

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[query_locations] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
